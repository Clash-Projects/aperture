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
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.reflect.KClass

const val DEFAULT_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

/**
 * Matches official `Blatzar/NiceHttp` `ResponseParser` interface byte-for-byte.
 */
interface ResponseParser {
    fun <T : Any> parse(text: String, kClass: KClass<T>): T
    fun <T : Any> parseSafe(text: String, kClass: KClass<T>): T?
    fun writeValueAsString(obj: Any): String
}

data class JsonAsString(val string: String)

object RequestBodyTypes {
    const val JSON = "application/json;charset=utf-8"
    const val TEXT = "text/plain;charset=utf-8"
}

data class NiceFile(
    val name: String,
    val fileName: String,
    val file: File,
    val contentType: String? = null,
)

private fun parseCookieHeaders(headers: Headers, headerName: String): Map<String, String> {
    val map = linkedMapOf<String, String>()
    headers.values(headerName).forEach { raw ->
        raw.split(';').forEach { part ->
            val eq = part.indexOf('=')
            if (eq > 0 && !headerName.equals("Set-Cookie", true)) {
                val k = part.substring(0, eq).trim()
                val v = part.substring(eq + 1).trim()
                if (k.isNotEmpty()) map[k] = v
            }
        }
        if (headerName.equals("Set-Cookie", true)) {
            val pair = raw.substringBefore(';').trim()
            val eq = pair.indexOf('=')
            if (eq > 0) {
                map[pair.substring(0, eq).trim()] = pair.substring(eq + 1).trim()
            }
        }
    }
    return map
}

val Response.cookies: Map<String, String>
    get() = parseCookieHeaders(headers, "Set-Cookie")

val Request.cookies: Map<String, String>
    get() = parseCookieHeaders(headers, "Cookie")

/**
 * Compatibility implementation matching official `Blatzar/NiceHttp` `NiceResponse`.
 * Exposes `val parser: ResponseParser?` (`getParser()`) so compiled `.cs3` plugins
 * calling `response.parsed<T>()` / `response.parsedSafe<T>()` resolve cleanly.
 */
class NiceResponse(
    val okhttpResponse: Response,
    val parser: ResponseParser? = DefaultResponseParser,
    private val preloadedText: String? = null,
) {
    companion object {
        const val MAX_TEXT_SIZE: Long = 5_000_000L
    }

    val text: String by lazy {
        preloadedText ?: runCatching { okhttpResponse.body?.string().orEmpty() }.getOrDefault("")
    }

    val textLarge: String by lazy { text }

    val url: String by lazy { okhttpResponse.request.url.toString() }

    val cookies: Map<String, String> by lazy { okhttpResponse.cookies }

    val body: okhttp3.ResponseBody by lazy {
        okhttpResponse.body ?: text.toResponseBody(null)
    }

    val code: Int = okhttpResponse.code
    val headers: Headers = okhttpResponse.headers

    val size: Long? by lazy {
        okhttpResponse.headers["content-length"]?.toLongOrNull() ?: text.length.toLong()
    }

    val isSuccessful: Boolean = okhttpResponse.isSuccessful

    val document: Document by lazy { Jsoup.parse(text, url) }
    val documentLarge: Document by lazy { Jsoup.parse(textLarge, url) }

    inline fun <reified T : Any> parsed(): T =
        (parser ?: DefaultResponseParser).parse(this.text, T::class)

    inline fun <reified T : Any> parsedSafe(): T? = try {
        (parser ?: DefaultResponseParser).parseSafe(this.text, T::class)
    } catch (_: Exception) {
        null
    }

    inline fun <reified T : Any> parsedLarge(): T =
        (parser ?: DefaultResponseParser).parse(this.textLarge, T::class)

    inline fun <reified T : Any> parsedSafeLarge(): T? = try {
        (parser ?: DefaultResponseParser).parseSafe(this.textLarge, T::class)
    } catch (_: Exception) {
        null
    }

    fun <T : Any> parseJsonAs(clazz: Class<T>): T =
        (parser ?: DefaultResponseParser).parse(text, clazz.kotlin)

    fun <T : Any> parseJsonSafeAs(clazz: Class<T>): T? =
        (parser ?: DefaultResponseParser).parseSafe(text, clazz.kotlin)

    override fun toString(): String = text
}

object DefaultResponseParser : ResponseParser {
    override fun <T : Any> parse(text: String, kClass: KClass<T>): T =
        AppUtils.parseJsonClass(text, kClass.java)

    override fun <T : Any> parseSafe(text: String, kClass: KClass<T>): T? =
        runCatching { AppUtils.parseJsonClass(text, kClass.java) }.getOrNull()

