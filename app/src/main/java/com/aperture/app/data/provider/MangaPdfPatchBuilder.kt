package com.aperture.app.data.provider

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

data class PdfPatchProgress(
    val completedPages: Int,
    val totalPages: Int,
    val completedPatches: Int,
    val totalPatches: Int,
    val failedPages: Int,
    val pdfFile: File?,
    val isComplete: Boolean,
    val error: String? = null,
)

/**
 * Downloads manga chapter pages in parallel patches (batches), builds a real
 * standards-compliant `.pdf` file progressively so page 1 is readable right away,
 * caches the finalized chapter PDF locally, and provides Save / Share / Open-in-PDF-App helpers.
 */
object MangaPdfPatchBuilder {

    const val DEFAULT_PATCH_SIZE = 4
    const val MAX_PDF_PAGE_WIDTH = 1440
    private const val MAX_CACHE_FILES = 18

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .callTimeout(35, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun cacheDirFor(context: Context): File = File(context.cacheDir, "manga_pdf").apply {
        if (!exists()) mkdirs()
    }

    fun cacheKeyFor(title: String, chapterTitle: String, pages: List<ReadingPage>): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val raw = buildString {
            append(title)
            append('|')
            append(chapterTitle)
            append('|')
            pages.forEach {
                append(it.index)
                append(':')
                append(it.url)
                append(';')
            }
        }
        return digest.digest(raw.toByteArray(Charsets.UTF_8))
            .take(16)
            .joinToString("") { "%02x".format(it) }
    }

    fun cachedPdfFile(context: Context, title: String, chapterTitle: String, pages: List<ReadingPage>): File {
        val key = cacheKeyFor(title, chapterTitle, pages)
        return File(cacheDirFor(context), "chapter_$key.pdf")
    }

    suspend fun buildChapterPdfInPatches(
        context: Context,
        title: String,
        chapterTitle: String,
        pages: List<ReadingPage>,
        patchSize: Int = DEFAULT_PATCH_SIZE,
        forceRebuild: Boolean = false,
        onProgress: (PdfPatchProgress) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        if (pages.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("No manga pages to convert to PDF."))
        }

        val cacheDir = cacheDirFor(context)
        val key = cacheKeyFor(title, chapterTitle, pages)
        val finalPdf = File(cacheDir, "chapter_$key.pdf")
        val patches = partitionIntoPatches(pages, patchSize)

        if (!forceRebuild && finalPdf.exists() && finalPdf.length() > 1024L) {
            finalPdf.setLastModified(System.currentTimeMillis())
            onProgress(
                PdfPatchProgress(
                    completedPages = pages.size,
                    totalPages = pages.size,
                    completedPatches = patches.size,
                    totalPatches = patches.size,
                    failedPages = 0,
                    pdfFile = finalPdf,
                    isComplete = true,
                ),
            )
            return@withContext Result.success(finalPdf)
        }

        val patchDir = File(cacheDir, "tmp_$key").apply {
            deleteRecursively()
            mkdirs()
        }

        val readyImageFiles = mutableListOf<File>()
        var failedPages = 0
        var publishedPages = 0
        var activeSnapshot: File? = null

