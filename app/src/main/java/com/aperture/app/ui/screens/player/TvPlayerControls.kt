package com.aperture.app.ui.screens.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Replay30
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import android.view.KeyEvent as AndroidKeyEvent
import com.aperture.app.domain.model.SkipSegment
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.delay

enum class TvPlayerOptionTab {
    SUBTITLES,
    AUDIO,
    QUALITY,
    INFO,
    PLAYBACK,
}

/**
 * Smoothstep-eased vertical scrim so TV panels show zero gradient banding.
 */
fun tvSmoothVerticalScrim(fromTop: Boolean, maxAlpha: Float = 0.84f): Brush {
    val stops = listOf(0.0f, 0.2f, 0.45f, 0.7f, 0.88f, 1.0f)
    val colorStops = stops.map { t ->
        val smooth = t * t * (3f - 2f * t)
        val alpha = if (fromTop) maxAlpha * (1f - smooth) else maxAlpha * smooth
        t to Color.Black.copy(alpha = alpha)
    }.toTypedArray()
    return Brush.verticalGradient(colorStops = colorStops)
}

private val TV_CLOCK_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

private fun formatTvScrubDelta(deltaMs: Long): String {
    if (deltaMs == 0L) return ""
    val sign = if (deltaMs > 0L) "+" else "−"
    val totalSec = abs(deltaMs) / 1000L
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return when {
        h > 0L -> "$sign${h}h ${m}m"
        m > 0L && s > 0L -> "$sign${m}m ${s}s"
        m > 0L -> "$sign${m}m"
        else -> "$sign${s}s"
    }
}

/**
 * Metadata-only TV top header — intentionally contains zero interactive buttons.
 */
@Composable
fun TvPlayerTopHeader(
    title: String,
    subtitleInfo: String,
    isLive: Boolean,
    remainingMs: Long,
    playbackSpeed: Float,
    modifier: Modifier = Modifier,
) {
    val endsAtText = remember(isLive, remainingMs, playbackSpeed) {
        if (isLive || remainingMs <= 0L) {
            ""
        } else {
            val safeSpeed = playbackSpeed.coerceAtLeast(0.25f)
            val wallRemaining = (remainingMs / safeSpeed).toLong()
            val formatted = Instant.ofEpochMilli(System.currentTimeMillis() + wallRemaining)
                .atZone(ZoneId.systemDefault())
                .format(TV_CLOCK_FORMATTER)
            "Ends at $formatted"
        }
    }

    val shadow = Shadow(
        color = Color.Black.copy(alpha = 0.7f),
        offset = Offset(0f, 2f),
        blurRadius = 8f,
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(tvSmoothVerticalScrim(fromTop = true, maxAlpha = 0.78f))
            .statusBarsPadding()
            .padding(horizontal = 36.dp, vertical = 22.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                    shadow = shadow,
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("tv_player_title"),
            )
            if (subtitleInfo.isNotBlank()) {
                Text(
                    text = subtitleInfo,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium,
                        shadow = shadow,
                    ),
                    color = Color.White.copy(alpha = 0.76f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("tv_player_subtitle"),
                )
            }
        }

        if (isLive) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFFD32F2F).copy(alpha = 0.88f))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                )
                Text(
                    text = "LIVE",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                    ),
                    color = Color.White,
                )
            }
        } else if (endsAtText.isNotBlank()) {
            Text(
                text = endsAtText,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Medium,
                    shadow = shadow,
                ),
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
            )
        }
    }
}

/**
 * Circular TV player control button with NO outline.
 * On remote focus it grows slightly and radiates a soft ambient glow.
 */
