package com.lagradost.cloudstream3.utils

import android.os.Handler
import android.os.Looper
import com.lagradost.cloudstream3.AudioFile
import com.lagradost.cloudstream3.IDownloadableMinimum
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.json
import com.lagradost.cloudstream3.mapper
import com.lagradost.cloudstream3.mvvm.launchSafe
import com.lagradost.cloudstream3.mvvm.logError
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.InternalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.serializer
import kotlinx.serialization.serializerOrNull
import kotlin.reflect.KClass
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

enum class Qualities(val value: Int, val defaultPriority: Int = value) {
    Unknown(400, 4),
    P144(144, 0),
    P240(240, 2),
    P360(360, 3),
    P480(480, 4),
    P576(576, 4),
    P720(720, 5),
    P1080(1080, 6),
    P1440(1440, 7),
    P2160(2160, 8);

    companion object {
        fun getStringByInt(qual: Int?): String = when (qual) {
            0 -> "Auto"
            Unknown.value -> ""
            P2160.value -> "4K"
            null -> ""
            else -> "${qual}p"
        }

        fun getStringByIntFull(quality: Int): String = when (quality) {
            0 -> "Auto"
            Unknown.value -> "Unknown"
            P2160.value -> "4K"
            else -> "${quality}p"
        }
    }
}

enum class ExtractorLinkType {
    VIDEO,
    M3U8,
    DASH,
    TORRENT,
    MAGNET;

    fun getMimeType(): String = when (this) {
        VIDEO -> "video/mp4"
        M3U8 -> "application/x-mpegURL"
        DASH -> "application/dash+xml"
        TORRENT -> "application/x-bittorrent"
        MAGNET -> "application/x-bittorrent"
    }
}

data class PlayListItem(
    val url: String,
    val durationUs: Long,
)

fun Long.toUs(): Long = this * 1_000_000L

open class ExtractorLink(
    open val source: String,
    open val name: String,
    override val url: String,
    override var referer: String,
    open var quality: Int,
    override var headers: Map<String, String> = mapOf(),
    open var extractorData: String? = null,
    open var type: ExtractorLinkType = inferType(url),
    open var audioTracks: List<AudioFile> = emptyList(),
) : IDownloadableMinimum {
    constructor(
        source: String,
        name: String,
        url: String,
        referer: String,
        quality: Int,
        type: ExtractorLinkType = inferType(url),
        headers: Map<String, String> = mapOf(),
        extractorData: String? = null,
    ) : this(
        source = source,
        name = name,
        url = url,
        referer = referer,
        quality = quality,
        headers = headers,
        extractorData = extractorData,
        type = type,
        audioTracks = emptyList(),
    )

    constructor(
        source: String,
        name: String,
        url: String,
        referer: String,
        quality: Int,
        isM3u8: Boolean = false,
        headers: Map<String, String> = mapOf(),
        extractorData: String? = null,
        isDash: Boolean = false,
    ) : this(
        source = source,
        name = name,
        url = url,
        referer = referer,
        quality = quality,
        headers = headers,
        extractorData = extractorData,
        type = when {
            isDash -> ExtractorLinkType.DASH
            isM3u8 -> ExtractorLinkType.M3U8
            else -> inferType(url)
        },
        audioTracks = emptyList(),
    )

    val isM3u8: Boolean get() = type == ExtractorLinkType.M3U8
    val isDash: Boolean get() = type == ExtractorLinkType.DASH

    @Volatile
    private var videoSize: Long? = null

    suspend fun getVideoSize(timeoutSeconds: Long = 3L): Long? {
        if (this.type != ExtractorLinkType.VIDEO) return null
        videoSize = videoSize ?: runCatching {
            val response = app.head(this.url, headers = headers, referer = referer, timeout = timeoutSeconds)
            response.headers["Content-Length"]?.toLong()
        }.getOrNull()
        return videoSize
    }

    fun getAllHeaders(): Map<String, String> = when {
        referer.isBlank() -> headers
        headers.keys.none { it.equals("referer", ignoreCase = true) } -> headers + ("referer" to referer)
        else -> headers
    }

    companion object {
        fun inferType(url: String): ExtractorLinkType {
            val lower = url.lowercase(Locale.ROOT)
            return when {
                lower.startsWith("magnet:") -> ExtractorLinkType.MAGNET
                lower.endsWith(".torrent") -> ExtractorLinkType.TORRENT
                lower.contains(".m3u8") -> ExtractorLinkType.M3U8
                lower.contains(".mpd") -> ExtractorLinkType.DASH
                else -> ExtractorLinkType.VIDEO
            }
        }
    }
}

