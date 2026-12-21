package com.aperture.app.data.addon

import com.aperture.app.data.logging.AppLogger
import com.aperture.app.domain.model.ContentSafetyFilter
import com.aperture.app.domain.model.HomeSection
import com.aperture.app.domain.model.MediaCategory
import com.aperture.app.domain.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class AniListMediaMeta(
    val anilistId: Int,
    val malId: Int? = null,
    val title: String,
    val romajiTitle: String = "",
    val description: String = "",
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val episodes: Int = 1,
    val airedEpisodes: Int? = null,
    val averageScore: Int? = null,
    val season: String = "",
    val seasonYear: Int? = null,
    val format: String = "",
    val status: String = "",
    val genres: List<String> = emptyList(),
    val studios: List<String> = emptyList(),
    val isAdult: Boolean = false,
) {
    fun toMediaItem(): MediaItem {
        val ratingLabel = averageScore?.takeIf { it > 0 }?.let {
            String.format(Locale.US, "%.1f", it / 10.0)
        }.orEmpty()
        val yearLabel = seasonYear?.toString().orEmpty()
        val badge = when {
            status == "RELEASING" -> "AIRING"
            format == "MOVIE" -> "MOVIE"
            episodes > 1 -> "${episodes}EP"
            else -> ""
        }
        return MediaItem(
            id = anilistId.toString(),
            detailPath = "anilist:$anilistId",
            title = title,
            posterUrl = posterUrl,
            backdropUrl = backdropUrl.ifBlank { posterUrl },
            releaseYear = yearLabel,
            rating = ratingLabel,
            genres = genres,
            category = MediaCategory.ANIME,
            description = description,
            cornerBadge = badge,
            hasResource = true,
            contentRating = if (isAdult) "18+" else "",
            tags = genres.joinToString(", "),
        )
    }
}

data class AniListPageResult(
    val items: List<MediaItem> = emptyList(),
    val metaById: Map<String, AniListMediaMeta> = emptyMap(),
    val hasNextPage: Boolean = false,
    val currentPage: Int = 1,
    val error: String? = null,
)

data class AniListHomeFeed(
    val banners: List<MediaItem> = emptyList(),
    val sections: List<HomeSection> = emptyList(),
    val metaById: Map<String, AniListMediaMeta> = emptyMap(),
    val error: String? = null,
)

/**
 * Public AniList GraphQL client for rich anime metadata, discovery feeds, genre filtering,
 * and search. Uses Aperture's singleton OkHttpClient so requests inherit TrackerBlockInterceptor.
 */
