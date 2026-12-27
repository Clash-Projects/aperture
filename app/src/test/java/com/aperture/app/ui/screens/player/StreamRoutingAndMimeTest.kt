package com.aperture.app.ui.screens.player

import androidx.media3.common.MimeTypes
import com.aperture.app.domain.model.StreamSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamRoutingAndMimeTest {

    private fun stream(
        url: String = "https://cdn.example.com/play/token123",
        format: String = "MP4",
        container: String = "",
        mimeType: String = "",
        kind: String = "",
        headers: Map<String, String> = emptyMap(),
    ) = StreamSource(
        id = "s1",
        url = url,
        qualityLabel = "1080p",
        resolution = 1080,
        format = format,
        providerId = "p1",
        providerName = "Provider",
        container = container,
        mimeType = mimeType,
        kind = kind,
        headers = headers,
    )

    @Test
    fun `resolvePlaybackMimeType honors hls container and mimeType even without m3u8 extension`() {
        assertEquals(
            MimeTypes.APPLICATION_M3U8,
            resolvePlaybackMimeType(stream(container = "hls")),
        )
        assertEquals(
            MimeTypes.APPLICATION_M3U8,
            resolvePlaybackMimeType(stream(mimeType = "application/x-mpegURL")),
        )
        assertEquals(
            MimeTypes.APPLICATION_M3U8,
            resolvePlaybackMimeType(stream(mimeType = "application/x-mpegURL; charset=utf-8")),
        )
        assertEquals(
            MimeTypes.APPLICATION_M3U8,
            resolvePlaybackMimeType(stream(mimeType = "video/x-mpegurl")),
        )
        assertEquals(
            MimeTypes.APPLICATION_M3U8,
            resolvePlaybackMimeType(stream(container = "hls", mimeType = "video/mp4")),
        )
        assertEquals(
            MimeTypes.APPLICATION_MPD,
            resolvePlaybackMimeType(stream(mimeType = "application/dash+xml; charset=utf-8")),
        )
    }

    @Test
    fun `StreamSource isEmbed detects embed and iframe streams cleanly`() {
        assertTrue(stream(url = "https://flixcloud.cc/e/abc", container = "embed").isEmbed)
        assertTrue(stream(url = "https://flixcloud.cc/e/abc", kind = "embed").isEmbed)
        assertTrue(stream(url = "https://flixcloud.cc/e/abc", container = "iframe").isEmbed)
        assertTrue(stream(url = "https://flixcloud.cc/e/abc", format = "EMBED").isEmbed)
        assertTrue(stream(url = "https://flixcloud.cc/e/abc", mimeType = "text/html; charset=utf-8").isEmbed)

        assertFalse(stream(url = "https://cdn.example.com/v.m3u8", format = "HLS", container = "hls").isEmbed)
        assertFalse(stream(url = "https://cdn.example.com/v.mp4", format = "MP4", container = "mp4").isEmbed)
    }

    @Test
    fun `sanitizePlaybackHeaders strips unsafe headers and keeps addon headers`() {
        val cleaned = PlaybackHttpDiagnostics.sanitizePlaybackHeaders(
            mapOf(
                "Host" to "stale.example.com",
                "Content-Length" to "123",
                "Referer" to "https://ref.example.com/",
                "Origin" to "https://ref.example.com",
                "User-Agent" to "CustomUA/1.0",
                "Cookie" to "sid=abc",
                "Blank" to "   ",
            ),
        )
        assertEquals(
            mapOf(
                "Referer" to "https://ref.example.com/",
                "Origin" to "https://ref.example.com",
                "User-Agent" to "CustomUA/1.0",
                "Cookie" to "sid=abc",
            ),
            cleaned,
        )
    }
}
