package com.aperture.app.ui.screens.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Thread-safe per-playback-session cookie jar for scoped HTTP IPTV streams.
 */
@OptIn(UnstableApi::class)
class ScopedPlaybackCookieStore {
    private val store = ConcurrentHashMap<String, ConcurrentHashMap<String, String>>()

    fun saveFromHeaders(host: String, setCookieValues: List<String>) {
        if (setCookieValues.isEmpty()) return
        val key = host.lowercase(Locale.ROOT)
        val jar = store.getOrPut(key) { ConcurrentHashMap() }
        if (jar.size > MAX_COOKIES_PER_HOST) jar.clear()
        setCookieValues.forEach { raw ->
            val pair = raw.substringBefore(';').trim()
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val name = pair.substring(0, eq).trim()
                val value = pair.substring(eq + 1).trim()
                if (name.isNotEmpty()) jar[name] = value
            }
        }
    }

    fun cookieHeaderFor(host: String): String {
        val jar = store[host.lowercase(Locale.ROOT)] ?: return ""
        return jar.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    fun clear() = store.clear()

    companion object {
        private const val MAX_COOKIES_PER_HOST = 64
    }
}

/**
 * Signals that an HTTPS media request responded with a 3xx redirect to an `http://` URL,
 * allowing [ScopedHttpStreamDataSource] to handle the cleartext hop under strict SSRF/host
 * guards while keeping `android:usesCleartextTraffic="false"` globally.
 */
class ScopedCleartextRedirectException(val locationUrl: String) :
    IOException("HTTPS media stream redirected to cleartext HTTP: $locationUrl")

/**
 * Strictly-scoped HTTP/1.1 streaming [BaseDataSource] used EXCLUSIVELY by ExoPlayer
 * when playing explicit `http://` media/IPTV URLs while `android:usesCleartextTraffic="false"`
 * remains enforced globally across the rest of Aperture.
 *
 * Security boundaries:
 * - Only opens `http://` URLs; redirects to `https://` hand off immediately to [httpsFallbackFactory].
 * - Rejects loopback, RFC1918 private, CGNAT, link-local, multicast, and cloud metadata IPs
 *   (both literal and after DNS resolution) to defend against SSRF / DNS rebinding.
 * - Explicitly refuses cleartext connections to Aperture cloud/auth/tracker hosts.
 * - Enforces header size/count caps and connect/read timeouts.
 */
