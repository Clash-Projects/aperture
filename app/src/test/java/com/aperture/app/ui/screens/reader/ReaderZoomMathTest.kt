package com.aperture.app.ui.screens.reader

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderZoomMathTest {

    @Test
    fun `clampScale bounds zoom cleanly between 1x and 4x`() {
        assertEquals(1f, ReaderZoomMath.clampScale(0.2f), 0.001f)
        assertEquals(1f, ReaderZoomMath.clampScale(1f), 0.001f)
        assertEquals(2.5f, ReaderZoomMath.clampScale(2.5f), 0.001f)
        assertEquals(4f, ReaderZoomMath.clampScale(9f), 0.001f)
    }

    @Test
    fun `isZoomed and double-tap toggle work cleanly`() {
        assertFalse(ReaderZoomMath.isZoomed(1f))
        assertFalse(ReaderZoomMath.isZoomed(1.01f))
        assertTrue(ReaderZoomMath.isZoomed(1.05f))

        assertEquals(ReaderZoomMath.DOUBLE_TAP_SCALE, ReaderZoomMath.computeNextDoubleTapScale(1f), 0.001f)
        assertEquals(1f, ReaderZoomMath.computeNextDoubleTapScale(2.25f), 0.001f)
    }

    @Test
    fun `stepZoom increments and clamps cleanly`() {
        assertEquals(1.25f, ReaderZoomMath.stepZoom(1f, ReaderZoomMath.BUTTON_STEP), 0.001f)
        assertEquals(1f, ReaderZoomMath.stepZoom(1f, -ReaderZoomMath.BUTTON_STEP), 0.001f)
        assertEquals(4f, ReaderZoomMath.stepZoom(3.9f, ReaderZoomMath.BUTTON_STEP), 0.001f)
        assertEquals("225%", ReaderZoomMath.formatZoomPercent(2.25f))
    }

    @Test
    fun `clampPanOffset resets to zero at 1x and clamps accurately when zoomed`() {
        assertEquals(Offset.Zero, ReaderZoomMath.clampPanOffset(Offset(100f, -80f), 1000f, 1600f, 1f))
        assertEquals(Offset.Zero, ReaderZoomMath.clampPanOffset(Offset(100f, -80f), 0f, 0f, 2f))

        // At 2x zoom on 1000x1600, maxX = 500, maxY = 800
        val clamped = ReaderZoomMath.clampPanOffset(Offset(900f, -1200f), 1000f, 1600f, 2f)
        assertEquals(500f, clamped.x, 0.01f)
        assertEquals(-800f, clamped.y, 0.01f)

        val inside = ReaderZoomMath.clampPanOffset(Offset(120f, -240f), 1000f, 1600f, 2f)
        assertEquals(120f, inside.x, 0.01f)
        assertEquals(-240f, inside.y, 0.01f)
    }
}
