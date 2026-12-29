package com.aperture.app.data.addon

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import com.aperture.app.data.provider.ChapterItem
import com.aperture.app.data.provider.ReadingPage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shared IPC protocol matching the companion Aperture Extension APK (`com.aperture.extension`).
 * Keep these constants strictly in sync with `ExtensionBridgeContract` in Aperture-Extension.
 */
object ExtensionBridgeContract {
    const val BRIDGE_PACKAGE = "com.aperture.extension"
    const val AUTHORITY = "com.aperture.extension.provider"
    const val PROTOCOL_VERSION = 2

    const val ACTION_OPEN_BRIDGE = "com.aperture.extension.ACTION_OPEN_BRIDGE"
    const val ACTION_SYNC_COMPLETED = "com.aperture.extension.ACTION_SYNC_COMPLETED"

    // Protocol v1 methods
    const val METHOD_PING = "ping"
    const val METHOD_LIST_EXTENSIONS = "list_extensions"
    const val METHOD_LIST_REPOS = "list_repos"
    const val METHOD_ADD_REPO = "add_repo"
    const val METHOD_REMOVE_REPO = "remove_repo"
    const val METHOD_SYNC_INSTALLED = "sync_installed"
    const val METHOD_DISCOVER_EXTERNAL = "discover_external"

    // Protocol v2 methods: remote repo index fetching + unified source execution
    const val METHOD_FETCH_REPO = "fetch_repo"
    const val METHOD_LIST_REPO_ENTRIES = "list_repo_entries"
    const val METHOD_SOURCE_HOME = "source_home"
    const val METHOD_SOURCE_SEARCH = "source_search"
    const val METHOD_SOURCE_DETAIL = "source_detail"
    const val METHOD_SOURCE_CHAPTERS = "source_chapters"
    const val METHOD_SOURCE_PAGES = "source_pages"

    // Common keys
    const val KEY_OK = "ok"
    const val KEY_ERROR = "error"
    const val KEY_PROTOCOL_VERSION = "protocol_version"
    const val KEY_BRIDGE_VERSION_NAME = "bridge_version_name"
    const val KEY_BRIDGE_VERSION_CODE = "bridge_version_code"
    const val KEY_SUPPORTED_BACKENDS = "supported_backends"
    const val KEY_JSON_PAYLOAD = "json_payload"
    const val KEY_REPO_URL = "repo_url"
    const val KEY_REPO_NAME = "repo_name"
    const val KEY_REPO_TYPE = "repo_type"
    const val KEY_EXTENSION_COUNT = "extension_count"

    // Protocol v2 keys
    const val KEY_EXTENSION_ID = "extension_id"
    const val KEY_QUERY = "query"
    const val KEY_LANG = "lang"
    const val KEY_TYPE = "type"
    const val KEY_PAGE = "page"
    const val KEY_MODE = "mode"
    const val KEY_ITEM_URL = "item_url"
    const val KEY_CHAPTER_URL = "chapter_url"

    // Virtual provider convention for routing companion bridge sources through Aperture's UI & reader
    const val BRIDGE_ADDON_ID = "com.aperture.extension.bridge"
    const val BRIDGE_SCRIPT_FORMAT = "aperture_bridge"
    const val BRIDGE_URL_PREFIX = "bridge://"

    val PROVIDER_URI: Uri by lazy { Uri.parse("content://$AUTHORITY") }

    fun isBridgeProvider(provider: AddonProviderEntry): Boolean =
        provider.scriptFormat.equals(BRIDGE_SCRIPT_FORMAT, ignoreCase = true) ||
            provider.sourceUrl.startsWith(BRIDGE_URL_PREFIX, ignoreCase = true)

    fun bridgeExtensionId(provider: AddonProviderEntry): String =
        provider.sourceUrl.removePrefix(BRIDGE_URL_PREFIX).trim().ifBlank { provider.id }

