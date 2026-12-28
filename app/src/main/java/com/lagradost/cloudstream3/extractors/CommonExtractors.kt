package com.lagradost.cloudstream3.extractors

import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.USER_AGENT
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.utils.ExtractorApi
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.M3u8Helper
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream3.utils.getAndUnpack
import com.lagradost.cloudstream3.utils.getPacked
import com.lagradost.cloudstream3.utils.getQualityFromName
import java.util.Locale

private val STREAM_SRC_REGEX = Regex("""(?:file|src)\s*[:=]\s*["'](https?://[^"']+\.(?:m3u8|mpd|mp4|mkv|webm)[^"']*)["']""", RegexOption.IGNORE_CASE)
private val TRACK_REGEX = Regex("""file\s*[:=]\s*["'](https?://[^"']+\.(?:vtt|srt)[^"']*)["'][^}]{0,120}(?:label\s*[:=]\s*["']([^"']+)["'])?""", RegexOption.IGNORE_CASE)

internal suspend fun extractPackedOrSourcesCompat(
    sourceName: String,
    url: String,
    referer: String?,
    subtitleCallback: (SubtitleFile) -> Unit,
    callback: (ExtractorLink) -> Unit,
): Boolean = extractPackedOrSources(sourceName, url, referer, subtitleCallback, callback)

