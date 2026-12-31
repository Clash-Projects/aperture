package com.aperture.app.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Replay30
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aperture.app.domain.model.ApertureUiStyle
import com.aperture.app.domain.model.PlayerUiScale
import com.aperture.app.domain.model.SkipSegment
import com.aperture.app.ui.components.ApertureLoadingIndicator
import com.aperture.app.ui.components.ApertureWavyProgressBar
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.components.LocalUiStyle
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.theme.ApertureColors
import com.aperture.app.ui.theme.ApertureMotion

val LocalPlayerUiScale = compositionLocalOf { PlayerUiScale.NORMAL }

@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    backgroundColor: Color = Color(0x9A0B0C10),
    content: @Composable () -> Unit,
) {
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    if (isExpressive) {
        val expressiveBg = if (backgroundColor == Color(0x9A0B0C10)) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            backgroundColor
        }
        Surface(
            modifier = modifier,
            shape = shape,
            color = expressiveBg,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            content = content,
        )
        return
    }
    val resolvedBg = backgroundColor
    val rimBase = Color.White
    val borderBrush = remember(rimBase) {
        Brush.verticalGradient(
            colors = listOf(
                rimBase.copy(alpha = 0.32f),
                Color.White.copy(alpha = 0.07f),
                rimBase.copy(alpha = 0.12f),
            ),
        )
    }
    val sheenBrush = remember(rimBase) {
        Brush.verticalGradient(
            colors = listOf(
                rimBase.copy(alpha = 0.075f),
                Color.White.copy(alpha = 0.01f),
                rimBase.copy(alpha = 0.025f),
            ),
        )
    }
    Surface(
        modifier = modifier.border(BorderStroke(0.75.dp, borderBrush), shape),
        shape = shape,
        color = resolvedBg,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Box(modifier = Modifier.background(sheenBrush), propagateMinConstraints = true) {
            content()
        }
    }
}

@Composable
fun ExpressivePlayerIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    iconSize: Dp = 22.dp,
    visualSize: Dp = 42.dp,
    showGlassCircle: Boolean = false,
    tint: Color = Color.White,
) {
    val isTv = LocalIsTv.current
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    val uiScale = LocalPlayerUiScale.current.factor
    val scaledVisualSize = visualSize * uiScale
    val scaledIconSize = iconSize * uiScale
    val touchSize = maxOf(48.dp, scaledVisualSize)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = if (isTv) {
        1f
    } else {
        val animated by animateFloatAsState(
            targetValue = if (pressed && enabled) 0.89f else 1f,
            animationSpec = if (isExpressive) ApertureMotion.spatialExpressiveBounce() else spring(stiffness = Spring.StiffnessMediumLow),
            label = "icon_press_scale",
        )
        animated
    }
    val expressiveCornerPercent by animateIntAsState(
        targetValue = if (pressed && enabled) 30 else 50,
        animationSpec = ApertureMotion.spatialExpressiveBounce(),
        label = "icon_expressive_corner",
    )
    val glassShape = if (isExpressive) RoundedCornerShape(percent = expressiveCornerPercent) else CircleShape

    IconButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier
            .size(touchSize)
            .then(if (isTv) Modifier else Modifier.scale(scale))
            .apertureFocusRing(shape = glassShape, borderWidth = 2.5.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(scaledVisualSize)
                .clip(glassShape)
                .then(
                    if (showGlassCircle) {
                        if (isExpressive) {
                            Modifier.background(
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = if (enabled) 1f else 0.38f),
                            )
                        } else {
                            Modifier
                                .background(Color.White.copy(alpha = 0.12f))
                                .border(
                                    0.75.dp,
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.28f),
                                            Color.White.copy(alpha = 0.08f),
                                        ),
                                    ),
                                    glassShape,
                                )
                        }
                    } else {
                        Modifier
                    },
                ),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (enabled) tint else tint.copy(alpha = 0.32f),
                modifier = Modifier.size(scaledIconSize),
            )
        }
    }
}

