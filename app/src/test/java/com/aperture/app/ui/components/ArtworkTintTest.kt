package com.aperture.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkTintTest {

    private fun red(argb: Int) = argb shr 16 and 0xFF
    private fun green(argb: Int) = argb shr 8 and 0xFF
    private fun blue(argb: Int) = argb and 0xFF

    @Test
    fun `vivid color wins over a larger grey area`() {
        val pixels = IntArray(100) { if (it < 80) 0xFF808080.toInt() else 0xFF1040F0.toInt() }
        val tint = ambientColor(pixels)
        assertTrue(blue(tint) > red(tint) * 2)
    }

    @Test
    fun `brightness is fixed so white text stays readable`() {
        val tint = ambientColor(IntArray(10) { 0xFFFFE000.toInt() })
        assertEquals(112, maxOf(red(tint), green(tint), blue(tint)))
    }

    @Test
    fun `black or missing pixels give a neutral dark tint`() {
        assertEquals(0xFF1A1A1E.toInt(), ambientColor(IntArray(4) { 0xFF000000.toInt() }))
        assertEquals(0xFF1A1A1E.toInt(), ambientColor(IntArray(0)))
    }
}
