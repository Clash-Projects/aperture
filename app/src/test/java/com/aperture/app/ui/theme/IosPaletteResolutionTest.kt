package com.aperture.app.ui.theme

import androidx.compose.ui.graphics.Color
import com.aperture.app.domain.model.ExpressiveColorTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test

class IosPaletteResolutionTest {

    @Test
    fun iosAmoledBlackEnabledUsesTrueBlackDarkPalette() {
        val palette = iosPaletteFor(
            colorTheme = ExpressiveColorTheme.BLACK,
            amoledBlack = true,
            context = null,
        )
        assertFalse(palette.isLight)
        assertEquals(Color(0xFF000000), palette.pureBlack)
        assertEquals(Color(0xFF16161A), palette.charcoal)
        assertEquals(Color(0xFFFFFFFF), palette.textPrimary)
    }

    @Test
    fun iosAmoledBlackDisabledStaysDarkWithCharcoalSurfaces() {
        val palette = iosPaletteFor(
            colorTheme = ExpressiveColorTheme.BLACK,
            amoledBlack = false,
            context = null,
        )
        assertFalse(palette.isLight)
        assertNotEquals(Color(0xFF000000), palette.pureBlack)
        assertEquals(Color(0xFF111216), palette.pureBlack)
        assertEquals(Color(0xFF1C1E25), palette.charcoal)
        assertEquals(Color(0xFFFFFFFF), palette.textPrimary)
    }

    @Test
    fun allColorThemesStayDarkInIosWhenAmoledDisabled() {
        ExpressiveColorTheme.entries.forEach { theme ->
            val palette = iosPaletteFor(
                colorTheme = theme,
                amoledBlack = false,
                context = null,
            )
            assertFalse("Expected dark palette for $theme", palette.isLight)
        }
    }
}
