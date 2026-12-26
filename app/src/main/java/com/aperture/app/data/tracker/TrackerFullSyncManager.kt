package com.aperture.app.data.tracker

import com.aperture.app.BuildConfig
import com.aperture.app.data.cloud.ActiveProfileStore
import com.aperture.app.data.local.LibraryItemEntity
import com.aperture.app.data.local.WatchProgressEntity
import com.aperture.app.data.logging.AppLogger
import com.aperture.app.data.repository.LibraryRepository
import com.aperture.app.data.repository.UserDataExportRepository.Companion.extractImdbId
import com.aperture.app.domain.model.MediaCategory
import com.aperture.app.domain.model.MediaItem
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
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
 * Performs immediate bidirectional sync (pull remote watchlist/favorites/history into local
 * Aperture library + push local IMDb-matched watchlist/favorites/history up to the tracker)
 * automatically when Trakt, MDBList, or SIMKL connects, and on demand via "Sync Now".
 */
@Singleton
class TrackerFullSyncManager @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val activeProfileStore: ActiveProfileStore,
    private val traktAuthRepository: TraktAuthRepository,
    private val traktClient: TraktClient,
    private val mdblistAuthRepository: MdblistAuthRepository,
    private val mdblistClient: MdblistClient,
    private val simklAuthRepository: SimklAuthRepository,
    private val simklClient: SimklClient,
    private val okHttpClient: OkHttpClient,
    private val appLogger: AppLogger,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _syncingTrackers = MutableStateFlow<Set<String>>(emptySet())
    val syncingTrackers: StateFlow<Set<String>> = _syncingTrackers.asStateFlow()

    private val _statusByTracker = MutableStateFlow<Map<String, String>>(emptyMap())
    val statusByTracker: StateFlow<Map<String, String>> = _statusByTracker.asStateFlow()

    init {
        scope.launch {
            var wasConnected = false
            traktAuthRepository.sessionState.map { it.isConnected }.distinctUntilChanged().collect { connected ->
                if (connected && !wasConnected) syncTraktNow()
                wasConnected = connected
            }
        }
        scope.launch {
            var wasConnected = false
            mdblistAuthRepository.sessionState.map { it.isConnected }.distinctUntilChanged().collect { connected ->
                if (connected && !wasConnected) syncMdblistNow()
                wasConnected = connected
            }
        }
        scope.launch {
            var wasConnected = false
            simklAuthRepository.sessionState.map { it.isConnected }.distinctUntilChanged().collect { connected ->
                if (connected && !wasConnected) syncSimklNow()
                wasConnected = connected
            }
        }
    }

    fun syncAllConnectedNow() {
        if (traktAuthRepository.sessionState.value.isConnected) syncTraktNow()
        if (mdblistAuthRepository.sessionState.value.isConnected) syncMdblistNow()
        if (simklAuthRepository.sessionState.value.isConnected) syncSimklNow()
    }

    fun syncTraktNow() = launchTrackerSync(KEY_TRAKT) { profileKey ->
        val token = traktAuthRepository.validAccessToken() ?: error("Not signed in to Trakt.")
        val clientId = BuildConfig.TRAKT_CLIENT_ID.trim()
        if (clientId.isBlank()) error("Trakt Client ID missing.")

        // 1. Pull remote -> local
        val watchlist = traktClient.fetchWatchlist(token).getOrDefault(emptyList())
        val favorites = traktClient.fetchFavorites(token).getOrDefault(emptyList())
        val history = traktClient.fetchRecentlyWatched(token).getOrDefault(emptyList())
        val pulledCount = mergeRemoteIntoLocal(profileKey, watchlist, favorites, history)

        // 2. Push local -> remote
        val localItems = libraryRepository.getAllLibraryItemsForProfile(profileKey)
        val localHistory = libraryRepository.getAllWatchHistoryForProfile(profileKey).filter { it.completed }
        val wlPayload = buildBatchMediaPayload(localItems.filter { it.inWatchlist }, includeFlatImdb = false)
        val favPayload = buildBatchMediaPayload(localItems.filter { it.isFavorite }, includeFlatImdb = false)
        var pushedCount = 0
        if (wlPayload != null && postTrakt("https://api.trakt.tv/sync/watchlist", wlPayload, token, clientId)) {
            pushedCount += localItems.count { it.inWatchlist && extractImdbId(it.subjectId, it.detailPath) != null }
        }
        if (favPayload != null && postTrakt("https://api.trakt.tv/sync/favorites", favPayload, token, clientId)) {
            pushedCount += localItems.count { it.isFavorite && extractImdbId(it.subjectId, it.detailPath) != null }
        }
        val histItems = localHistory.filter { extractImdbId(it.subjectId, it.detailPath) != null }
        if (histItems.isNotEmpty() && postTrakt("https://api.trakt.tv/sync/history", TraktHistorySync.historyPayload(histItems), token, clientId)) {
            pushedCount += histItems.size
        }
        "Synced · ↓$pulledCount ↑$pushedCount"
    }

    fun syncMdblistNow() = launchTrackerSync(KEY_MDBLIST) { profileKey ->
        // 1. Pull remote -> local
        val watchlist = mdblistClient.fetchWatchlist().getOrDefault(emptyList())
        val collection = mdblistClient.fetchCollection().getOrDefault(emptyList())
        val history = mdblistClient.fetchRecentlyWatched().getOrDefault(emptyList())
        val pulledCount = mergeRemoteIntoLocal(profileKey, watchlist, collection, history)

        // 2. Push local -> remote
        val localItems = libraryRepository.getAllLibraryItemsForProfile(profileKey)
        val localHistory = libraryRepository.getAllWatchHistoryForProfile(profileKey).filter { it.completed }
        val wlPayload = buildBatchMediaPayload(localItems.filter { it.inWatchlist }, includeFlatImdb = true)
        val colPayload = buildBatchMediaPayload(localItems.filter { it.isFavorite }, includeFlatImdb = true)
        var pushedCount = 0
        if (wlPayload != null && postMdblist("${MdblistAuthRepository.API_BASE}/watchlist/items/add", wlPayload)) {
            pushedCount += localItems.count { it.inWatchlist && extractImdbId(it.subjectId, it.detailPath) != null }
        }
        if (colPayload != null && postMdblist("${MdblistAuthRepository.API_BASE}/sync/collection", colPayload)) {
            pushedCount += localItems.count { it.isFavorite && extractImdbId(it.subjectId, it.detailPath) != null }
        }
        val histItems = localHistory.filter { extractImdbId(it.subjectId, it.detailPath) != null }
        if (histItems.isNotEmpty() && postMdblist("${MdblistAuthRepository.API_BASE}/sync/history", MdblistAccountSync.historyPayload(histItems))) {
            pushedCount += histItems.size
        }
        "Synced · ↓$pulledCount ↑$pushedCount"
    }

    fun syncSimklNow() = launchTrackerSync(KEY_SIMKL) { profileKey ->
        val clientId = simklAuthRepository.currentClientId()
        val token = simklAuthRepository.currentAccessToken()
        if (clientId.isBlank() || token.isBlank()) error("Not signed in to SIMKL.")

        // 1. Pull remote -> local
        val buckets = simklClient.fetchUserBuckets().getOrDefault(emptyMap())
        val watchlist = buckets["My Watchlist"].orEmpty()
        val favorites = buckets["Watching"].orEmpty()
        val history = buckets["Recently Watched"].orEmpty()
        val pulledCount = mergeRemoteIntoLocal(profileKey, watchlist, favorites, history)

        // 2. Push local -> remote
        val localItems = libraryRepository.getAllLibraryItemsForProfile(profileKey)
        val localHistory = libraryRepository.getAllWatchHistoryForProfile(profileKey).filter { it.completed }
        val wlPayload = buildSimklListPayload(localItems.filter { it.inWatchlist }, "plantowatch")
        var pushedCount = 0
        if (wlPayload != null && postSimkl("${SimklAuthRepository.API_BASE}/sync/add-to-list", wlPayload, clientId, token)) {
            pushedCount += localItems.count { it.inWatchlist && extractImdbId(it.subjectId, it.detailPath) != null }
        }
        val histItems = localHistory.filter { extractImdbId(it.subjectId, it.detailPath) != null }
        if (histItems.isNotEmpty() && postSimkl("${SimklAuthRepository.API_BASE}/sync/history", SimklAccountSync.historyPayload(histItems), clientId, token)) {
            pushedCount += histItems.size
        }
        "Synced · ↓$pulledCount ↑$pushedCount"
    }

    private fun launchTrackerSync(key: String, block: suspend (profileKey: String) -> String) {
        if (key in _syncingTrackers.value) return
        scope.launch {
            _syncingTrackers.update { it + key }
            _statusByTracker.update { it + (key to "Syncing…") }
            val result = runCatching { block(activeProfileStore.currentKey()) }
            val msg = result.getOrElse { err ->
                appLogger.w(TAG, "$key full sync failed: ${err.message}")
                err.message ?: "Sync failed"
            }
            _statusByTracker.update { it + (key to msg) }
            _syncingTrackers.update { it - key }
        }
    }

    private suspend fun mergeRemoteIntoLocal(
        profileKey: String,
        watchlist: List<MediaItem>,
        favorites: List<MediaItem>,
        history: List<MediaItem>,
    ): Int {
        val now = System.currentTimeMillis()
        val combined = linkedMapOf<String, Pair<MediaItem, Pair<Boolean, Boolean>>>()
        watchlist.forEach { item ->
            combined[item.id] = item to (true to false)
        }
        favorites.forEach { item ->
            val prev = combined[item.id]?.second ?: (false to false)
            combined[item.id] = item to (prev.first to true)
        }
        combined.values.forEach { (item, flags) ->
            libraryRepository.upsertCloudLibraryItem(
                profileKey = profileKey,
                item = LibraryItemEntity(
                    subjectId = item.id,
                    detailPath = item.detailPath.ifBlank { item.id },
                    title = item.title,
                    posterUrl = item.posterUrl,
                    backdropUrl = item.backdropUrl,
                    releaseYear = item.releaseYear,
                    rating = item.rating,
                    categoryValue = item.category.subjectTypeValue,
                    genresCsv = item.genres.joinToString(","),
                    inWatchlist = flags.first,
                    isFavorite = flags.second,
                    addedAtMs = now,
                    profileId = profileKey,
                ),
            )
        }
        history.forEachIndexed { idx, item ->
            val isSeries = item.category != MediaCategory.MOVIE
            val season = if (isSeries) 1 else 0
            val ep = if (isSeries) 1 else 0
            libraryRepository.upsertCloudProgress(
                profileKey = profileKey,
                progress = WatchProgressEntity(
                    key = "${item.id}:$season:$ep",
                    subjectId = item.id,
                    detailPath = item.detailPath.ifBlank { item.id },
                    title = item.title,
                    posterUrl = item.posterUrl,
                    backdropUrl = item.backdropUrl,
                    categoryValue = item.category.subjectTypeValue,
                    season = season,
                    episode = ep,
                    positionMs = 0L,
                    durationMs = (item.durationSeconds.toLong().coerceAtLeast(1L)) * 1000L,
                    lastWatchedAtMs = now - (idx * 1000L),
                    completed = true,
                    profileId = profileKey,
                ),
            )
        }
        return combined.size + history.size
    }

    private fun buildBatchMediaPayload(items: List<LibraryItemEntity>, includeFlatImdb: Boolean): JsonObject? {
        val movies = mutableListOf<String>()
        val shows = mutableListOf<String>()
        items.forEach { item ->
            val imdb = extractImdbId(item.subjectId, item.detailPath) ?: return@forEach
            if (MediaCategory.fromSubjectType(item.categoryValue) == MediaCategory.MOVIE) movies.add(imdb) else shows.add(imdb)
        }
        if (movies.isEmpty() && shows.isEmpty()) return null
        return buildJsonObject {
            if (movies.isNotEmpty()) {
                putJsonArray("movies") {
                    movies.distinct().forEach { imdb ->
                        addJsonObject {
                            putJsonObject("ids") { put("imdb", imdb) }
                            if (includeFlatImdb) put("imdb", imdb)
                        }
                    }
                }
            }
            if (shows.isNotEmpty()) {
                putJsonArray("shows") {
                    shows.distinct().forEach { imdb ->
                        addJsonObject {
                            putJsonObject("ids") { put("imdb", imdb) }
                            if (includeFlatImdb) put("imdb", imdb)
                        }
                    }
                }
            }
        }
    }

    private fun buildSimklListPayload(items: List<LibraryItemEntity>, toStatus: String): JsonObject? {
        val movies = mutableListOf<String>()
        val shows = mutableListOf<String>()
        val anime = mutableListOf<String>()
        items.forEach { item ->
            val imdb = extractImdbId(item.subjectId, item.detailPath) ?: return@forEach
            when (MediaCategory.fromSubjectType(item.categoryValue)) {
                MediaCategory.ANIME -> anime.add(imdb)
                MediaCategory.TV_SERIES -> shows.add(imdb)
                else -> movies.add(imdb)
            }
        }
        if (movies.isEmpty() && shows.isEmpty() && anime.isEmpty()) return null
        return buildJsonObject {
            if (movies.isNotEmpty()) {
                putJsonArray("movies") {
                    movies.distinct().forEach { imdb ->
                        addJsonObject {
                            put("to", toStatus)
                            putJsonObject("ids") { put("imdb", imdb) }
                        }
                    }
                }
            }
            if (shows.isNotEmpty()) {
                putJsonArray("shows") {
                    shows.distinct().forEach { imdb ->
                        addJsonObject {
                            put("to", toStatus)
                            putJsonObject("ids") { put("imdb", imdb) }
                        }
                    }
                }
            }
            if (anime.isNotEmpty()) {
                putJsonArray("anime") {
                    anime.distinct().forEach { imdb ->
                        addJsonObject {
                            put("to", toStatus)
                            putJsonObject("ids") { put("imdb", imdb) }
                        }
                    }
                }
            }
        }
    }

    private fun postTrakt(url: String, body: JsonObject, token: String, clientId: String): Boolean {
        val req = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("Authorization", "Bearer $token")
            .header("trakt-api-version", "2")
            .header("trakt-api-key", clientId)
            .build()
        return runCatching {
            okHttpClient.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    private suspend fun postMdblist(url: String, body: JsonObject): Boolean {
        val req = mdblistAuthRepository.buildAuthorizedPostRequest(url, body.toString()) ?: return false
        return runCatching {
            okHttpClient.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    private fun postSimkl(url: String, body: JsonObject, clientId: String, token: String): Boolean {
        val req = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("Content-Type", "application/json")
            .header("Authorization", "Bearer $token")
            .header("simkl-api-key", clientId)
            .build()
        return runCatching {
            okHttpClient.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    companion object {
        private const val TAG = "TrackerFullSyncManager"
        const val KEY_TRAKT = "trakt"
        const val KEY_MDBLIST = "mdblist"
        const val KEY_SIMKL = "simkl"
    }
}
