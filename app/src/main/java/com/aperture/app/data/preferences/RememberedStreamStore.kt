package com.aperture.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aperture.app.domain.model.ProviderResolutionResult
import com.aperture.app.domain.model.StreamSource
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.rememberedStreamsStore: DataStore<Preferences> by preferencesDataStore(name = "aperture_remembered_streams")

@Serializable
data class RememberedStreamChoice(
    val providerId: String,
    val providerName: String,
    val qualityLabel: String = "",
    val format: String = "",
    val language: String = "",
    val audioLabel: String = "",
)

/**
 * Remembers the user's chosen stream preference for a specific movie, series, or anime.
 * Next time the user taps Play on that exact title, Aperture automatically selects the
 * matching stream (while still allowing any other stream to be chosen from Sources).
 */
@Singleton
class RememberedStreamStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val json = Json { ignoreUnknownKeys = true }

    private fun keyFor(mediaId: String) =
        stringPreferencesKey("stream_${mediaId.trim().lowercase().replace(Regex("[^a-z0-9._:-]"), "_")}")

    suspend fun get(mediaId: String): RememberedStreamChoice? {
        if (mediaId.isBlank()) return null
        val raw = context.rememberedStreamsStore.data.first()[keyFor(mediaId)] ?: return null
        return runCatching { json.decodeFromString<RememberedStreamChoice>(raw) }.getOrNull()
    }

    suspend fun save(
        mediaId: String,
        providerId: String,
        providerName: String,
        stream: StreamSource,
    ) {
        if (mediaId.isBlank()) return
        val choice = RememberedStreamChoice(
            providerId = providerId,
            providerName = providerName,
            qualityLabel = stream.qualityLabel,
            format = stream.format,
            language = stream.audioLang,
            audioLabel = stream.label,
        )
        context.rememberedStreamsStore.edit { prefs ->
            prefs[keyFor(mediaId)] = json.encodeToString(choice)
        }
    }

    suspend fun clear(mediaId: String) {
        if (mediaId.isBlank()) return
        context.rememberedStreamsStore.edit { prefs ->
            prefs.remove(keyFor(mediaId))
        }
    }

    /**
     * Finds the best matching stream inside [results] for a saved [RememberedStreamChoice].
     * Matches provider first, then quality/format/language/audio hints.
     */
    fun findMatchingStream(
        choice: RememberedStreamChoice,
        results: List<ProviderResolutionResult>,
    ): StreamSource? {
        val providerMatches = results.filter { res ->
            res.providerId == choice.providerId ||
                (choice.providerName.isNotBlank() && res.providerName.equals(choice.providerName, ignoreCase = true))
        }
        val pool = providerMatches.ifEmpty { return null }.flatMap { it.streams }
        if (pool.isEmpty()) return null
        return pool.firstOrNull { st ->
            choice.qualityLabel.isNotBlank() && st.qualityLabel.equals(choice.qualityLabel, ignoreCase = true) &&
                (choice.format.isBlank() || st.format.equals(choice.format, ignoreCase = true))
        } ?: pool.firstOrNull { st ->
            choice.audioLabel.isNotBlank() && st.label.equals(choice.audioLabel, ignoreCase = true)
        } ?: pool.firstOrNull { st ->
            choice.language.isNotBlank() && st.audioLang.equals(choice.language, ignoreCase = true)
        } ?: pool.firstOrNull { st ->
            choice.format.isNotBlank() && st.format.equals(choice.format, ignoreCase = true)
        } ?: pool.firstOrNull()
    }
}
