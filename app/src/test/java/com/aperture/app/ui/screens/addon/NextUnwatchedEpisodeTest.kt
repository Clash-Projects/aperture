package com.aperture.app.ui.screens.addon

import com.aperture.app.data.local.WatchProgressEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NextUnwatchedEpisodeTest {
    private fun progress(season: Int, episode: Int, completed: Boolean) = WatchProgressEntity(
        key = "1:$season:$episode",
        subjectId = "1",
        title = "Title",
        posterUrl = "",
        backdropUrl = "",
        categoryValue = 0,
        season = season,
        episode = episode,
        positionMs = 0,
        durationMs = 0,
        completed = completed,
    )

    @Test
    fun `follows the last finished episode, skipping gaps`() {
        assertEquals(4, nextUnwatchedEpisode(progress(1, 3, true), 1, listOf(1, 2, 3, 4, 5)))
        assertEquals(7, nextUnwatchedEpisode(progress(1, 3, true), 1, listOf(9, 7, 3)))
    }

    @Test
    fun `is null when unfinished, in another season or at the end`() {
        assertNull(nextUnwatchedEpisode(null, 1, listOf(1, 2)))
        assertNull(nextUnwatchedEpisode(progress(1, 1, false), 1, listOf(1, 2)))
        assertNull(nextUnwatchedEpisode(progress(2, 1, true), 1, listOf(1, 2)))
        assertNull(nextUnwatchedEpisode(progress(1, 2, true), 1, listOf(1, 2)))
    }
}
