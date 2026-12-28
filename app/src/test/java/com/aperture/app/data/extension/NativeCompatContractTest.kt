package com.aperture.app.data.extension

import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.Score
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.capitalizeString
import com.lagradost.cloudstream3.extractors.generatedCompatExtractors
import com.lagradost.cloudstream3.extractors.helper.CryptoJS
import com.lagradost.cloudstream3.fixTitle
import com.lagradost.cloudstream3.getFolderPrefix
import com.lagradost.cloudstream3.imdbUrlToId
import com.lagradost.cloudstream3.isMovieType
import com.lagradost.cloudstream3.sortUrls
import com.lagradost.cloudstream3.splitUrlParameters
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.Levenshtein
import com.lagradost.cloudstream3.utils.Qualities
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeCompatContractTest {

    @Test
    fun scoreOverloadsMatchAllPrimitiveAndStringForms() {
        assertEquals(8.5, Score.from10(8.5)!!.toDouble(10), 0.01)
        assertEquals(8.0, Score.from10(8)!!.toDouble(10), 0.01)
        assertEquals(7.5, Score.from10(7.5f)!!.toDouble(10), 0.01)
        assertEquals(9.0, Score.from10("9.0")!!.toDouble(10), 0.01)
        assertEquals(8.5, Score.from100(85)!!.toDouble(10), 0.01)
        assertEquals(8.5, Score.from100(85.0)!!.toDouble(10), 0.01)
        assertEquals(8.0, Score.from5(4)!!.toDouble(10), 0.01)
        assertEquals(5.0, Score.from(2.5, 5)!!.toDouble(10), 0.01)
        assertEquals("8.5", Score.from10(8.5)!!.toString(10, 1, true))
        assertNull(Score.from10("invalid"))
        assertNull(Score.from(5, 0))
    }

    @Test
    fun tvTypeSupportsModernAndLegacyEntries() {
        assertTrue(TvType.Documentary.isMovieType())
        assertTrue(TvType.Video.isMovieType())
        assertEquals("Documentaries", TvType.Documentary.getFolderPrefix())
        assertEquals("Videos", TvType.Video.getFolderPrefix())
    }

    @Test
    fun pluginClassNameAcceptsNestedClassesAndRejectsUnsafeNames() {
        assertTrue(NativeExtensionSecurityGuard.isValidPluginClassName("com.example.MyPlugin"))
        assertTrue(NativeExtensionSecurityGuard.isValidPluginClassName("com.example.Outer\$InnerPlugin"))
        assertFalse(NativeExtensionSecurityGuard.isValidPluginClassName(""))
        assertFalse(NativeExtensionSecurityGuard.isValidPluginClassName("com.example..Bad"))
        assertFalse(NativeExtensionSecurityGuard.isValidPluginClassName("com/example/Bad"))
    }

    @Test
    fun mainApiHelpersBehaveAsExpected() {
        assertEquals("Hello", capitalizeString("hello"))
        assertEquals("The Dark Knight", fixTitle("the DARK knight"))
        assertEquals("tt1234567", imdbUrlToId("https://www.imdb.com/title/tt1234567/"))
        assertEquals("tt7654321", imdbUrlToId("ref=tt7654321"))
        val params = splitUrlParameters("https://example.com/watch?id=42&lang=en")
        assertEquals("42", params["id"])
        assertEquals("en", params["lang"])

        val links = setOf(
            ExtractorLink("a", "720", "https://example.com/720.m3u8", "", 720, type = ExtractorLinkType.M3U8),
            ExtractorLink("b", "1080", "https://example.com/1080.m3u8", "", 1080, type = ExtractorLinkType.M3U8),
        )
        assertEquals(1080, sortUrls(links).first().quality)
    }

    @Test
    fun qualitiesFormattingMatchesContract() {
        assertEquals("4K", Qualities.getStringByInt(Qualities.P2160.value))
        assertEquals("Auto", Qualities.getStringByInt(0))
        assertEquals("", Qualities.getStringByInt(Qualities.Unknown.value))
        assertEquals("Unknown", Qualities.getStringByIntFull(Qualities.Unknown.value))
    }

    @Test
    fun levenshteinMatchesMirrorDomains() {
        assertEquals(100, Levenshtein.ratio("example.com", "example.com"))
        assertTrue(Levenshtein.partialRatio("https://dood.la", "https://dood.to/e/abc123") >= 80)
    }

    @Test
    fun cryptoJsRoundTripsPayload() {
        val secret = "test-passphrase-123"
        val plain = "https://cdn.example.com/video/master.m3u8"
        val encrypted = CryptoJS.encrypt(secret, plain)
        val decrypted = CryptoJS.decrypt(secret, encrypted)
        assertEquals(plain, decrypted)
    }

    @Test
    fun generatedExtractorRegistryCoversCommonMirrors() {
        val classNames = generatedCompatExtractors.map { it.javaClass.simpleName }.toSet()
        listOf(
            "Rabbitstream",
            "Megacloud",
            "HubCloud",
            "DoodCxExtractor",
            "Ds2play",
            "VidHidePro1",
            "VidhideExtractor",
            "Dhcplay",
            "HglinkTo",
            "Smoothpre",
            "Peytonepre",
            "Dhtpre",
            "StreamHLS",
            "Dailymotion",
        ).forEach { expected ->
            assertTrue("Missing extractor compat class: $expected", expected in classNames)
        }
    }

    @Test
    fun apiHolderTracksAndRemovesPluginMappings() {
        assertEquals("Anime", APIHolder.capitalize("anime"))
        val api = object : MainAPI() {
            override var name: String = "TestCompatApi"
            override var mainUrl: String = "https://test-compat.example"
        }.apply { sourcePlugin = "test-plugin.cs3" }

        APIHolder.addPluginMapping(api)
        assertNotNull(APIHolder.getApiFromNameNull("TestCompatApi"))
        assertTrue(APIHolder.apis.any { it === api })
        assertTrue(APIHolder.allProviders.any { it === api })

        APIHolder.removePluginMapping(api)
        assertTrue(APIHolder.apis.none { it === api })
        assertTrue(APIHolder.allProviders.none { it === api })
    }

    @Test
    fun drmUuidConstantsAndBuilderLiveOnExtractorApiKt() {
        val extractorApiKt = Class.forName("com.lagradost.cloudstream3.utils.ExtractorApiKt")
        assertNotNull(extractorApiKt.getMethod("getCLEARKEY_UUID"))
        assertNotNull(extractorApiKt.getMethod("getWIDEVINE_UUID"))
        assertNotNull(extractorApiKt.getMethod("getPLAYREADY_UUID"))
        assertTrue(
            extractorApiKt.methods.any { it.name == "newDrmExtractorLink" },
        )
    }
}
