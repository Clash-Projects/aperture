package com.aperture.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aperture.app.domain.model.PlaybackPreferenceResolver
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

enum class RememberedStreamScope {
    /** Remember addon, language & quality for this exact movie or series. */
    TITLE,
    /** Remember same language & quality for all series. */
    ALL_SERIES,
    /** Remember same language & quality for all movies. */
    ALL_MOVIES,
    /** Remember same language & quality for all movies and series. */
    ALL_TITLES,
}

@Serializable
data class RememberedStreamChoice(
    val providerId: String,
    val providerName: String,
    val qualityLabel: String = "",
    val format: String = "",
    val language: String = "",
    val audioLabel: String = "",
    val resolution: Int = 0,
    val scope: String = RememberedStreamScope.TITLE.name,
) {
    val parsedScope: RememberedStreamScope
        get() = RememberedStreamScope.entries.firstOrNull { it.name == scope }
            ?: RememberedStreamScope.TITLE

    /** Compact display summary such as "1080p · Hindi" or "4K · English". */
    fun summaryLabel(): String = buildList {
        if (resolution > 0) {
            add(if (resolution >= 2160) "4K" else "${resolution}p")
        } else if (qualityLabel.isNotBlank()) {
            add(qualityLabel.take(18))
        }
        if (language.isNotBlank()) {
            val langName = RememberedStreamMatcher.displayLanguage(language)
            if (langName.isNotBlank()) add(langName)
        }
    }.joinToString(" · ")
}

data class ResolvedRememberedStream(
    val choice: RememberedStreamChoice,
    val scope: RememberedStreamScope,
)

/**
 * Pure Kotlin matching & metadata extraction helpers for [RememberedStreamChoice].
 */
object RememberedStreamMatcher {

    private val RESOLUTION_REGEX = Regex("""\b(2160|1440|1080|720|540|480|360)p?\b""", RegexOption.IGNORE_CASE)
    private val FOUR_K_REGEX = Regex("""\b(4k|uhd)\b""", RegexOption.IGNORE_CASE)

    private val LANGUAGE_PATTERNS: List<Pair<String, Regex>> = listOf(
        "dual" to Regex("""\b(dual[\s_-]*audio|multi[\s_-]*audio|multi)\b""", RegexOption.IGNORE_CASE),
        "hi" to Regex("""\b(hindi|hin)\b""", RegexOption.IGNORE_CASE),
        "en" to Regex("""\b(english|eng)\b""", RegexOption.IGNORE_CASE),
        "ja" to Regex("""\b(japanese|jpn)\b""", RegexOption.IGNORE_CASE),
        "ko" to Regex("""\b(korean|kor)\b""", RegexOption.IGNORE_CASE),
        "ta" to Regex("""\b(tamil|tam)\b""", RegexOption.IGNORE_CASE),
        "te" to Regex("""\b(telugu|tel)\b""", RegexOption.IGNORE_CASE),
        "bn" to Regex("""\b(bengali|bangla|ben)\b""", RegexOption.IGNORE_CASE),
        "es" to Regex("""\b(spanish|espanol|latino|castellano|spa)\b""", RegexOption.IGNORE_CASE),
        "fr" to Regex("""\b(french|fra|fre|vf|vostfr)\b""", RegexOption.IGNORE_CASE),
        "de" to Regex("""\b(german|deutsch|deu|ger)\b""", RegexOption.IGNORE_CASE),
        "it" to Regex("""\b(italian|italiano|ita)\b""", RegexOption.IGNORE_CASE),
        "pt" to Regex("""\b(portuguese|pt-br|dublado|por)\b""", RegexOption.IGNORE_CASE),
        "ru" to Regex("""\b(russian|rus)\b""", RegexOption.IGNORE_CASE),
        "ar" to Regex("""\b(arabic|ara)\b""", RegexOption.IGNORE_CASE),
        "zh" to Regex("""\b(chinese|mandarin|cantonese|zho|chi)\b""", RegexOption.IGNORE_CASE),
        "id" to Regex("""\b(indonesian|indo|ind)\b""", RegexOption.IGNORE_CASE),
        "dub" to Regex("""\b(dub|dubbed)\b""", RegexOption.IGNORE_CASE),
        "sub" to Regex("""\b(sub|subbed|subtitled)\b""", RegexOption.IGNORE_CASE),
    )

    fun extractResolution(stream: StreamSource): Int {
        if (stream.resolution > 0) return stream.resolution
        val text = "${stream.qualityLabel} ${stream.label}"
        if (FOUR_K_REGEX.containsMatchIn(text)) return 2160
        return RESOLUTION_REGEX.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
    }