@Composable
fun ExpressiveGlassPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    active: Boolean = false,
) {
    val isTv = LocalIsTv.current
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    val uiScale = LocalPlayerUiScale.current.factor
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = if (isTv) {
        1f
    } else {
        val animated by animateFloatAsState(
            targetValue = if (pressed) 0.93f else 1f,
            animationSpec = if (isExpressive) ApertureMotion.spatialExpressiveBounce() else spring(stiffness = Spring.StiffnessMediumLow),
            label = "pill_press_scale",
        )
        animated
    }

    val pillShape = if (isExpressive && active) RoundedCornerShape((14f * uiScale).dp) else RoundedCornerShape(50)
    val contentTint = when {
        active && isExpressive -> MaterialTheme.colorScheme.onPrimaryContainer
        isExpressive -> MaterialTheme.colorScheme.onSurface
        else -> Color.White
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .then(if (isTv) Modifier else Modifier.scale(scale))
            .apertureFocusRing(shape = pillShape, borderWidth = 2.5.dp)
            .clip(pillShape)
            .background(
                when {
                    active && isExpressive -> MaterialTheme.colorScheme.primaryContainer
                    active -> Color.White.copy(alpha = 0.22f)
                    isExpressive -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f)
                    else -> Color(0x99121318)
                },
            )
            .then(
                if (isExpressive) {
                    Modifier
                } else {
                    Modifier.border(
                        0.75.dp,
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = if (active) 0.56f else 0.28f),
                                Color.White.copy(alpha = 0.08f),
                            ),
                        ),
                        pillShape,
                    )
                },
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = (12f * uiScale).dp, vertical = (6f * uiScale).dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy((5f * uiScale).dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentTint,
                    modifier = Modifier.size((15f * uiScale).dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = (12f * uiScale).sp,
                    lineHeight = (16f * uiScale).sp,
                ),
                fontWeight = FontWeight.SemiBold,
                color = contentTint,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun PlayerTopBar(
    title: String,
    subtitleInfo: String,
    qualityLabel: String,
    subtitleActive: Boolean,
    onBack: () -> Unit,
    onAudioClick: () -> Unit,
    onSubtitleClick: () -> Unit,
    onQualityClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
    isCasting: Boolean = false,
    onCastClick: (() -> Unit)? = null,
) {
    val uiScale = LocalPlayerUiScale.current.factor
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = (12f * uiScale).dp, vertical = (10f * uiScale).dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy((6f * uiScale).dp),
            modifier = Modifier.weight(1f),
        ) {
            ExpressivePlayerIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                onClick = onBack,
                iconSize = 24.dp,
                visualSize = 40.dp,
                modifier = Modifier.testTag("player_back_button"),
            )
            Column(modifier = Modifier.padding(end = (8f * uiScale).dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = (16f * uiScale).sp,
                        lineHeight = (22f * uiScale).sp,
                    ),
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitleInfo.isNotBlank()) {
                    Text(
                        text = subtitleInfo,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = (11f * uiScale).sp,
                            lineHeight = (15f * uiScale).sp,
                        ),
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy((2f * uiScale).dp),
        ) {
            ExpressiveGlassPill(
                label = qualityLabel.ifBlank { "Auto" },
                onClick = onQualityClick,
                modifier = Modifier.testTag("player_quality_chip"),
            )

            ExpressivePlayerIconButton(
                icon = Icons.Rounded.ClosedCaption,
                contentDescription = "Subtitles",
                onClick = onSubtitleClick,
                iconSize = 22.dp,
                visualSize = 38.dp,
                tint = if (subtitleActive) Color.White else Color.White.copy(alpha = 0.78f),
                modifier = Modifier.testTag("player_subtitle_button"),
            )

            ExpressivePlayerIconButton(
                icon = Icons.Rounded.Audiotrack,
                contentDescription = "Audio track",
                onClick = onAudioClick,
                iconSize = 22.dp,
                visualSize = 38.dp,
                modifier = Modifier.testTag("player_audio_button"),
            )

            if (onCastClick != null) {
                ExpressivePlayerIconButton(
                    icon = if (isCasting) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                    contentDescription = "Cast or mirror",
                    onClick = onCastClick,
                    iconSize = 22.dp,
                    visualSize = 38.dp,
                    tint = if (isCasting) ApertureColors.AccentWhite else Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.testTag("player_cast_button"),
                )
            }

            ExpressivePlayerIconButton(
                icon = Icons.Rounded.MoreVert,
                contentDescription = "More settings",
                onClick = onMoreClick,
                iconSize = 22.dp,
                visualSize = 38.dp,
                modifier = Modifier.testTag("player_more_button"),
            )
        }
    }
}

