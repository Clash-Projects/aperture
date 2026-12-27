package com.lagradost.cloudstream3.utils

import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.plugins.ExtensionRuntimeContextHolder
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import java.lang.reflect.Modifier
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type
import java.util.Locale
import kotlin.math.pow

enum class Qualities(val value: Int) {
    Unknown(400),
    P144(144),
    P240(240),
    P360(360),
    P480(480),
    P576(576),
    P720(720),
    P1080(1080),
    P1440(1440),
    P2160(2160),
}

enum class ExtractorLinkType {
    VIDEO,
    M3U8,
    DASH,
    TORRENT,
    MAGNET,
}

open class ExtractorLink(
    open val source: String,
    open val name: String,
    open val url: String,
    open val referer: String,
    open val quality: Int,
    open val type: ExtractorLinkType = inferType(url),
    open val headers: Map<String, String> = mapOf(),
    open val extractorData: String? = null,
) {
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
        type = when {
            isDash -> ExtractorLinkType.DASH
            isM3u8 -> ExtractorLinkType.M3U8
            else -> inferType(url)
        },
        headers = headers,
        extractorData = extractorData,
    )

    val isM3u8: Boolean get() = type == ExtractorLinkType.M3U8
    val isDash: Boolean get() = type == ExtractorLinkType.DASH

    var mutableReferer: String = referer
    var mutableQuality: Int = quality
    var mutableHeaders: Map<String, String> = headers
    var mutableExtractorData: String? = extractorData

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

class ExtractorLinkBuilder(
    val source: String,
    val name: String,
    val url: String,
    var type: ExtractorLinkType = ExtractorLink.inferType(url),
) {
    var referer: String = ""
    var quality: Int = Qualities.Unknown.value
    var headers: Map<String, String> = mapOf()
    var extractorData: String? = null

    fun build(): ExtractorLink = ExtractorLink(
        source = source,
        name = name,
        url = url,
        referer = referer,
        quality = quality,
        type = type,
        headers = headers,
        extractorData = extractorData,
    )
}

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

class SubtitleFileBuilder(var lang: String, var url: String) {
    var headers: Map<String, String>? = null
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

abstract class ExtractorApi {
    abstract val name: String
    abstract val mainUrl: String
    abstract val requiresReferer: Boolean

    open suspend fun getUrl(
        url: String,
        referer: String? = null,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        getUrl(url, referer)?.forEach(callback)
    }

    open suspend fun getUrl(url: String, referer: String? = null): List<ExtractorLink>? = null
}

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
    // If URL is already a direct playable stream, emit it directly.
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

object AppUtils {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun toJson(obj: Any): String = toJsonElement(obj).toString()

    inline fun <reified T> parseJson(text: String): T = parseJsonClass(text, T::class.java)

    inline fun <reified T> tryParseJson(text: String?): T? {
        if (text.isNullOrBlank()) return null
        return runCatching { parseJsonClass(text, T::class.java) }.getOrNull()
    }

    @Suppress("UNCHECKED_CAST")
    fun <T> parseJsonClass(text: String, clazz: Class<T>): T {
        val elem = json.parseToJsonElement(text)
        return convertElement(elem, clazz, null) as T
    }

    fun parseToMap(text: String): Map<String, Any?> {
        val elem = json.parseToJsonElement(text)
        return (toPlainObject(elem) as? Map<*, *>)
            ?.entries
            ?.associate { (k, v) -> k.toString() to v }
            .orEmpty()
    }

    private fun toJsonElement(value: Any?): JsonElement = when (value) {
        null -> JsonNull
        is JsonElement -> value
        is Boolean -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        is String -> JsonPrimitive(value)
        is Map<*, *> -> JsonObject(value.entries.associate { (k, v) -> k.toString() to toJsonElement(v) })
        is Iterable<*> -> JsonArray(value.map { toJsonElement(it) })
        is Array<*> -> JsonArray(value.map { toJsonElement(it) })
        else -> {
            val map = linkedMapOf<String, JsonElement>()
            value.javaClass.declaredFields
                .filter { !Modifier.isStatic(it.modifiers) && !it.isSynthetic }
                .forEach { field ->
                    runCatching {
                        field.isAccessible = true
                        map[field.name] = toJsonElement(field.get(value))
                    }
                }
            JsonObject(map)
        }
    }

