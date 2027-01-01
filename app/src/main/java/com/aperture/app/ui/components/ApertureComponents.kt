package com.aperture.app.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import kotlin.random.Random
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import kotlinx.coroutines.yield
import com.aperture.app.BuildConfig
import com.aperture.app.R
import com.aperture.app.data.local.WatchProgressEntity
import com.aperture.app.domain.model.ApertureUiStyle
import com.aperture.app.domain.model.ContentSafetyFilter
import com.aperture.app.domain.model.ExpressiveColorTheme
import com.aperture.app.domain.model.MediaItem
import com.aperture.app.ui.theme.ApertureColors
import com.aperture.app.ui.theme.ApertureMotion

val LocalAllowNsfw = compositionLocalOf { false }

val LocalIsTv = compositionLocalOf { false }

@Immutable
data class TvNavMenuState(
    val currentRoute: String,
    val currentLabel: String,
    val currentIcon: ImageVector,
    val onSelectHome: () -> Unit,
    val onSelectSaved: () -> Unit,
    val onSelectSettings: () -> Unit,
    val onSelectSearch: () -> Unit,
)

val LocalTvNavMenu = compositionLocalOf<TvNavMenuState?> { null }

/**
 * Compact dark-frosted top-left corner menu pill for Android TV.
 * Opens a small rounded dropdown anchored in the top-left corner containing
 * Home, Search, Saved, and Settings.
 */
@Composable
fun TvCornerNavMenuButton(
    modifier: Modifier = Modifier,
) {
    if (!LocalIsTv.current) return
    val navState = LocalTvNavMenu.current ?: return
    var expanded by remember { mutableStateOf(false) }
    var pillFocused by remember { mutableStateOf(false) }
    var suppressAutoOpen by remember { mutableStateOf(false) }
    var allowAutoOpen by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val homeRequester = remember { FocusRequester() }
    val searchRequester = remember { FocusRequester() }
    val savedRequester = remember { FocusRequester() }
    val settingsRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(700L)
        allowAutoOpen = true
    }
    val pillScale by animateFloatAsState(
        targetValue = if (pillFocused || expanded) 1.10f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "tv_corner_nav_pill_scale",
    )

    LaunchedEffect(expanded) {
        if (expanded) {
            yield()
            val target = when (navState.currentRoute) {
                "search" -> searchRequester
                "library" -> savedRequester
                "settings" -> settingsRequester
                else -> homeRequester
            }
            runCatching { target.requestFocus() }
        }
    }

    Box(modifier = modifier) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .onFocusChanged { focusState ->
                    val isNowFocused = focusState.isFocused
                    if (isNowFocused && !pillFocused) {
                        if (suppressAutoOpen) {
                            suppressAutoOpen = false
                        } else if (allowAutoOpen && !expanded) {
                            expanded = true
                        }
                    } else if (!isNowFocused && !expanded) {
                        suppressAutoOpen = false
                    }
                    pillFocused = isNowFocused
                }
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = { expanded = !expanded },
                )
                .testTag("tv_corner_nav_button"),
        ) {
            Row(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = pillScale
                        scaleY = pillScale
                        shadowElevation = if (pillFocused || expanded) 12.dp.toPx() else 0f
                        shape = CircleShape
                        clip = false
                    }
                    .clip(CircleShape)
                    .background(
                        if (pillFocused || expanded) Color(0xD91A1C24) else Color.Black.copy(alpha = 0.65f),
                    )
                    .border(
                        width = 0.75.dp,
                        color = Color.White.copy(alpha = if (pillFocused || expanded) 0.36f else 0.22f),
                        shape = CircleShape,
                    )
                    .heightIn(min = 40.dp)
                    .padding(start = 12.dp, end = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = navState.currentIcon,
                    contentDescription = navState.currentLabel,
                    tint = Color.White,
                    modifier = Modifier.size(17.dp),
                )
                Text(
                    text = navState.currentLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Open navigation menu",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = {
                suppressAutoOpen = true
                expanded = false
            },
            shape = RoundedCornerShape(26.dp),
            containerColor = Color(0xFC0E0F14),
            border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.24f)),
            modifier = Modifier
                .widthIn(min = 172.dp)
                .testTag("tv_corner_nav_menu"),
        ) {
            val menuItems = listOf(
                Triple("home", "Home", Icons.Rounded.Home) to (navState.onSelectHome to homeRequester),
                Triple("search", "Search", Icons.Rounded.Search) to (navState.onSelectSearch to searchRequester),
                Triple("library", "Saved", Icons.Rounded.Bookmark) to (navState.onSelectSaved to savedRequester),
                Triple("settings", "Settings", Icons.Rounded.Settings) to (navState.onSelectSettings to settingsRequester),
            )
            menuItems.forEach { (meta, actionAndRequester) ->
                val (route, label, icon) = meta
                val (onSelect, requester) = actionAndRequester
                val selected = navState.currentRoute == route
                val itemShape = CircleShape
                var itemFocused by remember { mutableStateOf(false) }
                val itemScale by animateFloatAsState(
                    targetValue = if (itemFocused) 1.07f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                    label = "tv_nav_item_scale_$route",
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (selected || itemFocused) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected || itemFocused) Color.White else ApertureColors.TextSecondary,
                            maxLines = 1,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (selected || itemFocused) Color.White else ApertureColors.TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    onClick = {
                        suppressAutoOpen = true
                        expanded = false
                        onSelect()
                    },
                    modifier = Modifier
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .focusRequester(requester)
                        .onFocusChanged { itemFocused = it.isFocused }
                        .graphicsLayer {
                            scaleX = itemScale
                            scaleY = itemScale
                        }
                        .clip(itemShape)
                        .then(
                            when {
                                itemFocused -> Modifier.background(Color.White.copy(alpha = 0.18f), itemShape)
                                selected -> Modifier.background(Color.White.copy(alpha = 0.10f), itemShape)
                                else -> Modifier
                            },
                        )
                        .testTag("tv_nav_$route"),
                )
            }
        }
    }
}

