package com.aperture.app.data.provider

import com.aperture.app.data.addon.AddonManifest
import com.aperture.app.data.addon.AddonProviderEntry
import com.aperture.app.data.addon.AddonRepository
import com.aperture.app.data.addon.AddonValidator
import com.aperture.app.data.addon.NuvioJsRunner
import com.aperture.app.data.addon.RestEmbedAddonClient
import com.aperture.app.data.addon.StremioHttpClient
import com.aperture.app.data.local.ProviderDao
import com.aperture.app.data.local.ProviderEntity
import com.aperture.app.data.remote.MediaApiConfig
import com.aperture.app.data.remote.MediaHttpClient
import com.aperture.app.data.remote.model.H5CaptionDataModel
import com.aperture.app.domain.model.ProviderResolutionResult
import com.aperture.app.domain.model.SkipSegment
import com.aperture.app.domain.model.SkipSegmentType
import com.aperture.app.domain.model.StreamSource
import com.aperture.app.domain.model.SubtitleTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

interface PlaybackProvider {
    val id: String
    val name: String
    suspend fun resolveStreams(
        subjectId: String,
        detailPath: String,
        season: Int,
        episode: Int,
        title: String,
    ): ProviderResolutionResult
}

class BuiltInMediaProvider(
    override val id: String,
    override val name: String,
    private val httpClient: MediaHttpClient,
) : PlaybackProvider {

    override suspend fun resolveStreams(
        subjectId: String,
        detailPath: String,
        season: Int,
        episode: Int,
        title: String,
    ): ProviderResolutionResult = runCatching {
        val streams = mutableListOf<StreamSource>()
        val subtitles = mutableListOf<SubtitleTrack>()

        val slug = detailPath.ifBlank { subjectId }
        val se = if (season > 0) season else 0
        val ep = if (episode > 0) episode else 0

        var playResult = runCatching {
            httpClient.resolvePlay(subjectId, slug, se, ep)
        }.getOrNull()

        // Fallback to movie se=0, ep=0 if episode query returned no resource
        if ((playResult == null || !playResult.data.hasResource) && (se != 0 || ep != 0)) {
            val fallback = runCatching {
                httpClient.resolvePlay(subjectId, slug, 0, 0)
            }.getOrNull()
            if (fallback != null && fallback.data.hasResource) {
                playResult = fallback
            }
        }

        val data = playResult?.data
        val referer = playResult?.referer.orEmpty()
        val streamHeaders = buildMap {
            put("User-Agent", MediaApiConfig.USER_AGENT)
            if (referer.isNotBlank()) put("Referer", referer)
        }

        if (data != null) {
            val allPlayStreams = data.streams + data.hls + data.dash
            allPlayStreams.filter { it.url.isNotBlank() }.forEach { s ->
                val normalizedUrl = if (s.url.startsWith("//")) "https:${s.url}" else s.url
                val resInt = s.resolutions.filter { it.isDigit() }.toIntOrNull() ?: 720
                streams.add(
                    StreamSource(
                        id = "${id}_${s.id}_${resInt}",
                        url = normalizedUrl,
                        qualityLabel = if (resInt > 0) "${resInt}p" else s.resolutions.ifBlank { "Auto" },
                        resolution = resInt,
                        format = s.format.ifBlank {
                            when {
                                normalizedUrl.contains(".m3u8") -> "HLS"
                                normalizedUrl.contains(".mpd") -> "DASH"
                                else -> "MP4"
                            }
                        },
                        sizeBytes = s.size.toLongOrNull() ?: 0L,
                        codec = s.codecName,
                        providerId = id,
                        providerName = name,
                        headers = streamHeaders,
                    )
                )
            }
        }

        val firstCaptionSource = data?.streams?.firstOrNull { it.id.isNotBlank() }
            ?: data?.dash?.firstOrNull { it.id.isNotBlank() }
            ?: data?.hls?.firstOrNull { it.id.isNotBlank() }
        val firstStreamId = firstCaptionSource?.id
        val firstStreamFormat = when {
            firstCaptionSource == null -> "MP4"
            firstCaptionSource.format.isNotBlank() -> firstCaptionSource.format
            data?.dash?.contains(firstCaptionSource) == true -> "DASH"
            data?.hls?.contains(firstCaptionSource) == true -> "HLS"
            else -> "MP4"
        }

        if (!firstStreamId.isNullOrBlank()) {
            val captionsData = runCatching {
                httpClient.get(
                    path = MediaApiConfig.CAPTION_PATH,
                    params = mapOf(
                        "format" to firstStreamFormat,
                        "id" to firstStreamId,
                        "subjectId" to subjectId,
                        "detailPath" to slug,
                    ),
                    serializer = H5CaptionDataModel.serializer(),
                    useCache = true,
                )
            }.getOrNull() ?: runCatching {
                httpClient.get(
                    path = MediaApiConfig.CAPTION_PATH,
                    params = mapOf(
                        "id" to firstStreamId,
                        "subjectId" to subjectId,
                        "detailPath" to slug,
                    ),
                    serializer = H5CaptionDataModel.serializer(),
                    useCache = true,
                )
            }.getOrNull()

            captionsData?.captions?.forEach { cap ->
                if (cap.url.isNotBlank()) {
                    val normalizedSubUrl = if (cap.url.startsWith("//")) "https:${cap.url}" else cap.url
                    subtitles.add(
                        SubtitleTrack(
                            id = cap.id,
                            languageCode = cap.lan,
                            languageName = cap.lanName.ifBlank { cap.lan.uppercase() },
                            url = normalizedSubUrl,
                            delayMs = cap.delay,
                        )
                    )
                }
            }
        }

        val dedupedStreams = streams
            .distinctBy { it.url }
            .sortedByDescending { it.resolution }

        val parsedSkipSegments = data?.skipSegments.orEmpty().mapNotNull { seg ->
            parseSkipSegment(seg.type, seg.startMs, seg.endMs, seg.startSec, seg.endSec, seg.label)
        }

        ProviderResolutionResult(
            providerId = id,
            providerName = name,
            streams = dedupedStreams,
            subtitles = subtitles.distinctBy { it.url },
            skipSegments = parsedSkipSegments,
            error = if (dedupedStreams.isEmpty()) "No playable streams returned" else null,
        )
    }.getOrElse { err ->
        ProviderResolutionResult(
            providerId = id,
            providerName = name,
            streams = emptyList(),
            subtitles = emptyList(),
            error = err.message ?: "Provider error",
        )
    }
}