@Composable
fun TvGlowCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    size: Dp = 34.dp,
    iconSize: Dp = 17.dp,
    focusedScale: Float = 1.18f,
    restingContainerAlpha: Float = 0.14f,
    glowColor: Color = Color.White,
    focusRequester: FocusRequester? = null,
    onFocusChanged: ((Boolean) -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isFocused && enabled) focusedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "tv_circle_scale",
    )
    val glowAlpha by animateFloatAsState(
        targetValue = when {
            isFocused && enabled -> 0.42f
            active && enabled -> 0.14f
            else -> 0f
        },
        animationSpec = tween(durationMillis = 160),
        label = "tv_circle_glow",
    )
    val containerAlpha by animateFloatAsState(
        targetValue = when {
            !enabled -> 0.06f
            isFocused -> 0.94f
            active -> 0.28f
            else -> restingContainerAlpha
        },
        animationSpec = tween(durationMillis = 140),
        label = "tv_circle_bg",
    )

    val iconTint = when {
        !enabled -> Color.White.copy(alpha = 0.28f)
        isFocused -> Color(0xFF0C0D10)
        else -> Color.White.copy(alpha = if (active) 1f else 0.90f)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .zIndex(if (isFocused) 2f else 0f)
            .size(size)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { state ->
                onFocusChanged?.invoke(state.isFocused)
            }
            .drawBehind {
                if (glowAlpha > 0.01f) {
                    val glowRadius = (this.size.maxDimension * 0.5f) * 1.95f
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.0f to glowColor.copy(alpha = glowAlpha),
                            0.45f to glowColor.copy(alpha = glowAlpha * 0.42f),
                            1.0f to glowColor.copy(alpha = 0f),
                            center = center,
                            radius = glowRadius,
                        ),
                        radius = glowRadius,
                        center = center,
                    )
                }
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(Color.White.copy(alpha = containerAlpha))
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription },
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(iconSize),
        )
        if (active && !isFocused && enabled) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 3.dp)
                    .size(3.dp)
                    .clip(CircleShape)
                    .background(Color.White),
            )
        }
    }
}

/**
 * TV bottom controls dock arranged cleanly with compact outline-free glow buttons:
 * - Above seek bar: compact Play/Pause + timestamp (left) + 3 circular glow boxes (right): Subtitles, Audio, Quality
 * - Seek bar: slim glowing D-pad scrubber with live preview bubble and no rectangle outline
 * - Below seek bar: 3 circular glow boxes (left): Info, Controls, Episodes/Aspect + remote hint (right)
 */
