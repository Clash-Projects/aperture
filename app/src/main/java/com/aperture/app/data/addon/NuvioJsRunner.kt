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
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(9, TimeUnit.SECONDS)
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
        val url = AddonValidator.validateHttpsPublicUrl(provider.sourceUrl)
            ?: return@withContext Result.failure(
                IllegalArgumentException("${provider.name} has no valid HTTPS script URL."),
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
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): WebResourceResponse? {
                            val reqUrl = request?.url?.toString().orEmpty()
                            if (reqUrl.startsWith("https://sandbox.aperture.local")) return null
                            if (TrackerBlocker.isBlockedUrl(reqUrl) || AddonValidator.validateHttpsPublicUrl(reqUrl) == null) {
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
              window.__onApertureFetchDone = function(id, ok, status, text, err) {
                const entry = __pending[id];
                if (!entry) return;
                delete __pending[id];
                if (err) {
                  entry.reject(new Error(err));
                  return;
                }
                entry.resolve({
                  ok: ok,
                  status: status,
                  text: function() { return Promise.resolve(text || ""); },
                  json: function() {
                    try { return Promise.resolve(JSON.parse(text || "null")); }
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
              const __domParser = new DOMParser();
              function __wrapNodes(nodes) {
                const list = Array.from(nodes || []);
                const api = {
                  length: list.length,
                  eq: function(i) { return __wrapNodes(list[i] ? [list[i]] : []); },
                  first: function() { return __wrapNodes(list[0] ? [list[0]] : []); },
                  find: function(sel) {
                    const out = [];
                    list.forEach(function(el) {
                      if (el && el.querySelectorAll) out.push.apply(out, el.querySelectorAll(sel));
                    });
                    return __wrapNodes(out);
                  },
                  attr: function(name) { return list[0] && list[0].getAttribute ? (list[0].getAttribute(name) || "") : ""; },
                  text: function() { return list.map(function(el) { return el.textContent || ""; }).join(" ").trim(); },
                  html: function() { return list[0] ? (list[0].innerHTML || "") : ""; },
                  each: function(fn) { list.forEach(function(el, idx) { fn.call(el, idx, el); }); return api; },
                  map: function(fn) { return __wrapNodes(list.map(function(el, idx) { return fn.call(el, idx, el); })); },
                  get: function() { return list; }
                };
                return api;
              }
              const __cheerio = {
                load: function(html) {
                  const doc = __domParser.parseFromString(String(html || ""), "text/html");
                  const fn = function(sel) {
                    if (typeof sel === "string") return __wrapNodes(doc.querySelectorAll(sel));
                    if (sel && sel.nodeType) return __wrapNodes([sel]);
                    return __wrapNodes([]);
                  };
                  return fn;
                }
              };
              window.cheerio = __cheerio;
              window.exports = {};
              window.module = { exports: window.exports };
              window.require = function(mod) {
                if (String(mod).includes("cheerio")) return __cheerio;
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
                const streams = await fn($argId, $argType, $season, $episode);
                window.ApertureBridge.submitResult(JSON.stringify({ streams: Array.isArray(streams) ? streams : [] }));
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
                val safeUrl = AddonValidator.validateHttpsPublicUrl(rawUrl)
                if (safeUrl == null || TrackerBlocker.isBlockedUrl(safeUrl)) {
                    dispatchFetchDone(requestId, false, 403, "", "Blocked or non-HTTPS URL")
                    return@launch
                }
                runCatching {
                    val opts = runCatching { JSONObject(optionsJson) }.getOrNull()
                    val method = opts?.optString("method", "GET")?.uppercase(Locale.ROOT).orEmpty().ifBlank { "GET" }
                    val hdrBuilder = Headers.Builder()
                    opts?.optJSONObject("headers")?.let { hdrObj ->
                        val keys = hdrObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val v = hdrObj.optString(k, "")
                            if (v.isNotBlank()) hdrBuilder.add(k, v)
                        }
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
                        dispatchFetchDone(requestId, resp.isSuccessful, resp.code, text, null)
                    }
                }.onFailure { err ->
                    dispatchFetchDone(requestId, false, 0, "", err.message ?: "Network error")
                }
            }
        }

        private fun dispatchFetchDone(
            requestId: Int,
            ok: Boolean,
            status: Int,
            text: String,
            error: String?,
        ) {
            val quotedText = JSONObject.quote(text)
            val quotedErr = if (error == null) "null" else JSONObject.quote(error)
            val js = "window.__onApertureFetchDone($requestId, $ok, $status, $quotedText, $quotedErr);"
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
        private const val EXECUTION_TIMEOUT_MS = 12_000L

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
                val rawUrl = (obj["url"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                val safeUrl = AddonValidator.validateHttpsPublicUrl(rawUrl) ?: continue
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
                    safeUrl.contains(".m3u8", ignoreCase = true) -> "HLS"
                    safeUrl.contains(".mpd", ignoreCase = true) -> "DASH"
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
