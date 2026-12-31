package com.aperture.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.aperture.app.domain.model.ApertureUiStyle
import com.aperture.app.ui.theme.ApertureColors
import com.aperture.app.ui.theme.ApertureMotion
import kotlin.math.roundToInt

/**
 * Returns the Material 3 Expressive segmented/grouped list card corner shape
 * for an item at [index] within a group of [count] items.
 * - Single item: fully rounded [outerRadius] on all corners
 * - First item: [outerRadius] on top, [innerRadius] on bottom
 * - Middle item: [innerRadius] on all corners
 * - Last item: [innerRadius] on top, [outerRadius] on bottom
 */
fun expressiveSegmentedShape(
    index: Int,
    count: Int,
    outerRadius: Dp = 24.dp,
    innerRadius: Dp = 6.dp,
): Shape = when {
    count <= 1 -> RoundedCornerShape(outerRadius)
    index == 0 -> RoundedCornerShape(
        topStart = outerRadius,
        topEnd = outerRadius,
        bottomStart = innerRadius,
        bottomEnd = innerRadius,
    )
    index == count - 1 -> RoundedCornerShape(
        topStart = innerRadius,
        topEnd = innerRadius,
        bottomStart = outerRadius,
        bottomEnd = outerRadius,
    )
    else -> RoundedCornerShape(innerRadius)
}

/**
 * Adaptive Switch that renders the authentic **Material 3 Expressive** toggle
 * (52×32dp track, 2dp outline border when unchecked, spring-animated thumb with
 * Check/Close glyphs and 28dp press expansion) when [LocalUiStyle] is
 * [ApertureUiStyle.EXPRESSIVE], and delegates straight to the caller's exact
 * [Switch] configuration for all other UI styles.
 */
