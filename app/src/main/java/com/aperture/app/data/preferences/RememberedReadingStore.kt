package com.aperture.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.rememberedReadingStore: DataStore<Preferences> by preferencesDataStore(
    name = "aperture_remembered_reading",
)

enum class RememberedReadingScope {
    /** Remember addon source & language for this whole manga or novel. */
    TITLE,
    /** Remember default addon/language for all manga. */
    ALL_MANGA,
    /** Remember default addon/language for all novels. */
    ALL_NOVELS,
    /** Remember default addon/language for all manga and novels. */
    ALL_READING,
}

@Serializable
data class RememberedReadingChoice(
    val sourceKey: String = "",
    val addonId: String = "",
    val addonName: String = "",
    val providerId: String = "",
    val providerName: String = "",
    val language: String = "all",
    val titleLabel: String = "",
    val isNovel: Boolean = false,
    val scope: String = RememberedReadingScope.TITLE.name,
) {
    val parsedScope: RememberedReadingScope
        get() = RememberedReadingScope.entries.firstOrNull { it.name == scope }
            ?: RememberedReadingScope.TITLE

    /** Compact summary such as "English · SourceName" or "All Languages · SourceName". */
    fun summaryLabel(): String = buildList {
        val langLabel = RememberedReadingMatcher.displayLanguage(language)
        if (langLabel.isNotBlank()) add(langLabel)
        val src = providerName.ifBlank { addonName }
        if (src.isNotBlank()) add(src)
    }.joinToString(" · ")
}

data class ResolvedRememberedReading(
    val choice: RememberedReadingChoice,
    val scope: RememberedReadingScope,
)

/**
 * Pure Kotlin helpers for reading source & language matching and display labels.
 */
object RememberedReadingMatcher {

    private val LANGUAGE_DISPLAY_NAMES = mapOf(
        "all" to "All Languages",
        "en" to "English",
        "eng" to "English",
        "ja" to "Japanese",
        "jp" to "Japanese",
        "jpn" to "Japanese",
        "es" to "Spanish",
        "es-la" to "Spanish (LA)",
        "es-419" to "Spanish (LA)",
        "fr" to "French",
        "pt" to "Portuguese",
        "pt-br" to "Portuguese (BR)",
        "ko" to "Korean",
        "kr" to "Korean",
        "zh" to "Chinese",
        "zh-hk" to "Chinese (HK)",
        "zh-cn" to "Chinese (CN)",
        "zh-tw" to "Chinese (TW)",
        "ru" to "Russian",
        "id" to "Indonesian",
        "de" to "German",
        "it" to "Italian",
        "hi" to "Hindi",
        "ar" to "Arabic",
        "th" to "Thai",
        "vi" to "Vietnamese",
        "tr" to "Turkish",
        "pl" to "Polish",
        "nl" to "Dutch",
        "uk" to "Ukrainian",
        "ms" to "Malay",
        "fil" to "Filipino",
        "tl" to "Tagalog",
        "fa" to "Persian",
        "bn" to "Bengali",
        "ta" to "Tamil",
        "te" to "Telugu",
    )

    fun normalizeLanguage(code: String?): String =
        code?.trim()?.lowercase()?.replace('_', '-').orEmpty().ifBlank { "all" }

    fun displayLanguage(code: String?): String {
        val clean = normalizeLanguage(code)
        LANGUAGE_DISPLAY_NAMES[clean]?.let { return it }
        val base = clean.substringBefore('-')
        LANGUAGE_DISPLAY_NAMES[base]?.let { return "$it (${clean.uppercase()})" }
        return clean.uppercase()
    }

    /** Lightweight candidate used by pure JVM matching & unit tests. */
    data class SourceCandidate(
        val key: String,
        val providerId: String,
        val providerName: String,
        val availableLanguages: List<String>,
    )

    data class MatchResult(
        val sourceKey: String,
        val language: String,
    )

    /**
     * Picks the best matching `(sourceKey, language)` for a saved [RememberedReadingChoice].
     *
     * - Prefers the exact saved source first (by key, providerId, then providerName).
     * - Checks whether the saved language exists on that source (or "all").
     * - For global defaults ([strictLanguage] = true), if the saved source lacks the saved
     *   language, looks for another source that explicitly provides that language, returning
     *   `null` when none match so the picker opens instead of silently switching languages.
     */
    fun findBestMatch(
        choice: RememberedReadingChoice,
        sources: List<SourceCandidate>,
        strictLanguage: Boolean = false,
    ): MatchResult? {
        if (sources.isEmpty()) return null
        val desiredLang = normalizeLanguage(choice.language)

        fun hasDesiredLang(cand: SourceCandidate): Boolean {
            if (desiredLang == "all") return true
            val normalized = cand.availableLanguages.map { normalizeLanguage(it) }
            if (normalized.isEmpty()) return false
            return desiredLang in normalized ||
                normalized.any { it.substringBefore('-') == desiredLang.substringBefore('-') }
        }

        fun resolveLangOn(cand: SourceCandidate): String {
            if (desiredLang == "all") return "all"
            val normalized = cand.availableLanguages.map { normalizeLanguage(it) }
            if (desiredLang in normalized) return desiredLang
            val baseMatch = normalized.firstOrNull {
                it.substringBefore('-') == desiredLang.substringBefore('-')
            }
            return baseMatch ?: "all"
        }

        // 1. Exact source match first.
        val preferredSource = sources.firstOrNull { cand ->
            (choice.sourceKey.isNotBlank() && cand.key == choice.sourceKey) ||
                (choice.providerId.isNotBlank() && cand.providerId == choice.providerId) ||
                (choice.providerName.isNotBlank() && cand.providerName.equals(choice.providerName, ignoreCase = true))
        }
        if (preferredSource != null) {
            if (desiredLang == "all" || hasDesiredLang(preferredSource)) {
                return MatchResult(preferredSource.key, resolveLangOn(preferredSource))
            }
            if (!strictLanguage) {
                return MatchResult(preferredSource.key, "all")
            }
        }

        // 2. For global defaults (or missing saved source), match any source offering desired language.
        if (desiredLang != "all") {
            val langMatch = sources.firstOrNull { hasDesiredLang(it) }
            if (langMatch != null) {
                return MatchResult(langMatch.key, resolveLangOn(langMatch))
            }
            if (strictLanguage) return null
        }

        return if (strictLanguage) null else MatchResult(sources.first().key, "all")
    }
}

