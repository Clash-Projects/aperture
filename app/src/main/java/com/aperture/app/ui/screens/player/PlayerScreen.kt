package com.aperture.app.ui.screens.player

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Icon as AndroidIcon
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Rational
import android.util.TypedValue
import android.view.KeyEvent as AndroidKeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.content.ContextCompat
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.session.MediaSession
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.aperture.app.BuildConfig
import com.aperture.app.R
import com.aperture.app.domain.model.AudioNightMode
import com.aperture.app.domain.model.ContentSafetyFilter
import com.aperture.app.domain.model.PlaybackPreferenceResolver
import com.aperture.app.domain.model.PlayerUiScale
import com.aperture.app.domain.model.SkipSegmentParser
import com.aperture.app.domain.model.StreamSource
import com.aperture.app.ui.components.ApertureLoadingIndicator
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.screens.details.PlaybackLaunchPayload
import com.aperture.app.ui.theme.ApertureColors
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val ACTION_PIP_CONTROL = "com.aperture.app.ACTION_PIP_CONTROL"
private const val EXTRA_PIP_COMMAND = "pip_command"
private const val PIP_CMD_PLAY = 1
private const val PIP_CMD_PAUSE = 2
private const val PIP_CMD_REWIND = 3
private const val PIP_CMD_FORWARD = 4

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    payload: PlaybackLaunchPayload,
    onBack: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel(),
    debugDisableAudio: Boolean = false,
    onOpenEmbed: ((StreamSource) -> Unit)? = null,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val componentActivity = context as? ComponentActivity
    val lifecycleOwner = LocalLifecycleOwner.current
    val viewConfig = LocalViewConfiguration.current

    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val savedResumeMs by viewModel.savedPositionMs.collectAsStateWithLifecycle()
    val resumeLoaded by viewModel.resumeLoaded.collectAsStateWithLifecycle()
    val isSwitchingEpisode by viewModel.isSwitchingEpisode.collectAsStateWithLifecycle()
    val isSwitchingDub by viewModel.isSwitchingDub.collectAsStateWithLifecycle()
    val subtitleCues by viewModel.subtitleCues.collectAsStateWithLifecycle()
    val useExoFallbackSubtitle by viewModel.useExoFallbackSubtitle.collectAsStateWithLifecycle()
    val introDbSkipSegments by viewModel.introDbSkipSegments.collectAsStateWithLifecycle()
    val seasons by viewModel.seasons.collectAsStateWithLifecycle()
    val episodeMetadataBySeason by viewModel.episodeMetadataBySeason.collectAsStateWithLifecycle()
    val isLoadingSeasonEpisodes by viewModel.isLoadingSeasonEpisodes.collectAsStateWithLifecycle()
    val switchingTarget by viewModel.switchingTarget.collectAsStateWithLifecycle()
    val episodeProgressMap by viewModel.episodeProgressMap.collectAsStateWithLifecycle()

    var activePayload by remember { mutableStateOf(payload) }
    var currentStreamIndex by remember {
        mutableIntStateOf(
            payload.initialStreamIndex.coerceIn(0, (payload.streams.size - 1).coerceAtLeast(0))
        )
    }
    var isAutoQuality by remember {
        mutableStateOf(prefs.preferredQuality.equals("Auto", ignoreCase = true))
    }
    var selectedAbrHeight by remember { mutableStateOf<Int?>(null) }
    val currentStream = activePayload.streams.getOrNull(currentStreamIndex)
    // The player listener outlives recompositions, so it has to read these through updated state.
    val latestStream by rememberUpdatedState(currentStream)
    val failedStreamIndices by rememberUpdatedState(remember(activePayload) { mutableSetOf<Int>() })

    var hasUserOverriddenQuality by remember { mutableStateOf(false) }
    var hasUserOverriddenSpeed by remember { mutableStateOf(false) }
    var isHolding2x by remember { mutableStateOf(false) }
    var hasUserOverriddenAudio by remember { mutableStateOf(false) }
    var sessionPreferredAudioLanguage by remember { mutableStateOf<String?>(null) }
    var hasUserOverriddenSubtitle by remember { mutableStateOf(false) }
    var hasUserOverriddenAspect by remember { mutableStateOf(false) }
    var autoAppliedAudioForUrl by remember { mutableStateOf<String?>(null) }
    var autoAppliedSubForUrl by remember { mutableStateOf<String?>(null) }
    var autoAppliedAbrForUrl by remember { mutableStateOf<String?>(null) }

    val isPlaybackBlocked = !prefs.allowNsfwContent &&
        !ContentSafetyFilter.isSafeMetadata(activePayload.title, activePayload.detailPath)
    val seekStepMs = (prefs.seekStepSeconds.coerceIn(5, 60)) * 1000L
    val playerUiScale = remember(prefs.playerUiScale) { PlayerUiScale.fromKey(prefs.playerUiScale) }
    val playerUiScaleFactor = playerUiScale.factor

    // Pending seek position preserved across quality/dub/fallback-subtitle switches
    var pendingSeekMs by remember { mutableLongStateOf(-1L) }

    var controlsVisible by remember { mutableStateOf(true) }
    var interactionNonce by remember { mutableIntStateOf(0) }
    var isLocked by remember { mutableStateOf(false) }
    var showUnlockControls by remember { mutableStateOf(false) }
    val isTv = LocalIsTv.current
    val rootFocusRequester = remember { FocusRequester() }
    val playPauseFocusRequester = remember { FocusRequester() }

    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var playbackError by remember { mutableStateOf<String?>(null) }

    var currentPosMs by remember { mutableLongStateOf(0L) }
    var bufferedPosMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isCurrentTimelineLive by remember { mutableStateOf(false) }
    var liveBehindEdgeMs by remember { mutableLongStateOf(0L) }
    var liveWindowDefaultPosMs by remember { mutableLongStateOf(C.TIME_UNSET) }
    val liveTimelineWindow = remember { Timeline.Window() }
    var bufferedPercent by remember { mutableIntStateOf(0) }
    var showRemainingTime by remember { mutableStateOf(false) }
    val isLivePlayback = currentStream?.isLive == true || isCurrentTimelineLive
    val latestIsLivePlayback by rememberUpdatedState(isLivePlayback)
    val latestAutoPlayNextEpisode by rememberUpdatedState(prefs.autoPlayNextEpisode)

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPosMs by remember { mutableLongStateOf(0L) }
    var isHorizontalSeeking by remember { mutableStateOf(false) }
    var horizontalSeekOffsetMs by remember { mutableLongStateOf(0L) }

    var playbackSpeed by remember { mutableFloatStateOf(prefs.defaultPlaybackSpeed.coerceIn(0.25f, 4.0f)) }
    val latestPlaybackSpeed by rememberUpdatedState(playbackSpeed)
    val latestIsHolding2x by rememberUpdatedState(isHolding2x)
    var aspectMode by remember {
        mutableStateOf(
            PlayerAspectMode.entries.firstOrNull {
                it.label.equals(prefs.defaultAspectMode, ignoreCase = true)
            } ?: PlayerAspectMode.FIT
        )
    }
    var audioNightMode by remember { mutableStateOf(AudioNightMode.fromKey(prefs.audioNightMode)) }
    val audioNightModeRef = remember { java.util.concurrent.atomic.AtomicReference(audioNightMode) }
    var isLandscape by remember { mutableStateOf(true) }

    var videoWidth by remember { mutableIntStateOf(0) }
    var videoHeight by remember { mutableIntStateOf(0) }
    var videoFpsText by remember { mutableStateOf("") }

    // Subtitle states
    var selectedSidecarSubIndex by remember {
        mutableIntStateOf(
            PlaybackPreferenceResolver.selectPreferredSubtitleIndex(
                subtitles = activePayload.subtitles,
                enabled = prefs.subtitleEnabled,
                preferredSubtitleLanguage = prefs.subtitleLanguage,
            )
        )
    }
    var selectedEmbeddedSubTrack by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var subtitleDelayMs by remember { mutableLongStateOf(0L) }
    var subtitleFontSizeSp by remember { mutableFloatStateOf(prefs.subtitleFontSizeSp) }
    var subtitleBgStyle by remember { mutableStateOf(SubtitleBackgroundStyle.TRANSLUCENT) }
    var subtitleColorPreset by remember { mutableStateOf(SubtitleColorPreset.WHITE) }

    // Track lists from ExoPlayer
    var availableAudioTracks by remember { mutableStateOf<List<AudioTrackOption>>(emptyList()) }
    var availableEmbeddedSubs by remember { mutableStateOf<List<EmbeddedSubtitleOption>>(emptyList()) }
    var availableAbrHeights by remember { mutableStateOf<List<Int>>(emptyList()) }

    // Bottom sheets & side panels
    var showAudioSheet by remember { mutableStateOf(false) }
    var showSubtitleSheet by remember { mutableStateOf(false) }
    var showQualitySheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }
    var showCastDialog by remember { mutableStateOf(false) }
    val castController = remember(viewModel.okHttpClient) { ActiveCastController(viewModel.okHttpClient) }
    var showEpisodesPanel by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            castController.releaseImmediate()
        }
    }

    // TV-specific floating options state & focus anchors
    var activeTvOptionTab by remember { mutableStateOf<TvPlayerOptionTab?>(null) }
    var lastTvFocusTab by remember { mutableStateOf<TvPlayerOptionTab?>(null) }
    var wasEpisodesPanelOpen by remember { mutableStateOf(false) }
    val tvSubtitleFocusRequester = remember { FocusRequester() }
    val tvSeekBarFocusRequester = remember { FocusRequester() }
    val tvAudioFocusRequester = remember { FocusRequester() }
    val tvQualityFocusRequester = remember { FocusRequester() }
    val tvInfoFocusRequester = remember { FocusRequester() }
    val tvPlaybackFocusRequester = remember { FocusRequester() }
    val tvThirdBottomFocusRequester = remember { FocusRequester() }

    // Sleep timer
    var sleepTimerOption by remember { mutableStateOf(SleepTimerOption.OFF) }
    var sleepRemainingSeconds by remember { mutableIntStateOf(0) }

    // Next episode countdown
    var nextEpisodeDismissed by remember { mutableStateOf(false) }
    var nextEpisodeCountdown by remember { mutableIntStateOf(0) }

    // Gesture & HUD states
    var gestureHudLabel by remember { mutableStateOf<String?>(null) }
    var gestureHudFraction by remember { mutableFloatStateOf(0f) }
    var gestureHudIsBrightness by remember { mutableStateOf(true) }
    var doubleTapFeedback by remember { mutableStateOf<Pair<Boolean, Int>?>(null) }
    var toastMessage by remember { mutableStateOf<String?>(null) }
    var containerWidthPx by remember { mutableIntStateOf(1) }

    // Reactive Picture-in-Picture tracking
    val pipSupported = remember {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }
    var inPipMode by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                activity?.isInPictureInPictureMode == true
            } else {
                false
            }
        )
    }

    DisposableEffect(componentActivity) {
        val listener = Consumer<PictureInPictureModeChangedInfo> { info ->
            inPipMode = info.isInPictureInPictureMode
            if (info.isInPictureInPictureMode) {
                showEpisodesPanel = false
                resetWindowBrightness(activity)
            }
        }
        componentActivity?.addOnPictureInPictureModeChangedListener(listener)
        onDispose {
            componentActivity?.removeOnPictureInPictureModeChangedListener(listener)
        }
    }

    // Always restore device-controlled brightness when leaving the player
    DisposableEffect(activity) {
        onDispose {
            resetWindowBrightness(activity)
        }
    }

    val isSeries = activePayload.season > 0 || seasons.isNotEmpty()
    val nextEpisodeTarget = remember(
        activePayload.season,
        activePayload.episode,
        seasons,
        activePayload.totalEpisodesInSeason,
        episodeMetadataBySeason,
    ) {
        PlayerSeriesNavigation.findNextEpisodeTarget(
            currentSeason = activePayload.season,
            currentEpisode = activePayload.episode,
            seasons = seasons,
            totalEpisodesInSeason = activePayload.totalEpisodesInSeason,
            episodeMetadataBySeason = episodeMetadataBySeason,
        )
    }
    val prevEpisodeTarget = remember(
        activePayload.season,
        activePayload.episode,
        seasons,
        episodeMetadataBySeason,
    ) {
        PlayerSeriesNavigation.findPreviousEpisodeTarget(
            currentSeason = activePayload.season,
            currentEpisode = activePayload.episode,
            seasons = seasons,
            episodeMetadataBySeason = episodeMetadataBySeason,
        )
    }
    val hasPrevEpisode = isSeries && prevEpisodeTarget != null
    val hasNextEpisode = isSeries && nextEpisodeTarget != null

    LaunchedEffect(
        activePayload.subjectId,
        activePayload.season,
        activePayload.episode,
        activePayload.seasons,
        activePayload.episodeMetadataBySeason,
    ) {
        viewModel.syncSeriesContext(activePayload)
    }

    // Sync saved user preferences when DataStore emits (unless manually changed in-session)
    LaunchedEffect(prefs.preferredQuality) {
        if (!hasUserOverriddenQuality) {
            isAutoQuality = prefs.preferredQuality.equals("Auto", ignoreCase = true)
        }
    }

    LaunchedEffect(prefs.defaultAspectMode) {
        if (!hasUserOverriddenAspect) {
            aspectMode = PlayerAspectMode.entries.firstOrNull {
                it.label.equals(prefs.defaultAspectMode, ignoreCase = true)
            } ?: PlayerAspectMode.FIT
        }
    }

    LaunchedEffect(prefs.subtitleFontSizeSp) {
        subtitleFontSizeSp = prefs.subtitleFontSizeSp
    }

    LaunchedEffect(prefs.audioNightMode) {
        val mode = AudioNightMode.fromKey(prefs.audioNightMode)
        audioNightMode = mode
        audioNightModeRef.set(mode)
    }

    LaunchedEffect(prefs.subtitleEnabled, prefs.subtitleLanguage, activePayload.subtitles) {
        if (!hasUserOverriddenSubtitle && selectedEmbeddedSubTrack == null) {
            selectedSidecarSubIndex = PlaybackPreferenceResolver.selectPreferredSubtitleIndex(
                subtitles = activePayload.subtitles,
                enabled = prefs.subtitleEnabled,
                preferredSubtitleLanguage = prefs.subtitleLanguage,
            )
        }
    }

    // Load resume position when activePayload changes
    LaunchedEffect(activePayload.subjectId, activePayload.season, activePayload.episode, isLivePlayback) {
        nextEpisodeDismissed = false
        nextEpisodeCountdown = 0
        viewModel.loadResumePosition(activePayload, prefs.resumePlayback, isLive = isLivePlayback)
    }

    // Load sidecar subtitle cues whenever track changes
    val activeSidecarTrack = activePayload.subtitles.getOrNull(selectedSidecarSubIndex)
    LaunchedEffect(activeSidecarTrack?.url, currentStream?.headers) {
        if (selectedEmbeddedSubTrack == null) {
            viewModel.loadSubtitleTrack(activeSidecarTrack, currentStream?.headers.orEmpty())
        } else {
            viewModel.loadSubtitleTrack(null, emptyMap())
        }
    }

    // Orientation & immersive system bars
    DisposableEffect(isLandscape) {
        val window = activity?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        activity?.requestedOrientation = if (isLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        onDispose {
            if (window != null) {
                WindowCompat.getInsetsController(window, window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    val mediaExtractorsFactory = remember {
        DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true)
    }
    val loadErrorPolicy = remember {
        object : DefaultLoadErrorHandlingPolicy(1) {
            override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
                val cause = generateSequence<Throwable>(loadErrorInfo.exception) { it.cause }
                    .firstOrNull {
                        it is java.net.SocketTimeoutException ||
                            it is java.net.ConnectException ||
                            it is java.net.UnknownHostException
                    }
                if (cause != null) return C.TIME_UNSET
                val delay = super.getRetryDelayMsFor(loadErrorInfo)
                return if (delay == C.TIME_UNSET) C.TIME_UNSET else minOf(delay, 500L)
            }
        }
    }
    var activeDrmSessionManager by remember { mutableStateOf<DefaultDrmSessionManager?>(null) }
    var streamPreparedAtMs by remember { mutableLongStateOf(0L) }
    val scopedCookieStore = remember(currentStream?.id) { ScopedPlaybackCookieStore() }

    val exoPlayer = remember(context) {
        // Prefer extension renderers (Jellyfin FFmpeg audio decoder) so AC3/EAC3/DTS/TrueHD
        // decode cleanly instead of crashing in broken OEM MediaCodecAudioRenderer implementations.
        // Video remains hardware-accelerated because media3-ffmpeg-decoder is audio-only.
        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setAudioProcessors(arrayOf(NightModeAudioProcessor { audioNightModeRef.get() }))
                    .build()
            }
        }
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
            .setEnableDecoderFallback(true)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                15_000,
                120_000,
                600,
                1_800,
            )
            .setBackBuffer(20_000, true)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        ExoPlayer.Builder(context, renderersFactory)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(
                    DefaultDataSource.Factory(context, OkHttpDataSource.Factory(viewModel.playbackOkHttpClient)),
                    mediaExtractorsFactory,
                ).setLoadErrorHandlingPolicy(loadErrorPolicy),
            )
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
            .also { player ->
                if (BuildConfig.DEBUG && debugDisableAudio) {
                    player.trackSelectionParameters = player.trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                        .build()
                }
            }
    }

    // Lets headsets, watches, Bluetooth remotes and the TV system bar control playback.
    val mediaSession = remember(exoPlayer) {
        MediaSession.Builder(context, exoPlayer).setId(UUID.randomUUID().toString()).build()
    }

    LaunchedEffect(prefs.defaultPlaybackSpeed, isLivePlayback) {
        if (!hasUserOverriddenSpeed && !isLivePlayback) {
            val defaultRate = prefs.defaultPlaybackSpeed.coerceIn(0.25f, 4.0f)
            playbackSpeed = defaultRate
            exoPlayer.setPlaybackSpeed(defaultRate)
        }
    }

    // Immediately halt and clear player if NSFW safety blocks playback
    LaunchedEffect(isPlaybackBlocked) {
        if (isPlaybackBlocked) {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            isPlaying = false
            isBuffering = false
            playbackError = "Playback blocked: NSFW / 18+ content is turned off in Settings."
        }
    }

    // Keep screen awake whenever video is actively playing or buffering (if enabled in Settings)
    val shouldKeepScreenOn = prefs.keepScreenOn && (isPlaying || isBuffering) && playbackError == null && !isPlaybackBlocked
    DisposableEffect(activity, shouldKeepScreenOn) {
        val window = activity?.window
        if (shouldKeepScreenOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // BroadcastReceiver for interactive Picture-in-Picture RemoteAction buttons
    DisposableEffect(context, exoPlayer, seekStepMs, isPlaybackBlocked) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != ACTION_PIP_CONTROL || isPlaybackBlocked) return
                when (intent.getIntExtra(EXTRA_PIP_COMMAND, 0)) {
                    PIP_CMD_PLAY -> {
                        exoPlayer.playWhenReady = true
                        exoPlayer.play()
                        isPlaying = true
                    }
                    PIP_CMD_PAUSE -> {
                        exoPlayer.playWhenReady = false
                        exoPlayer.pause()
                        isPlaying = false
                    }
                    PIP_CMD_REWIND -> {
                        val target = (exoPlayer.currentPosition - seekStepMs).coerceAtLeast(0L)
                        exoPlayer.seekTo(target)
                        currentPosMs = target
                    }
                    PIP_CMD_FORWARD -> {
                        val maxDur = exoPlayer.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
                        val target = (exoPlayer.currentPosition + seekStepMs).coerceAtMost(maxDur)
                        exoPlayer.seekTo(target)
                        currentPosMs = target
                    }
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(ACTION_PIP_CONTROL),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    // Keep PiP actions (Play/Pause/Seek) and auto-enter synced whenever playback state changes
    LaunchedEffect(activity, isPlaying, videoWidth, videoHeight, pipSupported, prefs.autoEnterPip, prefs.seekStepSeconds, isPlaybackBlocked) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null && pipSupported) {
            val params = buildPipParams(
                context = context,
                width = videoWidth,
                height = videoHeight,
                isPlaying = isPlaying,
                seekStepSeconds = prefs.seekStepSeconds,
                autoEnterEnabled = prefs.autoEnterPip && isPlaying && !isPlaybackBlocked,
            )
            runCatching { activity.setPictureInPictureParams(params) }
        }
    }

    DisposableEffect(activity, pipSupported) {
        onDispose {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null && pipSupported) {
                runCatching {
                    val builder = PictureInPictureParams.Builder().setActions(emptyList())
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        builder.setAutoEnterEnabled(false)
                    }
                    activity.setPictureInPictureParams(builder.build())
                }
            }
        }
    }

    // Lifecycle ON_PAUSE handling (keep playing if entering or currently inside PiP, always restore brightness)
    DisposableEffect(lifecycleOwner, exoPlayer, inPipMode, activity) {
        val observer = LifecycleEventObserver { _, event ->
            val currentlyInPip = inPipMode || (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                    activity?.isInPictureInPictureMode == true
                )
            if (event == Lifecycle.Event.ON_PAUSE) {
                resetWindowBrightness(activity)
                if (!currentlyInPip) {
                    viewModel.saveProgress(activePayload, exoPlayer.currentPosition, exoPlayer.duration, isLive = latestIsLivePlayback)
                    exoPlayer.pause()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // System Back button handling
    BackHandler {
        when {
            activeTvOptionTab != null -> {
                lastTvFocusTab = activeTvOptionTab
                activeTvOptionTab = null
            }
            showEpisodesPanel -> showEpisodesPanel = false
            showAudioSheet -> showAudioSheet = false
            showSubtitleSheet -> showSubtitleSheet = false
            showQualitySheet -> showQualitySheet = false
            showSpeedSheet -> showSpeedSheet = false
            showMoreSheet -> showMoreSheet = false
            showCastDialog -> showCastDialog = false
            isLocked -> showUnlockControls = true
            else -> {
                viewModel.saveProgress(activePayload, exoPlayer.currentPosition, exoPlayer.duration, isLive = isLivePlayback)
                onBack()
            }
        }
    }

    fun buildMediaItem(stream: StreamSource): MediaItem {
        val builder = MediaItem.Builder()
            .setUri(Uri.parse(stream.url))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(activePayload.title)
                    .setArtist(if (activePayload.season > 0) "S${activePayload.season} E${activePayload.episode}" else null)
                    .setArtworkUri(activePayload.posterUrl.takeIf { it.isNotBlank() }?.let(Uri::parse))
                    .build(),
            )
        resolvePlaybackMimeType(stream)?.let { builder.setMimeType(it) }
        // Only attach SubtitleConfiguration to ExoPlayer if falling back for ASS/SSA or unparsed track
        val sub = activePayload.subtitles.getOrNull(selectedSidecarSubIndex)
        if (sub != null && useExoFallbackSubtitle && selectedEmbeddedSubTrack == null) {
            val subUri = Uri.parse(sub.url)
            val resolvedType = if (subUri.scheme.equals("content", ignoreCase = true)) {
                runCatching { context.contentResolver.getType(subUri) }.getOrNull().orEmpty()
            } else {
                ""
            }
            val mime = when {
                resolvedType.contains("vtt", ignoreCase = true) || sub.url.contains(".vtt", ignoreCase = true) -> MimeTypes.TEXT_VTT
                resolvedType.contains("ssa", ignoreCase = true) || resolvedType.contains("ass", ignoreCase = true) ||
                    sub.url.contains(".ass", ignoreCase = true) || sub.url.contains(".ssa", ignoreCase = true) -> MimeTypes.TEXT_SSA
                else -> MimeTypes.APPLICATION_SUBRIP
            }
            val subConfig = MediaItem.SubtitleConfiguration.Builder(subUri)
                .setMimeType(mime)
                .setLanguage(sub.languageCode)
                .setLabel(sub.languageName)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            builder.setSubtitleConfigurations(listOf(subConfig))
        }
        return builder.build()
    }

    fun triggerEpisodeSwitch(
        targetEp: Int,
        targetSeason: Int = activePayload.season,
    ) {
        val openedFromPanel = showEpisodesPanel
        viewModel.saveProgress(activePayload, exoPlayer.currentPosition, exoPlayer.duration, isLive = isLivePlayback)
        viewModel.switchEpisode(
            current = activePayload,
            targetEpisode = targetEp,
            targetSeason = targetSeason,
            onResolved = { nextPayload ->
                showEpisodesPanel = false
                pendingSeekMs = 0L
                currentPosMs = 0L
                activePayload = nextPayload
                currentStreamIndex = nextPayload.initialStreamIndex.coerceIn(
                    0,
                    (nextPayload.streams.size - 1).coerceAtLeast(0),
                )
                isAutoQuality = prefs.preferredQuality.equals("Auto", ignoreCase = true)
                selectedAbrHeight = null
                selectedEmbeddedSubTrack = null
                hasUserOverriddenSubtitle = false
                autoAppliedAudioForUrl = null
                autoAppliedSubForUrl = null
                autoAppliedAbrForUrl = null
                selectedSidecarSubIndex = PlaybackPreferenceResolver.selectPreferredSubtitleIndex(
                    subtitles = nextPayload.subtitles,
                    enabled = prefs.subtitleEnabled,
                    preferredSubtitleLanguage = prefs.subtitleLanguage,
                )
            },
            onError = { errMsg ->
                if (openedFromPanel || exoPlayer.currentMediaItem != null) {
                    toastMessage = errMsg
                } else {
                    playbackError = errMsg
                }
            },
        )
    }

    val latestNextEpisode by rememberUpdatedState(nextEpisodeTarget)

    // Prepare ExoPlayer once resume position is loaded or when dub/stream/fallback subtitle changes
    val fallbackSubUrl = if (useExoFallbackSubtitle && selectedEmbeddedSubTrack == null) activeSidecarTrack?.url else null
    LaunchedEffect(activePayload.subjectId, currentStream, fallbackSubUrl, resumeLoaded, isPlaybackBlocked) {
        if (isPlaybackBlocked) {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            isPlaying = false
            isBuffering = false
            playbackError = "Playback blocked: NSFW / 18+ content is turned off in Settings."
            return@LaunchedEffect
        }
        if (!resumeLoaded) return@LaunchedEffect
        val stream = currentStream ?: return@LaunchedEffect
        if (stream.isEmbed && onOpenEmbed != null) {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            isPlaying = false
            isBuffering = false
            onOpenEmbed(stream)
            return@LaunchedEffect
        }
        playbackError = null
        val sanitizedHeaders = PlaybackHttpDiagnostics.sanitizePlaybackHeaders(stream.headers)
        val explicitUserAgent = sanitizedHeaders.entries
            .firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }
            ?.value
        // Build a per-stream DataSource.Factory so stream switches never mutate headers on in-flight requests.
        val streamOkHttpFactory = OkHttpDataSource.Factory(viewModel.playbackOkHttpClient).apply {
            setUserAgent(explicitUserAgent)
            if (sanitizedHeaders.isNotEmpty()) {
                setDefaultRequestProperties(sanitizedHeaders)
            }
        }
        val baseDefaultFactory = DefaultDataSource.Factory(context, streamOkHttpFactory)
        // Always route through ScopedHttpStreamDataSource so HTTP child segments inside HTTPS
        // playlists and HTTPS->HTTP 3xx redirects stay guarded while keeping usesCleartextTraffic="false".
        // Allow literal loopback HTTP (127.0.0.1/::1, port >= 1024) only for in-process extension stream proxies.
        val streamMediaDataSourceFactory = ScopedHttpStreamDataSource.Factory(
            httpsFallbackFactory = baseDefaultFactory,
            requestHeaders = sanitizedHeaders,
            explicitUserAgent = explicitUserAgent,
            cookieStore = scopedCookieStore,
            allowLoopbackProxy = ScopedHttpStreamDataSource.isAllowedLoopbackProxyUrl(stream.url),
        )
        val targetSeek = when {
            stream.isLive -> 0L
            pendingSeekMs >= 0L -> pendingSeekMs
            else -> savedResumeMs
        }
        pendingSeekMs = -1L

        val wasPlaying = exoPlayer.playWhenReady || isPlaying
        val mediaItem = buildMediaItem(stream)
        val prevDrm = activeDrmSessionManager
        activeDrmSessionManager = null
        val clearKeys = stream.resolvedClearKeys
        val mediaSourceFactory = DefaultMediaSourceFactory(streamMediaDataSourceFactory, mediaExtractorsFactory)
            .setLoadErrorHandlingPolicy(loadErrorPolicy)
        if (clearKeys.isNotEmpty()) {
            val drmManager = ClearKeyDrmHelper.buildClearKeyDrmSessionManager(clearKeys)
            if (drmManager != null) {
                activeDrmSessionManager = drmManager
                exoPlayer.setMediaSource(
                    mediaSourceFactory.setDrmSessionManagerProvider { drmManager }.createMediaSource(mediaItem),
                )
            } else {
                exoPlayer.setMediaSource(mediaSourceFactory.createMediaSource(mediaItem))
            }
        } else {
            exoPlayer.setMediaSource(mediaSourceFactory.createMediaSource(mediaItem))
        }
        runCatching { prevDrm?.release() }
        streamPreparedAtMs = android.os.SystemClock.elapsedRealtime()
        exoPlayer.prepare()
        if (targetSeek > 0L) {
            exoPlayer.seekTo(targetSeek)
        }
        exoPlayer.setPlaybackSpeed(playbackSpeed)
        exoPlayer.playWhenReady = wasPlaying
    }

    // Enable/disable ExoPlayer text renderer depending on whether embedded subtitle or fallback is active
    LaunchedEffect(useExoFallbackSubtitle, selectedEmbeddedSubTrack) {
        val paramsBuilder = exoPlayer.trackSelectionParameters.buildUpon()
        if (selectedEmbeddedSubTrack != null) {
            val selectedSub = selectedEmbeddedSubTrack ?: return@LaunchedEffect
            val (gIdx, tIdx) = selectedSub
            val group = exoPlayer.currentTracks.groups.getOrNull(gIdx)?.mediaTrackGroup
            paramsBuilder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            if (group != null) {
                paramsBuilder.setOverrideForType(TrackSelectionOverride(group, tIdx))
            }
        } else if (useExoFallbackSubtitle && activeSidecarTrack != null) {
            paramsBuilder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            paramsBuilder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
        } else {
            paramsBuilder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        }
        exoPlayer.trackSelectionParameters = paramsBuilder.build()
    }

    // ExoPlayer listener
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                    isCurrentTimelineLive = exoPlayer.isCurrentMediaItemLive
                    if (!latestIsHolding2x && latestStream?.isLive != true && !isCurrentTimelineLive) {
                        val desiredSpeed = latestPlaybackSpeed.coerceIn(0.25f, 4.0f)
                        if (kotlin.math.abs(exoPlayer.playbackParameters.speed - desiredSpeed) > 0.01f) {
                            exoPlayer.setPlaybackSpeed(desiredSpeed)
                        }
                    }
                    val fmt = exoPlayer.videoFormat
                    if (fmt != null && fmt.width > 0 && fmt.height > 0) {
                        videoWidth = fmt.width
                        videoHeight = fmt.height
                        videoFpsText = if (fmt.frameRate > 0f) "${fmt.frameRate.roundToInt()} fps" else ""
                    }
                }
                if (playbackState == Player.STATE_ENDED) {
                    val liveNow = latestStream?.isLive == true || exoPlayer.isCurrentMediaItemLive
                    if (sleepTimerOption == SleepTimerOption.END_OF_EPISODE) {
                        sleepTimerOption = SleepTimerOption.OFF
                        sleepRemainingSeconds = 0
                        exoPlayer.pause()
                    } else if (!liveNow && latestAutoPlayNextEpisode && !nextEpisodeDismissed) {
                        latestNextEpisode?.let { (season, episode) -> triggerEpisodeSwitch(episode, season) }
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                val audioList = mutableListOf<AudioTrackOption>()
                val embeddedSubList = mutableListOf<EmbeddedSubtitleOption>()
                val videoHeights = mutableSetOf<Int>()

                tracks.groups.forEachIndexed { groupIdx, group ->
                    when (group.type) {
                        C.TRACK_TYPE_AUDIO -> {
                            for (i in 0 until group.length) {
                                val fmt = group.getTrackFormat(i)
                                val lang = fmt.language?.uppercase().orEmpty()
                                val label = fmt.label?.takeIf { it.isNotBlank() }
                                    ?: lang.ifBlank { "Audio Track ${audioList.size + 1}" }
                                val channels = when (fmt.channelCount) {
                                    1 -> "Mono"
                                    2 -> "Stereo"
                                    6 -> "5.1"
                                    8 -> "7.1"
                                    else -> if (fmt.channelCount > 0) "${fmt.channelCount}ch" else ""
                                }
                                val details = listOfNotNull(
                                    lang.takeIf { it.isNotBlank() && it != label },
                                    channels.takeIf { it.isNotBlank() },
                                    fmt.codecs?.takeIf { it.isNotBlank() },
                                ).joinToString(" • ")
                                audioList.add(
                                    AudioTrackOption(
                                        groupIndex = groupIdx,
                                        trackIndex = i,
                                        label = label,
                                        details = details,
                                        isSelected = group.isTrackSelected(i),
                                        languageCode = fmt.language.orEmpty(),
                                    )
                                )
                            }
                        }
                        C.TRACK_TYPE_TEXT -> {
                            for (i in 0 until group.length) {
                                val fmt = group.getTrackFormat(i)
                                // Skip sidecar tracks injected via fallback SubtitleConfiguration
                                val label = fmt.label?.takeIf { it.isNotBlank() }
                                    ?: fmt.language?.uppercase()
                                    ?: "Caption ${embeddedSubList.size + 1}"
                                embeddedSubList.add(
                                    EmbeddedSubtitleOption(
                                        groupIndex = groupIdx,
                                        trackIndex = i,
                                        label = label,
                                        languageCode = fmt.language.orEmpty(),
                                        isSelected = group.isTrackSelected(i),
                                    )
                                )
                            }
                        }
                        C.TRACK_TYPE_VIDEO -> {
                            for (i in 0 until group.length) {
                                val fmt = group.getTrackFormat(i)
                                if (fmt.height > 0) videoHeights.add(fmt.height)
                            }
                        }
                    }
                }
                availableAudioTracks = audioList
                // Only expose embedded text tracks when not using sidecar fallback
                if (!useExoFallbackSubtitle) {
                    availableEmbeddedSubs = embeddedSubList
                }
                availableAbrHeights = videoHeights.sortedDescending()

                val streamUrl = latestStream?.url
                if (streamUrl != null &&
                    autoAppliedAudioForUrl != streamUrl &&
                    audioList.isNotEmpty()
                ) {
                    autoAppliedAudioForUrl = streamUrl
                    val effectivePreferredAudio = if (hasUserOverriddenAudio) {
                        sessionPreferredAudioLanguage.orEmpty()
                    } else {
                        prefs.preferredAudioLanguage
                    }
                    if (effectivePreferredAudio.isNotBlank() &&
                        !effectivePreferredAudio.equals("auto", ignoreCase = true)
                    ) {
                        val matchedAudio = audioList.firstOrNull { track ->
                            PlaybackPreferenceResolver.matchesLanguageLabel(
                                track.languageCode,
                                effectivePreferredAudio,
                                isAudio = true,
                            ) || PlaybackPreferenceResolver.matchesLanguageLabel(
                                track.label,
                                effectivePreferredAudio,
                                isAudio = true,
                            ) || PlaybackPreferenceResolver.matchesLanguageLabel(
                                track.details,
                                effectivePreferredAudio,
                                isAudio = true,
                            )
                        }
                        if (matchedAudio != null && !matchedAudio.isSelected) {
                            val group = tracks.groups.getOrNull(matchedAudio.groupIndex)?.mediaTrackGroup
                            if (group != null) {
                                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                    .buildUpon()
                                    .setOverrideForType(
                                        TrackSelectionOverride(group, matchedAudio.trackIndex)
                                    )
                                    .build()
                            }
                        }
                    }
                }

                if (streamUrl != null &&
                    autoAppliedSubForUrl != streamUrl &&
                    !useExoFallbackSubtitle &&
                    embeddedSubList.isNotEmpty()
                ) {
                    autoAppliedSubForUrl = streamUrl
                    if (!hasUserOverriddenSubtitle &&
                        prefs.subtitleEnabled &&
                        activePayload.subtitles.isEmpty() &&
                        selectedSidecarSubIndex < 0 &&
                        selectedEmbeddedSubTrack == null
                    ) {
                        val matchedSub = embeddedSubList.firstOrNull { sub ->
                            PlaybackPreferenceResolver.matchesLanguageLabel(
                                sub.languageCode,
                                prefs.subtitleLanguage,
                                isAudio = false,
                            ) || PlaybackPreferenceResolver.matchesLanguageLabel(
                                sub.label,
                                prefs.subtitleLanguage,
                                isAudio = false,
                            )
                        } ?: embeddedSubList.firstOrNull()
                        if (matchedSub != null) {
                            selectedEmbeddedSubTrack = matchedSub.groupIndex to matchedSub.trackIndex
                        }
                    }
                }

                if (streamUrl != null &&
                    autoAppliedAbrForUrl != streamUrl &&
                    availableAbrHeights.size > 1
                ) {
                    autoAppliedAbrForUrl = streamUrl
                    val prefRes = prefs.preferredQuality.filter { it.isDigit() }.toIntOrNull()
                    if (!hasUserOverriddenQuality && prefRes != null) {
                        val bestAbrHeight = availableAbrHeights.minByOrNull { abs(it - prefRes) }
                        if (bestAbrHeight != null) {
                            isAutoQuality = false
                            selectedAbrHeight = bestAbrHeight
                            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                .buildUpon()
                                .setMaxVideoSize(Int.MAX_VALUE, bestAbrHeight)
                                .build()
                        }
                    }
                }

                val fmt = exoPlayer.videoFormat
                if (fmt != null && fmt.width > 0 && fmt.height > 0) {
                    videoWidth = fmt.width
                    videoHeight = fmt.height
                    videoFpsText = if (fmt.frameRate > 0f) "${fmt.frameRate.roundToInt()} fps" else ""
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (ClearKeyDrmHelper.isBehindLiveWindow(error)) {
                    playbackError = null
                    isBuffering = true
                    exoPlayer.seekToDefaultPosition()
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = true
                    return
                }
                val liveNow = latestStream?.isLive == true || exoPlayer.isCurrentMediaItemLive
                val httpStatus = ClearKeyDrmHelper.findHttpStatusCode(error)
                val friendlyMsg = ClearKeyDrmHelper.formatFriendlyPlaybackError(error, isLive = liveNow)
                val rawRedacted = ClearKeyDrmHelper.redactSensitiveInfo(error.localizedMessage ?: "Playback failed")
                val safeHost = latestStream?.url?.let(PlaybackHttpDiagnostics::extractSafeHost) ?: "unknown"
                val safeHeaderNames = PlaybackHttpDiagnostics.formatHeaderNames(latestStream?.headers.orEmpty())
                val elapsedMs = if (streamPreparedAtMs > 0L) {
                    (android.os.SystemClock.elapsedRealtime() - streamPreparedAtMs).coerceAtLeast(0L)
                } else {
                    -1L
                }
                viewModel.logPlaybackError(
                    "ExoPlayer error on stream[$currentStreamIndex] (http=${httpStatus ?: "n/a"}, host=$safeHost, elapsedMs=$elapsedMs, live=$liveNow, addonHeaderNames=[$safeHeaderNames]): $rawRedacted",
                    error,
                )
                failedStreamIndices.add(currentStreamIndex)
                val hardLiveHttpError = liveNow && httpStatus in setOf(401, 403, 451)
                val fallbackIdx = if (!hardLiveHttpError && failedStreamIndices.size <= 3) {
                    activePayload.streams.indices
                        .filter { it !in failedStreamIndices && !activePayload.streams[it].isEmbed }
                        .maxByOrNull { idx -> activePayload.streams[idx].resolution }
                } else {
                    null
                }
                if (fallbackIdx != null) {
                    val resumeAt = if (liveNow) 0L else exoPlayer.currentPosition.coerceAtLeast(0L)
                    if (resumeAt > 0L) pendingSeekMs = resumeAt
                    playbackError = null
                    isBuffering = true
                    currentStreamIndex = fallbackIdx
                } else {
                    isBuffering = false
                    playbackError = friendlyMsg
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            viewModel.saveProgress(activePayload, exoPlayer.currentPosition, exoPlayer.duration, isLive = latestIsLivePlayback)
            exoPlayer.removeListener(listener)
            mediaSession.release()
            exoPlayer.release()
            runCatching { activeDrmSessionManager?.release() }
            activeDrmSessionManager = null
        }
    }

    // High-responsiveness position ticker (150ms when subtitles or controls are active, 500ms otherwise)
    LaunchedEffect(isPlaying, isScrubbing, isHorizontalSeeking, sleepTimerOption, subtitleCues.isNotEmpty(), controlsVisible, isLivePlayback, hasNextEpisode) {
        var elapsedMs = 0L
        while (true) {
            if (!isScrubbing && !isHorizontalSeeking) {
                currentPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                bufferedPosMs = exoPlayer.bufferedPosition.coerceAtLeast(0L)
                durationMs = exoPlayer.duration.coerceAtLeast(0L)
                bufferedPercent = exoPlayer.bufferedPercentage
                val timelineLive = exoPlayer.isCurrentMediaItemLive
                isCurrentTimelineLive = timelineLive
                val timeline = exoPlayer.currentTimeline
                val defaultPosMs = if (!timeline.isEmpty && exoPlayer.currentMediaItemIndex in 0 until timeline.windowCount) {
                    timeline.getWindow(exoPlayer.currentMediaItemIndex, liveTimelineWindow).defaultPositionMs
                } else {
                    C.TIME_UNSET
                }
                liveWindowDefaultPosMs = defaultPosMs
                liveBehindEdgeMs = computeLiveBehindEdgeMs(
                    isLive = currentStream?.isLive == true || timelineLive,
                    windowDefaultPosMs = defaultPosMs,
                    currentPosMs = currentPosMs,
                    durationMs = durationMs,
                    currentLiveOffsetMs = exoPlayer.currentLiveOffset,
                    timeUnsetMs = C.TIME_UNSET,
                )
            }

            if (!isLivePlayback && hasNextEpisode && prefs.autoPlayNextEpisode && !nextEpisodeDismissed && durationMs > 30_000L) {
                val remSec = ((durationMs - currentPosMs) / 1000L).toInt()
                nextEpisodeCountdown = if (remSec in 1..12) remSec else 0
            } else {
                nextEpisodeCountdown = 0
            }

            val tickInterval = if (subtitleCues.isNotEmpty() || controlsVisible) 150L else 500L
            delay(tickInterval)
            elapsedMs += tickInterval

            if (elapsedMs >= 1000L) {
                val wholeSecs = (elapsedMs / 1000L).toInt()
                elapsedMs %= 1000L

                if (sleepTimerOption.minutes > 0 && sleepRemainingSeconds > 0 && isPlaying) {
                    sleepRemainingSeconds = (sleepRemainingSeconds - wholeSecs).coerceAtLeast(0)
                    if (sleepRemainingSeconds == 0) {
                        sleepTimerOption = SleepTimerOption.OFF
                        exoPlayer.pause()
                    }
                }
            }
        }
    }

    // Periodic watch-progress save every 5 seconds while playing (skipped for live streams)
    LaunchedEffect(isPlaying, activePayload, isLivePlayback) {
        if (isLivePlayback) return@LaunchedEffect
        while (isPlaying) {
            delay(5000L)
            viewModel.saveProgress(activePayload, exoPlayer.currentPosition, exoPlayer.duration, isLive = isLivePlayback)
        }
    }

    // Auto-hide controls after inactivity
    val anySheetOpen = showAudioSheet || showSubtitleSheet || showQualitySheet || showSpeedSheet || showMoreSheet || showCastDialog || showEpisodesPanel || activeTvOptionTab != null
    LaunchedEffect(controlsVisible, interactionNonce, isPlaying, anySheetOpen, isLocked, isScrubbing, prefs.controlsAutoHideMs) {
        if (controlsVisible && isPlaying && !anySheetOpen && !isLocked && !isScrubbing) {
            delay(prefs.controlsAutoHideMs.coerceIn(1500L, 10_000L))
            controlsVisible = false
        }
    }

    // Keep TV remote focus anchored and return to the exact circle box after closing a panel
    LaunchedEffect(isTv, controlsVisible, anySheetOpen, isLocked, showEpisodesPanel) {
        if (!isTv) return@LaunchedEffect
        if (controlsVisible && !anySheetOpen && !isLocked) {
            delay(40L)
            val returningFromEpisodes = wasEpisodesPanelOpen && !showEpisodesPanel
            wasEpisodesPanelOpen = false
            val targetRequester = when {
                returningFromEpisodes -> tvThirdBottomFocusRequester
                lastTvFocusTab == TvPlayerOptionTab.SUBTITLES -> tvSubtitleFocusRequester
                lastTvFocusTab == TvPlayerOptionTab.AUDIO -> tvAudioFocusRequester
                lastTvFocusTab == TvPlayerOptionTab.QUALITY -> tvQualityFocusRequester
                lastTvFocusTab == TvPlayerOptionTab.INFO -> tvInfoFocusRequester
                lastTvFocusTab == TvPlayerOptionTab.PLAYBACK -> tvPlaybackFocusRequester
                else -> playPauseFocusRequester
            }
            lastTvFocusTab = null
            runCatching { targetRequester.requestFocus() }
        } else if (showEpisodesPanel) {
            wasEpisodesPanelOpen = true
        } else if (!controlsVisible && !anySheetOpen) {
            runCatching { rootFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(showUnlockControls) {
        if (showUnlockControls) {
            delay(2800L)
            showUnlockControls = false
        }
    }

    LaunchedEffect(gestureHudLabel) {
        if (gestureHudLabel != null) {
            delay(1000L)
            gestureHudLabel = null
        }
    }

    LaunchedEffect(doubleTapFeedback) {
        if (doubleTapFeedback != null) {
            delay(750L)
            doubleTapFeedback = null
        }
    }

    LaunchedEffect(toastMessage) {
        if (toastMessage != null) {
            delay(1600L)
            toastMessage = null
        }
    }

    // Build real available QualityOption list
    val qualityOptions = remember(activePayload.streams, availableAbrHeights) {
        buildList {
            if (activePayload.streams.isNotEmpty()) {
                add(
                    QualityOption(
                        id = "auto",
                        label = "Auto",
                        sublabel = "Best available adaptive quality",
                        isAuto = true,
                        streamIndex = 0,
                    )
                )
            }
            activePayload.streams.forEachIndexed { idx, stream ->
                val sizeMb = if (stream.sizeBytes > 0L) "${stream.sizeBytes / (1024 * 1024)} MB" else null
                val sub = listOfNotNull(
                    stream.format.takeIf { it.isNotBlank() },
                    stream.codec.takeIf { it.isNotBlank() },
                    sizeMb,
                    stream.providerName.takeIf { it.isNotBlank() },
                ).joinToString(" • ")
                add(
                    QualityOption(
                        id = "stream_${idx}_${stream.id}",
                        label = stream.qualityLabel,
                        sublabel = sub,
                        isAuto = false,
                        streamIndex = idx,
                        groupName = stream.providerName.ifBlank { "Streams" },
                    )
                )
            }
            // If current HLS/DASH stream exposes extra ABR heights not already in discrete list
            if (availableAbrHeights.size > 1) {
                availableAbrHeights.forEach { h ->
                    val label = "${h}p"
                    if (none { !it.isAuto && it.label.equals(label, ignoreCase = true) && it.streamIndex == currentStreamIndex }) {
                        add(
                            QualityOption(
                                id = "abr_$h",
                                label = "$label (Adaptive)",
                                sublabel = "Stream track variant",
                                isAuto = false,
                                streamIndex = currentStreamIndex,
                                abrMaxHeight = h,
                            )
                        )
                    }
                }
            }
        }
    }

    val selectedQualityId = when {
        isAutoQuality -> "auto"
        selectedAbrHeight != null -> "abr_${selectedAbrHeight}"
        else -> "stream_${currentStreamIndex}_${currentStream?.id.orEmpty()}"
    }

    val activeQualityBadge = when {
        isAutoQuality && videoHeight > 0 -> "Auto (${videoHeight}p)"
        isAutoQuality -> "Auto"
        selectedAbrHeight != null -> "${selectedAbrHeight}p"
        else -> currentStream?.qualityLabel.orEmpty()
    }

    // Active subtitle text (sidecar SRT/VTT with live delay)
    val activeSubtitleText by remember(subtitleCues, currentPosMs, subtitleDelayMs, activeSidecarTrack, selectedSidecarSubIndex, selectedEmbeddedSubTrack, useExoFallbackSubtitle) {
        derivedStateOf {
            if (selectedSidecarSubIndex < 0 || selectedEmbeddedSubTrack != null || useExoFallbackSubtitle) {
                ""
            } else {
                val trackDelay = activeSidecarTrack?.delayMs?.toLong() ?: 0L
                val effectiveTime = (currentPosMs + trackDelay + subtitleDelayMs).coerceAtLeast(0L)
                SubtitleParser.findActiveText(subtitleCues, effectiveTime)
            }
        }
    }

    // Active Skip Segment: prefer addon timings (per-stream -> provider/meta), fall back to IntroDB if absent
    val addonSkipSegments = remember(currentStream?.skipSegments, activePayload.skipSegments) {
        SkipSegmentParser.mergePreferringPrimary(
            primary = currentStream?.skipSegments.orEmpty(),
            fallback = activePayload.skipSegments,
        )
    }

    LaunchedEffect(
        activePayload.subjectId,
        activePayload.sourceItemId,
        activePayload.season,
        activePayload.episode,
        addonSkipSegments,
    ) {
        viewModel.loadIntroDbFallbackIfNeeded(
            payload = activePayload,
            hasAddonSegments = addonSkipSegments.isNotEmpty(),
        )
    }

    val effectiveSkipSegments = remember(addonSkipSegments, introDbSkipSegments) {
        if (addonSkipSegments.isNotEmpty()) addonSkipSegments else introDbSkipSegments
    }

    var skippedSegmentKeys by remember(
        activePayload.subjectId,
        activePayload.season,
        activePayload.episode,
        currentStreamIndex,
    ) {
        mutableStateOf<Set<String>>(emptySet())
    }

    LaunchedEffect(currentPosMs, effectiveSkipSegments) {
        if (skippedSegmentKeys.isNotEmpty()) {
            val stillInRange = skippedSegmentKeys.filter { key ->
                val seg = effectiveSkipSegments.firstOrNull { "${it.type}_${it.startMs}_${it.endMs}" == key }
                seg != null && currentPosMs >= seg.startMs && currentPosMs < seg.endMs
            }.toSet()
            if (stillInRange.size != skippedSegmentKeys.size) {
                skippedSegmentKeys = stillInRange
            }
        }
    }

    val activeSkipSegment by remember(effectiveSkipSegments, currentPosMs, durationMs, skippedSegmentKeys) {
        derivedStateOf {
            effectiveSkipSegments.firstOrNull { seg ->
                val key = "${seg.type}_${seg.startMs}_${seg.endMs}"
                if (key in skippedSegmentKeys) return@firstOrNull false
                if (seg.endMs == Long.MAX_VALUE) {
                    durationMs > seg.startMs && currentPosMs in seg.startMs until durationMs
                } else {
                    val clampedEnd = if (durationMs > 0L) seg.endMs.coerceAtMost(durationMs) else seg.endMs
                    clampedEnd > seg.startMs && currentPosMs in seg.startMs until clampedEnd
                }
            }
        }
    }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    var volumeAccumulator by remember { mutableFloatStateOf(0f) }
    val gestureScope = rememberCoroutineScope()
    var speedBeforeHold2x by remember { mutableFloatStateOf(playbackSpeed) }
    var suppressNextTap by remember { mutableStateOf(false) }

    DisposableEffect(exoPlayer) {
        onDispose {
            if (isHolding2x) {
                exoPlayer.setPlaybackSpeed(speedBeforeHold2x)
            }
        }
    }

    LaunchedEffect(isPlaybackBlocked) {
        if (isPlaybackBlocked && isHolding2x) {
            isHolding2x = false
            exoPlayer.setPlaybackSpeed(speedBeforeHold2x)
        }
    }

    val triggerSeekBy: (Boolean) -> Unit = { isBackward ->
        val current = exoPlayer.currentPosition.coerceAtLeast(0L)
        val maxDur = durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
        val target = if (isBackward) {
            (current - seekStepMs).coerceAtLeast(0L)
        } else {
            (current + seekStepMs).coerceAtMost(maxDur)
        }
        exoPlayer.seekTo(target)
        currentPosMs = target
        val prev = doubleTapFeedback
        val stepSec = prefs.seekStepSeconds.coerceIn(5, 60)
        val nextSec = if (prev != null && prev.first == isBackward) prev.second + stepSec else stepSec
        doubleTapFeedback = isBackward to nextSec
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clipToBounds()
            .focusRequester(rootFocusRequester)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val code = ev.nativeKeyEvent.keyCode
                // Let system handle Back, Volume, Home, Power
                if (code == AndroidKeyEvent.KEYCODE_BACK ||
                    code == AndroidKeyEvent.KEYCODE_VOLUME_UP ||
                    code == AndroidKeyEvent.KEYCODE_VOLUME_DOWN ||
                    code == AndroidKeyEvent.KEYCODE_VOLUME_MUTE ||
                    code == AndroidKeyEvent.KEYCODE_HOME ||
                    code == AndroidKeyEvent.KEYCODE_POWER
                ) {
                    return@onPreviewKeyEvent false
                }
                if (code == AndroidKeyEvent.KEYCODE_MENU ||
                    code == AndroidKeyEvent.KEYCODE_SETTINGS ||
                    code == AndroidKeyEvent.KEYCODE_BOOKMARK ||
                    code == AndroidKeyEvent.KEYCODE_INFO
                ) {
                    if (!isLocked && !anySheetOpen) {
                        controlsVisible = true
                        interactionNonce += 1
                        if (isTv) {
                            activeTvOptionTab = if (code == AndroidKeyEvent.KEYCODE_INFO) {
                                TvPlayerOptionTab.INFO
                            } else {
                                TvPlayerOptionTab.PLAYBACK
                            }
                        } else {
                            showMoreSheet = true
                        }
                    }
                    return@onPreviewKeyEvent true
                }
                if (code == AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE ||
                    code == AndroidKeyEvent.KEYCODE_MEDIA_PLAY ||
                    code == AndroidKeyEvent.KEYCODE_MEDIA_PAUSE
                ) {
                    if (!isPlaybackBlocked) {
                        when (code) {
                            AndroidKeyEvent.KEYCODE_MEDIA_PLAY -> exoPlayer.play()
                            AndroidKeyEvent.KEYCODE_MEDIA_PAUSE -> exoPlayer.pause()
                            else -> if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                        }
                        controlsVisible = true
                        interactionNonce += 1
                    }
                    return@onPreviewKeyEvent true
                }
                val isSeekBackKey = code == AndroidKeyEvent.KEYCODE_MEDIA_REWIND ||
                    code == AndroidKeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD ||
                    code == AndroidKeyEvent.KEYCODE_MEDIA_STEP_BACKWARD
                val isSeekForwardKey = code == AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD ||
                    code == AndroidKeyEvent.KEYCODE_MEDIA_SKIP_FORWARD ||
                    code == AndroidKeyEvent.KEYCODE_MEDIA_STEP_FORWARD
                if (isSeekBackKey || isSeekForwardKey) {
                    if (!isLocked && !isPlaybackBlocked && !anySheetOpen) {
                        triggerSeekBy(isSeekBackKey)
                        if (controlsVisible) interactionNonce += 1
                    }
                    return@onPreviewKeyEvent true
                }
                if ((code == AndroidKeyEvent.KEYCODE_DPAD_LEFT || code == AndroidKeyEvent.KEYCODE_DPAD_RIGHT) &&
                    !controlsVisible && !isLocked && !isPlaybackBlocked && !anySheetOpen
                ) {
                    triggerSeekBy(code == AndroidKeyEvent.KEYCODE_DPAD_LEFT)
                    return@onPreviewKeyEvent true
                }
                if (!controlsVisible && !isLocked && !anySheetOpen) {
                    controlsVisible = true
                    interactionNonce += 1
                    return@onPreviewKeyEvent true
                }
                if (controlsVisible) {
                    interactionNonce += 1
                }
                false
            }
            .onSizeChanged { containerWidthPx = it.width.coerceAtLeast(1) }
            .pointerInput(isLocked, showEpisodesPanel, durationMs, prefs.seekStepSeconds) {
                detectTapGestures(
                    onTap = {
                        if (suppressNextTap) {
                            suppressNextTap = false
                            return@detectTapGestures
                        }
                        if (showEpisodesPanel) return@detectTapGestures
                        if (isLocked) {
                            showUnlockControls = !showUnlockControls
                        } else {
                            controlsVisible = !controlsVisible
                        }
                    },
                    onDoubleTap = { offset ->
                        if (isLocked || showEpisodesPanel) return@detectTapGestures
                        triggerSeekBy(offset.x < containerWidthPx / 2f)
                    },
                )
            }
            .pointerInput(
                isLocked,
                showEpisodesPanel,
                durationMs,
                prefs.volumeGestureEnabled,
                prefs.brightnessGestureEnabled,
                prefs.holdTo2xEnabled,
                isPlaybackBlocked,
                inPipMode,
            ) {
                if (isLocked || showEpisodesPanel) return@pointerInput
                val touchSlop = viewConfig.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var totalDx = 0f
                    var totalDy = 0f
                    var axisLocked = 0 // 0 = undecided, 1 = horizontal, 2 = vertical
                    var seekStartMs = 0L
                    var seekOffsetMs = 0L
                    var activeHold2x = false
                    val isLeftSide = down.position.x < containerWidthPx / 2f
                    val verticalGestureAllowed = if (isLeftSide) {
                        prefs.brightnessGestureEnabled
                    } else {
                        prefs.volumeGestureEnabled
                    }

                    val holdJob = if (!isPlaybackBlocked && !inPipMode && prefs.holdTo2xEnabled) {
                        gestureScope.launch {
                            delay(viewConfig.longPressTimeoutMillis.coerceAtMost(400L))
                            if (axisLocked == 0 && !isLocked && !isPlaybackBlocked && exoPlayer.isPlaying) {
                                activeHold2x = true
                                suppressNextTap = true
                                speedBeforeHold2x = playbackSpeed
                                isHolding2x = true
                                exoPlayer.setPlaybackSpeed(2.0f)
                            }
                        }
                    } else {
                        null
                    }

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                holdJob?.cancel()
                                if (activeHold2x) {
                                    change.consume()
                                    isHolding2x = false
                                    exoPlayer.setPlaybackSpeed(speedBeforeHold2x)
                                    activeHold2x = false
                                } else if (axisLocked == 1 && durationMs > 0L) {
                                    exoPlayer.seekTo(scrubPosMs)
                                    currentPosMs = scrubPosMs
                                }
                                isHorizontalSeeking = false
                                volumeAccumulator = 0f
                                break
                            }

                            if (activeHold2x) {
                                change.consume()
                                continue
                            }

                            val delta = change.positionChange()
                            if (axisLocked == 0) {
                                totalDx += delta.x
                                totalDy += delta.y
                                if (abs(totalDx) > touchSlop || abs(totalDy) > touchSlop) {
                                    holdJob?.cancel()
                                    if (abs(totalDx) > abs(totalDy)) {
                                        axisLocked = 1
                                        isHorizontalSeeking = true
                                        seekStartMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                                        seekOffsetMs = 0L
                                        horizontalSeekOffsetMs = 0L
                                    } else if (verticalGestureAllowed) {
                                        axisLocked = 2
                                        volumeAccumulator = 0f
                                    }
                                }
                            }

                            when (axisLocked) {
                                1 -> {
                                    change.consume()
                                    if (durationMs > 0L) {
                                        val sweepRangeMs = durationMs.coerceAtMost(150_000L).toFloat()
                                        val deltaMs = ((delta.x / containerWidthPx.toFloat()) * sweepRangeMs).toLong()
                                        seekOffsetMs += deltaMs
                                        horizontalSeekOffsetMs = seekOffsetMs
                                        scrubPosMs = (seekStartMs + seekOffsetMs).coerceIn(0L, durationMs)
                                    }
                                }
                                2 -> {
                                    if (!verticalGestureAllowed) continue
                                    change.consume()
                                    val fracDelta = -delta.y / 540f
                                    if (isLeftSide && activity != null) {
                                        val lp = activity.window.attributes
                                        val currentB = if (lp.screenBrightness < 0f) {
                                            readSystemBrightness(context)
                                        } else {
                                            lp.screenBrightness
                                        }
                                        val nextB = (currentB + fracDelta).coerceIn(0.02f, 1.0f)
                                        lp.screenBrightness = nextB
                                        activity.window.attributes = lp
                                        gestureHudIsBrightness = true
                                        gestureHudFraction = nextB
                                        gestureHudLabel = "${(nextB * 100).roundToInt()}%"
                                    } else if (!isLeftSide) {
                                        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                        volumeAccumulator += fracDelta * maxVol
                                        val step = volumeAccumulator.toInt()
                                        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                        if (step != 0) {
                                            volumeAccumulator -= step
                                            val nextVol = (curVol + step).coerceIn(0, maxVol)
                                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
                                            val frac = nextVol.toFloat() / maxVol.toFloat()
                                            gestureHudIsBrightness = false
                                            gestureHudFraction = frac
                                            gestureHudLabel = "${(frac * 100).roundToInt()}%"
                                        } else if (gestureHudLabel == null) {
                                            val frac = curVol.toFloat() / maxVol.toFloat()
                                            gestureHudIsBrightness = false
                                            gestureHudFraction = frac
                                            gestureHudLabel = "${(frac * 100).roundToInt()}%"
                                        }
                                    }
                                }
                            }
                        }
                    } finally {
                        holdJob?.cancel()
                        if (activeHold2x) {
                            isHolding2x = false
                            exoPlayer.setPlaybackSpeed(speedBeforeHold2x)
                        }
                    }
                }
            },
    ) {
        // Video Surface
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    setKeepContentOnPlayerReset(true)
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            update = { view ->
                view.keepScreenOn = shouldKeepScreenOn
                view.resizeMode = aspectMode.resizeMode
                view.subtitleView?.apply {
                    setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, subtitleFontSizeSp)
                    val bgColor = when (subtitleBgStyle) {
                        SubtitleBackgroundStyle.NONE -> android.graphics.Color.TRANSPARENT
                        SubtitleBackgroundStyle.TRANSLUCENT -> android.graphics.Color.argb(145, 0, 0, 0)
                        SubtitleBackgroundStyle.SOLID -> android.graphics.Color.argb(220, 0, 0, 0)
                    }
                    val txtColor = when (subtitleColorPreset) {
                        SubtitleColorPreset.WHITE -> android.graphics.Color.WHITE
                        SubtitleColorPreset.WARM_YELLOW -> android.graphics.Color.rgb(255, 224, 130)
                        SubtitleColorPreset.CYAN -> android.graphics.Color.rgb(178, 235, 242)
                    }
                    setStyle(
                        CaptionStyleCompat(
                            txtColor,
                            bgColor,
                            android.graphics.Color.TRANSPARENT,
                            CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
                            android.graphics.Color.BLACK,
                            null,
                        )
                    )
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = aspectMode.extraScale
                    scaleY = aspectMode.extraScale
                },
        )

        // Scaled UI Overlay Layer
        CompositionLocalProvider(LocalPlayerUiScale provides playerUiScale) {
        Box(modifier = Modifier.fillMaxSize()) {

        // Synced SRT / VTT Subtitle Overlay (no ExoPlayer reload when toggling or shifting delay)
        if (!inPipMode && !showEpisodesPanel && (activeTvOptionTab == null || activeTvOptionTab == TvPlayerOptionTab.SUBTITLES)) {
            val subtitlePreviewPad = if (isTv && activeTvOptionTab == TvPlayerOptionTab.SUBTITLES) {
                Modifier.padding(end = 360.dp)
            } else {
                Modifier
            }
            SyncedSubtitleOverlay(
                text = activeSubtitleText,
                fontSizeSp = subtitleFontSizeSp,
                backgroundStyle = subtitleBgStyle,
                textColor = subtitleColorPreset.color,
                controlsVisible = controlsVisible && !isLocked && activeTvOptionTab == null,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .then(subtitlePreviewPad),
            )
        }

        // Loading / Buffering indicator (hidden while mobile center controls show it in-place)
        val showCenterLoading = (isBuffering || isSwitchingEpisode || isSwitchingDub) && playbackError == null
        if (showCenterLoading && (!controlsVisible || isLocked || isTv)) {
            ApertureLoadingIndicator(
                size = (60f * playerUiScaleFactor).dp,
                contained = true,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        // Error / Safety Block overlay
        if (playbackError != null) {
            LiquidGlassSurface(
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = if (isPlaybackBlocked) "Content Blocked" else "Playback Error",
                        style = MaterialTheme.typography.titleLarge,
                        color = ApertureColors.TextPrimary,
                    )
                    Text(
                        text = playbackError.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ApertureColors.TextSecondary,
                    )
                    if (isPlaybackBlocked) {
                        Button(
                            onClick = onBack,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color.Black,
                            ),
                        ) {
                            Text("Go Back")
                        }
                    } else {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(
                                onClick = {
                                    playbackError = null
                                    if (isLivePlayback) {
                                        exoPlayer.seekToDefaultPosition()
                                    }
                                    exoPlayer.prepare()
                                    exoPlayer.playWhenReady = true
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color.Black,
                                ),
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Retry")
                            }
                            if (activePayload.streams.size > 1 || isSeries) {
                                Button(
                                    onClick = {
                                        if (activePayload.streams.size > 1) {
                                            showQualitySheet = true
                                        } else {
                                            showEpisodesPanel = true
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.White.copy(alpha = 0.2f),
                                        contentColor = Color.White,
                                    ),
                                ) {
                                    Text(if (isLivePlayback) "Switch Channel" else "Try Another")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Gesture Feedback Overlays
        if (!inPipMode && !isLocked) {
            GestureFeedbackOverlays(
                doubleTapState = doubleTapFeedback,
                isHorizontalSeeking = isHorizontalSeeking,
                scrubPosMs = scrubPosMs,
                horizontalSeekOffsetMs = horizontalSeekOffsetMs,
                durationMs = durationMs,
                gestureHudLabel = gestureHudLabel,
                gestureHudFraction = gestureHudFraction,
                gestureHudIsBrightness = gestureHudIsBrightness,
                toastMessage = toastMessage,
            )
        }

        // Hold-to-2x Speed Floating Indicator
        AnimatedVisibility(
            visible = isHolding2x && !inPipMode && !isLocked,
            enter = fadeIn(animationSpec = tween(120)),
            exit = fadeOut(animationSpec = tween(150)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = (18f * playerUiScaleFactor).dp),
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.72f),
                border = BorderStroke(0.75.dp, ApertureColors.GlassBorder),
            ) {
                Row(
                    modifier = Modifier.padding(
                        horizontal = (14f * playerUiScaleFactor).dp,
                        vertical = (7f * playerUiScaleFactor).dp,
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((6f * playerUiScaleFactor).dp),
                ) {
                    Text(
                        text = "2× Speed",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = (14f * playerUiScaleFactor).sp,
                            lineHeight = (18f * playerUiScaleFactor).sp,
                        ),
                        color = Color.White,
                    )
                    Icon(
                        imageVector = Icons.Rounded.FastForward,
                        contentDescription = "Playing at 2x speed",
                        tint = Color.White,
                        modifier = Modifier.size((16f * playerUiScaleFactor).dp),
                    )
                }
            }
        }

        // Skip Intro / Recap / Outro / Credits Pill (from addons or IntroDB fallback)
        if (!inPipMode && !isLocked && !showEpisodesPanel && activeTvOptionTab == null && nextEpisodeCountdown == 0) {
            SkipSegmentOverlay(
                segment = activeSkipSegment,
                controlsVisible = controlsVisible,
                onSkip = { seg ->
                    val rawTarget = if (seg.endMs == Long.MAX_VALUE) {
                        durationMs.coerceAtLeast(seg.startMs)
                    } else {
                        seg.endMs
                    }
                    val targetMs = if (durationMs > 0L) rawTarget.coerceIn(0L, durationMs) else rawTarget
                    skippedSegmentKeys = skippedSegmentKeys + "${seg.type}_${seg.startMs}_${seg.endMs}"
                    exoPlayer.seekTo(targetMs)
                    currentPosMs = targetMs
                    val suffix = seg.label.removePrefix("Skip ").trim().ifBlank {
                        seg.type.name.lowercase().replaceFirstChar { it.uppercase() }
                    }
                    toastMessage = "Skipped $suffix"
                },
                modifier = Modifier.align(Alignment.BottomEnd),
            )
        }

        // Next Episode Countdown Card
        if (nextEpisodeCountdown > 0 && nextEpisodeTarget != null && !inPipMode && !isLocked && !showEpisodesPanel && activeTvOptionTab == null) {
            val (nextS, nextE) = nextEpisodeTarget
            val nextTitle = episodeMetadataBySeason[nextS]?.get(nextE)?.title?.takeIf { it.isNotBlank() }
                ?: if (nextS == activePayload.season) activePayload.episodeTitles[nextE] else null
            NextEpisodeCountdownCard(
                nextEpisodeNumber = nextE,
                nextEpisodeTitle = nextTitle,
                countdownSeconds = nextEpisodeCountdown,
                controlsVisible = controlsVisible,
                onCancel = { nextEpisodeDismissed = true },
                onPlayNext = { triggerEpisodeSwitch(nextE, nextS) },
                modifier = Modifier.align(Alignment.BottomEnd),
            )
        }

        // Screen Lock Overlay (keeps read-only seekbar & loaded progress visible)
        if (!inPipMode) {
            ScreenLockOverlay(
                isLocked = isLocked,
                showUnlockControls = showUnlockControls,
                onUnlock = {
                    isLocked = false
                    showUnlockControls = false
                    controlsVisible = true
                },
                onTapLockBadge = {
                    showUnlockControls = !showUnlockControls
                },
                currentPosMs = currentPosMs,
                bufferedPosMs = bufferedPosMs,
                durationMs = durationMs,
                isLive = isLivePlayback,
                isPlaying = isPlaying,
            )
        }

        // Main Player Controls (TV: zero top buttons + 3+3 circle glow boxes; Mobile: unchanged)
        val activeAudioLabel = availableAudioTracks.firstOrNull { it.isSelected }?.label.orEmpty()
        val currentEpisodeTitle = if (isSeries) {
            episodeMetadataBySeason[activePayload.season]
                ?.get(activePayload.episode)
                ?.title
                ?.takeIf { it.isNotBlank() }
                ?: activePayload.episodeTitles[activePayload.episode]?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        val episodeTag = if (isSeries) {
            val base = "S${activePayload.season} • E${activePayload.episode}"
            if (currentEpisodeTitle != null) "$base • $currentEpisodeTitle" else base
        } else {
            ""
        }
        val subInfo = buildList {
            if (episodeTag.isNotBlank()) add(episodeTag)
            if (videoWidth > 0 && videoHeight > 0) {
                add("${videoHeight}p")
            } else {
                currentStream?.qualityLabel?.let { add(it) }
            }
            if (sleepRemainingSeconds > 0) {
                val mins = (sleepRemainingSeconds + 59) / 60
                add("Sleep ${mins}m")
            } else if (sleepTimerOption == SleepTimerOption.END_OF_EPISODE) {
                add("Sleep at end")
            }
        }.joinToString("  •  ")

        val displayedLiveBehindMs = if (isScrubbing || isHorizontalSeeking) {
            computeLiveBehindEdgeMs(
                isLive = isLivePlayback,
                windowDefaultPosMs = liveWindowDefaultPosMs,
                currentPosMs = scrubPosMs,
                durationMs = durationMs,
                currentLiveOffsetMs = C.TIME_UNSET,
                timeUnsetMs = C.TIME_UNSET,
            )
        } else {
            liveBehindEdgeMs
        }

        val handleRewind: () -> Unit = {
            val target = (exoPlayer.currentPosition - seekStepMs).coerceAtLeast(0L)
            exoPlayer.seekTo(target)
            currentPosMs = target
            liveBehindEdgeMs = computeLiveBehindEdgeMs(
                isLive = isLivePlayback,
                windowDefaultPosMs = liveWindowDefaultPosMs,
                currentPosMs = target,
                durationMs = durationMs,
                currentLiveOffsetMs = exoPlayer.currentLiveOffset,
                timeUnsetMs = C.TIME_UNSET,
            )
        }
        val handleForward: () -> Unit = {
            val maxDur = durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
            val target = (exoPlayer.currentPosition + seekStepMs).coerceAtMost(maxDur)
            exoPlayer.seekTo(target)
            currentPosMs = target
            liveBehindEdgeMs = computeLiveBehindEdgeMs(
                isLive = isLivePlayback,
                windowDefaultPosMs = liveWindowDefaultPosMs,
                currentPosMs = target,
                durationMs = durationMs,
                currentLiveOffsetMs = exoPlayer.currentLiveOffset,
                timeUnsetMs = C.TIME_UNSET,
            )
        }
        val handlePlayPause: () -> Unit = {
            if (!isPlaybackBlocked) {
                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
            }
        }

        AnimatedVisibility(
            visible = controlsVisible && !isLocked && !inPipMode && !showEpisodesPanel && activeTvOptionTab == null,
            enter = fadeIn(animationSpec = tween(180)),
            exit = fadeOut(animationSpec = tween(220)),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (isTv) {
                val activeSubtitleActive = selectedSidecarSubIndex >= 0 || selectedEmbeddedSubTrack != null
                val subtitleSummary = when {
                    selectedEmbeddedSubTrack != null -> availableEmbeddedSubs
                        .firstOrNull { (it.groupIndex to it.trackIndex) == selectedEmbeddedSubTrack }?.label ?: "On"
                    selectedSidecarSubIndex >= 0 -> activePayload.subtitles
                        .getOrNull(selectedSidecarSubIndex)?.languageName ?: "On"
                    else -> "Off"
                }
                val audioSummary = activeAudioLabel.ifBlank {
                    activePayload.dubs.firstOrNull { it.subjectId == activePayload.subjectId }?.languageName ?: "Default"
                }
                val infoSummary = buildList {
                    if (videoHeight > 0) add("${videoHeight}p")
                    currentStream?.format?.takeIf { it.isNotBlank() }?.let { add(it) }
                    if (bufferedPercent > 0) add("$bufferedPercent% buf")
                }.joinToString(" · ").ifBlank { "Stream details" }
                val playbackSummary = buildList {
                    if (!isLivePlayback) add(formatSpeedLabel(playbackSpeed))
                    add(aspectMode.label)
                    if (sleepRemainingSeconds > 0) add("${(sleepRemainingSeconds + 59) / 60}m sleep")
                }.joinToString(" · ")
                val episodesOrAspectSummary = if (isSeries) {
                    "S${activePayload.season} E${activePayload.episode}"
                } else {
                    aspectMode.label
                }
                val displayedPos = if (isScrubbing || isHorizontalSeeking) scrubPosMs else currentPosMs

                Box(modifier = Modifier.fillMaxSize()) {
                    TvPlayerTopHeader(
                        title = activePayload.title,
                        subtitleInfo = subInfo,
                        isLive = isLivePlayback,
                        remainingMs = (durationMs - displayedPos).coerceAtLeast(0L),
                        playbackSpeed = playbackSpeed,
                        modifier = Modifier.align(Alignment.TopCenter),
                    )

                    TvPlayerBottomDock(
                        isPlaying = isPlaying,
                        displayPosMs = displayedPos,
                        bufferedPosMs = bufferedPosMs,
                        durationMs = durationMs,
                        showRemainingTime = showRemainingTime,
                        isScrubbing = isScrubbing,
                        isLive = isLivePlayback,
                        liveBehindEdgeMs = displayedLiveBehindMs,
                        seekStepMs = seekStepMs,
                        subtitleActive = activeSubtitleActive,
                        subtitleSummary = subtitleSummary,
                        audioSummary = audioSummary,
                        qualitySummary = activeQualityBadge.ifBlank { "Auto" },
                        infoSummary = infoSummary,
                        playbackSummary = playbackSummary,
                        episodesOrAspectSummary = episodesOrAspectSummary,
                        isSeries = isSeries,
                        hasSwitchableStreams = activePayload.streams.size > 1,
                        aspectActive = aspectMode != PlayerAspectMode.FIT,
                        playbackModified = kotlin.math.abs(playbackSpeed - 1.0f) > 0.01f ||
                            aspectMode != PlayerAspectMode.FIT ||
                            sleepTimerOption != SleepTimerOption.OFF,
                        activeOptionTab = activeTvOptionTab,
                        episodesPanelOpen = showEpisodesPanel,
                        skipSegments = effectiveSkipSegments,
                        playPauseFocusRequester = playPauseFocusRequester,
                        seekBarFocusRequester = tvSeekBarFocusRequester,
                        subtitleFocusRequester = tvSubtitleFocusRequester,
                        audioFocusRequester = tvAudioFocusRequester,
                        qualityFocusRequester = tvQualityFocusRequester,
                        infoFocusRequester = tvInfoFocusRequester,
                        playbackFocusRequester = tvPlaybackFocusRequester,
                        thirdBottomFocusRequester = tvThirdBottomFocusRequester,
                        onUserInteraction = { interactionNonce += 1 },
                        onToggleRemainingTime = { showRemainingTime = !showRemainingTime },
                        onSeekToLiveEdge = {
                            exoPlayer.seekToDefaultPosition()
                            exoPlayer.playWhenReady = true
                            liveBehindEdgeMs = 0L
                        },
                        onSeekBy = { deltaMs ->
                            val maxDur = durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
                            val target = (exoPlayer.currentPosition.coerceAtLeast(0L) + deltaMs).coerceIn(0L, maxDur)
                            exoPlayer.seekTo(target)
                            currentPosMs = target
                            liveBehindEdgeMs = computeLiveBehindEdgeMs(
                                isLive = isLivePlayback,
                                windowDefaultPosMs = liveWindowDefaultPosMs,
                                currentPosMs = target,
                                durationMs = durationMs,
                                currentLiveOffsetMs = exoPlayer.currentLiveOffset,
                                timeUnsetMs = C.TIME_UNSET,
                            )
                            interactionNonce += 1
                        },
                        onPlayPause = handlePlayPause,
                        onOpenTab = { tab ->
                            lastTvFocusTab = tab
                            activeTvOptionTab = tab
                            interactionNonce += 1
                        },
                        onOpenEpisodes = {
                            if (isSeries) {
                                wasEpisodesPanelOpen = true
                                showEpisodesPanel = true
                            } else {
                                hasUserOverriddenAspect = true
                                val entries = PlayerAspectMode.entries
                                val next = entries[(aspectMode.ordinal + 1) % entries.size]
                                aspectMode = next
                                toastMessage = "Aspect: ${next.label}"
                            }
                            interactionNonce += 1
                        },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.72f),
                            0.25f to Color.Black.copy(alpha = 0.16f),
                            0.72f to Color.Black.copy(alpha = 0.16f),
                            1.0f to Color.Black.copy(alpha = 0.82f),
                        )
                    ),
            ) {
                PlayerTopBar(
                    title = activePayload.title,
                    subtitleInfo = subInfo,
                    qualityLabel = activeQualityBadge,
                    subtitleActive = selectedSidecarSubIndex >= 0 || selectedEmbeddedSubTrack != null,
                    onBack = {
                        viewModel.saveProgress(activePayload, exoPlayer.currentPosition, exoPlayer.duration, isLive = isLivePlayback)
                        onBack()
                    },
                    onAudioClick = { showAudioSheet = true },
                    onSubtitleClick = { showSubtitleSheet = true },
                    onQualityClick = { showQualitySheet = true },
                    onMoreClick = { showMoreSheet = true },
                    isCasting = castController.isActive,
                    onCastClick = if (!isTv) ({ showCastDialog = true }) else null,
                    modifier = Modifier.align(Alignment.TopCenter),
                )

                PlayerCenterControls(
                    isPlaying = isPlaying,
                    isBuffering = showCenterLoading,
                    isSeries = isSeries,
                    hasPrevEpisode = hasPrevEpisode,
                    hasNextEpisode = hasNextEpisode,
                    onPrevEpisode = {
                        prevEpisodeTarget?.let { (prevS, prevE) -> triggerEpisodeSwitch(prevE, prevS) }
                    },
                    onRewind10 = handleRewind,
                    onPlayPause = handlePlayPause,
                    onForward10 = handleForward,
                    onNextEpisode = {
                        nextEpisodeTarget?.let { (nextS, nextE) -> triggerEpisodeSwitch(nextE, nextS) }
                    },
                    seekStepSeconds = (seekStepMs / 1000L).toInt(),
                    playPauseFocusRequester = playPauseFocusRequester,
                    modifier = Modifier.align(Alignment.Center),
                )

                PlayerBottomBar(
                    displayPosMs = if (isScrubbing || isHorizontalSeeking) scrubPosMs else currentPosMs,
                    bufferedPosMs = bufferedPosMs,
                    durationMs = durationMs,
                    showRemainingTime = showRemainingTime,
                    isScrubbing = isScrubbing,
                    playbackSpeed = playbackSpeed,
                    aspectMode = aspectMode,
                    pipSupported = pipSupported,
                    isPlaying = isPlaying,
                    isSeries = isSeries,
                    episodesPanelOpen = showEpisodesPanel,
                    isLive = isLivePlayback,
                    liveBehindEdgeMs = displayedLiveBehindMs,
                    onSeekToLiveEdge = {
                        exoPlayer.seekToDefaultPosition()
                        exoPlayer.playWhenReady = true
                        liveBehindEdgeMs = 0L
                    },
                    hasSwitchableStreams = activePayload.streams.size > 1,
                    onOpenStreamsClick = {
                        showQualitySheet = true
                    },
                    onEpisodesClick = {
                        showEpisodesPanel = true
                    },
                    onToggleRemainingTime = { showRemainingTime = !showRemainingTime },
                    onScrubStartOrChange = { fraction ->
                        isScrubbing = true
                        scrubPosMs = (fraction * durationMs).toLong().coerceIn(0L, durationMs.coerceAtLeast(0L))
                    },
                    onScrubFinish = {
                        exoPlayer.seekTo(scrubPosMs)
                        currentPosMs = scrubPosMs
                        liveBehindEdgeMs = computeLiveBehindEdgeMs(
                            isLive = isLivePlayback,
                            windowDefaultPosMs = liveWindowDefaultPosMs,
                            currentPosMs = scrubPosMs,
                            durationMs = durationMs,
                            currentLiveOffsetMs = exoPlayer.currentLiveOffset,
                            timeUnsetMs = C.TIME_UNSET,
                        )
                        isScrubbing = false
                    },
                    onSpeedClick = { showSpeedSheet = true },
                    onLockClick = {
                        showEpisodesPanel = false
                        isLocked = true
                        controlsVisible = false
                        showUnlockControls = true
                    },
                    onAspectClick = {
                        hasUserOverriddenAspect = true
                        val entries = PlayerAspectMode.entries
                        val next = entries[(aspectMode.ordinal + 1) % entries.size]
                        aspectMode = next
                        toastMessage = "Aspect: ${next.label}"
                    },
                    onOrientationClick = { isLandscape = !isLandscape },
                    onPipClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null && !isPlaybackBlocked) {
                            val params = buildPipParams(
                                context = context,
                                width = videoWidth,
                                height = videoHeight,
                                isPlaying = isPlaying,
                                seekStepSeconds = prefs.seekStepSeconds,
                                autoEnterEnabled = prefs.autoEnterPip && isPlaying && !isPlaybackBlocked,
                            )
                            activity.enterPictureInPictureMode(params)
                        }
                    },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
            }
        }

        // Right-side Episodes & Seasons Side Panel
        if (isSeries && !inPipMode && !isLocked) {
            PlayerEpisodesSidePanel(
                visible = showEpisodesPanel,
                seriesTitle = activePayload.title,
                seriesPosterUrl = activePayload.posterUrl,
                seriesBackdropUrl = activePayload.backdropUrl,
                currentSeason = activePayload.season,
                currentEpisode = activePayload.episode,
                totalEpisodesInCurrentSeason = activePayload.totalEpisodesInSeason,
                seasons = seasons,
                episodeMetadataBySeason = episodeMetadataBySeason,
                progressByEpisode = episodeProgressMap,
                isLoadingSeasonEpisodes = isLoadingSeasonEpisodes,
                switchingTarget = switchingTarget,
                onSelectSeason = { seasonNum ->
                    viewModel.loadSeasonEpisodesIfNeeded(activePayload, seasonNum)
                },
                onSelectEpisode = { targetS, targetE ->
                    triggerEpisodeSwitch(targetEp = targetE, targetSeason = targetS)
                },
                onDismiss = { showEpisodesPanel = false },
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
        } // end scaled overlay Box
        } // end LocalPlayerUiScale provider
    }

    // Shared action handlers used by both TV floating panels and mobile bottom sheets
    val handleSelectAudioTrack: (AudioTrackOption) -> Unit = { track ->
        showAudioSheet = false
        hasUserOverriddenAudio = true
        sessionPreferredAudioLanguage = track.languageCode.ifBlank { track.label }
        autoAppliedAudioForUrl = currentStream?.url
        val group = exoPlayer.currentTracks.groups.getOrNull(track.groupIndex)?.mediaTrackGroup
        if (group != null) {
            val builder = exoPlayer.trackSelectionParameters
                .buildUpon()
                .setOverrideForType(TrackSelectionOverride(group, track.trackIndex))
            if (track.languageCode.isNotBlank()) {
                builder.setPreferredAudioLanguage(track.languageCode)
            }
            exoPlayer.trackSelectionParameters = builder.build()
            toastMessage = "Audio: ${track.label}"
        }
    }

    val handleSelectDub: (com.aperture.app.domain.model.DubTrack) -> Unit = { dub ->
        if (dub.subjectId == activePayload.subjectId) {
            showAudioSheet = false
            hasUserOverriddenAudio = true
            val dubLangHint = dub.languageCode.ifBlank { dub.languageName }
            sessionPreferredAudioLanguage = dubLangHint
            val matchedTrack = availableAudioTracks.firstOrNull { track ->
                PlaybackPreferenceResolver.matchesLanguageLabel(track.languageCode, dubLangHint, isAudio = true) ||
                    PlaybackPreferenceResolver.matchesLanguageLabel(track.label, dubLangHint, isAudio = true) ||
                    PlaybackPreferenceResolver.matchesLanguageLabel(track.details, dubLangHint, isAudio = true)
            }
            if (matchedTrack != null) {
                val group = exoPlayer.currentTracks.groups.getOrNull(matchedTrack.groupIndex)?.mediaTrackGroup
                if (group != null) {
                    val builder = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .setOverrideForType(TrackSelectionOverride(group, matchedTrack.trackIndex))
                    if (dub.languageCode.isNotBlank()) {
                        builder.setPreferredAudioLanguage(dub.languageCode)
                    }
                    exoPlayer.trackSelectionParameters = builder.build()
                }
            }
            toastMessage = "Audio: ${dub.languageName.ifBlank { dub.languageCode.uppercase() }}"
        } else {
            val savedPos = exoPlayer.currentPosition.coerceAtLeast(0L)
            viewModel.switchDubTrack(
                current = activePayload,
                dub = dub,
                onResolved = { nextPayload ->
                    showAudioSheet = false
                    hasUserOverriddenAudio = true
                    sessionPreferredAudioLanguage = dub.languageCode.ifBlank { dub.languageName }
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                        .setPreferredAudioLanguage(dub.languageCode.takeIf { it.isNotBlank() })
                        .build()
                    pendingSeekMs = savedPos
                    currentPosMs = savedPos
                    activePayload = nextPayload
                    currentStreamIndex = nextPayload.initialStreamIndex.coerceIn(
                        0,
                        (nextPayload.streams.size - 1).coerceAtLeast(0),
                    )
                    isAutoQuality = prefs.preferredQuality.equals("Auto", ignoreCase = true)
                    selectedAbrHeight = null
                    autoAppliedAbrForUrl = null
                    autoAppliedAudioForUrl = null
                    autoAppliedSubForUrl = null
                    if (!hasUserOverriddenSubtitle) {
                        selectedEmbeddedSubTrack = null
                        selectedSidecarSubIndex = PlaybackPreferenceResolver.selectPreferredSubtitleIndex(
                            subtitles = nextPayload.subtitles,
                            enabled = prefs.subtitleEnabled,
                            preferredSubtitleLanguage = prefs.subtitleLanguage,
                        )
                    }
                    toastMessage = "Audio: ${dub.languageName.ifBlank { dub.languageCode.uppercase() }}"
                },
                onError = { err ->
                    showAudioSheet = false
                    toastMessage = err
                },
            )
        }
    }

    fun applyQualityOption(option: QualityOption) {
        hasUserOverriddenQuality = true
        val currentPos = exoPlayer.currentPosition.coerceAtLeast(0L)
        if (option.isAuto) {
            isAutoQuality = true
            selectedAbrHeight = null
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                .buildUpon()
                .clearVideoSizeConstraints()
                .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                .build()
            if (currentStreamIndex != 0) {
                pendingSeekMs = currentPos
                currentStreamIndex = 0
            }
            toastMessage = "Quality: Auto"
        } else if (option.abrMaxHeight != null) {
            isAutoQuality = false
            selectedAbrHeight = option.abrMaxHeight
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                .buildUpon()
                .setMaxVideoSize(Int.MAX_VALUE, option.abrMaxHeight)
                .build()
            toastMessage = "Quality: ${option.abrMaxHeight}p"
        } else {
            isAutoQuality = false
            selectedAbrHeight = null
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                .buildUpon()
                .clearVideoSizeConstraints()
                .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                .build()
            if (currentStreamIndex != option.streamIndex) {
                pendingSeekMs = currentPos
                currentStreamIndex = option.streamIndex
            }
            toastMessage = "Quality: ${option.label}"
        }
    }

    // TV floating glass options overlay (replaces mobile bottom sheets on TV)
    if (isTv && !inPipMode && !isLocked) {
        val tvEpisodeTag = if (isSeries) {
            val epTitle = episodeMetadataBySeason[activePayload.season]
                ?.get(activePayload.episode)?.title?.takeIf { it.isNotBlank() }
                ?: activePayload.episodeTitles[activePayload.episode]?.takeIf { it.isNotBlank() }
            val base = "Season ${activePayload.season} · Episode ${activePayload.episode}"
            if (epTitle != null) "$base · $epTitle" else base
        } else {
            ""
        }
        val activeAudioLabel = availableAudioTracks.firstOrNull { it.isSelected }?.label.orEmpty()
        TvPlayerOptionsOverlay(
            activeTab = activeTvOptionTab,
            title = activePayload.title,
            episodeTag = tvEpisodeTag,
            isLive = isLivePlayback,
            subtitles = activePayload.subtitles,
            embeddedSubtitles = availableEmbeddedSubs,
            selectedSidecarIndex = selectedSidecarSubIndex,
            selectedEmbeddedTrack = selectedEmbeddedSubTrack,
            subtitleDelayMs = subtitleDelayMs,
            subtitleFontSizeSp = subtitleFontSizeSp,
            subtitleBgStyle = subtitleBgStyle,
            subtitleColorPreset = subtitleColorPreset,
            delayControlsSupported = selectedSidecarSubIndex >= 0 && selectedEmbeddedSubTrack == null && !useExoFallbackSubtitle,
            onSelectSubtitleOff = {
                hasUserOverriddenSubtitle = true
                selectedSidecarSubIndex = -1
                selectedEmbeddedSubTrack = null
                lastTvFocusTab = activeTvOptionTab
                activeTvOptionTab = null
            },
            onSelectSidecarSubtitle = { idx ->
                hasUserOverriddenSubtitle = true
                if (useExoFallbackSubtitle) {
                    pendingSeekMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                }
                selectedEmbeddedSubTrack = null
                selectedSidecarSubIndex = idx
                lastTvFocusTab = activeTvOptionTab
                activeTvOptionTab = null
            },
            onSelectEmbeddedSubtitle = { emb ->
                hasUserOverriddenSubtitle = true
                selectedSidecarSubIndex = -1
                selectedEmbeddedSubTrack = emb.groupIndex to emb.trackIndex
                lastTvFocusTab = activeTvOptionTab
                activeTvOptionTab = null
            },
            onAdjustSubtitleDelayMs = { delta ->
                subtitleDelayMs = (subtitleDelayMs + delta).coerceIn(-10_000L, 10_000L)
            },
            onResetSubtitleDelay = { subtitleDelayMs = 0L },
            onFontSizeChange = { size ->
                subtitleFontSizeSp = size
                viewModel.updateSubtitleFontSize(size)
            },
            onSelectSubtitleBgStyle = { subtitleBgStyle = it },
            onSelectSubtitleColorPreset = { subtitleColorPreset = it },
            audioTracks = availableAudioTracks,
            dubs = activePayload.dubs,
            activeSubjectId = activePayload.subjectId,
            isSwitchingDub = isSwitchingDub,
            audioNightMode = audioNightMode,
            onSelectAudioTrack = { track ->
                handleSelectAudioTrack(track)
                lastTvFocusTab = activeTvOptionTab
                activeTvOptionTab = null
            },
            onSelectDub = { dub ->
                handleSelectDub(dub)
                if (dub.subjectId == activePayload.subjectId) {
                    lastTvFocusTab = activeTvOptionTab
                    activeTvOptionTab = null
                }
            },
            onSelectAudioNightMode = { mode ->
                audioNightMode = mode
                audioNightModeRef.set(mode)
                viewModel.updateAudioNightMode(mode.key)
                toastMessage = "Night Mode: ${mode.label}"
            },
            qualityOptions = qualityOptions,
            selectedQualityId = selectedQualityId,
            onSelectQuality = { opt ->
                applyQualityOption(opt)
                lastTvFocusTab = activeTvOptionTab
                activeTvOptionTab = null
            },
            playbackSpeed = playbackSpeed,
            aspectMode = aspectMode,
            sleepTimerOption = sleepTimerOption,
            sleepRemainingSeconds = sleepRemainingSeconds,
            bufferedPercent = bufferedPercent,
            videoResolutionText = if (videoWidth > 0 && videoHeight > 0) "${videoWidth}x${videoHeight}" else "",
            videoFpsText = videoFpsText,
            currentStream = currentStream,
            activeAudioLabel = activeAudioLabel,
            onSelectSpeed = { rawSpd ->
                val spd = rawSpd.coerceIn(0.25f, 4.0f)
                hasUserOverriddenSpeed = true
                playbackSpeed = spd
                exoPlayer.setPlaybackSpeed(spd)
            },
            onSelectAspectMode = { mode ->
                hasUserOverriddenAspect = true
                aspectMode = mode
                toastMessage = "Aspect: ${mode.label}"
            },
            onSelectSleepTimer = { opt ->
                sleepTimerOption = opt
                sleepRemainingSeconds = if (opt.minutes > 0) opt.minutes * 60 else 0
                toastMessage = if (opt == SleepTimerOption.OFF) "Sleep timer off" else "Sleep timer: ${opt.label}"
            },
            onDismiss = {
                lastTvFocusTab = activeTvOptionTab
                activeTvOptionTab = null
            },
        )
    }

    // Bottom Sheets (Mobile)
    if (!isTv && showAudioSheet) {
        AudioTrackSheet(
            tracks = availableAudioTracks,
            dubs = activePayload.dubs,
            activeSubjectId = activePayload.subjectId,
            isSwitchingDub = isSwitchingDub,
            audioNightMode = audioNightMode,
            onSelectTrack = handleSelectAudioTrack,
            onSelectDub = handleSelectDub,
            onSelectAudioNightMode = { mode ->
                audioNightMode = mode
                audioNightModeRef.set(mode)
                viewModel.updateAudioNightMode(mode.key)
                toastMessage = "Night Mode: ${mode.label}"
            },
            onDismiss = { showAudioSheet = false },
        )
    }

    if (!isTv && showSubtitleSheet) {
        SubtitleSheet(
            subtitles = activePayload.subtitles,
            embeddedSubtitles = availableEmbeddedSubs,
            selectedSidecarIndex = selectedSidecarSubIndex,
            selectedEmbeddedTrack = selectedEmbeddedSubTrack,
            subtitleDelayMs = subtitleDelayMs,
            fontSizeSp = subtitleFontSizeSp,
            backgroundStyle = subtitleBgStyle,
            colorPreset = subtitleColorPreset,
            delayControlsSupported = selectedSidecarSubIndex >= 0 && selectedEmbeddedSubTrack == null && !useExoFallbackSubtitle,
            onSelectOff = {
                hasUserOverriddenSubtitle = true
                selectedSidecarSubIndex = -1
                selectedEmbeddedSubTrack = null
                showSubtitleSheet = false
            },
            onSelectSidecar = { idx ->
                hasUserOverriddenSubtitle = true
                if (useExoFallbackSubtitle) {
                    pendingSeekMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                }
                selectedEmbeddedSubTrack = null
                selectedSidecarSubIndex = idx
                showSubtitleSheet = false
            },
            onSelectEmbedded = { emb ->
                hasUserOverriddenSubtitle = true
                selectedSidecarSubIndex = -1
                selectedEmbeddedSubTrack = emb.groupIndex to emb.trackIndex
                showSubtitleSheet = false
            },
            onAdjustDelayMs = { delta ->
                subtitleDelayMs = (subtitleDelayMs + delta).coerceIn(-10_000L, 10_000L)
            },
            onResetDelay = { subtitleDelayMs = 0L },
            onFontSizeChange = { size ->
                subtitleFontSizeSp = size
                viewModel.updateSubtitleFontSize(size)
            },
            onSelectBackgroundStyle = { subtitleBgStyle = it },
            onSelectColorPreset = { subtitleColorPreset = it },
            onDismiss = { showSubtitleSheet = false },
        )
    }

    if (!isTv && showQualitySheet) {
        QualitySheet(
            options = qualityOptions,
            selectedOptionId = selectedQualityId,
            onSelectOption = { opt ->
                showQualitySheet = false
                applyQualityOption(opt)
            },
            onDismiss = { showQualitySheet = false },
        )
    }

    if (!isTv && showSpeedSheet) {
        SpeedSheet(
            currentSpeed = playbackSpeed,
            onSelectSpeed = { rawSpd ->
                val spd = rawSpd.coerceIn(0.25f, 4.0f)
                hasUserOverriddenSpeed = true
                playbackSpeed = spd
                exoPlayer.setPlaybackSpeed(spd)
            },
            onDismiss = { showSpeedSheet = false },
        )
    }

    if (!isTv && showMoreSheet) {
        val activeAudioLabel = availableAudioTracks.firstOrNull { it.isSelected }?.label.orEmpty()
        MoreSettingsSheet(
            qualityOptions = qualityOptions,
            selectedQualityId = selectedQualityId,
            currentStream = currentStream,
            aspectMode = aspectMode,
            sleepTimerOption = sleepTimerOption,
            sleepRemainingSeconds = sleepRemainingSeconds,
            pipSupported = pipSupported,
            bufferedPercent = bufferedPercent,
            videoResolutionText = if (videoWidth > 0 && videoHeight > 0) "${videoWidth}x${videoHeight}" else "",
            videoFpsText = videoFpsText,
            activeAudioLabel = activeAudioLabel,
            onSelectQuality = { opt ->
                showMoreSheet = false
                applyQualityOption(opt)
            },
            onSelectAspectMode = { mode ->
                hasUserOverriddenAspect = true
                aspectMode = mode
                toastMessage = "Aspect: ${mode.label}"
            },
            onSelectSleepTimer = { opt ->
                sleepTimerOption = opt
                sleepRemainingSeconds = if (opt.minutes > 0) opt.minutes * 60 else 0
                toastMessage = if (opt == SleepTimerOption.OFF) "Sleep timer off" else "Sleep timer: ${opt.label}"
            },
            onEnterPip = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null && !isPlaybackBlocked) {
                    val params = buildPipParams(
                        context = context,
                        width = videoWidth,
                        height = videoHeight,
                        isPlaying = isPlaying,
                        seekStepSeconds = prefs.seekStepSeconds,
                        autoEnterEnabled = prefs.autoEnterPip && isPlaying && !isPlaybackBlocked,
                    )
                    activity.enterPictureInPictureMode(params)
                }
            },
            onDismiss = { showMoreSheet = false },
        )
    }

    if (!isTv && showCastDialog) {
        CastMirrorDialog(
            title = activePayload.title,
            stream = currentStream,
            allStreams = activePayload.streams,
            currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L),
            controller = castController,
            onPauseLocalPlayer = {
                exoPlayer.playWhenReady = false
            },
            onStatusToast = { msg -> toastMessage = msg },
            onDismiss = { showCastDialog = false },
        )
    }
}

internal fun resetWindowBrightness(activity: Activity?) {
    val window = activity?.window ?: return
    val lp = window.attributes
    if (lp.screenBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
        lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = lp
    }
}

private fun readSystemBrightness(context: Context): Float {
    return runCatching {
        val sysVal = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        (sysVal / 255f).coerceIn(0.05f, 1.0f)
    }.getOrDefault(0.5f)
}

private fun computeValidPipRational(width: Int, height: Int): Rational {
    if (width <= 0 || height <= 0) return Rational(16, 9)
    val ratio = width.toFloat() / height.toFloat()
    return when {
        ratio > 2.35f -> Rational(235, 100)
        ratio < 0.45f -> Rational(45, 100)
        else -> Rational(width, height)
    }
}

private fun buildPipPendingIntent(context: Context, requestCode: Int, command: Int): PendingIntent {
    val intent = Intent(ACTION_PIP_CONTROL)
        .setPackage(context.packageName)
        .putExtra(EXTRA_PIP_COMMAND, command)
    return PendingIntent.getBroadcast(
        context,
        requestCode,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

@androidx.annotation.RequiresApi(Build.VERSION_CODES.O)
private fun buildPipParams(
    context: Context,
    width: Int,
    height: Int,
    isPlaying: Boolean,
    seekStepSeconds: Int,
    autoEnterEnabled: Boolean,
): PictureInPictureParams {
    val stepLabel = seekStepSeconds.coerceIn(5, 60)
    val rewindAction = RemoteAction(
        AndroidIcon.createWithResource(context, R.drawable.ic_pip_rewind),
        "Rewind ${stepLabel}s",
        "Rewind ${stepLabel} seconds",
        buildPipPendingIntent(context, PIP_CMD_REWIND, PIP_CMD_REWIND),
    )
    val playPauseAction = if (isPlaying) {
        RemoteAction(
            AndroidIcon.createWithResource(context, R.drawable.ic_pip_pause),
            "Pause",
            "Pause video",
            buildPipPendingIntent(context, PIP_CMD_PAUSE, PIP_CMD_PAUSE),
        )
    } else {
        RemoteAction(
            AndroidIcon.createWithResource(context, R.drawable.ic_pip_play),
            "Play",
            "Play video",
            buildPipPendingIntent(context, PIP_CMD_PLAY, PIP_CMD_PLAY),
        )
    }
    val forwardAction = RemoteAction(
        AndroidIcon.createWithResource(context, R.drawable.ic_pip_forward),
        "Forward ${stepLabel}s",
        "Forward ${stepLabel} seconds",
        buildPipPendingIntent(context, PIP_CMD_FORWARD, PIP_CMD_FORWARD),
    )
    val builder = PictureInPictureParams.Builder()
        .setAspectRatio(computeValidPipRational(width, height))
        .setActions(listOf(rewindAction, playPauseAction, forwardAction))
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        builder.setAutoEnterEnabled(autoEnterEnabled)
        builder.setSeamlessResizeEnabled(true)
    }
    return builder.build()
}

internal fun resolvePlaybackMimeType(stream: StreamSource): String? {
    val container = stream.container.trim()
    val baseMime = stream.mimeType.trim().substringBefore(';').trim()
    val format = stream.format.trim()
    val urlPath = stream.url.trim().substringBefore('?').substringBefore('#')
    if (baseMime.equals(MimeTypes.APPLICATION_M3U8, ignoreCase = true) ||
        baseMime.equals("application/vnd.apple.mpegurl", ignoreCase = true) ||
        baseMime.equals("video/x-mpegurl", ignoreCase = true) ||
        baseMime.equals("video/mpegurl", ignoreCase = true)
    ) {
        return MimeTypes.APPLICATION_M3U8
    }
    if (baseMime.equals(MimeTypes.APPLICATION_MPD, ignoreCase = true)) {
        return MimeTypes.APPLICATION_MPD
    }
    // Addons often label HLS as video/mp4, so a plain video type must not hide what the container or URL says.
    if (baseMime.isNotBlank() && !baseMime.startsWith("video/", ignoreCase = true)) {
        return baseMime
    }
    return when {
        container.equals("dash", ignoreCase = true) ||
            container.equals("mpd", ignoreCase = true) ||
            format.equals("DASH", ignoreCase = true) ||
            urlPath.contains(".mpd", ignoreCase = true) -> MimeTypes.APPLICATION_MPD

        container.equals("hls", ignoreCase = true) ||
            container.equals("m3u8", ignoreCase = true) ||
            format.equals("HLS", ignoreCase = true) ||
            urlPath.contains(".m3u8", ignoreCase = true) -> MimeTypes.APPLICATION_M3U8

        container.equals("ts", ignoreCase = true) ||
            format.equals("TS", ignoreCase = true) ||
            urlPath.endsWith(".ts", ignoreCase = true) -> MimeTypes.VIDEO_MP2T

        else -> null
    }
}