abstract class ExtractorApi {
    abstract val name: String
    abstract val mainUrl: String
    abstract val requiresReferer: Boolean
    var sourcePlugin: String? = null

    open suspend fun getUrl(
        url: String,
        referer: String? = null,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        getUrl(url, referer)?.forEach(callback)
    }

    open suspend fun getUrl(url: String, referer: String? = null): List<ExtractorLink>? = null

    suspend fun getSafeUrl(
        url: String,
        referer: String? = null,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        try {
            getUrl(url, referer, subtitleCallback, callback)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            logError(e)
        }
    }

    open fun getExtractorUrl(id: String): String = id
}

data class ExtractorLinkPlayList(
    override val source: String,
    override val name: String,
    val playlist: List<PlayListItem>,
    override var referer: String,
    override var quality: Int,
    override var headers: Map<String, String> = mapOf(),
    override var extractorData: String? = null,
    override var type: ExtractorLinkType,
    override var audioTracks: List<AudioFile> = emptyList(),
) : ExtractorLink(
    source = source,
    name = name,
    url = "",
    referer = referer,
    quality = quality,
    headers = headers,
    extractorData = extractorData,
    type = type,
    audioTracks = audioTracks,
) {
    constructor(
        source: String,
        name: String,
        playlist: List<PlayListItem>,
        referer: String,
        quality: Int,
        isM3u8: Boolean = false,
        headers: Map<String, String> = mapOf(),
        extractorData: String? = null,
    ) : this(
        source = source,
        name = name,
        playlist = playlist,
        referer = referer,
        quality = quality,
        headers = headers,
        extractorData = extractorData,
        type = if (isM3u8) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO,
    )
}

@OptIn(ExperimentalSerializationApi::class, InternalSerializationApi::class)
object AppUtils {
    fun Any.toJson(): String = if (this is String) this else toJsonLiteral()

    fun Any.toJsonLiteral(): String {
        val serializer = runCatching { this::class.serializerOrNull() }.getOrNull()
            ?: json.serializersModule.getContextual(this::class)
        return if (serializer != null) {
            try {
                @Suppress("UNCHECKED_CAST")
                json.encodeToString(serializer as KSerializer<Any>, this)
            } catch (e: SerializationException) {
                logError(e)
                mapper.writeValueAsString(this)
            }
        } else {
            mapper.writeValueAsString(this)
        }
    }

    fun writeJson(obj: Any): String = obj.toJsonLiteral()

    fun <T : Any> parseJson(value: String, kClass: KClass<T>): T {
        val serializer = runCatching { kClass.serializerOrNull() }.getOrNull()
            ?: json.serializersModule.getContextual(kClass)
        if (serializer != null) {
            try {
                return json.decodeFromString(serializer, value)
            } catch (e: SerializationException) {
                logError(e)
            }
        }
        return mapper.readValue(value, kClass.java)
    }

    inline fun <reified T> parseJson(text: String): T = parseJsonClass(text, T::class.java)

    inline fun <reified T> tryParseJson(text: String?): T? {
        if (text.isNullOrBlank()) return null
        return runCatching { parseJsonClass(text, T::class.java) }.getOrNull()
    }

