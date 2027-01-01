package com.aperture.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs

internal val DefaultDockScrollThreshold: Dp = 22.dp

/**
 * Shared scroll-aware visibility controller for the mobile floating navigation dock.
 *
 * Attached to the NavHost content container via [nestedScrollConnection] so vertically
 * scrollable child screens automatically hide the dock when scrolling down and reveal
 * it when scrolling back up, without consuming any scroll events.
 */
@Stable
internal class ScrollAwareDockController(
    private val thresholdPx: Float,
    initialVisible: Boolean = true,
) {
    var isVisible: Boolean by mutableStateOf(initialVisible)
        private set

    private var accumulatedDeltaY: Float = 0f

    init {
        require(thresholdPx > 0f) { "thresholdPx must be positive" }
    }

    /**
     * Observes consumed scroll deltas in Compose coordinates:
     * - Negative [consumedY]: user scrolled down (content moved up) -> hide dock.
     * - Positive [consumedY]: user scrolled up (content moved down) -> show dock.
     */
    fun onScrollDelta(consumedY: Float, consumedX: Float = 0f) {
        if (consumedY == 0f) return
        if (abs(consumedX) > abs(consumedY)) return

        if ((accumulatedDeltaY > 0f && consumedY < 0f) || (accumulatedDeltaY < 0f && consumedY > 0f)) {
            accumulatedDeltaY = 0f
        }

        accumulatedDeltaY += consumedY

        when {
            accumulatedDeltaY <= -thresholdPx -> {
                isVisible = false
                accumulatedDeltaY = 0f
            }
            accumulatedDeltaY >= thresholdPx -> {
                isVisible = true
                accumulatedDeltaY = 0f
            }
        }
    }

    /** Explicitly reveals the dock and clears any pending scroll accumulation. */
    fun show() {
        accumulatedDeltaY = 0f
        isVisible = true
    }

    val nestedScrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset {
            if (consumed.y != 0f) {
                onScrollDelta(consumedY = consumed.y, consumedX = consumed.x)
            } else if (
                source == NestedScrollSource.UserInput &&
                available.y > thresholdPx * 0.5f &&
                abs(available.y) > abs(available.x)
            ) {
                // Pulling down while already at the top edge keeps the dock visible.
                show()
            }
            return Offset.Zero
        }
    }
}

@Composable
internal fun rememberScrollAwareDockController(
    threshold: Dp = DefaultDockScrollThreshold,
): ScrollAwareDockController {
    val thresholdPx = with(LocalDensity.current) { threshold.toPx() }.coerceAtLeast(1f)
    return remember(thresholdPx) { ScrollAwareDockController(thresholdPx = thresholdPx) }
}
