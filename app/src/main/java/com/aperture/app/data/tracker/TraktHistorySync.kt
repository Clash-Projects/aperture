package com.aperture.app.data.tracker

import com.aperture.app.BuildConfig
import com.aperture.app.data.local.WatchProgressEntity
import com.aperture.app.data.logging.AppLogger
import com.aperture.app.data.repository.LibraryRepository
import com.aperture.app.data.repository.ProfileMutationEvent
import com.aperture.app.data.repository.UserDataExportRepository.Companion.extractImdbId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterIsInstance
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
import java.io.IOException
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Adds finished films and episodes to the Trakt history of a connected account.
 * Trakt needs an IMDb id, so titles without one (AniList for example) are left out.
 */
@Singleton
class TraktHistorySync @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val authRepository: TraktAuthRepository,
    private val okHttpClient: OkHttpClient,
    private val appLogger: AppLogger,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // shortcut: kept in memory, so what is still unsent when the app closes is lost; store it if people miss entries.
    private val pending = ConcurrentHashMap<String, WatchProgressEntity>()
    private val sent = ConcurrentHashMap.newKeySet<String>()
    private var sendJob: Job? = null

    init {
        scope.launch {
            libraryRepository.mutationEvents.filterIsInstance<ProfileMutationEvent.ProgressUpsert>().collect { event ->
                onProgress(event.progress)
            }
        }
    }

    private fun onProgress(progress: WatchProgressEntity) {
        if (!progress.completed) {
            sent.remove(progress.key)
            return
        }
        // Old dates come from a restored backup, which Trakt may already have.
        val isLive = System.currentTimeMillis() - progress.lastWatchedAtMs < LIVE_WINDOW_MS
        if (!isLive || !authRepository.sessionState.value.isConnected || !sent.add(progress.key)) return
        if (extractImdbId(progress.subjectId, progress.detailPath) == null) return
        pending[progress.key] = progress
        sendJob?.cancel()
        sendJob = scope.launch {
            delay(BATCH_DELAY_MS)
            sendPending()
        }
    }

    private suspend fun sendPending() {
        val batch = pending.toMap()
        val token = authRepository.validAccessToken() ?: return
        val request = Request.Builder()
            .url("https://api.trakt.tv/sync/history")
            .post(historyPayload(batch.values).toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("Authorization", "Bearer $token")
            .header("trakt-api-version", "2")
            .header("trakt-api-key", BuildConfig.TRAKT_CLIENT_ID.trim())
            .build()
        try {
            okHttpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    batch.forEach { (key, value) -> pending.remove(key, value) }
                } else {
                    appLogger.w(TAG, "Trakt history was not saved (HTTP ${response.code})")
                }
            }
        } catch (err: IOException) {
            appLogger.w(TAG, "Trakt history was not saved: ${err.message}")
        }
    }

    companion object {
        private const val TAG = "TraktHistorySync"
        private const val BATCH_DELAY_MS = 3_000L
        private const val LIVE_WINDOW_MS = 60_000L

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
