package com.aperture.app.data.extension

import android.content.Context
import com.aperture.app.data.logging.AppLogger
import com.lagradost.cloudstream3.AnimeLoadResponse
import com.lagradost.cloudstream3.CloudStreamApp
import com.lagradost.cloudstream3.DubStatus
import com.lagradost.cloudstream3.Episode
import com.lagradost.cloudstream3.HomePageList
import com.lagradost.cloudstream3.LiveSearchResponse
import com.lagradost.cloudstream3.LiveStreamLoadResponse
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainActivity
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.MovieLoadResponse
import com.lagradost.cloudstream3.MovieSearchResponse
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.TorrentSearchResponse
import com.lagradost.cloudstream3.TvSeriesLoadResponse
import com.lagradost.cloudstream3.TvSeriesSearchResponse
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.AnimeSearchResponse
import com.lagradost.cloudstream3.plugins.BasePlugin
import com.lagradost.cloudstream3.plugins.ExtensionRuntimeContextHolder
import com.lagradost.cloudstream3.plugins.Plugin
import com.lagradost.cloudstream3.plugins.PluginManager
import com.lagradost.cloudstream3.plugins.PluginRegistrationSink
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import dagger.hilt.android.qualifiers.ApplicationContext
import dalvik.system.DexClassLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Genuine CloudStream `.cs3` backend implementing [NativeExtensionBackend].
 *
 * Loads verified, read-only `.cs3` archives with [DexClassLoader], initializes
 * the plugin's [BasePlugin] subclass with a defense-in-depth [ExtensionContextWrapper],
 * binds HTTP calls to a per-extension isolated [ExtensionNetworkClient], and executes
 * `getMainPage`, `search`, `load`, and `loadLinks` with timeouts and crash containment.
 */