@Serializable
private data class CustomProviderResponse(
    val streams: List<CustomStreamEntry> = emptyList(),
    val subtitles: List<CustomSubtitleEntry> = emptyList(),
    val skipSegments: List<CustomSkipEntry> = emptyList(),
)

@Serializable
private data class CustomSkipEntry(
    val type: String = "",
    val startMs: Long = 0L,
    val endMs: Long = 0L,
    val startSec: Double = 0.0,
    val endSec: Double = 0.0,
    val label: String = "",
)

@Serializable
private data class CustomStreamEntry(
    val url: String = "",
    val quality: String = "Auto",
    val resolution: Int = 720,
    val format: String = "MP4",
)

@Serializable
private data class CustomSubtitleEntry(
    val url: String = "",
    val language: String = "en",
    val label: String = "English",
)

private fun parseSkipSegment(
    rawType: String,
    startMs: Long,
    endMs: Long,
    startSec: Double,
    endSec: Double,
    label: String,
): SkipSegment? {
    val resolvedStart = if (startMs > 0L) startMs else (startSec * 1000.0).toLong()
    val resolvedEnd = if (endMs > 0L) endMs else (endSec * 1000.0).toLong()
    if (resolvedEnd <= resolvedStart || resolvedEnd <= 0L) return null
    val segType = when (rawType.trim().lowercase()) {
        "intro", "op", "opening" -> SkipSegmentType.INTRO
        "recap" -> SkipSegmentType.RECAP
        "outro", "ed", "ending" -> SkipSegmentType.OUTRO
        "credits" -> SkipSegmentType.CREDITS
        else -> return null
    }
    return SkipSegment(
        type = segType,
        startMs = resolvedStart.coerceAtLeast(0L),
        endMs = resolvedEnd,
        label = label.ifBlank { segType.defaultLabel },
    )
}

