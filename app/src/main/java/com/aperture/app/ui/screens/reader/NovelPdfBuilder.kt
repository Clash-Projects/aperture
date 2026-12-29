package com.aperture.app.ui.screens.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.aperture.app.data.provider.PdfPatchProgress
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Builds crisp, paginated `.pdf` files from Novel chapters in fast progressive patches
 * so page 1 appears immediately while remaining pages finish rendering.
 */
internal object NovelPdfBuilder {

    private const val PAGE_WIDTH = 1080
    private const val PAGE_HEIGHT = 1520
    private const val MARGIN_H = 84
    private const val MARGIN_TOP = 92
    private const val MARGIN_BOTTOM = 96
    private const val PATCH_PAGE_COUNT = 4
    private const val MAX_CACHE_FILES = 18

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .callTimeout(35, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private fun cacheDirFor(context: Context): File = File(context.cacheDir, "novel_pdf").apply {
        if (!exists()) mkdirs()
    }

    private fun cacheKeyFor(
        title: String,
        chapterTitle: String,
        blocks: List<NovelBlock>,
        fontSizeSp: Float,
        lineSpacing: NovelLineSpacing,
    ): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val raw = buildString {
            append(title).append('|').append(chapterTitle).append('|')
            append(fontSizeSp.toInt()).append('|').append(lineSpacing.key).append('|')
            append(blocks.size).append('|')
            blocks.take(40).forEach {
                when (it) {
                    is NovelBlock.Heading -> append("H:").append(it.text.take(40))
                    is NovelBlock.Paragraph -> append("P:").append(it.text.take(40))
                    is NovelBlock.Divider -> append("---")
                    is NovelBlock.Image -> append("I:").append(it.url.take(60))
                }
                append(';')
            }
        }
        return digest.digest(raw.toByteArray(Charsets.UTF_8))
            .take(16)
            .joinToString("") { "%02x".format(it) }
    }

    suspend fun buildChapterPdfInPatches(
        context: Context,
        title: String,
        chapterTitle: String,
        blocks: List<NovelBlock>,
        fontSizeSp: Float,
        lineSpacing: NovelLineSpacing,
        imageHeaders: Map<String, String>,
        onProgress: (PdfPatchProgress) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        if (blocks.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("No novel content to export to PDF."))
        }

        val cacheDir = cacheDirFor(context)
        val key = cacheKeyFor(title, chapterTitle, blocks, fontSizeSp, lineSpacing)
        val finalPdf = File(cacheDir, "novel_$key.pdf")

        // Paginate into crisp A5/book pages
        val pages = NovelPaginator.paginate(
            blocks = blocks,
            pageWidthDp = 420f,
            pageHeightDp = 620f,
            fontSizeSp = fontSizeSp,
            lineSpacingMultiplier = lineSpacing.multiplier,
            includeHeaderOnFirstPage = true,
        )
        val totalPages = pages.size.coerceAtLeast(1)
        val totalPatches = ((totalPages + PATCH_PAGE_COUNT - 1) / PATCH_PAGE_COUNT).coerceAtLeast(1)

        if (finalPdf.exists() && finalPdf.length() > 1024L) {
            finalPdf.setLastModified(System.currentTimeMillis())
            onProgress(
                PdfPatchProgress(
                    completedPages = totalPages,
                    totalPages = totalPages,
                    completedPatches = totalPatches,
                    totalPatches = totalPatches,
                    failedPages = 0,
                    pdfFile = finalPdf,
                    isComplete = true,
                ),
            )
            return@withContext Result.success(finalPdf)
        }

