package com.aperture.app.domain.model

import com.aperture.app.data.addon.ProviderFailureReason
import kotlinx.serialization.Serializable

@Serializable
enum class MediaCategory(val label: String, val subjectTypeValue: Int, val tabIdValue: Int) {
    ALL("All", 0, 0),
    MOVIE("Movies", 1, 2),
    TV_SERIES("TV Shows", 2, 5),
    ANIME("Anime", 10, 8),
    MANGA("Manga", 11, 9),
    NOVEL("Novels", 12, 10),
    SPORTS("Sports", 13, 11);

    companion object {
        fun fromSubjectType(value: Int): MediaCategory = when (value) {
            1 -> MOVIE
            2 -> TV_SERIES
            10, 5 -> ANIME
            11 -> MANGA
            12 -> NOVEL
            13 -> SPORTS
            else -> ALL
        }
    }
}

@Serializable
data class MediaItem(
    val id: String,
    val detailPath: String = "",
    val title: String,
    val posterUrl: String,
    val backdropUrl: String = "",
    val releaseYear: String = "",
    val releaseDate: String = "",
    val rating: String = "",
    val genres: List<String> = emptyList(),
    val category: MediaCategory = MediaCategory.MOVIE,
    val description: String = "",
    val durationSeconds: Int = 0,
    val country: String = "",
    val cornerBadge: String = "",
    val hasResource: Boolean = true,
    val contentRating: String = "",
    val restrictLevel: String = "",
    val tags: String = "",
)

@Serializable
data class HomeSection(
    val title: String,
    val items: List<MediaItem>,
    val styleTemplate: String? = null,
)

@Serializable
data class HomeFeed(
    val featuredBanners: List<MediaItem>,
    val sections: List<HomeSection>,
    val trendingTitle: String = "",
)

data class CastMember(
    val id: String,
    val name: String,
    val character: String,
    val avatarUrl: String?,
)

fun List<CastMember>.deduplicatedByName(): List<CastMember> {
    val merged = LinkedHashMap<String, CastMember>()
    for (member in this) {
        val normalizedName = member.name.trim().lowercase().replace(Regex("\\s+"), " ")
        if (normalizedName.isEmpty()) continue
        val existing = merged[normalizedName]
        if (existing == null) {
            merged[normalizedName] = member.copy(
                name = member.name.trim().replace(Regex("\\s+"), " "),
                character = member.character.trim(),
                avatarUrl = member.avatarUrl?.takeIf { it.isNotBlank() },
            )
        } else {
            merged[normalizedName] = existing.copy(
                id = existing.id.ifBlank { member.id },
                character = existing.character.ifBlank { member.character.trim() },
                avatarUrl = existing.avatarUrl?.takeIf { it.isNotBlank() }
                    ?: member.avatarUrl?.takeIf { it.isNotBlank() },
            )
        }
    }
    return merged.values.toList()
}

data class SeasonInfo(
    val seasonNumber: Int,
    val totalEpisodes: Int,
    val resolutions: List<Int>,
)

data class EpisodeMetadata(
    val seasonNumber: Int,
    val episodeNumber: Int,
    val title: String,
    val overview: String = "",
    val airDate: String = "",
    val durationMinutes: Int = 0,
    val thumbnailUrl: String = "",
    val rating: String = "",
    val isFiller: Boolean = false,
    val isRecap: Boolean = false,
)

data class DubTrack(
    val subjectId: String,
    val languageName: String,
    val languageCode: String,
    val isOriginal: Boolean,
    val detailPath: String = "",
)

data class MediaDetail(
    val item: MediaItem,
    val originalTitle: String = "",
    val contentRating: String = "",
    val totalSeasons: Int = 0,
    val seasons: List<SeasonInfo> = emptyList(),
    val cast: List<CastMember> = emptyList(),
    val dubs: List<DubTrack> = emptyList(),
    val trailerUrl: String? = null,
)

data class StreamDrmConfig(
    val scheme: String = "",
    val clearKeys: Map<String, String> = emptyMap(),
)

data class StreamSource(
    val id: String,
    val url: String,
    val qualityLabel: String,
    val resolution: Int,
    val format: String,
    val sizeBytes: Long = 0L,
    val codec: String = "",
    val providerId: String,
    val providerName: String,
    val headers: Map<String, String> = emptyMap(),
    val skipSegments: List<SkipSegment> = emptyList(),
    val container: String = "",
    val mimeType: String = "",
    val kind: String = "",
    val audioLang: String = "",
    val label: String = "",
    val clearKeys: Map<String, String> = emptyMap(),
    val drm: StreamDrmConfig? = null,
) {
    val isLive: Boolean
        get() = kind.equals("live", ignoreCase = true)

    val isEmbed: Boolean
        get() = container.equals("embed", ignoreCase = true) ||
            container.equals("iframe", ignoreCase = true) ||
            kind.equals("embed", ignoreCase = true) ||
            kind.equals("iframe", ignoreCase = true) ||
            format.equals("EMBED", ignoreCase = true) ||
            mimeType.trim().substringBefore(';').trim().equals("text/html", ignoreCase = true)

    val resolvedClearKeys: Map<String, String>
        get() = when {
            clearKeys.isNotEmpty() -> clearKeys
            drm != null && drm.scheme.equals("clearkey", ignoreCase = true) && drm.clearKeys.isNotEmpty() -> drm.clearKeys
            else -> emptyMap()
        }
}