@Composable
fun PlayerCenterControls(
    isPlaying: Boolean,
    isSeries: Boolean,
    hasPrevEpisode: Boolean,
    hasNextEpisode: Boolean,
    onPrevEpisode: () -> Unit,
    onRewind10: () -> Unit,
    onPlayPause: () -> Unit,
    onForward10: () -> Unit,
    onNextEpisode: () -> Unit,
    modifier: Modifier = Modifier,
    isBuffering: Boolean = false,
    seekStepSeconds: Int = 10,
    playPauseFocusRequester: FocusRequester? = null,
) {
    val isTv = LocalIsTv.current
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    val uiScale = LocalPlayerUiScale.current.factor
    val playInteraction = remember { MutableInteractionSource() }
    val playPressed by playInteraction.collectIsPressedAsState()
    val playScale = if (isTv) {
        1f
    } else {
        val animated by animateFloatAsState(
            targetValue = if (playPressed) 0.89f else 1f,
            animationSpec = if (isExpressive) {
                ApertureMotion.spatialExpressiveBounce()
            } else {
                spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                )
            },
            label = "play_scale",
        )
        animated
    }
    val playCornerPercent by animateIntAsState(
        targetValue = if (isExpressive && isPlaying) 28 else 50,
        animationSpec = ApertureMotion.spatialExpressiveBounce(),
        label = "play_shape_morph",
    )
    val playButtonShape = RoundedCornerShape(percent = playCornerPercent)
    val playButtonSize = (if (isExpressive) 82f else 70f).times(uiScale).dp
    val centerGap = (if (isSeries) 10f else 20f).times(uiScale).dp

    Row(
        modifier = modifier.padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(centerGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isSeries) {
            ExpressivePlayerIconButton(
                icon = Icons.Rounded.SkipPrevious,
                contentDescription = "Previous Episode",
                enabled = hasPrevEpisode,
                onClick = onPrevEpisode,
                iconSize = if (isExpressive) 28.dp else 26.dp,
                visualSize = if (isExpressive) 48.dp else 44.dp,
                showGlassCircle = true,
                tint = if (isExpressive) ApertureColors.OnSecondaryContainer else Color.White,
                modifier = Modifier.testTag("player_prev_episode_button"),
            )
        }

        ExpressivePlayerIconButton(
            icon = when (seekStepSeconds) {
                5 -> Icons.Rounded.Replay5
                10 -> Icons.Rounded.Replay10
                30 -> Icons.Rounded.Replay30
                else -> Icons.Rounded.FastRewind
            },
            contentDescription = "Rewind $seekStepSeconds seconds",
            onClick = onRewind10,
            iconSize = if (isExpressive) 31.dp else 28.dp,
            visualSize = if (isExpressive) 54.dp else 48.dp,
            showGlassCircle = true,
            tint = if (isExpressive) ApertureColors.OnSecondaryContainer else Color.White,
            modifier = Modifier.testTag("player_rewind_button"),
        )

        if (isBuffering && isExpressive) {
            // Show pure M3 Expressive morphing loading indicator in place of Play/Pause so it is never hidden.
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(playButtonSize)
                    .then(if (playPauseFocusRequester != null) Modifier.focusRequester(playPauseFocusRequester) else Modifier)
                    .testTag("player_play_pause_loading"),
            ) {
                ApertureLoadingIndicator(
                    size = (64f * uiScale).dp,
                    contained = true,
                    color = ApertureColors.OnAccentContainer,
                )
            }
        } else {
            IconButton(
                onClick = onPlayPause,
                interactionSource = playInteraction,
                modifier = Modifier
                    .size(playButtonSize)
                    .then(if (isTv) Modifier else Modifier.scale(playScale))
                    .then(if (playPauseFocusRequester != null) Modifier.focusRequester(playPauseFocusRequester) else Modifier)
                    .apertureFocusRing(shape = playButtonShape, borderWidth = 3.dp)
                    .clip(playButtonShape)
                    .then(
                        if (isExpressive) {
                            Modifier.background(ApertureColors.AccentContainer.copy(alpha = 0.94f))
                        } else {
                            Modifier
                                .background(Color.White.copy(alpha = 0.20f))
                                .border(
                                    1.dp,
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.45f),
                                            Color.White.copy(alpha = 0.14f),
                                        ),
                                    ),
                                    playButtonShape,
                                )
                        },
                    )
                    .testTag("player_play_pause_button"),
            ) {
                if (isBuffering) {
                    ApertureLoadingIndicator(
                        size = (34f * uiScale).dp,
                        color = Color.White,
                        strokeWidth = 3.dp,
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = if (isExpressive) ApertureColors.OnAccentContainer else Color.White,
                        modifier = Modifier.size((if (isExpressive) 42f else 38f).times(uiScale).dp),
                    )
                }
            }
        }

        ExpressivePlayerIconButton(
            icon = when (seekStepSeconds) {
                5 -> Icons.Rounded.Forward5
                10 -> Icons.Rounded.Forward10
                30 -> Icons.Rounded.Forward30
                else -> Icons.Rounded.FastForward
            },
            contentDescription = "Forward $seekStepSeconds seconds",
            onClick = onForward10,
            iconSize = if (isExpressive) 31.dp else 28.dp,
            visualSize = if (isExpressive) 54.dp else 48.dp,
            showGlassCircle = true,
            tint = if (isExpressive) ApertureColors.OnSecondaryContainer else Color.White,
            modifier = Modifier.testTag("player_forward_button"),
        )

        if (isSeries) {
            ExpressivePlayerIconButton(
                icon = Icons.Rounded.SkipNext,
                contentDescription = "Next Episode",
                enabled = hasNextEpisode,
                onClick = onNextEpisode,
                iconSize = if (isExpressive) 28.dp else 26.dp,
                visualSize = if (isExpressive) 48.dp else 44.dp,
                showGlassCircle = true,
                tint = if (isExpressive) ApertureColors.OnSecondaryContainer else Color.White,
                modifier = Modifier.testTag("player_next_episode_button"),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerBottomBar(
    displayPosMs: Long,
    bufferedPosMs: Long,
    durationMs: Long,
    showRemainingTime: Boolean,
    isScrubbing: Boolean,
    playbackSpeed: Float,
    aspectMode: PlayerAspectMode,
    pipSupported: Boolean,
    onToggleRemainingTime: () -> Unit,
    onScrubStartOrChange: (Float) -> Unit,
    onScrubFinish: () -> Unit,
    onSpeedClick: () -> Unit,
    onLockClick: () -> Unit,
    onAspectClick: () -> Unit,
    onOrientationClick: () -> Unit,
    onPipClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = true,
    isSeries: Boolean = false,
    episodesPanelOpen: Boolean = false,
    onEpisodesClick: () -> Unit = {},
    isLive: Boolean = false,
    liveBehindEdgeMs: Long = 0L,
    onSeekToLiveEdge: () -> Unit = {},
    hasSwitchableStreams: Boolean = false,
    onOpenStreamsClick: () -> Unit = {},
) {
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    val uiScale = LocalPlayerUiScale.current.factor
    val bufFraction = if (durationMs > 0L) (bufferedPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val posFraction = if (durationMs > 0L) (displayPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val trackHeight = (if (isScrubbing) 5f else 3.5f).times(uiScale).dp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = (16f * uiScale).dp, vertical = (10f * uiScale).dp),
    ) {
        // Scrubbing preview pill above seekbar
        AnimatedVisibility(
            visible = isScrubbing && durationMs > 0L,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut() + scaleOut(targetScale = 0.92f),
            modifier = Modifier.align(Alignment.CenterHorizontally),
        ) {
            LiquidGlassSurface(
                shape = RoundedCornerShape(50),
                modifier = Modifier.padding(bottom = (6f * uiScale).dp),
            ) {
                val scrubPreviewText = if (isLive && durationMs > 0L) {
                    if (liveBehindEdgeMs <= LIVE_EDGE_THRESHOLD_MS) "LIVE" else "-${formatPlayerTime(liveBehindEdgeMs)}"
                } else {
                    formatPlayerTime(displayPosMs)
                }
                Text(
                    text = scrubPreviewText,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = (14f * uiScale).sp,
                        lineHeight = (18f * uiScale).sp,
                    ),
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier.padding(
                        horizontal = (14f * uiScale).dp,
                        vertical = (6f * uiScale).dp,
                    ),
                )
            }
        }

        // Row 1: Timestamp left, Speed & Aspect pill right (clean screenshot layout)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = (4f * uiScale).dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isLive) {
                val isBehindLive = liveBehindEdgeMs > LIVE_EDGE_THRESHOLD_MS
                val behindLabel = "-${formatPlayerTime(liveBehindEdgeMs)}"
                val liveBadgeDescription = if (isBehindLive) {
                    "${formatPlayerTime(liveBehindEdgeMs)} behind live. Tap to jump to live."
                } else {
                    "Playing live"
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isBehindLive) {
                        Color.Black.copy(alpha = 0.68f)
                    } else {
                        Color(0xFFD32F2F).copy(alpha = 0.90f)
                    },
                    border = if (isBehindLive) {
                        BorderStroke(1.dp, Color.White.copy(alpha = 0.28f))
                    } else {
                        null
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .apertureFocusRing(shape = RoundedCornerShape(50), borderWidth = 2.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onSeekToLiveEdge)
                        .semantics { contentDescription = liveBadgeDescription }
                        .testTag("player_live_badge"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = (10f * uiScale).dp, vertical = (5f * uiScale).dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size((7f * uiScale).dp)
                                .clip(CircleShape)
                                .background(
                                    if (isBehindLive) Color(0xFFFF5252).copy(alpha = 0.72f) else Color.White,
                                ),
                        )
                        if (isBehindLive) {
                            Text(
                                text = behindLabel,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = (11f * uiScale).sp,
                                    lineHeight = (14f * uiScale).sp,
                                ),
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                            Text(
                                text = "• LIVE",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = (10f * uiScale).sp,
                                    lineHeight = (13f * uiScale).sp,
                                ),
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White.copy(alpha = 0.68f),
                            )
                        } else {
                            Text(
                                text = "LIVE",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = (11f * uiScale).sp,
                                    lineHeight = (14f * uiScale).sp,
                                ),
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                        }
                    }
                }
            } else {
                val timeText = if (showRemainingTime && durationMs > 0L) {
                    "-${formatPlayerTime((durationMs - displayPosMs).coerceAtLeast(0L))} / ${formatPlayerTime(durationMs)}"
                } else {
                    "${formatPlayerTime(displayPosMs)} / ${formatPlayerTime(durationMs)}"
                }
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .apertureFocusRing(shape = RoundedCornerShape(8.dp), borderWidth = 2.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleRemainingTime)
                        .padding(horizontal = (4f * uiScale).dp, vertical = (4f * uiScale).dp)
                        .testTag("player_time_display"),
                ) {
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = (12f * uiScale).sp,
                            lineHeight = (16f * uiScale).sp,
                        ),
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.92f),
                    )
                }
                val loadedPct = (bufFraction * 100f).toInt().coerceIn(0, 100)
                if (durationMs > 0L && bufferedPosMs > displayPosMs + 1_000L && loadedPct > 0) {
                    Text(
                        text = "· $loadedPct% loaded",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = (10.5f * uiScale).sp,
                            lineHeight = (14f * uiScale).sp,
                            fontFeatureSettings = "tnum",
                        ),
                        color = Color.White.copy(alpha = 0.66f),
                        modifier = Modifier.padding(start = (4f * uiScale).dp),
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy((6f * uiScale).dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isLive && hasSwitchableStreams) {
                    ExpressiveGlassPill(
                        label = if (isSeries) "Servers" else "Channels",
                        icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                        onClick = onOpenStreamsClick,
                        active = false,
                        modifier = Modifier.testTag("player_live_channels_button"),
                    )
                }
                if (isSeries) {
                    ExpressiveGlassPill(
                        label = if (isLive) "Channels" else "Episodes",
                        icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                        onClick = onEpisodesClick,
                        active = episodesPanelOpen,
                        modifier = Modifier.testTag("player_episodes_button"),
                    )
                }
                if (!isLive) {
                    ExpressiveGlassPill(
                        label = formatSpeedLabel(playbackSpeed),
                        icon = Icons.Rounded.Speed,
                        onClick = onSpeedClick,
                        active = kotlin.math.abs(playbackSpeed - 1.0f) > 0.01f,
                        modifier = Modifier.testTag("player_speed_chip"),
                    )
                }
            }
        }

        // Row 2: Live solid line when non-seekable live, otherwise interactive Seek Bar (supports live DVR!)
        if (isLive && durationMs <= 0L) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height((16f * uiScale).dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = (6f * uiScale).dp)
                        .height(trackHeight)
                        .clip(CircleShape)
                        .background(Color(0xFFE53935).copy(alpha = 0.80f)),
                )
            }
        } else Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height((if (isExpressive) 38f else 34f).times(uiScale).dp),
        ) {
            if (isExpressive && !isLive) {
                // Single unified M3 Expressive wavy seekbar with high-contrast inline buffered segment.
                ApertureWavyProgressBar(
                    progress = posFraction,
                    bufferedProgress = bufFraction,
                    animateWave = isPlaying && !isScrubbing,
                    height = (18f * uiScale).dp,
                    strokeWidth = (if (isScrubbing) 4.8f else 4.0f).times(uiScale).dp,
                    waveAmplitude = (if (isScrubbing) 1.6f else 3.0f).times(uiScale).dp,
                    wavelength = (28f * uiScale).dp,
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                    bufferedColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.50f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = (6f * uiScale).dp),
                )
            } else {
                // Classic linear base + high-contrast buffered track
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = (6f * uiScale).dp)
                        .height(trackHeight)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(bufFraction)
                            .fillMaxHeight()
                            .background(Color.White.copy(alpha = 0.58f)),
                    )
                }
            }

            Slider(
                value = posFraction,
                onValueChange = onScrubStartOrChange,
                onValueChangeFinished = onScrubFinish,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = when {
                        isLive -> Color(0xFFE53935)
                        isExpressive -> Color.Transparent
                        else -> Color.White
                    },
                    inactiveTrackColor = Color.Transparent,
                ),
                thumb = {
                    if (isExpressive) {
                        // Authentic M3 Expressive vertical pill handle (4dp × 32dp, narrows to 2.5dp when scrubbing)
                        val handleHeight by animateFloatAsState(
                            targetValue = (if (isScrubbing) 36f else 32f) * uiScale,
                            animationSpec = ApertureMotion.spatialExpressiveBounce(),
                            label = "expressive_thumb_height",
                        )
                        val handleWidth by animateFloatAsState(
                            targetValue = (if (isScrubbing) 2.5f else 4.0f) * uiScale,
                            animationSpec = ApertureMotion.spatialExpressiveBounce(),
                            label = "expressive_thumb_width",
                        )
                        Box(
                            modifier = Modifier
                                .size(width = handleWidth.dp, height = handleHeight.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    } else {
                        val thumbSize by animateFloatAsState(
                            targetValue = (if (isScrubbing) 18f else 13f) * uiScale,
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            label = "thumb_size",
                        )
                        Box(
                            modifier = Modifier
                                .size(thumbSize.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                                .border(1.5.dp, Color.Black.copy(alpha = 0.25f), CircleShape),
                        )
                    }
                },
                track = { sliderState ->
                    SliderDefaults.Track(
                        sliderState = sliderState,
                        colors = SliderDefaults.colors(
                            activeTrackColor = when {
                                isLive -> Color(0xFFE53935)
                                isExpressive -> Color.Transparent
                                else -> Color.White
                            },
                            inactiveTrackColor = Color.Transparent,
                        ),
                        drawStopIndicator = null,
                        thumbTrackGapSize = 0.dp,
                        modifier = Modifier.height(trackHeight),
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .apertureFocusRing(shape = RoundedCornerShape(12.dp), borderWidth = 2.dp)
                    .testTag("player_seek_slider"),
            )
        }

        // Row 3: Quick action icons below seekbar (Lock, Aspect, Orientation, PiP, Settings)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy((2f * uiScale).dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ExpressivePlayerIconButton(
                    icon = Icons.Rounded.LockOpen,
                    contentDescription = "Lock screen",
                    onClick = onLockClick,
                    iconSize = 20.dp,
                    visualSize = 36.dp,
                    modifier = Modifier.testTag("player_lock_button"),
                )
                ExpressivePlayerIconButton(
                    icon = Icons.Rounded.ScreenRotation,
                    contentDescription = "Toggle screen orientation",
                    onClick = onOrientationClick,
                    iconSize = 20.dp,
                    visualSize = 36.dp,
                    modifier = Modifier.testTag("player_orientation_button"),
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy((2f * uiScale).dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (pipSupported) {
                    ExpressivePlayerIconButton(
                        icon = Icons.Rounded.PictureInPictureAlt,
                        contentDescription = "Picture-in-Picture",
                        onClick = onPipClick,
                        iconSize = 20.dp,
                        visualSize = 36.dp,
                        modifier = Modifier.testTag("player_pip_button"),
                    )
                }
                ExpressiveGlassPill(
                    label = aspectMode.label,
                    icon = Icons.Rounded.AspectRatio,
                    onClick = onAspectClick,
                    modifier = Modifier.testTag("player_aspect_button"),
                )
            }
        }
    }
}

