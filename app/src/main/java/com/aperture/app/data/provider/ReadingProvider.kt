package com.aperture.app.data.provider

import com.aperture.app.data.addon.AddonManifest
import com.aperture.app.data.addon.AddonProviderEntry
import com.aperture.app.data.addon.NuvioJsRunner
import com.aperture.app.data.addon.resolveManifestImageHeaders
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import org.json.JSONArray
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reading counterpart of [PlaybackProvider].
 *
 * Aperture stays a pure reader/tracking client: no content APIs or scrapers are hardcoded;
 * only user-installed addons/plugins supply chapters, page image lists, and chapter text.
 * Function surface:
 *  - `getChapters(url) -> [{ id, number, title, url, volume, date }]`
 *  - `getPages(chapterUrl) -> [{ url, index }]`
 *  - `getChapterContent(chapterUrl) -> { title, text, html }`
 */
data class ReadingPage(
    val url: String,
    val index: Int = 0,
    val headers: Map<String, String> = emptyMap(),
)

data class ChapterItem(
    val id: String,
    val url: String,
    val name: String,
    val number: String = "",
    val volume: String = "",
    val date: String = "",
    val scanlator: String = "",
    val dateUpload: String = date,
)

data class NovelChapterContent(
    val title: String,
    val html: String,
    val text: String = "",
    val imageHeaders: Map<String, String> = emptyMap(),
    val localBaseDir: String? = null,
)

interface ReadingAddonProvider {
    val id: String
    val name: String

    suspend fun getMangaPages(chapterUrl: String): Result<List<ReadingPage>>
    suspend fun getNovelChapter(chapterTitle: String, chapterUrl: String): Result<NovelChapterContent>
}

/**
 * Executes reading methods on user-installed JS plugins using manifest-declared config only.
 * Always fails explicitly on empty chapters, pages with missing url, or empty novel text/html
 * so reading progress is never falsely marked completed.
 */
