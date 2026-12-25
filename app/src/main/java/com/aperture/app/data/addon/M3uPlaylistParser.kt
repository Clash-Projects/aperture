package com.aperture.app.data.addon

import com.aperture.app.domain.model.HomeSection
import com.aperture.app.domain.model.MediaCategory
import com.aperture.app.domain.model.MediaItem
import com.aperture.app.domain.model.StreamSource
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.security.MessageDigest
import java.util.Locale

data class M3uChannelEntry(
    val id: String,
    val title: String,
    val groupTitle: String = "",
    val logoUrl: String = "",
    val tvgId: String = "",
    val streamUrl: String,
    val headers: Map<String, String> = emptyMap(),
    val isLive: Boolean = true,
    val isHighlight: Boolean = false,
    val isReplay: Boolean = false,
) {
    val badgeLabel: String
        get() = when {
            isHighlight -> "HIGHLIGHT"
            isReplay -> "REPLAY"
            isLive -> "LIVE"
            else -> "SPORTS"
        }
}

/**
 * Pure Kotlin parser for M3U / M3U8 IPTV & sports playlists (live matches, channels,
 * highlights, and full match replays). Also handles single-stream HLS playlists.
 */
object M3uPlaylistParser {

    const val DETAIL_PATH_PREFIX = "m3u::"
    private const val MAX_GROUP_SECTIONS = 24
    private const val MAX_FEATURED_BANNERS = 8

    private val ATTR_REGEX = Regex("""([a-zA-Z0-9_-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s,]+))""")

    private val HIGHLIGHT_KEYWORDS = listOf(
        "highlight", "extended highlight", "goals", "recap", "best moments",
        "top 10", "top plays", "key moments", "summary", "clip", "clips", "promo",
    )
    private val REPLAY_KEYWORDS = listOf(
        "replay", "full match", "full game", "full fight", "full race",
        "on demand", "vod", "archive", "catchup", "catch-up",
    )
    private val LIVE_KEYWORDS = listOf(
        "live", "24/7", "channel", "hd", "fhd", "uhd", "4k", "tv", "sport", "espn", "fox", "sky", "dazn", "bein",
    )