/**
 * TV-only preview key handler for [OutlinedTextField]s so D-pad UP / DOWN exits the
 * text input cleanly instead of getting trapped in cursor/IME handling.
 */
fun Modifier.tvDpadVerticalFocusExit(
    hideKeyboardOnExit: Boolean = true,
): Modifier = composed {
    if (!LocalIsTv.current) return@composed this
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    this.onPreviewKeyEvent { keyEvent ->
        if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        when (keyEvent.nativeKeyEvent.keyCode) {
            AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
                if (hideKeyboardOnExit) keyboard?.hide()
                focusManager.moveFocus(FocusDirection.Down)
                true
            }
            AndroidKeyEvent.KEYCODE_DPAD_UP -> {
                if (hideKeyboardOnExit) keyboard?.hide()
                focusManager.moveFocus(FocusDirection.Up)
                true
            }
            else -> false
        }
    }
}

/**
 * True when running the dedicated TV flavor APK, OR on a device reporting
 * television UI mode / Leanback feature.
 */
fun isTelevisionDevice(context: Context): Boolean {
    if (BuildConfig.IS_TV_BUILD) return true
    val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    val isUiTv = uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
    val hasLeanback = context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    return isUiTv || hasLeanback
}

/**
 * TV-only [BringIntoViewSpec] that replaces Compose Foundation's automatic Leanback
 * pivot spec (which aligns focused items to 30% of the viewport even when already visible,
 * shifting vertical pages downward during horizontal D-pad navigation).
 *
 * Returns 0f whenever the target fits inside the viewport (within a 1px rounding tolerance),
 * and scrolls only the minimal distance needed when a focused item is genuinely off-screen.
 */
@OptIn(ExperimentalFoundationApi::class)
internal object TvMinimalBringIntoViewSpec : BringIntoViewSpec {
    private const val TOLERANCE_PX = 1f

    override fun calculateScrollDistance(
        offset: Float,
        size: Float,
        containerSize: Float,
    ): Float {
        if (containerSize <= 0f || size <= 0f) return 0f

        val trailingEdge = offset + size
        return when {
            offset >= -TOLERANCE_PX && trailingEdge <= containerSize + TOLERANCE_PX -> 0f
            size >= containerSize && offset <= TOLERANCE_PX && trailingEdge >= containerSize - TOLERANCE_PX -> 0f
            size >= containerSize -> if (offset > 0f) offset else trailingEdge - containerSize
            offset < 0f -> offset
            else -> trailingEdge - containerSize
        }
    }
}

val LocalUseGlassUi = compositionLocalOf { true }

val LocalUiStyle = compositionLocalOf { ApertureUiStyle.EXPRESSIVE }

val LocalExpressiveColorTheme = compositionLocalOf { ExpressiveColorTheme.DYNAMIC }

val LocalSubtleBlur = compositionLocalOf { true }

val LocalPredictiveGesturesEnabled = compositionLocalOf { true }

val LocalNavBlur = compositionLocalOf { true }

val LocalStatusBarBlur = compositionLocalOf { true }

fun adaptivePosterColumns(availableWidth: Dp): Int =
    ((availableWidth - 22.dp) / 122.dp).toInt().coerceIn(3, 9)

fun adaptiveContinueWatchingColumns(availableWidth: Dp): Int =
    ((availableWidth - 40.dp) / 260.dp).toInt().coerceIn(2, 4)

/**
 * Focus indicator for Android TV / Google TV D-pad or hardware keyboard.
 * - On TV: removes the hard white border outline and instead smoothly scales the
 *   focused element up slightly and brightens it with a soft highlight + elevation
 *   (keeping wide rows gentler so they never clip against TV overscan edges).
 * - On phone/tablet: keeps the crisp keyboard focus outline.
 */
fun Modifier.apertureFocusRing(
    shape: Shape = RoundedCornerShape(14.dp),
    focusedScale: Float = 1.07f,
    focusedBorderColor: Color = Color.Unspecified,
    borderWidth: Dp = 2.5.dp,
    // Needed when the ring is drawn inside the focusable element, which reports no focus to its children.
    interactionSource: InteractionSource? = null,
): Modifier = composed {
    var hasOwnFocus by remember { mutableStateOf(false) }
    val isFocused = hasOwnFocus || interactionSource?.collectIsFocusedAsState()?.value == true
    val isTv = LocalIsTv.current
    if (isTv) {
        var widthPx by remember { mutableStateOf(0) }
        val wideThresholdPx = with(LocalDensity.current) { 300.dp.toPx() }
        val targetScale = when {
            !isFocused -> 1f
            widthPx > wideThresholdPx -> 1.022f
            else -> focusedScale.coerceAtLeast(1.06f)
        }
        val scale by animateFloatAsState(
            targetValue = targetScale,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium,
            ),
            label = "tv_focus_scale",
        )
        return@composed this
            .onSizeChanged { size -> if (widthPx != size.width) widthPx = size.width }
            .zIndex(if (isFocused) 1f else 0f)
            .onFocusChanged { focusState ->
                val next = focusState.isFocused || focusState.hasFocus
                if (hasOwnFocus != next) hasOwnFocus = next
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                if (isFocused) {
                    shadowElevation = if (widthPx > wideThresholdPx) 8.dp.toPx() else 12.dp.toPx()
                    this.shape = shape
                    clip = false
                }
            }
            .drawWithContent {
                drawContent()
                if (isFocused) {
                    val outline = shape.createOutline(size, layoutDirection, this)
                    drawOutline(
                        outline = outline,
                        color = Color.White.copy(alpha = 0.16f),
                    )
                }
            }
    }
    val resolvedFocusedColor = if (focusedBorderColor == Color.Unspecified) {
        ApertureColors.AccentWhite
    } else {
        focusedBorderColor
    }
    this
        .onFocusChanged { focusState ->
            val next = focusState.isFocused || focusState.hasFocus
            if (hasOwnFocus != next) hasOwnFocus = next
        }
        .drawWithContent {
            drawContent()
            if (isFocused) {
                val outline = shape.createOutline(size, layoutDirection, this)
                val strokePx = borderWidth.toPx()
                // Subtle dark halo behind the bright ring keeps it unmistakable over bright posters too
                drawOutline(
                    outline = outline,
                    color = Color.Black.copy(alpha = 0.65f),
                    style = Stroke(width = strokePx + 2.dp.toPx()),
                )
                drawOutline(
                    outline = outline,
                    color = resolvedFocusedColor,
                    style = Stroke(width = strokePx),
                )
            }
        }
}

