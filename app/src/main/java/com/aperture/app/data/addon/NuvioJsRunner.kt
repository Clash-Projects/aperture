package com.aperture.app.data.addon

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.Keep
import com.aperture.app.data.logging.AppLogger
import com.aperture.app.data.network.RawIsoHttpSender
import com.aperture.app.data.network.TrackerBlocker
import com.aperture.app.domain.model.CastMember
import com.aperture.app.domain.model.ProviderResolutionResult
import com.aperture.app.domain.model.SkipSegment
import com.aperture.app.domain.model.SkipSegmentParser
import com.aperture.app.domain.model.StreamDrmConfig
import com.aperture.app.domain.model.StreamSource
import com.aperture.app.domain.model.SubtitleTrack
import com.aperture.app.domain.model.deduplicatedByName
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
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import java.util.zip.InflaterInputStream
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

data class JsCatalogItem(
    val id: String,
    val title: String,
    val url: String,
    val cover: String = "",
    val type: String = "",
    val description: String = "",
)

data class JsHomeSection(
    val title: String,
    val items: List<JsCatalogItem>,
)

data class JsEpisodeItem(
    val id: String,
    val title: String,
    val number: Int,
    val url: String,
    val season: Int = 1,
    val thumbnailUrl: String = "",
    val volume: String = "",
    val date: String = "",
    val language: String = "",
    val scanlator: String = "",
)

