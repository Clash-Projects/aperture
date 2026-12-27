@file:JvmName("ExtractorApiKt")

package com.lagradost.cloudstream3.utils

import com.lagradost.cloudstream3.plugins.ExtensionRuntimeContextHolder
import java.util.Locale

suspend fun newExtractorLink(
    source: String,
    name: String,
    url: String,
    type: ExtractorLinkType = ExtractorLink.inferType(url),
    initializer: suspend ExtractorLinkBuilder.() -> Unit = {},
): ExtractorLink = ExtractorLinkBuilder(source, name, url, type).apply { initializer() }.build()

open class SubtitleFile(
    val lang: String,
    val url: String,
    val headers: Map<String, String>? = null,
)

suspend fun newSubtitleFile(
    lang: String,
    url: String,
    initializer: suspend SubtitleFileBuilder.() -> Unit = {},
): SubtitleFile {
    val builder = SubtitleFileBuilder(lang, url)
    builder.initializer()
    return SubtitleFile(lang = builder.lang, url = builder.url, headers = builder.headers)
}

fun getQualityFromName(qualityName: String?): Int {
    if (qualityName.isNullOrBlank()) return Qualities.Unknown.value
    val match = Regex("""(\d{3,4})\s*p?""", RegexOption.IGNORE_CASE).find(qualityName)
    val digits = match?.groupValues?.getOrNull(1)?.toIntOrNull()
    if (digits != null) {
        return when {
            digits >= 2160 -> Qualities.P2160.value
            digits >= 1440 -> Qualities.P1440.value
            digits >= 1080 -> Qualities.P1080.value
            digits >= 720 -> Qualities.P720.value
            digits >= 576 -> Qualities.P576.value
            digits >= 480 -> Qualities.P480.value
            digits >= 360 -> Qualities.P360.value
            digits >= 240 -> Qualities.P240.value
            digits >= 144 -> Qualities.P144.value
            else -> Qualities.Unknown.value
        }
    }
    return when {
        qualityName.contains("4k", true) || qualityName.contains("uhd", true) -> Qualities.P2160.value
        qualityName.contains("2k", true) || qualityName.contains("qhd", true) -> Qualities.P1440.value
        qualityName.contains("fhd", true) || qualityName.contains("full", true) || qualityName.contains("hdr", true) -> Qualities.P1080.value
        qualityName.contains("hd", true) -> Qualities.P720.value
        qualityName.contains("sd", true) -> Qualities.P480.value
        else -> Qualities.Unknown.value
    }
}

fun getQualityFromString(str: String?): Int = getQualityFromName(str)

suspend fun loadExtractor(
    url: String,
    referer: String? = null,
    subtitleCallback: (SubtitleFile) -> Unit,
    callback: (ExtractorLink) -> Unit,
): Boolean {
    val cleanUrl = url.trim()
    if (cleanUrl.isEmpty()) return false
    val sink = ExtensionRuntimeContextHolder.currentSink()
    val registered = sink?.extractorApis.orEmpty()
    val matched = registered.firstOrNull { ext ->
        val host = ext.mainUrl.removePrefix("https://").removePrefix("http://").substringBefore('/').trimEnd('.')
        host.isNotEmpty() && cleanUrl.contains(host, ignoreCase = true)
    }
    if (matched != null) {
        matched.getUrl(cleanUrl, referer, subtitleCallback, callback)
        return true
    }
    val lower = cleanUrl.lowercase(Locale.ROOT)
    if (lower.contains(".m3u8") || lower.contains(".mp4") || lower.contains(".mpd") || lower.contains(".mkv") || lower.contains(".webm")) {
        callback(
            ExtractorLink(
                source = "Direct",
                name = "Direct",
                url = cleanUrl,
                referer = referer.orEmpty(),
                quality = getQualityFromName(cleanUrl),
                type = ExtractorLink.inferType(cleanUrl),
            ),
        )
        return true
    }
    return false
}

suspend fun loadExtractor(
    url: String,
    subtitleCallback: (SubtitleFile) -> Unit,
    callback: (ExtractorLink) -> Unit,
): Boolean = loadExtractor(url, null, subtitleCallback, callback)