@Singleton
class CloudStreamNativeBackend @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val json: Json,
    private val appLogger: AppLogger,
) : NativeExtensionBackend {

    override val ecosystem: NativeExtensionEcosystem = NativeExtensionEcosystem.CLOUDSTREAM

    private val loadedPlugins = ConcurrentHashMap<String, LoadedCloudStreamPlugin>()

    override fun canHandle(fileName: String, zipEntryNames: Set<String>): Boolean {
        if (fileName.substringBefore('?').endsWith(".cs3", ignoreCase = true)) return true
        val lowerEntries = zipEntryNames.map { it.substringAfterLast('/').lowercase(Locale.ROOT) }.toSet()
        return ("manifest.json" in lowerEntries || "plugin.json" in lowerEntries) &&
            lowerEntries.any { it.endsWith(".dex") }
    }

    override fun inspectPackage(
        bytes: ByteArray,
        sourceUrl: String,
        isLocalImport: Boolean,
        declaredSha256: String?,
    ): Result<NativeExtensionPackageInspection> {
        val rawManifestJson = extractManifestJson(bytes)
        val parsedManifest = if (!rawManifestJson.isNullOrBlank()) {
            parseManifestJson(rawManifestJson, sourceUrl)
        } else {
            val baseName = sourceUrl.substringAfterLast('/').substringBefore('?').substringBeforeLast('.')
                .replace('-', ' ').replace('_', ' ').trim().ifBlank { "CloudStream Extension" }
            val safeId = baseName.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9._-]+"), ".").trim('.')
                .ifBlank { "cs3.extension" }
            NativeExtensionManifest(
                id = safeId,
                name = baseName,
                version = "1.0.0",
                versionCode = 1,
                ecosystemKey = ecosystem.key,
            )
        }

        val securityReport = NativeExtensionSecurityGuard.inspectZipArchive(
            bytes = bytes,
            sourceUrl = sourceUrl,
            isLocalImport = isLocalImport,
            declaredSha256Raw = declaredSha256,
            requiresResources = parsedManifest.requiresResources,
        )

        val originHost = NativeExtensionSecurityGuard.extractOriginHost(sourceUrl)
        return Result.success(
            NativeExtensionPackageInspection(
                manifest = parsedManifest,
                securityReport = securityReport,
                sourceUrl = sourceUrl,
                originHost = originHost,
                rawBytes = bytes,
                isLocalImport = isLocalImport,
            ),
        )
    }

    override suspend fun loadPlugin(
        record: InstalledNativeExtension,
        verifiedPackageFile: File,
        odexDirectory: File,
        networkClient: ExtensionNetworkClient,
    ): Result<LoadedNativePlugin> = withContext(Dispatchers.IO) {
        loadedPlugins[record.extensionId]?.let { existing ->
            return@withContext Result.success(existing)
        }

        if (record.securityReport.isBlocked) {
            return@withContext Result.failure(
                SecurityException("Extension is blocked: ${record.securityReport.blockReason}"),
            )
        }
        if (record.securityReport.dexEntryCount == 0) {
            return@withContext Result.failure(
                IllegalStateException("Package contains no executable classes.dex."),
            )
        }
        if (record.pluginClassName.isNotBlank() &&
            !NativeExtensionSecurityGuard.isValidPluginClassName(record.pluginClassName)
        ) {
            return@withContext Result.failure(
                IllegalStateException("Invalid pluginClassName in manifest.json: ${record.pluginClassName}"),
            )
        }

        var registeredInstance: BasePlugin? = null
        var loadedSuccessfully = false
        try {
            if (!odexDirectory.exists()) odexDirectory.mkdirs()
            // Android 14+ requires dynamically loaded DEX archives to be read-only.
            if (verifiedPackageFile.canWrite()) {
                verifiedPackageFile.setReadOnly()
            }

            val classLoader = DexClassLoader(
                verifiedPackageFile.absolutePath,
                odexDirectory.absolutePath,
                null, // Block native .so library search path intentionally
                appContext.classLoader,
            )

            // Fallback to reading manifest.json via the classloader just like official PluginManager.
            val resolvedClassName = record.pluginClassName.ifBlank {
                runCatching {
                    classLoader.getResourceAsStream("manifest.json")?.use { stream ->
                        val text = stream.bufferedReader(Charsets.UTF_8).readText()
                        parseManifestJson(text, record.sourceUrl).pluginClassName
                    } ?: classLoader.getResourceAsStream("plugin.json")?.use { stream ->
                        val text = stream.bufferedReader(Charsets.UTF_8).readText()
                        parseManifestJson(text, record.sourceUrl).pluginClassName
                    }
                }.getOrNull().orEmpty()
            }
            if (resolvedClassName.isBlank() ||
                !NativeExtensionSecurityGuard.isValidPluginClassName(resolvedClassName)
            ) {
                return@withContext Result.failure(
                    IllegalStateException("Missing or invalid pluginClassName in manifest.json."),
                )
            }

            val pluginClass = classLoader.loadClass(resolvedClassName)
            if (!BasePlugin::class.java.isAssignableFrom(pluginClass)) {
                return@withContext Result.failure(
                    IllegalStateException("Entry class $resolvedClassName does not extend BasePlugin."),
                )
            }

            val ctor = pluginClass.getDeclaredConstructor()
            ctor.isAccessible = true
            val instance = ctor.newInstance() as BasePlugin
            instance.filename = verifiedPackageFile.absolutePath

            val sink = PluginRegistrationSink(record.extensionId)
            val extContext = ExtensionContextWrapper(appContext, record.extensionId)

            // Register before calling load() so plugin initialization sees its own entry.
            PluginManager.currentlyLoading = record.name
            PluginManager.registerLoaded(verifiedPackageFile.absolutePath, record.sourceUrl, instance)
            registeredInstance = instance
            try {
                ExtensionRuntimeContextHolder.withLoadingSink(sink, extContext, networkClient) {
                    if (instance is Plugin) {
                        try {
                            instance.load(extContext)
                        } catch (cce: ClassCastException) {
                            val msg = cce.message.orEmpty()
                            val isActivityCast = msg.contains("AppCompatActivity", ignoreCase = true) ||
                                msg.contains("FragmentActivity", ignoreCase = true) ||
                                msg.contains("android.app.Activity", ignoreCase = true)
                            if (!isActivityCast) throw cce
                            if (sink.mainApis.isEmpty()) {
                                runCatching { instance.load() }
                            }
                            if (sink.mainApis.isNotEmpty() || sink.extractorApis.isNotEmpty()) {
                                appLogger.w(
                                    TAG,
                                    "Extension '${record.name}' attempted Activity cast during load(); continuing with ${sink.mainApis.size} registered API(s).",
                                )
                            } else {
                                throw IllegalStateException(
                                    "Extension requires an Activity UI context to initialize (cast to Activity failed before registering APIs).",
                                    cce,
                                )
                            }
                        }
                    } else {
                        instance.load()
                    }
                }
            } finally {
                PluginManager.currentlyLoading = null
            }

            // When a plugin registers multiple MainAPIs, prefer one that actually implements getMainPage().
            val primaryApi = sink.mainApis.firstOrNull { api ->
                api.hasMainPage && runCatching {
                    val m = api::class.java.methods.firstOrNull { cand ->
                        cand.name == "getMainPage" &&
                            cand.parameterTypes.size == 3 &&
                            cand.parameterTypes[0] == Int::class.javaPrimitiveType &&
                            cand.parameterTypes[1] == MainPageRequest::class.java
                    }
                    m != null && m.declaringClass != MainAPI::class.java
                }.getOrDefault(false)
            } ?: sink.mainApis.firstOrNull()
                ?: if (sink.extractorApis.isNotEmpty()) {
                    // Allow extractor-only plugins to stay loaded so their extractors remain available.
                    ExtractorOnlyMainApi(record.name)
                } else {
                    PluginManager.unregisterLoaded(verifiedPackageFile.absolutePath, instance)
                    return@withContext Result.failure(
                        IllegalStateException("Plugin ${record.name} loaded but registered no MainAPI or ExtractorApi providers."),
                    )
                }

            val loaded = LoadedCloudStreamPlugin(
                extensionId = record.extensionId,
                filePath = verifiedPackageFile.absolutePath,
                plugin = instance,
                pluginContext = extContext,
                sink = sink,
                mainApi = primaryApi,
                networkClient = networkClient,
                appLogger = appLogger,
            )
            loadedPlugins[record.extensionId] = loaded
            loadedSuccessfully = true
            runCatching { MainActivity.afterPluginsLoadedEvent(false) }
            appLogger.i(TAG, "Loaded CloudStream extension '${record.name}' (${primaryApi.name}, apis=${sink.mainApis.size}, extractors=${sink.extractorApis.size})")
            Result.success(loaded)
        } catch (t: Throwable) {
            val failedInstance = registeredInstance
            if (!loadedSuccessfully && failedInstance != null) {
                runCatching { PluginManager.unregisterLoaded(verifiedPackageFile.absolutePath, failedInstance) }
            }
            val rawMsg = "${t.javaClass.simpleName}: ${t.message ?: "failed to load plugin"}"
            val msg = if (rawMsg.contains("runBlockingK")) {
                "Dependency mismatch: extension requires BuildersKt.runBlockingK (kotlinx-coroutines 1.11.0+); Aperture bundles 1.11.0 (Kotlin 2.2.21)."
            } else {
                NativeExtensionSecurityGuard.sanitizeForLogging(rawMsg)
            }
            appLogger.e(TAG, "Failed loading CloudStream extension '${record.name}': $msg", t)
            Result.failure(IllegalStateException("Failed to load ${record.name}: $msg", t))
        }
    }

    override fun unloadPlugin(extensionId: String) {
        val removed = loadedPlugins.remove(extensionId) ?: return
        removed.unload()
    }

    private fun extractManifestJson(zipBytes: ByteArray): String? = runCatching {
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val name = entry.name.substringAfterLast('/').lowercase(Locale.ROOT)
                if (!entry.isDirectory &&
                    !NativeExtensionSecurityGuard.isUnsafeZipEntryName(entry.name) &&
                    (name == "manifest.json" || name == "plugin.json")
                ) {
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(2048)
                    var total = 0
                    while (true) {
                        val read = zis.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > 128 * 1024) break
                        out.write(buf, 0, read)
                    }
                    val text = out.toString(Charsets.UTF_8.name()).trim()
                    if (text.startsWith("{")) return@runCatching text
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
            null
        }
    }.getOrNull()

    private fun parseManifestJson(rawJson: String, sourceUrl: String): NativeExtensionManifest {
        val fallbackName = sourceUrl.substringAfterLast('/').substringBefore('?').substringBeforeLast('.')
            .replace('-', ' ').replace('_', ' ').trim().ifBlank { "CloudStream Extension" }
        val obj: JsonObject = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull()
            ?: return NativeExtensionManifest(
                id = fallbackName.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9._-]+"), "."),
                name = fallbackName,
                ecosystemKey = ecosystem.key,
            )

        fun str(vararg keys: String): String = keys.firstNotNullOfOrNull { k ->
            obj[k]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        }.orEmpty()

        fun strList(vararg keys: String): List<String> = keys.firstNotNullOfOrNull { k ->
            (obj[k] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
        }.orEmpty()

        val name = str("name", "pluginName", "internalName").ifBlank { fallbackName }
        val internalId = str("internalName", "id", "packageName", "pluginClassName")
            .ifBlank { name }
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9._-]+"), ".")
            .trim('.')
            .ifBlank { "cs3.extension" }
        val versionCode = obj["version"]?.jsonPrimitive?.intOrNull
            ?: obj["versionCode"]?.jsonPrimitive?.intOrNull
            ?: 1
        val versionName = str("versionName").ifBlank {
            val rawVer = obj["version"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            rawVer.ifBlank { "1.0.0" }
        }
        val pluginClassName = str("pluginClassName")
        val requiresResources = obj["requiresResources"]?.jsonPrimitive?.booleanOrNull ?: false
        val apiVersion = obj["apiVersion"]?.jsonPrimitive?.intOrNull ?: 1
        val tvTypes = strList("tvTypes", "types")
        val isNsfw = tvTypes.any { it.equals("nsfw", true) } ||
            (obj["isNsfw"]?.jsonPrimitive?.booleanOrNull == true)

        return NativeExtensionManifest(
            id = internalId,
            name = name,
            version = versionName,
            versionCode = versionCode,
            pluginClassName = pluginClassName,
            requiresResources = requiresResources,
            description = str("description").take(240),
            authors = strList("authors"),
            tvTypes = tvTypes,
            lang = str("language", "lang"),
            iconUrl = str("iconUrl", "icon").replace("%size%", "128"),
            fileSize = obj["fileSize"]?.jsonPrimitive?.longOrNull ?: 0L,
            apiVersion = apiVersion,
            isNsfw = isNsfw,
            ecosystemKey = ecosystem.key,
        )
    }

    companion object {
        private const val TAG = "CloudStreamRuntime"
    }
}

