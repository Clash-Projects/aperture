package com.aperture.app.ui.screens.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.aperture.app.data.provider.ReadingPage
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Pure physics helpers for the physical two-sided book leaf flip.
 * Modeled after classic two-page book readers with realistic center-spine hinging,
 * sweeping cast shadow, and subtle paper highlight.
 */
internal object RealBookFlipMath {
    // Fast initial lift, velvety cushioned landing.
    val FlipEasing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)

    fun computeFlipDecision(
        progress: Float,
        velocityPxPerSec: Float,
        pageWidthPx: Float,
        isForwardGesture: Boolean,
    ): Boolean {
        val clamped = progress.coerceIn(0f, 1f)
        val normVel = if (pageWidthPx > 0f) velocityPxPerSec / pageWidthPx else 0f
        val directionalVel = if (isForwardGesture) -normVel else normVel
        return when {
            directionalVel > 0.65f -> true
            directionalVel < -0.65f -> false
            else -> clamped >= 0.38f
        }
    }

    /** Dynamic shadow peaks smoothly at mid-turn (t = 0.5) and fades to zero at rest. */
    fun computeLeafShadowAlpha(progress: Float): Float {
        val t = progress.coerceIn(0f, 1f)
        return (sin(t * Math.PI).toFloat() * 0.42f).coerceIn(0f, 0.45f)
    }

    /** Subtle warm specular sheen along the curling edge of the turning paper leaf. */
    fun computePaperHighlightAlpha(progress: Float): Float {
        val t = progress.coerceIn(0f, 1f)
        return (sin(t * Math.PI).toFloat() * 0.16f).coerceIn(0f, 0.18f)
    }

    /** Front half (0..0.5): 0° -> ±90°. Back half (0.5..1.0): ∓90° -> 0°. */
    fun computeFrontHalfRotationY(progress: Float, flippingLeftward: Boolean): Float {
        val halfT = (progress.coerceIn(0f, 0.5f) / 0.5f)
        return if (flippingLeftward) -90f * halfT else 90f * halfT
    }

    fun computeBackHalfRotationY(progress: Float, flippingLeftward: Boolean): Float {
        val halfT = ((progress.coerceIn(0.5f, 1f) - 0.5f) / 0.5f)
        return if (flippingLeftward) 90f * (1f - halfT) else -90f * (1f - halfT)
    }
}

class RealBookFlipController(
    initialIndex: Int,
    private val scope: CoroutineScope,
) {
    var currentIndex by mutableIntStateOf(initialIndex)
        internal set
    internal var targetIndex by mutableStateOf<Int?>(null)
    internal var isFlippingForward by mutableStateOf(true)
    internal val flipProgress = Animatable(0f)

    internal var itemCount: Int = 1
    internal var onIndexChanged: ((Int) -> Unit)? = null

    val isAnimating: Boolean get() = targetIndex != null

    fun syncIndexImmediate(index: Int) {
        val clamped = index.coerceIn(0, (itemCount - 1).coerceAtLeast(0))
        if (targetIndex == null && currentIndex == clamped) return
        scope.launch {
            flipProgress.snapTo(0f)
            targetIndex = null
            currentIndex = clamped
        }
    }

    fun turnNext() {
        val next = currentIndex + 1
        if (next >= itemCount) return
        animateTo(next, forward = true)
    }

    fun turnPrevious() {
        val prev = currentIndex - 1
        if (prev < 0) return
        animateTo(prev, forward = false)
    }

    fun animateTo(destination: Int, forward: Boolean = destination > currentIndex) {
        val bounded = destination.coerceIn(0, (itemCount - 1).coerceAtLeast(0))
        if (bounded == currentIndex && targetIndex == null) return
        scope.launch {
            if (targetIndex != null && targetIndex != bounded) {
                flipProgress.snapTo(0f)
            }
            targetIndex = bounded
            isFlippingForward = forward
            val remaining = (1f - flipProgress.value).coerceIn(0f, 1f)
            val durationMs = (540f * remaining).toInt().coerceIn(180, 560)
            flipProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMs, easing = RealBookFlipMath.FlipEasing),
            )
            currentIndex = bounded
            targetIndex = null
            flipProgress.snapTo(0f)
            onIndexChanged?.invoke(bounded)
        }
    }
}

