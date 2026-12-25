package com.aperture.app.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aperture.app.data.local.WatchProgressEntity
import com.aperture.app.domain.model.ApertureUiStyle
import com.aperture.app.domain.model.EpisodeMetadata
import com.aperture.app.domain.model.SeasonInfo
import com.aperture.app.ui.components.ApertureLoadingIndicator
import com.aperture.app.ui.components.LocalAllowNsfw
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.components.LocalUiStyle
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.theme.ApertureColors

@Composable
fun PlayerEpisodesSidePanel(
    visible: Boolean,
    seriesTitle: String,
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
    val closeFocusRequester = remember { FocusRequester() }

    val effectiveSeasons = remember(seasons, currentSeason, currentEpisode, totalEpisodesInCurrentSeason) {
        if (seasons.isNotEmpty()) {
            PlayerSeriesNavigation.sortSeasons(seasons)
        } else if (currentSeason > 0) {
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
    }

    var browsedSeason by remember(visible, currentSeason) {
        mutableIntStateOf(
            effectiveSeasons.firstOrNull { it.seasonNumber == currentSeason }?.seasonNumber
                ?: effectiveSeasons.firstOrNull()?.seasonNumber
                ?: currentSeason.coerceAtLeast(1),
        )
    }

    val nextTarget = remember(currentSeason, currentEpisode, effectiveSeasons, totalEpisodesInCurrentSeason) {
        PlayerSeriesNavigation.findNextEpisodeTarget(
            currentSeason = currentSeason,
            currentEpisode = currentEpisode,
            seasons = effectiveSeasons,
            totalEpisodesInSeason = totalEpisodesInCurrentSeason,
        )
    }

    val seasonMeta = episodeMetadataBySeason[browsedSeason].orEmpty()
    val browsedSeasonCount = effectiveSeasons
        .firstOrNull { it.seasonNumber == browsedSeason }
        ?.totalEpisodes
        ?.coerceAtLeast(1)
        ?: if (browsedSeason == currentSeason) maxOf(totalEpisodesInCurrentSeason, currentEpisode, 1) else 1

    val episodeNumbers = remember(browsedSeason, browsedSeasonCount, seasonMeta, progressByEpisode) {
        val maxKnown = maxOf(
            browsedSeasonCount,
            seasonMeta.keys.maxOrNull() ?: 0,
            progressByEpisode.keys.filter { it.first == browsedSeason }.maxOfOrNull { it.second } ?: 0,
        ).coerceAtLeast(1)
        (1..maxKnown).toList()
    }

    val episodeListState = rememberLazyListState()

    LaunchedEffect(visible) {
        if (visible) {
            val targetIdx = if (browsedSeason == currentSeason) {
                (currentEpisode - 2).coerceAtLeast(0)
            } else {
                0
            }
            runCatching { episodeListState.scrollToItem(targetIdx) }
            if (isTv) {
                runCatching { closeFocusRequester.requestFocus() }
            }
        }
    }

    LaunchedEffect(browsedSeason) {
        if (visible) {
            onSelectSeason(browsedSeason)
            val targetIdx = if (browsedSeason == currentSeason) {
                (currentEpisode - 2).coerceAtLeast(0)
            } else {
                0
            }
            runCatching { episodeListState.scrollToItem(targetIdx) }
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

        AnimatedVisibility(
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

                    // Next Episode Quick Action Card
                    if (nextTarget != null) {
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
                    LazyColumn(
                        state = episodeListState,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        itemsIndexed(
                            items = episodeNumbers,
                            key = { _, epNum -> "drawer_s${browsedSeason}_ep${epNum}" },
                        ) { _, epNum ->
                            val epMeta = seasonMeta[epNum]
                            val epProgress = progressByEpisode[browsedSeason to epNum]
                            val isPlayingThis = browsedSeason == currentSeason && epNum == currentEpisode
                            val isNextUp = nextTarget == (browsedSeason to epNum)
                            val isSwitchingThis = switchingTarget == (browsedSeason to epNum)

                            PlayerEpisodeDrawerRow(
                                episodeNumber = epNum,
                                metadata = epMeta,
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

@Composable
private fun PlayerEpisodeDrawerRow(
    episodeNumber: Int,
    metadata: EpisodeMetadata?,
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
    val showThumb = allowNsfwImages && !metadata?.thumbnailUrl.isNullOrBlank()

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
            .heightIn(min = 64.dp)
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
                if (showThumb) {
                    Box(
                        modifier = Modifier
                            .width(88.dp)
                            .height(50.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ApertureColors.CharcoalElevated),
                    ) {
                        AsyncImage(
                            model = metadata?.thumbnailUrl,
                            contentDescription = "Episode $episodeNumber thumbnail",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(4.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.Black.copy(alpha = 0.78f))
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
