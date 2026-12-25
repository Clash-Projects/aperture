package com.aperture.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class NextEpisodeLabelTest {
    private val now = 1_000_000L

    @Test
    fun `shows the two largest units`() {
        assertEquals("Episode 9 in 3d 4h", nextEpisodeLabel(9, now + 3 * 86_400 + 4 * 3_600 + 59, now))
        assertEquals("Episode 9 in 2h 5m", nextEpisodeLabel(9, now + 2 * 3_600 + 5 * 60, now))
        assertEquals("Episode 9 in 7m", nextEpisodeLabel(9, now + 7 * 60, now))
    }

    @Test
    fun `is blank when aired or unknown`() {
        assertEquals("", nextEpisodeLabel(9, now - 1, now))
        assertEquals("", nextEpisodeLabel(null, now + 600, now))
        assertEquals("", nextEpisodeLabel(9, null, now))
    }
}
