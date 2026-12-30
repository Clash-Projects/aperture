package com.aperture.app.data.network

import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Locale
import java.util.zip.GZIPInputStream
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.SSLSocket

/**
 * Raw HTTP/1.1 sender that writes header blocks directly in ISO-8859-1.
 *
 * OkHttp 4.12's `Headers.Builder.add()` rejects non-ASCII bytes (`0x80..0xFF`, e.g. `0xA0` / `\u00a0`),
 * and `Headers.Builder.addUnsafeNonAscii()` trims trailing whitespace (including U+00A0 via Kotlin's
 * `String.trim()`) and encodes non-ASCII values as UTF-8 instead of ISO-8859-1. Writing the request
 * head in ISO-8859-1 preserves exact byte values matching browser `fetch()` ByteString encoding.
 */
internal object RawIsoHttpSender {

    const val DEFAULT_MAX_RESPONSE_BYTES = 10 * 1024 * 1024 // 10 MiB

    fun containsNonAsciiIsoByte(value: String): Boolean =
        value.any { ch -> ch.code in 0x80..0xFF }

    fun execute(
        okHttpClient: OkHttpClient,
        req: Request,
        bodyBytes: ByteArray?,
        rawNonAsciiHeaders: Map<String, String>,
        followRedirects: Boolean = true,
        maxRedirects: Int = 5,
        maxResponseBytes: Int = DEFAULT_MAX_RESPONSE_BYTES,
        allowRedirectUrl: ((String) -> Boolean)? = null,
    ): Response {
        if (rawNonAsciiHeaders.isEmpty()) {
            return okHttpClient.newCall(req).execute()
        }

        var currentReq = req
        var currentBody = bodyBytes
        var currentRawHeaders = rawNonAsciiHeaders
        var redirects = 0

        while (true) {
            val httpUrl = currentReq.url
            val response = executeSingleHop(
                okHttpClient = okHttpClient,
                req = currentReq,
                bodyBytes = currentBody,
                rawNonAsciiHeaders = currentRawHeaders,
                maxResponseBytes = maxResponseBytes,
            )
            val code = response.code
            val location = response.header("Location")?.trim()
            if (!followRedirects || redirects >= maxRedirects || location.isNullOrEmpty() || code !in REDIRECT_CODES) {
                return response
            }
            val nextUrl = httpUrl.resolve(location) ?: return response
            if (allowRedirectUrl != null && !allowRedirectUrl(nextUrl.toString())) {
                return response
            }
            response.close()
            redirects++

            val switchToGet = code == 303 ||
                ((code == 301 || code == 302) && currentReq.method != "GET" && currentReq.method != "HEAD")
            val nextMethod = if (switchToGet) "GET" else currentReq.method
            val nextBody = if (switchToGet) null else currentBody
            val sameOrigin = nextUrl.scheme == httpUrl.scheme &&
                nextUrl.host.equals(httpUrl.host, ignoreCase = true) &&
                nextUrl.port == httpUrl.port

            val nextHeaders = currentReq.headers.newBuilder().apply {
                if (switchToGet) {
                    removeAll("Content-Length")
                    removeAll("Content-Type")
                    removeAll("Transfer-Encoding")
                }
            }.build()
            val nextReq = Request.Builder()
                .url(nextUrl)
                .headers(nextHeaders)
                .method(nextMethod, if (switchToGet) null else currentReq.body)
                .build()

            if (!sameOrigin) {
                return okHttpClient.newCall(nextReq).execute()
            }
            currentReq = nextReq
            currentBody = nextBody
        }
    }

