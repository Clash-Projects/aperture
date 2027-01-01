package com.aperture.app.ui.navigation

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrollAwareDockControllerTest {

    @Test
    fun startsVisible() {
        val controller = ScrollAwareDockController(thresholdPx = 44f)
        assertTrue(controller.isVisible)
    }

    @Test
    fun hidesAfterScrollingDownPastThreshold() {
        val controller = ScrollAwareDockController(thresholdPx = 44f)

        controller.onScrollDelta(consumedY = -20f)
        assertTrue(controller.isVisible)

        controller.onScrollDelta(consumedY = -24f)
        assertFalse(controller.isVisible)
    }

    @Test
    fun showsAfterScrollingUpPastThreshold() {
        val controller = ScrollAwareDockController(thresholdPx = 44f, initialVisible = false)

        controller.onScrollDelta(consumedY = 20f)
        assertFalse(controller.isVisible)

        controller.onScrollDelta(consumedY = 24f)
        assertTrue(controller.isVisible)
    }

    @Test
    fun resetsAccumulatedDeltaWhenDirectionReverses() {
        val controller = ScrollAwareDockController(thresholdPx = 44f)

        controller.onScrollDelta(consumedY = -30f)
        assertTrue(controller.isVisible)

        // Small upward reversal resets the downward accumulator instead of accumulating toward hide.
        controller.onScrollDelta(consumedY = 10f)
        assertTrue(controller.isVisible)

        controller.onScrollDelta(consumedY = -30f)
        assertTrue(controller.isVisible)

        controller.onScrollDelta(consumedY = -14f)
        assertFalse(controller.isVisible)
    }

    @Test
    fun ignoresHorizontalScroll() {
        val controller = ScrollAwareDockController(thresholdPx = 44f)

        controller.onScrollDelta(consumedY = -20f, consumedX = 80f)
        controller.onScrollDelta(consumedY = -30f, consumedX = -50f)

        assertTrue(controller.isVisible)
    }

    @Test
    fun showClearsAccumulatorAndRestoresVisibility() {
        val controller = ScrollAwareDockController(thresholdPx = 44f)
        controller.onScrollDelta(consumedY = -60f)
        assertFalse(controller.isVisible)

        controller.show()
        assertTrue(controller.isVisible)

        // Should require a full threshold again after show().
        controller.onScrollDelta(consumedY = -30f)
        assertTrue(controller.isVisible)
    }

    @Test
    fun nestedScrollNeverConsumesEvents() {
        val controller = ScrollAwareDockController(thresholdPx = 44f)

        val consumedDown = controller.nestedScrollConnection.onPostScroll(
            consumed = Offset(0f, -80f),
            available = Offset(0f, 0f),
            source = NestedScrollSource.UserInput,
        )
        assertEquals(Offset.Zero, consumedDown)
        assertFalse(controller.isVisible)

        val consumedUp = controller.nestedScrollConnection.onPostScroll(
            consumed = Offset(0f, 80f),
            available = Offset(0f, 0f),
            source = NestedScrollSource.SideEffect,
        )
        assertEquals(Offset.Zero, consumedUp)
        assertTrue(controller.isVisible)
    }

    @Test
    fun pullDownAtTopEdgeShowsDock() {
        val controller = ScrollAwareDockController(thresholdPx = 44f, initialVisible = false)

        val result = controller.nestedScrollConnection.onPostScroll(
            consumed = Offset.Zero,
            available = Offset(0f, 30f),
            source = NestedScrollSource.UserInput,
        )

        assertEquals(Offset.Zero, result)
        assertTrue(controller.isVisible)
    }

    @Test
    fun flingDownHidesAndFlingUpShows() {
        val controller = ScrollAwareDockController(thresholdPx = 44f)

        controller.onScrollDelta(consumedY = -400f)
        assertFalse(controller.isVisible)

        controller.onScrollDelta(consumedY = 200f)
        assertTrue(controller.isVisible)
    }
}
