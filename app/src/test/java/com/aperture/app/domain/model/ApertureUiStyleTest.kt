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
}
