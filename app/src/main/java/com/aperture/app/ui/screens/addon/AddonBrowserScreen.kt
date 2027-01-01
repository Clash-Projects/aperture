package com.aperture.app.ui.screens.addon

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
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
import com.aperture.app.data.addon.AddonProviderEntry
import com.aperture.app.data.addon.AniListMediaMeta
import com.aperture.app.data.addon.InstalledAddon
import com.aperture.app.data.addon.resolvedContentType
import com.aperture.app.data.local.WatchProgressEntity
import com.aperture.app.data.preferences.PlaybackDefaultCategory
import com.aperture.app.domain.model.ApertureUiStyle
import com.aperture.app.domain.model.MediaCategory
import com.aperture.app.data.addon.AniListMediaType
import com.aperture.app.domain.model.MediaItem
import com.aperture.app.ui.components.ApertureChip
import com.aperture.app.ui.components.ApertureExpressivePullToRefreshIndicator
import com.aperture.app.ui.components.PullToRefreshHeader
import com.aperture.app.ui.components.RefreshMessagePicker
import com.aperture.app.ui.components.ApertureLoadingIndicator
import com.aperture.app.ui.components.AperturePosterCard
import com.aperture.app.ui.components.ApertureSearchResultCard
import com.aperture.app.ui.components.GlassPanel
import com.aperture.app.ui.components.HeroCarousel
import com.aperture.app.ui.components.StationaryHeroAmbientBackdrop
import com.aperture.app.ui.components.InlineErrorRetryCard
import com.aperture.app.ui.components.LocalCatalogId
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.components.LocalUiStyle
import com.aperture.app.ui.components.PlaybackAddonPickerSheet
import com.aperture.app.ui.components.ReadingSourcesPickerSheet
import com.aperture.app.ui.components.SkeletonStructuredRow
import com.aperture.app.ui.components.StatusBarScrim
import com.aperture.app.ui.components.StreamSourcesPickerSheet
import com.aperture.app.ui.components.adaptiveContinueWatchingColumns
import com.aperture.app.ui.components.adaptiveContinueWatchingSection
import com.aperture.app.ui.components.adaptiveMediaSection
import com.aperture.app.ui.components.adaptivePosterColumns
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.components.isTrendingSection
import com.aperture.app.ui.components.tvDpadVerticalFocusExit
import com.aperture.app.ui.components.tvFocusRowScale
import com.aperture.app.ui.navigation.MangaReaderPayload
import com.aperture.app.ui.navigation.NovelReaderPayload
import com.aperture.app.ui.screens.details.PlaybackLaunchPayload
import com.aperture.app.ui.screens.home.HeroSkeleton
import com.aperture.app.ui.screens.home.HomeTopBar
import com.aperture.app.ui.screens.player.EmbedPlaybackPayload
import com.aperture.app.ui.theme.ApertureColors
import com.aperture.app.ui.theme.ApertureMotion
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddonBrowserScreen(
    onBack: () -> Unit,
    onOpenAddonsSettings: () -> Unit,
    onLaunchPlayer: (PlaybackLaunchPayload) -> Unit,
    onLaunchEmbedPlayer: (EmbedPlaybackPayload) -> Unit,
    onLaunchMangaReader: (MangaReaderPayload) -> Unit = {},
    onLaunchNovelReader: (NovelReaderPayload) -> Unit = {},
    addonIdOverride: String? = null,
    isHostedInHome: Boolean = false,
    onActiveAddonClick: (() -> Unit)? = null,
    onQrConnectClick: (() -> Unit)? = null,
    initialItem: MediaItem? = null,
    initialAniListMeta: AniListMediaMeta? = null,
    onInitialItemConsumed: () -> Unit = {},
    exitOnDetailBack: Boolean = false,
    onDetailOpenChanged: (Boolean) -> Unit = {},
    viewModel: AddonBrowserViewModel = hiltViewModel(),
) {
    LaunchedEffect(addonIdOverride) {
        if (!addonIdOverride.isNullOrBlank()) {
            viewModel.setTargetAddonId(addonIdOverride)
        }
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val installedAddons by viewModel.installedAddons.collectAsStateWithLifecycle()
    val continueWatching by viewModel.continueWatching.collectAsStateWithLifecycle()
    val recentlyWatched by viewModel.recentlyWatched.collectAsStateWithLifecycle()
    val selectedLibraryEntry by viewModel.selectedLibraryEntry.collectAsStateWithLifecycle()
    val selectedLatestProgress by viewModel.selectedLatestProgress.collectAsStateWithLifecycle()
    val selectedEpisodeProgress by viewModel.selectedEpisodeProgress.collectAsStateWithLifecycle()
    var shouldExitOnDetailBack by rememberSaveable(addonIdOverride) { mutableStateOf(exitOnDetailBack) }
    var consumedInitialItemKey by rememberSaveable(addonIdOverride) { mutableStateOf("") }

    LaunchedEffect(state.selectedItem != null) {
        onDetailOpenChanged(state.selectedItem != null)
    }

    LaunchedEffect(
        initialItem?.id,
        initialItem?.detailPath,
        state.hasLoadedAddons,
        state.addon?.manifest?.id,
        state.isVirtualAniListCatalog,
    ) {
        val pending = initialItem ?: return@LaunchedEffect
        val key = "${pending.detailPath}:${pending.id}"
        if (consumedInitialItemKey == key) return@LaunchedEffect
        val ready = state.hasLoadedAddons && (
            state.isVirtualAniListCatalog ||
                state.isVirtualMdblistCatalog ||
                state.isVirtualTraktCatalog ||
                state.isVirtualSimklCatalog ||
                (state.addon != null && state.addon!!.isEnabled)
            )
        if (!ready) return@LaunchedEffect
        consumedInitialItemKey = key
        shouldExitOnDetailBack = exitOnDetailBack || shouldExitOnDetailBack
        viewModel.openItemDetail(pending, initialAniListMeta)
        onInitialItemConsumed()
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val playableAddons by viewModel.playableAddons.collectAsStateWithLifecycle()
    var pendingPickerItem by remember { mutableStateOf<MediaItem?>(null) }
    var pendingPickerCategory by remember { mutableStateOf(PlaybackDefaultCategory.MOVIE) }
    var pendingPickerDefaultId by remember { mutableStateOf("") }

    fun categoryForItem(item: MediaItem): PlaybackDefaultCategory = when {
        state.isVirtualAniListCatalog && !state.isMangaCatalog -> PlaybackDefaultCategory.ANIME
        item.category == MediaCategory.ANIME -> PlaybackDefaultCategory.ANIME
        item.category == MediaCategory.TV_SERIES -> PlaybackDefaultCategory.SERIES
        else -> PlaybackDefaultCategory.MOVIE
    }

    fun requestAddonPlay(item: MediaItem) {
        val cat = categoryForItem(item)
        scope.launch {
            val savedDefault = viewModel.resolveDefaultAddon(cat)
            if (savedDefault != null) {
                viewModel.switchActiveCatalog(savedDefault.manifest.id)
                viewModel.openItemDetail(item, initialAniListMeta)
            } else {
                pendingPickerCategory = cat
                pendingPickerDefaultId = viewModel.getDefaultAddonId(cat)
                pendingPickerItem = item
            }
        }
    }
    val activeAddonLogoRes = state.addon?.manifest?.let { manifest ->
        when {
            AddonHubConfig.isMovieBoxAddon(manifest.id, manifest.name) -> R.drawable.ic_aperture_logo
            AddonHubConfig.isAniPmAddon(manifest.id, manifest.name) -> R.drawable.ic_anipm_logo
            else -> null
        }
    }
    val activeAddonLogoUrl = state.addon?.manifest?.let { manifest ->
        manifest.logoUrl.ifBlank {
            manifest.resolvedProviders.firstOrNull { it.isEnabled && it.logoUrl.isNotBlank() }?.logoUrl
                ?: manifest.resolvedProviders.firstOrNull { it.logoUrl.isNotBlank() }?.logoUrl.orEmpty()
        }
    }.orEmpty()
    val addonDisplayName = when {
        state.addon != null -> {
            val manifest = state.addon!!.manifest
            val baseName = AddonHubConfig.displayNameFor(manifest)
            val providers = manifest.resolvedProviders
            if (providers.size > 1) {
                "$baseName • ${providers.count { it.isEnabled }}/${providers.size}"
            } else {
                baseName
            }
        }
        state.isVirtualSimklCatalog -> "SIMKL • Movies, TV & Anime"
        state.isVirtualTraktCatalog -> "Trakt • Movies & TV"
        state.isVirtualMdblistCatalog -> "MDBList • Movies & TV"
        state.isVirtualAniListCatalog && state.isMangaCatalog -> "AniList • Manga"
        state.isVirtualAniListCatalog -> "AniList • Anime"
        else -> ""
    }
    // Titles left through "More like this", so Back walks the same way home.
    val openedFrom = remember { mutableStateListOf<MediaItem>() }

    val lastSelectedItem = remember { mutableStateOf<MediaItem?>(null) }
    var isDetailOpen by remember { mutableStateOf(false) }
    var isDetailDragging by remember { mutableStateOf(false) }
    var detailDragProgress by remember { mutableFloatStateOf(0f) }
    if (state.selectedItem != null) {
        lastSelectedItem.value = state.selectedItem
    }
    LaunchedEffect(state.selectedItem) {
        isDetailOpen = state.selectedItem != null
        if (state.selectedItem != null) {
            isDetailDragging = false
            detailDragProgress = 0f
        }
    }
    val detailSlideTarget = when {
        isDetailDragging -> detailDragProgress.coerceIn(0f, 1f)
        isDetailOpen -> 0f
        else -> 1f
    }
    val detailDismissProgress by animateFloatAsState(
        targetValue = detailSlideTarget,
        animationSpec = if (isDetailDragging) snap() else ApertureMotion.pageSlideSpec(),
        label = "addon_detail_slide",
    )
    LaunchedEffect(isDetailOpen, detailDismissProgress, isDetailDragging) {
        if (!isDetailOpen && !isDetailDragging && detailDismissProgress >= 0.999f && state.selectedItem != null) {
            viewModel.closeItemDetail()
            if (shouldExitOnDetailBack) {
                shouldExitOnDetailBack = false
                onBack()
            }
        }
    }
    val closeDetailAnimated: () -> Unit = {
        viewModel.cancelActiveStreamLoads()
        val previous = openedFrom.removeLastOrNull()
        if (previous != null) {
            viewModel.openItemDetail(previous)
        } else {
            isDetailDragging = false
            detailDragProgress = 0f
            isDetailOpen = false
        }
    }

    val isTvBrowser = LocalIsTv.current
    val isCatalogReady = state.hasLoadedAddons &&
        (state.isVirtualAniListCatalog || state.isVirtualMdblistCatalog || state.isVirtualTraktCatalog || state.isVirtualSimklCatalog || (state.addon != null && state.addon?.isEnabled != false))
    val showDetailOverlay = isCatalogReady && lastSelectedItem.value != null &&
        (state.selectedItem != null || isDetailOpen || isDetailDragging || detailDismissProgress < 0.999f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ApertureColors.PureBlack)
            .then(if (isHostedInHome) Modifier else Modifier.navigationBarsPadding()),
    ) {
        when {
            !state.hasLoadedAddons -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    ApertureLoadingIndicator(
                        size = 44.dp,
                        contained = true,
                        color = ApertureColors.AccentWhite,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
            }

            !state.isVirtualAniListCatalog && !state.isVirtualMdblistCatalog && !state.isVirtualTraktCatalog && !state.isVirtualSimklCatalog && state.addon == null -> {
                if (!isHostedInHome) {
                    BackHandler(onBack = onBack)
                }
                AddonGateScreen(
                    title = "Add an addon first",
                    message = "Install a declarative JSON addon or open the Catalog Loader to browse AniList Anime & Manga or connected addons.",
                    primaryLabel = "Open Extensions",
                    onPrimaryClick = onOpenAddonsSettings,
                    onBack = onBack,
                )
            }

            !state.isVirtualAniListCatalog && state.addon?.isEnabled == false -> {
                if (!isHostedInHome) {
                    BackHandler(onBack = onBack)
                }
                AddonGateScreen(
                    title = "${state.addon?.manifest?.name.orEmpty()} is turned off",
                    message = "Enable this addon to load its catalog, episodes, and stream providers inside Aperture.",
                    primaryLabel = "Enable Addon",
                    onPrimaryClick = viewModel::enableAddon,
                    secondaryLabel = "Open Extensions",
                    onSecondaryClick = onOpenAddonsSettings,
                    onBack = onBack,
                )
            }

            else -> {
                // Layer 1: Real Catalog ALWAYS mounted so predictive back reveals it with its exact scroll position!
                BackHandler(enabled = !showDetailOverlay && (!isHostedInHome || state.isSearchActive)) {
                    if (state.isSearchActive) {
                        viewModel.toggleSearch(false)
                    } else {
                        viewModel.cancelActiveStreamLoads()
                        onBack()
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val openFrac = if (!showDetailOverlay) 0f else (1f - detailDismissProgress).coerceIn(0f, 1f)
                            translationX = -size.width * 0.28f * openFrac
                        },
                ) {
                CompositionLocalProvider(LocalCatalogId provides (state.addon?.manifest?.id ?: state.addonId)) {
                    NativeAddonHomeContent(
                        addonName = addonDisplayName.ifBlank { state.addon?.manifest?.name ?: "Catalog" },
                        activeAddonLogoRes = activeAddonLogoRes,
                        activeAddonLogoUrl = activeAddonLogoUrl,
                        isHostedInHome = isHostedInHome,
                        onActiveAddonClick = onActiveAddonClick,
                        onQrConnectClick = onQrConnectClick,
                        onToggleProvider = { aid, provider ->
                            val currentManifest = state.addon?.manifest
                            val isJsRepoProvider = currentManifest != null &&
                                currentManifest.id == aid &&
                                currentManifest.isProviderRepo &&
                                (provider.format.equals("js", true) || provider.scriptFormat in setOf("zangetsu", "sora", "seanime", "lnreader"))
                            if (isJsRepoProvider && provider.isEnabled && state.activeJsProviderId != provider.id) {
                                viewModel.selectJsProvider(provider.id)
                            } else {
                                viewModel.setProviderEnabled(aid, provider.id, !provider.isEnabled)
                            }
                        },
                        state = state,
                        continueWatching = continueWatching,
                        recentlyWatched = recentlyWatched,
                        filterChips = viewModel.filterChipsFor(state),
                        sortOptions = viewModel.sortOptionsFor(state.isMangaCatalog),
                        onBack = onBack,
                        onRefresh = if (isHostedInHome) viewModel::manualRefreshFeed else viewModel::refreshFeed,
                        onSelectFilter = viewModel::selectFilter,
                        onSelectStremioGenre = viewModel::selectStremioGenre,
                        onSelectSort = viewModel::selectSort,
                        onLoadMoreFilter = viewModel::loadMoreFilterItems,
                        onToggleSearch = viewModel::toggleSearch,
                        onSearchQueryChange = viewModel::onSearchQueryChange,
                        onSearchSubmit = viewModel::submitSearch,
                        onLoadMoreSearch = viewModel::loadMoreSearchResults,
                        onOpenItem = { item ->
                            openedFrom.clear()
                            isDetailDragging = false
                            detailDragProgress = 0f
                            lastSelectedItem.value = item
                            isDetailOpen = true
                            viewModel.openItemDetail(item)
                        },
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
                            val isJsWithoutDetail = item.detailPath.startsWith("js::") || item.detailPath.startsWith("cs3::")
                            val isReadingItem = state.isMangaCatalog ||
                                item.category == MediaCategory.MANGA ||
                                item.category == MediaCategory.NOVEL
                            if (!isReadingItem && !isJsWithoutDetail) {
                                viewModel.openStreamPickerForPlay(
                                    item = item,
                                    season = 1,
                                    episode = 1,
                                    forcePicker = false,
                                    onLaunchNativePlayer = onLaunchPlayer,
                                )
                            } else {
                                viewModel.playEpisodeInNativePlayer(
                                    item = item,
                                    detail = null,
                                    episode = 1,
                                    onLaunchNativePlayer = onLaunchPlayer,
                                )
                            }
                        },
                    )
                }
                }

                // Layer 2: AddonDetailView slides smoothly over the real Catalog (zero black bar!)
                if (showDetailOverlay) {
                    val item = state.selectedItem ?: lastSelectedItem.value!!
                    val activeManifest = state.addon?.manifest
                    val downloadSheetState = remember(
                        state.isPreparingDownload,
                        state.isQueueingDownloads,
                        state.downloadSeason,
                        state.downloadEpisode,
                        state.downloadSelectedDubId,
                        state.downloadAudioLabel,
                        state.downloadStreams,
                        state.downloadSubtitles,
                        state.downloadError,
                        state.episodeMetadataBySeason,
                    ) {
                        state.toDownloadSheetState()
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val openFrac = (1f - detailDismissProgress).coerceIn(0f, 1f)
                                alpha = openFrac * 0.42f
                            }
                            .background(Color.Black),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationX = if (isTvBrowser) 0f else detailDismissProgress.coerceIn(0f, 1f) * size.width
                            }
                            .background(ApertureColors.PureBlack),
                    ) {
                AddonDetailView(
                    addonName = activeManifest?.name
                        ?: when {
                            state.isVirtualSimklCatalog -> "SIMKL"
                            state.isVirtualTraktCatalog -> "Trakt"
                            state.isVirtualMdblistCatalog -> "MDBList"
                            state.isMangaCatalog -> "AniList Manga"
                            else -> "AniList Anime"
                        },
                    ecosystemLabel = activeManifest?.resolvedEcosystem?.displayName
                        ?: when {
                            state.isVirtualSimklCatalog -> "SIMKL"
                            state.isVirtualTraktCatalog -> "Trakt"
                            state.isVirtualMdblistCatalog -> "MDBList"
                            else -> "AniList"
                        },
                    item = item,
                    aniListMeta = state.selectedAniListMeta,
                    detail = state.selectedDetail,
                    stremioMeta = state.stremioMeta,
                    jsDetail = state.jsDetail,
                    seasons = state.seasons,
                    selectedSeason = state.selectedSeason,
                    selectedEpisode = state.selectedEpisode,
                    onSelectSeason = viewModel::selectSeason,
                    onSelectEpisode = viewModel::selectEpisode,
                    isStremioAddon = state.isStremioAddon,
                    isLoadingDetail = state.isLoadingDetail,
                    matchStatus = state.matchStatus,
                    preferredLanguage = state.preferredLanguage,
                    preferredQuality = state.preferredQuality,
                    episodeMetadataBySeason = state.episodeMetadataBySeason,
                    episodeMetadataByEp = state.episodeMetadataByEp,
                    cast = state.cast,
                    dubs = state.dubs,
                    libraryEntry = selectedLibraryEntry,
                    latestProgress = selectedLatestProgress,
                    episodeProgressList = selectedEpisodeProgress,
                    subjectDownloads = state.subjectDownloads,
                    showDownloadSheet = state.showDownloadSheet,
                    downloadSheetState = downloadSheetState,
                    onToggleWatchlist = viewModel::toggleWatchlist,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onOpenDownloadSheet = viewModel::openDownloadSheet,
                    onDismissDownloadSheet = viewModel::dismissDownloadSheet,
                    onChangeDownloadSelection = viewModel::loadDownloadSources,
                    onConfirmDownload = viewModel::startDownloads,
                    isLoadingEpisodeMeta = state.isLoadingEpisodeMeta,
                    isResolvingSources = state.isResolvingSources,
                    showSourcesSheet = state.showSourcesSheet,
                    sourcesSheetEpisode = state.sourcesSheetEpisode,
                    availableSourceResults = state.availableSourceResults,
                    sourcesError = state.sourcesError,
                    onOpenSourcesForEpisode = { epNum ->
                        val isReadingItem = state.isMangaCatalog ||
                            item.category == MediaCategory.MANGA ||
                            item.category == MediaCategory.NOVEL ||
                            state.selectedAniListMeta?.mediaType == AniListMediaType.MANGA
                        if (!isReadingItem) {
                            viewModel.openStreamPickerForPlay(
                                item = item,
                                season = state.selectedSeason,
                                episode = epNum,
                                forcePicker = true,
                                detail = state.selectedDetail,
                                onLaunchNativePlayer = onLaunchPlayer,
                            )
                        } else {
                            viewModel.openReadingPickerForRead(
                                item = item,
                                chapterNumber = epNum,
                                forcePicker = true,
                                onLaunchMangaReader = onLaunchMangaReader,
                                onLaunchNovelReader = onLaunchNovelReader,
                            )
                        }
                    },
                    onOpenSourcesForSeasonEpisode = { sNum, epNum ->
                        if (sNum != state.selectedSeason) {
                            viewModel.selectSeason(sNum)
                        }
                        val isReadingItem = state.isMangaCatalog ||
                            item.category == MediaCategory.MANGA ||
                            item.category == MediaCategory.NOVEL ||
                            state.selectedAniListMeta?.mediaType == AniListMediaType.MANGA
                        if (!isReadingItem) {
                            viewModel.openStreamPickerForPlay(
                                item = item,
                                season = sNum,
                                episode = epNum,
                                forcePicker = true,
                                detail = state.selectedDetail,
                                onLaunchNativePlayer = onLaunchPlayer,
                            )
                        } else {
                            viewModel.openReadingPickerForRead(
                                item = item,
                                chapterNumber = epNum,
                                forcePicker = true,
                                onLaunchMangaReader = onLaunchMangaReader,
                                onLaunchNovelReader = onLaunchNovelReader,
                            )
                        }
                    },
                    onDismissSourcesSheet = viewModel::dismissSourcesSheet,
                    onPlaySourceStream = { stream ->
                        viewModel.playStreamFromSources(
                            item = item,
                            detail = state.selectedDetail,
                            episode = state.sourcesSheetEpisode,
                            stream = stream,
                            onLaunchNativePlayer = onLaunchPlayer,
                        )
                    },
                    onSelectLanguage = viewModel::setPreferredLanguage,
                    onSelectQuality = viewModel::setPreferredQuality,
                    mangaSources = state.availableMangaSources,
                    selectedMangaSourceKey = state.selectedMangaSourceKey,
                    onSelectMangaSource = viewModel::selectMangaSource,
                    chapterLanguages = state.availableChapterLanguages,
                    selectedChapterLanguage = state.selectedChapterLanguage,
                    onSelectChapterLanguage = viewModel::selectChapterLanguage,
                    isResolvingPlayback = state.isResolvingPlayback,
                    resolvingEpisode = state.resolvingEpisode,
                    retryEpisode = state.fallbackEmbedPayload?.episode ?: state.selectedEpisode,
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
                        viewModel.openDownloadSheet(state.selectedSeason, epNum)
                    },
                    onPlayEpisode = { epNum ->
                        val isReadingItem = state.isMangaCatalog ||
                            item.category == MediaCategory.MANGA ||
                            item.category == MediaCategory.NOVEL ||
                            state.selectedAniListMeta?.mediaType == AniListMediaType.MANGA
                        if (isReadingItem) {
                            viewModel.openReadingPickerForRead(
                                item = item,
                                chapterNumber = epNum,
                                forcePicker = false,
                                onLaunchMangaReader = onLaunchMangaReader,
                                onLaunchNovelReader = onLaunchNovelReader,
                            )
                        } else {
                            viewModel.openStreamPickerForPlay(
                                item = item,
                                season = state.selectedSeason,
                                episode = epNum,
                                forcePicker = false,
                                detail = state.selectedDetail,
                                onLaunchNativePlayer = onLaunchPlayer,
                            )
                        }
                    },
                    onPlaySeasonEpisode = { sNum, epNum ->
                        if (sNum != state.selectedSeason) {
                            viewModel.selectSeason(sNum)
                        }
                        val isReadingItem = state.isMangaCatalog ||
                            item.category == MediaCategory.MANGA ||
                            item.category == MediaCategory.NOVEL ||
                            state.selectedAniListMeta?.mediaType == AniListMediaType.MANGA
                        if (isReadingItem) {
                            viewModel.openReadingPickerForRead(
                                item = item,
                                chapterNumber = epNum,
                                forcePicker = false,
                                onLaunchMangaReader = onLaunchMangaReader,
                                onLaunchNovelReader = onLaunchNovelReader,
                            )
                        } else {
                            viewModel.openStreamPickerForPlay(
                                item = item,
                                season = sNum,
                                episode = epNum,
                                forcePicker = false,
                                detail = state.selectedDetail,
                                onLaunchNativePlayer = onLaunchPlayer,
                            )
                        }
                    },
                    onSetEpisodesWatched = viewModel::setEpisodesWatched,
                    onOpenRelated = { related ->
                        openedFrom.add(item)
                        viewModel.openItemDetail(related)
                    },
                    onBack = closeDetailAnimated,
                    onPredictiveBackComplete = {
                        viewModel.cancelActiveStreamLoads()
                        val previous = openedFrom.removeLastOrNull()
                        if (previous != null) {
                            isDetailDragging = false
                            detailDragProgress = 0f
                            viewModel.openItemDetail(previous)
                        } else {
                            isDetailDragging = false
                            isDetailOpen = false
                        }
                    },
                    onPredictiveBackProgress = { dragging, prog ->
                        isDetailDragging = dragging
                        detailDragProgress = prog
                    },
                    bottomContentPadding = if (isHostedInHome) 110.dp else 44.dp,
                )
                    }
                }
            }
        }

        // Resolving overlay when launching from hero banner on browse screen
        AnimatedVisibility(
            visible = state.selectedItem == null && state.isResolvingPlayback,
            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.94f, animationSpec = ApertureMotion.spatialDefault()),
            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.94f),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.62f)),
                contentAlignment = Alignment.Center,
            ) {
                GlassPanel(shape = RoundedCornerShape(if (LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE) 24.dp else 18.dp)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ApertureLoadingIndicator(
                            size = 24.dp,
                            color = ApertureColors.AccentWhite,
                            strokeWidth = 2.5.dp,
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
            val isTvNotice = LocalIsTv.current
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 20.dp, vertical = if (isTvNotice) 28.dp else if (isHostedInHome) 96.dp else 24.dp),
            ) {
                GlassPanel(
                    shape = RoundedCornerShape(18.dp),
                    backgroundColor = if (ApertureColors.IsLight) ApertureColors.ModalSurface else Color(0xF5121318),
                    borderColor = ApertureColors.GlassBorder,
                    modifier = if (isTvNotice) Modifier.widthIn(max = 680.dp) else Modifier,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = state.playbackError.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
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
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
                                ) {
                                    Text("Try Embed", color = ApertureColors.AccentWhite)
                                }
                            }
                            TextButton(
                                onClick = viewModel::clearPlaybackError,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
                            ) {
                                Text("Dismiss", color = ApertureColors.TextSecondary)
                            }
                        }
                    }
                }
            }
        }

        if (state.showStreamPickerSheet) {
            val pickerItem = state.streamPickerItem ?: state.selectedItem
            if (pickerItem != null) {
                val epSubtitle = if (state.streamPickerSeason > 0 && state.streamPickerEpisode > 0) {
                    "S${state.streamPickerSeason} · E${state.streamPickerEpisode}"
                } else {
                    ""
                }
                StreamSourcesPickerSheet(
                    title = pickerItem.title,
                    subtitle = epSubtitle,
                    isSeries = state.streamPickerIsSeries,
                    isLoading = state.isStreamPickerLoading,
                    results = state.streamPickerResults,
                    errorMessage = state.streamPickerError,
                    hasRememberedChoice = state.streamPickerHasRemembered,
                    savedLabel = state.streamPickerSavedLabel,
                    savedScope = state.streamPickerSavedScope,
                    onSelectStream = { provId, provName, stream, saveScope ->
                        viewModel.selectStreamFromPicker(
                            providerId = provId,
                            providerName = provName,
                            stream = stream,
                            saveScope = saveScope,
                            onLaunchNativePlayer = onLaunchPlayer,
                        )
                    },
                    onForgetRemembered = {
                        viewModel.forgetRememberedStream(pickerItem)
                    },
                    onDismiss = viewModel::dismissStreamPicker,
                )
            }
        }

        if (state.showReadingPickerSheet) {
            val pickerItem = state.readingPickerItem ?: state.selectedItem
            if (pickerItem != null) {
                val chSubtitle = if (state.readingPickerChapter > 0) "Chapter ${state.readingPickerChapter}" else ""
                ReadingSourcesPickerSheet(
                    title = pickerItem.title,
                    subtitle = chSubtitle,
                    isNovel = state.readingPickerIsNovel,
                    isLoading = state.isReadingPickerLoading,
                    sources = state.readingPickerSources,
                    errorMessage = state.readingPickerError,
                    initialLanguage = state.readingPickerInitialLanguage,
                    hasRememberedChoice = state.readingPickerHasRemembered,
                    savedLabel = state.readingPickerSavedLabel,
                    savedScope = state.readingPickerSavedScope,
                    savedSourceKey = state.readingPickerSavedSourceKey,
                    savedLanguage = state.readingPickerSavedLanguage,
                    onSelectSource = { srcKey, langCode, saveScope ->
                        viewModel.selectReadingSourceFromPicker(
                            sourceKey = srcKey,
                            languageCode = langCode,
                            saveScope = saveScope,
                            onLaunchMangaReader = onLaunchMangaReader,
                            onLaunchNovelReader = onLaunchNovelReader,
                        )
                    },
                    onForgetRemembered = {
                        viewModel.forgetRememberedReading(pickerItem)
                    },
                    onDismiss = viewModel::dismissReadingPicker,
                )
            }
        }

        pendingPickerItem?.let { pickerItem ->
            PlaybackAddonPickerSheet(
                title = pickerItem.title,
                category = pendingPickerCategory,
                addons = playableAddons,
                currentDefaultAddonId = pendingPickerDefaultId,
                onSelectAddon = { addon, saveAsDefault ->
                    val cat = pendingPickerCategory
                    if (saveAsDefault) {
                        viewModel.saveDefaultAddon(cat, addon.manifest.id)
                    }
                    pendingPickerItem = null
                    viewModel.switchActiveCatalog(addon.manifest.id)
                    viewModel.openItemDetail(pickerItem, initialAniListMeta)
                },
                onClearDefault = {
                    val cat = pendingPickerCategory
                    viewModel.clearDefaultAddon(cat)
                    pendingPickerDefaultId = ""
                },
                onDismiss = { pendingPickerItem = null },
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = if (isHostedInHome) 92.dp else 20.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun NativeAddonHomeContent(
    addonName: String,
    activeAddonLogoRes: Int?,
    activeAddonLogoUrl: String = "",
    isHostedInHome: Boolean,
    onActiveAddonClick: (() -> Unit)?,
    onQrConnectClick: (() -> Unit)?,
    onToggleProvider: (String, AddonProviderEntry) -> Unit,
    state: AddonBrowserUiState,
    continueWatching: List<WatchProgressEntity>,
    recentlyWatched: List<MediaItem>,
    filterChips: List<String>,
    sortOptions: List<Pair<String, String>>,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSelectFilter: (String) -> Unit,
    onSelectStremioGenre: (String) -> Unit,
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
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    val isTv = LocalIsTv.current
    val pullRefreshState = rememberPullToRefreshState()
    val useManualHomePull = isHostedInHome && !isTv
    val refreshMessagePicker = remember { RefreshMessagePicker() }
    var activeRefreshMessage by remember { mutableStateOf(refreshMessagePicker.current) }
    var wasManualRefreshing by remember { mutableStateOf(false) }
    LaunchedEffect(state.isManualRefreshing) {
        if (state.isManualRefreshing && !wasManualRefreshing) {
            activeRefreshMessage = refreshMessagePicker.next()
        }
        wasManualRefreshing = state.isManualRefreshing
    }
    val pullMaxOffsetPx = with(androidx.compose.ui.platform.LocalDensity.current) { 78.dp.toPx() }
    val animatedPullFraction by animateFloatAsState(
        targetValue = if (state.isManualRefreshing) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 380f),
        label = "addon_home_pull_settle",
    )
    val listState = rememberLazyListState()
    val statusBarHazeState = rememberHazeState()
    var heroAmbientTint by remember { mutableStateOf(Color.Unspecified) }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val gridColumns = adaptivePosterColumns(maxWidth)
        val cwColumns = adaptiveContinueWatchingColumns(maxWidth)
        if (!isTv && !state.isSearchActive && state.featuredBanners.isNotEmpty()) {
            StationaryHeroAmbientBackdrop(
                targetTint = heroAmbientTint,
                listState = listState,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .height((maxHeight * 0.78f).coerceAtLeast(420.dp)),
            )
        }
        PullToRefreshBox(
            isRefreshing = if (isHostedInHome) state.isManualRefreshing else state.isRefreshing,
            onRefresh = {
                if (!isTv) {
                    onRefresh()
                }
            },
            state = pullRefreshState,
            indicator = {
                if (useManualHomePull) {
                    PullToRefreshHeader(
                        pullFraction = pullRefreshState.distanceFraction,
                        isRefreshing = state.isManualRefreshing,
                        message = activeRefreshMessage,
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                } else if (!isTv) {
                    ApertureExpressivePullToRefreshIndicator(
                        state = pullRefreshState,
                        isRefreshing = state.isRefreshing,
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            val heroScope = rememberCoroutineScope()
            var heroHadFocus by remember { mutableStateOf(false) }
            val filteredRows = remember(state.filteredItems, gridColumns) {
                state.filteredItems.chunked(gridColumns)
            }
            val searchRows = remember(state.searchResults, gridColumns) {
                state.searchResults.chunked(gridColumns)
            }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (useManualHomePull) {
                            Modifier.graphicsLayer {
                                val rawPull = pullRefreshState.distanceFraction.coerceIn(0f, 1.25f)
                                val effectiveFraction = if (state.isManualRefreshing) {
                                    maxOf(rawPull, animatedPullFraction)
                                } else if (rawPull > 0f) {
                                    rawPull
                                } else {
                                    animatedPullFraction
                                }
                                translationY = effectiveFraction * pullMaxOffsetPx
                            }
                        } else {
                            Modifier
                        },
                    )
                    .hazeSource(statusBarHazeState),
                contentPadding = PaddingValues(bottom = if (isHostedInHome) 114.dp else 36.dp),
                verticalArrangement = Arrangement.spacedBy(if (isTv) 10.dp else 22.dp),
            ) {
            item(key = "addon_hero", contentType = "hero") {
                val topBar = @Composable {
                    if (isHostedInHome && !state.isSearchActive) {
                        HomeTopBar(
                            addonName = addonName,
                            logoRes = activeAddonLogoRes,
                            logoUrl = activeAddonLogoUrl,
                            onSourceClick = { onActiveAddonClick?.invoke() },
                            onQrConnectClick = onQrConnectClick,
                        )
                    } else {
                        AddonTopBar(
                            addonName = addonName,
                            showSearch = !state.isSearchActive,
                            onBack = { if (state.isSearchActive) onToggleSearch(false) else onBack() },
                            onSearchClick = { onToggleSearch(true) },
                        )
                    }
                }
                val heroFocusMod = if (isTv) {
                    Modifier.onFocusChanged { fs ->
                        val nowFocused = fs.hasFocus
                        if (nowFocused && !heroHadFocus &&
                            (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)
                        ) {
                            heroScope.launch { listState.animateScrollToItem(0, 0) }
                        }
                        heroHadFocus = nowFocused
                    }
                } else {
                    Modifier
                }
                when {
                    state.isSearchActive -> topBar()
                    state.featuredBanners.isNotEmpty() -> {
                        val isReadingHero = state.isMangaCatalog ||
                            state.addon?.manifest?.resolvedContentType() == "novel"
                        HeroCarousel(
                            items = state.featuredBanners,
                            onOpen = onOpenItem,
                            onPlay = if (isReadingHero) onOpenItem else onQuickPlay,
                            playLabel = if (isReadingHero) "Read" else "Play",
                            modifier = heroFocusMod,
                            onAmbientTintChanged = if (!isTv) { tint -> heroAmbientTint = tint } else null,
                            header = topBar,
                        )
                    }
                    state.isLoadingFeed -> HeroSkeleton(topBar)
                    else -> topBar()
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
                        shape = if (isExpressive) CircleShape else RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .tvDpadVerticalFocusExit()
                            .apertureFocusRing(
                                shape = if (isExpressive) CircleShape else RoundedCornerShape(16.dp),
                                borderWidth = 2.dp,
                            )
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
                                ApertureLoadingIndicator(
                                    size = 42.dp,
                                    contained = true,
                                    color = ApertureColors.AccentWhite,
                                )
                            }
                        }
                    }

                    state.searchResults.isNotEmpty() -> {
                        if (isTv) {
                            itemsIndexed(
                                items = searchRows,
                                key = { idx, row -> "search_grid_r${idx}_${row.firstOrNull()?.id.orEmpty()}" },
                                contentType = { _, _ -> "media_poster_row" },
                            ) { _, rowItems ->
                                PosterGridRow(rowItems, columns = gridColumns, onItemClick = onOpenItem)
                            }
                        } else {
                            itemsIndexed(
                                items = state.searchResults,
                                key = { idx, item -> "search_${idx}_${item.id}" },
                            ) { _, item ->
                                Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                                    ApertureSearchResultCard(
                                        item = item,
                                        onClick = { onOpenItem(item) },
                                    )
                                }
                            }
                        }
                        if ((state.useAniListCatalog || state.isStremioAddon) && state.searchHasNextPage) {
                            item(key = "addon_search_load_more") {
                                LoadMoreButton(
                                    isLoading = state.isLoadingMoreSearch,
                                    isManga = state.isMangaCatalog,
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
                // Genre / Catalog Filter Chip Bar (hidden on TV — all sections show vertically below the hero)
                if (!isTv) {
                    item(key = "addon_filter_bar") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(filterChips, key = { "addon_chip_$it" }) { chip ->
                                val selected = state.selectedFilter == chip
                                ApertureChip(
                                    label = chip,
                                    selected = selected,
                                    onClick = { onSelectFilter(chip) },
                                    modifier = Modifier.testTag("addon_filter_chip_${chip.lowercase()}"),
                                )
                            }
                        }
                    }

                    if (state.isStremioAddon && state.selectedFilter != "All" && state.stremioCatalogGenres.isNotEmpty()) {
                        item(key = "addon_stremio_genre_bar") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                items(state.stremioCatalogGenres, key = { "stremio_genre_$it" }) { genre ->
                                    val selected = state.stremioSelectedGenre.equals(genre, ignoreCase = true)
                                    ApertureChip(
                                        label = genre,
                                        selected = selected,
                                        onClick = { onSelectStremioGenre(genre) },
                                        modifier = Modifier.testTag("addon_stremio_genre_${genre.lowercase()}"),
                                    )
                                }
                            }
                        }
                    }

                    if (state.useAniListCatalog && state.selectedFilter != "All") {
                        item(key = "addon_sort_bar") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                items(sortOptions, key = { "sort_${it.first}" }) { (sortKey, label) ->
                                    val selected = state.selectedSort == sortKey
                                    ApertureChip(
                                        label = label,
                                        selected = selected,
                                        onClick = { onSelectSort(sortKey) },
                                        modifier = Modifier.testTag("addon_sort_chip_${sortKey.lowercase()}"),
                                    )
                                }
                            }
                        }
                    }
                }

                if (state.selectedFilter != "All") {
                    item(key = "addon_filter_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = when {
                                    state.isStremioAddon -> state.selectedFilter
                                    state.selectedFilter == "All Anime" || state.selectedFilter == "All Manga" -> state.selectedFilter
                                    state.isMangaCatalog -> "${state.selectedFilter} Manga"
                                    else -> "${state.selectedFilter} Anime"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                color = ApertureColors.TextPrimary,
                            )
                            if (state.isLoadingFilter) {
                                ApertureLoadingIndicator(
                                    size = 20.dp,
                                    color = ApertureColors.AccentWhite,
                                    strokeWidth = 2.dp,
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
                        itemsIndexed(
                            items = filteredRows,
                            key = { idx, row -> "filter_row_${state.selectedFilter}_${idx}_${row.firstOrNull()?.id.orEmpty()}" },
                            contentType = { _, _ -> "media_poster_row" },
                        ) { _, rowItems ->
                            PosterGridRow(rowItems, columns = gridColumns, onItemClick = onOpenItem)
                        }
                        if ((state.useAniListCatalog || state.isStremioAddon) && state.filterHasNextPage) {
                            item(key = "addon_filter_load_more") {
                                LoadMoreButton(
                                    isLoading = state.isLoadingMoreFilter,
                                    isManga = state.isMangaCatalog,
                                    onClick = onLoadMoreFilter,
                                    testTag = "addon_filter_load_more_button",
                                )
                            }
                        }
                    }
                } else {
                    if (isTv && state.featuredBanners.size > 1) {
                        adaptiveMediaSection(
                            keyPrefix = "addon_featured",
                            title = "Featured",
                            items = state.featuredBanners.drop(1),
                            columns = gridColumns,
                            onItemClick = onOpenItem,
                            isTv = true,
                        )
                    }

                    if (continueWatching.isNotEmpty()) {
                        adaptiveContinueWatchingSection(
                            keyPrefix = "addon_cw",
                            entries = continueWatching,
                            columns = cwColumns,
                            onResumeClick = onResumeItem,
                            onRemove = onRemoveContinueWatching,
                            isTv = isTv,
                        )
                    }

                    if (recentlyWatched.isNotEmpty()) {
                        adaptiveMediaSection(
                            keyPrefix = "addon_recently_watched",
                            title = "Recently Watched",
                            items = recentlyWatched,
                            columns = gridColumns,
                            onItemClick = onOpenItem,
                            onRemoveItem = onRemoveRecentlyWatched,
                            isTv = isTv,
                        )
                    }

                    when {
                        state.isLoadingFeed && state.sections.isEmpty() -> {
                            items(
                                items = if (state.isMangaCatalog) {
                                    listOf("Trending Now", "Recently Published", "Popular Manga")
                                } else {
                                    listOf("Trending Now", "New Releases", "Popular Anime")
                                },
                                key = { "addon_skeleton_$it" },
                            ) { title ->
                                SkeletonStructuredRow(
                                    title = title,
                                    columns = gridColumns,
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = tween(220),
                                        fadeOutSpec = tween(200),
                                        placementSpec = null,
                                    ),
                                )
                            }
                        }

                        state.sections.isNotEmpty() -> {
                            state.sections.forEachIndexed { idx, section ->
                                adaptiveMediaSection(
                                    keyPrefix = "addon_sec_${idx}_${section.title}",
                                    title = section.title,
                                    items = section.items,
                                    columns = gridColumns,
                                    onItemClick = onOpenItem,
                                    ranked = isTrendingSection(section.title),
                                    isTv = isTv,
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
                            val activeAddon = state.addon
                            if (activeAddon != null && activeAddon.manifest.isProviderRepo) {
                                val packProviders = activeAddon.manifest.resolvedProviders
                                if (packProviders.isNotEmpty()) {
                                    item(key = "addon_provider_pack_overview") {
                                        ProviderPackOverview(
                                            addon = activeAddon,
                                            providers = packProviders,
                                            activeJsProviderId = state.activeJsProviderId,
                                            onSelectOrToggle = { prov ->
                                                onToggleProvider(activeAddon.manifest.id, prov)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
                        StatusBarScrim(listState, Modifier.align(Alignment.TopCenter), hazeState = statusBarHazeState)
    }
}
}

@Composable
private fun ProviderPackOverview(
    addon: InstalledAddon,
    providers: List<AddonProviderEntry>,
    activeJsProviderId: String,
    onSelectOrToggle: (AddonProviderEntry) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Providers (${providers.count { it.isEnabled }}/${providers.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = ApertureColors.TextPrimary,
        )
        providers.forEach { prov ->
            val isActiveJs = prov.id == activeJsProviderId && prov.isEnabled
            val cardShape = RoundedCornerShape(14.dp)
            GlassPanel(
                shape = cardShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isActiveJs) {
                            Modifier.border(1.dp, Color(0xFF4ADE80).copy(alpha = 0.65f), cardShape)
                        } else {
                            Modifier
                        },
                    ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 56.dp)
                        .apertureFocusRing(shape = cardShape, borderWidth = 2.dp)
                        .clickable { onSelectOrToggle(prov) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (prov.logoUrl.isNotBlank()) {
                        AsyncImage(
                            model = prov.logoUrl,
                            contentDescription = prov.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .border(0.5.dp, ApertureColors.GlassBorderSubtle, RoundedCornerShape(9.dp)),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(ApertureColors.CharcoalElevated),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = prov.name.take(2).uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = ApertureColors.TextPrimary,
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = prov.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (prov.isEnabled) ApertureColors.TextPrimary else ApertureColors.TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val metaLine = buildList {
                            val badgeLabel = prov.displayFormatBadge(addon.manifest.resolvedEcosystem)
                            if (badgeLabel.isNotBlank()) add(badgeLabel)
                            if (prov.types.isNotEmpty()) add(prov.types.joinToString(" • ") { it.replaceFirstChar { c -> c.uppercase() } })
                            if (prov.languages.isNotEmpty()) add(prov.languages.joinToString(", ").uppercase())
                        }.joinToString(" · ")
                        if (metaLine.isNotBlank()) {
                            Text(
                                text = metaLine,
                                style = MaterialTheme.typography.labelSmall,
                                color = ApertureColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (prov.isEnabled) Color(0xFF4ADE80).copy(alpha = 0.16f) else ApertureColors.CharcoalElevated,
                    ) {
                        Text(
                            text = when {
                                isActiveJs -> "Active"
                                prov.isEnabled -> "Ready"
                                else -> "Off"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (prov.isEnabled) Color(0xFF4ADE80) else ApertureColors.TextTertiary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LoadMoreButton(
    isLoading: Boolean,
    isManga: Boolean = false,
    onClick: () -> Unit,
    testTag: String,
) {
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    val btnShape = if (isExpressive) CircleShape else RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        OutlinedButton(
            onClick = onClick,
            enabled = !isLoading,
            shape = btnShape,
            border = BorderStroke(1.dp, ApertureColors.GlassBorder),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = if (isExpressive) ApertureColors.SecondaryContainer else ApertureColors.Charcoal,
                contentColor = if (isExpressive) ApertureColors.OnSecondaryContainer else ApertureColors.TextPrimary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .apertureFocusRing(shape = btnShape, borderWidth = 2.dp)
                .testTag(testTag),
        ) {
            if (isLoading) {
                ApertureLoadingIndicator(
                    size = 18.dp,
                    color = ApertureColors.AccentWhite,
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(8.dp))
                Text("Loading more...")
            } else {
                Text(if (isManga) "Load more manga" else "Load more anime")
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
    val isTv = LocalIsTv.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (isTv) 24.dp else 20.dp)
            .then(if (isTv) Modifier.tvFocusRowScale() else Modifier),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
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
private fun AddonTopBar(
    addonName: String,
    showSearch: Boolean,
    onBack: () -> Unit,
    onSearchClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .then(if (LocalIsTv.current) Modifier.focusGroup() else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .size(48.dp)
                .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                .testTag("addon_browser_back_button"),
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = ApertureColors.TextPrimary)
        }
        Text(
            text = addonName,
            style = MaterialTheme.typography.titleLarge,
            color = ApertureColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp),
        )
        if (showSearch) {
            IconButton(
                onClick = onSearchClick,
                modifier = Modifier
                    .size(48.dp)
                    .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                    .testTag("addon_search_open_button"),
            ) {
                Icon(Icons.Rounded.Search, contentDescription = "Search $addonName", tint = ApertureColors.TextPrimary)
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
    onBack: () -> Unit,
    secondaryLabel: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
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
                    .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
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
                            .background(ApertureColors.AccentWhite),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Extension,
                            contentDescription = null,
                            tint = ApertureColors.OnAccent,
                            modifier = Modifier.size(28.dp),
                        )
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
                            contentColor = ApertureColors.OnAccent,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("addon_open_settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(primaryLabel, fontWeight = FontWeight.SemiBold)
                    }

                    if (secondaryLabel != null && onSecondaryClick != null) {
                        OutlinedButton(
                            onClick = onSecondaryClick,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ApertureColors.GlassBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = ApertureColors.TextPrimary,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text(secondaryLabel)
                        }
                    }
                }
            }
        }
    }
}