    @Suppress("UNCHECKED_CAST")
    fun <T> parseJsonClass(text: String, clazz: Class<T>): T {
        val kClass = (clazz as Class<Any>).kotlin
        val serializer = runCatching { kClass.serializerOrNull() }.getOrNull()
            ?: json.serializersModule.getContextual(kClass)
        if (serializer != null) {
            try {
                return json.decodeFromString(serializer, text) as T
            } catch (_: Throwable) {
                // Fall through to Jackson
            }
        }
        return mapper.readValue(text, clazz)
    }

    @Suppress("UNCHECKED_CAST")
    fun parseToMap(text: String): Map<String, Any?> =
        runCatching { mapper.readValue(text, Map::class.java) as Map<String, Any?> }.getOrDefault(emptyMap())
}

/**
 * Pure Kotlin Dean Edwards JS packer unpacker used by many CloudStream providers/extractors.
 */
class JsUnpacker(private val packedJS: String?) {
    fun detect(): Boolean =
        packedJS?.contains("eval(function(p,a,c,k,e,") == true

    fun unpack(): String? {
        val raw = packedJS ?: return null
        val match = Regex("""}\('(.+)',(\d+),(\d+),'([^']+)'\.split\('\|'\)""").find(raw)
            ?: return null
        var payload = match.groupValues[1]
        val radix = match.groupValues[2].toIntOrNull() ?: return null
        val count = match.groupValues[3].toIntOrNull() ?: return null
        val symtab = match.groupValues[4].split('|')
        if (symtab.size < count) return null
        for (i in count - 1 downTo 0) {
            val token = encodeBase(i, radix)
            val replacement = symtab.getOrNull(i).orEmpty()
            if (replacement.isNotEmpty()) {
                payload = payload.replace(Regex("\\b${Regex.escape(token)}\\b"), Regex.escapeReplacement(replacement))
            }
        }
        return payload
    }

    private fun encodeBase(value: Int, radix: Int): String {
        val chars = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"
        if (value == 0) return "0"
        if (radix <= 1 || radix > chars.length) return value.toString()
        var n = value
        val sb = StringBuilder()
        while (n > 0) {
            sb.append(chars[n % radix])
            n /= radix
        }
        return sb.reverse().toString()
    }
}

/**
 * CloudStream `M3u8Helper` compatibility class backed by the guarded `app` client.
 * Must remain a `class` with a `companion object` (not an `object`) so dynamically loaded
 * `.cs3` plugins compiled against official CloudStream can resolve `M3u8Helper$Companion`
 * and `generateM3u8$default`.
 */
class M3u8Helper {
    data class M3u8Stream(
        val streamUrl: String,
        val quality: Int? = null,
        val headers: Map<String, String> = mapOf(),
    )

    suspend fun m3u8Generation(m3u8: M3u8Stream, returnThis: Boolean? = true): List<M3u8Stream> {
        val text = runCatching {
            app.get(m3u8.streamUrl, headers = m3u8.headers).text
        }.getOrNull().orEmpty()
        val results = mutableListOf<M3u8Stream>()
        if (text.contains("#EXT-X-STREAM-INF")) {
            val lines = text.lines()
            val base = m3u8.streamUrl.substringBeforeLast('/') + "/"
            var i = 0
            while (i < lines.size) {
                val line = lines[i].trim()
                if (line.startsWith("#EXT-X-STREAM-INF")) {
                    val res = Regex("""RESOLUTION=\d+x(\d+)""").find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()
                        ?: m3u8.quality
                    val nextLine = lines.getOrNull(i + 1)?.trim().orEmpty()
                    if (nextLine.isNotBlank() && !nextLine.startsWith("#")) {
                        val variantUrl = when {
                            nextLine.startsWith("http://", true) || nextLine.startsWith("https://", true) -> nextLine
                            nextLine.startsWith("/") -> {
                                val origin = m3u8.streamUrl.substringBefore("://") + "://" +
                                    m3u8.streamUrl.substringAfter("://").substringBefore('/')
                                origin + nextLine
                            }
                            else -> base + nextLine
                        }
                        results.add(
                            M3u8Stream(
                                streamUrl = variantUrl,
                                quality = res,
                                headers = m3u8.headers,
                            ),
                        )
                    }
                    i += 2
                } else {
                    i++
                }
            }
        }
        if (results.isEmpty() && returnThis != false) {
            results.add(m3u8)
        }
        return results
    }

