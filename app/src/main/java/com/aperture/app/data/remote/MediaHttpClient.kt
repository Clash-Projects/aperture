package com.aperture.app.data.remote

import com.aperture.app.data.addon.AddonManifest
import com.aperture.app.data.addon.AddonRepository
import com.aperture.app.data.addon.AddonValidator
import com.aperture.app.data.logging.AppLogger
import com.aperture.app.data.remote.model.ApiEnvelope
import com.aperture.app.data.remote.model.H5PlayDataModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.SSLSocket

class ApiException(message: String, cause: Throwable? = null) : Exception(message, cause)

data class ResolvedPlayResult(
    val data: H5PlayDataModel,
    val referer: String,
    val rawJson: String = "",
)

@Singleton
class MediaHttpClient @Inject constructor(
    val okHttpClient: OkHttpClient,
    val json: Json,
    private val appLogger: AppLogger,
    private val addonRepository: AddonRepository,
) {
    private data class AddonBinding(
        val signature: String,
        val manifest: AddonManifest,
        val apiBase: String,
        val hostPool: List<String>,
        val searchPath: String,
        val detailPath: String,
        val homePath: String,
        val embedOrigin: String,
    )

    private val bindingLock = Any()
    @Volatile
    private var activeBinding: AddonBinding? = null

    private val tokenMutex = Mutex()
    private val homeFetchMutex = Mutex()
    private val hostTokens = ConcurrentHashMap<String, String>()
    private val tokenAttemptTimestamps = ConcurrentHashMap<String, Long>()
    private val tokenRetryCooldownMs = 2_500L

    private data class HostFailure(val count: Int, val coolingUntilMs: Long)
    private val hostFailures = ConcurrentHashMap<String, HostFailure>()
    private val hostCooldownMs = 60_000L

    @Volatile
    var activeHost: String = ""
        private set

    @Volatile
    private var cachedPlayerDomain: String? = null
    @Volatile
    private var playerDomainExpiresAtMs: Long = 0L

    private data class CacheEntry(val dataJson: String, val expiresAtMs: Long)
    private val responseCache = ConcurrentHashMap<String, CacheEntry>()
    private val cacheTtlMs = 5 * 60 * 1000L

    private data class PlayCacheEntry(val result: ResolvedPlayResult, val expiresAtMs: Long)
    private val streamCache = ConcurrentHashMap<String, PlayCacheEntry>()
    private val streamCacheTtlMs = 30_000L

    fun clearCache() {
        responseCache.clear()
        streamCache.clear()
        cachedPlayerDomain = null
        playerDomainExpiresAtMs = 0L
    }

    private fun clearAllState() {
        clearCache()
        hostTokens.clear()
        tokenAttemptTimestamps.clear()
        hostFailures.clear()
        activeHost = ""
    }

    fun getCacheSizeBytes(): Long = responseCache.values.sumOf { it.dataJson.length.toLong() * 2L }

    suspend fun isAddonConfigured(): Boolean = resolveBinding() != null

    suspend fun currentHomePath(): String =
        requireBinding().homePath

    suspend fun currentSearchPath(): String =
        requireBinding().searchPath

    suspend fun currentDetailPath(): String =
        requireBinding().detailPath

    suspend fun ensureInitialized(force: Boolean = false) {
        val binding = resolveBinding() ?: return
        val host = activeHost.takeIf { it.isNotBlank() } ?: binding.hostPool.firstOrNull().orEmpty()
        if (host.isBlank()) return
        if (force) {
            hostTokens.remove(host)
            tokenAttemptTimestamps.remove(host)
        }
        getBearerToken(binding, host)
    }

    private suspend fun resolveBinding(): AddonBinding? {
        val manifest = addonRepository.getActiveCatalogAddon()?.manifest

        if (manifest == null) {
            synchronized(bindingLock) {
                if (activeBinding != null || activeHost.isNotEmpty()) {
                    activeBinding = null
                    clearAllState()
                }
            }
            return null
        }

        val apiBase = manifest.baseUrl.trim().trimEnd('/')
        val searchPath = normalizeEndpointPath(manifest.endpoints.searchPath, apiBase, MediaApiConfig.SEARCH_PATH)
        val detailPath = normalizeEndpointPath(manifest.endpoints.detailPath, apiBase, MediaApiConfig.DETAIL_PATH)
        val homePath = normalizeEndpointPath(manifest.endpoints.homePath, apiBase, MediaApiConfig.HOME_PATH)
        val embedTemplate = manifest.endpoints.embedPageTemplate.trim()
        val embedOrigin = AddonValidator.extractOrigin(embedTemplate).orEmpty()
        val embedHost = AddonValidator.extractHost(embedTemplate)
        val apiHost = AddonValidator.extractHost(apiBase)

        val cleanAllowedHosts = manifest.allowedEmbedHosts
            .map { it.trim().lowercase(Locale.ROOT).trimEnd('.') }
            .filter { it.isNotEmpty() }
            .distinct()

        val hostPool = cleanAllowedHosts
            .filter { it != embedHost && it != apiHost }
            .ifEmpty { cleanAllowedHosts.filter { it != embedHost } }
            .ifEmpty { listOfNotNull(apiHost) }

        val signature = buildString {
            append(manifest.id).append('|')
            append(apiBase).append('|')
            append(searchPath).append('|')
            append(detailPath).append('|')
            append(homePath).append('|')
            append(embedTemplate).append('|')
            append(hostPool.joinToString(","))
        }

        synchronized(bindingLock) {
            val current = activeBinding
            if (current != null && current.signature == signature) {
                return current
            }
            clearAllState()
            val created = AddonBinding(
                signature = signature,
                manifest = manifest,
                apiBase = apiBase,
                hostPool = hostPool,
                searchPath = searchPath,
                detailPath = detailPath,
                homePath = homePath,
                embedOrigin = embedOrigin,
            )
            activeBinding = created
            activeHost = hostPool.firstOrNull().orEmpty()
            return created
        }
    }

    private suspend fun requireBinding(): AddonBinding =
        resolveBinding() ?: throw ApiException(NO_ADDON_MESSAGE)

    private suspend fun getBearerToken(binding: AddonBinding, host: String): String {
        hostTokens[host]?.let { return it }
        val lastAttempt = tokenAttemptTimestamps[host]
        if (lastAttempt != null && System.currentTimeMillis() - lastAttempt < tokenRetryCooldownMs) {
            return ""
        }
        return tokenMutex.withLock {
            hostTokens[host]?.let { return@withLock it }
            val recheck = tokenAttemptTimestamps[host]
            if (recheck != null && System.currentTimeMillis() - recheck < tokenRetryCooldownMs) {
                return@withLock ""
            }
            val token = fetchToken(binding, host)
            if (token.isNotBlank()) {
                tokenAttemptTimestamps.remove(host)
            } else {
                tokenAttemptTimestamps[host] = System.currentTimeMillis()
            }
            token
        }
    }

    private suspend fun fetchToken(binding: AddonBinding, host: String): String = homeFetchMutex.withLock {
        hostTokens[host]?.let { return@withLock it }
        withContext(Dispatchers.IO) {
            val url = "${binding.apiBase}${binding.homePath}?host=${encode(host)}"
            val req = Request.Builder()
                .url(url)
                .headers(buildBffHeaders(url = url, host = host, token = ""))
                .get()
                .build()

            try {
                executeBffRequest(req, bodyBytes = null).use { resp ->
                    val rawBody = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        appLogger.w(
                            "MediaHttpClient",
                            "Home token fetch failed url=$url status=${resp.code} body=${rawBody.take(180)}",
                        )
                        return@use ""
                    }
                    val token = extractTokenFromHeaders(resp)
                    if (token.isNotBlank()) {
                        hostTokens[host] = token
                    }
                    if (rawBody.isNotBlank()) {
                        runCatching { unwrapEnvelope(rawBody) }.onSuccess { unwrapped ->
                            responseCache[binding.homePath] = CacheEntry(
                                dataJson = unwrapped,
                                expiresAtMs = System.currentTimeMillis() + cacheTtlMs,
                            )
                            recordHostSuccess(host)
                        }
                    }
                    token
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                appLogger.w("MediaHttpClient", "Home token fetch error url=$url msg=${t.message}")
                ""
            }
        }
    }

    private fun extractTokenFromHeaders(resp: okhttp3.Response): String {
        val xUser = resp.header("x-user")
        if (!xUser.isNullOrBlank()) {
            runCatching {
                val obj = json.parseToJsonElement(xUser).jsonObject
                val tok = obj["token"]?.jsonPrimitive?.content
                if (!tok.isNullOrBlank()) return tok
            }
        }
        for (cookie in resp.headers("set-cookie")) {
            val match = Regex("token=([^;]+)").find(cookie)
            if (match != null) return match.groupValues[1]
        }
        return ""
    }

    private fun orderedHosts(binding: AddonBinding, customHostPool: List<String>? = null): List<String> {
        val now = System.currentTimeMillis()
        val pool = if (!customHostPool.isNullOrEmpty()) {
            customHostPool
        } else {
            val current = activeHost.takeIf { it.isNotBlank() && it in binding.hostPool }
            buildList {
                if (current != null) add(current)
                binding.hostPool.filterTo(this) { it != current }
            }
        }
        val healthy = mutableListOf<String>()
        val cooling = mutableListOf<String>()
        for (rawHost in pool) {
            val clean = rawHost.removePrefix("https://").removePrefix("http://").trimEnd('/')
            if (clean.isEmpty()) continue
            val failure = hostFailures[clean]
            if (failure != null && failure.count >= 3 && now < failure.coolingUntilMs) {
                cooling.add(clean)
            } else {
                healthy.add(clean)
            }
        }
        return healthy + cooling
    }

    private fun recordHostFailure(host: String) {
        val current = hostFailures[host]?.count ?: 0
        hostFailures[host] = HostFailure(current + 1, System.currentTimeMillis() + hostCooldownMs)
    }

    private fun recordHostSuccess(host: String) {
        hostFailures.remove(host)
        activeHost = host
    }

    suspend fun <T> get(
        path: String,
        params: Map<String, String> = emptyMap(),
        serializer: KSerializer<T>,
        useCache: Boolean = true,
        customHostPool: List<String>? = null,
    ): T {
        val binding = requireBinding()
        val normalizedPath = normalizeEndpointPath(path, binding.apiBase, binding.homePath)
        val fullPath = buildPathWithParams(normalizedPath, params)
        if (useCache) {
            val cached = responseCache[fullPath]
            if (cached != null && System.currentTimeMillis() < cached.expiresAtMs) {
                return json.decodeFromString(serializer, cached.dataJson)
            }
        }
        val dataJson = if (fullPath == binding.homePath) {
            homeFetchMutex.withLock {
                if (useCache) {
                    val coalesced = responseCache[fullPath]
                    if (coalesced != null && System.currentTimeMillis() < coalesced.expiresAtMs) {
                        return@withLock coalesced.dataJson
                    }
                }
                executeWithFallback(binding, "GET", fullPath, body = null, customHostPool = customHostPool).also { fresh ->
                    responseCache[fullPath] = CacheEntry(fresh, System.currentTimeMillis() + cacheTtlMs)
                }
            }
        } else {
            executeWithFallback(binding, "GET", fullPath, body = null, customHostPool = customHostPool).also { fresh ->
                if (useCache) {
                    responseCache[fullPath] = CacheEntry(fresh, System.currentTimeMillis() + cacheTtlMs)
                }
            }
        }
        return json.decodeFromString(serializer, dataJson)
    }

    suspend fun <T> post(
        path: String,
        bodyJson: String,
        serializer: KSerializer<T>,
        params: Map<String, String> = emptyMap(),
        customHostPool: List<String>? = null,
    ): T {
        val binding = requireBinding()
        val normalizedPath = normalizeEndpointPath(path, binding.apiBase, binding.searchPath)
        val fullPath = buildPathWithParams(normalizedPath, params)
        val dataJson = executeWithFallback(binding, "POST", fullPath, body = bodyJson, customHostPool = customHostPool)
        return json.decodeFromString(serializer, dataJson)
    }

    suspend fun getPlayerDomain(forceRefresh: Boolean = false): String {
        val binding = requireBinding()
        val now = System.currentTimeMillis()
        val cached = cachedPlayerDomain
        if (!forceRefresh && !cached.isNullOrBlank() && now < playerDomainExpiresAtMs) {
            return cached
        }
        val resolved = runCatching {
            val domainElem = get(
                path = MediaApiConfig.PLAYER_DOMAIN_PATH,
                serializer = JsonElement.serializer(),
                useCache = false,
            )
            (domainElem as? JsonPrimitive)?.content
        }.getOrNull()

        val fallbackOrigin = binding.embedOrigin.ifBlank {
            activeHost.takeIf { it.isNotBlank() }?.let { "https://$it" }.orEmpty()
        }
        val clean = resolved?.takeIf { it.startsWith("https://") }?.trimEnd('/')
            ?: fallbackOrigin
        if (clean.isNotBlank()) {
            cachedPlayerDomain = clean
            playerDomainExpiresAtMs = now + 5 * 60 * 1000L
        }
        return clean
    }

    suspend fun resolvePlay(
        subjectId: String,
        detailPath: String,
        season: Int,
        episode: Int,
    ): ResolvedPlayResult = withContext(Dispatchers.IO) {
        val binding = requireBinding()
        val se = season.coerceAtLeast(0)
        val ep = episode.coerceAtLeast(0)
        val cacheKey = "${binding.manifest.id}_${subjectId}_${detailPath}_${se}_${ep}"
        val cached = streamCache[cacheKey]
        if (cached != null && System.currentTimeMillis() < cached.expiresAtMs) {
            return@withContext cached.result
        }

        val domain = getPlayerDomain(forceRefresh = false)
        val encodedSlug = encode(detailPath)
        val encodedSubjectId = encode(subjectId)
        val playPageReferer = buildPlayReferer(
            binding = binding,
            domain = domain,
            subjectId = subjectId,
            detailPath = detailPath,
            season = se,
            episode = ep,
        )
        val playPageOrigin = AddonValidator.extractOrigin(playPageReferer).orEmpty()
        val playbackStreamReferer = playPageOrigin.takeIf { it.isNotBlank() }?.let { "$it/" } ?: playPageReferer

        val hosts = orderedHosts(binding).take(3)
        var lastError: Throwable? = null
        var lastStatus: Int? = null
        var lastUrl = ""
        var lastBody: String? = null

        for (cleanHost in hosts) {
            var token = getBearerToken(binding, cleanHost)
            val url = "${binding.apiBase}${MediaApiConfig.PLAY_PATH}" +
                "?subjectId=$encodedSubjectId&se=$se&ep=$ep&detailPath=$encodedSlug&host=${encode(cleanHost)}"
            lastUrl = url

            try {
                var resp = executePlayOnce(
                    url = url,
                    host = cleanHost,
                    token = token,
                    refererOverride = playPageReferer.takeIf { it.isNotBlank() },
                    originOverride = playPageOrigin.takeIf { it.isNotBlank() },
                )
                val rotated = extractTokenFromHeaders(resp)
                if (rotated.isNotBlank()) {
                    hostTokens[cleanHost] = rotated
                    token = rotated
                }
                var raw = resp.body?.string().orEmpty()
                resp.close()

                val isAuthFail = resp.code == 401 ||
                    (resp.code == 400 && raw.contains("invalid token", ignoreCase = true))

                if (isAuthFail) {
                    hostTokens.remove(cleanHost)
                    tokenAttemptTimestamps[cleanHost] = System.currentTimeMillis()
                    token = fetchToken(binding, cleanHost)
                    if (token.isNotBlank()) {
                        resp = executePlayOnce(
                            url = url,
                            host = cleanHost,
                            token = token,
                            refererOverride = playPageReferer.takeIf { it.isNotBlank() },
                            originOverride = playPageOrigin.takeIf { it.isNotBlank() },
                        )
                        val rotated2 = extractTokenFromHeaders(resp)
                        if (rotated2.isNotBlank()) hostTokens[cleanHost] = rotated2
                        raw = resp.body?.string().orEmpty()
                        resp.close()
                    }
                }

                if (!resp.isSuccessful) {
                    lastStatus = resp.code
                    lastBody = raw
                    recordHostFailure(cleanHost)
                    appLogger.w(
                        "MediaHttpClient",
                        "resolvePlay HTTP ${resp.code} url=$url body=${raw.take(200)}",
                    )
                    if (resp.code == 404 || resp.code == 400 || resp.code == 429) {
                        break
                    }
                    continue
                }

                val dataJson = unwrapEnvelope(raw)
                val data = json.decodeFromString(H5PlayDataModel.serializer(), dataJson)
                if (!data.hasResource && data.streams.isEmpty() && data.hls.isEmpty() && data.dash.isEmpty()) {
                    appLogger.w(
                        "MediaHttpClient",
                        "resolvePlay empty streams url=$url status=${resp.code} hasResource=${data.hasResource} body=${raw.take(200)}",
                    )
                }
                recordHostSuccess(cleanHost)
                val result = ResolvedPlayResult(data = data, referer = playbackStreamReferer, rawJson = dataJson)
                streamCache[cacheKey] = PlayCacheEntry(result, System.currentTimeMillis() + streamCacheTtlMs)
                return@withContext result
            } catch (e: IOException) {
                lastError = e
                recordHostFailure(cleanHost)
                appLogger.w("MediaHttpClient", "resolvePlay IO error url=$url msg=${e.message}")
            } catch (e: ApiException) {
                lastError = e
                recordHostFailure(cleanHost)
                appLogger.w("MediaHttpClient", "resolvePlay API error url=$url msg=${e.message}")
            }
        }

        val errMsg = "Player resolution failed (url=$lastUrl, lastStatus=$lastStatus, body=${lastBody?.take(160)}, msg=${lastError?.message})"
        appLogger.e("MediaHttpClient", errMsg, lastError)
        throw ApiException(errMsg, lastError)
    }

    private fun buildPlayReferer(
        binding: AddonBinding,
        domain: String,
        subjectId: String,
        detailPath: String,
        season: Int,
        episode: Int,
    ): String {
        val template = binding.manifest.endpoints.embedPageTemplate.trim()
        if (template.isNotEmpty()) {
            val baseTemplate = if (
                domain.isNotBlank() &&
                binding.embedOrigin.isNotBlank() &&
                !domain.equals(binding.embedOrigin, ignoreCase = true)
            ) {
                template.replaceFirst(binding.embedOrigin, domain)
            } else {
                template
            }
            return baseTemplate
                .replace("{detailPath}", detailPath)
                .replace("{id}", encode(subjectId))
                .replace("{subjectId}", encode(subjectId))
                .replace("{season}", season.toString())
                .replace("{episode}", episode.toString())
                .replace("{lang}", "en")
        }
        return ""
    }

    private fun executePlayOnce(
        url: String,
        host: String,
        token: String,
        refererOverride: String? = null,
        originOverride: String? = null,
    ): okhttp3.Response {
        val headers = buildBffHeaders(
            url = url,
            host = host,
            token = token,
            extraHeaders = mapOf("Accept-Language" to "en-US,en;q=0.9"),
            refererOverride = refererOverride,
            originOverride = originOverride,
        )
        val req = Request.Builder()
            .url(url)
            .headers(headers)
            .get()
            .build()
        return executeBffRequest(req, bodyBytes = null)
    }

    private suspend fun executeWithFallback(
        binding: AddonBinding,
        method: String,
        pathAndQuery: String,
        body: String?,
        customHostPool: List<String>? = null,
    ): String = withContext(Dispatchers.IO) {
        val hosts = orderedHosts(binding, customHostPool).take(2)
        if (hosts.isEmpty()) {
            throw ApiException(NO_ADDON_MESSAGE)
        }

        var lastError: Throwable? = null
        var lastStatus: Int? = null
        var lastBody: String? = null
        var lastUrl = ""

        for (cleanHost in hosts) {
            val urlWithHost = addHostParam("${binding.apiBase}$pathAndQuery", cleanHost)
            lastUrl = urlWithHost
            val isHomeCall = pathAndQuery.substringBefore('?') == binding.homePath
            var token = if (isHomeCall) hostTokens[cleanHost].orEmpty() else getBearerToken(binding, cleanHost)

            try {
                var resp = executeOnce(method, urlWithHost, body, cleanHost, token)
                val rotated = extractTokenFromHeaders(resp)
                if (rotated.isNotBlank()) {
                    hostTokens[cleanHost] = rotated
                    token = rotated
                }

                var rawBody = resp.body?.string().orEmpty()
                resp.close()

                val isAuthFail = resp.code == 401 ||
                    (resp.code == 400 && rawBody.contains("invalid token", ignoreCase = true))

                if (isAuthFail) {
                    hostTokens.remove(cleanHost)
                    tokenAttemptTimestamps[cleanHost] = System.currentTimeMillis()
                    token = fetchToken(binding, cleanHost)
                    if (token.isNotBlank()) {
                        resp = executeOnce(method, urlWithHost, body, cleanHost, token)
                        val rotated2 = extractTokenFromHeaders(resp)
                        if (rotated2.isNotBlank()) hostTokens[cleanHost] = rotated2
                        rawBody = resp.body?.string().orEmpty()
                        resp.close()
                    }
                }

                if (!resp.isSuccessful) {
                    lastStatus = resp.code
                    lastBody = rawBody
                    recordHostFailure(cleanHost)
                    appLogger.w(
                        "MediaHttpClient",
                        "$method $urlWithHost failed status=${resp.code} body=${rawBody.take(200)}",
                    )
                    if (resp.code == 404 || resp.code == 400 || resp.code == 429) {
                        break
                    }
                    continue
                }

                recordHostSuccess(cleanHost)
                return@withContext unwrapEnvelope(rawBody)
            } catch (e: IOException) {
                lastError = e
                recordHostFailure(cleanHost)
                appLogger.w("MediaHttpClient", "$method $urlWithHost IO error: ${e.message}")
            }
        }

        val errMsg = "All hosts failed (url=$lastUrl, lastStatus=$lastStatus, body=${lastBody?.take(200)})"
        appLogger.e("MediaHttpClient", errMsg, lastError)
        throw ApiException(errMsg, lastError)
    }

    private fun executeOnce(
        method: String,
        url: String,
        body: String?,
        host: String,
        token: String,
    ): okhttp3.Response {
        val headers = buildBffHeaders(
            url = url,
            host = host,
            token = token,
            extraHeaders = mapOf("Content-Type" to "application/json"),
        )
        val builder = Request.Builder()
            .url(url)
            .headers(headers)

        val bodyBytes = if (method.equals("GET", ignoreCase = true)) {
            builder.get()
            null
        } else {
            val mediaType = "application/json; charset=utf-8".toMediaType()
            val bytes = (body ?: "").toByteArray(Charsets.UTF_8)
            builder.post(bytes.toRequestBody(mediaType))
            bytes
        }
        return executeBffRequest(builder.build(), bodyBytes = bodyBytes)
    }

    private fun executeBffRequest(
        req: Request,
        bodyBytes: ByteArray?,
        rawNonAsciiHeaders: Map<String, String> = emptyMap(),
    ): Response {
        val httpUrl = req.url
        if (httpUrl.isHttps && rawNonAsciiHeaders.isNotEmpty()) {
            return executeWithRawIsoHeaders(req, httpUrl, bodyBytes, rawNonAsciiHeaders)
        }
        return okHttpClient.newCall(req).execute()
    }

    /**
     * OkHttp 4.12's Headers.Builder.addUnsafeNonAscii trims trailing whitespace (including U+00A0
     * via Kotlin's String.trim()) and encodes non-ASCII header values as UTF-8 instead of
     * ISO-8859-1. Writing the HTTP/1.1 header block in ISO-8859-1 preserves exact byte values
     * matching browser fetch() ByteString encoding when an addon manifest supplies such headers.
     */
    private fun executeWithRawIsoHeaders(
        req: Request,
        httpUrl: HttpUrl,
        bodyBytes: ByteArray?,
        rawNonAsciiHeaders: Map<String, String>,
    ): Response {
        val targetHost = httpUrl.host
        val targetPort = httpUrl.port
        val requestTarget = buildString {
            append(httpUrl.encodedPath)
            httpUrl.encodedQuery?.let { append('?').append(it) }
        }
        val hostHeader = if (targetPort == 443) targetHost else "$targetHost:$targetPort"

        val socket = (okHttpClient.sslSocketFactory.createSocket() as SSLSocket)
        return socket.use { tls ->
            val connectTimeout = okHttpClient.connectTimeoutMillis.coerceAtLeast(1_000)
            val readTimeout = okHttpClient.readTimeoutMillis.coerceAtLeast(1_000)
            tls.connect(InetSocketAddress(targetHost, targetPort), connectTimeout)
            tls.soTimeout = readTimeout

            val sslParams = tls.sslParameters
            sslParams.serverNames = listOf(SNIHostName(targetHost))
            sslParams.endpointIdentificationAlgorithm = "HTTPS"
            tls.sslParameters = sslParams
            tls.startHandshake()

            if (!okHttpClient.hostnameVerifier.verify(targetHost, tls.session)) {
                throw SSLPeerUnverifiedException("Hostname $targetHost not verified")
            }

            val headBuilder = StringBuilder()
                .append(req.method).append(' ').append(requestTarget).append(" HTTP/1.1\r\n")
                .append("Host: ").append(hostHeader).append("\r\n")

            var hasContentLength = false
            for (i in 0 until req.headers.size) {
                val name = req.headers.name(i)
                val value = req.headers.value(i)
                if (
                    rawNonAsciiHeaders.keys.any { it.equals(name, ignoreCase = true) } ||
                    name.equals("Host", ignoreCase = true) ||
                    name.equals("Connection", ignoreCase = true) ||
                    name.equals("Accept-Encoding", ignoreCase = true)
                ) {
                    continue
                }
                if (name.equals("Content-Length", ignoreCase = true)) {
                    hasContentLength = true
                }
                headBuilder.append(name).append(": ").append(value).append("\r\n")
            }
            if (bodyBytes != null && !hasContentLength) {
                headBuilder.append("Content-Length: ").append(bodyBytes.size).append("\r\n")
            }
            rawNonAsciiHeaders.forEach { (name, value) ->
                headBuilder.append(name).append(": ").append(value).append("\r\n")
            }
            headBuilder.append("Connection: close\r\n\r\n")

            val out = tls.outputStream
            out.write(headBuilder.toString().toByteArray(Charsets.ISO_8859_1))
            if (bodyBytes != null && bodyBytes.isNotEmpty()) {
                out.write(bodyBytes)
            }
            out.flush()

            val rawBytes = tls.inputStream.readBytes()
            val headerEnd = findHeaderTerminator(rawBytes)
            if (headerEnd < 0) {
                throw IOException("Malformed HTTP response from $targetHost")
            }

            val headerText = String(rawBytes, 0, headerEnd, Charsets.ISO_8859_1)
            val lines = headerText.split("\r\n")
            val statusLine = lines.firstOrNull().orEmpty()
            val statusParts = statusLine.split(' ', limit = 3)
            val code = statusParts.getOrNull(1)?.toIntOrNull()
                ?: throw IOException("Invalid HTTP status line: $statusLine")
            val message = statusParts.getOrNull(2).orEmpty()

            val respHeadersBuilder = Headers.Builder()
            var isChunked = false
            var isGzip = false
            var contentType = "application/json; charset=utf-8"

            for (idx in 1 until lines.size) {
                val line = lines[idx]
                val colon = line.indexOf(':')
                if (colon <= 0) continue
                val hName = line.substring(0, colon).trim()
                val hValue = line.substring(colon + 1).trim()
                runCatching { respHeadersBuilder.addUnsafeNonAscii(hName, hValue) }
                when {
                    hName.equals("Transfer-Encoding", ignoreCase = true) &&
                        hValue.contains("chunked", ignoreCase = true) -> isChunked = true
                    hName.equals("Content-Encoding", ignoreCase = true) &&
                        hValue.contains("gzip", ignoreCase = true) -> isGzip = true
                    hName.equals("Content-Type", ignoreCase = true) && hValue.isNotBlank() ->
                        contentType = hValue
                }
            }

            val bodyStart = headerEnd + 4
            var bodyRaw = if (bodyStart <= rawBytes.size) {
                rawBytes.copyOfRange(bodyStart, rawBytes.size)
            } else {
                ByteArray(0)
            }
            if (isChunked) {
                bodyRaw = decodeChunkedBody(bodyRaw)
            }
            if (isGzip && bodyRaw.isNotEmpty()) {
                bodyRaw = GZIPInputStream(ByteArrayInputStream(bodyRaw)).use { it.readBytes() }
            }

            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(message)
                .headers(respHeadersBuilder.build())
                .body(bodyRaw.toResponseBody(contentType.toMediaType()))
                .build()
        }
    }

    private fun findHeaderTerminator(data: ByteArray): Int {
        for (i in 0..data.size - 4) {
            if (
                data[i] == '\r'.code.toByte() &&
                data[i + 1] == '\n'.code.toByte() &&
                data[i + 2] == '\r'.code.toByte() &&
                data[i + 3] == '\n'.code.toByte()
            ) {
                return i
            }
        }
        return -1
    }

    private fun decodeChunkedBody(chunked: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(chunked.size)
        var pos = 0
        while (pos < chunked.size) {
            var lineEnd = pos
            while (lineEnd + 1 < chunked.size) {
                if (chunked[lineEnd] == '\r'.code.toByte() && chunked[lineEnd + 1] == '\n'.code.toByte()) {
                    break
                }
                lineEnd++
            }
            if (lineEnd + 1 >= chunked.size) break
            val sizeLine = String(chunked, pos, lineEnd - pos, Charsets.ISO_8859_1)
                .substringBefore(';')
                .trim()
            val chunkSize = sizeLine.toIntOrNull(16) ?: break
            pos = lineEnd + 2
            if (chunkSize == 0) break
            val available = (chunked.size - pos).coerceAtMost(chunkSize)
            out.write(chunked, pos, available)
            pos += available
            if (pos + 1 < chunked.size &&
                chunked[pos] == '\r'.code.toByte() &&
                chunked[pos + 1] == '\n'.code.toByte()
            ) {
                pos += 2
            }
        }
        return out.toByteArray()
    }

    private fun buildBffHeaders(
        url: String,
        host: String,
        token: String,
        extraHeaders: Map<String, String> = emptyMap(),
        refererOverride: String? = null,
        originOverride: String? = null,
    ): Headers {
        val cleanHost = host.removePrefix("https://").removePrefix("http://").trimEnd('/')
        val timezoneId = TimeZone.getDefault().id.ifBlank { "UTC" }
        val headersBuilder = Headers.Builder()
            .add("User-Agent", MediaApiConfig.USER_AGENT)
            .add("Accept", "application/json")
            .add("X-No-High-Risk-Restrict", "0")
            .add("X-Request-Lang", "en")
            .add("X-Client-Info", """{"timezone":"$timezoneId"}""")

        val refererValue = refererOverride?.takeIf { it.isNotBlank() }
            ?: cleanHost.takeIf { it.isNotBlank() }?.let { "https://$it/" }
        val originValue = originOverride?.takeIf { it.isNotBlank() }
            ?: cleanHost.takeIf { it.isNotBlank() }?.let { "https://$it" }

        if (!refererValue.isNullOrBlank()) {
            headersBuilder.add("Referer", refererValue)
        }
        if (!originValue.isNullOrBlank()) {
            headersBuilder.add("Origin", originValue)
        }

        extraHeaders.forEach { (key, value) ->
            headersBuilder.set(key, value)
        }

        if (token.isNotBlank()) {
            headersBuilder.set("Authorization", "Bearer $token")
        } else {
            headersBuilder.set("X-Client-Token", generateClientToken())
        }

        return headersBuilder.build()
    }

    /**
     * Prevents duplicate path prefixes when an addon manifest supplies a path that already
     * begins with the base URL's own path segment (e.g. base ending in `/api/v1` + `/api/v1/home`).
     */
    private fun normalizeEndpointPath(rawPath: String, baseUrl: String, fallback: String): String {
        var clean = rawPath.trim()
        if (clean.isEmpty() || clean == "/") return fallback
        if (!clean.startsWith("/")) clean = "/$clean"
        val basePath = baseUrl.toHttpUrlOrNull()?.encodedPath?.trimEnd('/').orEmpty()
        if (basePath.isNotEmpty() && basePath != "/") {
            while (clean.startsWith("$basePath/") || clean == basePath) {
                clean = clean.removePrefix(basePath)
            }
        }
        if (clean.isEmpty() || clean == "/") return fallback
        return if (clean.startsWith("/")) clean else "/$clean"
    }

    private fun generateClientToken(epochSeconds: Long = System.currentTimeMillis() / 1000L): String {
        val reversed = epochSeconds.toString().reversed()
        val digest = MessageDigest.getInstance("MD5").digest(reversed.toByteArray(Charsets.UTF_8))
        val md5Hex = digest.joinToString("") { "%02x".format(Locale.ROOT, it) }
        return "$epochSeconds,$md5Hex"
    }

    private fun unwrapEnvelope(rawBody: String): String {
        val envelope = json.decodeFromString(ApiEnvelope.serializer(JsonElement.serializer()), rawBody)
        if (envelope.code != 0) {
            throw ApiException("API error ${envelope.code}: ${envelope.message}")
        }
        val data = envelope.data ?: throw ApiException("Missing data field in API response")
        return json.encodeToString(JsonElement.serializer(), data)
    }

    private fun buildPathWithParams(path: String, params: Map<String, String>): String {
        if (params.isEmpty()) return path
        val query = params.entries.joinToString("&") { (k, v) ->
            "${encode(k)}=${encode(v)}"
        }
        return if (path.contains('?')) "$path&$query" else "$path?$query"
    }

    private fun addHostParam(url: String, host: String): String {
        val idx = url.indexOf('?')
        if (idx < 0) return "$url?host=${encode(host)}"
        val base = url.substring(0, idx)
        val params = url.substring(idx + 1)
            .split("&")
            .filter { it.isNotBlank() && !it.startsWith("host=") }
        return if (params.isNotEmpty()) {
            "$base?${params.joinToString("&")}&host=${encode(host)}"
        } else {
            "$base?host=${encode(host)}"
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    companion object {
        const val NO_ADDON_MESSAGE = "Download addon for streaming."
    }
}