        try {
            patches.forEachIndexed { patchIdx, patchPages ->
                val downloaded = coroutineScope {
                    patchPages.mapIndexed { localIdx, page ->
                        async {
                            val globalIdx = patchIdx * patchSize.coerceAtLeast(1) + localIdx
                            val target = File(patchDir, "p_%04d.img".format(globalIdx))
                            val ok = downloadPageImage(page, target)
                            globalIdx to if (ok) target else null
                        }
                    }.awaitAll()
                }.sortedBy { it.first }

                for ((_, file) in downloaded) {
                    if (file != null && file.exists() && file.length() > 0L) {
                        readyImageFiles.add(file)
                    } else {
                        failedPages++
                    }
                }
                publishedPages += patchPages.size

                if (readyImageFiles.isNotEmpty()) {
                    val isLastPatch = patchIdx == patches.lastIndex
                    val targetOut = if (isLastPatch) {
                        File(cacheDir, "chapter_${key}_final.tmp")
                    } else {
                        File(cacheDir, "chapter_${key}_snap_${patchIdx % 2}.pdf")
                    }
                    val writeRes = writePdfFromImageFiles(readyImageFiles, targetOut)
                    if (writeRes.isSuccess) {
                        val outputFile = if (isLastPatch) {
                            if (finalPdf.exists()) finalPdf.delete()
                            if (targetOut.renameTo(finalPdf)) finalPdf else targetOut
                        } else {
                            targetOut
                        }
                        activeSnapshot = outputFile
                        onProgress(
                            PdfPatchProgress(
                                completedPages = readyImageFiles.size,
                                totalPages = pages.size,
                                completedPatches = patchIdx + 1,
                                totalPatches = patches.size,
                                failedPages = failedPages,
                                pdfFile = outputFile,
                                isComplete = isLastPatch,
                            ),
                        )
                    }
                } else {
                    onProgress(
                        PdfPatchProgress(
                            completedPages = 0,
                            totalPages = pages.size,
                            completedPatches = patchIdx + 1,
                            totalPatches = patches.size,
                            failedPages = failedPages,
                            pdfFile = activeSnapshot,
                            isComplete = patchIdx == patches.lastIndex,
                        ),
                    )
                }
            }

            // Promote last snapshot if finalPdf wasn't produced yet, before cleaning snapshots
            val snap = activeSnapshot
            if ((!finalPdf.exists() || finalPdf.length() <= 0L) && snap != null && snap.exists() && snap.length() > 0L) {
                runCatching { snap.copyTo(finalPdf, overwrite = true) }
            }

            // Clean temporary patch snapshots & downloaded page bytes
            patchDir.deleteRecursively()
            cacheDir.listFiles { f ->
                f.isFile && (f.name.startsWith("chapter_${key}_snap_") || f.name == "chapter_${key}_final.tmp")
            }?.forEach { it.delete() }
            pruneOldCachedPdfs(cacheDir, keepFile = finalPdf)

            val resultFile = if (finalPdf.exists() && finalPdf.length() > 0L) {
                finalPdf
            } else {
                return@withContext Result.failure(
                    IllegalStateException("Could not download any pages to build the PDF."),
                )
            }
            Result.success(resultFile)
        } catch (ce: CancellationException) {
            patchDir.deleteRecursively()
            cacheDir.listFiles { f ->
                f.isFile && (f.name.startsWith("chapter_${key}_snap_") || f.name == "chapter_${key}_final.tmp")
            }?.forEach { it.delete() }
            throw ce
        } catch (err: Throwable) {
            patchDir.deleteRecursively()
            cacheDir.listFiles { f ->
                f.isFile && (f.name.startsWith("chapter_${key}_snap_") || f.name == "chapter_${key}_final.tmp")
            }?.forEach { it.delete() }
            Result.failure(err)
        }
    }

    private fun downloadPageImage(page: ReadingPage, dest: File): Boolean {
        val url = page.url.trim()
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return false
        }
        return runCatching {
            val reqBuilder = Request.Builder().url(url)
            page.headers.forEach { (k, v) ->
                if (k.isNotBlank() && v.isNotBlank()) reqBuilder.header(k, v)
            }
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return false
                val body = resp.body ?: return false
                FileOutputStream(dest).use { out ->
                    body.byteStream().use { ins -> ins.copyTo(out) }
                }
                dest.length() > 128L
            }
        }.getOrDefault(false)
    }

    private fun writePdfFromImageFiles(imageFiles: List<File>, outputFile: File): Result<File> = runCatching {
        val pdf = PdfDocument()
        var pagesWritten = 0
        try {
            imageFiles.forEachIndexed { idx, imgFile ->
                val bmp = decodeScaledBitmap(imgFile, MAX_PDF_PAGE_WIDTH) ?: return@forEachIndexed
                try {
                    val pageInfo = PdfDocument.PageInfo.Builder(bmp.width, bmp.height, idx + 1).create()
                    val page = pdf.startPage(pageInfo)
                    page.canvas.drawColor(Color.WHITE)
                    page.canvas.drawBitmap(bmp, null, Rect(0, 0, bmp.width, bmp.height), null)
                    pdf.finishPage(page)
                    pagesWritten++
                } finally {
                    bmp.recycle()
                }
            }
            if (pagesWritten == 0) {
                throw IllegalStateException("No readable manga pages were decoded for PDF.")
            }
            FileOutputStream(outputFile).use { out -> pdf.writeTo(out) }
        } finally {
            pdf.close()
        }
        outputFile
    }

    private fun decodeScaledBitmap(file: File, maxWidth: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        var sample = 1
        while (rawW / (sample * 2) >= maxWidth) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        val (targetW, targetH) = computeScaledDimensions(decoded.width, decoded.height, maxWidth)
        return if (targetW != decoded.width || targetH != decoded.height) {
            val scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
            if (scaled !== decoded) decoded.recycle()
            scaled
        } else {
            decoded
        }
    }

    private fun pruneOldCachedPdfs(cacheDir: File, keepFile: File) {
        val pdfs = cacheDir.listFiles { f -> f.isFile && f.extension.equals("pdf", ignoreCase = true) }
            ?.filter { it.absolutePath != keepFile.absolutePath }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
        pdfs.drop((MAX_CACHE_FILES - 1).coerceAtLeast(0)).forEach { it.delete() }
    }

    suspend fun savePdfToDownloads(
        context: Context,
        sourcePdf: File,
        mangaTitle: String,
        chapterTitle: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = sanitizePdfFileName(mangaTitle, chapterTitle)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Aperture")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Could not create PDF in Downloads.")
                resolver.openOutputStream(uri)?.use { out ->
                    sourcePdf.inputStream().use { ins -> ins.copyTo(out) }
                } ?: throw IllegalStateException("Could not write PDF stream.")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                "Downloads/Aperture/$fileName"
            } else {
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "Aperture",
                ).apply { mkdirs() }
                val dest = File(dir, fileName)
                sourcePdf.copyTo(dest, overwrite = true)
                dest.absolutePath
            }
        }
    }

    fun buildFileProviderUri(context: Context, pdfFile: File) =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)

    fun openInExternalPdfApp(context: Context, pdfFile: File): Boolean = runCatching {
        val uri = buildFileProviderUri(context, pdfFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Open PDF with"))
        true
    }.getOrDefault(false)

    fun sharePdf(context: Context, pdfFile: File, title: String): Boolean = runCatching {
        val uri = buildFileProviderUri(context, pdfFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share PDF"))
        true
    }.getOrDefault(false)

    internal fun <T> partitionIntoPatches(items: List<T>, patchSize: Int = DEFAULT_PATCH_SIZE): List<List<T>> {
        if (items.isEmpty()) return emptyList()
        return items.chunked(patchSize.coerceIn(1, 12))
    }

    internal fun computeScaledDimensions(
        width: Int,
        height: Int,
        maxWidth: Int = MAX_PDF_PAGE_WIDTH,
    ): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 1 to 1
        if (width <= maxWidth) return width to height
        val scale = maxWidth.toDouble() / width.toDouble()
        val scaledH = (height * scale).roundToInt().coerceAtLeast(1)
        return maxWidth to scaledH
    }

    internal fun sanitizePdfFileName(mangaTitle: String, chapterTitle: String): String {
        val raw = listOf(mangaTitle.trim(), chapterTitle.trim())
            .filter { it.isNotBlank() }
            .joinToString(" - ")
            .ifBlank { "Aperture Manga" }
        val clean = raw
            .replace(Regex("""[\\/:*?"<>|]+"""), "_")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(96)
        return if (clean.endsWith(".pdf", ignoreCase = true)) clean else "$clean.pdf"
    }
}
