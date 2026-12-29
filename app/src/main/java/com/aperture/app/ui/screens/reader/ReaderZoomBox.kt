package com.aperture.app.ui.screens.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.aperture.app.ui.theme.ApertureColors
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure zoom math helpers shared across every Manga & Novel reader mode.
 */
internal object ReaderZoomMath {
    const val MIN_SCALE = 1f
    const val MAX_SCALE = 4f
    const val DOUBLE_TAP_SCALE = 2.25f
    const val ZOOMED_THRESHOLD = 1.02f
    const val BUTTON_STEP = 0.25f

    fun clampScale(scale: Float): Float = scale.coerceIn(MIN_SCALE, MAX_SCALE)

    fun isZoomed(scale: Float): Boolean = scale > ZOOMED_THRESHOLD

    fun computeNextDoubleTapScale(
        currentScale: Float,
        zoomTarget: Float = DOUBLE_TAP_SCALE,
    ): Float = if (isZoomed(currentScale)) MIN_SCALE else clampScale(zoomTarget)

    fun stepZoom(currentScale: Float, delta: Float): Float =
        clampScale(((currentScale + delta) * 20f).roundToInt() / 20f)

    fun clampPanOffset(
        offset: Offset,
        containerWidth: Float,
        containerHeight: Float,
        scale: Float,
    ): Offset {
        if (containerWidth <= 0f || containerHeight <= 0f || scale <= ZOOMED_THRESHOLD) {
            return Offset.Zero
        }
        val maxX = (containerWidth * (scale - 1f)) / 2f
        val maxY = (containerHeight * (scale - 1f)) / 2f
        return Offset(
            x = offset.x.coerceIn(-maxX, maxX),
            y = offset.y.coerceIn(-maxY, maxY),
        )
    }

    fun formatZoomPercent(scale: Float): String = "${(clampScale(scale) * 100f).roundToInt()}%"
}

/**
 * Hoisted zoom controller so both touch gestures (pinch / double-tap / pan)
 * and HUD / Settings Bar buttons (-, 100%, +) work identically on every mode.
 */
@Stable
class ReaderZoomController(initialScale: Float = 1f) {
    var scale by mutableFloatStateOf(ReaderZoomMath.clampScale(initialScale))
        internal set
    var offset by mutableStateOf(Offset.Zero)
        internal set
    internal var containerSize by mutableStateOf(IntSize.Zero)

    val isZoomed: Boolean
        get() = ReaderZoomMath.isZoomed(scale)

    fun setZoom(nextScale: Float) {
        val clamped = ReaderZoomMath.clampScale(nextScale)
        scale = clamped
        offset = ReaderZoomMath.clampPanOffset(
            offset = offset,
            containerWidth = containerSize.width.toFloat(),
            containerHeight = containerSize.height.toFloat(),
            scale = clamped,
        )
    }

    fun zoomIn() = setZoom(ReaderZoomMath.stepZoom(scale, ReaderZoomMath.BUTTON_STEP))

    fun zoomOut() = setZoom(ReaderZoomMath.stepZoom(scale, -ReaderZoomMath.BUTTON_STEP))

    fun reset() {
        scale = ReaderZoomMath.MIN_SCALE
        offset = Offset.Zero
    }

    fun toggleDoubleTap(tapPosition: Offset? = null) {
        val nextScale = ReaderZoomMath.computeNextDoubleTapScale(scale)
        if (!ReaderZoomMath.isZoomed(nextScale)) {
            reset()
        } else {
            val w = containerSize.width.toFloat()
            val h = containerSize.height.toFloat()
            val targetOffset = if (tapPosition != null && w > 0f && h > 0f) {
                val dx = (w / 2f - tapPosition.x) * (nextScale - 1f) * 0.65f
                val dy = (h / 2f - tapPosition.y) * (nextScale - 1f) * 0.65f
                ReaderZoomMath.clampPanOffset(Offset(dx, dy), w, h, nextScale)
            } else {
                Offset.Zero
            }
            scale = nextScale
            offset = targetOffset
        }
    }

    internal fun applyPinchAndPan(zoomChange: Float, panChange: Offset) {
        val nextScale = ReaderZoomMath.clampScale(scale * zoomChange)
        val nextOffset = ReaderZoomMath.clampPanOffset(
            offset = offset + panChange,
            containerWidth = containerSize.width.toFloat(),
            containerHeight = containerSize.height.toFloat(),
            scale = nextScale,
        )
        scale = nextScale
        offset = nextOffset
    }
}

@Composable
fun rememberReaderZoomController(): ReaderZoomController = remember { ReaderZoomController() }

