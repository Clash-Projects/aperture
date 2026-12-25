package com.aperture.app.ui.screens.library

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed as lazyRowItemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.aperture.app.data.download.DownloadItemUi
import com.aperture.app.data.download.DownloadStatus
import com.aperture.app.data.download.MediaDownloadManager
import com.aperture.app.data.local.WatchProgressEntity
import com.aperture.app.domain.model.ApertureUiStyle
import com.aperture.app.domain.model.ContentSafetyFilter
import com.aperture.app.domain.model.MediaItem
import com.aperture.app.ui.components.AperturePosterCard
import com.aperture.app.ui.components.ApertureWavyProgressBar
import com.aperture.app.ui.components.ContinueWatchingCard
import com.aperture.app.ui.components.GlassPanel
import com.aperture.app.ui.components.LocalAllowNsfw
import com.aperture.app.ui.components.LocalUiStyle
import com.aperture.app.ui.components.LocalUseGlassUi
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.components.aperturePressScale
import com.aperture.app.ui.screens.details.PlaybackLaunchPayload
import com.aperture.app.ui.theme.ApertureColors
import com.aperture.app.ui.theme.ApertureMotion

@Composable
fun LibraryScreen(
    onMediaClick: (MediaItem) -> Unit,
    onResumeClick: (WatchProgressEntity) -> Unit,
    onAddonMediaClick: (addonId: String, item: MediaItem) -> Unit = { _, item -> onMediaClick(item) },
    onPlayDownload: (PlaybackLaunchPayload) -> Unit = {},
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val continueWatching by viewModel.continueWatching.collectAsStateWithLifecycle()
    val watchlist by viewModel.watchlist.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val downloadNotice by viewModel.downloadNotice.collectAsStateWithLifecycle()
    val activeProfileLabel by viewModel.activeProfileLabel.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val handleMediaClick: (MediaItem) -> Unit = { item ->
        val addonTarget = viewModel.resolveAddonMediaTarget(item)
        if (addonTarget != null) {
            onAddonMediaClick(addonTarget.first, addonTarget.second)
        } else {
            onMediaClick(item)
        }
    }
    val handleResumeClick: (WatchProgressEntity) -> Unit = { entry ->
        val addonTarget = viewModel.resolveAddonProgressTarget(entry)
        if (addonTarget != null) {
            onAddonMediaClick(addonTarget.first, addonTarget.second)
        } else {
            onResumeClick(entry)
        }
    }

    LaunchedEffect(downloadNotice) {
        val msg = downloadNotice
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearDownloadNotice()
        }
    }

    val tabs = listOf("Continue", "Watchlist", "Favorites", "History", "Downloads")
    var selectedTab by remember { mutableIntStateOf(0) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ApertureColors.PureBlack)
            .statusBarsPadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Saved",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = ApertureColors.TextPrimary,
                )
                val isExpressiveHeader = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
                if (!activeProfileLabel.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(if (isExpressiveHeader) 14.dp else 999.dp),
                        color = if (isExpressiveHeader) ApertureColors.SecondaryContainer else ApertureColors.CharcoalElevated,
                    ) {
                        Text(
                            text = activeProfileLabel.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isExpressiveHeader) ApertureColors.OnSecondaryContainer else ApertureColors.AccentWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            if (selectedTab == 3 && history.isNotEmpty()) {
                TextButton(
                    onClick = viewModel::clearHistory,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("saved_clear_history_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = ApertureColors.TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Clear", color = ApertureColors.TextSecondary)
                }
            }
        }

        val useGlassUi = LocalUseGlassUi.current
        val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
        if (useGlassUi) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                lazyRowItemsIndexed(tabs, key = { _, title -> "saved_tab_$title" }) { index, title ->
                    val selected = selectedTab == index
                    val tabCorner by animateDpAsState(
                        targetValue = when {
                            isExpressive && selected -> 16.dp
                            isExpressive -> 24.dp
                            else -> 22.dp
                        },
                        animationSpec = ApertureMotion.spatialExpressiveBounce(),
                        label = "saved_tab_corner",
                    )
                    val chipShape = RoundedCornerShape(tabCorner)
                    val tabBg by animateColorAsState(
                        targetValue = when {
                            selected && isExpressive -> ApertureColors.AccentContainer
                            selected -> ApertureColors.AccentWhite
                            isExpressive -> ApertureColors.ExpressiveSurface
                            else -> ApertureColors.CardSurfaceTranslucent
                        },
                        animationSpec = ApertureMotion.effectsDefault(),
                        label = "saved_tab_bg",
                    )
                    val tabContentColor = when {
                        selected && isExpressive -> ApertureColors.OnAccentContainer
                        selected -> ApertureColors.OnAccent
                        else -> ApertureColors.TextSecondary
                    }
                    val interaction = remember { MutableInteractionSource() }
                    Surface(
                        onClick = { selectedTab = index },
                        interactionSource = interaction,
                        shape = chipShape,
                        color = tabBg,
                        border = if (selected) {
                            if (isExpressive) BorderStroke(1.dp, ApertureColors.AccentWhite.copy(alpha = 0.5f)) else null
                        } else {
                            BorderStroke(
                                if (isExpressive) 0.9.dp else 0.75.dp,
                                if (isExpressive) ApertureColors.GlassBorderSubtle else Color.White.copy(alpha = 0.16f),
                            )
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .aperturePressScale(interaction)
                            .apertureFocusRing(shape = chipShape, borderWidth = 2.dp)
                            .testTag("saved_tab_${title.lowercase()}"),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = tabContentColor,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        } else {
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                containerColor = ApertureColors.PureBlack,
                contentColor = ApertureColors.TextPrimary,
                edgePadding = 16.dp,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                        color = ApertureColors.AccentWhite,
                    )
                },
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        modifier = Modifier.testTag("saved_tab_${title.lowercase()}"),
                        text = {
                            Text(
                                text = title,
                                color = if (selectedTab == index) ApertureColors.TextPrimary else ApertureColors.TextTertiary,
                            )
                        },
                    )
                }
            }
        }

        when (selectedTab) {
            0 -> {
                if (continueWatching.isEmpty()) {
                    EmptyLibraryMessage(
                        icon = Icons.Rounded.PlayCircleOutline,
                        message = "Nothing in progress yet. Start watching any title to resume here.",
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 168.dp),
                        contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 110.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        itemsIndexed(
                            items = continueWatching,
                            key = { idx, entry -> "continue_${idx}_${entry.key}" },
                        ) { _, entry ->
                            ContinueWatchingCard(
                                entry = entry,
                                onClick = { handleResumeClick(entry) },
                                onRemove = {
                                    viewModel.removeProgressEntry(entry) { removed ->
                                        scope.launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            val res = snackbarHostState.showSnackbar(
                                                message = "Removed ${removed.title}",
                                                actionLabel = "Undo",
                                                duration = SnackbarDuration.Short,
                                            )
                                            if (res == SnackbarResult.ActionPerformed) {
                                                viewModel.restoreProgressEntries(listOf(removed))
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("saved_continue_card_${entry.subjectId}"),
                            )
                        }
                    }
                }
            }
            1 -> {
                if (watchlist.isEmpty()) {
                    EmptyLibraryMessage(
                        icon = Icons.Rounded.BookmarkBorder,
                        message = "Your watchlist is empty. Save movies, shows, or anime to watch later.",
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 112.dp),
                        contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 110.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        itemsIndexed(
                            items = watchlist,
                            key = { idx, item -> "watchlist_${idx}_${item.id}" },
                        ) { _, item ->
                            AperturePosterCard(
                                item = item,
                                onClick = { handleMediaClick(item) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("saved_watchlist_card_${item.id}"),
                            )
                        }
                    }
                }
            }
            2 -> {
                if (favorites.isEmpty()) {
                    EmptyLibraryMessage(
                        icon = Icons.Rounded.FavoriteBorder,
                        message = "No favorites yet. Tap Favorite on any title to add it here.",
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 112.dp),
                        contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 110.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        itemsIndexed(
                            items = favorites,
                            key = { idx, item -> "favorite_${idx}_${item.id}" },
                        ) { _, item ->
                            AperturePosterCard(
                                item = item,
                                onClick = { handleMediaClick(item) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("saved_favorite_card_${item.id}"),
                            )
                        }
                    }
                }
            }
            3 -> {
                if (history.isEmpty()) {
                    EmptyLibraryMessage(
                        icon = Icons.Rounded.History,
                        message = "Your watch history is empty.",
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 196.dp),
                        contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 110.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        itemsIndexed(
                            items = history,
                            key = { idx, entry -> "history_${idx}_${entry.key}" },
                        ) { _, entry ->
                            HistoryCompactBox(
                                entry = entry,
                                onClick = { handleResumeClick(entry) },
                                onRemove = {
                                    viewModel.removeProgressEntry(entry) { removed ->
                                        scope.launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            val res = snackbarHostState.showSnackbar(
                                                message = "Removed ${removed.title}",
                                                actionLabel = "Undo",
                                                duration = SnackbarDuration.Short,
                                            )
                                            if (res == SnackbarResult.ActionPerformed) {
                                                viewModel.restoreProgressEntries(listOf(removed))
                                            }
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
            4 -> {
                if (downloads.isEmpty()) {
                    EmptyLibraryMessage(
                        icon = Icons.Rounded.Download,
                        message = "No downloads yet. Tap the download icon beside Play on any movie, series, or anime to save it to Downloads/Aperture/.",
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 260.dp),
                        contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 110.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        itemsIndexed(
                            items = downloads,
                            key = { idx, item -> "download_${idx}_${item.entity.downloadId}" },
                        ) { _, item ->
                            DownloadCompactCard(
                                item = item,
                                onPlayInApp = { viewModel.playDownloadInApp(item, onPlayDownload) },
                                onPlayExternally = { viewModel.playDownloadExternally(item) },
                                onPause = { viewModel.pauseDownload(item) },
                                onResume = { viewModel.resumeDownload(item) },
                                onDelete = { viewModel.deleteDownload(item) },
                            )
                        }
                    }
                }
            }
        }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 92.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DownloadCompactCard(
    item: DownloadItemUi,
    onPlayInApp: () -> Unit,
    onPlayExternally: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit,
) {
    val allowNsfw = LocalAllowNsfw.current
    val entity = item.entity
    if (!allowNsfw && !ContentSafetyFilter.isSafeMetadata(entity.title, entity.detailPath)) return

    val statusText = when (item.status) {
        DownloadStatus.PENDING -> "Queued…"
        DownloadStatus.RUNNING -> {
            val down = MediaDownloadManager.formatBytes(item.bytesDownloaded)
            val total = MediaDownloadManager.formatBytes(item.totalBytes)
            when {
                down.isNotBlank() && total.isNotBlank() -> "${item.progressPercent}% • $down / $total"
                item.progressPercent > 0 -> "Downloading ${item.progressPercent}%"
                else -> "Downloading…"
            }
        }
        DownloadStatus.PAUSED -> {
            val down = MediaDownloadManager.formatBytes(item.bytesDownloaded)
            val total = MediaDownloadManager.formatBytes(item.totalBytes)
            val base = when {
                down.isNotBlank() && total.isNotBlank() -> "Paused • ${item.progressPercent}% • $down / $total"
                item.progressPercent > 0 -> "Paused • ${item.progressPercent}%"
                down.isNotBlank() -> "Paused • $down"
                else -> "Paused"
            }
            if (!item.isResumable && item.bytesDownloaded > 0L) "$base • Restarts on resume" else base
        }
        DownloadStatus.SUCCESSFUL -> {
            val size = MediaDownloadManager.formatBytes(item.totalBytes)
            if (size.isNotBlank()) "Ready • $size • Downloads/Aperture" else "Ready • Downloads/Aperture"
        }
        DownloadStatus.FAILED -> item.errorMessage.ifBlank {
            if (item.reason == -1) "File removed from Downloads" else "Download failed"
        }
    }

    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    val cardShape = RoundedCornerShape(if (isExpressive) 20.dp else 14.dp)

    GlassPanel(
        shape = cardShape,
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .then(
                if (item.status == DownloadStatus.SUCCESSFUL) {
                    Modifier.clickable(onClick = onPlayInApp)
                } else {
                    Modifier
                },
            )
            .testTag("saved_download_card_${entity.downloadId}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AsyncImage(
                    model = entity.posterUrl,
                    contentDescription = entity.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 50.dp, height = 72.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(ApertureColors.Charcoal),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = entity.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ApertureColors.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (entity.season > 0 && entity.episode > 0) {
                            DownloadBadge("S${entity.season} E${entity.episode}")
                        }
                        if (entity.qualityLabel.isNotBlank()) {
                            DownloadBadge(entity.qualityLabel)
                        }
                        if (entity.audioLabel.isNotBlank() && !entity.audioLabel.equals("Original", ignoreCase = true)) {
                            DownloadBadge(entity.audioLabel)
                        }
                        if (entity.subtitleLabel.isNotBlank()) {
                            DownloadBadge("CC: ${entity.subtitleLabel}")
                        }
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = when (item.status) {
                            DownloadStatus.FAILED -> ApertureColors.ErrorRed
                            DownloadStatus.SUCCESSFUL -> ApertureColors.TextSecondary
                            else -> ApertureColors.TextTertiary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (item.isActive) {
                val trackBg = if (isExpressive) ApertureColors.AccentContainer.copy(alpha = 0.55f) else ApertureColors.CharcoalElevated
                val isPaused = item.status == DownloadStatus.PAUSED
                val barColor = if (isPaused) ApertureColors.TextSecondary else ApertureColors.AccentWhite
                val animate = item.status == DownloadStatus.RUNNING
                when {
                    item.totalBytes > 0L -> {
                        ApertureWavyProgressBar(
                            progress = (item.progressPercent / 100f).coerceIn(0f, 1f),
                            color = barColor,
                            trackColor = trackBg,
                            animateWave = animate,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    isPaused -> {
                        ApertureWavyProgressBar(
                            progress = 0f,
                            color = barColor,
                            trackColor = trackBg,
                            animateWave = false,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    else -> {
                        ApertureWavyProgressBar(
                            progress = null,
                            color = barColor,
                            trackColor = trackBg,
                            animateWave = animate,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            val pillShape = RoundedCornerShape(999.dp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (item.canPauseOrResume && (item.status == DownloadStatus.RUNNING || item.status == DownloadStatus.PENDING)) {
                    TextButton(
                        onClick = onPause,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .apertureFocusRing(shape = pillShape, borderWidth = 2.dp)
                            .testTag("saved_download_pause_${entity.downloadId}"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Pause,
                            contentDescription = "Pause download",
                            tint = ApertureColors.AccentWhite,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Pause",
                            color = ApertureColors.AccentWhite,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                } else if (item.canPauseOrResume && item.status == DownloadStatus.PAUSED) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(pillShape)
                            .apertureFocusRing(shape = pillShape, borderWidth = 2.dp)
                            .clickable(onClick = onResume)
                            .padding(horizontal = 2.dp)
                            .testTag("saved_download_resume_${entity.downloadId}"),
                    ) {
                        Surface(
                            shape = pillShape,
                            color = ApertureColors.AccentWhite,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Resume download",
                                    tint = ApertureColors.OnAccent,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Resume",
                                    color = ApertureColors.OnAccent,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                } else if (item.canPauseOrResume && item.status == DownloadStatus.FAILED) {
                    val canContinuePartial = item.bytesDownloaded > 0L
                    TextButton(
                        onClick = onResume,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .apertureFocusRing(shape = pillShape, borderWidth = 2.dp)
                            .testTag("saved_download_retry_${entity.downloadId}"),
                    ) {
                        Icon(
                            imageVector = if (canContinuePartial) Icons.Rounded.PlayArrow else Icons.Rounded.Refresh,
                            contentDescription = if (canContinuePartial) "Resume download" else "Retry download",
                            tint = ApertureColors.AccentWhite,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (canContinuePartial) "Resume" else "Retry",
                            color = ApertureColors.AccentWhite,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                if (item.status == DownloadStatus.SUCCESSFUL) {
                    TextButton(
                        onClick = onPlayInApp,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .apertureFocusRing(shape = pillShape, borderWidth = 2.dp)
                            .testTag("saved_download_play_${entity.downloadId}"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = ApertureColors.AccentWhite,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Play",
                            color = ApertureColors.AccentWhite,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    IconButton(
                        onClick = onPlayExternally,
                        modifier = Modifier
                            .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                            .testTag("saved_download_external_${entity.downloadId}"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInNew,
                            contentDescription = "Open in external player",
                            tint = ApertureColors.TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                        .testTag("saved_download_delete_${entity.downloadId}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = if (item.isActive) "Cancel download" else "Delete download",
                        tint = ApertureColors.TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadBadge(text: String) {
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    Surface(
        shape = if (isExpressive) RoundedCornerShape(10.dp) else RoundedCornerShape(6.dp),
        color = if (isExpressive) ApertureColors.TertiaryContainer else ApertureColors.CharcoalElevated,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (isExpressive) ApertureColors.OnTertiaryContainer else ApertureColors.TextSecondary,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = if (isExpressive) 8.dp else 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun HistoryCompactBox(
    entry: WatchProgressEntity,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    val allowNsfw = LocalAllowNsfw.current
    if (!allowNsfw && !ContentSafetyFilter.isSafeMetadata(entry.title, entry.detailPath)) return
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    val boxShape = RoundedCornerShape(if (isExpressive) 18.dp else 12.dp)

    GlassPanel(
        shape = boxShape,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 76.dp)
            .clip(boxShape)
            .clickable(onClick = onClick)
            .testTag("saved_history_card_${entry.subjectId}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AsyncImage(
                model = entry.posterUrl,
                contentDescription = entry.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = 46.dp, height = 64.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(ApertureColors.Charcoal),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = ApertureColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (entry.season > 0 && entry.episode > 0) {
                    Text(
                        text = "S${entry.season} • E${entry.episode}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ApertureColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = if (entry.completed) "Completed" else "In Progress",
                    style = MaterialTheme.typography.labelSmall,
                    color = ApertureColors.TextTertiary,
                    maxLines = 1,
                )
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("saved_history_remove_${entry.subjectId}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remove ${entry.title} from history",
                    tint = ApertureColors.TextTertiary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun EmptyLibraryMessage(
    icon: ImageVector,
    message: String,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = ApertureColors.TextTertiary,
                modifier = Modifier.size(40.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = ApertureColors.TextSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}