/**
 * Smooth GPU-only scale + elevation zoom for TV poster focus. Replaces the heavy
 * white outline on poster cards so focused artwork feels premium and pops above neighbors
 * without triggering layout re-measures.
 */
fun Modifier.aperturePosterFocusScale(
    interactionSource: InteractionSource,
    shape: Shape = RoundedCornerShape(18.dp),
    focusedScale: Float = 1.09f,
    isFocusedOverride: Boolean? = null,
): Modifier = composed {
    val isFocused = isFocusedOverride ?: interactionSource.collectIsFocusedAsState().value
    val scale by animateFloatAsState(
        targetValue = if (isFocused) focusedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "poster_focus_scale",
    )
    this
        .zIndex(if (isFocused) 1f else 0f)
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            shadowElevation = if (isFocused) 14.dp.toPx() else 0f
            this.shape = shape
            clip = false
        }
}

/**
 * Gently scales up the entire TV content row when any poster inside it holds D-pad focus,
 * and elevates its z-order so it sits above neighboring rows. Uses GPU-only graphicsLayer
 * scaling so row focus changes never trigger layout re-measures.
 */
fun Modifier.tvFocusRowScale(
    focusedScale: Float = 1.03f,
): Modifier = composed {
    var rowHasFocus by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (rowHasFocus) focusedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "tv_row_focus_scale",
    )
    this
        .zIndex(if (rowHasFocus) 1f else 0f)
        .onFocusChanged { state ->
            val next = state.hasFocus
            if (rowHasFocus != next) rowHasFocus = next
        }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
}

fun Modifier.aperturePressScale(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = 0.97f,
): Modifier = composed {
    val isTv = LocalIsTv.current
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    if (!enabled || isTv) return@composed this
    val isPressed by interactionSource.collectIsPressedAsState()
    val targetPressedScale = if (isExpressive && pressedScale == 0.97f) 0.955f else pressedScale
    val scale by animateFloatAsState(
        targetValue = if (isPressed) targetPressedScale else 1f,
        animationSpec = if (isExpressive) {
            ApertureMotion.spatialExpressiveBounce()
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow,
            )
        },
        label = "aperture_press_scale",
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    backgroundColor: Color = Color.Unspecified,
    borderColor: Color = Color.Unspecified,
    content: @Composable () -> Unit,
) {
    val useGlass = LocalUseGlassUi.current
    val uiStyle = LocalUiStyle.current
    val subtleBlur = LocalSubtleBlur.current
    val isExpressive = uiStyle == ApertureUiStyle.EXPRESSIVE
    val isIos = uiStyle == ApertureUiStyle.IOS
    val isDefaultBg = backgroundColor == Color.Unspecified || backgroundColor == ApertureColors.GlassSurface
    val isDefaultBorder = borderColor == Color.Unspecified || borderColor == ApertureColors.GlassBorder
    if (isExpressive) {
        val expressiveShape = if (shape == RoundedCornerShape(20.dp)) RoundedCornerShape(24.dp) else shape
        val expressiveBg = if (isDefaultBg) MaterialTheme.colorScheme.surfaceContainer else backgroundColor
        Surface(
            modifier = modifier,
            shape = expressiveShape,
            color = expressiveBg,
            contentColor = ApertureColors.TextPrimary,
            border = if (isDefaultBorder) null else BorderStroke(1.dp, borderColor),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            content = content,
        )
        return
    }
    val resolvedShape = when {
        isIos && shape == RoundedCornerShape(20.dp) -> RoundedCornerShape(22.dp)
        useGlass && shape == RoundedCornerShape(20.dp) -> RoundedCornerShape(22.dp)
        else -> shape
    }
    val resolvedBackground = when {
        isIos && isDefaultBg -> ApertureColors.Charcoal
        useGlass && isDefaultBg -> Color(0x660B0C10)
        isDefaultBg -> ApertureColors.GlassSurface
        else -> backgroundColor
    }
    val topBorderAlpha = when {
        isIos -> 0.08f
        isExpressive && subtleBlur -> 0.36f
        useGlass -> 0.30f
        else -> 0.16f
    }
    val bottomBorderAlpha = when {
        isIos -> 0.05f
        isExpressive && subtleBlur -> 0.16f
        useGlass -> 0.12f
        else -> 0.08f
    }
    val accentBorderBase = if (isExpressive) ApertureColors.AccentWhite else Color.White
    val cachedBorderBrush = remember(useGlass, isExpressive, isIos, subtleBlur, accentBorderBase) {
        if (!isIos && useGlass) {
            Brush.verticalGradient(
                colors = listOf(
                    accentBorderBase.copy(alpha = topBorderAlpha),
                    Color.White.copy(alpha = 0.07f),
                    accentBorderBase.copy(alpha = bottomBorderAlpha),
                ),
            )
        } else {
            null
        }
    }
    val cachedSheenBrush = remember(useGlass, isExpressive, isIos, subtleBlur, accentBorderBase) {
        if (!isIos && useGlass) {
            Brush.verticalGradient(
                colors = listOf(
                    accentBorderBase.copy(alpha = if (isExpressive && subtleBlur) 0.10f else 0.085f),
                    Color.White.copy(alpha = 0.015f),
                    accentBorderBase.copy(alpha = if (isExpressive) 0.04f else 0.03f),
                ),
            )
        } else {
            null
        }
    }
    val resolvedBorderColor = when {
        isIos && isDefaultBorder -> ApertureColors.GlassBorderSubtle
        isDefaultBorder -> ApertureColors.GlassBorder
        else -> borderColor
    }
    val borderModifier = if (cachedBorderBrush != null && isDefaultBorder) {
        Modifier.border(
            width = 0.75.dp,
            brush = cachedBorderBrush,
            shape = resolvedShape,
        )
    } else {
        Modifier.border(BorderStroke(if (isIos) 0.5.dp else 0.7.dp, resolvedBorderColor), resolvedShape)
    }

    // Crisp layered glass border + top-edge specular sheen gives cleaner depth than heavy RenderNode shadows
    Surface(
        modifier = modifier.then(borderModifier),
        shape = resolvedShape,
        color = resolvedBackground,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        if (cachedSheenBrush != null) {
            Box(modifier = Modifier.background(cachedSheenBrush)) {
                content()
            }
        } else {
            content()
        }
    }
}

