package com.aperture.app.data.addon

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveSportsAddonParsingTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val dummyKid = "00112233445566778899aabbccddeeff"
    private val dummyKey = "ffeeddccbbaa99887766554433221100"

    @Test
    fun parseJsResult_preservesLiveMimeTypeHeadersClearKeysAndDrmFallback() {
        val rawJson = """
            {
              "streams": [
                {
                  "url": "https://example.com/api/proxy?u=stream_one",
                  "quality": "auto",
                  "container": "dash",
                  "mimeType": "application/dash+xml",
                  "headers": {
                    "User-Agent": "TestPlayer/1.0",
                    "cookie": "__hdnea__=st=1~exp=2~hmac=dummy"
                  },
                  "kind": "live",
                  "audioLang": "hi",
                  "subtitles": [],
                  "label": "Hindi (DASH ClearKey)",
                  "clearKeys": {
                    "$dummyKid": "$dummyKey",
                    "bad": "entry"
                  },
                  "drm": {
                    "scheme": "clearkey",
                    "clearKeys": {
                      "$dummyKid": "$dummyKey"
                    }
                  }
                },
                {
                  "url": "https://example.com/api/proxy?u=stream_two",
                  "quality": "auto",
                  "container": "dash",
                  "mimeType": "application/dash+xml",
                  "kind": "live",
                  "audioLang": "en",
                  "label": "English (DRM Fallback)",
                  "drm": {
                    "scheme": "clearkey",
                    "clearKeys": {
                      "$dummyKid": "$dummyKey"
                    }
                  }
                },
                {
                  "url": "https://example.com/live/channel.m3u8",
                  "quality": "auto",
                  "container": "hls",
                  "mimeType": "application/x-mpegURL",
                  "kind": "live",
                  "label": "World Feed HLS"
                }
              ]
            }
        """.trimIndent()

        val (streams, error) = NuvioJsRunner.parseJsResult(rawJson, "sports_test", "Sports Test", json)
        assertNull(error)
        assertEquals(3, streams.size)

        val dashDirect = streams[0]
        assertTrue(dashDirect.isLive)
        assertEquals("live", dashDirect.kind)
        assertEquals("dash", dashDirect.container)
        assertEquals("DASH", dashDirect.format)
        assertEquals("application/dash+xml", dashDirect.mimeType)
        assertEquals("hi", dashDirect.audioLang)
        assertEquals("Hindi (DASH ClearKey)", dashDirect.label)
        assertEquals("Hindi (DASH ClearKey)", dashDirect.qualityLabel)
        assertEquals(0, dashDirect.resolution)
        assertEquals("TestPlayer/1.0", dashDirect.headers["User-Agent"])
        assertEquals("__hdnea__=st=1~exp=2~hmac=dummy", dashDirect.headers["Cookie"])
        assertFalse(dashDirect.headers.containsKey("Referer"))
        assertFalse(dashDirect.headers.containsKey("Origin"))
        assertEquals(mapOf(dummyKid to dummyKey), dashDirect.resolvedClearKeys)

        val dashFallback = streams[1]
        assertTrue(dashFallback.isLive)
        assertEquals(mapOf(dummyKid to dummyKey), dashFallback.resolvedClearKeys)

        val hls = streams[2]
        assertTrue(hls.isLive)
        assertEquals("HLS", hls.format)
        assertEquals("application/x-mpegURL", hls.mimeType)
        assertTrue(hls.resolvedClearKeys.isEmpty())
    }

    @Test
    fun parseProviderRepoManifest_preservesSportsTypesAndCatalogs() {
        val manifestJson = """
            {
              "id": "org.example.sports.repo",
              "name": "Example Sports Repo",
              "version": "1.0.0",
              "format": "provider_repo",
              "types": ["sports"],
              "catalogs": [
                { "type": "sports", "id": "live_matches", "name": "Live Matches" }
              ],
              "providers": [
                {
                  "id": "example_live",
                  "name": "Example Live",
                  "url": "https://example.com/provider.js",
                  "format": "js",
                  "types": ["sports"]
                }
              ]
            }
        """.trimIndent()

        val result = AddonManifestParser.parse(manifestJson, "https://example.com/repo.json", json)
        assertTrue(result.isSuccess)
        val manifest = result.getOrThrow()
        assertTrue(manifest.stremioTypes.contains("sports"))
        assertEquals(1, manifest.stremioCatalogs.size)
        assertEquals("live_matches", manifest.stremioCatalogs[0].id)
        assertEquals("sports", manifest.stremioCatalogs[0].type)
        assertTrue(AddonContentCategory.SPORTS in manifest.supportedCategories())
        assertFalse(AniListMetadataClient.isAnimeAddon(manifest))
    }

    @Test
    fun isAnimeAddon_returnsFalseForSportsOnlyManifestWithLookupCapability() {
        val manifest = AddonManifest(
            id = "org.example.sports",
            name = "Example Sports",
            version = "1.0.0",
            description = "Live sports streams",
            baseUrl = "https://example.com",
            capabilities = listOf("lookup", "stream", "sports"),
            stremioTypes = listOf("sports"),
        )
        assertNotNull(manifest)
        assertFalse(AniListMetadataClient.isAnimeAddon(manifest))
    }
}
