package com.aperture.app.data.tracker

import com.aperture.app.data.logging.AppLogger
import com.aperture.app.domain.model.HomeSection
import com.aperture.app.domain.model.MediaCategory
import com.aperture.app.domain.model.MediaItem
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import okhttp3.OkHttpClient
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class MdblistListSummary(
    val id: Long,
    val name: String,
    val slug: String = "",
    val itemCount: Int = 0,
    val likes: Int = 0,
    val isDynamic: Boolean = false,
)

/**
 * Pure HTTPS REST client for MDBList user watchlists, custom lists, top lists, and search.
 * Converts movies and TV series into [MediaItem]s with IMDb IDs (`tt...`) preserved so
 * Aperture's installed addons can resolve and stream them seamlessly.
 */
@Singleton
class MdblistClient @Inject constructor(
    private val authRepository: MdblistAuthRepository,
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val appLogger: AppLogger,
) {
    private val detailCache = ConcurrentHashMap<String, MediaItem>()

    suspend fun fetchHomeFeed(): Result<Pair<List<MediaItem>, List<HomeSection>>> = coroutineScope {
        val sections = mutableListOf<HomeSection>()
        val watchingDeferred = async { fetchCurrentlyWatching().getOrDefault(emptyList()) }
        val watchlistDeferred = async { fetchWatchlist().getOrDefault(emptyList()) }
        val historyDeferred = async { fetchRecentlyWatched().getOrDefault(emptyList()) }
        val collectionDeferred = async { fetchCollection().getOrDefault(emptyList()) }
        val ratingsDeferred = async { fetchRatings().getOrDefault(emptyList()) }
        val userListsDeferred = async { fetchUserLists().getOrDefault(emptyList()) }
        val likedListsDeferred = async { fetchLikedLists().getOrDefault(emptyList()) }
        val topListsDeferred = async { fetchTopLists().getOrDefault(emptyList()) }

        val watching = watchingDeferred.await()
        if (watching.isNotEmpty()) {
            sections.add(HomeSection(title = "Currently Watching", items = watching))
        }
        val watchlist = watchlistDeferred.await()
        if (watchlist.isNotEmpty()) {
            sections.add(HomeSection(title = "Watch Later · Watchlist", items = watchlist))
        }
        val collection = collectionDeferred.await()
        if (collection.isNotEmpty()) {
            sections.add(HomeSection(title = "Saved & Liked · Collection", items = collection))
        }
        val history = historyDeferred.await()
        if (history.isNotEmpty()) {
            sections.add(HomeSection(title = "Watch History", items = history))
        }
        val ratings = ratingsDeferred.await()
        if (ratings.isNotEmpty()) {
            sections.add(HomeSection(title = "Rated", items = ratings))
        }

        val userLists = userListsDeferred.await().take(12)
        val likedLists = likedListsDeferred.await().take(6)
        val topLists = topListsDeferred.await().take(6)

        val userSections = userLists.map { list ->
            async {
                val items = fetchListItems(list.id).getOrDefault(emptyList())
                if (items.isNotEmpty()) HomeSection(title = list.name, items = items) else null
            }
        }.awaitAll().filterNotNull()
        sections.addAll(userSections)

        val seenListIds = userLists.mapTo(HashSet()) { it.id }
        val likedSections = likedLists
            .filter { it.id !in seenListIds }
            .map { list ->
                seenListIds.add(list.id)
                async {
                    val items = fetchListItems(list.id).getOrDefault(emptyList())
                    if (items.isNotEmpty()) HomeSection(title = "♥ ${list.name}", items = items) else null
                }
            }.awaitAll().filterNotNull()
        sections.addAll(likedSections)

        val topSections = topLists
            .filter { it.id !in seenListIds }
            .map { list ->
                async {
                    val items = fetchListItems(list.id).getOrDefault(emptyList())
                    if (items.isNotEmpty()) HomeSection(title = list.name, items = items) else null
                }
            }.awaitAll().filterNotNull()
        sections.addAll(topSections)

        if (sections.isEmpty()) {
            return@coroutineScope Result.failure(
                IllegalStateException("No MDBList lists or watchlist items found. Sign in under Settings → MDBList or add titles to your watchlist."),
            )
        }

        // Enrich hero banners & top cards via MDBList metadata endpoints so the top poster & banner always render crisp artwork.
        val enrichSem = Semaphore(4)
        val bannerCandidates = sections
            .flatMap { it.items }
            .distinctBy { it.id }
            .take(8)
        val enrichedTop = bannerCandidates.map { candidate ->
            async {
                if (candidate.backdropUrl.isNotBlank() && candidate.posterUrl.isNotBlank() && candidate.description.isNotBlank()) {
                    candidate
                } else {
                    enrichSem.withPermit {
                        fetchMediaDetail(candidate).getOrDefault(candidate)
                    }
                }
            }
        }.awaitAll()

        // Also enrich up to 16 additional items missing poster artwork so home rows don't look blank.
        val alreadyEnrichedIds = enrichedTop.mapTo(HashSet()) { it.id }
        val missingPosterCandidates = sections
            .flatMap { it.items }
            .distinctBy { it.id }
            .filter { it.id !in alreadyEnrichedIds && it.posterUrl.isBlank() }
            .take(16)
        val enrichedExtra = if (missingPosterCandidates.isNotEmpty()) {
            missingPosterCandidates.map { candidate ->
                async {
                    enrichSem.withPermit {
                        fetchMediaDetail(candidate).getOrDefault(candidate)
                    }
                }
            }.awaitAll()
        } else {
            emptyList()
        }

        // Prefer items with actual artwork for the hero carousel; keep raw candidates if none returned images.
        val banners = enrichedTop
            .filter { it.backdropUrl.isNotBlank() || it.posterUrl.isNotBlank() }
            .ifEmpty { enrichedTop.take(5) }

        // Backfill enriched artwork & metadata back into all section cards.
        val enrichedById = (enrichedTop + enrichedExtra).associateBy { it.id }
        val finalSections = sections.map { sec ->
            sec.copy(
                items = sec.items.map { item -> enrichedById[item.id] ?: item },
            )
        }
        Result.success(banners to finalSections)
    }

    suspend fun fetchMediaDetail(base: MediaItem): Result<MediaItem> = withContext(Dispatchers.IO) {
        val imdbId = base.detailPath.takeIf { it.startsWith("tt") }
            ?: base.id.takeIf { it.startsWith("tt") }
        val tmdbId = base.id.removePrefix("tmdb:").takeIf { base.id.startsWith("tmdb:") && it.isNotBlank() }
        val cacheKey = imdbId ?: tmdbId?.let { "tmdb:$it" } ?: return@withContext Result.success(base)
        detailCache[cacheKey]?.let { cached ->
            return@withContext Result.success(cached)
        }
        val mediaTypePath = if (base.category == MediaCategory.TV_SERIES) "show" else "movie"
        val candidateUrls = buildList {
            if (imdbId != null) {
                add("${MdblistAuthRepository.API_BASE}/imdb/$mediaTypePath/$imdbId")
                add("${MdblistAuthRepository.API_BASE}/?i=$imdbId&append_to_response=poster,backdrop,description,genre,ratings")
            } else if (tmdbId != null) {
                add("${MdblistAuthRepository.API_BASE}/tmdb/$mediaTypePath/$tmdbId")
            }
        }
        var lastError: Throwable? = null
        for (url in candidateUrls) {
            val req = authRepository.buildAuthorizedRequest(url)
                ?: return@withContext Result.success(base)
            val attempt = runCatching {
                okHttpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error("HTTP ${resp.code}: ${raw.take(120)}")
                    val obj = json.parseToJsonElement(raw) as? JsonObject ?: error("Unexpected JSON shape")
                    val parsed = parseSingleObject(obj, fallback = base) ?: base
                    // Only stop early if we actually got richer artwork/description back.
                    if (parsed.posterUrl.isNotBlank() || parsed.backdropUrl.isNotBlank() || parsed.description.isNotBlank()) {
                        if (detailCache.size > 200) detailCache.clear()
                        detailCache[cacheKey] = parsed
                    }
                    parsed
                }
            }
            if (attempt.isSuccess) {
                val value = attempt.getOrThrow()
                if (value.posterUrl.isNotBlank() || value.backdropUrl.isNotBlank() || url == candidateUrls.last()) {
                    return@withContext Result.success(value)
                }
            } else {
                lastError = attempt.exceptionOrNull()
                appLogger.w(TAG, "MDBList detail fetch failed ($url): ${lastError?.message}")
            }
        }
        if (lastError != null) Result.failure(lastError) else Result.success(base)
    }

    suspend fun fetchWatchlist(): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        val append = "append_to_response=genre,poster,backdrop,description,ratings"
        val movies = fetchMediaList("${MdblistAuthRepository.API_BASE}/watchlist/items/movies?$append").getOrDefault(emptyList())
        val shows = fetchMediaList("${MdblistAuthRepository.API_BASE}/watchlist/items/shows?$append").getOrDefault(emptyList())
        val combined = (movies + shows).distinctBy { it.id }
        if (combined.isEmpty()) {
            val fallback = fetchMediaList("${MdblistAuthRepository.API_BASE}/watchlist/items?$append")
            if (fallback.isSuccess) return@withContext fallback
        }
        Result.success(combined)
    }

    suspend fun fetchCurrentlyWatching(): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        val append = "append_to_response=genre,poster,backdrop,description,ratings&limit=30"
        fetchMediaList("${MdblistAuthRepository.API_BASE}/sync/playback?$append")
    }

    suspend fun fetchLikedLists(): Result<List<MdblistListSummary>> = withContext(Dispatchers.IO) {
        fetchListsArray("${MdblistAuthRepository.API_BASE}/lists/liked")
    }

    suspend fun fetchRecentlyWatched(): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        val append = "append_to_response=genre,poster,backdrop,description,ratings&limit=30"
        fetchMediaList("${MdblistAuthRepository.API_BASE}/sync/history?$append")
    }

    suspend fun fetchCollection(): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        val append = "append_to_response=genre,poster,backdrop,description,ratings&limit=30"
        fetchMediaList("${MdblistAuthRepository.API_BASE}/sync/collection?$append")
    }

    suspend fun fetchRatings(): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        val append = "append_to_response=genre,poster,backdrop,description,ratings&limit=30"
        fetchMediaList("${MdblistAuthRepository.API_BASE}/sync/ratings?$append")
    }

    suspend fun fetchUserLists(): Result<List<MdblistListSummary>> = withContext(Dispatchers.IO) {
        fetchListsArray("${MdblistAuthRepository.API_BASE}/lists/user")
    }

    suspend fun fetchTopLists(): Result<List<MdblistListSummary>> = withContext(Dispatchers.IO) {
        fetchListsArray("${MdblistAuthRepository.API_BASE}/lists/top")
    }

    suspend fun fetchListItems(listId: Long): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        val append = "append_to_response=genre,poster,backdrop,description,ratings&limit=40"
        fetchMediaList("${MdblistAuthRepository.API_BASE}/lists/$listId/items?$append")
    }

    suspend fun search(query: String): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name())
        val append = "append_to_response=genre,poster,backdrop,description,ratings"
        val movies = fetchMediaList("${MdblistAuthRepository.API_BASE}/search/movie?query=$encoded&$append").getOrDefault(emptyList())
        val shows = fetchMediaList("${MdblistAuthRepository.API_BASE}/search/show?query=$encoded&$append").getOrDefault(emptyList())
        Result.success((movies + shows).distinctBy { it.id })
    }

    private suspend fun fetchListsArray(url: String): Result<List<MdblistListSummary>> {
        val req = authRepository.buildAuthorizedRequest(url)
            ?: return Result.failure(IllegalStateException("Not signed in to MDBList."))
        return runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HTTP ${resp.code}: ${raw.take(120)}")
                val root = json.parseToJsonElement(raw)
                val arr = when (root) {
                    is JsonArray -> root
                    is JsonObject -> (root["lists"] ?: root["results"] ?: root["items"]) as? JsonArray ?: JsonArray(emptyList())
                    else -> JsonArray(emptyList())
                }
                arr.mapNotNull { elem ->
                    val obj = elem as? JsonObject ?: return@mapNotNull null
                    val id = obj.longVal("id") ?: return@mapNotNull null
                    val name = obj.strVal("name").ifBlank { return@mapNotNull null }
                    MdblistListSummary(
                        id = id,
                        name = name,
                        slug = obj.strVal("slug"),
                        itemCount = obj.intVal("items") ?: obj.intVal("item_count") ?: 0,
                        likes = obj.intVal("likes") ?: 0,
                        isDynamic = obj.strVal("dynamic").equals("true", true),
                    )
                }
            }
        }.onFailure { err ->
            appLogger.w(TAG, "MDBList list fetch failed ($url): ${err.message}")
        }
    }

    private suspend fun fetchMediaList(url: String): Result<List<MediaItem>> {
        val req = authRepository.buildAuthorizedRequest(url)
            ?: return Result.failure(IllegalStateException("Not signed in to MDBList."))
        return runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HTTP ${resp.code}: ${raw.take(120)}")
                parseMediaItems(json.parseToJsonElement(raw))
            }
        }.onFailure { err ->
            appLogger.w(TAG, "MDBList media fetch failed ($url): ${err.message}")
        }
    }

    private fun parseMediaItems(root: JsonElement): List<MediaItem> {
        val elements = mutableListOf<JsonElement>()
        when (root) {
            is JsonArray -> elements.addAll(root)
            is JsonObject -> {
                (root["movies"] as? JsonArray)?.let { elements.addAll(it) }
                (root["shows"] as? JsonArray)?.let { elements.addAll(it) }
                (root["items"] as? JsonArray)?.let { elements.addAll(it) }
                (root["search"] as? JsonArray)?.let { elements.addAll(it) }
                (root["results"] as? JsonArray)?.let { elements.addAll(it) }
            }
            else -> Unit
        }
        return elements.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            parseSingleObject(obj, fallback = null)
        }.distinctBy { it.id }
    }

    private fun parseSingleObject(rawObj: JsonObject, fallback: MediaItem?): MediaItem? {
        val obj = (rawObj["movie"] as? JsonObject)
            ?: (rawObj["show"] as? JsonObject)
            ?: rawObj
        val title = obj.strVal("title")
            .ifBlank { obj.strVal("name") }
            .ifBlank { fallback?.title.orEmpty() }
            .ifBlank { return null }
        val imdbId = obj.strVal("imdb_id").ifBlank { obj.strVal("imdbid") }
            .ifBlank { fallback?.detailPath?.takeIf { it.startsWith("tt") }.orEmpty() }
        val tmdbId = obj.strVal("tmdbid").ifBlank { obj.strVal("tmdb_id") }.ifBlank { obj.strVal("id") }
        val id = imdbId.ifBlank { fallback?.id.orEmpty() }.ifBlank {
            if (tmdbId.isNotBlank()) "tmdb:$tmdbId" else return null
        }
        val typeStr = obj.strVal("mediatype").ifBlank { obj.strVal("type") }.lowercase()
        val category = when {
            typeStr == "show" || typeStr == "series" || typeStr == "tv" -> MediaCategory.TV_SERIES
            typeStr == "movie" -> MediaCategory.MOVIE
            else -> fallback?.category ?: MediaCategory.MOVIE
        }
        val year = obj.strVal("release_year")
            .ifBlank { obj.strVal("year") }
            .ifBlank { fallback?.releaseYear.orEmpty() }
            .take(4)
        val rawPoster = obj.strVal("poster").ifBlank { obj.strVal("poster_url") }
        val rawBackdrop = obj.strVal("backdrop").ifBlank { obj.strVal("backdrop_url") }
        val poster = normalizeImageUrl(rawPoster, "w500").ifBlank { fallback?.posterUrl.orEmpty() }
        val backdrop = normalizeImageUrl(rawBackdrop, "w1280")
            .ifBlank { fallback?.backdropUrl.orEmpty() }
            .ifBlank { poster }
        val description = obj.strVal("description")
            .ifBlank { obj.strVal("overview") }
            .ifBlank { fallback?.description.orEmpty() }
        val genres = ((obj["genres"] ?: obj["genre"]) as? JsonArray)
            ?.mapNotNull { g ->
                when (g) {
                    is JsonPrimitive -> g.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                    is JsonObject -> g.strVal("title").ifBlank { g.strVal("name") }.takeIf { it.isNotBlank() }
                    else -> null
                }
            }.orEmpty().ifEmpty { fallback?.genres.orEmpty() }
        val score = (obj["score"] as? JsonPrimitive)?.doubleOrNull?.let {
            if (it > 10.0) String.format("%.1f", it / 10.0) else String.format("%.1f", it)
        }.orEmpty().ifBlank {
            val ratings = obj["ratings"] as? JsonArray
            val imdbRating = ratings?.mapNotNull { it as? JsonObject }
                ?.firstOrNull { it.strVal("source").equals("imdb", true) }
                ?.let { (it["value"] as? JsonPrimitive)?.doubleOrNull }
            if (imdbRating != null && imdbRating > 0.0) String.format("%.1f", imdbRating)
            else fallback?.rating.orEmpty()
        }
        val runtimeMinutes = obj.intVal("runtime") ?: 0
        val contentRating = obj.strVal("certification").ifBlank { fallback?.contentRating.orEmpty() }
        return MediaItem(
            id = id,
            detailPath = imdbId.ifBlank { id },
            title = title,
            posterUrl = poster,
            backdropUrl = backdrop,
            releaseYear = year,
            rating = score,
            genres = genres,
            category = category,
            description = description,
            durationSeconds = if (runtimeMinutes > 0) runtimeMinutes * 60 else (fallback?.durationSeconds ?: 0),
            contentRating = contentRating,
            cornerBadge = if (category == MediaCategory.TV_SERIES) "TV" else "",
        )
    }

    private fun normalizeImageUrl(raw: String, size: String): String {
        val trimmed = raw.trim()
        return when {
            trimmed.isBlank() -> ""
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.startsWith("/") -> "https://image.tmdb.org/t/p/$size$trimmed"
            else -> trimmed
        }
    }

    private fun JsonObject.strVal(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

    private fun JsonObject.intVal(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull
            ?: (this[key] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()

    private fun JsonObject.longVal(key: String): Long? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.toLongOrNull()

    companion object {
        private const val TAG = "MdblistClient"
    }
}