@Composable
fun ApertureBrandMark(
    modifier: Modifier = Modifier,
    iconSize: Dp = 28.dp,
    showText: Boolean = true,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_aperture_logo),
            contentDescription = "Aperture",
            tint = Color.Unspecified,
            modifier = Modifier
                .size(iconSize)
                .clip(RoundedCornerShape(percent = 24)),
        )
        if (showText) {
            Text(
                text = if (BuildConfig.IS_TV_BUILD) "Aperture TV" else "Aperture",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = ApertureColors.TextPrimary,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AperturePosterCard(
    item: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 126.dp,
    onRemove: (() -> Unit)? = null,
) {
    val allowNsfw = LocalAllowNsfw.current
    if (!allowNsfw && !ContentSafetyFilter.isSafe(item)) return
    val actions = LocalTitleActions.current
    val catalogId = LocalCatalogId.current
    val interactionSource = remember { MutableInteractionSource() }
    val isTv = LocalIsTv.current
    val isFocused by interactionSource.collectIsFocusedAsState()
    Column(
        modifier = modifier
            .width(width)
            .zIndex(if (isTv && isFocused) 1f else 0f)
            .aperturePressScale(interactionSource = interactionSource)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onLongClickLabel = "More options",
                onLongClick = { actions.showMenu(item, catalogId, onClick) },
                onClick = onClick,
            )
            .then(if (isTv) Modifier.padding(bottom = 12.dp) else Modifier),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .then(
                    if (isTv) {
                        Modifier.aperturePosterFocusScale(
                            interactionSource = interactionSource,
                            shape = PosterShape,
                            focusedScale = 1.09f,
                            isFocusedOverride = isFocused,
                        )
                    } else {
                        Modifier.apertureFocusRing(shape = PosterShape, interactionSource = interactionSource)
                    },
                )
                .clip(PosterShape)
                .background(ApertureColors.CharcoalElevated),
        ) {
            ArtworkImage(
                url = item.posterUrl,
                contentDescription = item.title,
                modifier = Modifier.fillMaxSize(),
                tvWidthPx = 280,
                tvHeightPx = 420,
            )

            if (item.cornerBadge.isNotBlank()) {
                CardBadge(item.cornerBadge, Modifier.align(Alignment.TopStart).padding(8.dp))
            }
            if (onRemove != null) {
                CardRemoveButton(
                    contentDescription = "Remove ${item.title}",
                    onClick = onRemove,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .testTag("poster_remove_${item.id}"),
                )
            }
        }

        Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall,
            color = ApertureColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 9.dp, start = 2.dp),
        )
        val detail = item.releaseYear.ifBlank { item.category.label.takeIf { it != "All" }.orEmpty() }
        if (detail.isNotBlank() || hasRating(item.rating)) {
            Row(
                modifier = Modifier.padding(top = 1.dp, start = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                if (hasRating(item.rating)) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = "Rating",
                        tint = ApertureColors.RatingGold,
                        modifier = Modifier.size(12.dp),
                    )
                }
                Text(
                    text = listOf(item.rating.takeIf(::hasRating).orEmpty(), detail).filter { it.isNotBlank() }.joinToString("  ·  "),
                    style = MaterialTheme.typography.bodySmall,
                    color = ApertureColors.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private val PosterShape = RoundedCornerShape(18.dp)

@Composable
private fun ArtworkImage(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tvWidthPx: Int = 0,
    tvHeightPx: Int = 0,
) {
    val context = LocalContext.current
    val isTv = LocalIsTv.current
    val request = remember(context, url, isTv, tvWidthPx, tvHeightPx) {
        ImageRequest.Builder(context)
            .data(url)
            .crossfade(if (isTv) 0 else 200)
            .apply {
                if (isTv && tvWidthPx > 0 && tvHeightPx > 0) {
                    size(tvWidthPx, tvHeightPx)
                }
            }
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier,
    )
}

@Composable
private fun CardBadge(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = Color.White,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.66f))
            .padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

/** Search result row: poster on the left, title and details on the right. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ApertureSearchResultCard(
    item: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val allowNsfw = LocalAllowNsfw.current
    if (!allowNsfw && !ContentSafetyFilter.isSafe(item)) return
    val actions = LocalTitleActions.current
    val catalogId = LocalCatalogId.current
    val isIos = LocalUiStyle.current == ApertureUiStyle.IOS
    if (isIos) {
        val isLight = ApertureColors.IsLight
        val shape = RoundedCornerShape(16.dp)
        val interactionSource = remember { MutableInteractionSource() }
        Row(
            modifier = modifier
                .fillMaxWidth()
                .aperturePressScale(interactionSource = interactionSource, pressedScale = 0.985f)
                .clip(shape)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(),
                    onLongClickLabel = "More options",
                    onLongClick = { actions.showMenu(item, catalogId, onClick) },
                    onClick = onClick,
                )
                .padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ApertureColors.CharcoalElevated),
            ) {
                ArtworkImage(
                    url = item.posterUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    tvWidthPx = 160,
                    tvHeightPx = 160,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = ApertureColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                TitleMetaLine(item, maxGenres = 1)
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (isLight) Color(0xFFECEEF2) else Color.White.copy(alpha = 0.08f))
                    .clickable { actions.showMenu(item, catalogId, onClick) },
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreHoriz,
                    contentDescription = "More options",
                    tint = ApertureColors.TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        return
    }
    val shape = RoundedCornerShape(22.dp)
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .aperturePressScale(interactionSource = interactionSource, pressedScale = 0.985f)
            .apertureFocusRing(shape = shape)
            .clip(shape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onLongClickLabel = "More options",
                onLongClick = { actions.showMenu(item, catalogId, onClick) },
                onClick = onClick,
            )
            .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(84.dp)
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(14.dp))
                .background(ApertureColors.CharcoalElevated),
        ) {
            ArtworkImage(
                url = item.posterUrl,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                tvWidthPx = 180,
                tvHeightPx = 270,
            )
            if (item.cornerBadge.isNotBlank()) {
                CardBadge(item.cornerBadge, Modifier.align(Alignment.TopStart).padding(5.dp))
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = ApertureColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            TitleMetaLine(item, maxGenres = 2)
            if (item.description.isNotBlank()) {
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = ApertureColors.TextTertiary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun ContinueWatchingCard(
    entry: WatchProgressEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onRemove: (() -> Unit)? = null,
) {
    val allowNsfw = LocalAllowNsfw.current
    if (!allowNsfw && !ContentSafetyFilter.isSafeMetadata(entry.title, entry.detailPath)) return

    val progress = if (entry.durationMs > 0) {
        (entry.positionMs.toFloat() / entry.durationMs).coerceIn(0f, 1f)
    } else 0f
    val shape = RoundedCornerShape(20.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val isTv = LocalIsTv.current
    val isFocused by interactionSource.collectIsFocusedAsState()
    Column(
        modifier = modifier
            .width(260.dp)
            .zIndex(if (isTv && isFocused) 1f else 0f)
            .aperturePressScale(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClickLabel = "Resume",
                onClick = onClick,
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .then(
                    if (isTv) {
                        Modifier.aperturePosterFocusScale(
                            interactionSource = interactionSource,
                            shape = shape,
                            focusedScale = 1.07f,
                        )
                    } else {
                        Modifier.apertureFocusRing(shape = shape, interactionSource = interactionSource)
                    },
                )
                .clip(shape)
                .background(ApertureColors.CharcoalElevated),
        ) {
            ArtworkImage(
                url = entry.backdropUrl.ifBlank { entry.posterUrl },
                contentDescription = entry.title,
                modifier = Modifier.fillMaxSize(),
                tvWidthPx = 480,
                tvHeightPx = 270,
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.8f))),
            )
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.28f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color.White),
                    )
                }
                val left = timeLeftLabel(entry.positionMs, entry.durationMs)
                if (left.isNotEmpty()) {
                    Text(left, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1)
                }
            }
            if (onRemove != null) {
                CardRemoveButton(
                    contentDescription = "Remove ${entry.title}",
                    onClick = onRemove,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .testTag("continue_remove_${entry.subjectId}"),
                )
            }
        }
        Text(
            text = entry.title,
            style = MaterialTheme.typography.titleSmall,
            color = ApertureColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 9.dp, start = 2.dp),
        )
        if (entry.season > 0 && entry.episode > 0) {
            Text(
                text = "Season ${entry.season}  ·  Episode ${entry.episode}",
                style = MaterialTheme.typography.bodySmall,
                color = ApertureColors.TextTertiary,
                maxLines = 1,
                modifier = Modifier.padding(top = 1.dp, start = 2.dp),
            )
        }
    }
}

internal fun timeLeftLabel(positionMs: Long, durationMs: Long): String {
    if (durationMs <= 0) return ""
    val minutes = ((durationMs - positionMs).coerceAtLeast(0) + 59_999) / 60_000
    return if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m left" else "${minutes}m left"
}

@Composable
private fun CardRemoveButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(48.dp)
            .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(6.dp),
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (action != null || !LocalIsTv.current) 48.dp else 32.dp)
            .padding(start = 20.dp, end = if (action != null) 6.dp else 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = ApertureColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        action?.invoke()
    }
}

private const val RANKED_COUNT = 10

fun isTrendingSection(title: String): Boolean = title.trim().startsWith("trending", ignoreCase = true)

private fun sectionHideAction(
    title: String,
    onHideSection: (() -> Unit)?,
): (@Composable () -> Unit)? = onHideSection?.let { hide ->
    {
        IconButton(
            onClick = hide,
            modifier = Modifier
                .size(48.dp)
                .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                .testTag("hide_section_${title.lowercase().replace(Regex("[^a-z0-9]+"), "_")}"),
        ) {
            Icon(
                imageVector = Icons.Rounded.VisibilityOff,
                contentDescription = "Hide category $title",
                tint = ApertureColors.TextTertiary.copy(alpha = 0.7f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** @param ranked draws large 1-10 numbers beside the first ten posters. */
@Composable
fun MediaHorizontalRow(
    title: String,
    items: List<MediaItem>,
    onItemClick: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    ranked: Boolean = false,
    onRemoveItem: ((MediaItem) -> Unit)? = null,
    onHideSection: (() -> Unit)? = null,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            title = title,
            action = sectionHideAction(title, onHideSection),
        )
        LazyRow(
            modifier = if (LocalIsTv.current) Modifier.focusGroup() else Modifier,
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(items, key = { idx, item -> "${idx}_${item.id}" }) { index, item ->
                val entranceModifier = Modifier.apertureContentEntrance(
                    key = "row_${title}_${item.id}",
                    index = index,
                )
                val card = @Composable { cardModifier: Modifier ->
                    AperturePosterCard(
                        item = item,
                        onClick = { onItemClick(item) },
                        modifier = cardModifier.then(entranceModifier),
                        onRemove = onRemoveItem?.let { handler -> { handler(item) } },
                    )
                }
                if (ranked && index < RANKED_COUNT) RankedPoster(index + 1, card) else card(Modifier)
            }
        }
    }
}

