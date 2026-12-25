package com.aperture.app.ui.screens.player

import org.junit.Assert.assertEquals
import org.junit.Test

class LiveBehindEdgeTest {

    private val timeUnset = Long.MIN_VALUE + 1L

    @Test
    fun returnsZeroWhenNotLive() {
        assertEquals(
            0L,
            computeLiveBehindEdgeMs(
                isLive = false,
                windowDefaultPosMs = 120_000L,
                currentPosMs = 60_000L,
                durationMs = 120_000L,
                currentLiveOffsetMs = 60_000L,
                timeUnsetMs = timeUnset,
            ),
        )
    }

    @Test
    fun prefersWindowDefaultPositionOverLiveOffset() {
        // Simulates a stream with natural broadcast latency where ExoPlayer's live target is at 90s
        assertEquals(
            0L,
            computeLiveBehindEdgeMs(
                isLive = true,
                windowDefaultPosMs = 90_000L,
                currentPosMs = 90_000L,
                durationMs = 120_000L,
                currentLiveOffsetMs = 15_000L,
                timeUnsetMs = timeUnset,
            ),
        )
        assertEquals(
            25_000L,
            computeLiveBehindEdgeMs(
                isLive = true,
                windowDefaultPosMs = 90_000L,
                currentPosMs = 65_000L,
                durationMs = 120_000L,
                currentLiveOffsetMs = 40_000L,
                timeUnsetMs = timeUnset,
            ),
        )
    }

    @Test
    fun fallsBackToDurationThenCurrentLiveOffset() {
        assertEquals(
            30_000L,
            computeLiveBehindEdgeMs(
                isLive = true,
                windowDefaultPosMs = timeUnset,
                currentPosMs = 90_000L,
                durationMs = 120_000L,
                currentLiveOffsetMs = timeUnset,
                timeUnsetMs = timeUnset,
            ),
        )
        assertEquals(
            18_000L,
            computeLiveBehindEdgeMs(
                isLive = true,
                windowDefaultPosMs = timeUnset,
                currentPosMs = 0L,
                durationMs = 0L,
                currentLiveOffsetMs = 18_000L,
                timeUnsetMs = timeUnset,
            ),
        )
    }
}
