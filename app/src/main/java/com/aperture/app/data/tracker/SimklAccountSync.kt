package com.aperture.app.data.tracker

import com.aperture.app.data.local.LibraryItemEntity
import com.aperture.app.data.local.WatchProgressEntity
import com.aperture.app.data.logging.AppLogger
import com.aperture.app.data.repository.LibraryRepository
import com.aperture.app.data.repository.ProfileMutationEvent
import com.aperture.app.data.repository.UserDataExportRepository.Companion.extractImdbId
import com.aperture.app.domain.model.MediaCategory
import java.io.IOException
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Syncs Watchlist (`plantowatch`), Watching/Favorites, and completed watch history
 * to a connected SIMKL account.
 */
@Singleton
class SimklAccountSync @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val authRepository: SimklAuthRepository,
    private val okHttpClient: OkHttpClient,
    private val appLogger: AppLogger,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private data class SyncState(val imdbId: String, val bucket: String, val inWatchlist: Boolean, val isFavorite: Boolean)

    private val lastStateBySubject = ConcurrentHashMap<String, SyncState>()
    private val pendingHistory = ConcurrentHashMap<String, WatchProgressEntity>()
    private val sentHistory = ConcurrentHashMap.newKeySet<String>()
    private var historySendJob: Job? = null

    init {
        scope.launch {
            libraryRepository.mutationEvents.collect { event ->
                when (event) {
                    is ProfileMutationEvent.LibraryUpsert -> onLibraryUpsert(event.item)
                    is ProfileMutationEvent.LibraryDelete -> onLibraryDelete(event.subjectId)
                    is ProfileMutationEvent.ProgressUpsert -> onProgress(event.progress)
                    else -> Unit
                }
            }
        }
    }

    private fun bucketFor(categoryValue: Int): String = when (MediaCategory.fromSubjectType(categoryValue)) {
        MediaCategory.ANIME -> "anime"
        MediaCategory.TV_SERIES -> "shows"
        else -> "movies"
    }

    private fun onLibraryUpsert(item: LibraryItemEntity) {
        if (!authRepository.sessionState.value.isConnected) return
        val imdbId = extractImdbId(item.subjectId, item.detailPath) ?: return
        val bucket = bucketFor(item.categoryValue)
        val prev = lastStateBySubject[item.subjectId]
        val next = SyncState(imdbId, bucket, item.inWatchlist, item.isFavorite)
        lastStateBySubject[item.subjectId] = next

        scope.launch {
            if (prev?.inWatchlist != next.inWatchlist) {
                if (next.inWatchlist) {
                    postJson("${SimklAuthRepository.API_BASE}/sync/add-to-list", listPayload(imdbId, bucket, "plantowatch"))
                } else if (prev != null) {
                    postJson("${SimklAuthRepository.API_BASE}/sync/history/remove", removePayload(imdbId, bucket))
                }
            }
            if (prev?.isFavorite != next.isFavorite && next.isFavorite) {
                postJson("${SimklAuthRepository.API_BASE}/sync/add-to-list", listPayload(imdbId, bucket, if (bucket == "movies") "completed" else "watching"))
            }
        }
    }

    private fun onLibraryDelete(subjectId: String) {
        val prev = lastStateBySubject.remove(subjectId) ?: return
        if (!authRepository.sessionState.value.isConnected) return
        scope.launch {
            if (prev.inWatchlist) {
                postJson("${SimklAuthRepository.API_BASE}/sync/history/remove", removePayload(prev.imdbId, prev.bucket))
            }
        }
    }

    private fun onProgress(progress: WatchProgressEntity) {
        if (!progress.completed) {
            sentHistory.remove(progress.key)
            return
        }
        val isLive = System.currentTimeMillis() - progress.lastWatchedAtMs < LIVE_WINDOW_MS
        if (!isLive || !authRepository.sessionState.value.isConnected || !sentHistory.add(progress.key)) return
        if (extractImdbId(progress.subjectId, progress.detailPath) == null) return
        pendingHistory[progress.key] = progress
        historySendJob?.cancel()
        historySendJob = scope.launch {
            delay(BATCH_DELAY_MS)
            sendPendingHistory()
        }
    }

    private suspend fun sendPendingHistory() {
        val batch = pendingHistory.toMap()
        if (batch.isEmpty()) return
        val ok = postJson("${SimklAuthRepository.API_BASE}/sync/history", historyPayload(batch.values))
        if (ok) {
            batch.forEach { (key, value) -> pendingHistory.remove(key, value) }
        }
    }

    private suspend fun postJson(url: String, body: JsonObject): Boolean {
        val clientId = authRepository.currentClientId()
        val token = authRepository.currentAccessToken()
        if (clientId.isBlank() || token.isBlank()) return false
        val req = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("Content-Type", "application/json")
            .header("Authorization", "Bearer $token")
            .header("simkl-api-key", clientId)
            .build()
        return try {
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    appLogger.w(TAG, "SIMKL sync failed ($url): HTTP ${resp.code}")
                    false
                } else {
                    true
                }
            }
        } catch (err: IOException) {
            appLogger.w(TAG, "SIMKL sync failed ($url): ${err.message}")
            false
        }
    }

    companion object {
        private const val TAG = "SimklAccountSync"
        private const val BATCH_DELAY_MS = 3_000L
        private const val LIVE_WINDOW_MS = 60_000L

        internal fun listPayload(imdbId: String, bucket: String, toStatus: String): JsonObject = buildJsonObject {
            putJsonArray(bucket) {
                addJsonObject {
                    put("to", toStatus)
                    putJsonObject("ids") { put("imdb", imdbId) }
                }
            }
        }

        internal fun removePayload(imdbId: String, bucket: String): JsonObject = buildJsonObject {
            putJsonArray(bucket) {
                addJsonObject {
                    putJsonObject("ids") { put("imdb", imdbId) }
                }
            }
        }

        internal fun historyPayload(entries: Collection<WatchProgressEntity>): JsonObject {
            val (episodes, movies) = entries.partition { it.season > 0 || it.episode > 0 }
            fun JsonObjectBuilder.putImdb(entry: WatchProgressEntity) = putJsonObject("ids") {
                put("imdb", extractImdbId(entry.subjectId, entry.detailPath))
            }
            fun JsonObjectBuilder.putWatchedAt(entry: WatchProgressEntity) =
                put("watched_at", Instant.ofEpochMilli(entry.lastWatchedAtMs).toString())
            return buildJsonObject {
                putJsonArray("movies") {
                    movies.forEach { movie ->
                        addJsonObject {
                            putWatchedAt(movie)
                            putImdb(movie)
                        }
                    }
                }
                putJsonArray("shows") {
                    episodes.groupBy { extractImdbId(it.subjectId, it.detailPath) }.values.forEach { show ->
                        addJsonObject {
                            putImdb(show.first())
                            putJsonArray("seasons") {
                                show.groupBy { it.season }.forEach { (season, seasonEpisodes) ->
                                    addJsonObject {
                                        put("number", season)
                                        putJsonArray("episodes") {
                                            seasonEpisodes.forEach { episode ->
                                                addJsonObject {
                                                    put("number", episode.episode)
                                                    putWatchedAt(episode)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