/**
 * Emits a media section as a horizontal [MediaHorizontalRow] on phone/tablet,
 * or as a vertical multi-column poster grid directly inside a [LazyColumn] on TV.
 */
fun LazyListScope.adaptiveMediaSection(
    keyPrefix: String,
    title: String,
    items: List<MediaItem>,
    columns: Int,
    onItemClick: (MediaItem) -> Unit,
    ranked: Boolean = false,
    onRemoveItem: ((MediaItem) -> Unit)? = null,
    onHideSection: (() -> Unit)? = null,
    isTv: Boolean = false,
) {
    if (!isTv) {
        item(key = "${keyPrefix}_row") {
            MediaHorizontalRow(
                title = title,
                items = items,
                onItemClick = onItemClick,
                ranked = ranked,
                onRemoveItem = onRemoveItem,
                onHideSection = onHideSection,
            )
        }
        return
    }
    if (items.isEmpty()) return
    val safeColumns = columns.coerceAtLeast(1)
    item(key = "${keyPrefix}_header", contentType = "section_header") {
        SectionHeader(
            title = title,
            action = sectionHideAction(title, onHideSection),
        )
    }
    val indexedRows = items
        .mapIndexed { idx, item -> idx to item }
        .chunked(safeColumns)
    itemsIndexed(
        items = indexedRows,
        key = { rowIdx, row -> "${keyPrefix}_r${rowIdx}_${row.firstOrNull()?.second?.id.orEmpty()}" },
        contentType = { _, _ -> "media_poster_row" },
    ) { _, rowItems ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .tvFocusRowScale(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            rowItems.forEach { (itemIndex, originalItem) ->
                val displayItem = if (ranked && itemIndex < RANKED_COUNT && originalItem.cornerBadge.isBlank()) {
                    originalItem.copy(cornerBadge = "#${itemIndex + 1}")
                } else {
                    originalItem
                }
                AperturePosterCard(
                    item = displayItem,
                    onClick = { onItemClick(originalItem) },
                    onRemove = onRemoveItem?.let { handler -> { handler(originalItem) } },
                    modifier = Modifier
                        .weight(1f)
                        .apertureContentEntrance(
                            key = "tv_${keyPrefix}_${originalItem.id}",
                            index = itemIndex,
                        ),
                )
            }
            repeat((safeColumns - rowItems.size).coerceAtLeast(0)) {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

/**
 * Emits the Continue Watching section as a horizontal [LazyRow] on phone/tablet,
 * or as a vertical multi-column grid directly inside a [LazyColumn] on TV.
 */
fun LazyListScope.adaptiveContinueWatchingSection(
    keyPrefix: String,
    entries: List<WatchProgressEntity>,
    columns: Int,
    onResumeClick: (WatchProgressEntity) -> Unit,
    onRemove: (WatchProgressEntity) -> Unit,
    isTv: Boolean = false,
) {
    if (entries.isEmpty()) return
    if (!isTv) {
        item(key = "${keyPrefix}_row") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SectionHeader("Continue Watching")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(entries, key = { "${keyPrefix}_${it.key}" }) { entry ->
                        ContinueWatchingCard(
                            entry = entry,
                            onClick = { onResumeClick(entry) },
                            onRemove = { onRemove(entry) },
                        )
                    }
                }
            }
        }
        return
    }
    val safeColumns = columns.coerceAtLeast(1)
    item(key = "${keyPrefix}_header", contentType = "section_header") {
        SectionHeader("Continue Watching")
    }
    val rows = entries.chunked(safeColumns)
    itemsIndexed(
        items = rows,
        key = { rowIdx, row -> "${keyPrefix}_r${rowIdx}_${row.firstOrNull()?.key.orEmpty()}" },
        contentType = { _, _ -> "continue_watching_row" },
    ) { _, rowEntries ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .tvFocusRowScale(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            rowEntries.forEach { entry ->
                ContinueWatchingCard(
                    entry = entry,
                    onClick = { onResumeClick(entry) },
                    onRemove = { onRemove(entry) },
                    modifier = Modifier.weight(1f),
                )
            }
            repeat((safeColumns - rowEntries.size).coerceAtLeast(0)) {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun RankedPoster(rank: Int, card: @Composable (Modifier) -> Unit) {
    Box {
        Text(
            text = "$rank",
            style = MaterialTheme.typography.displayLarge.copy(
                fontSize = 128.sp,
                lineHeight = 128.sp,
                letterSpacing = (-10).sp,
                brush = Brush.verticalGradient(
                    listOf(ApertureColors.TextPrimary, ApertureColors.TextPrimary.copy(alpha = 0.12f)),
                ),
            ),
            modifier = Modifier
                .padding(top = 74.dp)
                .clearAndSetSemantics { contentDescription = "Number $rank" },
        )
        card(Modifier.padding(start = if (rank == RANKED_COUNT) 92.dp else 50.dp))
    }
}

@Composable
fun SkeletonHomeFeed(modifier: Modifier = Modifier) {
    val useGlass = LocalUseGlassUi.current
    val transition = rememberInfiniteTransition(label = "skeleton")
    val shimmerAlpha = transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.72f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeleton_alpha",
    )
    val shimmerBaseColor = if (useGlass) {
        Color.White.copy(alpha = 0.12f)
    } else {
        ApertureColors.CharcoalElevated
    }
    val glassRim = remember(useGlass) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = if (useGlass) 0.28f else 0.14f),
                Color.White.copy(alpha = if (useGlass) 0.07f else 0.05f),
                Color.White.copy(alpha = if (useGlass) 0.12f else 0.06f),
            ),
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            ApertureBrandMark()
            GlassPanel(shape = RoundedCornerShape(50)) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ApertureLoadingIndicator(
                        size = 14.dp,
                        strokeWidth = 1.75.dp,
                        color = ApertureColors.AccentWhite,
                    )
                    Text(
                        text = "Loading catalog…",
                        style = MaterialTheme.typography.labelMedium,
                        color = ApertureColors.TextSecondary,
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(310.dp)
                .graphicsLayer { alpha = shimmerAlpha.value }
                .clip(RoundedCornerShape(22.dp))
                .background(shimmerBaseColor)
                .border(0.85.dp, glassRim, RoundedCornerShape(22.dp)),
        )
        repeat(2) {
            Box(
                modifier = Modifier
                    .width(150.dp)
                    .height(20.dp)
                    .graphicsLayer { alpha = shimmerAlpha.value }
                    .clip(RoundedCornerShape(8.dp))
                    .background(shimmerBaseColor)
                    .border(0.6.dp, glassRim, RoundedCornerShape(8.dp)),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .width(120.dp)
                            .height(180.dp)
                            .graphicsLayer { alpha = shimmerAlpha.value }
                            .clip(RoundedCornerShape(16.dp))
                            .background(shimmerBaseColor)
                            .border(0.75.dp, glassRim, RoundedCornerShape(16.dp)),
                    )
                }
            }
        }
    }
}

