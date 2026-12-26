package com.aperture.app

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aperture.app.data.cloud.AccountRepository
import com.aperture.app.data.tracker.MdblistAccountSync
import com.aperture.app.data.tracker.MdblistAuthRepository
import com.aperture.app.data.tracker.SimklAccountSync
import com.aperture.app.data.tracker.SimklAuthRepository
import com.aperture.app.data.tracker.TrackerFullSyncManager
import com.aperture.app.data.tracker.TraktAccountSync
import com.aperture.app.data.tracker.TraktAuthRepository
import com.aperture.app.data.tracker.TraktHistorySync
import com.aperture.app.data.update.AppUpdateChecker
import com.aperture.app.domain.model.ApertureUiStyle
import com.aperture.app.domain.model.ExpressiveColorTheme
import com.aperture.app.ui.components.ApertureBrandMark
import com.aperture.app.ui.components.ApertureLoadingIndicator
import com.aperture.app.ui.components.AppOpenRefreshHintPopup
import com.aperture.app.ui.components.LocalAllowNsfw
import com.aperture.app.ui.components.LocalExpressiveColorTheme
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.components.LocalSubtleBlur
import com.aperture.app.ui.components.LocalUiStyle
import com.aperture.app.ui.components.LocalUseGlassUi
import com.aperture.app.ui.components.TitleActionsHost
import com.aperture.app.ui.components.UpdateAvailableDialog
import com.aperture.app.ui.components.isTelevisionDevice
import com.aperture.app.ui.navigation.ApertureNavHost
import com.aperture.app.ui.navigation.AppLifecycleCoordinator
import com.aperture.app.ui.navigation.PlaybackSessionHolder
import com.aperture.app.ui.navigation.TopDestination
import com.aperture.app.ui.screens.startup.StartupViewModel
import com.aperture.app.ui.theme.ApertureColors
import com.aperture.app.ui.theme.ApertureTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val startupViewModel: StartupViewModel by viewModels()

    @Inject
    lateinit var playbackSessionHolder: PlaybackSessionHolder

    @Inject
    lateinit var appLifecycleCoordinator: AppLifecycleCoordinator

    @Inject
    lateinit var accountRepository: AccountRepository

    @Inject
    lateinit var traktAuthRepository: TraktAuthRepository

    @Inject
    lateinit var mdblistAuthRepository: MdblistAuthRepository

    @Inject
    lateinit var simklAuthRepository: SimklAuthRepository

    // Starts listening for finished titles and list/favorite mutations as soon as created.
    @Inject
    lateinit var traktHistorySync: TraktHistorySync

    @Inject
    lateinit var traktAccountSync: TraktAccountSync

    @Inject
    lateinit var mdblistAccountSync: MdblistAccountSync

    @Inject
    lateinit var simklAccountSync: SimklAccountSync

    @Inject
    lateinit var trackerFullSyncManager: TrackerFullSyncManager

    private val requestedTab = mutableStateOf<TopDestination?>(null)

    private fun handleLink(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "aperture" && data.host == "open") {
            requestedTab.value = TopDestination.entries.firstOrNull { it.name.equals(data.lastPathSegment, ignoreCase = true) }
        } else if (data.scheme == "aperture" && data.host == MdblistAuthRepository.REDIRECT_HOST) {
            mdblistAuthRepository.handleAuthIntent(intent)
        } else if (data.scheme == "aperture" && data.host == SimklAuthRepository.REDIRECT_HOST) {
            simklAuthRepository.handleAuthRedirect(data)
        } else {
            traktAuthRepository.handleAuthRedirect(data)
        }
    }

    private fun publishShortcuts() {
        val shortcuts = listOf(
            Triple(TopDestination.SEARCH, "Search", R.drawable.ic_shortcut_search),
            Triple(TopDestination.LIBRARY, "Library", R.drawable.ic_shortcut_library),
        ).map { (tab, label, icon) ->
            ShortcutInfoCompat.Builder(this, tab.name)
                .setShortLabel(label)
                .setIcon(IconCompat.createWithResource(this, icon))
                .setIntent(
                    Intent(Intent.ACTION_VIEW, Uri.parse("aperture://open/${tab.name.lowercase()}"), this, MainActivity::class.java),
                )
                .build()
        }
        runCatching { ShortcutManagerCompat.setDynamicShortcuts(this, shortcuts) }
    }

    private var wasStopped = false
    private val openPopupTrigger = mutableLongStateOf(1L)

    override fun onStart() {
        super.onStart()
        if (wasStopped) {
            wasStopped = false
            openPopupTrigger.longValue = System.currentTimeMillis()
            appLifecycleCoordinator.notifyAppReopened()
        }
    }

    override fun onStop() {
        wasStopped = true
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLink(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        // A recreated activity still holds the old link, and its sign-in code only works once.
        if (savedInstanceState == null) {
            handleLink(intent)
            if (!isTelevisionDevice(this)) {
                publishShortcuts()
            }
        }

        setContent {
            val prefs by startupViewModel.preferences.collectAsStateWithLifecycle()
            val startupState by startupViewModel.startupState.collectAsStateWithLifecycle()
            val accountSession by accountRepository.sessionState.collectAsStateWithLifecycle()
            val pendingUpdate by startupViewModel.updatePopupInfo.collectAsStateWithLifecycle()
            val context = LocalContext.current
            val isTv = remember(context) { isTelevisionDevice(context) }

            LaunchedEffect(startupState.isInitialized) {
                if (startupState.isInitialized) {
                    startupViewModel.checkUpdatesOnStartupIfNeeded(isTv)
                }
            }

            val uiStyle = ApertureUiStyle.fromKey(prefs.uiStyle)
            val expressiveColorTheme = ExpressiveColorTheme.fromKey(prefs.expressiveColorTheme)
            ApertureTheme(
                amoledBlack = prefs.amoledBlackMode,
                uiStyle = uiStyle,
                expressiveColorTheme = expressiveColorTheme,
            ) {
                CompositionLocalProvider(
                    LocalIsTv provides isTv,
                    LocalAllowNsfw provides prefs.allowNsfwContent,
                    LocalUiStyle provides uiStyle,
                    LocalExpressiveColorTheme provides expressiveColorTheme,
                    LocalUseGlassUi provides (uiStyle == ApertureUiStyle.EXPRESSIVE || uiStyle == ApertureUiStyle.GLASS),
                    LocalSubtleBlur provides prefs.subtleBlurEnabled,
                ) {
                    if (!startupState.isInitialized) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(ApertureColors.PureBlack),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(20.dp),
                            ) {
                                ApertureBrandMark(iconSize = 44.dp)
                                Text(
                                    text = "Android Media Platform",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ApertureColors.TextTertiary,
                                )
                                ApertureLoadingIndicator(
                                    size = 44.dp,
                                    contained = true,
                                    color = ApertureColors.AccentWhite,
                                )
                            }
                        }
                    } else {
                        Box(modifier = Modifier.fillMaxSize()) {
                            TitleActionsHost {
                                ApertureNavHost(
                                    playbackSessionHolder = playbackSessionHolder,
                                    accountSession = accountSession,
                                    playerTarget = prefs.playerTarget,
                                    playerTargetName = prefs.playerTargetName,
                                    requestedTab = requestedTab.value,
                                    onRequestedTabOpened = { requestedTab.value = null },
                                )
                            }
                            AppOpenRefreshHintPopup(
                                triggerId = openPopupTrigger.longValue,
                                modifier = Modifier.align(Alignment.TopCenter),
                            )

                            pendingUpdate?.let { updateInfo ->
                                UpdateAvailableDialog(
                                    info = updateInfo,
                                    onDownloadHere = {
                                        AppUpdateChecker.openExternalUrl(
                                            context = context,
                                            url = updateInfo.apkDownloadUrl ?: updateInfo.releaseUrl,
                                        )
                                        startupViewModel.dismissUpdateDialog()
                                    },
                                    onOpenGitHub = {
                                        AppUpdateChecker.openExternalUrl(
                                            context = context,
                                            url = updateInfo.releaseUrl,
                                        )
                                    },
                                    onSkipVersion = {
                                        startupViewModel.skipUpdateVersion(updateInfo.latestVersion)
                                    },
                                    onDismiss = {
                                        startupViewModel.dismissUpdateDialog()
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
