package com.aperture.app.data.repository

import com.aperture.app.data.logging.AppLogger
import com.aperture.app.domain.model.EpisodeMetadata
import com.aperture.app.domain.model.MediaCategory
import com.aperture.app.domain.model.MediaDetail
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * Fetches real episode titles for TV series and anime from free, unauthenticated
 * public metadata APIs (TVMaze for TV series & multi-season anime; Jikan/MAL for anime).
 */
@Singleton
class EpisodeMetadataRepository @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val appLogger: AppLogger,
) {
    private data class CachedTvMazeShow(
        val episodesBySeason: Map<Int, Map<Int, EpisodeMetadata>>,
        val expiresAtMs: Long,
    )

    private data class CachedJikanShow(
        val malId: Int,
        val episodes: MutableMap<Int, EpisodeMetadata>,
        val loadedPages: MutableSet<Int>,
        var perPage: Int,
        var lastPage: Int,
        var expiresAtMs: Long,
    )

    private val tvMazeCache = ConcurrentHashMap<String, CachedTvMazeShow>()
    private val jikanCache = ConcurrentHashMap<String, CachedJikanShow>()
    private val cacheTtlMs = 6 * 60 * 60 * 1000L
    private val negativeTtlMs = 15 * 60 * 1000L

    suspend fun getEpisodeTitlesForSeason(
        detail: MediaDetail,
        seasonNumber: Int,
        targetEpisodeHint: Int = 1,
    ): Map<Int, EpisodeMetadata> = withContext(Dispatchers.IO) {
        val rawTitle = detail.item.title.trim()
        if (rawTitle.isBlank()) return@withContext emptyMap()

        val safeSeason = seasonNumber.coerceAtLeast(1)
        val releaseYear = detail.item.releaseYear.trim().toIntOrNull()
        val isAnime = EpisodeMetadataMatcher.isAnime(detail)
        val totalSeasons = maxOf(detail.seasons.size, detail.totalSeasons, 1)
        val cleanTitle = EpisodeMetadataMatcher.cleanShowTitle(rawTitle)
        val baseTitle = EpisodeMetadataMatcher.stripSeasonSuffix(cleanTitle)
        val titleSeasonHint = EpisodeMetadataMatcher.extractSeasonNumber(cleanTitle)

        // Single-season anime listings on MovieBox usually mirror MAL's per-season entries.
        val preferJikanFirst = isAnime && totalSeasons <= 1

        try {
            if (preferJikanFirst) {
                val jikanQuery = cleanTitle.ifBlank { rawTitle }
                val jikan = fetchFromJikan(
                    query = jikanQuery,
                    fallbackQuery = detail.originalTitle.takeIf { it.isNotBlank() && it != rawTitle }
                        ?.let(EpisodeMetadataMatcher::cleanShowTitle),
                    targetYear = releaseYear,
                    seasonNumber = safeSeason,
                    targetEpisodeHint = targetEpisodeHint,
                )
                if (jikan.isNotEmpty()) return@withContext jikan

                val tvMaze = fetchFromTvMaze(
                    query = baseTitle.ifBlank { cleanTitle },
                    fallbackQuery = detail.originalTitle.takeIf { it.isNotBlank() }
                        ?.let { EpisodeMetadataMatcher.stripSeasonSuffix(EpisodeMetadataMatcher.cleanShowTitle(it)) },
                    targetYear = releaseYear,
                    requestedSeason = titleSeasonHint ?: safeSeason,
                    remapToSeason = safeSeason,
                )
                return@withContext tvMaze
            } else {
                val tvMaze = fetchFromTvMaze(
                    query = baseTitle.ifBlank { cleanTitle },
                    fallbackQuery = detail.originalTitle.takeIf { it.isNotBlank() }
                        ?.let { EpisodeMetadataMatcher.stripSeasonSuffix(EpisodeMetadataMatcher.cleanShowTitle(it)) },
                    targetYear = releaseYear,
                    requestedSeason = if (totalSeasons <= 1 && titleSeasonHint != null) titleSeasonHint else safeSeason,
                    remapToSeason = safeSeason,
                )
                if (tvMaze.isNotEmpty()) return@withContext tvMaze

                if (isAnime) {
                    val jikanQuery = if (safeSeason > 1 && titleSeasonHint == null) {
                        "$baseTitle Season $safeSeason"
                    } else {
                        cleanTitle.ifBlank { rawTitle }
                    }
                    return@withContext fetchFromJikan(
                        query = jikanQuery,
                        fallbackQuery = if (safeSeason == 1) detail.originalTitle.takeIf { it.isNotBlank() } else null,
                        targetYear = if (safeSeason > 1) null else releaseYear,
                        seasonNumber = safeSeason,
                        targetEpisodeHint = targetEpisodeHint,
                    )
                }
                return@withContext emptyMap()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (err: Throwable) {
            appLogger.w("EpisodeMetadataRepo", "Failed to load episode titles for '$rawTitle' S$safeSeason: ${err.message}")
            return@withContext emptyMap()
        }
    }

    private fun fetchFromTvMaze(
        query: String,
        fallbackQuery: String?,
        targetYear: Int?,
        requestedSeason: Int,
        remapToSeason: Int,
    ): Map<Int, EpisodeMetadata> {
        val cacheKey = "${EpisodeMetadataMatcher.normalize(query)}_${targetYear ?: 0}"
        val now = System.currentTimeMillis()
        tvMazeCache[cacheKey]?.let { cached ->
            if (now < cached.expiresAtMs) {
                return remapSeasonEntries(cached.episodesBySeason[requestedSeason].orEmpty(), remapToSeason)
            }
        }

        val showId = findTvMazeShowId(query, targetYear)
            ?: fallbackQuery?.takeIf { it.isNotBlank() && !it.equals(query, ignoreCase = true) }
                ?.let { findTvMazeShowId(it, targetYear) }

        if (showId == null) {
            tvMazeCache[cacheKey] = CachedTvMazeShow(emptyMap(), now + negativeTtlMs)
            return emptyMap()
        }

        val episodesJson = httpGetString("https://api.tvmaze.com/shows/$showId/episodes") ?: return emptyMap()
        val parsed = parseTvMazeEpisodes(episodesJson)
        tvMazeCache[cacheKey] = CachedTvMazeShow(parsed, now + cacheTtlMs)
        return remapSeasonEntries(parsed[requestedSeason].orEmpty(), remapToSeason)
    }

    private fun findTvMazeShowId(query: String, targetYear: Int?): Int? {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val body = httpGetString("https://api.tvmaze.com/search/shows?q=$encoded") ?: return null
        val arr = runCatching { json.parseToJsonElement(body).jsonArray }.getOrNull() ?: return null
        var bestId: Int? = null
        var bestScore = -1.0

        for (elem in arr.take(8)) {
            val showObj = (elem as? JsonObject)?.get("show") as? JsonObject ?: continue
            val id = showObj["id"]?.jsonPrimitive?.intOrNull ?: continue
            val name = showObj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val premiered = showObj["premiered"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val showYear = premiered.take(4).toIntOrNull()
            val score = EpisodeMetadataMatcher.scoreCandidate(
                query = query,
                candidateTitles = listOf(name),
                targetYear = targetYear,
                candidateYear = showYear,
            )
            if (score > bestScore) {
                bestScore = score
                bestId = id
            }
        }
        return if (bestScore >= EpisodeMetadataMatcher.MIN_MATCH_SCORE) bestId else null
    }

    private fun parseTvMazeEpisodes(rawJson: String): Map<Int, Map<Int, EpisodeMetadata>> {
        val arr = runCatching { json.parseToJsonElement(rawJson).jsonArray }.getOrNull() ?: return emptyMap()
        val bySeason = linkedMapOf<Int, MutableMap<Int, EpisodeMetadata>>()
        for (elem in arr) {
            val obj = elem as? JsonObject ?: continue
            val season = obj["season"]?.jsonPrimitive?.intOrNull ?: continue
            val number = obj["number"]?.jsonPrimitive?.intOrNull ?: continue
            val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (season <= 0 || number <= 0 || name.isBlank()) continue
            val airDate = obj["airdate"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val summaryRaw = obj["summary"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val summary = EpisodeMetadataMatcher.stripHtml(summaryRaw)
            bySeason.getOrPut(season) { linkedMapOf() }[number] = EpisodeMetadata(
                seasonNumber = season,
                episodeNumber = number,
                title = name,
                overview = summary,
                airDate = airDate,
            )
        }
        return bySeason
    }

    private fun fetchFromJikan(
        query: String,
        fallbackQuery: String?,
        targetYear: Int?,
        seasonNumber: Int,
        targetEpisodeHint: Int,
    ): Map<Int, EpisodeMetadata> {
        val cacheKey = "${EpisodeMetadataMatcher.normalize(query)}_${targetYear ?: 0}_s$seasonNumber"
        val now = System.currentTimeMillis()
        var cached = jikanCache[cacheKey]
        if (cached != null && now >= cached.expiresAtMs) {
            jikanCache.remove(cacheKey)
            cached = null
        }

        if (cached == null) {
            val malId = findJikanAnimeId(query, targetYear)
                ?: fallbackQuery?.takeIf { it.isNotBlank() && !it.equals(query, ignoreCase = true) }
                    ?.let { findJikanAnimeId(it, targetYear) }
            if (malId == null) {
                jikanCache[cacheKey] = CachedJikanShow(
                    malId = -1,
                    episodes = mutableMapOf(),
                    loadedPages = mutableSetOf(),
                    perPage = 100,
                    lastPage = 1,
                    expiresAtMs = now + negativeTtlMs,
                )
                return emptyMap()
            }
            cached = CachedJikanShow(
                malId = malId,
                episodes = ConcurrentHashMap(),
                loadedPages = ConcurrentHashMap.newKeySet(),
                perPage = 100,
                lastPage = 1,
                expiresAtMs = now + cacheTtlMs,
            )
            jikanCache[cacheKey] = cached
        }

        if (cached.malId <= 0) return emptyMap()

        // Always fetch page 1 first so we discover actual per_page & last_visible_page.
        if (1 !in cached.loadedPages) {
            loadJikanEpisodesPage(cached, page = 1, seasonNumber = seasonNumber)
        }

        val desiredPage = ((targetEpisodeHint.coerceAtLeast(1) - 1) / cached.perPage.coerceAtLeast(1)) + 1
        if (desiredPage in 2..cached.lastPage && desiredPage !in cached.loadedPages) {
            loadJikanEpisodesPage(cached, page = desiredPage, seasonNumber = seasonNumber)
        }

        return cached.episodes.toMap()
    }

    private fun findJikanAnimeId(query: String, targetYear: Int?): Int? {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val body = httpGetString("https://api.jikan.moe/v4/anime?q=$encoded&limit=6") ?: return null
        val dataArr = runCatching {
            json.parseToJsonElement(body).jsonObject["data"]?.jsonArray
        }.getOrNull() ?: return null

        var bestId: Int? = null
        var bestScore = -1.0

        for (elem in dataArr) {
            val obj = elem as? JsonObject ?: continue
            val malId = obj["mal_id"]?.jsonPrimitive?.intOrNull ?: continue
            val type = obj["type"]?.jsonPrimitive?.contentOrNull.orEmpty()
            // Avoid matching movies/music videos when looking up episodic series
            val typePenalty = when (type.lowercase()) {
                "movie", "music", "cm", "pv" -> -0.25
                "tv", "ona", "ova" -> 0.05
                else -> 0.0
            }
            val titles = buildList {
                obj["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let(::add)
                obj["title_english"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let(::add)
                (obj["title_synonyms"] as? JsonArray)?.forEach { syn ->
                    (syn as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }?.let(::add)
                }
            }
            val year = obj["year"]?.jsonPrimitive?.intOrNull
                ?: (obj["aired"] as? JsonObject)?.get("from")?.jsonPrimitive?.contentOrNull?.take(4)?.toIntOrNull()
            val score = EpisodeMetadataMatcher.scoreCandidate(
                query = query,
                candidateTitles = titles,
                targetYear = targetYear,
                candidateYear = year,
            ) + typePenalty

            if (score > bestScore) {
                bestScore = score
                bestId = malId
            }
        }
        return if (bestScore >= EpisodeMetadataMatcher.MIN_MATCH_SCORE) bestId else null
    }

    private fun loadJikanEpisodesPage(
        cached: CachedJikanShow,
        page: Int,
        seasonNumber: Int,
    ) {
        val body = httpGetString("https://api.jikan.moe/v4/anime/${cached.malId}/episodes?page=$page") ?: return
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return
        val pagination = root["pagination"] as? JsonObject
        val lastPage = pagination?.get("last_visible_page")?.jsonPrimitive?.intOrNull ?: page
        val perPage = (pagination?.get("items") as? JsonObject)?.get("per_page")?.jsonPrimitive?.intOrNull
        cached.lastPage = maxOf(cached.lastPage, lastPage)
        if (perPage != null && perPage > 0) {
            cached.perPage = perPage
        }

        val dataArr = root["data"] as? JsonArray ?: return
        for (elem in dataArr) {
            val obj = elem as? JsonObject ?: continue
            val epNum = obj["mal_id"]?.jsonPrimitive?.intOrNull ?: continue
            val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                .ifBlank { obj["title_romanji"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty() }
            if (epNum <= 0 || title.isBlank()) continue
            val aired = obj["aired"]?.jsonPrimitive?.contentOrNull?.take(10).orEmpty()
            val isFiller = obj["filler"]?.jsonPrimitive?.booleanOrNull == true
            val isRecap = obj["recap"]?.jsonPrimitive?.booleanOrNull == true
            cached.episodes[epNum] = EpisodeMetadata(
                seasonNumber = seasonNumber,
                episodeNumber = epNum,
                title = title,
                airDate = aired,
                isFiller = isFiller,
                isRecap = isRecap,
            )
        }
        cached.loadedPages.add(page)
    }

    private fun remapSeasonEntries(
        entries: Map<Int, EpisodeMetadata>,
        targetSeason: Int,
    ): Map<Int, EpisodeMetadata> {
        if (entries.isEmpty()) return emptyMap()
        return entries.mapValues { (_, ep) ->
            if (ep.seasonNumber == targetSeason) ep else ep.copy(seasonNumber = targetSeason)
        }
    }

    private fun httpGetString(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "ApertureAndroid/1.0")
            .get()
            .build()
        return okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            resp.body?.string()?.takeIf { it.isNotBlank() }
        }
    }
}

object EpisodeMetadataMatcher {
    const val MIN_MATCH_SCORE = 0.55

    private val bracketTagRegex = Regex("""[\(\[][^)\]]*(?:hindi|dub|sub|tamil|telugu|dual|audio|eng|4k|hd|uhd|cam|rip|\d{4})[^)\]]*[\)\]]""", RegexOption.IGNORE_CASE)
    private val trailingDashLangRegex = Regex("""\s*[-–|]\s*(?:hindi|english|tamil|telugu|dual audio|dubbed|subbed).*$""", RegexOption.IGNORE_CASE)
    private val seasonSuffixRegex = Regex("""(?:\s*[-–:]?\s*(?:season|part|cour|s)\s*(\d{1,2}))\s*$""", RegexOption.IGNORE_CASE)
    private val htmlTagRegex = Regex("""<[^>]+>""")
    private val nonAlnumRegex = Regex("""[^a-z0-9\s]+""")
    private val whitespaceRegex = Regex("""\s+""")

    fun isAnime(detail: MediaDetail): Boolean =
        detail.item.category == MediaCategory.ANIME ||
            detail.item.genres.any { it.contains("anim", ignoreCase = true) } ||
            detail.item.country.contains("Japan", ignoreCase = true)

    fun cleanShowTitle(raw: String): String =
        raw.replace(bracketTagRegex, " ")
            .replace(trailingDashLangRegex, "")
            .replace(whitespaceRegex, " ")
            .trim()

    fun stripSeasonSuffix(cleaned: String): String =
        cleaned.replace(seasonSuffixRegex, "").trim().ifBlank { cleaned }

    fun extractSeasonNumber(cleaned: String): Int? =
        seasonSuffixRegex.find(cleaned)?.groupValues?.getOrNull(1)?.toIntOrNull()

    fun normalize(text: String): String =
        text.lowercase()
            .replace(nonAlnumRegex, " ")
            .replace(whitespaceRegex, " ")
            .trim()

    fun stripHtml(html: String): String =
        html.replace(htmlTagRegex, "")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .trim()

    fun scoreCandidate(
        query: String,
        candidateTitles: List<String>,
        targetYear: Int?,
        candidateYear: Int?,
    ): Double {
        val normQuery = normalize(query)
        if (normQuery.isBlank() || candidateTitles.isEmpty()) return 0.0
        val queryTokens = normQuery.split(" ").filter { it.isNotBlank() }.toSet()

        var bestTitleScore = 0.0
        for (raw in candidateTitles) {
            val normCand = normalize(raw)
            if (normCand.isBlank()) continue
            val score = when {
                normCand == normQuery -> 1.0
                normCand.startsWith(normQuery) || normQuery.startsWith(normCand) -> {
                    val ratio = minOf(normQuery.length, normCand.length).toDouble() /
                        maxOf(normQuery.length, normCand.length).toDouble()
                    0.78 + 0.18 * ratio
                }
                else -> {
                    val candTokens = normCand.split(" ").filter { it.isNotBlank() }.toSet()
                    if (candTokens.isEmpty() || queryTokens.isEmpty()) {
                        0.0
                    } else {
                        val overlap = queryTokens.intersect(candTokens).size.toDouble()
                        val union = queryTokens.union(candTokens).size.toDouble()
                        overlap / union
                    }
                }
            }
            if (score > bestTitleScore) bestTitleScore = score
        }

        val yearBonus = when {
            targetYear == null || candidateYear == null -> 0.0
            targetYear == candidateYear -> 0.18
            abs(targetYear - candidateYear) == 1 -> 0.08
            abs(targetYear - candidateYear) >= 4 -> -0.15
            else -> 0.0
        }
        return bestTitleScore + yearBonus
    }
}
