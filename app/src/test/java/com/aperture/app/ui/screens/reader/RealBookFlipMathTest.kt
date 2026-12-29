package com.aperture.app.ui.screens.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RealBookFlipMathTest {

    @Test
    fun `shadow and highlight peak mid-turn and vanish at rest`() {
        assertEquals(0f, RealBookFlipMath.computeLeafShadowAlpha(0f), 0.001f)
        assertEquals(0f, RealBookFlipMath.computeLeafShadowAlpha(1f), 0.001f)
        assertTrue(RealBookFlipMath.computeLeafShadowAlpha(0.5f) > 0.35f)

        assertEquals(0f, RealBookFlipMath.computePaperHighlightAlpha(0f), 0.001f)
        assertEquals(0f, RealBookFlipMath.computePaperHighlightAlpha(1f), 0.001f)
        assertTrue(RealBookFlipMath.computePaperHighlightAlpha(0.5f) > 0.10f)
    }

    @Test
    fun `front and back leaf rotations meet seamlessly at 90 degrees`() {
        assertEquals(0f, RealBookFlipMath.computeFrontHalfRotationY(0f, flippingLeftward = true), 0.01f)
        assertEquals(-90f, RealBookFlipMath.computeFrontHalfRotationY(0.5f, flippingLeftward = true), 0.01f)
        assertEquals(90f, RealBookFlipMath.computeBackHalfRotationY(0.5f, flippingLeftward = true), 0.01f)
        assertEquals(0f, RealBookFlipMath.computeBackHalfRotationY(1f, flippingLeftward = true), 0.01f)

        assertEquals(0f, RealBookFlipMath.computeFrontHalfRotationY(0f, flippingLeftward = false), 0.01f)
        assertEquals(90f, RealBookFlipMath.computeFrontHalfRotationY(0.5f, flippingLeftward = false), 0.01f)
        assertEquals(-90f, RealBookFlipMath.computeBackHalfRotationY(0.5f, flippingLeftward = false), 0.01f)
        assertEquals(0f, RealBookFlipMath.computeBackHalfRotationY(1f, flippingLeftward = false), 0.01f)
    }

    @Test
    fun `computeFlipDecision honors drag threshold and fling velocity`() {
        assertTrue(RealBookFlipMath.computeFlipDecision(0.5f, 0f, 1000f, isForwardGesture = true))
        assertFalse(RealBookFlipMath.computeFlipDecision(0.2f, 0f, 1000f, isForwardGesture = true))
        // Fast leftward fling commits even before halfway
        assertTrue(RealBookFlipMath.computeFlipDecision(0.15f, -900f, 1000f, isForwardGesture = true))
        // Fast rightward fling cancels even past halfway
        assertFalse(RealBookFlipMath.computeFlipDecision(0.6f, 900f, 1000f, isForwardGesture = true))
    }
}