@Composable
fun ErrorStateView(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        GlassPanel(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Unable to load content",
                    style = MaterialTheme.typography.titleLarge,
                    color = ApertureColors.TextPrimary,
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ApertureColors.TextSecondary,
                )
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ApertureColors.AccentWhite,
                        contentColor = ApertureColors.OnAccent,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Retry")
                }
            }
        }
    }
}

data class RefreshMessage(
    val title: String,
    val subtitle: String,
)

internal val HomeRefreshMessages: List<RefreshMessage> = listOf(
    RefreshMessage(
        title = "A little refresh for you…",
        subtitle = "Checking for anything new",
    ),
    RefreshMessage(
        title = "Finding something fresh…",
        subtitle = "Refreshing your catalog rows",
    ),
    RefreshMessage(
        title = "Updating your watchlist universe…",
        subtitle = "Just a moment while things settle",
    ),
    RefreshMessage(
        title = "Getting things ready…",
        subtitle = "Pulling in fresh releases",
    ),
    RefreshMessage(
        title = "Refreshing your discoveries…",
        subtitle = "Syncing live catalog rows",
    ),
    RefreshMessage(
        title = "Just making things feel fresh…",
        subtitle = "Making sure everything’s current",
    ),
)

/** Picks a random refresh message without repeating the previous one consecutively. */
internal class RefreshMessagePicker(
    private val messages: List<RefreshMessage> = HomeRefreshMessages,
    private val nextIndex: (Int) -> Int = { Random.nextInt(it) },
) {
    private var lastIndex: Int = -1

    var current: RefreshMessage = messages.first()
        private set

    fun next(): RefreshMessage {
        if (messages.isEmpty()) return current
        if (messages.size == 1) {
            lastIndex = 0
            current = messages[0]
            return current
        }
        var picked = nextIndex(messages.size).coerceIn(0, messages.lastIndex)
        if (picked == lastIndex) {
            picked = (picked + 1) % messages.size
        }
        lastIndex = picked
        current = messages[picked]
        return current
    }
}

