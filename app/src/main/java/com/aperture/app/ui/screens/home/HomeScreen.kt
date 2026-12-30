package com.aperture.app.ui.screens.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.aperture.app.R
import com.aperture.app.data.addon.AddonContentCategory
import com.aperture.app.data.addon.AddonEcosystem
import com.aperture.app.data.addon.AddonHubConfig
import com.aperture.app.data.addon.AddonProviderEntry
import com.aperture.app.data.addon.InstalledAddon
import com.aperture.app.data.addon.supportedCategories
import com.aperture.app.data.local.WatchProgressEntity
import com.aperture.app.data.preferences.HiddenCategoriesRepository
import com.aperture.app.data.remote.MediaApiConfig
import com.aperture.app.domain.model.ApertureUiStyle
import com.aperture.app.domain.model.LocalGenreCatalog
import com.aperture.app.domain.model.MediaItem
import com.aperture.app.ui.components.ApertureBrandMark
import com.aperture.app.ui.components.ApertureChip
import com.aperture.app.ui.components.ApertureExpressivePullToRefreshIndicator
import com.aperture.app.ui.components.ApertureLoadingIndicator
import com.aperture.app.ui.components.AperturePosterCard
import com.aperture.app.ui.components.ErrorStateView
import com.aperture.app.ui.components.GlassPanel
import com.aperture.app.ui.components.HeroCarousel
import com.aperture.app.ui.components.HomeRefreshingBanner
import com.aperture.app.ui.components.InlineErrorRetryCard
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.components.LocalTvNavMenu
import com.aperture.app.ui.components.LocalUiStyle
import com.aperture.app.ui.components.SkeletonStructuredRow
import com.aperture.app.ui.components.StatusBarScrim
import com.aperture.app.ui.components.TvCornerNavMenuButton
import com.aperture.app.ui.components.adaptiveContinueWatchingColumns
import com.aperture.app.ui.components.adaptiveContinueWatchingSection
import com.aperture.app.ui.components.adaptiveMediaSection
import com.aperture.app.ui.components.adaptivePosterColumns
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.components.aperturePressScale
import com.aperture.app.ui.components.isTrendingSection
import com.aperture.app.ui.navigation.MangaReaderPayload
import com.aperture.app.ui.navigation.NovelReaderPayload
import com.aperture.app.ui.screens.addon.AddonBrowserScreen
import com.aperture.app.ui.screens.details.PlaybackLaunchPayload
import com.aperture.app.ui.screens.player.EmbedPlaybackPayload
import com.aperture.app.ui.screens.settings.TvQrTransferDialog
import com.aperture.app.ui.screens.settings.ecosystemAccentColor
import com.aperture.app.ui.theme.ApertureColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    tabId: MediaApiConfig.TabId,
    sectionTitle: String,
    onMediaClick: (MediaItem) -> Unit,
    onResumeClick: (WatchProgressEntity) -> Unit,
    onAddonMediaClick: (addonId: String, item: MediaItem) -> Unit = { _, item -> onMediaClick(item) },
    onSearchClick: () -> Unit = {},
    onOpenLibrary: () -> Unit = {},
    onAddonClick: (String) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onLaunchPlayer: (PlaybackLaunchPayload) -> Unit = {},
    onLaunchEmbedPlayer: (EmbedPlaybackPayload) -> Unit = {},
    onLaunchMangaReader: (MangaReaderPayload) -> Unit = {},
    onLaunchNovelReader: (NovelReaderPayload) -> Unit = {},
    onDetailOpenChanged: (Boolean) -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
) {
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
    val uiState by viewModel.stateForTab(tabId).collectAsStateWithLifecycle()
    val continueWatching by viewModel.continueWatching.collectAsStateWithLifecycle()
    val recentlyWatched by viewModel.recentlyWatched.collectAsStateWithLifecycle()
    val watchlist by viewModel.watchlistItems.collectAsStateWithLifecycle()
    val installedAddons by viewModel.installedAddons.collectAsStateWithLifecycle()
    val activeHomeAddon by viewModel.activeHomeAddon.collectAsStateWithLifecycle()
    val homeCatalogMode by viewModel.homeCatalogMode.collectAsStateWithLifecycle()
    val hasLoadedAddons by viewModel.hasLoadedAddons.collectAsStateWithLifecycle()
    val hiddenCategories by viewModel.hiddenCategories.collectAsStateWithLifecycle()
    val hiddenCategoryKeys by viewModel.hiddenCategoryKeys.collectAsStateWithLifecycle()
    val tvTransferState by viewModel.tvTransferState.collectAsStateWithLifecycle()
    val isTv = LocalIsTv.current
    val isIosHome = !isTv && LocalUiStyle.current == ApertureUiStyle.IOS
    val haptic = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showAddonSwitcher by remember { mutableStateOf(false) }
    var showQuickAddAddonDialog by remember { mutableStateOf(false) }
    var showQrTransferDialog by remember { mutableStateOf(false) }
    var pendingHideCategory by remember { mutableStateOf<String?>(null) }
    var showHiddenCategoriesDialog by remember { mutableStateOf(false) }
    var installAddonError by remember { mutableStateOf<String?>(null) }
    val onQrConnectClick: (() -> Unit)? = if (isTv) {
        { showQrTransferDialog = true }
    } else {
        null
    }

    val addonFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            installAddonError = null
            viewModel.installAddonFromUri(uri) { res ->
                res.onSuccess { installed ->
                    showAddonSwitcher = false
                    scope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(
                            message = "Installed ${AddonHubConfig.displayNameFor(installed.manifest)}",
                            duration = SnackbarDuration.Short,
                        )
                    }
                }.onFailure { err ->
                    installAddonError = err.message ?: "Failed to import addon file."
                    if (!showAddonSwitcher && activeHomeAddon != null) {
                        scope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            snackbarHostState.showSnackbar(
                                message = err.message ?: "Failed to import addon file.",
                                duration = SnackbarDuration.Short,
                            )
                        }
                    }
                }
            }
        }
    }

    val launchAddonFilePicker: () -> Unit = {
        runCatching {
            addonFileLauncher.launch(arrayOf("*/*"))
        }.onFailure {
            installAddonError = "No file picker available on this device. Open Settings to paste URL or JSON."
        }
    }

    val filterChips = remember(tabId) { viewModel.filterChipsForTab(tabId) }
    val visibleFilterChips = remember(filterChips, hiddenCategoryKeys) {
        filterChips.filter { it == "All" || HiddenCategoriesRepository.normalize(it) !in hiddenCategoryKeys }
    }
    val activeAddonName = activeHomeAddon?.manifest?.let { manifest ->
        val baseName = AddonHubConfig.displayNameFor(manifest)
        val providers = manifest.resolvedProviders
        if (providers.size > 1) {
            "$baseName • ${providers.count { it.isEnabled }}/${providers.size}"
        } else {
            baseName
        }
    }.orEmpty()
    val activeAddonLogoRes = activeHomeAddon?.manifest?.let { manifest ->
        when {
            AddonHubConfig.isMovieBoxAddon(manifest.id, manifest.name) -> R.drawable.ic_aperture_logo
            AddonHubConfig.isAniPmAddon(manifest.id, manifest.name) -> R.drawable.ic_anipm_logo
            else -> null
        }
    }
    val activeAddonLogoUrl = activeHomeAddon?.manifest?.let { manifest ->
        manifest.logoUrl.ifBlank {
            manifest.resolvedProviders.firstOrNull { it.logoUrl.isNotBlank() }?.logoUrl.orEmpty()
        }
    }.orEmpty()
    val hasLocalHomeContent = tabId == MediaApiConfig.TabId.ALL &&
        activeHomeAddon?.manifest?.isDirectRestCatalog == true &&
        (continueWatching.isNotEmpty() || recentlyWatched.isNotEmpty() || watchlist.isNotEmpty() || hiddenCategories.isNotEmpty())

    val remainingStructureTitles = remember(uiState.feed, uiState.isRefreshing, uiState.isLoading, tabId) {
        if (tabId == MediaApiConfig.TabId.ALL && (uiState.isLoading || uiState.isRefreshing)) {
            val loadedTitles = uiState.feed?.sections?.map { it.title.lowercase() }?.toSet().orEmpty()
            LocalGenreCatalog.homeStructureTitles.filter { it.lowercase() !in loadedTitles }
        } else {
            emptyList()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ApertureColors.PureBlack),
    ) {
        when {
            !hasLoadedAddons -> {
                ApertureLoadingIndicator(
                    size = 44.dp,
                    contained = true,
                    color = ApertureColors.AccentWhite,
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            homeCatalogMode == AddonHubConfig.ANILIST_ANIME_CATALOG_ID ||
                homeCatalogMode == AddonHubConfig.ANILIST_MANGA_CATALOG_ID ||
                homeCatalogMode == AddonHubConfig.MDBLIST_MOVIES_TV_CATALOG_ID ||
                homeCatalogMode == AddonHubConfig.TRAKT_MOVIES_TV_CATALOG_ID ||
                homeCatalogMode == AddonHubConfig.SIMKL_MOVIES_TV_CATALOG_ID -> {
                AddonBrowserScreen(
                    addonIdOverride = homeCatalogMode,
                    isHostedInHome = true,
                    onActiveAddonClick = { showAddonSwitcher = true },
                    onQrConnectClick = onQrConnectClick,
                    onBack = { showAddonSwitcher = true },
                    onOpenAddonsSettings = onOpenSettings,
                    onLaunchPlayer = onLaunchPlayer,
                    onLaunchEmbedPlayer = onLaunchEmbedPlayer,
                    onLaunchMangaReader = onLaunchMangaReader,
                    onLaunchNovelReader = onLaunchNovelReader,
                    onDetailOpenChanged = onDetailOpenChanged,
                )
            }

            activeHomeAddon == null -> {
                androidx.compose.runtime.LaunchedEffect(Unit) { onDetailOpenChanged(false) }
                NoAddonHomeEmptyState(
                    installedAddons = installedAddons,
                    installError = installAddonError,
                    onOpenCatalogLoader = { showAddonSwitcher = true },
                    onAddAddonUrl = {
                        installAddonError = null
                        showQuickAddAddonDialog = true
                    },
                    onUploadAddonFile = launchAddonFilePicker,
                    onOpenSettings = onOpenSettings,
                    onQrConnectClick = onQrConnectClick,
                )
            }

            !activeHomeAddon!!.manifest.isDirectRestCatalog -> {
                AddonBrowserScreen(
                    addonIdOverride = activeHomeAddon!!.manifest.id,
                    isHostedInHome = true,
                    onActiveAddonClick = { showAddonSwitcher = true },
                    onQrConnectClick = onQrConnectClick,
                    onBack = { showAddonSwitcher = true },
                    onOpenAddonsSettings = onOpenSettings,
                    onLaunchPlayer = onLaunchPlayer,
                    onLaunchEmbedPlayer = onLaunchEmbedPlayer,
                    onLaunchMangaReader = onLaunchMangaReader,
                    onLaunchNovelReader = onLaunchNovelReader,
                    onDetailOpenChanged = onDetailOpenChanged,
                )
            }

            uiState.error != null && uiState.feed == null && !hasLocalHomeContent && !uiState.isLoading && !uiState.isRefreshing -> {
                if (isTv && LocalTvNavMenu.current != null) {
                    val tvNav = LocalTvNavMenu.current
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 20.dp, vertical = 12.dp)
                                .focusGroup(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TvCornerNavMenuButton()
                            tvNav?.onSelectSearch?.let { HomeTvSearchPill(onClick = it) }
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            ErrorStateView(
                                message = uiState.error ?: "Failed to load feed",
                                onRetry = { viewModel.loadTab(tabId, forceRefresh = true) },
                            )
                        }
                    }
                } else {
                    ErrorStateView(
                        message = uiState.error ?: "Failed to load feed",
                        onRetry = { viewModel.loadTab(tabId, forceRefresh = true) },
                    )
                }
            }

            uiState.feed != null &&
                uiState.feed!!.featuredBanners.isEmpty() &&
                uiState.feed!!.sections.isEmpty() &&
                !hasLocalHomeContent &&
                !uiState.isLoading &&
                !uiState.isRefreshing -> {
                if (isTv && LocalTvNavMenu.current != null) {
                    val tvNav = LocalTvNavMenu.current
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 20.dp, vertical = 12.dp)
                                .focusGroup(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TvCornerNavMenuButton()
                            tvNav?.onSelectSearch?.let { HomeTvSearchPill(onClick = it) }
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            ErrorStateView(
                                message = "No titles returned for $sectionTitle. Check connection or retry.",
                                onRetry = { viewModel.loadTab(tabId, forceRefresh = true) },
                            )
                        }
                    }
                } else {
                    ErrorStateView(
                        message = "No titles returned for $sectionTitle. Check connection or retry.",
                        onRetry = { viewModel.loadTab(tabId, forceRefresh = true) },
                    )
                }
            }

            else -> {
                val feed = uiState.feed
                val pullRefreshState = rememberPullToRefreshState()
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val gridColumns = adaptivePosterColumns(maxWidth)
                    val cwColumns = adaptiveContinueWatchingColumns(maxWidth)
                    PullToRefreshBox(
                        isRefreshing = uiState.isRefreshing,
                        onRefresh = { viewModel.loadTab(tabId, forceRefresh = true) },
                        state = pullRefreshState,
                        indicator = {
                            ApertureExpressivePullToRefreshIndicator(
                                state = pullRefreshState,
                                isRefreshing = uiState.isRefreshing,
                                modifier = Modifier.align(Alignment.TopCenter),
                            )
                        },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        val listState = rememberLazyListState()
                        var heroHadFocus by remember { mutableStateOf(false) }
                        val filteredRows = remember(uiState.filteredItems, gridColumns) {
                            uiState.filteredItems.chunked(gridColumns)
                        }
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 114.dp),
                            verticalArrangement = Arrangement.spacedBy(if (isTv) 10.dp else 22.dp),
                        ) {
                        if (isIosHome) {
                            item(key = "ios_home_greeting") {
                                IosHomeGreetingAndQuickAccess(
                                    addonName = activeAddonName,
                                    logoRes = activeAddonLogoRes,
                                    logoUrl = activeAddonLogoUrl,
                                    watchlistCount = watchlist.size,
                                    continueCount = continueWatching.size,
                                    historyCount = recentlyWatched.size,
                                    onSourceClick = { showAddonSwitcher = true },
                                    onOpenLibrary = onOpenLibrary,
                                    onOpenSettings = onOpenSettings,
                                )
                            }
                        }
                        item(key = "hero", contentType = "hero") {
                            val topBar = @Composable {
                                if (!isIosHome) {
                                    HomeTopBar(
                                        addonName = activeAddonName,
                                        logoRes = activeAddonLogoRes,
                                        logoUrl = activeAddonLogoUrl,
                                        onSourceClick = { showAddonSwitcher = true },
                                        onQrConnectClick = onQrConnectClick,
                                        onSearchClick = onSearchClick,
                                    )
                                }
                            }
                            val heroFocusMod = if (isTv) {
                                Modifier.onFocusChanged { fs ->
                                    val nowFocused = fs.hasFocus
                                    if (nowFocused && !heroHadFocus &&
                                        (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)
                                    ) {
                                        scope.launch { listState.animateScrollToItem(0, 0) }
                                    }
                                    heroHadFocus = nowFocused
                                }
                            } else {
                                Modifier
                            }
                            when {
                                feed != null -> HeroCarousel(
                                    items = feed.featuredBanners,
                                    onOpen = handleMediaClick,
                                    onPlay = handleMediaClick,
                                    playLabel = "Watch",
                                    modifier = heroFocusMod,
                                    header = topBar,
                                )
                                uiState.isLoading || uiState.isRefreshing -> HeroSkeleton(topBar)
                                else -> topBar()
                            }
                        }

                        if (uiState.isLoading || uiState.isRefreshing) {
                            item(key = "home_refresh_banner") {
                                HomeRefreshingBanner(
                                    onRefreshClick = { viewModel.loadTab(tabId, forceRefresh = true) },
                                )
                            }
                        }

                // Specific Content / Genre Filter Strip (hidden on TV — all sections show vertically below the hero)
                        if (!isTv) {
                            item(key = "category_filter_bar") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    items(visibleFilterChips, key = { "${tabId.value}_chip_$it" }) { chip ->
                                        val selected = uiState.selectedFilter == chip
                                        val hide = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            pendingHideCategory = chip
                                        }
                                        ApertureChip(
                                            label = chip,
                                            selected = selected,
                                            onClick = { viewModel.selectFilter(tabId, chip) },
                                            onLongClick = hide.takeIf { chip != "All" },
                                            onLongClickLabel = "Hide $chip",
                                            modifier = Modifier.testTag("home_filter_chip_${chip.lowercase()}"),
                                        )
                                    }
                                    if (hiddenCategories.isNotEmpty()) {
                                        item(key = "${tabId.value}_chip_manage_hidden") {
                                            ApertureChip(
                                                label = "Hidden (${hiddenCategories.size})",
                                                selected = false,
                                                onClick = { showHiddenCategoriesDialog = true },
                                                icon = Icons.Rounded.VisibilityOff,
                                                modifier = Modifier.testTag("home_filter_manage_hidden_chip"),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (uiState.selectedFilter != "All") {
                            item(key = "filtered_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${uiState.selectedFilter} • $sectionTitle",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = ApertureColors.TextPrimary,
                                    )
                                    if (uiState.isLoadingFilter) {
                                        ApertureLoadingIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = ApertureColors.AccentWhite,
                                            strokeWidth = 2.dp,
                                        )
                                    }
                                }
                            }

                            if (!uiState.isLoadingFilter && uiState.filteredItems.isEmpty()) {
                                item(key = "filtered_empty") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 24.dp, vertical = 32.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "No titles found for ${uiState.selectedFilter} right now.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = ApertureColors.TextSecondary,
                                        )
                                    }
                                }
                            } else {
                                itemsIndexed(
                                    items = filteredRows,
                                    key = { rowIdx, row -> "${tabId.value}_${uiState.selectedFilter}_row_${rowIdx}_${row.firstOrNull()?.id.orEmpty()}" },
                                    contentType = { _, _ -> "media_poster_row" },
                                ) { _, rowItems ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        rowItems.forEach { item ->
                                            AperturePosterCard(
                                                item = item,
                                                onClick = { handleMediaClick(item) },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        repeat(gridColumns - rowItems.size) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        } else {
                            if (isTv && feed != null && feed.featuredBanners.size > 1) {
                                adaptiveMediaSection(
                                    keyPrefix = "${tabId.value}_featured",
                                    title = "Featured",
                                    items = feed.featuredBanners.drop(1),
                                    columns = gridColumns,
                                    onItemClick = handleMediaClick,
                                    isTv = true,
                                )
                            }

                            if (tabId == MediaApiConfig.TabId.ALL && continueWatching.isNotEmpty()) {
                                adaptiveContinueWatchingSection(
                                    keyPrefix = "${tabId.value}_continue_watching",
                                    entries = continueWatching,
                                    columns = cwColumns,
                                    onResumeClick = handleResumeClick,
                                    onRemove = { entry ->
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
                                    isTv = isTv,
                                )
                            }

                            if (tabId == MediaApiConfig.TabId.ALL && recentlyWatched.isNotEmpty()) {
                                adaptiveMediaSection(
                                    keyPrefix = "${tabId.value}_recently_watched",
                                    title = "Recently Watched",
                                    items = recentlyWatched,
                                    columns = gridColumns,
                                    onItemClick = handleMediaClick,
                                    onRemoveItem = { item ->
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
                                    isTv = isTv,
                                )
                            }

                            if (tabId == MediaApiConfig.TabId.ALL && watchlist.isNotEmpty()) {
                                adaptiveMediaSection(
                                    keyPrefix = "${tabId.value}_watchlist",
                                    title = "From Your Watchlist",
                                    items = watchlist,
                                    columns = gridColumns,
                                    onItemClick = handleMediaClick,
                                    isTv = isTv,
                                )
                            }

                            if (feed != null) {
                                feed.sections.forEachIndexed { idx, section ->
                                    adaptiveMediaSection(
                                        keyPrefix = "${tabId.value}_sec_${idx}_${section.title}",
                                        title = section.title,
                                        items = section.items,
                                        columns = gridColumns,
                                        onItemClick = handleMediaClick,
                                        ranked = isTrendingSection(section.title),
                                        onHideSection = { pendingHideCategory = section.title },
                                        isTv = isTv,
                                    )
                                }
                            }

                            if (remainingStructureTitles.isNotEmpty()) {
                                items(
                                    items = remainingStructureTitles,
                                    key = { title -> "${tabId.value}_structure_$title" },
                                ) { structureTitle ->
                                    SkeletonStructuredRow(
                                        title = structureTitle,
                                        columns = gridColumns,
                                    )
                                }
                            } else if (feed == null && uiState.error != null) {
                                item(key = "inline_catalog_error") {
                                    InlineErrorRetryCard(
                                        message = uiState.error ?: "Failed to load catalog",
                                        onRetry = { viewModel.loadTab(tabId, forceRefresh = true) },
                                    )
                                }
                            }

                            if (hiddenCategories.isNotEmpty()) {
                                item(key = "manage_hidden_categories_button") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        OutlinedButton(
                                            onClick = { showHiddenCategoriesDialog = true },
                                            shape = RoundedCornerShape(50),
                                            border = BorderStroke(0.75.dp, ApertureColors.GlassBorderSubtle),
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 48.dp)
                                                .apertureFocusRing(shape = RoundedCornerShape(50), borderWidth = 2.dp)
                                                .testTag("home_manage_hidden_categories_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.VisibilityOff,
                                                contentDescription = null,
                                                tint = ApertureColors.TextSecondary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Manage hidden (${hiddenCategories.size})",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = ApertureColors.TextSecondary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                        StatusBarScrim(listState)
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

    pendingHideCategory?.let { categoryTitle ->
        val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
        AlertDialog(
            onDismissRequest = { pendingHideCategory = null },
            shape = RoundedCornerShape(if (isExpressive) 30.dp else 24.dp),
            containerColor = if (isExpressive) ApertureColors.ExpressiveContainer else ApertureColors.CharcoalElevated,
            title = {
                Text("Hide category?", color = ApertureColors.TextPrimary)
            },
            text = {
                Text(
                    text = "\"$categoryTitle\" will be removed from Home and won't load again for this profile. You can restore it anytime in Settings or from Hidden on Home.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ApertureColors.TextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingHideCategory = null
                        viewModel.hideCategory(categoryTitle)
                        scope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            val res = snackbarHostState.showSnackbar(
                                message = "Hidden \"$categoryTitle\"",
                                actionLabel = "Undo",
                                duration = SnackbarDuration.Short,
                            )
                            if (res == SnackbarResult.ActionPerformed) {
                                viewModel.restoreCategory(categoryTitle)
                            }
                        }
                    },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp)
                        .testTag("confirm_hide_category_button"),
                ) {
                    Text("Hide", color = ApertureColors.AccentWhite, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingHideCategory = null },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
                ) {
                    Text("Cancel", color = ApertureColors.TextSecondary)
                }
            },
        )
    }

    if (showHiddenCategoriesDialog) {
        val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
        AlertDialog(
            onDismissRequest = { showHiddenCategoriesDialog = false },
            shape = RoundedCornerShape(if (isExpressive) 30.dp else 24.dp),
            containerColor = if (isExpressive) ApertureColors.ExpressiveContainer else ApertureColors.CharcoalElevated,
            title = {
                Text("Hidden Categories", color = ApertureColors.TextPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (hiddenCategories.isEmpty()) {
                        Text(
                            text = "No categories are hidden.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ApertureColors.TextSecondary,
                        )
                    } else {
                        hiddenCategories.forEach { cat ->
                            GlassPanel(shape = RoundedCornerShape(12.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = cat,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = ApertureColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        onClick = { viewModel.restoreCategory(cat) },
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                            .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                                            .testTag("restore_hidden_category_${cat.lowercase().replace(Regex("[^a-z0-9]+"), "_")}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Restore,
                                            contentDescription = "Restore $cat",
                                            tint = ApertureColors.AccentWhite,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (hiddenCategories.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            viewModel.restoreAllHiddenCategories()
                            showHiddenCategoriesDialog = false
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp)
                            .testTag("restore_all_hidden_categories_button"),
                    ) {
                        Text("Restore all", color = ApertureColors.AccentWhite, fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showHiddenCategoriesDialog = false },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
                ) {
                    Text("Close", color = ApertureColors.TextSecondary)
                }
            },
        )
    }

    if (showAddonSwitcher) {
        CatalogSwitcherSheet(
            installedAddons = installedAddons,
            activeHomeAddonId = activeHomeAddon?.manifest?.id.orEmpty(),
            homeCatalogMode = homeCatalogMode,
            installError = installAddonError,
            onSelectCatalogMode = { mode ->
                viewModel.selectHomeCatalogMode(mode)
                showAddonSwitcher = false
            },
            onSelectAddon = { addonId ->
                viewModel.selectActiveHomeAddon(addonId)
                showAddonSwitcher = false
            },
            onToggleAddon = { addonId, enabled ->
                viewModel.setAddonEnabled(addonId, enabled)
            },
            onToggleProvider = { addonId, providerId, enabled ->
                viewModel.setProviderEnabled(addonId, providerId, enabled)
            },
            onToggleAllProviders = { addonId, enabled ->
                viewModel.setAllProvidersEnabled(addonId, enabled)
            },
            onAddAddonClick = {
                installAddonError = null
                showAddonSwitcher = false
                showQuickAddAddonDialog = true
            },
            onUploadAddonFile = launchAddonFilePicker,
            onOpenSettings = {
                showAddonSwitcher = false
                onOpenSettings()
            },
            onDismiss = {
                installAddonError = null
                showAddonSwitcher = false
            },
        )
    }

    if (showQuickAddAddonDialog) {
        HomeQuickAddAddonSheet(
            onDismiss = { showQuickAddAddonDialog = false },
            onInstallUrl = { url, ecoHint ->
                showQuickAddAddonDialog = false
                installAddonError = null
                viewModel.installAddonFromUrl(url, ecoHint) { res ->
                    res.onSuccess {
                        scope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            snackbarHostState.showSnackbar(
                                message = "Installed ${AddonHubConfig.displayNameFor(it.manifest)} (${it.manifest.resolvedEcosystem.displayName})",
                                duration = SnackbarDuration.Short,
                            )
                        }
                    }.onFailure { err ->
                        installAddonError = err.message ?: "Failed to install addon."
                    }
                }
            },
            onInstallJson = { rawJson, ecoHint ->
                showQuickAddAddonDialog = false
                installAddonError = null
                viewModel.installAddonFromJson(rawJson, ecoHint) { res ->
                    res.onSuccess {
                        scope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            snackbarHostState.showSnackbar(
                                message = "Installed ${AddonHubConfig.displayNameFor(it.manifest)} (${it.manifest.resolvedEcosystem.displayName})",
                                duration = SnackbarDuration.Short,
                            )
                        }
                    }.onFailure { err ->
                        installAddonError = err.message ?: "Invalid addon JSON."
                    }
                }
            },
            onUploadFile = {
                showQuickAddAddonDialog = false
                launchAddonFilePicker()
            },
        )
    }

    if (isTv && showQrTransferDialog) {
        TvQrTransferDialog(
            state = tvTransferState,
            onStartOrRestart = viewModel::startQrTransferServer,
            onStop = viewModel::stopQrTransferServer,
            onApproveNative = viewModel::approvePendingNativeTransfers,
            onSkipNative = viewModel::skipPendingNativeTransfers,
            onDismiss = {
                showQrTransferDialog = false
                viewModel.stopQrTransferServer()
            },
        )
    }
}

@Composable
private fun IosHomeGreetingAndQuickAccess(
    addonName: String,
    logoRes: Int?,
    logoUrl: String,
    watchlistCount: Int,
    continueCount: Int,
    historyCount: Int,
    onSourceClick: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val calendar = remember { java.util.Calendar.getInstance() }
    val greeting = remember(calendar) {
        when (calendar.get(java.util.Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..21 -> "Good evening"
            else -> "Welcome back"
        }
    }
    val dateText = remember {
        java.text.SimpleDateFormat("EEEE, MMMM d", java.util.Locale.getDefault())
            .format(java.util.Date())
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = greeting,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = ApertureColors.TextPrimary,
                )
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.bodySmall,
                    color = ApertureColors.TextTertiary,
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.10f))
                    .clickable(onClick = onOpenSettings),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    tint = ApertureColors.TextPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Quick Access",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = ApertureColors.TextPrimary,
                )
                ActiveAddonPill(
                    addonName = addonName.ifBlank { "Choose source" },
                    logoRes = logoRes,
                    logoUrl = logoUrl,
                    onClick = onSourceClick,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                IosQuickTile(
                    icon = Icons.Rounded.Favorite,
                    label = "Watchlist",
                    countLabel = "$watchlistCount saved",
                    tintBg = Color(0xFF3E2228),
                    iconColor = Color(0xFFFFB5C0),
                    onClick = onOpenLibrary,
                    modifier = Modifier.weight(1f),
                )
                IosQuickTile(
                    icon = Icons.Rounded.PlayArrow,
                    label = "Continue",
                    countLabel = "$continueCount active",
                    tintBg = Color(0xFF1A333D),
                    iconColor = Color(0xFF9BE6F7),
                    onClick = onOpenLibrary,
                    modifier = Modifier.weight(1f),
                )
                IosQuickTile(
                    icon = Icons.Rounded.History,
                    label = "History",
                    countLabel = "$historyCount played",
                    tintBg = Color(0xFF282542),
                    iconColor = Color(0xFFC8C1FA),
                    onClick = onOpenLibrary,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun IosQuickTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    countLabel: String,
    tintBg: Color,
    iconColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(tintBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = iconColor,
            modifier = Modifier.size(22.dp),
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
            )
            Text(
                text = countLabel,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.62f),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun NoAddonHomeEmptyState(
    installedAddons: List<InstalledAddon>,
    installError: String?,
    onOpenCatalogLoader: () -> Unit,
    onAddAddonUrl: () -> Unit,
    onUploadAddonFile: () -> Unit,
    onOpenSettings: () -> Unit,
    onQrConnectClick: (() -> Unit)? = null,
) {
    val isTvEmpty = LocalIsTv.current
    val tvNavEmpty = LocalTvNavMenu.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ApertureColors.PureBlack)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        if (isTvEmpty && tvNavEmpty != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .focusGroup(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TvCornerNavMenuButton()
                HomeTvSearchPill(onClick = tvNavEmpty.onSelectSearch)
            }
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp)
                .testTag("home_no_addon_empty_state"),
            contentAlignment = Alignment.Center,
        ) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(ApertureColors.CharcoalElevated)
                    .border(0.75.dp, ApertureColors.GlassBorder, RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Extension,
                    contentDescription = null,
                    tint = ApertureColors.AccentWhite,
                    modifier = Modifier.size(30.dp),
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Choose a Catalog or Addon",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = ApertureColors.TextPrimary,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "Open the Catalog Loader to browse Anime & Manga on AniList, or connect addons for Movies & Series, Anime, Manga, and Novels.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ApertureColors.TextSecondary,
                    textAlign = TextAlign.Center,
                )
            }

            if (!installError.isNullOrBlank()) {
                Text(
                    text = installError,
                    style = MaterialTheme.typography.bodySmall,
                    color = ApertureColors.ErrorRed,
                    textAlign = TextAlign.Center,
                )
            }

            val isExpressiveEmpty = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
            val emptyActionShape = if (isExpressiveEmpty) CircleShape else RoundedCornerShape(14.dp)

            Button(
                onClick = onOpenCatalogLoader,
                shape = emptyActionShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ApertureColors.AccentWhite,
                    contentColor = ApertureColors.OnAccent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .apertureFocusRing(shape = emptyActionShape)
                    .testTag("home_catalog_loader_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Extension,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (installedAddons.isNotEmpty()) {
                        "Open Catalog Loader (${installedAddons.size})"
                    } else {
                        "Open Catalog Loader"
                    },
                    fontWeight = FontWeight.SemiBold,
                )
            }

            if (onQrConnectClick != null) {
                OutlinedButton(
                    onClick = onQrConnectClick,
                    shape = emptyActionShape,
                    border = BorderStroke(1.dp, ApertureColors.AccentWhite.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .apertureFocusRing(shape = emptyActionShape)
                        .testTag("home_empty_tv_qr_connect_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QrCode2,
                        contentDescription = null,
                        tint = ApertureColors.TextPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Connect via QR Code",
                        color = ApertureColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            OutlinedButton(
                onClick = onAddAddonUrl,
                shape = emptyActionShape,
                border = BorderStroke(0.75.dp, ApertureColors.GlassBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .apertureFocusRing(shape = emptyActionShape)
                    .testTag("home_add_addon_url_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = ApertureColors.TextPrimary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Connect Addon (URL / JSON / .js)",
                    color = ApertureColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onUploadAddonFile,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(0.75.dp, ApertureColors.GlassBorder),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .apertureFocusRing(shape = RoundedCornerShape(12.dp))
                        .testTag("home_upload_addon_file_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.UploadFile,
                        contentDescription = null,
                        tint = ApertureColors.TextPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Upload File", color = ApertureColors.TextPrimary)
                }
                TextButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .apertureFocusRing(shape = RoundedCornerShape(12.dp))
                        .testTag("home_open_settings_empty_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        tint = ApertureColors.TextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Extensions", color = ApertureColors.TextSecondary)
                }
            }
        }
        }
    }
}

@Composable
internal fun ActiveAddonPill(
    addonName: String,
    logoRes: Int?,
    logoUrl: String = "",
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 48.dp)
            .aperturePressScale(interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .testTag("home_active_addon_pill"),
    ) {
        Row(
            modifier = Modifier
                .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp, interactionSource = interaction)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.65f))
                .border(0.75.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                .heightIn(min = 40.dp)
                .padding(start = 12.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            val logo = logoUrl.ifBlank { null } ?: logoRes
            if (logo != null) {
                AsyncImage(
                    model = logo,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape),
                )
            }
            Text(
                text = addonName,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 170.dp),
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Change source",
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
internal fun HomeTopBar(
    addonName: String,
    logoRes: Int?,
    onSourceClick: () -> Unit,
    logoUrl: String = "",
    onQrConnectClick: (() -> Unit)? = null,
    onSearchClick: (() -> Unit)? = null,
) {
    val isTv = LocalIsTv.current
    val tvNavMenu = LocalTvNavMenu.current
    if (isTv) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .focusGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (tvNavMenu != null) {
                    TvCornerNavMenuButton()
                } else {
                    ApertureBrandMark()
                }
            }

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.focusGroup(),
                ) {
                    ActiveAddonPill(
                        addonName = addonName.ifBlank { "Choose source" },
                        logoRes = logoRes,
                        logoUrl = logoUrl,
                        onClick = onSourceClick,
                    )
                    if (onQrConnectClick != null) {
                        HomeQrConnectIconPill(onClick = onQrConnectClick)
                    }
                }
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            ApertureBrandMark()
            ActiveAddonPill(
                addonName = addonName.ifBlank { "Choose source" },
                logoRes = logoRes,
                logoUrl = logoUrl,
                onClick = onSourceClick,
            )
        }
    }
}

@Composable
private fun HomeTvSearchPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 48.dp)
            .aperturePressScale(interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .testTag("home_tv_search_button"),
    ) {
        Row(
            modifier = Modifier
                .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp, interactionSource = interaction)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.65f))
                .border(0.75.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                .heightIn(min = 40.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = "Search",
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "Search",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HomeQrConnectIconPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .aperturePressScale(interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .testTag("home_tv_qr_connect_button"),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp, interactionSource = interaction)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.65f))
                .border(0.75.dp, Color.White.copy(alpha = 0.28f), CircleShape),
        ) {
            Icon(
                imageVector = Icons.Rounded.QrCode2,
                contentDescription = "Connect via QR Code",
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
internal fun AddonProvidersBar(
    entries: List<Pair<InstalledAddon, AddonProviderEntry>>,
    onToggleProvider: (String, AddonProviderEntry) -> Unit,
    onOpenAddonBar: () -> Unit,
) {
    val activeCount = entries.count { it.second.isEnabled }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        LazyRow(
            modifier = if (LocalIsTv.current) Modifier.focusGroup() else Modifier,
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item(key = "providers_bar_header") {
                val isExpressiveBar = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
                val shape = if (isExpressiveBar) RoundedCornerShape(16.dp) else RoundedCornerShape(50)
                Surface(
                    onClick = onOpenAddonBar,
                    shape = shape,
                    color = if (isExpressiveBar) ApertureColors.SecondaryContainer else ApertureColors.AccentWhite.copy(alpha = 0.14f),
                    border = BorderStroke(0.75.dp, ApertureColors.GlassBorder),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .apertureFocusRing(shape = shape, borderWidth = 2.dp)
                        .testTag("addon_providers_bar_manage"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Extension,
                            contentDescription = "Manage providers",
                            tint = if (isExpressiveBar) ApertureColors.OnSecondaryContainer else ApertureColors.AccentWhite,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = "Providers ($activeCount/${entries.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isExpressiveBar) ApertureColors.OnSecondaryContainer else ApertureColors.TextPrimary,
                        )
                    }
                }
            }
            items(
                items = entries.take(36),
                key = { (addon, prov) -> "provider_bar_${addon.manifest.id}_${prov.id}" },
            ) { (addon, provider) ->
                val accent = ecosystemAccentColor(addon.manifest.resolvedEcosystem)
                val shape = RoundedCornerShape(50)
                Surface(
                    onClick = { onToggleProvider(addon.manifest.id, provider) },
                    shape = shape,
                    color = if (provider.isEnabled) {
                        ApertureColors.CharcoalElevated.copy(alpha = 0.90f)
                    } else {
                        ApertureColors.Charcoal.copy(alpha = 0.55f)
                    },
                    border = BorderStroke(
                        width = 0.75.dp,
                        color = if (provider.isEnabled) accent.copy(alpha = 0.34f) else ApertureColors.GlassBorderSubtle,
                    ),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .apertureFocusRing(shape = shape, borderWidth = 2.dp)
                        .testTag("addon_bar_provider_${provider.id}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (provider.logoUrl.isNotBlank()) {
                            AsyncImage(
                                model = provider.logoUrl,
                                contentDescription = provider.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .border(0.5.dp, Color.White.copy(alpha = if (provider.isEnabled) 0.3f else 0.1f), RoundedCornerShape(5.dp)),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (provider.isEnabled) Color(0xFF4ADE80) else ApertureColors.TextTertiary.copy(alpha = 0.45f),
                                    ),
                            )
                        }
                        Text(
                            text = provider.name,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (provider.isEnabled) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (provider.isEnabled) ApertureColors.TextPrimary else ApertureColors.TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 150.dp),
                        )
                        val badgeLabel = provider.displayFormatBadge(addon.manifest.resolvedEcosystem)
                        if (badgeLabel.isNotBlank()) {
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (provider.isEnabled) accent else ApertureColors.TextTertiary,
                            )
                        }
                    }
                }
            }
        }
    }
}



@Composable
internal fun HeroSkeleton(header: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        header()
        Box(
            Modifier
                .padding(horizontal = 36.dp, vertical = 14.dp)
                .fillMaxWidth()
                .height(420.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(ApertureColors.Charcoal),
        )
    }
}

