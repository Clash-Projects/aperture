package com.aperture.app.data.addon

import com.aperture.app.data.logging.AppLogger
import com.aperture.app.domain.model.CastMember
import com.aperture.app.domain.model.ContentSafetyFilter
import com.aperture.app.domain.model.HomeSection
import com.aperture.app.domain.model.MediaCategory
import com.aperture.app.domain.model.MediaItem
import com.aperture.app.domain.model.deduplicatedByName
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

enum class AniListMediaType { ANIME, MANGA }

data class AniListStreamingEpisode(
    val title: String,
    val thumbnail: String = "",
    val url: String = "",
    val site: String = "",
)

data class AniListMediaMeta(
    val anilistId: Int,
    val malId: Int? = null,
    val mediaType: AniListMediaType = AniListMediaType.ANIME,
    val title: String,
    val romajiTitle: String = "",
    val nativeTitle: String = "",
    val synonyms: List<String> = emptyList(),
    val description: String = "",
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val episodes: Int = 1,
    val airedEpisodes: Int? = null,
    val chapters: Int? = null,
    val volumes: Int? = null,
    val durationMinutes: Int = 0,
    val averageScore: Int? = null,
    val season: String = "",
    val seasonYear: Int? = null,
    val startDate: String = "",
    val format: String = "",
    val status: String = "",
    val genres: List<String> = emptyList(),
    val studios: List<String> = emptyList(),
    val cast: List<CastMember> = emptyList(),
    val streamingEpisodes: List<AniListStreamingEpisode> = emptyList(),
    val isAdult: Boolean = false,
    val nextAiringEpisode: Int? = null,
    val nextAiringAtSec: Long? = null,
    val trailerUrl: String = "",
    val related: List<MediaItem> = emptyList(),
) {
    fun toMediaItem(): MediaItem {
        val ratingLabel = averageScore?.takeIf { it > 0 }?.let {
            String.format(Locale.US, "%.1f", it / 10.0)
        }.orEmpty()
        val yearLabel = seasonYear?.toString().orEmpty()
        val isManga = mediaType == AniListMediaType.MANGA
        val badge = when {
            isManga && (chapters ?: 0) > 0 -> "$chapters ch"
            isManga && status == "RELEASING" -> "Ongoing"
            isManga && format == "ONE_SHOT" -> "One-shot"
            status == "RELEASING" -> "Airing"
            format == "MOVIE" -> "Movie"
            episodes > 1 -> "$episodes eps"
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
            category = if (isManga) MediaCategory.MANGA else MediaCategory.ANIME,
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
 * Public AniList GraphQL client for rich anime and manga metadata, discovery feeds,
 * genre filtering, and search. Uses Aperture's singleton OkHttpClient so requests inherit TrackerBlockInterceptor.
 */
@Singleton
class AniListMetadataClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val appLogger: AppLogger,
) {
    private val aniListHttpClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(22, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val homeFeedCache = ConcurrentHashMap<String, CachedValue<AniListHomeFeed>>()
    private val detailCache = ConcurrentHashMap<String, CachedValue<AniListMediaMeta>>()

    private data class CachedValue<T>(
        val value: T,
        val timestampMs: Long,
    )

    suspend fun fetchHomeFeed(allowNsfwContent: Boolean): AniListHomeFeed =
        fetchHomeFeed(mediaType = AniListMediaType.ANIME, allowNsfwContent = allowNsfwContent)

    suspend fun fetchHomeFeed(
        mediaType: AniListMediaType,
        allowNsfwContent: Boolean,
    ): AniListHomeFeed = withContext(Dispatchers.IO) {
        val cacheKey = "${mediaType.name}:$allowNsfwContent"
        val cached = homeFeedCache[cacheKey]
        val now = System.currentTimeMillis()
        if (cached != null && now - cached.timestampMs <= HOME_CACHE_FRESH_MS) {
            return@withContext cached.value
        }

        val metaMap = LinkedHashMap<String, AniListMediaMeta>()
        val sections = mutableListOf<HomeSection>()
        var lastError: String? = null
        val formatExclusion = if (mediaType == AniListMediaType.ANIME) "MUSIC" else "NOVEL"

        coroutineScope {
            val trendingJob = async {
                queryPage(
                    page = 1,
                    perPage = 18,
                    sort = SORT_TRENDING,
                    mediaType = mediaType,
                    formatNot = formatExclusion,
                    allowNsfwContent = allowNsfwContent,
                )
            }
            val popularJob = async {
                queryPage(
                    page = 1,
                    perPage = 18,
                    sort = SORT_POPULAR,
                    mediaType = mediaType,
                    formatNot = formatExclusion,
                    allowNsfwContent = allowNsfwContent,
                )
            }
            val newReleaseJob = async {
                queryPage(
                    page = 1,
                    perPage = 18,
                    sort = SORT_NEW_RELEASES,
                    mediaType = mediaType,
                    statusIn = listOf("RELEASING", "FINISHED"),
                    formatNot = formatExclusion,
                    allowNsfwContent = allowNsfwContent,
                )
            }
            val topRatedJob = async {
                queryPage(
                    page = 1,
                    perPage = 18,
                    sort = SORT_SCORE,
                    mediaType = mediaType,
                    formatNot = formatExclusion,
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
            if (newReleases.items.isNotEmpty()) {
                val releaseTitle = if (mediaType == AniListMediaType.MANGA) "Recently Published" else "New Releases"
                sections.add(HomeSection(releaseTitle, newReleases.items))
            }
            if (popular.items.isNotEmpty()) {
                val popTitle = if (mediaType == AniListMediaType.MANGA) "Popular Manga" else "Popular Anime"
                sections.add(HomeSection(popTitle, popular.items))
            }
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

        val defaultError = if (mediaType == AniListMediaType.MANGA) {
            "Could not load manga catalog from AniList."
        } else {
            "Could not load anime catalog from AniList."
        }

        val feed = AniListHomeFeed(
            banners = banners,
            sections = sections,
            metaById = metaMap,
            error = if (sections.isEmpty()) (lastError ?: defaultError) else null,
        )
        if (sections.isNotEmpty()) {
            if (homeFeedCache.size > 40) homeFeedCache.clear()
            homeFeedCache[cacheKey] = CachedValue(feed, System.currentTimeMillis())
            feed
        } else if (cached != null && System.currentTimeMillis() - cached.timestampMs <= HOME_CACHE_STALE_MS) {
            appLogger.w(TAG, "AniList home feed unavailable; serving cached copy for $cacheKey")
            cached.value
        } else {
            feed
        }
    }

    suspend fun fetchAllAnimePage(
        page: Int = 1,
        perPage: Int = 30,
        sort: String = SORT_POPULAR,
        allowNsfwContent: Boolean,
    ): AniListPageResult = fetchAllPage(
        mediaType = AniListMediaType.ANIME,
        page = page,
        perPage = perPage,
        sort = sort,
        allowNsfwContent = allowNsfwContent,
    )

    suspend fun fetchAllPage(
        mediaType: AniListMediaType = AniListMediaType.ANIME,
        page: Int = 1,
        perPage: Int = 30,
        sort: String = SORT_POPULAR,
        allowNsfwContent: Boolean,
    ): AniListPageResult = withContext(Dispatchers.IO) {
        val statusFilter = if (sort == SORT_NEW_RELEASES) listOf("RELEASING", "FINISHED") else null
        val formatExclusion = if (mediaType == AniListMediaType.ANIME) "MUSIC" else "NOVEL"
        queryPage(
            page = page,
            perPage = perPage,
            sort = sort,
            mediaType = mediaType,
            statusIn = statusFilter,
            formatNot = formatExclusion,
            allowNsfwContent = allowNsfwContent,
        )
    }

    suspend fun browseByGenre(
        genre: String,
        page: Int = 1,
        perPage: Int = 30,
        sort: String = SORT_POPULAR,
        allowNsfwContent: Boolean,
        mediaType: AniListMediaType = AniListMediaType.ANIME,
    ): AniListPageResult = withContext(Dispatchers.IO) {
        val cleanGenre = genre.trim()
        if (cleanGenre.isEmpty()) {
            return@withContext AniListPageResult(error = "Invalid genre.")
        }
        if (!allowNsfwContent && BLOCKED_GENRES_SAFE.any { it.equals(cleanGenre, ignoreCase = true) }) {
            return@withContext AniListPageResult(error = "Genre unavailable in Safe mode.")
        }
        val statusFilter = if (sort == SORT_NEW_RELEASES) listOf("RELEASING", "FINISHED") else null
        val formatExclusion = if (mediaType == AniListMediaType.ANIME) "MUSIC" else "NOVEL"
        queryPage(
            page = page,
            perPage = perPage,
            sort = sort,
            mediaType = mediaType,
            genre = cleanGenre,
            statusIn = statusFilter,
            formatNot = formatExclusion,
            allowNsfwContent = allowNsfwContent,
        )
    }

    suspend fun searchAnime(
        query: String,
        page: Int = 1,
        perPage: Int = 30,
        allowNsfwContent: Boolean,
    ): AniListPageResult = searchMedia(
        query = query,
        mediaType = AniListMediaType.ANIME,
        page = page,
        perPage = perPage,
        allowNsfwContent = allowNsfwContent,
    )

    suspend fun searchMedia(
        query: String,
        mediaType: AniListMediaType = AniListMediaType.ANIME,
        page: Int = 1,
        perPage: Int = 30,
        allowNsfwContent: Boolean,
    ): AniListPageResult = withContext(Dispatchers.IO) {
        val raw = query.trim()
        if (raw.isEmpty()) return@withContext AniListPageResult()
        val sanitized = cleanSearchQuery(raw).ifBlank { raw }
        val res = queryPage(
            page = page,
            perPage = perPage,
            sort = SORT_SEARCH_MATCH,
            mediaType = mediaType,
            search = sanitized,
            allowNsfwContent = allowNsfwContent,
        )
        if (res.items.size <= 1 || page > 1) {
            return@withContext res
        }
        val rankedItems = res.items.sortedByDescending { item ->
            val meta = res.metaById[item.id] ?: return@sortedByDescending 0.0
            scoreAniListCandidate(rawQuery = raw, meta = meta, targetYear = null)
        }
        res.copy(items = rankedItems)
    }

    suspend fun findBestAnimeMatch(
        query: String,
        targetYear: Int? = null,
        allowNsfwContent: Boolean,
    ): AniListMediaMeta? = withContext(Dispatchers.IO) {
        val raw = query.trim()
        if (raw.isEmpty()) return@withContext null
        val sanitized = cleanSearchQuery(raw).ifBlank { raw }
        val page = queryPage(
            page = 1,
            perPage = 12,
            sort = SORT_SEARCH_MATCH,
            mediaType = AniListMediaType.ANIME,
            search = sanitized,
            allowNsfwContent = allowNsfwContent,
        )
        page.metaById.values
            .maxByOrNull { scoreAniListCandidate(raw, it, targetYear) }
            ?.takeIf { scoreAniListCandidate(raw, it, targetYear) >= 0.45 }
    }

    suspend fun fetchAnimeDetail(
        anilistId: Int,
        allowNsfwContent: Boolean,
    ): AniListMediaMeta? = fetchMediaDetail(
        anilistId = anilistId,
        allowNsfwContent = allowNsfwContent,
        mediaType = AniListMediaType.ANIME,
    )

    suspend fun fetchMediaDetail(
        anilistId: Int,
        allowNsfwContent: Boolean,
        mediaType: AniListMediaType? = null,
    ): AniListMediaMeta? = withContext(Dispatchers.IO) {
        if (anilistId <= 0) return@withContext null
        val cacheKey = "${mediaType?.name ?: "ANY"}:$anilistId:$allowNsfwContent"
        val cached = detailCache[cacheKey]
        val now = System.currentTimeMillis()
        if (cached != null && now - cached.timestampMs <= DETAIL_CACHE_FRESH_MS) {
            return@withContext cached.value
        }
        val payload = buildJsonObject {
            put("query", buildDetailQuery(mediaType))
            put(
                "variables",
                buildJsonObject {
                    put("id", anilistId)
                },
            )
        }.toString()

        val body = executeGraphQl(payload)
            ?: return@withContext cached?.takeIf { now - it.timestampMs <= DETAIL_CACHE_STALE_MS }?.value
        val parsed = parseDetailResponse(body, allowNsfwContent, json)
        if (parsed != null) {
            if (detailCache.size > 200) detailCache.clear()
            detailCache[cacheKey] = CachedValue(parsed, System.currentTimeMillis())
            parsed
        } else {
            cached?.takeIf { now - it.timestampMs <= DETAIL_CACHE_STALE_MS }?.value
        }
    }

    private suspend fun queryPage(
        page: Int,
        perPage: Int,
        sort: String,
        mediaType: AniListMediaType = AniListMediaType.ANIME,
        genre: String? = null,
        search: String? = null,
        statusIn: List<String>? = null,
        formatNot: String? = null,
        allowNsfwContent: Boolean,
    ): AniListPageResult {
        val safePage = page.coerceAtLeast(1)
        val safePerPage = perPage.coerceIn(1, 50)
        val query = buildPageQuery(
            mediaType = mediaType,
            includeGenre = !genre.isNullOrBlank(),
            includeSearch = !search.isNullOrBlank(),
            includeStatus = !statusIn.isNullOrEmpty(),
            includeFormatNot = !formatNot.isNullOrBlank(),
            includeAdultFilter = !allowNsfwContent,
            minPopularity = if (sort == SORT_NEW_RELEASES) NEW_RELEASE_MIN_POPULARITY else null,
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
            if (!formatNot.isNullOrBlank()) put("formatNot", formatNot)
            if (!allowNsfwContent) put("isAdult", false)
        }

        val payload = buildJsonObject {
            put("query", query)
            put("variables", variables)
        }.toString()

        val body = executeGraphQl(payload)
            ?: return AniListPageResult(error = "Unable to reach AniList right now.")
        return parsePageResponse(body, allowNsfwContent, json, defaultMediaType = mediaType)
    }

    private suspend fun executeGraphQl(jsonBody: String): String? {
        for (attempt in 0..MAX_GRAPHQL_RETRIES) {
            var retryDelayMs: Long? = null
            val body = try {
                val req = Request.Builder()
                    .url(GRAPHQL_ENDPOINT)
                    .header("Accept", "application/json")
                    .header("Content-Type", "application/json")
                    .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                aniListHttpClient.newCall(req).execute().use { resp ->
                    val code = resp.code
                    val retryAfterSec = resp.header("Retry-After")?.trim()?.toLongOrNull()
                    if (!resp.isSuccessful) {
                        appLogger.w(TAG, "AniList GraphQL HTTP $code (attempt ${attempt + 1})")
                        if (isRetryableHttpCode(code)) {
                            retryDelayMs = ((retryAfterSec ?: 1L) * 1000L)
                                .coerceIn(450L, 2_000L) * (attempt + 1)
                        }
                        null
                    } else {
                        val text = resp.body?.string()
                        if (!text.isNullOrBlank() && text.contains("\"errors\"")) {
                            appLogger.w(TAG, "AniList GraphQL returned errors payload: ${text.take(200)}")
                        }
                        text
                    }
                }
            } catch (err: IOException) {
                appLogger.w(TAG, "AniList GraphQL failed (attempt ${attempt + 1}): ${err.javaClass.simpleName}")
                if (isRetryableException(err)) {
                    retryDelayMs = if (err is SocketTimeoutException) {
                        900L * (attempt + 1)
                    } else {
                        650L * (attempt + 1)
                    }
                }
                null
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (err: Exception) {
                appLogger.w(TAG, "AniList GraphQL error (attempt ${attempt + 1}): ${err.javaClass.simpleName}")
                null
            }

            if (body != null) return body
            if (attempt < MAX_GRAPHQL_RETRIES && retryDelayMs != null) {
                delay(retryDelayMs.coerceAtMost(2_500L))
            } else {
                break
            }
        }
        return null
    }

    companion object {
        private const val TAG = "AniListMetadataClient"
        private const val MAX_GRAPHQL_RETRIES = 2
        private const val HOME_CACHE_FRESH_MS = 5 * 60 * 1000L
        private const val HOME_CACHE_STALE_MS = 30 * 60 * 1000L
        private const val DETAIL_CACHE_FRESH_MS = 10 * 60 * 1000L
        private const val DETAIL_CACHE_STALE_MS = 60 * 60 * 1000L

        internal fun isRetryableHttpCode(code: Int): Boolean =
            code == 429 || code == 502 || code == 503 || code == 504

        internal fun isRetryableException(error: Throwable): Boolean =
            error is SocketTimeoutException ||
                error is UnknownHostException ||
                error is IOException
        const val GRAPHQL_ENDPOINT = "https://graphql.anilist.co"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        const val SORT_TRENDING = "TRENDING_DESC"
        const val SORT_POPULAR = "POPULARITY_DESC"
        const val SORT_NEW_RELEASES = "START_DATE_DESC"
        const val SORT_SCORE = "SCORE_DESC"

        // Sorting by date alone starts with obscure entries whose dates AniList does not know.
        private const val NEW_RELEASE_MIN_POPULARITY = 1000
        const val SORT_SEARCH_MATCH = "SEARCH_MATCH"

        val ANIME_SORT_OPTIONS: List<Pair<String, String>> = listOf(
            SORT_POPULAR to "Popular",
            SORT_TRENDING to "Trending",
            SORT_NEW_RELEASES to "New",
            SORT_SCORE to "Top Rated",
        )

        val MANGA_SORT_OPTIONS: List<Pair<String, String>> = listOf(
            SORT_POPULAR to "Popular",
            SORT_TRENDING to "Trending",
            SORT_NEW_RELEASES to "Latest",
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

        val MANGA_GENRE_CHIPS: List<String> = listOf(
            "All",
            "All Manga",
            "Action",
            "Adventure",
            "Comedy",
            "Drama",
            "Fantasy",
            "Horror",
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
        private val BRACKET_TAG_REGEX = Regex("""[\(\[][^)\]]*(?:sub|dub|hindi|eng|tv|1080p|720p|4k|\d{4})[^)\]]*[\)\]]""", RegexOption.IGNORE_CASE)
        private val NON_ALNUM_REGEX = Regex("""[^a-z0-9\s]+""")
        private val WHITESPACE_REGEX = Regex("""\s+""")

        private val MEDIA_FIELDS = """
            id
            idMal
            type
            title {
              english
              romaji
              native
            }
            synonyms
            description(asHtml: false)
            episodes
            chapters
            volumes
            duration
            nextAiringEpisode {
              episode
              airingAt
            }
            averageScore
            season
            seasonYear
            startDate {
              year
              month
              day
            }
            format
            status
            genres
            isAdult
            bannerImage
            coverImage {
              extraLarge
              large
            }
            streamingEpisodes {
              title
              thumbnail
              url
              site
            }
            studios(isMain: true) {
              nodes {
                name
              }
            }
            characters(sort: [ROLE, RELEVANCE], perPage: 12) {
              edges {
                role
                node {
                  id
                  name {
                    full
                  }
                  image {
                    large
                    medium
                  }
                }
              }
            }
        """.trimIndent()

        private val CARD_FIELDS = """
            id
            type
            title { english romaji native }
            averageScore
            seasonYear
            startDate { year }
            format
            status
            genres
            isAdult
            bannerImage
            coverImage { extraLarge large }
        """.trimIndent()

        // Only for a single title: AniList rejects these on list queries as too complex.
        private val DETAIL_ONLY_FIELDS = """
            trailer { id site }
            relations { edges { relationType(version: 2) node { $CARD_FIELDS } } }
            recommendations(sort: RATING_DESC, perPage: 16) { nodes { mediaRecommendation { $CARD_FIELDS } } }
        """.trimIndent()

        private fun buildDetailQuery(mediaType: AniListMediaType?): String {
            val typeArg = mediaType?.let { ", type: ${it.name}" }.orEmpty()
            return """
                query (${'$'}id: Int) {
                  Media(id: ${'$'}id$typeArg) {
                    $MEDIA_FIELDS
                    $DETAIL_ONLY_FIELDS
                  }
                }
            """.trimIndent()
        }

        fun isAnimeAddon(manifest: AddonManifest): Boolean {
            val categories = manifest.supportedCategories()
            if (AddonContentCategory.SPORTS in categories && AddonContentCategory.ANIME !in categories) {
                return false
            }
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

        internal fun cleanSearchQuery(raw: String): String =
            raw.replace(BRACKET_TAG_REGEX, " ")
                .replace(Regex("""[‐‑‒–—]"""), " ")
                .replace(WHITESPACE_REGEX, " ")
                .trim()

        internal fun scoreAniListCandidate(
            rawQuery: String,
            meta: AniListMediaMeta,
            targetYear: Int? = null,
        ): Double {
            val normQuery = normalizeTitle(cleanSearchQuery(rawQuery))
            if (normQuery.isBlank()) return 0.0
            val queryTokens = normQuery.split(' ').filter { it.isNotBlank() }.toSet()

            val candidateTitles = listOf(meta.title, meta.romajiTitle, meta.nativeTitle) + meta.synonyms
            var bestTitleScore = 0.0
            for (cand in candidateTitles) {
                val normCand = normalizeTitle(cand)
                if (normCand.isBlank()) continue
                val score = when {
                    normCand == normQuery -> 1.0
                    normCand.startsWith(normQuery) || normQuery.startsWith(normCand) -> {
                        val ratio = minOf(normQuery.length, normCand.length).toDouble() /
                            maxOf(normQuery.length, normCand.length).toDouble()
                        0.76 + 0.20 * ratio
                    }
                    else -> {
                        val candTokens = normCand.split(' ').filter { it.isNotBlank() }.toSet()
                        if (candTokens.isEmpty() || queryTokens.isEmpty()) 0.0
                        else {
                            val overlap = queryTokens.intersect(candTokens).size.toDouble()
                            val union = queryTokens.union(candTokens).size.toDouble()
                            0.85 * (overlap / union)
                        }
                    }
                }
                if (score > bestTitleScore) bestTitleScore = score
            }

            val formatBonus = when (meta.format.uppercase(Locale.ROOT)) {
                "TV", "MANGA" -> 0.10
                "MOVIE", "ONA", "ONE_SHOT" -> 0.05
                "OVA" -> 0.02
                "SPECIAL" -> -0.08
                "MUSIC" -> -0.25
                else -> 0.0
            }

            val yearBonus = when {
                targetYear == null || meta.seasonYear == null -> 0.0
                targetYear == meta.seasonYear -> 0.15
                kotlin.math.abs(targetYear - meta.seasonYear) == 1 -> 0.06
                kotlin.math.abs(targetYear - meta.seasonYear) >= 4 -> -0.12
                else -> 0.0
            }

            val popularityTieBreak = ((meta.averageScore ?: 0).coerceIn(0, 100) / 1000.0)
            return bestTitleScore + formatBonus + yearBonus + popularityTieBreak
        }

        private fun normalizeTitle(raw: String): String =
            raw.lowercase(Locale.ROOT)
                .replace(NON_ALNUM_REGEX, " ")
                .replace(WHITESPACE_REGEX, " ")
                .trim()

        private fun buildPageQuery(
            mediaType: AniListMediaType = AniListMediaType.ANIME,
            includeGenre: Boolean,
            includeSearch: Boolean,
            includeStatus: Boolean,
            includeFormatNot: Boolean,
            includeAdultFilter: Boolean,
            minPopularity: Int? = null,
        ): String {
            val varDefs = mutableListOf(
                "\$page: Int",
                "\$perPage: Int",
                "\$sort: [MediaSort]",
            )
            val mediaArgs = mutableListOf(
                "type: ${mediaType.name}",
                "sort: \$sort",
            )
            if (minPopularity != null) mediaArgs.add("popularity_greater: $minPopularity")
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
            if (includeFormatNot) {
                varDefs.add("\$formatNot: MediaFormat")
                mediaArgs.add("format_not: \$formatNot")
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
            defaultMediaType: AniListMediaType = AniListMediaType.ANIME,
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
                val meta = parseMediaObject(obj, defaultMediaType) ?: continue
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
            defaultMediaType: AniListMediaType = AniListMediaType.ANIME,
        ): AniListMediaMeta? {
            val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull() ?: return null
            val mediaObj = (root["data"] as? JsonObject)?.get("Media") as? JsonObject ?: return null
            val meta = parseMediaObject(mediaObj, defaultMediaType) ?: return null
            if (!allowNsfwContent && (meta.isAdult || hasBlockedSafeGenre(meta.genres))) return null
            if (!allowNsfwContent && !ContentSafetyFilter.isSafe(meta.toMediaItem())) return null
            return meta.copy(
                trailerUrl = parseTrailerUrl(mediaObj["trailer"] as? JsonObject),
                related = parseRelated(mediaObj, allowNsfwContent),
            )
        }

        private fun parseTrailerUrl(trailer: JsonObject?): String {
            val id = trailer?.string("id").orEmpty().trim()
            if (!TRAILER_ID.matches(id)) return ""
            return when (trailer?.string("site")?.lowercase(Locale.ROOT)) {
                "youtube" -> "https://www.youtube.com/watch?v=$id"
                "dailymotion" -> "https://www.dailymotion.com/video/$id"
                else -> ""
            }
        }

        /** Sequels and other direct relations first, then what AniList users recommend. */
        private fun parseRelated(media: JsonObject, allowNsfwContent: Boolean): List<MediaItem> {
            val relations = ((media["relations"] as? JsonObject)?.get("edges") as? JsonArray).orEmpty().mapNotNull { el ->
                val edge = el as? JsonObject ?: return@mapNotNull null
                val label = RELATION_LABELS[edge.string("relationType")] ?: return@mapNotNull null
                (edge["node"] as? JsonObject)?.let { it to label }
            }
            val recommendations = ((media["recommendations"] as? JsonObject)?.get("nodes") as? JsonArray).orEmpty()
                .mapNotNull { ((it as? JsonObject)?.get("mediaRecommendation") as? JsonObject)?.let { node -> node to "" } }
            // An anime page can only open anime, and a manga page manga.
            return (relations + recommendations).filter { (node, _) -> node.string("type") == media.string("type") }.mapNotNull { (node, label) ->
                val meta = parseMediaObject(node) ?: return@mapNotNull null
                if (!allowNsfwContent && (meta.isAdult || hasBlockedSafeGenre(meta.genres))) return@mapNotNull null
                val item = meta.toMediaItem().copy(cornerBadge = label)
                item.takeIf { allowNsfwContent || ContentSafetyFilter.isSafe(it) }
            }.distinctBy { it.id }
        }

        private val TRAILER_ID = Regex("[A-Za-z0-9_-]{5,20}")

        private val RELATION_LABELS = mapOf(
            "SEQUEL" to "Sequel",
            "PREQUEL" to "Prequel",
            "SIDE_STORY" to "Side story",
            "SPIN_OFF" to "Spin-off",
            "PARENT" to "Main story",
            "ALTERNATIVE" to "Alternative",
        )

        private fun parseMediaObject(
            obj: JsonObject,
            defaultMediaType: AniListMediaType = AniListMediaType.ANIME,
        ): AniListMediaMeta? {
            val id = obj.int("id") ?: return null
            if (id <= 0) return null

            val resolvedType = when (obj.string("type")?.uppercase(Locale.ROOT)) {
                "MANGA" -> AniListMediaType.MANGA
                "ANIME" -> AniListMediaType.ANIME
                else -> defaultMediaType
            }

            val titleObj = obj["title"] as? JsonObject
            val english = titleObj?.string("english").orEmpty().trim()
            val romaji = titleObj?.string("romaji").orEmpty().trim()
            val nativeTitle = titleObj?.string("native").orEmpty().trim()
            val displayTitle = english.ifBlank { romaji }.ifBlank { nativeTitle }
            if (displayTitle.isEmpty()) return null

            val synonyms = (obj["synonyms"] as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
                ?: emptyList()

            val coverObj = obj["coverImage"] as? JsonObject
            val poster = coverObj?.string("extraLarge")
                .orEmpty()
                .ifBlank { coverObj?.string("large").orEmpty() }
                .normalizeHttps()
            val backdrop = obj.string("bannerImage").orEmpty().normalizeHttps()

            val nextAiring = obj["nextAiringEpisode"] as? JsonObject
            val nextEp = nextAiring?.int("episode")
            val airedEps = nextEp?.minus(1)?.takeIf { it > 0 }
            val chaptersCount = obj.int("chapters")?.takeIf { it > 0 }
            val volumesCount = obj.int("volumes")?.takeIf { it > 0 }
            val totalEps = if (resolvedType == AniListMediaType.MANGA) {
                (chaptersCount ?: 1).coerceAtLeast(1)
            } else {
                (obj.int("episodes") ?: airedEps ?: 1).coerceAtLeast(1)
            }

            val startDateObj = obj["startDate"] as? JsonObject
            val startYear = startDateObj?.int("year")?.takeIf { it in 1900..2100 }
            val startMonth = startDateObj?.int("month")?.takeIf { it in 1..12 }
            val startDay = startDateObj?.int("day")?.takeIf { it in 1..31 }
            val startDateFormatted = when {
                startYear != null && startMonth != null && startDay != null ->
                    String.format(Locale.US, "%04d-%02d-%02d", startYear, startMonth, startDay)
                startYear != null && startMonth != null ->
                    String.format(Locale.US, "%04d-%02d", startYear, startMonth)
                startYear != null -> startYear.toString()
                else -> ""
            }
            val resolvedYear = obj.int("seasonYear")?.takeIf { it in 1900..2100 } ?: startYear

            val genres = (obj["genres"] as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
                ?: emptyList()

            val studios = ((obj["studios"] as? JsonObject)?.get("nodes") as? JsonArray)
                ?.mapNotNull { (it as? JsonObject)?.string("name")?.trim()?.takeIf(String::isNotEmpty) }
                ?: emptyList()

            val cast = ((obj["characters"] as? JsonObject)?.get("edges") as? JsonArray)
                ?.mapIndexedNotNull { idx, el ->
                    val edge = el as? JsonObject ?: return@mapIndexedNotNull null
                    val node = edge["node"] as? JsonObject ?: return@mapIndexedNotNull null
                    val nameObj = node["name"] as? JsonObject
                    val fullName = nameObj?.string("full").orEmpty().trim()
                    if (fullName.isEmpty()) return@mapIndexedNotNull null
                    val rawRole = edge.string("role").orEmpty().lowercase(Locale.ROOT)
                    val roleLabel = when (rawRole) {
                        "main" -> "Main"
                        "supporting" -> "Supporting"
                        else -> rawRole.replaceFirstChar { it.uppercase() }
                    }
                    val imgObj = node["image"] as? JsonObject
                    val avatar = imgObj?.string("large")
                        .orEmpty()
                        .ifBlank { imgObj?.string("medium").orEmpty() }
                        .normalizeHttps()
                        .ifBlank { null }
                    CastMember(
                        id = node.int("id")?.toString() ?: "anilist_char_$idx",
                        name = fullName,
                        character = roleLabel,
                        avatarUrl = avatar,
                    )
                }
                ?.deduplicatedByName()
                ?: emptyList()

            val streamingEpisodes = (obj["streamingEpisodes"] as? JsonArray)
                ?.mapNotNull { el ->
                    val epObj = el as? JsonObject ?: return@mapNotNull null
                    val epTitle = epObj.string("title").orEmpty().trim()
                    if (epTitle.isEmpty()) return@mapNotNull null
                    AniListStreamingEpisode(
                        title = epTitle,
                        thumbnail = epObj.string("thumbnail").orEmpty().normalizeHttps(),
                        url = epObj.string("url").orEmpty().normalizeHttps(),
                        site = epObj.string("site").orEmpty().trim(),
                    )
                }
                // AniList attaches the whole series' episode list to some films and specials.
                ?.takeUnless { it.size > 1 && obj.int("episodes") == 1 }
                ?: emptyList()

            return AniListMediaMeta(
                anilistId = id,
                malId = obj.int("idMal")?.takeIf { it > 0 },
                mediaType = resolvedType,
                title = displayTitle,
                romajiTitle = romaji,
                nativeTitle = nativeTitle,
                synonyms = synonyms,
                description = stripHtml(obj.string("description").orEmpty()),
                posterUrl = poster,
                backdropUrl = backdrop,
                episodes = totalEps,
                airedEpisodes = airedEps,
                chapters = chaptersCount,
                volumes = volumesCount,
                durationMinutes = obj.int("duration")?.coerceAtLeast(0) ?: 0,
                averageScore = obj.int("averageScore"),
                season = obj.string("season").orEmpty(),
                seasonYear = resolvedYear,
                startDate = startDateFormatted,
                format = obj.string("format").orEmpty(),
                status = obj.string("status").orEmpty(),
                genres = genres,
                studios = studios,
                cast = cast,
                streamingEpisodes = streamingEpisodes,
                isAdult = obj.bool("isAdult") ?: false,
                nextAiringEpisode = nextEp,
                nextAiringAtSec = (nextAiring?.get("airingAt") as? JsonPrimitive)?.longOrNull?.takeIf { it > 0 },
            )
        }

        private fun hasBlockedSafeGenre(genres: List<String>): Boolean =
            genres.any { g -> BLOCKED_GENRES_SAFE.any { blocked -> g.equals(blocked, ignoreCase = true) } }

        internal fun stripHtml(raw: String): String {
            if (raw.isBlank()) return ""
            var cleaned = raw
                .replace(Regex("(?i)<br\\s*/?>"), "\n")
                .replace(Regex("<[^>]+>"), "")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#039;", "'")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&rsquo;", "'")
                .replace("&lsquo;", "'")
                .replace("&rdquo;", "\"")
                .replace("&ldquo;", "\"")
                .replace("&mdash;", "—")
                .replace("&ndash;", "–")
                .replace("&hellip;", "...")
                .replace("&nbsp;", " ")
            cleaned = Regex("&#(\\d+);").replace(cleaned) { m ->
                m.groupValues[1].toIntOrNull()?.takeIf { it in 32..0x10FFFF }?.toChar()?.toString() ?: ""
            }
            cleaned = Regex("&#x([0-9a-fA-F]+);").replace(cleaned) { m ->
                m.groupValues[1].toIntOrNull(16)?.takeIf { it in 32..0x10FFFF }?.toChar()?.toString() ?: ""
            }
            return cleaned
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
