package com.aperture.app.data.network

import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ServerSocket
import kotlin.concurrent.thread

class RawIsoHttpSenderTest {

    @Test
    fun `containsNonAsciiIsoByte detects 0x80 to 0xFF and ignores normal ASCII`() {
        assertTrue(RawIsoHttpSender.containsNonAsciiIsoByte("h5sec\u00a0"))
        assertTrue(RawIsoHttpSender.containsNonAsciiIsoByte("\u00a0"))
        assertTrue(RawIsoHttpSender.containsNonAsciiIsoByte("byte\u0080"))
        assertTrue(RawIsoHttpSender.containsNonAsciiIsoByte("byte\u00ff"))

        assertFalse(RawIsoHttpSender.containsNonAsciiIsoByte("application/json"))
        assertFalse(RawIsoHttpSender.containsNonAsciiIsoByte("Bearer abc123"))
        assertFalse(RawIsoHttpSender.containsNonAsciiIsoByte("tab\tvalue"))
        assertFalse(RawIsoHttpSender.containsNonAsciiIsoByte(""))
    }

    @Test
    fun `buildRawRequestHeadBytes preserves trailing 0xA0 byte without trimming`() {
        val url = "https://example.com/api/test?a=1".toHttpUrl()
        val asciiHeaders = Headers.Builder()
            .add("Accept", "application/json")
            .add("X-Custom", "ascii-override-me")
            .build()
        val rawHeaders = linkedMapOf("X-Custom" to "val\u00a0")

        val headBytes = RawIsoHttpSender.buildRawRequestHeadBytes(
            method = "POST",
            httpUrl = url,
            asciiHeaders = asciiHeaders,
            rawNonAsciiHeaders = rawHeaders,
            bodyLength = 12,
        )
        val rawIso = String(headBytes, Charsets.ISO_8859_1)

        assertTrue(rawIso.startsWith("POST /api/test?a=1 HTTP/1.1\r\n"))
        assertTrue(rawIso.contains("Host: example.com\r\n"))
        assertTrue(rawIso.contains("Accept: application/json\r\n"))
        assertTrue(rawIso.contains("Content-Length: 12\r\n"))
        assertTrue(rawIso.contains("Connection: close\r\n"))
        assertFalse(rawIso.contains("ascii-override-me"))
        assertTrue(rawIso.contains("X-Custom: val\u00a0\r\n"))

        val marker = "X-Custom: val".toByteArray(Charsets.ISO_8859_1)
        val idx = indexOf(headBytes, marker)
        assertTrue(idx >= 0)
        assertEquals(0xA0.toByte(), headBytes[idx + marker.size])
        assertEquals('\r'.code.toByte(), headBytes[idx + marker.size + 1])
        assertEquals('\n'.code.toByte(), headBytes[idx + marker.size + 2])
    }

    @Test(expected = IllegalArgumentException::class)
    fun `buildRawRequestHeadBytes rejects CRLF injection in raw header value`() {
        RawIsoHttpSender.buildRawRequestHeadBytes(
            method = "GET",
            httpUrl = "https://example.com/".toHttpUrl(),
            asciiHeaders = Headers.Builder().build(),
            rawNonAsciiHeaders = mapOf("X-Test" to "bad\r\nInjected: yes\u00a0"),
            bodyLength = null,
        )
    }

    @Test
    fun `execute sends exact trailing 0xA0 byte over socket and decodes chunked response`() {
        val server = ServerSocket(0)
        val port = server.localPort
        var receivedHeadBytes = ByteArray(0)

        val worker = thread {
            server.use { srv ->
                srv.accept().use { client ->
                    val input = client.getInputStream()
                    val buf = ByteArray(4096)
                    var total = 0
                    while (total < buf.size) {
                        val read = input.read(buf, total, buf.size - total)
                        if (read <= 0) break
                        total += read
                        val end = RawIsoHttpSender.findHeaderTerminator(buf.copyOf(total))
                        if (end >= 0) {
                            receivedHeadBytes = buf.copyOf(end + 4)
                            break
                        }
                    }
                    val respBody = "hello-ok"
                    val resp = "HTTP/1.1 200 OK\r\n" +
                        "Content-Type: text/plain\r\n" +
                        "Transfer-Encoding: chunked\r\n\r\n" +
                        "${respBody.length.toString(16)}\r\n$respBody\r\n0\r\n\r\n"
                    client.getOutputStream().write(resp.toByteArray(Charsets.ISO_8859_1))
                    client.getOutputStream().flush()
                }
            }
        }

        val req = Request.Builder()
            .url("http://127.0.0.1:$port/check")
            .header("Accept", "text/plain")
            .get()
            .build()

        val response = RawIsoHttpSender.execute(
            okHttpClient = OkHttpClient(),
            req = req,
            bodyBytes = null,
            rawNonAsciiHeaders = mapOf("X-Raw-Token" to "abc\u00a0"),
        )
        worker.join(3000)

        response.use { resp ->
            assertEquals(200, resp.code)
            assertEquals("hello-ok", resp.body?.string())
        }
        val marker = "X-Raw-Token: abc".toByteArray(Charsets.ISO_8859_1)
        val idx = indexOf(receivedHeadBytes, marker)
        assertTrue("Expected X-Raw-Token header on wire", idx >= 0)
        assertEquals(0xA0.toByte(), receivedHeadBytes[idx + marker.size])
        assertEquals('\r'.code.toByte(), receivedHeadBytes[idx + marker.size + 1])
    }

    private fun indexOf(haystack: ByteArray, needle: ByteArray): Int {
        outer@ for (i in 0..(haystack.size - needle.size)) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }
}
