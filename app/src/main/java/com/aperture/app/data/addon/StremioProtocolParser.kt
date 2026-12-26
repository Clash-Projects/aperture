package com.aperture.app.data.addon

import com.aperture.app.domain.model.CastMember
import com.aperture.app.domain.model.ContentSafetyFilter
import com.aperture.app.domain.model.MediaItem
import com.aperture.app.domain.model.SkipSegment
import com.aperture.app.domain.model.SkipSegmentParser
import com.aperture.app.domain.model.StreamSource
import com.aperture.app.domain.model.SubtitleTrack
import com.aperture.app.domain.model.deduplicatedByName
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

internal object StremioProtocolParser {

    private val HOP_BY_HOP_HEADERS = setOf(
        "host",
        "content-length",
        "connection",
        "accept-encoding",
        "transfer-encoding",
    )

    private val ANIME_PREFIXES = setOf("kitsu:", "mal:", "anilist:", "anidb:")
    private val SEASON_EP_PREFIXES = setOf("tmdb:", "tvdb:", "imdb:")

    private val ISO_LANGUAGE_NAMES = mapOf(
        "en" to "English", "eng" to "English",
        "es" to "Spanish", "spa" to "Spanish",
        "fr" to "French", "fra" to "French", "fre" to "French",
        "de" to "German", "deu" to "German", "ger" to "German",
        "it" to "Italian", "ita" to "Italian",
        "pt" to "Portuguese", "por" to "Portuguese", "pob" to "Portuguese (BR)", "pb" to "Portuguese (BR)",
        "ru" to "Russian", "rus" to "Russian",
        "ja" to "Japanese", "jpn" to "Japanese",
        "ko" to "Korean", "kor" to "Korean",
        "zh" to "Chinese", "zho" to "Chinese", "chi" to "Chinese", "chs" to "Chinese (Simplified)", "cht" to "Chinese (Traditional)",
        "hi" to "Hindi", "hin" to "Hindi",
        "ar" to "Arabic", "ara" to "Arabic",
        "tr" to "Turkish", "tur" to "Turkish",
        "pl" to "Polish", "pol" to "Polish",
        "nl" to "Dutch", "nld" to "Dutch", "dut" to "Dutch",
        "id" to "Indonesian", "ind" to "Indonesian",
        "vi" to "Vietnamese", "vie" to "Vietnamese",
        "th" to "Thai", "tha" to "Thai",
        "sv" to "Swedish", "swe" to "Swedish",
        "no" to "Norwegian", "nor" to "Norwegian",
        "da" to "Danish", "dan" to "Danish",
        "fi" to "Finnish", "fin" to "Finnish",
        "el" to "Greek", "ell" to "Greek", "gre" to "Greek",
        "he" to "Hebrew", "heb" to "Hebrew",
        "cs" to "Czech", "ces" to "Czech", "cze" to "Czech",
        "ro" to "Romanian", "ron" to "Romanian", "rum" to "Romanian",
        "hu" to "Hungarian", "hun" to "Hungarian",
        "uk" to "Ukrainian", "ukr" to "Ukrainian",
        "bg" to "Bulgarian", "bul" to "Bulgarian",
        "hr" to "Croatian", "hrv" to "Croatian",
        "fa" to "Persian", "fas" to "Persian", "per" to "Persian",
        "ms" to "Malay", "msa" to "Malay", "may" to "Malay",
        "tl" to "Tagalog", "tgl" to "Tagalog", "fil" to "Filipino",
        "ta" to "Tamil", "tam" to "Tamil",
        "te" to "Telugu", "tel" to "Telugu",
        "bn" to "Bengali", "ben" to "Bengali",
        "ur" to "Urdu", "urd" to "Urdu",
    )

