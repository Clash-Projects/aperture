package com.aperture.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aperture.app.domain.model.MediaItem
import com.aperture.app.ui.theme.ApertureColors
import com.aperture.app.domain.model.ApertureUiStyle
import com.aperture.app.ui.theme.ApertureMotion
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/** Filter, tab and season chip. The tap target stays 48dp although the pill is drawn smaller. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ApertureChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
) {
    val useGlass = LocalUseGlassUi.current
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    val isIos = LocalUiStyle.current == ApertureUiStyle.IOS
    val isLight = ApertureColors.IsLight
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val cornerPercent by animateIntAsState(
        targetValue = if (!isIos && (isExpressive || useGlass) && pressed) 32 else 50,
        animationSpec = ApertureMotion.spatialExpressiveBounce(),
        label = "chip_corner_morph",
    )
    val chipShape = if (!isIos && (isExpressive || useGlass)) RoundedCornerShape(percent = cornerPercent) else CircleShape
    val container by animateColorAsState(
        targetValue = when {
            isIos && selected && isLight -> Color(0xFF111216)
            isIos && selected -> ApertureColors.AccentWhite
            isIos && isLight -> Color(0xFFECEEF2)
            isIos -> Color(0xFF1E1E24)
            isExpressive && selected -> MaterialTheme.colorScheme.secondaryContainer
            isExpressive -> MaterialTheme.colorScheme.surfaceContainerLow
            selected -> ApertureColors.AccentWhite
            useGlass -> Color.White.copy(alpha = 0.045f)
            else -> ApertureColors.CharcoalElevated.copy(alpha = 0.72f)
        },
        animationSpec = ApertureMotion.effectsDefault(),
        label = "chip_container",
    )
    val content = when {
        isIos && selected && isLight -> Color.White
        isIos && selected -> ApertureColors.OnAccent
        isIos -> ApertureColors.TextPrimary
        isExpressive && selected -> MaterialTheme.colorScheme.onSecondaryContainer
        isExpressive -> MaterialTheme.colorScheme.onSurfaceVariant
        selected -> ApertureColors.OnAccent
        else -> ApertureColors.TextSecondary
    }
    // Outline carries the idle glass chip; M3 Expressive uses crisp outlineVariant; iOS uses flat borderless pills.
    val chipBorderBrush = if (!isIos && useGlass && !selected) {
        remember {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.24f),
                    Color.White.copy(alpha = 0.08f),
                ),
            )
        }
    } else {
        null
    }
    val expressiveBorderColor = if (isExpressive && !selected) MaterialTheme.colorScheme.outlineVariant else Color.Transparent
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .aperturePressScale(interaction)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onLongClick = onLongClick,
                onLongClickLabel = onLongClickLabel,
                onClick = onClick,
            )
            .semantics { this.selected = selected },
    ) {
        Row(
            modifier = Modifier
                .apertureFocusRing(shape = chipShape, borderWidth = 2.dp, interactionSource = interaction)
                .clip(chipShape)
                .background(container)
                .then(
                    when {
                        isExpressive && !selected -> Modifier.border(width = 1.dp, color = expressiveBorderColor, shape = chipShape)
                        chipBorderBrush != null -> Modifier.border(width = 0.7.dp, brush = chipBorderBrush, shape = chipShape)
                        else -> Modifier
                    },
                )
                .padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
            } else if (isExpressive && selected) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
            }
            Text(label, style = MaterialTheme.typography.labelLarge, color = content, maxLines = 1)
        }
    }
}

@Composable
fun PillButton(
    label: String,
    icon: ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    prominent: Boolean = false,
    enabled: Boolean = true,
    compact: Boolean = false,
) {
    val useGlass = LocalUseGlassUi.current
    val uiStyle = LocalUiStyle.current
    val isExpressive = uiStyle == ApertureUiStyle.EXPRESSIVE
    val isIos = uiStyle == ApertureUiStyle.IOS
    val isLight = ApertureColors.IsLight
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val cornerPercent by animateIntAsState(
        targetValue = if (!isIos && (isExpressive || useGlass) && pressed && enabled) 28 else 50,
        animationSpec = ApertureMotion.spatialExpressiveBounce(),
        label = "pill_button_corner",
    )
    val buttonShape = if (!isIos && (isExpressive || useGlass)) RoundedCornerShape(percent = cornerPercent) else CircleShape
    val secondaryGlassBorder = if (!isIos && useGlass && !prominent) {
        remember {
            BorderStroke(
                width = 0.75.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.30f),
                        Color.White.copy(alpha = 0.08f),
                    ),
                ),
            )
        }
    } else {
        null
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        shape = buttonShape,
        border = secondaryGlassBorder,
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            focusedElevation = 0.dp,
            hoveredElevation = 0.dp,
        ),
        colors = ButtonDefaults.buttonColors(
            containerColor = when {
                isIos && prominent && isLight -> Color(0xFF111216)
                isIos && prominent -> ApertureColors.AccentWhite
                isIos && isLight -> Color(0xFFECEEF2)
                isIos -> Color(0xFF23232A)
                isExpressive && prominent -> MaterialTheme.colorScheme.primary
                isExpressive -> MaterialTheme.colorScheme.secondaryContainer
                useGlass && prominent -> ApertureColors.AccentWhite
                useGlass -> Color.White.copy(alpha = 0.08f)
                prominent -> Color.White
                else -> Color.White.copy(alpha = 0.18f)
            },
            contentColor = when {
                isIos && prominent && isLight -> Color.White
                isIos && prominent -> ApertureColors.OnAccent
                isIos -> ApertureColors.TextPrimary
                isExpressive && prominent -> MaterialTheme.colorScheme.onPrimary
                isExpressive -> MaterialTheme.colorScheme.onSecondaryContainer
                useGlass && prominent -> ApertureColors.OnAccent
                prominent -> Color.Black
                else -> Color.White
            },
        ),
        contentPadding = PaddingValues(horizontal = if (compact) 16.dp else 20.dp),
        modifier = modifier
            .height(if (compact) 42.dp else 48.dp)
            .aperturePressScale(interaction)
            .apertureFocusRing(shape = buttonShape),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(if (compact) 18.dp else 21.dp))
            Spacer(Modifier.width(if (compact) 5.dp else 6.dp))
        }
        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

internal fun hasRating(rating: String): Boolean = (rating.toDoubleOrNull() ?: 0.0) > 0.0

/** "★ 8.9 · 2024 · Action · Drama" */
@Composable
fun TitleMetaLine(
    item: MediaItem,
    modifier: Modifier = Modifier,
    color: Color = ApertureColors.TextSecondary,
    maxGenres: Int = 3,
) {
    val details = (listOf(item.releaseYear) + item.genres.take(maxGenres)).filter { it.isNotBlank() }
    val rated = hasRating(item.rating)
    if (!rated && details.isEmpty()) return
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (rated) {
            Icon(Icons.Rounded.Star, contentDescription = "Rating", tint = ApertureColors.RatingGold, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(3.dp))
            Text(item.rating, style = MaterialTheme.typography.labelMedium, color = color)
            if (details.isNotEmpty()) Text("  ·  ", style = MaterialTheme.typography.labelMedium, color = color)
        }
        Text(
            text = details.joinToString("  ·  "),
            style = MaterialTheme.typography.labelMedium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun <T> SortMenuButton(
    selected: T,
    options: List<T>,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier
                .size(48.dp)
                .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Sort,
                contentDescription = "Sort, ${label(selected)}",
                tint = ApertureColors.TextPrimary,
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(20.dp),
            containerColor = ApertureColors.CharcoalElevated,
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(label(option), style = MaterialTheme.typography.bodyLarge) },
                    trailingIcon = if (option == selected) {
                        { Icon(Icons.Rounded.Check, contentDescription = "Selected", modifier = Modifier.size(18.dp)) }
                    } else {
                        null
                    },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

/** Keeps the clock and battery readable with a progressive backdrop blur once content scrolls behind them. */
@Composable
fun StatusBarScrim(
    listState: LazyListState,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
) {
    val baseColor = ApertureColors.PureBlack
    val isLight = ApertureColors.IsLight
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val isTv = LocalIsTv.current
    val isStatusBarBlurEnabled = LocalSubtleBlur.current && LocalStatusBarBlur.current
    if (!isTv && !isStatusBarBlurEnabled) return
    val useHazeBlur = hazeState != null && isStatusBarBlurEnabled && !isTv

    val targetAlpha by remember(listState) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) {
                1f
            } else {
                (listState.firstVisibleItemScrollOffset / 280f).coerceIn(0f, 1f)
            }
        }
    }
    val scrimAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = 180),
        label = "statusBarScrimAlpha",
    )

    if (useHazeBlur) {
        val hazeStyle = remember(baseColor, isLight) {
            HazeStyle(
                backgroundColor = baseColor,
                tints = listOf(HazeTint(baseColor.copy(alpha = if (isLight) 0.42f else 0.34f))),
                blurRadius = 20.dp,
                noiseFactor = 0f,
                fallbackTint = HazeTint(baseColor.copy(alpha = if (isLight) 0.88f else 0.86f)),
            )
        }
        val blurScrimBrush = remember(baseColor, isLight) {
            Brush.verticalGradient(
                0f to baseColor.copy(alpha = if (isLight) 0.46f else 0.40f),
                0.55f to baseColor.copy(alpha = if (isLight) 0.18f else 0.16f),
                1f to Color.Transparent,
            )
        }
        Box(
            modifier
                .fillMaxWidth()
                .wrapContentHeight(Alignment.Top)
                .requiredHeight(statusBarTop + 26.dp)
                .graphicsLayer { alpha = scrimAlpha }
                .hazeEffect(state = hazeState!!, style = hazeStyle) {
                    blurEnabled = true
                    progressive = HazeProgressive.verticalGradient(
                        easing = EaseIn,
                        startY = 0f,
                        startIntensity = 1f,
                        endY = Float.POSITIVE_INFINITY,
                        endIntensity = 0f,
                        preferPerformance = true,
                    )
                }
                .background(blurScrimBrush),
        )
    } else {
        val scrimBrush = remember(baseColor) {
            Brush.verticalGradient(
                0f to baseColor.copy(alpha = 0.94f),
                0.7f to baseColor.copy(alpha = 0.72f),
                1f to Color.Transparent,
            )
        }
        Box(
            modifier
                .fillMaxWidth()
                .wrapContentHeight(Alignment.Top)
                .requiredHeight(statusBarTop + 18.dp)
                .graphicsLayer { alpha = scrimAlpha }
                .background(scrimBrush),
        )
    }
}

/** Reading is slow enough for the screen to time out, so pages keep it awake. */
@Composable
fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}