private class ExtractorOnlyMainApi(pluginName: String) : MainAPI() {
    override var name: String = pluginName.ifBlank { "Extractor Plugin" }
    override var mainUrl: String = ""
    override var hasMainPage: Boolean = false
    override var supportedTypes: Set<TvType> = emptySet()
}

internal class LoadedCloudStreamPlugin(
    override val extensionId: String,
    private val filePath: String,
    private val plugin: BasePlugin,
    private val pluginContext: Context,
    private val sink: PluginRegistrationSink,
    private val mainApi: MainAPI,
    private val networkClient: ExtensionNetworkClient,
    private val appLogger: AppLogger,
) : LoadedNativePlugin {

    override val name: String get() = mainApi.name.ifBlank { extensionId }
    override val mainUrl: String get() = mainApi.mainUrl
    override val lang: String get() = mainApi.lang
    private val liveDataUrls = java.util.Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
    private val skippedHomeLogged = java.util.concurrent.atomic.AtomicBoolean(false)
    private val homePageExecutor = CloudStreamHomePageExecutor(
        mainApi = mainApi,
        providerName = name,
        appLogger = appLogger,
        maxHomePages = MAX_HOME_PAGES,
        itemMapper = { it.toNativeCatalogItem() },
    )

    override val hasMainPage: Boolean
        get() = homePageExecutor.isHomePageAvailable()
    override val supportedTypes: Set<String> get() = mainApi.supportedTypes.map { it.name.lowercase(Locale.ROOT) }.toSet()

    private fun execContext() = ExtensionRuntimeContextHolder.asCoroutineContext(networkClient, sink, pluginContext)

    override suspend fun getHomePage(timeoutMs: Long): Result<List<NativeHomeSection>> =
        withContext(Dispatchers.IO + execContext()) {
            runCatching {
                val report = homePageExecutor.execute(page = 1, timeoutMs = timeoutMs)
                if (report.strategyUsed != HomePageStrategy.SKIPPED_UNSUPPORTED ||
                    skippedHomeLogged.compareAndSet(false, true)
                ) {
                    appLogger.i(
                        TAG,
                        "getHomePage done for $name: strategy=${report.strategyUsed}, attempted=${report.attemptedStrategies}, failure=${report.failureKind}, sections=${report.sections.size}, items=${report.sections.sumOf { it.items.size }}, hasNext=${report.hasNext}",
                    )
                }
                if (report.sections.isNotEmpty() || report.failureKind == HomePageFailureKind.UNSUPPORTED_METHOD) {
                    return@runCatching report.sections
                }
                if (report.failureKind == HomePageFailureKind.DEPENDENCY_MISSING ||
                    report.failureKind == HomePageFailureKind.API_MISMATCH
                ) {
                    throw IllegalStateException(report.diagnosticMessage, report.primaryError)
                }
                if (report.primaryError != null) {
                    throw report.primaryError
                }
                report.sections
            }.onFailure { err ->
                if (err is CancellationException) throw err
            }
        }

    private val overridesPagedSearch: Boolean by lazy {
        runCatching {
            mainApi.javaClass.methods.any { method ->
                method.name == "search" &&
                    method.parameterTypes.size == 3 &&
                    method.declaringClass != com.lagradost.cloudstream3.MainAPI::class.java
            }
        }.getOrDefault(true)
    }

    override suspend fun search(query: String, page: Int, timeoutMs: Long): Result<List<NativeCatalogItem>> =
        withContext(Dispatchers.IO + execContext()) {
            runCatching {
                val res = withTimeoutOrNull(timeoutMs) {
                    executeCloudStreamSearch(
                        page = page,
                        overridesPagedSearch = overridesPagedSearch,
                        hasQuickSearch = mainApi.hasQuickSearch,
                        searchPaged = { p -> mainApi.search(query, p)?.items },
                        searchLegacy = { mainApi.search(query) },
                        quickSearch = { mainApi.quickSearch(query) },
                    )
                } ?: throw IllegalStateException("$name search timed out.")
                val mapped = res.mapNotNull { it.toNativeCatalogItem() }.distinctBy { it.url }
                appLogger.i(TAG, "search done for $name ('$query', page=$page): results=${mapped.size}")
                mapped
            }.onFailure { err ->
                if (err is CancellationException) throw err
                appLogger.w(TAG, "search failed for $name ('$query'): ${NativeExtensionSecurityGuard.sanitizeForLogging("${err.javaClass.simpleName}: ${err.message.orEmpty()}")}")
            }
        }

    override suspend fun loadDetails(url: String, timeoutMs: Long): Result<NativeDetailResult?> =
        withContext(Dispatchers.IO + execContext()) {
            runCatching {
                val resp = withTimeoutOrNull(timeoutMs) {
                    mainApi.load(url)
                } ?: throw IllegalStateException("$name load() timed out or returned null.")
                resp.toNativeDetail()
            }.onFailure { err ->
                if (err is CancellationException) throw err
                appLogger.w(TAG, "loadDetails failed for $name: ${NativeExtensionSecurityGuard.sanitizeForLogging("${err.javaClass.simpleName}: ${err.message.orEmpty()}")}")
            }
        }

    override suspend fun loadLinks(data: String, timeoutMs: Long): Result<NativeLinksResult> =
        withContext(Dispatchers.IO + execContext()) {
            runCatching {
                val streams = java.util.Collections.synchronizedList(mutableListOf<NativeStream>())
                val subtitles = java.util.Collections.synchronizedList(mutableListOf<NativeSubtitle>())
                val isLiveLink = liveDataUrls.contains(data) ||
                    (mainApi.supportedTypes.size == 1 && TvType.Live in mainApi.supportedTypes)

                val subCollector: (SubtitleFile) -> Unit = { sub: SubtitleFile ->
                    val cleanUrl = normalizeStreamUrl(sub.url)
                    if (cleanUrl.isNotEmpty() && !isBlockedUrl(cleanUrl)) {
                        val mergedHeaders = mergeHeadersWithCookies(cleanUrl, "", sub.headers.orEmpty())
                        subtitles.add(
                            NativeSubtitle(
                                lang = sub.lang.ifBlank { "Unknown" },
                                url = cleanUrl,
                                headers = mergedHeaders,
                            ),
                        )
                    }
                }
                val linkCollector: (ExtractorLink) -> Unit = { link: ExtractorLink ->
                    val cleanUrl = normalizeStreamUrl(link.url)
                    val allowed = cleanUrl.isNotEmpty() && (
                        !isBlockedUrl(cleanUrl) ||
                            isAllowedLoopbackStreamProxyUrl(cleanUrl)
                        )
                    if (allowed) {
                        val (format, mimeType, container) = classifyStream(cleanUrl, link.type)
                        val mergedHeaders = mergeHeadersWithCookies(
                            url = cleanUrl,
                            referer = link.referer,
                            explicitHeaders = link.headers,
                        )
                        val clearKeysMap = if (link is com.lagradost.cloudstream3.utils.DrmExtractorLink &&
                            link.uuid == com.lagradost.cloudstream3.utils.CLEARKEY_UUID &&
                            !link.kid.isNullOrBlank() &&
                            !link.key.isNullOrBlank()
                        ) {
                            mapOf(link.kid!!.trim() to link.key!!.trim())
                        } else {
                            emptyMap()
                        }
                        streams.add(
                            NativeStream(
                                source = link.source.ifBlank { name },
                                name = link.name.ifBlank { link.source.ifBlank { name } },
                                url = cleanUrl,
                                quality = link.quality,
                                format = format,
                                referer = link.referer,
                                headers = mergedHeaders,
                                mimeType = mimeType,
                                container = container,
                                isLive = isLiveLink,
                                clearKeys = clearKeysMap,
                            ),
                        )
                    } else if (cleanUrl.isNotEmpty()) {
                        val host = runCatching { java.net.URI(cleanUrl).host.orEmpty() }.getOrDefault("")
                        val scheme = cleanUrl.substringBefore("://", "").lowercase(Locale.ROOT)
                        appLogger.w(TAG, "Dropped blocked stream URL from $name (scheme=$scheme, restrictedHost=${NativeExtensionSecurityGuard.isPrivateOrRestrictedHost(host)})")
                    }
                }

                var handled = withTimeoutOrNull(timeoutMs) {
                    mainApi.loadLinks(
                        data = data,
                        isCasting = false,
                        subtitleCallback = subCollector,
                        callback = linkCollector,
                    )
                } ?: false

                if (streams.isEmpty()) {
                    val normalizedData = normalizeStreamUrl(data)
                    if (normalizedData.isNotEmpty() && !isBlockedUrl(normalizedData)) {
                        val extracted = withTimeoutOrNull(timeoutMs / 2) {
                            runCatching {
                                com.lagradost.cloudstream3.utils.loadExtractor(
                                    url = normalizedData,
                                    referer = mainApi.mainUrl.takeIf { it.startsWith("http", true) },
                                    subtitleCallback = subCollector,
                                    callback = linkCollector,
                                )
                            }.getOrDefault(false)
                        } ?: false
                        if (extracted) handled = true
                    }
                }

                appLogger.i(
                    TAG,
                    "loadLinks done for $name: handled=$handled, streams=${streams.size}, subtitles=${subtitles.size}, live=$isLiveLink",
                )

                NativeLinksResult(
                    streams = streams.distinctBy { "${it.url}|${it.quality}|${it.headers.hashCode()}" },
                    subtitles = subtitles.distinctBy { "${it.url}|${it.lang}" },
                    handled = handled,
                )
            }.onFailure { err ->
                if (err is CancellationException) throw err
                appLogger.w(TAG, "loadLinks failed for $name: ${NativeExtensionSecurityGuard.sanitizeForLogging("${err.javaClass.simpleName}: ${err.message.orEmpty()}")}")
            }
        }

    override fun unload() {
        ExtensionRuntimeContextHolder.withLoadingSink(sink, pluginContext) {
            runCatching { plugin.beforeUnload(pluginContext) }
        }
        PluginManager.unregisterLoaded(filePath, plugin)
        CloudStreamApp.clearExtensionStore(extensionId)
        liveDataUrls.clear()
        sink.clear()
        networkClient.clearCookies()
    }

    private fun normalizeStreamUrl(rawUrl: String): String {
        val clean = rawUrl.trim()
        return if (clean.startsWith("//")) "https:$clean" else clean
    }

    private fun classifyStream(url: String, type: ExtractorLinkType): Triple<String, String, String> {
        val lower = url.lowercase(Locale.ROOT)
        return when {
            type == ExtractorLinkType.MAGNET || lower.startsWith("magnet:") ->
                Triple("MAGNET", "", "magnet")
            type == ExtractorLinkType.TORRENT || lower.substringBefore('?').endsWith(".torrent") ->
                Triple("TORRENT", "application/x-bittorrent", "torrent")
            type == ExtractorLinkType.M3U8 || lower.contains(".m3u8") ||
                lower.contains("/hls/") || lower.contains("format=m3u8") ->
                Triple("HLS", "application/x-mpegURL", "hls")
            type == ExtractorLinkType.DASH || lower.contains(".mpd") ||
                lower.contains("/dash/") || lower.contains("format=mpd") ->
                Triple("DASH", "application/dash+xml", "dash")
            lower.substringBefore('?').endsWith(".mkv") ->
                Triple("MKV", "video/x-matroska", "mkv")
            lower.substringBefore('?').endsWith(".webm") ->
                Triple("WEBM", "video/webm", "webm")
            lower.substringBefore('?').endsWith(".ts") ->
                Triple("TS", "video/mp2t", "ts")
            lower.substringBefore('?').endsWith(".flv") ->
                Triple("FLV", "video/x-flv", "flv")
            lower.substringBefore('?').endsWith(".mov") ->
                Triple("MOV", "video/quicktime", "mov")
            lower.startsWith("rtsp://") ->
                Triple("RTSP", "application/x-rtsp", "rtsp")
            lower.startsWith("rtmp://") ->
                Triple("RTMP", "", "rtmp")
            else ->
                Triple("MP4", "video/mp4", "mp4")
        }
    }

    private fun isBlockedUrl(rawUrl: String): Boolean {
        val lower = rawUrl.lowercase(Locale.ROOT)
        val allowedScheme = lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            lower.startsWith("magnet:") ||
            lower.startsWith("rtsp://") ||
            lower.startsWith("rtmp://")
        if (!allowedScheme) return true
        if (!lower.startsWith("magnet:")) {
            val host = runCatching { java.net.URI(rawUrl).host.orEmpty() }.getOrDefault("")
            if (NativeExtensionSecurityGuard.isPrivateOrRestrictedHost(host)) return true
        }
        return false
    }

    /**
     * Allows only literal loopback HTTP proxy URLs on unprivileged ports (`1024..65535`)
     * created in-process by extensions to serve decoded HLS playlists/segments to ExoPlayer.
     */
    private fun isAllowedLoopbackStreamProxyUrl(rawUrl: String): Boolean =
        com.aperture.app.ui.screens.player.ScopedHttpStreamDataSource.isAllowedLoopbackProxyUrl(rawUrl)

    private fun mergeHeadersWithCookies(
        url: String,
        referer: String,
        explicitHeaders: Map<String, String>,
    ): Map<String, String> {
        val merged = linkedMapOf<String, String>()
        explicitHeaders.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) merged[k.trim()] = v.trim()
        }
        if (referer.isNotBlank() && merged.keys.none { it.equals("Referer", true) }) {
            merged["Referer"] = referer.trim()
        }
        val cookieHeader = networkClient.cookieHeaderForUrl(url)
        if (cookieHeader.isNotBlank() && merged.keys.none { it.equals("Cookie", true) }) {
            merged["Cookie"] = cookieHeader
        }
        return merged
    }

    private fun SearchResponse.toNativeCatalogItem(): NativeCatalogItem? {
        if (name.isBlank() || url.isBlank()) return null
        val typeStr = when (type) {
            TvType.Anime, TvType.OVA, TvType.AnimeMovie -> "anime"
            TvType.TvSeries, TvType.Cartoon, TvType.AsianDrama -> "series"
            TvType.Live -> "live"
            TvType.Documentaries -> "movie"
            else -> if (this is TorrentSearchResponse) "torrent" else "movie"
        }
        val yearVal = when (this) {
            is MovieSearchResponse -> year
            is TvSeriesSearchResponse -> year
            is AnimeSearchResponse -> year
            is LiveSearchResponse -> null
            else -> null
        }
        val dubs = (this as? AnimeSearchResponse)?.dubStatus?.map { it.name }.orEmpty()
        return NativeCatalogItem(
            title = name.trim(),
            url = url.trim(),
            posterUrl = posterUrl.orEmpty(),
            posterHeaders = posterHeaders.orEmpty(),
            type = typeStr,
            year = yearVal,
            quality = quality?.name.orEmpty(),
            rating = score?.value?.let { "%.1f".format(Locale.US, it) }.orEmpty(),
            dubStatus = dubs,
        )
    }

    private fun LoadResponse.toNativeDetail(): NativeDetailResult {
        val typeStr = when (type) {
            TvType.Anime, TvType.OVA, TvType.AnimeMovie -> "anime"
            TvType.TvSeries, TvType.Cartoon, TvType.AsianDrama -> "series"
            TvType.Live -> "live"
            else -> "movie"
        }
        val dataUrl = when (this) {
            is MovieLoadResponse -> dataUrl
            is LiveStreamLoadResponse -> {
                if (dataUrl.isNotBlank()) liveDataUrls.add(dataUrl)
                dataUrl
            }
            else -> ""
        }
        val byLanguage = linkedMapOf<String, List<NativeEpisode>>()
        val mappedEpisodes = when (this) {
            is TvSeriesLoadResponse -> episodes.map { it.toNativeEpisode() }
            is AnimeLoadResponse -> {
                episodes.forEach { (dub, epList) ->
                    if (epList.isNotEmpty()) {
                        byLanguage[dub.name] = epList.map { it.toNativeEpisode(dub.name) }
                    }
                }
                val primary = byLanguage[DubStatus.Subbed.name]
                    ?: byLanguage[DubStatus.None.name]
                    ?: byLanguage[DubStatus.Dubbed.name]
                    ?: emptyList()
                // Preserve all languages; if multiple dubs exist, append secondary language episodes clearly labeled.
                if (byLanguage.size > 1) {
                    buildList {
                        byLanguage.forEach { (langLabel, eps) ->
                            val tag = if (langLabel.equals("None", true)) "" else " [$langLabel]"
                            eps.forEach { ep ->
                                add(if (tag.isNotEmpty() && !ep.name.contains(tag, true)) ep.copy(name = "${ep.name}$tag") else ep)
                            }
                        }
                    }
                } else {
                    primary
                }
            }
            else -> emptyList()
        }
        val seasonNamesMap = when (this) {
            is TvSeriesLoadResponse -> seasonNames.orEmpty().mapNotNull { s -> s.name?.takeIf(String::isNotBlank)?.let { s.season to it } }.toMap()
            is AnimeLoadResponse -> seasonNames.orEmpty().mapNotNull { s -> s.name?.takeIf(String::isNotBlank)?.let { s.season to it } }.toMap()
            else -> emptyMap()
        }
        val showStatus = when (this) {
            is TvSeriesLoadResponse -> showStatus?.name.orEmpty()
            is AnimeLoadResponse -> showStatus?.name.orEmpty()
            else -> ""
        }
        val actorDetails = actors.orEmpty().mapNotNull { ad ->
            val nm = ad.actor.name.trim()
            if (nm.isEmpty()) null else NativeActor(
                name = nm,
                role = ad.roleString.orEmpty().ifBlank { ad.role?.name.orEmpty() },
                imageUrl = ad.actor.image.orEmpty(),
            )
        }
        return NativeDetailResult(
            title = name.trim(),
            url = url.trim(),
            type = typeStr,
            posterUrl = posterUrl.orEmpty(),
            posterHeaders = posterHeaders.orEmpty(),
            backgroundPosterUrl = backgroundPosterUrl.orEmpty(),
            plot = plot.orEmpty(),
            year = year,
            rating = score?.value?.let { "%.1f".format(Locale.US, it) }
                ?: rating?.let { if (it > 100) "%.1f".format(Locale.US, it / 1000.0) else it.toString() }.orEmpty(),
            tags = tags.orEmpty(),
            durationMinutes = duration,
            dataUrl = dataUrl,
            episodes = mappedEpisodes,
            episodesByLanguage = byLanguage,
            seasonNames = seasonNamesMap,
            recommendations = recommendations.orEmpty().mapNotNull { it.toNativeCatalogItem() },
            actors = actorDetails.map { it.name },
            actorDetails = actorDetails,
            imdbId = syncData["imdb"].orEmpty(),
            tmdbId = syncData["tmdb"].orEmpty(),
            malId = syncData["mal"].orEmpty(),
            anilistId = syncData["anilist"].orEmpty(),
            kitsuId = syncData["kitsu"].orEmpty(),
            status = showStatus,
            trailerUrl = trailers.firstOrNull()?.extractorUrl.orEmpty(),
        )
    }

    private fun Episode.toNativeEpisode(language: String = ""): NativeEpisode {
        val dateStr = date?.takeIf { it > 0L }?.let { ms ->
            runCatching {
                java.time.Instant.ofEpochMilli(ms)
                    .atZone(java.time.ZoneOffset.UTC)
                    .toLocalDate()
                    .toString()
            }.getOrDefault("")
        }.orEmpty()
        return NativeEpisode(
            name = name.orEmpty().ifBlank {
                if (episode != null) "Episode $episode" else "Episode"
            },
            data = data,
            season = season,
            episode = episode,
            posterUrl = posterUrl.orEmpty(),
            description = description.orEmpty(),
            rating = score?.value?.let { "%.1f".format(Locale.US, it) }
                ?: rating?.let { if (it > 100) "%.1f".format(Locale.US, it / 1000.0) else it.toString() }.orEmpty(),
            airDate = dateStr,
            runtimeMinutes = runTime,
            language = language,
        )
    }

    companion object {
        private const val TAG = "CloudStreamPlugin"
        private const val MAX_HOME_PAGES = 20
    }
}

