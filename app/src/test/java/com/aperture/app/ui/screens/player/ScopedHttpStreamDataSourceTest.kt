package com.aperture.app.ui.screens.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.net.InetAddress

class ScopedHttpStreamDataSourceTest {

    @Test
    fun `allows public IPTV hosts and blocks private or sensitive hosts`() {
        // Real IPTV public IPs from logs must be permitted for scoped playback
        ScopedHttpStreamDataSource.validateCleartextTarget("103.199.160.85")
        ScopedHttpStreamDataSource.validateCleartextTarget("103.168.18.83")

        val blocked = listOf(
            "localhost",
            "127.0.0.1",
            "10.0.0.5",
            "172.16.0.1",
            "192.168.1.10",
            "169.254.169.254",
            "100.64.0.1",
            "metadata.google.internal",
            "firebaseio.com",
            "api.trakt.tv",
            "api.simkl.com",
            "www.googleapis.com",
            "api.mdblist.com",
            "api.real-debrid.com",
        )
        blocked.forEach { host ->
            val rejected = runCatching { ScopedHttpStreamDataSource.validateCleartextTarget(host) }.isFailure
            assertTrue("Expected cleartext host to be blocked: $host", rejected)
        }
    }

    @Test
    fun `blocks private and loopback InetAddresses`() {
        assertTrue(ScopedHttpStreamDataSource.isBlockedAddress(InetAddress.getByName("127.0.0.1")))
        assertTrue(ScopedHttpStreamDataSource.isBlockedAddress(InetAddress.getByName("10.1.2.3")))
        assertTrue(ScopedHttpStreamDataSource.isBlockedAddress(InetAddress.getByName("192.168.0.1")))
        assertTrue(ScopedHttpStreamDataSource.isBlockedAddress(InetAddress.getByName("169.254.169.254")))
        assertFalse(ScopedHttpStreamDataSource.isBlockedAddress(InetAddress.getByName("103.199.160.85")))
    }

    @Test
    fun `decodes HTTP chunked transfer encoding with extensions and trailers`() {
        val raw = "5;ext=1\r\nHello\r\n6\r\n World\r\n0\r\nX-Trailer: ok\r\n\r\n"
        val stream = ChunkedInputStream(ByteArrayInputStream(raw.toByteArray(Charsets.ISO_8859_1)))
        val decoded = stream.readBytes().toString(Charsets.UTF_8)
        assertEquals("Hello World", decoded)
    }

    @Test
    fun `tracks per-host cookies inside scoped playback jar`() {
        val jar = ScopedPlaybackCookieStore()
        jar.saveFromHeaders("103.199.160.85", listOf("sid=abc123; Path=/; HttpOnly", "token=xyz"))
        val header = jar.cookieHeaderFor("103.199.160.85")
        assertTrue(header.contains("sid=abc123"))
        assertTrue(header.contains("token=xyz"))
        assertEquals("", jar.cookieHeaderFor("other.example.com"))
    }
}
