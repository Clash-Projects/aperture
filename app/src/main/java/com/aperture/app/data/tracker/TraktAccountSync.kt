package com.aperture.app.data.tracker

import com.aperture.app.BuildConfig
import com.aperture.app.data.local.LibraryItemEntity
import com.aperture.app.data.logging.AppLogger
import com.aperture.app.data.repository.LibraryRepository
import com.aperture.app.data.repository.ProfileMutationEvent
import com.aperture.app.data.repository.UserDataExportRepository.Companion.extractImdbId
import com.aperture.app.domain.model.MediaCategory
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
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
 * Syncs Watchlist (Watch Later / Saved) and Favorites (Liked) mutations
 * to a connected Trakt.tv account. Completed watch history is handled by [TraktHistorySync].
 */
@Singleton
class TraktAccountSync @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val authRepository: TraktAuthRepository,
    private val okHttpClient: OkHttpClient,
    private val appLogger: AppLogger,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private data class SyncState(val imdbId: String, val isShow: Boolean, val inWatchlist: Boolean, val isFavorite: Boolean)
    private val lastStateBySubject = ConcurrentHashMap<String, SyncState>()

    init {
        scope.launch {
            libraryRepository.mutationEvents.collect { event ->
                when (event) {
                    is ProfileMutationEvent.LibraryUpsert -> onLibraryUpsert(event.item)
                    is ProfileMutationEvent.LibraryDelete -> onLibraryDelete(event.subjectId)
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
                    postSync("https://api.trakt.tv/sync/watchlist", mediaPayload(imdbId, isShow))
                } else if (prev != null) {
                    postSync("https://api.trakt.tv/sync/watchlist/remove", mediaPayload(imdbId, isShow))
                }
            }
            if (prev?.isFavorite != next.isFavorite) {
                if (next.isFavorite) {
                    postSync("https://api.trakt.tv/sync/favorites", mediaPayload(imdbId, isShow))
                } else if (prev != null) {
                    postSync("https://api.trakt.tv/sync/favorites/remove", mediaPayload(imdbId, isShow))
                }
            }
        }
    }

    private fun onLibraryDelete(subjectId: String) {
        val prev = lastStateBySubject.remove(subjectId) ?: return
        if (!authRepository.sessionState.value.isConnected) return
        scope.launch {
            if (prev.inWatchlist) {
                postSync("https://api.trakt.tv/sync/watchlist/remove", mediaPayload(prev.imdbId, prev.isShow))
            }
            if (prev.isFavorite) {
                postSync("https://api.trakt.tv/sync/favorites/remove", mediaPayload(prev.imdbId, prev.isShow))
            }
        }
    }

    private suspend fun postSync(url: String, body: JsonObject) {
        val token = authRepository.validAccessToken() ?: return
        val request = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("Authorization", "Bearer $token")
            .header("trakt-api-version", "2")
            .header("trakt-api-key", BuildConfig.TRAKT_CLIENT_ID.trim())
            .build()
        try {
            okHttpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    appLogger.w(TAG, "Trakt sync failed ($url): HTTP ${resp.code}")
                }
            }
        } catch (err: IOException) {
            appLogger.w(TAG, "Trakt sync failed ($url): ${err.message}")
        }
    }

    companion object {
        private const val TAG = "TraktAccountSync"

        internal fun mediaPayload(imdbId: String, isShow: Boolean): JsonObject = buildJsonObject {
            putJsonArray(if (isShow) "shows" else "movies") {
                addJsonObject {
                    putJsonObject("ids") {
                        put("imdb", imdbId)
                    }
                }
            }
        }
    }
}
