package com.lagradost.cloudstream3.network

import com.lagradost.api.Log
import com.lagradost.cloudstream3.USER_AGENT
import okhttp3.Headers
import okhttp3.Headers.Companion.toHeaders
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import java.net.URI
import java.util.concurrent.ConcurrentHashMap

internal fun getHeaders(
    headers: Map<String, String>,
    cookies: Map<String, String>,
): Headers {
    val merged = linkedMapOf<String, String>()
    headers.forEach { (k, v) ->
        if (k.isNotBlank() && v.isNotBlank()) merged[k] = v
    }
    if (cookies.isNotEmpty()) {
        val cookieStr = cookies.entries
            .filter { it.key.isNotBlank() && it.value.isNotBlank() }
            .joinToString("; ") { "${it.key}=${it.value}" }
        if (cookieStr.isNotBlank()) {
            merged.keys.removeAll { it.equals("cookie", ignoreCase = true) }
            merged["Cookie"] = cookieStr
        }
    }
    return merged.toHeaders()
}

/**
 * Safe compatibility implementation of `com.lagradost.cloudstream3.network.CloudflareKiller`.
 *
 * SECURITY NOTE:
 * Does NOT touch Android's global `CookieManager` (which could wipe or leak Aperture's cookies)
 * and does NOT launch an unguarded background WebView. Non-challenged requests succeed normally;
 * Cloudflare-challenged responses fail cleanly with a diagnostic log instead of crashing with
 * `NoClassDefFoundError`.
 */
class CloudflareKiller : Interceptor {
    companion object {
        const val TAG = "CloudflareKiller"

        fun parseCookieMap(cookie: String): Map<String, String> =
            cookie.split(";")
                .mapNotNull { part ->
                    val eq = part.indexOf('=')
                    if (eq <= 0) return@mapNotNull null
                    val k = part.substring(0, eq).trim()
                    val v = part.substring(eq + 1).trim()
                    if (k.isEmpty() || v.isEmpty()) null else k to v
                }
                .toMap()
    }

    val savedCookies: MutableMap<String, Map<String, String>> = ConcurrentHashMap()

    fun getCookieHeaders(url: String): Headers {
        val host = runCatching { URI(url).host.orEmpty() }.getOrDefault("")
        val ua = WebViewResolver.webViewUserAgent ?: USER_AGENT
        return getHeaders(mapOf("user-agent" to ua), savedCookies[host].orEmpty())
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val cookies = savedCookies[request.url.host]
        val finalRequest = if (!cookies.isNullOrEmpty()) {
            val headers = getHeaders(request.headers.toMap(), cookies)
            request.newBuilder().headers(headers).build()
        } else {
            request
        }
        val response = chain.proceed(finalRequest)
        if ((response.code == 403 || response.code == 503) &&
            response.header("Server")?.contains("cloudflare", ignoreCase = true) == true
        ) {
            Log.w(TAG, "Cloudflare challenge encountered for ${request.url.host} (interactive WebView bypass disabled)")
        }
        return response
    }
}

/**
 * Safe compatibility implementation of `com.lagradost.cloudstream3.network.DdosGuardKiller`.
 */
class DdosGuardKiller(private val alwaysBypass: Boolean = false) : Interceptor {
    val savedCookiesMap: MutableMap<String, Map<String, String>> = ConcurrentHashMap()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val cookies = savedCookiesMap[request.url.host]
        val finalRequest = if (!cookies.isNullOrEmpty()) {
            request.newBuilder().headers(getHeaders(request.headers.toMap(), cookies)).build()
        } else {
            request
        }
        return chain.proceed(finalRequest)
    }
}

/**
 * Safe compatibility implementation of `com.lagradost.cloudstream3.network.WebViewResolver`.
 * Does not launch an unguarded WebView from third-party extension bytecode.
 */
class WebViewResolver(
    val interceptUrl: Regex = Regex(".^"),
    val additionalUrls: List<Regex> = emptyList(),
    val userAgent: String? = USER_AGENT,
    val useOkhttp: Boolean = true,
    val script: String? = null,
    val scriptCallback: ((String) -> Unit)? = null,
    val timeout: Long = DEFAULT_TIMEOUT,
) : Interceptor {

    companion object {
        const val DEFAULT_TIMEOUT: Long = 60_000L
        var webViewUserAgent: String? = USER_AGENT

        fun getWebViewUserAgent(): String? = webViewUserAgent
    }

    override fun intercept(chain: Interceptor.Chain): Response = chain.proceed(chain.request())

    suspend fun resolveUsingWebView(
        url: String,
        referer: String? = null,
        method: String = "GET",
        requestCallBack: (Request) -> Boolean = { false },
    ): Pair<Request?, List<Request>> = null to emptyList()

    suspend fun resolveUsingWebView(
        url: String,
        referer: String? = null,
        headers: Map<String, String> = emptyMap(),
        method: String = "GET",
        requestCallBack: (Request) -> Boolean = { false },
    ): Pair<Request?, List<Request>> = null to emptyList()

    suspend fun resolveUsingWebView(
        request: Request,
        requestCallBack: (Request) -> Boolean = { false },
    ): Pair<Request?, List<Request>> = null to emptyList()
}
