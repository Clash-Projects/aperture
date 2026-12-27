package com.lagradost.nicehttp

import com.aperture.app.data.extension.ExtensionNetworkClient
import com.aperture.app.data.extension.NativeExtensionSecurityGuard
import com.lagradost.cloudstream3.utils.AppUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.IOException
import java.util.concurrent.TimeUnit

const val DEFAULT_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

interface ResponseParser {
    fun <T> parse(text: String, clazz: Class<T>): T
    fun <T> parseSafe(text: String, clazz: Class<T>): T?
    fun writeValueAsString(obj: Any): String
}

/**
 * Compatibility implementation of CloudStream's `NiceResponse` backed by
 * Aperture's security-guarded [ExtensionNetworkClient].
 */
open class NiceResponse(
    val okhttpResponse: Response,
    val text: String,
    val url: String = okhttpResponse.request.url.toString(),
    val code: Int = okhttpResponse.code,
    val headers: Headers = okhttpResponse.headers,
    val isSuccessful: Boolean = okhttpResponse.isSuccessful,
    val responseParser: ResponseParser = DefaultResponseParser,
) {
    val cookies: Map<String, String> by lazy {
        val map = linkedMapOf<String, String>()
        headers.values("Set-Cookie").forEach { raw ->
            val pair = raw.substringBefore(';').trim()
            val eq = pair.indexOf('=')
            if (eq > 0) {
                map[pair.substring(0, eq).trim()] = pair.substring(eq + 1).trim()
            }
        }
        map
    }

    val document: Document by lazy {
        Jsoup.parse(text, url)
    }

    val documentLarge: Document by lazy {
        Jsoup.parse(text, url)
    }

    val size: Long
        get() = text.length.toLong()

    val body: okhttp3.ResponseBody
        get() = okhttpResponse.body ?: okhttp3.ResponseBody.create(null, text)

    inline fun <reified T> parsed(): T = parseJsonAs(T::class.java)

    inline fun <reified T> parsedSafe(): T? = parseJsonSafeAs(T::class.java)

    @Suppress("UNCHECKED_CAST")
    fun <T> parseJsonAs(clazz: Class<T>): T = responseParser.parse(text, clazz)

    fun <T> parseJsonSafeAs(clazz: Class<T>): T? = responseParser.parseSafe(text, clazz)

    override fun toString(): String = text
}

object DefaultResponseParser : ResponseParser {
    override fun <T> parse(text: String, clazz: Class<T>): T = AppUtils.parseJsonClass(text, clazz)
    override fun <T> parseSafe(text: String, clazz: Class<T>): T? =
        runCatching { AppUtils.parseJsonClass(text, clazz) }.getOrNull()
    override fun writeValueAsString(obj: Any): String = AppUtils.writeJson(obj)
}

/**
 * Security-guarded compatibility implementation of `com.lagradost.nicehttp.Requests`.
 * All HTTP traffic flows through the extension's isolated [ExtensionNetworkClient]
 * (SSRF-blocked, tracker-blocked, cookie-isolated, bounded response size, zero Aperture secrets).
 */
