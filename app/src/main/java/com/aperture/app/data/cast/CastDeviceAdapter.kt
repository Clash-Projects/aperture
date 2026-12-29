package com.aperture.app.data.cast

import com.aperture.app.domain.model.StreamSource
import java.util.Locale

enum class CastDeviceKind(
    val label: String,
    val supportsMkv: Boolean,
    val prefersHls: Boolean,
    val prefersMp4: Boolean,
    val useDlnaProfileFlags: Boolean,
    val fallbackToEmptyMetadata: Boolean,
) {
    SAMSUNG_TV(
        label = "Samsung TV",
        supportsMkv = false,
        prefersHls = false,
        prefersMp4 = true,
        useDlnaProfileFlags = true,
        fallbackToEmptyMetadata = true,
    ),
    LG_TV(
        label = "LG webOS TV",
        supportsMkv = true,
        prefersHls = false,
        prefersMp4 = true,
        useDlnaProfileFlags = true,
        fallbackToEmptyMetadata = true,
    ),
    ROKU(
        label = "Roku",
        supportsMkv = false,
        prefersHls = true,
        prefersMp4 = true,
        useDlnaProfileFlags = true,
        fallbackToEmptyMetadata = true,
    ),
    ANDROID_TV(
        label = "Android / Google TV",
        supportsMkv = true,
        prefersHls = true,
        prefersMp4 = true,
        useDlnaProfileFlags = false,
        fallbackToEmptyMetadata = true,
    ),
    KODI_MEDIA_PLAYER(
        label = "Media Player",
        supportsMkv = true,
        prefersHls = true,
        prefersMp4 = true,
        useDlnaProfileFlags = false,
        fallbackToEmptyMetadata = true,
    ),
    GENERIC_TV(
        label = "Smart TV",
        supportsMkv = false,
        prefersHls = false,
        prefersMp4 = true,
        useDlnaProfileFlags = true,
        fallbackToEmptyMetadata = true,
    ),
}

data class CastDeviceProfile(
    val kind: CastDeviceKind,
    val supportedMimeTypes: Set<String> = emptySet(),
    val summary: String = kind.label,
)

data class AdaptedCastPlan(
    val stream: StreamSource,
    val mimeType: String,
    val useLocalRelay: Boolean,
    val reason: String,
)

/**
 * Classifies cast receivers from UPnP descriptors + advertised `ConnectionManager:GetProtocolInfo`
 * Sink MIME types, and selects/adapts the best compatible stream & delivery mode automatically.
 */
object CastDeviceAdapter {

    fun classifyDevice(
        friendlyName: String,
        manufacturer: String,
        modelName: String,
        sinkMimeTypes: Set<String> = emptySet(),
    ): CastDeviceProfile {
        val hay = "$friendlyName $manufacturer $modelName".lowercase(Locale.ROOT)
        val kind = when {
            hay.contains("samsung") || hay.contains("tizen") -> CastDeviceKind.SAMSUNG_TV
            hay.contains("lg ") || hay.contains("webos") || hay.contains("lg electronics") -> CastDeviceKind.LG_TV
            hay.contains("roku") -> CastDeviceKind.ROKU
            hay.contains("kodi") || hay.contains("xbmc") || hay.contains("vlc") ||
                hay.contains("bubbleupnp") || hay.contains("mpv") || hay.contains("nova") ||
                hay.contains("jellyfin") || hay.contains("plex") -> CastDeviceKind.KODI_MEDIA_PLAYER
            hay.contains("bravia") || hay.contains("sony") || hay.contains("android tv") ||
                hay.contains("google tv") || hay.contains("chromecast") || hay.contains("shield") ||
                hay.contains("fire tv") || hay.contains("tcl") || hay.contains("hisense") ||
                hay.contains("philips") || hay.contains("mi box") || hay.contains("mi tv") -> CastDeviceKind.ANDROID_TV
            else -> CastDeviceKind.GENERIC_TV
        }

        val formatHints = buildList {
            val mimes = sinkMimeTypes
            if (mimes.isNotEmpty()) {
                if (mimes.any { it.contains("mp4") }) add("MP4")
                if (mimes.any { it.contains("mpegurl") || it.contains("hls") }) add("HLS")
                if (mimes.any { it.contains("matroska") || it.contains("mkv") }) add("MKV")
                if (mimes.any { it.contains("webm") }) add("WebM")
            } else {
                if (kind.prefersMp4) add("MP4")
                if (kind.prefersHls) add("HLS")
                if (kind.supportsMkv) add("MKV")
            }
        }
        val summary = if (formatHints.isNotEmpty()) {
            "${kind.label} • ${formatHints.joinToString("/")}"
        } else {
            kind.label
        }
        return CastDeviceProfile(
            kind = kind,
            supportedMimeTypes = sinkMimeTypes,
            summary = summary,
        )
    }