/**
 * Upper pull-to-refresh indicator with a small animated spinner, thin horizontal line,
 * and a short personal message shown only during manual pull-to-refresh gestures.
 */
@Composable
internal fun PullToRefreshHeader(
    pullFraction: Float,
    isRefreshing: Boolean,
    message: RefreshMessage,
    modifier: Modifier = Modifier,
) {
    val visibleFraction = if (isRefreshing) 1f else pullFraction.coerceIn(0f, 1.25f)
    if (!isRefreshing && visibleFraction <= 0.03f) return

    val alpha = visibleFraction.coerceIn(0f, 1f)
    val slideY = ((-18f) * (1f - alpha)).dp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 24.dp, vertical = 10.dp)
            .graphicsLayer {
                this.alpha = alpha
                translationY = slideY.toPx()
            }
            .testTag("home_pull_refresh_header"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ApertureLoadingIndicator(
                size = 16.dp,
                color = ApertureColors.AccentWhite,
                strokeWidth = 2.dp,
            )
            Text(
                text = message.title,
                style = MaterialTheme.typography.labelLarge,
                color = ApertureColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .width(120.dp)
                .height(2.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(ApertureColors.TextTertiary.copy(alpha = 0.25f)),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (isRefreshing) {
                ApertureWavyProgressBar(
                    progress = null,
                    height = 4.dp,
                    strokeWidth = 1.8.dp,
                    waveAmplitude = 0.9.dp,
                    wavelength = 16.dp,
                    color = ApertureColors.AccentWhite,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(visibleFraction.coerceIn(0f, 1f))
                        .height(2.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(ApertureColors.AccentWhite.copy(alpha = 0.85f)),
                )
            }
        }
    }
}

@Composable
fun HomeRefreshingBanner(
    onRefreshClick: () -> Unit,
    modifier: Modifier = Modifier,
    message: RefreshMessage = remember { HomeRefreshMessages.random() },
) {
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    GlassPanel(
        shape = RoundedCornerShape(if (isExpressive) 22.dp else 16.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("home_refresh_banner"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ApertureLoadingIndicator(
                        size = 20.dp,
                        color = ApertureColors.AccentWhite,
                        strokeWidth = 2.dp,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = message.title,
                            style = MaterialTheme.typography.labelLarge,
                            color = ApertureColors.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = message.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = ApertureColors.TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Surface(
                    onClick = onRefreshClick,
                    shape = RoundedCornerShape(50),
                    color = if (isExpressive) ApertureColors.SecondaryContainer else ApertureColors.CharcoalElevated,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .border(0.75.dp, ApertureColors.GlassBorderSubtle, RoundedCornerShape(50))
                        .testTag("home_refresh_banner_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh page",
                            tint = if (isExpressive) ApertureColors.OnSecondaryContainer else ApertureColors.AccentWhite,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Refresh",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isExpressive) ApertureColors.OnSecondaryContainer else ApertureColors.TextPrimary,
                        )
                    }
                }
            }
            if (isExpressive) {
                ApertureWavyProgressBar(
                    progress = null,
                    height = 7.dp,
                    strokeWidth = 2.2.dp,
                    waveAmplitude = 1.6.dp,
                    wavelength = 18.dp,
                    color = ApertureColors.AccentWhite,
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
                )
            }
        }
    }
}

@Composable
fun SkeletonStructuredRow(
    title: String,
    modifier: Modifier = Modifier,
    posterCount: Int = 5,
    columns: Int = 5,
) {
    val isTv = LocalIsTv.current
    val useGlass = LocalUseGlassUi.current
    val transition = rememberInfiniteTransition(label = "structured_skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.34f,
        targetValue = 0.72f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "structured_skeleton_alpha",
    )
    val shimmerColor = if (useGlass) {
        Color.White.copy(alpha = alpha * 0.12f)
    } else {
        ApertureColors.CharcoalElevated.copy(alpha = alpha)
    }
    val glassRim = remember(useGlass) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = if (useGlass) 0.28f else 0.12f),
                Color.White.copy(alpha = if (useGlass) 0.06f else 0.04f),
                Color.White.copy(alpha = if (useGlass) 0.12f else 0.05f),
            ),
        )
    }

    val skeletonCard: @Composable (Modifier) -> Unit = { cardModifier ->
        Column(modifier = cardModifier) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.67f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(shimmerColor)
                    .border(0.75.dp, glassRim, RoundedCornerShape(16.dp)),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .height(14.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(shimmerColor),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.55f)
                    .height(11.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(shimmerColor.copy(alpha = alpha * 0.72f)),
            )
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = ApertureColors.TextPrimary,
            modifier = Modifier.padding(horizontal = if (isTv) 20.dp else 16.dp, vertical = 8.dp),
        )
        if (isTv) {
            val safeColumns = columns.coerceAtLeast(1)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                repeat(2) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        repeat(safeColumns) {
                            skeletonCard(Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                userScrollEnabled = false,
            ) {
                items(posterCount) {
                    skeletonCard(Modifier.width(114.dp))
                }
            }
        }
    }
}

@Composable
fun SkeletonCatalogRows(
    rowCount: Int = 2,
    sectionTitles: List<String> = emptyList(),
    modifier: Modifier = Modifier,
) {
    val titles = if (sectionTitles.isNotEmpty()) {
        sectionTitles
    } else {
        List(rowCount) { idx -> if (idx == 0) "Bollywood" else "Popular Movies" }
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        titles.forEach { title ->
            SkeletonStructuredRow(title = title)
        }
    }
}

@Composable
fun InlineErrorRetryCard(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassPanel(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Online catalog unavailable",
                    style = MaterialTheme.typography.titleSmall,
                    color = ApertureColors.TextPrimary,
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = ApertureColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ApertureColors.AccentWhite,
                    contentColor = ApertureColors.OnAccent,
                ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Retry",
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Retry")
            }
        }
    }
}
