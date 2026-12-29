package com.aperture.app.ui.screens.reader

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aperture.app.data.provider.MangaPdfPatchBuilder
import com.aperture.app.data.provider.PdfPatchProgress
import com.aperture.app.data.provider.ReadingPage
import com.aperture.app.ui.components.ApertureLoadingIndicator
import com.aperture.app.ui.components.GlassPanel
import com.aperture.app.ui.theme.ApertureColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Full native PDF manga experience:
 *  - Builds chapter PDF in fast parallel patches so page 1 appears right away
 *  - Renders pages crisply via Android's built-in [PdfRenderer] with an LRU bitmap cache
 *  - Supports pinch-to-zoom, double-tap zoom, pan, reader theme tint, Save to Downloads,
 *    Share PDF, and Open in External PDF App.
 */
@Composable
fun MangaPdfViewer(
    mangaTitle: String,
    chapterTitle: String,
    pages: List<ReadingPage>,
    listState: LazyListState,
    colorFilter: ColorFilter?,
    showActionBar: Boolean,
    hasNextChapter: Boolean,
    onToggleHud: () -> Unit,
    onCurrentPageChanged: (Int, Int) -> Unit,
    onNextChapter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var progress by remember(mangaTitle, chapterTitle, pages) {
        mutableStateOf(
            PdfPatchProgress(
                completedPages = 0,
                totalPages = pages.size,
                completedPatches = 0,
                totalPatches = MangaPdfPatchBuilder.partitionIntoPatches(pages).size,
                failedPages = 0,
                pdfFile = null,
                isComplete = false,
            ),
        )
    }
    var buildError by remember(mangaTitle, chapterTitle, pages) { mutableStateOf<String?>(null) }
    var activeFile by remember(mangaTitle, chapterTitle, pages) { mutableStateOf<File?>(null) }
    var renderedPageCount by remember(mangaTitle, chapterTitle, pages) { mutableIntStateOf(0) }
    var renderVersion by remember(mangaTitle, chapterTitle, pages) { mutableIntStateOf(0) }
    var isSaving by remember { mutableStateOf(false) }

    val mutex = remember { Mutex() }
    var pfd by remember { mutableStateOf<ParcelFileDescriptor?>(null) }
    var renderer by remember { mutableStateOf<PdfRenderer?>(null) }
    val bitmapCache = remember {
        object : LruCache<String, Bitmap>(16) {
            override fun entryRemoved(evicted: Boolean, key: String, oldValue: Bitmap, newValue: Bitmap?) {
                if (evicted && !oldValue.isRecycled) oldValue.recycle()
            }
        }
    }

    // Pinch-to-zoom & pan state for the whole PDF document
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { renderer?.close() }
            runCatching { pfd?.close() }
            renderer = null
            pfd = null
            bitmapCache.evictAll()
        }
    }

    // Build chapter PDF in fast parallel patches and hot-swap snapshots as each patch completes
    LaunchedEffect(mangaTitle, chapterTitle, pages) {
        buildError = null
        val res = MangaPdfPatchBuilder.buildChapterPdfInPatches(
            context = context,
            title = mangaTitle,
            chapterTitle = chapterTitle,
            pages = pages,
            onProgress = { patch ->
                scope.launch(Dispatchers.Main) {
                    progress = patch
                    val newFile = patch.pdfFile
                    if (newFile != null && newFile.exists()) {
                        mutex.withLock {
                            withContext(Dispatchers.IO) {
                                val nextPfd = runCatching {
                                    ParcelFileDescriptor.open(newFile, ParcelFileDescriptor.MODE_READ_ONLY)
                                }.getOrNull() ?: return@withContext
                                val nextRenderer = runCatching { PdfRenderer(nextPfd) }.getOrNull()
                                if (nextRenderer == null) {
                                    runCatching { nextPfd.close() }
                                    return@withContext
                                }
                                runCatching { renderer?.close() }
                                runCatching { pfd?.close() }
                                pfd = nextPfd
                                renderer = nextRenderer
                                activeFile = newFile
                                renderedPageCount = nextRenderer.pageCount
                                renderVersion += 1
                            }
                        }
                    }
                }
            },
        )
        res.onFailure { err ->
            buildError = err.message ?: "Failed to build chapter PDF."
        }
    }

    // Report current visible PDF page back to parent scrubber HUD
    LaunchedEffect(listState.firstVisibleItemIndex, renderedPageCount) {
        if (renderedPageCount > 0) {
            onCurrentPageChanged(listState.firstVisibleItemIndex.coerceIn(0, renderedPageCount - 1), renderedPageCount)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (renderedPageCount == 0 && buildError == null) {
            // Initial patch downloading
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ApertureLoadingIndicator(size = 44.dp)
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Building PDF in fast patches…",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = ApertureColors.TextPrimary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Patch ${progress.completedPatches + 1} / ${progress.totalPatches.coerceAtLeast(1)} · ${progress.completedPages} / ${progress.totalPages} pages ready",
                    style = MaterialTheme.typography.bodySmall,
                    color = ApertureColors.TextSecondary,
                )
                Spacer(Modifier.height(12.dp))
                val pct = if (progress.totalPages > 0) {
                    (progress.completedPages.toFloat() / progress.totalPages.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                LinearProgressIndicator(
                    progress = { pct },
                    modifier = Modifier
                        .fillMaxWidth(0.7f)
                        .clip(RoundedCornerShape(8.dp)),
                )
            }
        } else if (renderedPageCount == 0 && buildError != null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PictureAsPdf,
                    contentDescription = null,
                    tint = ApertureColors.TextSecondary,
                    modifier = Modifier.size(48.dp),
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = buildError!!,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ApertureColors.TextPrimary,
                )
            }
        } else {
            val tapInteraction = remember { MutableInteractionSource() }
            LazyColumn(
                state = listState,
                userScrollEnabled = scale <= 1.05f,
                contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp, start = 8.dp, end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { onToggleHud() },
                            onDoubleTap = {
                                if (scale > 1.2f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.25f
                                }
                            },
                        )
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                if (event.changes.size >= 2 || scale > 1.05f) {
                                    val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
                                    scale = nextScale
                                    offset = if (nextScale <= 1.05f) {
                                        Offset.Zero
                                    } else {
                                        Offset(
                                            x = (offset.x + panChange.x).coerceIn(-1200f, 1200f),
                                            y = (offset.y + panChange.y).coerceIn(-1800f, 1800f),
                                        )
                                    }
                                    if (event.changes.size >= 2) {
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                    .clickable(
                        interactionSource = tapInteraction,
                        indication = null,
                        onClick = onToggleHud,
                    ),
            ) {
                items(
                    count = renderedPageCount,
                    key = { idx -> "pdf_page_${idx}" },
                ) { pageIndex ->
                    PdfDocumentPageCard(
                        pageIndex = pageIndex,
                        totalPages = progress.totalPages.coerceAtLeast(renderedPageCount),
                        renderVersion = renderVersion,
                        mutex = mutex,
                        rendererProvider = { renderer },
                        cache = bitmapCache,
                        colorFilter = colorFilter,
                    )
                }

                if (hasNextChapter && progress.isComplete) {
                    item(key = "pdf_next_chapter") {
                        ChapterEndTile(
                            autoAdvanceEnabled = true,
                            autoAdvanceKey = "$mangaTitle|$chapterTitle",
                            onNextChapter = onNextChapter,
                        )
                    }
                }
            }
        }

        // Progressive patch progress banner (auto-hides once complete)
        if (!progress.isComplete && renderedPageCount > 0) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = androidx.compose.ui.graphics.Color(0xD90E1015),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 64.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ApertureLoadingIndicator(size = 14.dp)
                    Text(
                        text = "Loading PDF · ${progress.completedPages}/${progress.totalPages} pages (Patch ${progress.completedPatches}/${progress.totalPatches})",
                        style = MaterialTheme.typography.labelSmall,
                        color = androidx.compose.ui.graphics.Color.White,
                    )
                }
            }
        }

        // PDF Actions Bar (Save / Share / Open in External PDF App) shown when HUD is open
        val pdfFile = activeFile
        if (showActionBar && pdfFile != null && pdfFile.exists()) {
            GlassPanel(
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 116.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PdfActionChip(
                        icon = Icons.Rounded.Download,
                        label = if (isSaving) "Saving…" else "Save PDF",
                        enabled = !isSaving,
                        onClick = {
                            scope.launch {
                                isSaving = true
                                val saveRes = MangaPdfPatchBuilder.savePdfToDownloads(
                                    context = context,
                                    sourcePdf = pdfFile,
                                    mangaTitle = mangaTitle,
                                    chapterTitle = chapterTitle,
                                )
                                isSaving = false
                                saveRes.onSuccess { path ->
                                    Toast.makeText(context, "Saved to $path", Toast.LENGTH_LONG).show()
                                }.onFailure { err ->
                                    Toast.makeText(context, err.message ?: "Save failed", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                    )
                    PdfActionChip(
                        icon = Icons.Rounded.Share,
                        label = "Share",
                        onClick = {
                            if (!MangaPdfPatchBuilder.sharePdf(context, pdfFile, "$mangaTitle - $chapterTitle")) {
                                Toast.makeText(context, "Could not share PDF.", Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                    PdfActionChip(
                        icon = Icons.Rounded.OpenInNew,
                        label = "Open PDF App",
                        onClick = {
                            if (!MangaPdfPatchBuilder.openInExternalPdfApp(context, pdfFile)) {
                                Toast.makeText(context, "No PDF reader app installed.", Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PdfActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = ApertureColors.AccentWhite,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = ApertureColors.TextPrimary,
        )
    }
}

@Composable
private fun PdfDocumentPageCard(
    pageIndex: Int,
    totalPages: Int,
    renderVersion: Int,
    mutex: Mutex,
    rendererProvider: () -> PdfRenderer?,
    cache: LruCache<String, Bitmap>,
    colorFilter: ColorFilter?,
) {
    val cacheKey = "${renderVersion}_$pageIndex"
    var bitmap by remember(cacheKey) { mutableStateOf(cache.get(cacheKey)) }
    var aspect by remember(cacheKey) { mutableFloatStateOf(0.707f) }

    LaunchedEffect(cacheKey) {
        if (bitmap != null) {
            aspect = (bitmap!!.width.toFloat() / bitmap!!.height.toFloat()).coerceIn(0.2f, 3f)
            return@LaunchedEffect
        }
        val rendered = withContext(Dispatchers.IO) {
            mutex.withLock {
                val r = rendererProvider() ?: return@withLock null
                if (pageIndex !in 0 until r.pageCount) return@withLock null
                runCatching {
                    r.openPage(pageIndex).use { page ->
                        val w = page.width.coerceAtMost(MangaPdfPatchBuilder.MAX_PDF_PAGE_WIDTH).coerceAtLeast(1)
                        val h = ((page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)) * w)
                            .toInt()
                            .coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    }
                }.getOrNull()
            }
        }
        if (rendered != null) {
            cache.put(cacheKey, rendered)
            aspect = (rendered.width.toFloat() / rendered.height.toFloat()).coerceIn(0.2f, 3f)
            bitmap = rendered
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(4.dp, RoundedCornerShape(4.dp))
            .clip(RoundedCornerShape(4.dp))
            .background(androidx.compose.ui.graphics.Color.White)
            .aspectRatio(aspect),
    ) {
        val currentBmp = bitmap
        if (currentBmp != null && !currentBmp.isRecycled) {
            Image(
                bitmap = currentBmp.asImageBitmap(),
                contentDescription = "PDF page ${pageIndex + 1} of $totalPages",
                contentScale = ContentScale.FillWidth,
                colorFilter = colorFilter,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                ApertureLoadingIndicator(size = 24.dp)
            }
        }

        // Subtle PDF page stamp
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp),
        ) {
            Text(
                text = "${pageIndex + 1} / $totalPages",
                style = MaterialTheme.typography.labelSmall,
                color = androidx.compose.ui.graphics.Color.White,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}