private suspend fun extractPackedOrSources(
    sourceName: String,
    url: String,
    referer: String?,
    subtitleCallback: (SubtitleFile) -> Unit,
    callback: (ExtractorLink) -> Unit,
): Boolean {
    val ref = referer?.takeIf { it.isNotBlank() } ?: url
    val resp = runCatching {
        app.get(url, headers = mapOf("User-Agent" to USER_AGENT, "Referer" to ref))
    }.getOrNull() ?: return false
    val html = resp.text
    val unpacked = buildString {
        append(html)
        getPacked(html)?.let { packed ->
            append('\n')
            append(getAndUnpack(packed))
        }
        Regex("""eval\(function\(p,a,c,k,e,[dr]\).*?</script>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .findAll(html)
            .forEach { m ->
                getPacked(m.value)?.let { packed ->
                    append('\n')
                    append(getAndUnpack(packed))
                }
            }
        val hunter = com.lagradost.cloudstream3.utils.JsHunter(html)
        if (hunter.detect()) {
            hunter.dehunt()?.let {
                append('\n')
                append(it)
            }
        }
    }

    val seen = mutableSetOf<String>()
    for (match in STREAM_SRC_REGEX.findAll(unpacked)) {
        val streamUrl = match.groupValues[1].replace("\\/", "/").trim()
        if (streamUrl.isEmpty() || !seen.add(streamUrl)) continue
        if (streamUrl.contains(".m3u8", ignoreCase = true)) {
            M3u8Helper.generateM3u8(
                source = sourceName,
                streamUrl = streamUrl,
                referer = ref,
                headers = mapOf("User-Agent" to USER_AGENT, "Referer" to ref),
            ).forEach(callback)
        } else {
            callback(
                ExtractorLink(
                    source = sourceName,
                    name = sourceName,
                    url = streamUrl,
                    referer = ref,
                    quality = getQualityFromName(streamUrl),
                    type = ExtractorLink.inferType(streamUrl),
                    headers = mapOf("User-Agent" to USER_AGENT, "Referer" to ref),
                ),
            )
        }
    }
    for (sub in TRACK_REGEX.findAll(unpacked)) {
        val subUrl = sub.groupValues[1].replace("\\/", "/").trim()
        val label = sub.groupValues[2].ifBlank { "Subtitle" }
        if (subUrl.isNotEmpty() && seen.add("sub:$subUrl")) {
            subtitleCallback(SubtitleFile(lang = label, url = subUrl))
        }
    }
    return seen.any { !it.startsWith("sub:") }
}

open class PixelDrain : ExtractorApi() {
    override var name: String = "PixelDrain"
    override var mainUrl: String = "https://pixeldrain.com"
    override val requiresReferer: Boolean = true

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        val id = Regex("""/u/([A-Za-z0-9]+)""").find(url)?.groupValues?.getOrNull(1)
        val target = if (!id.isNullOrBlank()) "$mainUrl/api/file/$id?download" else url
        callback(
            ExtractorLink(
                source = name,
                name = name,
                url = target,
                referer = url,
                quality = Qualities.Unknown.value,
                type = ExtractorLink.inferType(target),
            ),
        )
    }
}

open class PixelDrainDev : PixelDrain() {
    override var mainUrl: String = "https://pixeldrain.dev"
}

open class StreamWishExtractor : ExtractorApi() {
    override var name: String = "StreamWish"
    override var mainUrl: String = "https://streamwish.com"
    override val requiresReferer: Boolean = true

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSources(name, url, referer, subtitleCallback, callback)
    }
}

open class VidHidePro : ExtractorApi() {
    override var name: String = "VidHidePro"
    override var mainUrl: String = "https://vidhidepro.com"
    override val requiresReferer: Boolean = true

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSources(name, url, referer, subtitleCallback, callback)
    }
}

open class Filesim : ExtractorApi() {
    override var name: String = "Filesim"
    override var mainUrl: String = "https://files.im"
    override val requiresReferer: Boolean = true

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSources(name, url, referer, subtitleCallback, callback)
    }
}

open class Filemoon : Filesim() {
    override var name: String = "Filemoon"
    override var mainUrl: String = "https://filemoon.sx"
}

open class FilemoonV2 : Filesim() {
    override var name: String = "FileMoon"
    override var mainUrl: String = "https://filemoon.sx"
}

open class FileMoon : FilemoonV2() {
    override var name: String = "FileMoon"
    override var mainUrl: String = "https://filemoon.sx"
}

open class FileMoonIn : FilemoonV2() {
    override var mainUrl: String = "https://filemoon.in"
}

open class FileMoonSx : FilemoonV2() {
    override var mainUrl: String = "https://filemoon.sx"
}

open class Vidmoly : ExtractorApi() {
    override var name: String = "Vidmoly"
    override var mainUrl: String = "https://vidmoly.net"
    override val requiresReferer: Boolean = true

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        val embedUrl = if (url.contains("/w/")) url.replaceFirst("/w/", "/embed-") + ".html" else url
        extractPackedOrSources(name, embedUrl, referer ?: mainUrl, subtitleCallback, callback)
    }
}

open class DoodLaExtractor : ExtractorApi() {
    override var name: String = "DoodStream"
    override var mainUrl: String = "https://dood.la"
    override val requiresReferer: Boolean = true

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        val embedUrl = url.replace("/d/", "/e/")
        val resp = runCatching {
            app.get(embedUrl, referer = referer ?: mainUrl)
        }.getOrNull() ?: return
        val passMd5 = Regex("""/pass_md5/[^'"]+""").find(resp.text)?.value ?: return
        val origin = runCatching {
            val u = java.net.URI(resp.url)
            "${u.scheme}://${u.host}"
        }.getOrDefault(mainUrl.trimEnd('/'))
        val prefix = runCatching {
            app.get("$origin$passMd5", referer = embedUrl).text.trim()
        }.getOrNull().orEmpty()
        if (!prefix.startsWith("http")) return
        val token = passMd5.substringAfterLast('/')
        val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
        val rand = buildString { repeat(10) { append(chars.random()) } }
        val finalUrl = "${prefix}${rand}?token=$token&expiry=${System.currentTimeMillis()}"
        callback(
            ExtractorLink(
                source = name,
                name = name,
                url = finalUrl,
                referer = "$origin/",
                quality = Qualities.Unknown.value,
                type = ExtractorLinkType.VIDEO,
                headers = mapOf("Referer" to "$origin/", "User-Agent" to USER_AGENT),
            ),
        )
    }
}

open class StreamTape : ExtractorApi() {
    override var name: String = "StreamTape"
    override var mainUrl: String = "https://streamtape.com"
    override val requiresReferer: Boolean = false

    override suspend fun getUrl(url: String, referer: String?): List<ExtractorLink>? {
        val html = runCatching { app.get(url, referer = referer).text }.getOrNull() ?: return null
        val match = Regex("""botlink'\)\.innerHTML\s*=\s*['"]([^'"]+)['"]\s*\+\s*\((?:['"]([^'"]+)['"])\.substring\((\d+)\)(?:\.substring\((\d+)\))?\)""").find(html)
            ?: return null
        val left = match.groupValues[1]
        val right = match.groupValues[2]
        val sub1 = match.groupValues[3].toIntOrNull() ?: 0
        val sub2 = match.groupValues.getOrNull(4)?.toIntOrNull() ?: 0
        val part = right.drop(sub1).drop(sub2)
        val raw = "${left}${part}&stream=1"
        val finalUrl = when {
            raw.startsWith("//") -> "https:$raw"
            raw.startsWith("http") -> raw
            else -> "https://$raw"
        }
        return listOf(
            ExtractorLink(
                source = name,
                name = name,
                url = finalUrl,
                referer = url,
                quality = Qualities.Unknown.value,
                type = ExtractorLinkType.VIDEO,
            ),
        )
    }
}

open class VidStack : ExtractorApi() {
    override var name: String = "VidStack"
    override var mainUrl: String = "https://vidstack.io"
    override val requiresReferer: Boolean = true

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSources(name, url, referer, subtitleCallback, callback)
    }
}

open class StreamSB : ExtractorApi() {
    override var name: String = "StreamSB"
    override var mainUrl: String = "https://sbembed.com"
    override val requiresReferer: Boolean = false

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSources(name, url, referer, subtitleCallback, callback)
    }
}

