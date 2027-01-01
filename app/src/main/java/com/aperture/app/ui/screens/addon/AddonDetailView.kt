package com.aperture.app.ui.screens.addon

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.graphicsLayer
import com.aperture.app.ui.components.apertureContentEntrance
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aperture.app.data.addon.AddonSeriesDetail
import com.aperture.app.data.addon.AniListMediaMeta
import com.aperture.app.data.addon.AniListMediaType
import com.aperture.app.data.addon.JsMediaDetail
import com.aperture.app.data.addon.StremioEpisodeItem
import com.aperture.app.data.addon.StremioMetaDetail
import com.aperture.app.data.local.DownloadEntity
import com.aperture.app.data.local.LibraryItemEntity
import com.aperture.app.data.local.WatchProgressEntity
import com.aperture.app.data.preferences.RememberedReadingMatcher
import com.aperture.app.data.update.AppUpdateChecker
import com.aperture.app.domain.model.ApertureUiStyle
import com.aperture.app.domain.model.CastMember
import com.aperture.app.domain.model.DubTrack
import com.aperture.app.domain.model.EpisodeMetadata
import com.aperture.app.domain.model.EpisodeQueryParser
import com.aperture.app.domain.model.MediaCategory
import com.aperture.app.domain.model.MediaDetail
import com.aperture.app.domain.model.MediaItem
import com.aperture.app.domain.model.ProviderResolutionResult
import com.aperture.app.domain.model.SeasonInfo
import com.aperture.app.domain.model.StreamSource
import com.aperture.app.domain.model.SubtitleTrack
import com.aperture.app.domain.model.deduplicatedByName
import com.aperture.app.ui.components.ApertureChip
import com.aperture.app.ui.components.ApertureLoadingIndicator
import com.aperture.app.ui.components.CastRow
import com.aperture.app.ui.components.DetailAction
import com.aperture.app.ui.components.DetailHero
import com.aperture.app.ui.components.DetailInfoDialog
import com.aperture.app.ui.components.DetailPlayButton
import com.aperture.app.ui.components.EpisodeRow
import com.aperture.app.ui.components.EpisodeRowState
import com.aperture.app.ui.components.ExpandableText
import com.aperture.app.ui.components.GlassPanel
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.components.LocalPredictiveGesturesEnabled
import com.aperture.app.ui.components.LocalUiStyle
import com.aperture.app.ui.components.StatusBarScrim
import com.aperture.app.ui.components.TvEpisodeCard
import com.aperture.app.ui.components.adaptiveMediaSection
import com.aperture.app.ui.components.adaptivePosterColumns
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.components.nextEpisodeLabel
import com.aperture.app.ui.components.shareTitle
import com.aperture.app.ui.screens.details.DownloadOptionsSheet
import com.aperture.app.ui.screens.details.DownloadOptionsSheetState
import com.aperture.app.ui.screens.player.DEFAULT_EMBED_QUALITIES
import com.aperture.app.ui.screens.player.formatLanguageLabel
import com.aperture.app.ui.screens.player.formatQualityLabel
import com.aperture.app.ui.theme.ApertureColors
import com.aperture.app.ui.theme.ApertureMotion
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AddonDetailView(
    addonName: String,
    ecosystemLabel: String = "",
    item: MediaItem,
    aniListMeta: AniListMediaMeta?,
    detail: AddonSeriesDetail?,
    stremioMeta: StremioMetaDetail? = null,
    jsDetail: JsMediaDetail? = null,
    seasons: List<SeasonInfo> = emptyList(),
    selectedSeason: Int = 1,
    selectedEpisode: Int = 1,
    onSelectSeason: (Int) -> Unit = {},
    onSelectEpisode: (Int) -> Unit = {},
    isStremioAddon: Boolean = false,
    isLoadingDetail: Boolean,
    matchStatus: AddonMatchStatus,
    preferredLanguage: String,
    preferredQuality: String,
    episodeMetadataBySeason: Map<Int, Map<Int, EpisodeMetadata>> = emptyMap(),
    episodeMetadataByEp: Map<Int, EpisodeMetadata> = emptyMap(),
    cast: List<CastMember> = emptyList(),
    dubs: List<DubTrack> = emptyList(),
    libraryEntry: LibraryItemEntity? = null,
    latestProgress: WatchProgressEntity? = null,
    episodeProgressList: List<WatchProgressEntity> = emptyList(),
    subjectDownloads: List<DownloadEntity> = emptyList(),
    showDownloadSheet: Boolean = false,
    downloadSheetState: DownloadOptionsSheetState = DownloadOptionsSheetState(),
    onToggleWatchlist: () -> Unit = {},
    onToggleFavorite: () -> Unit = {},
    onOpenDownloadSheet: (season: Int, episode: Int) -> Unit = { _, _ -> },
    onDismissDownloadSheet: () -> Unit = {},
    onChangeDownloadSelection: (season: Int, episode: Int, dubSubjectId: String?, audioLabel: String?) -> Unit = { _, _, _, _ -> },
    onConfirmDownload: (episodes: List<Int>, season: Int, stream: StreamSource, audioLabel: String, subtitle: SubtitleTrack?) -> Unit = { _, _, _, _, _ -> },
    isLoadingEpisodeMeta: Boolean = false,
    isResolvingSources: Boolean = false,
    showSourcesSheet: Boolean = false,
    sourcesSheetEpisode: Int = 0,
    availableSourceResults: List<ProviderResolutionResult> = emptyList(),
    sourcesError: String? = null,
    onOpenSourcesForEpisode: (Int) -> Unit = {},
    onOpenSourcesForSeasonEpisode: ((season: Int, episode: Int) -> Unit)? = null,
    onDismissSourcesSheet: () -> Unit = {},
    onPlaySourceStream: (StreamSource) -> Unit = {},
    isResolvingPlayback: Boolean = false,
    resolvingEpisode: Int = 0,
    retryEpisode: Int = 1,
    playbackError: String? = null,
    hasFallbackEmbed: Boolean = false,
    onDismissPlaybackError: () -> Unit = {},
    onLaunchFallbackEmbed: () -> Unit = {},
    downloadingEpisode: Int = 0,
    downloadStatusMessage: String? = null,
    downloadedEpisodes: Set<Int> = emptySet(),
    onDismissDownloadStatus: () -> Unit = {},
    onDownloadEpisode: (Int) -> Unit = {},
    onSelectLanguage: (String) -> Unit,
    onSelectQuality: (String) -> Unit,
    mangaSources: List<MangaSourceOption> = emptyList(),
    selectedMangaSourceKey: String = "",
    onSelectMangaSource: (String) -> Unit = {},
    chapterLanguages: List<String> = emptyList(),
    selectedChapterLanguage: String = "all",
    onSelectChapterLanguage: (String) -> Unit = {},
    onPlayEpisode: (Int) -> Unit,
    onPlaySeasonEpisode: ((season: Int, episode: Int) -> Unit)? = null,
    onSetEpisodesWatched: (episodes: List<Int>, watched: Boolean) -> Unit = { _, _ -> },
    onOpenRelated: (MediaItem) -> Unit = {},
    onBack: () -> Unit,
    onPredictiveBackComplete: () -> Unit = onBack,
    onPredictiveBackProgress: ((isDragging: Boolean, progress: Float) -> Unit)? = null,
    bottomContentPadding: Dp = 44.dp,
) {
    val isTvEarly = LocalIsTv.current
    val predictiveGesturesEnabled = LocalPredictiveGesturesEnabled.current
    var isPredictiveDragging by remember { mutableStateOf(false) }
    var predictiveDragProgress by remember { mutableFloatStateOf(0f) }
    val effectiveBackProgress by animateFloatAsState(
        targetValue = if (isPredictiveDragging) predictiveDragProgress.coerceIn(0f, 1f) else 0f,
        animationSpec = if (isPredictiveDragging) snap() else ApertureMotion.spatialDefault(),
        label = "addon_detail_back_slide",
    )
    if (predictiveGesturesEnabled && !isTvEarly) {
        PredictiveBackHandler(enabled = true) { progress ->
            try {
                isPredictiveDragging = true
                onPredictiveBackProgress?.invoke(true, 0f)
                progress.collect { backEvent ->
                    val p = backEvent.progress.coerceIn(0f, 1f)
                    predictiveDragProgress = p
                    onPredictiveBackProgress?.invoke(true, p)
                }
                isPredictiveDragging = false
                predictiveDragProgress = 0f
                onPredictiveBackProgress?.invoke(false, 1f)
                onPredictiveBackComplete()
            } catch (_: kotlinx.coroutines.CancellationException) {
                isPredictiveDragging = false
                predictiveDragProgress = 0f
                onPredictiveBackProgress?.invoke(false, 0f)
            }
        }
    } else {
        BackHandler(onBack = onBack)
    }
    val context = LocalContext.current
    val listState = remember(item.id) { LazyListState() }
    var showAllEpisodes by remember(item.id, selectedSeason) { mutableStateOf(false) }
    var isEpisodeSearchOpen by remember(item.id) { mutableStateOf(false) }
    var episodeSearchQuery by remember(item.id) { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE

    val title = stremioMeta?.title?.ifBlank { item.title }
        ?: jsDetail?.title?.ifBlank { item.title }
        ?: aniListMeta?.title?.ifBlank { item.title }
        ?: detail?.title?.ifBlank { item.title }
        ?: item.title
    val backdrop = stremioMeta?.backdropUrl?.ifBlank { item.backdropUrl }?.ifBlank { item.posterUrl }
        ?: jsDetail?.backdrop?.ifBlank { item.backdropUrl }?.ifBlank { item.posterUrl }
        ?: aniListMeta?.backdropUrl?.ifBlank { detail?.backdropUrl.orEmpty() }?.ifBlank { item.backdropUrl }?.ifBlank { item.posterUrl }
        ?: detail?.backdropUrl?.ifBlank { item.backdropUrl }?.ifBlank { item.posterUrl }
        ?: item.backdropUrl.ifBlank { item.posterUrl }
    val poster = stremioMeta?.posterUrl?.ifBlank { item.posterUrl }
        ?: jsDetail?.cover?.ifBlank { item.posterUrl }
        ?: aniListMeta?.posterUrl?.ifBlank { detail?.posterUrl.orEmpty() }?.ifBlank { item.posterUrl }
        ?: detail?.posterUrl?.ifBlank { item.posterUrl }
        ?: item.posterUrl
    val description = stremioMeta?.description?.ifBlank { item.description }
        ?: jsDetail?.description?.ifBlank { item.description }
        ?: aniListMeta?.description?.ifBlank { detail?.description.orEmpty() }?.ifBlank { item.description }
        ?: detail?.description?.ifBlank { item.description }
        ?: item.description
    val stremioSeasons = stremioMeta?.seasons.orEmpty()
    val stremioEpisodes: List<StremioEpisodeItem> = stremioSeasons[selectedSeason].orEmpty()
    val jsEpisodes = jsDetail?.episodes.orEmpty()
    val availableSeasonNums = remember(seasons, stremioSeasons) {
        (seasons.map { it.seasonNumber } + stremioSeasons.keys).distinct()
    }
    val jsHasSeasonTags = remember(jsEpisodes, availableSeasonNums) {
        jsEpisodes.any { it.season > 1 } || (availableSeasonNums.size > 1 && jsEpisodes.any { it.season > 0 })
    }
    val filteredJsEpisodes = remember(jsEpisodes, selectedSeason, jsHasSeasonTags) {
        when {
            jsEpisodes.isEmpty() -> emptyList()
            jsHasSeasonTags -> jsEpisodes.filter { it.season == selectedSeason }.ifEmpty {
                if (selectedSeason == 1) jsEpisodes else emptyList()
            }
            selectedSeason == 1 -> jsEpisodes
            else -> emptyList()
        }
    }
    val isMangaItem = item.category == MediaCategory.MANGA ||
        item.category == MediaCategory.NOVEL ||
        aniListMeta?.mediaType == AniListMediaType.MANGA
    val isSportsItem = item.category == MediaCategory.SPORTS
    val isSeries = !isMangaItem && (
        availableSeasonNums.size > 1 ||
            (stremioSeasons.isNotEmpty() && item.category != MediaCategory.MOVIE && !isSportsItem) ||
            (seasons.isNotEmpty() && item.category != MediaCategory.MOVIE && !isSportsItem) ||
            jsEpisodes.size > 1 ||
            (detail?.totalEpisodes ?: 0) > 1 ||
            (aniListMeta?.episodes ?: 0) > 1 ||
            item.category == MediaCategory.TV_SERIES ||
            item.category == MediaCategory.ANIME
        )
    val isStremioMovie = isStremioAddon && stremioSeasons.isEmpty() && item.category == MediaCategory.MOVIE
    val isMovieItem = !isMangaItem && !isSeries && (isStremioMovie || item.category == MediaCategory.MOVIE || aniListMeta?.format == "MOVIE")
    val isSingleVideoItem = isMovieItem || (isSportsItem && !isSeries)
    val activeSeasonMetaMap = remember(episodeMetadataBySeason, episodeMetadataByEp, selectedSeason) {
        episodeMetadataBySeason[selectedSeason].orEmpty().ifEmpty { episodeMetadataByEp }
    }
    val totalEpisodes = when {
        stremioEpisodes.isNotEmpty() -> stremioEpisodes.size
        filteredJsEpisodes.isNotEmpty() -> filteredJsEpisodes.size
        seasons.any { it.seasonNumber == selectedSeason } ->
            seasons.first { it.seasonNumber == selectedSeason }.totalEpisodes.coerceAtLeast(1)
        activeSeasonMetaMap.isNotEmpty() -> activeSeasonMetaMap.keys.maxOrNull()?.coerceAtLeast(1) ?: 1
        isMovieItem -> 1
        else -> maxOf(detail?.totalEpisodes ?: 1, aniListMeta?.episodes ?: 1).coerceAtLeast(1)
    }
    val genres = stremioMeta?.genres?.takeIf { it.isNotEmpty() }
        ?: jsDetail?.genres?.takeIf { it.isNotEmpty() }
        ?: aniListMeta?.genres?.takeIf { it.isNotEmpty() }
        ?: detail?.genres?.takeIf { it.isNotEmpty() }
        ?: item.genres
    val ratingLabel = stremioMeta?.rating?.takeIf { it.isNotBlank() && it != "0" && it != "0.0" }
        ?: jsDetail?.rating?.takeIf { it.isNotBlank() && it != "0" && it != "0.0" }
        ?: detail?.rating?.takeIf { it.isNotBlank() && it != "0" && it != "0.0" }
        ?: aniListMeta?.averageScore?.takeIf { it > 0 }?.let {
            String.format(Locale.US, "%.1f", it / 10.0)
        }
        ?: item.rating.takeIf { it.isNotBlank() && it != "0" && it != "0.0" }.orEmpty()
    val yearOrSeason = buildString {
        if (!aniListMeta?.season.isNullOrBlank()) {
            append(aniListMeta!!.season.lowercase().replaceFirstChar { it.uppercase() })
            append(' ')
        }
        val yr = stremioMeta?.releaseYear?.takeIf { it.isNotBlank() }
            ?: jsDetail?.releaseYear?.takeIf { it.isNotBlank() }
            ?: detail?.releaseYear?.takeIf { it.isNotBlank() }
            ?: aniListMeta?.seasonYear?.toString()
            ?: item.releaseYear
        if (yr.isNotBlank()) append(yr)
    }.trim()
    val heroRuntimeMinutes = (stremioMeta?.runtimeMinutes ?: 0).takeIf { it > 0 }
        ?: (jsDetail?.runtimeMinutes ?: 0).takeIf { it > 0 }
        ?: (aniListMeta?.durationMinutes ?: 0).takeIf { it > 0 }
        ?: (item.durationSeconds / 60).takeIf { it > 0 }
        ?: 0
    val heroRuntimeLabel = formatAddonEpisodeDuration(heroRuntimeMinutes).orEmpty()
    val contentRatingLabel = stremioMeta?.contentRating?.takeIf { it.isNotBlank() }.orEmpty()
    val statusLabel = when (aniListMeta?.status) {
        "RELEASING" -> if (isMangaItem) "Ongoing" else "Airing"
        "FINISHED" -> "Finished"
        "NOT_YET_RELEASED" -> "Upcoming"
        else -> ""
    }
    // AniList films are resolved as season 1 episode 1, but should not read like a series.
    val isOneEpisodeFilm = aniListMeta?.format == "MOVIE" && totalEpisodes == 1
    val formatLabel = when {
        isSportsItem && item.cornerBadge.equals("LIVE", true) -> "Live"
        isSportsItem && item.cornerBadge.equals("HIGHLIGHT", true) -> "Highlight"
        isSportsItem && item.cornerBadge.equals("REPLAY", true) -> "Replay"
        isSportsItem -> "Sports"
        isMovieItem -> "Movie"
        availableSeasonNums.size > 1 -> "${availableSeasonNums.size} Seasons"
        aniListMeta?.format == "MANGA" -> "Manga"
        aniListMeta?.format == "ONE_SHOT" -> "One-Shot"
        aniListMeta?.format == "NOVEL" -> "Novel"
        aniListMeta?.format == "TV" -> "TV"
        aniListMeta?.format == "TV_SHORT" -> "Short"
        aniListMeta?.format == "MOVIE" -> "Movie"
        aniListMeta?.format == "OVA" -> "OVA"
        aniListMeta?.format == "ONA" -> "ONA"
        aniListMeta?.format == "SPECIAL" -> "Special"
        else -> ""
    }
    val uniqueCast = remember(cast) { cast.deduplicatedByName() }

    val availableLanguages = detail?.availableLanguages?.takeIf { it.isNotEmpty() }
        ?: listOf("sub", "dub")
    val availableQualities = detail?.availableQualities?.takeIf { it.isNotEmpty() }
        ?: DEFAULT_EMBED_QUALITIES

    val shortAddonName = addonName.substringBefore(' ').ifBlank { addonName }

    val stremioByEp = remember(stremioEpisodes) { stremioEpisodes.associateBy { it.episode } }
    val jsByEp = remember(filteredJsEpisodes) { filteredJsEpisodes.associateBy { it.number } }
    val episodeNumbers: List<Int> = remember(stremioEpisodes, filteredJsEpisodes, totalEpisodes) {
        when {
            stremioEpisodes.isNotEmpty() -> stremioEpisodes.map { it.episode }.distinct()
            filteredJsEpisodes.isNotEmpty() -> filteredJsEpisodes.map { it.number }.distinct()
            else -> (1..totalEpisodes.coerceIn(1, 5000)).toList()
        }
    }
    val mergedEpisodeTitles = remember(episodeNumbers, activeSeasonMetaMap, stremioByEp, jsByEp) {
        buildMap {
            episodeNumbers.forEach { ep ->
                val resolved = activeSeasonMetaMap[ep]?.title
                    ?.takeIf { it.isNotBlank() && !it.equals("Episode $ep", true) }
                    ?: stremioByEp[ep]?.title
                        ?.takeIf { it.isNotBlank() && !it.equals("Episode $ep", true) }
                    ?: jsByEp[ep]?.title
                        ?.takeIf { it.isNotBlank() && !it.equals("Episode $ep", true) }
                if (!resolved.isNullOrBlank()) put(ep, resolved)
            }
        }
    }
    val mergedEpisodeOverviews = remember(episodeNumbers, activeSeasonMetaMap, stremioByEp) {
        buildMap {
            episodeNumbers.forEach { ep ->
                val ov = activeSeasonMetaMap[ep]?.overview?.ifBlank { null }
                    ?: stremioByEp[ep]?.overview?.ifBlank { null }
                if (!ov.isNullOrBlank()) put(ep, ov)
            }
        }
    }
    val parsedSearch = remember(
        episodeSearchQuery,
        availableSeasonNums,
        selectedSeason,
        episodeNumbers,
        mergedEpisodeTitles,
        mergedEpisodeOverviews,
    ) {
        EpisodeQueryParser.filterEpisodes(
            query = episodeSearchQuery,
            availableSeasons = availableSeasonNums,
            currentSeason = selectedSeason,
            totalEpisodes = episodeNumbers.size.coerceAtLeast(1),
            episodeTitles = mergedEpisodeTitles,
            availableEpisodes = episodeNumbers,
            episodeOverviews = mergedEpisodeOverviews,
        )
    }

    LaunchedEffect(parsedSearch.targetSeason) {
        val targetS = parsedSearch.targetSeason
        if (targetS != null && targetS != selectedSeason && targetS in availableSeasonNums) {
            onSelectSeason(targetS)
        }
    }

    val isSearching = episodeSearchQuery.isNotBlank()
    val matchingEpisodes = if (isSearching) parsedSearch.filteredEpisodes else episodeNumbers
    val otherSeasonMatches = remember(
        isSearching,
        episodeSearchQuery,
        availableSeasonNums,
        episodeMetadataBySeason,
        stremioSeasons,
        seasons,
        selectedSeason,
    ) {
        if (!isSearching || availableSeasonNums.size <= 1) {
            emptyList()
        } else {
            availableSeasonNums
                .filter { it != selectedSeason }
                .mapNotNull { seasonNum ->
                    val stremioForSeason = stremioSeasons[seasonNum].orEmpty()
                    val metaForSeason = episodeMetadataBySeason[seasonNum].orEmpty()
                    val seasonEpNums = when {
                        stremioForSeason.isNotEmpty() -> stremioForSeason.map { it.episode }.distinct()
                        metaForSeason.isNotEmpty() -> metaForSeason.keys.sorted()
                        else -> {
                            val count = seasons.firstOrNull { it.seasonNumber == seasonNum }?.totalEpisodes ?: 0
                            if (count > 0) (1..count).toList() else emptyList()
                        }
                    }
                    if (seasonEpNums.isEmpty()) return@mapNotNull null
                    val titles = buildMap {
                        stremioForSeason.forEach { if (it.title.isNotBlank()) put(it.episode, it.title) }
                        metaForSeason.forEach { (ep, meta) -> if (meta.title.isNotBlank()) put(ep, meta.title) }
                    }
                    val overviews = buildMap {
                        stremioForSeason.forEach { if (it.overview.isNotBlank()) put(it.episode, it.overview) }
                        metaForSeason.forEach { (ep, meta) -> if (meta.overview.isNotBlank()) put(ep, meta.overview) }
                    }
                    val res = EpisodeQueryParser.filterEpisodes(
                        query = episodeSearchQuery,
                        availableSeasons = availableSeasonNums,
                        currentSeason = seasonNum,
                        totalEpisodes = seasonEpNums.size.coerceAtLeast(1),
                        episodeTitles = titles,
                        availableEpisodes = seasonEpNums,
                        episodeOverviews = overviews,
                    )
                    if (res.filteredEpisodes.isNotEmpty()) seasonNum to res.filteredEpisodes.size else null
                }
        }
    }
    val pageLimit = if (isSearching) 60 else 24
    val displayedEpisodes = if (showAllEpisodes || matchingEpisodes.size <= pageLimit) {
        matchingEpisodes
    } else {
        matchingEpisodes.take(pageLimit)
    }
    val unitSingular = if (isMangaItem) "chapter" else "episode"
    val unitPlural = if (isMangaItem) "chapters" else "episodes"
    val isTv = LocalIsTv.current
    var showInfoDialog by remember { mutableStateOf(false) }
    val detailFacts = listOf(
        yearOrSeason,
        formatLabel,
        when {
            isSingleVideoItem -> heroRuntimeLabel
            isMangaItem -> if (totalEpisodes > 1) "$totalEpisodes chapters" else ""
            isOneEpisodeFilm -> ""
            totalEpisodes == 1 -> "1 episode"
            else -> "$totalEpisodes episodes"
        },
        contentRatingLabel,
        statusLabel,
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                if (onPredictiveBackProgress == null) {
                    val p = effectiveBackProgress.coerceIn(0f, 1f)
                    if (p > 0.001f) {
                        translationX = size.width * p * 0.92f
                    }
                }
            }
            .background(ApertureColors.PureBlack),
    ) {
    val statusBarHazeState = rememberHazeState()
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val gridColumns = adaptivePosterColumns(maxWidth)
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .hazeSource(statusBarHazeState)
            .background(ApertureColors.PureBlack),
        contentPadding = PaddingValues(bottom = bottomContentPadding),
    ) {
        item(key = "addon_detail_hero") {
            DetailHero(
                title = title,
                subtitle = aniListMeta?.romajiTitle.orEmpty(),
                posterUrl = poster,
                backdropUrl = backdrop,
                rating = ratingLabel,
                modifier = Modifier.apertureContentEntrance(key = "addon_detail_hero_${item.id}"),
                facts = listOf(
                    yearOrSeason,
                    formatLabel,
                    when {
                        isSingleVideoItem -> heroRuntimeLabel
                        isMangaItem -> if (totalEpisodes > 1) "$totalEpisodes chapters" else ""
                        isOneEpisodeFilm -> ""
                        totalEpisodes == 1 -> "1 episode"
                        else -> "$totalEpisodes episodes"
                    },
                    contentRatingLabel,
                    statusLabel,
                ),
                genres = genres,
                onBack = onBack,
                backTestTag = "addon_detail_back_button",
                onShare = { shareTitle(context, item.copy(title = title)) },
            )
        }

        item(key = "addon_detail_actions") {
            val isTvDetail = LocalIsTv.current
            Column(
                modifier = Modifier
                    .then(if (isTvDetail) Modifier.widthIn(max = 580.dp).focusGroup() else Modifier)
                    .fillMaxWidth()
                    .padding(horizontal = if (isTvDetail) 28.dp else 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val resumeEntry = latestProgress?.takeIf { !it.completed && it.positionMs > 5000L }
                val targetSeason = resumeEntry?.takeIf { it.season > 0 }?.season ?: selectedSeason
                val targetEpisode = resumeEntry?.takeIf { it.episode > 0 }?.episode
                    ?: nextUnwatchedEpisode(latestProgress, selectedSeason, episodeNumbers)
                    ?: stremioEpisodes.firstOrNull()?.episode?.takeIf { selectedEpisode == 1 && stremioEpisodes.none { ep -> ep.episode == 1 } }
                    ?: selectedEpisode
                val targetEpisodeTitle = if (isSeries && !isMangaItem) {
                    val targetSeasonMeta = episodeMetadataBySeason[targetSeason].orEmpty()
                        .ifEmpty { if (targetSeason == selectedSeason) activeSeasonMetaMap else emptyMap() }
                    targetSeasonMeta[targetEpisode]?.title
                        ?.takeIf { it.isNotBlank() && !it.equals("Episode $targetEpisode", ignoreCase = true) }
                        ?: stremioSeasons[targetSeason]?.firstOrNull { it.episode == targetEpisode }?.title
                            ?.takeIf { it.isNotBlank() && !it.equals("Episode $targetEpisode", ignoreCase = true) }
                } else {
                    null
                }
                val playLabel = when {
                    isMangaItem && resumeEntry != null -> "Continue Chapter $targetEpisode"
                    isMangaItem -> if (totalEpisodes > 1) "Read Chapter $targetEpisode" else "Read"
                    isSportsItem && !isSeries && item.cornerBadge.equals("LIVE", true) -> "Watch Live"
                    isSportsItem && !isSeries && item.cornerBadge.equals("HIGHLIGHT", true) -> "Play Highlight"
                    isSportsItem && !isSeries && item.cornerBadge.equals("REPLAY", true) -> "Watch Replay"
                    isSportsItem && !isSeries -> "Watch Now"
                    resumeEntry != null -> if (isSeries && !isOneEpisodeFilm) "Resume S$targetSeason E$targetEpisode" else "Resume"
                    isSeries && !isOneEpisodeFilm -> "Play S$selectedSeason E$targetEpisode"
                    else -> "Play"
                }

                DetailPlayButton(
                    label = playLabel,
                    busyLabel = when {
                        !isResolvingPlayback -> null
                        resolvingEpisode > 0 && !isSingleVideoItem -> "Opening episode $resolvingEpisode"
                        else -> "Finding a stream"
                    },
                    onClick = {
                        val playFn = onPlaySeasonEpisode
                        if (playFn != null) playFn(targetSeason, targetEpisode) else onPlayEpisode(targetEpisode)
                    },
                    modifier = Modifier.testTag("addon_detail_play_button"),
                )

                if (!targetEpisodeTitle.isNullOrBlank()) {
                    Text(
                        text = "Up next: $targetEpisodeTitle",
                        style = MaterialTheme.typography.bodySmall,
                        color = ApertureColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(horizontal = 2.dp)
                            .testTag("addon_detail_target_episode_title"),
                    )
                }

                val nextEpisode = nextEpisodeLabel(
                    episode = aniListMeta?.nextAiringEpisode,
                    airingAtSec = aniListMeta?.nextAiringAtSec,
                    nowSec = System.currentTimeMillis() / 1000,
                )
                if (nextEpisode.isNotEmpty()) {
                    if (isExpressive) {
                        val scheme = MaterialTheme.colorScheme
                        Surface(
                            shape = CircleShape,
                            color = scheme.surfaceContainerHigh,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = scheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = nextEpisode,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = scheme.onSurface,
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = ApertureColors.TextSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(nextEpisode, style = MaterialTheme.typography.labelLarge, color = ApertureColors.TextSecondary)
                        }
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    val inWatchlist = libraryEntry?.inWatchlist == true
                    val isFav = libraryEntry?.isFavorite == true
                    DetailAction(
                        icon = if (inWatchlist) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        label = if (inWatchlist) "Saved" else "Watchlist",
                        onClick = onToggleWatchlist,
                        active = inWatchlist,
                        modifier = Modifier.testTag("addon_detail_watchlist_button"),
                    )
                    DetailAction(
                        icon = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        label = "Favorite",
                        onClick = onToggleFavorite,
                        tint = if (isFav) ApertureColors.ErrorRed else ApertureColors.TextPrimary,
                        active = isFav,
                        modifier = Modifier.testTag("addon_detail_favorite_button"),
                    )
                    if (!isMangaItem) {
                        val isDownloaded = targetEpisode in downloadedEpisodes
                        DetailAction(
                            icon = if (isDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                            label = "Download",
                            onClick = {
                                onOpenDownloadSheet(if (isSeries) targetSeason else 0, if (isSeries) targetEpisode else 0)
                            },
                            active = isDownloaded,
                            modifier = Modifier.testTag("addon_detail_download_button"),
                        )
                    }
                    DetailAction(
                        icon = Icons.Rounded.Dns,
                        label = "Sources",
                        onClick = {
                            val srcFn = onOpenSourcesForSeasonEpisode
                            if (srcFn != null) srcFn(targetSeason, targetEpisode) else onOpenSourcesForEpisode(targetEpisode)
                        },
                        modifier = Modifier.testTag("addon_detail_sources_button"),
                    )
                    if (isTv) {
                        DetailAction(
                            icon = Icons.Rounded.Info,
                            label = "Info",
                            onClick = { showInfoDialog = true },
                            modifier = Modifier.testTag("addon_detail_info_button"),
                        )
                    }
                    val trailer = aniListMeta?.trailerUrl.orEmpty()
                    if (trailer.isNotEmpty()) {
                        DetailAction(
                            icon = Icons.Rounded.Movie,
                            label = "Trailer",
                            onClick = { AppUpdateChecker.openExternalUrl(context, trailer) },
                            modifier = Modifier.testTag("addon_detail_trailer_button"),
                        )
                    }
                }

                if (!downloadStatusMessage.isNullOrBlank()) {
                    GlassPanel(
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.testTag("addon_detail_download_status"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (downloadingEpisode > 0) {
                                    ApertureLoadingIndicator(
                                        size = 16.dp,
                                        color = ApertureColors.AccentWhite,
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = null,
                                        tint = ApertureColors.TextSecondary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Text(
                                    text = downloadStatusMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ApertureColors.TextPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TextButton(
                                onClick = onDismissDownloadStatus,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            ) {
                                Text("Dismiss", color = ApertureColors.TextSecondary)
                            }
                        }
                    }
                }

                if (!playbackError.isNullOrBlank()) {
                    GlassPanel(
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("addon_detail_playback_error"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = playbackError,
                                style = MaterialTheme.typography.bodySmall,
                                color = ApertureColors.TextPrimary,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TextButton(
                                    onClick = { onPlayEpisode(retryEpisode.coerceAtLeast(1)) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                ) {
                                    Text("Retry", color = ApertureColors.AccentWhite, fontWeight = FontWeight.SemiBold)
                                }
                                if (hasFallbackEmbed) {
                                    TextButton(
                                        onClick = onLaunchFallbackEmbed,
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("addon_detail_fallback_embed_button"),
                                    ) {
                                        Text("Try Embed", color = ApertureColors.TextSecondary)
                                    }
                                }
                                TextButton(
                                    onClick = onDismissPlaybackError,
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                ) {
                                    Text("Dismiss", color = ApertureColors.TextTertiary)
                                }
                            }
                        }
                    }
                }

                // Playback source status row (shown inline on phone/tablet; inside Info popup on TV)
                if (!isTv && (isMangaItem || isLoadingDetail || matchStatus == AddonMatchStatus.RESOLVING || matchStatus == AddonMatchStatus.MATCHED)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        when {
                            isLoadingDetail || matchStatus == AddonMatchStatus.RESOLVING -> {
                                ApertureLoadingIndicator(
                                    size = 16.dp,
                                    color = ApertureColors.AccentWhite,
                                    strokeWidth = 2.dp,
                                )
                                Text(
                                    text = "Checking $shortAddonName",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ApertureColors.TextTertiary,
                                )
                            }
                            matchStatus == AddonMatchStatus.MATCHED -> {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF4ADE80)),
                                )
                                Text(
                                    text = "Ready to play from $shortAddonName",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFD1FAE5),
                                )
                            }
                            else -> {
                                Text(
                                    text = "Add a manga extension in Settings to read chapters",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ApertureColors.TextTertiary,
                                )
                            }
                        }
                    }
                }

                if (!isTv && description.isNotBlank()) {
                    ExpandableText(description, Modifier.testTag("addon_detail_synopsis"))
                }
            }
        }

        if (!isSingleVideoItem) {
            item(key = "addon_detail_episodes") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = when {
                                    isMangaItem -> "Chapters"
                                    else -> "Episodes"
                                },
                                style = MaterialTheme.typography.headlineSmall,
                                color = ApertureColors.TextPrimary,
                            )
                            if (isLoadingEpisodeMeta) {
                                ApertureLoadingIndicator(
                                    size = 24.dp,
                                    contained = true,
                                    color = ApertureColors.AccentWhite,
                                    strokeWidth = 1.75.dp,
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = if (isSearching) {
                                    "${matchingEpisodes.size} match" + if (matchingEpisodes.size == 1) "" else "es"
                                } else {
                                    "${episodeNumbers.size} " + if (episodeNumbers.size == 1) unitSingular else unitPlural
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = ApertureColors.TextTertiary,
                            )
                            if (episodeNumbers.size > 1 || availableSeasonNums.size > 1) {
                                IconButton(
                                    onClick = {
                                        isEpisodeSearchOpen = !isEpisodeSearchOpen
                                        if (!isEpisodeSearchOpen) {
                                            episodeSearchQuery = ""
                                            keyboard?.hide()
                                        }
                                    },
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                        .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                                        .testTag("addon_episode_search_toggle"),
                                ) {
                                    Icon(
                                        imageVector = if (isEpisodeSearchOpen) Icons.Rounded.Clear else Icons.Rounded.Search,
                                        contentDescription = if (isEpisodeSearchOpen) {
                                            "Close $unitSingular search"
                                        } else {
                                            "Search $unitPlural"
                                        },
                                        tint = if (isEpisodeSearchOpen) ApertureColors.AccentWhite else ApertureColors.TextSecondary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }

                    if (isMangaItem && (mangaSources.isNotEmpty() || chapterLanguages.isNotEmpty())) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (mangaSources.isNotEmpty()) {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    items(mangaSources, key = { it.key }) { src ->
                                        val selected = src.key == selectedMangaSourceKey
                                        ApertureChip(
                                            label = "${src.displayName} · ${src.chapterCount} ch",
                                            selected = selected,
                                            onClick = { onSelectMangaSource(src.key) },
                                        )
                                    }
                                }
                            }
                            if (chapterLanguages.isNotEmpty()) {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    item(key = "lang_all") {
                                        ApertureChip(
                                            label = "All Languages",
                                            selected = selectedChapterLanguage.equals("all", ignoreCase = true),
                                            onClick = { onSelectChapterLanguage("all") },
                                        )
                                    }
                                    items(chapterLanguages, key = { "lang_$it" }) { code ->
                                        val display = RememberedReadingMatcher.displayLanguage(code)
                                        ApertureChip(
                                            label = display,
                                            selected = selectedChapterLanguage.equals(code, ignoreCase = true),
                                            onClick = { onSelectChapterLanguage(code) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = isEpisodeSearchOpen) {
                        val searchShape = RoundedCornerShape(18.dp)
                        OutlinedTextField(
                            value = episodeSearchQuery,
                            onValueChange = { episodeSearchQuery = it },
                            placeholder = {
                                Text(
                                    text = if (isMangaItem) {
                                        "Search chapter # or title (e.g. 12)"
                                    } else {
                                        "Search ep #, s2e5, or title"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ApertureColors.TextTertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = ApertureColors.TextSecondary,
                                )
                            },
                            trailingIcon = {
                                if (episodeSearchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { episodeSearchQuery = "" },
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                            .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                                            .testTag("addon_episode_search_clear"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Clear,
                                            contentDescription = "Clear $unitSingular search",
                                            tint = ApertureColors.TextSecondary,
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    val targetEp = parsedSearch.exactEpisode
                                        ?: parsedSearch.filteredEpisodes.firstOrNull()
                                    if (targetEp != null && !isResolvingPlayback) {
                                        keyboard?.hide()
                                        onPlayEpisode(targetEp)
                                    } else {
                                        keyboard?.hide()
                                    }
                                },
                            ),
                            shape = searchShape,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = ApertureColors.CharcoalElevated.copy(alpha = 0.85f),
                                unfocusedContainerColor = ApertureColors.Charcoal.copy(alpha = 0.72f),
                                focusedBorderColor = ApertureColors.AccentWhite.copy(alpha = 0.48f),
                                unfocusedBorderColor = ApertureColors.GlassBorder,
                                focusedTextColor = ApertureColors.TextPrimary,
                                unfocusedTextColor = ApertureColors.TextPrimary,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("addon_episode_search_input"),
                        )
                    }

                    if (availableSeasonNums.size > 1) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(bottom = 4.dp),
                        ) {
                            items(availableSeasonNums, key = { "season_$it" }) { seasonNum ->
                                ApertureChip(
                                    label = if (seasonNum == 0) "Specials" else "Season $seasonNum",
                                    selected = seasonNum == selectedSeason,
                                    onClick = { onSelectSeason(seasonNum) },
                                    modifier = Modifier.testTag("addon_detail_season_$seasonNum"),
                                )
                            }
                        }
                    }

                    if (isSearching && displayedEpisodes.isEmpty()) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                        ) {
                            Text(
                                text = if (availableSeasonNums.size > 1) {
                                    val seasonLabel = if (selectedSeason == 0) "Specials" else "Season $selectedSeason"
                                    "No $unitPlural matching \"$episodeSearchQuery\" in $seasonLabel."
                                } else {
                                    "No $unitPlural matching \"$episodeSearchQuery\"."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = ApertureColors.TextSecondary,
                            )
                            if (otherSeasonMatches.isNotEmpty()) {
                                Text(
                                    text = "Found in other seasons:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ApertureColors.TextTertiary,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    otherSeasonMatches.forEach { (sNum, count) ->
                                        ApertureChip(
                                            label = (if (sNum == 0) "Specials" else "Season $sNum") + " ($count)",
                                            selected = false,
                                            onClick = { onSelectSeason(sNum) },
                                            modifier = Modifier.testTag("addon_episode_search_season_jump_$sNum"),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            val seasonProgressByEp = buildMap {
                for (p in episodeProgressList) {
                    if ((p.season == selectedSeason || (!isSeries && p.season <= 1)) && !containsKey(p.episode)) {
                        put(p.episode, p)
                    }
                }
            }
            if (isTv) {
                item(key = "addon_episodes_tv_row", contentType = "tv_episode_row") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("addon_episodes_tv_row"),
                    ) {
                        items(
                            items = matchingEpisodes,
                            key = { "tv_ep_${selectedSeason}_$it" },
                            contentType = { "tv_episode_card" },
                        ) { epNum ->
                            val stremioEp = stremioByEp[epNum]
                            val jsEp = jsByEp[epNum]
                            val epMeta = activeSeasonMetaMap[epNum]
                            val epProgress = seasonProgressByEp[epNum]
                            val epImageUrl = epMeta?.thumbnailUrl?.ifBlank { null }
                                ?: stremioEp?.thumbnail?.ifBlank { null }
                                ?: backdrop.ifBlank { poster }
                            val epTitle = epMeta?.title?.takeIf { it.isNotBlank() && !it.equals("Episode $epNum", true) }
                                ?: stremioEp?.title?.takeIf { it.isNotBlank() && !it.equals("Episode $epNum", true) }
                                ?: jsEp?.title?.takeIf { it.isNotBlank() && !it.equals("Episode $epNum", true) }
                                ?: if (isMangaItem) "Chapter $epNum" else "Episode $epNum"
                            TvEpisodeCard(
                                seasonNumber = if (isSeries) selectedSeason else -1,
                                episodeNumber = epNum,
                                episodeName = epTitle,
                                thumbnailUrl = epImageUrl,
                                progress = epProgress?.takeIf { it.durationMs > 0 }?.let { it.positionMs.toFloat() / it.durationMs } ?: 0f,
                                watched = epProgress?.completed == true,
                                current = epNum == selectedEpisode && !isMangaItem,
                                enabled = !isResolvingPlayback,
                                isChapter = isMangaItem,
                                onClick = {
                                    onSelectEpisode(epNum)
                                    onPlayEpisode(epNum)
                                },
                                modifier = Modifier.testTag("addon_episode_$epNum"),
                            )
                        }
                    }
                }
            } else {
            items(displayedEpisodes, key = { "episode_${selectedSeason}_$it" }) { epNum ->
                val stremioEp = stremioByEp[epNum]
                val jsEp = jsByEp[epNum]
                val epMeta = activeSeasonMetaMap[epNum]
                val epProgress = seasonProgressByEp[epNum]
                val isEpSelected = epNum == selectedEpisode
                val isEpDownloaded = epNum in downloadedEpisodes
                val isEpResolving = isResolvingPlayback && resolvingEpisode == epNum

                val epImageUrl = epMeta?.thumbnailUrl?.ifBlank { null }
                    ?: stremioEp?.thumbnail?.ifBlank { null }
                    ?: backdrop.ifBlank { poster }
                val epTitle = epMeta?.title?.takeIf { it.isNotBlank() && !it.equals("Episode $epNum", true) }
                    ?: stremioEp?.title?.takeIf { it.isNotBlank() && !it.equals("Episode $epNum", true) }
                    ?: jsEp?.title?.takeIf { it.isNotBlank() && !it.equals("Episode $epNum", true) }
                    ?: "Episode $epNum"
                val durationMinutes = (epMeta?.durationMinutes ?: 0).takeIf { it > 0 }
                    ?: (stremioEp?.durationMinutes ?: 0).takeIf { it > 0 }
                    ?: (aniListMeta?.durationMinutes ?: 0)
                val durationText = formatAddonEpisodeDuration(durationMinutes)
                val releaseDateText = formatAddonReleaseDate(
                    epMeta?.airDate?.ifBlank { stremioEp?.released.orEmpty() }
                        ?: stremioEp?.released.orEmpty(),
                )
                val ratingText = epMeta?.rating?.ifBlank { stremioEp?.rating.orEmpty() }
                    ?: stremioEp?.rating.orEmpty()
                val overviewText = epMeta?.overview?.ifBlank { stremioEp?.overview.orEmpty() }
                    ?: stremioEp?.overview.orEmpty()
                EpisodeRow(
                    state = EpisodeRowState(
                        number = epNum,
                        title = when {
                            isMangaItem -> "Chapter $epNum"
                            epTitle == "Episode $epNum" -> epTitle
                            else -> "$epNum. $epTitle"
                        },
                        thumbnailUrl = epImageUrl,
                        facts = listOf(
                            durationText.orEmpty(),
                            releaseDateText.orEmpty(),
                            if (ratingText.isBlank()) "" else "★ $ratingText",
                            when {
                                epMeta?.isFiller == true -> "Filler"
                                epMeta?.isRecap == true -> "Recap"
                                else -> ""
                            },
                        ),
                        overview = overviewText,
                        progress = epProgress?.takeIf { it.durationMs > 0 }?.let { it.positionMs.toFloat() / it.durationMs } ?: 0f,
                        watched = epProgress?.completed == true,
                        downloaded = isEpDownloaded,
                        busy = isEpResolving,
                        current = isEpSelected && !isMangaItem,
                    ),
                    enabled = !isResolvingPlayback,
                    onPlay = {
                        onSelectEpisode(epNum)
                        onPlayEpisode(epNum)
                    },
                    onSetWatched = { watched, includeEarlier ->
                        onSetEpisodesWatched(if (includeEarlier) episodeNumbers.filter { it <= epNum } else listOf(epNum), watched)
                    },
                    onSources = { onOpenSourcesForEpisode(epNum) }.takeIf { !isMangaItem },
                    onDownload = { onDownloadEpisode(epNum) }.takeIf { !isMangaItem },
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .testTag("addon_episode_$epNum"),
                )
            }

            if (!isTv && matchingEpisodes.size > pageLimit) {
                item(key = "addon_episodes_toggle") {
                OutlinedButton(
                    onClick = { showAllEpisodes = !showAllEpisodes },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ApertureColors.GlassBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = ApertureColors.Charcoal,
                        contentColor = ApertureColors.TextPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                        .defaultMinSize(minHeight = 48.dp)
                        .apertureFocusRing(shape = RoundedCornerShape(14.dp))
                        .testTag("addon_episodes_toggle_all"),
                ) {
                    Text(
                        text = if (showAllEpisodes) {
                            "Show fewer $unitPlural"
                        } else if (isSearching) {
                            "Show all ${matchingEpisodes.size} matches"
                        } else {
                            "Show all (${matchingEpisodes.size})"
                        },
                        fontWeight = FontWeight.Medium,
                    )
                }
                }
            }
            }
        }

        if (!isTv && uniqueCast.isNotEmpty()) {
            item(key = "addon_detail_cast") { CastRow(uniqueCast, Modifier.padding(top = 18.dp)) }
        }

        val related = aniListMeta?.related.orEmpty()
        if (related.isNotEmpty()) {
            adaptiveMediaSection(
                keyPrefix = "addon_detail_related",
                title = "More like this",
                items = related,
                columns = gridColumns,
                onItemClick = onOpenRelated,
                isTv = isTv,
            )
        }
    }
    }
    StatusBarScrim(listState, Modifier.align(Alignment.TopCenter), hazeState = statusBarHazeState)
    }

    if (showInfoDialog) {
        val providerStatus = when {
            isLoadingDetail || matchStatus == AddonMatchStatus.RESOLVING -> "Checking $shortAddonName…"
            matchStatus == AddonMatchStatus.MATCHED -> "Ready to play from $shortAddonName"
            isMangaItem -> "Add a manga extension in Settings to read chapters"
            else -> "Source addon: $addonName"
        }
        DetailInfoDialog(
            title = title,
            subtitle = aniListMeta?.romajiTitle.orEmpty(),
            providerLabel = shortAddonName.ifBlank { addonName },
            providerDetail = providerStatus,
            rating = ratingLabel,
            facts = detailFacts,
            genres = genres,
            description = description,
            cast = uniqueCast,
            onDismiss = { showInfoDialog = false },
        )
    }

    if (showDownloadSheet) {
        val sheetSeasons = remember(seasons, stremioSeasons, totalEpisodes, isSeries) {
            when {
                seasons.isNotEmpty() -> seasons
                stremioSeasons.isNotEmpty() -> stremioSeasons.map { (s, eps) ->
                    SeasonInfo(
                        seasonNumber = s,
                        totalEpisodes = eps.size.coerceAtLeast(1),
                        resolutions = emptyList(),
                    )
                }
                isSeries -> listOf(
                    SeasonInfo(
                        seasonNumber = selectedSeason.coerceAtLeast(1),
                        totalEpisodes = totalEpisodes.coerceAtLeast(1),
                        resolutions = emptyList(),
                    ),
                )
                else -> emptyList()
            }
        }
        val downloadDetail = remember(
            item,
            title,
            poster,
            backdrop,
            genres,
            yearOrSeason,
            ratingLabel,
            description,
            heroRuntimeMinutes,
            contentRatingLabel,
            sheetSeasons,
            uniqueCast,
            dubs,
            aniListMeta,
        ) {
            MediaDetail(
                item = item.copy(
                    title = title,
                    posterUrl = poster,
                    backdropUrl = backdrop,
                    genres = genres,
                    releaseYear = yearOrSeason,
                    rating = ratingLabel,
                    description = description,
                    durationSeconds = heroRuntimeMinutes * 60,
                ),
                originalTitle = aniListMeta?.romajiTitle.orEmpty(),
                contentRating = contentRatingLabel,
                totalSeasons = sheetSeasons.size,
                seasons = sheetSeasons,
                cast = uniqueCast,
                dubs = dubs,
            )
        }
        DownloadOptionsSheet(
            detail = downloadDetail,
            state = downloadSheetState,
            existingDownloads = subjectDownloads,
            onDismiss = onDismissDownloadSheet,
            onChangeSelection = onChangeDownloadSelection,
            onConfirmDownload = onConfirmDownload,
        )
    }

    if (showSourcesSheet) {
        ModalBottomSheet(
            onDismissRequest = onDismissSourcesSheet,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(
                topStart = if (isExpressive) 28.dp else 20.dp,
                topEnd = if (isExpressive) 28.dp else 20.dp,
            ),
            containerColor = if (isExpressive) ApertureColors.ExpressiveContainer else ApertureColors.SurfaceDark,
            contentColor = ApertureColors.TextPrimary,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(top = 12.dp),
            ) {
                Text(
                    text = if (isSingleVideoItem) "Available Sources" else "Sources • S$selectedSeason E$sourcesSheetEpisode",
                    style = MaterialTheme.typography.titleLarge,
                    color = ApertureColors.TextPrimary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (isResolvingSources) {
                        GlassPanel(shape = RoundedCornerShape(16.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                ApertureLoadingIndicator(
                                    size = 26.dp,
                                    contained = true,
                                    color = ApertureColors.AccentWhite,
                                    strokeWidth = 2.dp,
                                )
                                Text(
                                    text = "Checking installed providers for streams…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ApertureColors.TextSecondary,
                                )
                            }
                        }
                    }
                    if (!isResolvingSources && !sourcesError.isNullOrBlank()) {
                        Text(
                            text = sourcesError,
                            style = MaterialTheme.typography.bodySmall,
                            color = ApertureColors.ErrorRed,
                        )
                    }
                    availableSourceResults.filter { !isResolvingSources || it.streams.isNotEmpty() }.forEach { res ->
                        Text(
                            text = res.providerName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = ApertureColors.TextSecondary,
                        )
                        if (res.streams.isEmpty() && !res.error.isNullOrBlank()) {
                            Text(
                                text = res.error,
                                style = MaterialTheme.typography.labelSmall,
                                color = ApertureColors.TextTertiary,
                            )
                        }
                        res.streams.forEach { stream ->
                            GlassPanel(
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .apertureFocusRing(shape = RoundedCornerShape(12.dp), borderWidth = 2.dp)
                                    .clickable { onPlaySourceStream(stream) },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${stream.qualityLabel} • ${stream.format}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = ApertureColors.TextPrimary,
                                        )
                                        val sizeLabel = formatStreamSize(stream.sizeBytes)
                                        val detailLine = listOfNotNull(
                                            sizeLabel.takeIf { it.isNotBlank() },
                                            stream.codec.takeIf { it.isNotBlank() },
                                        ).joinToString(" • ")
                                        if (detailLine.isNotBlank()) {
                                            Text(
                                                text = detailLine,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ApertureColors.TextTertiary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Play source",
                                        tint = ApertureColors.AccentWhite,
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }
}

private fun formatStreamSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    if (gb >= 1.0) return String.format(java.util.Locale.US, "%.2f GB", gb)
    val mb = bytes / (1024.0 * 1024.0)
    if (mb >= 1.0) return String.format(java.util.Locale.US, "%.0f MB", mb)
    return ""
}

private fun formatAddonEpisodeDuration(minutes: Int): String? {
    if (minutes <= 0) return null
    val hrs = minutes / 60
    val rem = minutes % 60
    return if (hrs > 0) "${hrs}h ${rem}m" else "${minutes}m"
}

private val ADDON_DISPLAY_DATE_FORMATTER: java.time.format.DateTimeFormatter =
    java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

private fun formatAddonReleaseDate(raw: String): String? {
    val clean = raw.trim().take(10)
    if (clean.isBlank()) return null
    return runCatching {
        java.time.LocalDate.parse(clean).format(ADDON_DISPLAY_DATE_FORMATTER)
    }.getOrDefault(clean)
}

/** The episode after the last finished one in this season, if there is one. */
internal fun nextUnwatchedEpisode(latest: WatchProgressEntity?, season: Int, episodes: List<Int>): Int? {
    if (latest?.completed != true || latest.season != season) return null
    return episodes.filter { it > latest.episode }.minOrNull()
}
