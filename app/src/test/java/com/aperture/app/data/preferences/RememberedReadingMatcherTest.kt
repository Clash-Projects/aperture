package com.aperture.app.data.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RememberedReadingMatcherTest {

    private val sources = listOf(
        RememberedReadingMatcher.SourceCandidate(
            key = "addon1:src_a",
            providerId = "src_a",
            providerName = "Source A",
            availableLanguages = listOf("en", "ja"),
        ),
        RememberedReadingMatcher.SourceCandidate(
            key = "addon2:src_b",
            providerId = "src_b",
            providerName = "Source B",
            availableLanguages = listOf("es", "pt-br"),
        ),
    )

    @Test
    fun `displayLanguage returns friendly names`() {
        assertEquals("English", RememberedReadingMatcher.displayLanguage("en"))
        assertEquals("Portuguese (BR)", RememberedReadingMatcher.displayLanguage("pt_br"))
        assertEquals("All Languages", RememberedReadingMatcher.displayLanguage("all"))
        assertEquals("All Languages", RememberedReadingMatcher.displayLanguage(""))
        assertEquals("Hindi", RememberedReadingMatcher.displayLanguage("hi"))
    }

    @Test
    fun `findBestMatch prefers saved source and exact language`() {
        val choice = RememberedReadingChoice(
            sourceKey = "addon1:src_a",
            providerId = "src_a",
            providerName = "Source A",
            language = "ja",
        )
        val match = RememberedReadingMatcher.findBestMatch(choice, sources, strictLanguage = false)
        assertEquals(RememberedReadingMatcher.MatchResult("addon1:src_a", "ja"), match)
    }

    @Test
    fun `findBestMatch falls back across sources for strict global language`() {
        val choice = RememberedReadingChoice(
            sourceKey = "addon1:src_a",
            providerId = "src_a",
            providerName = "Source A",
            language = "pt-br",
        )
        val match = RememberedReadingMatcher.findBestMatch(choice, sources, strictLanguage = true)
        assertEquals(RememberedReadingMatcher.MatchResult("addon2:src_b", "pt-br"), match)
    }

    @Test
    fun `findBestMatch returns null in strict mode when language unavailable`() {
        val choice = RememberedReadingChoice(
            sourceKey = "addon1:src_a",
            providerId = "src_a",
            providerName = "Source A",
            language = "fr",
        )
        assertNull(RememberedReadingMatcher.findBestMatch(choice, sources, strictLanguage = true))
    }

    @Test
    fun `summaryLabel formats language and source cleanly`() {
        val choice = RememberedReadingChoice(
            sourceKey = "addon1:src_a",
            providerName = "Alpha Source",
            language = "en",
        )
        assertEquals("English · Alpha Source", choice.summaryLabel())
    }
}