open class Requests(
    baseClient: OkHttpClient = defaultGuardedClient,
    var defaultHeaders: Map<String, String> = mapOf("User-Agent" to DEFAULT_USER_AGENT),
    var defaultTimeOut: Long = 15L,
    var responseParser: ResponseParser = DefaultResponseParser,
) {
    var baseClient: OkHttpClient = baseClient
        protected set

    @Volatile
    private var networkClientProvider: (() -> ExtensionNetworkClient?)? = null

    fun attachNetworkClientProvider(provider: () -> ExtensionNetworkClient?) {
        networkClientProvider = provider
    }

    private fun resolveClient(allowRedirects: Boolean, timeoutSec: Long): OkHttpClient {
        val guardedBase = networkClientProvider?.invoke()?.okHttpClient ?: baseClient
        val effectiveTimeout = timeoutSec.coerceIn(1L, 30L)
        return guardedBase.newBuilder()
            .followRedirects(allowRedirects)
            .followSslRedirects(allowRedirects)
            .connectTimeout(minOf(effectiveTimeout, 15L), TimeUnit.SECONDS)
            .readTimeout(effectiveTimeout, TimeUnit.SECONDS)
            .writeTimeout(minOf(effectiveTimeout, 15L), TimeUnit.SECONDS)
            .build()
    }

    suspend fun get(
        url: String,
        headers: Map<String, String> = mapOf(),
        referer: String? = null,
        params: Map<String, String> = mapOf(),
        cookies: Map<String, String> = mapOf(),
        allowRedirects: Boolean = true,
        cacheTime: Int = 0,
        cacheUnit: TimeUnit = TimeUnit.MINUTES,
        timeout: Long = defaultTimeOut,
        interceptor: Interceptor? = null,
        verify: Boolean = true,
        responseParser: ResponseParser? = null,
    ): NiceResponse = executeRequest(
        method = "GET",
        url = url,
        headers = headers,
        referer = referer,
        params = params,
        cookies = cookies,
        body = null,
        allowRedirects = allowRedirects,
        timeout = timeout,
        responseParser = responseParser ?: this.responseParser,
    )

    suspend fun post(
        url: String,
        headers: Map<String, String> = mapOf(),
        referer: String? = null,
        params: Map<String, String> = mapOf(),
        cookies: Map<String, String> = mapOf(),
        data: Map<String, String> = emptyMap(),
        files: Map<String, Any> = emptyMap(),
        json: Any? = null,
        requestBody: RequestBody? = null,
        allowRedirects: Boolean = true,
        cacheTime: Int = 0,
        cacheUnit: TimeUnit = TimeUnit.MINUTES,
        timeout: Long = defaultTimeOut,
        interceptor: Interceptor? = null,
        verify: Boolean = true,
        responseParser: ResponseParser? = null,
    ): NiceResponse {
        val builtBody: RequestBody = when {
            requestBody != null -> requestBody
            json != null -> {
                val jsonText = if (json is String) json else AppUtils.writeJson(json)
                jsonText.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull())
            }
            data.isNotEmpty() -> {
                FormBody.Builder().apply {
                    data.forEach { (k, v) -> add(k, v) }
                }.build()
            }
            else -> "".toRequestBody(null)
        }
        return executeRequest(
            method = "POST",
            url = url,
            headers = headers,
            referer = referer,
            params = params,
            cookies = cookies,
            body = builtBody,
            allowRedirects = allowRedirects,
            timeout = timeout,
            responseParser = responseParser ?: this.responseParser,
        )
    }

    suspend fun head(
        url: String,
        headers: Map<String, String> = mapOf(),
        referer: String? = null,
        params: Map<String, String> = mapOf(),
        cookies: Map<String, String> = mapOf(),
        allowRedirects: Boolean = true,
        timeout: Long = defaultTimeOut,
    ): NiceResponse = executeRequest(
        method = "HEAD",
        url = url,
        headers = headers,
        referer = referer,
        params = params,
        cookies = cookies,
        body = null,
        allowRedirects = allowRedirects,
        timeout = timeout,
        responseParser = this.responseParser,
    )

    suspend fun put(
        url: String,
        headers: Map<String, String> = mapOf(),
        referer: String? = null,
        params: Map<String, String> = mapOf(),
        cookies: Map<String, String> = mapOf(),
        data: Map<String, String> = emptyMap(),
        json: Any? = null,
        requestBody: RequestBody? = null,
        allowRedirects: Boolean = true,
        timeout: Long = defaultTimeOut,
    ): NiceResponse {
        val builtBody: RequestBody = when {
            requestBody != null -> requestBody
            json != null -> {
                val jsonText = if (json is String) json else AppUtils.writeJson(json)
                jsonText.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull())
            }
            data.isNotEmpty() -> FormBody.Builder().apply { data.forEach { (k, v) -> add(k, v) } }.build()
            else -> "".toRequestBody(null)
        }
        return executeRequest(
            method = "PUT",
            url = url,
            headers = headers,
            referer = referer,
            params = params,
            cookies = cookies,
            body = builtBody,
            allowRedirects = allowRedirects,
            timeout = timeout,
            responseParser = this.responseParser,
        )
    }

    suspend fun delete(
        url: String,
        headers: Map<String, String> = mapOf(),
        referer: String? = null,
        params: Map<String, String> = mapOf(),
        cookies: Map<String, String> = mapOf(),
        allowRedirects: Boolean = true,
        timeout: Long = defaultTimeOut,
    ): NiceResponse = executeRequest(
        method = "DELETE",
        url = url,
        headers = headers,
        referer = referer,
        params = params,
        cookies = cookies,
        body = null,
        allowRedirects = allowRedirects,
        timeout = timeout,
        responseParser = this.responseParser,
    )

    private suspend fun executeRequest(
        method: String,
        url: String,
        headers: Map<String, String>,
        referer: String?,
        params: Map<String, String>,
        cookies: Map<String, String>,
        body: RequestBody?,
        allowRedirects: Boolean,
        timeout: Long,
        responseParser: ResponseParser,
    ): NiceResponse = withContext(Dispatchers.IO) {
        val normalized = if (url.startsWith("//")) "https:$url" else url.trim()
        val parsed = normalized.toHttpUrlOrNull()
            ?: throw IOException("Invalid URL: $url")

        if (NativeExtensionSecurityGuard.isPrivateOrRestrictedHost(parsed.host)) {
            throw SecurityException("Extension blocked from accessing private/local host: ${parsed.host}")
        }

        val finalUrl = if (params.isNotEmpty()) {
            parsed.newBuilder().apply {
                params.forEach { (k, v) -> setQueryParameter(k, v) }
            }.build()
        } else {
            parsed
        }

        val reqBuilder = Request.Builder().url(finalUrl)
        val mergedHeaders = linkedMapOf<String, String>()
        defaultHeaders.forEach { (k, v) -> mergedHeaders[k] = v }
        headers.forEach { (k, v) -> mergedHeaders[k] = v }
        if (!referer.isNullOrBlank()) {
            mergedHeaders["Referer"] = referer
        }
        if (cookies.isNotEmpty()) {
            val existingCookie = mergedHeaders.entries.firstOrNull { it.key.equals("Cookie", true) }?.value.orEmpty()
            val addedCookies = cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }
            val combined = listOf(existingCookie, addedCookies).filter { it.isNotBlank() }.joinToString("; ")
            mergedHeaders.keys.removeAll { it.equals("Cookie", true) }
            mergedHeaders["Cookie"] = combined
        }
        mergedHeaders.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) {
                reqBuilder.header(k.trim(), v.trim())
            }
        }

        when (method) {
            "GET" -> reqBuilder.get()
            "HEAD" -> reqBuilder.head()
            "POST" -> reqBuilder.post(body ?: "".toRequestBody(null))
            "PUT" -> reqBuilder.put(body ?: "".toRequestBody(null))
            "DELETE" -> reqBuilder.delete(body)
        }

        val client = resolveClient(allowRedirects = allowRedirects, timeoutSec = timeout)
        client.newCall(reqBuilder.build()).execute().use { resp ->
            val maxRead = NativeExtensionSecurityGuard.MAX_HTTP_RESPONSE_BYTES
            val text = if (method == "HEAD") {
                ""
            } else {
                val rb = resp.body
                if (rb == null) {
                    ""
                } else {
                    val src = rb.source()
                    src.request(maxRead + 1L)
                    if (src.buffer.size > maxRead) {
                        throw IOException("Extension response exceeded ${maxRead / (1024 * 1024)} MB safety cap")
                    }
                    src.buffer.readUtf8()
                }
            }
            NiceResponse(
                okhttpResponse = resp,
                text = text,
                url = resp.request.url.toString(),
                code = resp.code,
                headers = resp.headers,
                isSuccessful = resp.isSuccessful,
                responseParser = responseParser,
            )
        }
    }

    companion object {
        private val defaultGuardedClient: OkHttpClient by lazy {
            ExtensionNetworkClient(
                baseOkHttpClient = OkHttpClient.Builder().build(),
                extensionId = "default_guarded",
            ).okHttpClient
        }
    }
}

class Session(
    client: OkHttpClient,
) : Requests(baseClient = client)

val Request.cookies: Map<String, String>
    get() {
        val raw = header("Cookie") ?: return emptyMap()
        return raw.split(";")
            .mapNotNull { part ->
                val eq = part.indexOf('=')
                if (eq <= 0) return@mapNotNull null
                val k = part.substring(0, eq).trim()
                val v = part.substring(eq + 1).trim()
                if (k.isEmpty()) null else k to v
            }
            .toMap()
    }
