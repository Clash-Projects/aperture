package com.aperture.app.ui.screens.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.TransformOrigin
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

    // Immediately focus the first left-rail option on entry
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

    // Restore focus to the matching left-rail option when exiting an opened right-side section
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
    val backdropFadeColor = ApertureColors.PureBlack

    BackHandler(enabled = openedMenu != null) {
        val returnId = entries.firstOrNull { it.subMenu == openedMenu }?.id ?: focusedEntryId
        onOpenedMenuChange(null)
        pendingRailFocusId = returnId
    }

    // Seamless full-screen translucent backdrop — zero heavy boxed containers
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF1A1E2A).copy(alpha = 0.55f),
                        Color(0xFF0A0B0F).copy(alpha = 0.88f),
                        Color.Black,
                    ),
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = horizontalPadding),
        ) {
            // Minimal borderless TV Settings header
            val hasCornerNav = LocalTvNavMenu.current != null
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp, bottom = 10.dp)
                    .focusGroup(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (hasCornerNav) {
                    TvCornerNavMenuButton()
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White.copy(alpha = 0.52f),
                        maxLines = 1,
                    )
                } else {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineLarge,
                        color = Color.White,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (openedMenu != null) {
                        "Back to return"
                    } else {
                        "OK to open"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.42f),
                    modifier = Modifier.padding(end = 6.dp),
                )
            }

            // Open two-portion split layout — NO boxes, NO borders, pure translucent breathing room
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                // LEFT PORTION: Every option floating directly on the open translucent canvas
                Box(
                    modifier = Modifier
                        .weight(0.38f)
                        .fillMaxHeight()
                        .focusGroup()
                        .testTag("tv_settings_left_pane"),
                ) {
                    LazyColumn(
                        state = railListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 6.dp, top = 8.dp, end = 24.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        groupedEntries.forEachIndexed { groupIdx, (groupTitle, groupItems) ->
                            item(key = "tv_grp_$groupTitle") {
                                Text(
                                    text = groupTitle.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 1.4.sp,
                                    color = Color.White.copy(alpha = 0.34f),
                                    modifier = Modifier.padding(
                                        start = 10.dp,
                                        top = if (groupIdx == 0) 6.dp else 18.dp,
                                        bottom = 6.dp,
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

                    // Soft edge fade masks so scrolled rows melt seamlessly into the backdrop
                    if (showTopFade) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .height(26.dp)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(backdropFadeColor.copy(alpha = 0.85f), Color.Transparent),
                                    ),
                                ),
                        )
                    }
                    if (showBottomFade) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(36.dp)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, backdropFadeColor.copy(alpha = 0.90f)),
                                    ),
                                ),
                        )
                    }
                }

                // Whisper-soft translucent vertical hairline separating the two open halves
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .padding(vertical = 22.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.10f),
                                    Color.White.copy(alpha = 0.10f),
                                    Color.Transparent,
                                ),
                            ),
                        ),
                )

                // RIGHT PORTION: Open translucent canvas — soft logo when navigating, full options when clicked
                val paneTarget = TvRightPaneState(
                    entryId = selectedEntry?.id.orEmpty(),
                    isOpen = openedMenu != null,
                    subMenu = openedMenu,
                )
                Box(
                    modifier = Modifier
                        .weight(0.62f)
                        .fillMaxHeight()
                        .testTag("tv_settings_right_pane"),
                ) {
                    // Non-overlapping exit->enter transition prevents any ghosting overlap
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
                                        scaleIn(initialScale = 0.97f, animationSpec = tween(200, delayMillis = 60))) togetherWith
                                        fadeOut(tween(70, easing = FastOutSlowInEasing))
                                else ->
                                    (fadeIn(tween(150, delayMillis = 55, easing = FastOutSlowInEasing)) +
                                        scaleIn(initialScale = 0.96f, animationSpec = tween(180, delayMillis = 50))) togetherWith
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
                                            .padding(horizontal = 12.dp, vertical = 12.dp),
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
                                                style = MaterialTheme.typography.headlineSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color.White.copy(alpha = 0.52f),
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
                                        start = 12.dp,
                                        top = if (showHeader) 8.dp else 12.dp,
                                        end = 16.dp,
                                        bottom = 32.dp,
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
}