/**
 * Executes a CloudStream plugin search across `search(query, page)`, `search(query)`,
 * and `quickSearch(query)` while preserving real runtime errors and cancellation.
 */
internal suspend fun <T> executeCloudStreamSearch(
    page: Int,
    overridesPagedSearch: Boolean,
    hasQuickSearch: Boolean,
    searchPaged: suspend (Int) -> List<T>?,
    searchLegacy: suspend () -> List<T>?,
    quickSearch: suspend () -> List<T>?,
): List<T> {
    var items: List<T> = emptyList()
    var firstRealError: Throwable? = null
    var pagedNotImplemented = false

    try {
        val paged = searchPaged(page)
        if (paged != null) {
            items = paged
        }
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: NotImplementedError) {
        pagedNotImplemented = true
    } catch (err: Throwable) {
        firstRealError = err
    }

    if (items.isEmpty() && firstRealError == null && (pagedNotImplemented || (page == 1 && overridesPagedSearch))) {
        try {
            items = searchLegacy().orEmpty()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: NotImplementedError) {
            // Plugin only implements search(query, page) or quickSearch
        } catch (err: Throwable) {
            firstRealError = err
        }
    }

    if (items.isEmpty() && page == 1 && firstRealError == null && hasQuickSearch) {
        try {
            items = quickSearch().orEmpty()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: NotImplementedError) {
            // quickSearch not implemented
        } catch (err: Throwable) {
            firstRealError = err
        }
    }

    if (items.isEmpty() && firstRealError != null) {
        throw firstRealError
    }
    return items
}
