package com.aperture.app.ui.screens.reader

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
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
import coil.imageLoader
import com.aperture.app.data.provider.ReadingPage
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Pure physics helpers for the physical two-sided book leaf flip.
 * Modeled after classic two-page book readers with realistic center-spine hinging,
 * sweeping cast shadow, and subtle paper highlight.
 */
internal object RealBookFlipMath {
    // Fast initial lift, velvety cushioned landing.
    val FlipEasing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)

    // Avoid exact ±90° singular projection matrices in HWUI/Skia layers (prevents edge flashes).
    const val MAX_SAFE_ROTATION_DEG = 89.5f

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
    private var activeAnimJob: Job? = null

    val isAnimating: Boolean get() = targetIndex != null

    fun syncIndexImmediate(index: Int) {
        val clamped = index.coerceIn(0, (itemCount - 1).coerceAtLeast(0))
        if (targetIndex == null && currentIndex == clamped) return
        activeAnimJob?.cancel()
        activeAnimJob = null
        Snapshot.withMutableSnapshot {
            targetIndex = null
            currentIndex = clamped
        }
        scope.launch {
            flipProgress.snapTo(0f)
        }
    }

    fun cancelActiveAnimation() {
        activeAnimJob?.cancel()
        activeAnimJob = null
    }

    fun turnNext() {
        val base = targetIndex ?: currentIndex
        val next = base + 1
        if (next >= itemCount) return
        animateTo(next, forward = true)
    }

    fun turnPrevious() {
        val base = targetIndex ?: currentIndex
        val prev = base - 1
        if (prev < 0) return
        animateTo(prev, forward = false)
    }

    fun animateTo(destination: Int, forward: Boolean = destination > currentIndex) {
        val bounded = destination.coerceIn(0, (itemCount - 1).coerceAtLeast(0))
        if (bounded == currentIndex && targetIndex == null) return
        activeAnimJob?.cancel()
        activeAnimJob = scope.launch {
            val isSameTarget = targetIndex == bounded
            if (!isSameTarget) {
                flipProgress.snapTo(0f)
            }
            Snapshot.withMutableSnapshot {
                targetIndex = bounded
                isFlippingForward = forward
            }
            val remaining = (1f - flipProgress.value).coerceIn(0f, 1f)
            val durationMs = (500f * remaining).toInt().coerceIn(160, 520)
            flipProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMs, easing = RealBookFlipMath.FlipEasing),
            )
            // Switch atomically to the resting destination page BEFORE resetting progress
            // so no intermediate frame of the previous page can ever flash.
            Snapshot.withMutableSnapshot {
                currentIndex = bounded
                targetIndex = null
            }
            flipProgress.snapTo(0f)
            activeAnimJob = null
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
 * Manga convenience wrapper around the generic [RealBookFlipSurface].
 * Pre-warms adjacent spreads into Coil's memory cache with crossfade disabled
 * so page turns render instantaneously with zero blank or fade flash.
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
    zoomController: ReaderZoomController = rememberReaderZoomController(),
) {
    val context = LocalContext.current

    // Keep previous, current, and next two spreads hot in memory with zero crossfade.
    LaunchedEffect(controller.currentIndex, spreads, globalRetryTick) {
        if (spreads.isEmpty()) return@LaunchedEffect
        val loader = context.imageLoader
        val start = (controller.currentIndex - 1).coerceAtLeast(0)
        val end = (controller.currentIndex + 2).coerceAtMost(spreads.lastIndex)
        for (spreadIdx in start..end) {
            spreads[spreadIdx].forEach { page ->
                loader.enqueue(
                    buildPageImageRequest(
                        context = context,
                        page = page,
                        retryToken = "${globalRetryTick}_0",
                        isVerticalWebtoon = false,
                        isSpreadHalf = false,
                        crossfadeMs = 0,
                    ),
                )
            }
        }
    }

    RealBookFlipSurface(
        spreads = spreads,
        hasNextChapter = hasNextChapter,
        useTwoPageSpread = useTwoPageSpread,
        isRtl = isRtl,
        isDarkTheme = isDarkTheme,
        backgroundColor = backgroundColor,
        controller = controller,
        zoomController = zoomController,
        onSpreadChanged = onSpreadChanged,
        onToggleHud = onToggleHud,
        onReachChapterEnd = onReachChapterEnd,
        showFlipButtons = showFlipButtons,
        modifier = modifier,
    ) { page, isEndTile ->
        BookLeafSlot(
            page = page,
            isEndTile = isEndTile,
            colorFilter = colorFilter,
            globalRetryTick = globalRetryTick,
            backgroundColor = backgroundColor,
            onNextChapter = onReachChapterEnd,
        )
    }
}