class CustomJsonProvider(
    override val id: String,
    override val name: String,
    private val templateUrl: String,
    private val okHttpClient: OkHttpClient,
    private val json: Json,
) : PlaybackProvider {

    override suspend fun resolveStreams(
        subjectId: String,
        detailPath: String,
        season: Int,
        episode: Int,
        title: String,
    ): ProviderResolutionResult = withContext(Dispatchers.IO) {
        runCatching {
            val resolvedUrl = templateUrl
                .replace("{id}", subjectId)
                .replace("{subjectId}", subjectId)
                .replace("{slug}", detailPath)
                .replace("{season}", season.toString())
                .replace("{episode}", episode.toString())
                .replace("{title}", java.net.URLEncoder.encode(title, "UTF-8"))

            val req = Request.Builder().url(resolvedUrl).get().build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext ProviderResolutionResult(
                        providerId = id,
                        providerName = name,
                        streams = emptyList(),
                        subtitles = emptyList(),
                        error = "HTTP ${resp.code}",
                    )
                }
                val body = resp.body?.string().orEmpty()
                val parsed = json.decodeFromString(CustomProviderResponse.serializer(), body)
                val streams = parsed.streams.filter { it.url.isNotBlank() }.mapIndexed { idx, entry ->
                    StreamSource(
                        id = "${id}_custom_$idx",
                        url = entry.url,
                        qualityLabel = entry.quality,
                        resolution = entry.resolution,
                        format = entry.format,
                        providerId = id,
                        providerName = name,
                    )
                }
                val subs = parsed.subtitles.filter { it.url.isNotBlank() }.mapIndexed { idx, sub ->
                    SubtitleTrack(
                        id = "${id}_sub_$idx",
                        languageCode = sub.language,
                        languageName = sub.label,
                        url = sub.url,
                    )
                }
                val skipSegs = parsed.skipSegments.mapNotNull { seg ->
                    parseSkipSegment(seg.type, seg.startMs, seg.endMs, seg.startSec, seg.endSec, seg.label)
                }
                ProviderResolutionResult(
                    providerId = id,
                    providerName = name,
                    streams = streams,
                    subtitles = subs,
                    skipSegments = skipSegs,
                )
            }
        }.getOrElse { err ->
            ProviderResolutionResult(
                providerId = id,
                providerName = name,
                streams = emptyList(),
                subtitles = emptyList(),
                error = err.message ?: "Custom provider error",
            )
        }
    }
}

