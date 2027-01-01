package com.aperture.app.ui.screens.settings

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.core.Animatable
import kotlinx.coroutines.CancellationException
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.res.painterResource
import com.aperture.app.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import com.aperture.app.BuildConfig
import com.aperture.app.data.logging.DiagnosticsLogFilter
import com.aperture.app.data.repository.ApertureUserDataExport
import com.aperture.app.data.repository.UserDataExportRepository.Companion.missingAddons
import com.aperture.app.data.update.UpdateCheckState
import com.aperture.app.domain.model.ApertureUiStyle
import com.aperture.app.domain.model.ExpressiveColorTheme
import com.aperture.app.domain.model.MangaPageAnimation
import com.aperture.app.domain.model.MangaReaderTheme
import com.aperture.app.ui.components.GlassPanel
import com.aperture.app.data.addon.AddonContentCategory
import com.aperture.app.ui.navigation.AddonsSettingsTarget
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.components.LocalPredictiveGesturesEnabled
import com.aperture.app.ui.components.LocalTvNavMenu
import com.aperture.app.ui.components.LocalUiStyle
import com.aperture.app.ui.components.LocalUseGlassUi
import com.aperture.app.ui.components.ProfileAvatar
import com.aperture.app.ui.components.TvCornerNavMenuButton
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.theme.ApertureColors
import com.aperture.app.ui.theme.ApertureMotion
import java.io.File

private enum class SettingsSubMenu(
    val title: String,
    val subtitle: String,
) {
    HUB("Settings", "Everything organized cleanly in one place"),
    ACCOUNT("Account and profiles", "Sync and watch profiles"),
    APPEARANCE("Appearance", "Style and colors"),
    PLAYBACK("Playback and subtitles", "Quality, audio, speed and captions"),
    MANGA_READER("Manga reader", "Page flip animation, two-page spread and night mode"),
    GESTURES("Gestures", "Swipes, hold for 2x and seek step"),
    ADDONS("Addons", "Movies & TV, Anime, Manga, Novels, Sports & Repos"),
    SAFETY("Content safety", "Filtering of 18+ content"),
    STORAGE("Storage and backup", "Cache, history, backups and logs"),
    DEBUG("Debug and logs", "Crash logs, diagnostics and build info"),
    ABOUT("About and developer", "Version, updates and links"),
    DATA_DEVELOPER("Data & developer", "Cache, downloads, logs and about"),
}

