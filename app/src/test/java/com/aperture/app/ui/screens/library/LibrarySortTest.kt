package com.aperture.app.ui.screens.library

import com.aperture.app.domain.model.MediaItem
import org.junit.Assert.assertEquals
import org.junit.Test

class LibrarySortTest {
    private fun item(title: String, rating: String = "", year: String = "") =
        MediaItem(id = title, title = title, posterUrl = "", rating = rating, releaseYear = year)

    private val items = listOf(
        item("Monster", rating = "8.9", year = "2004"),
        item("akira", rating = "", year = "1988-07"),
        item("Zom 100", rating = "10", year = ""),
    )

    private fun titles(sort: LibrarySort, filter: String = "") = filterAndSort(items, sort, filter).map { it.title }

    @Test
    fun `sorts ratings as numbers and puts unrated last`() {
        assertEquals(listOf("Zom 100", "Monster", "akira"), titles(LibrarySort.RATING))
    }

    @Test
    fun `sorts titles without regard to case and years with missing last`() {
        assertEquals(listOf("akira", "Monster", "Zom 100"), titles(LibrarySort.TITLE))
        assertEquals(listOf("Monster", "akira", "Zom 100"), titles(LibrarySort.YEAR))
    }

    @Test
    fun `filter ignores case and outer spaces and keeps saved order`() {
        assertEquals(listOf("Monster", "Zom 100"), titles(LibrarySort.RECENT, " O"))
        assertEquals(listOf("Monster", "akira", "Zom 100"), titles(LibrarySort.RECENT, "  "))
    }
}