class StremioAddonPlaybackProvider(
    private val manifest: AddonManifest,
    private val stremioClient: StremioHttpClient,
    private val resolvedImdbPair: Pair<String, String>?,
) : PlaybackProvider {
    override val id: String = manifest.id
    override val name: String = "${manifest.resolvedEcosystem.displayName} • ${manifest.name}"

    override suspend fun resolveStreams(
        subjectId: String,
        detailPath: String,
        season: Int,
        episode: Int,
        title: String,
    ): ProviderResolutionResult = runCatching {
        val isSeries = season > 0 && episode > 0
        val defaultType = when {
            isSeries -> "series"
            detailPath in setOf("movie", "series", "anime") -> detailPath
            else -> "movie"
        }

        val targetBaseId: String
        val targetType: String
        if (subjectId.startsWith("tt", ignoreCase = true) ||
            manifest.stremioIdPrefixes.any { subjectId.startsWith(it, ignoreCase = true) } ||
            manifest.stremioIdPrefixes.isEmpty()
        ) {
            targetBaseId = subjectId
            targetType = defaultType
        } else if (resolvedImdbPair != null) {
            targetType = resolvedImdbPair.first
            targetBaseId = resolvedImdbPair.second
        } else {
            return@runCatching ProviderResolutionResult(
                providerId = id,
                providerName = name,
                streams = emptyList(),
                subtitles = emptyList(),
                error = "No matching ID for $name",
            )
        }

        val videoId = if (isSeries && !targetBaseId.contains(':')) {
            "$targetBaseId:$season:$episode"
        } else {
            targetBaseId
        }

        val streamsResult = stremioClient.fetchStreams(manifest, targetType, videoId)
        val externalSubs = if (manifest.supportsStremioSubtitles) {
            stremioClient.fetchSubtitles(manifest, targetType, videoId)
        } else {
            emptyList()
        }
        val allSubs = (streamsResult.subtitles + externalSubs).distinctBy { it.url }

        ProviderResolutionResult(
            providerId = id,
            providerName = name,
            streams = streamsResult.streams,
            subtitles = allSubs,
            error = when {
                streamsResult.streams.isNotEmpty() -> null
                streamsResult.hadTorrentOnlyStreams -> "$name returned P2P torrent-only results (HTTP/HTTPS streams required)"
                else -> "No playable streams returned by $name"
            },
        )
    }.getOrElse { err ->
        ProviderResolutionResult(
            providerId = id,
            providerName = name,
            streams = emptyList(),
            subtitles = emptyList(),
            error = err.message ?: "$name error",
        )
    }
}

class RestBridgePlaybackProvider(
    private val manifest: AddonManifest,
    private val restEmbedAddonClient: RestEmbedAddonClient,
) : PlaybackProvider {
    override val id: String = manifest.id
    override val name: String = "${manifest.resolvedEcosystem.displayName} • ${manifest.name}"

    override suspend fun resolveStreams(
        subjectId: String,
        detailPath: String,
        season: Int,
        episode: Int,
        title: String,
    ): ProviderResolutionResult = restEmbedAddonClient.fetchBridgeStreams(
        manifest = manifest,
        subjectId = subjectId,
        season = season,
        episode = episode,
        title = title,
    ) ?: ProviderResolutionResult(
        providerId = id,
        providerName = name,
        streams = emptyList(),
        subtitles = emptyList(),
        error = "No stream endpoint configured on ${manifest.name}",
    )
}

