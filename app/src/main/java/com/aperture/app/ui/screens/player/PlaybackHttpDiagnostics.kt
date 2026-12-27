package com.aperture.app.ui.screens.player

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import java.util.Locale

/**
 * Safe, token-free HTTP diagnostics and header sanitization helpers for ExoPlayer playback.
 * Never logs query strings, paths, tokens, cookies, or header values.
 */
object PlaybackHttpDiagnostics {
    private val UNSAFE_REQUEST_HEADERS = setOf(
        "host",
        "content-length",
        "transfer-encoding",
        "connection",
    )

    fun sanitizePlaybackHeaders(rawHeaders: Map<String, String>): Map<String, String> {
        if (rawHeaders.isEmpty()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        for ((rawKey, rawValue) in rawHeaders) {
            val key = rawKey.trim()
            val value = rawValue.trim()
            if (key.isEmpty() || value.isEmpty()) continue
            if (key.lowercase(Locale.ROOT) in UNSAFE_REQUEST_HEADERS) continue
            out[key] = value
        }
        return out
    }

    fun extractSafeHost(rawUrl: String): String =
        rawUrl.trim().toHttpUrlOrNull()?.host.orEmpty().ifBlank { "unknown" }

    fun formatHeaderNames(headers: Map<String, String>): String =
        headers.keys.map { it.trim() }.filter { it.isNotEmpty() }.sorted().joinToString(",")

    fun formatRedirectChain(response: Response): String {
        val hops = mutableListOf<String>()
        var current: Response? = response.priorResponse
        var depth = 0
        while (current != null && depth < 12) {
            hops.add("${current.request.url.host}:${current.code}")
            current = current.priorResponse
            depth++
        }
        return hops.asReversed().joinToString(" -> ")
    }
}

/**
 * Application-level OkHttp interceptor that records safe diagnostics whenever an
 * ExoPlayer stream request fails with HTTP >= 400 (including redirects and synthetic
 * privacy-guard 403s). Logs only hostnames, status codes, status messages, and header names.
 */
class PlaybackHttpDiagnosticInterceptor(
    private val onHttpError: (String) -> Unit,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (response.code >= 400) {
            val finalHost = response.request.url.host
            val msg = response.message.ifBlank { "no message" }
            val redirects = PlaybackHttpDiagnostics.formatRedirectChain(response)
            val reqHeaderNames = response.request.headers.names().sorted().joinToString(",")
            val respHeaderNames = response.headers.names()
                .filter { it.lowercase(Locale.ROOT) in INTERESTING_RESPONSE_HEADERS }
                .sorted()
                .joinToString(",")
            val redirectPart = if (redirects.isNotEmpty()) " redirects=[$redirects]" else ""
            val respPart = if (respHeaderNames.isNotEmpty()) " respHeaderNames=[$respHeaderNames]" else ""
            val detail = "Playback HTTP ${response.code} ($msg) host=$finalHost$redirectPart reqHeaderNames=[$reqHeaderNames]$respPart"
            onHttpError(detail)
        }
        return response
    }

    private companion object {
        val INTERESTING_RESPONSE_HEADERS = setOf(
            "server",
            "content-type",
            "cf-ray",
            "cf-mitigated",
            "x-cache",
            "www-authenticate",
            "retry-after",
        )
    }
}
