package com.aperture.app.ui.navigation

import com.aperture.app.BuildConfig
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.aperture.app.data.cloud.AccountSessionState
import com.aperture.app.data.remote.MediaApiConfig
import com.aperture.app.domain.model.ApertureUiStyle
import com.aperture.app.domain.model.PlayerTarget
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.components.LocalNavBlur
import com.aperture.app.ui.components.LocalTvNavMenu
import com.aperture.app.ui.components.TvMinimalBringIntoViewSpec
import com.aperture.app.ui.components.LocalSubtleBlur
import com.aperture.app.ui.components.LocalUiStyle
import com.aperture.app.ui.components.LocalUseGlassUi
import com.aperture.app.ui.components.ProfileAvatar
import com.aperture.app.ui.components.TvNavMenuState
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.components.aperturePressScale
import com.aperture.app.ui.components.isTelevisionDevice
import com.aperture.app.ui.screens.addon.AddonBrowserScreen
import com.aperture.app.ui.screens.details.DetailsScreen
import com.aperture.app.ui.screens.details.PlaybackLaunchPayload
import com.aperture.app.ui.screens.home.HomeScreen
import com.aperture.app.ui.screens.library.LibraryScreen
import com.aperture.app.ui.screens.player.EmbedPlaybackPayload
import com.aperture.app.ui.screens.player.EmbedPlayerScreen
import com.aperture.app.ui.screens.player.PlaybackHttpDiagnostics
import com.aperture.app.ui.screens.player.ExternalQualityPickerDialog
import com.aperture.app.ui.screens.player.PlayerScreen
import com.aperture.app.ui.screens.player.launchExternalPlayer
import com.aperture.app.ui.screens.reader.MangaReaderScreen
import com.aperture.app.ui.screens.reader.NovelReaderScreen
import com.aperture.app.ui.screens.search.SearchScreen
import com.aperture.app.ui.screens.settings.SettingsScreen
import com.aperture.app.ui.theme.ApertureColors
import com.aperture.app.ui.theme.ApertureMotion
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private const val ROUTE_MAIN_TABS = "main_tabs"

enum class TopDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    HOME("home", "Home", Icons.Rounded.Home),
    LIBRARY("library", "Library", Icons.Rounded.Bookmark),
    SETTINGS("settings", "Settings", Icons.Rounded.Settings),
    SEARCH("search", "Search", Icons.Rounded.Search),
}

