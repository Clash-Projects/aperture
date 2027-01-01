package com.aperture.app.ui.components

import com.aperture.app.ui.screens.addon.AddonBrowserUiState
import com.aperture.app.ui.screens.home.HomeUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RefreshMessagePickerTest {

    @Test
    fun hasVariedUniqueNonBlankMessages() {
        assertTrue(HomeRefreshMessages.size in 5..6)
        assertTrue(HomeRefreshMessages.all { it.title.isNotBlank() && it.subtitle.isNotBlank() })
        assertEquals(HomeRefreshMessages.size, HomeRefreshMessages.map { it.title }.toSet().size)
    }

    @Test
    fun neverRepeatsSameMessageConsecutively() {
        // Force RNG to always return index 2.
        val picker = RefreshMessagePicker(
            messages = HomeRefreshMessages,
            nextIndex = { 2 },
        )

        val first = picker.next()
        val second = picker.next()
        val third = picker.next()

        assertNotEquals(first.title, second.title)
        assertNotEquals(second.title, third.title)
    }

    @Test
    fun keepsSelectedMessageStableUntilNextCall() {
        var calls = 0
        val picker = RefreshMessagePicker(
            messages = HomeRefreshMessages,
            nextIndex = { calls++.rem(HomeRefreshMessages.size) },
        )

        val picked = picker.next()
        assertEquals(picked, picker.current)
        assertEquals(picked, picker.current)
        assertEquals(1, calls)
    }

    @Test
    fun homeUiStateDefaultsManualRefreshToFalse() {
        val state = HomeUiState()
        assertTrue(state.isLoading)
        assertFalse(state.isRefreshing)
        assertFalse(state.isManualRefreshing)
    }

    @Test
    fun addonBrowserUiStateSeparatesManualRefreshFromLoading() {
        val defaultState = AddonBrowserUiState()
        assertFalse(defaultState.isLoadingFeed)
        assertFalse(defaultState.isRefreshing)
        assertFalse(defaultState.isManualRefreshing)

        val genericLoadingState = defaultState.copy(isLoadingFeed = true, isRefreshing = true)
        assertFalse(genericLoadingState.isManualRefreshing)
    }
}
