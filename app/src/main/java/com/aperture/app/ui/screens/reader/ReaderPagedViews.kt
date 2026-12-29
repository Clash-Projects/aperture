package com.aperture.app.ui.screens.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Instant, zero-animation paged viewer for both Manga & Novel.
 * Tapping the left 30% or right 30% snaps immediately to the previous/next spread
 * (respecting RTL). Tapping the middle 40% toggles the reader HUD.
 * Fully supports pinch-to-zoom, double-tap zoom, pan, and reset via [ReaderZoomBox].
 */
@Composable
fun InstantPagedView(
    currentIndex: Int,
    totalCount: Int,
    isRtl: Boolean,
    showNavButtons: Boolean,
    backgroundColor: Color,
    zoomController: ReaderZoomController,
    onNavigateTo: (Int) -> Unit,
    onToggleHud: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (index: Int) -> Unit,
) {
    val safeIndex = if (totalCount > 0) currentIndex.coerceIn(0, totalCount - 1) else 0

    // Always reset zoom cleanly when moving to another page.
    LaunchedEffect(safeIndex) {
        if (zoomController.isZoomed) {
            zoomController.reset()
        }
    }

    val goLeft: () -> Unit = {
        val delta = if (isRtl) 1 else -1
        val next = (safeIndex + delta).coerceIn(0, (totalCount - 1).coerceAtLeast(0))
        if (next != safeIndex) onNavigateTo(next)
    }
    val goRight: () -> Unit = {
        val delta = if (isRtl) -1 else 1
        val next = (safeIndex + delta).coerceIn(0, (totalCount - 1).coerceAtLeast(0))
        if (next != safeIndex) onNavigateTo(next)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor),
    ) {
        ReaderZoomBox(
            controller = zoomController,
            enableDoubleTap = true,
            showZoomBadge = true,
            onTap = { tapOffset, size ->
                val width = size.width.toFloat().coerceAtLeast(1f)
                val frac = tapOffset.x / width
                when {
                    frac < 0.30f -> goLeft()
                    frac > 0.70f -> goRight()
                    else -> onToggleHud()
                }
            },
        ) {
            if (totalCount > 0) {
                content(safeIndex)
            }
        }

        val canGoLeft = if (isRtl) safeIndex < totalCount - 1 else safeIndex > 0
        val canGoRight = if (isRtl) safeIndex > 0 else safeIndex < totalCount - 1
        ReaderSideTurnButtons(
            visible = showNavButtons,
            canGoLeft = canGoLeft,
            canGoRight = canGoRight,
            onGoLeft = goLeft,
            onGoRight = goRight,
        )
    }
}

/**
 * Shared translucent left/right page-turn overlay buttons shown when the HUD is visible.
 */
@Composable
internal fun BoxScope.ReaderSideTurnButtons(
    visible: Boolean,
    canGoLeft: Boolean,
    canGoRight: Boolean,
    onGoLeft: () -> Unit,
    onGoRight: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible && canGoLeft,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(160)),
        modifier = Modifier
            .align(Alignment.CenterStart)
            .padding(start = 14.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.48f))
                .clickable(onClick = onGoLeft),
        ) {
            Icon(
                imageVector = Icons.Rounded.ChevronLeft,
                contentDescription = "Previous page",
                tint = Color.White,
                modifier = Modifier.size(28.dp),
            )
        }
    }
    AnimatedVisibility(
        visible = visible && canGoRight,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(160)),
        modifier = Modifier
            .align(Alignment.CenterEnd)
            .padding(end = 14.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.48f))
                .clickable(onClick = onGoRight),
        ) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Next page",
                tint = Color.White,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}
