package com.aperture.app.ui.screens.addon

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.aperture.app.data.addon.AddonSeriesDetail
import com.aperture.app.data.addon.AniListMediaMeta
import com.aperture.app.data.addon.AniListMediaType
import com.aperture.app.data.addon.JsMediaDetail
import com.aperture.app.data.addon.StremioEpisodeItem
import com.aperture.app.data.addon.StremioMetaDetail
import com.aperture.app.data.local.DownloadEntity
import com.aperture.app.data.local.LibraryItemEntity
import com.aperture.app.data.local.WatchProgressEntity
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
import com.aperture.app.ui.components.ApertureLoadingIndicator
import com.aperture.app.ui.components.GlassPanel
import com.aperture.app.ui.components.LocalUiStyle
import com.aperture.app.ui.components.LocalUseGlassUi
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.components.aperturePressScale
import com.aperture.app.ui.screens.details.DownloadOptionsSheet
import com.aperture.app.ui.screens.details.DownloadOptionsSheetState
import com.aperture.app.ui.screens.player.DEFAULT_EMBED_QUALITIES
import com.aperture.app.ui.screens.player.formatLanguageLabel
import com.aperture.app.ui.screens.player.formatQualityLabel
import com.aperture.app.ui.theme.ApertureColors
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
    onPlayEpisode: (Int) -> Unit,
    onPlaySeasonEpisode: ((season: Int, episode: Int) -> Unit)? = null,
    onBack: () -> Unit,
    bottomContentPadding: Dp = 44.dp,
) {
    BackHandler(onBack = onBack)
    var synopsisExpanded by remember(item.id) { mutableStateOf(false) }
    var showAllEpisodes by remember(item.id, selectedSeason) { mutableStateOf(false) }
    var isEpisodeSearchOpen by remember(item.id) { mutableStateOf(false) }
    var episodeSearchQuery by remember(item.id) { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    val useGlassUi = LocalUseGlassUi.current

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
    val studioLabel = aniListMeta?.studios?.firstOrNull().orEmpty()
    val uniqueCast = remember(cast) { cast.deduplicatedByName() }

    val availableLanguages = detail?.availableLanguages?.takeIf { it.isNotEmpty() }
        ?: listOf("sub", "dub")
    val availableQualities = detail?.availableQualities?.takeIf { it.isNotEmpty() }
        ?: DEFAULT_EMBED_QUALITIES

    val shortAddonName = addonName.substringBefore(' ').ifBlank { addonName }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ApertureColors.PureBlack),
        contentPadding = PaddingValues(bottom = bottomContentPadding),
    ) {
        item(key = "addon_detail_hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(352.dp),
            ) {
                if (backdrop.isNotBlank()) {
                    AsyncImage(
                        model = backdrop,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.62f),
                                0.42f to Color.Transparent,
                                0.78f to Color.Black.copy(alpha = 0.84f),
                                1.0f to ApertureColors.PureBlack,
                            ),
                        ),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("addon_detail_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = ApertureColors.AccentWhite,
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(end = 6.dp),
                    ) {
                        if (aniListMeta != null) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.Black.copy(alpha = 0.55f),
                                border = BorderStroke(0.75.dp, ApertureColors.GlassBorderSubtle),
                            ) {
                                Text(
                                    text = "AniList",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ApertureColors.TextSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.Black.copy(alpha = 0.55f),
                            border = BorderStroke(0.75.dp, ApertureColors.GlassBorder),
                        ) {
                            Text(
                                text = if (ecosystemLabel.isNotBlank() && !shortAddonName.equals(ecosystemLabel, ignoreCase = true)) {
                                    "$ecosystemLabel • $shortAddonName"
                                } else {
                                    shortAddonName
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = ApertureColors.TextPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Box(
                        modifier = Modifier
                            .width(106.dp)
                            .aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ApertureColors.CharcoalElevated)
                            .border(0.75.dp, ApertureColors.GlassBorderSubtle, RoundedCornerShape(14.dp)),
                    ) {
                        if (poster.isNotBlank()) {
                            AsyncImage(
                                model = poster,
                                contentDescription = title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = ApertureColors.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (aniListMeta?.romajiTitle?.isNotBlank() == true &&
                            !aniListMeta.romajiTitle.equals(title, ignoreCase = true)
                        ) {
                            Text(
                                text = aniListMeta.romajiTitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = ApertureColors.TextTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (yearOrSeason.isNotBlank()) MetaPill(yearOrSeason)
                            if (ratingLabel.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = ApertureColors.CharcoalElevated,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Star,
                                            contentDescription = null,
                                            tint = Color(0xFFFBBF24),
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = ratingLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ApertureColors.TextPrimary,
                                        )
                                    }
                                }
                            }
                            if (formatLabel.isNotBlank()) MetaPill(formatLabel)
                            if (heroRuntimeLabel.isNotBlank()) MetaPill(heroRuntimeLabel)
                            if (contentRatingLabel.isNotBlank()) MetaPill(contentRatingLabel)
                            if (statusLabel.isNotBlank()) MetaPill(statusLabel)
                            if (!isSingleVideoItem) {
                                MetaPill(if (isMangaItem) "$totalEpisodes Ch" else "$totalEpisodes Ep")
                            }
                            if (isMangaItem && (aniListMeta?.volumes ?: 0) > 0) {
                                MetaPill("${aniListMeta!!.volumes} Vol")
                            }
                        }
                        if (studioLabel.isNotBlank()) {
                            Text(
                                text = studioLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = ApertureColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        item(key = "addon_detail_actions") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val playInteraction = remember { MutableInteractionSource() }
                val primaryCtaShape = if (isExpressive) CircleShape else RoundedCornerShape(14.dp)
                val secondaryActionShape = if (isExpressive) CircleShape else RoundedCornerShape(12.dp)
                val iconActionShape = RoundedCornerShape(if (isExpressive) 18.dp else 14.dp)
                val iconActionContainer = if (isExpressive) ApertureColors.SecondaryContainer else ApertureColors.CharcoalElevated
                val secondaryContainerColor = if (isExpressive) ApertureColors.SecondaryContainer else if (useGlassUi) ApertureColors.GlassSurface else ApertureColors.Charcoal
                val secondaryContentColor = if (isExpressive) ApertureColors.OnSecondaryContainer else ApertureColors.TextPrimary

                val resumeEntry = latestProgress?.takeIf { !it.completed && it.positionMs > 5000L }
                val targetSeason = resumeEntry?.takeIf { it.season > 0 }?.season ?: selectedSeason
                val targetEpisode = resumeEntry?.takeIf { it.episode > 0 }?.episode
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
                    isMangaItem && resumeEntry != null -> "Continue Ch $targetEpisode"
                    isMangaItem -> if (totalEpisodes > 1) "Read Ch $targetEpisode" else "Read Now"
                    isSportsItem && !isSeries && item.cornerBadge.equals("LIVE", true) -> "Watch Live"
                    isSportsItem && !isSeries && item.cornerBadge.equals("HIGHLIGHT", true) -> "Play Highlight"
                    isSportsItem && !isSeries && item.cornerBadge.equals("REPLAY", true) -> "Watch Replay"
                    isSportsItem && !isSeries -> "Watch Now"
                    resumeEntry != null -> if (isSeries) "Continue S$targetSeason E$targetEpisode" else "Continue Watching"
                    isSeries -> "Play S$selectedSeason E$targetEpisode"
                    else -> "Play Now"
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = {
                            val playFn = onPlaySeasonEpisode
                            if (playFn != null) {
                                playFn(targetSeason, targetEpisode)
                            } else {
                                onPlayEpisode(targetEpisode)
                            }
                        },
                        interactionSource = playInteraction,
                        enabled = !isResolvingPlayback,
                        shape = primaryCtaShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ApertureColors.AccentWhite,
                            contentColor = ApertureColors.OnAccent,
                            disabledContainerColor = ApertureColors.AccentWhite.copy(alpha = 0.72f),
                            disabledContentColor = ApertureColors.OnAccent,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 50.dp)
                            .aperturePressScale(playInteraction)
                            .apertureFocusRing(shape = primaryCtaShape)
                            .testTag("addon_detail_play_button"),
                    ) {
                        if (isResolvingPlayback) {
                            ApertureLoadingIndicator(
                                size = 18.dp,
                                color = ApertureColors.OnAccent,
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.size(8.dp))
                            Text(
                                text = if (resolvingEpisode > 0 && !isSingleVideoItem) {
                                    "Opening Ep $resolvingEpisode..."
                                } else {
                                    "Resolving streams..."
                                },
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.size(6.dp))
                            Text(
                                text = playLabel,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    val targetEpDownloaded = targetEpisode in downloadedEpisodes
                    OutlinedButton(
                        onClick = {
                            onOpenDownloadSheet(
                                if (isSeries) targetSeason else 0,
                                if (isSeries) targetEpisode else 0,
                            )
                        },
                        enabled = !isResolvingPlayback,
                        shape = iconActionShape,
                        border = BorderStroke(
                            1.dp,
                            if (targetEpDownloaded) Color(0xFF4ADE80).copy(alpha = 0.6f) else ApertureColors.GlassBorder,
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = iconActionContainer,
                            contentColor = when {
                                targetEpDownloaded -> Color(0xFF4ADE80)
                                isExpressive -> ApertureColors.OnSecondaryContainer
                                else -> ApertureColors.AccentWhite
                            },
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier
                            .defaultMinSize(minWidth = 52.dp, minHeight = 50.dp)
                            .apertureFocusRing(shape = iconActionShape)
                            .testTag("addon_detail_download_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Download",
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                if (!targetEpisodeTitle.isNullOrBlank()) {
                    Text(
                        text = "S$targetSeason E$targetEpisode • $targetEpisodeTitle",
                        style = MaterialTheme.typography.bodySmall,
                        color = ApertureColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(horizontal = 2.dp)
                            .testTag("addon_detail_target_episode_title"),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val inWatchlist = libraryEntry?.inWatchlist == true
                    val isFav = libraryEntry?.isFavorite == true

                    OutlinedButton(
                        onClick = onToggleWatchlist,
                        shape = secondaryActionShape,
                        border = BorderStroke(1.dp, ApertureColors.GlassBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = secondaryContainerColor,
                            contentColor = secondaryContentColor,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .apertureFocusRing(shape = secondaryActionShape)
                            .testTag("addon_detail_watchlist_button"),
                    ) {
                        Icon(
                            imageVector = if (inWatchlist) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (inWatchlist) "Saved" else "Watchlist", maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = onToggleFavorite,
                        shape = secondaryActionShape,
                        border = BorderStroke(1.dp, ApertureColors.GlassBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = secondaryContainerColor,
                            contentColor = secondaryContentColor,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .apertureFocusRing(shape = secondaryActionShape)
                            .testTag("addon_detail_favorite_button"),
                    ) {
                        Icon(
                            imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = null,
                            tint = if (isFav) ApertureColors.ErrorRed else secondaryContentColor,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isFav) "Favorited" else "Favorite", maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = {
                            val srcFn = onOpenSourcesForSeasonEpisode
                            if (srcFn != null) {
                                srcFn(selectedSeason, selectedEpisode)
                            } else {
                                onOpenSourcesForEpisode(selectedEpisode)
                            }
                        },
                        shape = secondaryActionShape,
                        border = BorderStroke(1.dp, ApertureColors.GlassBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = secondaryContainerColor,
                            contentColor = secondaryContentColor,
                        ),
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .apertureFocusRing(shape = secondaryActionShape)
                            .testTag("addon_detail_sources_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Dns,
                            contentDescription = "Sources",
                            modifier = Modifier.size(18.dp),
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

                // Playback source status row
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
                                text = "Syncing episode details with $shortAddonName...",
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
                                text = "Plays in Aperture Player • Matched with $shortAddonName",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFD1FAE5),
                            )
                        }
                        else -> {
                            Text(
                                text = if (isMangaItem) {
                                    "AniList Manga • Connect a Keiyoushi / Aniyomi extension for chapters"
                                } else {
                                    "Plays in Aperture Player"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = ApertureColors.TextTertiary,
                            )
                        }
                    }
                }

                // Language & Quality pickers in a clean glass card (shown for anime/multi-dub video addons)
                if (!isStremioAddon && !isMangaItem) {
                    GlassPanel(shape = RoundedCornerShape(16.dp)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Language",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ApertureColors.TextSecondary,
                                    modifier = Modifier.width(66.dp),
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(availableLanguages, key = { "lang_$it" }) { code ->
                                        val selected = preferredLanguage == code
                                        val chipShape = if (isExpressive) CircleShape else RoundedCornerShape(8.dp)
                                        FilterChip(
                                            selected = selected,
                                            onClick = { onSelectLanguage(code) },
                                            label = { Text(formatLanguageLabel(code)) },
                                            shape = chipShape,
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = ApertureColors.AccentWhite,
                                                selectedLabelColor = ApertureColors.OnAccent,
                                                containerColor = if (isExpressive) ApertureColors.ExpressiveSurface else ApertureColors.Charcoal,
                                                labelColor = ApertureColors.TextSecondary,
                                            ),
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 48.dp)
                                                .apertureFocusRing(shape = chipShape, borderWidth = 2.dp)
                                                .testTag("addon_detail_lang_$code"),
                                        )
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Quality",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ApertureColors.TextSecondary,
                                    modifier = Modifier.width(66.dp),
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(availableQualities, key = { "qual_$it" }) { q ->
                                        val selected = preferredQuality == q
                                        val chipShape = if (isExpressive) CircleShape else RoundedCornerShape(8.dp)
                                        FilterChip(
                                            selected = selected,
                                            onClick = { onSelectQuality(q) },
                                            label = { Text(formatQualityLabel(q)) },
                                            shape = chipShape,
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = ApertureColors.AccentWhite,
                                                selectedLabelColor = ApertureColors.OnAccent,
                                                containerColor = if (isExpressive) ApertureColors.ExpressiveSurface else ApertureColors.Charcoal,
                                                labelColor = ApertureColors.TextSecondary,
                                            ),
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 48.dp)
                                                .apertureFocusRing(shape = chipShape, borderWidth = 2.dp)
                                                .testTag("addon_detail_quality_$q"),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (genres.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        genres.forEach { genre ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = ApertureColors.Charcoal,
                                border = BorderStroke(0.75.dp, ApertureColors.GlassBorderSubtle),
                            ) {
                                Text(
                                    text = genre,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ApertureColors.TextSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }

                if (description.isNotBlank()) {
                    GlassPanel(
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { synopsisExpanded = !synopsisExpanded }
                            .testTag("addon_detail_synopsis"),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = ApertureColors.TextSecondary,
                                maxLines = if (synopsisExpanded) Int.MAX_VALUE else 4,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (description.length > 180) {
                                Text(
                                    text = if (synopsisExpanded) "Show less" else "Read more",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ApertureColors.AccentWhite,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!isSingleVideoItem) {
            item(key = "addon_detail_episodes") {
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

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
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
                                    availableSeasonNums.size > 1 -> "Seasons & Episodes"
                                    else -> "Episodes"
                                },
                                style = MaterialTheme.typography.titleLarge,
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
                                val selected = seasonNum == selectedSeason
                                val chipShape = if (isExpressive) CircleShape else RoundedCornerShape(8.dp)
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectSeason(seasonNum) },
                                    label = { Text(if (seasonNum == 0) "Specials" else "Season $seasonNum") },
                                    shape = chipShape,
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ApertureColors.AccentWhite,
                                        selectedLabelColor = ApertureColors.OnAccent,
                                        containerColor = if (isExpressive) ApertureColors.ExpressiveSurface else ApertureColors.Charcoal,
                                        labelColor = ApertureColors.TextSecondary,
                                    ),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .apertureFocusRing(shape = chipShape, borderWidth = 2.dp)
                                        .testTag("addon_detail_season_$seasonNum"),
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
                                        val chipShape = if (isExpressive) CircleShape else RoundedCornerShape(8.dp)
                                        FilterChip(
                                            selected = false,
                                            onClick = { onSelectSeason(sNum) },
                                            label = {
                                                val sLabel = if (sNum == 0) "Specials" else "Season $sNum"
                                                Text("$sLabel ($count)")
                                            },
                                            shape = chipShape,
                                            colors = FilterChipDefaults.filterChipColors(
                                                containerColor = if (isExpressive) ApertureColors.ExpressiveSurface else ApertureColors.Charcoal,
                                                labelColor = ApertureColors.AccentWhite,
                                            ),
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 48.dp)
                                                .apertureFocusRing(shape = chipShape, borderWidth = 2.dp)
                                                .testTag("addon_episode_search_season_jump_$sNum"),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    displayedEpisodes.forEach { epNum ->
                        val stremioEp = stremioByEp[epNum]
                        val jsEp = jsByEp[epNum]
                        val epMeta = activeSeasonMetaMap[epNum]
                        val epProgress = episodeProgressList.firstOrNull {
                            (it.season == selectedSeason || (!isSeries && it.season <= 1)) && it.episode == epNum
                        }
                        val isEpSelected = epNum == selectedEpisode
                        val isEpDownloaded = epNum in downloadedEpisodes
                        val isEpDownloading = downloadingEpisode == epNum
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

                        val epCardShape = RoundedCornerShape(if (isExpressive) 22.dp else 18.dp)
                        GlassPanel(
                            shape = epCardShape,
                            backgroundColor = if (isEpSelected) Color(0xA61A1C24) else Color.Unspecified,
                            borderColor = if (isEpSelected) ApertureColors.AccentWhite.copy(alpha = 0.72f) else Color.Unspecified,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(epCardShape)
                                .apertureFocusRing(shape = epCardShape, borderWidth = 2.dp)
                                .clickable(enabled = !isResolvingPlayback) {
                                    onSelectEpisode(epNum)
                                    onPlayEpisode(epNum)
                                }
                                .testTag("addon_episode_$epNum"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                // Episode picture (16:9) with EP # & duration badges
                                Box(
                                    modifier = Modifier
                                        .width(136.dp)
                                        .aspectRatio(16f / 9f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(ApertureColors.CharcoalElevated),
                                ) {
                                    if (epImageUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = epImageUrl,
                                            contentDescription = "Episode $epNum thumbnail",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    0f to Color.Black.copy(alpha = 0.15f),
                                                    0.55f to Color.Black.copy(alpha = 0.25f),
                                                    1f to Color.Black.copy(alpha = 0.78f),
                                                ),
                                            ),
                                    )
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.56f))
                                            .border(0.75.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                                    ) {
                                        if (isEpResolving) {
                                            ApertureLoadingIndicator(
                                                size = 18.dp,
                                                color = ApertureColors.AccentWhite,
                                                strokeWidth = 2.dp,
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = null,
                                                tint = ApertureColors.AccentWhite,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = Color(0xA60D0E12),
                                        border = BorderStroke(0.65.dp, Color.White.copy(alpha = 0.28f)),
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(5.dp),
                                    ) {
                                        Text(
                                            text = if (isMangaItem) "CH $epNum" else "EP $epNum",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = ApertureColors.TextPrimary,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                        )
                                    }
                                    if (durationText != null) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = Color(0xA60D0E12),
                                            border = BorderStroke(0.65.dp, Color.White.copy(alpha = 0.22f)),
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(5.dp),
                                        ) {
                                            Text(
                                                text = durationText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ApertureColors.TextPrimary,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }

                                // Rich metadata column + quick actions
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = when {
                                            isMangaItem -> "Chapter $epNum"
                                            epTitle == "Episode $epNum" -> "Episode $epNum"
                                            else -> "$epNum. $epTitle"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ApertureColors.TextPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        if (!releaseDateText.isNullOrBlank()) {
                                            Text(
                                                text = releaseDateText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ApertureColors.TextSecondary,
                                            )
                                        }
                                        if (ratingText.isNotBlank()) {
                                            Text(
                                                text = "★ $ratingText",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFFFBBF24),
                                            )
                                        }
                                        if (epMeta?.isFiller == true) {
                                            MiniBadge("Filler")
                                        }
                                        if (epMeta?.isRecap == true) {
                                            MiniBadge("Recap")
                                        }
                                        if (isEpDownloaded) {
                                            MiniBadge("Saved", highlight = Color(0xFF4ADE80))
                                        }
                                        val statusText = when {
                                            epProgress == null -> "Not started"
                                            epProgress.completed -> "Watched"
                                            else -> "In progress"
                                        }
                                        Text(
                                            text = statusText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (epProgress?.completed == true) Color(0xFF4ADE80) else ApertureColors.TextTertiary,
                                        )
                                    }

                                    if (overviewText.isNotBlank()) {
                                        Text(
                                            text = overviewText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ApertureColors.TextTertiary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    } else if (isEpResolving) {
                                        Text(
                                            text = "Opening in Aperture Player...",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ApertureColors.TextSecondary,
                                        )
                                    }
                                }

                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    IconButton(
                                        onClick = { onOpenSourcesForEpisode(epNum) },
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                            .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                                            .testTag("addon_episode_sources_$epNum"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Dns,
                                            contentDescription = "Sources for Episode $epNum",
                                            tint = ApertureColors.TextSecondary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = { onOpenDownloadSheet(selectedSeason, epNum) },
                                        enabled = downloadingEpisode == 0,
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                            .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                                            .testTag("addon_episode_download_$epNum"),
                                    ) {
                                        when {
                                            isEpDownloading -> ApertureLoadingIndicator(
                                                size = 18.dp,
                                                color = ApertureColors.AccentWhite,
                                                strokeWidth = 2.dp,
                                            )
                                            isEpDownloaded -> Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = "Episode $epNum downloaded",
                                                tint = Color(0xFF4ADE80),
                                                modifier = Modifier.size(18.dp),
                                            )
                                            else -> Icon(
                                                imageVector = Icons.Rounded.Download,
                                                contentDescription = "Download Episode $epNum",
                                                tint = ApertureColors.TextSecondary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (matchingEpisodes.size > pageLimit) {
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

        if (uniqueCast.isNotEmpty()) {
            item(key = "addon_detail_cast") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Cast & Crew",
                        style = MaterialTheme.typography.titleLarge,
                        color = ApertureColors.TextPrimary,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(
                            items = uniqueCast,
                            key = { idx, member -> "addon_cast_${idx}_${member.name.lowercase()}" },
                        ) { _, member ->
                            AddonCastCard(member)
                        }
                    }
                }
            }
        }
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
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = if (isSingleVideoItem) "Available Sources" else "Sources • S$selectedSeason E$sourcesSheetEpisode",
                    style = MaterialTheme.typography.titleLarge,
                    color = ApertureColors.TextPrimary,
                )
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
                                text = "Checking Stremio, Nuvio, CloudStream, Zangetsu & Aperture providers...",
                                style = MaterialTheme.typography.bodySmall,
                                color = ApertureColors.TextSecondary,
                            )
                        }
                    }
                }
                if (!sourcesError.isNullOrBlank()) {
                    Text(
                        text = sourcesError,
                        style = MaterialTheme.typography.bodySmall,
                        color = ApertureColors.ErrorRed,
                    )
                }
                availableSourceResults.forEach { res ->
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
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun AddonCastCard(member: CastMember) {
    Column(
        modifier = Modifier.width(86.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        AsyncImage(
            model = member.avatarUrl,
            contentDescription = member.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(ApertureColors.Charcoal)
                .border(0.75.dp, ApertureColors.GlassBorderSubtle, CircleShape),
        )
        Text(
            text = member.name,
            style = MaterialTheme.typography.labelMedium,
            color = ApertureColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (member.character.isNotBlank()) {
            Text(
                text = member.character,
                style = MaterialTheme.typography.labelSmall,
                color = ApertureColors.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MetaPill(label: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = Color(0x88161820),
        border = BorderStroke(0.65.dp, Color.White.copy(alpha = 0.22f)),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = ApertureColors.TextSecondary,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
        )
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

@Composable
private fun MiniBadge(
    label: String,
    highlight: Color? = null,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = (highlight ?: Color.White).copy(alpha = 0.14f),
        border = BorderStroke(0.6.dp, (highlight ?: Color.White).copy(alpha = 0.28f)),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = highlight ?: ApertureColors.TextSecondary,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
        )
    }
}

private fun formatAddonEpisodeDuration(minutes: Int): String? {
    if (minutes <= 0) return null
    val hrs = minutes / 60
    val rem = minutes % 60
    return if (hrs > 0) "${hrs}h ${rem}m" else "${minutes}m"
}

private fun formatAddonReleaseDate(raw: String): String? {
    val clean = raw.trim().take(10)
    if (clean.isBlank()) return null
    return runCatching {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val date = parser.parse(clean) ?: return@runCatching clean
        SimpleDateFormat("MMM d, yyyy", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(date)
    }.getOrDefault(clean)
}
