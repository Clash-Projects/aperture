package com.aperture.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class TopDestinationOrderTest {

    @Test
    fun topDestinationOrderMatchesVisibleDockOrder() {
        assertEquals(
            listOf(
                TopDestination.HOME,
                TopDestination.LIBRARY,
                TopDestination.SETTINGS,
                TopDestination.SEARCH,
            ),
            TopDestination.entries,
        )
    }

    @Test
    fun dockFractionGlidesLinearlyAcrossDockTabsAndClampsAtSearch() {
        val maxDockIndex = 2f

        // HOME -> LIBRARY
        assertEquals(0f, pagerPositionToDockFraction(0, 0f, maxDockIndex), 0.001f)
        assertEquals(0.5f, pagerPositionToDockFraction(0, 0.5f, maxDockIndex), 0.001f)
        assertEquals(1f, pagerPositionToDockFraction(1, 0f, maxDockIndex), 0.001f)

        // LIBRARY -> SETTINGS
        assertEquals(1.5f, pagerPositionToDockFraction(1, 0.5f, maxDockIndex), 0.001f)
        assertEquals(2f, pagerPositionToDockFraction(2, 0f, maxDockIndex), 0.001f)

        // SETTINGS -> SEARCH (detached pill stays clamped on Settings slot)
        assertEquals(2f, pagerPositionToDockFraction(2, 0.5f, maxDockIndex), 0.001f)
        assertEquals(2f, pagerPositionToDockFraction(3, 0f, maxDockIndex), 0.001f)
    }
}