@Singleton
class JsReadingBridge @Inject constructor(
    private val jsRunner: NuvioJsRunner,
    private val json: Json,
) {
    suspend fun fetchChapters(
        manifest: AddonManifest,
        provider: AddonProviderEntry,
        itemUrl: String,
    ): Result<List<ChapterItem>> {
        val args = JSONArray().put(itemUrl).toString()
        val raw = jsRunner.invokePluginMethod(
            manifest = manifest,
            provider = provider,
            methodName = "getChapters",
            argsJsonArray = args,
        ).getOrElse { return Result.failure(it) }
        return parseChapters(raw, json)
    }

    suspend fun fetchMangaPages(
        manifest: AddonManifest,
        provider: AddonProviderEntry,
        chapterUrl: String,
    ): Result<List<ReadingPage>> {
        val args = JSONArray().put(chapterUrl).toString()
        val baseHeaders = resolveManifestImageHeaders(manifest, provider)
        val hasPagesCap = "pages" in provider.capabilities || "pages" in manifest.capabilities
        val methodsToTry = if (hasPagesCap) {
            listOf("getPages")
        } else {
            val format = provider.scriptFormat.lowercase()
            when (format) {
                "seanime" -> listOf("getPages", "findChapterPages")
                else -> listOf("getPages", "getPageList")
            }
        }
        var lastError: Throwable? = null
        for (method in methodsToTry) {
            val callRes = jsRunner.invokePluginMethod(
                manifest = manifest,
                provider = provider,
                methodName = method,
                argsJsonArray = args,
            )
            if (callRes.isFailure) {
                val err = callRes.exceptionOrNull()
                lastError = err
                if (err?.message?.contains("not found in plugin", ignoreCase = true) == true) {
                    continue
                }
                return Result.failure(err ?: IllegalStateException("Failed to fetch pages."))
            }
            val parsed = parsePages(callRes.getOrThrow(), json, baseHeaders)
            if (parsed.isFailure && parsed.exceptionOrNull()?.message?.contains("not found in plugin", ignoreCase = true) == true) {
                lastError = parsed.exceptionOrNull()
                continue
            }
            return parsed
        }
        return Result.failure(lastError ?: IllegalStateException("${provider.name} does not export getPages."))
    }

    suspend fun fetchNovelChapter(
        manifest: AddonManifest,
        provider: AddonProviderEntry,
        chapterTitle: String,
        chapterUrl: String,
    ): Result<NovelChapterContent> {
        val args = JSONArray().put(chapterUrl).toString()
        val baseHeaders = resolveManifestImageHeaders(manifest, provider)
        val hasContentCap = "content" in provider.capabilities || "content" in manifest.capabilities
        val methodsToTry = if (hasContentCap) {
            listOf("getChapterContent")
        } else {
            listOf("getChapterContent", "parseChapter")
        }
        var lastError: Throwable? = null
        for (method in methodsToTry) {
            val callRes = jsRunner.invokePluginMethod(
                manifest = manifest,
                provider = provider,
                methodName = method,
                argsJsonArray = args,
            )
            if (callRes.isFailure) {
                val err = callRes.exceptionOrNull()
                lastError = err
                if (err?.message?.contains("not found in plugin", ignoreCase = true) == true) {
                    continue
                }
                return Result.failure(err ?: IllegalStateException("Failed to fetch chapter content."))
            }
            val parsed = parseNovelContent(callRes.getOrThrow(), chapterTitle, json, baseHeaders)
            if (parsed.isFailure && parsed.exceptionOrNull()?.message?.contains("not found in plugin", ignoreCase = true) == true) {
                lastError = parsed.exceptionOrNull()
                continue
            }
            return parsed
        }
        return Result.failure(lastError ?: IllegalStateException("${provider.name} does not export getChapterContent."))
    }

    companion object {
        internal fun parseChapters(rawJson: String, json: Json): Result<List<ChapterItem>> {
            val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
                ?: return Result.failure(IllegalStateException("Invalid chapters response."))
            val err = (root["error"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            if (err != null) return Result.failure(IllegalStateException(err))

            val arr = (root["data"] as? JsonArray)
                ?: (root["chapters"] as? JsonArray)
                ?: return Result.failure(IllegalStateException("Provider returned no chapters list."))
            if (arr.isEmpty()) {
                return Result.failure(IllegalStateException("Provider returned zero chapters."))
            }
            val chapters = arr.mapIndexedNotNull { idx, elem ->
                val obj = elem as? JsonObject ?: return@mapIndexedNotNull null
                val url = ((obj["url"] as? JsonPrimitive)?.contentOrNull
                    ?: (obj["href"] as? JsonPrimitive)?.contentOrNull
                    ?: (obj["path"] as? JsonPrimitive)?.contentOrNull)
                    ?.trim()
                    .orEmpty()
                if (url.isEmpty()) return@mapIndexedNotNull null
                val id = (obj["id"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty().ifBlank { url }
                val number = (obj["number"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty().ifBlank { "${idx + 1}" }
                val title = ((obj["title"] as? JsonPrimitive)?.contentOrNull
                    ?: (obj["name"] as? JsonPrimitive)?.contentOrNull)
                    ?.trim()
                    .orEmpty()
                    .ifBlank { "Chapter $number" }
                val volume = (obj["volume"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                val date = ((obj["date"] as? JsonPrimitive)?.contentOrNull
                    ?: (obj["dateUpload"] as? JsonPrimitive)?.contentOrNull)
                    ?.trim()
                    .orEmpty()
                ChapterItem(
                    id = id,
                    url = url,
                    name = title,
                    number = number,
                    volume = volume,
                    date = date,
                    dateUpload = date,
                )
            }
            if (chapters.isEmpty()) {
                return Result.failure(IllegalStateException("Provider returned zero valid chapters."))
            }
            return Result.success(chapters)
        }

        internal fun parsePages(
            rawJson: String,
            json: Json,
            baseHeaders: Map<String, String> = emptyMap(),
        ): Result<List<ReadingPage>> {
            val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
                ?: return Result.failure(IllegalStateException("Invalid page list response."))
            val err = (root["error"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            if (err != null) return Result.failure(IllegalStateException(err))

            val arr = (root["data"] as? JsonArray)
                ?: return Result.failure(IllegalStateException("Plugin returned no page list."))
            if (arr.isEmpty()) {
                return Result.failure(IllegalStateException("Provider returned zero pages."))
            }

            val pages = mutableListOf<ReadingPage>()
            arr.forEachIndexed { pos, elem ->
                when (elem) {
                    is JsonPrimitive -> {
                        val u = elem.contentOrNull?.trim().orEmpty()
                        if (u.isEmpty()) {
                            return Result.failure(IllegalStateException("Invalid page at index $pos: missing url."))
                        }
                        pages.add(ReadingPage(url = u, index = pos, headers = baseHeaders))
                    }
                    is JsonObject -> {
                        val u = ((elem["url"] as? JsonPrimitive)?.contentOrNull
                            ?: (elem["imageUrl"] as? JsonPrimitive)?.contentOrNull
                            ?: (elem["src"] as? JsonPrimitive)?.contentOrNull)
                            ?.trim()
                            .orEmpty()
                        if (u.isEmpty()) {
                            return Result.failure(IllegalStateException("Invalid page at index $pos: missing url."))
                        }
                        val pageIdx = (elem["index"] as? JsonPrimitive)?.intOrNull ?: pos
                        val itemHeaders = (elem["headers"] as? JsonObject)?.entries?.mapNotNull { (k, v) ->
                            val valStr = (v as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                            if (k.isBlank() || valStr.isEmpty()) null else k.trim() to valStr
                        }?.toMap().orEmpty()
                        val mergedHeaders = linkedMapOf<String, String>()
                        mergedHeaders.putAll(baseHeaders)
                        mergedHeaders.putAll(itemHeaders)
                        pages.add(ReadingPage(url = u, index = pageIdx, headers = mergedHeaders))
                    }
                    else -> {
                        return Result.failure(IllegalStateException("Invalid page entry at index $pos."))
                    }
                }
            }
            if (pages.isEmpty()) {
                return Result.failure(IllegalStateException("Provider returned zero valid pages."))
            }
            return Result.success(pages.sortedBy { it.index })
        }

        internal fun parseNovelContent(
            rawJson: String,
            fallbackTitle: String,
            json: Json,
            imageHeaders: Map<String, String> = emptyMap(),
        ): Result<NovelChapterContent> {
            val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
                ?: return Result.failure(IllegalStateException("Invalid chapter response."))
            val err = (root["error"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            if (err != null) return Result.failure(IllegalStateException(err))

            val dataElem = root["data"]
            val result = when (dataElem) {
                is JsonPrimitive -> {
                    if (!dataElem.isString) {
                        return Result.failure(IllegalStateException("Plugin returned non-text chapter content."))
                    }
                    val body = dataElem.content
                    if (body.isBlank()) {
                        return Result.failure(IllegalStateException("Plugin returned empty chapter content."))
                    }
                    NovelChapterContent(
                        title = fallbackTitle,
                        html = body,
                        text = if (body.contains("<")) "" else body,
                        imageHeaders = imageHeaders,
                    )
                }
                is JsonObject -> {
                    val title = (dataElem["title"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                        .ifBlank { fallbackTitle }
                    val html = ((dataElem["html"] as? JsonPrimitive)?.contentOrNull
                        ?: (dataElem["content"] as? JsonPrimitive)?.contentOrNull)
                        .orEmpty()
                    val text = (dataElem["text"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                    if (html.isBlank() && text.isBlank()) {
                        return Result.failure(IllegalStateException("Plugin chapter object missing html/text."))
                    }
                    NovelChapterContent(
                        title = title,
                        html = html,
                        text = text,
                        imageHeaders = imageHeaders,
                    )
                }
                else -> return Result.failure(IllegalStateException("Could not load chapter text from plugin."))
            }
            return Result.success(result)
        }
    }
}