    fun formatVideoId(
        baseId: String,
        season: Int,
        episode: Int,
        isSeries: Boolean,
    ): String {
        val clean = baseId.trim()
        if (clean.isEmpty() || !isSeries) return clean
        val safeSeason = season.coerceAtLeast(0)
        val safeEp = episode.coerceAtLeast(1)
        val lower = clean.lowercase(Locale.ROOT)
        val colonCount = clean.count { it == ':' }

        return when {
            ANIME_PREFIXES.any { lower.startsWith(it) } -> {
                if (colonCount >= 2) clean else "$clean:$safeEp"
            }
            SEASON_EP_PREFIXES.any { lower.startsWith(it) } -> {
                if (colonCount >= 3) clean else "$clean:${if (safeSeason > 0) safeSeason else 1}:$safeEp"
            }
            lower.startsWith("tt") -> {
                if (colonCount >= 2) clean else "$clean:${if (safeSeason > 0) safeSeason else 1}:$safeEp"
            }
            colonCount == 0 -> "$clean:${if (safeSeason > 0) safeSeason else 1}:$safeEp"
            else -> clean
        }
    }

    fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("//")) "https:$trimmed" else trimmed
    }

    fun humanLanguageName(rawLang: String, explicitLabel: String = ""): String {
        val label = explicitLabel.trim()
        if (label.isNotEmpty()) return label
        val code = rawLang.trim().lowercase(Locale.ROOT)
        ISO_LANGUAGE_NAMES[code]?.let { return it }
        ISO_LANGUAGE_NAMES[code.substringBefore('-').substringBefore('_')]?.let { return it }
        return if (code.isNotEmpty()) code.uppercase(Locale.ROOT) else "Unknown"
    }

    fun appendQuerySuffix(url: String, querySuffix: String): String {
        val clean = querySuffix.trim().removePrefix("?")
        if (clean.isEmpty()) return url
        return if (url.contains('?')) "$url&$clean" else "$url?$clean"
    }

    fun parseStreamsArray(
        rawStreams: JsonArray,
        manifest: AddonManifest,
        rootSkipSegments: List<SkipSegment> = emptyList(),
        idPrefix: String = "${manifest.id}_stremio",
    ): StremioStreamsResult {
        val streams = mutableListOf<StreamSource>()
        val inlineSubs = mutableListOf<SubtitleTrack>()
        var hadTorrent = false
        val providerLabel = "${manifest.resolvedEcosystem.displayName} • ${manifest.name}"

        rawStreams.forEachIndexed { idx, elem ->
            val obj = elem as? JsonObject ?: return@forEachIndexed
            val directUrl = normalizeUrl(obj.str("url"))
            val externalUrl = normalizeUrl(obj.str("externalUrl"))
            val ytId = obj.str("ytId")
            val infoHash = obj.str("infoHash").trim()
            val fileIdx = obj.intVal("fileIdx")
            val hints = obj["behaviorHints"] as? JsonObject
            val hintFilename = hints?.str("filename").orEmpty()
            val hintVideoSize = hints?.longVal("videoSize") ?: 0L
            val hintNotWebReady = (hints?.get("notWebReady") as? JsonPrimitive)?.booleanOrNull == true
            val hintBingeGroup = hints?.str("bingeGroup").orEmpty()

            val rawUrl = when {
                directUrl.isNotBlank() -> directUrl
                infoHash.isNotBlank() -> buildMagnetUri(
                    infoHash = infoHash,
                    name = hintFilename.ifBlank { obj.str("name").ifBlank { obj.str("title") } },
                    sources = obj.strList("sources"),
                    fileIdx = fileIdx,
                )
                ytId.isNotBlank() -> "https://www.youtube.com/watch?v=${encodeSegment(ytId)}"
                externalUrl.isNotBlank() -> externalUrl
                else -> ""
            }
            if (rawUrl.isBlank()) return@forEachIndexed

            val isMagnet = directUrl.isBlank() && infoHash.isNotBlank()
            if (isMagnet) hadTorrent = true
            val isExternal = directUrl.isBlank() && !isMagnet

            val validatedUrl = if (isMagnet) {
                rawUrl
            } else {
                AddonValidator.validateAddonEndpointUrl(rawUrl) ?: return@forEachIndexed
            }

            val nameText = obj.str("name")
            val titleText = obj.str("title").ifBlank { obj.str("description") }
            val combinedMeta = listOf(nameText, titleText, hintFilename).filter { it.isNotBlank() }.joinToString(" ")
            val resolution = detectResolution(combinedMeta)
            val format = when {
                isMagnet -> "MAGNET"
                isExternal -> "EXTERNAL"
                else -> detectStreamFormat(validatedUrl, combinedMeta)
            }
            val qualityLabel = buildQualityLabel(nameText, titleText, hintFilename, resolution)

            val headers = buildMap {
                val proxyReq = (hints?.get("proxyHeaders") as? JsonObject)?.get("request") as? JsonObject
                proxyReq?.forEach { (k, v) ->
                    val key = k.trim()
                    if (key.isEmpty() || key.lowercase(Locale.ROOT) in HOP_BY_HOP_HEADERS) return@forEach
                    val value = (v as? JsonPrimitive)?.contentOrNull?.trim(' ', '\t', '\r', '\n').orEmpty()
                    if (value.isNotEmpty()) put(key, value)
                }
            }

            val codecSummary = buildList {
                if (hintFilename.isNotBlank()) add(hintFilename)
                else if (titleText.isNotBlank()) add(titleText.replace('\n', ' ').trim().take(120))
                if (hintNotWebReady) add("notWebReady")
                if (hintBingeGroup.isNotBlank()) add(hintBingeGroup.take(40))
            }.joinToString(" • ")

            val streamSkipSegments = SkipSegmentParser.merge(
                SkipSegmentParser.parseFromJsonElement(obj),
                rootSkipSegments,
            )

            streams.add(
                StreamSource(
                    id = "${idPrefix}_$idx",
                    url = validatedUrl,
                    qualityLabel = qualityLabel,
                    resolution = resolution,
                    format = format,
                    sizeBytes = hintVideoSize.coerceAtLeast(0L),
                    codec = codecSummary,
                    providerId = manifest.id,
                    providerName = providerLabel,
                    headers = headers,
                    skipSegments = streamSkipSegments,
                ),
            )

            val subArr = obj["subtitles"] as? JsonArray
            subArr?.forEachIndexed { sIdx, sElem ->
                val sObj = sElem as? JsonObject ?: return@forEachIndexed
                val subUrl = AddonValidator.validateAddonEndpointUrl(normalizeUrl(sObj.str("url")))
                    ?: return@forEachIndexed
                val lang = sObj.str("lang").ifBlank { "en" }
                inlineSubs.add(
                    SubtitleTrack(
                        id = "${manifest.id}_sub_${idx}_$sIdx",
                        languageCode = lang,
                        languageName = humanLanguageName(lang, sObj.str("label")),
                        url = subUrl,
                    ),
                )
            }
        }

        val dedupedStreams = streams.distinctBy { it.url }.sortedByDescending { it.resolution }
        val hasDirectPlayable = dedupedStreams.any {
            !it.format.equals("MAGNET", ignoreCase = true) &&
                !it.format.equals("EXTERNAL", ignoreCase = true)
        }
        val mergedSkipSegments = SkipSegmentParser.merge(
            rootSkipSegments,
            dedupedStreams.flatMap { it.skipSegments },
        )

        return StremioStreamsResult(
            streams = dedupedStreams,
            subtitles = inlineSubs.distinctBy { it.url },
            hadTorrentOnlyStreams = hadTorrent && !hasDirectPlayable,
            skipSegments = mergedSkipSegments,
        )
    }

    fun parseStreams(
        body: String,
        manifest: AddonManifest,
        json: Json,
    ): StremioStreamsResult {
        val root = runCatching { json.parseToJsonElement(body) }.getOrNull() as? JsonObject
            ?: return StremioStreamsResult(emptyList(), emptyList())
        val rawStreams = root["streams"] as? JsonArray
            ?: return StremioStreamsResult(emptyList(), emptyList())
        val rootSkips = SkipSegmentParser.parseFromJsonElement(root)
        return parseStreamsArray(rawStreams, manifest, rootSkips)
    }

    fun parseMetaDetail(
        body: String,
        fallbackType: String,
        fallbackId: String,
        allowNsfwContent: Boolean,
        json: Json,
        manifest: AddonManifest? = null,
    ): StremioMetaDetail? {
        val root = runCatching { json.parseToJsonElement(body) }.getOrNull() as? JsonObject
            ?: return null
        val metaObj = (root["meta"] as? JsonObject) ?: root
        val id = metaObj.str("id").ifBlank { fallbackId }
        val rawType = metaObj.str("type").lowercase(Locale.ROOT).ifBlank {
            fallbackType.trim().lowercase(Locale.ROOT).ifBlank { "movie" }
        }
        val title = metaObj.str("name").ifBlank { metaObj.str("title") }
        if (id.isBlank() || title.isBlank()) return null

        val desc = metaObj.str("description").ifBlank { metaObj.str("overview") }
        val poster = sanitizeImageUrl(metaObj.str("poster"))
        val backdrop = sanitizeImageUrl(metaObj.str("background")).ifBlank { poster }
        val year = extractYear(metaObj.str("releaseInfo").ifBlank { metaObj.str("year") })
        val genres = (metaObj.strList("genres") + metaObj.strList("genre")).distinct()
        val rating = metaObj.str("imdbRating").ifBlank { metaObj.str("rating") }
        val cast = metaObj.strList("cast")
        val director = metaObj.strList("director")
        val defaultVideoId = ((metaObj["behaviorHints"] as? JsonObject)?.get("defaultVideoId") as? JsonPrimitive)
            ?.contentOrNull?.trim().orEmpty()

        val probeItem = MediaItem(
            id = id,
            detailPath = rawType,
            title = title,
            description = desc,
            posterUrl = poster,
            backdropUrl = backdrop,
            category = StremioHttpClient.categoryForStremioType(rawType),
            releaseYear = year,
            rating = rating,
            genres = genres,
            hasResource = true,
        )
        if (!allowNsfwContent && !ContentSafetyFilter.isSafe(probeItem)) {
            return null
        }

        val defaultDurationMin = parseDurationMinutes(metaObj.str("runtime").ifBlank { metaObj.str("duration") })
        val seasonBuckets = linkedMapOf<Int, MutableList<StremioEpisodeItem>>()
        val videosArr = metaObj["videos"] as? JsonArray
        videosArr?.forEachIndexed { idx, elem ->
            val vObj = elem as? JsonObject ?: return@forEachIndexed
            val season = vObj.intVal("season") ?: 1
            val ep = vObj.intVal("episode") ?: vObj.intVal("number") ?: (idx + 1)
            val videoId = vObj.str("id").ifBlank { formatVideoId(id, season, ep, isSeries = true) }
            val epTitle = vObj.str("name").ifBlank { vObj.str("title") }.ifBlank { "Episode $ep" }
            val thumb = sanitizeImageUrl(vObj.str("thumbnail"))
            val overview = vObj.str("overview").ifBlank { vObj.str("description") }
            val released = vObj.str("released").ifBlank { vObj.str("firstAired") }
                .substringBefore('T').trim()
            val durationMin = parseDurationMinutes(vObj.str("runtime").ifBlank { vObj.str("duration") })
                .takeIf { it > 0 } ?: defaultDurationMin
            val epRating = vObj.str("imdbRating").ifBlank { vObj.str("rating") }
            val epSkips = SkipSegmentParser.parseFromJsonElement(vObj)
            val embeddedStreams = if (manifest != null) {
                val sArr = vObj["streams"] as? JsonArray
                if (sArr != null && sArr.isNotEmpty()) {
                    parseStreamsArray(
                        rawStreams = sArr,
                        manifest = manifest,
                        rootSkipSegments = epSkips,
                        idPrefix = "${manifest.id}_meta_${season}_$ep",
                    ).streams
                } else {
                    emptyList()
                }
            } else {
                emptyList()
            }

            seasonBuckets.getOrPut(season.coerceAtLeast(0)) { mutableListOf() }.add(
                StremioEpisodeItem(
                    videoId = videoId,
                    title = epTitle,
                    season = season.coerceAtLeast(0),
                    episode = ep,
                    thumbnail = thumb,
                    overview = overview,
                    released = released,
                    durationMinutes = durationMin,
                    rating = epRating,
                    skipSegments = epSkips,
                    streams = embeddedStreams,
                ),
            )
        }

        // Order positive seasons ascending (1, 2, ...), placing Season 0 ("Specials") last.
        val sortedSeasons = linkedMapOf<Int, List<StremioEpisodeItem>>()
        seasonBuckets.keys
            .sortedWith(compareBy { if (it == 0) Int.MAX_VALUE else it })
            .forEach { seasonNum ->
                sortedSeasons[seasonNum] = seasonBuckets[seasonNum].orEmpty()
                    .distinctBy { "${it.season}:${it.episode}:${it.videoId}" }
                    .sortedBy { it.episode }
            }

        val metaSkipSegments = SkipSegmentParser.parseFromJsonElement(metaObj)
        val contentRating = metaObj.str("ageRating")
            .ifBlank { metaObj.str("certification") }
            .ifBlank { metaObj.str("ratingClassification") }
            .ifBlank { metaObj.str("mpaaRating") }
        val castMembers = extractCastMembers(metaObj, cast, director)

        return StremioMetaDetail(
            id = id,
            type = rawType,
            title = title,
            description = desc,
            posterUrl = poster,
            backdropUrl = backdrop,
            releaseYear = year,
            genres = genres,
            rating = rating,
            seasons = sortedSeasons,
            skipSegments = metaSkipSegments,
            defaultVideoId = defaultVideoId,
            cast = cast,
            director = director,
            castMembers = castMembers,
            runtimeMinutes = defaultDurationMin,
            contentRating = contentRating,
        )
    }

    private fun extractCastMembers(
        metaObj: JsonObject,
        plainCast: List<String>,
        directors: List<String>,
    ): List<CastMember> {
        val members = mutableListOf<CastMember>()
        val richCast = (metaObj["credits_cast"] as? JsonArray)
            ?: (metaObj["app_extras"] as? JsonObject)?.get("cast") as? JsonArray
            ?: (metaObj["cast"] as? JsonArray)
        richCast?.forEachIndexed { idx, elem ->
            when (elem) {
                is JsonObject -> {
                    val name = elem.str("name").ifBlank { elem.str("actor") }
                    if (name.isNotBlank()) {
                        val character = elem.str("character").ifBlank { elem.str("role") }
                        val photo = sanitizeImageUrl(
                            elem.str("photo").ifBlank { elem.str("avatar") }.ifBlank { elem.str("image") },
                        ).ifBlank { null }
                        members.add(
                            CastMember(
                                id = elem.str("id").ifBlank { "stremio_cast_$idx" },
                                name = name,
                                character = character,
                                avatarUrl = photo,
                            ),
                        )
                    }
                }
                is JsonPrimitive -> {
                    val name = elem.contentOrNull?.trim().orEmpty()
                    if (name.isNotBlank()) {
                        members.add(CastMember(id = "stremio_cast_$idx", name = name, character = "Actor", avatarUrl = null))
                    }
                }
                else -> Unit
            }
        }
        plainCast.forEachIndexed { idx, name ->
            if (name.isNotBlank()) {
                members.add(CastMember(id = "stremio_plain_cast_$idx", name = name, character = "Cast", avatarUrl = null))
            }
        }
        directors.forEachIndexed { idx, name ->
            if (name.isNotBlank()) {
                members.add(CastMember(id = "stremio_director_$idx", name = name, character = "Director", avatarUrl = null))
            }
        }
        return members.deduplicatedByName().take(24)
    }

    fun buildCatalogUrl(
        baseUrl: String,
        catalog: StremioCatalogEntry,
        searchQuery: String? = null,
        genre: String? = null,
        skip: Int? = null,
        querySuffix: String = "",
    ): String {
        val base = baseUrl.trimEnd('/')
        val encType = encodeSegment(catalog.type.ifBlank { "movie" })
        val encId = encodeSegment(catalog.id)
        val extras = buildList {
            if (!searchQuery.isNullOrBlank()) {
                add("search=${encodeSegment(searchQuery.trim())}")
            }
            if (!genre.isNullOrBlank()) {
                add("genre=${encodeSegment(genre.trim())}")
            }
            if (skip != null && skip > 0) {
                add("skip=$skip")
            }
        }
        val raw = if (extras.isEmpty()) {
            "$base/catalog/$encType/$encId.json"
        } else {
            "$base/catalog/$encType/$encId/${extras.joinToString("&")}.json"
        }
        return appendQuerySuffix(raw, querySuffix)
    }

    fun buildSubtitlesUrl(
        baseUrl: String,
        type: String,
        videoId: String,
        filename: String = "",
        videoSize: Long = 0L,
        querySuffix: String = "",
    ): String {
        val base = baseUrl.trimEnd('/')
        val encType = encodeSegment(type.ifBlank { "movie" })
        val encId = encodeSegment(videoId)
        val extras = buildList {
            if (videoSize > 0L) add("videoSize=$videoSize")
            if (filename.isNotBlank()) add("filename=${encodeSegment(filename)}")
        }
        val raw = if (extras.isEmpty()) {
            "$base/subtitles/$encType/$encId.json"
        } else {
            "$base/subtitles/$encType/$encId/${extras.joinToString("&")}.json"
        }
        return appendQuerySuffix(raw, querySuffix)
    }

    fun detectResolution(text: String): Int {
        val lower = text.lowercase(Locale.ROOT)
        return when {
            Regex("""\b(4320p?|8k)\b""").containsMatchIn(lower) -> 4320
            Regex("""\b(2160p?|4k|uhd)\b""").containsMatchIn(lower) -> 2160
            Regex("""\b(1440p?|2k|qhd)\b""").containsMatchIn(lower) -> 1440
            Regex("""\b(1080[pi]?|fhd|full\s*hd)\b""").containsMatchIn(lower) -> 1080
            Regex("""\b(720[pi]?|hd)\b""").containsMatchIn(lower) -> 720
            Regex("""\b(576[pi]?|540p?)\b""").containsMatchIn(lower) -> 576
            Regex("""\b(480[pi]?|sd)\b""").containsMatchIn(lower) -> 480
            Regex("""\b(360p?)\b""").containsMatchIn(lower) -> 360
            Regex("""\b(240p?)\b""").containsMatchIn(lower) -> 240
            else -> 720
        }
    }

    private fun buildQualityLabel(
        nameText: String,
        titleText: String,
        filename: String,
        resolution: Int,
    ): String {
        val resPrefix = when {
            resolution >= 4320 -> "8K"
            resolution >= 2160 -> "4K"
            else -> "${resolution}p"
        }
        val cleanName = nameText.replace('\n', ' ').trim()
        val cleanTitle = titleText.replace('\n', ' ').trim()
        val tag = when {
            cleanName.isNotBlank() && !cleanName.equals(resPrefix, ignoreCase = true) -> cleanName.take(28)
            cleanTitle.isNotBlank() -> cleanTitle.take(28)
            filename.isNotBlank() -> filename.take(28)
            else -> ""
        }
        return if (tag.isNotBlank() && !tag.contains(resPrefix, ignoreCase = true)) {
            "$resPrefix ($tag)"
        } else if (tag.isNotBlank()) {
            tag
        } else {
            resPrefix
        }
    }

    private fun detectStreamFormat(url: String, label: String): String {
        val fullLowerUrl = url.lowercase(Locale.ROOT)
        val pathLowerUrl = fullLowerUrl.substringBefore('#').substringBefore('?')
        val lowerLabel = label.lowercase(Locale.ROOT)
        return when {
            pathLowerUrl.endsWith(".m3u8") ||
                fullLowerUrl.contains(".m3u8") ||
                fullLowerUrl.contains("format=m3u8") ||
                fullLowerUrl.contains("type=hls") ||
                fullLowerUrl.contains("mpegurl") ||
                Regex("""\bhls\b""").containsMatchIn(lowerLabel) -> "HLS"
            pathLowerUrl.endsWith(".mpd") ||
                fullLowerUrl.contains(".mpd") ||
                fullLowerUrl.contains("format=mpd") ||
                fullLowerUrl.contains("dash+xml") ||
                Regex("""\bdash\b""").containsMatchIn(lowerLabel) -> "DASH"
            pathLowerUrl.endsWith(".mkv") || lowerLabel.contains(".mkv") || fullLowerUrl.contains("matroska") -> "MKV"
            pathLowerUrl.endsWith(".ts") || lowerLabel.contains("mpegts") -> "TS"
            pathLowerUrl.endsWith(".avi") || lowerLabel.contains(".avi") -> "AVI"
            pathLowerUrl.endsWith(".webm") -> "WEBM"
            pathLowerUrl.endsWith(".mov") || pathLowerUrl.endsWith(".m4v") -> "MP4"
            else -> "MP4"
        }
    }

    private fun buildMagnetUri(
        infoHash: String,
        name: String,
        sources: List<String>,
        fileIdx: Int?,
    ): String {
        val cleanHash = infoHash.trim().lowercase(Locale.ROOT)
        val sb = StringBuilder("magnet:?xt=urn:btih:").append(cleanHash)
        if (name.isNotBlank()) {
            sb.append("&dn=").append(URLEncoder.encode(name.take(80), StandardCharsets.UTF_8.name()))
        }
        if (fileIdx != null && fileIdx >= 0) {
            sb.append("&so=").append(fileIdx)
        }
        sources.filter {
            it.startsWith("tracker:", true) ||
                it.startsWith("http://", true) ||
                it.startsWith("https://", true) ||
                it.startsWith("udp://", true)
        }
            .distinct()
            .take(16)
            .forEach { src ->
                val tracker = src.removePrefix("tracker:").trim()
                if (tracker.isNotBlank()) {
                    sb.append("&tr=").append(URLEncoder.encode(tracker, StandardCharsets.UTF_8.name()))
                }
            }
        return sb.toString()
    }

    fun sanitizeImageUrl(raw: String): String {
        val normalized = normalizeUrl(raw)
        if (normalized.isBlank()) return ""
        return AddonValidator.validateAddonEndpointUrl(normalized).orEmpty()
    }

    fun extractYear(raw: String): String {
        val match = Regex("\\b(19\\d{2}|20\\d{2})\\b").find(raw)
        return match?.groupValues?.getOrNull(1).orEmpty()
    }

    fun parseDurationMinutes(raw: String): Int {
        if (raw.isBlank()) return 0
        raw.toIntOrNull()?.let { return it.coerceIn(0, 600) }
        val hourMatch = Regex("(\\d+)\\s*h").find(raw.lowercase(Locale.ROOT))?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val minMatch = Regex("(\\d+)\\s*m").find(raw.lowercase(Locale.ROOT))?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (hourMatch > 0 || minMatch != null) {
            return (hourMatch * 60 + (minMatch ?: 0)).coerceIn(0, 600)
        }
        return Regex("(\\d+)").find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 600) ?: 0
    }

    fun encodeSegment(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")

    fun JsonObject.str(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

    fun JsonObject.intVal(key: String): Int? {
        val prim = this[key] as? JsonPrimitive ?: return null
        return prim.intOrNull ?: prim.contentOrNull?.toIntOrNull()
    }

    fun JsonObject.longVal(key: String): Long? {
        val prim = this[key] as? JsonPrimitive ?: return null
        return prim.longOrNull ?: prim.contentOrNull?.toLongOrNull()
    }

    fun JsonObject.strList(key: String): List<String> {
        val elem = this[key] ?: return emptyList()
        return when (elem) {
            is JsonArray -> elem.mapNotNull { item ->
                (item as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
            }
            is JsonPrimitive -> elem.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }?.let(::listOf).orEmpty()
            else -> emptyList()
        }
    }
}
