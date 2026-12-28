@file:JvmName("ExtractorApiKt")

package com.lagradost.cloudstream3.utils

import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.mvvm.logError
import com.lagradost.cloudstream3.plugins.ExtensionRuntimeContextHolder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import java.util.Locale
import java.util.UUID

val INFER_TYPE: ExtractorLinkType? = null

val CLEARKEY_UUID: UUID = UUID(-0x1d8e62a7567a4c37L, 0x781AB030AF78D30EL)
val WIDEVINE_UUID: UUID = UUID(-0x121074568629b532L, -0x5c37d8232ae2de13L)
val PLAYREADY_UUID: UUID = UUID(-0x65fb0f8667bfbd7aL, -0x546d19a41f77a06bL)

val extractorApis: MutableList<ExtractorApi> = java.util.concurrent.CopyOnWriteArrayList()

fun getExtractorApiFromName(name: String): ExtractorApi =
    extractorApis.firstOrNull { it.name.equals(name, ignoreCase = true) }
        ?: com.lagradost.cloudstream3.extractors.builtInCompatExtractors.firstOrNull {
            it.name.equals(name, ignoreCase = true)
        }
        ?: com.lagradost.cloudstream3.extractors.generatedCompatExtractors.firstOrNull {
            it.name.equals(name, ignoreCase = true)
        }
        ?: object : ExtractorApi() {
            override val name: String = name
            override val mainUrl: String = ""
            override val requiresReferer: Boolean = false
        }

fun requireReferer(name: String): Boolean =
    getExtractorApiFromName(name).requiresReferer

suspend fun newExtractorLink(
    source: String,
    name: String,
    url: String,
    type: ExtractorLinkType? = INFER_TYPE,
    initializer: suspend ExtractorLink.() -> Unit = {},
): ExtractorLink {
    val resolvedType = type ?: ExtractorLink.inferType(url)
    val builder = ExtractorLink(
        source = source,
        name = name,
        url = url,
        referer = "",
        quality = Qualities.Unknown.value,
        type = resolvedType,
    )
    builder.initializer()
    return builder
}

