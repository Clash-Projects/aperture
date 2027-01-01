package com.aperture.app.ui.screens.details

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import com.aperture.app.ui.components.apertureContentEntrance
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.ButtonDefaults
import com.aperture.app.domain.model.ApertureUiStyle
import com.aperture.app.domain.model.ContentSafetyFilter
import com.aperture.app.domain.model.EpisodeQueryParser
import com.aperture.app.domain.model.SeasonInfo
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
import com.aperture.app.ui.components.ErrorStateView
import com.aperture.app.ui.components.ExpandableText
import com.aperture.app.ui.components.GlassPanel
import com.aperture.app.ui.components.LocalAllowNsfw
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.components.LocalPredictiveGesturesEnabled
import com.aperture.app.ui.components.LocalUiStyle
import com.aperture.app.ui.components.RoundIconButton
import com.aperture.app.ui.components.StatusBarScrim
import com.aperture.app.ui.components.TvEpisodeCard
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.components.shareTitle
import com.aperture.app.ui.screens.addon.nextUnwatchedEpisode
import com.aperture.app.ui.theme.ApertureColors
import com.aperture.app.ui.theme.ApertureMotion
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun DetailsScreen(
    onBack: () -> Unit,
    onLaunchPlayer: (PlaybackLaunchPayload) -> Unit,
    onFallbackToSearch: (String) -> Unit = {},
    viewModel: DetailsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val libraryEntry by viewModel.libraryEntry.collectAsStateWithLifecycle()
    val latestProgress by viewModel.latestProgress.collectAsStateWithLifecycle()
    val episodeProgressList by viewModel.episodeProgressList.collectAsStateWithLifecycle()
    val subjectDownloads by viewModel.subjectDownloads.collectAsStateWithLifecycle()
    val allowNsfw = LocalAllowNsfw.current
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.downloadMessage) {
        val message = state.downloadMessage
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearDownloadMessage()
        }
    }

    val context = LocalContext.current
    var hasRedirectedToSearch by rememberSaveable(viewModel.subjectId, viewModel.detailPath) {
        mutableStateOf(false)
    }
    val fallbackQuery = remember(viewModel.fallbackTitle, viewModel.detailPath) {
        deriveSearchQuery(viewModel.fallbackTitle, viewModel.detailPath)
    }

    val isTvRoot = LocalIsTv.current
    val predictiveGesturesEnabled = LocalPredictiveGesturesEnabled.current
    var isPredictiveDragging by remember { mutableStateOf(false) }
    var predictiveDragProgress by remember { mutableFloatStateOf(0f) }
    val effectiveBackProgress by animateFloatAsState(
        targetValue = if (isPredictiveDragging) predictiveDragProgress.coerceIn(0f, 1f) else 0f,
        animationSpec = if (isPredictiveDragging) snap() else ApertureMotion.spatialDefault(),
        label = "details_back_slide",
    )
    if (predictiveGesturesEnabled && !isTvRoot) {
        PredictiveBackHandler(enabled = true) { progress ->
            try {
                isPredictiveDragging = true
                progress.collect { backEvent ->
                    predictiveDragProgress = backEvent.progress.coerceIn(0f, 1f)
                }
                isPredictiveDragging = false
                predictiveDragProgress = 0f
                onBack()
            } catch (_: kotlinx.coroutines.CancellationException) {
                isPredictiveDragging = false
                predictiveDragProgress = 0f
            }
        }
    }

    val detailsScreenState = when {
        state.isLoading -> "loading"
        state.error != null && state.detail == null -> "error"
        state.detail != null && !allowNsfw && !ContentSafetyFilter.isSafe(state.detail!!) -> "blocked"
        state.detail != null -> "content"
        else -> "empty"
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = effectiveBackProgress.coerceIn(0f, 1f)
                if (p > 0.001f) {
                    translationX = size.width * p * 0.92f
                }
            }
            .background(ApertureColors.PureBlack),
    ) {
        AnimatedContent(
            targetState = detailsScreenState,
            transitionSpec = {
                (fadeIn(tween(240)) +
                    slideInVertically(ApertureMotion.spatialDefault()) { it / 16 } +
                    scaleIn(initialScale = 0.97f, animationSpec = ApertureMotion.spatialDefault())) togetherWith
                    fadeOut(tween(160))
            },
            label = "details_screen_state",
            modifier = Modifier.fillMaxSize(),
        ) { screenState ->
        when (screenState) {
            "loading" -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    RoundIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        label = "Back",
                        onClick = onBack,
                        modifier = Modifier
                            .statusBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (viewModel.fallbackTitle.isNotBlank()) {
                            Text(
                                text = viewModel.fallbackTitle,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = ApertureColors.TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        ApertureLoadingIndicator(
                            size = 46.dp,
                            contained = true,
                            color = ApertureColors.AccentWhite,
                        )
                        Text(
                            text = "Loading metadata…",
                            style = MaterialTheme.typography.bodySmall,
                            color = ApertureColors.TextTertiary,
                        )
                    }
                }
            }
            "error" -> {
                val errorText = state.error.orEmpty()
                val blockedBySafety = ContentSafetyFilter.isBlockedError(errorText)
                val shouldRedirect = !blockedBySafety && fallbackQuery.isNotBlank()

                if (shouldRedirect) {
                    LaunchedEffect(state.error, fallbackQuery) {
                        if (!hasRedirectedToSearch) {
                            hasRedirectedToSearch = true
                            onFallbackToSearch(fallbackQuery)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("details_redirecting_to_search"),
                    ) {
                        RoundIconButton(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            label = "Back",
                            onClick = onBack,
                            modifier = Modifier
                                .statusBarsPadding()
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .testTag("details_error_back_button"),
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ApertureLoadingIndicator(
                                size = 46.dp,
                                contained = true,
                                color = ApertureColors.AccentWhite,
                            )
                            Text(
                                text = "Metadata not found — opening Search for \"$fallbackQuery\"…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ApertureColors.TextSecondary,
                            )
                            OutlinedButton(
                                onClick = { onFallbackToSearch(fallbackQuery) },
                                shape = RoundedCornerShape(if (isExpressive) 50 else 12),
                                border = if (isExpressive) null else BorderStroke(1.dp, ApertureColors.GlassBorder),
                                colors = if (isExpressive) {
                                    ButtonDefaults.outlinedButtonColors(
                                        containerColor = ApertureColors.SecondaryContainer.copy(alpha = 0.88f),
                                        contentColor = ApertureColors.OnSecondaryContainer,
                                    )
                                } else {
                                    ButtonDefaults.outlinedButtonColors()
                                },
                                modifier = Modifier.testTag("details_open_search_button"),
                            ) {
                                Text(
                                    "Search \"$fallbackQuery\"",
                                    color = if (isExpressive) ApertureColors.OnSecondaryContainer else ApertureColors.TextPrimary,
                                )
                            }
                        }
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        ErrorStateView(
                            message = state.error ?: "Failed to load details",
                            onRetry = viewModel::loadDetails,
                        )
                        RoundIconButton(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            label = "Back",
                            onClick = onBack,
                            modifier = Modifier
                                .statusBarsPadding()
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .testTag("details_error_back_button"),
                        )
                    }
                }
            }
            "blocked" -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    ErrorStateView(
                        message = "This title is blocked by content safety filters. Enable NSFW in Settings to view 18+ content.",
                        onRetry = onBack,
                    )
                    RoundIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        label = "Back",
                        onClick = onBack,
                        modifier = Modifier
                            .statusBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .testTag("details_nsfw_blocked_back_button"),
                    )
                }
            }
            "content" -> {
                val detail = state.detail!!
                val item = detail.item
                val isSeries = detail.seasons.isNotEmpty() || detail.totalSeasons > 0
                val uniqueCast = remember(detail.cast) { detail.cast.deduplicatedByName() }

                val currentSeason = detail.seasons.firstOrNull { it.seasonNumber == state.selectedSeason }
                    ?: detail.seasons.firstOrNull()
                    ?: SeasonInfo(seasonNumber = state.selectedSeason, totalEpisodes = 1, resolutions = emptyList())
                val epCount = currentSeason.totalEpisodes.coerceAtLeast(1)
                val availableSeasonNums = remember(detail.seasons) {
                    detail.seasons.map { it.seasonNumber }
                }
                var isEpisodeSearchOpen by remember(detail.item.id) { mutableStateOf(false) }
                var episodeSearchQuery by remember(detail.item.id) { mutableStateOf("") }
                val keyboard = LocalSoftwareKeyboardController.current

                val seasonEpisodeMeta = state.episodeMetadataBySeason[currentSeason.seasonNumber].orEmpty()
                val seasonEpisodeTitles = remember(seasonEpisodeMeta) {
                    seasonEpisodeMeta.mapValues { it.value.title }
                }
                val seasonEpisodeOverviews = remember(seasonEpisodeMeta) {
                    seasonEpisodeMeta.mapValues { it.value.overview }
                }
                val parsedSearch = remember(
                    episodeSearchQuery,
                    currentSeason.seasonNumber,
                    epCount,
                    availableSeasonNums,
                    seasonEpisodeTitles,
                    seasonEpisodeOverviews,
                ) {
                    EpisodeQueryParser.filterEpisodes(
                        query = episodeSearchQuery,
                        availableSeasons = availableSeasonNums,
                        currentSeason = currentSeason.seasonNumber,
                        totalEpisodes = epCount,
                        episodeTitles = seasonEpisodeTitles,
                        episodeOverviews = seasonEpisodeOverviews,
                    )
                }
                val otherSeasonMatches = remember(
                    episodeSearchQuery,
                    state.episodeMetadataBySeason,
                    detail.seasons,
                    currentSeason.seasonNumber,
                ) {
                    if (episodeSearchQuery.isBlank() || detail.seasons.size <= 1) {
                        emptyList()
                    } else {
                        detail.seasons
                            .filter { it.seasonNumber != currentSeason.seasonNumber }
                            .mapNotNull { s ->
                                val metaMap = state.episodeMetadataBySeason[s.seasonNumber].orEmpty()
                                if (metaMap.isEmpty()) {
                                    null
                                } else {
                                    val res = EpisodeQueryParser.filterEpisodes(
                                        query = episodeSearchQuery,
                                        availableSeasons = availableSeasonNums,
                                        currentSeason = s.seasonNumber,
                                        totalEpisodes = s.totalEpisodes.coerceAtLeast(1),
                                        episodeTitles = metaMap.mapValues { it.value.title },
                                        episodeOverviews = metaMap.mapValues { it.value.overview },
                                    )
                                    if (res.filteredEpisodes.isNotEmpty()) s.seasonNumber to res.filteredEpisodes.size else null
                                }
                            }
                    }
                }

                LaunchedEffect(parsedSearch.targetSeason) {
                    val targetS = parsedSearch.targetSeason
                    if (targetS != null && targetS != state.selectedSeason) {
                        viewModel.selectSeason(targetS)
                    }
                }

                LaunchedEffect(parsedSearch.exactEpisode, currentSeason.seasonNumber) {
                    val ep = parsedSearch.exactEpisode
                    if (ep != null && ep > 100 && !seasonEpisodeMeta.containsKey(ep)) {
                        viewModel.ensureEpisodeMetadataForEpisode(currentSeason.seasonNumber, ep)
                    }
                }

                val displayedEpisodes = remember(
                    episodeSearchQuery,
                    parsedSearch,
                    epCount,
                ) {
                    if (episodeSearchQuery.isNotBlank()) {
                        parsedSearch.filteredEpisodes
                    } else {
                        (1..epCount).toList()
                    }
                }

                fun launchEpisode(epNum: Int) {
                    keyboard?.hide()
                    viewModel.selectEpisode(epNum)
                    viewModel.resolveAndPlay(
                        season = currentSeason.seasonNumber,
                        episode = epNum,
                        openSheetOnly = false,
                        onReadyToPlay = onLaunchPlayer,
                    )
                }

                val isTv = LocalIsTv.current
                var showInfoDialog by remember { mutableStateOf(false) }
                val detailFacts = listOf(
                    item.releaseYear,
                    if (detail.seasons.size > 1) "${detail.seasons.size} seasons" else formatRuntime(item.durationSeconds).orEmpty(),
                    detail.contentRating,
                )
                val listState = rememberLazyListState()
                Box(modifier = Modifier.fillMaxSize()) {
                val statusBarHazeState = rememberHazeState()
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .hazeSource(statusBarHazeState),
                    contentPadding = PaddingValues(bottom = 80.dp),
                ) {
                    item(key = "hero") {
                        DetailHero(
                            title = item.title,
                            subtitle = detail.originalTitle,
                            posterUrl = item.posterUrl,
                            backdropUrl = item.backdropUrl,
                            rating = item.rating,
                            facts = listOf(
                                item.releaseYear,
                                if (detail.seasons.size > 1) "${detail.seasons.size} seasons" else formatRuntime(item.durationSeconds).orEmpty(),
                                detail.contentRating,
                            ),
                            genres = item.genres,
                            onBack = onBack,
                            backTestTag = "details_back_button",
                            modifier = Modifier.apertureContentEntrance(key = "details_hero_${item.id}"),
                            onShare = { shareTitle(context, item) },
                        )
                    }

                    // Primary Actions
                    item {
                        val isTvDetail = LocalIsTv.current
                        Column(
                            modifier = Modifier
                                .then(if (isTvDetail) Modifier.widthIn(max = 580.dp).focusGroup() else Modifier)
                                .fillMaxWidth()
                                .padding(horizontal = if (isTvDetail) 28.dp else 20.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            val resumeEntry = latestProgress
                            val nextUp = nextUnwatchedEpisode(
                                latest = resumeEntry,
                                season = state.selectedSeason,
                                episodes = (1..(detail.seasons.firstOrNull { it.seasonNumber == state.selectedSeason }?.totalEpisodes ?: 0)).toList(),
                            )
                            val playLabel = when {
                                resumeEntry != null && !resumeEntry.completed && resumeEntry.positionMs > 5000L -> {
                                    if (isSeries) {
                                        "Resume S${resumeEntry.season} E${resumeEntry.episode}"
                                    } else {
                                        "Resume"
                                    }
                                }
                                isSeries -> "Play S${state.selectedSeason} E${nextUp ?: state.selectedEpisode}"
                                else -> "Play"
                            }

                            val targetSeason = resumeEntry?.takeIf { !it.completed && it.season > 0 }?.season
                                ?: state.selectedSeason
                            val targetEpisode = resumeEntry?.takeIf { !it.completed && it.episode > 0 }?.episode
                                ?: nextUp
                                ?: state.selectedEpisode
                            val targetEpisodeTitle = if (isSeries) {
                                state.episodeMetadataBySeason[targetSeason]?.get(targetEpisode)?.title
                            } else {
                                null
                            }

                            LaunchedEffect(targetSeason, targetEpisode, isSeries) {
                                if (isSeries && targetEpisode > 0) {
                                    viewModel.ensureEpisodeMetadataForEpisode(targetSeason, targetEpisode)
                                }
                            }

                            DetailPlayButton(
                                label = playLabel,
                                busyLabel = "Finding a stream".takeIf { state.isResolvingSources },
                                onClick = {
                                    viewModel.resolveAndPlay(
                                        season = targetSeason,
                                        episode = targetEpisode,
                                        openSheetOnly = false,
                                        onReadyToPlay = onLaunchPlayer,
                                    )
                                },
                                modifier = Modifier.testTag("details_play_button"),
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
                                        .testTag("details_target_episode_title"),
                                )
                            }

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                val inWatchlist = libraryEntry?.inWatchlist == true
                                val isFav = libraryEntry?.isFavorite == true
                                DetailAction(
                                    icon = if (inWatchlist) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                    label = if (inWatchlist) "Saved" else "Watchlist",
                                    onClick = viewModel::toggleWatchlist,
                                    active = inWatchlist,
                                )
                                DetailAction(
                                    icon = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    label = "Favorite",
                                    onClick = viewModel::toggleFavorite,
                                    tint = if (isFav) ApertureColors.ErrorRed else ApertureColors.TextPrimary,
                                    active = isFav,
                                )
                                DetailAction(
                                    icon = Icons.Rounded.Download,
                                    label = "Download",
                                    onClick = { viewModel.openDownloadSheet(season = targetSeason, episode = targetEpisode) },
                                    modifier = Modifier.testTag("details_download_button"),
                                )
                                DetailAction(
                                    icon = Icons.Rounded.Dns,
                                    label = "Sources",
                                    onClick = {
                                        viewModel.resolveAndPlay(
                                            season = targetSeason,
                                            episode = targetEpisode,
                                            openSheetOnly = true,
                                            onReadyToPlay = onLaunchPlayer,
                                        )
                                    },
                                )
                                if (isTvDetail) {
                                    DetailAction(
                                        icon = Icons.Rounded.Info,
                                        label = "Info",
                                        onClick = { showInfoDialog = true },
                                        modifier = Modifier.testTag("details_info_button"),
                                    )
                                }
                            }

                            if (!isTvDetail && item.description.isNotBlank()) ExpandableText(item.description)
                        }
                    }

                    if (detail.seasons.isNotEmpty()) {
                        item(key = "episodes_header") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 20.dp, end = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = "Episodes",
                                            style = MaterialTheme.typography.headlineSmall,
                                            color = ApertureColors.TextPrimary,
                                        )
                                        if (state.isLoadingEpisodeTitles && seasonEpisodeMeta.isEmpty()) {
                                            ApertureLoadingIndicator(
                                                size = 24.dp,
                                                contained = true,
                                                strokeWidth = 1.75.dp,
                                                color = ApertureColors.AccentWhite,
                                            )
                                        }
                                    }
                                    if (epCount > 1 || detail.seasons.size > 1) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            if (episodeSearchQuery.isNotBlank()) {
                                                Text(
                                                    text = "${displayedEpisodes.size} match" + if (displayedEpisodes.size == 1) "" else "es",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ApertureColors.TextTertiary,
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    isEpisodeSearchOpen = !isEpisodeSearchOpen
                                                    if (!isEpisodeSearchOpen) {
                                                        episodeSearchQuery = ""
                                                        keyboard?.hide()
                                                    }
                                                },
                                                modifier = Modifier
                                                    .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                                                    .testTag("episode_search_toggle_button"),
                                            ) {
                                                Icon(
                                                    imageVector = if (isEpisodeSearchOpen) Icons.Rounded.Clear else Icons.Rounded.Search,
                                                    contentDescription = if (isEpisodeSearchOpen) "Close episode search" else "Search episodes",
                                                    tint = if (isEpisodeSearchOpen) ApertureColors.AccentWhite else ApertureColors.TextSecondary,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        }
                                    }
                                }

                                AnimatedVisibility(visible = isEpisodeSearchOpen) {
                                    OutlinedTextField(
                                        value = episodeSearchQuery,
                                        onValueChange = { episodeSearchQuery = it },
                                        placeholder = {
                                            Text(
                                                text = "Search ep # or name (e.g. 12, pilot)",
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
                                                    modifier = Modifier.apertureFocusRing(shape = CircleShape, borderWidth = 2.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Clear,
                                                        contentDescription = "Clear episode search",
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
                                                if (targetEp != null) {
                                                    launchEpisode(targetEp)
                                                } else {
                                                    keyboard?.hide()
                                                }
                                            },
                                        ),
                                        shape = RoundedCornerShape(18.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = Color(0x88101218),
                                            unfocusedContainerColor = Color(0x66101218),
                                            focusedBorderColor = Color.White.copy(alpha = 0.42f),
                                            unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
                                            focusedTextColor = ApertureColors.TextPrimary,
                                            unfocusedTextColor = ApertureColors.TextPrimary,
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp)
                                            .testTag("episode_search_input"),
                                    )
                                }

                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(detail.seasons, key = { it.seasonNumber }) { season ->
                                        ApertureChip(
                                            label = if (season.seasonNumber == 0) "Specials" else "Season ${season.seasonNumber}",
                                            selected = season.seasonNumber == state.selectedSeason,
                                            onClick = { viewModel.selectSeason(season.seasonNumber) },
                                        )
                                    }
                                }

                                if (displayedEpisodes.isEmpty()) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                                    ) {
                                        Text(
                                            text = "No episodes matching \"$episodeSearchQuery\" in Season ${currentSeason.seasonNumber} (1–$epCount).",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = ApertureColors.TextSecondary,
                                        )
                                        if (otherSeasonMatches.isNotEmpty()) {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                otherSeasonMatches.forEach { (sNum, count) ->
                                                    ApertureChip("Season $sNum ($count)", selected = false, onClick = { viewModel.selectSeason(sNum) })
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        val seasonProgressByEp = buildMap {
                            for (p in episodeProgressList) {
                                if (p.season == currentSeason.seasonNumber && !containsKey(p.episode)) {
                                    put(p.episode, p)
                                }
                            }
                        }
                        if (isTv) {
                            item(key = "details_episodes_tv_row", contentType = "tv_episode_row") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("details_episodes_tv_row"),
                                ) {
                                    items(
                                        items = displayedEpisodes,
                                        key = { "tv_s${currentSeason.seasonNumber}_e$it" },
                                        contentType = { "tv_episode_card" },
                                    ) { epNum ->
                                        LaunchedEffect(epNum) {
                                            viewModel.ensureEpisodeMetadataForEpisode(currentSeason.seasonNumber, epNum)
                                        }
                                        val epProgress = seasonProgressByEp[epNum]
                                        val epMeta = seasonEpisodeMeta[epNum]
                                        val epTitle = epMeta?.title?.takeIf {
                                            it.isNotBlank() && !it.equals("Episode $epNum", ignoreCase = true)
                                        } ?: "Episode $epNum"
                                        TvEpisodeCard(
                                            seasonNumber = currentSeason.seasonNumber,
                                            episodeNumber = epNum,
                                            episodeName = epTitle,
                                            thumbnailUrl = epMeta?.thumbnailUrl.orEmpty().ifBlank { item.backdropUrl },
                                            progress = epProgress?.takeIf { it.durationMs > 0 }?.let { it.positionMs.toFloat() / it.durationMs } ?: 0f,
                                            watched = epProgress?.completed == true,
                                            current = state.selectedEpisode == epNum,
                                            enabled = !state.isResolvingSources,
                                            onClick = { launchEpisode(epNum) },
                                            modifier = Modifier.testTag("episode_card_$epNum"),
                                        )
                                    }
                                }
                            }
                        } else {
                        items(displayedEpisodes, key = { "s${currentSeason.seasonNumber}_e$it" }) { epNum ->
                            LaunchedEffect(epNum) {
                                viewModel.ensureEpisodeMetadataForEpisode(currentSeason.seasonNumber, epNum)
                            }
                            val epProgress = seasonProgressByEp[epNum]
                            val epMeta = seasonEpisodeMeta[epNum]
                            val epTitle = epMeta?.title?.takeIf {
                                it.isNotBlank() && !it.equals("Episode $epNum", ignoreCase = true)
                            }
                            EpisodeRow(
                                state = EpisodeRowState(
                                    number = epNum,
                                    title = if (epTitle == null) "Episode $epNum" else "$epNum. $epTitle",
                                    thumbnailUrl = epMeta?.thumbnailUrl.orEmpty().ifBlank { item.backdropUrl },
                                    facts = listOf(
                                        formatEpisodeDurationLabel(epMeta?.durationMinutes ?: 0).orEmpty(),
                                        formatEpisodeDateLabel(epMeta?.airDate.orEmpty()).orEmpty(),
                                        epMeta?.rating.orEmpty().let { if (it.isBlank()) "" else "★ $it" },
                                        when {
                                            epMeta?.isFiller == true -> "Filler"
                                            epMeta?.isRecap == true -> "Recap"
                                            else -> ""
                                        },
                                    ),
                                    overview = epMeta?.overview.orEmpty(),
                                    progress = epProgress?.takeIf { it.durationMs > 0 }?.let { it.positionMs.toFloat() / it.durationMs } ?: 0f,
                                    watched = epProgress?.completed == true,
                                    current = state.selectedEpisode == epNum,
                                ),
                                enabled = !state.isResolvingSources,
                                onPlay = { launchEpisode(epNum) },
                                onSetWatched = { watched, includeEarlier ->
                                    viewModel.setEpisodesWatched(
                                        season = currentSeason.seasonNumber,
                                        episodes = if (includeEarlier) (1..epNum).toList() else listOf(epNum),
                                        watched = watched,
                                    )
                                },
                                onDownload = { viewModel.openDownloadSheet(currentSeason.seasonNumber, epNum) },
                                modifier = Modifier
                                    .animateItem()
                                    .padding(horizontal = 12.dp)
                                    .testTag("episode_card_$epNum"),
                            )
                        }
                        }
                    }

                    if (!isTv && uniqueCast.isNotEmpty()) {
                        item(key = "cast") { CastRow(uniqueCast, Modifier.padding(top = 18.dp)) }
                    }
                }
                StatusBarScrim(listState, Modifier.align(Alignment.TopCenter), hazeState = statusBarHazeState)
                }

                if (showInfoDialog) {
                    val providerNames = state.providerResults
                        .mapNotNull { it.providerName.takeIf(String::isNotBlank) }
                        .distinct()
                    DetailInfoDialog(
                        title = item.title,
                        subtitle = detail.originalTitle,
                        providerLabel = if (providerNames.isNotEmpty()) providerNames.joinToString(", ") else "Built-in catalog",
                        providerDetail = if (detail.seasons.isNotEmpty()) "${detail.seasons.size} season(s)" else "",
                        rating = item.rating,
                        facts = detailFacts,
                        genres = item.genres,
                        description = item.description,
                        cast = uniqueCast,
                        onDismiss = { showInfoDialog = false },
                    )
                }

                if (state.showSourcesSheet) {
                    ModalBottomSheet(
                        onDismissRequest = viewModel::dismissSourcesSheet,
                        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                        shape = RoundedCornerShape(
                            topStart = if (isExpressive) 28.dp else 20.dp,
                            topEnd = if (isExpressive) 28.dp else 20.dp,
                        ),
                        containerColor = if (isExpressive) ApertureColors.ModalSurface else ApertureColors.SurfaceDark,
                        contentColor = ApertureColors.TextPrimary,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(top = 12.dp),
                        ) {
                            Text(
                                text = "Available Playback Sources",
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
                                if (state.sourceError != null) {
                                    Text(
                                        text = state.sourceError!!,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = ApertureColors.ErrorRed,
                                    )
                                }
                                state.providerResults.forEach { res ->
                                    Text(
                                        text = res.providerName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = ApertureColors.TextSecondary,
                                    )
                                    if (res.error != null && res.streams.isEmpty()) {
                                        Text(
                                            text = res.error,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = ApertureColors.TextTertiary,
                                        )
                                    }
                                    res.streams.forEach { stream ->
                                        GlassPanel(
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable {
                                                    viewModel.dismissSourcesSheet()
                                                    viewModel.buildPayloadForStream(stream)?.let(onLaunchPlayer)
                                                },
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(14.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "${stream.qualityLabel} • ${stream.format}",
                                                        style = MaterialTheme.typography.titleMedium,
                                                        color = ApertureColors.TextPrimary,
                                                    )
                                                    if (stream.codec.isNotBlank()) {
                                                        Text(
                                                            text = stream.codec,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = ApertureColors.TextTertiary,
                                                        )
                                                    }
                                                }
                                                Icon(
                                                    imageVector = Icons.Rounded.PlayArrow,
                                                    contentDescription = "Play",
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
                if (state.showDownloadSheet) {
                    DownloadOptionsSheet(
                        detail = detail,
                        state = state,
                        existingDownloads = subjectDownloads,
                        onDismiss = viewModel::dismissDownloadSheet,
                        onChangeSelection = { season, episode, dubId, audioLabel ->
                            viewModel.loadDownloadSources(
                                season = season,
                                episode = episode,
                                dubSubjectId = dubId,
                                audioLabel = audioLabel,
                            )
                        },
                        onConfirmDownload = { episodes, season, stream, audioLabel, subtitle ->
                            viewModel.startDownloads(
                                episodes = episodes,
                                season = season,
                                selectedStream = stream,
                                audioLabel = audioLabel,
                                selectedSubtitle = subtitle,
                            )
                        },
                    )
                }
            }
            else -> Unit
        }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(16.dp),
        )
    }
}

private fun formatRuntime(seconds: Int): String? {
    if (seconds <= 0) return null
    val mins = seconds / 60
    val hrs = mins / 60
    val remMins = mins % 60
    return if (hrs > 0) "${hrs}h ${remMins}m" else "${mins}m"
}

private fun deriveSearchQuery(title: String, detailPath: String): String {
    val cleanTitle = title.trim()
    if (cleanTitle.isNotEmpty() && !cleanTitle.equals("unknown", ignoreCase = true)) {
        return cleanTitle
    }
    val slug = detailPath
        .substringBefore('?')
        .substringBefore('#')
        .trim('/')
        .substringAfterLast('/')
        .trim()
    if (slug.isEmpty() || slug.equals("unknown", ignoreCase = true)) return ""

    val tokens = slug
        .replace('-', ' ')
        .replace('_', ' ')
        .trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
    val withoutTrailingId = if (tokens.size >= 2 && tokens.last().length >= 5 && tokens.last().all { it.isDigit() }) {
        tokens.dropLast(1)
    } else {
        tokens
    }
    return withoutTrailingId.joinToString(" ").trim()
}

private fun formatEpisodeDurationLabel(minutes: Int): String? {
    if (minutes <= 0) return null
    val hrs = minutes / 60
    val rem = minutes % 60
    return if (hrs > 0) "${hrs}h ${rem}m" else "${minutes}m"
}

private val EPISODE_DISPLAY_DATE_FORMATTER: java.time.format.DateTimeFormatter =
    java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

private fun formatEpisodeDateLabel(raw: String): String? {
    val clean = raw.trim().take(10)
    if (clean.isBlank()) return null
    return runCatching {
        java.time.LocalDate.parse(clean).format(EPISODE_DISPLAY_DATE_FORMATTER)
    }.getOrDefault(clean)
}