/**
 * Reusable zoom/pan container for every Manga & Novel reading mode:
 * - 2-finger pinch zooms smoothly between 100% and 400%.
 * - Single-finger pan activates only when zoomed in (> 102%), leaving scrolling/swiping
 *   completely untouched at 100%.
 * - Optional double-tap zoom toggle and single-tap callback (forwarded cleanly with zero conflict).
 * - Displays a crisp floating glass zoom-reset badge whenever zoomed.
 */
@Composable
fun ReaderZoomBox(
    controller: ReaderZoomController,
    modifier: Modifier = Modifier,
    enableDoubleTap: Boolean = true,
    showZoomBadge: Boolean = true,
    onTap: ((Offset, IntSize) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val tapModifier = if (onTap != null || enableDoubleTap) {
        Modifier.pointerInput(onTap, enableDoubleTap, controller) {
            detectTapGestures(
                onTap = if (onTap != null) {
                    { tapOffset -> onTap(tapOffset, controller.containerSize) }
                } else {
                    null
                },
                onDoubleTap = if (enableDoubleTap) {
                    { tapOffset -> controller.toggleDoubleTap(tapOffset) }
                } else {
                    null
                },
            )
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { size ->
                controller.containerSize = size
                if (controller.isZoomed) {
                    controller.offset = ReaderZoomMath.clampPanOffset(
                        offset = controller.offset,
                        containerWidth = size.width.toFloat(),
                        containerHeight = size.height.toFloat(),
                        scale = controller.scale,
                    )
                }
            }
            .pointerInput(controller) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pointerCount = event.changes.count { it.pressed }
                        if (pointerCount >= 2 || controller.isZoomed) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val centroidSize = event.calculateCentroidSize(useCurrent = false)
                            if (pointerCount >= 2 && (abs(1f - zoomChange) > 0.004f || centroidSize > 0f)) {
                                controller.applyPinchAndPan(zoomChange = zoomChange, panChange = panChange)
                                event.changes.forEach { change ->
                                    if (change.positionChanged()) change.consume()
                                }
                            } else if (controller.isZoomed && panChange != Offset.Zero) {
                                controller.applyPinchAndPan(zoomChange = 1f, panChange = panChange)
                                event.changes.forEach { change ->
                                    if (change.positionChanged()) change.consume()
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .then(tapModifier),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = controller.scale
                    scaleY = controller.scale
                    translationX = controller.offset.x
                    translationY = controller.offset.y
                },
        ) {
            content()
        }

        AnimatedVisibility(
            visible = showZoomBadge && controller.isZoomed,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 64.dp, end = 12.dp),
        ) {
            ZoomResetPill(
                scale = controller.scale,
                onReset = { controller.reset() },
            )
        }
    }
}

@Composable
internal fun ZoomResetPill(
    scale: Float,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0xCC0D0E13))
            .border(1.dp, ApertureColors.GlassBorderSubtle, RoundedCornerShape(999.dp))
            .clickable(onClick = onReset)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.ZoomOut,
            contentDescription = "Reset zoom",
            tint = Color.White,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = "${ReaderZoomMath.formatZoomPercent(scale)} · Reset",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
        )
    }
}

/**
 * Compact zoom controls row for Reader Settings Bars (works on touch, mouse, and TV D-pad).
 */
@Composable
internal fun ReaderZoomControlsRow(
    controller: ReaderZoomController,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(ApertureColors.CharcoalElevated)
                .clickable(enabled = controller.scale > ReaderZoomMath.MIN_SCALE + 0.01f) {
                    controller.zoomOut()
                }
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.ZoomOut,
                contentDescription = "Zoom out",
                tint = if (controller.scale > ReaderZoomMath.MIN_SCALE + 0.01f) {
                    ApertureColors.TextPrimary
                } else {
                    ApertureColors.TextTertiary
                },
                modifier = Modifier.size(18.dp),
            )
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(
                    if (controller.isZoomed) ApertureColors.AccentWhite else ApertureColors.CharcoalElevated,
                )
                .clickable { controller.reset() }
                .padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            Text(
                text = ReaderZoomMath.formatZoomPercent(controller.scale),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (controller.isZoomed) ApertureColors.OnAccent else ApertureColors.TextPrimary,
            )
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(ApertureColors.CharcoalElevated)
                .clickable(enabled = controller.scale < ReaderZoomMath.MAX_SCALE - 0.01f) {
                    controller.zoomIn()
                }
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.ZoomIn,
                contentDescription = "Zoom in",
                tint = if (controller.scale < ReaderZoomMath.MAX_SCALE - 0.01f) {
                    ApertureColors.TextPrimary
                } else {
                    ApertureColors.TextTertiary
                },
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