    override fun writeValueAsString(obj: Any): String = AppUtils.writeJson(obj)
}

/**
 * Security-guarded compatibility implementation matching official `Blatzar/NiceHttp` `Requests`
 * parameter signatures, order, types, and defaults byte-for-byte so Kotlin `$default` bridges
 * emitted by compiled `.cs3` plugins always resolve.
 *
 * All HTTP traffic flows strictly through the active extension's isolated [ExtensionNetworkClient]
 * (SSRF-blocked, tracker-blocked, cookie-isolated, bounded response size, zero Aperture secrets).
 */
open class Requests(
    var baseClient: OkHttpClient = defaultGuardedClient,
    var defaultHeaders: Map<String, String> = mapOf("User-Agent" to DEFAULT_USER_AGENT),
    var defaultReferer: String? = null,
    var defaultData: Map<String, String> = emptyMap(),
    var defaultCookies: Map<String, String> = emptyMap(),
    var defaultCacheTime: Int = 0,
    var defaultCacheTimeUnit: TimeUnit = TimeUnit.MINUTES,
    var defaultTimeOut: Long = 15L,
    var responseParser: ResponseParser? = DefaultResponseParser,
) {
    @Volatile
    private var networkClientProvider: (() -> ExtensionNetworkClient?)? = null

    private val derivedClientCache = java.util.concurrent.ConcurrentHashMap<String, OkHttpClient>()

    fun attachNetworkClientProvider(provider: () -> ExtensionNetworkClient?) {
        networkClientProvider = provider
    }

    private fun resolveClient(
        allowRedirects: Boolean,
        timeoutSec: Long,
        interceptor: Interceptor? = null,
    ): OkHttpClient {
        val guardedBase = networkClientProvider?.invoke()?.okHttpClient ?: baseClient
        val effectiveTimeout = if (timeoutSec > 0L) timeoutSec.coerceIn(1L, 30L) else 15L
        if (interceptor == null) {
            val cacheKey = "${System.identityHashCode(guardedBase)}|$allowRedirects|$effectiveTimeout"
            derivedClientCache[cacheKey]?.let { return it }
            if (derivedClientCache.size > 32) derivedClientCache.clear()
            return derivedClientCache.getOrPut(cacheKey) {
                guardedBase.newBuilder()
                    .followRedirects(allowRedirects)
                    .followSslRedirects(allowRedirects)
                    .connectTimeout(minOf(effectiveTimeout, 15L), TimeUnit.SECONDS)
                    .readTimeout(effectiveTimeout, TimeUnit.SECONDS)
                    .writeTimeout(minOf(effectiveTimeout, 15L), TimeUnit.SECONDS)
                    .build()
            }
        }
        return guardedBase.newBuilder()
            .followRedirects(allowRedirects)
            .followSslRedirects(allowRedirects)
            .connectTimeout(minOf(effectiveTimeout, 15L), TimeUnit.SECONDS)
            .readTimeout(effectiveTimeout, TimeUnit.SECONDS)
            .writeTimeout(minOf(effectiveTimeout, 15L), TimeUnit.SECONDS)
            .addInterceptor(interceptor)
            .build()
    }

    open suspend fun custom(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        referer: String? = null,
        params: Map<String, String> = emptyMap(),
        cookies: Map<String, String> = emptyMap(),
        data: Map<String, String>? = defaultData,
        files: List<NiceFile>? = null,
        json: Any? = null,
        requestBody: RequestBody? = null,
        allowRedirects: Boolean = true,
        cacheTime: Int = defaultCacheTime,
        cacheUnit: TimeUnit = defaultCacheTimeUnit,
        timeout: Long = defaultTimeOut,
        interceptor: Interceptor? = null,
        verify: Boolean = true,
        responseParser: ResponseParser? = this.responseParser,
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

        val mergedHeaders = linkedMapOf<String, String>()
        defaultHeaders.forEach { (k, v) -> mergedHeaders[k] = v }
        headers.forEach { (k, v) -> mergedHeaders[k] = v }
        val effReferer = referer ?: defaultReferer
        if (!effReferer.isNullOrBlank()) {
            mergedHeaders["Referer"] = effReferer
        }
        val combinedCookies = linkedMapOf<String, String>().apply {
            putAll(defaultCookies)
            putAll(cookies)
        }
        if (combinedCookies.isNotEmpty()) {
            val existingCookie = mergedHeaders.entries.firstOrNull { it.key.equals("Cookie", true) }?.value.orEmpty()
            val addedCookies = combinedCookies.entries.joinToString("; ") { "${it.key}=${it.value}" }
            val combined = listOf(existingCookie, addedCookies).filter { it.isNotBlank() }.joinToString("; ")
            mergedHeaders.keys.removeAll { it.equals("Cookie", true) }
            mergedHeaders["Cookie"] = combined
        }

        val reqBuilder = Request.Builder().url(finalUrl)
        mergedHeaders.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) {
                reqBuilder.header(k.trim(), v.trim())
            }
        }

        val effectiveParser = responseParser ?: this@Requests.responseParser ?: DefaultResponseParser
        val upperMethod = method.uppercase()
        val builtBody: RequestBody? = when {
            upperMethod == "GET" || upperMethod == "HEAD" -> null
            requestBody != null -> requestBody
            !files.isNullOrEmpty() -> MultipartBody.Builder().setType(MultipartBody.FORM).apply {
                data?.forEach { (k, v) -> addFormDataPart(k, v) }
                files.forEach { nf ->
                    addFormDataPart(
                        nf.name,
                        nf.fileName,
                        nf.file.asRequestBody(nf.contentType?.toMediaTypeOrNull()),
                    )
                }
            }.build()
            json != null -> {
                val jsonText = when (json) {
                    is JsonAsString -> json.string
                    is String -> json
                    else -> effectiveParser.writeValueAsString(json)
                }
                jsonText.toRequestBody(RequestBodyTypes.JSON.toMediaTypeOrNull())
            }
            !data.isNullOrEmpty() -> FormBody.Builder().apply {
                data.forEach { (k, v) -> add(k, v) }
            }.build()
            upperMethod == "POST" || upperMethod == "PUT" || upperMethod == "PATCH" -> "".toRequestBody(null)
            else -> null
        }

        reqBuilder.method(upperMethod, builtBody)

        val client = resolveClient(
            allowRedirects = allowRedirects,
            timeoutSec = timeout,
            interceptor = interceptor,
        )
        client.newCall(reqBuilder.build()).execute().use { resp ->
            val maxRead = NativeExtensionSecurityGuard.MAX_HTTP_RESPONSE_BYTES
            val originalContentType = resp.body?.contentType()
            val bufferedBytes: ByteArray = if (upperMethod == "HEAD") {
                ByteArray(0)
            } else {
                val rb = resp.body
                if (rb == null) {
                    ByteArray(0)
                } else {
                    val src = rb.source()
                    src.request(maxRead + 1L)
                    if (src.buffer.size > maxRead) {
                        throw IOException("Extension response exceeded ${maxRead / (1024 * 1024)} MB safety cap")
                    }
                    src.buffer.readByteArray()
                }
            }
            val reusableBody = bufferedBytes.toResponseBody(originalContentType)
            val bufferedResponse = resp.newBuilder().body(reusableBody).build()
            val text = if (upperMethod == "HEAD") "" else bufferedBytes.toString(
                originalContentType?.charset(Charsets.UTF_8) ?: Charsets.UTF_8,
            )
            NiceResponse(
                okhttpResponse = bufferedResponse,
                parser = effectiveParser,
                preloadedText = text,
            )
        }
    }

    suspend fun get(
        url: String,
        headers: Map<String, String> = mapOf(),
        referer: String? = null,
        params: Map<String, String> = mapOf(),
        cookies: Map<String, String> = mapOf(),
        allowRedirects: Boolean = true,
        cacheTime: Int = defaultCacheTime,
        cacheUnit: TimeUnit = defaultCacheTimeUnit,
        timeout: Long = defaultTimeOut,
        interceptor: Interceptor? = null,
        verify: Boolean = true,
        responseParser: ResponseParser? = this.responseParser,
    ): NiceResponse = custom(
        "GET", url, headers, referer, params, cookies, null, null, null, null,
        allowRedirects, cacheTime, cacheUnit, timeout, interceptor, verify, responseParser,
    )

    suspend fun post(
        url: String,
        headers: Map<String, String> = mapOf(),
        referer: String? = null,
        params: Map<String, String> = mapOf(),
        cookies: Map<String, String> = mapOf(),
        data: Map<String, String>? = defaultData,
        files: List<NiceFile>? = null,
        json: Any? = null,
        requestBody: RequestBody? = null,
        allowRedirects: Boolean = true,
        cacheTime: Int = defaultCacheTime,
        cacheUnit: TimeUnit = defaultCacheTimeUnit,
        timeout: Long = defaultTimeOut,
        interceptor: Interceptor? = null,
        verify: Boolean = true,
        responseParser: ResponseParser? = this.responseParser,
    ): NiceResponse = custom(
        "POST", url, headers, referer, params, cookies, data, files, json, requestBody,
        allowRedirects, cacheTime, cacheUnit, timeout, interceptor, verify, responseParser,
    )

    suspend fun put(
        url: String,
        headers: Map<String, String> = mapOf(),
        referer: String? = null,
        params: Map<String, String> = mapOf(),
        cookies: Map<String, String> = mapOf(),
        data: Map<String, String>? = defaultData,
        files: List<NiceFile>? = null,
        json: Any? = null,
        requestBody: RequestBody? = null,
        allowRedirects: Boolean = true,
        cacheTime: Int = defaultCacheTime,
        cacheUnit: TimeUnit = defaultCacheTimeUnit,
        timeout: Long = defaultTimeOut,
        interceptor: Interceptor? = null,
        verify: Boolean = true,
        responseParser: ResponseParser? = this.responseParser,
    ): NiceResponse = custom(
        "PUT", url, headers, referer, params, cookies, data, files, json, requestBody,
        allowRedirects, cacheTime, cacheUnit, timeout, interceptor, verify, responseParser,
    )

    suspend fun delete(
        url: String,
        headers: Map<String, String> = mapOf(),
        referer: String? = null,
        params: Map<String, String> = mapOf(),
        cookies: Map<String, String> = mapOf(),
        data: Map<String, String>? = defaultData,
        files: List<NiceFile>? = null,
        json: Any? = null,
        requestBody: RequestBody? = null,
        allowRedirects: Boolean = true,
        cacheTime: Int = defaultCacheTime,
        cacheUnit: TimeUnit = defaultCacheTimeUnit,
        timeout: Long = defaultTimeOut,
        interceptor: Interceptor? = null,
        verify: Boolean = true,
        responseParser: ResponseParser? = this.responseParser,
    ): NiceResponse = custom(
        "DELETE", url, headers, referer, params, cookies, data, files, json, requestBody,
        allowRedirects, cacheTime, cacheUnit, timeout, interceptor, verify, responseParser,
    )

    suspend fun head(
        url: String,
        headers: Map<String, String> = mapOf(),
        referer: String? = null,
        params: Map<String, String> = mapOf(),
        cookies: Map<String, String> = mapOf(),
        allowRedirects: Boolean = true,
        cacheTime: Int = defaultCacheTime,
        cacheUnit: TimeUnit = defaultCacheTimeUnit,
        timeout: Long = defaultTimeOut,
        interceptor: Interceptor? = null,
        verify: Boolean = true,
        responseParser: ResponseParser? = this.responseParser,
    ): NiceResponse = custom(
        "HEAD", url, headers, referer, params, cookies, null, null, null, null,
        allowRedirects, cacheTime, cacheUnit, timeout, interceptor, verify, responseParser,
    )

    suspend fun patch(
        url: String,
        headers: Map<String, String> = mapOf(),
        referer: String? = null,
        params: Map<String, String> = mapOf(),
        cookies: Map<String, String> = mapOf(),
        data: Map<String, String>? = defaultData,
        files: List<NiceFile>? = null,
        json: Any? = null,
        requestBody: RequestBody? = null,
        allowRedirects: Boolean = true,
        cacheTime: Int = defaultCacheTime,
        cacheUnit: TimeUnit = defaultCacheTimeUnit,
        timeout: Long = defaultTimeOut,
        interceptor: Interceptor? = null,
        verify: Boolean = true,
        responseParser: ResponseParser? = this.responseParser,
    ): NiceResponse = custom(
        "PATCH", url, headers, referer, params, cookies, data, files, json, requestBody,
        allowRedirects, cacheTime, cacheUnit, timeout, interceptor, verify, responseParser,
    )

    suspend fun options(
        url: String,
        headers: Map<String, String> = mapOf(),
        referer: String? = null,
        params: Map<String, String> = mapOf(),
        cookies: Map<String, String> = mapOf(),
        data: Map<String, String>? = defaultData,
        files: List<NiceFile>? = null,
        json: Any? = null,
        requestBody: RequestBody? = null,
        allowRedirects: Boolean = true,
        cacheTime: Int = defaultCacheTime,
        cacheUnit: TimeUnit = defaultCacheTimeUnit,
        timeout: Long = defaultTimeOut,
        interceptor: Interceptor? = null,
        verify: Boolean = true,
        responseParser: ResponseParser? = this.responseParser,
    ): NiceResponse = custom(
        "OPTIONS", url, headers, referer, params, cookies, data, files, json, requestBody,
        allowRedirects, cacheTime, cacheUnit, timeout, interceptor, verify, responseParser,
    )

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
