package com.aperture.app.ui.screens.reader

import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.aperture.app.data.provider.PdfPatchProgress
import com.aperture.app.domain.model.MangaPageAnimation
import com.aperture.app.domain.model.MangaReaderTheme
import com.aperture.app.domain.model.MangaReadingModePref
import com.aperture.app.domain.model.MangaSpreadMode
import com.aperture.app.ui.components.ApertureSlider
import com.aperture.app.ui.components.KeepScreenOn
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.navigation.NovelReaderPayload
import com.aperture.app.ui.theme.ApertureColors
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

private data class NovelPalette(
    val background: Color,
    val surface: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val border: Color,
)

private fun novelPaletteFor(theme: MangaReaderTheme): NovelPalette = when (theme) {
    MangaReaderTheme.DEFAULT -> NovelPalette(
        background = Color(0xFFFAFAFA),
        surface = Color(0xFFF0F0F3),
        textPrimary = Color(0xFF1A1B1E),
        textSecondary = Color(0xFF5D606A),
        border = Color(0x221A1B1E),
    )
    MangaReaderTheme.SEPIA -> NovelPalette(
        background = Color(0xFFF4ECD8),
        surface = Color(0xFFE9DEC2),
        textPrimary = Color(0xFF33291E),
        textSecondary = Color(0xFF6B5A45),
        border = Color(0x2933291E),
    )
    MangaReaderTheme.DARK -> NovelPalette(
        background = Color(0xFF0D0E12),
        surface = Color(0xFF16181F),
        textPrimary = Color(0xFFECECF1),
        textSecondary = Color(0xFFA0A2AD),
        border = Color(0x26FFFFFF),
    )
}

