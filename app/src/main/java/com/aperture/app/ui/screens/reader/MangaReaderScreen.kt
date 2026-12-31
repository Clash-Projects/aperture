package com.aperture.app.ui.screens.reader

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.imageLoader
import coil.memory.MemoryCache
import coil.request.ImageRequest
import coil.size.Dimension
import coil.size.Size
import com.aperture.app.data.provider.ReadingPage
import com.aperture.app.domain.model.MangaPageAnimation
import com.aperture.app.domain.model.MangaReaderTheme
import com.aperture.app.domain.model.MangaReadingModePref
import com.aperture.app.domain.model.MangaSpreadMode
import com.aperture.app.domain.model.ApertureUiStyle
import com.aperture.app.ui.components.ApertureSlider
import com.aperture.app.ui.components.KeepScreenOn
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.components.LocalUiStyle
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.navigation.MangaReaderPayload
import com.aperture.app.ui.theme.ApertureColors
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

internal fun groupPagesIntoSpreads(
    pages: List<ReadingPage>,
    twoPageEnabled: Boolean,
): List<List<ReadingPage>> {
    if (pages.isEmpty()) return emptyList()
    if (!twoPageEnabled) return pages.map { listOf(it) }
    return pages.chunked(2)
}

internal fun spreadIndexForPage(
    pageIndex: Int,
    spreads: List<List<ReadingPage>>,
    twoPageEnabled: Boolean,
): Int {
    if (spreads.isEmpty()) return 0
    val safePage = pageIndex.coerceAtLeast(0)
    val idx = if (twoPageEnabled) safePage / 2 else safePage
    return idx.coerceIn(0, spreads.lastIndex)
}

internal fun firstPageIndexOfSpread(
    spreadIndex: Int,
    twoPageEnabled: Boolean,
    totalPages: Int,
): Int {
    if (totalPages <= 0) return 0
    val safeSpread = spreadIndex.coerceAtLeast(0)
    val pageIdx = if (twoPageEnabled) safeSpread * 2 else safeSpread
    return pageIdx.coerceIn(0, totalPages - 1)
}

internal fun formatPagePositionLabel(
    currentPage: Int,
    totalPages: Int,
    twoPageEnabled: Boolean,
): String {
    if (totalPages <= 0) return "0 / 0"
    val safePage = currentPage.coerceIn(0, totalPages - 1)
    if (!twoPageEnabled || totalPages == 1) {
        return "${safePage + 1} / $totalPages"
    }
    val start = (safePage / 2) * 2
    val end = (start + 1).coerceAtMost(totalPages - 1)
    return if (end > start) "${start + 1}–${end + 1} / $totalPages" else "${start + 1} / $totalPages"
}

internal fun pageColorFilterFor(theme: MangaReaderTheme): ColorFilter? = when (theme) {
    MangaReaderTheme.DEFAULT -> null
    MangaReaderTheme.SEPIA -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                0.96f, 0f, 0f, 0f, 4f,
                0f, 0.89f, 0f, 0f, -2f,
                0f, 0f, 0.74f, 0f, -8f,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
    // Soft smart-invert turns glaring white manga pages into calm charcoal with crisp light ink.
    MangaReaderTheme.DARK -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                -0.88f, 0f, 0f, 0f, 224f,
                0f, -0.88f, 0f, 0f, 224f,
                0f, 0f, -0.90f, 0f, 232f,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
}

internal fun readerBackgroundFor(theme: MangaReaderTheme): Color = when (theme) {
    MangaReaderTheme.DEFAULT -> Color(0xFF0A0A0C)
    MangaReaderTheme.SEPIA -> Color(0xFF231C14)
    MangaReaderTheme.DARK -> Color(0xFF0D0E12)
}

