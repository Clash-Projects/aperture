package com.aperture.app.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalFoundationApi::class)
class TvBringIntoViewSpecTest {

    @Test
    fun visibleItemAbovePivotLine_doesNotScroll() {
        // Under Compose Foundation's Leanback PivotBringIntoViewSpec (0.3f), an item at
        // offset=48 in a 1080px viewport would return negative scroll (shifting page downward).
        val delta = TvMinimalBringIntoViewSpec.calculateScrollDistance(
            offset = 48f,
            size = 64f,
            containerSize = 1080f,
        )
        assertEquals(0f, delta, 0.001f)
    }

    @Test
    fun visibleItemWithinOnePxTolerance_doesNotScroll() {
        assertEquals(
            0f,
            TvMinimalBringIntoViewSpec.calculateScrollDistance(
                offset = -0.8f,
                size = 200f,
                containerSize = 1000f,
            ),
            0.001f,
        )
        assertEquals(
            0f,
            TvMinimalBringIntoViewSpec.calculateScrollDistance(
                offset = 800.8f,
                size = 200f,
                containerSize = 1000f,
            ),
            0.001f,
        )
    }

    @Test
    fun offScreenTrailingItem_scrollsMinimallyForward() {
        val delta = TvMinimalBringIntoViewSpec.calculateScrollDistance(
            offset = 920f,
            size = 200f,
            containerSize = 1000f,
        )
        assertEquals(120f, delta, 0.001f)
    }

    @Test
    fun offScreenLeadingItem_scrollsMinimallyBackward() {
        val delta = TvMinimalBringIntoViewSpec.calculateScrollDistance(
            offset = -85f,
            size = 200f,
            containerSize = 1000f,
        )
        assertEquals(-85f, delta, 0.001f)
    }

    @Test
    fun oversizedItemCoveringViewport_doesNotScroll() {
        assertEquals(
            0f,
            TvMinimalBringIntoViewSpec.calculateScrollDistance(
                offset = -100f,
                size = 1300f,
                containerSize = 1000f,
            ),
            0.001f,
        )
        assertEquals(
            0f,
            TvMinimalBringIntoViewSpec.calculateScrollDistance(
                offset = 0f,
                size = 1200f,
                containerSize = 1000f,
            ),
            0.001f,
        )
    }

    @Test
    fun oversizedItemShiftedInsideViewport_alignsCloserEdge() {
        assertEquals(
            60f,
            TvMinimalBringIntoViewSpec.calculateScrollDistance(
                offset = 60f,
                size = 1200f,
                containerSize = 1000f,
            ),
            0.001f,
        )
        assertEquals(
            -50f,
            TvMinimalBringIntoViewSpec.calculateScrollDistance(
                offset = -250f,
                size = 1200f,
                containerSize = 1000f,
            ),
            0.001f,
        )
    }

    @Test
    fun nonPositiveSizes_returnZero() {
        assertEquals(0f, TvMinimalBringIntoViewSpec.calculateScrollDistance(50f, 0f, 1000f), 0.001f)
        assertEquals(0f, TvMinimalBringIntoViewSpec.calculateScrollDistance(50f, 100f, 0f), 0.001f)
    }
}
