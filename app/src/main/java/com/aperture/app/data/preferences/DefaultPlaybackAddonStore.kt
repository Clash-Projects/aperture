package com.aperture.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aperture.app.data.addon.InstalledAddon
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.playbackDefaultsStore: DataStore<Preferences> by preferencesDataStore(name = "aperture_playback_defaults")

enum class PlaybackDefaultCategory(val key: String, val label: String) {
    MOVIE("movie", "Movies"),
    SERIES("series", "TV Series"),
    ANIME("anime", "Anime"),
}

/**
 * Persists the user's chosen default playable addon per category (Movies, TV Series, Anime).
 * If the saved default addon is later removed or disabled, [resolveDefault] returns null so
 * the bottom addon picker popup shows all other available playable addons as normal.
 */
@Singleton
class DefaultPlaybackAddonStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private fun keyFor(category: PlaybackDefaultCategory) =
        stringPreferencesKey("default_addon_${category.key}")

    fun observeDefaultAddonId(category: PlaybackDefaultCategory): Flow<String> =
        context.playbackDefaultsStore.data.map { prefs -> prefs[keyFor(category)].orEmpty() }

    suspend fun getDefaultAddonId(category: PlaybackDefaultCategory): String =
        context.playbackDefaultsStore.data.first()[keyFor(category)].orEmpty()

    suspend fun setDefaultAddon(category: PlaybackDefaultCategory, addonId: String) {
        context.playbackDefaultsStore.edit { prefs ->
            if (addonId.isBlank()) {
                prefs.remove(keyFor(category))
            } else {
                prefs[keyFor(category)] = addonId
            }
        }
    }

    suspend fun clearDefault(category: PlaybackDefaultCategory) {
        context.playbackDefaultsStore.edit { prefs ->
            prefs.remove(keyFor(category))
        }
    }

    suspend fun resolveDefault(
        category: PlaybackDefaultCategory,
        availableAddons: List<InstalledAddon>,
    ): InstalledAddon? {
        val savedId = getDefaultAddonId(category)
        if (savedId.isBlank()) return null
        return availableAddons.firstOrNull { it.isEnabled && it.manifest.id == savedId }
    }
}
