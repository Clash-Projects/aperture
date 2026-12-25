package com.aperture.app.ui.screens.library

import com.aperture.app.data.local.WatchProgressEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class WatchTotalsTest {
    private fun entry(episode: Int, minutes: Long, completed: Boolean) = WatchProgressEntity(
        key = "1:1:$episode",
        subjectId = "1",
        title = "Title",
        posterUrl = "",
        backdropUrl = "",
        categoryValue = 0,
        season = 1,
        episode = episode,
        positionMs = minutes * 60_000,
        durationMs = 24 * 60_000,
        completed = completed,
    )

    @Test
    fun `adds up time and finished items`() {
        assertEquals("0 finished  ·  0m watched", watchTotals(emptyList()))
        assertEquals("2 finished  ·  1h 5m watched", watchTotals(listOf(entry(1, 24, true), entry(2, 24, true), entry(3, 17, false))))
    }
}
