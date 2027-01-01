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
import androidx.lifecycle.lifecycleScope
import com.aperture.app.data.addon.AddonDeepLinkKind
import com.aperture.app.data.addon.AddonEcosystem
import com.aperture.app.data.addon.AddonInstallDeepLinkParser
import com.aperture.app.data.addon.AddonRepository
import com.aperture.app.data.addon.AddonValidator
import com.aperture.app.data.cloud.AccountRepository
import com.aperture.app.data.extension.NativeExtensionConsentRequiredException
import kotlinx.coroutines.launch
import com.aperture.app.data.tracker.MdblistAccountSync
import com.aperture.app.data.tracker.AniListAuthRepository
import com.aperture.app.data.tracker.MdblistAuthRepository
import com.aperture.app.data.tracker.SimklAccountSync
import com.aperture.app.data.tracker.SimklAuthRepository
import com.aperture.app.data.tracker.TrackerFullSyncManager
import com.aperture.app.data.tracker.TraktAccountSync
import com.aperture.app.data.tracker.TraktAuthRepository
import com.aperture.app.data.tracker.TraktHistorySync
import com.aperture.app.data.update.AppUpdateChecker
import com.aperture.app.domain.model.ApertureUiStyle
import com.aperture.app.domain.model.EpisodeMetadata
import com.aperture.app.domain.model.ExpressiveColorTheme
import com.aperture.app.domain.model.MediaCategory
import com.aperture.app.domain.model.SeasonInfo
import com.aperture.app.domain.model.SkipSegment
import com.aperture.app.domain.model.SkipSegmentType
import com.aperture.app.domain.model.StreamSource
import com.aperture.app.domain.model.SubtitleTrack
import com.aperture.app.ui.screens.details.PlaybackLaunchPayload
import com.aperture.app.ui.components.ApertureBrandMark
import com.aperture.app.ui.components.ApertureLoadingIndicator
import com.aperture.app.ui.components.LocalAllowNsfw
import com.aperture.app.ui.components.LocalExpressiveColorTheme
import com.aperture.app.ui.components.LocalPredictiveGesturesEnabled
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.components.LocalNavBlur
import com.aperture.app.ui.components.LocalStatusBarBlur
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

    @Inject
    lateinit var aniListAuthRepository: AniListAuthRepository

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

    @Inject
    lateinit var addonRepository: AddonRepository

    private val requestedTab = mutableStateOf<TopDestination?>(null)
    private val pendingDebugPlayerLaunch = mutableStateOf(false)

    private fun handleLink(intent: Intent?) {
        val data = intent?.data ?: return
        if (BuildConfig.DEBUG && data.scheme == "aperture" && data.host == "debug-play") {
            val url = data.getQueryParameter("url").orEmpty().trim()
            if (url.isNotBlank()) {
                val title = data.getQueryParameter("title")?.ifBlank { null } ?: "AniList Preview"
                val poster = data.getQueryParameter("poster").orEmpty()
                val backdrop = data.getQueryParameter("backdrop").orEmpty()
                val season = data.getQueryParameter("season")?.toIntOrNull()?.coerceAtLeast(0) ?: 1
                val episode = data.getQueryParameter("episode")?.toIntOrNull()?.coerceAtLeast(1) ?: 1
                val totalEpisodes = data.getQueryParameter("episodes")?.toIntOrNull()?.coerceAtLeast(0) ?: 3
                val epTitle = data.getQueryParameter("epTitle")?.ifBlank { null } ?: "Official Trailer"
                val subtitleUrl = data.getQueryParameter("subtitle").orEmpty().trim()
                val altUrl = data.getQueryParameter("altUrl").orEmpty().trim()
                val isHls = url.substringBefore('?').endsWith(".m3u8", ignoreCase = true)
                val streams = buildList {
                    add(
                        StreamSource(
                            id = "debug_primary",
                            url = url,
                            qualityLabel = if (isHls) "1080p" else "1080p",
                            resolution = 1080,
                            format = if (isHls) "HLS" else "MP4",
                            codec = "H.264",
                            providerId = "anilist_debug",
                            providerName = "AniList Trailer",
                        )
                    )
                    if (altUrl.isNotBlank()) {
                        add(
                            StreamSource(
                                id = "debug_alt",
                                url = altUrl,
                                qualityLabel = "720p",
                                resolution = 720,
                                format = if (altUrl.substringBefore('?').endsWith(".m3u8", ignoreCase = true)) "HLS" else "MP4",
                                codec = "H.264",
                                providerId = "anilist_debug",
                                providerName = "AniList Backup",
                            )
                        )
                    }
                }
                val subtitles = if (subtitleUrl.isNotBlank()) {
                    listOf(
                        SubtitleTrack(
                            id = "debug_en",
                            languageCode = "en",
                            languageName = "English",
                            url = subtitleUrl,
                        )
                    )
                } else {
                    emptyList()
                }
                val seasons = if (season > 0 && totalEpisodes > 0) {
                    listOf(SeasonInfo(seasonNumber = season, totalEpisodes = totalEpisodes, resolutions = listOf(1080, 720)))
                } else {
                    emptyList()
                }
                val epMeta = if (season > 0 && totalEpisodes > 0) {
                    mapOf(
                        season to (1..totalEpisodes).associateWith { ep ->
                            EpisodeMetadata(
                                seasonNumber = season,
                                episodeNumber = ep,
                                title = if (ep == episode) epTitle else "Episode $ep",
                                overview = "Preview episode for Aperture TV player verification.",
                                durationMinutes = 2,
                                thumbnailUrl = backdrop.ifBlank { poster },
                            )
                        }
                    )
                } else {
                    emptyMap()
                }
                playbackSessionHolder.currentPayload = PlaybackLaunchPayload(
                    subjectId = "debug_anilist_${title.hashCode()}",
                    detailPath = "anilist:debug",
                    title = title,
                    posterUrl = poster,
                    backdropUrl = backdrop.ifBlank { poster },
                    categoryValue = MediaCategory.ANIME.subjectTypeValue,
                    season = season,
                    episode = episode,
                    totalEpisodesInSeason = totalEpisodes,
                    streams = streams,
                    subtitles = subtitles,
                    skipSegments = listOf(
                        SkipSegment(type = SkipSegmentType.INTRO, startMs = 4_000L, endMs = 20_000L),
                    ),
                    episodeTitles = mapOf(episode to epTitle),
                    seasons = seasons,
                    episodeMetadataBySeason = epMeta,
                )
                playbackSessionHolder.debugDisableAudio = data.getQueryParameter("noAudio") == "1"
                playbackSessionHolder.pendingDebugLaunch = true
                pendingDebugPlayerLaunch.value = true
                android.util.Log.w("ApertureDebug", "Parsed debug-play: title=$title noAudio=${playbackSessionHolder.debugDisableAudio} streams=${streams.size} subs=${subtitles.size}")
            }
            return
        }
        val apertureInstallLink = AddonInstallDeepLinkParser.parse(data.toString())
        if (apertureInstallLink != null) {
            requestedTab.value = TopDestination.SETTINGS
            val startMsg = if (apertureInstallLink.kind == AddonDeepLinkKind.REPO) {
                "Adding repository from browser…"
            } else {
                "Installing addon from browser…"
            }
            android.widget.Toast.makeText(this@MainActivity, startMsg, android.widget.Toast.LENGTH_SHORT).show()
            lifecycleScope.launch {
                val res = if (apertureInstallLink.kind == AddonDeepLinkKind.REPO) {
                    addonRepository.fetchRepositoryFromUrl(
                        rawUrl = apertureInstallLink.targetUrl,
                        ecosystemHint = apertureInstallLink.ecosystemHint,
                        forceNetwork = true,
                    ).map { "Added ${it.name} (${it.providers.size} source(s))" }
                } else {
                    val addonRes = addonRepository.installFromUrl(
                        rawUrl = apertureInstallLink.targetUrl,
                        ecosystemHint = apertureInstallLink.ecosystemHint,
                        forceNetwork = true,
                    ).map { "Installed ${it.manifest.name}" }
                    // If the target turned out to be a repository index with a custom filename, retry as repo.
                    if (addonRes.isFailure && addonRes.exceptionOrNull() !is NativeExtensionConsentRequiredException) {
                        val repoRes = addonRepository.fetchRepositoryFromUrl(
                            rawUrl = apertureInstallLink.targetUrl,
                            ecosystemHint = apertureInstallLink.ecosystemHint,
                            forceNetwork = true,
                        ).map { "Added ${it.name} (${it.providers.size} source(s))" }
                        if (repoRes.isSuccess) repoRes else addonRes
                    } else {
                        addonRes
                    }
                }
                val msg = res.getOrElse { err ->
                    if (err is NativeExtensionConsentRequiredException) {
                        "Open Addons to review and confirm ${err.inspection.manifest.name}"
                    } else {
                        err.message ?: "Failed to install addon from link."
                    }
                }
                android.widget.Toast.makeText(this@MainActivity, msg, android.widget.Toast.LENGTH_LONG).show()
            }
            return
        }
        if (data.scheme.equals("cloudstreamrepo", ignoreCase = true) ||
            data.scheme.equals("stremio", ignoreCase = true)
        ) {
            val isCloudStream = data.scheme.equals("cloudstreamrepo", ignoreCase = true)
            val normalizedUrl = AddonValidator.normalizeManifestInputUrl(data.toString())
            val ecoHint = if (isCloudStream) AddonEcosystem.CLOUDSTREAM.key else AddonEcosystem.STREMIO.key
            requestedTab.value = TopDestination.SETTINGS
            lifecycleScope.launch {
                val res = if (isCloudStream) {
                    addonRepository.fetchRepositoryFromUrl(normalizedUrl, ecosystemHint = ecoHint, forceNetwork = true)
                        .map { "Added ${it.name} (${it.providers.size} source(s) in Download)" }
                } else {
                    addonRepository.installFromUrl(normalizedUrl, ecosystemHint = ecoHint, forceNetwork = true)
                        .map { "Installed ${it.manifest.name}" }
                }
                val msg = res.getOrElse { err ->
                    if (err is NativeExtensionConsentRequiredException) {
                        "Open Addons to review and confirm ${err.inspection.manifest.name}"
                    } else {
                        err.message ?: "Failed to add link from browser."
                    }
                }
                android.widget.Toast.makeText(this@MainActivity, msg, android.widget.Toast.LENGTH_LONG).show()
            }
            return
        }
        if (data.scheme == "aperture" && data.host == "open") {
            requestedTab.value = TopDestination.entries.firstOrNull { it.name.equals(data.lastPathSegment, ignoreCase = true) }
        } else if (data.scheme == "aperture" && data.host == MdblistAuthRepository.REDIRECT_HOST) {
            mdblistAuthRepository.handleAuthIntent(intent)
        } else if (data.scheme == "aperture" && data.host == SimklAuthRepository.REDIRECT_HOST) {
            simklAuthRepository.handleAuthRedirect(data)
        } else if (data.scheme == "aperture" && data.host == AniListAuthRepository.REDIRECT_HOST) {
            aniListAuthRepository.handleAuthRedirect(data)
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

    override fun onStart() {
        super.onStart()
        if (wasStopped) {
            wasStopped = false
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
                    LocalUseGlassUi provides (uiStyle == ApertureUiStyle.GLASS || uiStyle == ApertureUiStyle.IOS),
                    LocalSubtleBlur provides prefs.subtleBlurEnabled,
                    LocalNavBlur provides prefs.navBlurEnabled,
                    LocalStatusBarBlur provides prefs.statusBarBlurEnabled,
                    LocalPredictiveGesturesEnabled provides prefs.predictiveGesturesEnabled,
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
                                    debugLaunchPlayer = pendingDebugPlayerLaunch.value || playbackSessionHolder.pendingDebugLaunch,
                                    onDebugPlayerLaunched = {
                                        pendingDebugPlayerLaunch.value = false
                                        playbackSessionHolder.pendingDebugLaunch = false
                                    },
                                )
                            }

                            val updateDownloadState by startupViewModel.updateDownloadState.collectAsStateWithLifecycle()
                            pendingUpdate?.let { updateInfo ->
                                UpdateAvailableDialog(
                                    info = updateInfo,
                                    downloadState = updateDownloadState,
                                    onDownloadHere = {
                                        if (!updateInfo.apkDownloadUrl.isNullOrBlank()) {
                                            startupViewModel.downloadUpdateInApp(context, updateInfo)
                                        } else {
                                            AppUpdateChecker.openExternalUrl(
                                                context = context,
                                                url = updateInfo.releaseUrl,
                                            )
                                            startupViewModel.dismissUpdateDialog()
                                        }
                                    },
                                    onInstallApk = {
                                        startupViewModel.installDownloadedUpdate(context)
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