@Composable
fun MangaReaderScreen(
    payload: MangaReaderPayload,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MangaReaderViewModel = hiltViewModel(),
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val readingMode = MangaReadingModePref.fromKey(prefs.mangaReadingMode)
    val pageAnimation = MangaPageAnimation.fromKey(prefs.mangaPageAnimation)
    val spreadMode = MangaSpreadMode.fromKey(prefs.mangaSpreadMode)
    val readerTheme = MangaReaderTheme.fromKey(prefs.mangaReaderTheme)
    val pageDim = prefs.mangaPageDim.coerceIn(0f, 0.55f)
    val pageColorFilter = remember(readerTheme) { pageColorFilterFor(readerTheme) }
    val readerBackground = remember(readerTheme) { readerBackgroundFor(readerTheme) }

    val pages = remember(payload.pages) { payload.pages.sortedBy { it.index } }
    val safeInitialPage = if (pages.isEmpty()) 0 else payload.initialPage.coerceIn(0, pages.lastIndex)
    val isTv = LocalIsTv.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val density = LocalDensity.current.density

    KeepScreenOn()
    var showHud by remember { mutableStateOf(false) }
    var showSettingsBar by remember { mutableStateOf(false) }
    var currentPage by remember(payload.title, payload.chapterTitle) { mutableIntStateOf(safeInitialPage) }
    var globalRetryTick by remember(payload.title, payload.chapterTitle) { mutableIntStateOf(0) }
    val zoomController = rememberReaderZoomController()
    var chapterEndAdvanced by remember(payload.title, payload.chapterTitle) { mutableStateOf(false) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubValue by remember { mutableFloatStateOf(safeInitialPage.toFloat()) }

    BackHandler(enabled = showSettingsBar) {
        showSettingsBar = false
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(readerBackground),
    ) {
        val isWideScreen = maxWidth >= 600.dp || isTv
        val isVerticalFlow = readingMode == MangaReadingModePref.VERTICAL || readingMode == MangaReadingModePref.PDF
        val useTwoPageSpread = !isVerticalFlow && when (spreadMode) {
            MangaSpreadMode.AUTO -> isWideScreen
            MangaSpreadMode.SINGLE -> false
            MangaSpreadMode.TWO_PAGE -> true
        }
        val spreads = remember(pages, useTwoPageSpread) {
            groupPagesIntoSpreads(pages, useTwoPageSpread)
        }
        val hasNextChapter = payload.onNextChapter != null
        val listState = rememberLazyListState(initialFirstVisibleItemIndex = safeInitialPage)
        val pagerPageCount = if (spreads.isEmpty()) 1 else spreads.size + if (hasNextChapter) 1 else 0
        val initialSpreadIndex = spreadIndexForPage(currentPage, spreads, useTwoPageSpread)
        val pagerState = rememberPagerState(
            initialPage = initialSpreadIndex,
            pageCount = { pagerPageCount },
        )
        val bookFlipController = rememberRealBookFlipController(initialIndex = initialSpreadIndex)
        val isRealBookFlipMode = !isVerticalFlow && pageAnimation == MangaPageAnimation.BOOK_FLIP
        val isInstantMode = !isVerticalFlow && pageAnimation == MangaPageAnimation.NONE
        var instantSpreadIndex by remember(payload.title, payload.chapterTitle) {
            mutableIntStateOf(initialSpreadIndex)
        }

        val turnToSpread: (Int) -> Unit = { targetSpread ->
            if (spreads.isNotEmpty()) {
                val bounded = targetSpread.coerceIn(0, pagerPageCount - 1)
                zoomController.reset()
                when {
                    isRealBookFlipMode -> bookFlipController.animateTo(bounded)
                    isInstantMode -> {
                        instantSpreadIndex = bounded
                        if (hasNextChapter && bounded >= spreads.size && !chapterEndAdvanced) {
                            chapterEndAdvanced = true
                            payload.onNextChapter?.invoke()
                        } else {
                            currentPage = firstPageIndexOfSpread(bounded, useTwoPageSpread, pages.size)
                        }
                    }
                    else -> {
                        scope.launch {
                            pagerState.animateScrollToPage(
                                page = bounded,
                                animationSpec = tween(
                                    durationMillis = 280,
                                    easing = FastOutSlowInEasing,
                                ),
                            )
                        }
                    }
                }
            }
        }

        // Keep reader anchored on the exact same page when switching reading mode or spread layout.
        LaunchedEffect(readingMode, useTwoPageSpread, spreads.size, pageAnimation) {
            zoomController.reset()
            if (pages.isNotEmpty()) {
                val targetPage = currentPage.coerceIn(0, pages.lastIndex)
                if (isVerticalFlow) {
                    listState.scrollToItem(targetPage)
                } else {
                    val targetSpread = spreadIndexForPage(targetPage, spreads, useTwoPageSpread)
                    instantSpreadIndex = targetSpread
                    pagerState.scrollToPage(targetSpread)
                    bookFlipController.syncIndexImmediate(targetSpread)
                }
            }
        }

        // Reset position only when chapter changes or pages finish loading for the first time.
        LaunchedEffect(payload.title, payload.chapterTitle, pages.size) {
            val target = safeInitialPage
            currentPage = target
            scrubValue = target.toFloat()
            chapterEndAdvanced = false
            zoomController.reset()
            if (pages.isNotEmpty()) {
                if (isVerticalFlow) {
                    listState.scrollToItem(target)
                } else {
                    val targetSpread = spreadIndexForPage(target, spreads, useTwoPageSpread)
                    instantSpreadIndex = targetSpread
                    pagerState.scrollToPage(targetSpread)
                    bookFlipController.syncIndexImmediate(targetSpread)
                }
            }
        }

        // Track visible page in vertical webtoon mode.
        LaunchedEffect(readingMode, listState, pages.size) {
            if (readingMode == MangaReadingModePref.VERTICAL && pages.isNotEmpty()) {
                snapshotFlow { listState.firstVisibleItemIndex }
                    .distinctUntilChanged()
                    .collect { index ->
                        currentPage = index.coerceIn(0, pages.lastIndex)
                    }
            }
        }

        // Track visible spread in horizontal slide mode, and auto-advance on trailing end page.
        LaunchedEffect(readingMode, isRealBookFlipMode, isInstantMode, pagerState, spreads.size, useTwoPageSpread, hasNextChapter) {
            if (!isVerticalFlow && !isRealBookFlipMode && !isInstantMode && spreads.isNotEmpty()) {
                snapshotFlow { pagerState.currentPage }
                    .distinctUntilChanged()
                    .collect { spreadIdx ->
                        zoomController.reset()
                        if (hasNextChapter && spreadIdx >= spreads.size && !chapterEndAdvanced) {
                            chapterEndAdvanced = true
                            payload.onNextChapter?.invoke()
                        } else {
                            currentPage = firstPageIndexOfSpread(spreadIdx, useTwoPageSpread, pages.size)
                        }
                    }
            }
        }

        // Prefetch generous forward pages ahead so turning/scrolling feels instant.
        LaunchedEffect(currentPage, pages, globalRetryTick, useTwoPageSpread, readingMode) {
            if (pages.isEmpty() || readingMode == MangaReadingModePref.PDF) return@LaunchedEffect
            val prefetchCount = if (useTwoPageSpread) MANGA_PREFETCH_AHEAD + 4 else MANGA_PREFETCH_AHEAD
            val retainCount = if (useTwoPageSpread) MANGA_RETAIN_BEHIND * 2 else MANGA_RETAIN_BEHIND
            val loader = context.imageLoader
            val retainStart = (currentPage - retainCount).coerceAtLeast(0)
            val prefetchEnd = (currentPage + prefetchCount).coerceAtMost(pages.lastIndex)
            for (idx in (currentPage + 1)..prefetchEnd) {
                loader.enqueue(
                    buildPageImageRequest(
                        context = context,
                        page = pages[idx],
                        retryToken = "${globalRetryTick}_0",
                        isVerticalWebtoon = readingMode == MangaReadingModePref.VERTICAL,
                        isSpreadHalf = useTwoPageSpread,
                        crossfadeMs = if (pageAnimation == MangaPageAnimation.BOOK_FLIP) 0 else 140,
                    ),
                )
            }
            val memCache = loader.memoryCache
            if (memCache != null) {
                pages.forEachIndexed { idx, page ->
                    if (idx < retainStart || idx > prefetchEnd) {
                        memCache.remove(MemoryCache.Key("${page.url}#${globalRetryTick}_0"))
                    }
                }
            }
        }

        // Trigger next-chapter metadata + page list prefetch when nearing the end of this chapter.
        var nextChapterPrefetchRequested by remember(payload.title, payload.chapterTitle) { mutableStateOf(false) }
        LaunchedEffect(currentPage, pages.size, payload.onPrefetchNextChapter) {
            if (nextChapterPrefetchRequested || pages.isEmpty() || payload.onPrefetchNextChapter == null) {
                return@LaunchedEffect
            }
            val nearEndByCount = currentPage >= (pages.lastIndex - 3).coerceAtLeast(0)
            val nearEndByRatio = pages.size >= 4 && currentPage >= (pages.size * 0.7f).toInt()
            if (nearEndByCount || nearEndByRatio) {
                nextChapterPrefetchRequested = true
                payload.onPrefetchNextChapter.invoke()
            }
        }

        // Pre-download the first pages of the next chapter straight into Coil's memory & disk cache.
        LaunchedEffect(payload.nextChapterPrefetchPages, globalRetryTick, useTwoPageSpread, readingMode) {
            val upcoming = payload.nextChapterPrefetchPages
            if (upcoming.isEmpty() || readingMode == MangaReadingModePref.PDF) return@LaunchedEffect
            val loader = context.imageLoader
            upcoming.take(MANGA_NEXT_CHAPTER_PREFETCH_PAGES).forEach { page ->
                loader.enqueue(
                    buildPageImageRequest(
                        context = context,
                        page = page,
                        retryToken = "${globalRetryTick}_0",
                        isVerticalWebtoon = readingMode == MangaReadingModePref.VERTICAL,
                        isSpreadHalf = useTwoPageSpread,
                        crossfadeMs = if (pageAnimation == MangaPageAnimation.BOOK_FLIP) 0 else 140,
                    ),
                )
            }
        }

        LaunchedEffect(currentPage, isScrubbing) {
            if (!isScrubbing) {
                scrubValue = currentPage.toFloat()
            }
        }

        LaunchedEffect(currentPage, pages.size, payload.title, payload.chapterTitle) {
            if (pages.isNotEmpty()) {
                payload.onSaveProgress?.invoke(currentPage, pages.size)
            }
        }

        val toggleHud: () -> Unit = {
            if (showSettingsBar) {
                showSettingsBar = false
            } else {
                showHud = !showHud
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || showSettingsBar || payload.isLoading || pages.isEmpty()) {
                        return@onPreviewKeyEvent false
                    }
                    when {
                        !isVerticalFlow && event.key == Key.DirectionLeft -> {
                            val activeIdx = when {
                                isRealBookFlipMode -> bookFlipController.currentIndex
                                isInstantMode -> instantSpreadIndex
                                else -> pagerState.currentPage
                            }
                            val delta = if (readingMode == MangaReadingModePref.RTL) 1 else -1
                            turnToSpread(activeIdx + delta)
                            true
                        }
                        !isVerticalFlow && event.key == Key.DirectionRight -> {
                            val activeIdx = when {
                                isRealBookFlipMode -> bookFlipController.currentIndex
                                isInstantMode -> instantSpreadIndex
                                else -> pagerState.currentPage
                            }
                            val delta = if (readingMode == MangaReadingModePref.RTL) -1 else 1
                            turnToSpread(activeIdx + delta)
                            true
                        }
                        !showHud && (event.key == Key.DirectionCenter || event.key == Key.Enter) -> {
                            showHud = true
                            true
                        }
                        else -> false
                    }
                },
        ) {
            if (payload.isLoading) {
                MangaLoadingState(
                    chapterTitle = payload.chapterTitle.ifBlank { payload.title },
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (pages.isEmpty()) {
                MangaEmptyState(
                    errorMessage = payload.error,
                    onRetry = {
                        val retry = payload.onRetry
                        if (retry != null) retry() else globalRetryTick += 1
                    },
                    onBack = onBack,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                when (readingMode) {
                    MangaReadingModePref.PDF -> {
                        MangaPdfViewer(
                            mangaTitle = payload.title,
                            chapterTitle = payload.chapterTitle,
                            pages = pages,
                            listState = listState,
                            colorFilter = pageColorFilter,
                            showActionBar = showHud && !showSettingsBar,
                            hasNextChapter = hasNextChapter,
                            zoomController = zoomController,
                            onToggleHud = toggleHud,
                            onCurrentPageChanged = { idx, _ ->
                                currentPage = idx.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
                            },
                            onNextChapter = {
                                if (!chapterEndAdvanced) {
                                    chapterEndAdvanced = true
                                    payload.onNextChapter?.invoke()
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    MangaReadingModePref.VERTICAL -> {
                        ReaderZoomBox(
                            controller = zoomController,
                            enableDoubleTap = true,
                            showZoomBadge = true,
                            onTap = { _, _ -> toggleHud() },
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            LazyColumn(
                                state = listState,
                                userScrollEnabled = !zoomController.isZoomed,
                                contentPadding = PaddingValues(vertical = 8.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                itemsIndexed(
                                    items = pages,
                                    key = { index, page -> "${page.index}_${index}_${page.url}" },
                                ) { index, page ->
                                    VerticalMangaPageItem(
                                        page = page,
                                        pageNumber = index + 1,
                                        globalRetryTick = globalRetryTick,
                                        colorFilter = pageColorFilter,
                                        onPageError = viewModel::logPageError,
                                    )
                                }
                                if (hasNextChapter) {
                                    item(key = "chapter_end_next") {
                                        ChapterEndTile(
                                            autoAdvanceEnabled = !payload.isLoading && !chapterEndAdvanced,
                                            autoAdvanceKey = "${payload.title}|${payload.chapterTitle}",
                                            onNextChapter = {
                                                if (!chapterEndAdvanced) {
                                                    chapterEndAdvanced = true
                                                    payload.onNextChapter?.invoke()
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    MangaReadingModePref.LTR,
                    MangaReadingModePref.RTL,
                    -> {
                        val isRtl = readingMode == MangaReadingModePref.RTL
                        when {
                            isRealBookFlipMode -> {
                                RealBookFlipView(
                                    spreads = spreads,
                                    hasNextChapter = hasNextChapter,
                                    useTwoPageSpread = useTwoPageSpread,
                                    isRtl = isRtl,
                                    isDarkTheme = readerTheme == MangaReaderTheme.DARK,
                                    colorFilter = pageColorFilter,
                                    globalRetryTick = globalRetryTick,
                                    backgroundColor = readerBackground,
                                    controller = bookFlipController,
                                    zoomController = zoomController,
                                    onSpreadChanged = { spreadIdx ->
                                        currentPage = firstPageIndexOfSpread(spreadIdx, useTwoPageSpread, pages.size)
                                    },
                                    onToggleHud = toggleHud,
                                    showFlipButtons = showHud && !showSettingsBar,
                                    onReachChapterEnd = {
                                        if (!chapterEndAdvanced) {
                                            chapterEndAdvanced = true
                                            payload.onNextChapter?.invoke()
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }

                            isInstantMode -> {
                                InstantPagedView(
                                    currentIndex = instantSpreadIndex,
                                    totalCount = pagerPageCount,
                                    isRtl = isRtl,
                                    showNavButtons = showHud && !showSettingsBar,
                                    backgroundColor = readerBackground,
                                    zoomController = zoomController,
                                    onNavigateTo = turnToSpread,
                                    onToggleHud = toggleHud,
                                    modifier = Modifier.fillMaxSize(),
                                ) { spreadIdx ->
                                    if (spreadIdx >= spreads.size) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.fillMaxSize(),
                                        ) {
                                            ChapterEndTile(
                                                autoAdvanceEnabled = !payload.isLoading && !chapterEndAdvanced,
                                                autoAdvanceKey = "instant_end_${payload.title}|${payload.chapterTitle}",
                                                onNextChapter = {
                                                    if (!chapterEndAdvanced) {
                                                        chapterEndAdvanced = true
                                                        payload.onNextChapter?.invoke()
                                                    }
                                                },
                                            )
                                        }
                                    } else {
                                        val spreadPages = spreads[spreadIdx]
                                        val basePageNum = (if (useTwoPageSpread) spreadIdx * 2 else spreadIdx) + 1
                                        if (useTwoPageSpread && spreadPages.size == 2) {
                                            TwoPageSpreadItem(
                                                firstPage = spreadPages[0],
                                                secondPage = spreadPages[1],
                                                firstPageNumber = basePageNum,
                                                secondPageNumber = basePageNum + 1,
                                                isRtl = isRtl,
                                                isDarkTheme = readerTheme == MangaReaderTheme.DARK,
                                                colorFilter = pageColorFilter,
                                                globalRetryTick = globalRetryTick,
                                                onPageError = viewModel::logPageError,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            StaticMangaPageItem(
                                                page = spreadPages[0],
                                                pageNumber = basePageNum,
                                                globalRetryTick = globalRetryTick,
                                                colorFilter = pageColorFilter,
                                                onPageError = viewModel::logPageError,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        }
                                    }
                                }
                            }

                            else -> {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    ReaderZoomBox(
                                        controller = zoomController,
                                        enableDoubleTap = true,
                                        showZoomBadge = true,
                                        onTap = { tapOffset, size ->
                                            if (zoomController.isZoomed) {
                                                toggleHud()
                                            } else {
                                                val frac = tapOffset.x / size.width.toFloat().coerceAtLeast(1f)
                                                when {
                                                    frac < 0.30f -> {
                                                        val delta = if (isRtl) 1 else -1
                                                        turnToSpread(pagerState.currentPage + delta)
                                                    }
                                                    frac > 0.70f -> {
                                                        val delta = if (isRtl) -1 else 1
                                                        turnToSpread(pagerState.currentPage + delta)
                                                    }
                                                    else -> toggleHud()
                                                }
                                            }
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                    ) {
                                        HorizontalPager(
                                            state = pagerState,
                                            beyondViewportPageCount = if (useTwoPageSpread) 2 else MANGA_PREFETCH_AHEAD,
                                            reverseLayout = isRtl,
                                            userScrollEnabled = !zoomController.isZoomed,
                                            key = { spreadIdx ->
                                                if (spreadIdx in spreads.indices) {
                                                    val first = spreads[spreadIdx].first()
                                                    "spread_${spreadIdx}_${first.index}_${first.url}"
                                                } else {
                                                    "chapter_end_next"
                                                }
                                            },
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clipToBounds(),
                                        ) { spreadIdx ->
                                            val rawOffset = (pagerState.currentPage - spreadIdx) + pagerState.currentPageOffsetFraction
                                            val pageTurnModifier = Modifier.bookPageTransition(
                                                pageOffset = rawOffset,
                                                animation = pageAnimation,
                                                isRtl = isRtl,
                                                density = density,
                                                backgroundColor = readerBackground,
                                            )

                                            if (spreadIdx >= spreads.size) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .then(pageTurnModifier),
                                                ) {
                                                    ChapterEndTile(
                                                        onNextChapter = {
                                                            if (!chapterEndAdvanced) {
                                                                chapterEndAdvanced = true
                                                                payload.onNextChapter?.invoke()
                                                            }
                                                        },
                                                    )
                                                }
                                            } else {
                                                val spreadPages = spreads[spreadIdx]
                                                val basePageNum = (if (useTwoPageSpread) spreadIdx * 2 else spreadIdx) + 1
                                                if (useTwoPageSpread && spreadPages.size == 2) {
                                                    TwoPageSpreadItem(
                                                        firstPage = spreadPages[0],
                                                        secondPage = spreadPages[1],
                                                        firstPageNumber = basePageNum,
                                                        secondPageNumber = basePageNum + 1,
                                                        isRtl = isRtl,
                                                        isDarkTheme = readerTheme == MangaReaderTheme.DARK,
                                                        colorFilter = pageColorFilter,
                                                        globalRetryTick = globalRetryTick,
                                                        onPageError = viewModel::logPageError,
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .then(pageTurnModifier),
                                                    )
                                                } else {
                                                    StaticMangaPageItem(
                                                        page = spreadPages[0],
                                                        pageNumber = basePageNum,
                                                        globalRetryTick = globalRetryTick,
                                                        colorFilter = pageColorFilter,
                                                        onPageError = viewModel::logPageError,
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .then(pageTurnModifier),
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    val canGoLeft = if (isRtl) pagerState.currentPage < pagerPageCount - 1 else pagerState.currentPage > 0
                                    val canGoRight = if (isRtl) pagerState.currentPage > 0 else pagerState.currentPage < pagerPageCount - 1
                                    ReaderSideTurnButtons(
                                        visible = showHud && !showSettingsBar,
                                        canGoLeft = canGoLeft,
                                        canGoRight = canGoRight,
                                        onGoLeft = { turnToSpread(pagerState.currentPage + if (isRtl) 1 else -1) },
                                        onGoRight = { turnToSpread(pagerState.currentPage + if (isRtl) -1 else 1) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Optional page dimming overlay (sits over pages, never dims HUD controls).
            if (pageDim > 0.01f && !payload.isLoading && pages.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = pageDim)),
                )
            }

            // Top HUD bar (title, chapter, quick Night Mode toggle, Settings toggle)
            AnimatedVisibility(
                visible = showHud || showSettingsBar || payload.isLoading || pages.isEmpty(),
                enter = fadeIn() + slideInVertically { -it },
                exit = fadeOut() + slideOutVertically { -it },
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                MangaTopBar(
                    title = payload.title,
                    chapterTitle = payload.chapterTitle,
                    readerTheme = readerTheme,
                    settingsOpen = showSettingsBar,
                    onBack = onBack,
                    onToggleNightMode = {
                        val next = if (readerTheme == MangaReaderTheme.DARK) {
                            MangaReaderTheme.DEFAULT
                        } else {
                            MangaReaderTheme.DARK
                        }
                        viewModel.setReaderTheme(next)
                    },
                    onToggleSettings = {
                        showSettingsBar = !showSettingsBar
                        if (showSettingsBar) showHud = true
                    },
                )
            }

            // Bottom HUD bar with exact position indicator, percentage, slider & chapter controls
            AnimatedVisibility(
                visible = showHud && !showSettingsBar && !payload.isLoading && pages.isNotEmpty(),
                enter = fadeIn() + slideInVertically { it },
                exit = fadeOut() + slideOutVertically { it },
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                val activeDisplayPage = if (isScrubbing) {
                    scrubValue.roundToInt().coerceIn(0, (pages.size - 1).coerceAtLeast(0))
                } else {
                    currentPage
                }
                MangaBottomBar(
                    positionLabel = formatPagePositionLabel(activeDisplayPage, pages.size, useTwoPageSpread),
                    percentLabel = if (pages.isNotEmpty()) {
                        "${(((activeDisplayPage + 1).toFloat() / pages.size.toFloat()) * 100f).roundToInt().coerceIn(0, 100)}%"
                    } else {
                        "0%"
                    },
                    sliderValue = scrubValue,
                    totalPages = pages.size,
                    canPreviousChapter = payload.onPreviousChapter != null,
                    canNextChapter = payload.onNextChapter != null,
                    onSliderChange = { value ->
                        isScrubbing = true
                        scrubValue = value
                    },
                    onSliderChangeFinished = {
                        val target = scrubValue.roundToInt().coerceIn(0, (pages.size - 1).coerceAtLeast(0))
                        isScrubbing = false
                        currentPage = target
                        scope.launch {
                            zoomController.reset()
                            if (isVerticalFlow) {
                                listState.scrollToItem(target)
                            } else {
                                val targetSpread = spreadIndexForPage(target, spreads, useTwoPageSpread)
                                when {
                                    isRealBookFlipMode -> bookFlipController.animateTo(targetSpread)
                                    isInstantMode -> instantSpreadIndex = targetSpread
                                    else -> pagerState.animateScrollToPage(targetSpread)
                                }
                            }
                        }
                    },
                    onPreviousChapter = { payload.onPreviousChapter?.invoke() },
                    onNextChapter = { payload.onNextChapter?.invoke() },
                )
            }

            // In-reader live Settings Bar
            AnimatedVisibility(
                visible = showSettingsBar,
                enter = fadeIn() + slideInVertically { it },
                exit = fadeOut() + slideOutVertically { it },
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                MangaReaderSettingsBar(
                    readingMode = readingMode,
                    pageAnimation = pageAnimation,
                    spreadMode = spreadMode,
                    readerTheme = readerTheme,
                    pageDim = pageDim,
                    zoomController = zoomController,
                    onSelectReadingMode = viewModel::setReadingMode,
                    onSelectAnimation = viewModel::setPageAnimation,
                    onSelectSpread = viewModel::setSpreadMode,
                    onSelectTheme = viewModel::setReaderTheme,
                    onPageDimChange = viewModel::setPageDim,
                    onClose = { showSettingsBar = false },
                )
            }
        }
    }
}

/**
 * Applies a physical layered book-page flip, soft depth slide, or instant transition
 * based on the user's selected [MangaPageAnimation].
 *
 * In [MangaPageAnimation.BOOK_FLIP]:
 * - The outgoing turning page stays pinned at the spine edge on top (`zIndex = 2f`),
 *   rotates smoothly like a rigid sheet of paper, and casts a curved fold shadow + edge highlight.
 * - The incoming page lies flat directly underneath (`zIndex = 1f`) while the shadow lifts off.
 */
private fun Modifier.bookPageTransition(
    pageOffset: Float,
    animation: MangaPageAnimation,
    isRtl: Boolean,
    density: Float,
    backgroundColor: Color,
): Modifier {
    if (animation == MangaPageAnimation.NONE) return this
    val clamped = pageOffset.coerceIn(-1f, 1f)
    val absOff = abs(clamped)
    val eased = absOff * absOff * (3f - 2f * absOff)

    if (animation == MangaPageAnimation.SLIDE) {
        return this.graphicsLayer {
            alpha = (1f - 0.14f * eased).coerceIn(0f, 1f)
        }
    }

    val isTurningOut = if (isRtl) clamped <= 0f else clamped >= 0f
    val pivotX = if (isRtl) 1f else 0f

    if (isTurningOut) {
        val signedTurn = absOff.coerceIn(0f, 1f)
        val rotationAngle = (if (isRtl) 1f else -1f) * (signedTurn * 89.5f).coerceIn(0f, 89.5f)
        val foldShadow = (eased * 0.45f).coerceIn(0f, 0.45f)
        val pageAlpha = if (signedTurn > 0.88f) {
            ((1f - signedTurn) / 0.12f).coerceIn(0f, 1f)
        } else {
            1f
        }
        return this
            .zIndex(2f)
            .background(backgroundColor)
            .graphicsLayer {
                cameraDistance = 22f * density
                transformOrigin = TransformOrigin(pivotX, 0.5f)
                translationX = clamped * size.width * if (isRtl) -1f else 1f
                rotationY = rotationAngle
                alpha = pageAlpha
            }
            .drawWithContent {
                drawContent()
                if (foldShadow > 0.01f) {
                    val brush = if (!isRtl) {
                        Brush.horizontalGradient(
                            0f to Color.Black.copy(alpha = foldShadow * 0.55f),
                            0.72f to Color.Black.copy(alpha = foldShadow * 0.18f),
                            0.94f to Color.Black.copy(alpha = foldShadow * 0.42f),
                            1f to Color.White.copy(alpha = foldShadow * 0.25f),
                        )
                    } else {
                        Brush.horizontalGradient(
                            0f to Color.White.copy(alpha = foldShadow * 0.25f),
                            0.06f to Color.Black.copy(alpha = foldShadow * 0.42f),
                            0.28f to Color.Black.copy(alpha = foldShadow * 0.18f),
                            1f to Color.Black.copy(alpha = foldShadow * 0.55f),
                        )
                    }
                    drawRect(brush = brush)
                }
            }
    } else {
        val revealShadow = (eased * 0.48f).coerceIn(0f, 0.48f)
        return this
            .zIndex(1f)
            .background(backgroundColor)
            .graphicsLayer {
                translationX = clamped * size.width * if (isRtl) -1f else 1f
                scaleX = 1f - 0.018f * eased
                scaleY = 1f - 0.018f * eased
            }
            .drawWithContent {
                drawContent()
                if (revealShadow > 0.01f) {
                    drawRect(color = Color.Black.copy(alpha = revealShadow))
                }
            }
    }
}

@Composable
private fun TwoPageSpreadItem(
    firstPage: ReadingPage,
    secondPage: ReadingPage,
    firstPageNumber: Int,
    secondPageNumber: Int,
    isRtl: Boolean,
    isDarkTheme: Boolean,
    colorFilter: ColorFilter?,
    globalRetryTick: Int,
    onPageError: (Int, String, Throwable?) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier,
) {
    val leftPage = if (isRtl) secondPage else firstPage
    val rightPage = if (isRtl) firstPage else secondPage
    val leftNum = if (isRtl) secondPageNumber else firstPageNumber
    val rightNum = if (isRtl) firstPageNumber else secondPageNumber

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxSize(),
        ) {
            SpreadHalfPage(
                page = leftPage,
                pageNumber = leftNum,
                alignment = Alignment.CenterEnd,
                colorFilter = colorFilter,
                globalRetryTick = globalRetryTick,
                onPageError = onPageError,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
            // Subtle realistic book spine crease between left & right pages.
            Box(
                modifier = Modifier
                    .width(12.dp)
                    .fillMaxHeight()
                    .background(
                        Brush.horizontalGradient(
                            0f to Color.Transparent,
                            0.5f to Color.Black.copy(alpha = if (isDarkTheme) 0.55f else 0.28f),
                            1f to Color.Transparent,
                        ),
                    ),
            )
            SpreadHalfPage(
                page = rightPage,
                pageNumber = rightNum,
                alignment = Alignment.CenterStart,
                colorFilter = colorFilter,
                globalRetryTick = globalRetryTick,
                onPageError = onPageError,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun SpreadHalfPage(
    page: ReadingPage,
    pageNumber: Int,
    alignment: Alignment,
    colorFilter: ColorFilter?,
    globalRetryTick: Int,
    onPageError: (Int, String, Throwable?) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var localRetryTick by remember(page.url) { mutableIntStateOf(0) }
    var autoRetryCount by remember(page.url, globalRetryTick) { mutableIntStateOf(0) }
    var isLoading by remember(page.url, globalRetryTick, localRetryTick) { mutableStateOf(true) }
    var isError by remember(page.url, globalRetryTick, localRetryTick) { mutableStateOf(false) }
    var errorDetail by remember(page.url, globalRetryTick, localRetryTick) { mutableStateOf<String?>(null) }

    LaunchedEffect(isError, autoRetryCount, page.url, globalRetryTick) {
        if (isError && autoRetryCount < MANGA_PAGE_AUTO_RETRIES) {
            delay(mangaRetryDelayMs(autoRetryCount))
            autoRetryCount += 1
            localRetryTick += 1
        }
    }

    val request = remember(page.url, page.headers, globalRetryTick, localRetryTick, context) {
        buildPageImageRequest(
            context = context,
            page = page,
            retryToken = "${globalRetryTick}_$localRetryTick",
            isVerticalWebtoon = false,
            isSpreadHalf = true,
        )
    }

    Box(
        contentAlignment = alignment,
        modifier = modifier.padding(horizontal = 4.dp, vertical = 6.dp),
    ) {
        AsyncImage(
            model = request,
            contentDescription = "Page $pageNumber",
            contentScale = ContentScale.Fit,
            colorFilter = colorFilter,
            alignment = alignment,
            onLoading = {
                isLoading = true
                isError = false
            },
            onSuccess = {
                isLoading = false
                isError = false
                errorDetail = null
            },
            onError = { errState ->
                val throwable = errState.result.throwable
                onPageError(pageNumber, page.url, throwable)
                errorDetail = shortPageErrorLabel(throwable)
                isLoading = false
                isError = true
            },
            modifier = Modifier.fillMaxSize(),
        )

        if (isLoading || (isError && autoRetryCount < MANGA_PAGE_AUTO_RETRIES)) {
            PageLoadingPlaceholder(pageNumber = pageNumber)
        } else if (isError) {
            PageErrorPlaceholder(
                pageNumber = pageNumber,
                detail = errorDetail,
                onRetry = {
                    autoRetryCount = 0
                    localRetryTick += 1
                },
            )
        }
    }
}

@Composable
private fun VerticalMangaPageItem(
    page: ReadingPage,
    pageNumber: Int,
    globalRetryTick: Int,
    colorFilter: ColorFilter?,
    onPageError: (Int, String, Throwable?) -> Unit = { _, _, _ -> },
) {
    val context = LocalContext.current
    var localRetryTick by remember(page.url) { mutableIntStateOf(0) }
    var autoRetryCount by remember(page.url, globalRetryTick) { mutableIntStateOf(0) }
    var isLoading by remember(page.url, globalRetryTick, localRetryTick) { mutableStateOf(true) }
    var isError by remember(page.url, globalRetryTick, localRetryTick) { mutableStateOf(false) }
    var errorDetail by remember(page.url, globalRetryTick, localRetryTick) { mutableStateOf<String?>(null) }

    LaunchedEffect(isError, autoRetryCount, page.url, globalRetryTick) {
        if (isError && autoRetryCount < MANGA_PAGE_AUTO_RETRIES) {
            delay(mangaRetryDelayMs(autoRetryCount))
            autoRetryCount += 1
            localRetryTick += 1
        }
    }

    val request = remember(page.url, page.headers, globalRetryTick, localRetryTick, context) {
        buildPageImageRequest(
            context = context,
            page = page,
            retryToken = "${globalRetryTick}_$localRetryTick",
            isVerticalWebtoon = true,
        )
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (isLoading || isError) Modifier.aspectRatio(0.72f) else Modifier),
    ) {
        AsyncImage(
            model = request,
            contentDescription = "Page $pageNumber",
            contentScale = ContentScale.FillWidth,
            colorFilter = colorFilter,
            onLoading = {
                isLoading = true
                isError = false
            },
            onSuccess = {
                isLoading = false
                isError = false
                errorDetail = null
            },
            onError = { errState ->
                val throwable = errState.result.throwable
                onPageError(pageNumber, page.url, throwable)
                errorDetail = shortPageErrorLabel(throwable)
                isLoading = false
                isError = true
            },
            modifier = Modifier.fillMaxWidth(),
        )

        if (isLoading || (isError && autoRetryCount < MANGA_PAGE_AUTO_RETRIES)) {
            PageLoadingPlaceholder(pageNumber = pageNumber)
        } else if (isError) {
            PageErrorPlaceholder(
                pageNumber = pageNumber,
                detail = errorDetail,
                onRetry = {
                    autoRetryCount = 0
                    localRetryTick += 1
                },
            )
        }
    }
}

@Composable
private fun StaticMangaPageItem(
    page: ReadingPage,
    pageNumber: Int,
    globalRetryTick: Int,
    colorFilter: ColorFilter?,
    onPageError: (Int, String, Throwable?) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var localRetryTick by remember(page.url) { mutableIntStateOf(0) }
    var autoRetryCount by remember(page.url, globalRetryTick) { mutableIntStateOf(0) }
    var isLoading by remember(page.url, globalRetryTick, localRetryTick) { mutableStateOf(true) }
    var isError by remember(page.url, globalRetryTick, localRetryTick) { mutableStateOf(false) }
    var errorDetail by remember(page.url, globalRetryTick, localRetryTick) { mutableStateOf<String?>(null) }

    LaunchedEffect(isError, autoRetryCount, page.url, globalRetryTick) {
        if (isError && autoRetryCount < MANGA_PAGE_AUTO_RETRIES) {
            delay(mangaRetryDelayMs(autoRetryCount))
            autoRetryCount += 1
            localRetryTick += 1
        }
    }

    val request = remember(page.url, page.headers, globalRetryTick, localRetryTick, context) {
        buildPageImageRequest(
            context = context,
            page = page,
            retryToken = "${globalRetryTick}_$localRetryTick",
            isVerticalWebtoon = false,
        )
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier,
    ) {
        AsyncImage(
            model = request,
            contentDescription = "Page $pageNumber",
            contentScale = ContentScale.Fit,
            colorFilter = colorFilter,
            onLoading = {
                isLoading = true
                isError = false
            },
            onSuccess = {
                isLoading = false
                isError = false
                errorDetail = null
            },
            onError = { errState ->
                val throwable = errState.result.throwable
                onPageError(pageNumber, page.url, throwable)
                errorDetail = shortPageErrorLabel(throwable)
                isLoading = false
                isError = true
            },
            modifier = Modifier.fillMaxSize(),
        )

        if (isLoading || (isError && autoRetryCount < MANGA_PAGE_AUTO_RETRIES)) {
            PageLoadingPlaceholder(pageNumber = pageNumber)
        } else if (isError) {
            PageErrorPlaceholder(
                pageNumber = pageNumber,
                detail = errorDetail,
                onRetry = {
                    autoRetryCount = 0
                    localRetryTick += 1
                },
            )
        }
    }
}

private fun mangaRetryDelayMs(attempt: Int): Long = when (attempt) {
    0 -> 700L
    1 -> 1500L
    else -> 2500L
}

private fun shortPageErrorLabel(error: Throwable?): String? = when (error) {
    null -> null
    is java.net.SocketTimeoutException -> "Connection timed out"
    is java.net.UnknownHostException -> "Host unreachable"
    is javax.net.ssl.SSLException -> "Secure connection dropped"
    else -> error.message?.trim()?.takeIf { it.isNotBlank() }?.take(64)
}

internal fun buildPageImageRequest(
    context: android.content.Context,
    page: ReadingPage,
    retryToken: String,
    isVerticalWebtoon: Boolean = false,
    isSpreadHalf: Boolean = false,
    crossfadeMs: Int = 140,
): ImageRequest {
    val cacheKey = "${page.url}#$retryToken"
    return ImageRequest.Builder(context)
        .data(page.url)
        .memoryCacheKey(cacheKey)
        .placeholderMemoryCacheKey(cacheKey)
        .apply {
            val metrics = context.resources.displayMetrics
            if (isVerticalWebtoon) {
                val widthPx = metrics.widthPixels.coerceIn(720, 1440)
                size(Dimension.Pixels(widthPx), Dimension.Undefined)
            } else {
                val maxDim = if (isSpreadHalf) {
                    maxOf(metrics.widthPixels / 2, metrics.heightPixels).coerceIn(1080, 1800)
                } else {
                    maxOf(metrics.widthPixels, metrics.heightPixels).coerceIn(1280, 2048)
                }
                size(Dimension.Pixels(maxDim), Dimension.Pixels(maxDim))
            }
            page.headers.forEach { (key, value) ->
                if (key.isNotBlank() && value.isNotBlank()) {
                    addHeader(key, value)
                }
            }
            if (crossfadeMs > 0) {
                crossfade(crossfadeMs)
            } else {
                crossfade(false)
            }
        }
        .build()
}

@Composable
private fun PageLoadingPlaceholder(pageNumber: Int) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.padding(24.dp),
    ) {
        CircularProgressIndicator(
            color = ApertureColors.AccentWhite,
            strokeWidth = 2.5.dp,
            modifier = Modifier.size(30.dp),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Page $pageNumber",
            style = MaterialTheme.typography.labelMedium,
            color = ApertureColors.TextSecondary,
        )
    }
}

private const val MANGA_PREFETCH_AHEAD = 8
private const val MANGA_RETAIN_BEHIND = 3
private const val MANGA_NEXT_CHAPTER_PREFETCH_PAGES = 6
private const val MANGA_PAGE_AUTO_RETRIES = 3

@Composable
internal fun ChapterEndTile(
    onNextChapter: () -> Unit,
    autoAdvanceEnabled: Boolean = false,
    autoAdvanceKey: Any? = null,
    autoAdvanceDelayMs: Long = 700L,
) {
    var autoLoading by remember(autoAdvanceKey, autoAdvanceEnabled) { mutableStateOf(false) }

    LaunchedEffect(autoAdvanceKey, autoAdvanceEnabled) {
        if (!autoAdvanceEnabled) return@LaunchedEffect
        autoLoading = true
        delay(autoAdvanceDelayMs.coerceAtLeast(250L))
        onNextChapter()
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(ApertureColors.Charcoal)
            .border(1.dp, ApertureColors.GlassBorderSubtle, RoundedCornerShape(16.dp))
            .clickable(onClick = onNextChapter)
            .padding(24.dp),
    ) {
        if (autoLoading) {
            CircularProgressIndicator(
                color = ApertureColors.AccentWhite,
                strokeWidth = 2.dp,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
        }
        Text(
            text = if (autoLoading) "Loading next chapter…" else "End of chapter",
            style = MaterialTheme.typography.titleMedium,
            color = ApertureColors.TextPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Button(
            onClick = onNextChapter,
            colors = ButtonDefaults.buttonColors(
                containerColor = ApertureColors.AccentWhite,
                contentColor = ApertureColors.OnAccent,
            ),
            modifier = Modifier.apertureFocusRing(RoundedCornerShape(50)),
        ) {
            Text(text = "Next chapter")
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun PageErrorPlaceholder(
    pageNumber: Int,
    detail: String? = null,
    onRetry: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(ApertureColors.Charcoal)
            .border(1.dp, ApertureColors.GlassBorderSubtle, RoundedCornerShape(14.dp))
            .padding(20.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.BrokenImage,
            contentDescription = null,
            tint = ApertureColors.TextSecondary,
            modifier = Modifier.size(32.dp),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Failed to load page $pageNumber — tap to retry",
            style = MaterialTheme.typography.bodyMedium,
            color = ApertureColors.TextPrimary,
            textAlign = TextAlign.Center,
        )
        if (!detail.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = ApertureColors.TextSecondary,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(
                containerColor = ApertureColors.AccentWhite,
                contentColor = ApertureColors.OnAccent,
            ),
            modifier = Modifier.apertureFocusRing(RoundedCornerShape(50)),
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = "Retry")
        }
    }
}

@Composable
private fun MangaLoadingState(
    chapterTitle: String,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier.padding(32.dp),
    ) {
        CircularProgressIndicator(
            color = ApertureColors.AccentWhite,
            strokeWidth = 3.dp,
            modifier = Modifier.size(40.dp),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Loading pages…",
            style = MaterialTheme.typography.titleMedium,
            color = ApertureColors.TextPrimary,
        )
        if (chapterTitle.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = chapterTitle,
                style = MaterialTheme.typography.bodyMedium,
                color = ApertureColors.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun MangaEmptyState(
    errorMessage: String? = null,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier.padding(32.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.BrokenImage,
            contentDescription = null,
            tint = ApertureColors.TextSecondary,
            modifier = Modifier.size(48.dp),
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "No pages available",
            style = MaterialTheme.typography.titleMedium,
            color = ApertureColors.TextPrimary,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = errorMessage?.takeIf { it.isNotBlank() }
                ?: "The source did not return any readable pages for this chapter.",
            style = MaterialTheme.typography.bodyMedium,
            color = ApertureColors.TextSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ApertureColors.AccentWhite,
                    contentColor = ApertureColors.OnAccent,
                ),
                modifier = Modifier.apertureFocusRing(RoundedCornerShape(50)),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = "Retry")
            }
            Button(
                onClick = onBack,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ApertureColors.CharcoalElevated,
                    contentColor = ApertureColors.TextPrimary,
                ),
                modifier = Modifier.apertureFocusRing(RoundedCornerShape(50)),
            ) {
                Text(text = "Back")
            }
        }
    }
}

@Composable
internal fun MangaTopBar(
    title: String,
    chapterTitle: String,
    readerTheme: MangaReaderTheme,
    settingsOpen: Boolean,
    onBack: () -> Unit,
    onToggleNightMode: () -> Unit,
    onToggleSettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xE60B0C10))
            .statusBarsPadding()
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.apertureFocusRing(CircleShape),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = ApertureColors.TextPrimary,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp),
            ) {
                Text(
                    text = chapterTitle.ifBlank { title },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = ApertureColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (chapterTitle.isNotBlank() && title.isNotBlank()) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium,
                        color = ApertureColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(
                onClick = onToggleNightMode,
                modifier = Modifier
                    .apertureFocusRing(CircleShape)
                    .testTag("manga_quick_night_mode"),
            ) {
                Icon(
                    imageVector = if (readerTheme == MangaReaderTheme.DARK) {
                        Icons.Rounded.LightMode
                    } else {
                        Icons.Rounded.DarkMode
                    },
                    contentDescription = "Toggle night mode",
                    tint = if (readerTheme == MangaReaderTheme.DARK) Color(0xFFFFE082) else ApertureColors.TextPrimary,
                )
            }
            IconButton(
                onClick = onToggleSettings,
                modifier = Modifier
                    .apertureFocusRing(CircleShape)
                    .clip(CircleShape)
                    .background(if (settingsOpen) ApertureColors.AccentWhite.copy(alpha = 0.18f) else Color.Transparent)
                    .testTag("manga_reader_settings_toggle"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = "Reader settings",
                    tint = ApertureColors.TextPrimary,
                )
            }
        }
    }
}

@Composable
internal fun MangaBottomBar(
    positionLabel: String,
    percentLabel: String,
    sliderValue: Float,
    totalPages: Int,
    canPreviousChapter: Boolean,
    canNextChapter: Boolean,
    onSliderChange: (Float) -> Unit,
    onSliderChangeFinished: () -> Unit,
    onPreviousChapter: () -> Unit,
    onNextChapter: () -> Unit,
    middleAction: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xE60B0C10))
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            IconButton(
                onClick = onPreviousChapter,
                enabled = canPreviousChapter,
                modifier = Modifier.apertureFocusRing(CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronLeft,
                    contentDescription = "Previous chapter",
                    tint = if (canPreviousChapter) ApertureColors.TextPrimary else ApertureColors.TextTertiary,
                )
            }

            if (totalPages > 1) {
                ApertureSlider(
                    value = sliderValue.coerceIn(0f, (totalPages - 1).toFloat()),
                    onValueChange = onSliderChange,
                    onValueChangeFinished = onSliderChangeFinished,
                    valueRange = 0f..(totalPages - 1).toFloat(),
                    trackHeight = 12.dp,
                    handleHeight = 32.dp,
                    valueLabel = { "${it.roundToInt() + 1}" },
                    colors = SliderDefaults.colors(
                        thumbColor = ApertureColors.AccentWhite,
                        activeTrackColor = ApertureColors.AccentWhite,
                        inactiveTrackColor = ApertureColors.GlassBorder,
                    ),
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }

            if (middleAction != null) {
                middleAction()
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = positionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = ApertureColors.TextPrimary,
                    maxLines = 1,
                )
                Text(
                    text = percentLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = ApertureColors.TextSecondary,
                    maxLines = 1,
                )
            }

            IconButton(
                onClick = onNextChapter,
                enabled = canNextChapter,
                modifier = Modifier.apertureFocusRing(CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Next chapter",
                    tint = if (canNextChapter) ApertureColors.TextPrimary else ApertureColors.TextTertiary,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MangaReaderSettingsBar(
    readingMode: MangaReadingModePref,
    pageAnimation: MangaPageAnimation,
    spreadMode: MangaSpreadMode,
    readerTheme: MangaReaderTheme,
    pageDim: Float,
    zoomController: ReaderZoomController,
    onSelectReadingMode: (MangaReadingModePref) -> Unit,
    onSelectAnimation: (MangaPageAnimation) -> Unit,
    onSelectSpread: (MangaSpreadMode) -> Unit,
    onSelectTheme: (MangaReaderTheme) -> Unit,
    onPageDimChange: (Float) -> Unit,
    onClose: () -> Unit,
    extraContent: (@Composable () -> Unit)? = null,
) {
    val isExpressiveSheet = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = if (isExpressiveSheet) 28.dp else 20.dp, topEnd = if (isExpressiveSheet) 28.dp else 20.dp))
            .background(if (isExpressiveSheet) MaterialTheme.colorScheme.surfaceContainerLow else Color(0xF20D0E13))
            .then(
                if (isExpressiveSheet) {
                    Modifier
                } else {
                    Modifier.border(1.dp, ApertureColors.GlassBorderSubtle, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                },
            )
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("manga_reader_settings_bar"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Reader Settings",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = ApertureColors.TextPrimary,
            )
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(32.dp).apertureFocusRing(CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close reader settings",
                    tint = ApertureColors.TextSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        HorizontalDivider(color = ApertureColors.GlassBorderSubtle)

        ReaderSettingRow(label = "Reading Mode") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MangaReadingModePref.entries.forEach { mode ->
                    ModeChip(
                        label = mode.shortLabel,
                        selected = mode == readingMode,
                        onClick = { onSelectReadingMode(mode) },
                    )
                }
            }
        }

        ReaderSettingRow(label = "Page Turn") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MangaPageAnimation.entries.forEach { anim ->
                    ModeChip(
                        label = anim.shortLabel,
                        selected = anim == pageAnimation,
                        onClick = { onSelectAnimation(anim) },
                    )
                }
            }
        }

        ReaderSettingRow(label = "Page Layout") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MangaSpreadMode.entries.forEach { spread ->
                    ModeChip(
                        label = spread.shortLabel,
                        selected = spread == spreadMode,
                        onClick = { onSelectSpread(spread) },
                    )
                }
            }
        }

        ReaderSettingRow(label = "Page Theme") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MangaReaderTheme.entries.forEach { theme ->
                    ModeChip(
                        label = theme.shortLabel,
                        selected = theme == readerTheme,
                        onClick = { onSelectTheme(theme) },
                    )
                }
            }
        }

        ReaderSettingRow(label = "Zoom") {
            ReaderZoomControlsRow(controller = zoomController)
        }

        if (extraContent != null) {
            HorizontalDivider(color = ApertureColors.GlassBorderSubtle)
            extraContent()
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Dim",
                style = MaterialTheme.typography.labelLarge,
                color = ApertureColors.TextSecondary,
                modifier = Modifier.width(86.dp),
            )
            ApertureSlider(
                value = pageDim,
                onValueChange = onPageDimChange,
                valueRange = 0f..0.55f,
                trackHeight = 14.dp,
                handleHeight = 34.dp,
                valueLabel = { "${(it * 100f).roundToInt()}%" },
                colors = SliderDefaults.colors(
                    thumbColor = ApertureColors.AccentWhite,
                    activeTrackColor = ApertureColors.AccentWhite,
                    inactiveTrackColor = ApertureColors.GlassBorder,
                ),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${(pageDim * 100f).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = ApertureColors.TextPrimary,
                modifier = Modifier.width(36.dp),
                textAlign = TextAlign.End,
            )
        }
    }
}

@Composable
internal fun ReaderSettingRow(
    label: String,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = ApertureColors.TextSecondary,
            modifier = Modifier.width(86.dp),
        )
        Box(modifier = Modifier.weight(1f)) {
            content()
        }
    }
}

@Composable
internal fun ModeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bgColor = if (selected) ApertureColors.AccentWhite else ApertureColors.CharcoalElevated
    val fgColor = if (selected) ApertureColors.OnAccent else ApertureColors.TextSecondary
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .apertureFocusRing(RoundedCornerShape(50))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fgColor,
            maxLines = 1,
        )
    }
}
