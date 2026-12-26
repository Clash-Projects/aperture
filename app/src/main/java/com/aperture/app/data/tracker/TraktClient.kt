package com.aperture.app.data.tracker

import com.aperture.app.BuildConfig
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
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Pure HTTPS REST client for Trakt.tv home discovery, personal watchlist,
 * recently watched history, favorites, search, and full metadata.
 * Preserves IMDb IDs (`tt...`) so Aperture's installed addons can stream any title.
 */
@Singleton
class TraktClient @Inject constructor(
    private val authRepository: TraktAuthRepository,
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val appLogger: AppLogger,
) {
    private val detailCache = ConcurrentHashMap<String, MediaItem>()

    @Volatile
    private var cachedHomeFeed: Pair<Long, Pair<List<MediaItem>, List<HomeSection>>>? = null

    @Volatile
    private var rateLimitedUntilMs: Long = 0L

    suspend fun fetchHomeFeed(forceRefresh: Boolean = false): Result<Pair<List<MediaItem>, List<HomeSection>>> = coroutineScope {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            cachedHomeFeed?.let { (ts, data) ->
                if (now - ts < HOME_CACHE_TTL_MS) return@coroutineScope Result.success(data)
            }
        }
        val token = authRepository.validAccessToken()
        val sections = mutableListOf<HomeSection>()

        val personalJobs = if (!token.isNullOrBlank()) {
            listOf(
                async {
                    val items = fetchCurrentlyWatching(token).getOrDefault(emptyList())
                    if (items.isNotEmpty()) HomeSection(title = "Currently Watching", items = items) else null
                },
                async {
                    val items = fetchWatchlist(token).getOrDefault(emptyList())
                    if (items.isNotEmpty()) HomeSection(title = "Watch Later · Watchlist", items = items) else null
                },
                async {
                    val items = fetchFavorites(token).getOrDefault(emptyList())
                    if (items.isNotEmpty()) HomeSection(title = "Liked · Favorites", items = items) else null
                },
                async {
                    val items = fetchRecentlyWatched(token).getOrDefault(emptyList())
                    if (items.isNotEmpty()) HomeSection(title = "Watch History", items = items) else null
                },
                async {
                    val items = fetchCollection(token).getOrDefault(emptyList())
                    if (items.isNotEmpty()) HomeSection(title = "Saved · Collection", items = items) else null
                },
                async {
                    val items = fetchRatings(token).getOrDefault(emptyList())
                    if (items.isNotEmpty()) HomeSection(title = "Rated", items = items) else null
                },
                async {
                    val items = fetchRecommendations(token).getOrDefault(emptyList())
                    if (items.isNotEmpty()) HomeSection(title = "Recommended For You", items = items) else null
                },
            )
        } else {
            emptyList()
        }

        val customListSections = if (!token.isNullOrBlank()) {
            fetchCustomListSections(token)
        } else {
            emptyList()
        }

        val publicJobs = listOf(
            async {
                val items = fetchMediaArray("$API_BASE/movies/trending?limit=24&extended=full,images", token).getOrDefault(emptyList())
                if (items.isNotEmpty()) HomeSection(title = "Trending Movies", items = items) else null
            },
            async {
                val items = fetchMediaArray("$API_BASE/shows/trending?limit=24&extended=full,images", token).getOrDefault(emptyList())
                if (items.isNotEmpty()) HomeSection(title = "Trending Shows", items = items) else null
            },
            async {
                val items = fetchMediaArray("$API_BASE/movies/popular?limit=24&extended=full,images", token).getOrDefault(emptyList())
                if (items.isNotEmpty()) HomeSection(title = "Popular Movies", items = items) else null
            },
            async {
                val items = fetchMediaArray("$API_BASE/shows/popular?limit=24&extended=full,images", token).getOrDefault(emptyList())
                if (items.isNotEmpty()) HomeSection(title = "Popular Shows", items = items) else null
            },
            async {
                val items = fetchMediaArray("$API_BASE/movies/anticipated?limit=20&extended=full,images", token).getOrDefault(emptyList())
                if (items.isNotEmpty()) HomeSection(title = "Anticipated Movies", items = items) else null
            },
            async {
                val items = fetchMediaArray("$API_BASE/shows/anticipated?limit=20&extended=full,images", token).getOrDefault(emptyList())
                if (items.isNotEmpty()) HomeSection(title = "Anticipated Shows", items = items) else null
            },
        )

        sections.addAll(personalJobs.awaitAll().filterNotNull())
        sections.addAll(customListSections)
        sections.addAll(publicJobs.awaitAll().filterNotNull())

        if (sections.isEmpty()) {
            return@coroutineScope Result.failure(
                IllegalStateException("Unable to load Trakt feed. Check your connection or sign in under Settings → Trakt.tv."),
            )
        }

        val banners = sections
            .flatMap { it.items }
            .distinctBy { it.id }
            .filter { it.backdropUrl.isNotBlank() || it.posterUrl.isNotBlank() }
            .take(8)
            .ifEmpty { sections.flatMap { it.items }.distinctBy { it.id }.take(6) }

        val payload = banners to sections
        cachedHomeFeed = System.currentTimeMillis() to payload
        Result.success(payload)
    }

    suspend fun fetchWatchlist(token: String? = null): Result<List<MediaItem>> = coroutineScope {
        val effToken = token ?: authRepository.validAccessToken()
            ?: return@coroutineScope Result.failure(IllegalStateException("Not signed in to Trakt."))
        val movies = async { fetchMediaArray("$API_BASE/sync/watchlist/movies?extended=full,images", effToken).getOrDefault(emptyList()) }
        val shows = async { fetchMediaArray("$API_BASE/sync/watchlist/shows?extended=full,images", effToken).getOrDefault(emptyList()) }
        Result.success((movies.await() + shows.await()).distinctBy { it.id })
    }

    suspend fun fetchRecentlyWatched(token: String? = null): Result<List<MediaItem>> {
        val effToken = token ?: authRepository.validAccessToken()
            ?: return Result.failure(IllegalStateException("Not signed in to Trakt."))
        return fetchMediaArray("$API_BASE/sync/history?limit=30&extended=full,images", effToken)
    }

    suspend fun fetchFavorites(token: String? = null): Result<List<MediaItem>> {
        val effToken = token ?: authRepository.validAccessToken()
            ?: return Result.failure(IllegalStateException("Not signed in to Trakt."))
        return fetchMediaArray("$API_BASE/sync/favorites?limit=30&extended=full,images", effToken)
    }

    suspend fun fetchCollection(token: String? = null): Result<List<MediaItem>> = coroutineScope {
        val effToken = token ?: authRepository.validAccessToken()
            ?: return@coroutineScope Result.failure(IllegalStateException("Not signed in to Trakt."))
        val movies = async { fetchMediaArray("$API_BASE/sync/collection/movies?extended=full,images", effToken).getOrDefault(emptyList()) }
        val shows = async { fetchMediaArray("$API_BASE/sync/collection/shows?extended=full,images", effToken).getOrDefault(emptyList()) }
        Result.success((movies.await() + shows.await()).distinctBy { it.id })
    }

    suspend fun fetchRatings(token: String? = null): Result<List<MediaItem>> {
        val effToken = token ?: authRepository.validAccessToken()
            ?: return Result.failure(IllegalStateException("Not signed in to Trakt."))
        return fetchMediaArray("$API_BASE/sync/ratings?limit=30&extended=full,images", effToken)
    }

    suspend fun fetchCurrentlyWatching(token: String? = null): Result<List<MediaItem>> = coroutineScope {
        val effToken = token ?: authRepository.validAccessToken()
            ?: return@coroutineScope Result.failure(IllegalStateException("Not signed in to Trakt."))
        val playback = async { fetchMediaArray("$API_BASE/sync/playback?extended=full,images", effToken).getOrDefault(emptyList()) }
        val watchedShows = async { fetchMediaArray("$API_BASE/sync/watched/shows?extended=full,images", effToken).getOrDefault(emptyList()) }
        Result.success((playback.await() + watchedShows.await()).distinctBy { it.id }.take(30))
    }

    suspend fun fetchRecommendations(token: String? = null): Result<List<MediaItem>> = coroutineScope {
        val effToken = token ?: authRepository.validAccessToken()
            ?: return@coroutineScope Result.failure(IllegalStateException("Not signed in to Trakt."))
        val movies = async { fetchMediaArray("$API_BASE/recommendations/movies?limit=15&extended=full,images", effToken).getOrDefault(emptyList()) }
        val shows = async { fetchMediaArray("$API_BASE/recommendations/shows?limit=15&extended=full,images", effToken).getOrDefault(emptyList()) }
        Result.success((movies.await() + shows.await()).distinctBy { it.id })
    }

    private suspend fun fetchCustomListSections(token: String): List<HomeSection> = withContext(Dispatchers.IO) {
        val req = buildRequest("$API_BASE/users/me/lists", token) ?: return@withContext emptyList()
        val lists = runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList<Pair<String, String>>()
                val arr = json.parseToJsonElement(resp.body?.string().orEmpty()) as? JsonArray ?: return@use emptyList()
                arr.mapNotNull { elem ->
                    val obj = elem as? JsonObject ?: return@mapNotNull null
                    val name = obj.strVal("name").ifBlank { return@mapNotNull null }
                    val slug = (obj["ids"] as? JsonObject)?.strVal("slug").orEmpty().ifBlank { return@mapNotNull null }
                    name to slug
                }.take(8)
            }
        }.getOrDefault(emptyList())
        coroutineScope {
            lists.map { (name, slug) ->
                async {
                    val items = fetchMediaArray("$API_BASE/users/me/lists/$slug/items?extended=full,images", token).getOrDefault(emptyList())
                    if (items.isNotEmpty()) HomeSection(title = name, items = items) else null
                }
            }.awaitAll().filterNotNull()
        }
    }

    suspend fun search(query: String): Result<List<MediaItem>> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return Result.success(emptyList())
        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
        val token = authRepository.validAccessToken()
        return fetchMediaArray("$API_BASE/search/movie,show?query=$encoded&limit=30&extended=full,images", token)
    }

    suspend fun fetchMediaDetail(base: MediaItem): Result<MediaItem> = withContext(Dispatchers.IO) {
        val imdbId = base.detailPath.takeIf { it.startsWith("tt") }
            ?: base.id.takeIf { it.startsWith("tt") }
            ?: return@withContext Result.success(base)
        detailCache[imdbId]?.let { return@withContext Result.success(it) }
        val token = authRepository.validAccessToken()
        val path = if (base.category == MediaCategory.TV_SERIES) "shows" else "movies"
        val req = buildRequest("$API_BASE/$path/$imdbId?extended=full,images", token)
            ?: return@withContext Result.success(base)
        runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HTTP ${resp.code}: ${raw.take(120)}")
                val obj = json.parseToJsonElement(raw) as? JsonObject ?: return@use base
                val category = if (path == "shows") MediaCategory.TV_SERIES else MediaCategory.MOVIE
                val parsed = parseMediaObject(obj, category, fallback = base) ?: base
                detailCache[imdbId] = parsed
                parsed
            }
        }.onFailure { err ->
            appLogger.w(TAG, "Trakt detail fetch failed ($imdbId): ${err.message}")
        }
    }

    private suspend fun fetchMediaArray(url: String, token: String?): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (now < rateLimitedUntilMs) {
            val waitSec = ((rateLimitedUntilMs - now) / 1000L).coerceAtLeast(1L)
            return@withContext Result.failure(IllegalStateException("Trakt rate limit reached. Try again in ${waitSec}s."))
        }
        val req = buildRequest(url, token)
            ?: return@withContext Result.failure(IllegalStateException("Trakt Client ID is not configured in this build."))
        runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                if (resp.code == 429) {
                    val retrySec = resp.header("Retry-After")?.toLongOrNull()?.coerceIn(1L, 300L) ?: 30L
                    rateLimitedUntilMs = System.currentTimeMillis() + retrySec * 1000L
                    error("Trakt rate limit reached (HTTP 429). Retry in ${retrySec}s.")
                }
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HTTP ${resp.code}: ${raw.take(120)}")
                val arr = json.parseToJsonElement(raw) as? JsonArray ?: JsonArray(emptyList())
                arr.mapNotNull { elem ->
                    val obj = elem as? JsonObject ?: return@mapNotNull null
                    unwrapAndParse(obj, defaultCategory = if (url.contains("/shows")) MediaCategory.TV_SERIES else MediaCategory.MOVIE)
                }.distinctBy { it.id }
            }
        }.onFailure { err ->
            appLogger.w(TAG, "Trakt fetch failed ($url): ${err.message}")
        }
    }

    private fun buildRequest(url: String, token: String?): Request? {
        val clientId = BuildConfig.TRAKT_CLIENT_ID.trim()
        if (clientId.isBlank()) return null
        return Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", "Aperture/${BuildConfig.VERSION_NAME}")
            .header("trakt-api-version", "2")
            .header("trakt-api-key", clientId)
            .apply {
                if (!token.isNullOrBlank()) {
                    header("Authorization", "Bearer $token")
                }
            }
            .build()
    }

    private fun unwrapAndParse(entry: JsonObject, defaultCategory: MediaCategory): MediaItem? {
        val movieObj = entry["movie"] as? JsonObject
        val showObj = entry["show"] as? JsonObject
        val typeStr = entry.strVal("type").lowercase()
        val (target, category) = when {
            showObj != null -> showObj to MediaCategory.TV_SERIES
            movieObj != null -> movieObj to MediaCategory.MOVIE
            typeStr == "show" || typeStr == "episode" || typeStr == "season" -> entry to MediaCategory.TV_SERIES
            typeStr == "movie" -> entry to MediaCategory.MOVIE
            else -> entry to defaultCategory
        }
        return parseMediaObject(target, category, fallback = null)
    }

    private fun parseMediaObject(obj: JsonObject, category: MediaCategory, fallback: MediaItem?): MediaItem? {
        val title = obj.strVal("title").ifBlank { fallback?.title.orEmpty() }.ifBlank { return null }
        val ids = obj["ids"] as? JsonObject
        val imdbId = ids?.strVal("imdb").orEmpty()
            .ifBlank { fallback?.detailPath?.takeIf { it.startsWith("tt") }.orEmpty() }
        val tmdbId = ids?.strVal("tmdb").orEmpty()
        val traktId = ids?.strVal("trakt").orEmpty()
        val id = imdbId.ifBlank {
            when {
                tmdbId.isNotBlank() -> "tmdb:$tmdbId"
                traktId.isNotBlank() -> "trakt:$traktId"
                else -> fallback?.id.orEmpty()
            }
        }.ifBlank { return null }

        val year = obj.intVal("year")?.toString()
            ?: fallback?.releaseYear.orEmpty()
        val overview = obj.strVal("overview").ifBlank { fallback?.description.orEmpty() }
        val rating = (obj["rating"] as? JsonPrimitive)?.doubleOrNull
            ?.takeIf { it > 0.0 }
            ?.let { String.format("%.1f", it) }
            .orEmpty()
            .ifBlank { fallback?.rating.orEmpty() }
        val runtime = obj.intVal("runtime") ?: 0
        val certification = obj.strVal("certification").ifBlank { fallback?.contentRating.orEmpty() }
        val genres = (obj["genres"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { s -> s.isNotBlank() } }
            ?.map { it.replaceFirstChar { c -> c.uppercase() } }
            .orEmpty()
            .ifEmpty { fallback?.genres.orEmpty() }

        val images = obj["images"] as? JsonObject
        val poster = extractImageUrl(images, "poster").ifBlank { fallback?.posterUrl.orEmpty() }
        val backdrop = extractImageUrl(images, "fanart")
            .ifBlank { extractImageUrl(images, "banner") }
            .ifBlank { extractImageUrl(images, "thumb") }
            .ifBlank { fallback?.backdropUrl.orEmpty() }
            .ifBlank { poster }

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
            contentRating = certification,
            cornerBadge = if (category == MediaCategory.TV_SERIES) "TV" else "",
        )
    }

    private fun extractImageUrl(images: JsonObject?, key: String): String {
        val raw = when (val elem: JsonElement? = images?.get(key)) {
            is JsonArray -> (elem.firstOrNull() as? JsonPrimitive)?.contentOrNull.orEmpty()
            is JsonObject -> elem.strVal("full").ifBlank { elem.strVal("medium") }.ifBlank { elem.strVal("thumb") }
            is JsonPrimitive -> elem.contentOrNull.orEmpty()
            else -> ""
        }.trim()
        return when {
            raw.isBlank() -> ""
            raw.startsWith("https://") || raw.startsWith("http://") -> raw
            raw.startsWith("//") -> "https:$raw"
            else -> "https://$raw"
        }
    }

    private fun JsonObject.strVal(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

    private fun JsonObject.intVal(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull
            ?: (this[key] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()

    companion object {
        private const val TAG = "TraktClient"
        private const val HOME_CACHE_TTL_MS = 5 * 60_000L
        const val API_BASE = "https://api.trakt.tv"
    }
}