    companion object {
        suspend fun generateM3u8(
            source: String,
            streamUrl: String,
            referer: String,
            quality: Int? = null,
            headers: Map<String, String> = mapOf(),
            name: String = source,
        ): List<ExtractorLink> {
            val mergedHeaders = headers.toMutableMap()
            if (referer.isNotBlank() && mergedHeaders.keys.none { it.equals("Referer", true) }) {
                mergedHeaders["Referer"] = referer
            }
            val generated = M3u8Helper().m3u8Generation(
                M3u8Stream(
                    streamUrl = streamUrl,
                    quality = quality,
                    headers = mergedHeaders,
                ),
                returnThis = true,
            )
            return generated.map { stream ->
                val res = stream.quality ?: quality ?: Qualities.Unknown.value
                val displayName = if (generated.size > 1 && stream.quality != null) "$name ${stream.quality}p" else name
                ExtractorLink(
                    source = source,
                    name = displayName,
                    url = stream.streamUrl,
                    referer = referer,
                    quality = res,
                    type = ExtractorLinkType.M3U8,
                    headers = stream.headers,
                )
            }
        }
    }
}

fun base64Decode(str: String): String =
    String(android.util.Base64.decode(str, android.util.Base64.DEFAULT), Charsets.UTF_8)

fun base64DecodeArray(str: String): ByteArray =
    android.util.Base64.decode(str, android.util.Base64.DEFAULT)

fun base64Encode(array: ByteArray): String =
    android.util.Base64.encodeToString(array, android.util.Base64.NO_WRAP)

fun base64Encode(str: String): String =
    base64Encode(str.toByteArray(Charsets.UTF_8))

fun extractHostname(url: String): String =
    runCatching { java.net.URI(url).host.orEmpty().removePrefix("www.") }.getOrDefault("")

fun shortLinkFixer(url: String): String = url.trim()

object Coroutines {
    private fun ioCtx() = Dispatchers.IO + com.lagradost.cloudstream3.plugins.ExtensionRuntimeContextHolder.captureCurrentCoroutineContext()
    private fun mainCtx() = Dispatchers.Main + com.lagradost.cloudstream3.plugins.ExtensionRuntimeContextHolder.captureCurrentCoroutineContext()

    fun <T> T.main(work: suspend (T) -> Unit): Job {
        val value = this
        return CoroutineScope(mainCtx()).launchSafe { work(value) }
    }

    fun <T> T.ioSafe(work: suspend CoroutineScope.(T) -> Unit): Job {
        val value = this
        return CoroutineScope(ioCtx()).launchSafe { work(value) }
    }

    fun ioSafe(work: suspend CoroutineScope.() -> Unit): Job =
        CoroutineScope(ioCtx()).launchSafe(block = work)

    suspend fun <T, V> V.ioWorkSafe(work: suspend CoroutineScope.(V) -> T): T? {
        val value = this
        return withContext(ioCtx()) {
            try {
                work(value)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                logError(e)
                null
            }
        }
    }

    suspend fun <T, V> V.ioWork(work: suspend CoroutineScope.(V) -> T): T {
        val value = this
        return withContext(ioCtx()) { work(value) }
    }

    fun <T> ioWork(work: suspend CoroutineScope.() -> T): Deferred<T> =
        CoroutineScope(ioCtx()).async(block = work)

    suspend fun <T, V> V.mainWork(work: suspend CoroutineScope.(V) -> T): T {
        val value = this
        return withContext(mainCtx()) { work(value) }
    }

    fun runOnMainThread(work: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            work()
        } else {
            Handler(Looper.getMainLooper()).post(work)
        }
    }

    fun <T> atomicListOf(vararg items: T): MutableList<T> =
        java.util.concurrent.CopyOnWriteArrayList(items.toList())
}