@OptIn(UnstableApi::class)
class ScopedHttpStreamDataSource(
    private val httpsFallbackFactory: DataSource.Factory,
    private val requestHeaders: Map<String, String> = emptyMap(),
    private val explicitUserAgent: String? = null,
    private val cookieStore: ScopedPlaybackCookieStore = ScopedPlaybackCookieStore(),
    private val connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS,
    private val allowLoopbackProxy: Boolean = false,
) : BaseDataSource(/* isNetwork = */ true) {

    class Factory(
        private val httpsFallbackFactory: DataSource.Factory,
        private val requestHeaders: Map<String, String> = emptyMap(),
        private val explicitUserAgent: String? = null,
        private val cookieStore: ScopedPlaybackCookieStore = ScopedPlaybackCookieStore(),
        private val allowLoopbackProxy: Boolean = false,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = ScopedHttpStreamDataSource(
            httpsFallbackFactory = httpsFallbackFactory,
            requestHeaders = requestHeaders,
            explicitUserAgent = explicitUserAgent,
            cookieStore = cookieStore,
            allowLoopbackProxy = allowLoopbackProxy,
        )
    }

    private var currentUri: Uri? = null
    private var socket: Socket? = null
    private var bodyStream: InputStream? = null
    private var opened = false
    private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
    private var responseHeaders: Map<String, List<String>> = emptyMap()
    private var delegatedHttpsSource: DataSource? = null
    private var httpsToHttpHops: Int = 0

    override fun open(dataSpec: DataSpec): Long {
        val initialUri = dataSpec.uri
        if (!initialUri.scheme.equals("http", ignoreCase = true)) {
            return delegateToHttps(dataSpec)
        }

        currentUri = initialUri
        transferInitializing(dataSpec)

        var targetUri = initialUri
        val isInitialLoopbackProxy = allowLoopbackProxy &&
            isAllowedLoopbackProxyComponents(initialUri.scheme, initialUri.host, initialUri.port)
        var redirects = 0
        while (true) {
            if (targetUri.scheme.equals("https", ignoreCase = true)) {
                return delegateToHttps(dataSpec.buildUpon().setUri(targetUri).build())
            }
            if (!targetUri.scheme.equals("http", ignoreCase = true)) {
                throw IOException("Unsupported redirect scheme: ${targetUri.scheme}")
            }

            val host = targetUri.host?.trim().orEmpty()
            if (host.isEmpty()) throw IOException("Missing host in stream URL")
            val port = if (targetUri.port in 1..65535) targetUri.port else 80

            // Only allow literal loopback (127.0.0.1 / ::1) on unprivileged ports when playback
            // originated from an in-process extension stream proxy — never via redirect from a public host.
            val useLoopbackProxy = isInitialLoopbackProxy &&
                isAllowedLoopbackProxyComponents(targetUri.scheme, host, port)
            val resolvedIp = if (useLoopbackProxy) {
                val normalized = host.trim('[', ']')
                InetAddress.getByName(if (normalized == "::1") "::1" else "127.0.0.1")
            } else {
                validateCleartextTarget(host)
                resolvePublicAddress(host)
            }
            val sock = Socket()
            try {
                sock.connect(InetSocketAddress(resolvedIp, port), connectTimeoutMs)
                sock.soTimeout = readTimeoutMs
                socket = sock

                val out = sock.getOutputStream()
                val reqBytes = buildHttpRequestBytes(targetUri, host, port, dataSpec)
                out.write(reqBytes)
                out.flush()

                val rawIn = BufferedInputStream(sock.getInputStream(), 16 * 1024)
                val (statusCode, statusMessage, parsedHeaders) = readStatusAndHeaders(rawIn)
                responseHeaders = parsedHeaders

                val setCookies = parsedHeaders.entries
                    .filter { it.key.equals("Set-Cookie", ignoreCase = true) }
                    .flatMap { it.value }
                cookieStore.saveFromHeaders(host, setCookies)

                if (statusCode in REDIRECT_CODES) {
                    val location = parsedHeaders.entries
                        .firstOrNull { it.key.equals("Location", ignoreCase = true) }
                        ?.value?.firstOrNull()?.trim()
                    closeSocketQuietly()
                    if (location.isNullOrEmpty() || redirects >= MAX_REDIRECTS) {
                        throw HttpDataSource.InvalidResponseCodeException(
                            statusCode,
                            statusMessage,
                            IOException("Too many redirects or missing Location header"),
                            parsedHeaders,
                            dataSpec,
                            ByteArray(0),
                        )
                    }
                    val nextUri = resolveRedirectUri(targetUri, location)
                    targetUri = nextUri
                    currentUri = nextUri
                    redirects++
                    continue
                }

                if (statusCode !in 200..299) {
                    closeSocketQuietly()
                    throw HttpDataSource.InvalidResponseCodeException(
                        statusCode,
                        statusMessage,
                        null,
                        parsedHeaders,
                        dataSpec,
                        ByteArray(0),
                    )
                }

                val isHead = dataSpec.httpMethod == DataSpec.HTTP_METHOD_HEAD
                val transferEnc = headerFirst(parsedHeaders, "Transfer-Encoding")?.lowercase(Locale.ROOT).orEmpty()
                val contentLength = headerFirst(parsedHeaders, "Content-Length")?.toLongOrNull()

                bodyStream = when {
                    isHead || statusCode == 204 || statusCode == 304 -> EmptyInputStream
                    transferEnc.contains("chunked") -> ChunkedInputStream(rawIn)
                    contentLength != null && contentLength >= 0L -> FixedLengthInputStream(rawIn, contentLength)
                    else -> rawIn
                }

                bytesRemaining = when {
                    isHead || statusCode == 204 || statusCode == 304 -> 0L
                    dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
                    contentLength != null && contentLength >= 0L && !transferEnc.contains("chunked") -> contentLength
                    else -> C.LENGTH_UNSET.toLong()
                }

                opened = true
                transferStarted(dataSpec)
                return bytesRemaining
            } catch (e: Throwable) {
                closeSocketQuietly()
                if (e is IOException) throw e
                throw IOException("HTTP stream connection failed: ${e.message}", e)
            }
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val delegate = delegatedHttpsSource
        if (delegate != null) return delegate.read(buffer, offset, length)
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
        val stream = bodyStream ?: return C.RESULT_END_OF_INPUT
        val maxRead = if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            minOf(length.toLong(), bytesRemaining).toInt()
        } else {
            length
        }
        val read = stream.read(buffer, offset, maxRead)
        if (read == -1) return C.RESULT_END_OF_INPUT
        if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            bytesRemaining -= read.toLong()
        }
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = delegatedHttpsSource?.uri ?: currentUri

    override fun getResponseHeaders(): Map<String, List<String>> =
        delegatedHttpsSource?.responseHeaders ?: responseHeaders

    override fun close() {
        val delegate = delegatedHttpsSource
        delegatedHttpsSource = null
        if (delegate != null) {
            runCatching { delegate.close() }
        }
        closeSocketQuietly()
        currentUri = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    private fun delegateToHttps(dataSpec: DataSpec): Long {
        val delegate = httpsFallbackFactory.createDataSource()
        delegatedHttpsSource = delegate
        return try {
            delegate.open(dataSpec)
        } catch (t: Throwable) {
            val redirectEx = findCleartextRedirect(t)
            if (redirectEx != null && httpsToHttpHops < MAX_REDIRECTS) {
                runCatching { delegate.close() }
                delegatedHttpsSource = null
                httpsToHttpHops++
                open(dataSpec.buildUpon().setUri(Uri.parse(redirectEx.locationUrl)).build())
            } else {
                throw t
            }
        }
    }

    private fun findCleartextRedirect(err: Throwable): ScopedCleartextRedirectException? {
        var cur: Throwable? = err
        var depth = 0
        while (cur != null && depth < 12) {
            if (cur is ScopedCleartextRedirectException) return cur
            cur = cur.cause
            depth++
        }
        return null
    }

    private fun closeSocketQuietly() {
        runCatching { bodyStream?.close() }
        bodyStream = null
        runCatching { socket?.close() }
        socket = null
    }

    private fun buildHttpRequestBytes(
        uri: Uri,
        host: String,
        port: Int,
        dataSpec: DataSpec,
    ): ByteArray {
        val method = when (dataSpec.httpMethod) {
            DataSpec.HTTP_METHOD_HEAD -> "HEAD"
            DataSpec.HTTP_METHOD_POST -> "POST"
            else -> "GET"
        }
        val path = uri.encodedPath?.takeIf { it.isNotEmpty() } ?: "/"
        val query = uri.encodedQuery?.takeIf { it.isNotEmpty() }?.let { "?$it" }.orEmpty()
        val hostHeader = if (port == 80) host else "$host:$port"

        val merged = linkedMapOf<String, String>()
        requestHeaders.forEach { (k, v) ->
            val ck = k.trim()
            val cv = v.trim()
            if (ck.isNotEmpty() && cv.isNotEmpty() && !ck.contains('\r') && !ck.contains('\n') && !cv.contains('\r') && !cv.contains('\n')) {
                merged[ck] = cv
            }
        }
        dataSpec.httpRequestHeaders.forEach { (k, v) ->
            val ck = k.trim()
            val cv = v.trim()
            if (ck.isNotEmpty() && cv.isNotEmpty() && !ck.contains('\r') && !ck.contains('\n') && !cv.contains('\r') && !cv.contains('\n')) {
                merged.keys.removeAll { it.equals(ck, ignoreCase = true) }
                merged[ck] = cv
            }
        }

        // Remove headers we control explicitly so framing stays valid.
        merged.keys.removeAll {
            it.equals("Host", true) ||
                it.equals("Connection", true) ||
                it.equals("Accept-Encoding", true)
        }

        if (merged.keys.none { it.equals("User-Agent", true) }) {
            merged["User-Agent"] = explicitUserAgent?.takeIf { it.isNotBlank() } ?: DEFAULT_USER_AGENT
        }
        if (merged.keys.none { it.equals("Accept", true) }) {
            merged["Accept"] = "*/*"
        }

        val sessionCookie = cookieStore.cookieHeaderFor(host)
        if (sessionCookie.isNotEmpty()) {
            val existing = merged.entries.firstOrNull { it.key.equals("Cookie", true) }?.value.orEmpty()
            merged.keys.removeAll { it.equals("Cookie", true) }
            merged["Cookie"] = listOf(existing, sessionCookie).filter { it.isNotBlank() }.joinToString("; ")
        }

        if (dataSpec.position > 0L || dataSpec.length != C.LENGTH_UNSET.toLong()) {
            val end = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                (dataSpec.position + dataSpec.length - 1L).toString()
            } else {
                ""
            }
            merged.keys.removeAll { it.equals("Range", true) }
            merged["Range"] = "bytes=${dataSpec.position}-$end"
        }

        val sb = StringBuilder(256)
        sb.append("$method $path$query HTTP/1.1\r\n")
        sb.append("Host: $hostHeader\r\n")
        sb.append("Accept-Encoding: identity\r\n")
        sb.append("Connection: close\r\n")
        merged.forEach { (k, v) ->
            sb.append("$k: $v\r\n")
        }
        val postBody = if (method == "POST") dataSpec.httpBody else null
        if (postBody != null && postBody.isNotEmpty()) {
            sb.append("Content-Length: ${postBody.size}\r\n")
        }
        sb.append("\r\n")

        val head = sb.toString().toByteArray(Charsets.ISO_8859_1)
        return if (postBody != null && postBody.isNotEmpty()) head + postBody else head
    }

    private fun readStatusAndHeaders(input: InputStream): Triple<Int, String, Map<String, List<String>>> {
        val statusLine = readAsciiLine(input, MAX_HEADER_LINE_BYTES)
            ?: throw IOException("Empty HTTP response status line")
        val parts = statusLine.split(' ', limit = 3)
        val code = parts.getOrNull(1)?.toIntOrNull()
            ?: throw IOException("Malformed HTTP status line: $statusLine")
        val message = parts.getOrNull(2).orEmpty()

        val headers = linkedMapOf<String, MutableList<String>>()
        var totalBytes = statusLine.length
        var count = 0
        while (true) {
            val line = readAsciiLine(input, MAX_HEADER_LINE_BYTES) ?: break
            if (line.isEmpty()) break
            count++
            totalBytes += line.length
            if (count > MAX_HEADERS || totalBytes > MAX_HEADER_BLOCK_BYTES) {
                throw IOException("HTTP response headers exceeded safety cap")
            }
            val colon = line.indexOf(':')
            if (colon > 0) {
                val name = line.substring(0, colon).trim()
                val value = line.substring(colon + 1).trim()
                headers.getOrPut(name) { mutableListOf() }.add(value)
            }
        }
        return Triple(code, message, headers)
    }

    private fun headerFirst(headers: Map<String, List<String>>, name: String): String? =
        headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value?.firstOrNull()

    companion object {
        private const val DEFAULT_CONNECT_TIMEOUT_MS = 10_000
        private const val DEFAULT_READ_TIMEOUT_MS = 15_000
        private const val MAX_REDIRECTS = 5
        private const val MAX_HEADER_LINE_BYTES = 16 * 1024
        private const val MAX_HEADERS = 128
        private const val MAX_HEADER_BLOCK_BYTES = 64 * 1024
        private const val DEFAULT_USER_AGENT = "Aperture/2.1 (Android; ExoPlayer)"
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)

        private val BLOCKED_CLEARTEXT_HOST_SUFFIXES = listOf(
            "googleapis.com",
            "firebaseio.com",
            "firebaseapp.com",
            "gstatic.com",
            "trakt.tv",
            "simkl.com",
            "mdblist.com",
            "real-debrid.com",
            "alldebrid.com",
            "torbox.app",
            "premiumize.me",
            "anilist.co",
        )

        internal fun isAllowedLoopbackProxyComponents(scheme: String?, rawHost: String?, port: Int): Boolean {
            if (!scheme.equals("http", ignoreCase = true)) return false
            if (port !in 1024..65535) return false
            val host = rawHost?.trim()?.lowercase(Locale.ROOT)?.trim('[', ']') ?: return false
            return host == "127.0.0.1" || host == "::1"
        }

        fun isAllowedLoopbackProxyUrl(rawUrl: String): Boolean {
            val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
            return isAllowedLoopbackProxyComponents(uri.scheme, uri.host, uri.port)
        }

        internal fun validateCleartextTarget(rawHost: String) {
            val host = rawHost.lowercase(Locale.ROOT).trim('[', ']', '.')
            if (host.isEmpty()) throw SecurityException("Empty stream host")
            if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local") || host.endsWith(".internal")) {
                throw SecurityException("Cleartext stream to local host blocked: $host")
            }
            if (BLOCKED_CLEARTEXT_HOST_SUFFIXES.any { host == it || host.endsWith(".$it") }) {
                throw SecurityException("Cleartext HTTP to sensitive API host blocked: $host")
            }
            if (isBlockedLiteralIp(host)) {
                throw SecurityException("Cleartext stream to private/restricted IP blocked: $host")
            }
        }

        internal fun isBlockedAddress(addr: InetAddress): Boolean {
            if (addr.isAnyLocalAddress ||
                addr.isLoopbackAddress ||
                addr.isLinkLocalAddress ||
                addr.isSiteLocalAddress ||
                addr.isMulticastAddress
            ) {
                return true
            }
            val bytes = addr.address
            if (bytes.size == 4) {
                val a = bytes[0].toInt() and 0xFF
                val b = bytes[1].toInt() and 0xFF
                return a == 0 ||
                    a == 10 ||
                    a == 127 ||
                    (a == 169 && b == 254) ||
                    (a == 172 && b in 16..31) ||
                    (a == 192 && b == 168) ||
                    (a == 100 && b in 64..127) ||
                    a >= 224
            }
            return false
        }

        private fun isBlockedLiteralIp(host: String): Boolean {
            val parts = host.split('.')
            if (parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }) {
                val a = parts[0].toInt()
                val b = parts[1].toInt()
                return a == 0 ||
                    a == 10 ||
                    a == 127 ||
                    (a == 169 && b == 254) ||
                    (a == 172 && b in 16..31) ||
                    (a == 192 && b == 168) ||
                    (a == 100 && b in 64..127) ||
                    a >= 224
            }
            return false
        }

        private fun resolvePublicAddress(host: String): InetAddress {
            val addrs = InetAddress.getAllByName(host)
            if (addrs.isEmpty()) throw IOException("Could not resolve host: $host")
            val blocked = addrs.firstOrNull { isBlockedAddress(it) }
            if (blocked != null) {
                throw SecurityException("Stream host $host resolved to blocked private address")
            }
            return addrs.firstOrNull { it.address.size == 4 } ?: addrs.first()
        }

        internal fun resolveRedirectUri(base: Uri, location: String): Uri =
            runCatching {
                val resolved = URI(base.toString()).resolve(location).toString()
                Uri.parse(resolved)
            }.getOrElse { Uri.parse(location) }

        internal fun readAsciiLine(input: InputStream, maxBytes: Int): String? {
            val out = ByteArrayOutputStream()
            var sawAny = false
            while (true) {
                val b = input.read()
                if (b == -1) return if (!sawAny) null else out.toString(Charsets.ISO_8859_1.name())
                sawAny = true
                if (b == '\n'.code) {
                    val bytes = out.toByteArray()
                    val end = if (bytes.isNotEmpty() && bytes.last() == '\r'.code.toByte()) bytes.size - 1 else bytes.size
                    return String(bytes, 0, end, Charsets.ISO_8859_1)
                }
                out.write(b)
                if (out.size() > maxBytes) throw IOException("HTTP line exceeded $maxBytes bytes")
            }
        }
    }
}

