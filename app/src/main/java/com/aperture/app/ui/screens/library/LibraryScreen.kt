package com.aperture.app.ui.screens.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items as lazyColumnItems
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
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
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
import com.aperture.app.ui.components.ApertureChip
import com.aperture.app.ui.components.ApertureLoadingIndicator
import com.aperture.app.ui.components.AperturePosterCard
import com.aperture.app.ui.components.ApertureWavyProgressBar
import com.aperture.app.ui.components.ContinueWatchingCard
import com.aperture.app.ui.components.GlassPanel
import com.aperture.app.ui.components.LocalAllowNsfw
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.components.LocalUseGlassUi
import com.aperture.app.ui.components.LocalTvNavMenu
import com.aperture.app.ui.components.LocalUiStyle
import com.aperture.app.ui.components.PillButton
import com.aperture.app.ui.components.SortMenuButton
import com.aperture.app.ui.components.TvCornerNavMenuButton
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.components.tvDpadVerticalFocusExit
import com.aperture.app.ui.screens.details.PlaybackLaunchPayload
import com.aperture.app.ui.theme.ApertureColors
import com.aperture.app.ui.theme.ApertureMotion
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(
    onMediaClick: (MediaItem) -> Unit,
    onResumeClick: (WatchProgressEntity) -> Unit,
    onAddonMediaClick: (addonId: String, item: MediaItem) -> Unit = { _, item -> onMediaClick(item) },
    onPlayDownload: (PlaybackLaunchPayload) -> Unit = {},
    onBrowse: () -> Unit = {},
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val continueWatching by viewModel.continueWatching.collectAsStateWithLifecycle()
    val watchlist by viewModel.watchlist.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val downloadNotice by viewModel.downloadNotice.collectAsStateWithLifecycle()
    val activeProfileLabel by viewModel.activeProfileLabel.collectAsStateWithLifecycle()
    val selectedSource by viewModel.selectedSource.collectAsStateWithLifecycle()
    val trackerSyncStatus by viewModel.trackerSyncStatus.collectAsStateWithLifecycle()
    val isSourceConnected by viewModel.isSourceConnected.collectAsStateWithLifecycle()
    val isLoadingSource by viewModel.isLoadingSource.collectAsStateWithLifecycle()
    val sourceError by viewModel.sourceError.collectAsStateWithLifecycle()
    val sourceNowWatching by viewModel.sourceNowWatching.collectAsStateWithLifecycle()
    val sourceWatchLater by viewModel.sourceWatchLater.collectAsStateWithLifecycle()
    val sourceLiked by viewModel.sourceLiked.collectAsStateWithLifecycle()
    val sourceHistory by viewModel.sourceHistory.collectAsStateWithLifecycle()
    var showSourceMenu by remember { mutableStateOf(false) }
    var infoDownloadItem by remember { mutableStateOf<DownloadItemUi?>(null) }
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

    val tabs = listOf("Now Watching", "Watch Later", "Liked", "Recently Watched", "Downloads")
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var sort by rememberSaveable { mutableStateOf(LibrarySort.RECENT) }
    var filter by rememberSaveable { mutableStateOf("") }
    var confirmClearHistory by remember { mutableStateOf(false) }
    val tabItems = if (selectedTab == 1) watchlist else favorites
    val shownItems = remember(tabItems, sort, filter) { filterAndSort(tabItems, sort, filter) }

    val useGlassUi = LocalUseGlassUi.current
    val rootBackgroundModifier = if (useGlassUi) {
        Modifier.background(
            Brush.verticalGradient(
                colors = listOf(
                    ApertureColors.HeroTopScrim,
                    ApertureColors.HeroBottomScrim,
                    ApertureColors.PureBlack,
                ),
            ),
        )
    } else {
        Modifier.background(ApertureColors.PureBlack)
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(rootBackgroundModifier)
            .statusBarsPadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(start = 20.dp, end = 8.dp)
                .then(if (LocalIsTv.current) Modifier.focusGroup() else Modifier),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (LocalIsTv.current && LocalTvNavMenu.current != null) {
                TvCornerNavMenuButton()
                Spacer(modifier = Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Library - ${selectedSource.label}",
                    style = MaterialTheme.typography.headlineLarge,
                    color = ApertureColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitleText = when (selectedSource) {
                    SavedSource.APERTURE -> activeProfileLabel.orEmpty()
                    SavedSource.TRAKT -> trackerSyncStatus["trakt"].orEmpty().ifBlank { "Synced with Trakt" }
                    SavedSource.SIMKL -> trackerSyncStatus["simkl"].orEmpty().ifBlank { "Synced with SIMKL" }
                    SavedSource.MDBLIST -> trackerSyncStatus["mdblist"].orEmpty().ifBlank { "Synced with MDBList" }
                    SavedSource.ANILIST -> "Aperture Library · AniList"
                }
                if (subtitleText.isNotBlank()) {
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = ApertureColors.TextTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box {
                val isIosLib = LocalUiStyle.current == ApertureUiStyle.IOS
                val pillBg = when {
                    isIosLib && ApertureColors.IsLight -> Color(0xFFECEEF2)
                    else -> Color.White.copy(alpha = 0.12f)
                }
                val pillFg = if (isIosLib) ApertureColors.TextPrimary else Color.White
                Surface(
                    onClick = { showSourceMenu = true },
                    shape = CircleShape,
                    color = pillBg,
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .apertureFocusRing(shape = CircleShape)
                        .testTag("saved_source_switcher_button"),
                ) {
                    Text(
                        text = "${selectedSource.label} ▾",
                        style = MaterialTheme.typography.labelLarge,
                        color = pillFg,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    )
                }
                DropdownMenu(
                    expanded = showSourceMenu,
                    onDismissRequest = { showSourceMenu = false },
                    containerColor = ApertureColors.CharcoalElevated,
                ) {
                    SavedSource.entries.forEach { source ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = source.label,
                                    color = if (source == selectedSource) ApertureColors.TextPrimary else ApertureColors.TextSecondary,
                                    fontWeight = if (source == selectedSource) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                            onClick = {
                                showSourceMenu = false
                                viewModel.selectSource(source)
                            },
                        )
                    }
                }
            }
            when {
                selectedSource != SavedSource.APERTURE -> IconButton(
                    onClick = viewModel::refreshSelectedSource,
                    modifier = Modifier
                        .size(44.dp)
                        .apertureFocusRing(shape = CircleShape),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = ApertureColors.TextPrimary)
                }
                selectedTab in 1..2 && tabItems.isNotEmpty() -> SortMenuButton(
                    selected = sort,
                    options = LibrarySort.entries,
                    label = { it.label },
                    onSelect = { sort = it },
                )
                selectedTab == 3 && history.isNotEmpty() -> TextButton(
                    onClick = { confirmClearHistory = true },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                        .testTag("saved_clear_history_button"),
                ) {
                    Text("Clear all", color = ApertureColors.TextSecondary)
                }
            }
        }

        LazyRow(
            modifier = if (LocalIsTv.current) Modifier.focusGroup() else Modifier,
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            lazyRowItemsIndexed(tabs, key = { _, title -> "saved_tab_$title" }) { index, title ->
                ApertureChip(
                    label = title,
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    modifier = Modifier.testTag("saved_tab_${title.lowercase()}"),
                )
            }
        }

        if (selectedSource == SavedSource.APERTURE && selectedTab in 1..2 && (tabItems.size > FILTER_MIN_ITEMS || filter.isNotEmpty())) {
            OutlinedTextField(
                value = filter,
                onValueChange = { filter = it },
                placeholder = { Text("Find in ${tabs[selectedTab].lowercase()}", color = ApertureColors.TextTertiary) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = ApertureColors.TextTertiary) },
                trailingIcon = if (filter.isEmpty()) {
                    null
                } else {
                    {
                        IconButton(
                            onClick = { filter = "" },
                            modifier = Modifier.apertureFocusRing(shape = CircleShape, borderWidth = 2.dp),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = ApertureColors.TextSecondary)
                        }
                    }
                },
                singleLine = true,
                shape = CircleShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = ApertureColors.CharcoalElevated,
                    unfocusedContainerColor = ApertureColors.Charcoal,
                    focusedBorderColor = ApertureColors.GlassBorder,
                    unfocusedBorderColor = Color.Transparent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
                    .tvDpadVerticalFocusExit()
                    .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                    .testTag("library_filter_input"),
            )
        }

        val libraryContentKey = Pair(selectedSource, selectedTab)
        val isTvLibrary = LocalIsTv.current
        AnimatedContent(
            targetState = libraryContentKey,
            transitionSpec = {
                val (prevSrc, prevTab) = initialState
                val (nextSrc, nextTab) = targetState
                val forward = if (prevSrc == nextSrc) nextTab > prevTab else nextSrc.ordinal > prevSrc.ordinal
                when {
                    isTvLibrary -> fadeIn(tween(140)) togetherWith fadeOut(tween(110))
                    forward ->
                        slideInHorizontally(ApertureMotion.pageSlideSpec()) { fullWidth -> fullWidth } togetherWith
                            slideOutHorizontally(ApertureMotion.pageSlideSpec()) { fullWidth -> -(fullWidth * 28) / 100 }
                    else ->
                        slideInHorizontally(ApertureMotion.pageSlideSpec()) { fullWidth -> -(fullWidth * 28) / 100 } togetherWith
                            slideOutHorizontally(ApertureMotion.pageSlideSpec()) { fullWidth -> fullWidth }
                }
            },
            label = "library_tab_transition",
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { (activeSource, activeTab) ->
        if (activeSource != SavedSource.APERTURE && activeTab in 0..3) {
            when {
                !isSourceConnected -> Box(
                    modifier = Modifier.fillMaxSize().padding(28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BookmarkBorder,
                            contentDescription = null,
                            tint = ApertureColors.TextTertiary,
                            modifier = Modifier.size(44.dp),
                        )
                        Text(
                            text = "Connect to ${selectedSource.label}",
                            style = MaterialTheme.typography.titleLarge,
                            color = ApertureColors.TextPrimary,
                        )
                        Text(
                            text = if (selectedSource == SavedSource.ANILIST) {
                                "AniList account login is not connected. Browse AniList anime & manga from Home."
                            } else {
                                "Connect your ${selectedSource.label} account under Settings → Accounts & sync to view your ${tabs[selectedTab]}."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = ApertureColors.TextSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                isLoadingSource -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    ApertureLoadingIndicator(size = 40.dp, color = ApertureColors.AccentWhite)
                }
                else -> {
                    val remoteItems = when (selectedTab) {
                        0 -> sourceNowWatching
                        1 -> sourceWatchLater
                        2 -> sourceLiked
                        else -> sourceHistory
                    }
                    if (remoteItems.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(28.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = sourceError ?: "Nothing in ${tabs[selectedTab]} on ${selectedSource.label} yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ApertureColors.TextSecondary,
                                textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = if (LocalIsTv.current) 138.dp else 108.dp),
                            contentPadding = PaddingValues(20.dp, 12.dp, 20.dp, 120.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            itemsIndexed(
                                items = remoteItems,
                                key = { idx, item -> "src_${selectedSource.name}_${selectedTab}_${idx}_${item.id}" },
                            ) { _, item ->
                                AperturePosterCard(
                                    item = item,
                                    onClick = {
                                        val targetAddon = selectedSource.catalogAddonId
                                        if (targetAddon != null) {
                                            onAddonMediaClick(targetAddon, item)
                                        } else {
                                            handleMediaClick(item)
                                        }
                                    },
                                    width = if (LocalIsTv.current) 138.dp else 118.dp,
                                )
                            }
                        }
                    }
                }
            }
        } else when (activeTab) {
            0 -> {
                if (continueWatching.isEmpty()) {
                    EmptyLibraryMessage(
                        icon = Icons.Rounded.PlayCircleOutline,
                        message = "Nothing in progress yet. Start watching any title to resume here.",
                        onBrowse = onBrowse,
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 240.dp),
                        contentPadding = PaddingValues(20.dp, 12.dp, 20.dp, 120.dp),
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
                        onBrowse = onBrowse,
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 104.dp),
                        contentPadding = PaddingValues(20.dp, 12.dp, 20.dp, 120.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        itemsIndexed(
                            items = shownItems,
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
                        onBrowse = onBrowse,
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 104.dp),
                        contentPadding = PaddingValues(20.dp, 12.dp, 20.dp, 120.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        itemsIndexed(
                            items = shownItems,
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
                        onBrowse = onBrowse,
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 196.dp),
                        contentPadding = PaddingValues(20.dp, 12.dp, 20.dp, 120.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        item(key = "history_totals", span = { GridItemSpan(maxLineSpan) }) {
                            Text(watchTotals(history), style = MaterialTheme.typography.bodyMedium, color = ApertureColors.TextSecondary)
                        }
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
                        onBrowse = onBrowse,
                    )
                } else if (LocalIsTv.current) {
                    TvDownloadsShowcase(
                        downloads = downloads,
                        onPlayInApp = { item -> viewModel.playDownloadInApp(item, onPlayDownload) },
                        onPause = { item -> viewModel.pauseDownload(item) },
                        onResume = { item -> viewModel.resumeDownload(item) },
                        onDelete = { item -> viewModel.deleteDownload(item) },
                        onShowInfo = { item -> infoDownloadItem = item },
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 260.dp),
                        contentPadding = PaddingValues(20.dp, 12.dp, 20.dp, 120.dp),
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
                                onShowInfo = { infoDownloadItem = item },
                            )
                        }
                    }
                }
            }
        }
        }
        }

        if (selectedSource == SavedSource.APERTURE && selectedTab in 1..2 && tabItems.isNotEmpty() && shownItems.isEmpty()) {
            Text(
                text = "Nothing here matches \"${filter.trim()}\"",
                style = MaterialTheme.typography.bodyLarge,
                color = ApertureColors.TextSecondary,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 32.dp),
            )
        }

        infoDownloadItem?.let { infoItem ->
            TvDownloadInfoDialog(
                item = infoItem,
                onPlay = {
                    infoDownloadItem = null
                    viewModel.playDownloadInApp(infoItem, onPlayDownload)
                },
                onDelete = {
                    infoDownloadItem = null
                    viewModel.deleteDownload(infoItem)
                },
                onDismiss = { infoDownloadItem = null },
            )
        }

        if (confirmClearHistory) {
            AlertDialog(
                onDismissRequest = { confirmClearHistory = false },
                containerColor = ApertureColors.CharcoalElevated,
                title = { Text("Clear watch history?") },
                text = { Text("This also removes your saved positions in Continue. It can't be undone.") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirmClearHistory = false
                            viewModel.clearHistory()
                        },
                        modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
                    ) { Text("Clear", color = ApertureColors.ErrorRed) }
                },
                dismissButton = {
                    TextButton(
                        onClick = { confirmClearHistory = false },
                        modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
                    ) { Text("Cancel", color = ApertureColors.TextPrimary) }
                },
            )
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
    onShowInfo: () -> Unit = {},
) {
    val allowNsfw = LocalAllowNsfw.current
    val isTv = LocalIsTv.current
    val entity = item.entity
    if (!allowNsfw && !ContentSafetyFilter.isSafeMetadata(entity.title, entity.detailPath)) return

    if (isTv && item.status == DownloadStatus.SUCCESSFUL) {
        TvDownloadedVideoCard(
            item = item,
            onPlay = onPlayInApp,
            onDelete = onDelete,
            onInfo = onShowInfo,
        )
        return
    }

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
                    Modifier
                        .apertureFocusRing(shape = cardShape, borderWidth = 2.dp)
                        .clickable(onClick = onPlayInApp)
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
                val trackBg = if (isExpressive) MaterialTheme.colorScheme.secondaryContainer else ApertureColors.CharcoalElevated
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TvDownloadsShowcase(
    downloads: List<DownloadItemUi>,
    onPlayInApp: (DownloadItemUi) -> Unit,
    onPause: (DownloadItemUi) -> Unit,
    onResume: (DownloadItemUi) -> Unit,
    onDelete: (DownloadItemUi) -> Unit,
    onShowInfo: (DownloadItemUi) -> Unit,
) {
    val safeIndex = remember { mutableIntStateOf(0) }
    val selectedIndex = safeIndex.intValue.coerceIn(0, (downloads.size - 1).coerceAtLeast(0))
    LaunchedEffect(downloads.size) {
        if (downloads.isNotEmpty() && safeIndex.intValue >= downloads.size) {
            safeIndex.intValue = downloads.lastIndex
        }
    }
    val selectedItem = downloads.getOrNull(selectedIndex) ?: return
    val entity = selectedItem.entity
    val primaryActionRequester = remember { FocusRequester() }
    val posterRequesters = remember { mutableMapOf<Long, FocusRequester>() }
    val rowState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE

    LaunchedEffect(selectedIndex) {
        runCatching { rowState.animateScrollToItem(selectedIndex) }
    }

    val moveToMovie: (Int, Boolean) -> Unit = { targetIdx, focusPrimaryAction ->
        val clamped = targetIdx.coerceIn(0, downloads.lastIndex)
        safeIndex.intValue = clamped
        val targetId = downloads[clamped].entity.downloadId
        scope.launch {
            runCatching { rowState.animateScrollToItem(clamped) }
            kotlinx.coroutines.delay(50L)
            if (focusPrimaryAction) {
                runCatching { primaryActionRequester.requestFocus() }
            } else {
                runCatching { posterRequesters[targetId]?.requestFocus() }
            }
        }
    }

    val statusText = when (selectedItem.status) {
        DownloadStatus.PENDING -> "Queued…"
        DownloadStatus.RUNNING -> {
            val down = MediaDownloadManager.formatBytes(selectedItem.bytesDownloaded)
            val total = MediaDownloadManager.formatBytes(selectedItem.totalBytes)
            when {
                down.isNotBlank() && total.isNotBlank() -> "${selectedItem.progressPercent}% · $down / $total"
                else -> "Downloading ${selectedItem.progressPercent}%"
            }
        }
        DownloadStatus.PAUSED -> {
            val down = MediaDownloadManager.formatBytes(selectedItem.bytesDownloaded)
            val base = if (down.isNotBlank()) "Paused · $down" else "Paused"
            if (!selectedItem.isResumable && selectedItem.bytesDownloaded > 0L) "$base · Restarts on resume" else base
        }
        DownloadStatus.FAILED -> selectedItem.errorMessage.ifBlank { "Download failed" }
        DownloadStatus.SUCCESSFUL -> {
            val total = MediaDownloadManager.formatBytes(selectedItem.totalBytes)
            if (total.isNotBlank()) "Ready to watch · $total" else "Ready to watch"
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(22.dp),
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 14.dp)
            .padding(bottom = 28.dp),
    ) {
        // Selected download spotlight with big poster and inline focusable controls.
        Row(
            horizontalArrangement = Arrangement.spacedBy(22.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(if (isExpressive) 26.dp else 18.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .padding(18.dp)
                .testTag("tv_download_spotlight_${entity.downloadId}"),
        ) {
            AsyncImage(
                model = entity.posterUrl,
                contentDescription = entity.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = 132.dp, height = 192.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(ApertureColors.Charcoal),
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = entity.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DownloadBadge("${selectedIndex + 1} of ${downloads.size}")
                    if (entity.season > 0 && entity.episode > 0) {
                        DownloadBadge("S${entity.season} E${entity.episode}")
                    }
                    if (entity.qualityLabel.isNotBlank()) {
                        DownloadBadge(entity.qualityLabel)
                    }
                }

                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = when (selectedItem.status) {
                        DownloadStatus.FAILED -> Color(0xFFFF8A80)
                        DownloadStatus.SUCCESSFUL -> Color(0xFFA5D6A7)
                        else -> Color.White.copy(alpha = 0.80f)
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                if (selectedItem.status == DownloadStatus.RUNNING ||
                    selectedItem.status == DownloadStatus.PENDING ||
                    selectedItem.status == DownloadStatus.PAUSED
                ) {
                    ApertureWavyProgressBar(
                        progress = if (selectedItem.status == DownloadStatus.PENDING) null else selectedItem.progressPercent / 100f,
                        animateWave = selectedItem.status == DownloadStatus.RUNNING,
                        height = 10.dp,
                        modifier = Modifier.fillMaxWidth(0.75f),
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                val actions = buildList {
                    when (selectedItem.status) {
                        DownloadStatus.SUCCESSFUL -> {
                            add(Triple("Play", Icons.Rounded.PlayArrow) { onPlayInApp(selectedItem) })
                            add(Triple("Info", Icons.Rounded.Info) { onShowInfo(selectedItem) })
                            add(Triple("Delete", Icons.Rounded.DeleteOutline) { onDelete(selectedItem) })
                        }
                        DownloadStatus.RUNNING, DownloadStatus.PENDING -> {
                            add(Triple("Pause", Icons.Rounded.Pause) { onPause(selectedItem) })
                            add(Triple("Delete", Icons.Rounded.DeleteOutline) { onDelete(selectedItem) })
                        }
                        DownloadStatus.PAUSED, DownloadStatus.FAILED -> {
                            add(Triple("Resume", Icons.Rounded.PlayArrow) { onResume(selectedItem) })
                            add(Triple("Delete", Icons.Rounded.DeleteOutline) { onDelete(selectedItem) })
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    actions.forEachIndexed { idx, (label, icon, handler) ->
                        val isFirst = idx == 0
                        val isLast = idx == actions.lastIndex
                        val isDelete = label == "Delete"
                        TvDownloadSpotlightButton(
                            icon = icon,
                            label = label,
                            isPrimary = isFirst,
                            accentTint = if (isDelete) Color(0xFFFF6B6B) else Color.White,
                            focusRequester = if (isFirst) primaryActionRequester else null,
                            onClick = handler,
                            modifier = Modifier
                                .onPreviewKeyEvent { event ->
                                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    when {
                                        isLast && event.key == Key.DirectionRight && selectedIndex < downloads.lastIndex -> {
                                            moveToMovie(selectedIndex + 1, true)
                                            true
                                        }
                                        isFirst && event.key == Key.DirectionLeft && selectedIndex > 0 -> {
                                            moveToMovie(selectedIndex - 1, true)
                                            true
                                        }
                                        event.key == Key.DirectionDown -> {
                                            val targetId = downloads[selectedIndex].entity.downloadId
                                            runCatching { posterRequesters[targetId]?.requestFocus() }
                                            true
                                        }
                                        else -> false
                                    }
                                }
                                .testTag("saved_download_${label.lowercase()}_${entity.downloadId}"),
                        )
                    }
                }

                Text(
                    text = "◄ ► Slide options & movies  ·  ▼ Browse posters  ·  OK to select",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.48f),
                )
            }
        }

        Text(
            text = "Downloaded Library (${downloads.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = ApertureColors.TextPrimary,
        )

        LazyRow(
            state = rowState,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(vertical = 8.dp, horizontal = 4.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            lazyRowItemsIndexed(
                items = downloads,
                key = { idx, item -> "tv_dl_poster_${idx}_${item.entity.downloadId}" },
            ) { idx, item ->
                val isSelected = idx == selectedIndex
                val posterReq = posterRequesters.getOrPut(item.entity.downloadId) { FocusRequester() }
                var isPosterFocused by remember { mutableStateOf(false) }
                val posterScale by animateFloatAsState(
                    targetValue = when {
                        isPosterFocused -> 1.12f
                        isSelected -> 1.06f
                        else -> 0.96f
                    },
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
                    label = "tv_dl_poster_scale",
                )
                val posterAlpha by animateFloatAsState(
                    targetValue = if (isPosterFocused || isSelected) 1f else 0.62f,
                    animationSpec = tween(140),
                    label = "tv_dl_poster_alpha",
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .width(126.dp)
                        .zIndex(if (isPosterFocused) 3f else if (isSelected) 1f else 0f)
                        .graphicsLayer {
                            scaleX = posterScale
                            scaleY = posterScale
                            alpha = posterAlpha
                        }
                        .focusRequester(posterReq)
                        .onFocusChanged { state ->
                            isPosterFocused = state.isFocused
                            if (state.isFocused) safeIndex.intValue = idx
                        }
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                                runCatching { primaryActionRequester.requestFocus() }
                                true
                            } else {
                                false
                            }
                        }
                        .clickable(
                            role = Role.Button,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                safeIndex.intValue = idx
                                scope.launch {
                                    kotlinx.coroutines.delay(40L)
                                    runCatching { primaryActionRequester.requestFocus() }
                                }
                            },
                        )
                        .testTag("saved_download_card_${item.entity.downloadId}"),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(182.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(ApertureColors.Charcoal),
                    ) {
                        AsyncImage(
                            model = item.entity.posterUrl,
                            contentDescription = item.entity.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (isPosterFocused) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.White.copy(alpha = 0.08f)),
                            )
                        }
                        if (item.status == DownloadStatus.RUNNING || item.status == DownloadStatus.PAUSED) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .background(Color(0xCC0A0B0F))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = if (item.status == DownloadStatus.PAUSED) "Paused" else "${item.progressPercent}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                    Text(
                        text = item.entity.title,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected || isPosterFocused) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected || isPosterFocused) Color.White else ApertureColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun TvDownloadSpotlightButton(
    icon: ImageVector,
    label: String,
    isPrimary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentTint: Color = Color.White,
    focusRequester: FocusRequester? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val isFocused by interaction.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.12f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "tv_dl_spotlight_btn_scale",
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(50))
            .background(
                when {
                    isFocused -> Color.White
                    isPrimary -> ApertureColors.AccentContainer.copy(alpha = 0.90f)
                    else -> Color.White.copy(alpha = 0.14f)
                },
            )
            .clickable(
                role = Role.Button,
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = when {
                isFocused -> Color(0xFF0A0B0E)
                isPrimary -> ApertureColors.OnAccentContainer
                else -> accentTint
            },
            modifier = Modifier.size(19.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = when {
                isFocused -> Color(0xFF0A0B0E)
                isPrimary -> ApertureColors.OnAccentContainer
                else -> Color.White
            },
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TvDownloadedVideoCard(
    item: DownloadItemUi,
    onPlay: () -> Unit,
    onDelete: () -> Unit,
    onInfo: () -> Unit,
) {
    val entity = item.entity
    val size = MediaDownloadManager.formatBytes(item.totalBytes)
    val statusText = if (size.isNotBlank()) "Ready • $size" else "Ready"
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    val cardShape = RoundedCornerShape(if (isExpressive) 20.dp else 14.dp)

    var isCardFocused by remember { mutableStateOf(false) }
    var actionsExpanded by remember { mutableStateOf(false) }
    val cardRequester = remember { FocusRequester() }
    val playActionRequester = remember { FocusRequester() }

    LaunchedEffect(actionsExpanded) {
        if (actionsExpanded) {
            kotlinx.coroutines.delay(40L)
            runCatching { playActionRequester.requestFocus() }
        }
    }

    BackHandler(enabled = actionsExpanded) {
        actionsExpanded = false
        runCatching { cardRequester.requestFocus() }
    }

    val cardScale by animateFloatAsState(
        targetValue = if (isCardFocused || actionsExpanded) 1.04f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "tv_dl_card_scale",
    )
    val cardBgAlpha by animateFloatAsState(
        targetValue = if (isCardFocused || actionsExpanded) 0.16f else 0.08f,
        animationSpec = tween(140),
        label = "tv_dl_card_bg",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (isCardFocused || actionsExpanded) 2f else 0f)
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(cardRequester)
                .onFocusChanged { state ->
                    isCardFocused = state.isFocused
                }
                .clip(cardShape)
                .background(Color.White.copy(alpha = cardBgAlpha))
                .clickable(
                    role = Role.Button,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { actionsExpanded = !actionsExpanded },
                )
                .padding(12.dp)
                .testTag("saved_download_card_${entity.downloadId}"),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AsyncImage(
                    model = entity.posterUrl,
                    contentDescription = entity.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 52.dp, height = 74.dp)
                        .clip(RoundedCornerShape(10.dp))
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
                        color = if (isCardFocused || actionsExpanded) Color.White else ApertureColors.TextPrimary,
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
                    }
                    Text(
                        text = if (isCardFocused && !actionsExpanded) "$statusText • OK for options" else statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isCardFocused || actionsExpanded) Color.White.copy(alpha = 0.80f) else ApertureColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Small floating action box near the card when remote focuses or opens it — no outline, just bigger + brighter.
        androidx.compose.animation.AnimatedVisibility(
            visible = actionsExpanded,
            enter = fadeIn(tween(130)) + scaleIn(initialScale = 0.92f),
            exit = fadeOut(tween(110)) + scaleOut(targetScale = 0.92f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
                .onFocusChanged { state ->
                    if (!state.hasFocus && actionsExpanded && !isCardFocused) {
                        actionsExpanded = false
                    }
                },
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xF0101218))
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .testTag("saved_download_tv_box_${entity.downloadId}"),
            ) {
                TvDownloadQuickAction(
                    icon = Icons.Rounded.PlayArrow,
                    label = "Play",
                    focusRequester = playActionRequester,
                    onClick = {
                        actionsExpanded = false
                        onPlay()
                    },
                    modifier = Modifier.testTag("saved_download_play_${entity.downloadId}"),
                )
                TvDownloadQuickAction(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "Delete",
                    accentTint = Color(0xFFFF6B6B),
                    onClick = {
                        actionsExpanded = false
                        onDelete()
                    },
                    modifier = Modifier.testTag("saved_download_delete_${entity.downloadId}"),
                )
                TvDownloadQuickAction(
                    icon = Icons.Rounded.Info,
                    label = "Info",
                    onClick = {
                        actionsExpanded = false
                        onInfo()
                    },
                    modifier = Modifier.testTag("saved_download_info_${entity.downloadId}"),
                )
            }
        }
    }
}

@Composable
private fun TvDownloadQuickAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentTint: Color = Color.White,
    focusRequester: FocusRequester? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val isFocused by interaction.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.14f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "tv_dl_action_scale",
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (isFocused) Color.White.copy(alpha = 0.94f) else Color.White.copy(alpha = 0.14f),
            )
            .clickable(
                role = Role.Button,
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (isFocused) Color(0xFF0C0D10) else accentTint,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (isFocused) Color(0xFF0C0D10) else Color.White,
            maxLines = 1,
        )
    }
}

@Composable
private fun TvDownloadInfoDialog(
    item: DownloadItemUi,
    onPlay: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val entity = item.entity
    val closeRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(40L)
        runCatching { closeRequester.requestFocus() }
    }
    val size = MediaDownloadManager.formatBytes(item.totalBytes).ifBlank { "Unknown" }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xF2101218))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = entity.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (entity.season > 0 && entity.episode > 0) {
                    TvDownloadInfoRow("Episode", "Season ${entity.season} · Episode ${entity.episode}")
                }
                if (entity.qualityLabel.isNotBlank()) TvDownloadInfoRow("Quality", entity.qualityLabel)
                if (entity.audioLabel.isNotBlank()) TvDownloadInfoRow("Audio", entity.audioLabel)
                if (entity.subtitleLabel.isNotBlank()) TvDownloadInfoRow("Subtitles", entity.subtitleLabel)
                TvDownloadInfoRow("Size", size)
                if (entity.fileName.isNotBlank()) TvDownloadInfoRow("File", entity.fileName)
                if (entity.relativePath.isNotBlank()) TvDownloadInfoRow("Folder", entity.relativePath)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                TvDownloadQuickAction(
                    icon = Icons.Rounded.PlayArrow,
                    label = "Play",
                    onClick = onPlay,
                )
                TvDownloadQuickAction(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "Delete",
                    accentTint = Color(0xFFFF6B6B),
                    onClick = onDelete,
                )
                TvDownloadQuickAction(
                    icon = Icons.Rounded.Close,
                    label = "Close",
                    focusRequester = closeRequester,
                    onClick = onDismiss,
                )
            }
        }
    }
}