@Composable
fun ApertureNavHost(
    playbackSessionHolder: PlaybackSessionHolder,
    accountSession: AccountSessionState = AccountSessionState(),
    playerTarget: String = PlayerTarget.APERTURE,
    playerTargetName: String = "Aperture Player",
    requestedTab: TopDestination? = null,
    onRequestedTabOpened: () -> Unit = {},
    debugLaunchPlayer: Boolean = false,
    onDebugPlayerLaunched: () -> Unit = {},
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showBottomBar = currentRoute == ROUTE_MAIN_TABS || currentRoute == null

    val pagerState = rememberPagerState(
        initialPage = TopDestination.HOME.ordinal,
        pageCount = { TopDestination.entries.size },
    )
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    var pendingSearchQuery by remember { mutableStateOf<String?>(null) }
    var pendingAddonsTarget by remember { mutableStateOf<AddonsSettingsTarget?>(null) }
    var returnFromAddonsTarget by remember { mutableStateOf<TopDestination?>(null) }
    var isSettingsSubMenuOpen by remember { mutableStateOf(false) }
    var isHomeDetailOpen by remember { mutableStateOf(false) }
    var isModalSheetOpen by remember { mutableStateOf(false) }
    var pendingExternalPayload by remember { mutableStateOf<PlaybackLaunchPayload?>(null) }

    val context = LocalContext.current
    val isTv = remember(context) { isTelevisionDevice(context) }
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    var tvActiveTabOrdinal by rememberSaveable { mutableIntStateOf(TopDestination.HOME.ordinal) }

    LaunchedEffect(pagerState.currentPage, isTv) {
        if (!isTv && pagerState.currentPage != TopDestination.SEARCH.ordinal) {
            focusManager.clearFocus(force = true)
        }
    }

    fun navigateToTopDestination(dest: TopDestination) {
        val targetIndex = dest.ordinal
        if (navController.currentDestination?.route != ROUTE_MAIN_TABS) {
            navController.popBackStack(ROUTE_MAIN_TABS, inclusive = false)
        }
        if (isTv) {
            focusManager.clearFocus(force = true)
            tvActiveTabOrdinal = targetIndex
            return
        }
        coroutineScope.launch {
            pagerState.animateScrollToPage(
                page = targetIndex,
                animationSpec = if (isExpressive) {
                    ApertureMotion.spatialDefault()
                } else {
                    spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    )
                },
            )
        }
    }

    fun openAddonsSettings(
        category: com.aperture.app.data.addon.AddonContentCategory? = null,
        returnTo: TopDestination? = null,
    ) {
        returnFromAddonsTarget = returnTo
        pendingAddonsTarget = AddonsSettingsTarget(category = category)
        navigateToTopDestination(TopDestination.SETTINGS)
    }

    LaunchedEffect(requestedTab) {
        if (requestedTab != null) {
            navigateToTopDestination(requestedTab)
            onRequestedTabOpened()
        }
    }

    LaunchedEffect(debugLaunchPlayer) {
        if (BuildConfig.DEBUG && (debugLaunchPlayer || playbackSessionHolder.pendingDebugLaunch) && playbackSessionHolder.currentPayload != null) {
            android.util.Log.w("ApertureDebug", "Navigating to player for: ${playbackSessionHolder.currentPayload?.title}")
            onDebugPlayerLaunched()
            navController.navigate("player") {
                launchSingleTop = true
            }
        }
    }

    fun navigateToDetails(id: String, detailPath: String, title: String = "") {
        val safeId = id.ifBlank { "unknown" }
        val encodedSlug = android.net.Uri.encode(detailPath)
        val encodedTitle = android.net.Uri.encode(title)
        navController.navigate("details/$safeId?slug=$encodedSlug&title=$encodedTitle")
    }

    fun launchNativeInAperture(payload: PlaybackLaunchPayload) {
        playbackSessionHolder.currentPayload = payload
        navController.navigate("player")
    }

    fun openEmbedStream(payload: PlaybackLaunchPayload, stream: com.aperture.app.domain.model.StreamSource, popPlayer: Boolean = false) {
        val embedHost = PlaybackHttpDiagnostics.extractSafeHost(stream.url)
            .takeIf { it != "unknown" }
        val episodeNum = payload.episode.coerceAtLeast(1)
        playbackSessionHolder.currentEmbedPayload = EmbedPlaybackPayload(
            addonId = payload.addonId.ifBlank { stream.providerId },
            addonName = stream.providerName.ifBlank { "Embed" },
            animeId = payload.subjectId,
            title = payload.title,
            episode = episodeNum,
            totalEpisodes = payload.totalEpisodesInSeason.coerceAtLeast(episodeNum),
            embedPageTemplate = stream.url,
            allowedEmbedHosts = listOfNotNull(embedHost),
            posterUrl = payload.posterUrl,
            backdropUrl = payload.backdropUrl,
            sourceItemId = payload.sourceItemId.ifBlank { payload.subjectId },
            requestHeaders = PlaybackHttpDiagnostics.sanitizePlaybackHeaders(stream.headers),
        )
        navController.navigate("embed_player") {
            if (popPlayer) {
                popUpTo("player") { inclusive = true }
            }
        }
    }

    fun launchVideoPayload(payload: PlaybackLaunchPayload) {
        val initialStream = payload.streams.getOrNull(
            payload.initialStreamIndex.coerceIn(0, (payload.streams.size - 1).coerceAtLeast(0)),
        )
        val allEmbedOnly = payload.streams.isNotEmpty() && payload.streams.all { it.isEmbed }
        if (!PlayerTarget.isExternal(playerTarget) && initialStream != null && (initialStream.isEmbed || allEmbedOnly)) {
            openEmbedStream(payload, initialStream, popPlayer = false)
            return
        }
        val allExternalOnly = payload.streams.isNotEmpty() &&
            payload.streams.all {
                it.format.equals("MAGNET", ignoreCase = true) ||
                    it.format.equals("EXTERNAL", ignoreCase = true) ||
                    it.url.startsWith("magnet:", ignoreCase = true)
            }
        if ((PlayerTarget.isExternal(playerTarget) || allExternalOnly) && payload.streams.isNotEmpty()) {
            pendingExternalPayload = payload
        } else {
            launchNativeInAperture(payload)
        }
    }

    val activeTopOrdinal = if (isTv) tvActiveTabOrdinal else pagerState.currentPage
    BackHandler(
        enabled = showBottomBar &&
            activeTopOrdinal != TopDestination.HOME.ordinal &&
            !(activeTopOrdinal == TopDestination.SETTINGS.ordinal && isSettingsSubMenuOpen),
    ) {
        navigateToTopDestination(TopDestination.HOME)
    }

    val currentTopDest = TopDestination.entries.getOrNull(activeTopOrdinal) ?: TopDestination.HOME
    val showTvCornerNav = isTv && showBottomBar && !(currentTopDest == TopDestination.HOME && isHomeDetailOpen)
    val tvNavMenuState = remember(currentTopDest, showTvCornerNav) {
        if (!showTvCornerNav) {
            null
        } else {
            val tvLabel = when (currentTopDest) {
                TopDestination.LIBRARY -> "Saved"
                else -> currentTopDest.label
            }
            TvNavMenuState(
                currentRoute = currentTopDest.route,
                currentLabel = tvLabel,
                currentIcon = currentTopDest.icon,
                onSelectHome = { navigateToTopDestination(TopDestination.HOME) },
                onSelectSaved = { navigateToTopDestination(TopDestination.LIBRARY) },
                onSelectSettings = { navigateToTopDestination(TopDestination.SETTINGS) },
                onSelectSearch = { navigateToTopDestination(TopDestination.SEARCH) },
            )
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    val compositionLocals = remember(isTv, tvNavMenuState) {
        if (isTv) {
            arrayOf(
                LocalIsTv provides true,
                LocalBringIntoViewSpec provides TvMinimalBringIntoViewSpec,
                LocalTvNavMenu provides tvNavMenuState,
            )
        } else {
            arrayOf(
                LocalIsTv provides false,
                LocalTvNavMenu provides null,
            )
        }
    }

    CompositionLocalProvider(*compositionLocals) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ApertureColors.PureBlack),
        ) {
            val navHostContent: @Composable (Modifier) -> Unit = { hostModifier ->
                NavHost(
                    navController = navController,
                    startDestination = ROUTE_MAIN_TABS,
                    enterTransition = {
                        if (isTv) {
                            fadeIn(animationSpec = tween(150))
                        } else {
                            slideInHorizontally(
                                animationSpec = ApertureMotion.pageSlideSpec(),
                                initialOffsetX = { fullWidth -> fullWidth },
                            )
                        }
                    },
                    exitTransition = {
                        if (isTv) {
                            fadeOut(animationSpec = tween(150))
                        } else {
                            slideOutHorizontally(
                                animationSpec = ApertureMotion.pageSlideSpec(),
                                targetOffsetX = { fullWidth -> -(fullWidth * 28) / 100 },
                            )
                        }
                    },
                    popEnterTransition = {
                        if (isTv) {
                            fadeIn(animationSpec = tween(150))
                        } else {
                            slideInHorizontally(
                                animationSpec = ApertureMotion.pageSlideSpec(),
                                initialOffsetX = { fullWidth -> -(fullWidth * 28) / 100 },
                            )
                        }
                    },
                    popExitTransition = {
                        if (isTv) {
                            fadeOut(animationSpec = tween(150))
                        } else {
                            slideOutHorizontally(
                                animationSpec = ApertureMotion.pageSlideSpec(),
                                targetOffsetX = { fullWidth -> fullWidth },
                            )
                        }
                    },
                    modifier = hostModifier.background(ApertureColors.PureBlack),
                ) {
                    composable(ROUTE_MAIN_TABS) {
                        val renderTopPage: @Composable (Int) -> Unit = { page ->
                            when (TopDestination.entries[page]) {
                                TopDestination.HOME -> {
                                    HomeScreen(
                                        tabId = MediaApiConfig.TabId.ALL,
                                        sectionTitle = "Home",
                                        onMediaClick = { item -> navigateToDetails(item.id, item.detailPath, item.title) },
                                        onResumeClick = { entry -> navigateToDetails(entry.subjectId, entry.detailPath, entry.title) },
                                        onAddonMediaClick = { addonId, item ->
                                            playbackSessionHolder.pendingAddonItem = PendingAddonItemPayload(
                                                addonId = addonId,
                                                item = item,
                                                aniListMeta = null,
                                            )
                                            val encoded = android.net.Uri.encode(addonId)
                                            navController.navigate("addon_browser/$encoded?openItem=true")
                                        },
                                        onSearchClick = { navigateToTopDestination(TopDestination.SEARCH) },
                                        onOpenLibrary = { navigateToTopDestination(TopDestination.LIBRARY) },
                                        onAddonClick = { addonId ->
                                            val encoded = android.net.Uri.encode(addonId)
                                            navController.navigate("addon_browser/$encoded")
                                        },
                                        onOpenSettings = { navigateToTopDestination(TopDestination.SETTINGS) },
                                        onOpenAddonsCategory = { category ->
                                            openAddonsSettings(category = category, returnTo = TopDestination.HOME)
                                        },
                                        onLaunchPlayer = ::launchVideoPayload,
                                        onLaunchEmbedPlayer = { payload ->
                                            playbackSessionHolder.currentEmbedPayload = payload
                                            navController.navigate("embed_player")
                                        },
                                        onLaunchMangaReader = { payload ->
                                            playbackSessionHolder.currentMangaPayload = payload
                                            if (navController.currentDestination?.route != "manga_reader") {
                                                navController.navigate("manga_reader") {
                                                    launchSingleTop = true
                                                }
                                            }
                                        },
                                        onLaunchNovelReader = { payload ->
                                            playbackSessionHolder.currentNovelPayload = payload
                                            if (navController.currentDestination?.route != "novel_reader") {
                                                navController.navigate("novel_reader") {
                                                    launchSingleTop = true
                                                }
                                            }
                                        },
                                        onDetailOpenChanged = { open -> isHomeDetailOpen = open },
                                        onModalSheetOpenChanged = { open -> isModalSheetOpen = open },
                                    )
                                }

                                TopDestination.SEARCH -> {
                                    SearchScreen(
                                        onMediaClick = { item -> navigateToDetails(item.id, item.detailPath, item.title) },
                                        onAddonMediaClick = { addonId, item, aniListMeta ->
                                            playbackSessionHolder.pendingAddonItem = PendingAddonItemPayload(
                                                addonId = addonId,
                                                item = item,
                                                aniListMeta = aniListMeta,
                                            )
                                            val encoded = android.net.Uri.encode(addonId)
                                            navController.navigate("addon_browser/$encoded?openItem=true")
                                        },
                                        onOpenSettings = { navigateToTopDestination(TopDestination.SETTINGS) },
                                        externalQuery = pendingSearchQuery,
                                        onExternalQueryConsumed = { pendingSearchQuery = null },
                                    )
                                }

                                TopDestination.LIBRARY -> {
                                    LibraryScreen(
                                        onMediaClick = { item -> navigateToDetails(item.id, item.detailPath, item.title) },
                                        onResumeClick = { entry -> navigateToDetails(entry.subjectId, entry.detailPath, entry.title) },
                                        onAddonMediaClick = { addonId, item ->
                                            playbackSessionHolder.pendingAddonItem = PendingAddonItemPayload(
                                                addonId = addonId,
                                                item = item,
                                                aniListMeta = null,
                                            )
                                            val encoded = android.net.Uri.encode(addonId)
                                            navController.navigate("addon_browser/$encoded?openItem=true")
                                        },
                                        onPlayDownload = ::launchVideoPayload,
                                        onBrowse = { navigateToTopDestination(TopDestination.HOME) },
                                    )
                                }

                                TopDestination.SETTINGS -> {
                                    val isSettingsActive = if (isTv) {
                                        tvActiveTabOrdinal == TopDestination.SETTINGS.ordinal
                                    } else {
                                        pagerState.currentPage == TopDestination.SETTINGS.ordinal
                                    }
                                    SettingsScreen(
                                        isVisible = isSettingsActive,
                                        addonsSettingsTarget = pendingAddonsTarget,
                                        onAddonsSettingsTargetConsumed = { pendingAddonsTarget = null },
                                        onReturnFromAddonsShortcut = returnFromAddonsTarget?.let { dest ->
                                            {
                                                returnFromAddonsTarget = null
                                                navigateToTopDestination(dest)
                                            }
                                        },
                                        onSubMenuOpenChanged = { open -> isSettingsSubMenuOpen = open },
                                        onOpenMdblistQuery = { title ->
                                            pendingSearchQuery = title
                                            navigateToTopDestination(TopDestination.SEARCH)
                                        },
                                    )
                                }
                            }
                        }

                        if (isTv) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                renderTopPage(tvActiveTabOrdinal.coerceIn(0, TopDestination.entries.lastIndex))
                            }
                        } else {
                            val pagerScrollEnabled = !(pagerState.currentPage == TopDestination.SETTINGS.ordinal && isSettingsSubMenuOpen)
                            HorizontalPager(
                                state = pagerState,
                                userScrollEnabled = pagerScrollEnabled,
                                beyondViewportPageCount = 1,
                                modifier = Modifier.fillMaxSize(),
                            ) { page ->
                                renderTopPage(page)
                            }
                        }
                    }

                    composable(
                        route = "details/{subjectId}?slug={slug}&title={title}",
                        arguments = listOf(
                            navArgument("subjectId") { type = NavType.StringType },
                            navArgument("slug") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                            navArgument("title") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                        ),
                    ) {
                        DetailsScreen(
                            onBack = { navController.popBackStack() },
                            onLaunchPlayer = ::launchVideoPayload,
                            onFallbackToSearch = { query ->
                                pendingSearchQuery = query
                                if (navController.currentDestination?.route?.startsWith("details/") == true) {
                                    navController.popBackStack()
                                }
                                navigateToTopDestination(TopDestination.SEARCH)
                            },
                        )
                    }

                    composable("player") {
                        val payload = playbackSessionHolder.currentPayload
                        if (payload != null) {
                            PlayerScreen(
                                payload = payload,
                                onBack = {
                                    playbackSessionHolder.debugDisableAudio = false
                                    navController.popBackStack()
                                },
                                debugDisableAudio = BuildConfig.DEBUG && playbackSessionHolder.debugDisableAudio,
                                onOpenEmbed = { embedStream ->
                                    playbackSessionHolder.debugDisableAudio = false
                                    openEmbedStream(payload, embedStream, popPlayer = true)
                                },
                            )
                        }
                    }

                    composable("embed_player") {
                        val embedPayload = playbackSessionHolder.currentEmbedPayload
                        if (embedPayload != null) {
                            EmbedPlayerScreen(
                                payload = embedPayload,
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }

                    composable("manga_reader") {
                        val mangaPayload by playbackSessionHolder.mangaPayloadFlow.collectAsStateWithLifecycle()
                        val activeMangaPayload = mangaPayload
                        if (activeMangaPayload != null) {
                            MangaReaderScreen(
                                payload = activeMangaPayload,
                                onBack = {
                                    navController.popBackStack("manga_reader", inclusive = true)
                                },
                            )
                        }
                    }

                    composable("novel_reader") {
                        val novelPayload by playbackSessionHolder.novelPayloadFlow.collectAsStateWithLifecycle()
                        val activeNovelPayload = novelPayload
                        if (activeNovelPayload != null) {
                            NovelReaderScreen(
                                payload = activeNovelPayload,
                                onBack = {
                                    navController.popBackStack("novel_reader", inclusive = true)
                                },
                            )
                        }
                    }

                    composable(
                        route = "addon_browser/{addonId}?openItem={openItem}",
                        arguments = listOf(
                            navArgument("addonId") { type = NavType.StringType },
                            navArgument("openItem") {
                                type = NavType.BoolType
                                defaultValue = false
                            },
                        ),
                    ) { backStackEntry ->
                        val openItem = backStackEntry.arguments?.getBoolean("openItem") ?: false
                        val routeAddonId = backStackEntry.arguments?.getString("addonId").orEmpty()
                        val pending = remember(openItem, routeAddonId) {
                            if (openItem) {
                                playbackSessionHolder.pendingAddonItem?.takeIf { it.addonId == routeAddonId }
                            } else {
                                null
                            }
                        }
                        AddonBrowserScreen(
                            addonIdOverride = routeAddonId.ifBlank { null },
                            initialItem = pending?.item,
                            initialAniListMeta = pending?.aniListMeta,
                            onInitialItemConsumed = {
                                if (playbackSessionHolder.pendingAddonItem?.addonId == routeAddonId) {
                                    playbackSessionHolder.pendingAddonItem = null
                                }
                            },
                            exitOnDetailBack = openItem,
                            onBack = { navController.popBackStack() },
                            onOpenAddonsSettings = { openAddonsSettings(null) },
                            onLaunchPlayer = ::launchVideoPayload,
                            onLaunchEmbedPlayer = { payload ->
                                playbackSessionHolder.currentEmbedPayload = payload
                                navController.navigate("embed_player")
                            },
                            onLaunchMangaReader = { payload ->
                                playbackSessionHolder.currentMangaPayload = payload
                                if (navController.currentDestination?.route != "manga_reader") {
                                    navController.navigate("manga_reader") {
                                        launchSingleTop = true
                                    }
                                }
                            },
                            onLaunchNovelReader = { payload ->
                                playbackSessionHolder.currentNovelPayload = payload
                                if (navController.currentDestination?.route != "novel_reader") {
                                    navController.navigate("novel_reader") {
                                        launchSingleTop = true
                                    }
                                }
                            },
                        )
                    }
                }
            }

            val hazeState = rememberHazeState(blurEnabled = LocalSubtleBlur.current && HazeDefaults.blurEnabled())
            if (isTv) {
                navHostContent(Modifier.fillMaxSize())
            } else {
                val dockController = rememberScrollAwareDockController()
                val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

                LaunchedEffect(currentRoute, pagerState.currentPage, isSettingsSubMenuOpen, isHomeDetailOpen) {
                    if (currentRoute != ROUTE_MAIN_TABS || pagerState.currentPage != TopDestination.HOME.ordinal) {
                        isModalSheetOpen = false
                    }
                    dockController.show()
                }

                Scaffold(
                    containerColor = ApertureColors.PureBlack,
                    bottomBar = {
                        if (showBottomBar) {
                            val showNavArea = !isImeVisible && !isModalSheetOpen
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.BottomCenter,
                            ) {
                                AnimatedVisibility(
                                    visible = showNavArea,
                                    enter = fadeIn(
                                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                    ),
                                    exit = fadeOut(
                                        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                                    ),
                                ) {
                                    PersistentBottomNavBlur(hazeState = hazeState)
                                }
                                AnimatedVisibility(
                                    visible = dockController.isVisible && showNavArea,
                                    enter = slideInVertically(
                                        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                                        initialOffsetY = { fullHeight -> fullHeight },
                                    ) + fadeIn(
                                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                    ),
                                    exit = slideOutVertically(
                                        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                                        targetOffsetY = { fullHeight -> fullHeight },
                                    ) + fadeOut(
                                        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                                    ),
                                ) {
                                    ApertureGlassNavigationBar(
                                        hazeState = hazeState,
                                        pagerState = pagerState,
                                        accountSession = accountSession,
                                        onSelect = ::navigateToTopDestination,
                                    )
                                }
                            }
                        }
                    },
                ) { _ ->
                    navHostContent(
                        Modifier
                            .fillMaxSize()
                            .nestedScroll(dockController.nestedScrollConnection)
                            .hazeSource(hazeState),
                    )
                }
            }

            pendingExternalPayload?.let { externalPayload ->
                ExternalQualityPickerDialog(
                    payload = externalPayload,
                    playerTargetName = playerTargetName,
                    onSelectStream = { stream ->
                        pendingExternalPayload = null
                        val launched = launchExternalPlayer(
                            context = context,
                            payload = externalPayload,
                            stream = stream,
                            targetPackage = playerTarget,
                        )
                        if (!launched) {
                            val idx = externalPayload.streams.indexOf(stream).coerceAtLeast(0)
                            launchNativeInAperture(externalPayload.copy(initialStreamIndex = idx))
                        }
                    },
                    onSelectStreamWithOptions = { stream, subtitle, pkgOverride ->
                        pendingExternalPayload = null
                        val launched = launchExternalPlayer(
                            context = context,
                            payload = externalPayload,
                            stream = stream,
                            targetPackage = pkgOverride ?: playerTarget,
                            selectedSubtitle = subtitle,
                        )
                        if (!launched) {
                            val idx = externalPayload.streams.indexOf(stream).coerceAtLeast(0)
                            launchNativeInAperture(externalPayload.copy(initialStreamIndex = idx))
                        }
                    },
                    onFallbackToAperture = {
                        pendingExternalPayload = null
                        launchNativeInAperture(externalPayload)
                    },
                    onDismiss = { pendingExternalPayload = null },
                )
            }
        }
    }
}