    internal fun buildRawRequestHeadBytes(
        method: String,
        httpUrl: HttpUrl,
        asciiHeaders: Headers,
        rawNonAsciiHeaders: Map<String, String>,
        bodyLength: Int?,
    ): ByteArray {
        val targetHost = httpUrl.host
        val targetPort = httpUrl.port
        val defaultPort = if (httpUrl.isHttps) 443 else 80
        val hostHeader = if (targetPort == defaultPort) targetHost else "$targetHost:$targetPort"
        val requestTarget = buildString {
            append(httpUrl.encodedPath)
            httpUrl.encodedQuery?.let { append('?').append(it) }
        }

        val headBuilder = StringBuilder()
            .append(method).append(' ').append(requestTarget).append(" HTTP/1.1\r\n")
            .append("Host: ").append(hostHeader).append("\r\n")

        val rawKeysLower = rawNonAsciiHeaders.keys.map { it.trim().lowercase(Locale.ROOT) }.toSet()
        var hasContentLength = false
        for (i in 0 until asciiHeaders.size) {
            val name = asciiHeaders.name(i)
            val value = asciiHeaders.value(i)
            val lower = name.lowercase(Locale.ROOT)
            if (
                lower in rawKeysLower ||
                lower == "host" ||
                lower == "connection" ||
                lower == "accept-encoding"
            ) {
                continue
            }
            if (lower == "content-length") {
                hasContentLength = true
            }
            headBuilder.append(name).append(": ").append(value).append("\r\n")
        }
        if (bodyLength != null && !hasContentLength) {
            headBuilder.append("Content-Length: ").append(bodyLength).append("\r\n")
        }
        rawNonAsciiHeaders.forEach { (rawName, rawValue) ->
            val name = rawName.trim()
            if (name.isEmpty()) return@forEach
            require(!containsControlBreak(name) && !containsControlBreak(rawValue)) {
                "Invalid control character in HTTP header '$name'"
            }
            // Do NOT trim rawValue — trailing ISO-8859-1 bytes such as 0xA0 (\u00a0) must be preserved verbatim.
            headBuilder.append(name).append(": ").append(rawValue).append("\r\n")
        }
        headBuilder.append("Connection: close\r\n\r\n")
        return headBuilder.toString().toByteArray(Charsets.ISO_8859_1)
    }

    private fun executeSingleHop(
        okHttpClient: OkHttpClient,
        req: Request,
        bodyBytes: ByteArray?,
        rawNonAsciiHeaders: Map<String, String>,
        maxResponseBytes: Int,
    ): Response {
        val httpUrl = req.url
        val targetHost = httpUrl.host
        val targetPort = httpUrl.port
        val connectTimeout = okHttpClient.connectTimeoutMillis.coerceAtLeast(1_000)
        val readTimeout = okHttpClient.readTimeoutMillis.coerceAtLeast(1_000)

        val rawSocket = if (httpUrl.isHttps) {
            okHttpClient.sslSocketFactory.createSocket() as SSLSocket
        } else {
            Socket()
        }

        return rawSocket.use { sock ->
            sock.connect(InetSocketAddress(targetHost, targetPort), connectTimeout)
            sock.soTimeout = readTimeout

            if (sock is SSLSocket) {
                val strippedHost = targetHost.removePrefix("[").removeSuffix("]")
                val isIpLiteral = strippedHost.contains(':') || (strippedHost.isNotEmpty() && strippedHost.all { it.isDigit() || it == '.' })
                val sslParams = sock.sslParameters
                if (!isIpLiteral) {
                    sslParams.serverNames = listOf(SNIHostName(targetHost))
                }
                sslParams.endpointIdentificationAlgorithm = "HTTPS"
                sock.sslParameters = sslParams
                sock.startHandshake()

                if (!okHttpClient.hostnameVerifier.verify(targetHost, sock.session)) {
                    throw SSLPeerUnverifiedException("Hostname $targetHost not verified")
                }
            }

            val headBytes = buildRawRequestHeadBytes(
                method = req.method,
                httpUrl = httpUrl,
                asciiHeaders = req.headers,
                rawNonAsciiHeaders = rawNonAsciiHeaders,
                bodyLength = bodyBytes?.size,
            )

            val out = sock.outputStream
            out.write(headBytes)
            if (bodyBytes != null && bodyBytes.isNotEmpty()) {
                out.write(bodyBytes)
            }
            out.flush()

            val rawBytes = readBounded(sock.inputStream, maxResponseBytes)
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
            var contentType = "application/octet-stream"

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
                bodyRaw = GZIPInputStream(ByteArrayInputStream(bodyRaw)).use { gzipIn ->
                    readBounded(gzipIn, maxResponseBytes)
                }
            }

            val parsedMediaType = runCatching { contentType.toMediaType() }.getOrNull()
                ?: "application/octet-stream".toMediaType()

            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(message)
                .headers(respHeadersBuilder.build())
                .body(bodyRaw.toResponseBody(parsedMediaType))
                .build()
        }
    }

    private fun readBounded(input: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (total < maxBytes) {
            val toRead = minOf(buf.size, maxBytes - total)
            val read = input.read(buf, 0, toRead)
            if (read <= 0) break
            out.write(buf, 0, read)
            total += read
        }
        return out.toByteArray()
    }

    private fun containsControlBreak(value: String): Boolean =
        value.any { it == '\r' || it == '\n' || it == '\u0000' }

    internal fun findHeaderTerminator(data: ByteArray): Int {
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

    internal fun decodeChunkedBody(chunked: ByteArray): ByteArray {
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

    private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
}
