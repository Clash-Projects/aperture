package com.aperture.app.ui.screens.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelPaginatorTest {

    @Test
    fun `paginate handles empty list cleanly`() {
        val pages = NovelPaginator.paginate(
            blocks = emptyList(),
            pageWidthDp = 400f,
            pageHeightDp = 800f,
            fontSizeSp = 18f,
            lineSpacingMultiplier = 1.65f,
        )
        assertTrue(pages.isEmpty())
    }

    @Test
    fun `paginate splits long paragraphs across pages without losing a single word`() {
        val sentence = "Aperture renders clean book pages smoothly across phones, tablets, and televisions."
        val longParagraph = List(36) { sentence }.joinToString(" ")
        val blocks = listOf(
            NovelBlock.Heading("Chapter One", 1),
            NovelBlock.Paragraph(longParagraph),
            NovelBlock.Divider,
            NovelBlock.Paragraph("The story continues cleanly on the following leaf."),
        )

        val pages = NovelPaginator.paginate(
            blocks = blocks,
            pageWidthDp = 380f,
            pageHeightDp = 700f,
            fontSizeSp = 18f,
            lineSpacingMultiplier = 1.65f,
        )
        assertTrue("Expected multiple pages, got ${pages.size}", pages.size >= 2)

        val reconstructedWords = pages
            .flatMap { it.slices }
            .filter { it.sourceBlockIndex == 1 }
            .mapNotNull { (it.block as? NovelBlock.Paragraph)?.text }
            .joinToString(" ")
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
        val originalWords = longParagraph.split(Regex("\\s+")).filter { it.isNotEmpty() }
        assertEquals(originalWords, reconstructedWords)
    }

    @Test
    fun `spread and block mapping round-trips accurately`() {
        val blocks = List(12) { idx ->
            NovelBlock.Paragraph("Paragraph $idx " + "reading smoothly across pages ".repeat(12))
        }
        val pages = NovelPaginator.paginate(
            blocks = blocks,
            pageWidthDp = 360f,
            pageHeightDp = 640f,
            fontSizeSp = 20f,
            lineSpacingMultiplier = 1.65f,
        )
        assertTrue(pages.size >= 4)

        val twoPageSpreads = NovelPaginator.groupIntoSpreads(pages, twoPageEnabled = true)
        assertEquals((pages.size + 1) / 2, twoPageSpreads.size)
        assertEquals(0, NovelPaginator.spreadIndexForPage(0, twoPageSpreads, twoPageEnabled = true))
        assertEquals(0, NovelPaginator.spreadIndexForPage(1, twoPageSpreads, twoPageEnabled = true))
        assertEquals(1, NovelPaginator.spreadIndexForPage(2, twoPageSpreads, twoPageEnabled = true))
        assertEquals(2, NovelPaginator.firstPageIndexOfSpread(1, twoPageEnabled = true, totalPages = pages.size))

        val lastPageIdx = NovelPaginator.pageIndexForBlockIndex(11, pages)
        assertTrue(lastPageIdx in pages.indices)
    }

    @Test
    fun `line spacing enum falls back safely`() {
        assertEquals(NovelLineSpacing.COMPACT, NovelLineSpacing.fromKey("compact"))
        assertEquals(NovelLineSpacing.SPACIOUS, NovelLineSpacing.fromKey("SPACIOUS"))
        assertEquals(NovelLineSpacing.RELAXED, NovelLineSpacing.fromKey("unknown"))
        assertEquals(NovelLineSpacing.RELAXED, NovelLineSpacing.fromKey(null))
    }
}