@Composable
fun SettingsScreen(
    isVisible: Boolean = true,
    addonsSettingsTarget: AddonsSettingsTarget? = null,
    onAddonsSettingsTargetConsumed: () -> Unit = {},
    onReturnFromAddonsShortcut: (() -> Unit)? = null,
    onSubMenuOpenChanged: (Boolean) -> Unit = {},
    onOpenMdblistQuery: (String) -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val installedAddons by viewModel.installedAddons.collectAsStateWithLifecycle()
    val addonRepositories by viewModel.addonRepositories.collectAsStateWithLifecycle()
    val addonTestResults by viewModel.addonTestResults.collectAsStateWithLifecycle()
    val testingAddonIds by viewModel.testingAddonIds.collectAsStateWithLifecycle()
    val updatingAddonIds by viewModel.updatingAddonIds.collectAsStateWithLifecycle()
    val isBulkUpdatingAddons by viewModel.isBulkUpdatingAddons.collectAsStateWithLifecycle()
    val tvTransferState by viewModel.tvTransferState.collectAsStateWithLifecycle()
    val linkToTvState by viewModel.linkToTvState.collectAsStateWithLifecycle()
    val hiddenCategories by viewModel.hiddenCategories.collectAsStateWithLifecycle()
    val accountSession by viewModel.accountSession.collectAsStateWithLifecycle()
    val traktSession by viewModel.traktSession.collectAsStateWithLifecycle()
    val mdblistSession by viewModel.mdblistSession.collectAsStateWithLifecycle()
    val simklSession by viewModel.simklSession.collectAsStateWithLifecycle()
    val aniListSession by viewModel.aniListSession.collectAsStateWithLifecycle()
    val trackerSyncStatus by viewModel.trackerSyncStatus.collectAsStateWithLifecycle()
    val trackerSyncing by viewModel.trackerSyncing.collectAsStateWithLifecycle()
    val mdblistWatchlist by viewModel.mdblistWatchlist.collectAsStateWithLifecycle()
    val mdblistUserLists by viewModel.mdblistUserLists.collectAsStateWithLifecycle()
    val mdblistTopLists by viewModel.mdblistTopLists.collectAsStateWithLifecycle()
    val mdblistListItems by viewModel.mdblistListItems.collectAsStateWithLifecycle()
    val mdblistSelectedListName by viewModel.mdblistSelectedListName.collectAsStateWithLifecycle()
    val mdblistLoading by viewModel.mdblistLoading.collectAsStateWithLifecycle()
    val mdblistError by viewModel.mdblistError.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val cacheSize by viewModel.cacheSizeLabel.collectAsStateWithLifecycle()
    val logSize by viewModel.logSizeLabel.collectAsStateWithLifecycle()
    val logContent by viewModel.logContent.collectAsStateWithLifecycle()
    val logFilter by viewModel.logFilter.collectAsStateWithLifecycle()
    val logSummary by viewModel.logSummary.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val useGlassUi = LocalUseGlassUi.current
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    val isTv = LocalIsTv.current

    val scope = rememberCoroutineScope()
    var activeMenu by remember { mutableStateOf(SettingsSubMenu.HUB) }
    var previousMenu by remember { mutableStateOf(SettingsSubMenu.HUB) }
    var requestedAddonCategory by remember { mutableStateOf<AddonContentCategory?>(null) }
    var openedAddonsFromShortcut by remember { mutableStateOf(false) }
    var subMenuSessionId by remember { mutableIntStateOf(0) }
    var tabExitResetSignal by remember { mutableIntStateOf(0) }
    val hubListState = rememberLazyListState()
    var showLogsDialog by remember { mutableStateOf(false) }
    var showMdblistDialog by remember { mutableStateOf(false) }
    var showSimklDialog by remember { mutableStateOf(false) }
    var showTraktDialog by remember { mutableStateOf(false) }
    var showAniListDialog by remember { mutableStateOf(false) }
    var showImdbDialog by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var showClearSearchesDialog by remember { mutableStateOf(false) }
    var showHiddenCategoriesDialog by remember { mutableStateOf(false) }
    var showMoreSettingsMenu by remember { mutableStateOf(false) }
    var showTvLinkDialog by remember { mutableStateOf(false) }
    var showLinkToTvSenderDialog by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            viewModel.exportUserDataToUri(uri) { result ->
                statusBanner = result.fold(
                    onSuccess = { summary ->
                        "Saved JSON (${summary.watchlistCount} watchlist, ${summary.favoritesCount} favorites, ${summary.watchHistoryCount} history)"
                    },
                    onFailure = { err -> err.message ?: "Failed to export data" },
                )
            }
        }
    }

    var pendingBackup by remember { mutableStateOf<ApertureUserDataExport?>(null) }
    val importJsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            viewModel.readBackup(uri) { result ->
                result.onSuccess { pendingBackup = it }
                    .onFailure { statusBanner = it.message ?: "Could not read this file" }
            }
        }
    }

    LaunchedEffect(addonsSettingsTarget?.requestId, isVisible) {
        val target = addonsSettingsTarget ?: return@LaunchedEffect
        // Wait until the Settings tab is actually visible so pager traversal does not reset activeMenu back to HUB.
        if (!isVisible) return@LaunchedEffect
        requestedAddonCategory = target.category
        openedAddonsFromShortcut = true
        activeMenu = SettingsSubMenu.ADDONS
        shownSubMenu = SettingsSubMenu.ADDONS
        isSubMenuOpen = true
        subMenuSessionId += 1
        onAddonsSettingsTargetConsumed()
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        statusBanner?.let {
            snackbarHostState.showSnackbar(it)
            statusBanner = null
        }
    }

    val density = LocalDensity.current
    val swipeBackThresholdPx = remember(density) { with(density) { 80.dp.toPx() } }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    val animatedDragOffset by animateFloatAsState(
        targetValue = dragOffsetPx,
        animationSpec = tween(120),
        label = "submenu_swipe_back",
    )
    // Single continuous slide state (0f = open, 1f = closed):
    // during drag uses snap() so the internal Animatable holds the exact finger position,
    // and on release/cancel seamlessly continues from that position with zero snap-back!
    var isSubMenuOpen by remember { mutableStateOf(false) }
    var shownSubMenu by remember { mutableStateOf<SettingsSubMenu?>(null) }
    var isPredictiveDragging by remember { mutableStateOf(false) }
    var predictiveDragProgress by remember { mutableFloatStateOf(0f) }
    val slideTarget = when {
        isPredictiveDragging -> predictiveDragProgress.coerceIn(0f, 1f)
        isSubMenuOpen -> 0f
        else -> 1f
    }
    val effectiveSubMenuProgress by animateFloatAsState(
        targetValue = slideTarget,
        animationSpec = if (isPredictiveDragging) snap() else ApertureMotion.pageSlideSpec(),
        label = "settings_submenu_slide",
    )
    val predictiveGesturesEnabled = LocalPredictiveGesturesEnabled.current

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

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .then(rootBackgroundModifier)
            .statusBarsPadding(),
    ) {
        val isTablet = maxWidth >= 600.dp
        val horizontalPadding = if (isTablet) 24.dp else 16.dp
        val currentUiStyle = ApertureUiStyle.fromKey(prefs.uiStyle)

        fun clearTransientSettingsState(resetToHub: Boolean) {
            showLogsDialog = false
            showMdblistDialog = false
            showSimklDialog = false
            showTraktDialog = false
            showAniListDialog = false
            showImdbDialog = false
            showClearHistoryDialog = false
            showClearSearchesDialog = false
            showHiddenCategoriesDialog = false
            showMoreSettingsMenu = false
            showTvLinkDialog = false
            showLinkToTvSenderDialog = false
            viewModel.resetLinkToTvState()
            pendingBackup = null
            statusBanner = null
            dragOffsetPx = 0f
            isPredictiveDragging = false
            predictiveDragProgress = 0f
            subMenuSessionId += 1
            if (resetToHub) {
                tabExitResetSignal += 1
                isSubMenuOpen = false
                shownSubMenu = null
                activeMenu = SettingsSubMenu.HUB
                viewModel.stopQrTransferServer()
                scope.launch { hubListState.scrollToItem(0) }
            }
        }

        val openSubMenu: (SettingsSubMenu) -> Unit = { target ->
            isPredictiveDragging = false
            predictiveDragProgress = 0f
            shownSubMenu = target
            activeMenu = target
            isSubMenuOpen = true
        }

        val closeSubMenuAnimated: () -> Unit = {
            isPredictiveDragging = false
            predictiveDragProgress = 0f
            isSubMenuOpen = false
        }

        LaunchedEffect(activeMenu) {
            onSubMenuOpenChanged(activeMenu != SettingsSubMenu.HUB)
            if (activeMenu != SettingsSubMenu.HUB) {
                shownSubMenu = activeMenu
                isSubMenuOpen = true
            } else {
                isSubMenuOpen = false
            }
            if (previousMenu != SettingsSubMenu.HUB && activeMenu == SettingsSubMenu.HUB) {
                // Returning out of any subsection resets transient UI/dialogs/scroll back to fresh state.
                clearTransientSettingsState(resetToHub = false)
            }
            previousMenu = activeMenu
        }

        LaunchedEffect(isSubMenuOpen, effectiveSubMenuProgress) {
            if (!isSubMenuOpen && !isPredictiveDragging && effectiveSubMenuProgress >= 0.999f && activeMenu != SettingsSubMenu.HUB) {
                activeMenu = SettingsSubMenu.HUB
                shownSubMenu = null
            }
        }

        LaunchedEffect(isVisible, addonsSettingsTarget?.requestId) {
            if (!isVisible && addonsSettingsTarget == null) {
                openedAddonsFromShortcut = false
                clearTransientSettingsState(resetToHub = true)
            }
        }

        DisposableEffect(Unit) {
            onDispose {
                clearTransientSettingsState(resetToHub = true)
            }
        }

        if (predictiveGesturesEnabled && !isTv) {
            PredictiveBackHandler(enabled = isSubMenuOpen) { progress ->
                try {
                    isPredictiveDragging = true
                    progress.collect { backEvent ->
                        predictiveDragProgress = backEvent.progress.coerceIn(0f, 1f)
                    }
                    isPredictiveDragging = false
                    if (activeMenu == SettingsSubMenu.ADDONS && openedAddonsFromShortcut && onReturnFromAddonsShortcut != null) {
                        openedAddonsFromShortcut = false
                        requestedAddonCategory = null
                        activeMenu = SettingsSubMenu.HUB
                        onReturnFromAddonsShortcut()
                    } else {
                        isSubMenuOpen = false
                    }
                } catch (_: CancellationException) {
                    isPredictiveDragging = false
                    predictiveDragProgress = 0f
                }
            }
        } else {
            BackHandler(enabled = isSubMenuOpen) {
                if (activeMenu == SettingsSubMenu.ADDONS && openedAddonsFromShortcut && onReturnFromAddonsShortcut != null) {
                    openedAddonsFromShortcut = false
                    requestedAddonCategory = null
                    activeMenu = SettingsSubMenu.HUB
                    onReturnFromAddonsShortcut()
                } else {
                    closeSubMenuAnimated()
                }
            }
        }

        data class HubBoxSpec(
            val title: String,
            val summary: String,
            val icon: ImageVector,
            val testTag: String,
            val trailingValue: String? = null,
            val trailingValueColor: Color = Color.Unspecified,
            val leadingSlot: (@Composable () -> Unit)? = null,
            val onClick: () -> Unit,
        )

        data class HubGroupSpec(
            val key: String,
            val tagTitle: String,
            val items: List<HubBoxSpec>,
        )

        val activeColorTheme = ExpressiveColorTheme.fromKey(prefs.expressiveColorTheme)
        val surfaceSummary = when {
            currentUiStyle == ApertureUiStyle.EXPRESSIVE -> "${activeColorTheme.label} palette"
            prefs.amoledBlackMode -> "AMOLED Black"
            else -> "Dark Surface"
        }
        val activeGestureCount = listOf(
            prefs.volumeGestureEnabled,
            prefs.brightnessGestureEnabled,
            prefs.holdTo2xEnabled,
        ).count { it }
        val enabledAddonsCount = installedAddons.count { it.isEnabled }

        val hubIssueCount = logSummary.crashes + logSummary.errors
        val traktHubSummary = when {
            traktSession.errorMessage != null -> traktSession.errorMessage!!
            traktSession.isSigningIn -> "Waiting for browser authorization…"
            traktSession.isConnected && traktSession.username.isNotBlank() -> "@${traktSession.username}"
            traktSession.isConnected -> "Connected"
            !traktSession.isConfigured -> "Not available in this build"
            else -> "Sync finished films and episodes"
        }
        val traktHubValue = when {
            traktSession.isSigningIn -> "Signing in…"
            traktSession.isConnected -> "Open"
            traktSession.isConfigured -> "Connect"
            else -> "Unavailable"
        }

        val connectedAccountsCount = listOf(
            accountSession.signedIn,
            traktSession.isConnected,
            mdblistSession.isConnected,
            simklSession.isConnected,
            aniListSession.isConnected,
        ).count { it }
        val connectedNames = listOfNotNull(
            if (accountSession.signedIn) "Aperture" else null,
            if (traktSession.isConnected) "Trakt" else null,
            if (mdblistSession.isConnected) "MDBList" else null,
            if (simklSession.isConnected) "SIMKL" else null,
            if (aniListSession.isConnected) "AniList" else null,
        )

        val hubGroups = buildList {
            add(
                HubGroupSpec(
                    key = "group_account",
                    tagTitle = "Account",
                    items = listOf(
                        HubBoxSpec(
                            title = "Accounts & sync",
                            summary = if (connectedNames.isNotEmpty()) {
                                "${connectedNames.joinToString(", ")} · Tap to manage all logins"
                            } else {
                                "Aperture, Trakt, MDBList, SIMKL, AniList & IMDb"
                            },
                            icon = Icons.Rounded.AccountCircle,
                            testTag = "settings_box_account",
                            trailingValue = "$connectedAccountsCount/5",
                            leadingSlot = if (accountSession.signedIn) {
                                {
                                    ProfileAvatar(
                                        avatarData = accountSession.effectiveAvatar,
                                        name = accountSession.effectiveDisplayName,
                                        accentColorHex = accountSession.effectiveAccentHex,
                                        size = if (currentUiStyle == ApertureUiStyle.IOS) 34.dp else 44.dp,
                                        showBorder = true,
                                        contentDescriptionText = "Active profile avatar",
                                    )
                                }
                            } else {
                                null
                            },
                            onClick = { activeMenu = SettingsSubMenu.ACCOUNT },
                        ),
                    ),
                ),
            )
            add(
                HubGroupSpec(
                    key = "group_ui",
                    tagTitle = "UI",
                    items = listOf(
                        HubBoxSpec(
                            title = "Theme and layout",
                            summary = "${currentUiStyle.label}, $surfaceSummary",
                            icon = if (currentUiStyle == ApertureUiStyle.CLASSIC) {
                                Icons.Rounded.Layers
                            } else {
                                Icons.Rounded.AutoAwesome
                            },
                            testTag = "settings_box_appearance",
                            trailingValue = currentUiStyle.label,
                            onClick = { activeMenu = SettingsSubMenu.APPEARANCE },
                        ),
                    ),
                ),
            )
            add(
                HubGroupSpec(
                    key = "group_playback",
                    tagTitle = "Playback",
                    items = listOf(
                        HubBoxSpec(
                            title = "Playback and subtitles",
                            summary = "${prefs.preferredQuality} · Gestures · Safety",
                            icon = Icons.Rounded.PlayCircleOutline,
                            testTag = "settings_box_playback",
                            trailingValue = prefs.preferredQuality,
                            onClick = { activeMenu = SettingsSubMenu.PLAYBACK },
                        ),
                    ),
                ),
            )
            add(
                HubGroupSpec(
                    key = "group_reading",
                    tagTitle = "Manga & Novel",
                    items = listOf(
                        HubBoxSpec(
                            title = "Manga & Novel reader",
                            summary = "${MangaReaderTheme.fromKey(prefs.mangaReaderTheme).label} · ${MangaPageAnimation.fromKey(prefs.mangaPageAnimation).shortLabel}",
                            icon = Icons.Rounded.AutoStories,
                            testTag = "settings_box_manga_reader",
                            trailingValue = MangaReaderTheme.fromKey(prefs.mangaReaderTheme).shortLabel,
                            onClick = { activeMenu = SettingsSubMenu.MANGA_READER },
                        ),
                    ),
                ),
            )
            add(
                HubGroupSpec(
                    key = "group_addons",
                    tagTitle = "Addons & Extensions",
                    items = listOf(
                        HubBoxSpec(
                            title = "Addons and repositories",
                            summary = if (installedAddons.isEmpty()) {
                                "Add sources for films, series, anime, manga, novels and sports"
                            } else {
                                "$enabledAddonsCount of ${installedAddons.size} enabled"
                            },
                            icon = Icons.Rounded.Extension,
                            testTag = "settings_box_addons",
                            trailingValue = if (installedAddons.isNotEmpty()) {
                                "$enabledAddonsCount/${installedAddons.size}"
                            } else {
                                null
                            },
                            onClick = { activeMenu = SettingsSubMenu.ADDONS },
                        ),
                    ),
                ),
            )
            add(
                HubGroupSpec(
                    key = "group_link_tv",
                    tagTitle = "TV",
                    items = listOf(
                        HubBoxSpec(
                            title = "Link to TV",
                            summary = "Send all addons (including .cs3) using your TV's code",
                            icon = Icons.Rounded.CastConnected,
                            testTag = "settings_box_link_to_tv",
                            trailingValue = "Full Screen",
                            onClick = {
                                viewModel.resetLinkToTvState()
                                showLinkToTvSenderDialog = true
                            },
                        ),
                    ),
                ),
            )
            add(
                HubGroupSpec(
                    key = "group_data_dev",
                    tagTitle = "Data & Developer",
                    items = listOf(
                        HubBoxSpec(
                            title = "Storage, logs & about",
                            summary = if (hubIssueCount > 0) {
                                "Cache $cacheSize · $hubIssueCount issues · v${BuildConfig.VERSION_NAME}"
                            } else {
                                "Cache $cacheSize · Logs · v${BuildConfig.VERSION_NAME}"
                            },
                            icon = Icons.Rounded.Storage,
                            testTag = "settings_box_data_developer",
                            trailingValue = if (updateState is UpdateCheckState.UpdateAvailable) {
                                "Update"
                            } else {
                                "v${BuildConfig.VERSION_NAME}"
                            },
                            trailingValueColor = if (hubIssueCount > 0) ApertureColors.ErrorRed else Color.Unspecified,
                            onClick = {
                                viewModel.refreshLogs()
                                activeMenu = SettingsSubMenu.DATA_DEVELOPER
                            },
                        ),
                    ),
                ),
            )
        }

        val renderSubMenuBody: @Composable (SettingsSubMenu, Boolean) -> Unit = { targetMenu, showBackButtonInBody ->
            when (targetMenu) {
                SettingsSubMenu.ACCOUNT -> {
                    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        AccountSection(
                            session = accountSession,
                            onSignInClick = { viewModel.signInWithGoogle(context) },
                            onSignOutClick = { viewModel.signOut(context) },
                            onDeleteAccount = { onResult ->
                                viewModel.deleteAccount(context) { result ->
                                    if (result.isSuccess) {
                                        statusBanner = "Google account and cloud data deleted"
                                    }
                                    onResult(result)
                                }
                            },
                            onSyncNow = viewModel::syncNow,
                            onSelectProfile = viewModel::selectProfile,
                            onCreateProfile = viewModel::createProfile,
                            onUpdateProfile = viewModel::updateProfile,
                            onDeleteProfile = viewModel::deleteProfile,
                        )
                        SettingsSection(title = "Trackers") {
                            val traktSubtitle = when {
                                !trackerSyncStatus["trakt"].isNullOrBlank() -> trackerSyncStatus["trakt"]!!
                                traktSession.errorMessage != null -> traktSession.errorMessage!!
                                traktSession.isSigningIn -> "Waiting for browser authorization…"
                                traktSession.isConnected && traktSession.username.isNotBlank() ->
                                    "@${traktSession.username} · Watch history, watching & lists"
                                traktSession.isConnected -> "Watch history, watching & lists synced"
                                !traktSession.isConfigured ->
                                    "Not available in this build"
                                else -> "Keep your Trakt history up to date"
                            }
                            val traktValue = when {
                                traktSession.isSigningIn -> "Signing in…"
                                traktSession.isConnected -> "Open"
                                traktSession.isConfigured -> "Connect"
                                else -> "Unavailable"
                            }
                            SettingsValueRow(
                                icon = Icons.Rounded.AccountCircle,
                                title = "Trakt.tv",
                                subtitle = traktSubtitle,
                                value = traktValue,
                                valueColor = ApertureColors.AccentWhite,
                                leadingSlot = {
                                    Image(
                                        painter = painterResource(R.drawable.ic_trakt_logo),
                                        contentDescription = "Trakt.tv",
                                        modifier = Modifier.size(34.dp).clip(CircleShape),
                                    )
                                },
                                onClick = {
                                    showTraktDialog = true
                                },
                                modifier = Modifier.testTag("settings_trakt_connect"),
                            )
                            SettingsValueRow(
                                icon = Icons.Rounded.AccountCircle,
                                title = "MDBList",
                                subtitle = when {
                                    !trackerSyncStatus["mdblist"].isNullOrBlank() -> trackerSyncStatus["mdblist"]!!
                                    mdblistSession.isConnected && mdblistSession.username.isNotBlank() ->
                                        "@${mdblistSession.username} · Watch history, watching & lists"
                                    mdblistSession.isConnected -> "Watch history, watching & lists synced"
                                    else -> "PKCE, TV Device Code, or API Key"
                                },
                                value = if (mdblistSession.isConnected) "Open" else "Connect",
                                valueColor = ApertureColors.AccentWhite,
                                leadingSlot = {
                                    Image(
                                        painter = painterResource(R.drawable.ic_mdblist_logo),
                                        contentDescription = "MDBList",
                                        modifier = Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)),
                                    )
                                },
                                onClick = { showMdblistDialog = true },
                                modifier = Modifier.testTag("settings_mdblist_connect"),
                            )
                            SettingsValueRow(
                                icon = Icons.Rounded.AccountCircle,
                                title = "SIMKL",
                                subtitle = when {
                                    !trackerSyncStatus["simkl"].isNullOrBlank() -> trackerSyncStatus["simkl"]!!
                                    simklSession.isConnected && simklSession.username.isNotBlank() ->
                                        "${simklSession.username} · Watchlist, history & anime"
                                    simklSession.isConnected -> "Synced · Browse & stream with addons"
                                    else -> "PKCE (aperture://simkl/callback) or TV PIN Code"
                                },
                                value = if (simklSession.isConnected) "Open" else "Connect",
                                valueColor = ApertureColors.AccentWhite,
                                leadingSlot = {
                                    Image(
                                        painter = painterResource(R.drawable.ic_simkl_logo),
                                        contentDescription = "SIMKL",
                                        modifier = Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)),
                                    )
                                },
                                onClick = { showSimklDialog = true },
                                modifier = Modifier.testTag("settings_simkl_connect"),
                            )
                            SettingsValueRow(
                                icon = Icons.Rounded.AccountCircle,
                                title = "AniList",
                                subtitle = when {
                                    aniListSession.isConnected && aniListSession.username.isNotBlank() ->
                                        "${aniListSession.username} · ${aniListSession.animeCount} anime, ${aniListSession.mangaCount} manga"
                                    aniListSession.isConnected -> "Connected · Anime & Manga GraphQL"
                                    else -> "OAuth 2.0 or Access Token (no secret needed)"
                                },
                                value = if (aniListSession.isConnected) "Open" else "Connect",
                                valueColor = ApertureColors.AccentWhite,
                                leadingSlot = {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF02A9FF)),
                                    ) {
                                        Text(
                                            text = "AL",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                        )
                                    }
                                },
                                onClick = { showAniListDialog = true },
                                modifier = Modifier.testTag("settings_anilist_connect"),
                            )
                            SettingsValueRow(
                                icon = Icons.Rounded.AccountCircle,
                                title = "IMDb",
                                subtitle = "Import IMDb Watchlist or Ratings CSV (no API key needed)",
                                value = "Import",
                                valueColor = ApertureColors.AccentWhite,
                                leadingSlot = {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFFF5C518)),
                                    ) {
                                        Text(
                                            text = "IMDb",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Black,
                                            color = Color.Black,
                                        )
                                    }
                                },
                                onClick = { showImdbDialog = true },
                                modifier = Modifier.testTag("settings_imdb_connect"),
                            )
                            if (traktSession.isConnected || mdblistSession.isConnected || simklSession.isConnected) {
                                val anySyncing = trackerSyncing.isNotEmpty()
                                val statusSummary = listOfNotNull(
                                    trackerSyncStatus["trakt"]?.let { "Trakt: $it" },
                                    trackerSyncStatus["mdblist"]?.let { "MDBList: $it" },
                                    trackerSyncStatus["simkl"]?.let { "SIMKL: $it" },
                                ).joinToString(" · ")
                                SettingsValueRow(
                                    icon = Icons.Rounded.Sync,
                                    title = "Sync everything to all apps",
                                    subtitle = trackerSyncStatus["all"]
                                        ?: statusSummary.ifBlank { "Transfer all watched, liked & watch later data across every connected app" },
                                    value = if (anySyncing) "Syncing…" else "Sync All",
                                    valueColor = ApertureColors.AccentWhite,
                                    onClick = { if (!anySyncing) viewModel.syncAllTrackersNow() },
                                    modifier = Modifier.testTag("settings_trackers_sync_all"),
                                )
                            }
                        }
                    }
                }

                SettingsSubMenu.APPEARANCE -> {
                    AppearanceSubMenu(
                        prefs = prefs,
                        onSelectUiStyle = { style ->
                            viewModel.setUiStyle(style.key)
                            if (style == ApertureUiStyle.IOS) {
                                viewModel.setAmoledBlack(false)
                            }
                            statusBanner = "${style.label} UI enabled"
                        },
                        onSelectExpressiveColor = { colorTheme ->
                            viewModel.setExpressiveColorTheme(colorTheme.key)
                            statusBanner = "${currentUiStyle.label} • ${colorTheme.label} colors applied"
                        },
                        onSetAmoledBlack = viewModel::setAmoledBlack,
                        onSetSubtleBlur = viewModel::setSubtleBlur,
                        onSetNavBlur = viewModel::setNavBlur,
                        onSetStatusBarBlur = viewModel::setStatusBarBlur,
                        onSetPredictiveGestures = viewModel::setPredictiveGesturesEnabled,
                    )
                }

                SettingsSubMenu.PLAYBACK -> {
                    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        PlaybackSubMenu(
                            prefs = prefs,
                            viewModel = viewModel,
                        )
                        GesturesSubMenu(
                            prefs = prefs,
                            viewModel = viewModel,
                        )
                        if (!BuildConfig.SAFE_ONLY) {
                            SafetySubMenu(
                                prefs = prefs,
                                onToggleNsfw = { enabled ->
                                    viewModel.setAllowNsfwContent(enabled)
                                    statusBanner = if (enabled) {
                                        "NSFW / 18+ content enabled"
                                    } else {
                                        "Strict safety active — NSFW posters & playback blocked"
                                    }
                                },
                            )
                        }
                    }
                }

                SettingsSubMenu.MANGA_READER -> {
                    MangaReaderSubMenu(
                        prefs = prefs,
                        viewModel = viewModel,
                    )
                }

                SettingsSubMenu.GESTURES -> {
                    GesturesSubMenu(
                        prefs = prefs,
                        viewModel = viewModel,
                    )
                }

                SettingsSubMenu.ADDONS -> {
                    AddonsSection(
                        addons = installedAddons,
                        repositories = addonRepositories,
                        testResults = addonTestResults,
                        testingAddonIds = testingAddonIds,
                        updatingAddonIds = updatingAddonIds,
                        isBulkUpdatingAddons = isBulkUpdatingAddons,
                        showRepoCreatorBadge = prefs.showRepoCreatorBadge,
                        initialCategory = requestedAddonCategory,
                        hiddenCategoriesCount = hiddenCategories.size,
                        onOpenHiddenCategories = { showHiddenCategoriesDialog = true },
                        showBackButton = showBackButtonInBody,
                        onNavigateBack = {
                            val returnCallback = if (openedAddonsFromShortcut) onReturnFromAddonsShortcut else null
                            openedAddonsFromShortcut = false
                            requestedAddonCategory = null
                            if (returnCallback != null) {
                                activeMenu = SettingsSubMenu.HUB
                                returnCallback.invoke()
                            } else {
                                closeSubMenuAnimated()
                            }
                        },
                        onSetShowRepoCreatorBadge = viewModel::setShowRepoCreatorBadge,
                        onInstallUrl = { url, eco, cb -> viewModel.installAddonFromUrl(url, eco, cb) },
                        onInstallJson = { json, eco, cb -> viewModel.installAddonFromJson(json, eco, cb) },
                        onInstallUri = { uri, eco, cb -> viewModel.installAddonFromUri(uri, eco, cb) },
                        onConfirmNativeInstall = { token, sha256, repoId, lang, cb ->
                            viewModel.confirmNativeExtensionInstall(token, sha256, repoId, lang, cb)
                        },
                        onCancelNativeInstall = viewModel::cancelNativeExtensionInstall,
                        getNativeExtensionInfo = viewModel::getNativeExtensionInfo,
                        onSetNativeExecutionEnabled = viewModel::setNativeExecutionEnabled,
                        onFetchRepoUrl = { url, eco, cb -> viewModel.fetchRepositoryFromUrl(url, eco, cb) },
                        onFetchRepoJson = { json, eco, cb -> viewModel.fetchRepositoryFromJson(json, eco, cb) },
                        onFetchRepoUri = { uri, eco, cb -> viewModel.fetchRepositoryFromUri(uri, eco, cb) },
                        onRefreshRepo = viewModel::refreshRepository,
                        onRemoveRepo = viewModel::removeRepository,
                        onInstallSelectedProviders = viewModel::installSelectedProvidersFromRepository,
                        onRefresh = viewModel::refreshAddon,
                        onCheckUpdates = viewModel::checkForAddonUpdates,
                        onUpdateAll = viewModel::updateAllPendingAddons,
                        onToggle = viewModel::setAddonEnabled,
                        onToggleProvider = viewModel::setAddonProviderEnabled,
                        onToggleAllProviders = viewModel::setAllAddonProvidersEnabled,
                        onSetPreferredLanguage = viewModel::setAddonPreferredLanguage,
                        onReorderAddons = viewModel::reorderAddons,
                        onMoveAddon = viewModel::moveAddon,
                        onRemove = viewModel::removeAddon,
                        onTestAddon = viewModel::testAddon,
                        onTestAllAddons = viewModel::testAllAddons,
                        onStatusMessage = { msg -> statusBanner = msg },
                        tvTransferState = tvTransferState,
                        onStartQrTransfer = viewModel::startQrTransferServer,
                        onStopQrTransfer = viewModel::stopQrTransferServer,
                        onApproveNativeTransfers = viewModel::approvePendingNativeTransfers,
                        onSkipNativeTransfers = viewModel::skipPendingNativeTransfers,
                        onOpenLinkToTv = {
                            viewModel.resetLinkToTvState()
                            showLinkToTvSenderDialog = true
                        },
                    )
                }

                SettingsSubMenu.SAFETY -> {
                    SafetySubMenu(
                        prefs = prefs,
                        onToggleNsfw = { enabled ->
                            viewModel.setAllowNsfwContent(enabled)
                            statusBanner = if (enabled) {
                                "NSFW / 18+ content enabled"
                            } else {
                                "Strict safety active — NSFW posters & playback blocked"
                            }
                        },
                    )
                }

                SettingsSubMenu.STORAGE -> {
                    StorageSubMenu(
                        cacheSize = cacheSize,
                        logSize = logSize,
                        hiddenCount = hiddenCategories.size,
                        onRefreshCache = viewModel::refreshCacheSize,
                        onClearCache = {
                            viewModel.clearAllCaches()
                            statusBanner = "Cache cleared"
                        },
                        onOpenClearHistory = { showClearHistoryDialog = true },
                        onOpenClearSearches = { showClearSearchesDialog = true },
                        onOpenHiddenCategories = { showHiddenCategoriesDialog = true },
                        onSaveDataJson = {
                            runCatching {
                                exportJsonLauncher.launch(viewModel.suggestedExportFileName())
                            }.onFailure {
                                statusBanner = "File picker unavailable on this device — use Share Data JSON"
                            }
                        },
                        onShareDataJson = {
                            viewModel.exportUserDataForSharing { result ->
                                result.onSuccess { (file, summary) ->
                                    val launched = shareCacheFile(
                                        context = context,
                                        file = file,
                                        mimeType = "application/json",
                                        subject = "Aperture Data Export v${BuildConfig.VERSION_NAME}",
                                        chooserTitle = "Share Aperture Data JSON",
                                    )
                                    statusBanner = if (launched) {
                                        "Exported ${summary.watchHistoryCount} history, ${summary.watchlistCount} watchlist items"
                                    } else {
                                        "Unable to open share sheet"
                                    }
                                }.onFailure { err ->
                                    statusBanner = err.message ?: "Failed to export data"
                                }
                            }
                        },
                        onRestoreData = {
                            runCatching { importJsonLauncher.launch(arrayOf("application/json", "text/*", "application/octet-stream")) }
                                .onFailure { statusBanner = "No file picker on this device" }
                        },
                        onOpenLogs = {
                            viewModel.refreshLogs()
                            showLogsDialog = true
                        },
                    )
                }

                SettingsSubMenu.DEBUG -> {
                    DebugDiagnosticsSubMenu(
                        logSize = logSize,
                        logSummary = logSummary,
                        onOpenLogs = {
                            viewModel.refreshLogs()
                            showLogsDialog = true
                        },
                        onRefreshLogs = {
                            viewModel.refreshLogs()
                            statusBanner = "Logs refreshed"
                        },
                        onClearLogs = {
                            viewModel.clearLogs()
                            statusBanner = "Diagnostic logs cleared"
                        },
                    )
                }

                SettingsSubMenu.ABOUT -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        AboutDeveloperSubMenu(
                            autoCheckUpdates = prefs.autoCheckUpdates,
                            updateState = updateState,
                            onCheckUpdates = {
                                viewModel.checkForUpdates(isTv = isTv) { res ->
                                    statusBanner = when (res) {
                                        is UpdateCheckState.UpdateAvailable ->
                                            "Update v${res.info.latestVersion} available"
                                        is UpdateCheckState.UpToDate ->
                                            "You are on the latest version (v${res.currentVersion})"
                                        is UpdateCheckState.Error -> res.message
                                        else -> null
                                    }
                                }
                            },
                            onToggleAutoCheckUpdates = viewModel::setAutoCheckUpdates,
                        )
                        Text(
                            text = "Aperture uses Trakt but is not endorsed or certified by Trakt.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ApertureColors.TextTertiary,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }

                SettingsSubMenu.DATA_DEVELOPER -> {
                    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        StorageSubMenu(
                            cacheSize = cacheSize,
                            logSize = logSize,
                            hiddenCount = hiddenCategories.size,
                            onRefreshCache = viewModel::refreshCacheSize,
                            onClearCache = {
                                viewModel.clearAllCaches()
                                statusBanner = "Cache cleared"
                            },
                            onOpenClearHistory = { showClearHistoryDialog = true },
                            onOpenClearSearches = { showClearSearchesDialog = true },
                            onOpenHiddenCategories = { showHiddenCategoriesDialog = true },
                            onSaveDataJson = {
                                runCatching {
                                    exportJsonLauncher.launch(viewModel.suggestedExportFileName())
                                }.onFailure {
                                    statusBanner = "File picker unavailable on this device — use Share Data JSON"
                                }
                            },
                            onShareDataJson = {
                                viewModel.exportUserDataForSharing { result ->
                                    result.onSuccess { (file, summary) ->
                                        val launched = shareCacheFile(
                                            context = context,
                                            file = file,
                                            mimeType = "application/json",
                                            subject = "Aperture Data Export v${BuildConfig.VERSION_NAME}",
                                            chooserTitle = "Share Aperture Data JSON",
                                        )
                                        statusBanner = if (launched) {
                                            "Exported ${summary.watchHistoryCount} history, ${summary.watchlistCount} watchlist items"
                                        } else {
                                            "Unable to open share sheet"
                                        }
                                    }.onFailure { err ->
                                        statusBanner = err.message ?: "Failed to export data"
                                    }
                                }
                            },
                            onRestoreData = {
                                runCatching { importJsonLauncher.launch(arrayOf("application/json", "text/*", "application/octet-stream")) }
                                    .onFailure { statusBanner = "No file picker on this device" }
                            },
                            onOpenLogs = {
                                viewModel.refreshLogs()
                                showLogsDialog = true
                            },
                        )
                        DebugDiagnosticsSubMenu(
                            logSize = logSize,
                            logSummary = logSummary,
                            onOpenLogs = {
                                viewModel.refreshLogs()
                                showLogsDialog = true
                            },
                            onRefreshLogs = {
                                viewModel.refreshLogs()
                                statusBanner = "Logs refreshed"
                            },
                            onClearLogs = {
                                viewModel.clearLogs()
                                statusBanner = "Diagnostic logs cleared"
                            },
                        )
                        AboutDeveloperSubMenu(
                            autoCheckUpdates = prefs.autoCheckUpdates,
                            updateState = updateState,
                            onCheckUpdates = {
                                viewModel.checkForUpdates(isTv = isTv) { res ->
                                    statusBanner = when (res) {
                                        is UpdateCheckState.UpdateAvailable ->
                                            "Update v${res.info.latestVersion} available"
                                        is UpdateCheckState.UpToDate ->
                                            "You are on the latest version (v${res.currentVersion})"
                                        is UpdateCheckState.Error -> res.message
                                        else -> null
                                    }
                                }
                            },
                            onToggleAutoCheckUpdates = viewModel::setAutoCheckUpdates,
                        )
                        Text(
                            text = "Aperture uses Trakt but is not endorsed or certified by Trakt.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ApertureColors.TextTertiary,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }

                SettingsSubMenu.HUB -> Unit
            }
        }

        // TV: dedicated two-pane layout (all options on the left, logo preview or content on the right)
        if (isTv) {
            val tvEntries = buildList {
                add(
                    TvSettingsEntrySpec(
                        id = "account",
                        groupTitle = "Account",
                        title = "Accounts & sync",
                        summary = if (connectedNames.isNotEmpty()) {
                            "${connectedNames.joinToString(", ")} connected"
                        } else {
                            "Aperture, Trakt, MDBList, SIMKL, AniList & IMDb"
                        },
                        previewDescription = "Manage your Aperture account, watch profiles, and connected trackers (Trakt, MDBList, SIMKL, AniList, IMDb).",
                        icon = Icons.Rounded.AccountCircle,
                        testTag = "settings_box_account",
                        trailingValue = "$connectedAccountsCount/5 connected",
                        leadingSlot = if (accountSession.signedIn) {
                            {
                                ProfileAvatar(
                                    avatarData = accountSession.effectiveAvatar,
                                    name = accountSession.effectiveDisplayName,
                                    accentColorHex = accountSession.effectiveAccentHex,
                                    size = 34.dp,
                                    showBorder = true,
                                    contentDescriptionText = "Active profile avatar",
                                )
                            }
                        } else {
                            null
                        },
                        subMenu = SettingsSubMenu.ACCOUNT,
                    ),
                )
                add(
                    TvSettingsEntrySpec(
                        id = "appearance",
                        groupTitle = "Appearance",
                        title = "Theme and layout",
                        summary = "${currentUiStyle.label}, $surfaceSummary",
                        previewDescription = "Switch between Classic Glass and Material Expressive styles, color palettes, and AMOLED dark surfaces.",
                        icon = if (currentUiStyle == ApertureUiStyle.CLASSIC) {
                            Icons.Rounded.Layers
                        } else {
                            Icons.Rounded.AutoAwesome
                        },
                        testTag = "settings_box_appearance",
                        trailingValue = "${currentUiStyle.label} · $surfaceSummary",
                        subMenu = SettingsSubMenu.APPEARANCE,
                    ),
                )
                add(
                    TvSettingsEntrySpec(
                        id = "playback",
                        groupTitle = "Playback",
                        title = "Playback and subtitles",
                        summary = "${prefs.playerTargetName}, ${prefs.preferredQuality} quality",
                        previewDescription = "Configure preferred quality, audio night mode, playback speed, subtitles, and default player target.",
                        icon = Icons.Rounded.PlayCircleOutline,
                        testTag = "settings_box_playback",
                        trailingValue = "${prefs.preferredQuality} quality",
                        subMenu = SettingsSubMenu.PLAYBACK,
                    ),
                )
                add(
                    TvSettingsEntrySpec(
                        id = "manga_reader",
                        groupTitle = "Playback",
                        title = "Manga & Novel reader",
                        summary = "${MangaReaderTheme.fromKey(prefs.mangaReaderTheme).label} · ${MangaPageAnimation.fromKey(prefs.mangaPageAnimation).shortLabel}",
                        previewDescription = "Customize page flip animation, two-page spread mode, reading theme, and typography for manga and novels.",
                        icon = Icons.Rounded.AutoStories,
                        testTag = "settings_box_manga_reader",
                        trailingValue = MangaReaderTheme.fromKey(prefs.mangaReaderTheme).shortLabel,
                        subMenu = SettingsSubMenu.MANGA_READER,
                    ),
                )
                add(
                    TvSettingsEntrySpec(
                        id = "addons",
                        groupTitle = "Addons",
                        title = "Addons and repositories",
                        summary = if (installedAddons.isEmpty()) {
                            "Add sources for films, series, anime, manga, novels and sports"
                        } else {
                            "$enabledAddonsCount of ${installedAddons.size} enabled"
                        },
                        previewDescription = "Browse, install, reorder, toggle, or test addons and repositories across every media category.",
                        icon = Icons.Rounded.Extension,
                        testTag = "settings_box_addons",
                        trailingValue = if (installedAddons.isNotEmpty()) {
                            "$enabledAddonsCount/${installedAddons.size} enabled"
                        } else {
                            "None installed"
                        },
                        subMenu = SettingsSubMenu.ADDONS,
                    ),
                )
                add(
                    TvSettingsEntrySpec(
                        id = "link_to_tv",
                        groupTitle = "Addons",
                        title = "Link to TV",
                        summary = "Show QR code & 6-digit code to receive addons from phone",
                        previewDescription = "Open a secure local Wi-Fi QR code and 6-digit pairing code to send all addons (including .cs3 packages) straight from your phone.",
                        icon = Icons.Rounded.QrCode2,
                        testTag = "settings_box_link_to_tv",
                        trailingValue = "QR & Code",
                        actionHint = "Press OK to show QR & pairing code",
                        onAction = { showTvLinkDialog = true },
                    ),
                )
                add(
                    TvSettingsEntrySpec(
                        id = "gestures",
                        groupTitle = "Controls & Safety",
                        title = "Gestures and timing",
                        summary = "$activeGestureCount on · ${prefs.seekStepSeconds}s seek",
                        previewDescription = "Adjust seek step interval, swipe actions, and playback timing controls.",
                        icon = Icons.Rounded.TouchApp,
                        testTag = "settings_box_gestures",
                        trailingValue = "${prefs.seekStepSeconds}s seek",
                        subMenu = SettingsSubMenu.GESTURES,
                    ),
                )
                if (!BuildConfig.SAFE_ONLY) {
                    add(
                        TvSettingsEntrySpec(
                            id = "safety",
                            groupTitle = "Controls & Safety",
                            title = "Content safety",
                            summary = if (prefs.allowNsfwContent) "18+ on" else "Filtered",
                            previewDescription = "Control mature content filtering for posters, catalogs, and stream playback.",
                            icon = Icons.Rounded.Shield,
                            testTag = "settings_box_safety",
                            trailingValue = if (prefs.allowNsfwContent) "18+ on" else "Filtered",
                            subMenu = SettingsSubMenu.SAFETY,
                        ),
                    )
                }
                add(
                    TvSettingsEntrySpec(
                        id = "storage",
                        groupTitle = "Data & App",
                        title = "Storage and backup",
                        summary = "Cache $cacheSize · History · Backups",
                        previewDescription = "Manage image and media caches, watch history, search history, hidden categories, and JSON backups.",
                        icon = Icons.Rounded.Storage,
                        testTag = "settings_box_storage",
                        trailingValue = cacheSize,
                        subMenu = SettingsSubMenu.STORAGE,
                    ),
                )
                add(
                    TvSettingsEntrySpec(
                        id = "debug",
                        groupTitle = "Data & App",
                        title = "Debug and logs",
                        summary = if (hubIssueCount > 0) "$hubIssueCount issues · $logSize" else logSize,
                        previewDescription = "Inspect diagnostic logs, crashes, and build details or export logs for troubleshooting.",
                        icon = Icons.Rounded.BugReport,
                        testTag = "settings_box_debug",
                        trailingValue = if (hubIssueCount > 0) "$hubIssueCount issues" else logSize,
                        trailingValueColor = if (hubIssueCount > 0) ApertureColors.ErrorRed else Color.Unspecified,
                        subMenu = SettingsSubMenu.DEBUG,
                    ),
                )
                add(
                    TvSettingsEntrySpec(
                        id = "about",
                        groupTitle = "Data & App",
                        title = "About and developer",
                        summary = "v${BuildConfig.VERSION_NAME}",
                        previewDescription = "Check for app updates, view version details, and access project links.",
                        icon = Icons.Rounded.Info,
                        testTag = "settings_box_about",
                        trailingValue = if (updateState is UpdateCheckState.UpdateAvailable) {
                            "Update v${(updateState as UpdateCheckState.UpdateAvailable).info.latestVersion}"
                        } else {
                            "v${BuildConfig.VERSION_NAME}"
                        },
                        trailingValueColor = if (updateState is UpdateCheckState.UpdateAvailable) {
                            ApertureColors.AccentWhite
                        } else {
                            Color.Unspecified
                        },
                        subMenu = SettingsSubMenu.ABOUT,
                    ),
                )
            }

            TvSettingsSplitPane(
                entries = tvEntries,
                openedMenu = if (activeMenu == SettingsSubMenu.HUB) null else activeMenu,
                onOpenedMenuChange = { next ->
                    if (next == SettingsSubMenu.DEBUG) viewModel.refreshLogs()
                    activeMenu = next ?: SettingsSubMenu.HUB
                },
                resetSignal = tabExitResetSignal,
                horizontalPadding = horizontalPadding,
                renderSubMenuHeaderMeta = { menu -> menu.title to menu.subtitle },
                showHeaderForSubMenu = { menu -> menu != SettingsSubMenu.ADDONS },
                renderSubMenuBody = { menu -> renderSubMenuBody(menu, false) },
            )
        } else {
        // Phone & Tablet: Real Settings Hub permanently mounted underneath, active submenu slides over it
        // driven by ONE single Animatable (subMenuDismissProgress: 0f = open, 1f = closed).
        // This preserves the exact Hub scroll offset during predictive back with zero jumps or double animations.
        val containerWidthPx = with(density) { this@BoxWithConstraints.maxWidth.toPx() }.coerceAtLeast(1f)
        val showTvSettingsHeader = isTv && LocalTvNavMenu.current != null
        val moreMenuButton: @Composable () -> Unit = {
                    Box {
                        IconButton(
                            onClick = { showMoreSettingsMenu = true },
                            modifier = Modifier
                                .apertureFocusRing(CircleShape)
                                .testTag("settings_more_menu_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "More settings",
                                tint = ApertureColors.TextPrimary,
                            )
                        }
                        DropdownMenu(
                            expanded = showMoreSettingsMenu,
                            onDismissRequest = { showMoreSettingsMenu = false },
                            shape = RoundedCornerShape(if (isExpressive) 20.dp else 12.dp),
                            containerColor = if (isExpressive) MaterialTheme.colorScheme.surfaceContainerHigh else ApertureColors.CharcoalElevated,
                        ) {
                            Text(
                                text = "Controls & Safety",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = ApertureColors.TextTertiary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            )
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(Icons.Rounded.TouchApp, contentDescription = null, tint = ApertureColors.TextPrimary)
                                },
                                text = {
                                    Column {
                                        Text("Gestures and timing", color = ApertureColors.TextPrimary)
                                        Text(
                                            "$activeGestureCount on · ${prefs.seekStepSeconds}s seek",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ApertureColors.TextSecondary,
                                        )
                                    }
                                },
                                onClick = {
                                    showMoreSettingsMenu = false
                                    activeMenu = SettingsSubMenu.GESTURES
                                },
                                modifier = Modifier.testTag("settings_box_gestures"),
                            )
                            if (!BuildConfig.SAFE_ONLY) {
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = ApertureColors.TextPrimary)
                                    },
                                    text = {
                                        Column {
                                            Text("Content safety", color = ApertureColors.TextPrimary)
                                            Text(
                                                if (prefs.allowNsfwContent) "18+ on" else "Filtered",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ApertureColors.TextSecondary,
                                            )
                                        }
                                    },
                                    onClick = {
                                        showMoreSettingsMenu = false
                                        activeMenu = SettingsSubMenu.SAFETY
                                    },
                                    modifier = Modifier.testTag("settings_box_safety"),
                                )
                            }

                            HorizontalDivider(
                                color = ApertureColors.GlassBorderSubtle,
                                modifier = Modifier.padding(vertical = 4.dp),
                            )
                            Text(
                                text = "Data & Backup",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = ApertureColors.TextTertiary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            )
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(Icons.Rounded.Storage, contentDescription = null, tint = ApertureColors.TextPrimary)
                                },
                                text = {
                                    Column {
                                        Text("Storage and backup", color = ApertureColors.TextPrimary)
                                        Text(
                                            "Cache $cacheSize · History · Backups",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ApertureColors.TextSecondary,
                                        )
                                    }
                                },
                                onClick = {
                                    showMoreSettingsMenu = false
                                    activeMenu = SettingsSubMenu.STORAGE
                                },
                                modifier = Modifier.testTag("settings_box_storage"),
                            )

                            HorizontalDivider(
                                color = ApertureColors.GlassBorderSubtle,
                                modifier = Modifier.padding(vertical = 4.dp),
                            )
                            Text(
                                text = "Developer & App",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = ApertureColors.TextTertiary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            )
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.BugReport,
                                        contentDescription = null,
                                        tint = if (hubIssueCount > 0) ApertureColors.ErrorRed else ApertureColors.TextPrimary,
                                    )
                                },
                                text = {
                                    Column {
                                        Text("Debug and logs", color = ApertureColors.TextPrimary)
                                        Text(
                                            if (hubIssueCount > 0) "$hubIssueCount issues · $logSize" else logSize,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (hubIssueCount > 0) ApertureColors.ErrorRed else ApertureColors.TextSecondary,
                                        )
                                    }
                                },
                                onClick = {
                                    showMoreSettingsMenu = false
                                    viewModel.refreshLogs()
                                    activeMenu = SettingsSubMenu.DEBUG
                                },
                                modifier = Modifier.testTag("settings_box_debug"),
                            )
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(Icons.Rounded.Info, contentDescription = null, tint = ApertureColors.TextPrimary)
                                },
                                text = {
                                    Column {
                                        Text("About and developer", color = ApertureColors.TextPrimary)
                                        Text(
                                            if (updateState is UpdateCheckState.UpdateAvailable) {
                                                "Update v${(updateState as UpdateCheckState.UpdateAvailable).info.latestVersion}"
                                            } else {
                                                "v${BuildConfig.VERSION_NAME}"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (updateState is UpdateCheckState.UpdateAvailable) {
                                                ApertureColors.AccentWhite
                                            } else {
                                                ApertureColors.TextSecondary
                                            },
                                        )
                                    }
                                },
                                onClick = {
                                    showMoreSettingsMenu = false
                                    activeMenu = SettingsSubMenu.ABOUT
                                },
                                modifier = Modifier.testTag("settings_box_about"),
                            )
                        }
                    }
                }
        Box(modifier = Modifier.fillMaxSize()) {
            val isOverlayVisible = shownSubMenu != null && (isSubMenuOpen || isPredictiveDragging || effectiveSubMenuProgress < 0.999f)
            // Layer 1: Real Settings Hub (always mounted so scroll offset never jumps)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val openFraction = if (!isOverlayVisible) {
                            0f
                        } else {
                            (1f - effectiveSubMenuProgress).coerceIn(0f, 1f)
                        }
                        translationX = -containerWidthPx * 0.28f * openFraction
                    },
            ) {
                if (showTvSettingsHeader) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = horizontalPadding, vertical = 12.dp)
                            .focusGroup(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        TvCornerNavMenuButton()
                        Text(
                            text = "Settings",
                            style = MaterialTheme.typography.headlineLarge,
                            color = ApertureColors.TextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        moreMenuButton()
                    }
                }
                LazyColumn(
                    state = hubListState,
                    userScrollEnabled = !isOverlayVisible,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(
                        start = horizontalPadding,
                        top = if (showTvSettingsHeader) 4.dp else 14.dp,
                        end = horizontalPadding,
                        bottom = 118.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (!showTvSettingsHeader) {
                        item(key = "settings_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Settings",
                                    style = MaterialTheme.typography.headlineLarge,
                                    color = ApertureColors.TextPrimary,
                                )
                            }
                        }
                    }

                    items(hubGroups, key = { it.key }) { group ->
                        SettingsSection(
                            title = group.tagTitle,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            group.items.forEachIndexed { index, box ->
                                if (index > 0) SettingsDivider()
                                SettingsHubRow(
                                    title = box.title,
                                    summary = box.summary,
                                    icon = box.icon,
                                    trailingValue = box.trailingValue,
                                    trailingValueColor = box.trailingValueColor,
                                    onClick = {
                                        if (!isOverlayVisible) box.onClick()
                                    },
                                    leadingSlot = box.leadingSlot,
                                    modifier = Modifier.testTag(box.testTag),
                                )
                            }
                        }
                    }
                }
            }

            // Layer 2: Active Submenu sliding smoothly over the real Hub
            val currentMenu = shownSubMenu
            if (isOverlayVisible && currentMenu != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val openFraction = (1f - effectiveSubMenuProgress).coerceIn(0f, 1f)
                            alpha = openFraction * 0.42f
                        }
                        .background(Color.Black),
                )

                val subMenuListState = remember(currentMenu, subMenuSessionId) { LazyListState() }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = effectiveSubMenuProgress * containerWidthPx
                        }
                        .background(ApertureColors.PureBlack),
                ) {
                    LazyColumn(
                        state = subMenuListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = horizontalPadding,
                            top = 12.dp,
                            end = horizontalPadding,
                            bottom = 118.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        if (currentMenu != SettingsSubMenu.ADDONS) {
                            item(key = "submenu_header") {
                                SettingsSubMenuHeader(
                                    title = currentMenu.title,
                                    subtitle = currentMenu.subtitle,
                                    onBack = closeSubMenuAnimated,
                                )
                            }
                        }

                        item(key = "submenu_body") {
                            key(currentMenu, subMenuSessionId) {
                                renderSubMenuBody(currentMenu, true)
                            }
                        }
                    }
                }
            }
        }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 104.dp),
        )
    }

    if (showTvLinkDialog) {
        TvQrTransferDialog(
            state = tvTransferState,
            onStartOrRestart = viewModel::startQrTransferServer,
            onStop = viewModel::stopQrTransferServer,
            onApproveNative = viewModel::approvePendingNativeTransfers,
            onSkipNative = viewModel::skipPendingNativeTransfers,
            onSendLogs = viewModel::triggerSendLogsToMobile,
            onDismiss = {
                showTvLinkDialog = false
                viewModel.stopQrTransferServer()
            },
        )
    }

    if (showLinkToTvSenderDialog) {
        val nativeCount = remember(installedAddons) { viewModel.countNativeAddons() }
        LinkToTvDialog(
            addonCount = installedAddons.size,
            repoCount = addonRepositories.size,
            nativeAddonCount = nativeCount,
            uiState = linkToTvState,
            onPair = viewModel::pairWithTv,
            onSendAddons = viewModel::sendAllAddonsToTv,
            onDownloadLogs = viewModel::downloadLogsFromPairedTv,
            onReset = viewModel::resetLinkToTvState,
            onDismiss = {
                showLinkToTvSenderDialog = false
                viewModel.resetLinkToTvState()
            },
        )
    }

    pendingBackup?.let { backup ->
        val newAddons = backup.missingAddons(installedAddons.map { it.manifest.id }.toSet())
        AlertDialog(
            onDismissRequest = { pendingBackup = null },
            containerColor = ApertureColors.ModalSurface,
            title = { Text("Restore this backup?", color = ApertureColors.TextPrimary) },
            text = {
                Text(
                    text = buildString {
                        append("${backup.summary.watchlistCount} in watchlist, ${backup.summary.favoritesCount} favorites and ")
                        append("${backup.summary.watchHistoryCount} watched items are added to this profile. Nothing is removed.")
                        if (newAddons.isNotEmpty()) {
                            append("\n\nThese addons are installed. Only continue if you trust them:\n")
                            append(newAddons.joinToString("\n") { it.name })
                        }
                    },
                    color = ApertureColors.TextSecondary,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingBackup = null
                        viewModel.restoreBackup(backup) { result ->
                            statusBanner = result.fold(
                                onSuccess = { failed ->
                                    if (failed.isEmpty()) "Backup restored" else "Restored, but these addons failed: ${failed.joinToString()}"
                                },
                                onFailure = { it.message ?: "Could not restore this backup" },
                            )
                        }
                    },
                    modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
                ) { Text("Restore", color = ApertureColors.AccentWhite) }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingBackup = null },
                    modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
                ) { Text("Cancel", color = ApertureColors.TextSecondary) }
            },
        )
    }

    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            shape = RoundedCornerShape(if (isExpressive) 28.dp else 24.dp),
            containerColor = when {
                ApertureColors.IsLight -> ApertureColors.ModalSurface
                isExpressive -> MaterialTheme.colorScheme.surfaceContainerHigh
                useGlassUi -> Color(0xD9101116)
                else -> ApertureColors.CharcoalElevated
            },
            title = { Text("Clear watch history?", color = ApertureColors.TextPrimary) },
            text = {
                Text(
                    "This removes all saved timestamps and Continue Watching items from this device.",
                    color = ApertureColors.TextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearHistoryDialog = false
                        viewModel.clearWatchHistory()
                        statusBanner = "Watch history cleared"
                    },
                    modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
                ) {
                    Text("Clear", color = ApertureColors.ErrorRed)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearHistoryDialog = false },
                    modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
                ) {
                    Text("Cancel", color = ApertureColors.TextSecondary)
                }
            },
        )
    }

    if (showClearSearchesDialog) {
        AlertDialog(
            onDismissRequest = { showClearSearchesDialog = false },
            shape = RoundedCornerShape(if (isExpressive) 28.dp else 24.dp),
            containerColor = when {
                ApertureColors.IsLight -> ApertureColors.ModalSurface
                isExpressive -> MaterialTheme.colorScheme.surfaceContainerHigh
                useGlassUi -> Color(0xD9101116)
                else -> ApertureColors.CharcoalElevated
            },
            title = { Text("Clear recent searches?", color = ApertureColors.TextPrimary) },
            text = {
                Text(
                    "This removes all saved search suggestions from the Search tab.",
                    color = ApertureColors.TextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearSearchesDialog = false
                        viewModel.clearSearchHistory()
                        statusBanner = "Recent searches cleared"
                    },
                    modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
                ) {
                    Text("Clear", color = ApertureColors.ErrorRed)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearSearchesDialog = false },
                    modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
                ) {
                    Text("Cancel", color = ApertureColors.TextSecondary)
                }
            },
        )
    }

    if (showHiddenCategoriesDialog) {
        AlertDialog(
            onDismissRequest = { showHiddenCategoriesDialog = false },
            shape = RoundedCornerShape(if (isExpressive) 28.dp else 24.dp),
            containerColor = when {
                ApertureColors.IsLight -> ApertureColors.ModalSurface
                isExpressive -> MaterialTheme.colorScheme.surfaceContainerHigh
                useGlassUi -> Color(0xD9101116)
                else -> ApertureColors.CharcoalElevated
            },
            title = { Text("Hidden Categories", color = ApertureColors.TextPrimary) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (hiddenCategories.isEmpty()) {
                        Text(
                            text = "No categories are hidden right now. Tap the × button on any Home category row to hide it.",
                            style = MaterialTheme.typography.bodySmall,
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
                                        onClick = {
                                            viewModel.restoreHiddenCategory(cat)
                                            statusBanner = "Restored \"$cat\""
                                        },
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                            .apertureFocusRing(shape = RoundedCornerShape(24.dp), borderWidth = 2.dp)
                                            .testTag("settings_restore_hidden_${cat.lowercase().replace(Regex("[^a-z0-9]+"), "_")}"),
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
                            statusBanner = "All hidden categories restored"
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp)
                            .testTag("settings_restore_all_hidden_button"),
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

    if (showMdblistDialog) {
        MdblistDialog(
            session = mdblistSession,
            syncStatus = trackerSyncStatus["mdblist"],
            isSyncing = "mdblist" in trackerSyncing,
            onSyncNow = viewModel::syncMdblistNow,
            watchlist = mdblistWatchlist,
            userLists = mdblistUserLists,
            topLists = mdblistTopLists,
            selectedListName = mdblistSelectedListName,
            selectedListItems = mdblistListItems,
            isLoading = mdblistLoading,
            errorMessage = mdblistError,
            onConnectPkce = { viewModel.connectMdblistPkce(context) },
            onConnectDevice = viewModel::connectMdblistDevice,
            onConnectApiKey = viewModel::connectMdblistApiKey,
            onCancelSignIn = viewModel::cancelMdblistSignIn,
            onDisconnect = {
                viewModel.disconnectMdblist()
                statusBanner = "Disconnected MDBList"
            },
            onRefresh = viewModel::refreshMdblistContent,
            onOpenList = viewModel::openMdblistList,
            onBackFromList = viewModel::clearMdblistSelectedList,
            onSearch = viewModel::searchMdblist,
            onPlayWithAddons = { item ->
                showMdblistDialog = false
                onOpenMdblistQuery(item.title)
            },
            onDismiss = { showMdblistDialog = false },
        )
    }

    if (showTraktDialog) {
        TraktDialog(
            session = traktSession,
            syncStatus = trackerSyncStatus["trakt"],
            isSyncing = "trakt" in trackerSyncing,
            onSyncNow = viewModel::syncTraktNow,
            onConnect = { viewModel.connectTrakt(context) },
            onDisconnect = {
                viewModel.disconnectTrakt()
                statusBanner = "Disconnected Trakt"
            },
            onDismiss = { showTraktDialog = false },
        )
    }

    if (showSimklDialog) {
        SimklDialog(
            session = simklSession,
            syncStatus = trackerSyncStatus["simkl"],
            isSyncing = "simkl" in trackerSyncing,
            onSyncNow = viewModel::syncSimklNow,
            onSaveClientId = viewModel::saveSimklClientId,
            onConnectPkce = { viewModel.connectSimklPkce(context) },
            onConnectPin = viewModel::connectSimklPin,
            onCancelSignIn = viewModel::cancelSimklSignIn,
            onDisconnect = {
                viewModel.disconnectSimkl()
                statusBanner = "Disconnected SIMKL"
            },
            onDismiss = { showSimklDialog = false },
        )
    }

    if (showAniListDialog) {
        AniListDialog(
            session = aniListSession,
            onSaveClientId = viewModel::saveAniListClientId,
            onConnectBrowser = { viewModel.connectAniListBrowser(context) },
            onSignInWithToken = viewModel::connectAniListToken,
            onRefresh = viewModel::refreshAniList,
            onCancelSignIn = viewModel::cancelAniListSignIn,
            onDisconnect = {
                viewModel.disconnectAniList()
                statusBanner = "Disconnected AniList"
            },
            onDismiss = { showAniListDialog = false },
        )
    }

    if (showImdbDialog) {
        ImdbDialog(
            onImportCsvUri = { uri, cb ->
                viewModel.importImdbCsv(uri) { res ->
                    res.onSuccess { summary ->
                        statusBanner = "Imported ${summary.importedCount} IMDb titles into Watchlist"
                    }
                    cb(res)
                }
            },
            onDismiss = { showImdbDialog = false },
        )
    }

    if (showLogsDialog) {
        AlertDialog(
            onDismissRequest = { showLogsDialog = false },
            containerColor = ApertureColors.CharcoalElevated,
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("App & Crash Logs ($logSize)", color = ApertureColors.TextPrimary)
                    Text(
                        text = "Crashes ${logSummary.crashes} • Errors ${logSummary.errors} • Warn ${logSummary.warnings} • JS ${logSummary.jsEvents}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (logSummary.crashes > 0 || logSummary.errors > 0) ApertureColors.ErrorRed else ApertureColors.TextSecondary,
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(items = DiagnosticsLogFilter.entries, key = { it.name }) { f ->
                            val selected = logFilter == f
                            FilterChip(
                                selected = selected,
                                onClick = { viewModel.setLogFilter(f) },
                                label = { Text(f.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(8.dp), borderWidth = 2.dp),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Share File exports full history.",
                            style = MaterialTheme.typography.labelSmall,
                            color = ApertureColors.TextTertiary,
                        )
                        TextButton(
                            onClick = { viewModel.refreshLogs() },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .apertureFocusRing(shape = RoundedCornerShape(8.dp), borderWidth = 2.dp),
                        ) {
                            Text("Refresh", color = ApertureColors.AccentWhite, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                            .background(ApertureColors.PureBlack, RoundedCornerShape(10.dp))
                            .padding(10.dp)
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState()),
                    ) {
                        Text(
                            text = logContent,
                            color = ApertureColors.TextSecondary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        )
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(logContent))
                            statusBanner = "Recent logs copied to clipboard"
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp)
                            .testTag("settings_copy_logs_button"),
                    ) {
                        Text("Copy", color = ApertureColors.TextSecondary)
                    }
                    TextButton(
                        onClick = {
                            if (isTv) {
                                showLogsDialog = false
                                showTvLinkDialog = true
                                viewModel.triggerSendLogsToMobile()
                            } else {
                                viewModel.exportLogsForSharing { result ->
                                    result.onSuccess { file ->
                                        val launched = shareLogFile(context, file)
                                        statusBanner = if (launched) {
                                            "Sharing full logs file (${file.name})"
                                        } else {
                                            "No app available to share log file"
                                        }
                                    }.onFailure { err ->
                                        statusBanner = err.message ?: "Could not export log file"
                                    }
                                }
                            }
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp)
                            .testTag("settings_share_logs_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            tint = ApertureColors.AccentWhite,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(if (isTv) "Send to Mobile" else "Share File", color = ApertureColors.AccentWhite)
                    }
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = { viewModel.clearLogs() },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
                    ) {
                        Text("Clear", color = ApertureColors.ErrorRed)
                    }
                    TextButton(
                        onClick = { showLogsDialog = false },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
                    ) {
                        Text("Close", color = ApertureColors.TextSecondary)
                    }
                }
            },
        )
    }
}

@Composable
private fun SettingsHubRow(
    title: String,
    summary: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingValue: String? = null,
    trailingValueColor: Color = Color.Unspecified,
    leadingSlot: (@Composable () -> Unit)? = null,
) {
    val resolvedTrailingColor = trailingValueColor.takeOrElse { ApertureColors.TextSecondary }
    val uiStyle = LocalUiStyle.current
    val isIos = uiStyle == ApertureUiStyle.IOS
    val isExpressive = uiStyle == ApertureUiStyle.EXPRESSIVE
    val shape = RoundedCornerShape(if (isExpressive) 6.dp else 22.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (isIos) 68.dp else 76.dp)
            .then(
                if (isExpressive) {
                    Modifier
                        .clip(shape)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                } else {
                    Modifier
                },
            )
            .apertureFocusRing(shape = shape)
            .clip(shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (isIos) 14.dp else 16.dp),
    ) {
        if (leadingSlot != null) {
            leadingSlot()
        } else if (isIos) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (ApertureColors.IsLight) Color(0xFFECEEF2) else Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = ApertureColors.TextPrimary, modifier = Modifier.size(20.dp))
            }
        } else if (isExpressive) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(22.dp))
            }
        } else {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(ApertureColors.AccentContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = ApertureColors.OnAccentContainer, modifier = Modifier.size(23.dp))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = ApertureColors.TextPrimary)
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = ApertureColors.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!trailingValue.isNullOrBlank()) {
            if (isExpressive) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = trailingValue,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = trailingValueColor.takeOrElse { MaterialTheme.colorScheme.onSecondaryContainer },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Text(
                    text = trailingValue,
                    style = MaterialTheme.typography.labelLarge,
                    color = resolvedTrailingColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = ApertureColors.TextTertiary,
            modifier = Modifier.size(22.dp),
        )
    }
}

private fun shareLogFile(context: Context, file: File): Boolean = shareCacheFile(
    context = context,
    file = file,
    mimeType = "text/plain",
    subject = "Aperture Diagnostic Logs v${BuildConfig.VERSION_NAME}",
    chooserTitle = "Share Logs File",
)

private fun shareCacheFile(
    context: Context,
    file: File,
    mimeType: String,
    subject: String,
    chooserTitle: String,
): Boolean = runCatching {
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file,
    )
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, subject)
        clipData = ClipData.newRawUri(subject, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(chooser)
    true
}.getOrDefault(false)