    fun looksLikeM3uPlaylist(rawText: String, sourceUrl: String = ""): Boolean {
        val cleaned = rawText.removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) return false
        if (cleaned.startsWith("#EXTM3U", ignoreCase = true)) return true
        if (cleaned.contains("#EXTINF:", ignoreCase = true)) return true
        val path = sourceUrl.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
        if ((path.endsWith(".m3u") || path.endsWith(".m3u8")) &&
            cleaned.lineSequence().any { line ->
                val t = line.trim()
                t.startsWith("http://", ignoreCase = true) || t.startsWith("https://", ignoreCase = true)
            }
        ) {
            return true
        }
        return false
    }

    fun isSingleHlsMediaPlaylist(rawText: String): Boolean {
        val cleaned = rawText.removePrefix("\uFEFF")
        val hasExtInf = cleaned.contains("#EXTINF:", ignoreCase = true)
        val hasHlsTags = cleaned.contains("#EXT-X-STREAM-INF", ignoreCase = true) ||
            cleaned.contains("#EXT-X-TARGETDURATION", ignoreCase = true) ||
            cleaned.contains("#EXT-X-MEDIA-SEQUENCE", ignoreCase = true)
        if (!hasHlsTags) return false
        if (!hasExtInf) return true
        // In a media playlist, #EXTINF lines are segment durations pointing to relative/ts chunks, not channel headers
        return cleaned.contains("#EXT-X-TARGETDURATION", ignoreCase = true)
    }

    fun parseEntries(rawText: String, sourceUrl: String = ""): List<M3uChannelEntry> {
        val cleaned = rawText.removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) return emptyList()

        // If the user pasted a direct live .m3u8 HLS stream URL, expose it as a single live entry
        if (isSingleHlsMediaPlaylist(cleaned)) {
            val safeUrl = AddonValidator.validateAddonEndpointUrl(sourceUrl) ?: return emptyList()
            val title = derivePlaylistName(sourceUrl).ifBlank { "Live Stream" }
            return listOf(
                M3uChannelEntry(
                    id = stableId(safeUrl),
                    title = title,
                    groupTitle = "Live Streams",
                    streamUrl = safeUrl,
                    isLive = true,
                    isHighlight = false,
                    isReplay = false,
                ),
            )
        }

        val entries = mutableListOf<M3uChannelEntry>()
        val seenUrls = HashSet<String>()

        var pendingTitle = ""
        var pendingGroup = ""
        var pendingLogo = ""
        var pendingTvgId = ""
        var pendingDuration = -1
        val pendingHeaders = LinkedHashMap<String, String>()

        fun resetPending() {
            pendingTitle = ""
            pendingGroup = ""
            pendingLogo = ""
            pendingTvgId = ""
            pendingDuration = -1
            pendingHeaders.clear()
        }

        cleaned.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach

            when {
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val body = line.substringAfter(':', "")
                    val durationToken = body.substringBefore(' ').substringBefore(',').trim()
                    pendingDuration = durationToken.toDoubleOrNull()?.toInt() ?: -1

                    // Split header attributes from display title using the last comma outside quotes
                    val commaIdx = findTitleCommaIndex(body)
                    val attrPart = if (commaIdx >= 0) body.substring(0, commaIdx) else body
                    val titlePart = if (commaIdx >= 0) body.substring(commaIdx + 1).trim() else ""

                    val attrs = parseAttributes(attrPart)
                    pendingLogo = attrs["tvg-logo"].orEmpty().ifBlank { attrs["logo"].orEmpty() }
                    pendingGroup = attrs["group-title"].orEmpty().ifBlank { attrs["group"].orEmpty() }
                    pendingTvgId = attrs["tvg-id"].orEmpty()
                    pendingTitle = titlePart.ifBlank { attrs["tvg-name"].orEmpty() }.trim()
                }

                line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    val kv = line.substringAfter(':', "")
                    val eqIdx = kv.indexOf('=')
                    if (eqIdx > 0) {
                        val key = kv.substring(0, eqIdx).trim().lowercase(Locale.ROOT)
                        val value = kv.substring(eqIdx + 1).trim()
                        if (value.isNotEmpty()) {
                            when (key) {
                                "http-referrer", "http-referer" -> pendingHeaders["Referer"] = value
                                "http-user-agent" -> pendingHeaders["User-Agent"] = value
                                "http-origin" -> pendingHeaders["Origin"] = value
                            }
                        }
                    }
                }

                line.startsWith("#KODIPROP:", ignoreCase = true) -> {
                    val kv = line.substringAfter(':', "")
                    if (kv.startsWith("inputstream.adaptive.stream_headers=", ignoreCase = true)) {
                        val headerString = kv.substringAfter('=', "")
                        headerString.split('&').forEach { pair ->
                            val idx = pair.indexOf('=')
                            if (idx > 0) {
                                val hKey = pair.substring(0, idx).trim()
                                val hVal = pair.substring(idx + 1).trim()
                                if (hKey.isNotEmpty() && hVal.isNotEmpty()) {
                                    pendingHeaders[hKey] = hVal
                                }
                            }
                        }
                    }
                }

                line.startsWith("#EXTGRP:", ignoreCase = true) -> {
                    val grp = line.substringAfter(':', "").trim()
                    if (grp.isNotEmpty() && pendingGroup.isBlank()) {
                        pendingGroup = grp
                    }
                }

                line.startsWith("#") -> {
                    // Ignore other M3U directives/comments
                }

                else -> {
                    val resolvedUrl = resolveStreamUrl(line, sourceUrl)
                    val safeUrl = resolvedUrl?.let { AddonValidator.validateAddonEndpointUrl(it) }
                    if (safeUrl != null && seenUrls.add(safeUrl)) {
                        val finalTitle = pendingTitle.ifBlank {
                            deriveTitleFromUrl(safeUrl)
                        }
                        val classification = classifyEntry(
                            title = finalTitle,
                            groupTitle = pendingGroup,
                            streamUrl = safeUrl,
                            durationSeconds = pendingDuration,
                        )
                        val safeLogo = pendingLogo.takeIf { it.isNotBlank() }?.let {
                            AddonValidator.validateAddonEndpointUrl(it).orEmpty()
                        }.orEmpty()
                        entries.add(
                            M3uChannelEntry(
                                id = stableId("$finalTitle|$safeUrl"),
                                title = finalTitle,
                                groupTitle = pendingGroup.trim(),
                                logoUrl = safeLogo,
                                tvgId = pendingTvgId.trim(),
                                streamUrl = safeUrl,
                                headers = LinkedHashMap(pendingHeaders),
                                isLive = classification.isLive,
                                isHighlight = classification.isHighlight,
                                isReplay = classification.isReplay,
                            ),
                        )
                    }
                    resetPending()
                }
            }
        }

        return entries
    }

    fun toHomeFeed(entries: List<M3uChannelEntry>, addonName: String = "Sports"): Pair<List<MediaItem>, List<HomeSection>> {
        if (entries.isEmpty()) return emptyList<MediaItem>() to emptyList()

        val mapped = entries.map { entry -> entry to entry.toMediaItem(addonName) }
        val sections = mutableListOf<HomeSection>()

        val liveItems = mapped.filter { it.first.isLive && !it.first.isHighlight && !it.first.isReplay }.map { it.second }
        if (liveItems.isNotEmpty()) {
            sections.add(HomeSection(title = "Live Now", items = liveItems))
        }

        val highlightItems = mapped.filter { it.first.isHighlight || it.first.isReplay }.map { it.second }
        if (highlightItems.isNotEmpty()) {
            sections.add(HomeSection(title = "Highlights & Replays", items = highlightItems))
        }

        val grouped = mapped
            .filter { it.first.groupTitle.isNotBlank() }
            .groupBy { it.first.groupTitle }

        grouped.entries.take(MAX_GROUP_SECTIONS).forEach { (group, groupEntries) ->
            val groupItems = groupEntries.map { it.second }
            if (groupItems.isNotEmpty() &&
                !group.equals("Live Now", ignoreCase = true) &&
                !group.equals("Highlights & Replays", ignoreCase = true)
            ) {
                sections.add(HomeSection(title = group, items = groupItems))
            }
        }

        if (sections.isEmpty()) {
            sections.add(HomeSection(title = addonName.ifBlank { "Sports Channels" }, items = mapped.map { it.second }))
        }

        val featuredWithArt = mapped.map { it.second }.filter { it.posterUrl.isNotBlank() }
        val banners = (featuredWithArt.ifEmpty { mapped.map { it.second } }).take(MAX_FEATURED_BANNERS)

        return banners to sections
    }

    fun M3uChannelEntry.toMediaItem(addonName: String = ""): MediaItem {
        val genres = buildList {
            if (groupTitle.isNotBlank()) add(groupTitle)
            add(
                when {
                    isHighlight -> "Highlight"
                    isReplay -> "Replay"
                    isLive -> "Live"
                    else -> "Sports"
                },
            )
        }.distinct()
        val desc = buildString {
            when {
                isHighlight -> append("Match highlights")
                isReplay -> append("Full replay / VOD")
                isLive -> append("Live stream")
                else -> append("Sports stream")
            }
            if (groupTitle.isNotBlank()) append(" • ").append(groupTitle)
            if (addonName.isNotBlank()) append(" • ").append(addonName)
        }
        return MediaItem(
            id = "m3u_$id",
            detailPath = "$DETAIL_PATH_PREFIX$id",
            title = title,
            posterUrl = logoUrl,
            backdropUrl = logoUrl,
            genres = genres,
            category = MediaCategory.SPORTS,
            description = desc,
            cornerBadge = badgeLabel,
            hasResource = true,
        )
    }

    fun toStreamSource(entry: M3uChannelEntry, addonId: String, addonName: String): StreamSource {
        val lowerUrl = entry.streamUrl.substringBefore('?').lowercase(Locale.ROOT)
        val isHls = lowerUrl.endsWith(".m3u8") ||
            lowerUrl.contains("/hls/") ||
            entry.streamUrl.contains("m3u8", ignoreCase = true) ||
            (entry.isLive && !lowerUrl.endsWith(".mp4") && !lowerUrl.endsWith(".mkv") && !lowerUrl.endsWith(".webm"))
        val container = when {
            isHls -> "hls"
            lowerUrl.endsWith(".mp4") -> "mp4"
            lowerUrl.endsWith(".mkv") -> "mkv"
            lowerUrl.endsWith(".webm") -> "webm"
            lowerUrl.endsWith(".mpd") -> "dash"
            else -> if (entry.isLive) "hls" else "mp4"
        }
        val mimeType = when (container) {
            "hls" -> "application/x-mpegURL"
            "dash" -> "application/dash+xml"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            else -> "video/mp4"
        }
        val quality = when {
            entry.title.contains("4k", ignoreCase = true) || entry.title.contains("2160p", ignoreCase = true) -> "4K"
            entry.title.contains("1080", ignoreCase = true) || entry.title.contains("fhd", ignoreCase = true) -> "1080p"
            entry.title.contains("720", ignoreCase = true) || entry.title.contains("hd", ignoreCase = true) -> "720p"
            entry.isLive -> "Live"
            else -> "Auto"
        }
        val resolution = when (quality) {
            "4K" -> 2160
            "1080p" -> 1080
            "720p" -> 720
            else -> 720
        }
        return StreamSource(
            id = "m3u_stream_${entry.id}",
            url = entry.streamUrl,
            qualityLabel = "${entry.badgeLabel} • $quality",
            resolution = resolution,
            format = container.uppercase(Locale.ROOT),
            providerId = addonId,
            providerName = addonName.ifBlank { "Sports Playlist" },
            headers = entry.headers,
            container = container,
            mimeType = mimeType,
            kind = if (entry.isLive) "live" else "vod",
            label = entry.title,
        )
    }

    fun derivePlaylistName(sourceUrl: String): String {
        val http = sourceUrl.toHttpUrlOrNull()
        val lastSeg = http?.pathSegments?.lastOrNull { it.isNotBlank() }
            ?: sourceUrl.substringAfterLast('/').substringBefore('?')
        val cleaned = lastSeg
            .substringBeforeLast('.')
            .replace(Regex("[_-]+"), " ")
            .trim()
        return cleaned.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
    }

    fun extractEntryId(detailPath: String): String? {
        if (!detailPath.startsWith(DETAIL_PATH_PREFIX)) return null
        return detailPath.removePrefix(DETAIL_PATH_PREFIX).takeIf { it.isNotBlank() }
    }

    private data class EntryClassification(
        val isLive: Boolean,
        val isHighlight: Boolean,
        val isReplay: Boolean,
    )

    private fun classifyEntry(
        title: String,
        groupTitle: String,
        streamUrl: String,
        durationSeconds: Int,
    ): EntryClassification {
        val combined = "$title $groupTitle".lowercase(Locale.ROOT)
        val lowerPath = streamUrl.substringBefore('?').lowercase(Locale.ROOT)
        val isHighlight = HIGHLIGHT_KEYWORDS.any { combined.contains(it) }
        val isReplay = !isHighlight && REPLAY_KEYWORDS.any { combined.contains(it) }
        if (isHighlight || isReplay) {
            return EntryClassification(isLive = false, isHighlight = isHighlight, isReplay = isReplay)
        }
        val isVodExtension = lowerPath.endsWith(".mp4") || lowerPath.endsWith(".mkv") || lowerPath.endsWith(".webm")
        val hasLiveHint = LIVE_KEYWORDS.any { combined.contains(it) } || lowerPath.endsWith(".m3u8")
        val isLive = when {
            durationSeconds > 0 && isVodExtension && !combined.contains("live") -> false
            hasLiveHint -> true
            isVodExtension -> false
            else -> true
        }
        return EntryClassification(isLive = isLive, isHighlight = false, isReplay = false)
    }

    private fun findTitleCommaIndex(extInfBody: String): Int {
        var inQuotes = false
        var quoteChar = '"'
        var lastComma = -1
        for (i in extInfBody.indices) {
            val c = extInfBody[i]
            if (inQuotes) {
                if (c == quoteChar) inQuotes = false
            } else {
                when (c) {
                    '"', '\'' -> {
                        inQuotes = true
                        quoteChar = c
                    }
                    ',' -> lastComma = i
                }
            }
        }
        return lastComma
    }

    private fun parseAttributes(attrPart: String): Map<String, String> {
        val result = HashMap<String, String>()
        ATTR_REGEX.findAll(attrPart).forEach { match ->
            val key = match.groupValues[1].trim().lowercase(Locale.ROOT)
            val value = match.groupValues[2]
                .ifEmpty { match.groupValues[3] }
                .ifEmpty { match.groupValues[4] }
                .trim()
            if (key.isNotEmpty() && value.isNotEmpty()) {
                result[key] = value
            }
        }
        return result
    }

    private fun resolveStreamUrl(rawLine: String, sourceUrl: String): String? {
        if (rawLine.startsWith("http://", ignoreCase = true) || rawLine.startsWith("https://", ignoreCase = true)) {
            return rawLine
        }
        val base = sourceUrl.toHttpUrlOrNull() ?: return null
        return base.resolve(rawLine)?.toString()
    }

    private fun deriveTitleFromUrl(url: String): String {
        val last = url.toHttpUrlOrNull()?.pathSegments?.lastOrNull { it.isNotBlank() } ?: "Sports Stream"
        return last.substringBeforeLast('.').replace(Regex("[_-]+"), " ").ifBlank { "Sports Stream" }
    }

    private fun stableId(seed: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(Charsets.UTF_8))
        return digest.take(6).joinToString("") { "%02x".format(it) }
    }
}
