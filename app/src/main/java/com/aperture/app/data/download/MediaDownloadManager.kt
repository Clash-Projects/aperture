package com.aperture.app.data.download

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.aperture.app.data.local.DownloadDao
import com.aperture.app.data.local.DownloadEntity
import com.aperture.app.data.network.TrackerBlocker
import com.aperture.app.domain.model.ContentSafetyFilter
import com.aperture.app.domain.model.MediaDetail
import com.aperture.app.domain.model.StreamSource
import com.aperture.app.domain.model.SubtitleTrack
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

enum class DownloadStatus {
    PENDING,
    RUNNING,
    PAUSED,
    SUCCESSFUL,
    FAILED,
}

data class DownloadItemUi(
    val entity: DownloadEntity,
    val status: DownloadStatus,
    val progressPercent: Int,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val reason: Int = 0,
    val canPauseOrResume: Boolean = false,
    val isResumable: Boolean = true,
    val errorMessage: String = "",
) {
    val isActive: Boolean
        get() = status == DownloadStatus.PENDING ||
            status == DownloadStatus.RUNNING ||
            status == DownloadStatus.PAUSED
}

private data class LiveDownloadSnapshot(
    val status: DownloadStatus,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val isResumable: Boolean = true,
    val errorMessage: String = "",
)