data class SubtitleTrack(
    val id: String,
    val languageCode: String,
    val languageName: String,
    val url: String,
    val delayMs: Int = 0,
)

enum class SkipSegmentType(val defaultLabel: String) {
    INTRO("Skip Intro"),
    RECAP("Skip Recap"),
    OUTRO("Skip Outro"),
    CREDITS("Skip Credits"),
}

data class SkipSegment(
    val type: SkipSegmentType,
    val startMs: Long,
    val endMs: Long,
    val label: String = type.defaultLabel,
)

data class ProviderResolutionResult(
    val providerId: String,
    val providerName: String,
    val streams: List<StreamSource>,
    val subtitles: List<SubtitleTrack>,
    val skipSegments: List<SkipSegment> = emptyList(),
    val error: String? = null,
    val failureReason: ProviderFailureReason = ProviderFailureReason.NONE,
)

data class SearchPage(
    val items: List<MediaItem>,
    val page: Int,
    val hasMore: Boolean,
    val totalCount: Int,
)

enum class ApertureUiStyle(
    val key: String,
    val label: String,
    val description: String,
) {
    EXPRESSIVE(
        key = "expressive",
        label = "M3 Expressive",
        description = "Material 3 Expressive with tonal containers, morphing shapes, spring physics & wavy sliders",
    ),
    GLASS(
        key = "glass",
        label = "Glass",
        description = "Curved frosted-glass nav bar, translucent panels & smooth gestures",
    ),
    CLASSIC(
        key = "classic",
        label = "Classic",
        description = "Original crisp dark charcoal cards & flat surfaces",
    ),
    IOS(
        key = "ios",
        label = "iOS",
        description = "Apple-inspired dark grouped cards, system blue tint, crisp hairlines & liquid glass nav",
    );

    companion object {
        fun fromKey(key: String?): ApertureUiStyle =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: EXPRESSIVE
    }
}

enum class ExpressiveColorTheme(
    val key: String,
    val label: String,
    val description: String,
) {
    DYNAMIC(
        key = "dynamic",
        label = "Dynamic",
        description = "Material You wallpaper colors on Android 12+ with M3 Expressive surfaces",
    ),
    GOOGLE_DEFAULT(
        key = "google_default",
        label = "Google Default",
        description = "Official Material 3 baseline lavender & plum tonal palette",
    ),
    GRAY(
        key = "gray",
        label = "Gray",
        description = "Neutral smoky graphite surfaces & platinum accents",
    ),
    BLACK(
        key = "black",
        label = "Black",
        description = "Deep OLED black canvas with frosted silver glass",
    ),
    OCEAN(
        key = "ocean",
        label = "Ocean",
        description = "Deep midnight navy canvas with crisp blue accents",
    ),
    EMERALD(
        key = "emerald",
        label = "Emerald",
        description = "Deep forest dark canvas with emerald green accents",
    ),
    SUNSET(
        key = "sunset",
        label = "Sunset",
        description = "Warm dark espresso canvas with amber accents",
    ),
    CRIMSON(
        key = "crimson",
        label = "Crimson",
        description = "Deep obsidian ruby canvas with crimson accents",
    );

    companion object {
        fun fromKey(key: String?): ExpressiveColorTheme =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: DYNAMIC
    }
}

object PlayerTarget {
    const val APERTURE = "aperture"
    const val EXTERNAL_ASK = "external_ask"

    fun isExternal(target: String): Boolean =
        target.isNotBlank() && target != APERTURE
}

enum class PlayerUiScale(
    val key: String,
    val label: String,
    val factor: Float,
    val description: String,
) {
    SMALL(
        key = "small",
        label = "Small",
        factor = 0.82f,
        description = "Compact controls for more unobstructed video",
    ),
    NORMAL(
        key = "normal",
        label = "Normal",
        factor = 1.0f,
        description = "Balanced default size for phones and tablets",
    ),
    ZOOMED(
        key = "zoomed",
        label = "Zoomed",
        factor = 1.24f,
        description = "Larger controls for tablets, TVs, and easy tapping",
    );

    companion object {
        fun fromKey(key: String?): PlayerUiScale =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: NORMAL
    }
}

enum class AudioNightMode(
    val key: String,
    val label: String,
    val description: String,
) {
    OFF("off", "Off", "Original dynamic range"),
    LOW("low", "Low", "Gentle leveling for quiet rooms"),
    MEDIUM("medium", "Medium", "Clearer dialogue, softer explosions"),
    HIGH("high", "High", "Strong compression for late-night viewing");

    companion object {
        fun fromKey(key: String?): AudioNightMode =
            entries.firstOrNull { it.key.equals(key?.trim(), ignoreCase = true) } ?: OFF
    }
}