    fun parseSinkProtocolInfo(soapXml: String): Set<String> {
        val rawSink = Regex(
            """<Sink\b[^>]*>(.*?)</Sink>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        ).find(soapXml)?.groupValues?.getOrNull(1).orEmpty()
        if (rawSink.isBlank()) return emptySet()

        return rawSink
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
            .split(',')
            .mapNotNull { entry ->
                val parts = entry.trim().split(':')
                val mime = parts.getOrNull(2)?.trim()?.lowercase(Locale.ROOT).orEmpty()
                if (mime.startsWith("video/") || mime.contains("mpegurl") || mime.contains("dash+xml")) {
                    mime
                } else {
                    null
                }
            }
            .toSet()
    }

    fun selectBestStreamForDevice(
        currentStream: StreamSource,
        allStreams: List<StreamSource>,
        profile: CastDeviceProfile,
    ): AdaptedCastPlan {
        val pool = (listOf(currentStream) + allStreams)
            .distinctBy { it.url }
            .filter { s ->
                val u = s.url.trim().lowercase(Locale.ROOT)
                u.startsWith("http://") || u.startsWith("https://") ||
                    u.startsWith("file://") || u.startsWith("content://") || u.startsWith("/")
            }
            .ifEmpty { listOf(currentStream) }

        val best = pool.maxByOrNull { stream -> scoreStreamForProfile(stream, currentStream, profile) }
            ?: currentStream
        val mime = LocalLanMediaServer.inferVideoMimeType(best.url)
        val isLocal = LocalLanMediaServer.isLocalSource(best.url)
        val hasHeaders = best.headers.isNotEmpty()
        val isHttps = best.url.startsWith("https://", ignoreCase = true)
        val legacyHttpOnly = profile.kind in setOf(CastDeviceKind.SAMSUNG_TV, CastDeviceKind.GENERIC_TV) &&
            profile.supportedMimeTypes.isEmpty()
        val useRelay = isLocal || hasHeaders || (isHttps && legacyHttpOnly && !mime.contains("mpegurl"))

        val formatTag = when {
            mime.contains("mpegurl") -> "HLS"
            mime.contains("dash") -> "DASH"
            mime.contains("matroska") -> "MKV"
            mime.contains("webm") -> "WebM"
            else -> "MP4"
        }
        val delivery = if (useRelay) "Wi-Fi relay" else "Direct"
        val switched = best.url != currentStream.url
        val reason = buildString {
            if (switched) append("Adapted ")
            append("$formatTag • $delivery")
        }
        return AdaptedCastPlan(
            stream = best,
            mimeType = mime,
            useLocalRelay = useRelay,
            reason = reason,
        )
    }

    private fun scoreStreamForProfile(
        stream: StreamSource,
        currentStream: StreamSource,
        profile: CastDeviceProfile,
    ): Int {
        val mime = LocalLanMediaServer.inferVideoMimeType(stream.url).lowercase(Locale.ROOT)
        var score = 0
        // Slight preference for the stream the user is currently watching.
        if (stream.url == currentStream.url) score += 20

        // Prefer MIME types directly advertised by the TV's ConnectionManager Sink list.
        if (profile.supportedMimeTypes.isNotEmpty()) {
            if (profile.supportedMimeTypes.any { it == mime || (mime.contains("mp4") && it.contains("mp4")) }) {
                score += 60
            } else if (profile.supportedMimeTypes.any { it.contains("mpegurl") } && mime.contains("mpegurl")) {
                score += 55
            } else {
                score -= 25
            }
        }

        // Vendor heuristic preferences
        when {
            mime.contains("mp4") -> score += if (profile.kind.prefersMp4) 40 else 20
            mime.contains("mpegurl") -> score += if (profile.kind.prefersHls) 35 else 5
            mime.contains("matroska") -> score += if (profile.kind.supportsMkv) 25 else -35
            mime.contains("webm") -> score += if (profile.kind == CastDeviceKind.ANDROID_TV || profile.kind == CastDeviceKind.KODI_MEDIA_PLAYER) 15 else -15
            mime.contains("dash") -> score += if (profile.kind == CastDeviceKind.ANDROID_TV || profile.kind == CastDeviceKind.KODI_MEDIA_PLAYER) 10 else -30
        }

        // Direct streams without custom headers generally cast faster and more reliably.
        if (stream.headers.isEmpty()) score += 10
        if (stream.isLive && mime.contains("mpegurl")) score += 20
        return score
    }

    fun formatProtocolInfo(mimeType: String, profile: CastDeviceProfile): String {
        val safeMime = mimeType.ifBlank { "video/mp4" }
        return if (profile.kind.useDlnaProfileFlags) {
            val extra = when {
                safeMime.contains("mp4") -> "DLNA.ORG_PN=AVC_MP4_HP_HD_AAC;DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000"
                safeMime.contains("matroska") -> "DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000"
                else -> "DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01500000000000000000000000000000"
            }
            "http-get:*:$safeMime:$extra"
        } else {
            "http-get:*:$safeMime:*"
        }
    }
}