@Composable
fun rememberRealBookFlipController(initialIndex: Int = 0): RealBookFlipController {
    val scope = rememberCoroutineScope()
    return remember(scope) { RealBookFlipController(initialIndex = initialIndex, scope = scope) }
}

/**
 * Physical BookReader-style page turner:
 *  - In 2-page spread mode: static left/right outer base pages stay rock-solid while a
 *    two-sided leaf pivots smoothly from the center spine (revealing the incoming page
 *    progressively underneath and unfolding the backside onto the opposite half).
 *  - In 1-page mode: the outgoing page hinges cleanly from the spine edge revealing the
 *    incoming page already sitting crisp underneath with dynamic sweeping shadow.
 *  - Supports 1:1 finger dragging with mid-drag reversal, velocity-aware settling,
 *    left/center/right tap zones, and silky button/D-pad flips.
 */
@Composable
fun RealBookFlipView(
    spreads: List<List<ReadingPage>>,
    hasNextChapter: Boolean,
    useTwoPageSpread: Boolean,
    isRtl: Boolean,
    isDarkTheme: Boolean,
    colorFilter: ColorFilter?,
    globalRetryTick: Int,
    backgroundColor: Color,
    controller: RealBookFlipController,
    onSpreadChanged: (Int) -> Unit,
    onToggleHud: () -> Unit,
    onReachChapterEnd: () -> Unit,
    modifier: Modifier = Modifier,
    showFlipButtons: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val totalCount = (spreads.size + if (hasNextChapter) 1 else 0).coerceAtLeast(1)

    LaunchedEffect(totalCount, onSpreadChanged) {
        controller.itemCount = totalCount
        controller.onIndexChanged = { idx ->
            if (hasNextChapter && idx >= spreads.size) {
                onReachChapterEnd()
            } else {
                onSpreadChanged(idx)
            }
        }
        if (controller.currentIndex >= totalCount) {
            controller.syncIndexImmediate(totalCount - 1)
        }
    }

    var dragVelocity by remember { mutableStateOf(0f) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
            .clipToBounds(),
    ) {
        val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val cameraDist = 26f * density.density

        val gestureModifier = Modifier
            .fillMaxSize()
            .pointerInput(totalCount, isRtl, useTwoPageSpread) {
                detectTapGestures(
                    onTap = { offset ->
                        val frac = offset.x / size.width.toFloat().coerceAtLeast(1f)
                        when {
                            frac < 0.30f -> if (isRtl) controller.turnNext() else controller.turnPrevious()
                            frac > 0.70f -> if (isRtl) controller.turnPrevious() else controller.turnNext()
                            else -> onToggleHud()
                        }
                    },
                )
            }
            .pointerInput(totalCount, isRtl) {
                var activeDragAccum = 0f
                detectHorizontalDragGestures(
                    onDragStart = {
                        activeDragAccum = 0f
                        dragVelocity = 0f
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        activeDragAccum += dragAmount
                        val movingLeft = activeDragAccum < 0f
                        val wantsForward = if (isRtl) !movingLeft else movingLeft
                        val candidate = if (wantsForward) controller.currentIndex + 1 else controller.currentIndex - 1
                        if (candidate !in 0 until totalCount) {
                            return@detectHorizontalDragGestures
                        }
                        if (controller.targetIndex != candidate) {
                            controller.targetIndex = candidate
                            controller.isFlippingForward = wantsForward
                        }
                        val dragFactor = if (useTwoPageSpread) 0.92f else 1.0f
                        val rawProgress = (abs(activeDragAccum) / (widthPx * dragFactor)).coerceIn(0f, 1f)
                        dragVelocity = dragAmount * 60f
                        scope.launch {
                            controller.flipProgress.snapTo(rawProgress)
                        }
                    },
                    onDragEnd = {
                        val target = controller.targetIndex ?: return@detectHorizontalDragGestures
                        val progress = controller.flipProgress.value
                        val movingLeft = if (isRtl) !controller.isFlippingForward else controller.isFlippingForward
                        val shouldCommit = RealBookFlipMath.computeFlipDecision(
                            progress = progress,
                            velocityPxPerSec = dragVelocity,
                            pageWidthPx = widthPx,
                            isForwardGesture = movingLeft,
                        )
                        scope.launch {
                            if (shouldCommit) {
                                val remaining = (1f - progress).coerceIn(0f, 1f)
                                controller.flipProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(
                                        durationMillis = (420f * remaining).toInt().coerceIn(130, 440),
                                        easing = RealBookFlipMath.FlipEasing,
                                    ),
                                )
                                controller.currentIndex = target
                                controller.targetIndex = null
                                controller.flipProgress.snapTo(0f)
                                controller.onIndexChanged?.invoke(target)
                            } else {
                                controller.flipProgress.animateTo(
                                    targetValue = 0f,
                                    animationSpec = tween(
                                        durationMillis = (300f * progress).toInt().coerceIn(110, 320),
                                        easing = RealBookFlipMath.FlipEasing,
                                    ),
                                )
                                controller.targetIndex = null
                            }
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            controller.flipProgress.animateTo(0f, tween(220))
                            controller.targetIndex = null
                        }
                    },
                )
            }

        Box(modifier = gestureModifier) {
            val fromIdx = controller.currentIndex.coerceIn(0, (totalCount - 1).coerceAtLeast(0))
            val toIdx = controller.targetIndex
            val progress = controller.flipProgress.value.coerceIn(0f, 1f)

            if (toIdx == null || progress <= 0.001f) {
                // At rest: render the crisp current spread (or Chapter End tile)
                BookSpreadSurface(
                    spreadIdx = fromIdx,
                    spreads = spreads,
                    useTwoPageSpread = useTwoPageSpread,
                    isRtl = isRtl,
                    isDarkTheme = isDarkTheme,
                    colorFilter = colorFilter,
                    globalRetryTick = globalRetryTick,
                    backgroundColor = backgroundColor,
                    onNextChapter = onReachChapterEnd,
                )
            } else if (useTwoPageSpread) {
                // True 2-sided physical leaf flip around the center spine (BookReader style)
                val flippingLeftward = if (isRtl) !controller.isFlippingForward else controller.isFlippingForward
                val shadowAlpha = RealBookFlipMath.computeLeafShadowAlpha(progress)
                val sheenAlpha = RealBookFlipMath.computePaperHighlightAlpha(progress)

                val fromLeftPage = leftPageOf(fromIdx, spreads, isRtl)
                val fromRightPage = rightPageOf(fromIdx, spreads, isRtl)
                val toLeftPage = leftPageOf(toIdx, spreads, isRtl)
                val toRightPage = rightPageOf(toIdx, spreads, isRtl)

                val staticLeftPage = if (flippingLeftward) fromLeftPage else toLeftPage
                val staticRightPage = if (flippingLeftward) toRightPage else fromRightPage
                val frontLeafPage = if (flippingLeftward) fromRightPage else fromLeftPage
                val backLeafPage = if (flippingLeftward) toLeftPage else toRightPage

                // Base layer: static outer halves locked cleanly in place
                Row(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        BookLeafSlot(
                            page = staticLeftPage,
                            isEndTile = (if (flippingLeftward) fromIdx else toIdx) >= spreads.size,
                            colorFilter = colorFilter,
                            globalRetryTick = globalRetryTick,
                            backgroundColor = backgroundColor,
                            onNextChapter = onReachChapterEnd,
                        )
                        // Sweeping cast shadow on the left page underneath
                        val leftShadow = if (flippingLeftward && progress > 0.5f) {
                            shadowAlpha * (1f - (progress - 0.5f) * 0.6f)
                        } else if (!flippingLeftward && progress < 0.5f) {
                            shadowAlpha * 0.85f
                        } else {
                            0f
                        }
                        if (leftShadow > 0.005f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                Color.Transparent,
                                                Color.Black.copy(alpha = leftShadow),
                                            ),
                                        ),
                                    ),
                            )
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        BookLeafSlot(
                            page = staticRightPage,
                            isEndTile = (if (flippingLeftward) toIdx else fromIdx) >= spreads.size,
                            colorFilter = colorFilter,
                            globalRetryTick = globalRetryTick,
                            backgroundColor = backgroundColor,
                            onNextChapter = onReachChapterEnd,
                        )
                        // Sweeping cast shadow on the right page underneath
                        val rightShadow = if (flippingLeftward && progress < 0.5f) {
                            shadowAlpha * 0.85f
                        } else if (!flippingLeftward && progress > 0.5f) {
                            shadowAlpha * (1f - (progress - 0.5f) * 0.6f)
                        } else {
                            0f
                        }
                        if (rightShadow > 0.005f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                Color.Black.copy(alpha = rightShadow),
                                                Color.Transparent,
                                            ),
                                        ),
                                    ),
                            )
                        }
                    }
                }

                // Persistent subtle center spine crease shadow
                CenterSpineShadow(
                    isDarkTheme = isDarkTheme,
                    modifier = Modifier.align(Alignment.Center),
                )

                // Moving physical two-sided leaf pivoting straight from the center spine
                if (progress < 0.5f) {
                    val rotY = RealBookFlipMath.computeFrontHalfRotationY(progress, flippingLeftward)
                    Row(modifier = Modifier.fillMaxSize()) {
                        if (flippingLeftward) {
                            Box(modifier = Modifier.weight(1f).fillMaxHeight())
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .graphicsLayer {
                                    rotationY = rotY
                                    cameraDistance = cameraDist
                                    transformOrigin = TransformOrigin(if (flippingLeftward) 0f else 1f, 0.5f)
                                }
                                .background(backgroundColor),
                        ) {
                            BookLeafSlot(
                                page = frontLeafPage,
                                isEndTile = fromIdx >= spreads.size,
                                colorFilter = colorFilter,
                                globalRetryTick = globalRetryTick,
                                backgroundColor = backgroundColor,
                                onNextChapter = onReachChapterEnd,
                            )
                            // Paper bend shading + specular edge highlight
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.horizontalGradient(
                                            if (flippingLeftward) {
                                                listOf(
                                                    Color.Black.copy(alpha = shadowAlpha * 0.45f),
                                                    Color.White.copy(alpha = sheenAlpha),
                                                    Color.Black.copy(alpha = shadowAlpha * 0.55f),
                                                )
                                            } else {
                                                listOf(
                                                    Color.Black.copy(alpha = shadowAlpha * 0.55f),
                                                    Color.White.copy(alpha = sheenAlpha),
                                                    Color.Black.copy(alpha = shadowAlpha * 0.45f),
                                                )
                                            },
                                        ),
                                    ),
                            )
                        }
                        if (!flippingLeftward) {
                            Box(modifier = Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                } else {
                    val rotY = RealBookFlipMath.computeBackHalfRotationY(progress, flippingLeftward)
                    Row(modifier = Modifier.fillMaxSize()) {
                        if (!flippingLeftward) {
                            Box(modifier = Modifier.weight(1f).fillMaxHeight())
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .graphicsLayer {
                                    rotationY = rotY
                                    cameraDistance = cameraDist
                                    transformOrigin = TransformOrigin(if (flippingLeftward) 1f else 0f, 0.5f)
                                }
                                .background(backgroundColor),
                        ) {
                            BookLeafSlot(
                                page = backLeafPage,
                                isEndTile = toIdx >= spreads.size,
                                colorFilter = colorFilter,
                                globalRetryTick = globalRetryTick,
                                backgroundColor = backgroundColor,
                                onNextChapter = onReachChapterEnd,
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.horizontalGradient(
                                            if (flippingLeftward) {
                                                listOf(
                                                    Color.Black.copy(alpha = shadowAlpha * 0.5f),
                                                    Color.White.copy(alpha = sheenAlpha),
                                                    Color.Black.copy(alpha = shadowAlpha * 0.35f),
                                                )
                                            } else {
                                                listOf(
                                                    Color.Black.copy(alpha = shadowAlpha * 0.35f),
                                                    Color.White.copy(alpha = sheenAlpha),
                                                    Color.Black.copy(alpha = shadowAlpha * 0.5f),
                                                )
                                            },
                                        ),
                                    ),
                            )
                        }
                        if (flippingLeftward) {
                            Box(modifier = Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
            } else {
                // Single-page physical leaf flip anchored smoothly at the spine edge
                val flippingLeftward = if (isRtl) !controller.isFlippingForward else controller.isFlippingForward
                val shadowAlpha = RealBookFlipMath.computeLeafShadowAlpha(progress)
                val sheenAlpha = RealBookFlipMath.computePaperHighlightAlpha(progress)

                val underneathIdx = if (controller.isFlippingForward) toIdx else fromIdx
                val turningIdx = if (controller.isFlippingForward) fromIdx else toIdx
                val turnT = if (controller.isFlippingForward) progress else (1f - progress)
                val hingeLeft = !isRtl
                val rotY = if (hingeLeft) -92f * turnT else 92f * turnT

                // Incoming page sitting crisp underneath
                Box(modifier = Modifier.fillMaxSize()) {
                    BookSpreadSurface(
                        spreadIdx = underneathIdx,
                        spreads = spreads,
                        useTwoPageSpread = false,
                        isRtl = isRtl,
                        isDarkTheme = isDarkTheme,
                        colorFilter = colorFilter,
                        globalRetryTick = globalRetryTick,
                        backgroundColor = backgroundColor,
                        onNextChapter = onReachChapterEnd,
                    )
                    // Sweeping cast shadow thrown by the lifting leaf onto the next page
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    if (flippingLeftward) {
                                        listOf(
                                            Color.Black.copy(alpha = shadowAlpha),
                                            Color.Transparent,
                                        )
                                    } else {
                                        listOf(
                                            Color.Transparent,
                                            Color.Black.copy(alpha = shadowAlpha),
                                        )
                                    },
                                ),
                            ),
                    )
                }

                // Lifting / turning leaf
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            rotationY = rotY
                            cameraDistance = cameraDist
                            transformOrigin = TransformOrigin(if (hingeLeft) 0f else 1f, 0.5f)
                            shadowElevation = (sin(turnT * Math.PI).toFloat() * 18f) * density.density
                        }
                        .background(backgroundColor),
                ) {
                    BookSpreadSurface(
                        spreadIdx = turningIdx,
                        spreads = spreads,
                        useTwoPageSpread = false,
                        isRtl = isRtl,
                        isDarkTheme = isDarkTheme,
                        colorFilter = colorFilter,
                        globalRetryTick = globalRetryTick,
                        backgroundColor = backgroundColor,
                        onNextChapter = onReachChapterEnd,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color.Black.copy(alpha = shadowAlpha * 0.35f),
                                        Color.White.copy(alpha = sheenAlpha),
                                        Color.Black.copy(alpha = shadowAlpha * 0.55f),
                                    ),
                                ),
                            ),
                    )
                }
            }
        }

        // Translucent side page-turn buttons (matching the BookReader controls)
        val canGoLeft = if (isRtl) controller.currentIndex < totalCount - 1 else controller.currentIndex > 0
        val canGoRight = if (isRtl) controller.currentIndex > 0 else controller.currentIndex < totalCount - 1
        AnimatedVisibility(
            visible = showFlipButtons && canGoLeft,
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
                    .clickable { if (isRtl) controller.turnNext() else controller.turnPrevious() },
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
            visible = showFlipButtons && canGoRight,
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
                    .clickable { if (isRtl) controller.turnPrevious() else controller.turnNext() },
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
}

