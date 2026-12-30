package com.aperture.app.ui.screens.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aperture.app.ui.components.GlassPanel
import com.aperture.app.ui.components.LocalTvNavMenu
import com.aperture.app.ui.components.TvCornerNavMenuButton
import com.aperture.app.ui.theme.ApertureColors

internal data class TvSettingsEntrySpec<T>(
    val id: String,
    val groupTitle: String,
    val title: String,
    val summary: String,
    val previewDescription: String,
    val icon: ImageVector,
    val testTag: String,
    val trailingValue: String? = null,
    val trailingValueColor: Color = Color.Unspecified,
    val leadingSlot: (@Composable () -> Unit)? = null,
    val subMenu: T? = null,
    val actionHint: String = "Press OK to open",
    val onAction: (() -> Unit)? = null,
)

private data class TvRightPaneState<T>(
    val entryId: String,
    val isOpen: Boolean,
    val subMenu: T?,
)

@Composable
internal fun <T> TvSettingsSplitPane(
    entries: List<TvSettingsEntrySpec<T>>,
    openedMenu: T?,
    onOpenedMenuChange: (T?) -> Unit,
    resetSignal: Int,
    horizontalPadding: Dp,
    renderSubMenuHeaderMeta: (T) -> Pair<String, String>,
    showHeaderForSubMenu: (T) -> Boolean,
    renderSubMenuBody: @Composable (T) -> Unit,
) {
    val railListState = rememberLazyListState()
    var focusedEntryId by remember { mutableStateOf(entries.firstOrNull()?.id.orEmpty()) }
    var rightPaneSessionId by remember { mutableIntStateOf(0) }
    var pendingRailFocusId by remember { mutableStateOf<String?>(null) }
    var hasAppliedInitialFocus by remember { mutableStateOf(false) }

    val railFocusRequesters = remember(entries.map { it.id }) {
        entries.associate { it.id to FocusRequester() }
    }
    val initialRightFocusRequester = remember { FocusRequester() }

    // Immediately place D-pad focus on the first left-rail option on screen entry
    LaunchedEffect(Unit) {
        if (!hasAppliedInitialFocus) {
            hasAppliedInitialFocus = true
            val firstId = entries.firstOrNull()?.id ?: return@LaunchedEffect
            withFrameNanos { }
            withFrameNanos { }
            runCatching { railFocusRequesters[firstId]?.requestFocus() }
        }
    }

    LaunchedEffect(resetSignal) {
        if (resetSignal > 0) {
            val firstId = entries.firstOrNull()?.id.orEmpty()
            focusedEntryId = firstId
            railListState.scrollToItem(0)
            withFrameNanos { }
            withFrameNanos { }
            runCatching { railFocusRequesters[firstId]?.requestFocus() }
        }
    }

    // Request focus back to the matching left-rail option when exiting an opened section
    LaunchedEffect(pendingRailFocusId, openedMenu) {
        val targetId = pendingRailFocusId
        if (targetId != null && openedMenu == null) {
            withFrameNanos { }
            withFrameNanos { }
            runCatching { railFocusRequesters[targetId]?.requestFocus() }
            pendingRailFocusId = null
        }
    }

    val groupedEntries = remember(entries) {
        entries.groupBy { it.groupTitle }.entries.toList()
    }
    val selectedEntry = remember(entries, focusedEntryId, openedMenu) {
        if (openedMenu != null) {
            entries.firstOrNull { it.subMenu == openedMenu } ?: entries.firstOrNull()
        } else {
            entries.firstOrNull { it.id == focusedEntryId } ?: entries.firstOrNull()
        }
    }
    val showTopFade by remember { derivedStateOf { railListState.canScrollBackward } }
    val showBottomFade by remember { derivedStateOf { railListState.canScrollForward } }
    val fadeEdgeColor = Color(0xFF1D202A)

    BackHandler(enabled = openedMenu != null) {
        val returnId = entries.firstOrNull { it.subMenu == openedMenu }?.id ?: focusedEntryId
        onOpenedMenuChange(null)
        pendingRailFocusId = returnId
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = horizontalPadding),
    ) {
        // Clean single-label TV Settings header (no duplicate "Settings  Settings")
        val hasCornerNav = LocalTvNavMenu.current != null
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 14.dp)
                .focusGroup(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (hasCornerNav) {
                TvCornerNavMenuButton()
                Text(
                    text = "Preferences & Devices",
                    style = MaterialTheme.typography.titleMedium,
                    color = ApertureColors.TextTertiary,
                    maxLines = 1,
                )
            } else {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineLarge,
                    color = ApertureColors.TextPrimary,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.weight(1f))
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.White.copy(alpha = 0.06f),
                border = BorderStroke(0.6.dp, ApertureColors.GlassBorderSubtle),
            ) {
                Text(
                    text = if (openedMenu != null) {
                        "Press Back to return to options"
                    } else {
                        "Move to preview • OK to open"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = ApertureColors.TextTertiary,
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                )
            }
        }

        // Two-portion split screen: Left (all options) | Right (logo preview or opened content)
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(bottom = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // LEFT PORTION: Every Settings option
            GlassPanel(
                shape = RoundedCornerShape(24.dp),
                borderColor = ApertureColors.GlassBorder.copy(alpha = 0.44f),
                modifier = Modifier
                    .weight(0.37f)
                    .fillMaxHeight()
                    .focusGroup()
                    .testTag("tv_settings_left_pane"),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = railListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        groupedEntries.forEachIndexed { groupIdx, (groupTitle, groupItems) ->
                            item(key = "tv_grp_$groupTitle") {
                                Text(
                                    text = groupTitle.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 1.1.sp,
                                    color = ApertureColors.TextTertiary.copy(alpha = 0.85f),
                                    modifier = Modifier.padding(
                                        start = 12.dp,
                                        top = if (groupIdx == 0) 2.dp else 12.dp,
                                        bottom = 4.dp,
                                    ),
                                )
                            }
                            groupItems.forEach { entry ->
                                item(key = "tv_entry_${entry.id}") {
                                    val isOpened = openedMenu != null && entry.subMenu == openedMenu
                                    val isPreviewed = openedMenu == null && entry.id == focusedEntryId
                                    val focusRequester = railFocusRequesters[entry.id]
                                    TvSettingsRailRow(
                                        entry = entry,
                                        isOpened = isOpened,
                                        isPreviewed = isPreviewed,
                                        focusRequester = focusRequester,
                                        onFocused = {
                                            focusedEntryId = entry.id
                                            if (openedMenu != null && entry.subMenu != openedMenu) {
                                                onOpenedMenuChange(null)
                                            }
                                        },
                                        onClick = {
                                            focusedEntryId = entry.id
                                            val action = entry.onAction
                                            if (action != null) {
                                                action()
                                            } else if (entry.subMenu != null) {
                                                rightPaneSessionId += 1
                                                onOpenedMenuChange(entry.subMenu)
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }

                    // Soft edge fade masks so scrolled rows glide gently under the glass edge
                    if (showTopFade) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .height(24.dp)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(fadeEdgeColor.copy(alpha = 0.88f), Color.Transparent),
                                    ),
                                ),
                        )
                    }
                    if (showBottomFade) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(30.dp)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, fadeEdgeColor.copy(alpha = 0.92f)),
                                    ),
                                ),
                        )
                    }
                }
            }

            // RIGHT PORTION: Calm Logo Preview when navigating | Full settings when clicked
            val paneTarget = TvRightPaneState(
                entryId = selectedEntry?.id.orEmpty(),
                isOpen = openedMenu != null,
                subMenu = openedMenu,
            )
            GlassPanel(
                shape = RoundedCornerShape(26.dp),
                borderColor = ApertureColors.GlassBorder.copy(alpha = 0.48f),
                modifier = Modifier
                    .weight(0.63f)
                    .fillMaxHeight()
                    .testTag("tv_settings_right_pane"),
            ) {
                // Non-overlapping exit->enter crossfade eliminates ghosting bleed between logo preview & detail cards
                AnimatedContent(
                    targetState = paneTarget,
                    transitionSpec = {
                        val openingDetail = targetState.isOpen && !initialState.isOpen
                        val closingDetail = !targetState.isOpen && initialState.isOpen
                        when {
                            openingDetail ->
                                (fadeIn(tween(190, delayMillis = 75, easing = FastOutSlowInEasing)) +
                                    slideInHorizontally(tween(220, delayMillis = 60, easing = FastOutSlowInEasing)) { it / 28 }) togetherWith
                                    fadeOut(tween(75, easing = FastOutSlowInEasing))
                            closingDetail ->
                                (fadeIn(tween(180, delayMillis = 70, easing = FastOutSlowInEasing)) +
                                    scaleIn(initialScale = 0.975f, animationSpec = tween(200, delayMillis = 60))) togetherWith
                                    fadeOut(tween(70, easing = FastOutSlowInEasing))
                            else ->
                                (fadeIn(tween(150, delayMillis = 55, easing = FastOutSlowInEasing)) +
                                    scaleIn(initialScale = 0.985f, animationSpec = tween(170, delayMillis = 50))) togetherWith
                                    fadeOut(tween(55, easing = FastOutSlowInEasing))
                        }
                    },
                    label = "tv_settings_right_pane_content",
                    modifier = Modifier.fillMaxSize(),
                ) { target ->
                    val targetSubMenu = target.subMenu
                    if (target.isOpen && targetSubMenu != null) {
                        val isActiveTarget = target == paneTarget
                        val detailListState = remember(targetSubMenu, rightPaneSessionId) { LazyListState() }
                        val (title, subtitle) = renderSubMenuHeaderMeta(targetSubMenu)
                        val showHeader = showHeaderForSubMenu(targetSubMenu)

                        LaunchedEffect(isActiveTarget, rightPaneSessionId) {
                            if (isActiveTarget) {
                                withFrameNanos { }
                                withFrameNanos { }
                                runCatching { initialRightFocusRequester.requestFocus() }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .focusGroup(),
                        ) {
                            if (showHeader) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp, vertical = 18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    TvPaneBackButton(
                                        focusRequester = if (isActiveTarget) initialRightFocusRequester else null,
                                        onClick = {
                                            val returnId = entries.firstOrNull { it.subMenu == targetSubMenu }?.id
                                                ?: focusedEntryId
                                            onOpenedMenuChange(null)
                                            pendingRailFocusId = returnId
                                        },
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = ApertureColors.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ApertureColors.TextTertiary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }

                            LazyColumn(
                                state = detailListState,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .then(
                                        if (!showHeader && isActiveTarget) {
                                            Modifier.focusRequester(initialRightFocusRequester)
                                        } else {
                                            Modifier
                                        },
                                    ),
                                contentPadding = PaddingValues(
                                    start = 24.dp,
                                    top = if (showHeader) 4.dp else 18.dp,
                                    end = 24.dp,
                                    bottom = 28.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                item(key = "tv_right_body_${targetSubMenu}_${rightPaneSessionId}") {
                                    key(targetSubMenu, rightPaneSessionId) {
                                        renderSubMenuBody(targetSubMenu)
                                    }
                                }
                            }
                        }
                    } else {
                        val previewEntry = entries.firstOrNull { it.id == target.entryId }
                            ?: entries.firstOrNull()
                        if (previewEntry != null) {
                            TvSettingsLogoPreview(entry = previewEntry)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvPaneBackButton(
    focusRequester: FocusRequester?,
    onClick: () -> Unit,
) {
    var isFocused by remember { mutableStateOf(false) }
    val bgColor by animateColorAsState(
        targetValue = if (isFocused) ApertureColors.AccentWhite else Color.White.copy(alpha = 0.08f),
        animationSpec = tween(140, easing = FastOutSlowInEasing),
        label = "tv_back_bg",
    )
    val iconColor by animateColorAsState(
        targetValue = if (isFocused) ApertureColors.OnAccent else ApertureColors.TextPrimary,
        animationSpec = tween(140, easing = FastOutSlowInEasing),
        label = "tv_back_icon",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isFocused) ApertureColors.AccentWhite else ApertureColors.GlassBorder.copy(alpha = 0.7f),
        animationSpec = tween(140, easing = FastOutSlowInEasing),
        label = "tv_back_border",
    )
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.06f else 1f,
        animationSpec = tween(140, easing = FastOutSlowInEasing),
        label = "tv_back_scale",
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(40.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { isFocused = it.isFocused }
            .clip(CircleShape)
            .background(bgColor)
            .border(1.25.dp, borderColor, CircleShape)
            .clickable(onClick = onClick)
            .testTag("tv_settings_right_back"),
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Back to options",
            tint = iconColor,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun <T> TvSettingsRailRow(
    entry: TvSettingsEntrySpec<T>,
    isOpened: Boolean,
    isPreviewed: Boolean,
    focusRequester: FocusRequester?,
    onFocused: () -> Unit,
    onClick: () -> Unit,
) {
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    val bgColor by animateColorAsState(
        targetValue = when {
            isFocused -> Color.White.copy(alpha = 0.14f)
            isOpened -> Color.White.copy(alpha = 0.09f)
            isPreviewed -> Color.White.copy(alpha = 0.04f)
            else -> Color.Transparent
        },
        animationSpec = tween(150, easing = FastOutSlowInEasing),
        label = "tv_rail_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isFocused -> ApertureColors.AccentWhite.copy(alpha = 0.85f)
            isOpened -> Color.White.copy(alpha = 0.24f)
            else -> Color.Transparent
        },
        animationSpec = tween(150, easing = FastOutSlowInEasing),
        label = "tv_rail_border",
    )
    val rowScale by animateFloatAsState(
        targetValue = if (isFocused) 1.015f else 1f,
        animationSpec = tween(150, easing = FastOutSlowInEasing),
        label = "tv_rail_scale",
    )
    val indicatorHeight by animateDpAsState(
        targetValue = if (isOpened) 22.dp else 0.dp,
        animationSpec = tween(160, easing = FastOutSlowInEasing),
        label = "tv_rail_indicator",
    )
    val trailingColor = entry.trailingValueColor.takeOrElse {
        if (isFocused || isOpened) ApertureColors.TextSecondary else ApertureColors.TextTertiary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .graphicsLayer { scaleX = rowScale; scaleY = rowScale }
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { state ->
                isFocused = state.isFocused
                if (state.isFocused) onFocused()
            }
            .clip(shape)
            .background(bgColor)
            .border(width = if (isFocused) 1.5.dp else 0.75.dp, color = borderColor, shape = shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp)
            .testTag(entry.testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Slim left active bar for opened section (smooth height animation, zero layout jump)
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(indicatorHeight)
                .clip(RoundedCornerShape(50))
                .background(if (isOpened) ApertureColors.AccentWhite else Color.Transparent),
        )

        val slot = entry.leadingSlot
        if (slot != null) {
            slot()
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (isFocused || isOpened) {
                            ApertureColors.AccentWhite.copy(alpha = 0.18f)
                        } else {
                            ApertureColors.AccentContainer
                        },
                    ),
            ) {
                Icon(
                    imageVector = entry.icon,
                    contentDescription = null,
                    tint = if (isFocused || isOpened) ApertureColors.AccentWhite else ApertureColors.OnAccentContainer,
                    modifier = Modifier.size(19.dp),
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isFocused || isOpened) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isFocused || isOpened) ApertureColors.AccentWhite else ApertureColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!entry.trailingValue.isNullOrBlank()) {
                Text(
                    text = entry.trailingValue,
                    style = MaterialTheme.typography.labelSmall,
                    color = trailingColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (isFocused || isOpened) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = ApertureColors.AccentWhite.copy(alpha = 0.85f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun <T> TvSettingsLogoPreview(
    entry: TvSettingsEntrySpec<T>,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 40.dp, vertical = 32.dp)
            .testTag("tv_settings_preview_${entry.id}"),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.widthIn(max = 420.dp),
        ) {
            // Soft, lightweight logo medallion (balanced normal scale, never heavy)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(120.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(120.dp)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.08f),
                                    Color.Transparent,
                                ),
                            ),
                            shape = CircleShape,
                        ),
                )
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.07f),
                    border = BorderStroke(1.dp, ApertureColors.GlassBorder.copy(alpha = 0.45f)),
                    modifier = Modifier.size(86.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = entry.icon,
                            contentDescription = entry.title,
                            tint = ApertureColors.AccentWhite.copy(alpha = 0.94f),
                            modifier = Modifier.size(38.dp),
                        )
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = ApertureColors.TextPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                )
                Text(
                    text = entry.previewDescription.ifBlank { entry.summary },
                    style = MaterialTheme.typography.bodyMedium,
                    color = ApertureColors.TextSecondary,
                    textAlign = TextAlign.Center,
                    lineHeight = 22.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (!entry.trailingValue.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.07f),
                    border = BorderStroke(0.6.dp, ApertureColors.GlassBorderSubtle),
                ) {
                    Text(
                        text = entry.trailingValue,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = entry.trailingValueColor.takeOrElse { ApertureColors.TextPrimary },
                        modifier = Modifier.padding(horizontal = 15.dp, vertical = 7.dp),
                    )
                }
            }

            Spacer(Modifier.height(2.dp))
            Text(
                text = entry.actionHint,
                style = MaterialTheme.typography.labelSmall,
                color = ApertureColors.TextTertiary,
            )
        }
    }
}
