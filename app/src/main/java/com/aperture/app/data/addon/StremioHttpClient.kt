package com.aperture.app.data.addon

import com.aperture.app.data.addon.StremioProtocolParser.str
import com.aperture.app.data.addon.StremioProtocolParser.strList
import com.aperture.app.data.logging.AppLogger
import com.aperture.app.domain.model.CastMember
import com.aperture.app.domain.model.ContentSafetyFilter
import com.aperture.app.domain.model.HomeSection
import com.aperture.app.domain.model.MediaCategory
import com.aperture.app.domain.model.MediaItem
import com.aperture.app.domain.model.SkipSegment
import com.aperture.app.domain.model.StreamSource
import com.aperture.app.domain.model.SubtitleTrack
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class StremioEpisodeItem(
    val videoId: String,
    val title: String,
    val season: Int,
    val episode: Int,
    val thumbnail: String = "",
    val overview: String = "",
    val released: String = "",
    val durationMinutes: Int = 0,
    val rating: String = "",
    val skipSegments: List<SkipSegment> = emptyList(),
    val streams: List<StreamSource> = emptyList(),
)

data class StremioMetaDetail(
    val id: String,
    val type: String,
    val title: String,
    val description: String,
    val posterUrl: String,
    val backdropUrl: String,
    val releaseYear: String,
    val genres: List<String>,
    val rating: String,
    val seasons: Map<Int, List<StremioEpisodeItem>>,
    val skipSegments: List<SkipSegment> = emptyList(),
    val defaultVideoId: String = "",
    val cast: List<String> = emptyList(),
    val director: List<String> = emptyList(),
    val castMembers: List<CastMember> = emptyList(),
    val runtimeMinutes: Int = 0,
    val contentRating: String = "",
)

data class StremioStreamsResult(
    val streams: List<StreamSource>,
    val subtitles: List<SubtitleTrack>,
    val hadTorrentOnlyStreams: Boolean = false,
    val skipSegments: List<SkipSegment> = emptyList(),
    val httpError: String? = null,
)

/**
 * Pure HTTPS REST JSON client for Stremio-protocol addons (catalog, meta, stream, subtitles).
 *
 * All requests inherit Aperture's singleton OkHttpClient (`TrackerBlockInterceptor`, DNT/Sec-GPC)
 * and validate addon URLs without executing any external JavaScript or binary code.
 */
