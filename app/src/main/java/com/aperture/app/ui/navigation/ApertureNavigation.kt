package com.aperture.app.ui.navigation

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.aperture.app.data.cloud.AccountSessionState
import com.aperture.app.data.remote.MediaApiConfig
import com.aperture.app.domain.model.PlayerTarget
import com.aperture.app.ui.components.ApertureBrandMark
import com.aperture.app.ui.components.GlassPanel
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.components.LocalUseGlassUi
import com.aperture.app.ui.components.ProfileAvatar
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.components.aperturePressScale
import com.aperture.app.ui.screens.addon.AddonBrowserScreen
import com.aperture.app.ui.screens.details.DetailsScreen
import com.aperture.app.ui.screens.details.PlaybackLaunchPayload
import com.aperture.app.ui.screens.home.HomeScreen
import com.aperture.app.ui.screens.library.LibraryScreen
import com.aperture.app.ui.screens.player.EmbedPlayerScreen
import com.aperture.app.ui.screens.player.ExternalQualityPickerDialog
import com.aperture.app.ui.screens.player.PlayerScreen
import com.aperture.app.ui.screens.player.launchExternalPlayer
import com.aperture.app.ui.screens.search.SearchScreen
import com.aperture.app.ui.screens.settings.SettingsScreen
import com.aperture.app.ui.theme.ApertureColors
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private const val ROUTE_MAIN_TABS = "main_tabs"

enum class TopDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    HOME("home", "Home", Icons.Rounded.Home),
    SEARCH("search", "Search", Icons.Rounded.Search),
    LIBRARY("library", "Saved", Icons.Rounded.Bookmark),
    SETTINGS("settings", "Settings", Icons.Rounded.Settings),
}