enum class MangaReadingModePref(
    val key: String,
    val label: String,
    val shortLabel: String,
    val description: String,
) {
    VERTICAL("vertical", "Webtoon (Vertical)", "Webtoon", "Continuous vertical scroll"),
    LTR("ltr", "Left to Right", "LTR", "Classic left-to-right book pages"),
    RTL("rtl", "Right to Left", "RTL", "Traditional manga right-to-left"),
    PDF("pdf", "PDF Reader (Patched)", "PDF", "Downloads in fast patches & opens as a real PDF");

    companion object {
        fun fromKey(key: String?): MangaReadingModePref =
            entries.firstOrNull { it.key.equals(key?.trim(), ignoreCase = true) } ?: LTR
    }
}

enum class MangaPageAnimation(
    val key: String,
    val label: String,
    val shortLabel: String,
    val description: String,
) {
    BOOK_FLIP("book_flip", "Book Flip (3D)", "Flip", "Realistic page-turning flip with spine shadow"),
    SLIDE("slide", "Slide", "Slide", "Smooth horizontal page slide"),
    NONE("none", "No Animation (Instant)", "None", "Instant page change on tap left/right with no animation");

    companion object {
        fun fromKey(key: String?): MangaPageAnimation =
            entries.firstOrNull { it.key.equals(key?.trim(), ignoreCase = true) } ?: BOOK_FLIP
    }
}

enum class MangaSpreadMode(
    val key: String,
    val label: String,
    val shortLabel: String,
    val description: String,
) {
    AUTO("auto", "Auto (2-Page on Wide)", "Auto", "Two pages side-by-side on tablets & TV"),
    SINGLE("single", "Single Page", "1 Page", "Always show one page at a time"),
    TWO_PAGE("two_page", "Two-Page Spread", "2 Pages", "Open-book spread with center spine");

    companion object {
        fun fromKey(key: String?): MangaSpreadMode =
            entries.firstOrNull { it.key.equals(key?.trim(), ignoreCase = true) } ?: AUTO
    }
}

enum class MangaReaderTheme(
    val key: String,
    val label: String,
    val shortLabel: String,
    val description: String,
) {
    DEFAULT("default", "Original", "Light", "As provided by addon (white pages)"),
    SEPIA("sepia", "Warm Paper", "Sepia", "Soft cream book-paper tint"),
    DARK("dark", "Night Mode", "Dark", "Dark inverted pages for comfortable night reading");

    companion object {
        fun fromKey(key: String?): MangaReaderTheme =
            entries.firstOrNull { it.key.equals(key?.trim(), ignoreCase = true) } ?: DEFAULT
    }
}

data class UserPreferences(
    val defaultPlaybackSpeed: Float = 1.0f,
    val preferredQuality: String = "1080p",
    val preferredAudioLanguage: String = "en",
    val audioNightMode: String = AudioNightMode.OFF.key,
    val defaultAspectMode: String = "Fit",
    val seekStepSeconds: Int = 10,
    val autoEnterPip: Boolean = true,
    val keepScreenOn: Boolean = true,
    val controlsAutoHideMs: Long = 3500L,
    val volumeGestureEnabled: Boolean = true,
    val brightnessGestureEnabled: Boolean = true,
    val holdTo2xEnabled: Boolean = true,
    val autoPlayNextEpisode: Boolean = true,
    val resumePlayback: Boolean = true,
    val subtitleEnabled: Boolean = true,
    val subtitleLanguage: String = "en",
    val subtitleFontSizeSp: Float = 18f,
    val amoledBlackMode: Boolean = true,
    val subtleBlurEnabled: Boolean = true,
    val navBlurEnabled: Boolean = true,
    val statusBarBlurEnabled: Boolean = true,
    val predictiveGesturesEnabled: Boolean = true,
    val allowNsfwContent: Boolean = false,
    val uiStyle: String = ApertureUiStyle.EXPRESSIVE.key,
    val expressiveColorTheme: String = ExpressiveColorTheme.DYNAMIC.key,
    val playerUiScale: String = PlayerUiScale.NORMAL.key,
    val playerTarget: String = PlayerTarget.APERTURE,
    val playerTargetName: String = "Aperture Player",
    val autoCheckUpdates: Boolean = true,
    val skippedUpdateVersion: String = "",
    val showRepoCreatorBadge: Boolean = true,
    val homeCatalogMode: String = "",
    val mangaReadingMode: String = MangaReadingModePref.LTR.key,
    val mangaPageAnimation: String = MangaPageAnimation.BOOK_FLIP.key,
    val mangaSpreadMode: String = MangaSpreadMode.AUTO.key,
    val mangaReaderTheme: String = MangaReaderTheme.DEFAULT.key,
    val mangaPageDim: Float = 0f,
    val mangaPreferredLanguage: String = "en",
    val novelFontSizeSp: Float = 18f,
    val novelLineSpacing: String = "relaxed",
)