suspend fun newDrmExtractorLink(
    source: String,
    name: String,
    url: String,
    type: ExtractorLinkType? = null,
    uuid: UUID = CLEARKEY_UUID,
    initializer: suspend DrmExtractorLink.() -> Unit = {},
): DrmExtractorLink {
    val builder = DrmExtractorLink(
        source = source,
        name = name,
        url = url,
        type = type ?: ExtractorLink.inferType(url),
        uuid = uuid,
    )
    builder.initializer()
    return builder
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

private val packedRegex = Regex("""eval\(function\(p,a,c,k,e,.*\)\)""")

fun getPacked(string: String): String? = packedRegex.find(string)?.value

fun getAndUnpack(string: String): String {
    val packedText = getPacked(string)
    return JsUnpacker(packedText).unpack() ?: string
}

suspend fun unshortenLinkSafe(url: String): String = try {
    if (ShortLink.isShortLink(url)) ShortLink.unshorten(url) else url
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    logError(e)
    url
}

fun httpsify(url: String): String = if (url.startsWith("//")) "https:$url" else url

val schemaStripRegex = Regex("""^(https?:)?//(www\.)?""", RegexOption.IGNORE_CASE)

suspend fun getPostForm(requestUrl: String, html: String): String? {
    val document = org.jsoup.Jsoup.parse(html)
    val inputs = document.select("Form > input")
    if (inputs.size < 4) return null
    var op: String? = null
    var id: String? = null
    var mode: String? = null
    var hash: String? = null
    for (input in inputs) {
        val value = input.attr("value")
        when (input.attr("name")) {
            "op" -> op = value
            "id" -> id = value
            "mode" -> mode = value
            "hash" -> hash = value
        }
    }
    if (op == null || id == null || mode == null || hash == null) return null
    kotlinx.coroutines.delay(5000)
    return com.lagradost.cloudstream3.app.post(
        requestUrl,
        headers = mapOf(
            "content-type" to "application/x-www-form-urlencoded",
            "referer" to requestUrl,
            "user-agent" to com.lagradost.cloudstream3.USER_AGENT,
        ),
        data = mapOf("op" to op, "id" to id, "mode" to mode, "hash" to hash),
    ).text
}

fun ExtractorApi.fixUrl(url: String): String {
    if (url.startsWith("http") || url.startsWith("{\"")) return url
    if (url.isEmpty()) return ""
    if (url.startsWith("//")) return "https:$url"
    val base = mainUrl.trimEnd('/')
    return if (url.startsWith('/')) "$base$url" else "$base/$url"
}

private val staticExtractorEntries: List<Pair<ExtractorApi, String>> by lazy {
    (com.lagradost.cloudstream3.extractors.generatedCompatExtractors +
        com.lagradost.cloudstream3.extractors.builtInCompatExtractors).map { ext ->
        ext to ext.mainUrl.lowercase(Locale.ROOT).replace(schemaStripRegex, "").trimEnd('/')
    }
}

private fun normalizeHostPrefix(url: String): String =
    url.lowercase(Locale.ROOT).replace(schemaStripRegex, "").trimEnd('/')

private fun isDirectMediaUrl(lowerUrl: String): Boolean =
    lowerUrl.contains(".m3u8") ||
        lowerUrl.contains(".mp4") ||
        lowerUrl.contains(".mpd") ||
        lowerUrl.contains(".mkv") ||
        lowerUrl.contains(".webm")

private suspend fun tryMatchHostPrefix(
    extractors: List<ExtractorApi>,
    compareUrl: String,
    cleanUrl: String,
    referer: String?,
    subtitleCallback: (SubtitleFile) -> Unit,
    callback: (ExtractorLink) -> Unit,
): Boolean {
    for (index in extractors.lastIndex downTo 0) {
        val extractor = extractors[index]
        val host = normalizeHostPrefix(extractor.mainUrl)
        if (host.isNotEmpty() && compareUrl.startsWith(host)) {
            try {
                extractor.getUrl(cleanUrl, referer, subtitleCallback, callback)
                return true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                logError(e)
            }
        }
    }
    return false
}

private suspend fun tryFuzzyMatch(
    extractors: List<ExtractorApi>,
    cleanUrl: String,
    referer: String?,
    subtitleCallback: (SubtitleFile) -> Unit,
    callback: (ExtractorLink) -> Unit,
): Boolean {
    for (index in extractors.lastIndex downTo 0) {
        val extractor = extractors[index]
        if (extractor.mainUrl.isNotBlank() && Levenshtein.partialRatio(extractor.mainUrl, cleanUrl) > 80) {
            try {
                extractor.getUrl(cleanUrl, referer, subtitleCallback, callback)
                return true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                logError(e)
            }
        }
    }
    return false
}

suspend fun loadExtractor(
    url: String,
    referer: String? = null,
    subtitleCallback: (SubtitleFile) -> Unit,
    callback: (ExtractorLink) -> Unit,
): Boolean {
    coroutineScope { ensureActive() }
    val cleanUrl = unshortenLinkSafe(url.trim())
    if (cleanUrl.isEmpty()) return false
    val compareUrl = cleanUrl.lowercase(Locale.ROOT).replace(schemaStripRegex, "")

    // Plugin-registered extractors take priority (reverse order, zero list allocation).
    val scoped = ExtensionRuntimeContextHolder.currentSink()?.extractorApis
    if (!scoped.isNullOrEmpty() && tryMatchHostPrefix(scoped, compareUrl, cleanUrl, referer, subtitleCallback, callback)) {
        return true
    }
    if (extractorApis.isNotEmpty() && tryMatchHostPrefix(extractorApis, compareUrl, cleanUrl, referer, subtitleCallback, callback)) {
        return true
    }

    // Pre-normalized built-in & mirror extractors (avoids 334+ regex strips per call).
    val statics = staticExtractorEntries
    for (index in statics.lastIndex downTo 0) {
        val (extractor, host) = statics[index]
        if (host.isNotEmpty() && compareUrl.startsWith(host)) {
            try {
                extractor.getUrl(cleanUrl, referer, subtitleCallback, callback)
                return true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                logError(e)
            }
        }
    }

    // Fast path for direct media URLs before running 334-way fuzzy Levenshtein matching.
    if (isDirectMediaUrl(cleanUrl.lowercase(Locale.ROOT))) {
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

    // Mirror-domain fuzzy fallback.
    if (!scoped.isNullOrEmpty() && tryFuzzyMatch(scoped, cleanUrl, referer, subtitleCallback, callback)) {
        return true
    }
    if (extractorApis.isNotEmpty() && tryFuzzyMatch(extractorApis, cleanUrl, referer, subtitleCallback, callback)) {
        return true
    }
    for (index in statics.lastIndex downTo 0) {
        val (extractor, host) = statics[index]
        if (host.isNotEmpty() && Levenshtein.partialRatio(host, compareUrl) > 80) {
            try {
                extractor.getUrl(cleanUrl, referer, subtitleCallback, callback)
                return true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                logError(e)
            }
        }
    }
    return false
}

suspend fun loadExtractor(
    url: String,
    subtitleCallback: (SubtitleFile) -> Unit,
    callback: (ExtractorLink) -> Unit,
): Boolean = loadExtractor(url, null, subtitleCallback, callback)