/**
 * Remembers the user's chosen addon source and chapter language for a specific
 * manga/novel (applies to every chapter of that whole title) or as a global
 * default for all manga and/or all novels. Users can edit or clear any saved
 * preference at any time from Sources or Settings -> Manga & Novel reader.
 */
@Singleton
class RememberedReadingStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val json = Json { ignoreUnknownKeys = true }

    private fun keyFor(mediaId: String) =
        stringPreferencesKey("reading_${mediaId.trim().lowercase().replace(Regex("[^a-z0-9._:-]"), "_")}")

    private val titlePrefix = "reading_"
    private val globalMangaKey = stringPreferencesKey("reading_global_default_manga")
    private val globalNovelKey = stringPreferencesKey("reading_global_default_novel")

    val savedTitleEntries: Flow<List<Pair<String, RememberedReadingChoice>>> =
        context.rememberedReadingStore.data.map { prefs ->
            prefs.asMap().entries.mapNotNull { (prefKey, rawVal) ->
                val name = prefKey.name
                if (!name.startsWith(titlePrefix) ||
                    name == globalMangaKey.name ||
                    name == globalNovelKey.name
                ) {
                    return@mapNotNull null
                }
                val encoded = rawVal as? String ?: return@mapNotNull null
                val decoded = runCatching { json.decodeFromString<RememberedReadingChoice>(encoded) }.getOrNull()
                    ?: return@mapNotNull null
                name to decoded
            }.sortedBy { it.second.titleLabel.ifBlank { it.first } }
        }

    suspend fun get(mediaId: String): RememberedReadingChoice? {
        if (mediaId.isBlank()) return null
        val raw = context.rememberedReadingStore.data.first()[keyFor(mediaId)] ?: return null
        return runCatching { json.decodeFromString<RememberedReadingChoice>(raw) }.getOrNull()
    }

    suspend fun getGlobal(isNovel: Boolean): RememberedReadingChoice? {
        val key = if (isNovel) globalNovelKey else globalMangaKey
        val raw = context.rememberedReadingStore.data.first()[key] ?: return null
        return runCatching { json.decodeFromString<RememberedReadingChoice>(raw) }.getOrNull()
    }

    suspend fun getEffective(mediaId: String, isNovel: Boolean): ResolvedRememberedReading? {
        get(mediaId)?.let {
            return ResolvedRememberedReading(choice = it, scope = RememberedReadingScope.TITLE)
        }
        getGlobal(isNovel)?.let {
            val scope = if (isNovel) RememberedReadingScope.ALL_NOVELS else RememberedReadingScope.ALL_MANGA
            return ResolvedRememberedReading(choice = it, scope = scope)
        }
        return null
    }

    suspend fun save(
        mediaId: String,
        choice: RememberedReadingChoice,
        scope: RememberedReadingScope = RememberedReadingScope.TITLE,
    ) {
        val normalized = choice.copy(
            language = RememberedReadingMatcher.normalizeLanguage(choice.language),
            scope = scope.name,
        )
        val encoded = json.encodeToString(normalized)
        context.rememberedReadingStore.edit { prefs ->
            when (scope) {
                RememberedReadingScope.TITLE -> {
                    if (mediaId.isNotBlank()) prefs[keyFor(mediaId)] = encoded
                }
                RememberedReadingScope.ALL_MANGA -> {
                    prefs[globalMangaKey] = encoded
                }
                RememberedReadingScope.ALL_NOVELS -> {
                    prefs[globalNovelKey] = encoded
                }
                RememberedReadingScope.ALL_READING -> {
                    prefs[globalMangaKey] = encoded
                    prefs[globalNovelKey] = encoded
                }
            }
        }
    }

    suspend fun clearByPrefKey(prefKeyName: String) {
        context.rememberedReadingStore.edit { prefs ->
            prefs.remove(stringPreferencesKey(prefKeyName))
        }
    }

    suspend fun clear(mediaId: String) {
        if (mediaId.isBlank()) return
        context.rememberedReadingStore.edit { prefs ->
            prefs.remove(keyFor(mediaId))
        }
    }

    suspend fun clearEffective(mediaId: String, isNovel: Boolean) {
        context.rememberedReadingStore.edit { prefs ->
            val titleKey = if (mediaId.isNotBlank()) keyFor(mediaId) else null
            if (titleKey != null && prefs.contains(titleKey)) {
                prefs.remove(titleKey)
            } else {
                prefs.remove(if (isNovel) globalNovelKey else globalMangaKey)
            }
        }
    }

    suspend fun clearAll() {
        context.rememberedReadingStore.edit { prefs -> prefs.clear() }
    }
}