@Composable
fun ScreenLockOverlay(
    isLocked: Boolean,
    showUnlockControls: Boolean,
    onUnlock: () -> Unit,
    onTapLockBadge: () -> Unit,
    modifier: Modifier = Modifier,
    currentPosMs: Long = 0L,
    bufferedPosMs: Long = 0L,
    durationMs: Long = 0L,
    isLive: Boolean = false,
    isPlaying: Boolean = false,
) {
    if (!isLocked) return
    val uiScale = LocalPlayerUiScale.current.factor
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    val posFraction = if (durationMs > 0L) (currentPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val bufFraction = if (durationMs > 0L) (bufferedPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val showLockedSeekbar = durationMs > 0L || isLive
    val bottomBarOffset = if (showLockedSeekbar) (62f * uiScale).dp else (18f * uiScale).dp

    Box(modifier = modifier.fillMaxSize()) {
        // Persistent small lock indicator sitting cleanly above the locked seekbar
        val badgeAlpha by animateFloatAsState(
            targetValue = if (showUnlockControls) 0.95f else 0.42f,
            label = "lock_badge_alpha",
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(start = (18f * uiScale).dp, bottom = bottomBarOffset),
        ) {
            LiquidGlassSurface(
                shape = CircleShape,
                backgroundColor = Color(0x99101114).copy(alpha = badgeAlpha),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable(onClick = onTapLockBadge)
                    .testTag("player_lock_indicator"),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size((40f * uiScale).dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Screen is locked",
                        tint = Color.White.copy(alpha = badgeAlpha),
                        modifier = Modifier.size((18f * uiScale).dp),
                    )
                }
            }
        }

        // Dedicated unlock pill when tapped
        AnimatedVisibility(
            visible = showUnlockControls,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut() + scaleOut(targetScale = 0.92f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = bottomBarOffset + (8f * uiScale).dp),
        ) {
            LiquidGlassSurface(
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onUnlock)
                    .testTag("player_unlock_button"),
            ) {
                Row(
                    modifier = Modifier.padding(
                        horizontal = (20f * uiScale).dp,
                        vertical = (12f * uiScale).dp,
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((8f * uiScale).dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LockOpen,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size((18f * uiScale).dp),
                    )
                    Text(
                        text = "Tap to Unlock",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = (14f * uiScale).sp,
                            lineHeight = (18f * uiScale).sp,
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }
        }

        // Persistent read-only seekbar visible even while screen lock is turned on (shows loaded progress)
        if (showLockedSeekbar) {
            val barAlpha by animateFloatAsState(
                targetValue = if (showUnlockControls) 0.96f else 0.72f,
                label = "locked_seekbar_alpha",
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = (18f * uiScale).dp, vertical = (10f * uiScale).dp)
                    .graphicsLayer { alpha = barAlpha }
                    .testTag("player_locked_seekbar"),
                verticalArrangement = Arrangement.spacedBy((4f * uiScale).dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val leftLabel = if (isLive && durationMs <= 0L) {
                        "LIVE"
                    } else {
                        "${formatPlayerTime(currentPosMs)} / ${formatPlayerTime(durationMs)}"
                    }
                    Text(
                        text = leftLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = (11f * uiScale).sp,
                            fontFeatureSettings = "tnum",
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.90f),
                    )
                    val loadedPct = (bufFraction * 100f).toInt().coerceIn(0, 100)
                    if (!isLive && durationMs > 0L && loadedPct > 0) {
                        Text(
                            text = "$loadedPct% loaded",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = (10.5f * uiScale).sp,
                                fontFeatureSettings = "tnum",
                            ),
                            color = Color.White.copy(alpha = 0.72f),
                        )
                    }
                }
                if (isLive && durationMs <= 0L) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((3.5f * uiScale).dp)
                            .clip(CircleShape)
                            .background(Color(0xFFE53935).copy(alpha = 0.85f)),
                    )
                } else if (isExpressive && !isLive) {
                    ApertureWavyProgressBar(
                        progress = posFraction,
                        bufferedProgress = bufFraction,
                        animateWave = isPlaying,
                        height = (12f * uiScale).dp,
                        strokeWidth = (3.4f * uiScale).dp,
                        waveAmplitude = (2.2f * uiScale).dp,
                        wavelength = (24f * uiScale).dp,
                        color = ApertureColors.AccentWhite,
                        trackColor = Color.White.copy(alpha = 0.16f),
                        bufferedColor = ApertureColors.AccentWhite.copy(alpha = 0.60f),
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((3.5f * uiScale).dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(bufFraction)
                                .fillMaxHeight()
                                .background(Color.White.copy(alpha = 0.58f)),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(posFraction)
                                .fillMaxHeight()
                                .background(if (isLive) Color(0xFFE53935) else Color.White),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GestureFeedbackOverlays(
    doubleTapState: Pair<Boolean, Int>?, // isLeft to cumulativeSeconds
    isHorizontalSeeking: Boolean,
    scrubPosMs: Long,
    horizontalSeekOffsetMs: Long,
    durationMs: Long,
    gestureHudLabel: String?,
    gestureHudFraction: Float,
    gestureHudIsBrightness: Boolean,
    toastMessage: String?,
    modifier: Modifier = Modifier,
) {
    val uiScale = LocalPlayerUiScale.current.factor

    Box(modifier = modifier.fillMaxSize()) {
        // Double-tap seek feedback
        AnimatedVisibility(
            visible = doubleTapState != null,
            enter = fadeIn() + scaleIn(initialScale = 0.9f),
            exit = fadeOut() + scaleOut(targetScale = 0.9f),
            modifier = Modifier.fillMaxSize(),
        ) {
            doubleTapState?.let { (isLeft, seconds) ->
                Box(modifier = Modifier.fillMaxSize()) {
                    LiquidGlassSurface(
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .align(if (isLeft) Alignment.CenterStart else Alignment.CenterEnd)
                            .padding(horizontal = (48f * uiScale).dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                horizontal = (20f * uiScale).dp,
                                vertical = (12f * uiScale).dp,
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy((8f * uiScale).dp),
                        ) {
                            Icon(
                                imageVector = if (isLeft) Icons.Rounded.FastRewind else Icons.Rounded.FastForward,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size((22f * uiScale).dp),
                            )
                            Text(
                                text = if (isLeft) "-${seconds}s" else "+${seconds}s",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = (16f * uiScale).sp,
                                    lineHeight = (20f * uiScale).sp,
                                ),
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }

        // Horizontal swipe seek HUD
        AnimatedVisibility(
            visible = isHorizontalSeeking && durationMs > 0L,
            enter = fadeIn() + scaleIn(initialScale = 0.94f),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = (56f * uiScale).dp),
        ) {
            val sign = if (horizontalSeekOffsetMs >= 0L) "+" else "-"
            val absSec = kotlin.math.abs(horizontalSeekOffsetMs) / 1000L
            LiquidGlassSurface(shape = RoundedCornerShape((20f * uiScale).dp)) {
                Column(
                    modifier = Modifier
                        .widthIn(min = (160f * uiScale).dp)
                        .padding(horizontal = (18f * uiScale).dp, vertical = (10f * uiScale).dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy((4f * uiScale).dp),
                ) {
                    Text(
                        text = formatPlayerTime(scrubPosMs),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = (16f * uiScale).sp,
                            lineHeight = (20f * uiScale).sp,
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                    Text(
                        text = "$sign${absSec}s",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = (12f * uiScale).sp,
                            lineHeight = (16f * uiScale).sp,
                        ),
                        color = Color.White.copy(alpha = 0.72f),
                    )
                }
            }
        }

        // Volume / Brightness HUD
        AnimatedVisibility(
            visible = gestureHudLabel != null,
            enter = fadeIn() + scaleIn(initialScale = 0.94f),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = (56f * uiScale).dp),
        ) {
            LiquidGlassSurface(
                shape = RoundedCornerShape((18f * uiScale).dp),
                modifier = Modifier.width((184f * uiScale).dp),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = (14f * uiScale).dp, vertical = (10f * uiScale).dp),
                    verticalArrangement = Arrangement.spacedBy((7f * uiScale).dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy((6f * uiScale).dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (gestureHudIsBrightness) {
                                    Icons.Rounded.BrightnessHigh
                                } else {
                                    Icons.AutoMirrored.Rounded.VolumeUp
                                },
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size((18f * uiScale).dp),
                            )
                            Text(
                                text = if (gestureHudIsBrightness) "Brightness" else "Volume",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = (12f * uiScale).sp,
                                    lineHeight = (16f * uiScale).sp,
                                ),
                                color = Color.White.copy(alpha = 0.8f),
                            )
                        }
                        Text(
                            text = gestureHudLabel.orEmpty(),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = (12f * uiScale).sp,
                                lineHeight = (16f * uiScale).sp,
                            ),
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                    ApertureWavyProgressBar(
                        progress = gestureHudFraction.coerceIn(0f, 1f),
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.22f),
                        height = (10f * uiScale).dp,
                        strokeWidth = (3.2f * uiScale).dp,
                        waveAmplitude = (2f * uiScale).dp,
                        wavelength = (18f * uiScale).dp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // Transient status toast (e.g., Aspect Ratio: Zoom, Subtitle delay)
        AnimatedVisibility(
            visible = toastMessage != null && !isHorizontalSeeking && gestureHudLabel == null,
            enter = fadeIn() + scaleIn(initialScale = 0.94f),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = (56f * uiScale).dp),
        ) {
            LiquidGlassSurface(shape = RoundedCornerShape(50)) {
                Text(
                    text = toastMessage.orEmpty(),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = (14f * uiScale).sp,
                        lineHeight = (18f * uiScale).sp,
                    ),
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = (16f * uiScale).dp, vertical = (8f * uiScale).dp),
                )
            }
        }
    }
}

@Composable
fun SkipSegmentOverlay(
    segment: SkipSegment?,
    controlsVisible: Boolean,
    onSkip: (SkipSegment) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isTv = LocalIsTv.current
    val uiScale = LocalPlayerUiScale.current.factor
    val bottomClearance = when {
        controlsVisible && isTv -> 148.dp
        controlsVisible -> (128f * uiScale + if (uiScale > 1f) 24f else 0f).dp
        isTv -> 36.dp
        else -> (26f * uiScale).dp
    }
    AnimatedVisibility(
        visible = segment != null,
        enter = fadeIn() + scaleIn(initialScale = 0.92f),
        exit = fadeOut() + scaleOut(targetScale = 0.92f),
        modifier = modifier
            .navigationBarsPadding()
            .padding(end = (18f * uiScale).dp, bottom = bottomClearance),
    ) {
        segment?.let { seg ->
            LiquidGlassSurface(
                shape = RoundedCornerShape(50),
                backgroundColor = Color(0xD916181E),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(50))
                    .apertureFocusRing(shape = RoundedCornerShape(50), borderWidth = 2.dp)
                    .clickable { onSkip(seg) }
                    .testTag("player_skip_segment_button"),
            ) {
                Row(
                    modifier = Modifier.padding(
                        horizontal = (18f * uiScale).dp,
                        vertical = (10f * uiScale).dp,
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((6f * uiScale).dp),
                ) {
                    Text(
                        text = seg.label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = (14f * uiScale).sp,
                            lineHeight = (18f * uiScale).sp,
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size((18f * uiScale).dp),
                    )
                }
            }
        }
    }
}

@Composable
fun NextEpisodeCountdownCard(
    nextEpisodeNumber: Int,
    countdownSeconds: Int,
    controlsVisible: Boolean,
    onCancel: () -> Unit,
    onPlayNext: () -> Unit,
    modifier: Modifier = Modifier,
    nextEpisodeTitle: String? = null,
) {
    val isTv = LocalIsTv.current
    val uiScale = LocalPlayerUiScale.current.factor
    val bottomClearance = when {
        controlsVisible && isTv -> 148.dp
        controlsVisible -> (132f * uiScale + if (uiScale > 1f) 24f else 0f).dp
        isTv -> 36.dp
        else -> (26f * uiScale).dp
    }
    AnimatedVisibility(
        visible = countdownSeconds > 0,
        enter = fadeIn() + scaleIn(initialScale = 0.94f),
        exit = fadeOut(),
        modifier = modifier
            .navigationBarsPadding()
            .padding(end = (18f * uiScale).dp, bottom = bottomClearance),
    ) {
        LiquidGlassSurface(shape = RoundedCornerShape((18f * uiScale).dp)) {
            Column(
                modifier = Modifier.padding((14f * uiScale).dp),
                verticalArrangement = Arrangement.spacedBy((8f * uiScale).dp),
            ) {
                Text(
                    text = "Next: Episode $nextEpisodeNumber in ${countdownSeconds}s",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = (16f * uiScale).sp,
                        lineHeight = (20f * uiScale).sp,
                    ),
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
                if (!nextEpisodeTitle.isNullOrBlank()) {
                    Text(
                        text = nextEpisodeTitle,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = (12f * uiScale).sp,
                            lineHeight = (16f * uiScale).sp,
                        ),
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy((8f * uiScale).dp)) {
                    OutlinedButton(
                        onClick = onCancel,
                        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.28f)),
                        modifier = Modifier.testTag("player_cancel_next_episode"),
                    ) {
                        Text(
                            text = "Cancel",
                            color = ApertureColors.TextSecondary,
                            fontSize = (13f * uiScale).sp,
                        )
                    }
                    Button(
                        onClick = onPlayNext,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black,
                        ),
                        modifier = Modifier.testTag("player_play_next_episode"),
                    ) {
                        Text(
                            text = "Play Next",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = (13f * uiScale).sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SyncedSubtitleOverlay(
    text: String,
    fontSizeSp: Float,
    backgroundStyle: SubtitleBackgroundStyle,
    textColor: Color,
    controlsVisible: Boolean,
    modifier: Modifier = Modifier,
) {
    if (text.isBlank()) return
    val isTv = LocalIsTv.current
    val uiScale = LocalPlayerUiScale.current.factor
    val bottomClearance = when {
        controlsVisible && isTv -> 144.dp
        controlsVisible -> (128f * uiScale + if (uiScale > 1f) 24f else 0f).dp
        isTv -> 32.dp
        else -> 22.dp
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(
                start = 28.dp,
                end = 28.dp,
                bottom = bottomClearance,
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val bgModifier = when (backgroundStyle) {
            SubtitleBackgroundStyle.NONE -> Modifier
            SubtitleBackgroundStyle.TRANSLUCENT -> Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black.copy(alpha = 0.56f))
                .padding(horizontal = 12.dp, vertical = 5.dp)
            SubtitleBackgroundStyle.SOLID -> Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.86f))
                .padding(horizontal = 12.dp, vertical = 5.dp)
        }
        Text(
            text = text,
            color = textColor,
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp * 1.28f).sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge.copy(
                shadow = androidx.compose.ui.graphics.Shadow(
                    color = Color.Black,
                    offset = androidx.compose.ui.geometry.Offset(1.5f, 1.5f),
                    blurRadius = 4f,
                )
            ),
            modifier = bgModifier,
        )
    }
}

internal const val LIVE_EDGE_THRESHOLD_MS = 5_000L

/**
 * Returns how many milliseconds playback is currently behind the live edge (0L when at live or not live).
 * Prefers ExoPlayer's window defaultPositionMs so streams with natural broadcast latency still read LIVE
 * until the viewer actually pauses or rewinds.
 */
internal fun computeLiveBehindEdgeMs(
    isLive: Boolean,
    windowDefaultPosMs: Long,
    currentPosMs: Long,
    durationMs: Long,
    currentLiveOffsetMs: Long,
    timeUnsetMs: Long = Long.MIN_VALUE + 1L,
): Long {
    if (!isLive) return 0L
    val safePos = currentPosMs.coerceAtLeast(0L)
    if (windowDefaultPosMs != timeUnsetMs && windowDefaultPosMs > 0L) {
        return (windowDefaultPosMs - safePos).coerceAtLeast(0L)
    }
    if (durationMs > 0L) {
        return (durationMs - safePos).coerceAtLeast(0L)
    }
    if (currentLiveOffsetMs != timeUnsetMs && currentLiveOffsetMs > 0L) {
        return currentLiveOffsetMs
    }
    return 0L
}

fun formatPlayerTime(ms: Long): String {
    if (ms <= 0L) return "00:00"
    val totalSecs = ms / 1000L
    val hrs = totalSecs / 3600L
    val mins = (totalSecs % 3600L) / 60L
    val secs = totalSecs % 60L
    return if (hrs > 0) {
        "%d:%02d:%02d".format(hrs, mins, secs)
    } else {
        "%02d:%02d".format(mins, secs)
    }
}

fun formatSpeedLabel(speed: Float): String {
    val rounded = ((speed * 100f).toInt()) / 100f
    return if (rounded % 1f == 0f) {
        "${rounded.toInt()}.0x"
    } else if ((rounded * 10f) % 1f == 0f) {
        "${rounded}x"
    } else {
        "%.2fx".format(rounded)
    }
}