@Singleton
class PlaybackProviderManager @Inject constructor(
    private val providerDao: ProviderDao,
    private val httpClient: MediaHttpClient,
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val addonRepository: AddonRepository,
    private val stremioHttpClient: StremioHttpClient,
    private val restEmbedAddonClient: RestEmbedAddonClient,
    private val nuvioJsRunner: NuvioJsRunner,
) {
    fun observeProviders(): Flow<List<ProviderEntity>> = providerDao.observeProviders()

    suspend fun ensureDefaultProviders() {
        // Remove legacy hardcoded built-in provider rows so playback stays strictly addon-driven.
        providerDao.delete("builtin_primary")
    }

    suspend fun addProvider(name: String, baseUrl: String, type: String) {
        val cleanId = "custom_${System.currentTimeMillis()}"
        providerDao.upsert(
            ProviderEntity(
                id = cleanId,
                name = name.trim(),
                baseUrl = baseUrl.trim(),
                type = type,
                isEnabled = true,
                priority = 10,
            )
        )
    }

    suspend fun setProviderEnabled(id: String, enabled: Boolean) {
        providerDao.setEnabled(id, enabled)
    }

    suspend fun removeProvider(id: String) {
        providerDao.delete(id)
    }

    suspend fun resolveAll(
        subjectId: String,
        detailPath: String,
        season: Int,
        episode: Int,
        title: String,
    ): List<ProviderResolutionResult> = coroutineScope {
        ensureDefaultProviders()
        val enabledAddons = addonRepository.getEnabledAddons()
        val activeCatalog = addonRepository.getActiveCatalogAddon()
        val addonProviders = listOfNotNull(activeCatalog).map { installed ->
            BuiltInMediaProvider(
                id = installed.manifest.id,
                name = "${installed.manifest.resolvedEcosystem.displayName} • ${installed.manifest.name}",
                httpClient = httpClient,
            )
        }

        val stremioStreamAddons = enabledAddons.filter { it.manifest.supportsStremioStream }
        val hasRepoStreamAddons = enabledAddons.any { it.manifest.providers.any { p -> p.isEnabled } || it.manifest.isProviderRepo }
        val resolvedImdbPair = if (
            (stremioStreamAddons.isNotEmpty() || hasRepoStreamAddons) &&
            !subjectId.startsWith("tt", ignoreCase = true) &&
            title.isNotBlank()
        ) {
            val stremioCatalogAddons = enabledAddons.filter {
                it.manifest.isStremioHttp && it.manifest.stremioCatalogs.isNotEmpty()
            }
            if (stremioCatalogAddons.isNotEmpty()) {
                stremioHttpClient.resolveImdbIdByTitle(
                    catalogAddons = stremioCatalogAddons,
                    title = title,
                    isSeries = season > 0 && episode > 0,
                    year = null,
                    allowNsfwContent = true,
                )
            } else {
                null
            }
        } else {
            null
        }

        val stremioProviders = stremioStreamAddons.map { addon ->
            StremioAddonPlaybackProvider(
                manifest = addon.manifest,
                stremioClient = stremioHttpClient,
                resolvedImdbPair = resolvedImdbPair,
            )
        }

        val bridgeProviders = enabledAddons
            .filter { it.manifest.supportsRestStreamBridge && it.manifest.id != activeCatalog?.manifest?.id }
            .map { addon ->
                RestBridgePlaybackProvider(
                    manifest = addon.manifest,
                    restEmbedAddonClient = restEmbedAddonClient,
                )
            }

        val customProviders = providerDao.getEnabledProviders()
            .filterNot { it.id == "builtin_primary" || it.type == "BUILTIN_PRIMARY" }
            .map { entity ->
                when (entity.type) {
                    "CUSTOM_HOST" -> BuiltInMediaProvider(
                        id = entity.id,
                        name = entity.name,
                        httpClient = httpClient,
                    )
                    else -> CustomJsonProvider(
                        id = entity.id,
                        name = entity.name,
                        templateUrl = entity.baseUrl,
                        okHttpClient = okHttpClient,
                        json = json,
                    )
                }
            }

        val repoResults = resolveProviderRepoAddons(
            enabledAddons = enabledAddons.map { it.manifest },
            subjectId = resolvedImdbPair?.second ?: subjectId,
            season = season,
            episode = episode,
            title = title,
        )

        val allProviders = addonProviders + stremioProviders + bridgeProviders + customProviders
        if (allProviders.isEmpty() && repoResults.isEmpty()) {
            return@coroutineScope listOf(
                ProviderResolutionResult(
                    providerId = "none",
                    providerName = "No streaming addon",
                    streams = emptyList(),
                    subtitles = emptyList(),
                    error = "No streaming addon enabled. Install a Stremio, Nuvio, CloudStream, Zangetsu, or Aperture addon in Settings → Addons.",
                )
            )
        }

        val providerResults = allProviders.map { provider ->
            async {
                provider.resolveStreams(subjectId, detailPath, season, episode, title)
            }
        }.awaitAll()

        providerResults + repoResults
    }

    suspend fun resolveProviderRepoAddons(
        enabledAddons: List<AddonManifest>,
        subjectId: String,
        season: Int,
        episode: Int,
        title: String,
    ): List<ProviderResolutionResult> = coroutineScope {
        val jsSemaphore = Semaphore(6)
        val tasks = mutableListOf<kotlinx.coroutines.Deferred<ProviderResolutionResult>>()
        val cs3MetadataOnlyNames = mutableListOf<String>()

        for (manifest in enabledAddons) {
            val enabledEntries = manifest.providers.filter { it.isEnabled }
            if (enabledEntries.isEmpty() && !manifest.isProviderRepo) continue
            val entriesToRun = if (enabledEntries.isNotEmpty()) enabledEntries else manifest.resolvedProviders.filter { it.isEnabled }

            for (entry in entriesToRun) {
                when {
                    entry.format.equals("js", ignoreCase = true) || entry.inlineScript.isNotBlank() -> {
                        tasks.add(
                            async {
                                jsSemaphore.withPermit {
                                    nuvioJsRunner.resolveProviderStreams(
                                        manifest = manifest,
                                        provider = entry,
                                        subjectId = subjectId,
                                        season = season,
                                        episode = episode,
                                        title = title,
                                    )
                                }
                            },
                        )
                    }
                    entry.streamPath.isNotBlank() -> {
                        val subBase = entry.sourceUrl.takeIf { it.isNotBlank() }?.let {
                            AddonValidator.validateAddonEndpointUrl(it)?.substringBeforeLast('/')
                        } ?: manifest.baseUrl
                        val subManifest = manifest.copy(
                            id = "${manifest.id}.${entry.id}",
                            name = entry.name,
                            baseUrl = subBase,
                            endpoints = manifest.endpoints.copy(streamPath = entry.streamPath),
                        )
                        tasks.add(
                            async {
                                restEmbedAddonClient.fetchBridgeStreams(
                                    manifest = subManifest,
                                    subjectId = subjectId,
                                    season = season,
                                    episode = episode,
                                    title = title,
                                ) ?: ProviderResolutionResult(
                                    providerId = "${manifest.id}:${entry.id}",
                                    providerName = "${manifest.resolvedEcosystem.displayName} • ${entry.name}",
                                    streams = emptyList(),
                                    subtitles = emptyList(),
                                    error = "No streams returned by ${entry.name}",
                                )
                            },
                        )
                    }
                    entry.format.equals("stremio", ignoreCase = true) && entry.sourceUrl.isNotBlank() -> {
                        val base = entry.sourceUrl.removeSuffix("/manifest.json").trimEnd('/')
                        val subManifest = manifest.copy(
                            id = "${manifest.id}.${entry.id}",
                            name = entry.name,
                            type = AddonManifest.TYPE_STREMIO_HTTP,
                            baseUrl = base,
                            stremioResources = listOf("stream"),
                        )
                        tasks.add(
                            async {
                                val isSeries = season > 0 && episode > 0
                                val type = if (isSeries) "series" else "movie"
                                val videoId = if (isSeries && !subjectId.contains(':')) "$subjectId:$season:$episode" else subjectId
                                val res = stremioHttpClient.fetchStreams(subManifest, type, videoId)
                                ProviderResolutionResult(
                                    providerId = "${manifest.id}:${entry.id}",
                                    providerName = "${manifest.resolvedEcosystem.displayName} • ${entry.name}",
                                    streams = res.streams,
                                    subtitles = res.subtitles,
                                    error = if (res.streams.isEmpty()) "No streams returned by ${entry.name}" else null,
                                )
                            },
                        )
                    }
                    entry.format.equals("cs3", ignoreCase = true) -> {
                        cs3MetadataOnlyNames.add(entry.name)
                    }
                }
            }
        }

        val resolved = tasks.awaitAll().toMutableList()
        if (cs3MetadataOnlyNames.isNotEmpty() && resolved.none { it.streams.isNotEmpty() }) {
            val preview = cs3MetadataOnlyNames.take(3).joinToString(", ")
            val extra = if (cs3MetadataOnlyNames.size > 3) " +${cs3MetadataOnlyNames.size - 3} more" else ""
            resolved.add(
                ProviderResolutionResult(
                    providerId = "cloudstream_cs3_meta",
                    providerName = "CloudStream • $preview$extra",
                    streams = emptyList(),
                    subtitles = emptyList(),
                    error = "CloudStream package ($preview$extra) has no direct stream endpoint yet; pair with an HTTP, Stremio, or Nuvio JS provider to resolve streams.",
                ),
            )
        }
        resolved
    }
}