@Composable
private fun TvDownloadInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.58f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 16.dp),
        )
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
            .apertureFocusRing(shape = boxShape, borderWidth = 2.dp)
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
                    .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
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
    onBrowse: () -> Unit,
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
            PillButton(
                label = "Find something to watch",
                icon = Icons.Rounded.Search,
                onClick = onBrowse,
                prominent = true,
                modifier = Modifier.padding(top = 8.dp).testTag("library_browse_button"),
            )
        }
    }
}

/** "12 finished · 5h 40m watched" */
internal fun watchTotals(history: List<WatchProgressEntity>): String {
    val minutes = history.sumOf { it.positionMs.coerceAtLeast(0L) } / 60_000L
    val time = if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m"
    return "${history.count { it.completed }} finished  ·  $time watched"
}

private const val FILTER_MIN_ITEMS = 9

internal enum class LibrarySort(val label: String) {
    RECENT("Recently added"),
    TITLE("Title"),
    RATING("Rating"),
    YEAR("Newest release"),
}

/** Expects [items] newest first, as the library stores them. */
internal fun filterAndSort(items: List<MediaItem>, sort: LibrarySort, filter: String): List<MediaItem> {
    val query = filter.trim()
    val matches = if (query.isEmpty()) items else items.filter { it.title.contains(query, ignoreCase = true) }
    return when (sort) {
        LibrarySort.RECENT -> matches
        LibrarySort.TITLE -> matches.sortedBy { it.title.lowercase() }
        LibrarySort.RATING -> matches.sortedByDescending { it.rating.toDoubleOrNull() ?: 0.0 }
        LibrarySort.YEAR -> matches.sortedByDescending { it.releaseYear.take(4).toIntOrNull() ?: 0 }
    }
}
