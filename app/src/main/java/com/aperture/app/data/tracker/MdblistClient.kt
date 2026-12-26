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
    suspend fun fetchHomeFeed(): Result<Pair<List<MediaItem>, List<HomeSection>>> = coroutineScope {
        val sections = mutableListOf<HomeSection>()
        val watchlistDeferred = async { fetchWatchlist().getOrDefault(emptyList()) }
        val userListsDeferred = async { fetchUserLists().getOrDefault(emptyList()) }
        val topListsDeferred = async { fetchTopLists().getOrDefault(emptyList()) }

        val watchlist = watchlistDeferred.await()
        if (watchlist.isNotEmpty()) {
            sections.add(HomeSection(title = "My Watchlist", items = watchlist))
        }

        val userLists = userListsDeferred.await().take(6)
        val topLists = topListsDeferred.await().take(4)

        val userSections = userLists.map { list ->
            async {
                val items = fetchListItems(list.id).getOrDefault(emptyList())
                if (items.isNotEmpty()) HomeSection(title = list.name, items = items) else null
            }
        }.awaitAll().filterNotNull()
        sections.addAll(userSections)

        val topSections = topLists
            .filter { top -> userLists.none { it.id == top.id } }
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

        val banners = sections
            .flatMap { it.items }
            .distinctBy { it.id }
            .filter { it.backdropUrl.isNotBlank() || it.posterUrl.isNotBlank() }
            .take(6)
        Result.success(banners to sections)
    }

    suspend fun fetchWatchlist(): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        val movies = fetchMediaList("${MdblistAuthRepository.API_BASE}/watchlist/items/movies").getOrDefault(emptyList())
        val shows = fetchMediaList("${MdblistAuthRepository.API_BASE}/watchlist/items/shows").getOrDefault(emptyList())
        val combined = (movies + shows).distinctBy { it.id }
        if (combined.isEmpty()) {
            // Fallback single-endpoint shape used by some MDBList API versions
            val fallback = fetchMediaList("${MdblistAuthRepository.API_BASE}/watchlist/items")
            if (fallback.isSuccess) return@withContext fallback
        }
        Result.success(combined)
    }

    suspend fun fetchUserLists(): Result<List<MdblistListSummary>> = withContext(Dispatchers.IO) {
        fetchListsArray("${MdblistAuthRepository.API_BASE}/lists/user")
    }

    suspend fun fetchTopLists(): Result<List<MdblistListSummary>> = withContext(Dispatchers.IO) {
        fetchListsArray("${MdblistAuthRepository.API_BASE}/lists/top")
    }

    suspend fun fetchListItems(listId: Long): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        fetchMediaList("${MdblistAuthRepository.API_BASE}/lists/$listId/items")
    }

    suspend fun search(query: String): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name())
        val movies = fetchMediaList("${MdblistAuthRepository.API_BASE}/search/movie?query=$encoded").getOrDefault(emptyList())
        val shows = fetchMediaList("${MdblistAuthRepository.API_BASE}/search/show?query=$encoded").getOrDefault(emptyList())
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
            val title = obj.strVal("title").ifBlank { obj.strVal("name") }.ifBlank { return@mapNotNull null }
            val imdbId = obj.strVal("imdb_id").ifBlank { obj.strVal("imdbid") }
            val tmdbId = obj.strVal("id").ifBlank { obj.strVal("tmdbid") }
            val id = imdbId.ifBlank { if (tmdbId.isNotBlank()) "tmdb:$tmdbId" else return@mapNotNull null }
            val typeStr = obj.strVal("mediatype").ifBlank { obj.strVal("type") }.lowercase()
            val category = if (typeStr == "show" || typeStr == "series" || typeStr == "tv") {
                MediaCategory.TV_SERIES
            } else {
                MediaCategory.MOVIE
            }
            val year = obj.strVal("release_year").ifBlank { obj.strVal("year") }.take(4)
            val poster = obj.strVal("poster").ifBlank { obj.strVal("poster_url") }
            val score = (obj["score"] as? JsonPrimitive)?.doubleOrNull?.let {
                if (it > 10.0) String.format("%.1f", it / 10.0) else String.format("%.1f", it)
            }.orEmpty()
            MediaItem(
                id = id,
                detailPath = imdbId.ifBlank { id },
                title = title,
                posterUrl = poster,
                backdropUrl = obj.strVal("backdrop").ifBlank { poster },
                releaseYear = year,
                rating = score,
                category = category,
                description = obj.strVal("description"),
                cornerBadge = if (category == MediaCategory.TV_SERIES) "TV" else "",
            )
        }.distinctBy { it.id }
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
