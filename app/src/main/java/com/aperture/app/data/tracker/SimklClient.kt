package com.aperture.app.data.tracker

import com.aperture.app.data.logging.AppLogger
import com.aperture.app.domain.model.HomeSection
import com.aperture.app.domain.model.MediaCategory
import com.aperture.app.domain.model.MediaItem
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Pure HTTPS REST client for SIMKL Home discovery, watchlist (`plantowatch`),
 * watching/completed history, trending movies/TV/anime, search, and metadata.
 * Preserves IMDb IDs (`tt...`) so Aperture's installed addons can stream any title.
 */
@Singleton
class SimklClient @Inject constructor(
    private val authRepository: SimklAuthRepository,
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val appLogger: AppLogger,
) {
    private val detailCache = ConcurrentHashMap<String, MediaItem>()

    suspend fun fetchHomeFeed(): Result<Pair<List<MediaItem>, List<HomeSection>>> = coroutineScope {
        val clientId = authRepository.currentClientId()
        if (clientId.isBlank()) {
            return@coroutineScope Result.failure(
                IllegalStateException("Enter your SIMKL Client ID under Settings → SIMKL."),
            )
        }
        val token = authRepository.currentAccessToken()
        val sections = mutableListOf<HomeSection>()

        if (token.isNotBlank()) {
            val allItemsDeferred = async { fetchUserAllItems(clientId, token) }
            val userSections = allItemsDeferred.await()
            sections.addAll(userSections)
        }

        val publicJobs = listOf(
            async {
                val items = fetchArray("$API_BASE/movies/trending?extended=overview,genres,metadata&client_id=$clientId", clientId, token, MediaCategory.MOVIE)
                    .getOrDefault(emptyList())
                if (items.isNotEmpty()) HomeSection(title = "Trending Movies", items = items) else null
            },
            async {
                val items = fetchArray("$API_BASE/tv/trending?extended=overview,genres,metadata&client_id=$clientId", clientId, token, MediaCategory.TV_SERIES)
                    .getOrDefault(emptyList())
                if (items.isNotEmpty()) HomeSection(title = "Trending Shows", items = items) else null
            },
            async {
                val items = fetchArray("$API_BASE/anime/trending?extended=overview,genres,metadata&client_id=$clientId", clientId, token, MediaCategory.ANIME)
                    .getOrDefault(emptyList())
                if (items.isNotEmpty()) HomeSection(title = "Trending Anime", items = items) else null
            },
            async {
                val items = fetchArray("$API_BASE/movies/best/all?extended=overview,genres,metadata&client_id=$clientId", clientId, token, MediaCategory.MOVIE)
                    .getOrDefault(emptyList())
                if (items.isNotEmpty()) HomeSection(title = "Best Movies", items = items) else null
            },
            async {
                val items = fetchArray("$API_BASE/tv/best/all?extended=overview,genres,metadata&client_id=$clientId", clientId, token, MediaCategory.TV_SERIES)
                    .getOrDefault(emptyList())
                if (items.isNotEmpty()) HomeSection(title = "Best Shows", items = items) else null
            },
            async {
                val items = fetchArray("$API_BASE/anime/best/all?extended=overview,genres,metadata&client_id=$clientId", clientId, token, MediaCategory.ANIME)
                    .getOrDefault(emptyList())
                if (items.isNotEmpty()) HomeSection(title = "Best Anime", items = items) else null
            },
        )
        if (token.isNotBlank()) {
            val playbackDeferred = async {
                fetchArray("$API_BASE/sync/playback?extended=full", clientId, token, MediaCategory.TV_SERIES)
                    .getOrDefault(emptyList())
            }
            val playback = playbackDeferred.await()
            if (playback.isNotEmpty()) {
                sections.add(0, HomeSection(title = "Continue Watching", items = playback))
            }
        }
        sections.addAll(publicJobs.awaitAll().filterNotNull())

        if (sections.isEmpty()) {
            return@coroutineScope Result.failure(
                IllegalStateException("No SIMKL items loaded. Check your Client ID or connection under Settings → SIMKL."),
            )
        }

        val banners = sections
            .flatMap { it.items }
            .distinctBy { it.id }
            .filter { it.backdropUrl.isNotBlank() || it.posterUrl.isNotBlank() }
            .take(8)
            .ifEmpty { sections.flatMap { it.items }.distinctBy { it.id }.take(6) }

        Result.success(banners to sections)
    }

    private suspend fun fetchUserAllItems(clientId: String, token: String): List<HomeSection> = withContext(Dispatchers.IO) {
        val req = buildRequest("$API_BASE/sync/all-items?extended=full", clientId, token)
        val root = runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    appLogger.w(TAG, "SIMKL all-items failed: HTTP ${resp.code}")
                    return@use null
                }
                json.parseToJsonElement(resp.body?.string().orEmpty()) as? JsonObject
            }
        }.getOrNull() ?: return@withContext emptyList()

        val planToWatch = mutableListOf<MediaItem>()
        val watching = mutableListOf<MediaItem>()
        val completed = mutableListOf<MediaItem>()
        val onHold = mutableListOf<MediaItem>()
        val dropped = mutableListOf<MediaItem>()

        fun process(arr: JsonArray?, defaultCat: MediaCategory) {
            arr?.forEach { elem ->
                val obj = elem as? JsonObject ?: return@forEach
                val status = obj.strVal("status").lowercase()
                val item = unwrapAndParse(obj, defaultCat) ?: return@forEach
                when (status) {
                    "plantowatch" -> planToWatch.add(item)
                    "watching" -> watching.add(item)
                    "completed" -> completed.add(item)
                    "hold" -> onHold.add(item)
                    "dropped" -> dropped.add(item)
                }
            }
        }
        process(root["movies"] as? JsonArray, MediaCategory.MOVIE)
        process(root["shows"] as? JsonArray, MediaCategory.TV_SERIES)
        process(root["anime"] as? JsonArray, MediaCategory.ANIME)

        buildList {
            if (watching.isNotEmpty()) add(HomeSection(title = "Watching", items = watching.distinctBy { it.id }))
            if (planToWatch.isNotEmpty()) add(HomeSection(title = "My Watchlist", items = planToWatch.distinctBy { it.id }))
            if (completed.isNotEmpty()) add(HomeSection(title = "Recently Watched", items = completed.distinctBy { it.id }))
            if (onHold.isNotEmpty()) add(HomeSection(title = "On Hold", items = onHold.distinctBy { it.id }))
            if (dropped.isNotEmpty()) add(HomeSection(title = "Dropped", items = dropped.distinctBy { it.id }))
        }
    }

    suspend fun fetchUserBuckets(): Result<Map<String, List<MediaItem>>> = withContext(Dispatchers.IO) {
        val clientId = authRepository.currentClientId()
        val token = authRepository.currentAccessToken()
        if (clientId.isBlank() || token.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Not signed in to SIMKL."))
        }
        val sections = fetchUserAllItems(clientId, token)
        Result.success(sections.associate { it.title to it.items })
    }

    suspend fun search(query: String): Result<List<MediaItem>> = coroutineScope {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@coroutineScope Result.success(emptyList())
        val clientId = authRepository.currentClientId()
        if (clientId.isBlank()) {
            return@coroutineScope Result.failure(IllegalStateException("Enter your SIMKL Client ID under Settings → SIMKL."))
        }
        val token = authRepository.currentAccessToken()
        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
        val movies = async { fetchArray("$API_BASE/search/movie?q=$encoded&limit=20&extended=full&client_id=$clientId", clientId, token, MediaCategory.MOVIE).getOrDefault(emptyList()) }
        val shows = async { fetchArray("$API_BASE/search/tv?q=$encoded&limit=20&extended=full&client_id=$clientId", clientId, token, MediaCategory.TV_SERIES).getOrDefault(emptyList()) }
        val anime = async { fetchArray("$API_BASE/search/anime?q=$encoded&limit=20&extended=full&client_id=$clientId", clientId, token, MediaCategory.ANIME).getOrDefault(emptyList()) }
        Result.success((movies.await() + shows.await() + anime.await()).distinctBy { it.id })
    }

    suspend fun fetchMediaDetail(base: MediaItem): Result<MediaItem> = withContext(Dispatchers.IO) {
        val lookupId = base.detailPath.takeIf { it.startsWith("tt") }
            ?: base.id.removePrefix("simkl:").takeIf { base.id.startsWith("simkl:") }
            ?: base.id.takeIf { it.startsWith("tt") }
            ?: return@withContext Result.success(base)
        detailCache[lookupId]?.let { return@withContext Result.success(it) }
        val clientId = authRepository.currentClientId()
        if (clientId.isBlank()) return@withContext Result.success(base)
        val token = authRepository.currentAccessToken()
        val path = when (base.category) {
            MediaCategory.TV_SERIES -> "tv"
            MediaCategory.ANIME -> "anime"
            else -> "movies"
        }
        val req = buildRequest("$API_BASE/$path/$lookupId?extended=full&client_id=$clientId", clientId, token)
        runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HTTP ${resp.code}: ${raw.take(120)}")
                val obj = json.parseToJsonElement(raw) as? JsonObject ?: return@use base
                val parsed = parseMediaObject(obj, base.category, fallback = base) ?: base
                detailCache[lookupId] = parsed
                parsed
            }
        }.onFailure { err ->
            appLogger.w(TAG, "SIMKL detail fetch failed ($lookupId): ${err.message}")
        }
    }

    private suspend fun fetchArray(
        url: String,
        clientId: String,
        token: String,
        defaultCategory: MediaCategory,
    ): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        val req = buildRequest(url, clientId, token)
        runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HTTP ${resp.code}: ${raw.take(120)}")
                val arr = json.parseToJsonElement(raw) as? JsonArray ?: JsonArray(emptyList())
                arr.mapNotNull { elem ->
                    val obj = elem as? JsonObject ?: return@mapNotNull null
                    unwrapAndParse(obj, defaultCategory)
                }.distinctBy { it.id }
            }
        }.onFailure { err ->
            appLogger.w(TAG, "SIMKL fetch failed ($url): ${err.message}")
        }
    }

    private fun buildRequest(url: String, clientId: String, token: String): Request =
        Request.Builder()
            .url(url)
            .get()
            .header("simkl-api-key", clientId)
            .apply {
                if (token.isNotBlank()) header("Authorization", "Bearer $token")
            }
            .build()

    private fun unwrapAndParse(entry: JsonObject, defaultCategory: MediaCategory): MediaItem? {
        val showObj = entry["show"] as? JsonObject
        val movieObj = entry["movie"] as? JsonObject
        val animeObj = entry["anime"] as? JsonObject
        val (target, category) = when {
            animeObj != null -> animeObj to MediaCategory.ANIME
            showObj != null -> showObj to (if (defaultCategory == MediaCategory.ANIME) MediaCategory.ANIME else MediaCategory.TV_SERIES)
            movieObj != null -> movieObj to MediaCategory.MOVIE
            else -> entry to defaultCategory
        }
        return parseMediaObject(target, category, fallback = null)
    }

    private fun parseMediaObject(obj: JsonObject, category: MediaCategory, fallback: MediaItem?): MediaItem? {
        val title = obj.strVal("title").ifBlank { fallback?.title.orEmpty() }.ifBlank { return null }
        val ids = obj["ids"] as? JsonObject
        val imdbId = ids?.strVal("imdb").orEmpty()
            .ifBlank { fallback?.detailPath?.takeIf { it.startsWith("tt") }.orEmpty() }
        val simklId = ids?.strVal("simkl_id").orEmpty().ifBlank { ids?.strVal("simkl").orEmpty() }
        val id = imdbId.ifBlank {
            if (simklId.isNotBlank()) "simkl:$simklId" else fallback?.id.orEmpty()
        }.ifBlank { return null }

        val year = obj.strVal("year").ifBlank { fallback?.releaseYear.orEmpty() }.take(4)
        val overview = obj.strVal("overview").ifBlank { fallback?.description.orEmpty() }
        val ratingsObj = obj["ratings"] as? JsonObject
        val rating = ((ratingsObj?.get("simkl") as? JsonObject)?.get("rating") as? JsonPrimitive)?.doubleOrNull
            ?.takeIf { it > 0.0 }
            ?.let { String.format("%.1f", it) }
            .orEmpty()
            .ifBlank {
                ((ratingsObj?.get("imdb") as? JsonObject)?.get("rating") as? JsonPrimitive)?.doubleOrNull
                    ?.takeIf { it > 0.0 }
                    ?.let { String.format("%.1f", it) }
                    .orEmpty()
            }
            .ifBlank { fallback?.rating.orEmpty() }
        val runtime = obj.intVal("runtime") ?: 0
        val genres = (obj["genres"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { s -> s.isNotBlank() } }
            .orEmpty()
            .ifEmpty { fallback?.genres.orEmpty() }

        val rawPoster = obj.strVal("poster")
        val rawFanart = obj.strVal("fanart")
        val poster = when {
            rawPoster.startsWith("http") -> rawPoster
            rawPoster.isNotBlank() -> "https://simkl.in/posters/${rawPoster}_m.jpg"
            else -> fallback?.posterUrl.orEmpty()
        }
        val backdrop = when {
            rawFanart.startsWith("http") -> rawFanart
            rawFanart.isNotBlank() -> "https://simkl.in/fanart/${rawFanart}_medium.jpg"
            else -> fallback?.backdropUrl.orEmpty().ifBlank { poster }
        }

        return MediaItem(
            id = id,
            detailPath = imdbId.ifBlank { id },
            title = title,
            posterUrl = poster,
            backdropUrl = backdrop,
            releaseYear = year,
            rating = rating,
            genres = genres,
            category = category,
            description = overview,
            durationSeconds = if (runtime > 0) runtime * 60 else (fallback?.durationSeconds ?: 0),
            contentRating = obj.strVal("certification").ifBlank { fallback?.contentRating.orEmpty() },
            cornerBadge = when (category) {
                MediaCategory.TV_SERIES -> "TV"
                MediaCategory.ANIME -> "ANIME"
                else -> ""
            },
        )
    }

    private fun JsonObject.strVal(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

    private fun JsonObject.intVal(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull
            ?: (this[key] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()

    companion object {
        private const val TAG = "SimklClient"
        const val API_BASE = "https://api.simkl.com"
    }
}
