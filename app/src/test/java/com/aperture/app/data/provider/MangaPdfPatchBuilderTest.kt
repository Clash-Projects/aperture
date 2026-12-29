package com.aperture.app.data.provider

import com.aperture.app.domain.model.MangaReadingModePref
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaPdfPatchBuilderTest {

    @Test
    fun `MangaReadingModePref supports PDF mode`() {
        assertEquals(MangaReadingModePref.PDF, MangaReadingModePref.fromKey("pdf"))
        assertEquals(MangaReadingModePref.PDF, MangaReadingModePref.fromKey("PDF"))
        assertEquals("PDF", MangaReadingModePref.PDF.shortLabel)
    }

    @Test
    fun `partitionIntoPatches splits pages into balanced fast patches`() {
        val pages = (1..10).toList()
        val patches = MangaPdfPatchBuilder.partitionIntoPatches(pages, patchSize = 4)
        assertEquals(3, patches.size)
        assertEquals(listOf(1, 2, 3, 4), patches[0])
        assertEquals(listOf(5, 6, 7, 8), patches[1])
        assertEquals(listOf(9, 10), patches[2])
        assertTrue(MangaPdfPatchBuilder.partitionIntoPatches(emptyList<Int>()).isEmpty())
    }

    @Test
    fun `computeScaledDimensions caps oversized images without upscaling`() {
        assertEquals(800 to 1200, MangaPdfPatchBuilder.computeScaledDimensions(800, 1200, maxWidth = 1440))
        assertEquals(1440 to 2160, MangaPdfPatchBuilder.computeScaledDimensions(2880, 4320, maxWidth = 1440))
    }

    @Test
    fun `sanitizePdfFileName strips invalid filename characters and appends pdf`() {
        val name = MangaPdfPatchBuilder.sanitizePdfFileName("Title: A/B*C", "Ch. 12 ? \"Special\"")
        assertTrue(name.endsWith(".pdf"))
        assertTrue(!name.contains('/'))
        assertTrue(!name.contains(':'))
        assertTrue(!name.contains('*'))
        assertTrue(!name.contains('?'))
        assertTrue(!name.contains('"'))
    }
}