@Composable
fun ApertureSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    thumbContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    colors: SwitchColors = SwitchDefaults.colors(),
    interactionSource: MutableInteractionSource? = null,
    showUncheckedIcon: Boolean = true,
) {
    if (LocalUiStyle.current != ApertureUiStyle.EXPRESSIVE) {
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = modifier,
            thumbContent = thumbContent,
            enabled = enabled,
            colors = colors,
            interactionSource = interactionSource,
        )
        return
    }

    val resolvedInteraction = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by resolvedInteraction.collectIsPressedAsState()
    val scheme = MaterialTheme.colorScheme

    val trackColor by animateColorAsState(
        targetValue = when {
            !enabled && checked -> scheme.onSurface.copy(alpha = 0.12f)
            !enabled -> scheme.surfaceContainerHighest.copy(alpha = 0.12f)
            checked -> scheme.primary
            else -> scheme.surfaceContainerHighest
        },
        animationSpec = ApertureMotion.effectsDefault(),
        label = "m3e_switch_track",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            !enabled && !checked -> scheme.onSurface.copy(alpha = 0.12f)
            checked -> Color.Transparent
            else -> scheme.outline
        },
        animationSpec = ApertureMotion.effectsDefault(),
        label = "m3e_switch_border",
    )
    val thumbColor by animateColorAsState(
        targetValue = when {
            !enabled && checked -> scheme.surface
            !enabled -> scheme.onSurface.copy(alpha = 0.38f)
            checked -> scheme.onPrimary
            else -> scheme.outline
        },
        animationSpec = ApertureMotion.effectsDefault(),
        label = "m3e_switch_thumb",
    )
    val iconTint by animateColorAsState(
        targetValue = when {
            !enabled && checked -> scheme.onSurface.copy(alpha = 0.38f)
            !enabled -> scheme.surfaceContainerHighest.copy(alpha = 0.38f)
            checked -> scheme.primary
            else -> scheme.surfaceContainerHighest
        },
        animationSpec = ApertureMotion.effectsDefault(),
        label = "m3e_switch_icon",
    )

    val trackWidth = 52.dp
    val trackHeight = 32.dp
    val targetThumbSize = when {
        pressed && enabled -> 28.dp
        checked -> 24.dp
        showUncheckedIcon -> 24.dp
        else -> 16.dp
    }
    val thumbSize by animateDpAsState(
        targetValue = targetThumbSize,
        animationSpec = ApertureMotion.spatialExpressiveBounce(),
        label = "m3e_switch_thumb_size",
    )
    val thumbOffsetX by animateDpAsState(
        targetValue = if (checked) {
            trackWidth - thumbSize - 4.dp
        } else {
            if (thumbSize <= 18.dp) 8.dp else 4.dp
        },
        animationSpec = ApertureMotion.spatialExpressiveBounce(),
        label = "m3e_switch_thumb_offset",
    )
    val stateLayerAlpha by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.14f else 0f,
        animationSpec = ApertureMotion.effectsDefault(),
        label = "m3e_switch_state_layer",
    )

    val clickModifier = if (onCheckedChange != null) {
        Modifier.clickable(
            interactionSource = resolvedInteraction,
            indication = null,
            enabled = enabled,
            role = Role.Switch,
            onClick = { onCheckedChange(!checked) },
        )
    } else {
        Modifier
    }

    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .defaultMinSize(minWidth = trackWidth, minHeight = 48.dp)
            .semantics {
                role = Role.Switch
                toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
            }
            .then(clickModifier),
    ) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .size(width = trackWidth, height = trackHeight)
                .clip(CircleShape)
                .background(trackColor)
                .then(
                    if (!checked) {
                        Modifier.border(width = 2.dp, color = borderColor, shape = CircleShape)
                    } else {
                        Modifier
                    },
                ),
        ) {}
        // Circular press halo (M3 Expressive state layer) sits outside the track clip
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .offset(x = thumbOffsetX - (40.dp - thumbSize) / 2)
                .size(40.dp)
                .clip(CircleShape)
                .background(
                    (if (checked) scheme.primary else scheme.onSurface).copy(alpha = stateLayerAlpha),
                ),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(thumbSize)
                    .clip(CircleShape)
                    .background(thumbColor),
            ) {
                if (thumbContent != null) {
                    thumbContent()
                } else if (checked) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(16.dp),
                    )
                } else if (showUncheckedIcon) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

/**
 * Adaptive Slider that renders the authentic **Material 3 Expressive** thick slider
 * (16dp pill track with tight 2dp inner corners facing a 6dp handle gap, 4dp × 44dp
 * vertical pill handle that narrows on drag, end-of-track 4dp stop indicator dot,
 * discrete step ticks, and optional floating value bubble) when [LocalUiStyle] is
 * [ApertureUiStyle.EXPRESSIVE], and delegates straight to the caller's exact [Slider]
 * for all other UI styles.
 */