@Composable
private fun TvPaneBackButton(
    focusRequester: FocusRequester?,
    onClick: () -> Unit,
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.18f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "tv_back_scale",
    )
    val iconColor by animateColorAsState(
        targetValue = if (isFocused) Color.White else Color.White.copy(alpha = 0.62f),
        animationSpec = tween(150, easing = FastOutSlowInEasing),
        label = "tv_back_icon",
    )
    val bgAlpha by animateFloatAsState(
        targetValue = if (isFocused) 0.14f else 0.05f,
        animationSpec = tween(150, easing = FastOutSlowInEasing),
        label = "tv_back_bg",
    )

    // Borderless translucent circle — grows bigger & brighter on focus, zero highlight box
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(40.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { isFocused = it.isFocused }
            .clip(CircleShape)
            .background(Color.White.copy(alpha = bgAlpha))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .testTag("tv_settings_right_back"),
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Back to options",
            tint = iconColor,
            modifier = Modifier.size(21.dp),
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
    val interactionSource = remember { MutableInteractionSource() }
    val isActive = isFocused || isOpened || isPreviewed

    // Pure "bigger & brighter, zero box, zero highlight" TV focus style
    val rowScale by animateFloatAsState(
        targetValue = when {
            isFocused -> 1.11f
            isOpened -> 1.06f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "tv_rail_scale",
    )
    val titleColor by animateColorAsState(
        targetValue = when {
            isFocused || isOpened -> Color.White
            isPreviewed -> Color.White.copy(alpha = 0.88f)
            else -> Color.White.copy(alpha = 0.56f)
        },
        animationSpec = tween(160, easing = FastOutSlowInEasing),
        label = "tv_rail_title",
    )
    val iconAlpha by animateFloatAsState(
        targetValue = when {
            isFocused || isOpened -> 1.0f
            isPreviewed -> 0.86f
            else -> 0.48f
        },
        animationSpec = tween(160, easing = FastOutSlowInEasing),
        label = "tv_rail_icon_alpha",
    )
    val subtitleColor by animateColorAsState(
        targetValue = entry.trailingValueColor.takeOrElse {
            when {
                isFocused || isOpened -> Color.White.copy(alpha = 0.74f)
                else -> Color.White.copy(alpha = 0.34f)
            }
        },
        animationSpec = tween(160, easing = FastOutSlowInEasing),
        label = "tv_rail_sub",
    )

    // No border, no heavy box — grows smoothly from the left edge and brightens cleanly
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .graphicsLayer {
                scaleX = rowScale
                scaleY = rowScale
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { state ->
                isFocused = state.isFocused
                if (state.isFocused) onFocused()
            }
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp)
            .testTag(entry.testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val slot = entry.leadingSlot
        if (slot != null) {
            Box(modifier = Modifier.graphicsLayer { alpha = iconAlpha }) {
                slot()
            }
        } else {
            Icon(
                imageVector = entry.icon,
                contentDescription = null,
                tint = Color.White.copy(alpha = iconAlpha),
                modifier = Modifier.size(if (isFocused || isOpened) 24.dp else 21.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (isFocused || isOpened) FontWeight.Bold else if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!entry.trailingValue.isNullOrBlank()) {
                Text(
                    text = entry.trailingValue,
                    style = MaterialTheme.typography.labelSmall,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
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
            // Borderless floating logo with a gentle translucent glow (zero box!)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(124.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(124.dp)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.11f),
                                    Color.White.copy(alpha = 0.03f),
                                    Color.Transparent,
                                ),
                            ),
                            shape = CircleShape,
                        ),
                )
                Icon(
                    imageVector = entry.icon,
                    contentDescription = entry.title,
                    tint = Color.White.copy(alpha = 0.90f),
                    modifier = Modifier.size(48.dp),
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                )
                Text(
                    text = entry.previewDescription.ifBlank { entry.summary },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.62f),
                    textAlign = TextAlign.Center,
                    lineHeight = 22.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (!entry.trailingValue.isNullOrBlank()) {
                Text(
                    text = entry.trailingValue,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = entry.trailingValueColor.takeOrElse { Color.White.copy(alpha = 0.80f) },
                )
            }

            Spacer(Modifier.height(2.dp))
            Text(
                text = entry.actionHint,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.36f),
            )
        }
    }
}
