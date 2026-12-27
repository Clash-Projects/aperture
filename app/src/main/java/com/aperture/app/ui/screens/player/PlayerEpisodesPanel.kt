package com.aperture.app.ui.screens.player

import android.view.KeyEvent as AndroidKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aperture.app.data.local.WatchProgressEntity
import com.aperture.app.domain.model.ApertureUiStyle
import com.aperture.app.domain.model.ContentSafetyFilter
import com.aperture.app.domain.model.EpisodeMetadata
import com.aperture.app.domain.model.SeasonInfo
import com.aperture.app.ui.components.ApertureLoadingIndicator
import com.aperture.app.ui.components.LocalAllowNsfw
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.components.LocalUiStyle
import com.aperture.app.ui.components.TvEpisodeCard
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.theme.ApertureColors

@Composable
fun PlayerEpisodesSidePanel(
    visible: Boolean,
    seriesTitle: String,
    seriesPosterUrl: String = "",
    seriesBackdropUrl: String = "",
    currentSeason: Int,
    currentEpisode: Int,
    totalEpisodesInCurrentSeason: Int,
    seasons: List<SeasonInfo>,
    episodeMetadataBySeason: Map<Int, Map<Int, EpisodeMetadata>>,
    progressByEpisode: Map<Pair<Int, Int>, WatchProgressEntity>,
    isLoadingSeasonEpisodes: Boolean,
    switchingTarget: Pair<Int, Int>?,
    onSelectSeason: (Int) -> Unit,
    onSelectEpisode: (season: Int, episode: Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isTv = LocalIsTv.current
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    val uiScale = LocalPlayerUiScale.current.factor
    val allowNsfw = LocalAllowNsfw.current
    val focusManager = LocalFocusManager.current
    val closeFocusRequester = remember { FocusRequester() }
    val searchFocusRequester = remember { FocusRequester() }

    var isSearchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val effectiveSeasons = remember(seasons, currentSeason, currentEpisode, totalEpisodesInCurrentSeason) {
        val currentSeasonFallback = if (currentSeason > 0) {
            listOf(
                SeasonInfo(
                    seasonNumber = currentSeason,
                    totalEpisodes = maxOf(totalEpisodesInCurrentSeason, currentEpisode, 1),
                    resolutions = emptyList(),
                ),
            )
        } else {
            emptyList()
        }
        PlayerSeriesNavigation.mergeSeasons(seasons, currentSeasonFallback)
    }

    var browsedSeason by remember(visible, currentSeason) {
        mutableIntStateOf(
            if (currentSeason > 0) {
                currentSeason
            } else {
                effectiveSeasons.firstOrNull()?.seasonNumber ?: 1
            },
        )
    }

    val nextTarget = remember(
        currentSeason,
        currentEpisode,
        effectiveSeasons,
        totalEpisodesInCurrentSeason,
        episodeMetadataBySeason,
    ) {
        PlayerSeriesNavigation.findNextEpisodeTarget(
            currentSeason = currentSeason,
            currentEpisode = currentEpisode,
            seasons = effectiveSeasons,
            totalEpisodesInSeason = totalEpisodesInCurrentSeason,
            episodeMetadataBySeason = episodeMetadataBySeason,
        )
    }

    val seasonMeta = episodeMetadataBySeason[browsedSeason].orEmpty()
    val browsedSeasonCount = effectiveSeasons
        .firstOrNull { it.seasonNumber == browsedSeason }
        ?.totalEpisodes
        ?.coerceAtLeast(1)
        ?: if (browsedSeason == currentSeason) maxOf(totalEpisodesInCurrentSeason, currentEpisode, 1) else 1

    val progressEpisodesInBrowsedSeason = remember(browsedSeason, progressByEpisode) {
        progressByEpisode.keys.filter { it.first == browsedSeason }.map { it.second }.toSet()
    }

    val episodeNumbers = remember(
        browsedSeason,
        browsedSeasonCount,
        seasonMeta,
        progressEpisodesInBrowsedSeason,
        currentSeason,
        currentEpisode,
    ) {
        PlayerSeriesNavigation.resolveSeasonEpisodeNumbers(
            seasonNumber = browsedSeason,
            totalEpisodesInSeason = browsedSeasonCount,
            seasonMeta = seasonMeta,
            progressEpisodesInSeason = progressEpisodesInBrowsedSeason,
            currentSeason = currentSeason,
            currentEpisode = currentEpisode,
        )
    }

    val filteredEpisodeNumbers = remember(episodeNumbers, seasonMeta, searchQuery, browsedSeason) {
        PlayerSeriesNavigation.filterEpisodes(
            episodeNumbers = episodeNumbers,
            seasonMeta = seasonMeta,
            query = searchQuery,
            seasonNumber = browsedSeason,
        )
    }

    val episodeListState = rememberLazyListState()

    LaunchedEffect(visible) {
        if (visible) {
            if (isTv && effectiveSeasons.isEmpty()) {
                runCatching { closeFocusRequester.requestFocus() }
            }
        } else {
            isSearchVisible = false
            searchQuery = ""
        }
    }

    LaunchedEffect(isSearchVisible) {
        if (isSearchVisible && visible) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(visible, browsedSeason) {
        if (visible) {
            onSelectSeason(browsedSeason)
        }
    }

    LaunchedEffect(searchQuery) {
        if (visible && searchQuery.isNotBlank()) {
            runCatching { episodeListState.scrollToItem(0) }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val panelWidth = if (maxWidth >= 560.dp) {
            (maxWidth * 0.44f).coerceIn(300.dp, 400.dp)
        } else {
            (maxWidth * 0.86f).coerceIn(270.dp, 360.dp)
        }

        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(animationSpec = tween(180)),
            exit = fadeOut(animationSpec = tween(180)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.46f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    )
                    .testTag("player_episodes_scrim"),
            )
        }

        if (isTv) {
            BackHandler(enabled = visible) {
                onDismiss()
            }
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(animationSpec = tween(240)) { it } + fadeIn(animationSpec = tween(180)),
                exit = slideOutVertically(animationSpec = tween(200)) { it } + fadeOut(animationSpec = tween(150)),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                val tvPanelShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
                val firstEpFocusRequester = remember { FocusRequester() }
                var autoScrolledKey by remember(visible, currentSeason, currentEpisode) {
                    mutableStateOf<String?>(null)
                }
                LaunchedEffect(visible, browsedSeason, filteredEpisodeNumbers, currentSeason, currentEpisode) {
                    if (!visible) return@LaunchedEffect
                    val curIdx = if (browsedSeason == currentSeason) {
                        filteredEpisodeNumbers.indexOf(currentEpisode)
                    } else {
                        0
                    }.coerceAtLeast(0)
                    val desiredKey = "tv_drawer_${browsedSeason}_${currentEpisode}"
                    if (autoScrolledKey != desiredKey && filteredEpisodeNumbers.isNotEmpty()) {
                        runCatching { episodeListState.scrollToItem((curIdx - 1).coerceAtLeast(0)) }
                        autoScrolledKey = desiredKey
                    }
                    kotlinx.coroutines.yield()
                    if (filteredEpisodeNumbers.isNotEmpty()) {
                        runCatching { firstEpFocusRequester.requestFocus() }
                    } else {
                        runCatching { closeFocusRequester.requestFocus() }
                    }
                }
                Surface(
                    shape = tvPanelShape,
                    color = Color(0xF50B0C11),
                    border = BorderStroke(0.85.dp, Color.White.copy(alpha = 0.22f)),
                    shadowElevation = 20.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onPreviewKeyEvent { ev ->
                            if (ev.type == KeyEventType.KeyDown && ev.nativeKeyEvent.keyCode == AndroidKeyEvent.KEYCODE_BACK) {
                                onDismiss()
                                true
                            } else {
                                false
                            }
                        }
                        .focusProperties { canFocus = false }
                        .testTag("player_episodes_drawer"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(top = 12.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // Compact header with inline season chips + Next + Close
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 24.dp, end = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = "Episodes",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                            )
                            if (effectiveSeasons.size > 1) {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    itemsIndexed(
                                        items = effectiveSeasons,
                                        key = { _, s -> "tv_drawer_season_${s.seasonNumber}" },
                                    ) { _, season ->
                                        val selected = season.seasonNumber == browsedSeason
                                        Surface(
                                            onClick = { browsedSeason = season.seasonNumber },
                                            shape = CircleShape,
                                            color = if (selected) Color.White else Color.White.copy(alpha = 0.12f),
                                            modifier = Modifier
                                                .heightIn(min = 36.dp)
                                                .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp),
                                        ) {
                                            Text(
                                                text = if (season.seasonNumber == 0) "Specials" else "S${season.seasonNumber}",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (selected) Color.Black else Color.White,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                            )
                                        }
                                    }
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                            if (nextTarget != null) {
                                val (nextSeason, nextEp) = nextTarget
                                Surface(
                                    onClick = { onSelectEpisode(nextSeason, nextEp) },
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.16f),
                                    modifier = Modifier
                                        .heightIn(min = 36.dp)
                                        .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                                        .testTag("player_drawer_next_button"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SkipNext,
                                            contentDescription = "Next episode",
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = "S$nextSeason · E$nextEp",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(40.dp)
                                    .focusRequester(closeFocusRequester)
                                    .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                                    .testTag("player_episodes_close_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close episodes",
                                    tint = Color.White,
                                )
                            }
                        }

                        if (isLoadingSeasonEpisodes && filteredEpisodeNumbers.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                ApertureLoadingIndicator(
                                    size = 30.dp,
                                    color = ApertureColors.AccentWhite,
                                    strokeWidth = 2.dp,
                                )
                            }
                        } else if (filteredEpisodeNumbers.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(120.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "No episodes available.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ApertureColors.TextSecondary,
                                )
                            }
                        } else {
                            val focusTargetEp = if (browsedSeason == currentSeason && currentEpisode in filteredEpisodeNumbers) {
                                currentEpisode
                            } else {
                                filteredEpisodeNumbers.firstOrNull()
                            }
                            LazyRow(
                                state = episodeListState,
                                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                itemsIndexed(
                                    items = filteredEpisodeNumbers,
                                    key = { _, epNum -> "tv_drawer_s${browsedSeason}_ep${epNum}" },
                                    contentType = { _, _ -> "tv_episode_card" },
                                ) { _, epNum ->
                                    val epMeta = seasonMeta[epNum]
                                    val epProgress = progressByEpisode[browsedSeason to epNum]
                                    val isPlayingThis = browsedSeason == currentSeason && epNum == currentEpisode
                                    val progressFraction = if (epProgress != null && epProgress.durationMs > 0L) {
                                        (epProgress.positionMs.toFloat() / epProgress.durationMs.toFloat()).coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }
                                    val epTitle = epMeta?.title?.takeIf { it.isNotBlank() } ?: "Episode $epNum"
                                    val resolvedThumb = epMeta?.thumbnailUrl?.trim().takeIf { !it.isNullOrBlank() }
                                        ?: seriesBackdropUrl.trim().takeIf { it.isNotBlank() }
                                        ?: seriesPosterUrl.trim()
                                    val safeThumb = if (allowNsfw || ContentSafetyFilter.isSafeMetadata(epTitle, epMeta?.overview.orEmpty())) {
                                        resolvedThumb
                                    } else {
                                        ""
                                    }
                                    TvEpisodeCard(
                                        seasonNumber = browsedSeason,
                                        episodeNumber = epNum,
                                        episodeName = epTitle,
                                        thumbnailUrl = safeThumb,
                                        progress = progressFraction,
                                        watched = epProgress?.completed == true,
                                        current = isPlayingThis,
                                        enabled = switchingTarget == null,
                                        onClick = {
                                            if (!isPlayingThis) {
                                                onSelectEpisode(browsedSeason, epNum)
                                            }
                                        },
                                        modifier = Modifier
                                            .width(196.dp)
                                            .then(
                                                if (epNum == focusTargetEp) {
                                                    Modifier.focusRequester(firstEpFocusRequester)
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .testTag("player_drawer_episode_${browsedSeason}_${epNum}"),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(animationSpec = tween(240)) { it } + fadeIn(animationSpec = tween(180)),
            exit = slideOutHorizontally(animationSpec = tween(200)) { it } + fadeOut(animationSpec = tween(150)),
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            val panelBg = if (isExpressive) {
                Color(0xF2121319)
            } else {
                Color(0xF00B0C10)
            }
            val panelShape = RoundedCornerShape(topStart = 22.dp, bottomStart = 22.dp)
            Surface(
                shape = panelShape,
                color = panelBg,
                border = BorderStroke(
                    width = 0.85.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.28f),
                            Color.White.copy(alpha = 0.08f),
                        ),
                    ),
                ),
                tonalElevation = 0.dp,
                shadowElevation = 16.dp,
                modifier = Modifier
                    .width(panelWidth)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .testTag("player_episodes_drawer"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .displayCutoutPadding()
                        .padding(vertical = 12.dp),
                ) {
                    // Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size((22f * uiScale).dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Episodes",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = (16f * uiScale).sp,
                                    ),
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                )
                                Text(
                                    text = buildString {
                                        if (seriesTitle.isNotBlank()) {
                                            append(seriesTitle)
                                            append(" • ")
                                        }
                                        append("S$currentSeason E$currentEpisode")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ApertureColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    if (isSearchVisible) {
                                        isSearchVisible = false
                                        searchQuery = ""
                                        focusManager.clearFocus()
                                    } else {
                                        isSearchVisible = true
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSearchVisible) Color.White.copy(alpha = 0.16f) else Color.Transparent,
                                    )
                                    .apertureFocusRing(shape = CircleShape, borderWidth = 2.5.dp)
                                    .testTag("player_episodes_search_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = if (isSearchVisible) "Close episode search" else "Search episodes",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                            }

                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(48.dp)
                                    .focusRequester(closeFocusRequester)
                                    .apertureFocusRing(shape = CircleShape, borderWidth = 2.5.dp)
                                    .testTag("player_episodes_close_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close episodes panel",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }

                    // Expandable Episode Search Field
                    AnimatedVisibility(
                        visible = isSearchVisible,
                        enter = expandVertically(animationSpec = tween(180)) + fadeIn(animationSpec = tween(160)),
                        exit = shrinkVertically(animationSpec = tween(160)) + fadeOut(animationSpec = tween(120)),
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            placeholder = {
                                Text(
                                    text = "Search episode # or title…",
                                    style = MaterialTheme.typography.bodySmall,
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
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            trailingIcon = if (searchQuery.isNotEmpty()) {
                                {
                                    IconButton(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("player_episodes_search_clear"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Clear episode search",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            } else {
                                null
                            },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color.White.copy(alpha = 0.72f),
                                unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
                                focusedContainerColor = Color.White.copy(alpha = 0.08f),
                                unfocusedContainerColor = Color.White.copy(alpha = 0.05f),
                                cursorColor = Color.White,
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                                .focusRequester(searchFocusRequester)
                                .testTag("player_episodes_search_input"),
                        )
                    }

                    // Next Episode Quick Action Card
                    if (nextTarget != null && searchQuery.isBlank()) {
                        val (nextSeason, nextEp) = nextTarget
                        val nextMetaTitle = episodeMetadataBySeason[nextSeason]?.get(nextEp)?.title
                        val isSwitchingNext = switchingTarget == (nextSeason to nextEp)
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.13f),
                            border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.34f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp)
                                .heightIn(min = 52.dp)
                                .apertureFocusRing(shape = RoundedCornerShape(14.dp), borderWidth = 2.5.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(enabled = switchingTarget == null) {
                                    onSelectEpisode(nextSeason, nextEp)
                                }
                                .testTag("player_drawer_next_episode_button"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color.White),
                                ) {
                                    if (isSwitchingNext) {
                                        ApertureLoadingIndicator(
                                            size = 18.dp,
                                            color = Color.Black,
                                            strokeWidth = 2.dp,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.SkipNext,
                                            contentDescription = null,
                                            tint = Color.Black,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Next Episode • S$nextSeason E$nextEp",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (!nextMetaTitle.isNullOrBlank()) {
                                        Text(
                                            text = nextMetaTitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ApertureColors.TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Season Selector Strip
                    if (effectiveSeasons.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            itemsIndexed(
                                items = effectiveSeasons,
                                key = { _, season -> "drawer_season_${season.seasonNumber}" },
                            ) { _, season ->
                                val selected = season.seasonNumber == browsedSeason
                                val isPlayingSeason = season.seasonNumber == currentSeason
                                val label = PlayerSeriesNavigation.formatSeasonLabel(season.seasonNumber)
                                val chipShape = RoundedCornerShape(12.dp)
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .heightIn(min = 48.dp)
                                        .apertureFocusRing(shape = chipShape, borderWidth = 2.dp)
                                        .clip(chipShape)
                                        .background(
                                            if (selected) Color.White else ApertureColors.CharcoalElevated,
                                        )
                                        .border(
                                            width = 0.75.dp,
                                            color = if (selected) Color.White else ApertureColors.GlassBorderSubtle,
                                            shape = chipShape,
                                        )
                                        .clickable { browsedSeason = season.seasonNumber }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                        .testTag("player_drawer_season_${season.seasonNumber}"),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) Color.Black else Color.White,
                                            maxLines = 1,
                                        )
                                        if (isPlayingSeason) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (selected) Color.Black else Color.White,
                                                    ),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = ApertureColors.GlassBorderSubtle)

                    if (isLoadingSeasonEpisodes && seasonMeta.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ApertureLoadingIndicator(size = 16.dp, color = Color.White, strokeWidth = 2.dp)
                            Text(
                                text = "Loading episode details…",
                                style = MaterialTheme.typography.labelSmall,
                                color = ApertureColors.TextSecondary,
                            )
                        }
                    }

                    // Episodes List
                    if (filteredEpisodeNumbers.isEmpty() && searchQuery.isNotBlank()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(horizontal = 24.dp),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = ApertureColors.TextTertiary,
                                    modifier = Modifier.size(28.dp),
                                )
                                Text(
                                    text = "No matching episodes in ${PlayerSeriesNavigation.formatSeasonLabel(browsedSeason)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ApertureColors.TextSecondary,
                                    textAlign = TextAlign.Center,
                                )
                                TextButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("player_episodes_search_reset"),
                                ) {
                                    Text(
                                        text = "Clear search",
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    } else {
                        var autoScrolledKey by remember(visible, currentSeason, currentEpisode) {
                            mutableStateOf<String?>(null)
                        }
                        LaunchedEffect(
                            browsedSeason,
                            filteredEpisodeNumbers,
                            currentSeason,
                            currentEpisode,
                            searchQuery,
                        ) {
                            if (searchQuery.isNotBlank()) return@LaunchedEffect
                            if (browsedSeason == currentSeason) {
                                val desiredKey = "current_${currentSeason}_${currentEpisode}"
                                val curIdx = filteredEpisodeNumbers.indexOf(currentEpisode)
                                if (curIdx >= 0 && autoScrolledKey != desiredKey) {
                                    val targetIdx = (curIdx - 1).coerceAtLeast(0)
                                    runCatching { episodeListState.scrollToItem(targetIdx) }
                                    autoScrolledKey = desiredKey
                                }
                            } else {
                                val otherKey = "season_${browsedSeason}"
                                if (autoScrolledKey != otherKey) {
                                    runCatching { episodeListState.scrollToItem(0) }
                                    autoScrolledKey = otherKey
                                }
                            }
                        }
                        LazyColumn(
                            state = episodeListState,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        ) {
                            itemsIndexed(
                                items = filteredEpisodeNumbers,
                                key = { _, epNum -> "drawer_s${browsedSeason}_ep${epNum}" },
                            ) { _, epNum ->
                                val epMeta = seasonMeta[epNum]
                                val epProgress = progressByEpisode[browsedSeason to epNum]
                                val isPlayingThis = browsedSeason == currentSeason && epNum == currentEpisode
                                val isNextUp = nextTarget == (browsedSeason to epNum)
                                val isSwitchingThis = switchingTarget == (browsedSeason to epNum)

                                PlayerEpisodeDrawerRow(
                                    episodeNumber = epNum,
                                    seriesTitle = seriesTitle,
                                    metadata = epMeta,
                                    seriesPosterUrl = seriesPosterUrl,
                                    seriesBackdropUrl = seriesBackdropUrl,
                                    progress = epProgress,
                                    isPlaying = isPlayingThis,
                                    isNextUp = isNextUp,
                                    isSwitching = isSwitchingThis,
                                    enabled = switchingTarget == null,
                                    allowNsfwImages = allowNsfw,
                                    onClick = {
                                        if (!isPlayingThis) {
                                            onSelectEpisode(browsedSeason, epNum)
                                        }
                                    },
                                    modifier = Modifier.testTag("player_drawer_episode_${browsedSeason}_${epNum}"),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerEpisodeDrawerRow(
    episodeNumber: Int,
    seriesTitle: String,
    metadata: EpisodeMetadata?,
    seriesPosterUrl: String,
    seriesBackdropUrl: String,
    progress: WatchProgressEntity?,
    isPlaying: Boolean,
    isNextUp: Boolean,
    isSwitching: Boolean,
    enabled: Boolean,
    allowNsfwImages: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rowShape = RoundedCornerShape(14.dp)
    val progressFraction = if (progress != null && progress.durationMs > 0L) {
        (progress.positionMs.toFloat() / progress.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val episodeTitle = metadata?.title?.takeIf { it.isNotBlank() } ?: "Episode $episodeNumber"
    val resolvedPosterUrl = remember(metadata?.thumbnailUrl, seriesBackdropUrl, seriesPosterUrl) {
        metadata?.thumbnailUrl?.trim().takeIf { !it.isNullOrBlank() }
            ?: seriesBackdropUrl.trim().takeIf { it.isNotBlank() }
            ?: seriesPosterUrl.trim()
    }
    val isSafeArtwork = allowNsfwImages ||
        ContentSafetyFilter.isSafeMetadata(
            title = listOf(seriesTitle, episodeTitle).filter { it.isNotBlank() }.joinToString(" "),
            detailPath = metadata?.overview.orEmpty(),
        )
    val showPoster = isSafeArtwork && resolvedPosterUrl.isNotBlank()

    Surface(
        shape = rowShape,
        color = when {
            isPlaying -> Color(0xFF232631)
            isNextUp -> Color(0xFF1A1D26)
            else -> Color(0xFF13151C)
        },
        border = BorderStroke(
            width = if (isPlaying) 1.25.dp else 0.75.dp,
            color = when {
                isPlaying -> Color.White.copy(alpha = 0.85f)
                isNextUp -> Color.White.copy(alpha = 0.35f)
                else -> ApertureColors.GlassBorderSubtle
            },
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .apertureFocusRing(shape = rowShape, borderWidth = 2.dp)
            .clip(rowShape)
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (showPoster) {
                    Box(
                        modifier = Modifier
                            .width(100.dp)
                            .height(56.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ApertureColors.CharcoalElevated),
                    ) {
                        Text(
                            text = episodeNumber.toString(),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.45f),
                            modifier = Modifier.align(Alignment.Center),
                        )
                        AsyncImage(
                            model = resolvedPosterUrl,
                            contentDescription = "Episode $episodeNumber poster",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.35f to Color.Transparent,
                                        1f to Color.Black.copy(alpha = 0.65f),
                                    ),
                                ),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(4.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.Black.copy(alpha = 0.82f))
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = "E$episodeNumber",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                        }
                    }
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (isPlaying) Color.White else ApertureColors.CharcoalElevated),
                    ) {
                        Text(
                            text = episodeNumber.toString(),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isPlaying) Color.Black else Color.White,
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    val statusTag = when {
                        isPlaying -> "PLAYING"
                        isNextUp -> "NEXT UP"
                        progress?.completed == true -> "WATCHED"
                        else -> null
                    }
                    if (statusTag != null || (metadata?.durationMinutes ?: 0) > 0 || metadata?.isFiller == true) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (statusTag != null) {
                                Text(
                                    text = statusTag,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = if (isPlaying) Color.Black else Color.White,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(
                                            when {
                                                isPlaying -> Color.White
                                                isNextUp -> Color.White.copy(alpha = 0.22f)
                                                else -> Color.White.copy(alpha = 0.14f)
                                            },
                                        )
                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                )
                            }
                            if ((metadata?.durationMinutes ?: 0) > 0) {
                                Text(
                                    text = "${metadata!!.durationMinutes}m",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ApertureColors.TextTertiary,
                                )
                            }
                            if (metadata?.isFiller == true) {
                                Text(
                                    text = "Filler",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ApertureColors.TextTertiary,
                                )
                            }
                        }
                    }

                    Text(
                        text = episodeTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isPlaying || isNextUp) FontWeight.SemiBold else FontWeight.Medium,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                when {
                    isSwitching -> {
                        ApertureLoadingIndicator(
                            size = 20.dp,
                            color = Color.White,
                            strokeWidth = 2.dp,
                        )
                    }
                    progress?.completed == true && !isPlaying -> {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Watched",
                            tint = Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    !isPlaying -> {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Play episode $episodeNumber",
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            if (progressFraction > 0.02f && progress?.completed != true) {
                LinearProgressIndicator(
                    progress = { progressFraction },
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.15f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp),
                )
            }
        }
    }
}
