package com.aperture.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ApertureUiStyleTest {

    @Test
    fun userPreferences_defaultsToExpressive() {
        val prefs = UserPreferences()
        assertEquals(ApertureUiStyle.EXPRESSIVE.key, prefs.uiStyle)
        assertEquals(ApertureUiStyle.EXPRESSIVE, ApertureUiStyle.fromKey(prefs.uiStyle))
    }

    @Test
    fun fromKey_fallsBackToExpressiveAndResolvesAllStyles() {
        assertEquals(ApertureUiStyle.EXPRESSIVE, ApertureUiStyle.fromKey(null))
        assertEquals(ApertureUiStyle.EXPRESSIVE, ApertureUiStyle.fromKey(""))
        assertEquals(ApertureUiStyle.EXPRESSIVE, ApertureUiStyle.fromKey("unknown"))
        assertEquals(ApertureUiStyle.EXPRESSIVE, ApertureUiStyle.fromKey("expressive"))
        assertEquals(ApertureUiStyle.GLASS, ApertureUiStyle.fromKey("glass"))
        assertEquals(ApertureUiStyle.CLASSIC, ApertureUiStyle.fromKey("classic"))
    }

    @Test
    fun userPreferences_defaultsToBlackExpressiveColorTheme() {
        val prefs = UserPreferences()
        assertEquals(ExpressiveColorTheme.BLACK.key, prefs.expressiveColorTheme)
        assertEquals(
            ExpressiveColorTheme.BLACK,
            ExpressiveColorTheme.fromKey(prefs.expressiveColorTheme),
        )
    }

    @Test
    fun expressiveColorTheme_fromKeyResolvesBlackGrayAndGoogleDefault() {
        assertEquals(ExpressiveColorTheme.BLACK, ExpressiveColorTheme.fromKey(null))
        assertEquals(ExpressiveColorTheme.BLACK, ExpressiveColorTheme.fromKey(""))
        assertEquals(ExpressiveColorTheme.BLACK, ExpressiveColorTheme.fromKey("unknown"))
        assertEquals(ExpressiveColorTheme.BLACK, ExpressiveColorTheme.fromKey("black"))
        assertEquals(ExpressiveColorTheme.GRAY, ExpressiveColorTheme.fromKey("gray"))
        assertEquals(ExpressiveColorTheme.GOOGLE_DEFAULT, ExpressiveColorTheme.fromKey("google_default"))
        assertEquals(ExpressiveColorTheme.GOOGLE_DEFAULT, ExpressiveColorTheme.fromKey("GOOGLE_DEFAULT"))
    }
}
