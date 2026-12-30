package com.aperture.app.ui.screens.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aperture.app.ui.components.GlassPanel
import com.aperture.app.ui.components.LocalTvNavMenu
import com.aperture.app.ui.components.TvCornerNavMenuButton
import com.aperture.app.ui.components.apertureFocusRing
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
    horizontalPadding: androidx.compose.ui.unit.Dp,
    renderSubMenuHeaderMeta: (T) -> Pair<String, String>,
    showHeaderForSubMenu: (T) -> Boolean,
    renderSubMenuBody: @Composable (T) -> Unit,
) {
    val railListState = rememberLazyListState()
    var focusedEntryId by remember { mutableStateOf(entries.firstOrNull()?.id.orEmpty()) }
    var rightPaneSessionId by remember { mutableIntStateOf(0) }
    var pendingRailFocusId by remember { mutableStateOf<String?>(null) }

    val railFocusRequesters = remember(entries.map { it.id }) {
        entries.associate { it.id to FocusRequester() }
    }
    val initialRightFocusRequester = remember { FocusRequester() }

    LaunchedEffect(resetSignal) {
        if (resetSignal > 0) {
            focusedEntryId = entries.firstOrNull()?.id.orEmpty()
            railListState.scrollToItem(0)
        }
    }

    // Request focus back to the left rail when exiting an opened right-side section
    LaunchedEffect(pendingRailFocusId, openedMenu) {
        val targetId = pendingRailFocusId
        if (targetId != null && openedMenu == null) {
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
        // Calm top TV Settings header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 14.dp)
                .focusGroup(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (LocalTvNavMenu.current != null) {
                TvCornerNavMenuButton()
            }
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineLarge,
                color = ApertureColors.TextPrimary,
                maxLines = 1,
            )
            Spacer(Modifier.weight(1f))
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.White.copy(alpha = 0.06f),
                border = BorderStroke(0.5.dp, ApertureColors.GlassBorderSubtle),
            ) {
                Text(
                    text = if (openedMenu != null) {
                        "Press Back to return to options"
                    } else {
                        "Move to preview • Press OK to open"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = ApertureColors.TextTertiary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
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
                borderColor = ApertureColors.GlassBorder.copy(alpha = 0.48f),
                modifier = Modifier
                    .weight(0.37f)
                    .fillMaxHeight()
                    .focusGroup()
                    .testTag("tv_settings_left_pane"),
            ) {
                LazyColumn(
                    state = railListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    groupedEntries.forEachIndexed { groupIdx, (groupTitle, groupItems) ->
                        item(key = "tv_grp_$groupTitle") {
                            Text(
                                text = groupTitle.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.1.sp,
                                color = ApertureColors.TextTertiary,
                                modifier = Modifier.padding(
                                    start = 12.dp,
                                    top = if (groupIdx == 0) 4.dp else 12.dp,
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
                                        // Navigating to a different option switches the right pane cleanly to its logo preview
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
            }

            // RIGHT PORTION: Calm Logo Preview when navigating | Full settings when clicked
            val paneTarget = TvRightPaneState(
                entryId = selectedEntry?.id.orEmpty(),
                isOpen = openedMenu != null,
                subMenu = openedMenu,
            )
            GlassPanel(
                shape = RoundedCornerShape(26.dp),
                borderColor = ApertureColors.GlassBorder.copy(alpha = 0.55f),
                modifier = Modifier
                    .weight(0.63f)
                    .fillMaxHeight()
                    .testTag("tv_settings_right_pane"),
            ) {
                AnimatedContent(
                    targetState = paneTarget,
                    transitionSpec = {
                        val openingDetail = targetState.isOpen && !initialState.isOpen
                        val closingDetail = !targetState.isOpen && initialState.isOpen
                        when {
                            openingDetail ->
                                (fadeIn(tween(210, easing = FastOutSlowInEasing)) +
                                    slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 18 }) togetherWith
                                    (fadeOut(tween(140, easing = FastOutSlowInEasing)) +
                                        scaleOut(targetScale = 0.96f, animationSpec = tween(160)))
                            closingDetail ->
                                (fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                                    scaleIn(initialScale = 0.97f, animationSpec = tween(210))) togetherWith
                                    (fadeOut(tween(140, easing = FastOutSlowInEasing)) +
                                        slideOutHorizontally(tween(160)) { it / 20 })
                            else ->
                                (fadeIn(tween(170, easing = FastOutSlowInEasing)) +
                                    scaleIn(initialScale = 0.985f, animationSpec = tween(180))) togetherWith
                                    fadeOut(tween(120, easing = FastOutSlowInEasing))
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

                        // Move D-pad focus into the right pane only once the incoming transition mounts it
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
                                        .padding(horizontal = 22.dp, vertical = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.White.copy(alpha = 0.08f),
                                        border = BorderStroke(0.75.dp, ApertureColors.GlassBorder),
                                        modifier = Modifier
                                            .size(40.dp)
                                            .then(
                                                if (isActiveTarget) {
                                                    Modifier.focusRequester(initialRightFocusRequester)
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .apertureFocusRing(CircleShape)
                                            .clip(CircleShape)
                                            .clickable {
                                                val returnId = entries.firstOrNull { it.subMenu == targetSubMenu }?.id
                                                    ?: focusedEntryId
                                                onOpenedMenuChange(null)
                                                pendingRailFocusId = returnId
                                            }
                                            .testTag("tv_settings_right_back"),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                                contentDescription = "Back to options",
                                                tint = ApertureColors.TextPrimary,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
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
                                    start = 22.dp,
                                    top = if (showHeader) 4.dp else 18.dp,
                                    end = 22.dp,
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
            isOpened -> Color.White.copy(alpha = 0.10f)
            isPreviewed -> Color.White.copy(alpha = 0.05f)
            else -> Color.Transparent
        },
        animationSpec = tween(150, easing = FastOutSlowInEasing),
        label = "tv_rail_bg",
    )
    val iconScale by animateFloatAsState(
        targetValue = if (isFocused) 1.06f else 1f,
        animationSpec = tween(150, easing = FastOutSlowInEasing),
        label = "tv_rail_icon_scale",
    )
    val trailingColor = entry.trailingValueColor.takeOrElse {
        if (isFocused || isOpened) ApertureColors.TextPrimary else ApertureColors.TextTertiary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { state ->
                isFocused = state.isFocused
                if (state.isFocused) onFocused()
            }
            .apertureFocusRing(shape = shape, borderWidth = 2.dp)
            .clip(shape)
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
            .testTag(entry.testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Slim left active indicator bar for opened section
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(if (isOpened) 22.dp else 0.dp)
                .clip(RoundedCornerShape(50))
                .background(if (isOpened) ApertureColors.AccentWhite else Color.Transparent),
        )

        val slot = entry.leadingSlot
        if (slot != null) {
            Box(modifier = Modifier.graphicsLayer { scaleX = iconScale; scaleY = iconScale }) {
                slot()
            }
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .graphicsLayer { scaleX = iconScale; scaleY = iconScale }
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (isFocused || isOpened) {
                            ApertureColors.AccentWhite.copy(alpha = 0.16f)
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
            .padding(horizontal = 36.dp, vertical = 28.dp)
            .testTag("tv_settings_preview_${entry.id}"),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.widthIn(max = 420.dp),
        ) {
            // Normal, clean, lightweight logo badge (not oversized or heavy)
            Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.06f),
                border = BorderStroke(1.dp, ApertureColors.GlassBorder.copy(alpha = 0.5f)),
                modifier = Modifier.size(84.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = entry.icon,
                        contentDescription = entry.title,
                        tint = ApertureColors.AccentWhite.copy(alpha = 0.92f),
                        modifier = Modifier.size(38.dp),
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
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
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = entry.actionHint,
                style = MaterialTheme.typography.labelSmall,
                color = ApertureColors.TextTertiary,
            )
        }
    }
}