        val scaleFactor = 2.0f
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(34, 34, 38)
            textSize = fontSizeSp.coerceIn(14f, 26f) * scaleFactor
            typeface = Typeface.SERIF
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 20, 24)
            textSize = (fontSizeSp + 7f).coerceIn(22f, 36f) * scaleFactor
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(100, 100, 110)
            textSize = 14f * scaleFactor
            typeface = Typeface.SANS_SERIF
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(205, 205, 212)
            strokeWidth = 2f
        }
        val contentWidth = PAGE_WIDTH - MARGIN_H * 2

        try {
            val bitmapCache = HashMap<String, Bitmap>()
            var activeSnapshot: File? = null
            var renderedCount = 0

            val chunks = pages.chunked(PATCH_PAGE_COUNT)
            chunks.forEachIndexed { patchIdx, _ ->
                renderedCount += chunks[patchIdx].size
                val isLastPatch = patchIdx == chunks.lastIndex
                val targetOut = if (isLastPatch) {
                    File(cacheDir, "novel_${key}_final.tmp")
                } else {
                    File(cacheDir, "novel_${key}_snap_${patchIdx % 2}.pdf")
                }

                val pdf = PdfDocument()
                try {
                    val pagesToWrite = pages.take(renderedCount)
                    pagesToWrite.forEachIndexed { pageIdx, novelPage ->
                        val info = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageIdx + 1).create()
                        val page = pdf.startPage(info)
                        val canvas = page.canvas
                        canvas.drawColor(Color.WHITE)

                        var y = MARGIN_TOP.toFloat()

                        if (pageIdx == 0) {
                            val headerText = chapterTitle.ifBlank { title }
                            if (headerText.isNotBlank()) {
                                val layout = buildStaticLayout(headerText, titlePaint, contentWidth, 1.2f)
                                canvas.save()
                                canvas.translate(MARGIN_H.toFloat(), y)
                                layout.draw(canvas)
                                canvas.restore()
                                y += layout.height + 10f
                            }
                            if (chapterTitle.isNotBlank() && title.isNotBlank()) {
                                val sub = buildStaticLayout(title, subtitlePaint, contentWidth, 1.2f)
                                canvas.save()
                                canvas.translate(MARGIN_H.toFloat(), y)
                                sub.draw(canvas)
                                canvas.restore()
                                y += sub.height + 14f
                            }
                            canvas.drawLine(MARGIN_H.toFloat(), y, (PAGE_WIDTH - MARGIN_H).toFloat(), y, dividerPaint)
                            y += 28f
                        }

                        val maxY = (PAGE_HEIGHT - MARGIN_BOTTOM).toFloat()
                        for (slice in novelPage.slices) {
                            if (y >= maxY) break
                            when (val block = slice.block) {
                                is NovelBlock.Heading -> {
                                    val boost = when (block.level) {
                                        1 -> 6f
                                        2 -> 4f
                                        else -> 2f
                                    }
                                    val hPaint = TextPaint(bodyPaint).apply {
                                        textSize = (fontSizeSp + boost) * scaleFactor
                                        typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                                    }
                                    val layout = buildStaticLayout(block.text, hPaint, contentWidth, 1.25f)
                                    canvas.save()
                                    canvas.translate(MARGIN_H.toFloat(), y)
                                    layout.draw(canvas)
                                    canvas.restore()
                                    y += layout.height + 22f
                                }

                                is NovelBlock.Paragraph -> {
                                    val layout = buildStaticLayout(block.text, bodyPaint, contentWidth, lineSpacing.multiplier)
                                    canvas.save()
                                    canvas.translate(MARGIN_H.toFloat(), y)
                                    layout.draw(canvas)
                                    canvas.restore()
                                    y += layout.height + 20f
                                }

                                is NovelBlock.Divider -> {
                                    y += 12f
                                    canvas.drawLine(MARGIN_H + 80f, y, PAGE_WIDTH - MARGIN_H - 80f, y, dividerPaint)
                                    y += 24f
                                }

                                is NovelBlock.Image -> {
                                    val bmp = bitmapCache.getOrPut(block.url) {
                                        loadImageBitmap(block.url, imageHeaders) ?: Bitmap.createBitmap(1, 1, Bitmap.Config.RGB_565)
                                    }
                                    if (bmp.width > 1 && bmp.height > 1) {
                                        val availH = (maxY - y).coerceAtLeast(120f)
                                        val scale = minOf(
                                            contentWidth.toFloat() / bmp.width.toFloat(),
                                            availH / bmp.height.toFloat(),
                                            1f,
                                        )
                                        val drawW = (bmp.width * scale).toInt().coerceAtLeast(1)
                                        val drawH = (bmp.height * scale).toInt().coerceAtLeast(1)
                                        val left = MARGIN_H + (contentWidth - drawW) / 2
                                        canvas.drawBitmap(
                                            bmp,
                                            null,
                                            Rect(left, y.toInt(), left + drawW, y.toInt() + drawH),
                                            null,
                                        )
                                        y += drawH + 22f
                                    }
                                }
                            }
                        }

                        pdf.finishPage(page)
                    }
                    FileOutputStream(targetOut).use { out -> pdf.writeTo(out) }
                } finally {
                    pdf.close()
                }

                val outFile = if (isLastPatch) {
                    if (finalPdf.exists()) finalPdf.delete()
                    if (targetOut.renameTo(finalPdf)) finalPdf else targetOut
                } else {
                    targetOut
                }
                activeSnapshot = outFile
                onProgress(
                    PdfPatchProgress(
                        completedPages = renderedCount,
                        totalPages = totalPages,
                        completedPatches = patchIdx + 1,
                        totalPatches = totalPatches,
                        failedPages = 0,
                        pdfFile = outFile,
                        isComplete = isLastPatch,
                    ),
                )
            }

            bitmapCache.values.forEach { if (!it.isRecycled) it.recycle() }
            bitmapCache.clear()
            cacheDir.listFiles { f -> f.isFile && f.name.startsWith("novel_${key}_snap_") }
                ?.forEach { it.delete() }
            pruneOldCachedPdfs(cacheDir, keepFile = finalPdf)

            val result = when {
                finalPdf.exists() && finalPdf.length() > 0L -> finalPdf
                activeSnapshot != null && activeSnapshot!!.exists() -> activeSnapshot!!
                else -> return@withContext Result.failure(IllegalStateException("Could not create novel PDF."))
            }
            Result.success(result)
        } catch (ce: CancellationException) {
            throw ce
        } catch (err: Throwable) {
            Result.failure(err)
        }
    }

    private fun buildStaticLayout(
        text: String,
        paint: TextPaint,
        width: Int,
        lineMult: Float,
    ): StaticLayout = StaticLayout.Builder
        .obtain(text, 0, text.length, paint, width.coerceAtLeast(64))
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(0f, lineMult)
        .setIncludePad(false)
        .build()

    private fun loadImageBitmap(url: String, headers: Map<String, String>): Bitmap? = runCatching {
        when {
            url.startsWith("file://", ignoreCase = true) -> {
                val path = Uri.parse(url).path ?: return null
                BitmapFactory.decodeFile(path)
            }
            url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true) -> {
                val req = Request.Builder().url(url).apply {
                    headers.forEach { (k, v) -> if (k.isNotBlank() && v.isNotBlank()) header(k, v) }
                }.build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return null
                    val bytes = resp.body?.bytes() ?: return null
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }
            }
            else -> null
        }
    }.getOrNull()

    private fun pruneOldCachedPdfs(cacheDir: File, keepFile: File) {
        val pdfs = cacheDir.listFiles { f -> f.isFile && f.extension.equals("pdf", ignoreCase = true) }
            ?.filter { it.absolutePath != keepFile.absolutePath }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
        pdfs.drop((MAX_CACHE_FILES - 1).coerceAtLeast(0)).forEach { it.delete() }
    }
}
