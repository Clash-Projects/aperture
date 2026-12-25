package com.aperture.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class TimeLeftLabelTest {
    @Test
    fun `rounds up so an unfinished title never shows zero minutes`() {
        assertEquals("1m left", timeLeftLabel(positionMs = 59_000, durationMs = 60_000))
        assertEquals("1h 30m left", timeLeftLabel(positionMs = 0, durationMs = 5_400_000))
        assertEquals("0m left", timeLeftLabel(positionMs = 70_000, durationMs = 60_000))
        assertEquals("", timeLeftLabel(positionMs = 1_000, durationMs = 0))
    }
}