    fun buildBridgeAddonManifest(records: List<BridgeExtensionRecord>): AddonManifest? {
        val runnable = records.filter { it.isRunnable() }
        if (runnable.isEmpty()) return null
        val providers = runnable.map { rec ->
            val type = rec.type.lowercase().ifBlank { "manga" }
            AddonProviderEntry(
                id = rec.id,
                name = rec.name,
                types = listOf(type),
                languages = listOf(rec.lang.ifBlank { "all" }),
                sourceUrl = "$BRIDGE_URL_PREFIX${rec.id}",
                format = "bridge",
                scriptFormat = BRIDGE_SCRIPT_FORMAT,
                logoUrl = rec.iconUrl,
                description = "Executed via Aperture Extension runtime bridge (${rec.version}).",
                isEnabled = true,
                isNsfw = rec.nsfw,
                contentType = type,
                capabilities = listOf("home", "search", "detail", "chapters", "pages"),
            )
        }
        return AddonManifest(
            id = BRIDGE_ADDON_ID,
            name = "Aperture Extension Bridge",
            version = "2.0.0",
            description = "Installed companion extensions executed inside Aperture Extension.",
            type = "manga",
            baseUrl = BRIDGE_URL_PREFIX,
            capabilities = listOf("home", "search", "detail", "chapters", "pages"),
            providers = providers,
            contentType = "manga",
        )
    }
}

@Serializable
data class BridgeStatus(
    val installed: Boolean,
    val compatible: Boolean = false,
    val protocolVersion: Int = 0,
    val versionName: String = "",
    val versionCode: Long = 0L,
    val supportedBackends: List<String> = emptyList(),
    val extensionCount: Int = 0,
    val error: String? = null,
) {
    val supportsV2: Boolean get() = protocolVersion >= 2
}

@Serializable
data class BridgeRepoRecord(
    val url: String,
    val name: String = "",
    val type: String = "auto",
    val addedAtMs: Long = 0L,
)

@Serializable
data class BridgeExtensionRecord(
    val id: String,
    val name: String,
    val version: String = "1.0.0",
    val type: String = "manga",
    val lang: String = "all",
    val nsfw: Boolean = false,
    val backend: String = "external_apk",
    val packageName: String = "",
    val sourceUrl: String = "",
    val iconUrl: String = "",
) {
    fun isRunnable(): Boolean =
        backend.equals("manga_runtime", ignoreCase = true) ||
            backend.equals("aperture_apk", ignoreCase = true)
}

@Serializable
data class BridgeRepoCatalogEntry(
    val id: String,
    val name: String,
    val version: String = "1.0.0",
    val type: String = "manga",
    val lang: String = "all",
    val languages: List<String> = emptyList(),
    val nsfw: Boolean = false,
    val format: String = "apk",
    val packageName: String = "",
    val downloadUrl: String = "",
    val baseUrl: String = "",
    val iconUrl: String = "",
    val repoUrl: String = "",
    val sourceCount: Int = 1,
)

@Serializable
data class BridgeMangaItem(
    val id: String,
    val title: String,
    val url: String,
    val coverUrl: String = "",
    val sourceId: String = "",
    val status: String = "",
)

@Serializable
data class BridgeChapterItem(
    val id: String,
    val name: String,
    val url: String,
    val number: String = "",
    val scanlator: String = "",
    val date: String = "",
    val language: String = "",
)

@Serializable
data class BridgeMangaDetail(
    val id: String,
    val title: String,
    val url: String,
    val coverUrl: String = "",
    val author: String = "",
    val artist: String = "",
    val description: String = "",
    val genres: List<String> = emptyList(),
    val status: String = "",
    val chapters: List<BridgeChapterItem> = emptyList(),
)

@Serializable
data class BridgePageItem(
    val index: Int,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
)

/**
 * Client for communicating with the companion Aperture Extension APK over its exported
 * [android.content.ContentProvider]. Supports both Protocol v1 and v2; safe to call even
 * when the bridge APK is not installed.
 */