// Pure obsidian frosted glass on Android 12+; older versions get a translucent dark fallback tint.
private val DockHaze = HazeStyle(
    backgroundColor = Color(0xFF0A0B0E),
    tints = listOf(HazeTint(Color(0x520A0B0E))),
    blurRadius = 32.dp,
    noiseFactor = 0f,
    fallbackTint = HazeTint(Color(0xD80A0B0E)),
)

/** Subtle persistent frosted backdrop strip kept visible even while the dock hides on scroll. */
@Composable
private fun PersistentBottomNavBlur(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    val useGlassUi = LocalUseGlassUi.current
    val uiStyle = LocalUiStyle.current
    val isIos = uiStyle == ApertureUiStyle.IOS
    val isExpressive = uiStyle == ApertureUiStyle.EXPRESSIVE
    if (!LocalSubtleBlur.current || !LocalNavBlur.current) return
    val isLightPalette = ApertureColors.IsLight
    val pureBlackColor = ApertureColors.PureBlack
    val useBackdropBlur = useGlassUi || isIos || isExpressive

    val backdropHazeStyle = remember(pureBlackColor, isLightPalette) {
        HazeStyle(
            backgroundColor = pureBlackColor,
            tints = listOf(HazeTint(pureBlackColor.copy(alpha = if (isLightPalette) 0.16f else 0.14f))),
            blurRadius = 10.dp,
            noiseFactor = 0f,
            fallbackTint = HazeTint(pureBlackColor.copy(alpha = if (isLightPalette) 0.62f else 0.58f)),
        )
    }
    val scrimBrush = remember(useBackdropBlur, pureBlackColor) {
        Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                pureBlackColor.copy(alpha = if (useBackdropBlur) 0.08f else 0.18f),
                pureBlackColor.copy(alpha = if (useBackdropBlur) 0.24f else 0.42f),
            ),
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (useBackdropBlur) {
                    Modifier.hazeEffect(state = hazeState, style = backdropHazeStyle) {
                        blurEnabled = true
                        progressive = HazeProgressive.verticalGradient(
                            easing = EaseOut,
                            startY = 0f,
                            startIntensity = 0f,
                            endY = Float.POSITIVE_INFINITY,
                            endIntensity = 1f,
                            preferPerformance = true,
                        )
                    }
                } else {
                    Modifier
                },
            )
            .background(scrimBrush)
            .navigationBarsPadding()
            .height(68.dp),
    )
}