@Composable
fun TvPlayerBottomDock(
    isPlaying: Boolean,
    displayPosMs: Long,
    bufferedPosMs: Long,
    durationMs: Long,
    showRemainingTime: Boolean,
    isScrubbing: Boolean,
    isLive: Boolean,
    liveBehindEdgeMs: Long,
    seekStepMs: Long,
    subtitleActive: Boolean,
    subtitleSummary: String,
    audioSummary: String,
    qualitySummary: String,
    infoSummary: String,
    playbackSummary: String,
    episodesOrAspectSummary: String,
    isSeries: Boolean,
    hasSwitchableStreams: Boolean,
    aspectActive: Boolean,
    playbackModified: Boolean,
    activeOptionTab: TvPlayerOptionTab?,
    episodesPanelOpen: Boolean,
    skipSegments: List<SkipSegment> = emptyList(),
    playPauseFocusRequester: FocusRequester,
    seekBarFocusRequester: FocusRequester,
    subtitleFocusRequester: FocusRequester,
    audioFocusRequester: FocusRequester,
    qualityFocusRequester: FocusRequester,
    infoFocusRequester: FocusRequester,
    playbackFocusRequester: FocusRequester,
    thirdBottomFocusRequester: FocusRequester,
    onUserInteraction: () -> Unit = {},
    onToggleRemainingTime: () -> Unit,
    onSeekToLiveEdge: () -> Unit,
    onSeekBy: (deltaMs: Long) -> Unit,
    onPlayPause: () -> Unit,
    onOpenTab: (TvPlayerOptionTab) -> Unit,
    onOpenEpisodes: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focusedAbovePreview by remember { mutableStateOf<Pair<String, String>?>(null) }
    var focusedBelowPreview by remember { mutableStateOf<Pair<String, String>?>(null) }
    var seekFocused by remember { mutableStateOf(false) }
    var scrubOriginMs by remember { mutableLongStateOf(-1L) }
    var activeScrubMultiplier by remember { mutableIntStateOf(1) }
    var scrubDeltaToken by remember { mutableIntStateOf(0) }
    var trackWidthPx by remember { mutableIntStateOf(0) }
    var bubbleWidthPx by remember { mutableIntStateOf(0) }

    LaunchedEffect(scrubDeltaToken, seekFocused) {
        if (!seekFocused) {
            scrubOriginMs = -1L
            activeScrubMultiplier = 1
        } else if (scrubDeltaToken > 0) {
            delay(1400L)
            scrubOriginMs = -1L
            activeScrubMultiplier = 1
        }
    }

    val scrubDeltaMs = if (scrubOriginMs >= 0L && durationMs > 0L) displayPosMs - scrubOriginMs else 0L

    val bufFraction = if (durationMs > 0L) (bufferedPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val posFraction = if (durationMs > 0L) (displayPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    val qualityLabel = if (isLive && hasSwitchableStreams) "Channels" else "Quality"
    val thirdBottomLabel = when {
        isSeries && isLive -> "Channels"
        isSeries -> "Episodes"
        else -> "Aspect"
    }
    val thirdBottomIcon = if (isSeries) Icons.AutoMirrored.Rounded.PlaylistPlay else Icons.Rounded.AspectRatio

    val trackHeight by animateDpAsState(
        targetValue = if (seekFocused || isScrubbing) 8.dp else 4.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "tv_seek_track_height",
    )
    val thumbSize by animateDpAsState(
        targetValue = if (seekFocused || isScrubbing) 18.dp else 10.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "tv_seek_thumb_size",
    )
    val thumbGlowAlpha by animateFloatAsState(
        targetValue = if (seekFocused || isScrubbing) 0.52f else 0f,
        animationSpec = tween(150),
        label = "tv_seek_thumb_glow",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(tvSmoothVerticalScrim(fromTop = false, maxAlpha = 0.94f))
            .navigationBarsPadding()
            .padding(horizontal = 36.dp)
            .padding(top = 34.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        // Above seek bar: compact Play/Pause + timestamp on left, focused option preview + 3 small circle boxes on right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left: compact Play/Pause button + Time or LIVE badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TvGlowCircleButton(
                    icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    onClick = onPlayPause,
                    size = 34.dp,
                    iconSize = 19.dp,
                    focusedScale = 1.18f,
                    restingContainerAlpha = 0.28f,
                    focusRequester = playPauseFocusRequester,
                    onFocusChanged = { if (it) onUserInteraction() },
                    modifier = Modifier
                        .focusProperties {
                            down = seekBarFocusRequester
                            right = subtitleFocusRequester
                        }
                        .testTag("player_play_pause_button"),
                )

                if (isLive) {
                    val isBehindLive = liveBehindEdgeMs > LIVE_EDGE_THRESHOLD_MS
                    val interaction = remember { MutableInteractionSource() }
                    val badgeFocused by interaction.collectIsFocusedAsState()
                    val badgeScale by animateFloatAsState(
                        targetValue = if (badgeFocused) 1.08f else 1f,
                        animationSpec = spring(stiffness = Spring.StiffnessMedium),
                        label = "tv_live_scale",
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .graphicsLayer {
                                scaleX = badgeScale
                                scaleY = badgeScale
                            }
                            .clip(RoundedCornerShape(50))
                            .background(
                                when {
                                    badgeFocused -> Color.White
                                    isBehindLive -> Color.White.copy(alpha = 0.16f)
                                    else -> Color(0xFFD32F2F).copy(alpha = 0.90f)
                                }
                            )
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = onSeekToLiveEdge,
                            )
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("player_live_badge"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        badgeFocused -> Color(0xFFD32F2F)
                                        isBehindLive -> Color(0xFFFF5252)
                                        else -> Color.White
                                    }
                                ),
                        )
                        Text(
                            text = if (isBehindLive) "-${formatPlayerTime(liveBehindEdgeMs)} • LIVE" else "LIVE",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (badgeFocused) Color(0xFF0C0D10) else Color.White,
                        )
                    }
                } else {
                    val timeText = if (showRemainingTime && durationMs > 0L) {
                        "-${formatPlayerTime((durationMs - displayPosMs).coerceAtLeast(0L))} / ${formatPlayerTime(durationMs)}"
                    } else {
                        "${formatPlayerTime(displayPosMs)} / ${formatPlayerTime(durationMs)}"
                    }
                    val timeInteraction = remember { MutableInteractionSource() }
                    val timeFocused by timeInteraction.collectIsFocusedAsState()
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.72f),
                                offset = Offset(0f, 1f),
                                blurRadius = 6f,
                            ),
                        ),
                        color = if (timeFocused) Color.White else Color.White.copy(alpha = 0.90f),
                        modifier = Modifier
                            .focusProperties { canFocus = false }
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (timeFocused) Color.White.copy(alpha = 0.16f) else Color.Transparent)
                            .clickable(
                                interactionSource = timeInteraction,
                                indication = null,
                                onClick = onToggleRemainingTime,
                            )
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                            .testTag("player_time_display"),
                    )
                    val loadedPct = (bufFraction * 100f).toInt().coerceIn(0, 100)
                    if (durationMs > 0L && bufferedPosMs > displayPosMs + 1_000L && loadedPct > 0) {
                        Text(
                            text = "· $loadedPct% loaded",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                            ),
                            color = Color.White.copy(alpha = 0.68f),
                        )
                    }
                }
            }

            // Right: Option preview pill (shown when any of the 3 top-right boxes is focused) + 3 circular glow boxes
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AnimatedVisibility(
                    visible = focusedAbovePreview != null,
                    enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.94f),
                    exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.94f),
                ) {
                    focusedAbovePreview?.let { (label, detail) ->
                        TvBoxFocusPreviewPill(label = label, detail = detail)
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TvGlowCircleButton(
                        icon = Icons.Rounded.ClosedCaption,
                        contentDescription = "Subtitles",
                        active = subtitleActive || activeOptionTab == TvPlayerOptionTab.SUBTITLES,
                        focusRequester = subtitleFocusRequester,
                        onFocusChanged = { focused ->
                            if (focused) onUserInteraction()
                            focusedAbovePreview = if (focused) {
                                "Subtitles" to subtitleSummary
                            } else if (focusedAbovePreview?.first == "Subtitles") {
                                null
                            } else {
                                focusedAbovePreview
                            }
                        },
                        onClick = { onOpenTab(TvPlayerOptionTab.SUBTITLES) },
                        modifier = Modifier
                            .focusProperties {
                                left = playPauseFocusRequester
                                right = audioFocusRequester
                                down = seekBarFocusRequester
                            }
                            .testTag("player_subtitle_button"),
                    )

                    TvGlowCircleButton(
                        icon = Icons.Rounded.Audiotrack,
                        contentDescription = "Audio",
                        active = activeOptionTab == TvPlayerOptionTab.AUDIO,
                        focusRequester = audioFocusRequester,
                        onFocusChanged = { focused ->
                            if (focused) onUserInteraction()
                            focusedAbovePreview = if (focused) {
                                "Audio" to audioSummary
                            } else if (focusedAbovePreview?.first == "Audio") {
                                null
                            } else {
                                focusedAbovePreview
                            }
                        },
                        onClick = { onOpenTab(TvPlayerOptionTab.AUDIO) },
                        modifier = Modifier
                            .focusProperties {
                                left = subtitleFocusRequester
                                right = qualityFocusRequester
                                down = seekBarFocusRequester
                            }
                            .testTag("player_audio_button"),
                    )

                    TvGlowCircleButton(
                        icon = Icons.Rounded.HighQuality,
                        contentDescription = qualityLabel,
                        active = activeOptionTab == TvPlayerOptionTab.QUALITY,
                        focusRequester = qualityFocusRequester,
                        onFocusChanged = { focused ->
                            if (focused) onUserInteraction()
                            focusedAbovePreview = if (focused) {
                                qualityLabel to qualitySummary
                            } else if (focusedAbovePreview?.first == qualityLabel) {
                                null
                            } else {
                                focusedAbovePreview
                            }
                        },
                        onClick = { onOpenTab(TvPlayerOptionTab.QUALITY) },
                        modifier = Modifier
                            .focusProperties {
                                left = audioFocusRequester
                                down = seekBarFocusRequester
                            }
                            .testTag("player_quality_chip"),
                    )
                }
            }
        }

        // Seek bar (single Canvas with skip-segment ticks, measured preview bubble, and glowing thumb)
        if (isLive && durationMs <= 0L) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFE53935).copy(alpha = 0.85f)),
                )
            }
        } else {
            val density = LocalDensity.current
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .onSizeChanged { trackWidthPx = it.width }
                    .focusRequester(seekBarFocusRequester)
                    .focusProperties {
                        up = playPauseFocusRequester
                        down = infoFocusRequester
                    }
                    .onFocusChanged {
                        seekFocused = it.isFocused
                        if (it.isFocused) {
                            onUserInteraction()
                        } else {
                            scrubOriginMs = -1L
                            activeScrubMultiplier = 1
                        }
                    }
                    .focusable()
                    .onPreviewKeyEvent { ev ->
                        val code = ev.nativeKeyEvent.keyCode
                        val isHorizontal = code == AndroidKeyEvent.KEYCODE_DPAD_LEFT ||
                            code == AndroidKeyEvent.KEYCODE_DPAD_RIGHT
                        val isConfirm = code == AndroidKeyEvent.KEYCODE_DPAD_CENTER ||
                            code == AndroidKeyEvent.KEYCODE_ENTER ||
                            code == AndroidKeyEvent.KEYCODE_NUMPAD_ENTER
                        if (ev.type == KeyEventType.KeyUp) {
                            if (isHorizontal) activeScrubMultiplier = 1
                            return@onPreviewKeyEvent isHorizontal || isConfirm
                        }
                        if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when {
                            isHorizontal -> {
                                val repeat = ev.nativeKeyEvent.repeatCount
                                val mult = when {
                                    repeat >= 12 -> 4
                                    repeat >= 5 -> 2
                                    else -> 1
                                }
                                if (scrubOriginMs < 0L) scrubOriginMs = displayPosMs
                                activeScrubMultiplier = mult
                                scrubDeltaToken += 1
                                val dir = if (code == AndroidKeyEvent.KEYCODE_DPAD_LEFT) -1L else 1L
                                onSeekBy(dir * seekStepMs * mult.toLong())
                                true
                            }
                            isConfirm -> {
                                onPlayPause()
                                true
                            }
                            else -> false
                        }
                    }
                    .semantics {
                        contentDescription = "Seek bar, ${formatPlayerTime(displayPosMs)} of ${formatPlayerTime(durationMs)}"
                    }
                    .testTag("player_seek_slider"),
            ) {
                // Floating scrub preview bubble positioned with exact measured width above Play/Pause row
                val showBubble = (seekFocused || isScrubbing) && durationMs > 0L
                val thumbPx = with(density) { thumbSize.toPx() }
                val thumbCenterX = ((trackWidthPx - thumbPx).coerceAtLeast(0f) * posFraction) + (thumbPx / 2f)
                val maxBubbleX = (trackWidthPx - bubbleWidthPx).coerceAtLeast(0)
                val bubbleX = (thumbCenterX - bubbleWidthPx / 2f).toInt().coerceIn(0, maxBubbleX)

                androidx.compose.animation.AnimatedVisibility(
                    visible = showBubble,
                    enter = fadeIn(tween(130)) + scaleIn(initialScale = 0.92f),
                    exit = fadeOut(tween(110)) + scaleOut(targetScale = 0.92f),
                    modifier = Modifier
                        .zIndex(4f)
                        .offset { IntOffset(x = bubbleX, y = with(density) { (-50).dp.roundToPx() }) },
                ) {
                    val deltaText = remember(scrubDeltaMs) { formatTvScrubDelta(scrubDeltaMs) }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.onSizeChanged { bubbleWidthPx = it.width },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.97f))
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "‹ ${formatPlayerTime(displayPosMs)} ›",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = Color(0xFF0C0D10),
                                maxLines = 1,
                            )
                            if (deltaText.isNotEmpty()) {
                                Text(
                                    text = deltaText,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = Color(0xFF454A54),
                                    maxLines = 1,
                                )
                            }
                            if (activeScrubMultiplier > 1) {
                                Text(
                                    text = "${activeScrubMultiplier}×",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                    ),
                                    color = Color(0xFFD32F2F),
                                    maxLines = 1,
                                )
                            }
                        }
                        // Crisp downward pointer caret
                        Canvas(modifier = Modifier.size(width = 10.dp, height = 5.dp)) {
                            val caret = Path().apply {
                                moveTo(0f, 0f)
                                lineTo(size.width, 0f)
                                lineTo(size.width / 2f, size.height)
                                close()
                            }
                            drawPath(caret, color = Color.White.copy(alpha = 0.97f))
                        }
                    }
                }

                // Single-pass Canvas for track, skip-segment markers, high-contrast buffer, played fill, and glowing thumb
                val trackBgColor = Color.White.copy(alpha = if (seekFocused) 0.22f else 0.15f)
                val bufferColor = Color.White.copy(alpha = if (seekFocused) 0.68f else 0.56f)
                val playedColor = if (isLive) Color(0xFFE53935) else Color.White
                val glowColor = if (isLive) Color(0xFFFF5252) else Color.White

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cy = size.height / 2f
                    val th = trackHeight.toPx()
                    val radius = th / 2f
                    val corner = CornerRadius(radius, radius)
                    val trackTop = cy - radius
                    val w = size.width

                    // 1. Track background
                    drawRoundRect(
                        color = trackBgColor,
                        topLeft = Offset(0f, trackTop),
                        size = Size(w, th),
                        cornerRadius = corner,
                    )

                    // 2. Buffered range
                    if (bufFraction > 0f) {
                        drawRoundRect(
                            color = bufferColor,
                            topLeft = Offset(0f, trackTop),
                            size = Size(w * bufFraction, th),
                            cornerRadius = corner,
                        )
                    }

                    // 3. Skip segment markers (intro / recap / outro)
                    if (durationMs > 0L && skipSegments.isNotEmpty()) {
                        val durF = durationMs.toFloat()
                        for (seg in skipSegments) {
                            val sFrac = (seg.startMs.toFloat() / durF).coerceIn(0f, 1f)
                            val eFrac = (seg.endMs.toFloat() / durF).coerceIn(sFrac, 1f)
                            val segStart = w * sFrac
                            val segWidth = ((w * eFrac) - segStart).coerceAtLeast(3.dp.toPx())
                            val segColor = when {
                                seg.type.name.contains("OUTRO", ignoreCase = true) ||
                                    seg.type.name.contains("CREDIT", ignoreCase = true) -> Color(0xFF80DEEA)
                                else -> Color(0xFFFFD54F)
                            }.copy(alpha = if (seekFocused) 0.92f else 0.70f)
                            drawRoundRect(
                                color = segColor,
                                topLeft = Offset(segStart, trackTop),
                                size = Size(segWidth.coerceAtMost(w - segStart), th),
                                cornerRadius = corner,
                            )
                        }
                    }

                    // 4. Played progress
                    if (posFraction > 0f) {
                        drawRoundRect(
                            color = playedColor,
                            topLeft = Offset(0f, trackTop),
                            size = Size(w * posFraction, th),
                            cornerRadius = corner,
                        )
                    }

                    // 5. Glowing thumb
                    val tSize = thumbSize.toPx()
                    val tRadius = tSize / 2f
                    val tCenterX = ((w - tSize).coerceAtLeast(0f) * posFraction) + tRadius
                    val tCenter = Offset(tCenterX, cy)
                    if (thumbGlowAlpha > 0.01f) {
                        val glowR = tSize * 1.45f
                        drawCircle(
                            brush = Brush.radialGradient(
                                0.0f to glowColor.copy(alpha = thumbGlowAlpha),
                                0.48f to glowColor.copy(alpha = thumbGlowAlpha * 0.38f),
                                1.0f to glowColor.copy(alpha = 0f),
                                center = tCenter,
                                radius = glowR,
                            ),
                            radius = glowR,
                            center = tCenter,
                        )
                    }
                    drawCircle(color = Color.White, radius = tRadius, center = tCenter)
                    if (seekFocused || isScrubbing) {
                        drawCircle(color = Color(0xFF0C0D10), radius = tRadius * 0.32f, center = tCenter)
                    }
                }
            }
        }

        // Below seek bar: 3 small circular glow boxes on left + focused option preview, remote hint on right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TvGlowCircleButton(
                        icon = Icons.Rounded.Info,
                        contentDescription = "Info",
                        active = activeOptionTab == TvPlayerOptionTab.INFO,
                        focusRequester = infoFocusRequester,
                        onFocusChanged = { focused ->
                            if (focused) onUserInteraction()
                            focusedBelowPreview = if (focused) {
                                "Info" to infoSummary
                            } else if (focusedBelowPreview?.first == "Info") {
                                null
                            } else {
                                focusedBelowPreview
                            }
                        },
                        onClick = { onOpenTab(TvPlayerOptionTab.INFO) },
                        modifier = Modifier
                            .focusProperties {
                                up = seekBarFocusRequester
                                right = playbackFocusRequester
                            }
                            .testTag("player_info_button"),
                    )

                    TvGlowCircleButton(
                        icon = Icons.Rounded.Tune,
                        contentDescription = "Controls",
                        active = playbackModified || activeOptionTab == TvPlayerOptionTab.PLAYBACK,
                        focusRequester = playbackFocusRequester,
                        onFocusChanged = { focused ->
                            if (focused) onUserInteraction()
                            focusedBelowPreview = if (focused) {
                                "Controls" to playbackSummary
                            } else if (focusedBelowPreview?.first == "Controls") {
                                null
                            } else {
                                focusedBelowPreview
                            }
                        },
                        onClick = { onOpenTab(TvPlayerOptionTab.PLAYBACK) },
                        modifier = Modifier
                            .focusProperties {
                                up = seekBarFocusRequester
                                left = infoFocusRequester
                                right = thirdBottomFocusRequester
                            }
                            .testTag("player_speed_chip"),
                    )

                    TvGlowCircleButton(
                        icon = thirdBottomIcon,
                        contentDescription = thirdBottomLabel,
                        active = if (isSeries) episodesPanelOpen else aspectActive,
                        focusRequester = thirdBottomFocusRequester,
                        onFocusChanged = { focused ->
                            if (focused) onUserInteraction()
                            focusedBelowPreview = if (focused) {
                                thirdBottomLabel to episodesOrAspectSummary
                            } else if (focusedBelowPreview?.first == thirdBottomLabel) {
                                null
                            } else {
                                focusedBelowPreview
                            }
                        },
                        onClick = { onOpenEpisodes() },
                        modifier = Modifier
                            .focusProperties {
                                up = seekBarFocusRequester
                                left = playbackFocusRequester
                            }
                            .testTag(if (isSeries) "player_episodes_button" else "player_aspect_button"),
                    )
                }

                AnimatedVisibility(
                    visible = focusedBelowPreview != null,
                    enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.94f),
                    exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.94f),
                ) {
                    focusedBelowPreview?.let { (label, detail) ->
                        TvBoxFocusPreviewPill(label = label, detail = detail)
                    }
                }
            }

            Text(
                text = if (seekFocused) {
                    "◄ ► Scrub (hold 2×/4×)  ·  OK Play/Pause  ·  Back to exit"
                } else {
                    "OK for options  ·  Back to exit"
                },
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = if (seekFocused) 0.72f else 0.48f),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TvBoxFocusPreviewPill(
    label: String,
    detail: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .widthIn(max = 300.dp)
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.62f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White,
            maxLines = 1,
        )
        if (detail.isNotBlank()) {
            AnimatedContent(
                targetState = detail,
                transitionSpec = { fadeIn(tween(120)) togetherWith fadeOut(tween(90)) },
                label = "tv_preview_detail",
            ) { current ->
                Text(
                    text = "· $current",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