@Composable
fun NovelReaderScreen(
    payload: NovelReaderPayload,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MangaReaderViewModel = hiltViewModel(),
) {
    KeepScreenOn()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isTv = LocalIsTv.current

    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val readingMode = MangaReadingModePref.fromKey(prefs.mangaReadingMode)
    val pageAnimation = MangaPageAnimation.fromKey(prefs.mangaPageAnimation)
    val spreadMode = MangaSpreadMode.fromKey(prefs.mangaSpreadMode)
    val readerTheme = MangaReaderTheme.fromKey(prefs.mangaReaderTheme)
    val pageDim = prefs.mangaPageDim.coerceIn(0f, 0.55f)
    val fontSizeSp = prefs.novelFontSizeSp.coerceIn(14f, 26f)
    val lineSpacing = NovelLineSpacing.fromKey(prefs.novelLineSpacing)
    val palette = remember(readerTheme) { novelPaletteFor(readerTheme) }
    val pageColorFilter = remember(readerTheme) { pageColorFilterFor(readerTheme) }

    var showHud by remember { mutableStateOf(false) }
    var showSettingsBar by remember { mutableStateOf(false) }
    val zoomController = rememberReaderZoomController()
    var chapterEndAdvanced by remember(payload.title, payload.chapterTitle) { mutableStateOf(false) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubValue by remember { mutableFloatStateOf(0f) }

    var blocks by remember(payload.content) { mutableStateOf<List<NovelBlock>>(emptyList()) }
    var isParsing by remember(payload.content, payload.error) {
        mutableStateOf(payload.error == null && payload.content != null)
    }
    var restoredForPayload by remember(payload) { mutableStateOf(false) }
    var currentBlockIndex by remember(payload) { mutableIntStateOf(payload.initialScrollIndex.coerceAtLeast(0)) }
    var currentPdfPage by remember(payload) { mutableIntStateOf(0) }
    var pdfTotalPages by remember(payload) { mutableIntStateOf(0) }

    val hasContentError = payload.error != null || payload.content == null
    val listState = rememberLazyListState()

    BackHandler(enabled = showSettingsBar) {
        showSettingsBar = false
    }

    // Parse HTML (or plain text fallback) into structured blocks off the main thread.
    LaunchedEffect(payload.content, payload.error) {
        val content = payload.content
        if (payload.error != null || content == null) {
            blocks = emptyList()
            isParsing = false
            return@LaunchedEffect
        }
        isParsing = true
        val parsed = withContext(Dispatchers.Default) {
            val htmlBlocks = if (content.html.isNotBlank()) {
                parseNovelHtml(content.html, content.localBaseDir)
            } else {
                emptyList()
            }
            htmlBlocks.ifEmpty { parseNovelPlainText(content.text) }
        }
        blocks = parsed
        isParsing = false
    }

    // Optional Android TextToSpeech controller, disposed cleanly on exit.
    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    var isSpeaking by remember { mutableStateOf(false) }
    var ttsChunks by remember { mutableStateOf<List<String>>(emptyList()) }
    var ttsIndex by remember { mutableIntStateOf(0) }

    fun stopSpeaking() {
        runCatching { ttsEngine?.stop() }
        isSpeaking = false
        ttsChunks = emptyList()
        ttsIndex = 0
    }

    val speakNextRef = rememberUpdatedState<(Int) -> Unit> { index ->
        val engine = ttsEngine
        val chunks = ttsChunks
        if (engine == null || !ttsReady || index >= chunks.size) {
            isSpeaking = false
            return@rememberUpdatedState
        }
        ttsIndex = index
        engine.speak(chunks[index], TextToSpeech.QUEUE_FLUSH, null, "aperture_novel_$index")
    }

    fun startSpeaking() {
        if (hasContentError || blocks.isEmpty()) return
        val startBlock = currentBlockIndex.coerceIn(0, blocks.lastIndex)
        val chunks = buildTtsChunks(blocks.drop(startBlock))
        if (chunks.isEmpty()) return
        ttsChunks = chunks
        ttsIndex = 0
        isSpeaking = true

        val existing = ttsEngine
        if (existing != null && ttsReady) {
            speakNextRef.value(0)
        } else if (existing == null) {
            var created: TextToSpeech? = null
            created = TextToSpeech(context.applicationContext) { status ->
                scope.launch {
                    val ok = status == TextToSpeech.SUCCESS
                    ttsReady = ok
                    if (ok) {
                        val activeEngine = created ?: ttsEngine
                        runCatching { activeEngine?.language = Locale.getDefault() }
                        activeEngine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) = Unit
                            override fun onDone(utteranceId: String?) {
                                scope.launch {
                                    val currentIdx = utteranceId
                                        ?.removePrefix("aperture_novel_")
                                        ?.toIntOrNull()
                                        ?: ttsIndex
                                    val nextIdx = currentIdx + 1
                                    if (isSpeaking && nextIdx < ttsChunks.size) {
                                        speakNextRef.value(nextIdx)
                                    } else {
                                        isSpeaking = false
                                    }
                                }
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                scope.launch { isSpeaking = false }
                            }

                            override fun onError(utteranceId: String?, errorCode: Int) {
                                scope.launch { isSpeaking = false }
                            }
                        })
                        if (isSpeaking) {
                            speakNextRef.value(0)
                        }
                    } else {
                        isSpeaking = false
                    }
                }
            }
            ttsEngine = created
        }
    }

    LaunchedEffect(payload) {
        stopSpeaking()
        zoomController.reset()
        chapterEndAdvanced = false
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                ttsEngine?.stop()
                ttsEngine?.shutdown()
            }
            ttsEngine = null
            ttsReady = false
            isSpeaking = false
        }
    }

    val toggleHud: () -> Unit = {
        if (showSettingsBar) {
            showSettingsBar = false
        } else {
            showHud = !showHud
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background),
    ) {
        val isWideScreen = maxWidth >= 600.dp || isTv
        val isVerticalFlow = readingMode == MangaReadingModePref.VERTICAL || readingMode == MangaReadingModePref.PDF
        val useTwoPageSpread = !isVerticalFlow && when (spreadMode) {
            MangaSpreadMode.AUTO -> isWideScreen
            MangaSpreadMode.SINGLE -> false
            MangaSpreadMode.TWO_PAGE -> true
        }
        val singlePageWidthDp = if (useTwoPageSpread) (maxWidth.value / 2f) else maxWidth.value.coerceAtMost(760f)
        val singlePageHeightDp = maxHeight.value

        val pages = remember(blocks, singlePageWidthDp, singlePageHeightDp, fontSizeSp, lineSpacing) {
            NovelPaginator.paginate(
                blocks = blocks,
                pageWidthDp = singlePageWidthDp,
                pageHeightDp = singlePageHeightDp,
                fontSizeSp = fontSizeSp,
                lineSpacingMultiplier = lineSpacing.multiplier,
                includeHeaderOnFirstPage = true,
            )
        }
        val spreads = remember(pages, useTwoPageSpread) {
            NovelPaginator.groupIntoSpreads(pages, useTwoPageSpread)
        }
        val hasNextChapter = payload.onNextChapter != null
        val pagerPageCount = if (spreads.isEmpty()) 1 else spreads.size + if (hasNextChapter) 1 else 0
        val initialPage = NovelPaginator.pageIndexForBlockIndex(currentBlockIndex, pages)
        val initialSpread = NovelPaginator.spreadIndexForPage(initialPage, spreads, useTwoPageSpread)

        val pagerState = rememberPagerState(
            initialPage = initialSpread,
            pageCount = { pagerPageCount },
        )
        val bookFlipController = rememberRealBookFlipController(initialIndex = initialSpread)
        val isRealBookFlipMode = !isVerticalFlow && pageAnimation == MangaPageAnimation.BOOK_FLIP
        val isInstantMode = !isVerticalFlow && pageAnimation == MangaPageAnimation.NONE
        var instantSpreadIndex by remember(payload) { mutableIntStateOf(initialSpread) }
        var currentPageIndex by remember(payload) { mutableIntStateOf(initialPage) }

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
                            val pIdx = NovelPaginator.firstPageIndexOfSpread(bounded, useTwoPageSpread, pages.size)
                            currentPageIndex = pIdx
                            currentBlockIndex = pages.getOrNull(pIdx)?.firstBlockIndex ?: 0
                        }
                    }
                    else -> {
                        scope.launch {
                            pagerState.animateScrollToPage(
                                page = bounded,
                                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                            )
                        }
                    }
                }
            }
        }

        // Restore initial position once blocks & pages are ready.
        LaunchedEffect(payload, blocks.size, pages.size, isParsing) {
            if (!isParsing && !restoredForPayload && blocks.isNotEmpty() && !hasContentError) {
                val targetBlock = payload.initialScrollIndex.coerceIn(0, blocks.lastIndex)
                currentBlockIndex = targetBlock
                if (readingMode == MangaReadingModePref.VERTICAL) {
                    if (targetBlock > 0) listState.scrollToItem(targetBlock)
                } else if (pages.isNotEmpty()) {
                    val targetPage = NovelPaginator.pageIndexForBlockIndex(targetBlock, pages)
                    val targetSpread = NovelPaginator.spreadIndexForPage(targetPage, spreads, useTwoPageSpread)
                    currentPageIndex = targetPage
                    instantSpreadIndex = targetSpread
                    pagerState.scrollToPage(targetSpread)
                    bookFlipController.syncIndexImmediate(targetSpread)
                }
                restoredForPayload = true
            }
        }

        // Keep reader anchored cleanly when switching mode, animation, spread, font size, or spacing.
        LaunchedEffect(readingMode, pageAnimation, useTwoPageSpread, spreads.size, pages.size) {
            if (!restoredForPayload || blocks.isEmpty()) return@LaunchedEffect
            zoomController.reset()
            val safeBlock = currentBlockIndex.coerceIn(0, blocks.lastIndex)
            if (readingMode == MangaReadingModePref.VERTICAL) {
                listState.scrollToItem(safeBlock)
            } else if (!isVerticalFlow && pages.isNotEmpty()) {
                val targetPage = NovelPaginator.pageIndexForBlockIndex(safeBlock, pages)
                val targetSpread = NovelPaginator.spreadIndexForPage(targetPage, spreads, useTwoPageSpread)
                currentPageIndex = targetPage
                instantSpreadIndex = targetSpread
                pagerState.scrollToPage(targetSpread)
                bookFlipController.syncIndexImmediate(targetSpread)
            }
        }

        // Track visible block in vertical mode.
        LaunchedEffect(readingMode, listState, blocks.size, restoredForPayload) {
            if (readingMode == MangaReadingModePref.VERTICAL && blocks.isNotEmpty() && restoredForPayload) {
                snapshotFlow { listState.firstVisibleItemIndex }
                    .distinctUntilChanged()
                    .collect { idx ->
                        currentBlockIndex = idx.coerceIn(0, blocks.lastIndex)
                    }
            }
        }

        // Track visible spread in slide mode.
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
                            val pIdx = NovelPaginator.firstPageIndexOfSpread(spreadIdx, useTwoPageSpread, pages.size)
                            currentPageIndex = pIdx
                            currentBlockIndex = pages.getOrNull(pIdx)?.firstBlockIndex ?: 0
                        }
                    }
            }
        }

        // Save progress cleanly.
        val canSaveProgress = !hasContentError && !isParsing && blocks.isNotEmpty() && restoredForPayload
        val latestOnSaveProgress by rememberUpdatedState(payload.onSaveProgress)
        LaunchedEffect(canSaveProgress, currentBlockIndex, payload) {
            if (canSaveProgress) {
                latestOnSaveProgress?.invoke(currentBlockIndex)
            }
        }

        // Keep scrubber synchronized.
        val activeTotalForScrub = when (readingMode) {
            MangaReadingModePref.VERTICAL -> blocks.size
            MangaReadingModePref.PDF -> pdfTotalPages.coerceAtLeast(1)
            else -> pages.size
        }.coerceAtLeast(1)
        val activeIndexForScrub = when (readingMode) {
            MangaReadingModePref.VERTICAL -> currentBlockIndex
            MangaReadingModePref.PDF -> currentPdfPage
            else -> currentPageIndex
        }.coerceIn(0, (activeTotalForScrub - 1).coerceAtLeast(0))

        LaunchedEffect(activeIndexForScrub, isScrubbing) {
            if (!isScrubbing) {
                scrubValue = activeIndexForScrub.toFloat()
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || showSettingsBar || isParsing || blocks.isEmpty()) {
                        return@onPreviewKeyEvent false
                    }
                    when {
                        !isVerticalFlow && event.key == Key.DirectionLeft -> {
                            val activeIdx = when {
                                isRealBookFlipMode -> bookFlipController.currentIndex
                                isInstantMode -> instantSpreadIndex
                                else -> pagerState.currentPage
                            }
                            turnToSpread(activeIdx + if (readingMode == MangaReadingModePref.RTL) 1 else -1)
                            true
                        }
                        !isVerticalFlow && event.key == Key.DirectionRight -> {
                            val activeIdx = when {
                                isRealBookFlipMode -> bookFlipController.currentIndex
                                isInstantMode -> instantSpreadIndex
                                else -> pagerState.currentPage
                            }
                            turnToSpread(activeIdx + if (readingMode == MangaReadingModePref.RTL) -1 else 1)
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
            when {
                hasContentError -> {
                    NovelErrorState(
                        message = payload.error?.takeIf { it.isNotBlank() }
                            ?: "Chapter content could not be loaded.",
                        textColor = palette.textPrimary,
                        secondaryColor = palette.textSecondary,
                        onRetry = payload.onRetry,
                        onBack = onBack,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                isParsing -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(
                                color = palette.textPrimary,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(32.dp),
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Preparing chapter…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                            )
                        }
                    }
                }

                blocks.isEmpty() -> {
                    NovelErrorState(
                        message = "This chapter appears to be empty.",
                        textColor = palette.textPrimary,
                        secondaryColor = palette.textSecondary,
                        onRetry = payload.onRetry,
                        onBack = onBack,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                else -> {
                    val imageHeaders = payload.content?.imageHeaders.orEmpty()
                    when (readingMode) {
                        MangaReadingModePref.PDF -> {
                            var pdfProgress by remember(payload, fontSizeSp, lineSpacing) {
                                mutableStateOf(
                                    PdfPatchProgress(
                                        completedPages = 0,
                                        totalPages = pages.size.coerceAtLeast(1),
                                        completedPatches = 0,
                                        totalPatches = 1,
                                        failedPages = 0,
                                        pdfFile = null,
                                        isComplete = false,
                                    ),
                                )
                            }
                            var pdfError by remember(payload, fontSizeSp, lineSpacing) {
                                mutableStateOf<String?>(null)
                            }
                            SharedPdfDocumentViewer(
                                title = payload.title,
                                chapterTitle = payload.chapterTitle,
                                progress = pdfProgress,
                                buildError = pdfError,
                                buildTriggerKey = "${payload.title}|${payload.chapterTitle}|${blocks.size}|${fontSizeSp.toInt()}|${lineSpacing.key}",
                                listState = listState,
                                colorFilter = pageColorFilter,
                                showActionBar = showHud && !showSettingsBar,
                                hasNextChapter = hasNextChapter,
                                zoomController = zoomController,
                                onToggleHud = toggleHud,
                                onCurrentPageChanged = { idx, total ->
                                    currentPdfPage = idx
                                    pdfTotalPages = total
                                },
                                onNextChapter = {
                                    if (!chapterEndAdvanced) {
                                        chapterEndAdvanced = true
                                        payload.onNextChapter?.invoke()
                                    }
                                },
                                runBuilder = { onPatch ->
                                    pdfError = null
                                    val res = NovelPdfBuilder.buildChapterPdfInPatches(
                                        context = context,
                                        title = payload.title,
                                        chapterTitle = payload.chapterTitle,
                                        blocks = blocks,
                                        fontSizeSp = fontSizeSp,
                                        lineSpacing = lineSpacing,
                                        imageHeaders = imageHeaders,
                                        onProgress = { patch ->
                                            scope.launch(Dispatchers.Main) {
                                                pdfProgress = patch
                                                pdfTotalPages = patch.totalPages
                                                onPatch(patch)
                                            }
                                        },
                                    )
                                    res.onFailure { err ->
                                        pdfError = err.message ?: "Failed to build novel PDF."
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
                                Box(
                                    contentAlignment = Alignment.TopCenter,
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    LazyColumn(
                                        state = listState,
                                        userScrollEnabled = !zoomController.isZoomed,
                                        contentPadding = PaddingValues(
                                            start = 22.dp,
                                            end = 22.dp,
                                            top = 92.dp,
                                            bottom = 112.dp,
                                        ),
                                        verticalArrangement = Arrangement.spacedBy(14.dp),
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .widthIn(max = 760.dp),
                                    ) {
                                        item(key = "chapter_header") {
                                            NovelChapterHeader(
                                                title = payload.title,
                                                chapterTitle = payload.chapterTitle,
                                                palette = palette,
                                                fontSizeSp = fontSizeSp,
                                            )
                                        }

                                        itemsIndexed(
                                            items = blocks,
                                            key = { index, _ -> "block_$index" },
                                        ) { _, block ->
                                            NovelBlockItem(
                                                block = block,
                                                palette = palette,
                                                fontSizeSp = fontSizeSp,
                                                lineSpacing = lineSpacing,
                                                imageHeaders = imageHeaders,
                                            )
                                        }

                                        if (hasNextChapter) {
                                            item(key = "novel_end_next") {
                                                ChapterEndTile(
                                                    autoAdvanceEnabled = !isParsing && !chapterEndAdvanced,
                                                    autoAdvanceKey = "novel_vert_${payload.title}|${payload.chapterTitle}",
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
                        }

                        MangaReadingModePref.LTR,
                        MangaReadingModePref.RTL,
                        -> {
                            val isRtl = readingMode == MangaReadingModePref.RTL
                            when {
                                isRealBookFlipMode -> {
                                    RealBookFlipSurface(
                                        spreads = spreads,
                                        hasNextChapter = hasNextChapter,
                                        useTwoPageSpread = useTwoPageSpread,
                                        isRtl = isRtl,
                                        isDarkTheme = readerTheme == MangaReaderTheme.DARK,
                                        backgroundColor = palette.background,
                                        controller = bookFlipController,
                                        zoomController = zoomController,
                                        showFlipButtons = showHud && !showSettingsBar,
                                        onSpreadChanged = { spreadIdx ->
                                            val pIdx = NovelPaginator.firstPageIndexOfSpread(spreadIdx, useTwoPageSpread, pages.size)
                                            currentPageIndex = pIdx
                                            currentBlockIndex = pages.getOrNull(pIdx)?.firstBlockIndex ?: 0
                                        },
                                        onToggleHud = toggleHud,
                                        onReachChapterEnd = {
                                            if (!chapterEndAdvanced) {
                                                chapterEndAdvanced = true
                                                payload.onNextChapter?.invoke()
                                            }
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                    ) { page, isEndTile ->
                                        if (page == null) {
                                            if (isEndTile) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier.fillMaxSize().background(palette.background),
                                                ) {
                                                    ChapterEndTile(
                                                        autoAdvanceEnabled = true,
                                                        autoAdvanceKey = "novel_book_end_${payload.title}|${payload.chapterTitle}",
                                                        onNextChapter = {
                                                            if (!chapterEndAdvanced) {
                                                                chapterEndAdvanced = true
                                                                payload.onNextChapter?.invoke()
                                                            }
                                                        },
                                                    )
                                                }
                                            } else {
                                                Box(modifier = Modifier.fillMaxSize().background(palette.background))
                                            }
                                        } else {
                                            NovelSinglePageSurface(
                                                page = page,
                                                totalPages = pages.size,
                                                title = payload.title,
                                                chapterTitle = payload.chapterTitle,
                                                palette = palette,
                                                fontSizeSp = fontSizeSp,
                                                lineSpacing = lineSpacing,
                                                imageHeaders = imageHeaders,
                                            )
                                        }
                                    }
                                }

                                isInstantMode -> {
                                    InstantPagedView(
                                        currentIndex = instantSpreadIndex,
                                        totalCount = pagerPageCount,
                                        isRtl = isRtl,
                                        showNavButtons = showHud && !showSettingsBar,
                                        backgroundColor = palette.background,
                                        zoomController = zoomController,
                                        onNavigateTo = turnToSpread,
                                        onToggleHud = toggleHud,
                                        modifier = Modifier.fillMaxSize(),
                                    ) { spreadIdx ->
                                        NovelSpreadContent(
                                            spreadIdx = spreadIdx,
                                            spreads = spreads,
                                            totalPages = pages.size,
                                            useTwoPageSpread = useTwoPageSpread,
                                            isRtl = isRtl,
                                            isDarkTheme = readerTheme == MangaReaderTheme.DARK,
                                            title = payload.title,
                                            chapterTitle = payload.chapterTitle,
                                            palette = palette,
                                            fontSizeSp = fontSizeSp,
                                            lineSpacing = lineSpacing,
                                            imageHeaders = imageHeaders,
                                            onNextChapter = {
                                                if (!chapterEndAdvanced) {
                                                    chapterEndAdvanced = true
                                                    payload.onNextChapter?.invoke()
                                                }
                                            },
                                        )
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
                                                        frac < 0.30f -> turnToSpread(pagerState.currentPage + if (isRtl) 1 else -1)
                                                        frac > 0.70f -> turnToSpread(pagerState.currentPage + if (isRtl) -1 else 1)
                                                        else -> toggleHud()
                                                    }
                                                }
                                            },
                                            modifier = Modifier.fillMaxSize(),
                                        ) {
                                            HorizontalPager(
                                                state = pagerState,
                                                beyondViewportPageCount = 2,
                                                reverseLayout = isRtl,
                                                userScrollEnabled = !zoomController.isZoomed,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clipToBounds(),
                                            ) { spreadIdx ->
                                                NovelSpreadContent(
                                                    spreadIdx = spreadIdx,
                                                    spreads = spreads,
                                                    totalPages = pages.size,
                                                    useTwoPageSpread = useTwoPageSpread,
                                                    isRtl = isRtl,
                                                    isDarkTheme = readerTheme == MangaReaderTheme.DARK,
                                                    title = payload.title,
                                                    chapterTitle = payload.chapterTitle,
                                                    palette = palette,
                                                    fontSizeSp = fontSizeSp,
                                                    lineSpacing = lineSpacing,
                                                    imageHeaders = imageHeaders,
                                                    onNextChapter = {
                                                        if (!chapterEndAdvanced) {
                                                            chapterEndAdvanced = true
                                                            payload.onNextChapter?.invoke()
                                                        }
                                                    },
                                                )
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
            }

            // Optional page dimming overlay (sits over pages, never dims HUD controls).
            if (pageDim > 0.01f && !isParsing && blocks.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = pageDim)),
                )
            }

            // Shared Top HUD Bar (title, chapter, quick Night Mode toggle, Settings Bar toggle)
            AnimatedVisibility(
                visible = showHud || showSettingsBar || isParsing || blocks.isEmpty(),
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

            // Shared Bottom HUD Bar (scrubber, exact page position, %, chapters, + Read Aloud TTS)
            AnimatedVisibility(
                visible = showHud && !showSettingsBar && !isParsing && blocks.isNotEmpty(),
                enter = fadeIn() + slideInVertically { it },
                exit = fadeOut() + slideOutVertically { it },
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                val activeDisplayIdx = if (isScrubbing) {
                    scrubValue.roundToInt().coerceIn(0, (activeTotalForScrub - 1).coerceAtLeast(0))
                } else {
                    activeIndexForScrub
                }
                val posLabel = formatPagePositionLabel(
                    currentPage = activeDisplayIdx,
                    totalPages = activeTotalForScrub,
                    twoPageEnabled = useTwoPageSpread,
                )
                val pctLabel = "${(((activeDisplayIdx + 1).toFloat() / activeTotalForScrub.toFloat()) * 100f).roundToInt().coerceIn(0, 100)}%"

                MangaBottomBar(
                    positionLabel = posLabel,
                    percentLabel = pctLabel,
                    sliderValue = scrubValue,
                    totalPages = activeTotalForScrub,
                    canPreviousChapter = payload.onPreviousChapter != null,
                    canNextChapter = payload.onNextChapter != null,
                    onSliderChange = { v ->
                        isScrubbing = true
                        scrubValue = v
                    },
                    onSliderChangeFinished = {
                        val target = scrubValue.roundToInt().coerceIn(0, (activeTotalForScrub - 1).coerceAtLeast(0))
                        isScrubbing = false
                        zoomController.reset()
                        when (readingMode) {
                            MangaReadingModePref.VERTICAL -> {
                                currentBlockIndex = target
                                scope.launch { listState.scrollToItem(target) }
                            }
                            MangaReadingModePref.PDF -> {
                                currentPdfPage = target
                                scope.launch { listState.scrollToItem(target) }
                            }
                            else -> {
                                currentPageIndex = target
                                currentBlockIndex = pages.getOrNull(target)?.firstBlockIndex ?: 0
                                val targetSpread = NovelPaginator.spreadIndexForPage(target, spreads, useTwoPageSpread)
                                when {
                                    isRealBookFlipMode -> bookFlipController.animateTo(targetSpread)
                                    isInstantMode -> instantSpreadIndex = targetSpread
                                    else -> scope.launch { pagerState.animateScrollToPage(targetSpread) }
                                }
                            }
                        }
                    },
                    onPreviousChapter = { payload.onPreviousChapter?.invoke() },
                    onNextChapter = { payload.onNextChapter?.invoke() },
                    middleAction = {
                        IconButton(
                            onClick = { if (isSpeaking) stopSpeaking() else startSpeaking() },
                            modifier = Modifier.apertureFocusRing(CircleShape),
                        ) {
                            Icon(
                                imageVector = if (isSpeaking) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = if (isSpeaking) "Stop read aloud" else "Read aloud",
                                tint = ApertureColors.TextPrimary,
                            )
                        }
                    },
                )
            }

            // Shared In-Reader Settings Bar + Novel Font Size & Line Spacing controls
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
                    extraContent = {
                        NovelTypographyControls(
                            fontSizeSp = fontSizeSp,
                            lineSpacing = lineSpacing,
                            onFontSizeChange = viewModel::setNovelFontSizeSp,
                            onSelectLineSpacing = { viewModel.setNovelLineSpacing(it.key) },
                        )
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NovelTypographyControls(
    fontSizeSp: Float,
    lineSpacing: NovelLineSpacing,
    onFontSizeChange: (Float) -> Unit,
    onSelectLineSpacing: (NovelLineSpacing) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Text Size",
                style = MaterialTheme.typography.labelLarge,
                color = ApertureColors.TextSecondary,
                modifier = Modifier.width(86.dp),
            )
            ApertureSlider(
                value = fontSizeSp,
                onValueChange = { onFontSizeChange(it.coerceIn(14f, 26f)) },
                valueRange = 14f..26f,
                trackHeight = 14.dp,
                handleHeight = 34.dp,
                valueLabel = { "${it.toInt()}sp" },
                colors = SliderDefaults.colors(
                    thumbColor = ApertureColors.AccentWhite,
                    activeTrackColor = ApertureColors.AccentWhite,
                    inactiveTrackColor = ApertureColors.GlassBorder,
                ),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${fontSizeSp.toInt()}sp",
                style = MaterialTheme.typography.labelMedium,
                color = ApertureColors.TextPrimary,
                modifier = Modifier.width(36.dp),
                textAlign = TextAlign.End,
            )
        }

        ReaderSettingRow(label = "Spacing") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NovelLineSpacing.entries.forEach { spacing ->
                    ModeChip(
                        label = spacing.label,
                        selected = spacing == lineSpacing,
                        onClick = { onSelectLineSpacing(spacing) },
                    )
                }
            }
        }
    }
}

@Composable
private fun NovelSpreadContent(
    spreadIdx: Int,
    spreads: List<List<NovelPage>>,
    totalPages: Int,
    useTwoPageSpread: Boolean,
    isRtl: Boolean,
    isDarkTheme: Boolean,
    title: String,
    chapterTitle: String,
    palette: NovelPalette,
    fontSizeSp: Float,
    lineSpacing: NovelLineSpacing,
    imageHeaders: Map<String, String>,
    onNextChapter: () -> Unit,
) {
    if (spreadIdx >= spreads.size) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize().background(palette.background),
        ) {
            ChapterEndTile(
                autoAdvanceEnabled = true,
                autoAdvanceKey = "novel_spread_end_$spreadIdx",
                onNextChapter = onNextChapter,
            )
        }
        return
    }
    val pair = spreads[spreadIdx]
    if (useTwoPageSpread && pair.size == 2) {
        Box(modifier = Modifier.fillMaxSize().background(palette.background)) {
            Row(modifier = Modifier.fillMaxSize()) {
                val left = if (isRtl) pair[1] else pair[0]
                val right = if (isRtl) pair[0] else pair[1]
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NovelSinglePageSurface(left, totalPages, title, chapterTitle, palette, fontSizeSp, lineSpacing, imageHeaders)
                }
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NovelSinglePageSurface(right, totalPages, title, chapterTitle, palette, fontSizeSp, lineSpacing, imageHeaders)
                }
            }
            CenterSpineShadow(
                isDarkTheme = isDarkTheme,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    } else {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize().background(palette.background),
        ) {
            NovelSinglePageSurface(
                page = pair.first(),
                totalPages = totalPages,
                title = title,
                chapterTitle = chapterTitle,
                palette = palette,
                fontSizeSp = fontSizeSp,
                lineSpacing = lineSpacing,
                imageHeaders = imageHeaders,
                modifier = Modifier.widthIn(max = 760.dp),
            )
        }
    }
}

@Composable
private fun NovelSinglePageSurface(
    page: NovelPage,
    totalPages: Int,
    title: String,
    chapterTitle: String,
    palette: NovelPalette,
    fontSizeSp: Float,
    lineSpacing: NovelLineSpacing,
    imageHeaders: Map<String, String>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .padding(horizontal = 22.dp, vertical = 28.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            if (page.index == 0) {
                NovelChapterHeader(
                    title = title,
                    chapterTitle = chapterTitle,
                    palette = palette,
                    fontSizeSp = fontSizeSp,
                )
            }
            page.slices.forEach { slice ->
                NovelBlockItem(
                    block = slice.block,
                    palette = palette,
                    fontSizeSp = fontSizeSp,
                    lineSpacing = lineSpacing,
                    imageHeaders = imageHeaders,
                )
            }
        }

        Text(
            text = "${page.index + 1} / $totalPages",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary.copy(alpha = 0.72f),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
    }
}

@Composable
private fun NovelChapterHeader(
    title: String,
    chapterTitle: String,
    palette: NovelPalette,
    fontSizeSp: Float,
) {
    Column(modifier = Modifier.padding(bottom = 8.dp)) {
        Text(
            text = chapterTitle.ifBlank { title },
            fontSize = (fontSizeSp + 6f).sp,
            lineHeight = ((fontSizeSp + 6f) * 1.25f).sp,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary,
        )
        if (chapterTitle.isNotBlank() && title.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = palette.border)
    }
}

@Composable
private fun NovelBlockItem(
    block: NovelBlock,
    palette: NovelPalette,
    fontSizeSp: Float,
    lineSpacing: NovelLineSpacing,
    imageHeaders: Map<String, String> = emptyMap(),
) {
    when (block) {
        is NovelBlock.Heading -> {
            val headingBoost = when (block.level) {
                1 -> 6f
                2 -> 4f
                3 -> 2.5f
                else -> 1.5f
            }
            Text(
                text = block.text,
                fontSize = (fontSizeSp + headingBoost).sp,
                lineHeight = ((fontSizeSp + headingBoost) * 1.3f).sp,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
            )
        }

        is NovelBlock.Paragraph -> {
            Text(
                text = block.text,
                fontSize = fontSizeSp.sp,
                lineHeight = (fontSizeSp * lineSpacing.multiplier).sp,
                color = palette.textPrimary,
            )
        }

        is NovelBlock.Divider -> {
            HorizontalDivider(
                color = palette.border,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }

        is NovelBlock.Image -> {
            val context = LocalContext.current
            val request = remember(block.url, imageHeaders, context) {
                ImageRequest.Builder(context)
                    .data(block.url)
                    .apply {
                        imageHeaders.forEach { (key, value) ->
                            if (key.isNotBlank() && value.isNotBlank()) {
                                addHeader(key, value)
                            }
                        }
                    }
                    .crossfade(true)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = block.alt.ifBlank { "Chapter illustration" },
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp)),
            )
        }
    }
}

@Composable
private fun NovelErrorState(
    message: String,
    textColor: Color,
    secondaryColor: Color,
    onRetry: (() -> Unit)?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier.padding(32.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = ApertureColors.ErrorRed,
            modifier = Modifier.size(48.dp),
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "Could not load chapter",
            style = MaterialTheme.typography.titleMedium,
            color = textColor,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = secondaryColor,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (onRetry != null) {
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

private fun parseNovelPlainText(text: String): List<NovelBlock> {
    if (text.isBlank()) return emptyList()
    return text.replace("\r\n", "\n")
        .split(Regex("\\n\\s*\\n"))
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .map { NovelBlock.Paragraph(it) }
}

private fun parseNovelHtml(
    html: String,
    localBaseDir: String?,
): List<NovelBlock> {
    if (html.isBlank()) return emptyList()
    val doc = runCatching { Jsoup.parse(html) }.getOrNull() ?: return emptyList()
    val body = doc.body() ?: return emptyList()

    val result = mutableListOf<NovelBlock>()
    val inlineBuffer = StringBuilder()

    fun flushInline() {
        val text = inlineBuffer.toString()
            .lines()
            .joinToString("\n") { it.trim() }
            .trim()
        inlineBuffer.clear()
        if (text.isNotEmpty()) {
            result.add(NovelBlock.Paragraph(text))
        }
    }

    fun resolveImageUrl(src: String): String {
        val trimmed = src.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("file://", ignoreCase = true) ||
            trimmed.startsWith("content://", ignoreCase = true) ||
            trimmed.startsWith("data:", ignoreCase = true)
        ) {
            return trimmed
        }
        return if (!localBaseDir.isNullOrBlank()) {
            runCatching { File(localBaseDir, trimmed).toURI().toString() }.getOrDefault(trimmed)
        } else {
            trimmed
        }
    }

    fun extractTextWithBreaks(node: Node, out: StringBuilder) {
        when (node) {
            is TextNode -> out.append(node.text())
            is Element -> {
                val tag = node.tagName().lowercase()
                when (tag) {
                    "script", "style", "noscript", "head" -> return
                    "br" -> out.append('\n')
                    else -> node.childNodes().forEach { extractTextWithBreaks(it, out) }
                }
            }
        }
    }

    fun walk(nodes: List<Node>) {
        for (node in nodes) {
            when (node) {
                is TextNode -> {
                    val t = node.text()
                    if (t.isNotBlank() || inlineBuffer.isNotEmpty()) {
                        inlineBuffer.append(t)
                    }
                }

                is Element -> {
                    val tag = node.tagName().lowercase()
                    when (tag) {
                        "script", "style", "noscript", "head" -> continue
                        "br" -> inlineBuffer.append('\n')
                        "hr" -> {
                            flushInline()
                            result.add(NovelBlock.Divider)
                        }
                        "img" -> {
                            flushInline()
                            val rawSrc = node.attr("src")
                                .ifBlank { node.attr("data-src") }
                                .ifBlank { node.attr("data-lazy-src") }
                            val resolved = resolveImageUrl(rawSrc)
                            if (resolved.isNotEmpty()) {
                                result.add(NovelBlock.Image(url = resolved, alt = node.attr("alt")))
                            }
                        }
                        "h1", "h2", "h3", "h4", "h5", "h6" -> {
                            flushInline()
                            val level = tag.removePrefix("h").toIntOrNull() ?: 2
                            val headingText = node.text().trim()
                            if (headingText.isNotEmpty()) {
                                result.add(NovelBlock.Heading(headingText, level))
                            }
                        }
                        "p", "blockquote", "li" -> {
                            flushInline()
                            if (node.select("img").isNotEmpty()) {
                                walk(node.childNodes())
                                flushInline()
                            } else {
                                val sb = StringBuilder()
                                extractTextWithBreaks(node, sb)
                                val text = sb.toString()
                                    .lines()
                                    .joinToString("\n") { it.trim() }
                                    .trim()
                                if (text.isNotEmpty()) {
                                    result.add(NovelBlock.Paragraph(text))
                                }
                            }
                        }
                        "div", "section", "article", "main", "ul", "ol", "header", "footer" -> {
                            flushInline()
                            walk(node.childNodes())
                            flushInline()
                        }
                        else -> {
                            if (node.select("img, p, div, h1, h2, h3, h4, h5, h6, hr").isNotEmpty()) {
                                flushInline()
                                walk(node.childNodes())
                                flushInline()
                            } else {
                                val sb = StringBuilder()
                                extractTextWithBreaks(node, sb)
                                inlineBuffer.append(sb)
                            }
                        }
                    }
                }
            }
        }
    }

    walk(body.childNodes())
    flushInline()

    if (result.isEmpty()) {
        val fallback = body.text().trim()
        if (fallback.isNotEmpty()) {
            fallback.split(Regex("\\n\\s*\\n"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .forEach { result.add(NovelBlock.Paragraph(it)) }
        }
    }

    return result
}

private fun buildTtsChunks(blocks: List<NovelBlock>, maxChunkLen: Int = 3500): List<String> {
    val chunks = mutableListOf<String>()
    for (block in blocks) {
        val text = when (block) {
            is NovelBlock.Heading -> block.text.trim()
            is NovelBlock.Paragraph -> block.text.trim()
            else -> ""
        }
        if (text.isEmpty()) continue
        if (text.length <= maxChunkLen) {
            chunks.add(text)
        } else {
            var start = 0
            while (start < text.length) {
                var end = (start + maxChunkLen).coerceAtMost(text.length)
                if (end < text.length) {
                    val lastSpace = text.lastIndexOf(' ', end)
                    if (lastSpace > start) end = lastSpace
                }
                val part = text.substring(start, end).trim()
                if (part.isNotEmpty()) chunks.add(part)
                start = end.coerceAtLeast(start + 1)
            }
        }
    }
    return chunks
}
