package com.aperture.app.data.addon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.DeflaterOutputStream
import java.util.zip.GZIPOutputStream

class NuvioJsFetchDecodingTest {

    private fun gzip(text: String): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(text.toByteArray(Charsets.UTF_8)) }
        return out.toByteArray()
    }

    private fun deflate(text: String): ByteArray {
        val out = ByteArrayOutputStream()
        DeflaterOutputStream(out).use { it.write(text.toByteArray(Charsets.UTF_8)) }
        return out.toByteArray()
    }

    @Test
    fun `decompresses gzip when Content-Encoding header is gzip`() {
        val payload = """{"result":"ok","data":[{"id":"1"}]}"""
        val decoded = NuvioJsRunner.decodeResponseBody(gzip(payload), "gzip")
        assertEquals(payload, decoded.toString(Charsets.UTF_8))
    }

    @Test
    fun `decompresses gzip by magic bytes when Content-Encoding header is absent`() {
        val payload = """{"result":"ok","count":42}"""
        val decoded = NuvioJsRunner.decodeResponseBody(gzip(payload), null)
        assertEquals(payload, decoded.toString(Charsets.UTF_8))
    }

    @Test
    fun `decompresses deflate when Content-Encoding header is deflate`() {
        val payload = """{"items":["a","b"]}"""
        val decoded = NuvioJsRunner.decodeResponseBody(deflate(payload), "deflate")
        assertEquals(payload, decoded.toString(Charsets.UTF_8))
    }

    @Test
    fun `respects maxBytes cap on decompressed output`() {
        val payload = "x".repeat(4096)
        val decoded = NuvioJsRunner.decodeResponseBody(gzip(payload), "gzip", maxBytes = 128)
        assertEquals(128, decoded.size)
    }

    @Test
    fun `returns plain json bytes untouched`() {
        val raw = """{"ok":true}""".toByteArray(Charsets.UTF_8)
        val decoded = NuvioJsRunner.decodeResponseBody(raw, null)
        assertSame(raw, decoded)
    }
}