@Singleton
class StremioHttpClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val appLogger: AppLogger,
) {

    suspend fun fetchHomeFeed(
        manifest: AddonManifest,
        allowNsfwContent: Boolean,
        allowedCategories: Set<AddonContentCategory>? = null,
    ): Pair<List<MediaItem>, List<HomeSection>> = coroutineScope {
        if (manifest.stremioConfigurationRequired) {
            return@coroutineScope emptyList<MediaItem>() to emptyList()
        }
        val catalogs = manifest.stremioCatalogs
            .filter {
                it.id.isNotBlank() &&
                    !it.requiresSearch &&
                    (!it.requiresGenre || it.genres.isNotEmpty()) &&
                    (allowedCategories == null || it.matchesCategories(allowedCategories))
            }
            .distinctBy { "${it.type}:${it.id}" }
            .take(MAX_HOME_CATALOGS)
        if (catalogs.isEmpty()) return@coroutineScope emptyList<MediaItem>() to emptyList()

        val fetched = catalogs.map { cat ->
            cat to async {
                val defaultGenre = if (cat.requiresGenre) cat.genres.firstOrNull() else null
                fetchCatalog(
                    manifest = manifest,
                    catalog = cat,
                    searchQuery = null,
                    genre = defaultGenre,
                    allowNsfwContent = allowNsfwContent,
                )
            }
        }
        val sections = mutableListOf<HomeSection>()
        fetched.forEach { (cat, deferred) ->
            val items = deferred.await().distinctBy { it.id }
            if (items.isNotEmpty()) {
                val label = cat.name.ifBlank {
                    "${cat.type.replaceFirstChar { it.uppercase() }} (${cat.id})"
                }
                sections.add(HomeSection(title = label, items = items))
            }
        }
        val banners = sections.flatMap { it.items }
            .distinctBy { it.id }
            .filter { it.backdropUrl.isNotBlank() || it.posterUrl.isNotBlank() }
            .take(6)
        banners to sections
    }

    suspend fun fetchCatalog(
        manifest: AddonManifest,
        catalog: StremioCatalogEntry,
        searchQuery: String? = null,
        genre: String? = null,
        skip: Int? = null,
        allowNsfwContent: Boolean,
    ): List<MediaItem> = withContext(Dispatchers.IO) {
        val url = StremioProtocolParser.buildCatalogUrl(
            baseUrl = manifest.baseUrl,
            catalog = catalog,
            searchQuery = searchQuery,
            genre = genre,
            skip = skip,
            querySuffix = manifest.stremioQuerySuffix,
        )
        val safeUrl = AddonValidator.validateAddonEndpointUrl(url) ?: return@withContext emptyList()
        val (body, _) = executeGetDetailed(safeUrl)
        if (body.isNullOrBlank()) return@withContext emptyList()
        parseCatalogMetas(body, allowNsfwContent)
    }

    suspend fun searchCatalogs(
        manifest: AddonManifest,
        query: String,
        allowNsfwContent: Boolean,
        skip: Int? = null,
        allowedCategories: Set<AddonContentCategory>? = null,
    ): List<MediaItem> = coroutineScope {
        val clean = query.trim()
        if (clean.isEmpty() || manifest.stremioConfigurationRequired) {
            return@coroutineScope emptyList()
        }
        val eligibleCatalogs = manifest.stremioCatalogs.filter {
            allowedCategories == null || it.matchesCategories(allowedCategories)
        }
        val searchable = eligibleCatalogs.filter { it.supportsSearch }
        val baseTargets = if (searchable.isNotEmpty()) {
            searchable.take(6)
        } else {
            eligibleCatalogs
                .distinctBy { it.type }
                .take(3)
        }
        val targets = if (skip != null && skip > 0) {
            baseTargets.filter { it.supportsSkip }
        } else {
            baseTargets
        }
        if (targets.isEmpty()) return@coroutineScope emptyList()

        targets.map { cat ->
            async {
                fetchCatalog(
                    manifest = manifest,
                    catalog = cat,
                    searchQuery = clean,
                    skip = skip?.takeIf { it > 0 },
                    allowNsfwContent = allowNsfwContent,
                )
            }
        }.awaitAll()
            .flatten()
            .distinctBy { "${it.detailPath}:${it.id}" }
    }

    suspend fun fetchMeta(
        manifest: AddonManifest,
        type: String,
        id: String,
        allowNsfwContent: Boolean,
    ): StremioMetaDetail? = withContext(Dispatchers.IO) {
        val base = manifest.baseUrl.trimEnd('/')
        val encType = StremioProtocolParser.encodeSegment(type.ifBlank { "movie" })
        val encId = StremioProtocolParser.encodeSegment(id)
        val url = StremioProtocolParser.appendQuerySuffix(
            "$base/meta/$encType/$encId.json",
            manifest.stremioQuerySuffix,
        )
        val safeUrl = AddonValidator.validateAddonEndpointUrl(url) ?: return@withContext null
        val (body, _) = executeGetDetailed(safeUrl)
        if (body.isNullOrBlank()) return@withContext null
        StremioProtocolParser.parseMetaDetail(
            body = body,
            fallbackType = type,
            fallbackId = id,
            allowNsfwContent = allowNsfwContent,
            json = json,
            manifest = manifest,
        )
    }

    suspend fun fetchStreams(
        manifest: AddonManifest,
        type: String,
        videoId: String,
    ): StremioStreamsResult = withContext(Dispatchers.IO) {
        if (manifest.stremioConfigurationRequired) {
            return@withContext StremioStreamsResult(
                streams = emptyList(),
                subtitles = emptyList(),
                httpError = "${manifest.name} requires configuration before use",
            )
        }
        val base = manifest.baseUrl.trimEnd('/')
        val encType = StremioProtocolParser.encodeSegment(type.ifBlank { "movie" })
        val encId = StremioProtocolParser.encodeSegment(videoId)
        val url = StremioProtocolParser.appendQuerySuffix(
            "$base/stream/$encType/$encId.json",
            manifest.stremioQuerySuffix,
        )
        val safeUrl = AddonValidator.validateAddonEndpointUrl(url)
            ?: return@withContext StremioStreamsResult(emptyList(), emptyList(), httpError = "Invalid addon URL")
        val (body, httpCode) = executeGetDetailed(safeUrl)
        if (body.isNullOrBlank()) {
            val errMsg = when (httpCode) {
                401, 403 -> "${manifest.name} denied access (HTTP $httpCode)"
                429 -> "${manifest.name} rate limited (HTTP 429)"
                in 500..599 -> "${manifest.name} server error (HTTP $httpCode)"
                null -> null
                else -> "${manifest.name} returned HTTP $httpCode"
            }
            return@withContext StremioStreamsResult(emptyList(), emptyList(), httpError = errMsg)
        }
        StremioProtocolParser.parseStreams(body = body, manifest = manifest, json = json)
    }

    suspend fun fetchSubtitles(
        manifest: AddonManifest,
        type: String,
        videoId: String,
        filename: String = "",
        videoSize: Long = 0L,
    ): List<SubtitleTrack> = withContext(Dispatchers.IO) {
        if (!manifest.supportsStremioSubtitles || manifest.stremioConfigurationRequired) {
            return@withContext emptyList()
        }
        if (!manifest.supportsStremioSubtitlesFor(type, videoId)) {
            return@withContext emptyList()
        }
        val url = StremioProtocolParser.buildSubtitlesUrl(
            baseUrl = manifest.baseUrl,
            type = type,
            videoId = videoId,
            filename = filename,
            videoSize = videoSize,
            querySuffix = manifest.stremioQuerySuffix,
        )
        val safeUrl = AddonValidator.validateAddonEndpointUrl(url) ?: return@withContext emptyList()
        val (body, _) = executeGetDetailed(safeUrl)
        if (body.isNullOrBlank()) return@withContext emptyList()
        parseSubtitleArray(body, manifest.id)
    }

    suspend fun resolveIdByTitle(
        catalogAddons: List<InstalledAddon>,
        title: String,
        isSeries: Boolean,
        year: String?,
        allowNsfwContent: Boolean,
        preferredPrefixes: List<String> = listOf("tt"),
    ): Pair<String, String>? {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return null
        val preferredType = if (isSeries) "series" else "movie"
        val normalizedPrefixes = preferredPrefixes
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() }
            .ifEmpty { listOf("tt") }

        val eligibleTargets = catalogAddons.flatMap { addon ->
            if (!addon.isEnabled || !addon.manifest.isStremioHttp || addon.manifest.stremioConfigurationRequired) {
                emptyList()
            } else {
                addon.manifest.stremioCatalogs
                    .filter { it.supportsSearch || it.type.equals(preferredType, ignoreCase = true) }
                    .sortedByDescending { it.type.equals(preferredType, ignoreCase = true) }
                    .take(2)
                    .map { cat -> addon.manifest to cat }
            }
        }
        if (eligibleTargets.isEmpty()) return null

        val resultRef = java.util.concurrent.atomic.AtomicReference<Pair<String, String>?>(null)
        val done = CompletableDeferred<Unit>()
        val sem = Semaphore(4)
        withTimeoutOrNull(4_000L) {
            coroutineScope {
                val worker = launch {
                    val jobs = eligibleTargets.map { (manifest, cat) ->
                        launch {
                            sem.withPermit {
                                if (done.isCompleted) return@withPermit
                                val results = fetchCatalog(
                                    manifest = manifest,
                                    catalog = cat,
                                    searchQuery = cleanTitle,
                                    allowNsfwContent = allowNsfwContent,
                                )
                                val best = results
                                    .filter { cand ->
                                        val lowerId = cand.id.lowercase(Locale.ROOT)
                                        normalizedPrefixes.any { lowerId.startsWith(it) }
                                    }
                                    .maxByOrNull { cand ->
                                        var score = 0
                                        if (cand.title.equals(cleanTitle, ignoreCase = true)) score += 100
                                        else if (cand.title.contains(cleanTitle, ignoreCase = true) ||
                                            cleanTitle.contains(cand.title, ignoreCase = true)
                                        ) {
                                            score += 60
                                        }
                                        if (!year.isNullOrBlank() && cand.releaseYear == year) score += 20
                                        score
                                    }
                                if (best != null) {
                                    val resolvedType = best.detailPath.ifBlank {
                                        stremioTypeForCategory(best.category, fallback = preferredType)
                                    }
                                    if (resultRef.compareAndSet(null, resolvedType to best.id)) {
                                        done.complete(Unit)
                                    }
                                }
                            }
                        }
                    }
                    jobs.joinAll()
                    done.complete(Unit)
                }
                done.await()
                worker.cancel()
            }
        }
        return resultRef.get()
    }

    suspend fun resolveImdbIdByTitle(
        catalogAddons: List<InstalledAddon>,
        title: String,
        isSeries: Boolean,
        year: String?,
        allowNsfwContent: Boolean,
    ): Pair<String, String>? = resolveIdByTitle(
        catalogAddons = catalogAddons,
        title = title,
        isSeries = isSeries,
        year = year,
        allowNsfwContent = allowNsfwContent,
        preferredPrefixes = listOf("tt"),
    )

    private fun parseCatalogMetas(body: String, allowNsfwContent: Boolean): List<MediaItem> {
        val root = runCatching { json.parseToJsonElement(body) }.getOrNull() as? JsonObject
            ?: return emptyList()
        val metas = (root["metas"] as? JsonArray)
            ?: (root["metasDetailed"] as? JsonArray)
            ?: return emptyList()
        return metas.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val id = obj.str("id")
            val title = obj.str("name").ifBlank { obj.str("title") }
            if (id.isBlank() || title.isBlank()) return@mapNotNull null
            val rawType = obj.str("type").lowercase(Locale.ROOT)
            val category = categoryForStremioType(rawType)
            val poster = StremioProtocolParser.sanitizeImageUrl(obj.str("poster"))
            val backdrop = StremioProtocolParser.sanitizeImageUrl(obj.str("background")).ifBlank { poster }
            val releaseYear = StremioProtocolParser.extractYear(obj.str("releaseInfo").ifBlank { obj.str("year") })
            val rating = obj.str("imdbRating").ifBlank { obj.str("rating") }
            val genres = (obj.strList("genres") + obj.strList("genre")).distinct()
            val item = MediaItem(
                id = id,
                detailPath = rawType.ifBlank { "movie" },
                title = title,
                description = obj.str("description").ifBlank { obj.str("overview") },
                posterUrl = poster,
                backdropUrl = backdrop,
                category = category,
                releaseYear = releaseYear,
                rating = rating,
                genres = genres,
                hasResource = true,
            )
            if (allowNsfwContent || ContentSafetyFilter.isSafe(item)) item else null
        }
    }

    internal fun parseMetaDetail(
        body: String,
        fallbackType: String,
        fallbackId: String,
        allowNsfwContent: Boolean,
    ): StremioMetaDetail? = StremioProtocolParser.parseMetaDetail(
        body = body,
        fallbackType = fallbackType,
        fallbackId = fallbackId,
        allowNsfwContent = allowNsfwContent,
        json = json,
    )

    internal fun parseStreams(body: String, manifest: AddonManifest): StremioStreamsResult =
        StremioProtocolParser.parseStreams(body = body, manifest = manifest, json = json)

    private fun parseSubtitleArray(body: String, addonId: String): List<SubtitleTrack> {
        val root = runCatching { json.parseToJsonElement(body) }.getOrNull() as? JsonObject
            ?: return emptyList()
        val subs = root["subtitles"] as? JsonArray ?: return emptyList()
        return subs.mapIndexedNotNull { idx, elem ->
            val obj = elem as? JsonObject ?: return@mapIndexedNotNull null
            val subUrl = AddonValidator.validateAddonEndpointUrl(
                StremioProtocolParser.normalizeUrl(obj.str("url")),
            ) ?: return@mapIndexedNotNull null
            val lang = obj.str("lang").ifBlank { "en" }
            SubtitleTrack(
                id = "${addonId}_extsub_$idx",
                languageCode = lang,
                languageName = StremioProtocolParser.humanLanguageName(lang, obj.str("label")),
                url = subUrl,
            )
        }.distinctBy { it.url }
    }

    private fun executeGetDetailed(url: String): Pair<String?, Int?> = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", STREMIO_USER_AGENT)
            .get()
            .build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                appLogger.w(TAG, "Stremio HTTP ${resp.code} (${url.substringBefore('?')})")
                return@use null to resp.code
            }
            val body = resp.body?.string().orEmpty()
            body.takeIf { it.isNotBlank() } to resp.code
        }
    }.onFailure { err ->
        appLogger.w(TAG, "Stremio HTTP request failed (${url.substringBefore('?')}): ${err.javaClass.simpleName}")
    }.getOrDefault(null to null)

    companion object {
        private const val TAG = "StremioHttpClient"
        private const val MAX_HOME_CATALOGS = 24
        private const val STREMIO_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

        internal fun formatVideoId(
            baseId: String,
            season: Int,
            episode: Int,
            isSeries: Boolean,
        ): String = StremioProtocolParser.formatVideoId(baseId, season, episode, isSeries)

        internal fun parseStreams(
            body: String,
            manifest: AddonManifest,
            json: Json,
        ): StremioStreamsResult = StremioProtocolParser.parseStreams(body, manifest, json)

        internal fun buildCatalogUrl(
            baseUrl: String,
            catalog: StremioCatalogEntry,
            searchQuery: String? = null,
            genre: String? = null,
            skip: Int? = null,
            querySuffix: String = "",
        ): String = StremioProtocolParser.buildCatalogUrl(
            baseUrl = baseUrl,
            catalog = catalog,
            searchQuery = searchQuery,
            genre = genre,
            skip = skip,
            querySuffix = querySuffix,
        )

        internal fun buildSubtitlesUrl(
            baseUrl: String,
            type: String,
            videoId: String,
            filename: String = "",
            videoSize: Long = 0L,
            querySuffix: String = "",
        ): String = StremioProtocolParser.buildSubtitlesUrl(
            baseUrl = baseUrl,
            type = type,
            videoId = videoId,
            filename = filename,
            videoSize = videoSize,
            querySuffix = querySuffix,
        )

        internal fun sanitizeImageUrl(raw: String): String =
            StremioProtocolParser.sanitizeImageUrl(raw)

        internal fun extractYear(raw: String): String =
            StremioProtocolParser.extractYear(raw)

        internal fun parseDurationMinutes(raw: String): Int =
            StremioProtocolParser.parseDurationMinutes(raw)

        internal fun parseMetaDetail(
            body: String,
            fallbackType: String,
            fallbackId: String,
            allowNsfwContent: Boolean,
            json: Json,
        ): StremioMetaDetail? = StremioProtocolParser.parseMetaDetail(
            body = body,
            fallbackType = fallbackType,
            fallbackId = fallbackId,
            allowNsfwContent = allowNsfwContent,
            json = json,
        )

        fun categoryForStremioType(type: String): MediaCategory = when (type.trim().lowercase(Locale.ROOT)) {
            "movie" -> MediaCategory.MOVIE
            "anime" -> MediaCategory.ANIME
            "manga", "comic", "manhwa", "manhua" -> MediaCategory.MANGA
            "novel", "book" -> MediaCategory.NOVEL
            "sport", "sports", "live", "livetv", "highlight", "highlights", "replay", "replays", "match", "channel", "iptv" -> MediaCategory.SPORTS
            "series", "tv", "other", "podcast" -> MediaCategory.TV_SERIES
            else -> MediaCategory.TV_SERIES
        }

        fun stremioTypeForCategory(category: MediaCategory, fallback: String = "movie"): String = when (category) {
            MediaCategory.MOVIE -> "movie"
            MediaCategory.ANIME, MediaCategory.TV_SERIES -> "series"
            MediaCategory.SPORTS -> "tv"
            else -> fallback
        }
    }
}
