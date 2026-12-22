package com.aperture.app.data.addon

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.aperture.app.data.logging.AppLogger
import com.aperture.app.data.network.TrackerBlocker
import com.aperture.app.domain.model.ProviderResolutionResult
import com.aperture.app.domain.model.StreamSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Evaluates user-installed Nuvio JavaScript stream providers inside an isolated,
 * tracker-blocked WebView JS sandbox backed by OkHttp for network requests.
 * No `.dex` / `.jar` / `.so` native or bytecode execution occurs.
 */
@Singleton
class NuvioJsRunner @Inject constructor(
    @ApplicationContext private val context: Context,
    baseOkHttpClient: OkHttpClient,
    private val json: Json,
    private val appLogger: AppLogger,
) {
    private val httpClient: OkHttpClient = baseOkHttpClient.newBuilder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    private val scriptCache = ConcurrentHashMap<String, String>()
    private val bridgeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun resolveProviderStreams(
        manifest: AddonManifest,
        provider: AddonProviderEntry,
        subjectId: String,
        season: Int,
        episode: Int,
        title: String,
    ): ProviderResolutionResult {
        val providerLabel = "${manifest.resolvedEcosystem.displayName} • ${provider.name}"
        val scriptCode = loadProviderScript(provider).getOrElse { err ->
            return ProviderResolutionResult(
                providerId = "${manifest.id}:${provider.id}",
                providerName = providerLabel,
                streams = emptyList(),
                subtitles = emptyList(),
                error = err.message ?: "Could not load ${provider.name} script",
            )
        }

        val isSeries = season > 0 && episode > 0
        val cleanId = subjectId.removePrefix("tmdb:").removePrefix("anilist:").trim()
        val mediaType = if (isSeries) "tv" else "movie"

        val rawResultJson = evaluateScriptInSandbox(
            scriptCode = scriptCode,
            tmdbOrImdbId = cleanId.ifBlank { title },
            mediaType = mediaType,
            season = season.coerceAtLeast(1),
            episode = episode.coerceAtLeast(1),
        )

        if (rawResultJson == null) {
            return ProviderResolutionResult(
                providerId = "${manifest.id}:${provider.id}",
                providerName = providerLabel,
                streams = emptyList(),
                subtitles = emptyList(),
                error = "${provider.name} timed out or returned no streams",
            )
        }

        val (streams, errorMsg) = parseJsResult(
            rawResultJson = rawResultJson,
            providerId = "${manifest.id}:${provider.id}",
            providerName = providerLabel,
            json = json,
        )

        return ProviderResolutionResult(
            providerId = "${manifest.id}:${provider.id}",
            providerName = providerLabel,
            streams = streams,
            subtitles = emptyList(),
            error = if (streams.isNotEmpty()) null else (errorMsg ?: "No streams found on ${provider.name}"),
        )
    }

    private suspend fun loadProviderScript(provider: AddonProviderEntry): Result<String> = withContext(Dispatchers.IO) {
        if (provider.inlineScript.isNotBlank()) {
            return@withContext Result.success(provider.inlineScript)
        }
        val url = AddonValidator.validateAddonEndpointUrl(provider.sourceUrl)
            ?: return@withContext Result.failure(
                IllegalArgumentException("${provider.name} has no valid script URL."),
            )

        scriptCache[url]?.let { cached -> return@withContext Result.success(cached) }

        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/javascript, text/javascript, text/plain, */*")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@runCatching Result.failure<String>(
                        IllegalStateException("HTTP ${resp.code} loading ${provider.name}"),
                    )
                }
                val text = resp.body?.string().orEmpty()
                if (text.isBlank() || text.length > AddonValidator.MAX_MANIFEST_BYTES) {
                    return@runCatching Result.failure<String>(
                        IllegalArgumentException("Empty or oversized script from ${provider.name}"),
                    )
                }
                if (scriptCache.size >= 24) {
                    scriptCache.clear()
                }
                scriptCache[url] = text
                Result.success(text)
            }
        }.getOrElse { err ->
            appLogger.w(TAG, "Failed downloading JS provider '${provider.name}': ${err.javaClass.simpleName}")
            Result.failure(err)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun evaluateScriptInSandbox(
        scriptCode: String,
        tmdbOrImdbId: String,
        mediaType: String,
        season: Int,
        episode: Int,
    ): String? {
        val deferred = CompletableDeferred<String?>()
        val htmlPayload = buildSandboxHtml(
            scriptCode = scriptCode,
            tmdbOrImdbId = tmdbOrImdbId,
            mediaType = mediaType,
            season = season,
            episode = episode,
        )

        var webView: WebView? = null
        return try {
            withContext(Dispatchers.Main) {
                val wv = WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.domStorageEnabled = false
                    settings.databaseEnabled = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): WebResourceResponse? {
                            val reqUrl = request?.url?.toString().orEmpty()
                            if (reqUrl.startsWith("https://sandbox.aperture.local")) return null
                            if (TrackerBlocker.isBlockedUrl(reqUrl) || AddonValidator.validateAddonEndpointUrl(reqUrl) == null) {
                                return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                            }
                            return super.shouldInterceptRequest(view, request)
                        }
                    }
                }
                val bridge = JsSandboxBridge(
                    webView = wv,
                    httpClient = httpClient,
                    scope = bridgeScope,
                    onResult = { payload ->
                        if (!deferred.isCompleted) deferred.complete(payload)
                    },
                )
                wv.addJavascriptInterface(bridge, "ApertureBridge")
                wv.loadDataWithBaseURL(
                    "https://sandbox.aperture.local/",
                    htmlPayload,
                    "text/html",
                    "utf-8",
                    null,
                )
                webView = wv
            }

            withTimeoutOrNull(EXECUTION_TIMEOUT_MS) {
                deferred.await()
            }
        } catch (t: Throwable) {
            appLogger.w(TAG, "JS sandbox error: ${t.javaClass.simpleName}")
            null
        } finally {
            withContext(Dispatchers.Main) {
                runCatching {
                    webView?.stopLoading()
                    webView?.removeJavascriptInterface("ApertureBridge")
                    webView?.destroy()
                }
            }
        }
    }

    private fun buildSandboxHtml(
        scriptCode: String,
        tmdbOrImdbId: String,
        mediaType: String,
        season: Int,
        episode: Int,
    ): String {
        val escapedCode = scriptCode
            .replace("</script>", "<\\/script>", ignoreCase = true)
        val argId = JSONObject.quote(tmdbOrImdbId)
        val argType = JSONObject.quote(mediaType)
        return """
            <!DOCTYPE html>
            <html><head><meta charset="utf-8"><script>
            (function() {
              const __pending = {};
              let __nextId = 1;
              window.__onApertureFetchDone = function(id, ok, status, finalUrl, headersJson, text, err) {
                const entry = __pending[id];
                if (!entry) return;
                delete __pending[id];
                if (err) {
                  entry.reject(new Error(err));
                  return;
                }
                let hdrObj = {};
                try { hdrObj = JSON.parse(headersJson || "{}"); } catch (_) {}
                const hdrMap = {};
                Object.keys(hdrObj).forEach(function(k) { hdrMap[k.toLowerCase()] = hdrObj[k]; });
                const headersApi = {
                  get: function(name) { return hdrMap[String(name || "").toLowerCase()] || null; },
                  has: function(name) { return Object.prototype.hasOwnProperty.call(hdrMap, String(name || "").toLowerCase()); },
                  entries: function() { return Object.entries(hdrMap); },
                  forEach: function(cb) { Object.keys(hdrMap).forEach(function(k) { cb(hdrMap[k], k, headersApi); }); }
                };
                const rawStr = text || "";
                entry.resolve({
                  ok: ok,
                  status: status,
                  url: finalUrl || "",
                  redirected: Boolean(finalUrl),
                  headers: headersApi,
                  text: function() { return Promise.resolve(rawStr); },
                  json: function() {
                    try { return Promise.resolve(JSON.parse(rawStr || "null")); }
                    catch (e) { return Promise.reject(e); }
                  }
                });
              };
              window.fetch = function(url, options) {
                return new Promise(function(resolve, reject) {
                  const id = __nextId++;
                  __pending[id] = { resolve: resolve, reject: reject };
                  try {
                    window.ApertureBridge.fetchAsync(id, String(url || ""), JSON.stringify(options || {}));
                  } catch (e) {
                    delete __pending[id];
                    reject(e);
                  }
                });
              };
              async function __axiosReq(method, url, data, config) {
                const cfg = config || {};
                const headers = Object.assign({}, cfg.headers || {});
                const opts = { method: method, headers: headers };
                if (data !== undefined && data !== null && method !== "GET" && method !== "HEAD") {
                  opts.body = typeof data === "string" ? data : JSON.stringify(data);
                }
                const res = await window.fetch(url, opts);
                const txt = await res.text();
                let parsed = txt;
                if (cfg.responseType !== "text") {
                  try { parsed = JSON.parse(txt); } catch (_) { parsed = txt; }
                }
                return {
                  data: parsed,
                  status: res.status,
                  headers: res.headers,
                  request: { res: { responseUrl: res.url } }
                };
              }
              window.axios = function(cfg) {
                const c = cfg || {};
                return __axiosReq(String(c.method || "GET").toUpperCase(), c.url, c.data, c);
              };
              window.axios.get = function(url, cfg) { return __axiosReq("GET", url, null, cfg); };
              window.axios.post = function(url, data, cfg) { return __axiosReq("POST", url, data, cfg); };
              window.axios.head = function(url, cfg) { return __axiosReq("HEAD", url, null, cfg); };
              if (typeof window.Buffer === "undefined") {
                window.Buffer = {
                  from: function(input, enc) {
                    const str = String(input || "");
                    const e = String(enc || "utf8").toLowerCase();
                    let utf8 = str;
                    if (e === "base64" || e === "base64url") {
                      const b64 = str.replace(/-/g, "+").replace(/_/g, "/");
                      try { utf8 = decodeURIComponent(escape(atob(b64))); } catch (_) { try { utf8 = atob(b64); } catch (__) { utf8 = str; } }
                    }
                    return {
                      toString: function(outEnc) {
                        const o = String(outEnc || "utf8").toLowerCase();
                        if (o === "base64") {
                          try { return btoa(unescape(encodeURIComponent(utf8))); } catch (_) { return btoa(utf8); }
                        }
                        return utf8;
                      }
                    };
                  }
                };
              }
              const __domParser = new DOMParser();
              function __wrapNodes(nodes) {
                const list = Array.from(nodes || []).filter(Boolean);
                const api = {
                  length: list.length,
                  eq: function(i) { return __wrapNodes(list[i] ? [list[i]] : []); },
                  first: function() { return __wrapNodes(list[0] ? [list[0]] : []); },
                  last: function() { return __wrapNodes(list.length ? [list[list.length - 1]] : []); },
                  children: function(sel) {
                    const out = [];
                    list.forEach(function(el) {
                      if (el && el.children) {
                        Array.from(el.children).forEach(function(ch) {
                          if (!sel || (ch.matches && ch.matches(sel))) out.push(ch);
                        });
                      }
                    });
                    return __wrapNodes(out);
                  },
                  parent: function() {
                    return __wrapNodes(list.map(function(el) { return el && el.parentElement; }));
                  },
                  next: function() {
                    return __wrapNodes(list.map(function(el) { return el && el.nextElementSibling; }));
                  },
                  prev: function() {
                    return __wrapNodes(list.map(function(el) { return el && el.previousElementSibling; }));
                  },
                  find: function(sel) {
                    const out = [];
                    list.forEach(function(el) {
                      if (el && el.querySelectorAll) out.push.apply(out, el.querySelectorAll(sel));
                    });
                    return __wrapNodes(out);
                  },
                  filter: function(sel) {
                    if (typeof sel === "function") {
                      return __wrapNodes(list.filter(function(el, i) { return sel.call(el, i, el); }));
                    }
                    return __wrapNodes(list.filter(function(el) { return el && el.matches && el.matches(sel); }));
                  },
                  attr: function(name) { return list[0] && list[0].getAttribute ? (list[0].getAttribute(name) || "") : ""; },
                  text: function() { return list.map(function(el) { return el.textContent || ""; }).join(" ").trim(); },
                  html: function() { return list[0] ? (list[0].innerHTML || "") : ""; },
                  each: function(fn) { list.forEach(function(el, idx) { fn.call(el, idx, el); }); return api; },
                  map: function(fn) {
                    const mapped = list.map(function(el, idx) { return fn.call(el, idx, el); });
                    return { get: function() { return mapped; }, toArray: function() { return mapped; } };
                  },
                  toArray: function() { return list; },
                  get: function(i) { return typeof i === "number" ? list[i] : list; }
                };
                return api;
              }
              const __cheerio = {
                load: function(html) {
                  const doc = __domParser.parseFromString(String(html || ""), "text/html");
                  const fn = function(sel, ctx) {
                    if (typeof sel === "string") {
                      if (ctx && ctx.querySelectorAll) return __wrapNodes(ctx.querySelectorAll(sel));
                      if (ctx && ctx.get) return __wrapNodes((ctx.get()[0] || doc).querySelectorAll(sel));
                      return __wrapNodes(doc.querySelectorAll(sel));
                    }
                    if (sel && sel.nodeType) return __wrapNodes([sel]);
                    if (sel && sel.get) return sel;
                    return __wrapNodes([]);
                  };
                  return fn;
                }
              };
              window.cheerio = __cheerio;
              window.exports = {};
              window.module = { exports: window.exports };
              window.require = function(mod) {
                const m = String(mod || "").toLowerCase();
                if (m.includes("cheerio")) return __cheerio;
                if (m.includes("axios")) return window.axios;
                return {};
              };
            })();
            </script></head><body>
            <script>
            (async function() {
              try {
                const module = window.module;
                const exports = window.exports;
                const require = window.require;
                const cheerio = window.cheerio;
                $escapedCode
                const fn = (typeof module !== "undefined" && module.exports && typeof module.exports.getStreams === "function")
                  ? module.exports.getStreams
                  : (typeof module !== "undefined" && typeof module.exports === "function")
                    ? module.exports
                    : (typeof getStreams === "function" ? getStreams : null);
                if (!fn) {
                  window.ApertureBridge.submitResult(JSON.stringify({ error: "No getStreams() export found in provider script." }));
                  return;
                }
                const rawResult = await fn($argId, $argType, $season, $episode);
                const resolvedStreams = Array.isArray(rawResult)
                  ? rawResult
                  : (rawResult && Array.isArray(rawResult.streams) ? rawResult.streams : []);
                window.ApertureBridge.submitResult(JSON.stringify({ streams: resolvedStreams }));
              } catch (e) {
                window.ApertureBridge.submitResult(JSON.stringify({ error: String((e && e.message) || e || "Script execution error") }));
              }
            })();
            </script></body></html>
        """.trimIndent()
    }

    private class JsSandboxBridge(
        private val webView: WebView,
        private val httpClient: OkHttpClient,
        private val scope: CoroutineScope,
        private val onResult: (String) -> Unit,
    ) {
        @JavascriptInterface
        fun fetchAsync(requestId: Int, rawUrl: String, optionsJson: String) {
            scope.launch {
                val safeUrl = AddonValidator.validateAddonEndpointUrl(rawUrl)
                if (safeUrl == null || TrackerBlocker.isBlockedUrl(safeUrl)) {
                    dispatchFetchDone(requestId, false, 403, safeUrl.orEmpty(), "{}", "", "Blocked or invalid URL")
                    return@launch
                }
                runCatching {
                    val opts = runCatching { JSONObject(optionsJson) }.getOrNull()
                    val method = opts?.optString("method", "GET")?.uppercase(Locale.ROOT).orEmpty().ifBlank { "GET" }
                    val hdrBuilder = Headers.Builder()
                    var hasUserAgent = false
                    opts?.optJSONObject("headers")?.let { hdrObj ->
                        val keys = hdrObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val v = hdrObj.optString(k, "")
                            if (v.isNotBlank()) {
                                if (k.equals("User-Agent", ignoreCase = true)) hasUserAgent = true
                                hdrBuilder.add(k, v)
                            }
                        }
                    }
                    if (!hasUserAgent) {
                        hdrBuilder.add(
                            "User-Agent",
                            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36",
                        )
                    }
                    val reqBuilder = Request.Builder()
                        .url(safeUrl)
                        .headers(hdrBuilder.build())
                    if (method == "POST" || method == "PUT" || method == "PATCH") {
                        val bodyStr = opts?.optString("body", "").orEmpty()
                        reqBuilder.method(method, bodyStr.toRequestBody("application/json".toMediaTypeOrNull()))
                    } else {
                        reqBuilder.get()
                    }
                    httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                        val text = resp.body?.string().orEmpty().take(512 * 1024)
                        val finalUrl = resp.request.url.toString()
                        val respHeaders = JSONObject()
                        for (i in 0 until resp.headers.size) {
                            respHeaders.put(resp.headers.name(i), resp.headers.value(i))
                        }
                        dispatchFetchDone(
                            requestId = requestId,
                            ok = resp.isSuccessful,
                            status = resp.code,
                            finalUrl = finalUrl,
                            headersJson = respHeaders.toString(),
                            text = text,
                            error = null,
                        )
                    }
                }.onFailure { err ->
                    dispatchFetchDone(requestId, false, 0, safeUrl, "{}", "", err.message ?: "Network error")
                }
            }
        }

        private fun dispatchFetchDone(
            requestId: Int,
            ok: Boolean,
            status: Int,
            finalUrl: String,
            headersJson: String,
            text: String,
            error: String?,
        ) {
            val quotedUrl = JSONObject.quote(finalUrl)
            val quotedHeaders = JSONObject.quote(headersJson)
            val quotedText = JSONObject.quote(text)
            val quotedErr = if (error == null) "null" else JSONObject.quote(error)
            val js = "window.__onApertureFetchDone($requestId, $ok, $status, $quotedUrl, $quotedHeaders, $quotedText, $quotedErr);"
            webView.post {
                runCatching { webView.evaluateJavascript(js, null) }
            }
        }

        @JavascriptInterface
        fun submitResult(jsonResult: String) {
            onResult(jsonResult)
        }
    }

    companion object {
        private const val TAG = "NuvioJsRunner"
        private const val EXECUTION_TIMEOUT_MS = 7_500L

        internal fun parseJsResult(
            rawResultJson: String,
            providerId: String,
            providerName: String,
            json: Json,
        ): Pair<List<StreamSource>, String?> {
            val root = runCatching { json.parseToJsonElement(rawResultJson) as? JsonObject }.getOrNull()
                ?: return emptyList<StreamSource>() to "Invalid response from JS provider."
            val errMsg = (root["error"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            val streamsArr = root["streams"] as? JsonArray
                ?: return emptyList<StreamSource>() to errMsg

            val streams = mutableListOf<StreamSource>()
            for ((idx, el) in streamsArr.withIndex()) {
                val obj = el as? JsonObject ?: continue
                val rawUrl = ((obj["url"] as? JsonPrimitive)?.contentOrNull
                    ?: (obj["link"] as? JsonPrimitive)?.contentOrNull
                    ?: (obj["file"] as? JsonPrimitive)?.contentOrNull
                    ?: (obj["stream"] as? JsonPrimitive)?.contentOrNull)
                    ?.trim()
                    .orEmpty()
                val safeUrl = AddonValidator.validateStreamUrl(rawUrl) ?: continue
                val rawTitle = ((obj["title"] as? JsonPrimitive)?.contentOrNull
                    ?: (obj["name"] as? JsonPrimitive)?.contentOrNull
                    ?: (obj["quality"] as? JsonPrimitive)?.contentOrNull)
                    ?.trim()
                    .orEmpty()
                val qualityText = (obj["quality"] as? JsonPrimitive)?.contentOrNull?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?: rawTitle
                val resolution = Regex("""(2160|1080|720|480|360)p?""", RegexOption.IGNORE_CASE)
                    .find(qualityText)
                    ?.groupValues?.getOrNull(1)?.toIntOrNull()
                    ?: if (qualityText.contains("4k", ignoreCase = true)) 2160 else 1080
                val headers = (obj["headers"] as? JsonObject)?.entries
                    ?.mapNotNull { (k, v) ->
                        val valStr = (v as? JsonPrimitive)?.contentOrNull?.trim() ?: return@mapNotNull null
                        if (valStr.isEmpty()) null else k to valStr
                    }?.toMap().orEmpty()
                val format = when {
                    safeUrl.startsWith("magnet:", ignoreCase = true) -> "MAGNET"
                    safeUrl.contains(".m3u8", ignoreCase = true) -> "HLS"
                    safeUrl.contains(".mpd", ignoreCase = true) -> "DASH"
                    safeUrl.contains(".ism", ignoreCase = true) -> "SMOOTH"
                    safeUrl.contains(".mkv", ignoreCase = true) -> "MKV"
                    safeUrl.contains(".webm", ignoreCase = true) -> "WEBM"
                    safeUrl.contains(".ts", ignoreCase = true) -> "TS"
                    safeUrl.contains(".avi", ignoreCase = true) -> "AVI"
                    safeUrl.contains(".flv", ignoreCase = true) -> "FLV"
                    else -> "MP4"
                }
                streams.add(
                    StreamSource(
                        id = "${providerId}_$idx",
                        url = safeUrl,
                        qualityLabel = if (resolution > 0) "${resolution}p" else "Auto",
                        resolution = resolution,
                        format = format,
                        codec = rawTitle.take(80),
                        providerId = providerId,
                        providerName = providerName,
                        headers = headers,
                    ),
                )
            }
            return streams.distinctBy { it.url } to errMsg
        }
    }
}