private object EmptyInputStream : InputStream() {
    override fun read(): Int = -1
}

private class FixedLengthInputStream(
    private val delegate: InputStream,
    private var remaining: Long,
) : InputStream() {
    override fun read(): Int {
        if (remaining <= 0L) return -1
        val v = delegate.read()
        if (v != -1) remaining--
        return v
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (remaining <= 0L) return -1
        val toRead = minOf(len.toLong(), remaining).toInt()
        val n = delegate.read(b, off, toRead)
        if (n > 0) remaining -= n.toLong()
        return n
    }

    override fun close() = delegate.close()
}

internal class ChunkedInputStream(
    private val delegate: InputStream,
) : InputStream() {
    private var remainingInChunk = 0
    private var eof = false

    override fun read(): Int {
        val single = ByteArray(1)
        return if (read(single, 0, 1) == -1) -1 else (single[0].toInt() and 0xFF)
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (eof || len == 0) return if (eof) -1 else 0
        if (remainingInChunk == 0) {
            val sizeLine = ScopedHttpStreamDataSource.readAsciiLine(delegate, 4096)
                ?: throw EOFException("Unexpected EOF reading chunk size")
            val hex = sizeLine.substringBefore(';').trim()
            val chunkSize = hex.toIntOrNull(16)
                ?: throw IOException("Invalid HTTP chunk size: '$sizeLine'")
            if (chunkSize == 0) {
                // Drain optional trailing headers up to blank line
                while (true) {
                    val trailer = ScopedHttpStreamDataSource.readAsciiLine(delegate, 4096) ?: break
                    if (trailer.isEmpty()) break
                }
                eof = true
                return -1
            }
            remainingInChunk = chunkSize
        }
        val toRead = minOf(len, remainingInChunk)
        val read = delegate.read(b, off, toRead)
        if (read == -1) throw EOFException("Unexpected EOF inside HTTP chunk")
        remainingInChunk -= read
        if (remainingInChunk == 0) {
            // Consume trailing CRLF after chunk payload
            ScopedHttpStreamDataSource.readAsciiLine(delegate, 16)
        }
        return read
    }

    override fun close() = delegate.close()
}
