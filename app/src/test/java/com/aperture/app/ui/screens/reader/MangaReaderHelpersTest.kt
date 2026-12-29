package com.aperture.app.ui.screens.reader

import com.aperture.app.data.provider.ReadingPage
import com.aperture.app.domain.model.MangaPageAnimation
import com.aperture.app.domain.model.MangaReaderTheme
import com.aperture.app.domain.model.MangaReadingModePref
import com.aperture.app.domain.model.MangaSpreadMode
import org.junit.Assert.assertEquals
import org.junit.Test

class MangaReaderHelpersTest {

    private fun samplePages(count: Int): List<ReadingPage> =
        List(count) { idx -> ReadingPage(url = "https://cdn.example.org/p$idx.webp", index = idx) }

    @Test
    fun `manga reader preference enums fall back safely`() {
        assertEquals(MangaReadingModePref.LTR, MangaReadingModePref.fromKey(null))
        assertEquals(MangaReadingModePref.RTL, MangaReadingModePref.fromKey("rtl"))
        assertEquals(MangaReadingModePref.VERTICAL, MangaReadingModePref.fromKey("VERTICAL"))

        assertEquals(MangaPageAnimation.BOOK_FLIP, MangaPageAnimation.fromKey("unknown"))
        assertEquals(MangaPageAnimation.SLIDE, MangaPageAnimation.fromKey("slide"))
        assertEquals(MangaPageAnimation.NONE, MangaPageAnimation.fromKey("none"))

        assertEquals(MangaSpreadMode.AUTO, MangaSpreadMode.fromKey(""))
        assertEquals(MangaSpreadMode.TWO_PAGE, MangaSpreadMode.fromKey("two_page"))
        assertEquals(MangaSpreadMode.SINGLE, MangaSpreadMode.fromKey("single"))

        assertEquals(MangaReaderTheme.DEFAULT, MangaReaderTheme.fromKey(null))
        assertEquals(MangaReaderTheme.SEPIA, MangaReaderTheme.fromKey("sepia"))
        assertEquals(MangaReaderTheme.DARK, MangaReaderTheme.fromKey("DARK"))
    }

    @Test
    fun `groupPagesIntoSpreads handles empty, single, even, and odd page counts`() {
        assertEquals(emptyList<List<ReadingPage>>(), groupPagesIntoSpreads(emptyList(), twoPageEnabled = true))

        val pages5 = samplePages(5)
        assertEquals(5, groupPagesIntoSpreads(pages5, twoPageEnabled = false).size)

        val spreads5 = groupPagesIntoSpreads(pages5, twoPageEnabled = true)
        assertEquals(3, spreads5.size)
        assertEquals(listOf(0, 1), spreads5[0].map { it.index })
        assertEquals(listOf(2, 3), spreads5[1].map { it.index })
        assertEquals(listOf(4), spreads5[2].map { it.index })
    }

    @Test
    fun `spread and page index mapping round-trips cleanly`() {
        val pages = samplePages(6)
        val spreads = groupPagesIntoSpreads(pages, twoPageEnabled = true)
        assertEquals(0, spreadIndexForPage(0, spreads, true))
        assertEquals(0, spreadIndexForPage(1, spreads, true))
        assertEquals(1, spreadIndexForPage(2, spreads, true))
        assertEquals(2, spreadIndexForPage(5, spreads, true))
        assertEquals(2, spreadIndexForPage(99, spreads, true))

        assertEquals(0, firstPageIndexOfSpread(0, true, 6))
        assertEquals(2, firstPageIndexOfSpread(1, true, 6))
        assertEquals(4, firstPageIndexOfSpread(2, true, 6))
    }

    @Test
    fun `formatPagePositionLabel formats single and two-page labels clearly`() {
        assertEquals("0 / 0", formatPagePositionLabel(0, 0, twoPageEnabled = false))
        assertEquals("3 / 10", formatPagePositionLabel(2, 10, twoPageEnabled = false))
        assertEquals("1–2 / 5", formatPagePositionLabel(0, 5, twoPageEnabled = true))
        assertEquals("3–4 / 5", formatPagePositionLabel(3, 5, twoPageEnabled = true))
        assertEquals("5 / 5", formatPagePositionLabel(4, 5, twoPageEnabled = true))
    }
}