@Singleton
class AniListMetadataClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val appLogger: AppLogger,
) {
    suspend fun fetchHomeFeed(allowNsfwContent: Boolean): AniListHomeFeed = withContext(Dispatchers.IO) {
        val metaMap = LinkedHashMap<String, AniListMediaMeta>()
        val sections = mutableListOf<HomeSection>()
        var lastError: String? = null

        coroutineScope {
            val trendingJob = async {
                queryPage(
                    page = 1,
                    perPage = 18,
                    sort = SORT_TRENDING,
                    allowNsfwContent = allowNsfwContent,
                )
            }
            val popularJob = async {
                queryPage(
                    page = 1,
                    perPage = 18,
                    sort = SORT_POPULAR,
                    allowNsfwContent = allowNsfwContent,
                )
            }
            val newReleaseJob = async {
                queryPage(
                    page = 1,
                    perPage = 18,
                    sort = SORT_NEW_RELEASES,
                    statusIn = listOf("RELEASING", "FINISHED"),
                    allowNsfwContent = allowNsfwContent,
                )
            }
            val topRatedJob = async {
                queryPage(
                    page = 1,
                    perPage = 18,
                    sort = SORT_SCORE,
                    allowNsfwContent = allowNsfwContent,
                )
            }

            val trending = trendingJob.await()
            val popular = popularJob.await()
            val newReleases = newReleaseJob.await()
            val topRated = topRatedJob.await()

            listOf(trending, popular, newReleases, topRated).forEach { result ->
                metaMap.putAll(result.metaById)
                if (result.error != null) lastError = result.error
            }

            if (trending.items.isNotEmpty()) sections.add(HomeSection("Trending Now", trending.items))
            if (newReleases.items.isNotEmpty()) sections.add(HomeSection("New Releases", newReleases.items))
            if (popular.items.isNotEmpty()) sections.add(HomeSection("Popular Anime", popular.items))
            if (topRated.items.isNotEmpty()) sections.add(HomeSection("Top Rated", topRated.items))
        }

        val banners = sections
            .flatMap { it.items }
            .distinctBy { it.id }
            .filter { item ->
                val meta = metaMap[item.id]
                !meta?.backdropUrl.isNullOrBlank() || item.posterUrl.isNotBlank()
            }
            .sortedByDescending { !metaMap[it.id]?.backdropUrl.isNullOrBlank() }
            .take(6)

        AniListHomeFeed(
            banners = banners,
            sections = sections,
            metaById = metaMap,
            error = if (sections.isEmpty()) (lastError ?: "Could not load anime catalog from AniList.") else null,
        )
    }

    suspend fun fetchAllAnimePage(
        page: Int = 1,
        perPage: Int = 30,
        sort: String = SORT_POPULAR,
        allowNsfwContent: Boolean,
    ): AniListPageResult = withContext(Dispatchers.IO) {
        val statusFilter = if (sort == SORT_NEW_RELEASES) listOf("RELEASING", "FINISHED") else null
        queryPage(
            page = page,
            perPage = perPage,
            sort = sort,
            statusIn = statusFilter,
            allowNsfwContent = allowNsfwContent,
        )
    }

    suspend fun browseByGenre(
        genre: String,
        page: Int = 1,
        perPage: Int = 30,
        sort: String = SORT_POPULAR,
        allowNsfwContent: Boolean,
    ): AniListPageResult = withContext(Dispatchers.IO) {
        val cleanGenre = genre.trim()
        if (cleanGenre.isEmpty()) {
            return@withContext AniListPageResult(error = "Invalid genre.")
        }
        if (!allowNsfwContent && BLOCKED_GENRES_SAFE.any { it.equals(cleanGenre, ignoreCase = true) }) {
            return@withContext AniListPageResult(error = "Genre unavailable in Safe mode.")
        }
        val statusFilter = if (sort == SORT_NEW_RELEASES) listOf("RELEASING", "FINISHED") else null
        queryPage(
            page = page,
            perPage = perPage,
            sort = sort,
            genre = cleanGenre,
            statusIn = statusFilter,
            allowNsfwContent = allowNsfwContent,
        )
    }

    suspend fun searchAnime(
        query: String,
        page: Int = 1,
        perPage: Int = 30,
        allowNsfwContent: Boolean,
    ): AniListPageResult = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext AniListPageResult()
        queryPage(
            page = page,
            perPage = perPage,
            sort = SORT_SEARCH_MATCH,
            search = q,
            allowNsfwContent = allowNsfwContent,
        )
    }

    suspend fun fetchAnimeDetail(
        anilistId: Int,
        allowNsfwContent: Boolean,
    ): AniListMediaMeta? = withContext(Dispatchers.IO) {
        if (anilistId <= 0) return@withContext null
        val payload = buildJsonObject {
            put("query", DETAIL_QUERY)
            put(
                "variables",
                buildJsonObject {
                    put("id", anilistId)
                },
            )
        }.toString()

        val body = executeGraphQl(payload) ?: return@withContext null
        parseDetailResponse(body, allowNsfwContent, json)
    }

    private fun queryPage(
        page: Int,
        perPage: Int,
        sort: String,
        genre: String? = null,
        search: String? = null,
        statusIn: List<String>? = null,
        allowNsfwContent: Boolean,
    ): AniListPageResult {
        val safePage = page.coerceAtLeast(1)
        val safePerPage = perPage.coerceIn(1, 50)
        val query = buildPageQuery(
            includeGenre = !genre.isNullOrBlank(),
            includeSearch = !search.isNullOrBlank(),
            includeStatus = !statusIn.isNullOrEmpty(),
            includeAdultFilter = !allowNsfwContent,
        )

        val variables = buildJsonObject {
            put("page", safePage)
            put("perPage", safePerPage)
            put("sort", JsonArray(listOf(JsonPrimitive(sort))))
            if (!genre.isNullOrBlank()) put("genre", genre)
            if (!search.isNullOrBlank()) put("search", search)
            if (!statusIn.isNullOrEmpty()) {
                put("statusIn", JsonArray(statusIn.map(::JsonPrimitive)))
            }
            if (!allowNsfwContent) put("isAdult", false)
        }

        val payload = buildJsonObject {
            put("query", query)
            put("variables", variables)
        }.toString()

        val body = executeGraphQl(payload)
            ?: return AniListPageResult(error = "Unable to reach AniList right now.")
        return parsePageResponse(body, allowNsfwContent, json)
    }

    private fun executeGraphQl(jsonBody: String): String? = runCatching {
        val req = Request.Builder()
            .url(GRAPHQL_ENDPOINT)
            .header("Accept", "application/json")
            .header("Content-Type", "application/json")
            .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                appLogger.w(TAG, "AniList GraphQL HTTP ${resp.code}")
                return@use null
            }
            resp.body?.string()
        }
    }.onFailure { err ->
        appLogger.w(TAG, "AniList GraphQL failed: ${err.javaClass.simpleName}")
    }.getOrNull()

    companion object {
        private const val TAG = "AniListMetadataClient"
        const val GRAPHQL_ENDPOINT = "https://graphql.anilist.co"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        const val SORT_TRENDING = "TRENDING_DESC"
        const val SORT_POPULAR = "POPULARITY_DESC"
        const val SORT_NEW_RELEASES = "START_DATE_DESC"
        const val SORT_SCORE = "SCORE_DESC"
        const val SORT_SEARCH_MATCH = "SEARCH_MATCH"

        val ANIME_SORT_OPTIONS: List<Pair<String, String>> = listOf(
            SORT_POPULAR to "Popular",
            SORT_TRENDING to "Trending",
            SORT_NEW_RELEASES to "New",
            SORT_SCORE to "Top Rated",
        )

        val ANIME_GENRE_CHIPS: List<String> = listOf(
            "All",
            "All Anime",
            "Action",
            "Adventure",
            "Comedy",
            "Drama",
            "Fantasy",
            "Horror",
            "Mecha",
            "Music",
            "Mystery",
            "Psychological",
            "Romance",
            "Sci-Fi",
            "Slice of Life",
            "Sports",
            "Supernatural",
            "Thriller",
        )

        private val BLOCKED_GENRES_SAFE = setOf("Hentai", "Ecchi")

        private val MEDIA_FIELDS = """
            id
            idMal
            title {
              english
              romaji
              native
            }
            description(asHtml: false)
            episodes
            nextAiringEpisode {
              episode
            }
            averageScore
            season
            seasonYear
            format
            status
            genres
            isAdult
            bannerImage
            coverImage {
              extraLarge
              large
            }
            studios(isMain: true) {
              nodes {
                name
              }
            }
        """.trimIndent()

        private val DETAIL_QUERY = """
            query (${'$'}id: Int) {
              Media(id: ${'$'}id, type: ANIME) {
                $MEDIA_FIELDS
              }
            }
        """.trimIndent()

        fun isAnimeAddon(manifest: AddonManifest): Boolean {
            val haystack = buildString {
                append(manifest.id)
                append(' ')
                append(manifest.name)
                append(' ')
                append(manifest.description)
                append(' ')
                append(manifest.baseUrl)
            }.lowercase(Locale.ROOT)
            return haystack.contains("anipm") ||
                haystack.contains("ani.pm") ||
                haystack.contains("anime") ||
                haystack.contains("anilist") ||
                manifest.capabilities.any { it.equals("lookup", ignoreCase = true) }
        }

        private fun buildPageQuery(
            includeGenre: Boolean,
            includeSearch: Boolean,
            includeStatus: Boolean,
            includeAdultFilter: Boolean,
        ): String {
            val varDefs = mutableListOf(
                "\$page: Int",
                "\$perPage: Int",
                "\$sort: [MediaSort]",
            )
            val mediaArgs = mutableListOf(
                "type: ANIME",
                "sort: \$sort",
            )
            if (includeAdultFilter) {
                varDefs.add("\$isAdult: Boolean")
                mediaArgs.add("isAdult: \$isAdult")
            }
            if (includeGenre) {
                varDefs.add("\$genre: String")
                mediaArgs.add("genre: \$genre")
            }
            if (includeSearch) {
                varDefs.add("\$search: String")
                mediaArgs.add("search: \$search")
            }
            if (includeStatus) {
                varDefs.add("\$statusIn: [MediaStatus]")
                mediaArgs.add("status_in: \$statusIn")
            }
            return """
                query (${varDefs.joinToString(", ")}) {
                  Page(page: ${'$'}page, perPage: ${'$'}perPage) {
                    pageInfo {
                      currentPage
                      hasNextPage
                    }
                    media(${mediaArgs.joinToString(", ")}) {
                      $MEDIA_FIELDS
                    }
                  }
                }
            """.trimIndent()
        }

        fun parsePageResponse(
            rawJson: String,
            allowNsfwContent: Boolean,
            json: Json,
        ): AniListPageResult {
            val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
                ?: return AniListPageResult(error = "Invalid response from AniList.")
            val dataObj = root["data"] as? JsonObject
                ?: return AniListPageResult(error = "AniList returned no data.")
            val pageObj = dataObj["Page"] as? JsonObject
                ?: return AniListPageResult(error = "AniList page missing.")

            val pageInfo = pageObj["pageInfo"] as? JsonObject
            val hasNextPage = pageInfo?.bool("hasNextPage") ?: false
            val currentPage = pageInfo?.int("currentPage") ?: 1

            val mediaArray = pageObj["media"] as? JsonArray ?: JsonArray(emptyList())
            val items = mutableListOf<MediaItem>()
            val metaMap = LinkedHashMap<String, AniListMediaMeta>()

            for (el in mediaArray) {
                val obj = el as? JsonObject ?: continue
                val meta = parseMediaObject(obj) ?: continue
                if (!allowNsfwContent && (meta.isAdult || hasBlockedSafeGenre(meta.genres))) continue
                val mediaItem = meta.toMediaItem()
                if (!allowNsfwContent && !ContentSafetyFilter.isSafe(mediaItem)) continue
                val key = meta.anilistId.toString()
                if (metaMap.containsKey(key)) continue
                metaMap[key] = meta
                items.add(mediaItem)
            }

            return AniListPageResult(
                items = items,
                metaById = metaMap,
                hasNextPage = hasNextPage,
                currentPage = currentPage,
            )
        }

        fun parseDetailResponse(
            rawJson: String,
            allowNsfwContent: Boolean,
            json: Json,
        ): AniListMediaMeta? {
            val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull() ?: return null
            val mediaObj = (root["data"] as? JsonObject)?.get("Media") as? JsonObject ?: return null
            val meta = parseMediaObject(mediaObj) ?: return null
            if (!allowNsfwContent && (meta.isAdult || hasBlockedSafeGenre(meta.genres))) return null
            if (!allowNsfwContent && !ContentSafetyFilter.isSafe(meta.toMediaItem())) return null
            return meta
        }

        private fun parseMediaObject(obj: JsonObject): AniListMediaMeta? {
            val id = obj.int("id") ?: return null
            if (id <= 0) return null

            val titleObj = obj["title"] as? JsonObject
            val english = titleObj?.string("english").orEmpty().trim()
            val romaji = titleObj?.string("romaji").orEmpty().trim()
            val nativeTitle = titleObj?.string("native").orEmpty().trim()
            val displayTitle = english.ifBlank { romaji }.ifBlank { nativeTitle }
            if (displayTitle.isEmpty()) return null

            val coverObj = obj["coverImage"] as? JsonObject
            val poster = coverObj?.string("extraLarge")
                .orEmpty()
                .ifBlank { coverObj?.string("large").orEmpty() }
                .normalizeHttps()
            val backdrop = obj.string("bannerImage").orEmpty().normalizeHttps()

            val nextEp = (obj["nextAiringEpisode"] as? JsonObject)?.int("episode")
            val airedEps = nextEp?.minus(1)?.takeIf { it > 0 }
            val totalEps = (obj.int("episodes") ?: airedEps ?: 1).coerceAtLeast(1)

            val genres = (obj["genres"] as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
                ?: emptyList()

            val studios = ((obj["studios"] as? JsonObject)?.get("nodes") as? JsonArray)
                ?.mapNotNull { (it as? JsonObject)?.string("name")?.trim()?.takeIf(String::isNotEmpty) }
                ?: emptyList()

            return AniListMediaMeta(
                anilistId = id,
                malId = obj.int("idMal")?.takeIf { it > 0 },
                title = displayTitle,
                romajiTitle = romaji,
                description = stripHtml(obj.string("description").orEmpty()),
                posterUrl = poster,
                backdropUrl = backdrop,
                episodes = totalEps,
                airedEpisodes = airedEps,
                averageScore = obj.int("averageScore"),
                season = obj.string("season").orEmpty(),
                seasonYear = obj.int("seasonYear"),
                format = obj.string("format").orEmpty(),
                status = obj.string("status").orEmpty(),
                genres = genres,
                studios = studios,
                isAdult = obj.bool("isAdult") ?: false,
            )
        }

        private fun hasBlockedSafeGenre(genres: List<String>): Boolean =
            genres.any { g -> BLOCKED_GENRES_SAFE.any { blocked -> g.equals(blocked, ignoreCase = true) } }

        internal fun stripHtml(raw: String): String {
            if (raw.isBlank()) return ""
            return raw
                .replace(Regex("(?i)<br\\s*/?>"), "\n")
                .replace(Regex("<[^>]+>"), "")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#039;", "'")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&nbsp;", " ")
                .replace(Regex("\\n{3,}"), "\n\n")
                .trim()
        }

        private fun JsonObject.string(key: String): String? =
            (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }

        private fun JsonObject.int(key: String): Int? {
            val prim = this[key] as? JsonPrimitive ?: return null
            return prim.intOrNull ?: prim.contentOrNull?.toIntOrNull()
        }

        private fun JsonObject.bool(key: String): Boolean? =
            (this[key] as? JsonPrimitive)?.booleanOrNull

        private fun String.normalizeHttps(): String = when {
            startsWith("//") -> "https:$this"
            startsWith("https://", ignoreCase = true) -> this
            else -> ""
        }
    }
}