    private fun toPlainObject(elem: JsonElement): Any? = when (elem) {
        is JsonNull -> null
        is JsonPrimitive -> when {
            elem.isString -> elem.content
            elem.booleanOrNull != null -> elem.booleanOrNull
            elem.intOrNull != null -> elem.intOrNull
            elem.longOrNull != null -> elem.longOrNull
            else -> elem.doubleOrNull ?: elem.content
        }
        is JsonArray -> elem.map { toPlainObject(it) }
        is JsonObject -> elem.entries.associate { (k, v) -> k to toPlainObject(v) }
    }

    private fun convertElement(elem: JsonElement, rawType: Class<*>, genericType: Type?): Any? {
        if (elem is JsonNull) return null
        return when {
            rawType == String::class.java -> if (elem is JsonPrimitive) elem.content else elem.toString()
            rawType == Int::class.javaPrimitiveType || rawType == Int::class.javaObjectType ->
                (elem as? JsonPrimitive)?.intOrNull ?: (elem as? JsonPrimitive)?.content?.toDoubleOrNull()?.toInt() ?: 0
            rawType == Long::class.javaPrimitiveType || rawType == Long::class.javaObjectType ->
                (elem as? JsonPrimitive)?.longOrNull ?: (elem as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: 0L
            rawType == Double::class.javaPrimitiveType || rawType == Double::class.javaObjectType ->
                (elem as? JsonPrimitive)?.doubleOrNull ?: (elem as? JsonPrimitive)?.content?.toDoubleOrNull() ?: 0.0
            rawType == Float::class.javaPrimitiveType || rawType == Float::class.javaObjectType ->
                (elem as? JsonPrimitive)?.doubleOrNull?.toFloat() ?: (elem as? JsonPrimitive)?.content?.toFloatOrNull() ?: 0f
            rawType == Boolean::class.javaPrimitiveType || rawType == Boolean::class.javaObjectType ->
                (elem as? JsonPrimitive)?.booleanOrNull ?: (elem as? JsonPrimitive)?.content?.toBooleanStrictOrNull() ?: false
            rawType == Any::class.java -> toPlainObject(elem)
            Map::class.java.isAssignableFrom(rawType) && elem is JsonObject -> {
                val valType = (genericType as? ParameterizedType)?.actualTypeArguments?.getOrNull(1)
                val valClass = (valType as? Class<*>) ?: Any::class.java
                elem.entries.associate { (k, v) -> k to convertElement(v, valClass, valType) }
            }
            List::class.java.isAssignableFrom(rawType) && elem is JsonArray -> {
                val itemType = (genericType as? ParameterizedType)?.actualTypeArguments?.getOrNull(0)
                val itemClass = (itemType as? Class<*>) ?: Any::class.java
                elem.map { convertElement(it, itemClass, itemType) }
            }
            elem is JsonObject -> instantiateObject(rawType, elem)
            else -> toPlainObject(elem)
        }
    }

    private fun instantiateObject(clazz: Class<*>, obj: JsonObject): Any {
        // Prefer constructors matching JSON property names (including @JsonProperty)
        val ctors = clazz.declaredConstructors.sortedByDescending { it.parameterCount }
        val chosen = ctors.firstOrNull() ?: throw IllegalStateException("No constructor for ${clazz.name}")
        chosen.isAccessible = true
        val params = chosen.parameters
        val genericParams = chosen.genericParameterTypes
        val args = Array<Any?>(params.size) { i ->
            val p = params[i]
            val jsonPropName = p.annotations
                .firstOrNull { it.annotationClass.qualifiedName == "com.fasterxml.jackson.annotation.JsonProperty" }
                ?.let { ann -> runCatching { ann.javaClass.getMethod("value").invoke(ann) as? String }.getOrNull() }
                ?.takeIf { it.isNotBlank() }
            val key = jsonPropName ?: p.name
            val elem = obj[key] ?: obj[p.name]
            if (elem != null) {
                convertElement(elem, p.type, genericParams.getOrNull(i))
            } else {
                defaultValueFor(p.type)
            }
        }
        return chosen.newInstance(*args)
    }

    private fun defaultValueFor(type: Class<*>): Any? = when {
        type == Int::class.javaPrimitiveType -> 0
        type == Long::class.javaPrimitiveType -> 0L
        type == Double::class.javaPrimitiveType -> 0.0
        type == Float::class.javaPrimitiveType -> 0f
        type == Boolean::class.javaPrimitiveType -> false
        type == Short::class.javaPrimitiveType -> 0.toShort()
        type == Byte::class.javaPrimitiveType -> 0.toByte()
        type == Char::class.javaPrimitiveType -> '\u0000'
        List::class.java.isAssignableFrom(type) -> emptyList<Any>()
        Map::class.java.isAssignableFrom(type) -> emptyMap<String, Any>()
        else -> null
    }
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
 * Minimal CloudStream `M3u8Helper` compatibility helper backed by the guarded `app` client.
 */
object M3u8Helper {
    suspend fun generateM3u8(
        source: String,
        streamUrl: String,
        referer: String,
        quality: Int? = null,
        headers: Map<String, String> = emptyMap(),
        name: String = source,
    ): List<ExtractorLink> {
        val mergedHeaders = headers.toMutableMap()
        if (referer.isNotBlank() && mergedHeaders.keys.none { it.equals("Referer", true) }) {
            mergedHeaders["Referer"] = referer
        }
        val text = runCatching {
            app.get(streamUrl, headers = mergedHeaders).text
        }.getOrNull().orEmpty()
        val results = mutableListOf<ExtractorLink>()
        if (text.contains("#EXT-X-STREAM-INF")) {
            val lines = text.lines()
            val base = streamUrl.substringBeforeLast('/') + "/"
            var i = 0
            while (i < lines.size) {
                val line = lines[i].trim()
                if (line.startsWith("#EXT-X-STREAM-INF")) {
                    val res = Regex("""RESOLUTION=\d+x(\d+)""").find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()
                        ?: quality ?: Qualities.Unknown.value
                    val nextLine = lines.getOrNull(i + 1)?.trim().orEmpty()
                    if (nextLine.isNotBlank() && !nextLine.startsWith("#")) {
                        val variantUrl = when {
                            nextLine.startsWith("http://", true) || nextLine.startsWith("https://", true) -> nextLine
                            nextLine.startsWith("/") -> {
                                val origin = streamUrl.substringBefore("://") + "://" +
                                    streamUrl.substringAfter("://").substringBefore('/')
                                origin + nextLine
                            }
                            else -> base + nextLine
                        }
                        results.add(
                            ExtractorLink(
                                source = source,
                                name = "$name ${res}p",
                                url = variantUrl,
                                referer = referer,
                                quality = res,
                                type = ExtractorLinkType.M3U8,
                                headers = mergedHeaders,
                            ),
                        )
                    }
                    i += 2
                } else {
                    i++
                }
            }
        }
        if (results.isEmpty()) {
            results.add(
                ExtractorLink(
                    source = source,
                    name = name,
                    url = streamUrl,
                    referer = referer,
                    quality = quality ?: Qualities.Unknown.value,
                    type = ExtractorLinkType.M3U8,
                    headers = mergedHeaders,
                ),
            )
        }
        return results
    }
}

suspend fun <A, B> Iterable<A>.amap(f: suspend (A) -> B): List<B> = coroutineScope {
    map { async { f(it) } }.awaitAll()
}

suspend fun <A, B> Iterable<A>.apmap(f: suspend (A) -> B): List<B> = amap(f)

suspend fun <A, B> Iterable<A>.amapIndexed(f: suspend (Int, A) -> B): List<B> = coroutineScope {
    mapIndexed { idx, item -> async { f(idx, item) } }.awaitAll()
}

fun getQualityFromString(str: String?): Int = getQualityFromName(str)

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
    fun ioSafe(work: suspend kotlinx.coroutines.CoroutineScope.() -> Unit): kotlinx.coroutines.Job =
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch(block = work)

    fun <T> ioWork(work: suspend kotlinx.coroutines.CoroutineScope.() -> T): kotlinx.coroutines.Deferred<T> =
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).async(block = work)
}
