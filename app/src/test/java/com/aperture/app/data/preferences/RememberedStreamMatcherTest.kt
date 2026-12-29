package com.aperture.app.data.preferences

import com.aperture.app.domain.model.ProviderResolutionResult
import com.aperture.app.domain.model.StreamSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RememberedStreamMatcherTest {

    private fun stream(
        id: String,
        qualityLabel: String = "",
        resolution: Int = 0,
        format: String = "HLS",
        audioLang: String = "",
        label: String = "",
        providerId: String = "p1",
        providerName: String = "Source One",
    ) = StreamSource(
        id = id,
        url = "https://example.com/$id.m3u8",
        qualityLabel = qualityLabel,
        resolution = resolution,
        format = format,
        providerId = providerId,
        providerName = providerName,
        audioLang = audioLang,
        label = label,
    )

    private fun provider(id: String, name: String, vararg streams: StreamSource) =
        ProviderResolutionResult(
            providerId = id,
            providerName = name,
            streams = streams.toList(),
            subtitles = emptyList(),
        )

    @Test
    fun `matches exact provider quality and language first`() {
        val chosen = stream("s2", qualityLabel = "1080p", resolution = 1080, audioLang = "hi", providerId = "p1")
        val choice = RememberedStreamMatcher.toChoice("p1", "Source One", chosen, RememberedStreamScope.TITLE)
        val results = listOf(
            provider(
                "p2",
                "Source Two",
                stream("other_hi", qualityLabel = "1080p", resolution = 1080, audioLang = "hi", providerId = "p2"),
            ),
            provider(
                "p1",
                "Source One",
                stream("s_en", qualityLabel = "1080p", resolution = 1080, audioLang = "en", providerId = "p1"),
                stream("s_hi", qualityLabel = "1080p", resolution = 1080, audioLang = "hi", providerId = "p1"),
            ),
        )

        val matched = RememberedStreamMatcher.findMatchingStream(choice, results)
        assertEquals("s_hi", matched?.id)
    }

    @Test
    fun `matches same resolution and language across series episodes with different labels`() {
        val ep1 = stream("ep1", qualityLabel = "Ep 1 · 1080p Hindi Dub", resolution = 1080, label = "Hindi")
        val choice = RememberedStreamMatcher.toChoice("p1", "Source One", ep1, RememberedStreamScope.TITLE)

        val ep2Results = listOf(
            provider(
                "p1",
                "Source One",
                stream("ep2_en", qualityLabel = "Ep 2 · 1080p English", resolution = 1080, label = "English"),
                stream("ep2_720_hi", qualityLabel = "Ep 2 · 720p Hindi", resolution = 720, label = "Hindi"),
                stream("ep2_1080_hi", qualityLabel = "Ep 2 · 1080p Hindi", resolution = 1080, label = "Hindi"),
            ),
        )

        val matched = RememberedStreamMatcher.findMatchingStream(choice, ep2Results)
        assertEquals("ep2_1080_hi", matched?.id)
    }

    @Test
    fun `falls back to another provider matching same language and quality when saved provider missing`() {
        val ep1 = stream("ep1", qualityLabel = "4K HDR", resolution = 0, label = "Dual Audio", providerId = "p1")
        val choice = RememberedStreamMatcher.toChoice("p1", "Source One", ep1, RememberedStreamScope.TITLE)
        assertEquals(2160, choice.resolution)
        assertEquals("dual", choice.language)

        val results = listOf(
            provider(
                "p2",
                "Source Two",
                stream("a", qualityLabel = "1080p", resolution = 1080, audioLang = "en", providerId = "p2"),
                stream("b", qualityLabel = "2160p Multi Audio", resolution = 2160, providerId = "p2"),
            ),
        )

        val matched = RememberedStreamMatcher.findMatchingStream(choice, results)
        assertEquals("b", matched?.id)
    }

    @Test
    fun `strict global default returns null instead of switching language silently`() {
        val saved = stream("saved", qualityLabel = "1080p", resolution = 1080, audioLang = "hi")
        val choice = RememberedStreamMatcher.toChoice("p1", "Source One", saved, RememberedStreamScope.ALL_MOVIES)

        val results = listOf(
            provider(
                "p1",
                "Source One",
                stream("en_1080", qualityLabel = "1080p", resolution = 1080, audioLang = "en"),
                stream("en_720", qualityLabel = "720p", resolution = 720, audioLang = "en"),
            ),
        )

        assertNull(RememberedStreamMatcher.findMatchingStream(choice, results, strictLanguageAndQuality = true))
    }

    @Test
    fun `strict global default matches same language at different resolution when exact unavailable`() {
        val saved = stream("saved", qualityLabel = "1080p", resolution = 1080, audioLang = "ja")
        val choice = RememberedStreamMatcher.toChoice("p1", "Source One", saved, RememberedStreamScope.ALL_SERIES)

        val results = listOf(
            provider(
                "p2",
                "Source Two",
                stream("en_1080", qualityLabel = "1080p", resolution = 1080, audioLang = "en"),
                stream("ja_720", qualityLabel = "720p", resolution = 720, audioLang = "ja"),
            ),
        )

        val matched = RememberedStreamMatcher.findMatchingStream(choice, results, strictLanguageAndQuality = true)
        assertNotNull(matched)
        assertEquals("ja_720", matched?.id)
    }

    @Test
    fun `summary label formats resolution and language cleanly`() {
        val s = stream("s", qualityLabel = "4K UHD", resolution = 2160, audioLang = "hi")
        val choice = RememberedStreamMatcher.toChoice("p1", "Source One", s, RememberedStreamScope.ALL_TITLES)
        assertEquals("4K · Hindi", choice.summaryLabel())
    }
}