@Singleton
class MediaDownloadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val downloadDao: DownloadDao,
    okHttpClient: OkHttpClient,
    private val json: Json,
) {
    private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val downloadHttpClient: OkHttpClient = okHttpClient.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val activeJobs = ConcurrentHashMap<Long, Job>()
    private val liveProgress = MutableStateFlow<Map<Long, LiveDownloadSnapshot>>(emptyMap())
    private val idGenerator = AtomicLong(System.currentTimeMillis())

    private val partDir: File
        get() = File(context.filesDir, PART_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    private fun partFileFor(downloadId: Long): File = File(partDir, "$downloadId.part")

    private val systemDownloadManager: DownloadManager?
        get() = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager

    private fun nextDownloadId(): Long {
        val now = System.currentTimeMillis()
        while (true) {
            val prev = idGenerator.get()
            val candidate = maxOf(now, prev + 1L)
            if (idGenerator.compareAndSet(prev, candidate)) return candidate
        }
    }

    suspend fun enqueueDownload(
        detail: MediaDetail,
        season: Int,
        episode: Int,
        stream: StreamSource,
        audioLabel: String,
        subtitle: SubtitleTrack?,
        allowNsfwContent: Boolean,
        subjectIdOverride: String? = null,
    ): Result<DownloadEntity> = withContext(Dispatchers.IO) {
        val item = detail.item
        if (!allowNsfwContent && !ContentSafetyFilter.isSafe(detail)) {
            return@withContext Result.failure(
                SecurityException("Download blocked: NSFW / 18+ content is turned off in Settings."),
            )
        }

        if (!isDirectDownloadable(stream)) {
            return@withContext Result.failure(
                IllegalArgumentException("This source is streaming-only (${stream.format}). Pick a direct MP4/MKV quality."),
            )
        }

        val rawVideoUrl = stream.url.trim()
        if (TrackerBlocker.isBlockedUrl(rawVideoUrl)) {
            return@withContext Result.failure(
                SecurityException("Download blocked: URL belongs to a known tracker or ad host."),
            )
        }
        val cleanVideoUrl = TrackerBlocker.stripTrackingParams(rawVideoUrl)
        val videoUri = runCatching { Uri.parse(cleanVideoUrl) }.getOrNull()
        val scheme = videoUri?.scheme?.lowercase(Locale.ROOT)
        if (videoUri == null || (scheme != "http" && scheme != "https")) {
            return@withContext Result.failure(
                IllegalArgumentException("Invalid download URL."),
            )
        }

        val cleanSubtitleUrl = subtitle?.url?.trim().orEmpty()
            .takeIf { raw ->
                raw.isNotBlank() &&
                    !TrackerBlocker.isBlockedUrl(raw) &&
                    (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true))
            }
            ?.let { TrackerBlocker.stripTrackingParams(it) }
            .orEmpty()

        val folderName = sanitizeSegment(item.title, fallback = "Video")
        val fileName = buildVideoFileName(
            title = item.title,
            season = season,
            episode = episode,
            qualityLabel = stream.qualityLabel,
            format = stream.format,
            url = stream.url,
        )
        val relativeDir = "Aperture/$folderName"
        val relativePath = "$relativeDir/$fileName"

        val downloadId = nextDownloadId()
        val headersJson = encodeHeaders(stream.headers, json)
        val entity = DownloadEntity(
            downloadId = downloadId,
            subjectId = subjectIdOverride?.ifBlank { item.id } ?: item.id,
            detailPath = item.detailPath,
            title = item.title,
            posterUrl = item.posterUrl,
            backdropUrl = item.backdropUrl,
            categoryValue = item.category.subjectTypeValue,
            season = season.coerceAtLeast(0),
            episode = episode.coerceAtLeast(0),
            qualityLabel = stream.qualityLabel.ifBlank { stream.format },
            audioLabel = audioLabel.trim(),
            subtitleLabel = subtitle?.languageName?.trim().orEmpty(),
            subtitleDownloadId = -1L,
            relativePath = relativePath,
            fileName = fileName,
            sizeBytes = stream.sizeBytes.coerceAtLeast(0L),
            createdAtMs = System.currentTimeMillis(),
            sourceUrl = cleanVideoUrl,
            headersJson = headersJson,
            subtitleUrl = cleanSubtitleUrl,
            status = DownloadStatus.PENDING.name,
            bytesDownloaded = 0L,
            totalBytes = stream.sizeBytes.coerceAtLeast(0L),
            isResumable = true,
        )

        downloadDao.insert(entity)
        liveProgress.update { map ->
            map + (
                downloadId to LiveDownloadSnapshot(
                    status = DownloadStatus.PENDING,
                    bytesDownloaded = 0L,
                    totalBytes = entity.totalBytes,
                )
            )
        }
        startManagedDownloadJob(entity)
        Result.success(entity)
    }

    suspend fun pauseDownload(downloadId: Long): Result<Unit> = withContext(Dispatchers.IO) {
        val entity = downloadDao.getById(downloadId)
            ?: return@withContext Result.failure(IllegalArgumentException("Download not found."))
        if (entity.status.isBlank() || entity.sourceUrl.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("This download uses the legacy system manager and can't be paused."),
            )
        }
        if (entity.status == DownloadStatus.SUCCESSFUL.name) {
            return@withContext Result.success(Unit)
        }

        val runningJob = activeJobs.remove(downloadId)
        runningJob?.cancelAndJoin()

        val partBytes = partFileFor(downloadId).takeIf { it.exists() }?.length()
            ?: entity.bytesDownloaded
        val knownTotal = maxOf(entity.totalBytes, entity.sizeBytes)

        liveProgress.update { map ->
            map + (
                downloadId to LiveDownloadSnapshot(
                    status = DownloadStatus.PAUSED,
                    bytesDownloaded = partBytes,
                    totalBytes = knownTotal,
                    isResumable = entity.isResumable,
                )
            )
        }
        downloadDao.updateProgress(
            downloadId = downloadId,
            status = DownloadStatus.PAUSED.name,
            bytesDownloaded = partBytes,
            totalBytes = knownTotal,
            errorMessage = "",
        )
        Result.success(Unit)
    }

    suspend fun resumeDownload(
        downloadId: Long,
        allowNsfwContent: Boolean,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val entity = downloadDao.getById(downloadId)
            ?: return@withContext Result.failure(IllegalArgumentException("Download not found."))
        if (entity.status.isBlank() || entity.sourceUrl.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("This download can't be resumed. Please start it again."),
            )
        }
        if (!allowNsfwContent && !ContentSafetyFilter.isSafeMetadata(entity.title, entity.detailPath)) {
            return@withContext Result.failure(
                SecurityException("Download blocked: NSFW / 18+ content is turned off in Settings."),
            )
        }
        if (TrackerBlocker.isBlockedUrl(entity.sourceUrl)) {
            return@withContext Result.failure(
                SecurityException("Download blocked: URL belongs to a known tracker or ad host."),
            )
        }
        if (entity.status == DownloadStatus.SUCCESSFUL.name) {
            return@withContext Result.success(Unit)
        }
        if (activeJobs[downloadId]?.isActive == true) {
            return@withContext Result.success(Unit)
        }

        val currentBytes = partFileFor(downloadId).takeIf { it.exists() }?.length() ?: 0L
        val knownTotal = maxOf(entity.totalBytes, entity.sizeBytes)
        downloadDao.updateProgress(
            downloadId = downloadId,
            status = DownloadStatus.PENDING.name,
            bytesDownloaded = currentBytes,
            totalBytes = knownTotal,
            errorMessage = "",
        )
        liveProgress.update { map ->
            map + (
                downloadId to LiveDownloadSnapshot(
                    status = DownloadStatus.PENDING,
                    bytesDownloaded = currentBytes,
                    totalBytes = knownTotal,
                    isResumable = entity.isResumable,
                )
            )
        }
        startManagedDownloadJob(entity.copy(bytesDownloaded = currentBytes, totalBytes = knownTotal))
        Result.success(Unit)
    }

    private fun startManagedDownloadJob(entity: DownloadEntity) {
        val id = entity.downloadId
        val previous = activeJobs.remove(id)
        previous?.cancel()
        val job = downloadScope.launch {
            try {
                executeResumableDownload(entity)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (err: Exception) {
                val partialBytes = partFileFor(id).takeIf { it.exists() }?.length() ?: entity.bytesDownloaded
                val msg = err.message?.take(120)?.ifBlank { "Download failed." } ?: "Download failed."
                liveProgress.update { map ->
                    map + (
                        id to LiveDownloadSnapshot(
                            status = DownloadStatus.FAILED,
                            bytesDownloaded = partialBytes,
                            totalBytes = maxOf(entity.totalBytes, entity.sizeBytes),
                            isResumable = entity.isResumable,
                            errorMessage = msg,
                        )
                    )
                }
                downloadDao.updateProgress(
                    downloadId = id,
                    status = DownloadStatus.FAILED.name,
                    bytesDownloaded = partialBytes,
                    totalBytes = maxOf(entity.totalBytes, entity.sizeBytes),
                    errorMessage = msg,
                )
            } finally {
                val me = currentCoroutineContext()[Job]
                if (me != null) {
                    activeJobs.remove(id, me)
                }
            }
        }
        activeJobs[id] = job
    }

    private suspend fun executeResumableDownload(
        entity: DownloadEntity,
        allow416Reset: Boolean = true,
    ) {
        val id = entity.downloadId
        val partFile = partFileFor(id)
        var startBytes = if (partFile.exists()) partFile.length().coerceAtLeast(0L) else 0L
        var totalBytes = maxOf(entity.totalBytes, entity.sizeBytes)
        var isResumable = true
        val headers = decodeHeaders(entity.headersJson, json)

        val requestBuilder = Request.Builder().url(entity.sourceUrl)
        headers.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank() && !k.equals("Range", ignoreCase = true)) {
                requestBuilder.header(k, v)
            }
        }
        if (startBytes > 0L) {
            requestBuilder.header("Range", "bytes=$startBytes-")
        }

        val call = downloadHttpClient.newCall(requestBuilder.build())
        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) call.cancel()
        }
        val response = try {
            call.execute()
        } catch (err: Exception) {
            cancelHandle?.dispose()
            currentCoroutineContext().ensureActive()
            throw err
        }

        var shouldRetryFromZero = false
        val contentRangeTotal = response.header("Content-Range")
            ?.substringAfter('/', "")
            ?.trim()
            ?.toLongOrNull()
        val alreadyCompleteFrom416 = response.code == 416 &&
            startBytes > 0L &&
            (
                (contentRangeTotal != null && contentRangeTotal > 0L && startBytes == contentRangeTotal) ||
                    (totalBytes > 0L && startBytes == totalBytes)
                )

        try {
            response.use { res ->
            if (alreadyCompleteFrom416) {
                return@use
            }
            if (res.code == 416 && startBytes > 0L && allow416Reset) {
                // Stale/mismatched partial file; close this response first, then retry once from byte 0
                partFile.delete()
                shouldRetryFromZero = true
                return@use
            }
            if (!res.isSuccessful) {
                throw IllegalStateException("Server returned HTTP ${res.code}.")
            }

            val isPartial = res.code == 206
            val acceptsRanges = res.header("Accept-Ranges")
                ?.contains("bytes", ignoreCase = true) == true
            isResumable = isPartial || acceptsRanges

            val body = res.body ?: throw IllegalStateException("Empty response body.")
            val contentLength = body.contentLength()
            val appendMode = if (isPartial && startBytes > 0L) {
                val rangeTotal = parseContentRangeTotal(res.header("Content-Range"))
                if (rangeTotal > 0L) {
                    totalBytes = rangeTotal
                } else if (contentLength > 0L) {
                    totalBytes = startBytes + contentLength
                    }
                    true
                } else {
                    startBytes = 0L
                    if (contentLength > 0L) {
                        totalBytes = contentLength
                    }
                    false
                }

                liveProgress.update { map ->
                    map + (
                        id to LiveDownloadSnapshot(
                            status = DownloadStatus.RUNNING,
                            bytesDownloaded = startBytes,
                            totalBytes = totalBytes,
                            isResumable = isResumable,
                        )
                    )
                }
                downloadDao.updateState(
                    downloadId = id,
                    status = DownloadStatus.RUNNING.name,
                    bytesDownloaded = startBytes,
                    totalBytes = totalBytes,
                    isResumable = isResumable,
                    errorMessage = "",
                )

                var downloaded = startBytes
                var lastUiUpdateMs = 0L
                var lastDbUpdateMs = SystemClock.elapsedRealtime()
                val buffer = ByteArray(DOWNLOAD_BUFFER_SIZE)

                body.byteStream().use { input ->
                    FileOutputStream(partFile, appendMode).use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read

                            val now = SystemClock.elapsedRealtime()
                            if (now - lastUiUpdateMs >= UI_UPDATE_INTERVAL_MS) {
                                lastUiUpdateMs = now
                                liveProgress.update { map ->
                                    map + (
                                        id to LiveDownloadSnapshot(
                                            status = DownloadStatus.RUNNING,
                                            bytesDownloaded = downloaded,
                                            totalBytes = totalBytes,
                                            isResumable = isResumable,
                                        )
                                    )
                                }
                            }
                            if (now - lastDbUpdateMs >= DB_UPDATE_INTERVAL_MS) {
                                lastDbUpdateMs = now
                                downloadDao.updateProgress(
                                    downloadId = id,
                                    status = DownloadStatus.RUNNING.name,
                                    bytesDownloaded = downloaded,
                                    totalBytes = totalBytes,
                                )
                            }
                        }
                        output.flush()
                    }
                }
            }
        } finally {
            cancelHandle?.dispose()
        }
        if (shouldRetryFromZero) {
            executeResumableDownload(entity.copy(bytesDownloaded = 0L), allow416Reset = false)
            return
        }

        currentCoroutineContext().ensureActive()
        val finalSize = partFile.length()
        if (finalSize <= 0L) {
            throw IllegalStateException("Downloaded file was empty.")
        }

        val savedVideoUri = persistCompletedFile(
            partFile = partFile,
            relativePath = entity.relativePath,
            fileName = entity.fileName,
            mimeType = guessMimeType(entity.fileName),
        )
        partFile.delete()

        val savedSubtitleUri = if (entity.subtitleUrl.isNotBlank()) {
            runCatching {
                saveSubtitleBesideVideo(
                    subtitleUrl = entity.subtitleUrl,
                    headers = headers,
                    relativeDir = entity.relativePath.substringBeforeLast('/', "Aperture"),
                    videoFileName = entity.fileName,
                )
            }.getOrDefault("")
        } else {
            ""
        }

        val effectiveTotal = if (totalBytes > 0L) maxOf(totalBytes, finalSize) else finalSize
        liveProgress.update { map ->
            map + (
                id to LiveDownloadSnapshot(
                    status = DownloadStatus.SUCCESSFUL,
                    bytesDownloaded = finalSize,
                    totalBytes = effectiveTotal,
                    isResumable = true,
                )
            )
        }
        downloadDao.markCompleted(
            downloadId = id,
            bytesDownloaded = finalSize,
            totalBytes = effectiveTotal,
            localUri = savedVideoUri,
            subtitleLocalUri = savedSubtitleUri,
        )
    }

    private fun persistCompletedFile(
        partFile: File,
        relativePath: String,
        fileName: String,
        mimeType: String,
    ): String {
        val relativeDir = relativePath.substringBeforeLast('/', "Aperture")
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$relativeDir")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create file in Downloads.")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    partFile.inputStream().use { input ->
                        input.copyTo(out, DOWNLOAD_BUFFER_SIZE)
                    }
                } ?: throw IllegalStateException("Could not write video to Downloads.")
                val done = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(uri, done, null, null)
                uri.toString()
            } catch (err: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw err
            }
        } else {
            @Suppress("DEPRECATION")
            val downloadsRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val destFile = File(downloadsRoot, relativePath)
            destFile.parentFile?.mkdirs()
            partFile.inputStream().use { input ->
                FileOutputStream(destFile).use { out ->
                    input.copyTo(out, DOWNLOAD_BUFFER_SIZE)
                }
            }
            Uri.fromFile(destFile).toString()
        }
    }

    private fun saveSubtitleBesideVideo(
        subtitleUrl: String,
        headers: Map<String, String>,
        relativeDir: String,
        videoFileName: String,
    ): String {
        val baseName = videoFileName.substringBeforeLast('.')
        val subExt = buildSubtitleExtension(subtitleUrl)
        val subFileName = "$baseName$subExt"
        val subMime = when (subExt) {
            ".vtt" -> "text/vtt"
            else -> "application/x-subrip"
        }
        val reqBuilder = Request.Builder().url(subtitleUrl)
        headers.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank() && !k.equals("Range", ignoreCase = true)) {
                reqBuilder.header(k, v)
            }
        }
        downloadHttpClient.newCall(reqBuilder.build()).execute().use { res ->
            if (!res.isSuccessful) return ""
            val body = res.body ?: return ""
            val bytes = body.bytes()
            if (bytes.isEmpty()) return ""
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, subFileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, subMime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$relativeDir")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return ""
                try {
                    resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: run {
                        runCatching { resolver.delete(uri, null, null) }
                        return ""
                    }
                    resolver.update(
                        uri,
                        ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                        null,
                        null,
                    )
                    uri.toString()
                } catch (_: Exception) {
                    runCatching { resolver.delete(uri, null, null) }
                    ""
                }
            } else {
                @Suppress("DEPRECATION")
                val downloadsRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val dest = File(downloadsRoot, "$relativeDir/$subFileName")
                dest.parentFile?.mkdirs()
                dest.writeBytes(bytes)
                Uri.fromFile(dest).toString()
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeDownloads(): Flow<List<DownloadItemUi>> =
        downloadDao.observeAll().flatMapLatest { entities ->
            if (entities.isEmpty()) {
                flowOf(emptyList())
            } else {
                val legacyEntities = entities.filter { it.status.isBlank() }
                val legacyFlow = if (legacyEntities.isEmpty()) {
                    flowOf(emptyMap<Long, DownloadQueryState>())
                } else {
                    flow {
                        while (true) {
                            val map = queryLegacySnapshot(legacyEntities)
                            emit(map)
                            val hasActiveLegacy = map.values.any {
                                it.status == DownloadStatus.PENDING ||
                                    it.status == DownloadStatus.RUNNING ||
                                    it.status == DownloadStatus.PAUSED
                            }
                            if (!hasActiveLegacy) break
                            delay(POLL_INTERVAL_MS)
                        }
                    }.flowOn(Dispatchers.IO)
                }

                combine(legacyFlow, liveProgress) { legacyMap, liveMap ->
                    entities.map { entity ->
                        if (entity.status.isBlank()) {
                            mapLegacyEntity(entity, legacyMap[entity.downloadId])
                        } else {
                            mapManagedEntity(entity, liveMap[entity.downloadId])
                        }
                    }
                }
            }
        }

    private fun mapManagedEntity(
        entity: DownloadEntity,
        live: LiveDownloadSnapshot?,
    ): DownloadItemUi {
        val jobRunning = activeJobs[entity.downloadId]?.isActive == true
        val dbStatus = runCatching { DownloadStatus.valueOf(entity.status) }
            .getOrDefault(DownloadStatus.FAILED)

        val effectiveStatus = when {
            live != null && jobRunning -> live.status
            live != null && live.status == DownloadStatus.SUCCESSFUL -> DownloadStatus.SUCCESSFUL
            dbStatus == DownloadStatus.SUCCESSFUL -> DownloadStatus.SUCCESSFUL
            (dbStatus == DownloadStatus.RUNNING || dbStatus == DownloadStatus.PENDING) && !jobRunning ->
                // Process died while active — show PAUSED so user can resume from exact partial bytes
                DownloadStatus.PAUSED
            live != null -> live.status
            else -> dbStatus
        }

        val partLen = if (effectiveStatus != DownloadStatus.SUCCESSFUL) {
            partFileFor(entity.downloadId).takeIf { it.exists() }?.length()
        } else {
            null
        }
        val bytes = when {
            live != null && jobRunning -> live.bytesDownloaded
            partLen != null && partLen > 0L -> partLen
            live != null -> live.bytesDownloaded
            else -> entity.bytesDownloaded
        }.coerceAtLeast(0L)

        val total = maxOf(live?.totalBytes ?: 0L, entity.totalBytes, entity.sizeBytes)
        val percent = when {
            effectiveStatus == DownloadStatus.SUCCESSFUL -> 100
            total > 0L -> ((bytes * 100L) / total).toInt().coerceIn(0, 99)
            else -> 0
        }
        val error = when {
            effectiveStatus == DownloadStatus.FAILED -> live?.errorMessage?.ifBlank { entity.errorMessage }
                ?: entity.errorMessage
            else -> ""
        }
        val canToggle = effectiveStatus != DownloadStatus.SUCCESSFUL && entity.sourceUrl.isNotBlank()
        return DownloadItemUi(
            entity = entity,
            status = effectiveStatus,
            progressPercent = percent,
            bytesDownloaded = bytes,
            totalBytes = total,
            canPauseOrResume = canToggle,
            isResumable = live?.isResumable ?: entity.isResumable,
            errorMessage = error,
        )
    }

    private fun mapLegacyEntity(
        entity: DownloadEntity,
        st: DownloadQueryState?,
    ): DownloadItemUi {
        if (st == null) {
            return DownloadItemUi(
                entity = entity,
                status = DownloadStatus.FAILED,
                progressPercent = 0,
                bytesDownloaded = 0L,
                totalBytes = entity.sizeBytes,
                reason = -1,
                canPauseOrResume = false,
            )
        }
        val effectiveTotal = if (st.totalBytes > 0L) st.totalBytes else entity.sizeBytes
        val percent = when {
            st.status == DownloadStatus.SUCCESSFUL -> 100
            effectiveTotal > 0L -> ((st.bytesDownloaded * 100L) / effectiveTotal).toInt().coerceIn(0, 99)
            else -> 0
        }
        return DownloadItemUi(
            entity = entity,
            status = st.status,
            progressPercent = percent,
            bytesDownloaded = st.bytesDownloaded,
            totalBytes = effectiveTotal,
            reason = st.reason,
            canPauseOrResume = false,
        )
    }

    fun observeSubjectDownloads(subjectId: String): Flow<List<DownloadEntity>> =
        downloadDao.observeForSubject(subjectId)

    private fun resolvePlayableUri(entity: DownloadEntity, isSubtitle: Boolean = false): Uri? {
        val stored = if (isSubtitle) entity.subtitleLocalUri else entity.localUri
        if (stored.isNotBlank()) {
            val uri = runCatching { Uri.parse(stored) }.getOrNull() ?: return null
            val exists = when (uri.scheme?.lowercase(Locale.ROOT)) {
                "file" -> uri.path?.let { File(it).exists() } == true
                "content" -> runCatching {
                    context.contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false
                }.getOrDefault(false)
                else -> false
            }
            return if (exists) uri else null
        }
        if (entity.status.isNotBlank()) return null
        val dm = systemDownloadManager ?: return null
        val targetId = if (isSubtitle) entity.subtitleDownloadId else entity.downloadId
        if (targetId <= 0L) return null
        return runCatching { dm.getUriForDownloadedFile(targetId) }.getOrNull()
    }

    fun buildInAppPlaybackPayload(entity: DownloadEntity): com.aperture.app.ui.screens.details.PlaybackLaunchPayload? {
        val videoUri = resolvePlayableUri(entity, isSubtitle = false) ?: return null
        val subtitleUri = resolvePlayableUri(entity, isSubtitle = true)
        val formatLabel = entity.fileName.substringAfterLast('.', "MP4").uppercase(Locale.ROOT)
        val resolutionInt = entity.qualityLabel.filter { it.isDigit() }.toIntOrNull() ?: 0
        val stream = StreamSource(
            id = "download_${entity.downloadId}",
            url = videoUri.toString(),
            qualityLabel = entity.qualityLabel.ifBlank { formatLabel },
            resolution = resolutionInt,
            format = formatLabel,
            sizeBytes = maxOf(entity.totalBytes, entity.sizeBytes),
            codec = "Offline",
            providerId = "offline_download",
            providerName = "Downloaded",
            headers = emptyMap(),
        )
        val subtitles = if (subtitleUri != null) {
            val langName = entity.subtitleLabel.ifBlank { "Subtitles" }
            val langCode = langName.take(2).lowercase(Locale.ROOT)
            listOf(
                SubtitleTrack(
                    id = "download_sub_${entity.downloadId}",
                    languageCode = langCode,
                    languageName = langName,
                    url = subtitleUri.toString(),
                ),
            )
        } else {
            emptyList()
        }
        return com.aperture.app.ui.screens.details.PlaybackLaunchPayload(
            subjectId = entity.subjectId,
            detailPath = entity.detailPath,
            title = entity.title,
            posterUrl = entity.posterUrl,
            backdropUrl = entity.backdropUrl,
            categoryValue = entity.categoryValue,
            season = entity.season,
            episode = entity.episode,
            totalEpisodesInSeason = 0,
            streams = listOf(stream),
            subtitles = subtitles,
            initialStreamIndex = 0,
        )
    }

    fun openWithExternalPlayer(entity: DownloadEntity): Boolean {
        val rawUri = resolvePlayableUri(entity, isSubtitle = false) ?: return false
        val shareableUri = if (rawUri.scheme.equals("file", ignoreCase = true) && rawUri.path != null) {
            runCatching {
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    File(rawUri.path!!),
                )
            }.getOrDefault(rawUri)
        } else {
            rawUri
        }
        val mime = guessMimeType(entity.fileName)
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(shareableUri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(viewIntent, "Play ${entity.title} with…").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(chooser)
            true
        }.getOrElse { false }
    }

    suspend fun removeDownload(entity: DownloadEntity) = withContext(Dispatchers.IO) {
        val runningJob = activeJobs.remove(entity.downloadId)
        runningJob?.cancelAndJoin()
        liveProgress.update { it - entity.downloadId }

        // Remove temp .part file
        runCatching { partFileFor(entity.downloadId).delete() }

        // Remove saved file (managed) or legacy DownloadManager entry
        if (entity.localUri.isNotBlank()) {
            deleteStoredUri(entity.localUri)
        }
        if (entity.subtitleLocalUri.isNotBlank()) {
            deleteStoredUri(entity.subtitleLocalUri)
        }
        if (entity.status.isBlank()) {
            val dm = systemDownloadManager
            if (dm != null) {
                runCatching { dm.remove(entity.downloadId) }
                if (entity.subtitleDownloadId > 0L) {
                    runCatching { dm.remove(entity.subtitleDownloadId) }
                }
            }
        }
        downloadDao.deleteById(entity.downloadId)
    }

    private fun deleteStoredUri(rawUri: String) {
        runCatching {
            val uri = Uri.parse(rawUri)
            when (uri.scheme?.lowercase(Locale.ROOT)) {
                "content" -> context.contentResolver.delete(uri, null, null)
                "file" -> uri.path?.let { File(it).delete() }
            }
        }
    }

    private fun queryLegacySnapshot(entities: List<DownloadEntity>): Map<Long, DownloadQueryState> {
        val dm = systemDownloadManager ?: return emptyMap()
        val statusMap = HashMap<Long, DownloadQueryState>(entities.size)
        val ids = entities.map { it.downloadId }.toLongArray()
        val query = DownloadManager.Query().setFilterById(*ids)
        runCatching {
            dm.query(query)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DownloadManager.COLUMN_ID)
                val statusCol = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                val downloadedCol = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                val totalCol = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                val reasonCol = cursor.getColumnIndex(DownloadManager.COLUMN_REASON)

                while (cursor.moveToNext()) {
                    if (idCol < 0 || statusCol < 0) continue
                    val id = cursor.getLong(idCol)
                    val rawStatus = cursor.getInt(statusCol)
                    val downloaded = if (downloadedCol >= 0) cursor.getLong(downloadedCol).coerceAtLeast(0L) else 0L
                    val total = if (totalCol >= 0) cursor.getLong(totalCol).coerceAtLeast(0L) else 0L
                    val reason = if (reasonCol >= 0) cursor.getInt(reasonCol) else 0
                    val status = when (rawStatus) {
                        DownloadManager.STATUS_PENDING -> DownloadStatus.PENDING
                        DownloadManager.STATUS_RUNNING -> DownloadStatus.RUNNING
                        DownloadManager.STATUS_PAUSED -> DownloadStatus.PAUSED
                        DownloadManager.STATUS_SUCCESSFUL -> DownloadStatus.SUCCESSFUL
                        else -> DownloadStatus.FAILED
                    }
                    statusMap[id] = DownloadQueryState(status, downloaded, total, reason)
                }
            }
        }
        return statusMap
    }

    private data class DownloadQueryState(
        val status: DownloadStatus,
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val reason: Int,
    )

    companion object {
        private const val POLL_INTERVAL_MS = 1200L
        private const val UI_UPDATE_INTERVAL_MS = 250L
        private const val DB_UPDATE_INTERVAL_MS = 1500L
        private const val DOWNLOAD_BUFFER_SIZE = 64 * 1024
        private const val PART_DIR_NAME = "downloads_part"

        fun parseContentRangeTotal(contentRange: String?): Long {
            val raw = contentRange?.trim()?.takeIf { it.isNotEmpty() } ?: return -1L
            val slashIdx = raw.lastIndexOf('/')
            if (slashIdx < 0 || slashIdx >= raw.lastIndex) return -1L
            val totalPart = raw.substring(slashIdx + 1).trim()
            if (totalPart == "*") return -1L
            return totalPart.toLongOrNull()?.takeIf { it > 0L } ?: -1L
        }

        fun encodeHeaders(headers: Map<String, String>, json: Json): String {
            val cleaned = headers.filter { (k, v) -> k.isNotBlank() && v.isNotBlank() }
            if (cleaned.isEmpty()) return ""
            return runCatching { json.encodeToString(cleaned) }.getOrDefault("")
        }

        fun decodeHeaders(raw: String, json: Json): Map<String, String> {
            if (raw.isBlank()) return emptyMap()
            return runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
        }

        fun isDirectDownloadable(stream: StreamSource): Boolean {
            val fmt = stream.format.trim().uppercase(Locale.ROOT)
            val container = stream.container.trim().lowercase(Locale.ROOT)
            val mime = stream.mimeType.trim().lowercase(Locale.ROOT)
            val cleanUrl = stream.url.trim().substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
            if (fmt == "HLS" || fmt == "DASH" || fmt == "M3U8" || fmt == "MPD") return false
            if (container == "hls" || container == "m3u8" || container == "dash" || container == "mpd") return false
            if (mime.contains("mpegurl") || mime.contains("dash+xml")) return false
            if (cleanUrl.endsWith(".m3u8") || cleanUrl.endsWith(".mpd")) return false
            return cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")
        }

        fun sanitizeSegment(raw: String, fallback: String): String {
            val cleaned = raw
                .replace("..", " ")
                .replace(Regex("[\\\\/:*?\"<>|]"), " ")
                .replace(Regex("[^\\p{L}\\p{N}._ -]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .trim('.', ' ', '_')
                .take(72)
            return cleaned.ifBlank { fallback }
        }

        fun buildVideoFileName(
            title: String,
            season: Int,
            episode: Int,
            qualityLabel: String,
            format: String,
            url: String,
        ): String {
            val base = sanitizeSegment(title, fallback = "ApertureVideo").replace(' ', '_')
            val episodePart = if (season > 0 && episode > 0) {
                "_S${season.toString().padStart(2, '0')}E${episode.toString().padStart(2, '0')}"
            } else {
                ""
            }
            val qualityPart = sanitizeSegment(qualityLabel, fallback = "").replace(' ', '_')
                .takeIf { it.isNotBlank() }?.let { "_$it" }.orEmpty()
            val ext = resolveVideoExtension(format, url)
            return "$base$episodePart$qualityPart.$ext"
        }

        fun buildSubtitleExtension(url: String): String {
            val clean = url.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
            return when {
                clean.endsWith(".vtt") -> ".vtt"
                clean.endsWith(".ass") -> ".ass"
                else -> ".srt"
            }
        }

        fun guessMimeType(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "avi" -> "video/x-msvideo"
            else -> "video/*"
        }

        fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return ""
            val kb = 1024.0
            val mb = kb * 1024.0
            val gb = mb * 1024.0
            return when {
                bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
                bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
                bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
                else -> "$bytes B"
            }
        }

        private fun resolveVideoExtension(format: String, url: String): String {
            val cleanUrl = url.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
            val fromUrl = when {
                cleanUrl.endsWith(".mkv") -> "mkv"
                cleanUrl.endsWith(".webm") -> "webm"
                cleanUrl.endsWith(".mov") -> "mov"
                cleanUrl.endsWith(".avi") -> "avi"
                cleanUrl.endsWith(".mp4") -> "mp4"
                else -> null
            }
            if (fromUrl != null) return fromUrl
            return when (format.trim().uppercase(Locale.ROOT)) {
                "MKV" -> "mkv"
                "WEBM" -> "webm"
                "MOV" -> "mov"
                "AVI" -> "avi"
                else -> "mp4"
            }
        }
    }
}