    fun extractLanguage(stream: StreamSource): String {
        val raw = stream.audioLang.trim().lowercase()
        if (raw.isNotEmpty() && raw != "auto" && raw != "und" && raw != "unknown") {
            return raw.substringBefore('-').substringBefore('_')
        }
        val text = "${stream.label} ${stream.qualityLabel}"
        for ((code, regex) in LANGUAGE_PATTERNS) {
            if (regex.containsMatchIn(text)) return code
        }
        return ""
    }

    fun displayLanguage(code: String): String {
        val clean = code.trim().lowercase()
        return when (clean) {
            "" -> ""
            "dual" -> "Dual Audio"
            "dub" -> "Dub"
            "sub" -> "Sub"
            "it" -> "Italian"
            "pt" -> "Portuguese"
            "ru" -> "Russian"
            "ar" -> "Arabic"
            "de" -> "German"
            "id" -> "Indonesian"
            else -> PlaybackPreferenceResolver.displayNameForAudio(clean)
        }
    }

    fun toChoice(
        providerId: String,
        providerName: String,
        stream: StreamSource,
        scope: RememberedStreamScope,
    ): RememberedStreamChoice = RememberedStreamChoice(
        providerId = providerId,
        providerName = providerName,
        qualityLabel = stream.qualityLabel,
        format = stream.format,
        language = extractLanguage(stream),
        audioLabel = stream.label,
        resolution = extractResolution(stream),
        scope = scope.name,
    )

    /**
     * Finds the best matching stream inside [results] for a saved [RememberedStreamChoice].
     *
     * - Prefers the saved provider pool first.
     * - When [strictLanguageAndQuality] is `false` (title-specific save), also matches by
     *   same language & quality across other providers if the saved provider is missing,
     *   and falls back inside the saved provider pool if needed.
     * - When [strictLanguageAndQuality] is `true` (global movie/series default), requires
     *   matching the saved language and/or quality (preferring the saved provider on ties)
     *   and returns `null` when no stream matches so the picker opens instead of silently
     *   playing an unintended language or quality.
     */
    fun findMatchingStream(
        choice: RememberedStreamChoice,
        results: List<ProviderResolutionResult>,
        strictLanguageAndQuality: Boolean = false,
    ): StreamSource? {
        val allStreams = results.flatMap { it.streams }
        if (allStreams.isEmpty()) return null

        val providerPool = results.filter { res ->
            (choice.providerId.isNotBlank() && res.providerId == choice.providerId) ||
                (choice.providerName.isNotBlank() && res.providerName.equals(choice.providerName, ignoreCase = true))
        }.flatMap { it.streams }

        val targetLang = choice.language.trim().lowercase()
        val targetRes = choice.resolution

        fun matchesLanguage(st: StreamSource): Boolean {
            if (targetLang.isBlank()) return false
            val stLang = extractLanguage(st)
            if (stLang.isBlank()) return false
            return stLang == targetLang ||
                PlaybackPreferenceResolver.matchesLanguageLabel(stLang, targetLang, isAudio = true)
        }

        fun matchesResolution(st: StreamSource): Boolean {
            if (targetRes <= 0) return false
            return extractResolution(st) == targetRes
        }

        fun matchesQualityLabel(st: StreamSource): Boolean {
            if (choice.qualityLabel.isBlank()) return false
            return st.qualityLabel.equals(choice.qualityLabel, ignoreCase = true) &&
                (choice.format.isBlank() || st.format.equals(choice.format, ignoreCase = true))
        }

        fun bestInPool(pool: List<StreamSource>, allowLooseFallback: Boolean): StreamSource? {
            if (pool.isEmpty()) return null
            if (targetLang.isNotBlank()) {
                pool.firstOrNull { matchesQualityLabel(it) && matchesLanguage(it) }?.let { return it }
                pool.firstOrNull { matchesResolution(it) && matchesLanguage(it) }?.let { return it }
                if (strictLanguageAndQuality) {
                    // For global defaults with a saved language, keep the same language at another
                    // available resolution instead of silently switching languages.
                    return pool.firstOrNull { matchesLanguage(it) }
                }
            }
            if (targetRes > 0 || choice.qualityLabel.isNotBlank()) {
                pool.firstOrNull { matchesQualityLabel(it) }?.let { return it }
                pool.firstOrNull { matchesResolution(it) }?.let { return it }
            }
            if (targetLang.isNotBlank()) {
                pool.firstOrNull { matchesLanguage(it) }?.let { return it }
            }
            if (!allowLooseFallback) return null
            return pool.firstOrNull { st ->
                choice.audioLabel.isNotBlank() && st.label.equals(choice.audioLabel, ignoreCase = true)
            } ?: pool.firstOrNull { st ->
                choice.format.isNotBlank() && st.format.equals(choice.format, ignoreCase = true)
            } ?: pool.firstOrNull()
        }

        // 1. Always try exact/best match inside the saved provider first.
        bestInPool(providerPool, allowLooseFallback = false)?.let { return it }

        // 2. Try same language & quality across all available providers.
        bestInPool(allStreams, allowLooseFallback = false)?.let { return it }

        // 3. For title-specific saves, fall back to audio label / format / first stream in saved provider.
        if (!strictLanguageAndQuality && providerPool.isNotEmpty()) {
            return providerPool.firstOrNull { st ->
                choice.audioLabel.isNotBlank() && st.label.equals(choice.audioLabel, ignoreCase = true)
            } ?: providerPool.firstOrNull { st ->
                choice.format.isNotBlank() && st.format.equals(choice.format, ignoreCase = true)
            } ?: providerPool.firstOrNull()
        }
        return null
    }
}