@Composable
private fun ApertureGlassNavigationBar(
    hazeState: HazeState,
    pagerState: PagerState,
    accountSession: AccountSessionState,
    onSelect: (TopDestination) -> Unit,
) {
    val useGlassUi = LocalUseGlassUi.current
    val uiStyle = LocalUiStyle.current
    val isExpressive = uiStyle == ApertureUiStyle.EXPRESSIVE
    val isIos = uiStyle == ApertureUiStyle.IOS
    if (isExpressive) {
        ApertureExpressiveNavigationBar(
            pagerState = pagerState,
            accountSession = accountSession,
            onSelect = onSelect,
        )
        return
    }
    val dockTabs = remember { listOf(TopDestination.HOME, TopDestination.LIBRARY, TopDestination.SETTINGS) }
    val currentPage by remember(pagerState) { derivedStateOf { pagerState.currentPage } }
    val currentDest = TopDestination.entries.getOrNull(currentPage) ?: TopDestination.HOME
    val isSearchSelected = currentDest == TopDestination.SEARCH
    val dockSelectedIndex = dockTabs.indexOf(currentDest).let { if (it >= 0) it else 0 }
    val barHeight = 64.dp
    val accentColor = ApertureColors.AccentWhite
    val pureBlackColor = ApertureColors.PureBlack
    val glassBorderColor = ApertureColors.GlassBorder
    val glassBorderSubtleColor = ApertureColors.GlassBorderSubtle
    val glassHighlight = remember(isExpressive, isIos, accentColor) {
        when {
            isIos -> accentColor
            isExpressive -> lerp(Color.White, accentColor, 0.28f)
            else -> Color.White
        }
    }

    val isLightPalette = ApertureColors.IsLight
    // Theme-aware frosted glass for the dock pill and search circle.
    val dockHazeStyle = remember(pureBlackColor, isLightPalette) {
        if (isLightPalette) {
            HazeStyle(
                backgroundColor = Color(0xFFF6F7FB),
                tints = listOf(HazeTint(Color(0x42F6F7FB))),
                blurRadius = 18.dp,
                noiseFactor = 0f,
                fallbackTint = HazeTint(Color(0xCCF6F7FB)),
            )
        } else {
            DockHaze.copy(
                tints = listOf(HazeTint(Color(0x3D0A0B0E))),
                blurRadius = 18.dp,
            )
        }
    }
    val dockGlassFill = remember(glassHighlight, isIos, isLightPalette) {
        if (isIos && isLightPalette) {
            Brush.verticalGradient(colors = listOf(Color(0xF0FFFFFF), Color(0xE6FFFFFF)))
        } else if (isIos) {
            Brush.verticalGradient(colors = listOf(Color(0xD61A1A20), Color(0xCC141419)))
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    glassHighlight.copy(alpha = 0.10f),
                    Color.White.copy(alpha = 0.02f),
                    glassHighlight.copy(alpha = 0.045f),
                ),
            )
        }
    }
    val dockGlassBorder = remember(glassHighlight, isIos, isLightPalette) {
        if (isIos && isLightPalette) {
            Brush.verticalGradient(colors = listOf(Color(0x22000000), Color(0x14000000)))
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    glassHighlight.copy(alpha = 0.36f),
                    Color.White.copy(alpha = 0.07f),
                    glassHighlight.copy(alpha = 0.15f),
                ),
            )
        }
    }
    val searchSelectedFill = remember(glassHighlight, isIos, isLightPalette) {
        if (isIos && isLightPalette) {
            Brush.verticalGradient(colors = listOf(Color(0xFF111216), Color(0xFF1D1F26)))
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    glassHighlight.copy(alpha = 0.24f),
                    glassHighlight.copy(alpha = 0.10f),
                    glassHighlight.copy(alpha = 0.15f),
                ),
            )
        }
    }
    val searchSelectedBorder = remember(glassHighlight, isIos, isLightPalette) {
        if (isIos && isLightPalette) {
            Brush.verticalGradient(colors = listOf(Color(0x33000000), Color(0x22000000)))
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    glassHighlight.copy(alpha = 0.52f),
                    Color.White.copy(alpha = 0.14f),
                    glassHighlight.copy(alpha = 0.24f),
                ),
            )
        }
    }
    val fallbackBg = if (isLightPalette) Color(0xF0FFFFFF) else Color(0xEB0E0E12)
    val fallbackBorder = remember(glassBorderColor, glassBorderSubtleColor) {
        Brush.verticalGradient(
            colors = listOf(glassBorderColor, glassBorderSubtleColor),
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        val isWideTablet = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
        Row(
            modifier = Modifier
                .widthIn(max = if (isIos && isWideTablet) 480.dp else 396.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val dockModifier = when {
                isExpressive -> Modifier
                    .weight(1f)
                    .height(barHeight)
                    .shadow(
                        elevation = 6.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black.copy(alpha = 0.35f),
                        spotColor = Color.Black.copy(alpha = 0.45f),
                    )
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, shape = CircleShape)
                useGlassUi || isIos -> Modifier
                    .weight(1f)
                    .height(barHeight)
                    .shadow(
                        elevation = if (isIos && isLightPalette) 12.dp else 6.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black.copy(alpha = if (isIos && isLightPalette) 0.16f else 0.55f),
                        spotColor = Color.Black.copy(alpha = if (isIos && isLightPalette) 0.20f else 0.72f),
                    )
                    .clip(CircleShape)
                    .hazeEffect(hazeState, dockHazeStyle)
                    .background(dockGlassFill, shape = CircleShape)
                    .border(width = if (isIos && isLightPalette) 0.6.dp else 0.8.dp, brush = dockGlassBorder, shape = CircleShape)
                else -> Modifier
                    .weight(1f)
                    .height(barHeight)
                    .clip(CircleShape)
                    .background(fallbackBg, CircleShape)
                    .border(0.75.dp, ApertureColors.GlassBorder, CircleShape)
            }

            Box(modifier = dockModifier) {
                SlidingNavigationBarContent(
                    dockTabs = dockTabs,
                    pagerState = pagerState,
                    selectedDockIndex = dockSelectedIndex,
                    isSearchSelected = isSearchSelected,
                    accountSession = accountSession,
                    useGlassUi = useGlassUi,
                    isExpressive = isExpressive,
                    isIos = isIos,
                    glassHighlight = glassHighlight,
                    onSelect = onSelect,
                )
            }

            // Detached circular Search button (M3 Expressive FAB in Expressive mode; frosted glass circle in Glass/iOS)
            val searchInteraction = remember { MutableInteractionSource() }
            val searchActiveScale by animateFloatAsState(
                targetValue = if (isSearchSelected) 1.05f else 1f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 380f),
                label = "search_circle_scale",
            )
            val searchCornerRadius by animateDpAsState(
                targetValue = if (isExpressive && isSearchSelected) 20.dp else barHeight / 2,
                animationSpec = ApertureMotion.spatialExpressiveBounce(),
                label = "search_fab_corner",
            )
            val searchShape = if (isExpressive) RoundedCornerShape(searchCornerRadius) else CircleShape
            Box(
                modifier = Modifier
                    .size(barHeight)
                    .graphicsLayer {
                        scaleX = searchActiveScale
                        scaleY = searchActiveScale
                    }
                    .then(
                        when {
                            isExpressive -> Modifier.shadow(
                                elevation = 6.dp,
                                shape = searchShape,
                                ambientColor = Color.Black.copy(alpha = 0.35f),
                                spotColor = Color.Black.copy(alpha = 0.45f),
                            )
                            useGlassUi || isIos -> Modifier.shadow(
                                elevation = if (isIos && isLightPalette) 12.dp else 6.dp,
                                shape = searchShape,
                                ambientColor = Color.Black.copy(alpha = if (isIos && isLightPalette) 0.16f else 0.55f),
                                spotColor = Color.Black.copy(alpha = if (isIos && isLightPalette) 0.20f else 0.72f),
                            )
                            else -> Modifier
                        },
                    )
                    .aperturePressScale(interactionSource = searchInteraction, pressedScale = 0.90f)
                    .apertureFocusRing(shape = searchShape, focusedScale = 1.04f)
                    .clip(searchShape)
                    .then(
                        when {
                            isExpressive -> Modifier.background(
                                color = if (isSearchSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                },
                                shape = searchShape,
                            )
                            useGlassUi || isIos -> Modifier
                                .hazeEffect(hazeState, dockHazeStyle)
                                .background(
                                    brush = if (isSearchSelected) searchSelectedFill else dockGlassFill,
                                    shape = searchShape,
                                )
                                .border(
                                    width = if (isSearchSelected) 0.95.dp else 0.8.dp,
                                    brush = if (isSearchSelected) searchSelectedBorder else dockGlassBorder,
                                    shape = searchShape,
                                )
                            isSearchSelected -> Modifier
                                .background(ApertureColors.CharcoalElevated, searchShape)
                                .border(width = 0.75.dp, brush = fallbackBorder, shape = searchShape)
                            else -> Modifier
                                .background(fallbackBg, searchShape)
                                .border(width = 0.75.dp, brush = fallbackBorder, shape = searchShape)
                        },
                    )
                    .clickable(
                        interactionSource = searchInteraction,
                        indication = null,
                        onClick = { onSelect(TopDestination.SEARCH) },
                    )
                    .testTag("nav_${TopDestination.SEARCH.route}"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = TopDestination.SEARCH.icon,
                    contentDescription = TopDestination.SEARCH.label,
                    tint = when {
                        isExpressive && isSearchSelected -> MaterialTheme.colorScheme.onPrimary
                        isExpressive -> MaterialTheme.colorScheme.onPrimaryContainer
                        isSearchSelected -> Color.White
                        isIos && isLightPalette -> Color(0xFF3E424E)
                        else -> ApertureColors.TextSecondary.copy(alpha = 0.86f)
                    },
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

/**
 * Material 3 Expressive floating expanding-pill navigation bar.
 * Left capsule holds Home, Library, and Settings; Search sits in a separate
 * matching capsule right beside it. Whichever tab is active expands smoothly
 * into a highlighted pill showing both icon and label, while inactive tabs
 * collapse to clean icon-only targets.
 */
@Composable
private fun ApertureExpressiveNavigationBar(
    pagerState: PagerState,
    accountSession: AccountSessionState,
    onSelect: (TopDestination) -> Unit,
) {
    val activePage by remember(pagerState) { derivedStateOf { pagerState.targetPage } }
    val currentDest = TopDestination.entries.getOrNull(activePage) ?: TopDestination.HOME
    val dockTabs = remember { listOf(TopDestination.HOME, TopDestination.LIBRARY, TopDestination.SETTINGS) }
    val allNavTabs = remember { listOf(TopDestination.HOME, TopDestination.LIBRARY, TopDestination.SETTINGS, TopDestination.SEARCH) }
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val maxOverscrollPx = with(density) { 8.dp.toPx() }

    val tabCentersInRoot = remember { mutableStateMapOf<TopDestination, Float>() }
    var barRootLeft by remember { mutableFloatStateOf(0f) }
    var barRootRight by remember { mutableFloatStateOf(0f) }

    var isScrubbingBar by remember { mutableStateOf(false) }
    var previewDest by remember { mutableStateOf<TopDestination?>(null) }
    var scrubOverscrollPx by remember { mutableFloatStateOf(0f) }
    var releaseOverscrollPx by remember { mutableFloatStateOf(0f) }
    val dragLift = remember { Animatable(0f) }
    val overscrollAnim = remember { Animatable(0f) }

    LaunchedEffect(isScrubbingBar) {
        dragLift.animateTo(
            targetValue = if (isScrubbingBar) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.68f, stiffness = 360f),
        )
    }

    LaunchedEffect(isScrubbingBar) {
        if (!isScrubbingBar && abs(releaseOverscrollPx) > 0.25f) {
            overscrollAnim.snapTo(releaseOverscrollPx)
            releaseOverscrollPx = 0f
            overscrollAnim.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.58f, stiffness = 320f),
            )
        }
    }

    val displayedDest = if (isScrubbingBar) (previewDest ?: currentDest) else currentDest

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .onGloballyPositioned { coords ->
                    val bounds = coords.boundsInRoot()
                    barRootLeft = bounds.left
                    barRootRight = bounds.right
                }
                .pointerInput(allNavTabs, maxOverscrollPx) {
                    var frozenCenters: List<Pair<TopDestination, Float>> = emptyList()
                    var lastHapticDest: TopDestination? = null
                    detectHorizontalDragGestures(
                        onDragStart = { startOffset ->
                            frozenCenters = allNavTabs.mapNotNull { tab ->
                                tabCentersInRoot[tab]?.let { tab to it }
                            }
                            if (frozenCenters.isEmpty()) return@detectHorizontalDragGestures
                            isScrubbingBar = true
                            scrubOverscrollPx = 0f
                            val fingerRootX = barRootLeft + startOffset.x
                            val nearest = frozenCenters.minByOrNull { abs(it.second - fingerRootX) }?.first
                                ?: currentDest
                            previewDest = nearest
                            lastHapticDest = nearest
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                        onHorizontalDrag = { change, _ ->
                            if (frozenCenters.isEmpty()) return@detectHorizontalDragGestures
                            change.consume()
                            val fingerRootX = barRootLeft + change.position.x
                            val nearest = frozenCenters.minByOrNull { abs(it.second - fingerRootX) }?.first
                                ?: return@detectHorizontalDragGestures
                            if (nearest != lastHapticDest) {
                                lastHapticDest = nearest
                                previewDest = nearest
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            val overscrollRaw = when {
                                fingerRootX < barRootLeft -> fingerRootX - barRootLeft
                                fingerRootX > barRootRight -> fingerRootX - barRootRight
                                else -> 0f
                            }
                            scrubOverscrollPx = if (abs(overscrollRaw) > 0.5f) {
                                val sign = if (overscrollRaw >= 0f) 1f else -1f
                                sign * (maxOverscrollPx * (1f - 1f / (1f + abs(overscrollRaw) / (maxOverscrollPx * 2.4f))))
                            } else {
                                0f
                            }
                        },
                        onDragEnd = {
                            val target = previewDest
                            releaseOverscrollPx = scrubOverscrollPx
                            isScrubbingBar = false
                            scrubOverscrollPx = 0f
                            previewDest = null
                            frozenCenters = emptyList()
                            if (target != null) {
                                onSelect(target)
                            }
                        },
                        onDragCancel = {
                            releaseOverscrollPx = scrubOverscrollPx
                            isScrubbingBar = false
                            scrubOverscrollPx = 0f
                            previewDest = null
                            frozenCenters = emptyList()
                        },
                    )
                },
        ) {
            // Main floating capsule: Home, Library, Settings
            Row(
                modifier = Modifier
                    .graphicsLayer {
                        val lift = dragLift.value
                        val edgeX = if (isScrubbingBar) scrubOverscrollPx else overscrollAnim.value
                        val isMainActive = displayedDest != TopDestination.SEARCH
                        val scale = 1f + if (isMainActive) 0.025f * lift else 0f
                        translationX = edgeX
                        scaleX = scale
                        scaleY = scale
                    }
                    .shadow(
                        elevation = 10.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black.copy(alpha = 0.42f),
                        spotColor = Color.Black.copy(alpha = 0.52f),
                    )
                    .clip(CircleShape)
                    .background(scheme.surfaceContainerHigh, CircleShape)
                    .padding(horizontal = 6.dp, vertical = 6.dp)
                    .animateContentSize(animationSpec = ApertureMotion.spatialExpressiveBounce()),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                dockTabs.forEach { dest ->
                    ExpressiveNavPillItem(
                        dest = dest,
                        isSelected = dest == displayedDest,
                        accountSession = accountSession,
                        onClick = { onSelect(dest) },
                        onCenterMeasured = { centerX -> tabCentersInRoot[dest] = centerX },
                    )
                }
            }

            // Separate matching Search capsule on the right
            Row(
                modifier = Modifier
                    .graphicsLayer {
                        val lift = dragLift.value
                        val edgeX = if (isScrubbingBar) scrubOverscrollPx else overscrollAnim.value
                        val isSearchActive = displayedDest == TopDestination.SEARCH
                        val scale = 1f + if (isSearchActive) 0.03f * lift else 0f
                        translationX = edgeX
                        scaleX = scale
                        scaleY = scale
                    }
                    .shadow(
                        elevation = 10.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black.copy(alpha = 0.42f),
                        spotColor = Color.Black.copy(alpha = 0.52f),
                    )
                    .clip(CircleShape)
                    .background(scheme.surfaceContainerHigh, CircleShape)
                    .padding(horizontal = 6.dp, vertical = 6.dp)
                    .animateContentSize(animationSpec = ApertureMotion.spatialExpressiveBounce()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ExpressiveNavPillItem(
                    dest = TopDestination.SEARCH,
                    isSelected = displayedDest == TopDestination.SEARCH,
                    accountSession = accountSession,
                    onClick = { onSelect(TopDestination.SEARCH) },
                    onCenterMeasured = { centerX -> tabCentersInRoot[TopDestination.SEARCH] = centerX },
                )
            }
        }
    }
}

@Composable
private fun ExpressiveNavPillItem(
    dest: TopDestination,
    isSelected: Boolean,
    accountSession: AccountSessionState,
    onClick: () -> Unit,
    onCenterMeasured: (Float) -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pillColor by animateColorAsState(
        targetValue = if (isSelected) scheme.secondaryContainer else Color.Transparent,
        animationSpec = ApertureMotion.effectsDefault(),
        label = "m3e_nav_pill_${dest.route}",
    )
    val contentTint by animateColorAsState(
        targetValue = if (isSelected) scheme.onSecondaryContainer else scheme.onSurface.copy(alpha = 0.88f),
        animationSpec = ApertureMotion.effectsDefault(),
        label = "m3e_nav_tint_${dest.route}",
    )
    val horizontalPadding by animateDpAsState(
        targetValue = if (isSelected) 20.dp else 15.dp,
        animationSpec = ApertureMotion.spatialExpressiveBounce(),
        label = "m3e_nav_pad_${dest.route}",
    )
    val labelText = if (dest == TopDestination.SETTINGS && accountSession.signedIn) {
        accountSession.effectiveDisplayName.substringBefore(' ').take(10)
    } else {
        dest.label
    }

    Row(
        modifier = Modifier
            .onGloballyPositioned { coords ->
                onCenterMeasured(coords.boundsInRoot().center.x)
            }
            .height(52.dp)
            .defaultMinSize(minWidth = 52.dp)
            .aperturePressScale(interactionSource = interactionSource, pressedScale = 0.92f)
            .apertureFocusRing(shape = CircleShape, focusedScale = 1.03f)
            .clip(CircleShape)
            .background(pillColor, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = horizontalPadding)
            .testTag("nav_${dest.route}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (dest == TopDestination.SETTINGS && accountSession.signedIn) {
            ProfileAvatar(
                avatarData = accountSession.effectiveAvatar,
                name = accountSession.effectiveDisplayName,
                accentColorHex = accountSession.effectiveAccentHex,
                size = 22.dp,
                showBorder = isSelected,
                contentDescriptionText = "Profile and Settings",
            )
        } else {
            Icon(
                imageVector = dest.icon,
                contentDescription = dest.label,
                tint = contentTint,
                modifier = Modifier.size(22.dp),
            )
        }
        AnimatedVisibility(
            visible = isSelected,
            enter = expandHorizontally(
                animationSpec = ApertureMotion.spatialExpressiveBounce(),
                expandFrom = Alignment.Start,
            ) + fadeIn(animationSpec = tween(durationMillis = 150)),
            exit = shrinkHorizontally(
                animationSpec = ApertureMotion.spatialExpressiveBounce(),
                shrinkTowards = Alignment.Start,
            ) + fadeOut(animationSpec = tween(durationMillis = 100)),
        ) {
            Text(
                text = labelText,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = contentTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

internal fun pagerPositionToDockFraction(page: Int, offset: Float, maxDockIndex: Float): Float {
    return (page + offset).coerceIn(0f, maxDockIndex)
}

@Composable
private fun SlidingNavigationBarContent(
    dockTabs: List<TopDestination>,
    pagerState: PagerState,
    selectedDockIndex: Int,
    isSearchSelected: Boolean,
    accountSession: AccountSessionState,
    useGlassUi: Boolean,
    isExpressive: Boolean,
    isIos: Boolean = false,
    glassHighlight: Color,
    onSelect: (TopDestination) -> Unit,
) {
    val tabCount = dockTabs.size
    val maxDockIndex = (tabCount - 1).toFloat()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    var isScrubbingBar by remember { mutableStateOf(false) }
    var scrubIndicatorFraction by remember { mutableFloatStateOf(selectedDockIndex.toFloat()) }
    var scrubOverscrollPx by remember { mutableFloatStateOf(0f) }
    var releaseOverscrollPx by remember { mutableFloatStateOf(0f) }
    var scrubVelocityPx by remember { mutableFloatStateOf(0f) }
    var lastHapticTab by remember { mutableIntStateOf(selectedDockIndex) }
    val dragLift = remember { Animatable(0f) }
    val overscrollAnim = remember { Animatable(0f) }

    LaunchedEffect(isScrubbingBar) {
        dragLift.animateTo(
            targetValue = if (isScrubbingBar) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.68f, stiffness = 360f),
        )
    }

    LaunchedEffect(isScrubbingBar) {
        if (!isScrubbingBar && abs(releaseOverscrollPx) > 0.25f) {
            overscrollAnim.snapTo(releaseOverscrollPx)
            releaseOverscrollPx = 0f
            overscrollAnim.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.58f, stiffness = 320f),
            )
        }
    }

    val pillVisibleAlpha by animateFloatAsState(
        targetValue = if (isSearchSelected && !isScrubbingBar) 0f else 1f,
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "nav_pill_alpha",
    )
    val pillVisibleScale by animateFloatAsState(
        targetValue = if (isSearchSelected && !isScrubbingBar) 0.86f else 1f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 400f),
        label = "nav_pill_visible_scale",
    )

    val charcoalElevated = ApertureColors.CharcoalElevated
    val glassBorderSubtle = ApertureColors.GlassBorderSubtle

    val isLightPalette = ApertureColors.IsLight
    val secondaryContainerColor = MaterialTheme.colorScheme.secondaryContainer
    // Cache sliding lens brushes so dragging never allocates Gradient objects
    val pillFillBrush = remember(useGlassUi, isExpressive, isIos, isLightPalette, glassHighlight, charcoalElevated, secondaryContainerColor) {
        when {
            isExpressive -> Brush.verticalGradient(
                colors = listOf(secondaryContainerColor, secondaryContainerColor),
            )
            isIos && isLightPalette -> Brush.verticalGradient(
                colors = listOf(Color(0x18000000), Color(0x10000000)),
            )
            useGlassUi || isIos -> Brush.verticalGradient(
                colors = listOf(
                    glassHighlight.copy(alpha = 0.25f),
                    glassHighlight.copy(alpha = 0.08f),
                    glassHighlight.copy(alpha = 0.16f),
                ),
            )
            else -> Brush.verticalGradient(
                colors = listOf(charcoalElevated, charcoalElevated),
            )
        }
    }
    val pillBorderBrush = remember(useGlassUi, isExpressive, isIos, isLightPalette, glassHighlight, glassBorderSubtle) {
        when {
            isExpressive -> Brush.verticalGradient(
                colors = listOf(Color.Transparent, Color.Transparent),
            )
            isIos && isLightPalette -> Brush.verticalGradient(
                colors = listOf(Color(0x20000000), Color(0x10000000)),
            )
            useGlassUi || isIos -> Brush.verticalGradient(
                colors = listOf(
                    glassHighlight.copy(alpha = 0.56f),
                    Color.White.copy(alpha = 0.10f),
                    glassHighlight.copy(alpha = 0.24f),
                ),
            )
            else -> Brush.verticalGradient(
                colors = listOf(glassBorderSubtle, glassBorderSubtle),
            )
        }
    }

    // Read only inside layout / draw lambdas so page swipes never recompose the bar
    val readActivePosition: () -> Float = {
        if (isScrubbingBar) {
            scrubIndicatorFraction
        } else {
            pagerPositionToDockFraction(
                page = pagerState.currentPage,
                offset = pagerState.currentPageOffsetFraction,
                maxDockIndex = maxDockIndex,
            )
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(4.dp)
            .drawWithContent {
                drawContent()
                if (useGlassUi) {
                    // Subtle optical specular sheen that tracks the liquid lens position across the glass rim
                    val activePos = readActivePosition()
                    val centerX = ((activePos + 0.5f) / tabCount.coerceAtLeast(1)) * size.width
                    val sheenAlpha = 0.10f + 0.12f * dragLift.value
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                glassHighlight.copy(alpha = sheenAlpha),
                                Color.Transparent,
                            ),
                            center = Offset(centerX, 0f),
                            radius = size.height * 1.45f,
                        ),
                        center = Offset(centerX, 0f),
                        radius = size.height * 1.45f,
                    )
                }
            },
    ) {
        val totalWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val maxOverscrollPx = with(density) { 10.dp.toPx() }
        val tabWidthDp = maxWidth / tabCount
        val tabWidthPx = totalWidthPx / tabCount
        val pillShape = CircleShape
        val pillHeight = 56.dp

        // Liquid-glass sliding lens behind tabs with optical rim, velocity stretch & rubber-band edge feel
        Box(
            modifier = Modifier
                .offset {
                    val edgeResistance = if (isScrubbingBar) scrubOverscrollPx else overscrollAnim.value
                    IntOffset(
                        x = (readActivePosition() * tabWidthPx + edgeResistance).roundToInt(),
                        y = 0,
                    )
                }
                .width(tabWidthDp)
                .height(pillHeight)
                .graphicsLayer {
                    val lift = dragLift.value
                    val offsetMag = if (isScrubbingBar) {
                        val velBoost = (abs(scrubVelocityPx) / 28f).coerceIn(0f, 0.7f)
                        0.22f + velBoost
                    } else {
                        abs(pagerState.currentPageOffsetFraction).coerceIn(0f, 0.5f) * 2f
                    }
                    // Fluid droplet elongation while gliding between tabs; compresses gently on edges
                    val edgeSquish = (abs(if (isScrubbingBar) scrubOverscrollPx else overscrollAnim.value) / maxOverscrollPx.coerceAtLeast(1f)) * 0.05f
                    val stretchX = (1f + (0.07f * offsetMag) + (0.06f * lift) - edgeSquish).coerceIn(0.92f, 1.18f)
                    val stretchY = (1f + (0.045f * lift) + (edgeSquish * 0.5f)).coerceIn(0.95f, 1.10f)
                    scaleX = pillVisibleScale * stretchX
                    scaleY = pillVisibleScale * stretchY
                    alpha = pillVisibleAlpha
                }
                .clip(pillShape)
                .background(brush = pillFillBrush, shape = pillShape)
                .drawWithContent {
                    drawContent()
                    if (useGlassUi) {
                        // Crisp curved top refraction glint characteristic of liquid glass droplets
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    glassHighlight.copy(alpha = 0.22f + 0.10f * dragLift.value),
                                    Color.Transparent,
                                ),
                                center = Offset(size.width * 0.5f, size.height * 0.12f),
                                radius = size.width * 0.65f,
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.12f),
                            radius = size.width * 0.65f,
                        )
                    }
                }
                .then(
                    if (isExpressive) {
                        Modifier
                    } else {
                        Modifier.border(
                            width = if (useGlassUi) 1.1.dp else 0.5.dp,
                            brush = pillBorderBrush,
                            shape = pillShape,
                        )
                    },
                ),
        )

        // Interactive row supporting taps, velocity-aware flicks & rubber-band liquid scrubbing
        Row(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(tabWidthPx, selectedDockIndex) {
                    var lastX = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { startOffset ->
                            isScrubbingBar = true
                            lastX = startOffset.x
                            scrubVelocityPx = 0f
                            scrubOverscrollPx = 0f
                            val rawPos = ((startOffset.x / tabWidthPx) - 0.5f).coerceIn(0f, maxDockIndex)
                            scrubIndicatorFraction = rawPos
                            lastHapticTab = rawPos.roundToInt().coerceIn(0, tabCount - 1)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            scrubVelocityPx = (change.position.x - lastX) * 0.65f + scrubVelocityPx * 0.35f
                            lastX = change.position.x
                            val unbounded = (change.position.x / tabWidthPx) - 0.5f
                            val clamped = unbounded.coerceIn(0f, maxDockIndex)
                            scrubIndicatorFraction = clamped
                            val overscrollRaw = (unbounded - clamped) * tabWidthPx
                            // Soft asymptotic rubber-band resistance at dock edges
                            scrubOverscrollPx = if (abs(overscrollRaw) > 0.5f) {
                                val sign = if (overscrollRaw >= 0f) 1f else -1f
                                sign * (maxOverscrollPx * (1f - 1f / (1f + abs(overscrollRaw) / (maxOverscrollPx * 2.4f))))
                            } else {
                                0f
                            }
                            val nearestTab = clamped.roundToInt().coerceIn(0, tabCount - 1)
                            if (nearestTab != lastHapticTab) {
                                lastHapticTab = nearestTab
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            // Keep unused warning away
                            if (dragAmount.isNaN()) Unit
                        },
                        onDragEnd = {
                            val projected = (scrubIndicatorFraction + (scrubVelocityPx / tabWidthPx) * 2.2f)
                                .coerceIn(0f, maxDockIndex)
                            val finalTab = projected.roundToInt().coerceIn(0, tabCount - 1)
                            releaseOverscrollPx = scrubOverscrollPx
                            isScrubbingBar = false
                            scrubVelocityPx = 0f
                            scrubOverscrollPx = 0f
                            onSelect(dockTabs[finalTab])
                        },
                        onDragCancel = {
                            releaseOverscrollPx = scrubOverscrollPx
                            isScrubbingBar = false
                            scrubVelocityPx = 0f
                            scrubOverscrollPx = 0f
                        },
                    )
                },
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            dockTabs.forEachIndexed { index, dest ->
                val isHighlighted by remember(index, isSearchSelected, isScrubbingBar, selectedDockIndex) {
                    derivedStateOf {
                        if (isSearchSelected && !isScrubbingBar) {
                            false
                        } else if (isScrubbingBar) {
                            abs(scrubIndicatorFraction - index) < 0.5f
                        } else {
                            selectedDockIndex == index
                        }
                    }
                }
                val interactionSource = remember { MutableInteractionSource() }
                val liftPx = with(density) { 1.5.dp.toPx() }
                val itemTint = when {
                    isExpressive && isHighlighted -> MaterialTheme.colorScheme.onSecondaryContainer
                    isExpressive -> MaterialTheme.colorScheme.onSurfaceVariant
                    isHighlighted && isIos -> ApertureColors.AccentWhite
                    isHighlighted -> Color.White
                    else -> ApertureColors.TextSecondary.copy(alpha = 0.80f)
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(pillHeight)
                        .aperturePressScale(interactionSource = interactionSource, pressedScale = 0.92f)
                        .apertureFocusRing(shape = pillShape, focusedScale = 1.03f)
                        .clip(pillShape)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = { onSelect(dest) },
                        )
                        .testTag("nav_${dest.route}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier.graphicsLayer {
                            val proximity = if (isSearchSelected && !isScrubbingBar) {
                                0f
                            } else {
                                (1f - abs(readActivePosition() - index)).coerceIn(0f, 1f)
                            }
                            val s = 1f + (0.10f * proximity) + (0.04f * dragLift.value * proximity)
                            scaleX = s
                            scaleY = s
                            translationY = -liftPx * proximity
                        },
                    ) {
                        if (dest == TopDestination.SETTINGS && accountSession.signedIn) {
                            ProfileAvatar(
                                avatarData = accountSession.effectiveAvatar,
                                name = accountSession.effectiveDisplayName,
                                accentColorHex = accountSession.effectiveAccentHex,
                                size = 23.dp,
                                showBorder = isHighlighted,
                                contentDescriptionText = "Profile and Settings",
                            )
                        } else {
                            Icon(
                                imageVector = dest.icon,
                                contentDescription = dest.label,
                                tint = itemTint,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                    }
                    Text(
                        text = if (dest == TopDestination.SETTINGS && accountSession.signedIn) {
                            accountSession.effectiveDisplayName.substringBefore(' ').take(10)
                        } else {
                            dest.label
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isHighlighted) FontWeight.SemiBold else FontWeight.Medium,
                        color = itemTint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
