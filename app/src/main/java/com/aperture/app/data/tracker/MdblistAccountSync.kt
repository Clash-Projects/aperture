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
import okhttp3.OkHttpClient

/**
 * Syncs Watchlist (Watch Later / Saved), Favorites/Collection, and completed
 * watch history to a connected MDBList account.
 */
@Singleton
class MdblistAccountSync @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val authRepository: MdblistAuthRepository,
    private val okHttpClient: OkHttpClient,
    private val appLogger: AppLogger,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private data class SyncState(val imdbId: String, val isShow: Boolean, val inWatchlist: Boolean, val isFavorite: Boolean)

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

    private fun onLibraryUpsert(item: LibraryItemEntity) {
        if (!authRepository.sessionState.value.isConnected) return
        val imdbId = extractImdbId(item.subjectId, item.detailPath) ?: return
        val isShow = MediaCategory.fromSubjectType(item.categoryValue) != MediaCategory.MOVIE
        val prev = lastStateBySubject[item.subjectId]
        val next = SyncState(imdbId, isShow, item.inWatchlist, item.isFavorite)
        lastStateBySubject[item.subjectId] = next

        scope.launch {
            if (prev?.inWatchlist != next.inWatchlist) {
                if (next.inWatchlist) {
                    postJson("${MdblistAuthRepository.API_BASE}/watchlist/items/add", mediaPayload(imdbId, isShow))
                } else if (prev != null) {
                    postJson("${MdblistAuthRepository.API_BASE}/watchlist/items/remove", mediaPayload(imdbId, isShow))
                }
            }
            if (prev?.isFavorite != next.isFavorite) {
                if (next.isFavorite) {
                    postJson("${MdblistAuthRepository.API_BASE}/sync/collection", mediaPayload(imdbId, isShow))
                } else if (prev != null) {
                    postJson("${MdblistAuthRepository.API_BASE}/sync/collection/remove", mediaPayload(imdbId, isShow))
                }
            }
        }
    }

    private fun onLibraryDelete(subjectId: String) {
        val prev = lastStateBySubject.remove(subjectId) ?: return
        if (!authRepository.sessionState.value.isConnected) return
        scope.launch {
            if (prev.inWatchlist) {
                postJson("${MdblistAuthRepository.API_BASE}/watchlist/items/remove", mediaPayload(prev.imdbId, prev.isShow))
            }
            if (prev.isFavorite) {
                postJson("${MdblistAuthRepository.API_BASE}/sync/collection/remove", mediaPayload(prev.imdbId, prev.isShow))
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
        val ok = postJson("${MdblistAuthRepository.API_BASE}/sync/history", historyPayload(batch.values))
        if (ok) {
            batch.forEach { (key, value) -> pendingHistory.remove(key, value) }
        }
    }

    private suspend fun postJson(url: String, body: JsonObject): Boolean {
        val req = authRepository.buildAuthorizedPostRequest(url, body.toString()) ?: return false
        return try {
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    appLogger.w(TAG, "MDBList sync failed ($url): HTTP ${resp.code}")
                    false
                } else {
                    true
                }
            }
        } catch (err: IOException) {
            appLogger.w(TAG, "MDBList sync failed ($url): ${err.message}")
            false
        }
    }

    companion object {
        private const val TAG = "MdblistAccountSync"
        private const val BATCH_DELAY_MS = 3_000L
        private const val LIVE_WINDOW_MS = 60_000L

        internal fun mediaPayload(imdbId: String, isShow: Boolean): JsonObject = buildJsonObject {
            putJsonArray(if (isShow) "shows" else "movies") {
                addJsonObject {
                    putJsonObject("ids") {
                        put("imdb", imdbId)
                    }
                    put("imdb", imdbId)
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
