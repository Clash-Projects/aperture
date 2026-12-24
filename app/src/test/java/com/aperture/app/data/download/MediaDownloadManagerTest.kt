package com.aperture.app.data.download

import com.aperture.app.domain.model.StreamSource
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaDownloadManagerTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun parseContentRangeTotal_parsesValidAndUnsatisfiedRanges() {
        assertEquals(1234L, MediaDownloadManager.parseContentRangeTotal("bytes 100-999/1234"))
        assertEquals(5000000L, MediaDownloadManager.parseContentRangeTotal("bytes */5000000"))
        assertEquals(-1L, MediaDownloadManager.parseContentRangeTotal("bytes 0-5/*"))
        assertEquals(-1L, MediaDownloadManager.parseContentRangeTotal("bytes 0-5/0"))
        assertEquals(-1L, MediaDownloadManager.parseContentRangeTotal(""))
        assertEquals(-1L, MediaDownloadManager.parseContentRangeTotal(null))
        assertEquals(-1L, MediaDownloadManager.parseContentRangeTotal("invalid"))
    }

    @Test
    fun headersEncoding_roundTripsValidEntriesAndDropsBlank() {
        val headers = mapOf(
            "Referer" to "https://example.com/watch",
            "User-Agent" to "Aperture/1.0",
            "" to "ignored",
            "Empty" to "   ",
        )
        val encoded = MediaDownloadManager.encodeHeaders(headers, json)
        assertTrue(encoded.isNotBlank())

        val decoded = MediaDownloadManager.decodeHeaders(encoded, json)
        assertEquals(
            mapOf(
                "Referer" to "https://example.com/watch",
                "User-Agent" to "Aperture/1.0",
            ),
            decoded,
        )
        assertEquals(emptyMap<String, String>(), MediaDownloadManager.decodeHeaders("", json))
        assertEquals(emptyMap<String, String>(), MediaDownloadManager.decodeHeaders("{bad", json))
    }

    private fun stream(url: String, format: String) = StreamSource(
        id = "test",
        url = url,
        qualityLabel = "1080p",
        resolution = 1080,
        format = format,
        providerId = "provider",
        providerName = "Provider",
    )

    @Test
    fun isDirectDownloadable_allowsHttpVideoAndRejectsStreamingManifests() {
        assertTrue(MediaDownloadManager.isDirectDownloadable(stream("https://cdn.example.com/movie.mp4?token=abc", "MP4")))
        assertTrue(MediaDownloadManager.isDirectDownloadable(stream("http://cdn.example.com/episode.mkv", "MKV")))
        assertFalse(MediaDownloadManager.isDirectDownloadable(stream("https://cdn.example.com/master.m3u8", "MP4")))
        assertFalse(MediaDownloadManager.isDirectDownloadable(stream("https://cdn.example.com/stream", "HLS")))
        assertFalse(MediaDownloadManager.isDirectDownloadable(stream("https://cdn.example.com/manifest.mpd", "DASH")))
        assertFalse(MediaDownloadManager.isDirectDownloadable(stream("file:///sdcard/video.mp4", "MP4")))
    }
}