/**
 * Remembers the user's chosen stream preference for a specific movie/series title,
 * or as a global language & quality default for all movies and/or all series.
 * Next time the user taps Play, Aperture automatically selects the matching stream
 * (while still allowing any other stream to be chosen from Sources).
 */
@Singleton
class RememberedStreamStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val json = Json { ignoreUnknownKeys = true }

    private fun keyFor(mediaId: String) =
        stringPreferencesKey("stream_${mediaId.trim().lowercase().replace(Regex("[^a-z0-9._:-]"), "_")}")

    private val globalMovieKey = stringPreferencesKey("stream_global_default_movie")
    private val globalSeriesKey = stringPreferencesKey("stream_global_default_series")

    suspend fun get(mediaId: String): RememberedStreamChoice? {
        if (mediaId.isBlank()) return null
        val raw = context.rememberedStreamsStore.data.first()[keyFor(mediaId)] ?: return null
        return runCatching { json.decodeFromString<RememberedStreamChoice>(raw) }.getOrNull()
    }

    suspend fun getGlobal(isSeries: Boolean): RememberedStreamChoice? {
        val key = if (isSeries) globalSeriesKey else globalMovieKey
        val raw = context.rememberedStreamsStore.data.first()[key] ?: return null
        return runCatching { json.decodeFromString<RememberedStreamChoice>(raw) }.getOrNull()
    }

    /**
     * Resolves the highest-priority saved stream choice for a title:
     * exact title save first, then global series/movie default.
     */
    suspend fun getEffective(mediaId: String, isSeries: Boolean): ResolvedRememberedStream? {
        get(mediaId)?.let {
            return ResolvedRememberedStream(choice = it, scope = RememberedStreamScope.TITLE)
        }
        getGlobal(isSeries)?.let {
            val scope = if (isSeries) RememberedStreamScope.ALL_SERIES else RememberedStreamScope.ALL_MOVIES
            return ResolvedRememberedStream(choice = it, scope = scope)
        }
        return null
    }

    suspend fun save(
        mediaId: String,
        providerId: String,
        providerName: String,
        stream: StreamSource,
        scope: RememberedStreamScope = RememberedStreamScope.TITLE,
    ) {
        val choice = RememberedStreamMatcher.toChoice(
            providerId = providerId,
            providerName = providerName,
            stream = stream,
            scope = scope,
        )
        val encoded = json.encodeToString(choice)
        context.rememberedStreamsStore.edit { prefs ->
            when (scope) {
                RememberedStreamScope.TITLE -> {
                    if (mediaId.isNotBlank()) prefs[keyFor(mediaId)] = encoded
                }
                RememberedStreamScope.ALL_SERIES -> {
                    prefs[globalSeriesKey] = encoded
                }
                RememberedStreamScope.ALL_MOVIES -> {
                    prefs[globalMovieKey] = encoded
                }
                RememberedStreamScope.ALL_TITLES -> {
                    prefs[globalSeriesKey] = encoded
                    prefs[globalMovieKey] = encoded
                }
            }
        }
    }

    suspend fun clear(mediaId: String) {
        if (mediaId.isBlank()) return
        context.rememberedStreamsStore.edit { prefs ->
            prefs.remove(keyFor(mediaId))
        }
    }

    suspend fun clearEffective(mediaId: String, isSeries: Boolean) {
        context.rememberedStreamsStore.edit { prefs ->
            val titleKey = if (mediaId.isNotBlank()) keyFor(mediaId) else null
            if (titleKey != null && prefs.contains(titleKey)) {
                prefs.remove(titleKey)
            } else {
                prefs.remove(if (isSeries) globalSeriesKey else globalMovieKey)
            }
        }
    }

    /**
     * Finds the best matching stream inside [results] for a saved [RememberedStreamChoice].
     */
    fun findMatchingStream(
        choice: RememberedStreamChoice,
        results: List<ProviderResolutionResult>,
        strictLanguageAndQuality: Boolean = false,
    ): StreamSource? = RememberedStreamMatcher.findMatchingStream(
        choice = choice,
        results = results,
        strictLanguageAndQuality = strictLanguageAndQuality,
    )
}