@Composable
fun ApertureNavHost(
    playbackSessionHolder: PlaybackSessionHolder,
    accountSession: AccountSessionState = AccountSessionState(),
    playerTarget: String = PlayerTarget.APERTURE,
    playerTargetName: String = "Aperture Player",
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
    var isSettingsSubMenuOpen by remember { mutableStateOf(false) }
    var pendingExternalPayload by remember { mutableStateOf<PlaybackLaunchPayload?>(null) }

    val context = LocalContext.current
    val isTv = remember(context) { isTelevisionDevice(context) }

    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage != TopDestination.SEARCH.ordinal) {
            focusManager.clearFocus(force = true)
        }
    }

    fun navigateToTopDestination(dest: TopDestination) {
        val targetIndex = dest.ordinal
        if (navController.currentDestination?.route != ROUTE_MAIN_TABS) {
            navController.popBackStack(ROUTE_MAIN_TABS, inclusive = false)
        }
        coroutineScope.launch {
            if (isTv) {
                pagerState.scrollToPage(targetIndex)
            } else {
                pagerState.animateScrollToPage(
                    page = targetIndex,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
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

    fun launchVideoPayload(payload: PlaybackLaunchPayload) {
        if (PlayerTarget.isExternal(playerTarget) && payload.streams.isNotEmpty()) {
            pendingExternalPayload = payload
        } else {
            launchNativeInAperture(payload)
        }
    }

    BackHandler(
        enabled = showBottomBar &&
            pagerState.currentPage != TopDestination.HOME.ordinal &&
            !(pagerState.currentPage == TopDestination.SETTINGS.ordinal && isSettingsSubMenuOpen),
    ) {
        navigateToTopDestination(TopDestination.HOME)
    }

    CompositionLocalProvider(LocalIsTv provides isTv) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ApertureColors.PureBlack),
        ) {
            val useSideRail = isTv

            val navHostContent: @Composable (Modifier) -> Unit = { hostModifier ->
                NavHost(
                    navController = navController,
                    startDestination = ROUTE_MAIN_TABS,
                    enterTransition = {
                        if (isTv) {
                            fadeIn(animationSpec = tween(150))
                        } else {
                            slideInHorizontally(
                                animationSpec = tween(240, easing = FastOutSlowInEasing),
                                initialOffsetX = { fullWidth -> fullWidth / 6 },
                            ) + fadeIn(animationSpec = tween(210))
                        }
                    },
                    exitTransition = {
                        if (isTv) {
                            fadeOut(animationSpec = tween(150))
                        } else {
                            slideOutHorizontally(
                                animationSpec = tween(220, easing = FastOutSlowInEasing),
                                targetOffsetX = { fullWidth -> -fullWidth / 10 },
                            ) + fadeOut(animationSpec = tween(180))
                        }
                    },
                    popEnterTransition = {
                        if (isTv) {
                            fadeIn(animationSpec = tween(150))
                        } else {
                            slideInHorizontally(
                                animationSpec = tween(220, easing = FastOutSlowInEasing),
                                initialOffsetX = { fullWidth -> -fullWidth / 8 },
                            ) + fadeIn(animationSpec = tween(200))
                        }
                    },
                    popExitTransition = {
                        if (isTv) {
                            fadeOut(animationSpec = tween(150))
                        } else {
                            slideOutHorizontally(
                                animationSpec = tween(220, easing = FastOutSlowInEasing),
                                targetOffsetX = { fullWidth -> fullWidth / 5 },
                            ) + fadeOut(animationSpec = tween(190))
                        }
                    },
                    modifier = hostModifier.background(ApertureColors.PureBlack),
                ) {
                    composable(ROUTE_MAIN_TABS) {
                        val pagerScrollEnabled = !isTv &&
                            !(pagerState.currentPage == TopDestination.SETTINGS.ordinal && isSettingsSubMenuOpen)

                        HorizontalPager(
                            state = pagerState,
                            userScrollEnabled = pagerScrollEnabled,
                            beyondViewportPageCount = 1,
                            modifier = Modifier.fillMaxSize(),
                        ) { page ->
                            when (TopDestination.entries[page]) {
                                TopDestination.HOME -> {
                                    HomeScreen(
                                        tabId = MediaApiConfig.TabId.ALL,
                                        sectionTitle = "Home",
                                        onMediaClick = { item -> navigateToDetails(item.id, item.detailPath, item.title) },
                                        onResumeClick = { entry -> navigateToDetails(entry.subjectId, entry.detailPath, entry.title) },
                                        onSearchClick = { navigateToTopDestination(TopDestination.SEARCH) },
                                        onAddonClick = { addonId ->
                                            val encoded = android.net.Uri.encode(addonId)
                                            navController.navigate("addon_browser/$encoded")
                                        },
                                        onOpenSettings = { navigateToTopDestination(TopDestination.SETTINGS) },
                                        onLaunchPlayer = ::launchVideoPayload,
                                        onLaunchEmbedPlayer = { payload ->
                                            playbackSessionHolder.currentEmbedPayload = payload
                                            navController.navigate("embed_player")
                                        },
                                    )
                                }

                                TopDestination.SEARCH -> {
                                    SearchScreen(
                                        onMediaClick = { item -> navigateToDetails(item.id, item.detailPath, item.title) },
                                        externalQuery = pendingSearchQuery,
                                        onExternalQueryConsumed = { pendingSearchQuery = null },
                                    )
                                }

                                TopDestination.LIBRARY -> {
                                    LibraryScreen(
                                        onMediaClick = { item -> navigateToDetails(item.id, item.detailPath, item.title) },
                                        onResumeClick = { entry -> navigateToDetails(entry.subjectId, entry.detailPath, entry.title) },
                                        onPlayDownload = ::launchVideoPayload,
                                    )
                                }

                                TopDestination.SETTINGS -> {
                                    SettingsScreen(
                                        onSubMenuOpenChanged = { open -> isSettingsSubMenuOpen = open },
                                    )
                                }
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
                                onBack = { navController.popBackStack() },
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

                    composable(
                        route = "addon_browser/{addonId}",
                        arguments = listOf(
                            navArgument("addonId") { type = NavType.StringType },
                        ),
                    ) {
                        AddonBrowserScreen(
                            onBack = { navController.popBackStack() },
                            onOpenAddonsSettings = { navigateToTopDestination(TopDestination.SETTINGS) },
                            onLaunchPlayer = ::launchVideoPayload,
                            onLaunchEmbedPlayer = { payload ->
                                playbackSessionHolder.currentEmbedPayload = payload
                                navController.navigate("embed_player")
                            },
                        )
                    }
                }
            }

            if (useSideRail) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (showBottomBar) {
                        ApertureGlassNavigationRail(
                            selectedIndex = pagerState.currentPage,
                            accountSession = accountSession,
                            onSelect = ::navigateToTopDestination,
                        )
                    }
                    navHostContent(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            } else {
                Scaffold(
                    containerColor = ApertureColors.PureBlack,
                    bottomBar = {
                        if (showBottomBar) {
                            ApertureGlassNavigationBar(
                                currentPage = pagerState.currentPage,
                                pageOffsetFraction = pagerState.currentPageOffsetFraction,
                                accountSession = accountSession,
                                onSelect = ::navigateToTopDestination,
                            )
                        }
                    },
                ) { _ ->
                    navHostContent(Modifier.fillMaxSize())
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

private fun isTelevisionDevice(context: Context): Boolean {
    val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    val isUiTv = uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
    val hasLeanback = context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    return isUiTv || hasLeanback
}

@Composable
private fun ApertureGlassNavigationRail(
    selectedIndex: Int,
    accountSession: AccountSessionState,
    onSelect: (TopDestination) -> Unit,
) {
    val useGlassUi = LocalUseGlassUi.current
    val railShape = RoundedCornerShape(if (useGlassUi) 28.dp else 24.dp)

    Box(
        modifier = Modifier
            .fillMaxHeight()
            .width(96.dp)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 8.dp),
    ) {
        GlassPanel(
            shape = railShape,
            backgroundColor = if (useGlassUi) Color(0xA6131318) else Color(0xE00C0C0E),
            borderColor = ApertureColors.GlassBorder,
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth()
                .testTag("tv_nav_rail"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ApertureBrandMark(iconSize = 28.dp, showText = false)
                Spacer(modifier = Modifier.height(8.dp))

                TopDestination.entries.forEachIndexed { index, dest ->
                    val selected = selectedIndex == index
                    val itemShape = RoundedCornerShape(if (useGlassUi) 20.dp else 16.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 56.dp)
                            .apertureFocusRing(shape = itemShape, focusedScale = 1.06f)
                            .clip(itemShape)
                            .background(
                                when {
                                    selected && useGlassUi -> Color.White.copy(alpha = 0.14f)
                                    selected -> ApertureColors.CharcoalElevated
                                    else -> Color.Transparent
                                },
                            )
                            .then(
                                if (selected) {
                                    Modifier.border(
                                        0.75.dp,
                                        if (useGlassUi) Color.White.copy(alpha = 0.24f) else ApertureColors.GlassBorderSubtle,
                                        itemShape,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .clickable(onClick = { onSelect(dest) })
                            .testTag("tv_nav_${dest.route}")
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        if (dest == TopDestination.SETTINGS && accountSession.signedIn) {
                            ProfileAvatar(
                                avatarData = accountSession.effectiveAvatar,
                                name = accountSession.effectiveDisplayName,
                                accentColorHex = accountSession.effectiveAccentHex,
                                size = 24.dp,
                                showBorder = selected,
                                contentDescriptionText = "Profile and Settings",
                            )
                        } else {
                            Icon(
                                imageVector = dest.icon,
                                contentDescription = dest.label,
                                tint = if (selected) ApertureColors.AccentWhite else ApertureColors.TextTertiary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = if (dest == TopDestination.SETTINGS && accountSession.signedIn) {
                                accountSession.effectiveDisplayName.substringBefore(' ').take(8)
                            } else {
                                dest.label
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) ApertureColors.AccentWhite else ApertureColors.TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ApertureGlassNavigationBar(
    currentPage: Int,
    pageOffsetFraction: Float,
    accountSession: AccountSessionState,
    onSelect: (TopDestination) -> Unit,
) {
    val useGlassUi = LocalUseGlassUi.current

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (useGlassUi) {
                    Modifier.background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color(0x7A111116),
                                Color(0xCC0C0C10),
                            ),
                        ),
                    )
                } else {
                    Modifier
                },
            )
            .navigationBarsPadding()
            .padding(
                horizontal = if (useGlassUi) 16.dp else 12.dp,
                vertical = 10.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        val barShape = RoundedCornerShape(if (useGlassUi) 36.dp else 24.dp)

        if (useGlassUi) {
            Box(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .clip(barShape)
                    .background(Color(0xA615151B), barShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.12f),
                                Color.White.copy(alpha = 0.02f),
                            ),
                        ),
                        shape = barShape,
                    )
                    .border(
                        width = 0.9.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.36f),
                                Color.White.copy(alpha = 0.09f),
                            ),
                        ),
                        shape = barShape,
                    ),
            ) {
                SlidingNavigationBarContent(
                    currentPage = currentPage,
                    pageOffsetFraction = pageOffsetFraction,
                    accountSession = accountSession,
                    useGlassUi = true,
                    onSelect = onSelect,
                )
            }
        } else {
            GlassPanel(
                shape = barShape,
                backgroundColor = Color(0xE00C0C0E),
                borderColor = ApertureColors.GlassBorder,
                modifier = Modifier.fillMaxWidth(),
            ) {
                SlidingNavigationBarContent(
                    currentPage = currentPage,
                    pageOffsetFraction = pageOffsetFraction,
                    accountSession = accountSession,
                    useGlassUi = false,
                    onSelect = onSelect,
                )
            }
        }
    }
}

@Composable
private fun SlidingNavigationBarContent(
    currentPage: Int,
    pageOffsetFraction: Float,
    accountSession: AccountSessionState,
    useGlassUi: Boolean,
    onSelect: (TopDestination) -> Unit,
) {
    val tabCount = TopDestination.entries.size
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    var isScrubbingBar by remember { mutableStateOf(false) }
    var scrubIndicatorFraction by remember { mutableFloatStateOf(currentPage.toFloat()) }
    var lastHapticTab by remember { mutableIntStateOf(currentPage) }

    val pagerFraction = (currentPage + pageOffsetFraction).coerceIn(0f, (tabCount - 1).toFloat())
    val animatedScrubFraction by animateFloatAsState(
        targetValue = if (isScrubbingBar) scrubIndicatorFraction else pagerFraction,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = if (isScrubbingBar) Spring.StiffnessHigh else Spring.StiffnessMedium,
        ),
        label = "nav_pill_fraction",
    )
    val activePosition = if (isScrubbingBar) animatedScrubFraction else pagerFraction

    val pillLiftScaleX by animateFloatAsState(
        targetValue = if (isScrubbingBar) 1.05f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "nav_pill_scale_x",
    )
    val pillLiftScaleY by animateFloatAsState(
        targetValue = if (isScrubbingBar) 1.07f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "nav_pill_scale_y",
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (useGlassUi) 8.dp else 6.dp,
                vertical = if (useGlassUi) 7.dp else 8.dp,
            ),
    ) {
        val totalWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val tabWidthDp = maxWidth / tabCount
        val tabWidthPx = totalWidthPx / tabCount
        val pillShape = RoundedCornerShape(if (useGlassUi) 28.dp else 16.dp)
        val pillOffsetPx = (activePosition * tabWidthPx).roundToInt()

        // Live sliding capsule indicator behind the tabs
        Box(
            modifier = Modifier
                .offset { IntOffset(x = pillOffsetPx, y = 0) }
                .width(tabWidthDp)
                .height(48.dp)
                .graphicsLayer {
                    scaleX = pillLiftScaleX
                    scaleY = pillLiftScaleY
                }
                .clip(pillShape)
                .background(
                    brush = if (useGlassUi) {
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isScrubbingBar) 0.24f else 0.17f),
                                Color.White.copy(alpha = if (isScrubbingBar) 0.12f else 0.08f),
                            ),
                        )
                    } else {
                        Brush.verticalGradient(
                            colors = listOf(
                                ApertureColors.CharcoalElevated,
                                ApertureColors.CharcoalElevated,
                            ),
                        )
                    },
                    shape = pillShape,
                )
                .border(
                    width = if (useGlassUi) 0.85.dp else 0.5.dp,
                    brush = if (useGlassUi) {
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isScrubbingBar) 0.42f else 0.28f),
                                Color.White.copy(alpha = 0.08f),
                            ),
                        )
                    } else {
                        Brush.verticalGradient(
                            colors = listOf(
                                ApertureColors.GlassBorderSubtle,
                                ApertureColors.GlassBorderSubtle,
                            ),
                        )
                    },
                    shape = pillShape,
                ),
        )

        // Interactive row supporting both taps and slide-across-from-Home finger scrubbing
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(tabWidthPx, currentPage) {
                    detectHorizontalDragGestures(
                        onDragStart = { startOffset ->
                            isScrubbingBar = true
                            val rawPos = ((startOffset.x / tabWidthPx) - 0.5f).coerceIn(0f, (tabCount - 1).toFloat())
                            scrubIndicatorFraction = rawPos
                            lastHapticTab = currentPage
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val rawPos = ((change.position.x / tabWidthPx) - 0.5f).coerceIn(0f, (tabCount - 1).toFloat())
                            scrubIndicatorFraction = rawPos
                            val nearestTab = rawPos.roundToInt().coerceIn(0, tabCount - 1)
                            if (nearestTab != lastHapticTab) {
                                lastHapticTab = nearestTab
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(TopDestination.entries[nearestTab])
                            }
                        },
                        onDragEnd = {
                            val finalTab = scrubIndicatorFraction.roundToInt().coerceIn(0, tabCount - 1)
                            isScrubbingBar = false
                            onSelect(TopDestination.entries[finalTab])
                        },
                        onDragCancel = {
                            isScrubbingBar = false
                        },
                    )
                },
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TopDestination.entries.forEachIndexed { index, dest ->
                val proximity = (1f - abs(activePosition - index)).coerceIn(0f, 1f)
                val selected = currentPage == index
                val interactionSource = remember { MutableInteractionSource() }
                val iconScale = 1f + (0.11f * proximity)
                val iconLiftPx = with(density) { (-1.5.dp * proximity).toPx() }
                val itemTint = if (proximity > 0.45f) ApertureColors.AccentWhite else ApertureColors.TextTertiary

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .aperturePressScale(interactionSource = interactionSource, pressedScale = 0.94f)
                        .apertureFocusRing(shape = pillShape, focusedScale = 1.03f)
                        .clip(pillShape)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = { onSelect(dest) },
                        )
                        .testTag("nav_${dest.route}")
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier.graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                            translationY = iconLiftPx
                        },
                    ) {
                        if (dest == TopDestination.SETTINGS && accountSession.signedIn) {
                            ProfileAvatar(
                                avatarData = accountSession.effectiveAvatar,
                                name = accountSession.effectiveDisplayName,
                                accentColorHex = accountSession.effectiveAccentHex,
                                size = 23.dp,
                                showBorder = selected || proximity > 0.5f,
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
                        fontWeight = if (selected || proximity > 0.5f) FontWeight.SemiBold else FontWeight.Medium,
                        color = itemTint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