private fun leftPageOf(spreadIdx: Int, spreads: List<List<ReadingPage>>, isRtl: Boolean): ReadingPage? {
    val pair = spreads.getOrNull(spreadIdx) ?: return null
    return if (isRtl) pair.getOrNull(1) ?: pair.getOrNull(0) else pair.getOrNull(0)
}

private fun rightPageOf(spreadIdx: Int, spreads: List<List<ReadingPage>>, isRtl: Boolean): ReadingPage? {
    val pair = spreads.getOrNull(spreadIdx) ?: return null
    return if (isRtl) pair.getOrNull(0) else pair.getOrNull(1)
}

@Composable
private fun BookSpreadSurface(
    spreadIdx: Int,
    spreads: List<List<ReadingPage>>,
    useTwoPageSpread: Boolean,
    isRtl: Boolean,
    isDarkTheme: Boolean,
    colorFilter: ColorFilter?,
    globalRetryTick: Int,
    backgroundColor: Color,
    onNextChapter: () -> Unit,
) {
    if (spreadIdx >= spreads.size) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundColor),
        ) {
            ChapterEndTile(
                autoAdvanceEnabled = true,
                autoAdvanceKey = "book_end_$spreadIdx",
                onNextChapter = onNextChapter,
            )
        }
        return
    }
    val pair = spreads[spreadIdx]
    if (useTwoPageSpread && pair.size == 2) {
        Box(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.fillMaxSize()) {
                val left = if (isRtl) pair[1] else pair[0]
                val right = if (isRtl) pair[0] else pair[1]
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    BookLeafSlot(left, false, colorFilter, globalRetryTick, backgroundColor, onNextChapter)
                }
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    BookLeafSlot(right, false, colorFilter, globalRetryTick, backgroundColor, onNextChapter)
                }
            }
            CenterSpineShadow(
                isDarkTheme = isDarkTheme,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    } else {
        BookLeafSlot(pair.first(), false, colorFilter, globalRetryTick, backgroundColor, onNextChapter)
    }
}