@Composable
fun ApertureSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    colors: SliderColors = SliderDefaults.colors(),
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    trackHeight: Dp = 16.dp,
    handleHeight: Dp = 44.dp,
    activeColor: Color = Color.Unspecified,
    inactiveColor: Color = Color.Unspecified,
    handleColor: Color = Color.Unspecified,
    stopIndicatorColor: Color = Color.Unspecified,
    valueLabel: ((Float) -> String)? = null,
) {
    if (LocalUiStyle.current != ApertureUiStyle.EXPRESSIVE) {
        Slider(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier,
            enabled = enabled,
            valueRange = valueRange,
            steps = steps,
            onValueChangeFinished = onValueChangeFinished,
            colors = colors,
            interactionSource = interactionSource,
        )
        return
    }

    val scheme = MaterialTheme.colorScheme
    val resolvedActive = if (activeColor != Color.Unspecified) activeColor else scheme.primary
    val resolvedInactive = if (inactiveColor != Color.Unspecified) inactiveColor else scheme.secondaryContainer
    val resolvedHandle = if (handleColor != Color.Unspecified) handleColor else scheme.primary
    val resolvedStop = if (stopIndicatorColor != Color.Unspecified) stopIndicatorColor else scheme.primary

    val span = (valueRange.endInclusive - valueRange.start).takeIf { it > 0f } ?: 1f
    val clampedValue = value.coerceIn(valueRange.start, valueRange.endInclusive)
    val fraction = ((clampedValue - valueRange.start) / span).coerceIn(0f, 1f)

    var isDragging by remember { mutableStateOf(false) }
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnFinished by rememberUpdatedState(onValueChangeFinished)
    val latestRange by rememberUpdatedState(valueRange)
    val latestSteps by rememberUpdatedState(steps)

    fun fractionToValue(rawFraction: Float): Float {
        val f = rawFraction.coerceIn(0f, 1f)
        val snapped = if (latestSteps > 0) {
            val segments = latestSteps + 1
            (f * segments).roundToInt().toFloat() / segments
        } else {
            f
        }
        return latestRange.start + snapped * (latestRange.endInclusive - latestRange.start)
    }

    val handleWidth by animateDpAsState(
        targetValue = if (isDragging && enabled) 2.5.dp else 4.dp,
        animationSpec = ApertureMotion.spatialExpressiveBounce(),
        label = "m3e_slider_handle_width",
    )
    val animatedHandleHeight by animateDpAsState(
        targetValue = if (isDragging && enabled) (handleHeight + 2.dp) else handleHeight,
        animationSpec = ApertureMotion.spatialExpressiveBounce(),
        label = "m3e_slider_handle_height",
    )
    val gapWidth = 6.dp
    val innerCorner = 2.dp
    val outerCorner = trackHeight / 2f
    val contentAlpha = if (enabled) 1f else 0.38f

    val density = LocalDensity.current

    BoxWithConstraints(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = maxOf(48.dp, handleHeight + 4.dp))
            .alpha(contentAlpha)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(clampedValue, valueRange, steps)
                if (enabled) {
                    setProgress { target ->
                        val next = target.coerceIn(valueRange.start, valueRange.endInclusive)
                        onValueChange(next)
                        onValueChangeFinished?.invoke()
                        true
                    }
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    val usable = size.width.toFloat().coerceAtLeast(1f)
                    latestOnValueChange(fractionToValue(offset.x / usable))
                    latestOnFinished?.invoke()
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { start ->
                        isDragging = true
                        val usable = size.width.toFloat().coerceAtLeast(1f)
                        latestOnValueChange(fractionToValue(start.x / usable))
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val usable = size.width.toFloat().coerceAtLeast(1f)
                        latestOnValueChange(fractionToValue(change.position.x / usable))
                    },
                    onDragEnd = {
                        isDragging = false
                        latestOnFinished?.invoke()
                    },
                    onDragCancel = {
                        isDragging = false
                        latestOnFinished?.invoke()
                    },
                )
            },
    ) {
        val totalWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val handleWpx = with(density) { handleWidth.toPx() }
        val gapPx = with(density) { gapWidth.toPx() }
        val padX = handleWpx / 2f
        val usablePx = (totalWidthPx - handleWpx).coerceAtLeast(1f)
        val handleCenterX = padX + fraction * usablePx

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(maxOf(trackHeight, animatedHandleHeight)),
        ) {
            val cy = size.height / 2f
            val tHeight = trackHeight.toPx()
            val tTop = cy - tHeight / 2f
            val outerR = CornerRadius(outerCorner.toPx(), outerCorner.toPx())
            val innerR = CornerRadius(innerCorner.toPx(), innerCorner.toPx())

            val activeEnd = (handleCenterX - handleWpx / 2f - gapPx).coerceAtLeast(0f)
            val inactiveStart = (handleCenterX + handleWpx / 2f + gapPx).coerceAtMost(size.width)

            // Active track segment (pill outer-left, tight 2dp inner-right)
            if (activeEnd > 1f) {
                val activePath = Path().apply {
                    addRoundRect(
                        RoundRect(
                            rect = Rect(0f, tTop, activeEnd, tTop + tHeight),
                            topLeft = outerR,
                            bottomLeft = outerR,
                            topRight = if (activeEnd >= outerCorner.toPx()) innerR else outerR,
                            bottomRight = if (activeEnd >= outerCorner.toPx()) innerR else outerR,
                        ),
                    )
                }
                drawPath(path = activePath, color = resolvedActive)
            }

            // Inactive track segment (tight 2dp inner-left, pill outer-right)
            if (inactiveStart < size.width - 1f) {
                val inactiveWidth = size.width - inactiveStart
                val inactivePath = Path().apply {
                    addRoundRect(
                        RoundRect(
                            rect = Rect(inactiveStart, tTop, size.width, tTop + tHeight),
                            topLeft = if (inactiveWidth >= outerCorner.toPx()) innerR else outerR,
                            bottomLeft = if (inactiveWidth >= outerCorner.toPx()) innerR else outerR,
                            topRight = outerR,
                            bottomRight = outerR,
                        ),
                    )
                }
                drawPath(path = inactivePath, color = resolvedInactive)
            }

            // Discrete step tick dots (M3 Expressive 4dp circles)
            if (steps > 0) {
                val segments = steps + 1
                val dotRadius = 2.dp.toPx()
                for (i in 1 until segments) {
                    val dotX = padX + (i.toFloat() / segments) * usablePx
                    if (dotX < activeEnd - dotRadius * 2f) {
                        drawCircle(
                            color = scheme.onPrimary.copy(alpha = 0.72f),
                            radius = dotRadius,
                            center = Offset(dotX, cy),
                        )
                    } else if (dotX > inactiveStart + dotRadius * 2f) {
                        drawCircle(
                            color = scheme.onSecondaryContainer.copy(alpha = 0.55f),
                            radius = dotRadius,
                            center = Offset(dotX, cy),
                        )
                    }
                }
            }

            // End-of-track stop indicator dot (M3 Expressive 4dp circle)
            if (fraction < 0.985f && inactiveStart < size.width - 8.dp.toPx()) {
                val dotR = 2.dp.toPx()
                drawCircle(
                    color = resolvedStop,
                    radius = dotR,
                    center = Offset(size.width - (tHeight / 2f).coerceAtLeast(dotR * 2f), cy),
                )
            }

            // Vertical pill handle (4dp × 44dp, thins to 2.5dp when dragging)
            val hW = handleWidth.toPx()
            val hH = animatedHandleHeight.toPx()
            drawRoundRect(
                color = resolvedHandle,
                topLeft = Offset(handleCenterX - hW / 2f, cy - hH / 2f),
                size = Size(hW, hH),
                cornerRadius = CornerRadius(hW / 2f, hW / 2f),
            )
        }

        // Optional floating value pill bubble while dragging
        if (valueLabel != null) {
            AnimatedVisibility(
                visible = isDragging && enabled,
                enter = fadeIn() + scaleIn(initialScale = 0.7f, animationSpec = ApertureMotion.spatialExpressiveBounce()),
                exit = fadeOut() + scaleOut(targetScale = 0.7f),
                modifier = Modifier.offset {
                    val labelX = (handleCenterX - with(density) { 26.dp.toPx() })
                        .coerceIn(0f, (totalWidthPx - with(density) { 52.dp.toPx() }).coerceAtLeast(0f))
                    IntOffset(
                        x = labelX.roundToInt(),
                        y = -with(density) { 38.dp.toPx() }.roundToInt(),
                    )
                },
            ) {
                Surface(
                    shape = CircleShape,
                    color = scheme.primary,
                    contentColor = scheme.onPrimary,
                    shadowElevation = 2.dp,
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .width(52.dp)
                            .height(30.dp)
                            .padding(horizontal = 6.dp),
                    ) {
                        Text(
                            text = valueLabel(clampedValue),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