/**
 * Flicker-free generic physical BookReader-style page turner shared by BOTH Manga and Novel:
 *  - All animated rotation, alpha, and shadow updates happen strictly in the draw/layer phase
 *    (`graphicsLayer` / `drawWithContent`) so there is ZERO full-tree recomposition per frame.
 *  - In 2-page spread mode: both front & back leaves stay mounted throughout the flip and
 *    swap purely via GPU `alpha` at 50% (never tearing down and remounting images mid-turn).
 *  - In 1-page mode: the outgoing leaf stays strictly within ±89.5° with GPU gradient shadows
 *    (no HWUI shadowElevation popping or singular matrix flicker).
 *  - Atomic snapshot commits prevent any 1-frame flash when landing on the next page.
 */
@Composable
fun <T> RealBookFlipSurface(
    spreads: List<List<T>>,
    hasNextChapter: Boolean,
    useTwoPageSpread: Boolean,
    isRtl: Boolean,
    isDarkTheme: Boolean,
    backgroundColor: Color,
    controller: RealBookFlipController,
    onSpreadChanged: (Int) -> Unit,
    onToggleHud: () -> Unit,
    onReachChapterEnd: () -> Unit,
    modifier: Modifier = Modifier,
    showFlipButtons: Boolean = false,
    zoomController: ReaderZoomController = rememberReaderZoomController(),
    leafContent: @Composable (item: T?, isEndTile: Boolean) -> Unit,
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

    LaunchedEffect(controller.currentIndex) {
        if (zoomController.isZoomed) {
            zoomController.reset()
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

        val dragModifier = Modifier
            .fillMaxSize()
            .pointerInput(totalCount, isRtl, zoomController) {
                var activeDragAccum = 0f
                detectHorizontalDragGestures(
                    onDragStart = {
                        controller.cancelActiveAnimation()
                        activeDragAccum = 0f
                        dragVelocity = 0f
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        if (zoomController.isZoomed) return@detectHorizontalDragGestures
                        change.consume()
                        activeDragAccum += dragAmount
                        val movingLeft = activeDragAccum < 0f
                        val wantsForward = if (isRtl) !movingLeft else movingLeft
                        val candidate = if (wantsForward) controller.currentIndex + 1 else controller.currentIndex - 1
                        if (candidate !in 0 until totalCount) {
                            return@detectHorizontalDragGestures
                        }
                        if (controller.targetIndex != candidate || controller.isFlippingForward != wantsForward) {
                            Snapshot.withMutableSnapshot {
                                controller.targetIndex = candidate
                                controller.isFlippingForward = wantsForward
                            }
                        }
                        val dragFactor = if (useTwoPageSpread) 0.92f else 1.0f
                        val rawProgress = (abs(activeDragAccum) / (widthPx * dragFactor)).coerceIn(0f, 1f)
                        dragVelocity = dragAmount * 60f
                        scope.launch {
                            controller.flipProgress.snapTo(rawProgress)
                        }
                    },
                    onDragEnd = {
                        if (zoomController.isZoomed) return@detectHorizontalDragGestures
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
                                        durationMillis = (400f * remaining).toInt().coerceIn(120, 420),
                                        easing = RealBookFlipMath.FlipEasing,
                                    ),
                                )
                                Snapshot.withMutableSnapshot {
                                    controller.currentIndex = target
                                    controller.targetIndex = null
                                }
                                controller.flipProgress.snapTo(0f)
                                controller.onIndexChanged?.invoke(target)
                            } else {
                                controller.flipProgress.animateTo(
                                    targetValue = 0f,
                                    animationSpec = tween(
                                        durationMillis = (280f * progress).toInt().coerceIn(100, 300),
                                        easing = RealBookFlipMath.FlipEasing,
                                    ),
                                )
                                Snapshot.withMutableSnapshot {
                                    controller.targetIndex = null
                                }
                            }
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            controller.flipProgress.animateTo(0f, tween(200))
                            Snapshot.withMutableSnapshot {
                                controller.targetIndex = null
                            }
                        }
                    },
                )
            }

        ReaderZoomBox(
            controller = zoomController,
            enableDoubleTap = true,
            showZoomBadge = true,
            onTap = { tapOffset, size ->
                if (zoomController.isZoomed) {
                    onToggleHud()
                } else {
                    val frac = tapOffset.x / size.width.toFloat().coerceAtLeast(1f)
                    when {
                        frac < 0.30f -> if (isRtl) controller.turnNext() else controller.turnPrevious()
                        frac > 0.70f -> if (isRtl) controller.turnPrevious() else controller.turnNext()
                        else -> onToggleHud()
                    }
                }
            },
        ) {
            Box(modifier = dragModifier) {
                val fromIdx = controller.currentIndex.coerceIn(0, (totalCount - 1).coerceAtLeast(0))
                val toIdx = controller.targetIndex

                if (toIdx == null) {
                    GenericSpreadSurface(
                        spreadIdx = fromIdx,
                        spreads = spreads,
                        useTwoPageSpread = useTwoPageSpread,
                        isRtl = isRtl,
                        isDarkTheme = isDarkTheme,
                        backgroundColor = backgroundColor,
                        onNextChapter = onReachChapterEnd,
                        leafContent = leafContent,
                    )
                } else if (useTwoPageSpread) {
                    val flippingLeftward = if (isRtl) !controller.isFlippingForward else controller.isFlippingForward

                    val fromLeft = leftItemOf(fromIdx, spreads, isRtl)
                    val fromRight = rightItemOf(fromIdx, spreads, isRtl)
                    val toLeft = leftItemOf(toIdx, spreads, isRtl)
                    val toRight = rightItemOf(toIdx, spreads, isRtl)

                    val staticLeft = if (flippingLeftward) fromLeft else toLeft
                    val staticRight = if (flippingLeftward) toRight else fromRight
                    val frontLeaf = if (flippingLeftward) fromRight else fromLeft
                    val backLeaf = if (flippingLeftward) toLeft else toRight

                    val staticLeftIsEnd = (if (flippingLeftward) fromIdx else toIdx) >= spreads.size
                    val staticRightIsEnd = (if (flippingLeftward) toIdx else fromIdx) >= spreads.size

                    // Base layer: static outer halves locked cleanly in place with draw-phase cast shadows.
                    Row(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .drawWithContent {
                                    drawContent()
                                    val p = controller.flipProgress.value.coerceIn(0f, 1f)
                                    val s = RealBookFlipMath.computeLeafShadowAlpha(p)
                                    val leftShadow = if (flippingLeftward && p > 0.5f) {
                                        s * (1f - (p - 0.5f) * 0.6f)
                                    } else if (!flippingLeftward && p < 0.5f) {
                                        s * 0.85f
                                    } else {
                                        0f
                                    }
                                    if (leftShadow > 0.005f) {
                                        drawRect(
                                            Brush.horizontalGradient(
                                                listOf(Color.Transparent, Color.Black.copy(alpha = leftShadow)),
                                            ),
                                        )
                                    }
                                },
                        ) {
                            key(staticLeft, staticLeftIsEnd) {
                                leafContent(staticLeft, staticLeftIsEnd)
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .drawWithContent {
                                    drawContent()
                                    val p = controller.flipProgress.value.coerceIn(0f, 1f)
                                    val s = RealBookFlipMath.computeLeafShadowAlpha(p)
                                    val rightShadow = if (flippingLeftward && p < 0.5f) {
                                        s * 0.85f
                                    } else if (!flippingLeftward && p > 0.5f) {
                                        s * (1f - (p - 0.5f) * 0.6f)
                                    } else {
                                        0f
                                    }
                                    if (rightShadow > 0.005f) {
                                        drawRect(
                                            Brush.horizontalGradient(
                                                listOf(Color.Black.copy(alpha = rightShadow), Color.Transparent),
                                            ),
                                        )
                                    }
                                },
                        ) {
                            key(staticRight, staticRightIsEnd) {
                                leafContent(staticRight, staticRightIsEnd)
                            }
                        }
                    }

                    CenterSpineShadow(
                        isDarkTheme = isDarkTheme,
                        modifier = Modifier.align(Alignment.Center),
                    )

                    // Front leaf (mounted for entire flip; hidden cleanly via GPU alpha at 50%).
                    Row(modifier = Modifier.fillMaxSize()) {
                        if (flippingLeftward) {
                            Box(modifier = Modifier.weight(1f).fillMaxHeight())
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .graphicsLayer {
                                    val p = controller.flipProgress.value.coerceIn(0f, 1f)
                                    alpha = if (p < 0.5f) 1f else 0f
                                    rotationY = RealBookFlipMath
                                        .computeFrontHalfRotationY(p, flippingLeftward)
                                        .coerceIn(
                                            -RealBookFlipMath.MAX_SAFE_ROTATION_DEG,
                                            RealBookFlipMath.MAX_SAFE_ROTATION_DEG,
                                        )
                                    cameraDistance = cameraDist
                                    transformOrigin = TransformOrigin(if (flippingLeftward) 0f else 1f, 0.5f)
                                }
                                .background(backgroundColor)
                                .drawWithContent {
                                    drawContent()
                                    val p = controller.flipProgress.value.coerceIn(0f, 1f)
                                    if (p < 0.5f) {
                                        val s = RealBookFlipMath.computeLeafShadowAlpha(p)
                                        val h = RealBookFlipMath.computePaperHighlightAlpha(p)
                                        if (s > 0.005f || h > 0.005f) {
                                            drawRect(
                                                Brush.horizontalGradient(
                                                    if (flippingLeftward) {
                                                        listOf(
                                                            Color.Black.copy(alpha = s * 0.45f),
                                                            Color.White.copy(alpha = h),
                                                            Color.Black.copy(alpha = s * 0.55f),
                                                        )
                                                    } else {
                                                        listOf(
                                                            Color.Black.copy(alpha = s * 0.55f),
                                                            Color.White.copy(alpha = h),
                                                            Color.Black.copy(alpha = s * 0.45f),
                                                        )
                                                    },
                                                ),
                                            )
                                        }
                                    }
                                },
                        ) {
                            key(frontLeaf, fromIdx >= spreads.size) {
                                leafContent(frontLeaf, fromIdx >= spreads.size)
                            }
                        }
                        if (!flippingLeftward) {
                            Box(modifier = Modifier.weight(1f).fillMaxHeight())
                        }
                    }

                    // Back leaf (mounted for entire flip; revealed cleanly via GPU alpha at 50%).
                    Row(modifier = Modifier.fillMaxSize()) {
                        if (!flippingLeftward) {
                            Box(modifier = Modifier.weight(1f).fillMaxHeight())
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .graphicsLayer {
                                    val p = controller.flipProgress.value.coerceIn(0f, 1f)
                                    alpha = if (p >= 0.5f) 1f else 0f
                                    rotationY = RealBookFlipMath
                                        .computeBackHalfRotationY(p, flippingLeftward)
                                        .coerceIn(
                                            -RealBookFlipMath.MAX_SAFE_ROTATION_DEG,
                                            RealBookFlipMath.MAX_SAFE_ROTATION_DEG,
                                        )
                                    cameraDistance = cameraDist
                                    transformOrigin = TransformOrigin(if (flippingLeftward) 1f else 0f, 0.5f)
                                }
                                .background(backgroundColor)
                                .drawWithContent {
                                    drawContent()
                                    val p = controller.flipProgress.value.coerceIn(0f, 1f)
                                    if (p >= 0.5f) {
                                        val s = RealBookFlipMath.computeLeafShadowAlpha(p)
                                        val h = RealBookFlipMath.computePaperHighlightAlpha(p)
                                        if (s > 0.005f || h > 0.005f) {
                                            drawRect(
                                                Brush.horizontalGradient(
                                                    if (flippingLeftward) {
                                                        listOf(
                                                            Color.Black.copy(alpha = s * 0.5f),
                                                            Color.White.copy(alpha = h),
                                                            Color.Black.copy(alpha = s * 0.35f),
                                                        )
                                                    } else {
                                                        listOf(
                                                            Color.Black.copy(alpha = s * 0.35f),
                                                            Color.White.copy(alpha = h),
                                                            Color.Black.copy(alpha = s * 0.5f),
                                                        )
                                                    },
                                                ),
                                            )
                                        }
                                    }
                                },
                        ) {
                            key(backLeaf, toIdx >= spreads.size) {
                                leafContent(backLeaf, toIdx >= spreads.size)
                            }
                        }
                        if (flippingLeftward) {
                            Box(modifier = Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                } else {
                    // Single-page physical leaf flip (draw-phase animations only, zero shadow pop).
                    val flippingLeftward = if (isRtl) !controller.isFlippingForward else controller.isFlippingForward
                    val underneathIdx = if (controller.isFlippingForward) toIdx else fromIdx
                    val turningIdx = if (controller.isFlippingForward) fromIdx else toIdx
                    val hingeLeft = !isRtl

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                drawContent()
                                val p = controller.flipProgress.value.coerceIn(0f, 1f)
                                val s = RealBookFlipMath.computeLeafShadowAlpha(p)
                                if (s > 0.005f) {
                                    drawRect(
                                        Brush.horizontalGradient(
                                            if (flippingLeftward) {
                                                listOf(Color.Black.copy(alpha = s), Color.Transparent)
                                            } else {
                                                listOf(Color.Transparent, Color.Black.copy(alpha = s))
                                            },
                                        ),
                                    )
                                }
                            },
                    ) {
                        key(underneathIdx) {
                            GenericSpreadSurface(
                                spreadIdx = underneathIdx,
                                spreads = spreads,
                                useTwoPageSpread = false,
                                isRtl = isRtl,
                                isDarkTheme = isDarkTheme,
                                backgroundColor = backgroundColor,
                                onNextChapter = onReachChapterEnd,
                                leafContent = leafContent,
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val p = controller.flipProgress.value.coerceIn(0f, 1f)
                                val turnT = if (controller.isFlippingForward) p else (1f - p)
                                val rawRot = if (hingeLeft) -90f * turnT else 90f * turnT
                                rotationY = rawRot.coerceIn(
                                    -RealBookFlipMath.MAX_SAFE_ROTATION_DEG,
                                    RealBookFlipMath.MAX_SAFE_ROTATION_DEG,
                                )
                                cameraDistance = cameraDist
                                transformOrigin = TransformOrigin(if (hingeLeft) 0f else 1f, 0.5f)
                                // Fade gently out only in the final 4 degrees so the leaf never pops edge-on.
                                alpha = if (turnT > 0.94f) ((1f - turnT) / 0.06f).coerceIn(0f, 1f) else 1f
                            }
                            .background(backgroundColor)
                            .drawWithContent {
                                drawContent()
                                val p = controller.flipProgress.value.coerceIn(0f, 1f)
                                val s = RealBookFlipMath.computeLeafShadowAlpha(p)
                                val h = RealBookFlipMath.computePaperHighlightAlpha(p)
                                if (s > 0.005f || h > 0.005f) {
                                    drawRect(
                                        Brush.horizontalGradient(
                                            listOf(
                                                Color.Black.copy(alpha = s * 0.35f),
                                                Color.White.copy(alpha = h),
                                                Color.Black.copy(alpha = s * 0.55f),
                                            ),
                                        ),
                                    )
                                }
                            },
                    ) {
                        key(turningIdx) {
                            GenericSpreadSurface(
                                spreadIdx = turningIdx,
                                spreads = spreads,
                                useTwoPageSpread = false,
                                isRtl = isRtl,
                                isDarkTheme = isDarkTheme,
                                backgroundColor = backgroundColor,
                                onNextChapter = onReachChapterEnd,
                                leafContent = leafContent,
                            )
                        }
                    }
                }
            }
        }

        val canGoLeft = if (isRtl) controller.currentIndex < totalCount - 1 else controller.currentIndex > 0
        val canGoRight = if (isRtl) controller.currentIndex > 0 else controller.currentIndex < totalCount - 1
        ReaderSideTurnButtons(
            visible = showFlipButtons,
            canGoLeft = canGoLeft,
            canGoRight = canGoRight,
            onGoLeft = { if (isRtl) controller.turnNext() else controller.turnPrevious() },
            onGoRight = { if (isRtl) controller.turnPrevious() else controller.turnNext() },
        )
    }
}