data class JsMediaDetail(
    val id: String,
    val title: String,
    val url: String,
    val cover: String = "",
    val backdrop: String = "",
    val description: String = "",
    val status: String = "",
    val genres: List<String> = emptyList(),
    val type: String = "",
    val episodes: List<JsEpisodeItem> = emptyList(),
    val cast: List<CastMember> = emptyList(),
    val releaseYear: String = "",
    val rating: String = "",
    val runtimeMinutes: Int = 0,
)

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
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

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
        year: String = "",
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
            year = year,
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
        val skipSegments = parseJsSkipSegments(
            rawResultJson = rawResultJson,
            streams = streams,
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
            skipSegments = skipSegments,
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

    /**
     * Loads home/popular catalog rows from a user-installed JS provider across Zangetsu
     * (`getHome` / `popular`), Sora (`searchResults`), Seanime (`search`), and LNReader (`popularNovels`).
     */
    suspend fun fetchJsHomeSections(
        manifest: AddonManifest,
        provider: AddonProviderEntry,
        page: Int = 1,
        settings: Map<String, String> = emptyMap(),
        timeoutMs: Long = CATALOG_EXECUTION_TIMEOUT_MS,
    ): Result<List<JsHomeSection>> {
        val scriptCode = loadProviderScript(manifest.id, provider).getOrElse {
            return Result.failure(it)
        }
        val extractorMap = loadExtractorScripts(manifest)
        val effectiveFormat = provider.scriptFormat.ifBlank {
            AddonManifestParser.detectJsScriptFormat(scriptCode, manifest.ecosystem)
        }
        val invocationJson = JSONObject().apply {
            put("mode", "home")
            put("format", effectiveFormat)
            put("page", page.coerceAtLeast(1))
        }.toString()

        val raw = evaluateInSandbox(
            addonId = manifest.id,
            providerId = provider.id,
            scriptCode = scriptCode,
            extractorScriptsByHost = extractorMap,
            invocationJson = invocationJson,
            pluginSettings = settings,
            timeoutMs = timeoutMs,
        ) ?: return Result.failure(IllegalStateException("${provider.name} home catalog timed out"))

        return parseJsHomeSections(raw, provider.name, json)
    }

    /**
     * Searches a user-installed JS provider across Zangetsu (`search`), Sora (`searchResults`),
     * Seanime (`search`), and LNReader (`searchNovels`).
     */
    suspend fun fetchJsSearch(
        manifest: AddonManifest,
        provider: AddonProviderEntry,
        query: String,
        page: Int = 1,
        type: String = "",
        year: String = "",
        settings: Map<String, String> = emptyMap(),
        timeoutMs: Long = CATALOG_EXECUTION_TIMEOUT_MS,
    ): Result<List<JsCatalogItem>> {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return Result.success(emptyList())
        val scriptCode = loadProviderScript(manifest.id, provider).getOrElse {
            return Result.failure(it)
        }
        val extractorMap = loadExtractorScripts(manifest)
        val effectiveFormat = provider.scriptFormat.ifBlank {
            AddonManifestParser.detectJsScriptFormat(scriptCode, manifest.ecosystem)
        }
        val normalizedType = StreamCandidateMatcher.normalizeType(type)
        val parsedYear = StreamCandidateMatcher.extractYear(year)
        val invocationJson = JSONObject().apply {
            put("mode", "search")
            put("format", effectiveFormat)
            put("query", cleanQuery)
            put("page", page.coerceAtLeast(1))
            if (normalizedType.isNotEmpty()) put("type", normalizedType)
            if (parsedYear != null) put("year", parsedYear)
        }.toString()

        val raw = evaluateInSandbox(
            addonId = manifest.id,
            providerId = provider.id,
            scriptCode = scriptCode,
            extractorScriptsByHost = extractorMap,
            invocationJson = invocationJson,
            pluginSettings = settings,
            timeoutMs = timeoutMs,
        ) ?: return Result.failure(IllegalStateException("${provider.name} search timed out"))

        return parseJsCatalogItems(raw, json)
    }

    /**
     * Fetches title metadata and episodes/chapters from a user-installed JS provider using
     * that provider's own item URL/ID (`getDetail` + `getEpisodes`, `extractDetails` +
     * `extractEpisodes`/`extractChapters`, `findEpisodes`/`findChapters`, or `parseNovel`).
     */
    suspend fun fetchJsDetail(
        manifest: AddonManifest,
        provider: AddonProviderEntry,
        itemUrl: String,
        fallbackTitle: String = "",
        category: String = "sub",
        settings: Map<String, String> = emptyMap(),
        timeoutMs: Long = CATALOG_EXECUTION_TIMEOUT_MS,
    ): Result<JsMediaDetail> {
        val scriptCode = loadProviderScript(manifest.id, provider).getOrElse {
            return Result.failure(it)
        }
        val extractorMap = loadExtractorScripts(manifest)
        val effectiveFormat = provider.scriptFormat.ifBlank {
            AddonManifestParser.detectJsScriptFormat(scriptCode, manifest.ecosystem)
        }
        val invocationJson = JSONObject().apply {
            put("mode", "detail")
            put("format", effectiveFormat)
            put("url", itemUrl)
            put("category", category)
            put("title", fallbackTitle)
        }.toString()

        val raw = evaluateInSandbox(
            addonId = manifest.id,
            providerId = provider.id,
            scriptCode = scriptCode,
            extractorScriptsByHost = extractorMap,
            invocationJson = invocationJson,
            pluginSettings = settings,
            timeoutMs = timeoutMs,
        ) ?: return Result.failure(IllegalStateException("${provider.name} detail timed out"))

        return parseJsDetail(raw, itemUrl, fallbackTitle, json)
    }

    /**
     * Resolves playable video streams from a JS provider using its OWN episode URL/ID
     * returned by [fetchJsDetail] (e.g. Zangetsu `getVideoSources(episodeUrl)`, Sora
     * `extractStreamUrl(episodeUrl)`, Seanime `findEpisodeServer(ep, server)`).
     */
    suspend fun resolveJsEpisodeStreams(
        manifest: AddonManifest,
        provider: AddonProviderEntry,
        episodeUrl: String,
        episodeNumber: Int,
        title: String,
        season: Int = 1,
        settings: Map<String, String> = emptyMap(),
        timeoutMs: Long = DEFAULT_EXECUTION_TIMEOUT_MS,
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
        val effectiveFormat = provider.scriptFormat.ifBlank {
            AddonManifestParser.detectJsScriptFormat(scriptCode, manifest.ecosystem)
        }
        val invocationJson = JSONObject().apply {
            put("mode", "episodeStreams")
            put("format", effectiveFormat)
            put("episodeUrl", episodeUrl)
            put("subjectId", episodeUrl)
            put("id", episodeUrl)
            put("season", season.coerceAtLeast(1))
            put("episode", episodeNumber.coerceAtLeast(1))
            put("title", title)
            put("providerId", provider.id)
        }.toString()

        val rawResultJson = evaluateInSandbox(
            addonId = manifest.id,
            providerId = provider.id,
            scriptCode = scriptCode,
            extractorScriptsByHost = extractorMap,
            invocationJson = invocationJson,
            pluginSettings = settings,
            timeoutMs = timeoutMs,
        ) ?: return ProviderResolutionResult(
            providerId = "${manifest.id}:${provider.id}",
            providerName = providerLabel,
            streams = emptyList(),
            subtitles = emptyList(),
            error = "${provider.name} timed out after ${timeoutMs / 1000}s",
            failureReason = ProviderFailureReason.TIMED_OUT,
        )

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
        val skipSegments = parseJsSkipSegments(
            rawResultJson = rawResultJson,
            streams = streams,
            json = json,
        )
        val hasOnlyMagnets = streams.isNotEmpty() && streams.all { it.format.equals("MAGNET", ignoreCase = true) }
        return ProviderResolutionResult(
            providerId = "${manifest.id}:${provider.id}",
            providerName = providerLabel,
            streams = streams,
            subtitles = subtitles,
            skipSegments = skipSegments,
            error = if (streams.isNotEmpty()) null else (errorMsg ?: "No streams returned by ${provider.name}"),
            failureReason = when {
                streams.isNotEmpty() && !hasOnlyMagnets -> ProviderFailureReason.NONE
                hasOnlyMagnets -> ProviderFailureReason.TORRENT_ONLY
                errorMsg != null -> ProviderFailureReason.NETWORK_ERROR
                else -> ProviderFailureReason.NO_STREAMS
            },
        )
    }

    /**
     * Checks whether a JS provider script is reachable/cached and detects its supported exports.
     */
    suspend fun inspectProviderScript(
        manifest: AddonManifest,
        provider: AddonProviderEntry,
    ): Result<String> = loadProviderScript(manifest.id, provider)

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
        scriptStore.getCachedRemoteScript(url)?.let { cached -> return Result.success(cached) }
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .cacheControl(okhttp3.CacheControl.FORCE_NETWORK)
                .header("Accept", "application/javascript, text/javascript, text/plain, */*")
                .header("Cache-Control", "no-cache")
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
                scriptStore.putCachedRemoteScript(url, text)
                Result.success(text)
            }
        }.getOrElse { err ->
            appLogger.w(TAG, "Failed downloading JS script '$label': ${err.javaClass.simpleName}")
            Result.failure(err)
        }
    }

    // Delegated to companion for unit-testability.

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
        val startNs = System.nanoTime()
        val runMode = runCatching { JSONObject(invocationJson).optString("mode", "unknown") }.getOrDefault("unknown")
        val trimmedScript = scriptCode.trimStart()
        if (trimmedScript.startsWith("<")) {
            val preview = trimmedScript.take(80).replace('\n', ' ')
            appLogger.w(TAG, "JS run skipped: non-JS HTML/XML payload | addon=$addonId provider=$providerId mode=$runMode head=$preview")
            return JSONObject().put("error", "Addon script is HTML/XML, not valid JavaScript.").toString()
        }
        appLogger.i(TAG, "JS run start | addon=$addonId provider=$providerId mode=$runMode scriptBytes=${scriptCode.length} extractors=${extractorScriptsByHost.size} timeoutMs=$timeoutMs")
        val htmlPayload = buildSandboxHtml(
            scriptCode = scriptCode,
            invocationJson = invocationJson,
            settingsJson = JSONObject(pluginSettings).toString(),
            extractorHostsJson = JSONObject().apply {
                extractorScriptsByHost.forEach { (k, v) -> put(k, v) }
            }.toString(),
        )

        var webView: WebView? = null
        var bridgeRef: JsSandboxBridge? = null
        return try {
            withContext(Dispatchers.Main) {
                val wv = WebView(context).apply {
                    this.settings.javaScriptEnabled = true
                    this.settings.allowFileAccess = false
                    this.settings.allowContentAccess = false
                    this.settings.domStorageEnabled = false
                    this.settings.databaseEnabled = false
                    this.settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    webChromeClient = object : WebChromeClient() {
                        override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                            val msg = consoleMessage ?: return true
                            val detail = "${msg.message()} (line ${msg.lineNumber()})"
                            when (msg.messageLevel()) {
                                ConsoleMessage.MessageLevel.ERROR -> appLogger.e(TAG, "[WebView/$providerId] $detail")
                                ConsoleMessage.MessageLevel.WARNING -> appLogger.w(TAG, "[WebView/$providerId] $detail")
                                else -> appLogger.i(TAG, "[WebView/$providerId] $detail")
                            }
                            return true
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): WebResourceResponse? {
                            val reqUrl = request?.url?.toString().orEmpty()
                            if (reqUrl == "https://sandbox.aperture.local/favicon.ico") {
                                return WebResourceResponse("image/x-icon", "utf-8", ByteArrayInputStream(ByteArray(0)))
                            }
                            if (reqUrl.startsWith("https://sandbox.aperture.local") ||
                                reqUrl.startsWith("data:") ||
                                reqUrl.startsWith("about:") ||
                                reqUrl.startsWith("blob:")
                            ) {
                                return null
                            }
                            if (TrackerBlocker.isBlockedUrl(reqUrl) || AddonValidator.validateAddonEndpointUrl(reqUrl) == null) {
                                appLogger.w(TAG, "[WebView/$providerId] Blocked subrequest: $reqUrl")
                                return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                            }
                            return super.shouldInterceptRequest(view, request)
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?,
                        ) {
                            appLogger.w(TAG, "[WebView/$providerId] Load error ${error?.errorCode}: ${error?.description} (${request?.url})")
                        }

                        override fun onRenderProcessGone(
                            view: WebView?,
                            detail: RenderProcessGoneDetail?,
                        ): Boolean {
                            appLogger.e(TAG, "[WebView/$providerId] Renderer gone (didCrash=${detail?.didCrash()})")
                            if (!deferred.isCompleted) {
                                deferred.complete("""{"error":"WebView renderer crashed while running $providerId"}""")
                            }
                            return true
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
                bridgeRef = bridge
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

            val result = withTimeoutOrNull(timeoutMs) {
                deferred.await()
            }
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            if (result == null) {
                appLogger.e(TAG, "JS run TIMEOUT | addon=$addonId provider=$providerId mode=$runMode elapsed=${elapsedMs}ms")
            } else {
                val errPreview = runCatching {
                    (json.parseToJsonElement(result) as? JsonObject)?.get("error")
                        ?.let { (it as? JsonPrimitive)?.contentOrNull }
                }.getOrNull()
                if (!errPreview.isNullOrBlank()) {
                    appLogger.e(TAG, "JS run ERROR | addon=$addonId provider=$providerId mode=$runMode elapsed=${elapsedMs}ms err=$errPreview")
                } else {
                    appLogger.i(TAG, "JS run OK | addon=$addonId provider=$providerId mode=$runMode elapsed=${elapsedMs}ms resultBytes=${result.length}")
                }
            }
            result
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (t: Throwable) {
            appLogger.e(TAG, "JS sandbox exception | addon=$addonId provider=$providerId mode=$runMode", t)
            null
        } finally {
            bridgeRef?.clearBuffers()
            withContext(kotlinx.coroutines.NonCancellable + Dispatchers.Main) {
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

              function __readFetchText(id) {
                try {
                  const total = window.ApertureBridge.getFetchTextLength(id) || 0;
                  if (total <= 0) return "";
                  const chunk = 131072;
                  let out = "";
                  for (let pos = 0; pos < total; pos += chunk) {
                    out += window.ApertureBridge.readFetchTextChunk(id, pos, Math.min(chunk, total - pos));
                  }
                  return out;
                } catch (_) {
                  return "";
                }
              }

              function __readFetchBase64(id) {
                try {
                  const total = window.ApertureBridge.getFetchBase64Length(id) || 0;
                  if (total <= 0) return "";
                  const chunk = 131072;
                  let out = "";
                  for (let pos = 0; pos < total; pos += chunk) {
                    out += window.ApertureBridge.readFetchBase64Chunk(id, pos, Math.min(chunk, total - pos));
                  }
                  return out;
                } catch (_) {
                  return "";
                }
              }

              window.__onApertureFetchDone = function(id, ok, status, statusText, finalUrl, headersJson, err) {
                try {
                  const entry = __pending[id];
                  if (!entry) {
                    try { window.ApertureBridge.log("W", "onFetchDone missing pending #" + id); } catch (_) {}
                    try { window.ApertureBridge.releaseFetch(id); } catch (_) {}
                    return;
                  }
                  delete __pending[id];
                  if (err) {
                    try { window.ApertureBridge.releaseFetch(id); } catch (_) {}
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
                  // Also expose plain lowercase header keys for Zangetsu providers (`res.headers['set-cookie']`).
                  Object.keys(hdrMap).forEach(function(k) {
                    if (!Object.prototype.hasOwnProperty.call(headersApi, k)) {
                      headersApi[k] = hdrMap[k];
                    }
                  });
                  const rawStr = __readFetchText(id);
                  if (id <= 6) {
                    try { window.ApertureBridge.log("I", "onFetchDone #" + id + " status=" + status + " readChars=" + rawStr.length); } catch (_) {}
                  }
                  let cachedB64 = null;
                  function __getB64() {
                    if (cachedB64 === null) cachedB64 = __readFetchBase64(id);
                    return cachedB64;
                  }
                  entry.resolve({
                    ok: ok,
                    status: status,
                    statusText: statusText || "",
                    url: finalUrl || "",
                    redirected: Boolean(finalUrl),
                    headers: headersApi,
                    body: rawStr,
                    text: function() { return Promise.resolve(rawStr); },
                    json: function() {
                      try { return Promise.resolve(JSON.parse(rawStr || "null")); }
                      catch (e) { return Promise.reject(e); }
                    },
                    arrayBuffer: function() {
                      try {
                        const bin = atob(__getB64() || "");
                        const buf = new Uint8Array(bin.length);
                        for (let i = 0; i < bin.length; i++) buf[i] = bin.charCodeAt(i);
                        return Promise.resolve(buf.buffer);
                      } catch (e) {
                        return Promise.reject(e);
                      }
                    }
                  });
                  try { window.ApertureBridge.releaseFetch(id); } catch (_) {}
                } catch (e) {
                  try { window.ApertureBridge.log("E", "onFetchDone #" + id + " crashed: " + String((e && e.message) || e)); } catch (_) {}
                  try { window.ApertureBridge.releaseFetch(id); } catch (_) {}
                }
              };

              window.addEventListener("error", function(ev) {
                try { window.ApertureBridge.log("E", "onerror: " + (ev && ev.message ? ev.message : "unknown")); } catch (_) {}
              });
              window.addEventListener("unhandledrejection", function(ev) {
                try { window.ApertureBridge.log("E", "unhandledrejection: " + String(ev && ev.reason || "unknown")); } catch (_) {}
              });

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
              window.console.info = window.console.log;
              window.console.debug = window.console.log;

              // Zangetsu crypto / byte / JS-unpack helpers (matches Zangetsu js_bootstrap.dart)
              window.base64ToBytes = function(b64) {
                const chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
                const lookup = {};
                for (let i = 0; i < chars.length; i++) lookup[chars.charAt(i)] = i;
                const s = String(b64 || "").replace(/[^A-Za-z0-9+/]/g, "");
                const out = [];
                for (let j = 0; j < s.length; j += 4) {
                  const e1 = lookup[s.charAt(j)], e2 = lookup[s.charAt(j + 1)];
                  const e3 = lookup[s.charAt(j + 2)], e4 = lookup[s.charAt(j + 3)];
                  out.push((e1 << 2) | (e2 >> 4));
                  if (j + 2 < s.length) out.push(((e2 & 15) << 4) | (e3 >> 2));
                  if (j + 3 < s.length) out.push(((e3 & 3) << 6) | e4);
                }
                return out;
              };
              window.bytesToHex = function(bytes) {
                let h = "";
                for (let i = 0; i < bytes.length; i++) {
                  const x = (bytes[i] & 255).toString(16);
                  h += x.length === 1 ? "0" + x : x;
                }
                return h;
              };
              window.bytesToB64 = function(bytes) {
                const chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
                let out = "", i = 0;
                while (i < bytes.length) {
                  const c1 = bytes[i++] & 255;
                  const c2 = i < bytes.length ? bytes[i++] & 255 : NaN;
                  const c3 = i < bytes.length ? bytes[i++] & 255 : NaN;
                  out += chars.charAt(c1 >> 2)
                    + chars.charAt(((c1 & 3) << 4) | (c2 >> 4))
                    + (isNaN(c2) ? "=" : chars.charAt(((c2 & 15) << 2) | (c3 >> 6)))
                    + (isNaN(c3) ? "=" : chars.charAt(c3 & 63));
                }
                return out;
              };
              window.sha256Hex = function(message) {
                return Promise.resolve(window.ApertureBridge.digestHex("SHA-256", window.ApertureBridge.utf8ToHex(String(message || ""))));
              };
              window.aesCtrDecrypt = function(opts) {
                try {
                  const o = opts || {};
                  const dataHex = window.ApertureBridge.base64ToHex(String(o.dataB64 || ""));
                  const outHex = window.ApertureBridge.aesDecryptHex("CTR", String(o.keyHex || ""), String(o.counterHex || ""), dataHex);
                  return Promise.resolve(window.ApertureBridge.hexToUtf8(outHex));
                } catch (e) {
                  return Promise.reject(e);
                }
              };
              window.unpackJs = function(source) {
                const s = String(source || "");
                const open = s.indexOf("}('");
                const close = s.indexOf(".split('|'),0,{}))");
                if (open === -1 || close <= open) return s;
                const body = s.slice(open + 3, close);
                let end = 0;
                while (end < body.length && body.charAt(end) !== "'") {
                  end += (body.charAt(end) === "\\") ? 2 : 1;
                }
                if (body.charAt(end + 1) !== ",") return s;
                const payload = body.slice(0, end).replace(/\\'/g, "'");
                const tail = body.slice(end + 2);
                let radix = parseInt(tail, 10);
                if (!(radix >= 2 && radix <= 62)) radix = 62;
                const dictStart = tail.indexOf("'");
                const dictEnd = tail.lastIndexOf("'");
                if (dictStart === -1 || dictEnd <= dictStart) return s;
                const dict = tail.slice(dictStart + 1, dictEnd).split("|");
                function unbase(t) {
                  let a = 0;
                  for (let i = 0; i < t.length; i++) {
                    const c = t.charCodeAt(i);
                    const d = c <= 57 ? c - 48 : c >= 97 ? c - 87 : c - 29;
                    if (d >= radix) return -1;
                    a = a * radix + d;
                  }
                  return a;
                }
                return payload.replace(/[0-9A-Za-z]+/g, function(k) {
                  const i = unbase(k);
                  return (i >= 0 && i < dict.length && dict[i] !== "") ? dict[i] : k;
                });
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
              // Zangetsu signature: absUrl(href, base)
              window.absUrl = function(href, base) {
                const h = String(href || "");
                if (!h) return "";
                if (/^https?:\/\//i.test(h)) return h;
                if (h.startsWith("//")) return "https:" + h;
                const b = String(base || "");
                if (!b) return h;
                try { return new URL(h, b).href; } catch (_) {
                  if (h.startsWith("/")) {
                    const m = b.match(/^(https?:\/\/[^\/]+)/i);
                    return m ? m[1] + h : h;
                  }
                  return b.replace(/\/$/, "") + "/" + h;
                }
              };
              window.htmlText = function(html) {
                if (!html) return "";
                return String(html)
                  .replace(/<[^>]*>/g, "")
                  .replace(/&#x([0-9a-fA-F]+);/g, function(_, h) { return String.fromCodePoint(parseInt(h, 16)); })
                  .replace(/&#(\d+);/g, function(_, d) { return String.fromCodePoint(parseInt(d, 10)); })
                  .replace(/&nbsp;/g, " ").replace(/&amp;/g, "&").replace(/&lt;/g, "<")
                  .replace(/&gt;/g, ">").replace(/&quot;/g, "\"").replace(/&#39;/g, "'")
                  .replace(/&apos;/g, "'")
                  .replace(/\s+/g, " ")
                  .trim();
              };
              window.extractVideo = async function(embedUrl, opts) {
                try {
                  const u = new URL(String(embedUrl || ""));
                  const host = u.hostname.toLowerCase().replace(/^www\./, "");
                  let matchedCode = null;
                  Object.keys(__extractorsByHost).forEach(function(h) {
                    const cleanH = String(h).toLowerCase().replace(/^www\./, "");
                    if (!matchedCode && (host === cleanH || host.endsWith("." + cleanH))) {
                      matchedCode = __extractorsByHost[h];
                    }
                  });
                  if (!matchedCode) return [];
                  const mod = { exports: {} };
                  const fn = new Function(
                    "module", "exports", "fetch", "cheerio", "CryptoJS", "unpackJs", "htmlText", "absUrl",
                    "sha256Hex", "aesCtrDecrypt", "base64ToBytes", "bytesToHex", "bytesToB64", "console",
                    matchedCode + "\nreturn (module.exports && module.exports.extract) || (typeof extract === 'function' ? extract : null);"
                  );
                  const extractFn = fn(
                    mod, mod.exports, window.fetch, __cheerio, __cryptoJs, window.unpackJs, window.htmlText, window.absUrl,
                    window.sha256Hex, window.aesCtrDecrypt, window.base64ToBytes, window.bytesToHex, window.bytesToB64, window.console
                  );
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

              // Generic class-based extension runtime shims (backed by Aperture fetch, DOMParser & storage)
              function __wrapDomEl(el) {
                if (!el) return null;
                return {
                  get text() { return String(el.textContent || "").trim(); },
                  get innerHtml() { return String(el.innerHTML || ""); },
                  get outerHtml() { return String(el.outerHTML || ""); },
                  get className() { return String(el.className || ""); },
                  get id() { return String(el.id || ""); },
                  get getHref() { return String((el.getAttribute && el.getAttribute("href")) || ""); },
                  get getSrc() { return String((el.getAttribute && (el.getAttribute("src") || el.getAttribute("data-src"))) || ""); },
                  get children() {
                    const arr = el.children ? Array.from(el.children) : [];
                    return arr.map(__wrapDomEl).filter(Boolean);
                  },
                  get parent() { return el.parentElement ? __wrapDomEl(el.parentElement) : null; },
                  attr: function(name) {
                    return el.getAttribute ? String(el.getAttribute(String(name || "")) || "") : "";
                  },
                  hasAttr: function(name) {
                    return Boolean(el.hasAttribute && el.hasAttribute(String(name || "")));
                  },
                  select: function(sel) {
                    try {
                      return Array.from(el.querySelectorAll(String(sel || ""))).map(__wrapDomEl).filter(Boolean);
                    } catch (_) { return []; }
                  },
                  selectFirst: function(sel) {
                    try {
                      const found = el.querySelector(String(sel || ""));
                      return found ? __wrapDomEl(found) : null;
                    } catch (_) { return null; }
                  }
                };
              }

              window.Document = function(html) {
                const parser = new DOMParser();
                const doc = parser.parseFromString(String(html || ""), "text/html");
                return __wrapDomEl(doc);
              };

              window.MProvider = class MProvider {
                constructor() { this.source = {}; }
                getSupportsLatest() { return true; }
                getHeaders(url) { return {}; }
                getSourcePreferences() { return []; }
              };

              window.SharedPreferences = class SharedPreferences {
                get(key) {
                  const k = "sp_" + String(key || "");
                  const v = __storage.get(k);
                  if (v !== null && v !== undefined && v !== "") return v;
                  const defaults = window.__apertureSpDefaults;
                  if (defaults && Object.prototype.hasOwnProperty.call(defaults, key)) return defaults[key];
                  return "";
                }
                set(key, val) {
                  __storage.set("sp_" + String(key || ""), val === undefined || val === null ? "" : String(val));
                }
              };

              window.Client = class Client {
                async request(method, url, headers, body) {
                  const opts = { method: method || "GET", headers: headers || {} };
                  if (body !== undefined && body !== null && method !== "GET" && method !== "HEAD") {
                    opts.body = (typeof body === "string") ? body : JSON.stringify(body);
                  }
                  const r = await window.fetch(String(url || ""), opts);
                  const txt = await r.text();
                  const hdrObj = {};
                  if (r.headers && typeof r.headers.forEach === "function") {
                    r.headers.forEach(function(v, k) { hdrObj[k] = v; });
                  }
                  return {
                    statusCode: r.status || 0,
                    status: r.status || 0,
                    ok: Boolean(r.ok),
                    url: r.url || String(url || ""),
                    headers: hdrObj,
                    body: txt,
                    text: function() { return Promise.resolve(txt); },
                    json: function() { return Promise.resolve(JSON.parse(txt || "null")); }
                  };
                }
                get(url, headers) { return this.request("GET", url, headers, null); }
                post(url, headers, body) { return this.request("POST", url, headers, body); }
                put(url, headers, body) { return this.request("PUT", url, headers, body); }
                delete(url, headers, body) { return this.request("DELETE", url, headers, body); }
                head(url, headers) { return this.request("HEAD", url, headers, null); }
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

                let extObj = (module && module.exports && (module.exports.default || module.exports)) || exports || {};
                try {
                  const hasExports = extObj && Object.keys(extObj).length > 0;
                  if (!hasExports && typeof DefaultExtension === "function") {
                    extObj = new DefaultExtension();
                    if (typeof mangayomiSources !== "undefined" && Array.isArray(mangayomiSources) && mangayomiSources.length > 0) {
                      extObj.source = mangayomiSources[0];
                    }
                    try {
                      if (typeof extObj.getSourcePreferences === "function") {
                        const prefsList = extObj.getSourcePreferences();
                        const defaults = {};
                        if (Array.isArray(prefsList)) {
                          for (let i = 0; i < prefsList.length; i++) {
                            const p = prefsList[i];
                            if (!p || !p.key) continue;
                            if (p.editTextPreference && p.editTextPreference.value !== undefined) {
                              defaults[p.key] = p.editTextPreference.value;
                            } else if (p.listPreference && Array.isArray(p.listPreference.entryValues)) {
                              const idx = Number(p.listPreference.valueIndex || 0);
                              defaults[p.key] = p.listPreference.entryValues[idx] !== undefined ? p.listPreference.entryValues[idx] : p.listPreference.entryValues[0];
                            } else if (p.switchPreferenceCompat && p.switchPreferenceCompat.value !== undefined) {
                              defaults[p.key] = p.switchPreferenceCompat.value;
                            } else if (p.multiSelectListPreference && Array.isArray(p.multiSelectListPreference.values)) {
                              defaults[p.key] = p.multiSelectListPreference.values;
                            }
                          }
                        }
                        window.__apertureSpDefaults = defaults;
                      }
                    } catch (_) {}
                  }
                } catch (_) {}
                function __normCatalogItem(it) {
                  if (!it || typeof it !== "object") return it;
                  return Object.assign({}, it, {
                    title: it.title || it.name || "",
                    cover: it.cover || it.imageUrl || it.thumbnailUrl || it.poster || "",
                    url: it.url || it.link || it.id || ""
                  });
                }
                function __normDetail(det) {
                  if (!det || typeof det !== "object") return det;
                  const rawChapters = Array.isArray(det.chapters) ? det.chapters : [];
                  const chapters = rawChapters.map(function(ch, idx) {
                    if (!ch || typeof ch !== "object") return ch;
                    return Object.assign({}, ch, {
                      id: ch.id || ch.url || ch.link || String(idx + 1),
                      name: ch.name || ch.title || ("Chapter " + (idx + 1)),
                      title: ch.title || ch.name || ("Chapter " + (idx + 1)),
                      url: ch.url || ch.link || ch.href || ch.path || "",
                      date: ch.date || ch.dateUpload || "",
                      scanlator: ch.scanlator || ch.group || ""
                    });
                  });
                  return Object.assign({}, det, {
                    title: det.title || det.name || "",
                    cover: det.cover || det.imageUrl || det.poster || "",
                    description: det.description || det.summary || "",
                    genres: Array.isArray(det.genres) ? det.genres : (Array.isArray(det.genre) ? det.genre : []),
                    chapters: chapters
                  });
                }
                function __pickFn(name) {
                  if (extObj && typeof extObj[name] === "function") return extObj[name].bind(extObj);
                  if (typeof window[name] === "function") return window[name];
                  try { if (typeof eval(name) === "function") return eval(name); } catch (_) {}
                  return null;
                }

                if (__inv.mode === "call") {
                  const target = __pickFn(__inv.method);
                  if (!target) {
                    window.ApertureBridge.submitResult(JSON.stringify({ error: "Method " + __inv.method + " not found in plugin." }));
                    return;
                  }
                  const res = await target.apply(extObj, __inv.args || []);
                  window.ApertureBridge.submitResult(JSON.stringify({ data: res }));
                  return;
                }

                if (__inv.mode === "home") {
                  const pg = __inv.page || 1;
                  const fnHome = __pickFn("getHome");
                  const fnHomePage = __pickFn("getHomePage");
                  const fnPopular = __pickFn("popular");
                  const fnGetPopular = __pickFn("getPopular");
                  const fnGetLatest = __pickFn("getLatestUpdates");
                  const fnPopNovels = __pickFn("popularNovels");
                  const fnSearchRes = __pickFn("searchResults");
                  const fnSearch = __pickFn("search");
                  let out = null;
                  if (fnHome) {
                    out = await fnHome({ page: pg });
                  } else if (fnHomePage) {
                    out = await fnHomePage(pg);
                  } else if (fnPopular) {
                    const items = await fnPopular({ page: pg });
                    out = [{ title: "Popular", items: Array.isArray(items) ? items : [] }];
                  } else if (fnGetPopular || fnGetLatest) {
                    const sections = [];
                    if (fnGetPopular) {
                      try {
                        const popRes = await fnGetPopular(pg);
                        const popList = Array.isArray(popRes) ? popRes : (popRes && Array.isArray(popRes.list) ? popRes.list : []);
                        if (popList.length) sections.push({ title: "Popular", items: popList.map(__normCatalogItem) });
                      } catch (_) {}
                    }
                    if (fnGetLatest) {
                      try {
                        const latRes = await fnGetLatest(pg);
                        const latList = Array.isArray(latRes) ? latRes : (latRes && Array.isArray(latRes.list) ? latRes.list : []);
                        if (latList.length) sections.push({ title: "Latest Updates", items: latList.map(__normCatalogItem) });
                      } catch (_) {}
                    }
                    out = sections;
                  } else if (fnPopNovels) {
                    const items = await fnPopNovels(pg, { filters: {} });
                    out = [{ title: "Popular Novels", items: Array.isArray(items) ? items : [] }];
                  } else if (fnSearchRes) {
                    const items = await fnSearchRes("a", pg, []);
                    out = [{ title: "Featured", items: Array.isArray(items) ? items : [] }];
                  } else if (fnSearch) {
                    const items = await fnSearch("a", pg, {});
                    out = [{ title: "Featured", items: Array.isArray(items) ? items : [] }];
                  } else {
                    window.ApertureBridge.submitResult(JSON.stringify({ error: "No catalog method found (getHome, getHomePage, popular, popularNovels, searchResults, or search)." }));
                    return;
                  }
                  window.ApertureBridge.submitResult(JSON.stringify({ sections: out }));
                  return;
                }

                if (__inv.mode === "search") {
                  const q = String(__inv.query || "");
                  const pg = __inv.page || 1;
                  const searchOpts = {};
                  if (__inv.type) searchOpts.type = String(__inv.type);
                  if (__inv.year) {
                    const y = Number(__inv.year);
                    if (y >= 1900 && y <= 2100) searchOpts.year = y;
                  }
                  const fnSearch = __pickFn("search");
                  const fnSearchRes = __pickFn("searchResults");
                  const fnSearchNovels = __pickFn("searchNovels");
                  let out = null;
                  if (fnSearchNovels && (__inv.format === "lnreader" || !fnSearch)) {
                    out = await fnSearchNovels(q, pg);
                  } else if (fnSearchRes && (__inv.format === "sora" || !fnSearch)) {
                    out = await fnSearchRes(q, pg, []);
                  } else if (fnSearch) {
                    out = await fnSearch(q, pg, searchOpts);
                  } else if (fnSearchRes) {
                    out = await fnSearchRes(q, pg, []);
                  } else if (fnSearchNovels) {
                    out = await fnSearchNovels(q, pg);
                  } else {
                    window.ApertureBridge.submitResult(JSON.stringify({ error: "No search method found in plugin." }));
                    return;
                  }
                  const searchItems = Array.isArray(out) ? out : (out && Array.isArray(out.list) ? out.list : (out && Array.isArray(out.items) ? out.items : []));
                  window.ApertureBridge.submitResult(JSON.stringify({ items: searchItems.map(__normCatalogItem) }));
                  return;
                }

                if (__inv.mode === "detail") {
                  const targetUrl = String(__inv.url || "");
                  const cat = String(__inv.category || "sub");
                  const fnGetDetail = __pickFn("getDetail");
                  const fnGetEpisodes = __pickFn("getEpisodes");
                  const fnExtractDetails = __pickFn("extractDetails");
                  const fnExtractEpisodes = __pickFn("extractEpisodes");
                  const fnExtractChapters = __pickFn("extractChapters");
                  const fnFindEpisodes = __pickFn("findEpisodes");
                  const fnFindChapters = __pickFn("findChapters");
                  const fnParseNovel = __pickFn("parseNovel");
                  const fnParsePage = __pickFn("parsePage");

                  if (fnParseNovel && (__inv.format === "lnreader" || !fnGetDetail)) {
                    let novel = await fnParseNovel(targetUrl);
                    if (novel && (!Array.isArray(novel.chapters) || novel.chapters.length === 0) && fnParsePage) {
                      try {
                        const pgRes = await fnParsePage(novel.path || targetUrl, "1");
                        if (pgRes && Array.isArray(pgRes.chapters)) novel.chapters = pgRes.chapters;
                      } catch (_) {}
                    }
                    window.ApertureBridge.submitResult(JSON.stringify({ detail: novel }));
                    return;
                  }
                  if (fnGetDetail) {
                    let det = await fnGetDetail(targetUrl, { category: cat });
                    const fnGetChapters = __pickFn("getChapters") || __pickFn("findChapters") || __pickFn("extractChapters");
                    if (det && (!Array.isArray(det.chapters) || det.chapters.length === 0) && (!Array.isArray(det.episodes) || det.episodes.length === 0)) {
                      if (fnGetChapters) {
                        try { det.chapters = await fnGetChapters(targetUrl); } catch (_) {}
                      } else if (fnGetEpisodes) {
                        try { det.episodes = await fnGetEpisodes(targetUrl, { category: cat }); } catch (_) {}
                      }
                    }
                    window.ApertureBridge.submitResult(JSON.stringify({ detail: __normDetail(det) }));
                    return;
                  }
                  if (fnExtractDetails || fnExtractEpisodes || fnExtractChapters) {
                    let det = fnExtractDetails ? await fnExtractDetails(targetUrl) : null;
                    if (Array.isArray(det)) det = det[0] || {};
                    det = det && typeof det === "object" ? Object.assign({}, det) : { title: __inv.title || "", url: targetUrl };
                    if (fnExtractEpisodes) {
                      try { det.episodes = await fnExtractEpisodes(targetUrl); } catch (_) {}
                    } else if (fnExtractChapters) {
                      try { det.chapters = await fnExtractChapters(targetUrl); } catch (_) {}
                    }
                    window.ApertureBridge.submitResult(JSON.stringify({ detail: __normDetail(det) }));
                    return;
                  }
                  if (fnFindEpisodes || fnFindChapters) {
                    const list = fnFindEpisodes ? await fnFindEpisodes(targetUrl) : await fnFindChapters(targetUrl);
                    window.ApertureBridge.submitResult(JSON.stringify({ detail: { title: __inv.title || "", url: targetUrl, episodes: Array.isArray(list) ? list : [] } }));
                    return;
                  }
                  window.ApertureBridge.submitResult(JSON.stringify({ error: "No detail/episodes method found in plugin." }));
                  return;
                }

                function __extractSkipFields(obj, target) {
                  if (!obj || typeof obj !== "object") return;
                  var keys = [
                    "skipTimings", "skip_timings", "skipSegments", "skip_segments",
                    "skipTimes", "skip_times", "skips", "segments", "timestamps",
                    "timeStamps", "chapters", "intros", "introOutro", "intro_outro",
                    "intro", "op", "opening", "outro", "ed", "ending",
                    "recap", "credits", "endCredits", "end_credits", "post_credits",
                    "introStart", "intro_start", "introEnd", "intro_end",
                    "outroStart", "outro_start", "outroEnd", "outro_end",
                    "opStart", "op_start", "opEnd", "op_end",
                    "edStart", "ed_start", "edEnd", "ed_end"
                  ];
                  keys.forEach(function(k) {
                    if (obj[k] !== undefined && obj[k] !== null && target[k] === undefined) {
                      target[k] = obj[k];
                    }
                  });
                  if (obj.data && typeof obj.data === "object") {
                    __extractSkipFields(obj.data, target);
                  }
                }

                if (__inv.mode === "episodeStreams") {
                  const epUrl = String(__inv.episodeUrl || __inv.subjectId || __inv.id || "");
                  const fnGetVideo = __pickFn("getVideoSources");
                  const fnExtractStream = __pickFn("extractStreamUrl");
                  const fnFindServer = __pickFn("findEpisodeServer");
                  const fnGetSettings = __pickFn("getSettings");
                  const fnGetStreams = __pickFn("getStreams");
                  let rawResult = null;
                  if (fnGetVideo) {
                    rawResult = await fnGetVideo(epUrl);
                  } else if (fnExtractStream) {
                    rawResult = await fnExtractStream(epUrl);
                  } else if (fnFindServer) {
                    let serverNames = ["default"];
                    if (fnGetSettings) {
                      try {
                        const s = await fnGetSettings();
                        if (s && Array.isArray(s.episodeServers) && s.episodeServers.length > 0) serverNames = s.episodeServers;
                      } catch (_) {}
                    }
                    const collected = [];
                    const srvSkipCarry = {};
                    const epObj = { id: epUrl, url: epUrl, season: __inv.season || 1, number: __inv.episode || 1, title: __inv.title || "", provider: __inv.providerId || "" };
                    for (let i = 0; i < serverNames.length; i++) {
                      try {
                        const srv = await fnFindServer(epObj, serverNames[i]);
                        if (srv && typeof srv === "object") {
                          __extractSkipFields(srv, srvSkipCarry);
                        }
                        if (srv && Array.isArray(srv.videoSources)) {
                          srv.videoSources.forEach(function(vs) {
                            const merged = Object.assign({ headers: srv.headers || {} }, vs);
                            __extractSkipFields(srv, merged);
                            collected.push(merged);
                          });
                        }
                      } catch (_) {}
                    }
                    rawResult = Object.assign({ streams: collected }, srvSkipCarry);
                  } else if (fnGetStreams) {
                    rawResult = await fnGetStreams(epUrl, "tv", __inv.season || 1, __inv.episode || 1);
                  } else {
                    window.ApertureBridge.submitResult(JSON.stringify({ error: "No episode stream method found in plugin." }));
                    return;
                  }
                  let resolvedStreams = [];
                  let resolvedSubtitles = [];
                  if (typeof rawResult === "string") {
                    try {
                      const maybeJson = JSON.parse(rawResult);
                      rawResult = maybeJson;
                    } catch (_) {
                      resolvedStreams = [{ url: rawResult, quality: "Auto" }];
                    }
                  }
                  const __mergeStreamHeaders = function(baseHeaders, item) {
                    if (typeof item === "string") {
                      return { url: item, quality: "Auto", headers: baseHeaders || {} };
                    }
                    if (!item || typeof item !== "object") return item;
                    const mergedHdrs = Object.assign({}, baseHeaders || {}, item.headers || {});
                    return Object.assign({}, item, { headers: mergedHdrs });
                  };
                  if (Array.isArray(rawResult)) {
                    resolvedStreams = rawResult.map(function(it) { return __mergeStreamHeaders({}, it); });
                  } else if (rawResult && typeof rawResult === "object") {
                    const topHeaders = (rawResult.headers && typeof rawResult.headers === "object") ? rawResult.headers : {};
                    if (Array.isArray(rawResult.streams)) {
                      resolvedStreams = rawResult.streams.map(function(it) { return __mergeStreamHeaders(topHeaders, it); });
                    } else if (Array.isArray(rawResult.videoSources)) {
                      resolvedStreams = rawResult.videoSources.map(function(vs) { return __mergeStreamHeaders(topHeaders, vs); });
                    } else if (Array.isArray(rawResult.sources)) {
                      resolvedStreams = rawResult.sources.map(function(vs) { return __mergeStreamHeaders(topHeaders, vs); });
                    } else if (rawResult.streams && typeof rawResult.streams === "object") {
                      Object.keys(rawResult.streams).forEach(function(k) {
                        const entry = rawResult.streams[k];
                        if (typeof entry === "string" && entry) {
                          resolvedStreams.push({ url: entry, quality: k, headers: topHeaders });
                        } else if (entry && typeof entry === "object") {
                          resolvedStreams.push(Object.assign({ quality: k }, __mergeStreamHeaders(topHeaders, entry)));
                        }
                      });
                    } else if (rawResult.stream) {
                      resolvedStreams = [{
                        url: rawResult.stream,
                        quality: rawResult.quality || "Auto",
                        container: rawResult.container || "",
                        mimeType: rawResult.mimeType || rawResult.mime_type || "",
                        headers: topHeaders
                      }];
                    } else if (rawResult.url || rawResult.link || rawResult.file) {
                      resolvedStreams = [__mergeStreamHeaders(topHeaders, rawResult)];
                    }
                    if (Array.isArray(rawResult.subtitles)) resolvedSubtitles = rawResult.subtitles;
                  }
                  if (!resolvedSubtitles.length) {
                    resolvedStreams.forEach(function(st) {
                      if (st && Array.isArray(st.subtitles)) {
                        resolvedSubtitles = resolvedSubtitles.concat(st.subtitles);
                      }
                    });
                  }
                  const epOut = {
                    streams: resolvedStreams,
                    subtitles: resolvedSubtitles,
                    headers: (rawResult && typeof rawResult === "object" && !Array.isArray(rawResult) && rawResult.headers && typeof rawResult.headers === "object")
                      ? rawResult.headers
                      : {}
                  };
                  __extractSkipFields(rawResult, epOut);
                  window.ApertureBridge.submitResult(JSON.stringify(epOut));
                  return;
                }

                // Stream resolution dispatch across Nuvio / Zangetsu / Sora / Seanime contracts
                let rawResult = null;
                const fnGetStreams = __pickFn("getStreams");
                const fnGetVideo = __pickFn("getVideoSources");
                const fnExtractStream = __pickFn("extractStreamUrl");
                const fnFindServer = __pickFn("findEpisodeServer");
                if (fnGetStreams) {
                  rawResult = await fnGetStreams(__inv.id, __inv.mediaType, __inv.season, __inv.episode);
                } else if (fnGetVideo) {
                  const directId = String(__inv.subjectId || __inv.id || "");
                  if (directId.indexOf("://") !== -1) {
                    rawResult = await fnGetVideo(directId, { fast: true });
                  } else {
                    const queryTitle = String(__inv.title || "").trim();
                    const fnSearch = __pickFn("search");
                    const fnGetDetail = __pickFn("getDetail");
                    const fnGetEpisodes = __pickFn("getEpisodes");
                    if (!queryTitle || !fnSearch || (!fnGetDetail && !fnGetEpisodes)) {
                      window.ApertureBridge.submitResult(JSON.stringify({ streams: [], subtitles: [] }));
                      return;
                    }
                    const __extractYear = function(val) {
                      if (val === undefined || val === null) return null;
                      const m = String(val).match(/\b((?:19|20)\d{2})\b/);
                      if (!m) return null;
                      const n = Number(m[1]);
                      return (n >= 1900 && n <= 2100) ? n : null;
                    };
                    const __candYear = function(it) {
                      if (!it || typeof it !== "object") return null;
                      return __extractYear(it.year)
                        || __extractYear(it.releaseYear)
                        || __extractYear(it.releaseDate)
                        || __extractYear(it.firstAirDate)
                        || __extractYear(it.airDate)
                        || __extractYear(it.title || it.name);
                    };
                    const __normType = function(raw, it) {
                      const t = String(raw || "").toLowerCase().trim();
                      if (t === "movie" || t === "film" || t === "movies") return "movie";
                      if (t === "series" || t === "tv" || t === "tv_series" || t === "tv-series" || t === "show" || t === "tvshow" || t === "tv show" || t === "anime" || t === "season") return "series";
                      if (it && typeof it === "object") {
                        const st = Number(it.subjectType);
                        if (st === 1) return "movie";
                        if (st === 2 || st === 5 || st === 10) return "series";
                        const u = String(it.url || it.id || "").toLowerCase();
                        if (/\/(?:movie|movies|film)\//.test(u)) return "movie";
                        if (/\/(?:series|tv|show|shows)\//.test(u)) return "series";
                      }
                      return "";
                    };
                    const __normTitle = function(s) {
                      let out = String(s || "");
                      out = out.replace(/&/g, " and ");
                      out = out.replace(/[\[\(][^\]\)]*\b(?:hindi|english|tamil|telugu|malayalam|kannada|bengali|marathi|punjabi|dual\s*audio|sub(?:bed)?|dub(?:bed)?|eng|4k|uhd|hd|cam|ts|rip|webrip|bluray|hdr|hevc|x264|x265|dv|(?:19|20)\d{2})\b[^\]\)]*[\]\)]/gi, " ");
                      out = out.replace(/[\[\(]\s*s\d{1,2}(?:\s*[-–—to]+\s*s?\d{1,2})?\s*[\]\)]/gi, " ");
                      out = out.replace(/\bs0?[1-9]\d?\s*[-–—]\s*s?0?[1-9]\d?\b/gi, " ");
                      out = out.replace(/\bs0?[1-9]\d?\b/gi, " ");
                      out = out.replace(/[^a-z0-9]+/gi, " ").toLowerCase().trim();
                      out = out.replace(/^the\s+/, "");
                      return out;
                    };
                    const targetType = __inv.mediaType === "movie" ? "movie" : "series";
                    const targetYear = __extractYear(__inv.year);
                    const targetNorm = __normTitle(queryTitle);
                    const targetMentionsMovie = /\bmovie\b/i.test(queryTitle);
                    if (!targetNorm) {
                      window.ApertureBridge.submitResult(JSON.stringify({ streams: [], subtitles: [] }));
                      return;
                    }
                    const searchOpts = { type: targetType };
                    if (targetYear) searchOpts.year = targetYear;
                    const hits = await fnSearch(queryTitle, 1, searchOpts);
                    const list = Array.isArray(hits) ? hits : (hits && Array.isArray(hits.items) ? hits.items : []);
                    if (!list.length) {
                      window.ApertureBridge.submitResult(JSON.stringify({ streams: [], subtitles: [] }));
                      return;
                    }
                    const anyHasType = list.some(function(it) {
                      return it && __normType(it.type || it.mediaType || it.kind || it.category, it) !== "";
                    });
                    const verified = [];
                    for (let i = 0; i < list.length; i++) {
                      const it = list[i];
                      if (!it || typeof it !== "object") continue;
                      const rawCandTitle = String(it.title || it.name || "");
                      if (__normTitle(rawCandTitle) !== targetNorm) continue;
                      const candType = __normType(it.type || it.mediaType || it.kind || it.category, it);
                      if (candType !== "" && candType !== targetType) continue;
                      if (anyHasType && candType === "") continue;
                      if (targetType === "series" && !targetMentionsMovie && /[\[\(\s]movie[\]\)\s]?$/i.test(rawCandTitle)) continue;
                      const candYear = __candYear(it);
                      if (targetYear && candYear && Math.abs(candYear - targetYear) > 1) continue;
                      const rank = (candType === targetType ? 4 : 0)
                        + (targetYear && candYear === targetYear ? 2 : (targetYear && candYear ? 1 : 0));
                      verified.push({ it: it, rank: rank });
                    }
                    if (!verified.length) {
                      window.ApertureBridge.submitResult(JSON.stringify({ streams: [], subtitles: [] }));
                      return;
                    }
                    verified.sort(function(a, b) { return b.rank - a.rank; });
                    const best = verified[0].it;
                    const itemUrl = String((best && (best.url || best.id)) || "");
                    if (!itemUrl) {
                      window.ApertureBridge.submitResult(JSON.stringify({ streams: [], subtitles: [] }));
                      return;
                    }
                    let eps = [];
                    if (fnGetDetail) {
                      const det = await fnGetDetail(itemUrl, { category: "sub" });
                      if (det && typeof det === "object") {
                        const detType = __normType(det.type || det.mediaType || det.kind || det.category, det);
                        if (detType !== "" && detType !== targetType) {
                          window.ApertureBridge.submitResult(JSON.stringify({ streams: [], subtitles: [] }));
                          return;
                        }
                        const detYear = __candYear(det);
                        if (targetYear && detYear && Math.abs(detYear - targetYear) > 1) {
                          window.ApertureBridge.submitResult(JSON.stringify({ streams: [], subtitles: [] }));
                          return;
                        }
                        if (Array.isArray(det.episodes)) eps = det.episodes;
                      }
                    }
                    if (!eps.length && fnGetEpisodes) {
                      const epRes = await fnGetEpisodes(itemUrl, { category: "sub" });
                      if (Array.isArray(epRes)) eps = epRes;
                    }
                    if (!eps.length) {
                      window.ApertureBridge.submitResult(JSON.stringify({ streams: [], subtitles: [] }));
                      return;
                    }
                    const wantSeason = Number(__inv.season || 1);
                    const wantEp = Number(__inv.episode || 1);
                    let chosen = (targetType === "movie" && eps.length === 1)
                      ? eps[0]
                      : eps.find(function(ep) {
                          if (!ep) return false;
                          const epNum = Number(ep.number || ep.episode || ep.id);
                          if (epNum !== wantEp) return false;
                          const epSe = Number(ep.season || ep.seasonNumber || 0);
                          return epSe <= 0 || epSe === wantSeason;
                        });
                    // Some anime/series providers split continuous episode lists (e.g. 1..500)
                    // into synthetic season buckets (e.g. 12 eps per season), so S1 E16 from
                    // a tracker may be tagged S2 E16 by the provider. Only match across seasons
                    // when episode numbers are globally unique (never restarts at 1 per season).
                    if (!chosen && wantEp > 0) {
                      const byEpOnly = eps.filter(function(ep) {
                        if (!ep) return false;
                        return Number(ep.number || ep.episode || ep.id) === wantEp;
                      });
                      if (byEpOnly.length === 1) {
                        const cand = byEpOnly[0];
                        const candSe = Number(cand.season || cand.seasonNumber || 0);
                        let minInCandSeason = Infinity;
                        const seenNums = {};
                        let hasDuplicateNum = false;
                        for (let i = 0; i < eps.length; i++) {
                          const e = eps[i];
                          if (!e) continue;
                          const n = Number(e.number || e.episode || e.id);
                          if (!isFinite(n) || n <= 0) continue;
                          if (seenNums[n]) { hasDuplicateNum = true; break; }
                          seenNums[n] = true;
                          const se = Number(e.season || e.seasonNumber || 0);
                          if (se === candSe && n < minInCandSeason) minInCandSeason = n;
                        }
                        if (!hasDuplicateNum && candSe > 1 && minInCandSeason > 1) {
                          chosen = cand;
                        }
                      }
                    }
                    if (!chosen) {
                      window.ApertureBridge.submitResult(JSON.stringify({ streams: [], subtitles: [] }));
                      return;
                    }
                    const epUrl = String((chosen && (chosen.url || chosen.id)) || "");
                    if (!epUrl) {
                      window.ApertureBridge.submitResult(JSON.stringify({ streams: [], subtitles: [] }));
                      return;
                    }
                    rawResult = await fnGetVideo(epUrl, { fast: true });
                  }
                } else if (fnExtractStream) {
                  rawResult = await fnExtractStream(__inv.subjectId || __inv.id);
                } else if (fnFindServer) {
                  rawResult = await fnFindServer({ id: __inv.subjectId || __inv.id, number: __inv.episode, title: __inv.title }, "default");
                } else if (typeof module.exports === "function") {
                  rawResult = await module.exports(__inv.id, __inv.mediaType, __inv.season, __inv.episode);
                } else {
                  window.ApertureBridge.submitResult(JSON.stringify({ error: "No supported stream export found (expected getStreams, getVideoSources, extractStreamUrl, or findEpisodeServer)." }));
                  return;
                }

                let resolvedStreams = [];
                let resolvedSubtitles = [];
                if (typeof rawResult === "string") {
                  try {
                    rawResult = JSON.parse(rawResult);
                  } catch (_) {
                    resolvedStreams = [{ url: rawResult, quality: "Auto" }];
                  }
                }
                const __mergeStreamHeaders2 = function(baseHeaders, item) {
                  if (typeof item === "string") {
                    return { url: item, quality: "Auto", headers: baseHeaders || {} };
                  }
                  if (!item || typeof item !== "object") return item;
                  const mergedHdrs = Object.assign({}, baseHeaders || {}, item.headers || {});
                  return Object.assign({}, item, { headers: mergedHdrs });
                };
                if (Array.isArray(rawResult)) {
                  resolvedStreams = rawResult.map(function(it) { return __mergeStreamHeaders2({}, it); });
                } else if (rawResult && typeof rawResult === "object") {
                  const topHeaders = (rawResult.headers && typeof rawResult.headers === "object") ? rawResult.headers : {};
                  if (Array.isArray(rawResult.streams)) {
                    resolvedStreams = rawResult.streams.map(function(it) { return __mergeStreamHeaders2(topHeaders, it); });
                  } else if (Array.isArray(rawResult.videoSources)) {
                    resolvedStreams = rawResult.videoSources.map(function(vs) { return __mergeStreamHeaders2(topHeaders, vs); });
                  } else if (Array.isArray(rawResult.sources)) {
                    resolvedStreams = rawResult.sources.map(function(vs) { return __mergeStreamHeaders2(topHeaders, vs); });
                  } else if (rawResult.stream) {
                    resolvedStreams = [{
                      url: rawResult.stream,
                      quality: rawResult.quality || "Auto",
                      container: rawResult.container || "",
                      mimeType: rawResult.mimeType || rawResult.mime_type || "",
                      headers: topHeaders
                    }];
                  } else if (rawResult.url || rawResult.link || rawResult.file) {
                    resolvedStreams = [__mergeStreamHeaders2(topHeaders, rawResult)];
                  }
                  if (Array.isArray(rawResult.subtitles)) resolvedSubtitles = rawResult.subtitles;
                }
                if (!resolvedSubtitles.length) {
                  resolvedStreams.forEach(function(st) {
                    if (st && Array.isArray(st.subtitles)) {
                      resolvedSubtitles = resolvedSubtitles.concat(st.subtitles);
                    }
                  });
                }
                const streamOut = {
                  streams: resolvedStreams,
                  subtitles: resolvedSubtitles,
                  headers: (rawResult && typeof rawResult === "object" && !Array.isArray(rawResult) && rawResult.headers && typeof rawResult.headers === "object")
                    ? rawResult.headers
                    : {}
                };
                __extractSkipFields(rawResult, streamOut);
                window.ApertureBridge.submitResult(JSON.stringify(streamOut));
              } catch (e) {
                window.ApertureBridge.submitResult(JSON.stringify({ error: String((e && e.message) || e || "Script execution error") }));
              }
            })();
            </script></body></html>
        """.trimIndent()
    }

    @Keep
    private class FetchBuffer(
        val text: String,
        val rawBytes: ByteArray,
    ) {
        @Volatile
        var cachedBase64: String? = null

        fun base64(): String =
            cachedBase64 ?: Base64.getEncoder().encodeToString(rawBytes).also { cachedBase64 = it }
    }

    @Keep
    private class JsSandboxBridge(
        private val webView: WebView,
        private val httpClient: OkHttpClient,
        private val scope: CoroutineScope,
        private val storagePrefix: String,
        private val prefs: SharedPreferences,
        private val appLogger: AppLogger,
        private val onResult: (String) -> Unit,
    ) {
        private val fetchBuffers = ConcurrentHashMap<Int, FetchBuffer>()
        private val mainHandler = Handler(Looper.getMainLooper())
        @Volatile
        private var disposed = false

        fun clearBuffers() {
            disposed = true
            fetchBuffers.clear()
        }

        @JavascriptInterface
        fun getFetchTextLength(requestId: Int): Int =
            fetchBuffers[requestId]?.text?.length ?: 0

        @JavascriptInterface
        fun readFetchTextChunk(requestId: Int, offset: Int, length: Int): String {
            val txt = fetchBuffers[requestId]?.text ?: return ""
            if (offset < 0 || offset >= txt.length || length <= 0) return ""
            val end = minOf(offset + length, txt.length)
            return txt.substring(offset, end)
        }

        @JavascriptInterface
        fun getFetchBase64Length(requestId: Int): Int =
            fetchBuffers[requestId]?.base64()?.length ?: 0

        @JavascriptInterface
        fun readFetchBase64Chunk(requestId: Int, offset: Int, length: Int): String {
            val b64 = fetchBuffers[requestId]?.base64() ?: return ""
            if (offset < 0 || offset >= b64.length || length <= 0) return ""
            val end = minOf(offset + length, b64.length)
            return b64.substring(offset, end)
        }

        @JavascriptInterface
        fun releaseFetch(requestId: Int) {
            fetchBuffers.remove(requestId)
        }

        @JavascriptInterface
        fun fetchAsync(requestId: Int, rawUrl: String, optionsJson: String) {
            appLogger.i(TAG, "[JS fetch #$requestId] START $rawUrl")
            scope.launch {
                val safeUrl = AddonValidator.validateAddonEndpointUrl(rawUrl)
                if (safeUrl == null || TrackerBlocker.isBlockedUrl(safeUrl)) {
                    appLogger.w(TAG, "[JS fetch #$requestId] BLOCKED ($rawUrl)")
                    dispatchFetchDone(requestId, false, 403, "Forbidden", safeUrl.orEmpty(), "{}", "Blocked or invalid URL")
                    return@launch
                }
                runCatching {
                    val opts = runCatching { JSONObject(optionsJson) }.getOrNull()
                    val method = opts?.optString("method", "GET")?.uppercase(Locale.ROOT).orEmpty().ifBlank { "GET" }
                    val hdrBuilder = Headers.Builder()
                    val rawNonAsciiHeaders = linkedMapOf<String, String>()
                    var hasUserAgent = false
                    var explicitContentType: String? = null
                    opts?.optJSONObject("headers")?.let { hdrObj ->
                        val keys = hdrObj.keys()
                        while (keys.hasNext()) {
                            val rawKey = keys.next()
                            val k = rawKey.trim()
                            // Preserve exact header value bytes (do NOT trim trailing ISO-8859-1 whitespace such as 0xA0).
                            val v = hdrObj.optString(rawKey, "")
                            if (k.isNotEmpty() && v.isNotEmpty()) {
                                // Let OkHttp negotiate and transparently decompress Accept-Encoding;
                                // passing it explicitly disables OkHttp auto-decompression and leaks
                                // raw compressed bytes into JS response.text()/json().
                                if (k.equals("Accept-Encoding", ignoreCase = true)) continue
                                if (k.equals("User-Agent", ignoreCase = true)) hasUserAgent = true
                                if (k.equals("Content-Type", ignoreCase = true)) explicitContentType = v
                                if (RawIsoHttpSender.containsNonAsciiIsoByte(v)) {
                                    rawNonAsciiHeaders[k] = v
                                } else {
                                    hdrBuilder.add(k, v)
                                }
                            }
                        }
                    }
                    if (!hasUserAgent) {
                        hdrBuilder.add(
                            "User-Agent",
                            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36",
                        )
                    }
                    var bodyBytes: ByteArray? = null
                    val hasBody = method == "POST" || method == "PUT" || method == "PATCH"
                    if (hasBody) {
                        val bodyStr = opts?.optString("body", "").orEmpty()
                        val contentType = explicitContentType?.takeIf { it.isNotBlank() } ?: "application/json"
                        bodyBytes = bodyStr.toByteArray(Charsets.UTF_8)
                        if (rawNonAsciiHeaders.isNotEmpty() && explicitContentType == null) {
                            hdrBuilder.add("Content-Type", contentType)
                        }
                    }
                    val reqBuilder = Request.Builder()
                        .url(safeUrl)
                        .headers(hdrBuilder.build())
                    if (hasBody) {
                        val bodyStr = opts?.optString("body", "").orEmpty()
                        val contentType = explicitContentType?.takeIf { it.isNotBlank() } ?: "application/json"
                        reqBuilder.method(method, bodyStr.toRequestBody(contentType.toMediaTypeOrNull()))
                    } else {
                        reqBuilder.get()
                    }
                    val followRedirects = opts?.optBoolean("followRedirects", true) ?: true
                    val reqTimeoutMs = opts?.optLong("timeoutMs", 0L) ?: 0L
                    val callClient = if (!followRedirects || reqTimeoutMs > 0L) {
                        httpClient.newBuilder().apply {
                            if (!followRedirects) followRedirects(false)
                            if (reqTimeoutMs in 500L..30_000L) {
                                readTimeout(reqTimeoutMs, TimeUnit.MILLISECONDS)
                                callTimeout(reqTimeoutMs + 4_000L, TimeUnit.MILLISECONDS)
                            }
                        }.build()
                    } else {
                        httpClient
                    }
                    val builtRequest = reqBuilder.build()
                    val response = if (rawNonAsciiHeaders.isNotEmpty()) {
                        RawIsoHttpSender.execute(
                            okHttpClient = callClient,
                            req = builtRequest,
                            bodyBytes = bodyBytes,
                            rawNonAsciiHeaders = rawNonAsciiHeaders,
                            followRedirects = followRedirects,
                            maxResponseBytes = MAX_FETCH_BYTES,
                            allowRedirectUrl = { url ->
                                AddonValidator.validateAddonEndpointUrl(url) != null &&
                                    !TrackerBlocker.isBlockedUrl(url)
                            },
                        )
                    } else {
                        callClient.newCall(builtRequest).execute()
                    }
                    response.use { resp ->
                        val rawBytes = resp.body?.byteStream()?.use { input ->
                            val out = ByteArrayOutputStream()
                            val buf = ByteArray(8192)
                            var total = 0
                            while (total < MAX_FETCH_BYTES) {
                                val read = input.read(buf, 0, minOf(buf.size, MAX_FETCH_BYTES - total))
                                if (read <= 0) break
                                out.write(buf, 0, read)
                                total += read
                            }
                            out.toByteArray()
                        } ?: ByteArray(0)
                        val contentEncoding = resp.header("Content-Encoding")
                        val decodedBytes = decodeResponseBody(rawBytes, contentEncoding, MAX_FETCH_BYTES)
                        val wasDecompressed = decodedBytes !== rawBytes
                        val text = decodedBytes.toString(Charsets.UTF_8)
                        fetchBuffers[requestId] = FetchBuffer(text = text, rawBytes = decodedBytes)
                        appLogger.i(TAG, "[JS fetch #$requestId] $method $safeUrl -> HTTP ${resp.code} (${decodedBytes.size} B)")
                        val finalUrl = resp.request.url.toString()
                        val respHeaders = JSONObject()
                        for (i in 0 until resp.headers.size) {
                            val name = resp.headers.name(i)
                            if (wasDecompressed &&
                                (name.equals("Content-Encoding", ignoreCase = true) ||
                                    name.equals("Content-Length", ignoreCase = true))
                            ) {
                                continue
                            }
                            if (name.equals("Set-Cookie", ignoreCase = true)) {
                                val existing = respHeaders.optString("set-cookie", "")
                                val next = resp.headers.value(i)
                                respHeaders.put("set-cookie", if (existing.isEmpty()) next else "$existing, $next")
                            } else {
                                respHeaders.put(name, resp.headers.value(i))
                            }
                        }
                        dispatchFetchDone(
                            requestId = requestId,
                            ok = resp.isSuccessful,
                            status = resp.code,
                            statusText = resp.message,
                            finalUrl = finalUrl,
                            headersJson = respHeaders.toString(),
                            error = null,
                        )
                    }
                }.onFailure { err ->
                    appLogger.w(TAG, "JS fetch failed ($safeUrl): ${err.javaClass.simpleName}: ${err.message}")
                    dispatchFetchDone(requestId, false, 0, "", safeUrl, "{}", err.message ?: "Network error")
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
            error: String?,
        ) {
            val js = "typeof window.__onApertureFetchDone==='function' ? window.__onApertureFetchDone($requestId, $ok, $status, ${JSONObject.quote(statusText)}, ${JSONObject.quote(finalUrl)}, ${JSONObject.quote(headersJson)}, ${if (error == null) "null" else JSONObject.quote(error)}) : 'MISSING_HANDLER';"
            // CRITICAL: Never use webView.post() on an unattached headless WebView —
            // View.post() queues Runnables waiting for onAttachedToWindow(), which never fires!
            val posted = mainHandler.post {
                if (disposed) {
                    fetchBuffers.remove(requestId)
                    return@post
                }
                runCatching {
                    webView.evaluateJavascript(js) { evalRet ->
                        if (requestId <= 6 || evalRet == "\"MISSING_HANDLER\"") {
                            appLogger.i(TAG, "[JS fetch #$requestId] EVAL done ret=$evalRet")
                        }
                    }
                }.onFailure { err ->
                    appLogger.e(TAG, "[JS fetch #$requestId] evaluateJavascript failed: ${err.message}")
                    fetchBuffers.remove(requestId)
                }
            }
            if (!posted) {
                appLogger.w(TAG, "[JS fetch #$requestId] mainHandler.post returned false")
                fetchBuffers.remove(requestId)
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
            appLogger.i(TAG, "[JS] submitResult (${jsonResult.length} B)")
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
        const val CATALOG_EXECUTION_TIMEOUT_MS = 22_000L
        const val FAST_EXECUTION_TIMEOUT_MS = 8_000L
        private const val MAX_FETCH_BYTES = 2 * 1024 * 1024 // 2 MiB
        private const val MAX_EXTRACTORS_PER_ADDON = 24
        private const val MAX_SCRIPT_CACHE_ENTRIES = 32

        /**
         * Safely decodes gzip or deflate response payloads up to [maxBytes],
         * protecting against zip bombs and falling back to capped raw bytes on failure.
         */
        internal fun decodeResponseBody(
            rawBytes: ByteArray,
            contentEncoding: String?,
            maxBytes: Int = MAX_FETCH_BYTES,
        ): ByteArray {
            if (rawBytes.isEmpty()) return rawBytes
            val enc = contentEncoding?.trim()?.lowercase(Locale.ROOT).orEmpty()
            val hasGzipMagic = rawBytes.size >= 2 &&
                rawBytes[0] == 0x1f.toByte() &&
                rawBytes[1] == 0x8b.toByte()
            val isGzip = enc.contains("gzip") || (enc.isEmpty() && hasGzipMagic)
            val isDeflate = !isGzip && enc.contains("deflate")
            if (isGzip || isDeflate) {
                val decoded = runCatching {
                    val stream = if (isGzip) {
                        GZIPInputStream(ByteArrayInputStream(rawBytes))
                    } else {
                        InflaterInputStream(ByteArrayInputStream(rawBytes))
                    }
                    stream.use { input ->
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        while (out.size() < maxBytes) {
                            val read = input.read(buf, 0, minOf(buf.size, maxBytes - out.size()))
                            if (read <= 0) break
                            out.write(buf, 0, read)
                        }
                        out.toByteArray()
                    }
                }.getOrNull()
                if (decoded != null && decoded.isNotEmpty()) return decoded
            }
            return if (rawBytes.size > maxBytes) rawBytes.copyOf(maxBytes) else rawBytes
        }

        private val KNOWN_CONTAINERS = setOf(
            "hls", "m3u8", "mp4", "dash", "mpd", "mkv", "webm", "ts", "avi", "flv", "smooth", "ism", "embed", "iframe",
        )

        private val HEX_32_REGEX = Regex("^[0-9a-fA-F]{32}$")

        internal fun buildStreamInvocationJson(
            scriptFormat: String,
            tmdbOrImdbId: String,
            mediaType: String,
            season: Int,
            episode: Int,
            title: String,
            subjectId: String,
            year: String = "",
        ): String = JSONObject().apply {
            put("mode", "streams")
            put("format", scriptFormat)
            put("id", tmdbOrImdbId)
            put("subjectId", subjectId)
            put("mediaType", mediaType)
            put("season", season)
            put("episode", episode)
            put("title", title)
            StreamCandidateMatcher.extractYear(year)?.let { put("year", it) }
        }.toString()

        private fun parseClearKeysObject(obj: JsonObject?): Map<String, String> {
            if (obj == null) return emptyMap()
            val out = LinkedHashMap<String, String>()
            for ((rawKid, rawKey) in obj.entries) {
                val kid = rawKid.trim().lowercase(Locale.ROOT)
                val key = (rawKey as? JsonPrimitive)?.contentOrNull?.trim()?.lowercase(Locale.ROOT) ?: continue
                if (HEX_32_REGEX.matches(kid) && HEX_32_REGEX.matches(key)) {
                    out[kid] = key
                }
            }
            return out
        }

        private fun parseStreamHeadersMap(obj: JsonObject?): Map<String, String> {
            if (obj == null) return emptyMap()
            val out = LinkedHashMap<String, String>()
            for ((rawKey, rawVal) in obj.entries) {
                val trimmedKey = rawKey.trim()
                val valStr = (rawVal as? JsonPrimitive)?.contentOrNull?.trim() ?: continue
                if (trimmedKey.isEmpty() || valStr.isEmpty()) continue
                val canonicalKey = when (trimmedKey.lowercase(Locale.ROOT)) {
                    "referer" -> "Referer"
                    "origin" -> "Origin"
                    "user-agent" -> "User-Agent"
                    "cookie" -> "Cookie"
                    else -> trimmedKey
                }
                out[canonicalKey] = valStr
            }
            return out
        }

        internal fun parseJsResult(
            rawResultJson: String,
            providerId: String,
            providerName: String,
            json: Json,
        ): Pair<List<StreamSource>, String?> {
            val root = runCatching { json.parseToJsonElement(rawResultJson) as? JsonObject }.getOrNull()
                ?: return emptyList<StreamSource>() to "Invalid response from JS provider."
            val errMsg = (root["error"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            val rootSkipSegments = SkipSegmentParser.parseFromJsonObject(root)
            val rootHeaders = parseStreamHeadersMap(root["headers"] as? JsonObject)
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

                val headers = LinkedHashMap<String, String>(rootHeaders).apply {
                    putAll(parseStreamHeadersMap(obj["headers"] as? JsonObject))
                    listOf(
                        "Referer" to listOf("referer", "Referer"),
                        "Origin" to listOf("origin", "Origin"),
                        "User-Agent" to listOf("user-agent", "User-Agent", "userAgent"),
                        "Cookie" to listOf("cookie", "Cookie"),
                    ).forEach { (canonical, aliases) ->
                        if (keys.none { it.equals(canonical, ignoreCase = true) }) {
                            val fallbackVal = aliases.firstNotNullOfOrNull { alias ->
                                (obj[alias] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                            }
                            if (fallbackVal != null) {
                                put(canonical, fallbackVal)
                            }
                        }
                    }
                }

                val isM3u8Flag = (obj["isM3U8"] as? JsonPrimitive)?.booleanOrNull == true ||
                    (obj["isHls"] as? JsonPrimitive)?.booleanOrNull == true
                val rawContainer = ((obj["container"] as? JsonPrimitive)?.contentOrNull
                    ?: (obj["format"] as? JsonPrimitive)?.contentOrNull
                    ?: (obj["type"] as? JsonPrimitive)?.contentOrNull?.takeIf {
                        it.trim().lowercase(Locale.ROOT) in KNOWN_CONTAINERS
                    })
                    ?.trim()
                    .orEmpty()
                val container = when {
                    rawContainer.isNotEmpty() -> rawContainer.lowercase(Locale.ROOT)
                    isM3u8Flag -> "hls"
                    else -> ""
                }
                val mimeType = ((obj["mimeType"] as? JsonPrimitive)?.contentOrNull
                    ?: (obj["mime_type"] as? JsonPrimitive)?.contentOrNull
                    ?: (obj["mime"] as? JsonPrimitive)?.contentOrNull
                    ?: (obj["contentType"] as? JsonPrimitive)?.contentOrNull)
                    ?.trim()
                    .orEmpty()
                val kind = ((obj["kind"] as? JsonPrimitive)?.contentOrNull)?.trim().orEmpty()
                val audioLang = ((obj["audioLang"] as? JsonPrimitive)?.contentOrNull
                    ?: (obj["audio_lang"] as? JsonPrimitive)?.contentOrNull
                    ?: (obj["lang"] as? JsonPrimitive)?.contentOrNull)
                    ?.trim()
                    .orEmpty()
                val explicitLabel = ((obj["label"] as? JsonPrimitive)?.contentOrNull)?.trim().orEmpty()
                val directClearKeys = parseClearKeysObject(
                    (obj["clearKeys"] as? JsonObject) ?: (obj["clearkeys"] as? JsonObject),
                )
                val drmObj = obj["drm"] as? JsonObject
                val drmConfig = drmObj?.let { d ->
                    val scheme = ((d["scheme"] as? JsonPrimitive)?.contentOrNull
                        ?: (d["type"] as? JsonPrimitive)?.contentOrNull)
                        ?.trim()
                        .orEmpty()
                    val drmKeys = parseClearKeysObject(
                        (d["clearKeys"] as? JsonObject) ?: (d["clearkeys"] as? JsonObject),
                    )
                    if (scheme.isNotEmpty() || drmKeys.isNotEmpty()) {
                        StreamDrmConfig(scheme = scheme, clearKeys = drmKeys)
                    } else null
                }
                val resolvedClearKeys = if (directClearKeys.isNotEmpty()) {
                    directClearKeys
                } else if (drmConfig != null && drmConfig.scheme.equals("clearkey", ignoreCase = true)) {
                    drmConfig.clearKeys
                } else {
                    emptyMap()
                }
                val isLiveStream = kind.equals("live", ignoreCase = true)

                val streamSkipSegments = SkipSegmentParser.merge(
                    SkipSegmentParser.parseFromJsonObject(obj),
                    rootSkipSegments,
                )
                val lowerBaseMime = mimeType.lowercase(Locale.ROOT).substringBefore(';').trim()
                val format = when {
                    safeUrl.startsWith("magnet:", ignoreCase = true) -> "MAGNET"
                    container == "embed" || container == "iframe" ||
                        kind.equals("embed", ignoreCase = true) || kind.equals("iframe", ignoreCase = true) ||
                        lowerBaseMime == "text/html" -> "EMBED"
                    container == "hls" || container == "m3u8" ||
                        lowerBaseMime == "application/x-mpegurl" || lowerBaseMime == "application/vnd.apple.mpegurl" ||
                        lowerBaseMime == "video/x-mpegurl" || lowerBaseMime == "video/mpegurl" ||
                        safeUrl.contains(".m3u8", ignoreCase = true) -> "HLS"
                    container == "dash" || container == "mpd" ||
                        lowerBaseMime == "application/dash+xml" ||
                        safeUrl.contains(".mpd", ignoreCase = true) -> "DASH"
                    container == "smooth" || container == "ism" ||
                        lowerBaseMime == "application/vnd.ms-sstr+xml" ||
                        safeUrl.contains(".ism", ignoreCase = true) -> "SMOOTH"
                    container == "mkv" || lowerBaseMime == "video/x-matroska" ||
                        safeUrl.contains(".mkv", ignoreCase = true) -> "MKV"
                    container == "webm" || lowerBaseMime == "video/webm" ||
                        safeUrl.contains(".webm", ignoreCase = true) -> "WEBM"
                    container == "ts" || lowerBaseMime == "video/mp2t" ||
                        safeUrl.contains(".ts", ignoreCase = true) -> "TS"
                    container == "avi" || safeUrl.contains(".avi", ignoreCase = true) -> "AVI"
                    container == "flv" || safeUrl.contains(".flv", ignoreCase = true) -> "FLV"
                    container == "mp4" || lowerBaseMime == "video/mp4" -> "MP4"
                    else -> "MP4"
                }
                val displayQualityLabel = when {
                    isLiveStream && explicitLabel.isNotBlank() -> explicitLabel.take(64)
                    explicitLabel.isNotBlank() && qualityText.equals("auto", ignoreCase = true) -> explicitLabel.take(64)
                    resolution > 0 && !qualityText.equals("auto", ignoreCase = true) -> "${resolution}p"
                    else -> "Auto"
                }
                streams.add(
                    StreamSource(
                        id = "${providerId}_$idx",
                        url = safeUrl,
                        qualityLabel = displayQualityLabel,
                        resolution = if (qualityText.equals("auto", ignoreCase = true)) 0 else resolution,
                        format = format,
                        codec = rawTitle.take(80),
                        providerId = providerId,
                        providerName = providerName,
                        headers = headers,
                        skipSegments = streamSkipSegments,
                        container = container,
                        mimeType = mimeType,
                        kind = kind,
                        audioLang = audioLang,
                        label = explicitLabel.ifBlank { rawTitle },
                        clearKeys = resolvedClearKeys,
                        drm = drmConfig,
                    ),
                )
            }
            return streams.distinctBy { it.url } to errMsg
        }

        internal fun parseJsSkipSegments(
            rawResultJson: String,
            streams: List<StreamSource>,
            json: Json,
        ): List<SkipSegment> {
            val root = runCatching { json.parseToJsonElement(rawResultJson) as? JsonObject }.getOrNull()
            return SkipSegmentParser.merge(
                SkipSegmentParser.parseFromJsonObject(root),
                streams.flatMap { it.skipSegments },
            )
        }

        internal fun parseJsHomeSections(
            rawResultJson: String,
            fallbackSectionTitle: String,
            json: Json,
        ): Result<List<JsHomeSection>> {
            val root = runCatching { json.parseToJsonElement(rawResultJson) as? JsonObject }.getOrNull()
                ?: return Result.failure(IllegalStateException("Invalid home response from JS provider."))
            val errMsg = (root["error"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            if (errMsg != null) return Result.failure(IllegalStateException(errMsg))

            val rawSections = root["sections"] ?: return Result.success(emptyList())
            val result = mutableListOf<JsHomeSection>()
            when (rawSections) {
                is JsonArray -> {
                    val hasRowObjects = rawSections.any { el ->
                        val o = el as? JsonObject
                        o != null && (o["items"] is JsonArray || o["list"] is JsonArray)
                    }
                    if (hasRowObjects) {
                        rawSections.forEach { el ->
                            val rowObj = el as? JsonObject ?: return@forEach
                            val rowTitle = rowObj.str("title", "name", "heading").ifBlank { fallbackSectionTitle }
                            val items = parseCatalogArray(
                                (rowObj["items"] as? JsonArray) ?: (rowObj["list"] as? JsonArray),
                            )
                            if (items.isNotEmpty()) result.add(JsHomeSection(rowTitle, items))
                        }
                    } else {
                        val items = parseCatalogArray(rawSections)
                        if (items.isNotEmpty()) result.add(JsHomeSection(fallbackSectionTitle.ifBlank { "Featured" }, items))
                    }
                }
                is JsonObject -> {
                    val arr = (rawSections["items"] as? JsonArray)
                        ?: (rawSections["results"] as? JsonArray)
                        ?: (rawSections["data"] as? JsonArray)
                    val items = parseCatalogArray(arr)
                    if (items.isNotEmpty()) result.add(JsHomeSection(fallbackSectionTitle.ifBlank { "Featured" }, items))
                }
                else -> Unit
            }
            return Result.success(result)
        }

        internal fun parseJsCatalogItems(
            rawResultJson: String,
            json: Json,
        ): Result<List<JsCatalogItem>> {
            val root = runCatching { json.parseToJsonElement(rawResultJson) as? JsonObject }.getOrNull()
                ?: return Result.failure(IllegalStateException("Invalid search response from JS provider."))
            val errMsg = (root["error"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            if (errMsg != null) return Result.failure(IllegalStateException(errMsg))

            val rawItems = root["items"]
            val arr = when (rawItems) {
                is JsonArray -> rawItems
                is JsonObject -> (rawItems["items"] as? JsonArray)
                    ?: (rawItems["results"] as? JsonArray)
                    ?: (rawItems["data"] as? JsonArray)
                else -> null
            }
            return Result.success(parseCatalogArray(arr))
        }

        internal fun parseJsDetail(
            rawResultJson: String,
            fallbackUrl: String,
            fallbackTitle: String,
            json: Json,
        ): Result<JsMediaDetail> {
            val root = runCatching { json.parseToJsonElement(rawResultJson) as? JsonObject }.getOrNull()
                ?: return Result.failure(IllegalStateException("Invalid detail response from JS provider."))
            val errMsg = (root["error"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            if (errMsg != null) return Result.failure(IllegalStateException(errMsg))

            val obj = (root["detail"] as? JsonObject)
                ?: return Result.failure(IllegalStateException("JS provider returned empty detail."))
            val title = obj.str("title", "name", "englishTitle").ifBlank { fallbackTitle }.ifBlank { fallbackUrl }
            val url = obj.str("url", "path", "href", "id").ifBlank { fallbackUrl }
            val id = obj.str("id", "url", "path", "href").ifBlank { url }
            val cover = obj.str("cover", "image", "imageURL", "poster", "thumbnail")
            val backdrop = obj.str("backdrop", "banner", "cover").ifBlank { cover }
            val desc = obj.str("description", "summary", "synopsis", "intro")
            val status = obj.str("status")
            val type = obj.str("type")
            val genres = when (val g = obj["genres"] ?: obj["genre"]) {
                is JsonArray -> g.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } }
                is JsonPrimitive -> g.contentOrNull.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
                else -> emptyList()
            }

            fun parseJsEpisodeList(arr: JsonArray?, defaultSeason: Int): List<JsEpisodeItem> {
                if (arr == null) return emptyList()
                return arr.mapIndexedNotNull { idx, elem ->
                    val epObj = elem as? JsonObject ?: return@mapIndexedNotNull null
                    val epUrl = epObj.str("url", "href", "path", "id")
                    if (epUrl.isBlank()) return@mapIndexedNotNull null
                    val epTitleRaw = epObj.str("title", "name")
                    val inferredSeason = (epObj["season"] as? JsonPrimitive)?.intOrNull
                        ?: (epObj["seasonNumber"] as? JsonPrimitive)?.intOrNull
                        ?: Regex("""\bS(\d{1,2})E\d+""", RegexOption.IGNORE_CASE).find(epTitleRaw)?.groupValues?.getOrNull(1)?.toIntOrNull()
                        ?: Regex("""\bSeason\s+(\d{1,2})\b""", RegexOption.IGNORE_CASE).find(epTitleRaw)?.groupValues?.getOrNull(1)?.toIntOrNull()
                        ?: defaultSeason
                    val rawNum = (epObj["number"] as? JsonPrimitive)?.doubleOrNull?.toInt()
                        ?: (epObj["episodeNumber"] as? JsonPrimitive)?.intOrNull
                        ?: (epObj["episode"] as? JsonPrimitive)?.intOrNull
                        ?: (epObj["chapterNumber"] as? JsonPrimitive)?.doubleOrNull?.toInt()
                        ?: Regex("""\bS\d{1,2}E(\d+)\b""", RegexOption.IGNORE_CASE).find(epTitleRaw)?.groupValues?.getOrNull(1)?.toIntOrNull()
                        ?: Regex("""(\d+)""").find(epTitleRaw)?.groupValues?.getOrNull(1)?.toIntOrNull()
                        ?: (idx + 1)
                    val epTitle = epTitleRaw.ifBlank { "Episode $rawNum" }
                    val epId = epObj.str("id", "url", "href", "path").ifBlank { epUrl }
                    val rawThumb = epObj.str("thumbnail", "still", "image", "imageURL", "poster", "cover", "img")
                    val epThumb = when {
                        rawThumb.startsWith("https://", ignoreCase = true) ||
                            rawThumb.startsWith("http://", ignoreCase = true) -> rawThumb
                        rawThumb.startsWith("//") -> "https:$rawThumb"
                        else -> ""
                    }
                    val epVolume = epObj.str("volume", "vol")
                    val epDate = epObj.str("date", "dateUpload", "releaseDate", "updatedAt", "publishedAt")
                    val epLanguage = epObj.str("language", "lang", "translatedLanguage", "translated_language", "locale")
                        .trim()
                        .lowercase(Locale.ROOT)
                    val epScanlator = epObj.str("scanlator", "scanlationGroup", "group", "translator")
                        .trim()
                    JsEpisodeItem(
                        id = epId,
                        title = epTitle,
                        number = rawNum.coerceAtLeast(1),
                        url = epUrl,
                        season = inferredSeason.coerceAtLeast(1),
                        thumbnailUrl = epThumb,
                        volume = epVolume,
                        date = epDate,
                        language = epLanguage,
                        scanlator = epScanlator,
                    )
                }
            }

            val seasonEpisodes = mutableListOf<JsEpisodeItem>()
            when (val rawSeasons = obj["seasons"]) {
                is JsonArray -> {
                    rawSeasons.forEachIndexed { sIdx, sElem ->
                        val sObj = sElem as? JsonObject ?: return@forEachIndexed
                        val sNum = (sObj["season"] as? JsonPrimitive)?.intOrNull
                            ?: (sObj["seasonNumber"] as? JsonPrimitive)?.intOrNull
                            ?: (sObj["number"] as? JsonPrimitive)?.intOrNull
                            ?: (sIdx + 1)
                        val epsArr = (sObj["episodes"] as? JsonArray) ?: (sObj["data"] as? JsonArray)
                        seasonEpisodes.addAll(parseJsEpisodeList(epsArr, sNum.coerceAtLeast(1)))
                    }
                }
                is JsonObject -> {
                    rawSeasons.forEach { (k, v) ->
                        val sNum = k.toIntOrNull()
                            ?: Regex("""(\d+)""").find(k)?.groupValues?.getOrNull(1)?.toIntOrNull()
                            ?: 1
                        val epsArr = v as? JsonArray
                            ?: (v as? JsonObject)?.get("episodes") as? JsonArray
                        seasonEpisodes.addAll(parseJsEpisodeList(epsArr, sNum.coerceAtLeast(1)))
                    }
                }
                else -> Unit
            }

            val rawChapters = obj["chapters"] as? JsonArray
            val rawEps = obj["episodes"] as? JsonArray
            val rawFallbackData = obj["data"] as? JsonArray
            val flatEpisodes = (parseJsEpisodeList(rawChapters, defaultSeason = 1) +
                parseJsEpisodeList(rawEps, defaultSeason = 1) +
                if (rawChapters == null && rawEps == null) parseJsEpisodeList(rawFallbackData, defaultSeason = 1) else emptyList())
            val episodes = (seasonEpisodes + flatEpisodes)
                .distinctBy { "${it.season}:${it.number}:${it.url}" }
                .sortedWith(compareBy<JsEpisodeItem> { it.season }.thenBy { it.number })

            val rawCastArr = (obj["cast"] as? JsonArray)
                ?: (obj["actors"] as? JsonArray)
                ?: (obj["characters"] as? JsonArray)
            val cast = rawCastArr?.mapIndexedNotNull { idx, elem ->
                when (elem) {
                    is JsonObject -> {
                        val name = elem.str("name", "actor", "fullName")
                        if (name.isBlank()) null else {
                            CastMember(
                                id = elem.str("id").ifBlank { "js_cast_$idx" },
                                name = name,
                                character = elem.str("character", "role"),
                                avatarUrl = elem.str("avatar", "image", "photo", "avatarUrl").ifBlank { null },
                            )
                        }
                    }
                    is JsonPrimitive -> {
                        val name = elem.contentOrNull?.trim().orEmpty()
                        if (name.isBlank()) null else CastMember("js_cast_$idx", name, "", null)
                    }
                    else -> null
                }
            }?.deduplicatedByName()?.take(24) ?: emptyList()

            val releaseYear = Regex("""\b(19\d{2}|20\d{2})\b""")
                .find(obj.str("year", "releaseYear", "releaseDate", "aired"))
                ?.groupValues?.getOrNull(1).orEmpty()
            val rating = obj.str("rating", "score", "imdbRating")
            val runtimeMinutes = Regex("""(\d+)""")
                .find(obj.str("runtime", "duration"))
                ?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 600) ?: 0

            return Result.success(
                JsMediaDetail(
                    id = id,
                    title = title,
                    url = url,
                    cover = cover,
                    backdrop = backdrop,
                    description = desc,
                    status = status,
                    genres = genres,
                    type = type,
                    episodes = episodes,
                    cast = cast,
                    releaseYear = releaseYear,
                    rating = rating,
                    runtimeMinutes = runtimeMinutes,
                ),
            )
        }

        private fun parseCatalogArray(arr: JsonArray?): List<JsCatalogItem> {
            if (arr == null) return emptyList()
            return arr.mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val title = obj.str("title", "name", "englishTitle").trim()
                val url = obj.str("url", "href", "path", "id").trim()
                if (title.isEmpty() || url.isEmpty()) return@mapNotNull null
                val id = obj.str("id", "url", "href", "path").ifBlank { url }
                val cover = obj.str("cover", "image", "imageURL", "poster", "thumbnail")
                val type = obj.str("type")
                val desc = obj.str("description", "summary", "intro")
                JsCatalogItem(
                    id = id,
                    title = title,
                    url = url,
                    cover = cover,
                    type = type,
                    description = desc,
                )
            }.distinctBy { it.url.ifBlank { it.id } }
        }

        private fun JsonObject.str(vararg keys: String): String {
            for (k in keys) {
                val v = (this[k] as? JsonPrimitive)?.contentOrNull?.trim()
                if (!v.isNullOrBlank()) return v
            }
            return ""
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