@Singleton
class ExtensionBridgeClient @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun isBridgeInstalled(): Boolean = runCatching {
        context.packageManager.getPackageInfo(ExtensionBridgeContract.BRIDGE_PACKAGE, 0)
        true
    }.getOrDefault(false)

    suspend fun ping(): BridgeStatus = withContext(Dispatchers.IO) {
        if (!isBridgeInstalled()) {
            return@withContext BridgeStatus(installed = false)
        }
        val bundle = callProvider(ExtensionBridgeContract.METHOD_PING)
            ?: return@withContext BridgeStatus(
                installed = true,
                error = "Unable to reach Aperture Extension provider.",
            )
        if (!bundle.getBoolean(ExtensionBridgeContract.KEY_OK, false)) {
            return@withContext BridgeStatus(
                installed = true,
                error = bundle.getString(ExtensionBridgeContract.KEY_ERROR),
            )
        }
        val proto = bundle.getInt(ExtensionBridgeContract.KEY_PROTOCOL_VERSION, 0)
        BridgeStatus(
            installed = true,
            compatible = proto in 1..ExtensionBridgeContract.PROTOCOL_VERSION,
            protocolVersion = proto,
            versionName = bundle.getString(ExtensionBridgeContract.KEY_BRIDGE_VERSION_NAME).orEmpty(),
            versionCode = bundle.getLong(ExtensionBridgeContract.KEY_BRIDGE_VERSION_CODE, 0L),
            supportedBackends = bundle.getStringArrayList(ExtensionBridgeContract.KEY_SUPPORTED_BACKENDS).orEmpty(),
            extensionCount = bundle.getInt(ExtensionBridgeContract.KEY_EXTENSION_COUNT, 0),
        )
    }

    suspend fun listExtensions(): Result<List<BridgeExtensionRecord>> = withContext(Dispatchers.IO) {
        val bundle = callProvider(ExtensionBridgeContract.METHOD_LIST_EXTENSIONS)
            ?: return@withContext Result.failure(IllegalStateException("Aperture Extension bridge unavailable."))
        decodeJson<List<BridgeExtensionRecord>>(bundle)
    }

    suspend fun syncInstalledExtensions(): Result<List<BridgeExtensionRecord>> = withContext(Dispatchers.IO) {
        val bundle = callProvider(ExtensionBridgeContract.METHOD_SYNC_INSTALLED)
            ?: return@withContext Result.failure(IllegalStateException("Aperture Extension bridge unavailable."))
        decodeJson<List<BridgeExtensionRecord>>(bundle)
    }

    suspend fun listRepos(): Result<List<BridgeRepoRecord>> = withContext(Dispatchers.IO) {
        val bundle = callProvider(ExtensionBridgeContract.METHOD_LIST_REPOS)
            ?: return@withContext Result.failure(IllegalStateException("Aperture Extension bridge unavailable."))
        decodeJson<List<BridgeRepoRecord>>(bundle)
    }

    suspend fun addRepo(url: String, name: String = "", type: String = "auto"): Result<List<BridgeRepoRecord>> =
        withContext(Dispatchers.IO) {
            val extras = Bundle().apply {
                putString(ExtensionBridgeContract.KEY_REPO_URL, url.trim())
                putString(ExtensionBridgeContract.KEY_REPO_NAME, name.trim())
                putString(ExtensionBridgeContract.KEY_REPO_TYPE, type.trim().ifBlank { "auto" })
            }
            val bundle = callProvider(ExtensionBridgeContract.METHOD_ADD_REPO, extras = extras)
                ?: return@withContext Result.failure(IllegalStateException("Aperture Extension bridge unavailable."))
            decodeJson<List<BridgeRepoRecord>>(bundle)
        }

    suspend fun removeRepo(url: String): Result<List<BridgeRepoRecord>> = withContext(Dispatchers.IO) {
        val extras = Bundle().apply {
            putString(ExtensionBridgeContract.KEY_REPO_URL, url.trim())
        }
        val bundle = callProvider(ExtensionBridgeContract.METHOD_REMOVE_REPO, extras = extras)
            ?: return@withContext Result.failure(IllegalStateException("Aperture Extension bridge unavailable."))
        decodeJson<List<BridgeRepoRecord>>(bundle)
    }

    // --- Protocol v2 methods ---

    suspend fun fetchRepo(url: String, name: String = "", type: String = "auto"): Result<List<BridgeRepoCatalogEntry>> =
        withContext(Dispatchers.IO) {
            val extras = Bundle().apply {
                putString(ExtensionBridgeContract.KEY_REPO_URL, url.trim())
                putString(ExtensionBridgeContract.KEY_REPO_NAME, name.trim())
                putString(ExtensionBridgeContract.KEY_REPO_TYPE, type.trim().ifBlank { "auto" })
            }
            val bundle = callProvider(ExtensionBridgeContract.METHOD_FETCH_REPO, extras = extras)
                ?: return@withContext Result.failure(IllegalStateException("Aperture Extension bridge unavailable."))
            decodeJson<List<BridgeRepoCatalogEntry>>(bundle)
        }

    suspend fun listRepoEntries(
        repoUrl: String = "",
        query: String = "",
        lang: String = "",
        type: String = "",
    ): Result<List<BridgeRepoCatalogEntry>> = withContext(Dispatchers.IO) {
        val extras = Bundle().apply {
            putString(ExtensionBridgeContract.KEY_REPO_URL, repoUrl.trim())
            putString(ExtensionBridgeContract.KEY_QUERY, query.trim())
            putString(ExtensionBridgeContract.KEY_LANG, lang.trim())
            putString(ExtensionBridgeContract.KEY_TYPE, type.trim())
        }
        val bundle = callProvider(ExtensionBridgeContract.METHOD_LIST_REPO_ENTRIES, extras = extras)
            ?: return@withContext Result.failure(IllegalStateException("Aperture Extension bridge unavailable."))
        decodeJson<List<BridgeRepoCatalogEntry>>(bundle)
    }

    suspend fun getSourceHome(
        extensionId: String,
        page: Int = 1,
        mode: String = "popular",
    ): Result<List<BridgeMangaItem>> = withContext(Dispatchers.IO) {
        val extras = Bundle().apply {
            putString(ExtensionBridgeContract.KEY_EXTENSION_ID, extensionId.trim())
            putInt(ExtensionBridgeContract.KEY_PAGE, page.coerceAtLeast(1))
            putString(ExtensionBridgeContract.KEY_MODE, mode.trim().ifBlank { "popular" })
        }
        val bundle = callProvider(ExtensionBridgeContract.METHOD_SOURCE_HOME, extras = extras)
            ?: return@withContext Result.failure(IllegalStateException("Aperture Extension bridge unavailable."))
        decodeJson<List<BridgeMangaItem>>(bundle)
    }

    suspend fun searchSource(
        extensionId: String,
        query: String,
        page: Int = 1,
    ): Result<List<BridgeMangaItem>> = withContext(Dispatchers.IO) {
        val extras = Bundle().apply {
            putString(ExtensionBridgeContract.KEY_EXTENSION_ID, extensionId.trim())
            putString(ExtensionBridgeContract.KEY_QUERY, query.trim())
            putInt(ExtensionBridgeContract.KEY_PAGE, page.coerceAtLeast(1))
        }
        val bundle = callProvider(ExtensionBridgeContract.METHOD_SOURCE_SEARCH, extras = extras)
            ?: return@withContext Result.failure(IllegalStateException("Aperture Extension bridge unavailable."))
        decodeJson<List<BridgeMangaItem>>(bundle)
    }

    suspend fun getSourceDetail(
        extensionId: String,
        itemUrl: String,
    ): Result<BridgeMangaDetail> = withContext(Dispatchers.IO) {
        val extras = Bundle().apply {
            putString(ExtensionBridgeContract.KEY_EXTENSION_ID, extensionId.trim())
            putString(ExtensionBridgeContract.KEY_ITEM_URL, itemUrl.trim())
        }
        val bundle = callProvider(ExtensionBridgeContract.METHOD_SOURCE_DETAIL, extras = extras)
            ?: return@withContext Result.failure(IllegalStateException("Aperture Extension bridge unavailable."))
        decodeJson<BridgeMangaDetail>(bundle)
    }

    suspend fun getSourceChapters(
        extensionId: String,
        itemUrl: String,
    ): Result<List<BridgeChapterItem>> = withContext(Dispatchers.IO) {
        val extras = Bundle().apply {
            putString(ExtensionBridgeContract.KEY_EXTENSION_ID, extensionId.trim())
            putString(ExtensionBridgeContract.KEY_ITEM_URL, itemUrl.trim())
        }
        val bundle = callProvider(ExtensionBridgeContract.METHOD_SOURCE_CHAPTERS, extras = extras)
            ?: return@withContext Result.failure(IllegalStateException("Aperture Extension bridge unavailable."))
        decodeJson<List<BridgeChapterItem>>(bundle)
    }

    suspend fun getSourcePages(
        extensionId: String,
        chapterUrl: String,
    ): Result<List<BridgePageItem>> = withContext(Dispatchers.IO) {
        val extras = Bundle().apply {
            putString(ExtensionBridgeContract.KEY_EXTENSION_ID, extensionId.trim())
            putString(ExtensionBridgeContract.KEY_CHAPTER_URL, chapterUrl.trim())
        }
        val bundle = callProvider(ExtensionBridgeContract.METHOD_SOURCE_PAGES, extras = extras)
            ?: return@withContext Result.failure(IllegalStateException("Aperture Extension bridge unavailable."))
        decodeJson<List<BridgePageItem>>(bundle)
    }

    suspend fun fetchBridgeHomeSections(provider: AddonProviderEntry): Result<List<JsHomeSection>> {
        val extId = ExtensionBridgeContract.bridgeExtensionId(provider)
        val popularRes = getSourceHome(extId, page = 1, mode = "popular")
        if (popularRes.isFailure) return Result.failure(popularRes.exceptionOrNull() ?: IllegalStateException("Bridge home failed."))
        val popular = popularRes.getOrThrow().map { it.toJsCatalogItem() }
        val sections = buildList {
            if (popular.isNotEmpty()) add(JsHomeSection("Popular", popular))
        }
        return Result.success(sections)
    }

    suspend fun fetchBridgeSearchItems(
        provider: AddonProviderEntry,
        query: String,
        page: Int = 1,
    ): Result<List<JsCatalogItem>> =
        searchSource(ExtensionBridgeContract.bridgeExtensionId(provider), query, page)
            .map { list -> list.map { it.toJsCatalogItem() } }

    suspend fun fetchBridgeDetail(
        provider: AddonProviderEntry,
        itemUrl: String,
        fallbackTitle: String = "",
    ): Result<JsMediaDetail> =
        getSourceDetail(ExtensionBridgeContract.bridgeExtensionId(provider), itemUrl).map { det ->
            JsMediaDetail(
                id = det.id.ifBlank { itemUrl },
                title = det.title.ifBlank { fallbackTitle },
                url = det.url.ifBlank { itemUrl },
                cover = det.coverUrl,
                backdrop = det.coverUrl,
                description = det.description,
                status = det.status,
                genres = det.genres,
                type = provider.contentType.ifBlank { "manga" },
                episodes = det.chapters.mapIndexed { idx, ch ->
                    JsEpisodeItem(
                        id = ch.id,
                        title = ch.name,
                        number = ch.number.toDoubleOrNull()?.toInt()?.coerceAtLeast(1) ?: (idx + 1),
                        url = ch.url,
                        season = 1,
                        date = ch.date,
                        language = ch.language,
                        scanlator = ch.scanlator,
                    )
                },
            )
        }

    suspend fun fetchBridgeChapters(
        provider: AddonProviderEntry,
        itemUrl: String,
    ): Result<List<ChapterItem>> =
        getSourceChapters(ExtensionBridgeContract.bridgeExtensionId(provider), itemUrl).map { list ->
            list.mapIndexed { idx, ch ->
                ChapterItem(
                    id = ch.id,
                    url = ch.url,
                    name = ch.name,
                    number = ch.number.ifBlank { (idx + 1).toString() },
                    date = ch.date,
                    scanlator = ch.scanlator,
                    language = ch.language,
                )
            }
        }

    suspend fun fetchBridgeReadingPages(
        provider: AddonProviderEntry,
        chapterUrl: String,
    ): Result<List<ReadingPage>> =
        getSourcePages(ExtensionBridgeContract.bridgeExtensionId(provider), chapterUrl).map { list ->
            list.sortedBy { it.index }.map { p ->
                ReadingPage(
                    url = p.url,
                    index = p.index,
                    headers = p.headers,
                )
            }
        }

    private fun BridgeMangaItem.toJsCatalogItem(): JsCatalogItem = JsCatalogItem(
        id = id.ifBlank { url },
        title = title,
        url = url,
        cover = coverUrl,
        type = "manga",
    )

    fun openBridgeApp(): Boolean = runCatching {
        val intent = Intent(ExtensionBridgeContract.ACTION_OPEN_BRIDGE).apply {
            setPackage(ExtensionBridgeContract.BRIDGE_PACKAGE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    private fun callProvider(method: String, arg: String? = null, extras: Bundle? = null): Bundle? =
        runCatching {
            context.contentResolver.call(ExtensionBridgeContract.PROVIDER_URI, method, arg, extras)
        }.getOrNull()

    private inline fun <reified T> decodeJson(bundle: Bundle): Result<T> {
        if (!bundle.getBoolean(ExtensionBridgeContract.KEY_OK, false)) {
            return Result.failure(IllegalStateException(bundle.getString(ExtensionBridgeContract.KEY_ERROR) ?: "Bridge call failed."))
        }
        val raw = bundle.getString(ExtensionBridgeContract.KEY_JSON_PAYLOAD).orEmpty()
        return runCatching { json.decodeFromString<T>(raw) }
    }
}
