package com.aperture.app.ui.components

import com.aperture.app.domain.model.MediaCategory
import com.aperture.app.domain.model.MediaItem
import org.junit.Assert.assertEquals
import org.junit.Test

class ShareTextTest {

    private fun item(path: String, year: String = "", category: MediaCategory = MediaCategory.ANIME) =
        MediaItem(id = "1", title = "Frieren", posterUrl = "", detailPath = path, releaseYear = year, category = category)

    @Test
    fun `links AniList titles to the right section`() {
        assertEquals("Frieren (2023)\nhttps://anilist.co/anime/154587", shareText(item("anilist:154587", "2023")))
        assertEquals("Frieren\nhttps://anilist.co/manga/118586", shareText(item("anilist:118586", category = MediaCategory.MANGA)))
    }

    @Test
    fun `never shares an addon's internal path`() {
        assertEquals("Frieren", shareText(item("js::addon::provider::https://example.com/x")))
        assertEquals("Frieren", shareText(item("anilist:abc")))
    }
}
