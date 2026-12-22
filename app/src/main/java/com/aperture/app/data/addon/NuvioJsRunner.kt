package com.aperture.app.data.addon

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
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
import com.aperture.app.domain.model.SubtitleTrack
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
import kotlinx.serialization.json.contentOrNull
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Evaluates user-installed declarative JavaScript plugins inside an isolated,
 * tracker-blocked WebView JS sandbox backed by OkHttp + Kotlin crypto/storage bridges.
 *
 * Supports multiple open plugin contracts without shipping any hardcoded scraping
 * APIs, repos, keys, or built-in provider scripts:
 *  - Nuvio (`getStreams(id, type, season, episode)`)
 *  - Zangetsu JS (`getInfo`, `search`, `getDetail`, `getEpisodes`, `getVideoSources` + `extractVideo`)
 *  - Sora (`searchResults`, `extractDetails`, `extractEpisodes`/`extractChapters`, `extractStreamUrl`)
 *  - Seanime (`search`, `findEpisodes`/`findChapters`, `findChapterPages`, `findEpisodeServer`)
 *  - LNReader CommonJS (`popularNovels`, `searchNovels`, `parseNovel`, `parsePage`, `parseChapter`)
 *
 * No `.dex` / `.jar` / `.so` native or bytecode execution occurs.
 */