@Composable
private fun BookLeafSlot(
    page: ReadingPage?,
    isEndTile: Boolean,
    colorFilter: ColorFilter?,
    globalRetryTick: Int,
    backgroundColor: Color,
    onNextChapter: () -> Unit,
) {
    val context = LocalContext.current
    if (page == null) {
        if (isEndTile) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize().background(backgroundColor),
            ) {
                ChapterEndTile(onNextChapter = onNextChapter)
            }
        } else {
            Box(modifier = Modifier.fillMaxSize().background(backgroundColor))
        }
        return
    }
    val request = remember(page.url, globalRetryTick) {
        buildPageImageRequest(
            context = context,
            page = page,
            retryToken = "${globalRetryTick}_0",
            isVerticalWebtoon = false,
            isSpreadHalf = false,
        )
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor),
    ) {
        AsyncImage(
            model = request,
            contentDescription = "Manga page ${page.index + 1}",
            contentScale = ContentScale.Fit,
            colorFilter = colorFilter,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun CenterSpineShadow(
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    val alpha = if (isDarkTheme) 0.42f else 0.22f
    Row(modifier = modifier.width(24.dp).fillMaxHeight()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = alpha)),
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.Black.copy(alpha = alpha), Color.Transparent),
                    ),
                ),
        )
    }
}