open class ByseSX : ExtractorApi() {
    override var name: String = "ByseSX"
    override var mainUrl: String = "https://bysesx.com"
    override val requiresReferer: Boolean = true

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSources(name, url, referer, subtitleCallback, callback)
    }
}

open class GDMirrorbot : ExtractorApi() {
    override var name: String = "GDMirrorbot"
    override var mainUrl: String = "https://gdmirrorbot.nl"
    override val requiresReferer: Boolean = false

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSources(name, url, referer, subtitleCallback, callback)
    }
}

open class MixDrop : ExtractorApi() {
    override var name: String = "MixDrop"
    override var mainUrl: String = "https://mixdrop.co"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit) {
        extractPackedOrSources(name, url, referer, subtitleCallback, callback)
    }
}

open class Mp4Upload : ExtractorApi() {
    override var name: String = "Mp4Upload"
    override var mainUrl: String = "https://www.mp4upload.com"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit) {
        extractPackedOrSources(name, url, referer, subtitleCallback, callback)
    }
}

open class Voe : ExtractorApi() {
    override var name: String = "Voe"
    override var mainUrl: String = "https://voe.sx"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit) {
        extractPackedOrSources(name, url, referer, subtitleCallback, callback)
    }
}

open class Uqload : ExtractorApi() {
    override var name: String = "Uqload"
    override var mainUrl: String = "https://uqload.to"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit) {
        extractPackedOrSources(name, url, referer, subtitleCallback, callback)
    }
}

open class Gofile : ExtractorApi() {
    override var name: String = "Gofile"
    override var mainUrl: String = "https://gofile.io"
    override val requiresReferer: Boolean = false
}

open class LuluStream : ExtractorApi() {
    override var name: String = "LuluStream"
    override var mainUrl: String = "https://lulustream.com"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit) {
        extractPackedOrSources(name, url, referer, subtitleCallback, callback)
    }
}

open class Sendvid : ExtractorApi() {
    override var name: String = "Sendvid"
    override var mainUrl: String = "https://sendvid.com"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit) {
        extractPackedOrSources(name, url, referer, subtitleCallback, callback)
    }
}

open class OkRuExtractor : ExtractorApi() {
    override var name: String = "OkRu"
    override var mainUrl: String = "https://ok.ru"
    override val requiresReferer: Boolean = false
}

open class VkExtractor : ExtractorApi() {
    override var name: String = "VK"
    override var mainUrl: String = "https://vk.com"
    override val requiresReferer: Boolean = true
}

open class UpstreamExtractor : ExtractorApi() {
    override var name: String = "Upstream"
    override var mainUrl: String = "https://upstream.to"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit) {
        extractPackedOrSources(name, url, referer, subtitleCallback, callback)
    }
}

open class Streamlare : ExtractorApi() {
    override var name: String = "Streamlare"
    override var mainUrl: String = "https://streamlare.com"
    override val requiresReferer: Boolean = false
}

open class Streamhub : ExtractorApi() {
    override var name: String = "Streamhub"
    override var mainUrl: String = "https://streamhub.to"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit) {
        extractPackedOrSources(name, url, referer, subtitleCallback, callback)
    }
}

open class Supervideo : ExtractorApi() {
    override var name: String = "Supervideo"
    override var mainUrl: String = "https://supervideo.tv"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit) {
        extractPackedOrSources(name, url, referer, subtitleCallback, callback)
    }
}

val builtInCompatExtractors: List<ExtractorApi> = listOf(
    PixelDrain(),
    PixelDrainDev(),
    StreamWishExtractor(),
    VidHidePro(),
    Filesim(),
    Filemoon(),
    FilemoonV2(),
    FileMoon(),
    FileMoonIn(),
    FileMoonSx(),
    Vidmoly(),
    DoodLaExtractor(),
    StreamTape(),
    VidStack(),
    StreamSB(),
    ByseSX(),
    GDMirrorbot(),
    MixDrop(),
    Mp4Upload(),
    Voe(),
    Uqload(),
    LuluStream(),
    Sendvid(),
    UpstreamExtractor(),
    Streamhub(),
    Supervideo(),
)