@Singleton
class NuvioJsRunner @Inject constructor(
    @ApplicationContext private val context: Context,
    baseOkHttpClient: OkHttpClient,
    private val json: Json,
    private val appLogger: AppLogger,
    private val scriptStore: AddonScriptStore,
) {
    private val httpClient: OkHttpClient = baseOkHttpClient.newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val scriptCache = ConcurrentHashMap<String, String>()
    private val bridgeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pluginPrefs: SharedPreferences by lazy {
        context.getSharedPreferences("aperture_js_plugin_storage", Context.MODE_PRIVATE)
    }

    suspend fun resolveProviderStreams(
        manifest: AddonManifest,
        provider: AddonProviderEntry,
        subjectId: String,
        season: Int,
        episode: Int,
        title: String,
        timeoutMs: Long = DEFAULT_EXECUTION_TIMEOUT_MS,
        settings: Map<String, String> = emptyMap(),
    ): ProviderResolutionResult {
        val providerLabel = "${manifest.resolvedEcosystem.displayName} • ${provider.name}"
        val scriptCode = loadProviderScript(manifest.id, provider).getOrElse { err ->
            return ProviderResolutionResult(
                providerId = "${manifest.id}:${provider.id}",
                providerName = providerLabel,
                streams = emptyList(),
                subtitles = emptyList(),
                error = err.message ?: "Could not load ${provider.name} script",
                failureReason = ProviderFailureReason.NETWORK_ERROR,
            )
        }

        val extractorMap = loadExtractorScripts(manifest)
        val isSeries = season > 0 && episode > 0
        val cleanId = subjectId.removePrefix("tmdb:").removePrefix("anilist:").trim()
        val mediaType = if (isSeries) "tv" else "movie"
        val effectiveFormat = provider.scriptFormat.ifBlank {
            AddonManifestParser.detectJsScriptFormat(scriptCode, manifest.ecosystem)
        }

        val invocationJson = buildStreamInvocationJson(
            scriptFormat = effectiveFormat,
            tmdbOrImdbId = cleanId.ifBlank { title },
            mediaType = mediaType,
            season = season.coerceAtLeast(1),
            episode = episode.coerceAtLeast(1),
            title = title,
            subjectId = subjectId,
        )

        val rawResultJson = evaluateInSandbox(
            addonId = manifest.id,
            providerId = provider.id,
            scriptCode = scriptCode,
            extractorScriptsByHost = extractorMap,
            invocationJson = invocationJson,
            pluginSettings = settings,
            timeoutMs = timeoutMs,
        )

        if (rawResultJson == null) {
            return ProviderResolutionResult(
                providerId = "${manifest.id}:${provider.id}",
                providerName = providerLabel,
                streams = emptyList(),
                subtitles = emptyList(),
                error = "${provider.name} timed out after ${timeoutMs / 1000}s",
                failureReason = ProviderFailureReason.TIMED_OUT,
            )
        }

        val (streams, errorMsg) = parseJsResult(
            rawResultJson = rawResultJson,
            providerId = "${manifest.id}:${provider.id}",
            providerName = providerLabel,
            json = json,
        )
        val subtitles = parseJsSubtitles(
            rawResultJson = rawResultJson,
            providerId = "${manifest.id}:${provider.id}",
            json = json,
        )

        val hasOnlyMagnets = streams.isNotEmpty() && streams.all { it.format.equals("MAGNET", ignoreCase = true) }
        val reason = when {
            streams.isNotEmpty() && !hasOnlyMagnets -> ProviderFailureReason.NONE
            hasOnlyMagnets -> ProviderFailureReason.TORRENT_ONLY
            errorMsg != null -> ProviderFailureReason.NETWORK_ERROR
            else -> ProviderFailureReason.NO_STREAMS
        }

        return ProviderResolutionResult(
            providerId = "${manifest.id}:${provider.id}",
            providerName = providerLabel,
            streams = streams,
            subtitles = subtitles,
            error = if (streams.isNotEmpty()) null else (errorMsg ?: "No streams found on ${provider.name}"),
            failureReason = reason,
        )
    }

    /**
     * Generic method caller for reading/catalog JS contracts (LNReader `popularNovels`,
     * `searchNovels`, `parseNovel`, `parseChapter`; Sora `extractChapters`; Seanime `findChapters`
     * / `findChapterPages`; Zangetsu `getHomePage`, `search`, `getDetail`).
     */
    suspend fun invokePluginMethod(
        manifest: AddonManifest,
        provider: AddonProviderEntry,
        methodName: String,
        argsJsonArray: String = "[]",
        settings: Map<String, String> = emptyMap(),
        timeoutMs: Long = DEFAULT_EXECUTION_TIMEOUT_MS,
    ): Result<String> {
        val scriptCode = loadProviderScript(manifest.id, provider).getOrElse {
            return Result.failure(it)
        }
        val extractorMap = loadExtractorScripts(manifest)
        val invocationJson = JSONObject().apply {
            put("mode", "call")
            put("method", methodName)
            put("args", runCatching { org.json.JSONArray(argsJsonArray) }.getOrDefault(org.json.JSONArray()))
        }.toString()

        val raw = evaluateInSandbox(
            addonId = manifest.id,
            providerId = provider.id,
            scriptCode = scriptCode,
            extractorScriptsByHost = extractorMap,
            invocationJson = invocationJson,
            pluginSettings = settings,
            timeoutMs = timeoutMs,
        ) ?: return Result.failure(IllegalStateException("${provider.name}.$methodName() timed out"))

        val err = runCatching {
            val obj = json.parseToJsonElement(raw) as? JsonObject
            (obj?.get("error") as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        }.getOrNull()
        if (err != null) {
            return Result.failure(IllegalStateException(err))
        }
        return Result.success(raw)
    }

    private suspend fun loadProviderScript(
        addonId: String,
        provider: AddonProviderEntry,
    ): Result<String> = withContext(Dispatchers.IO) {
        if (provider.inlineScript.isNotBlank()) {
            return@withContext Result.success(provider.inlineScript)
        }
        scriptStore.readScript(addonId, provider.id)?.takeIf { it.isNotBlank() }?.let {
            return@withContext Result.success(it)
        }
        val url = AddonValidator.validateAddonEndpointUrl(provider.sourceUrl)
            ?: return@withContext Result.failure(
                IllegalArgumentException("${provider.name} has no valid script URL."),
            )

        downloadScriptWithCache(url, provider.name).onSuccess { code ->
            runCatching { scriptStore.saveScript(addonId, provider.id, code) }
        }
    }

    private suspend fun loadExtractorScripts(manifest: AddonManifest): Map<String, String> =
        withContext(Dispatchers.IO) {
            if (manifest.extractors.isEmpty()) return@withContext emptyMap()
            val map = LinkedHashMap<String, String>()
            for (ext in manifest.extractors.take(MAX_EXTRACTORS_PER_ADDON)) {
                val code = ext.inlineScript.takeIf { it.isNotBlank() }
                    ?: scriptStore.readExtractorScript(manifest.id, ext.id)?.takeIf { it.isNotBlank() }
                    ?: ext.sourceUrl.takeIf { it.isNotBlank() }?.let { url ->
                        AddonValidator.validateAddonEndpointUrl(url)?.let { safeUrl ->
                            downloadScriptWithCache(safeUrl, ext.name).getOrNull()?.also { fetched ->
                                runCatching { scriptStore.saveExtractorScript(manifest.id, ext.id, fetched) }
                            }
                        }
                    }
                if (code.isNullOrBlank()) continue
                for (host in ext.hosts) {
                    val norm = host.trim().lowercase(Locale.ROOT).trimEnd('.')
                    if (norm.isNotEmpty()) map[norm] = code
                }
            }
            map
        }

    private fun downloadScriptWithCache(url: String, label: String): Result<String> {
        scriptCache[url]?.let { cached -> return Result.success(cached) }
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/javascript, text/javascript, text/plain, */*")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@runCatching Result.failure<String>(
                        IllegalStateException("HTTP ${resp.code} loading $label"),
                    )
                }
                val text = resp.body?.string().orEmpty()
                if (text.isBlank() || text.length > AddonValidator.MAX_INLINE_SCRIPT_CHARS) {
                    return@runCatching Result.failure<String>(
                        IllegalArgumentException("Empty or oversized script from $label"),
                    )
                }
                if (scriptCache.size >= MAX_SCRIPT_CACHE_ENTRIES) {
                    scriptCache.clear()
                }
                scriptCache[url] = text
                Result.success(text)
            }
        }.getOrElse { err ->
            appLogger.w(TAG, "Failed downloading JS script '$label': ${err.javaClass.simpleName}")
            Result.failure(err)
        }
    }

    private fun buildStreamInvocationJson(
        scriptFormat: String,
        tmdbOrImdbId: String,
        mediaType: String,
        season: Int,
        episode: Int,
        title: String,
        subjectId: String,
    ): String = JSONObject().apply {
        put("mode", "streams")
        put("format", scriptFormat)
        put("id", tmdbOrImdbId)
        put("subjectId", subjectId)
        put("mediaType", mediaType)
        put("season", season)
        put("episode", episode)
        put("title", title)
    }.toString()

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun evaluateInSandbox(
        addonId: String,
        providerId: String,
        scriptCode: String,
        extractorScriptsByHost: Map<String, String>,
        invocationJson: String,
        pluginSettings: Map<String, String>,
        timeoutMs: Long,
    ): String? {
        val deferred = CompletableDeferred<String?>()
        val htmlPayload = buildSandboxHtml(
            scriptCode = scriptCode,
            invocationJson = invocationJson,
            settingsJson = JSONObject(pluginSettings).toString(),
            extractorHostsJson = JSONObject().apply {
                extractorScriptsByHost.forEach { (k, v) -> put(k, v) }
            }.toString(),
        )

        var webView: WebView? = null
        return try {
            withContext(Dispatchers.Main) {
                val wv = WebView(context).apply {
                    this.settings.javaScriptEnabled = true
                    this.settings.allowFileAccess = false
                    this.settings.allowContentAccess = false
                    this.settings.domStorageEnabled = false
                    this.settings.databaseEnabled = false
                    this.settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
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
                    storagePrefix = "${addonId}::${providerId}::",
                    prefs = pluginPrefs,
                    appLogger = appLogger,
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

            withTimeoutOrNull(timeoutMs) {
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
        invocationJson: String,
        settingsJson: String,
        extractorHostsJson: String,
    ): String {
        val escapedCode = scriptCode.replace("</script>", "<\\/script>", ignoreCase = true)
        val escapedInvocation = invocationJson.replace("</script>", "<\\/script>", ignoreCase = true)
        val escapedSettings = settingsJson.replace("</script>", "<\\/script>", ignoreCase = true)
        val escapedExtractors = extractorHostsJson.replace("</script>", "<\\/script>", ignoreCase = true)

        return """
            <!DOCTYPE html>
            <html><head><meta charset="utf-8"><script>
            (function() {
              const __pending = {};
              let __nextId = 1;
              const __settings = $escapedSettings;
              const __extractorsByHost = $escapedExtractors;

              window.__onApertureFetchDone = function(id, ok, status, statusText, finalUrl, headersJson, text, base64Body, err) {
                const entry = __pending[id];
                if (!entry) return;
                delete __pending[id];
                if (err) { entry.reject(new Error(err)); return; }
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
                const b64Str = base64Body || "";
                entry.resolve({
                  ok: ok,
                  status: status,
                  statusText: statusText || "",
                  url: finalUrl || "",
                  redirected: Boolean(finalUrl),
                  headers: headersApi,
                  text: function() { return Promise.resolve(rawStr); },
                  json: function() {
                    try { return Promise.resolve(JSON.parse(rawStr || "null")); }
                    catch (e) { return Promise.reject(e); }
                  },
                  arrayBuffer: function() {
                    try {
                      const bin = atob(b64Str || "");
                      const buf = new Uint8Array(bin.length);
                      for (let i = 0; i < bin.length; i++) buf[i] = bin.charCodeAt(i);
                      return Promise.resolve(buf.buffer);
                    } catch (e) {
                      return Promise.reject(e);
                    }
                  }
                });
              };

              window.fetch = function(url, options) {
                return new Promise(function(resolve, reject) {
                  const id = __nextId++;
                  __pending[id] = { resolve: resolve, reject: reject };
                  try {
                    const opts = options || {};
                    if (opts.signal && opts.signal.aborted) {
                      delete __pending[id];
                      reject(new Error("AbortError"));
                      return;
                    }
                    window.ApertureBridge.fetchAsync(id, String(url || ""), JSON.stringify(opts));
                  } catch (e) {
                    delete __pending[id];
                    reject(e);
                  }
                });
              };

              window.fetchv2 = function(url, headers, method, body) {
                return window.fetch(url, { method: method || "GET", headers: headers || {}, body: body });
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

              if (typeof window.console === "undefined") window.console = {};
              const __origLog = window.console.log || function(){};
              window.console.log = function() {
                try { window.ApertureBridge.log("I", Array.from(arguments).map(String).join(" ").slice(0, 400)); } catch (_) {}
                try { __origLog.apply(window.console, arguments); } catch (_) {}
              };
              window.console.warn = function() {
                try { window.ApertureBridge.log("W", Array.from(arguments).map(String).join(" ").slice(0, 400)); } catch (_) {}
              };
              window.console.error = function() {
                try { window.ApertureBridge.log("E", Array.from(arguments).map(String).join(" ").slice(0, 400)); } catch (_) {}
              };

              if (typeof window.AbortController === "undefined") {
                window.AbortController = function() {
                  this.signal = { aborted: false, listeners: [], addEventListener: function(t, fn){ if (t === "abort") this.listeners.push(fn); } };
                  this.abort = function() { this.signal.aborted = true; this.signal.listeners.forEach(function(fn){ try { fn(); } catch(_){} }); };
                };
              }

              const __storage = {
                get: function(k) { return window.ApertureBridge.storageGet(String(k || "")); },
                set: function(k, v) { window.ApertureBridge.storageSet(String(k || ""), String(v === undefined || v === null ? "" : v)); },
                delete: function(k) { window.ApertureBridge.storageDelete(String(k || "")); },
                getItem: function(k) { return window.ApertureBridge.storageGet(String(k || "")); },
                setItem: function(k, v) { window.ApertureBridge.storageSet(String(k || ""), String(v === undefined || v === null ? "" : v)); },
                removeItem: function(k) { window.ApertureBridge.storageDelete(String(k || "")); }
              };
              window.storage = __storage;
              window.getSettings = function() { return __settings; };
              window.USER_SETTINGS = __settings;

              function __strToHex(str) { return window.ApertureBridge.utf8ToHex(String(str || "")); }
              function __hexToStr(hex) { return window.ApertureBridge.hexToUtf8(String(hex || "")); }
              const __cryptoJs = {
                enc: {
                  Utf8: {
                    parse: function(s) { return { __hex: __strToHex(s) }; },
                    stringify: function(w) { return __hexToStr((w && w.__hex) || String(w || "")); }
                  },
                  Hex: {
                    parse: function(h) { return { __hex: String(h || "") }; },
                    stringify: function(w) { return (w && w.__hex) || String(w || ""); }
                  },
                  Base64: {
                    parse: function(b) { return { __hex: window.ApertureBridge.base64ToHex(String(b || "")) }; },
                    stringify: function(w) { return window.ApertureBridge.hexToBase64((w && w.__hex) || String(w || "")); }
                  }
                },
                MD5: function(m) { return { __hex: window.ApertureBridge.digestHex("MD5", m && m.__hex ? m.__hex : __strToHex(m)), toString: function(){ return this.__hex; } }; },
                SHA1: function(m) { return { __hex: window.ApertureBridge.digestHex("SHA-1", m && m.__hex ? m.__hex : __strToHex(m)), toString: function(){ return this.__hex; } }; },
                SHA256: function(m) { return { __hex: window.ApertureBridge.digestHex("SHA-256", m && m.__hex ? m.__hex : __strToHex(m)), toString: function(){ return this.__hex; } }; },
                SHA512: function(m) { return { __hex: window.ApertureBridge.digestHex("SHA-512", m && m.__hex ? m.__hex : __strToHex(m)), toString: function(){ return this.__hex; } }; },
                HmacSHA256: function(m, k) {
                  return { __hex: window.ApertureBridge.hmacHex("HmacSHA256", k && k.__hex ? k.__hex : __strToHex(k), m && m.__hex ? m.__hex : __strToHex(m)), toString: function(){ return this.__hex; } };
                },
                AES: {
                  encrypt: function(msg, key, cfg) {
                    const c = cfg || {};
                    const mode = String(c.mode || "CBC").toUpperCase();
                    const ivHex = (c.iv && c.iv.__hex) || "";
                    const keyHex = (key && key.__hex) || __strToHex(key);
                    const dataHex = (msg && msg.__hex) || __strToHex(msg);
                    const outHex = window.ApertureBridge.aesEncryptHex(mode, keyHex, ivHex, dataHex);
                    return { ciphertext: { __hex: outHex }, toString: function(){ return window.ApertureBridge.hexToBase64(outHex); } };
                  },
                  decrypt: function(cipher, key, cfg) {
                    const c = cfg || {};
                    const mode = String(c.mode || "CBC").toUpperCase();
                    const ivHex = (c.iv && c.iv.__hex) || "";
                    const keyHex = (key && key.__hex) || __strToHex(key);
                    const dataHex = (cipher && cipher.ciphertext && cipher.ciphertext.__hex)
                      ? cipher.ciphertext.__hex
                      : ((cipher && cipher.__hex) || window.ApertureBridge.base64ToHex(String(cipher || "")));
                    const outHex = window.ApertureBridge.aesDecryptHex(mode, keyHex, ivHex, dataHex);
                    return { __hex: outHex, toString: function(enc){ return enc === __cryptoJs.enc.Hex ? outHex : __hexToStr(outHex); } };
                  }
                }
              };
              window.CryptoJS = __cryptoJs;

              if (typeof window.Buffer === "undefined") {
                window.Buffer = {
                  from: function(input, enc) {
                    const str = String(input || "");
                    const e = String(enc || "utf8").toLowerCase();
                    let utf8 = str;
                    if (e === "base64" || e === "base64url") {
                      const b64 = str.replace(/-/g, "+").replace(/_/g, "/");
                      try { utf8 = decodeURIComponent(escape(atob(b64))); } catch (_) { try { utf8 = atob(b64); } catch (__) { utf8 = str; } }
                    } else if (e === "hex") {
                      utf8 = __hexToStr(str);
                    }
                    return {
                      toString: function(outEnc) {
                        const o = String(outEnc || "utf8").toLowerCase();
                        if (o === "base64") {
                          try { return btoa(unescape(encodeURIComponent(utf8))); } catch (_) { return btoa(utf8); }
                        }
                        if (o === "hex") return __strToHex(utf8);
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
                  parent: function() { return __wrapNodes(list.map(function(el) { return el && el.parentElement; })); },
                  next: function() { return __wrapNodes(list.map(function(el) { return el && el.nextElementSibling; })); },
                  prev: function() { return __wrapNodes(list.map(function(el) { return el && el.previousElementSibling; })); },
                  find: function(sel) {
                    const out = [];
                    list.forEach(function(el) {
                      if (el && el.querySelectorAll) out.push.apply(out, el.querySelectorAll(sel));
                    });
                    return __wrapNodes(out);
                  },
                  filter: function(sel) {
                    if (typeof sel === "function") return __wrapNodes(list.filter(function(el, i) { return sel.call(el, i, el); }));
                    return __wrapNodes(list.filter(function(el) { return el && el.matches && el.matches(sel); }));
                  },
                  attr: function(name) { return list[0] && list[0].getAttribute ? (list[0].getAttribute(name) || "") : ""; },
                  text: function() { return list.map(function(el) { return el.textContent || ""; }).join(" ").trim(); },
                  html: function() { return list[0] ? (list[0].innerHTML || "") : ""; },
                  remove: function() { list.forEach(function(el){ if (el && el.remove) el.remove(); }); return api; },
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
                  fn.html = function() { return doc.body ? doc.body.innerHTML : ""; };
                  return fn;
                }
              };
              window.cheerio = __cheerio;
              window.absUrl = function(base, rel) {
                try { return new URL(String(rel || ""), String(base || "")).href; } catch (_) { return String(rel || ""); }
              };
              window.htmlText = function(html) {
                const doc = __domParser.parseFromString(String(html || ""), "text/html");
                return (doc.body && doc.body.textContent) || "";
              };
              window.extractVideo = async function(embedUrl, opts) {
                try {
                  const u = new URL(String(embedUrl || ""));
                  const host = u.hostname.toLowerCase();
                  let matchedCode = null;
                  Object.keys(__extractorsByHost).forEach(function(h) {
                    if (!matchedCode && (host === h || host.endsWith("." + h))) {
                      matchedCode = __extractorsByHost[h];
                    }
                  });
                  if (!matchedCode) return [];
                  const mod = { exports: {} };
                  const fn = new Function("module", "exports", "fetch", "cheerio", "CryptoJS", matchedCode + "\nreturn (module.exports && module.exports.extract) || (typeof extract === 'function' ? extract : null);");
                  const extractFn = fn(mod, mod.exports, window.fetch, __cheerio, __cryptoJs);
                  if (typeof extractFn !== "function") return [];
                  const out = await extractFn(String(embedUrl || ""), opts || {});
                  return Array.isArray(out) ? out : [];
                } catch (_) {
                  return [];
                }
              };

              window.exports = {};
              window.module = { exports: window.exports };
              window.require = function(mod) {
                const m = String(mod || "").toLowerCase();
                if (m.includes("cheerio")) return __cheerio;
                if (m.includes("axios")) return window.axios;
                if (m.includes("crypto")) return __cryptoJs;
                if (m === "urlencode") return { encode: encodeURIComponent, decode: decodeURIComponent };
                if (m === "@libs/fetch") return {
                  fetchApi: window.fetch,
                  fetchText: async function(u, o) { const r = await window.fetch(u, o); return r.text(); }
                };
                if (m === "@libs/storage") return { storage: __storage, localStorage: __storage, sessionStorage: __storage };
                if (m === "@libs/isabsoluteurl") return { isUrlAbsolute: function(u) { return /^https?:\/\//i.test(String(u || "")); } };
                if (m === "@libs/novelstatus") return { NovelStatus: { Ongoing: "Ongoing", Completed: "Completed", Hiatus: "On Hiatus", Cancelled: "Cancelled", Licensed: "Licensed", Unknown: "Unknown" } };
                if (m === "@libs/utils") return {
                  utf8ToBytes: function(s) { return new TextEncoder().encode(String(s || "")); },
                  bytesToUtf8: function(b) { return new TextDecoder().decode(b); }
                };
                return {};
              };
            })();
            </script></head><body>
            <script>
            (async function() {
              try {
                const __inv = $escapedInvocation;
                const module = window.module;
                const exports = window.exports;
                const require = window.require;
                const cheerio = window.cheerio;
                const CryptoJS = window.CryptoJS;
                $escapedCode

                const extObj = (module && module.exports && (module.exports.default || module.exports)) || exports || {};
                if (__inv.mode === "call") {
                  const target = (typeof extObj[__inv.method] === "function")
                    ? extObj[__inv.method].bind(extObj)
                    : (typeof window[__inv.method] === "function" ? window[__inv.method] : null);
                  if (!target) {
                    window.ApertureBridge.submitResult(JSON.stringify({ error: "Method " + __inv.method + " not found in plugin." }));
                    return;
                  }
                  const res = await target.apply(extObj, __inv.args || []);
                  window.ApertureBridge.submitResult(JSON.stringify({ data: res }));
                  return;
                }

                // Stream resolution dispatch across Nuvio / Zangetsu / Sora / Seanime contracts
                let rawResult = null;
                if (typeof extObj.getStreams === "function") {
                  rawResult = await extObj.getStreams(__inv.id, __inv.mediaType, __inv.season, __inv.episode);
                } else if (typeof getStreams === "function") {
                  rawResult = await getStreams(__inv.id, __inv.mediaType, __inv.season, __inv.episode);
                } else if (typeof extObj.getVideoSources === "function") {
                  rawResult = await extObj.getVideoSources(__inv.subjectId || __inv.id, { fast: true });
                } else if (typeof getVideoSources === "function") {
                  rawResult = await getVideoSources(__inv.subjectId || __inv.id, { fast: true });
                } else if (typeof extObj.extractStreamUrl === "function") {
                  rawResult = await extObj.extractStreamUrl(__inv.subjectId || __inv.id);
                } else if (typeof extractStreamUrl === "function") {
                  rawResult = await extractStreamUrl(__inv.subjectId || __inv.id);
                } else if (typeof extObj.findEpisodeServer === "function") {
                  rawResult = await extObj.findEpisodeServer({ id: __inv.subjectId || __inv.id, number: __inv.episode, title: __inv.title }, "default");
                } else if (typeof module.exports === "function") {
                  rawResult = await module.exports(__inv.id, __inv.mediaType, __inv.season, __inv.episode);
                } else {
                  window.ApertureBridge.submitResult(JSON.stringify({ error: "No supported stream export found (expected getStreams, getVideoSources, extractStreamUrl, or findEpisodeServer)." }));
                  return;
                }

                let resolvedStreams = [];
                let resolvedSubtitles = [];
                if (typeof rawResult === "string") {
                  resolvedStreams = [{ url: rawResult, quality: "Auto" }];
                } else if (Array.isArray(rawResult)) {
                  resolvedStreams = rawResult;
                } else if (rawResult && typeof rawResult === "object") {
                  if (Array.isArray(rawResult.streams)) resolvedStreams = rawResult.streams;
                  else if (Array.isArray(rawResult.videoSources)) {
                    resolvedStreams = rawResult.videoSources.map(function(vs) {
                      return Object.assign({ headers: rawResult.headers || {} }, vs);
                    });
                  } else if (rawResult.stream) {
                    resolvedStreams = [{ url: rawResult.stream, quality: "Auto", headers: rawResult.headers || {} }];
                  }
                  if (Array.isArray(rawResult.subtitles)) resolvedSubtitles = rawResult.subtitles;
                }
                window.ApertureBridge.submitResult(JSON.stringify({ streams: resolvedStreams, subtitles: resolvedSubtitles }));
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
        private val storagePrefix: String,
        private val prefs: SharedPreferences,
        private val appLogger: AppLogger,
        private val onResult: (String) -> Unit,
    ) {
        @JavascriptInterface
        fun fetchAsync(requestId: Int, rawUrl: String, optionsJson: String) {
            scope.launch {
                val safeUrl = AddonValidator.validateAddonEndpointUrl(rawUrl)
                if (safeUrl == null || TrackerBlocker.isBlockedUrl(safeUrl)) {
                    dispatchFetchDone(requestId, false, 403, "Forbidden", safeUrl.orEmpty(), "{}", "", "", "Blocked or invalid URL")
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
                        val contentType = opts?.optJSONObject("headers")?.optString("Content-Type", "")
                            ?.takeIf { it.isNotBlank() } ?: "application/json"
                        reqBuilder.method(method, bodyStr.toRequestBody(contentType.toMediaTypeOrNull()))
                    } else {
                        reqBuilder.get()
                    }
                    httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                        val rawBytes = resp.body?.bytes() ?: ByteArray(0)
                        val cappedBytes = if (rawBytes.size > MAX_FETCH_BYTES) {
                            rawBytes.copyOf(MAX_FETCH_BYTES)
                        } else {
                            rawBytes
                        }
                        val text = cappedBytes.toString(Charsets.UTF_8)
                        val b64 = Base64.getEncoder().encodeToString(cappedBytes)
                        val finalUrl = resp.request.url.toString()
                        val respHeaders = JSONObject()
                        for (i in 0 until resp.headers.size) {
                            respHeaders.put(resp.headers.name(i), resp.headers.value(i))
                        }
                        dispatchFetchDone(
                            requestId = requestId,
                            ok = resp.isSuccessful,
                            status = resp.code,
                            statusText = resp.message,
                            finalUrl = finalUrl,
                            headersJson = respHeaders.toString(),
                            text = text,
                            base64Body = b64,
                            error = null,
                        )
                    }
                }.onFailure { err ->
                    dispatchFetchDone(requestId, false, 0, "", safeUrl, "{}", "", "", err.message ?: "Network error")
                }
            }
        }

        private fun dispatchFetchDone(
            requestId: Int,
            ok: Boolean,
            status: Int,
            statusText: String,
            finalUrl: String,
            headersJson: String,
            text: String,
            base64Body: String,
            error: String?,
        ) {
            val js = "window.__onApertureFetchDone($requestId, $ok, $status, ${JSONObject.quote(statusText)}, ${JSONObject.quote(finalUrl)}, ${JSONObject.quote(headersJson)}, ${JSONObject.quote(text)}, ${JSONObject.quote(base64Body)}, ${if (error == null) "null" else JSONObject.quote(error)});"
            webView.post {
                runCatching { webView.evaluateJavascript(js, null) }
            }
        }

        @JavascriptInterface
        fun log(level: String, message: String) {
            val clean = message.take(400)
            when (level) {
                "E" -> appLogger.w(TAG, "[JS] $clean")
                "W" -> appLogger.w(TAG, "[JS] $clean")
                else -> appLogger.i(TAG, "[JS] $clean")
            }
        }

        @JavascriptInterface
        fun storageGet(key: String): String =
            prefs.getString("$storagePrefix${key.take(128)}", "").orEmpty()

        @JavascriptInterface
        fun storageSet(key: String, value: String) {
            prefs.edit().putString("$storagePrefix${key.take(128)}", value.take(8192)).apply()
        }

        @JavascriptInterface
        fun storageDelete(key: String) {
            prefs.edit().remove("$storagePrefix${key.take(128)}").apply()
        }

        @JavascriptInterface
        fun utf8ToHex(str: String): String =
            str.toByteArray(Charsets.UTF_8).toHex()

        @JavascriptInterface
        fun hexToUtf8(hex: String): String =
            runCatching { hex.hexToBytes().toString(Charsets.UTF_8) }.getOrDefault("")

        @JavascriptInterface
        fun base64ToHex(b64: String): String =
            runCatching { Base64.getDecoder().decode(b64).toHex() }.getOrDefault("")

        @JavascriptInterface
        fun hexToBase64(hex: String): String =
            runCatching { Base64.getEncoder().encodeToString(hex.hexToBytes()) }.getOrDefault("")

        @JavascriptInterface
        fun digestHex(algorithm: String, hexData: String): String = runCatching {
            val algo = when (algorithm.uppercase(Locale.ROOT).replace("-", "")) {
                "MD5" -> "MD5"
                "SHA1" -> "SHA-1"
                "SHA384" -> "SHA-384"
                "SHA512" -> "SHA-512"
                else -> "SHA-256"
            }
            MessageDigest.getInstance(algo).digest(hexData.hexToBytes()).toHex()
        }.getOrDefault("")

        @JavascriptInterface
        fun hmacHex(algorithm: String, keyHex: String, dataHex: String): String = runCatching {
            val algo = if (algorithm.isBlank()) "HmacSHA256" else algorithm
            val mac = Mac.getInstance(algo)
            mac.init(SecretKeySpec(keyHex.hexToBytes(), algo))
            mac.doFinal(dataHex.hexToBytes()).toHex()
        }.getOrDefault("")

        @JavascriptInterface
        fun randomHex(byteCount: Int): String {
            val n = byteCount.coerceIn(1, 256)
            val buf = ByteArray(n)
            SecureRandom().nextBytes(buf)
            return buf.toHex()
        }

        @JavascriptInterface
        fun pbkdf2Hex(password: String, saltHex: String, iterations: Int, keyBits: Int): String = runCatching {
            val spec = PBEKeySpec(
                password.toCharArray(),
                saltHex.hexToBytes(),
                iterations.coerceIn(1, 200_000),
                keyBits.coerceIn(64, 512),
            )
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded.toHex()
        }.getOrDefault("")

        @JavascriptInterface
        fun aesEncryptHex(mode: String, keyHex: String, ivHex: String, dataHex: String): String = runCatching {
            val cipher = buildAesCipher(mode, keyHex.hexToBytes(), ivHex.hexToBytes(), Cipher.ENCRYPT_MODE)
            cipher.doFinal(dataHex.hexToBytes()).toHex()
        }.getOrDefault("")

        @JavascriptInterface
        fun aesDecryptHex(mode: String, keyHex: String, ivHex: String, dataHex: String): String = runCatching {
            val cipher = buildAesCipher(mode, keyHex.hexToBytes(), ivHex.hexToBytes(), Cipher.DECRYPT_MODE)
            cipher.doFinal(dataHex.hexToBytes()).toHex()
        }.getOrDefault("")

        @JavascriptInterface
        fun submitResult(jsonResult: String) {
            onResult(jsonResult)
        }

        private fun buildAesCipher(mode: String, keyBytes: ByteArray, ivBytes: ByteArray, opMode: Int): Cipher {
            val upper = mode.uppercase(Locale.ROOT)
            val keySpec = SecretKeySpec(keyBytes, "AES")
            val iv = if (ivBytes.isNotEmpty()) ivBytes else ByteArray(16)
            return when {
                upper.contains("GCM") -> Cipher.getInstance("AES/GCM/NoPadding").apply {
                    init(opMode, keySpec, GCMParameterSpec(128, iv))
                }
                upper.contains("CTR") -> Cipher.getInstance("AES/CTR/NoPadding").apply {
                    init(opMode, keySpec, IvParameterSpec(iv))
                }
                upper.contains("ECB") -> Cipher.getInstance("AES/ECB/PKCS5Padding").apply {
                    init(opMode, keySpec)
                }
                else -> Cipher.getInstance("AES/CBC/PKCS5Padding").apply {
                    init(opMode, keySpec, IvParameterSpec(iv))
                }
            }
        }

        private fun ByteArray.toHex(): String =
            joinToString("") { "%02x".format(it) }

        private fun String.hexToBytes(): ByteArray {
            val clean = replace(Regex("[^0-9a-fA-F]"), "")
            val even = if (clean.length % 2 != 0) "0$clean" else clean
            val out = ByteArray(even.length / 2)
            var i = 0
            while (i < even.length) {
                out[i / 2] = even.substring(i, i + 2).toInt(16).toByte()
                i += 2
            }
            return out
        }
    }

    companion object {
        private const val TAG = "NuvioJsRunner"
        const val DEFAULT_EXECUTION_TIMEOUT_MS = 12_000L
        const val FAST_EXECUTION_TIMEOUT_MS = 8_000L
        private const val MAX_FETCH_BYTES = 2 * 1024 * 1024 // 2 MiB
        private const val MAX_EXTRACTORS_PER_ADDON = 24
        private const val MAX_SCRIPT_CACHE_ENTRIES = 32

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
                    ?: (obj["label"] as? JsonPrimitive)?.contentOrNull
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

        internal fun parseJsSubtitles(
            rawResultJson: String,
            providerId: String,
            json: Json,
        ): List<SubtitleTrack> {
            val root = runCatching { json.parseToJsonElement(rawResultJson) as? JsonObject }.getOrNull()
                ?: return emptyList()
            val collected = mutableListOf<SubtitleTrack>()

            fun appendSubArray(arr: JsonArray?, prefix: String) {
                arr?.forEachIndexed { idx, el ->
                    val obj = el as? JsonObject ?: return@forEachIndexed
                    val rawUrl = ((obj["url"] as? JsonPrimitive)?.contentOrNull
                        ?: (obj["file"] as? JsonPrimitive)?.contentOrNull)
                        ?.trim()
                        .orEmpty()
                    val safeUrl = AddonValidator.validateAddonEndpointUrl(rawUrl) ?: return@forEachIndexed
                    val lang = ((obj["lang"] as? JsonPrimitive)?.contentOrNull
                        ?: (obj["language"] as? JsonPrimitive)?.contentOrNull)
                        ?.trim()
                        .orEmpty()
                        .ifBlank { "en" }
                    val label = ((obj["label"] as? JsonPrimitive)?.contentOrNull
                        ?: (obj["name"] as? JsonPrimitive)?.contentOrNull)
                        ?.trim()
                        .orEmpty()
                        .ifBlank { lang.uppercase(Locale.ROOT) }
                    collected.add(
                        SubtitleTrack(
                            id = "${providerId}_${prefix}_$idx",
                            languageCode = lang,
                            languageName = label,
                            url = safeUrl,
                        ),
                    )
                }
            }

            appendSubArray(root["subtitles"] as? JsonArray, "sub")
            (root["streams"] as? JsonArray)?.forEachIndexed { sIdx, el ->
                val obj = el as? JsonObject ?: return@forEachIndexed
                appendSubArray(obj["subtitles"] as? JsonArray, "s${sIdx}sub")
            }
            return collected.distinctBy { it.url }
        }
    }
}