private fun <T> leftItemOf(spreadIdx: Int, spreads: List<List<T>>, isRtl: Boolean): T? {
    val pair = spreads.getOrNull(spreadIdx) ?: return null
    return if (isRtl) pair.getOrNull(1) ?: pair.getOrNull(0) else pair.getOrNull(0)
}

private fun <T> rightItemOf(spreadIdx: Int, spreads: List<List<T>>, isRtl: Boolean): T? {
    val pair = spreads.getOrNull(spreadIdx) ?: return null
    return if (isRtl) pair.getOrNull(0) else pair.getOrNull(1)
}

@Composable
private fun <T> GenericSpreadSurface(
    spreadIdx: Int,
    spreads: List<List<T>>,
    useTwoPageSpread: Boolean,
    isRtl: Boolean,
    isDarkTheme: Boolean,
    backgroundColor: Color,
    onNextChapter: () -> Unit,
    leafContent: @Composable (item: T?, isEndTile: Boolean) -> Unit,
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
                    key(left) { leafContent(left, false) }
                }
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    key(right) { leafContent(right, false) }
                }
            }
            CenterSpineShadow(
                isDarkTheme = isDarkTheme,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    } else {
        key(pair.first()) {
            leafContent(pair.first(), false)
        }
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
    // Disable crossfade & bind placeholderMemoryCacheKey so cached pages render on frame 0 (zero flash).
    val request = remember(page.url, globalRetryTick) {
        buildPageImageRequest(
            context = context,
            page = page,
            retryToken = "${globalRetryTick}_0",
            isVerticalWebtoon = false,
            isSpreadHalf = false,
            crossfadeMs = 0,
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
internal fun CenterSpineShadow(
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
