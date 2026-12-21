package com.aperture.app.ui.screens.addon

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.aperture.app.R
import com.aperture.app.data.addon.AddonHubConfig
import com.aperture.app.data.local.WatchProgressEntity
import com.aperture.app.domain.model.MediaItem
import com.aperture.app.ui.components.ApertureBrandMark
import com.aperture.app.ui.components.AperturePosterCard
import com.aperture.app.ui.components.ApertureSearchResultCard
import com.aperture.app.ui.components.ContinueWatchingCard
import com.aperture.app.ui.components.GlassPanel
import com.aperture.app.ui.components.InlineErrorRetryCard
import com.aperture.app.ui.components.LocalUseGlassUi
import com.aperture.app.ui.components.MediaHorizontalRow
import com.aperture.app.ui.components.SkeletonStructuredRow
import com.aperture.app.ui.components.adaptivePosterColumns
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.screens.details.PlaybackLaunchPayload
import com.aperture.app.ui.screens.home.ActiveAddonPill
import com.aperture.app.ui.screens.player.EmbedPlaybackPayload
import com.aperture.app.ui.theme.ApertureColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddonBrowserScreen(
    onBack: () -> Unit,
    onOpenAddonsSettings: () -> Unit,
    onLaunchPlayer: (PlaybackLaunchPayload) -> Unit,
    onLaunchEmbedPlayer: (EmbedPlaybackPayload) -> Unit,
    addonIdOverride: String? = null,
    isHostedInHome: Boolean = false,
    onActiveAddonClick: (() -> Unit)? = null,
    viewModel: AddonBrowserViewModel = hiltViewModel(),
) {
    LaunchedEffect(addonIdOverride) {
        if (!addonIdOverride.isNullOrBlank()) {
            viewModel.setTargetAddonId(addonIdOverride)
        }
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val continueWatching by viewModel.continueWatching.collectAsStateWithLifecycle()
    val recentlyWatched by viewModel.recentlyWatched.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    val activeAddonLogoRes = state.addon?.manifest?.let { manifest ->
        when {
            AddonHubConfig.isMovieBoxAddon(manifest.id, manifest.name) -> R.drawable.ic_aperture_logo
            AddonHubConfig.isAniPmAddon(manifest.id, manifest.name) -> R.drawable.ic_anipm_logo
            else -> null
        }
    }
    val addonDisplayName = state.addon?.manifest?.let { AddonHubConfig.displayNameFor(it) }.orEmpty()

    val openRepoWebsite = {
        runCatching { uriHandler.openUri(AddonHubConfig.ADDONS_REPO_URL) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ApertureColors.PureBlack)
            .then(if (isHostedInHome) Modifier else Modifier.navigationBarsPadding()),
    ) {
        when {
            !state.hasLoadedAddons -> {
                CircularProgressIndicator(
                    color = ApertureColors.AccentWhite,
                    modifier = Modifier
                        .size(36.dp)
                        .align(Alignment.Center),
                )
            }

            state.addon == null -> {
                if (!isHostedInHome) {
                    BackHandler(onBack = onBack)
                }
                AddonGateScreen(
                    title = if (viewModel.isAniPmTarget) "Add Ani.pm addon first" else "Add addon first",
                    message = if (viewModel.isAniPmTarget) {
                        "Install the Ani.pm JSON manifest from the Aperture addons website to load its content natively inside Aperture."
                    } else {
                        "Install this addon's JSON manifest from the addons website before opening it."
                    },
                    primaryLabel = "Go to Addons Website",
                    onPrimaryClick = { openRepoWebsite() },
                    showQuickInstall = viewModel.isAniPmTarget,
                    isInstalling = state.isInstalling,
                    installError = state.installError,
                    onQuickInstall = viewModel::installDefaultAniPm,
                    onOpenSettings = onOpenAddonsSettings,
                    onBack = onBack,
                )
            }

            !state.addon!!.isEnabled -> {
                if (!isHostedInHome) {
                    BackHandler(onBack = onBack)
                }
                AddonGateScreen(
                    title = "${state.addon!!.manifest.name} is turned off",
                    message = "Enable this addon to load its catalog and episodes inside Aperture.",
                    primaryLabel = "Enable Addon",
                    onPrimaryClick = viewModel::enableAddon,
                    showQuickInstall = false,
                    isInstalling = false,
                    installError = null,
                    onQuickInstall = {},
                    onOpenSettings = onOpenAddonsSettings,
                    onBack = onBack,
                    secondaryExternalLabel = "Go to Addons Website",
                    onSecondaryExternalClick = { openRepoWebsite() },
                )
            }

            state.selectedItem != null -> {
                val item = state.selectedItem!!
                AddonDetailView(
                    addonName = state.addon!!.manifest.name,
                    item = item,
                    aniListMeta = state.selectedAniListMeta,
                    detail = state.selectedDetail,
                    stremioMeta = state.stremioMeta,
                    selectedSeason = state.stremioSelectedSeason,
                    onSelectSeason = viewModel::selectStremioSeason,
                    isStremioAddon = state.isStremioAddon,
                    isLoadingDetail = state.isLoadingDetail,
                    matchStatus = state.matchStatus,
                    preferredLanguage = state.preferredLanguage,
                    preferredQuality = state.preferredQuality,
                    onSelectLanguage = viewModel::setPreferredLanguage,
                    onSelectQuality = viewModel::setPreferredQuality,
                    isResolvingPlayback = state.isResolvingPlayback,
                    resolvingEpisode = state.resolvingEpisode,
                    retryEpisode = state.fallbackEmbedPayload?.episode ?: 1,
                    playbackError = state.playbackError,
                    hasFallbackEmbed = state.fallbackEmbedPayload != null,
                    onDismissPlaybackError = viewModel::clearPlaybackError,
                    onLaunchFallbackEmbed = {
                        state.fallbackEmbedPayload?.let {
                            viewModel.clearPlaybackError()
                            onLaunchEmbedPlayer(it)
                        }
                    },
                    downloadingEpisode = state.downloadingEpisode,
                    downloadStatusMessage = state.downloadStatusMessage,
                    downloadedEpisodes = state.downloadedEpisodes,
                    onDismissDownloadStatus = viewModel::clearDownloadStatus,
                    onDownloadEpisode = { epNum ->
                        viewModel.downloadEpisode(
                            item = item,
                            detail = state.selectedDetail,
                            episode = epNum,
                            meta = state.selectedAniListMeta,
                        )
                    },
                    onPlayEpisode = { epNum ->
                        viewModel.playEpisodeInNativePlayer(
                            item = item,
                            detail = state.selectedDetail,
                            episode = epNum,
                            meta = state.selectedAniListMeta,
                            onLaunchNativePlayer = onLaunchPlayer,
                        )
                    },
                    onBack = viewModel::closeItemDetail,
                    bottomContentPadding = if (isHostedInHome) 110.dp else 44.dp,
                )
            }

            else -> {
                BackHandler(enabled = !isHostedInHome || state.isSearchActive) {
                    if (state.isSearchActive) viewModel.toggleSearch(false)
                    else onBack()
                }
                NativeAddonHomeContent(
                    addonName = addonDisplayName.ifBlank { state.addon!!.manifest.name },
                    activeAddonLogoRes = activeAddonLogoRes,
                    isHostedInHome = isHostedInHome,
                    onActiveAddonClick = onActiveAddonClick,
                    state = state,
                    continueWatching = continueWatching,
                    recentlyWatched = recentlyWatched,
                    filterChips = viewModel.filterChipsFor(state),
                    sortOptions = viewModel.sortOptions,
                    onBack = onBack,
                    onRefresh = viewModel::refreshFeed,
                    onSelectFilter = viewModel::selectFilter,
                    onSelectSort = viewModel::selectSort,
                    onLoadMoreFilter = viewModel::loadMoreFilterItems,
                    onToggleSearch = viewModel::toggleSearch,
                    onSearchQueryChange = viewModel::onSearchQueryChange,
                    onSearchSubmit = viewModel::submitSearch,
                    onLoadMoreSearch = viewModel::loadMoreSearchResults,
                    onOpenItem = viewModel::openItemDetail,
                    onResumeItem = viewModel::openProgressEntry,
                    onRemoveContinueWatching = { entry ->
                        viewModel.removeContinueWatchingItem(entry) { removed ->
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
                    onRemoveRecentlyWatched = { item ->
                        viewModel.removeRecentlyWatchedItem(item) { removedEntries ->
                            scope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                val res = snackbarHostState.showSnackbar(
                                    message = "Removed ${item.title}",
                                    actionLabel = if (removedEntries.isNotEmpty()) "Undo" else null,
                                    duration = SnackbarDuration.Short,
                                )
                                if (res == SnackbarResult.ActionPerformed && removedEntries.isNotEmpty()) {
                                    viewModel.restoreProgressEntries(removedEntries)
                                }
                            }
                        }
                    },
                    onQuickPlay = { item ->
                        viewModel.playEpisodeInNativePlayer(
                            item = item,
                            detail = null,
                            episode = 1,
                            onLaunchNativePlayer = onLaunchPlayer,
                        )
                    },
                )
            }
        }

        // Resolving overlay when launching from hero banner on browse screen
        if (state.selectedItem == null && state.isResolvingPlayback) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.62f)),
                contentAlignment = Alignment.Center,
            ) {
                GlassPanel(shape = RoundedCornerShape(18.dp)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(
                            color = ApertureColors.AccentWhite,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "Opening in Aperture Player...",
                            style = MaterialTheme.typography.labelLarge,
                            color = ApertureColors.TextPrimary,
                        )
                    }
                }
            }
        }

        // Clean fallback notice if a hero banner quick-play title isn't in direct streams
        if (state.selectedItem == null && state.playbackError != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = if (isHostedInHome) 96.dp else 24.dp),
            ) {
                GlassPanel(shape = RoundedCornerShape(16.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = state.playbackError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = ApertureColors.TextPrimary,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            state.fallbackEmbedPayload?.let { fallback ->
                                TextButton(
                                    onClick = {
                                        viewModel.clearPlaybackError()
                                        onLaunchEmbedPlayer(fallback)
                                    },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                ) {
                                    Text("Try Embed", color = ApertureColors.AccentWhite)
                                }
                            }
                            TextButton(
                                onClick = viewModel::clearPlaybackError,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            ) {
                                Text("Dismiss", color = ApertureColors.TextSecondary)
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
                .padding(horizontal = 16.dp, vertical = if (isHostedInHome) 92.dp else 20.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NativeAddonHomeContent(
    addonName: String,
    activeAddonLogoRes: Int?,
    isHostedInHome: Boolean,
    onActiveAddonClick: (() -> Unit)?,
    state: AddonBrowserUiState,
    continueWatching: List<WatchProgressEntity>,
    recentlyWatched: List<MediaItem>,
    filterChips: List<String>,
    sortOptions: List<Pair<String, String>>,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSelectFilter: (String) -> Unit,
    onSelectSort: (String) -> Unit,
    onLoadMoreFilter: () -> Unit,
    onToggleSearch: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onLoadMoreSearch: () -> Unit,
    onOpenItem: (MediaItem) -> Unit,
    onResumeItem: (WatchProgressEntity) -> Unit,
    onRemoveContinueWatching: (WatchProgressEntity) -> Unit,
    onRemoveRecentlyWatched: (MediaItem) -> Unit,
    onQuickPlay: (MediaItem) -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val useGlassUi = LocalUseGlassUi.current

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val gridColumns = adaptivePosterColumns(maxWidth)
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = if (isHostedInHome) 114.dp else 36.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
            // Hero Banner (matches Aperture HomeScreen) when browsing Home feed
            if (!state.isSearchActive && state.featuredBanners.isNotEmpty()) {
                item(key = "addon_hero_banners") {
                    AddonHeroBannerPager(
                        addonName = addonName,
                        activeAddonLogoRes = activeAddonLogoRes,
                        isHostedInHome = isHostedInHome,
                        onActiveAddonClick = onActiveAddonClick,
                        banners = state.featuredBanners,
                        onBack = onBack,
                        onSearchClick = { onToggleSearch(true) },
                        onWatchClick = onQuickPlay,
                        onDetailsClick = onOpenItem,
                    )
                }
            } else {
                // Clean native top header when searching or before hero loads
                item(key = "addon_top_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(
                                horizontal = if (isHostedInHome && !state.isSearchActive) 16.dp else 8.dp,
                                vertical = 10.dp,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        if (isHostedInHome && !state.isSearchActive) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                ApertureBrandMark()
                                ActiveAddonPill(
                                    addonName = addonName,
                                    logoRes = activeAddonLogoRes,
                                    onClick = { onActiveAddonClick?.invoke() },
                                )
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                IconButton(
                                    onClick = {
                                        if (state.isSearchActive) onToggleSearch(false) else onBack()
                                    },
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                        .testTag("addon_browser_back_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Back",
                                        tint = ApertureColors.AccentWhite,
                                    )
                                }
                                Text(
                                    text = addonName,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = ApertureColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (!state.isSearchActive) {
                            if (isHostedInHome) {
                                Surface(
                                    onClick = { onToggleSearch(true) },
                                    shape = RoundedCornerShape(50),
                                    color = Color.Black.copy(alpha = 0.58f),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .apertureFocusRing(shape = RoundedCornerShape(50), borderWidth = 2.dp)
                                        .border(0.75.dp, ApertureColors.GlassBorder, RoundedCornerShape(50))
                                        .testTag("addon_search_open_button"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = "Search $addonName",
                                            tint = ApertureColors.AccentWhite,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = "Search",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = ApertureColors.TextPrimary,
                                        )
                                    }
                                }
                            } else {
                                IconButton(
                                    onClick = { onToggleSearch(true) },
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                        .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                                        .testTag("addon_search_open_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = "Search $addonName",
                                        tint = ApertureColors.AccentWhite,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Native Search bar (shown when toggled active)
            if (state.isSearchActive) {
                item(key = "addon_search_bar") {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("Search $addonName...") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = ApertureColors.TextSecondary,
                            )
                        },
                        trailingIcon = {
                            if (state.searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { onSearchQueryChange("") },
                                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Clear,
                                        contentDescription = "Clear search",
                                        tint = ApertureColors.TextSecondary,
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                keyboard?.hide()
                                onSearchSubmit()
                            },
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .testTag("addon_catalog_search_input"),
                    )
                }

                when {
                    state.isSearching -> {
                        item(key = "addon_search_loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(color = ApertureColors.AccentWhite)
                            }
                        }
                    }

                    state.searchResults.isNotEmpty() -> {
                        itemsIndexed(
                            items = state.searchResults,
                            key = { idx, item -> "search_${idx}_${item.id}" },
                        ) { _, item ->
                            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                ApertureSearchResultCard(
                                    item = item,
                                    onClick = { onOpenItem(item) },
                                )
                            }
                        }
                        if (state.useAniListCatalog && state.searchHasNextPage) {
                            item(key = "addon_search_load_more") {
                                LoadMoreButton(
                                    isLoading = state.isLoadingMoreSearch,
                                    onClick = onLoadMoreSearch,
                                    testTag = "addon_search_load_more_button",
                                )
                            }
                        }
                    }

                    state.hasSearched -> {
                        item(key = "addon_search_empty") {
                            Text(
                                text = state.searchError ?: "No titles found.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ApertureColors.TextSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 32.dp),
                            )
                        }
                    }
                }
            } else {
                // Genre Filter Chip Bar (identical to HomeScreen)
                item(key = "addon_filter_bar") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(filterChips, key = { "addon_chip_$it" }) { chip ->
                            val selected = state.selectedFilter == chip
                            val chipShape = RoundedCornerShape(if (useGlassUi) 24.dp else 8.dp)
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectFilter(chip) },
                                label = { Text(chip) },
                                shape = chipShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ApertureColors.AccentWhite,
                                    selectedLabelColor = ApertureColors.PureBlack,
                                    containerColor = if (useGlassUi) Color(0x8A17171D) else ApertureColors.Charcoal,
                                    labelColor = ApertureColors.TextSecondary,
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = if (useGlassUi) Color.White.copy(alpha = 0.16f) else ApertureColors.GlassBorderSubtle,
                                ),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .apertureFocusRing(shape = chipShape, borderWidth = 2.dp)
                                    .testTag("addon_filter_chip_${chip.lowercase()}"),
                            )
                        }
                    }
                }

                if (state.useAniListCatalog) {
                    item(key = "addon_sort_bar") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            items(sortOptions, key = { "sort_${it.first}" }) { (sortKey, label) ->
                                val selected = state.selectedFilter != "All" && state.selectedSort == sortKey
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectSort(sortKey) },
                                    label = { Text(label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ApertureColors.CharcoalElevated,
                                        selectedLabelColor = ApertureColors.AccentWhite,
                                        containerColor = Color.Transparent,
                                        labelColor = ApertureColors.TextTertiary,
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = ApertureColors.GlassBorderSubtle,
                                        selectedBorderColor = ApertureColors.GlassBorder,
                                    ),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .apertureFocusRing(shape = RoundedCornerShape(8.dp), borderWidth = 2.dp)
                                        .testTag("addon_sort_chip_${sortKey.lowercase()}"),
                                )
                            }
                        }
                    }
                }

                if (state.selectedFilter != "All") {
                    item(key = "addon_filter_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = when {
                                    state.isStremioAddon -> state.selectedFilter
                                    state.selectedFilter == "All Anime" -> "All Anime"
                                    else -> "${state.selectedFilter} Anime"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                color = ApertureColors.TextPrimary,
                            )
                            if (state.isLoadingFilter) {
                                CircularProgressIndicator(
                                    color = ApertureColors.AccentWhite,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    if (!state.isLoadingFilter && state.filteredItems.isEmpty()) {
                        item(key = "addon_filter_empty") {
                            Text(
                                text = state.filterError ?: "No titles found for ${state.selectedFilter}.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ApertureColors.TextSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 32.dp),
                            )
                        }
                    } else {
                        val rows = state.filteredItems.chunked(gridColumns)
                        itemsIndexed(
                            items = rows,
                            key = { idx, row -> "filter_row_${state.selectedFilter}_${idx}_${row.firstOrNull()?.id.orEmpty()}" },
                        ) { _, rowItems ->
                            PosterGridRow(rowItems, columns = gridColumns, onItemClick = onOpenItem)
                        }
                        if (state.useAniListCatalog && state.filterHasNextPage) {
                            item(key = "addon_filter_load_more") {
                                LoadMoreButton(
                                    isLoading = state.isLoadingMoreFilter,
                                    onClick = onLoadMoreFilter,
                                    testTag = "addon_filter_load_more_button",
                                )
                            }
                        }
                    }
                } else {
                    if (continueWatching.isNotEmpty()) {
                        item(key = "addon_continue_watching") {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Continue Watching",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = ApertureColors.TextPrimary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(continueWatching, key = { "addon_cw_${it.key}" }) { entry ->
                                        ContinueWatchingCard(
                                            entry = entry,
                                            onClick = { onResumeItem(entry) },
                                            onRemove = { onRemoveContinueWatching(entry) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (recentlyWatched.isNotEmpty()) {
                        item(key = "addon_recently_watched") {
                            MediaHorizontalRow(
                                title = "Recently Watched",
                                items = recentlyWatched,
                                onItemClick = onOpenItem,
                                onRemoveItem = onRemoveRecentlyWatched,
                            )
                        }
                    }

                    when {
                        state.isLoadingFeed && state.sections.isEmpty() -> {
                            items(
                                items = listOf("Trending Now", "New Releases", "Popular Anime"),
                                key = { "addon_skeleton_$it" },
                            ) { title ->
                                SkeletonStructuredRow(title = title)
                            }
                        }

                        state.sections.isNotEmpty() -> {
                            itemsIndexed(
                                items = state.sections,
                                key = { idx, sec -> "addon_sec_${idx}_${sec.title}" },
                            ) { _, section ->
                                MediaHorizontalRow(
                                    title = section.title,
                                    items = section.items,
                                    onItemClick = onOpenItem,
                                )
                            }
                        }

                        state.feedError != null -> {
                            item(key = "addon_feed_error") {
                                InlineErrorRetryCard(
                                    message = state.feedError,
                                    onRetry = onRefresh,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
}

@Composable
private fun LoadMoreButton(
    isLoading: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        OutlinedButton(
            onClick = onClick,
            enabled = !isLoading,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, ApertureColors.GlassBorder),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = ApertureColors.Charcoal,
                contentColor = ApertureColors.TextPrimary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag(testTag),
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    color = ApertureColors.AccentWhite,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("Loading more...")
            } else {
                Text("Load more anime")
            }
        }
    }
}

@Composable
private fun PosterGridRow(
    rowItems: List<MediaItem>,
    columns: Int,
    onItemClick: (MediaItem) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        rowItems.forEach { item ->
            AperturePosterCard(
                item = item,
                onClick = { onItemClick(item) },
                modifier = Modifier.weight(1f),
            )
        }
        repeat((columns - rowItems.size).coerceAtLeast(0)) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun AddonHeroBannerPager(
    addonName: String,
    activeAddonLogoRes: Int?,
    isHostedInHome: Boolean,
    onActiveAddonClick: (() -> Unit)?,
    banners: List<MediaItem>,
    onBack: () -> Unit,
    onSearchClick: () -> Unit,
    onWatchClick: (MediaItem) -> Unit,
    onDetailsClick: (MediaItem) -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { banners.size })

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(440.dp),
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val item = banners[page]
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { onDetailsClick(item) },
            ) {
                AsyncImage(
                    model = item.backdropUrl.ifBlank { item.posterUrl },
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.55f),
                                0.4f to Color.Transparent,
                                0.72f to Color.Black.copy(alpha = 0.72f),
                                1.0f to ApertureColors.PureBlack,
                            ),
                        ),
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val heroSubtitle = if (item.genres.isNotEmpty()) {
                        item.genres.take(3).joinToString(" • ")
                    } else {
                        listOfNotNull(
                            item.releaseYear.takeIf { it.isNotBlank() },
                            item.rating.takeIf { it.isNotBlank() }?.let { "★ $it" },
                            addonName,
                        ).joinToString(" • ")
                    }
                    if (heroSubtitle.isNotBlank()) {
                        Text(
                            text = heroSubtitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = ApertureColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = ApertureColors.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = { onWatchClick(item) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ApertureColors.AccentWhite,
                                contentColor = ApertureColors.PureBlack,
                            ),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .apertureFocusRing(shape = RoundedCornerShape(12.dp)),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Watch Now", fontWeight = FontWeight.SemiBold)
                        }

                        OutlinedButton(
                            onClick = { onDetailsClick(item) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ApertureColors.GlassBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color.Black.copy(alpha = 0.45f),
                                contentColor = ApertureColors.TextPrimary,
                            ),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .apertureFocusRing(shape = RoundedCornerShape(12.dp)),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Details")
                        }
                    }
                }
            }
        }

        // Top overlay bar matching HomeScreen style
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(
                    horizontal = if (isHostedInHome) 16.dp else 8.dp,
                    vertical = 12.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (isHostedInHome) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    ApertureBrandMark()
                    ActiveAddonPill(
                        addonName = addonName,
                        logoRes = activeAddonLogoRes,
                        onClick = { onActiveAddonClick?.invoke() },
                    )
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("addon_browser_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = ApertureColors.AccentWhite,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.58f),
                        border = BorderStroke(0.75.dp, ApertureColors.GlassBorder),
                    ) {
                        Text(
                            text = addonName,
                            style = MaterialTheme.typography.labelLarge,
                            color = ApertureColors.TextPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            Surface(
                onClick = onSearchClick,
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.58f),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(end = if (isHostedInHome) 0.dp else 8.dp)
                    .apertureFocusRing(shape = RoundedCornerShape(50), borderWidth = 2.dp)
                    .border(0.75.dp, ApertureColors.GlassBorder, RoundedCornerShape(50))
                    .testTag("addon_search_open_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search $addonName",
                        tint = ApertureColors.AccentWhite,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Search",
                        style = MaterialTheme.typography.labelLarge,
                        color = ApertureColors.TextPrimary,
                    )
                }
            }
        }

        if (banners.size > 1) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 34.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                repeat(banners.size.coerceAtMost(8)) { idx ->
                    val selected = pagerState.currentPage == idx
                    Box(
                        modifier = Modifier
                            .size(width = if (selected) 16.dp else 6.dp, height = 6.dp)
                            .clip(CircleShape)
                            .background(
                                if (selected) ApertureColors.AccentWhite else Color.White.copy(alpha = 0.3f),
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun AddonGateScreen(
    title: String,
    message: String,
    primaryLabel: String,
    onPrimaryClick: () -> Unit,
    showQuickInstall: Boolean,
    isInstalling: Boolean,
    installError: String?,
    onQuickInstall: () -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit,
    secondaryExternalLabel: String? = null,
    onSecondaryExternalClick: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("addon_gate_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = ApertureColors.AccentWhite,
                )
            }
            Text(
                text = "Addons",
                style = MaterialTheme.typography.titleMedium,
                color = ApertureColors.TextPrimary,
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            GlassPanel(
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .testTag("addon_gate_panel"),
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (showQuickInstall) ApertureColors.PureBlack else ApertureColors.AccentWhite)
                            .then(
                                if (showQuickInstall) {
                                    Modifier.border(
                                        width = 0.85.dp,
                                        color = Color.White.copy(alpha = 0.30f),
                                        shape = RoundedCornerShape(16.dp),
                                    )
                                } else {
                                    Modifier
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (showQuickInstall) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_anipm_logo),
                                contentDescription = AddonHubConfig.ANIPM_ADDON_NAME,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Extension,
                                contentDescription = null,
                                tint = ApertureColors.PureBlack,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }

                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = ApertureColors.TextPrimary,
                        textAlign = TextAlign.Center,
                    )

                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = ApertureColors.TextSecondary,
                        textAlign = TextAlign.Center,
                    )

                    Button(
                        onClick = onPrimaryClick,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ApertureColors.AccentWhite,
                            contentColor = ApertureColors.PureBlack,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("addon_open_website_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(primaryLabel, fontWeight = FontWeight.SemiBold)
                    }

                    if (showQuickInstall) {
                        OutlinedButton(
                            onClick = onQuickInstall,
                            enabled = !isInstalling,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ApertureColors.GlassBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = ApertureColors.TextPrimary,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("addon_quick_install_button"),
                        ) {
                            if (isInstalling) {
                                CircularProgressIndicator(
                                    color = ApertureColors.AccentWhite,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Spacer(Modifier.size(8.dp))
                            Text(if (isInstalling) "Installing..." else "Install Ani.pm JSON")
                        }
                    }

                    if (secondaryExternalLabel != null && onSecondaryExternalClick != null) {
                        OutlinedButton(
                            onClick = onSecondaryExternalClick,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ApertureColors.GlassBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = ApertureColors.TextPrimary,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.size(8.dp))
                            Text(secondaryExternalLabel)
                        }
                    }

                    if (!installError.isNullOrBlank()) {
                        Text(
                            text = installError,
                            style = MaterialTheme.typography.bodySmall,
                            color = ApertureColors.ErrorRed,
                            textAlign = TextAlign.Center,
                        )
                    }

                    TextButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("addon_open_settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = ApertureColors.TextSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.size(6.dp))
                        Text("Open Addons Settings", color = ApertureColors.TextSecondary)
                    }
                }
            }
        }
    }
}
