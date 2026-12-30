package com.aperture.app.data.extension

import com.aperture.app.data.addon.AddonManifest
import com.aperture.app.data.addon.AddonProviderEntry
import com.aperture.app.data.addon.ProviderFailureReason
import com.aperture.app.data.logging.AppLogger
import com.aperture.app.domain.model.ProviderResolutionResult
import com.aperture.app.domain.model.StreamSource
import com.aperture.app.domain.model.SubtitleTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Ecosystem-agnostic manager for native extensions (CloudStream `.cs3`, with SPI
 * support for adding future ecosystems cleanly).
 *
 * Enforces:
 * - Explicit user consent before storing/activating native bytecode
 * - SHA-256 pinning and on-load verification
 * - Update security checks (no downgrade, no origin hijack, no entry-class swap)
 * - Per-extension isolated [ExtensionNetworkClient] (zero Aperture secrets, SSRF guard, isolated cookies)
 * - Execution kill-switch & clean removal of all binaries, odex caches, sandbox dirs, and cookies
 */
@Singleton
class NativeExtensionManager @Inject constructor(
    private val store: NativeExtensionStore,
    private val cloudStreamBackend: CloudStreamNativeBackend,
    private val baseOkHttpClient: OkHttpClient,
    private val appLogger: AppLogger,
) {
    private val backends: List<NativeExtensionBackend> = listOf(cloudStreamBackend)
    private val networkClients = ConcurrentHashMap<String, ExtensionNetworkClient>()
    private val pendingConsents = ConcurrentHashMap<String, PendingConsentEntry>()
    private val failedLoadCooldowns = ConcurrentHashMap<String, FailedLoadEntry>()

    private data class FailedLoadEntry(
        val error: Throwable,
        val retryAfterMs: Long,
    )

    data class PendingConsentEntry(
        val token: String,
        val inspection: NativeExtensionPackageInspection,
        val ecosystemHint: String,
        val createdAtMs: Long = System.currentTimeMillis(),
    )

    fun isNativeExtensionArchive(fileName: String, bytes: ByteArray): Boolean {
        if (bytes.size < 4 || bytes[0] != 0x50.toByte() || bytes[1] != 0x4B.toByte()) return false
        val cleanName = fileName.substringBefore('?')
        if (cleanName.endsWith(".cs3", ignoreCase = true)) return true
        val entryNames = peekZipEntryNames(bytes)
        return backends.any { it.canHandle(cleanName, entryNames) }
    }

    fun inspectPackage(
        bytes: ByteArray,
        sourceUrl: String,
        isLocalImport: Boolean,
        declaredSha256: String? = null,
    ): Result<NativeExtensionPackageInspection> {
        val fileName = sourceUrl.substringAfterLast('/').substringBefore('?')
        val entryNames = peekZipEntryNames(bytes)
        val backend = backends.firstOrNull { it.canHandle(fileName, entryNames) }
            ?: return Result.failure(IllegalArgumentException("Unsupported native extension package format."))
        return backend.inspectPackage(
            bytes = bytes,
            sourceUrl = sourceUrl,
            isLocalImport = isLocalImport,
            declaredSha256 = declaredSha256,
        )
    }

    fun stagePendingConsent(
        inspection: NativeExtensionPackageInspection,
        ecosystemHint: String = "",
    ): String {
        // Expire old staged entries (>10 minutes)
        val cutoff = System.currentTimeMillis() - 10 * 60_000L
        pendingConsents.entries.removeIf { it.value.createdAtMs < cutoff }

        val token = UUID.randomUUID().toString()
        pendingConsents[token] = PendingConsentEntry(
            token = token,
            inspection = inspection,
            ecosystemHint = ecosystemHint,
        )
        return token
    }

    fun getPendingConsent(token: String): PendingConsentEntry? = pendingConsents[token]

    fun clearPendingConsent(token: String) {
        pendingConsents.remove(token)
    }

    /**
     * Persists a verified native extension package after explicit user consent.
     * Refuses blocked packages or mismatched SHA-256 hashes.
     */
    fun installConsentedPackage(
        addonId: String,
        providerId: String,
        inspection: NativeExtensionPackageInspection,
        consentedSha256: String,
    ): Result<InstalledNativeExtension> {
        if (inspection.securityReport.isBlocked) {
            return Result.failure(
                SecurityException(inspection.securityReport.blockReason.ifBlank { "Package blocked by security checks." }),
            )
        }
        if (!NativeExtensionSecurityGuard.constantTimeHashEquals(inspection.securityReport.sha256, consentedSha256)) {
            return Result.failure(
                SecurityException("Package checksum changed after inspection. Installation aborted."),
            )
        }

        val now = System.currentTimeMillis()
        val extId = buildExtensionId(addonId, providerId)
        val hasExecutableDex = inspection.securityReport.dexEntryCount > 0 &&
            NativeExtensionSecurityGuard.isValidPluginClassName(inspection.manifest.pluginClassName)

        val record = InstalledNativeExtension(
            extensionId = extId,
            addonId = addonId,
            providerId = providerId,
            ecosystemKey = inspection.manifest.ecosystemKey,
            name = inspection.manifest.name,
            version = inspection.manifest.version,
            versionCode = inspection.manifest.versionCode,
            pluginClassName = inspection.manifest.pluginClassName,
            sha256 = inspection.securityReport.sha256,
            declaredSha256 = inspection.securityReport.declaredSha256,
            sourceUrl = if (inspection.isLocalImport) "" else inspection.sourceUrl,
            originHost = if (inspection.isLocalImport) "" else inspection.originHost,
            trustLevel = inspection.securityReport.trustLevel,
            userConsentedAtMs = now,
            nativeExecutionEnabled = hasExecutableDex,
            securityReport = inspection.securityReport,
            installedAtMs = now,
        )

        // Unload any previous instance before overwriting
        unloadExtension(extId)
        return store.saveVerifiedPackage(record, inspection.rawBytes).map {
            appLogger.i(
                TAG,
                "Installed native extension '${record.name}' id=$extId sha256=${record.sha256.take(12)}… trust=${record.trustLevel.name} exec=$hasExecutableDex",
            )
            record
        }
    }

    /**
     * Validates a remote update against the previously pinned record.
     * Returns null if safe, or a blocking/re-consent warning message.
     */
    fun validateUpdate(
        addonId: String,
        providerId: String,
        newInspection: NativeExtensionPackageInspection,
        newSourceUrl: String,
    ): String? {
        val existing = store.getForProvider(addonId, providerId) ?: return null
        return NativeExtensionSecurityGuard.validateUpdateTransition(existing, newInspection, newSourceUrl)
    }

    fun getInstalledForAddon(addonId: String): List<InstalledNativeExtension> =
        store.getByAddonId(addonId)

    fun getInstalledForProvider(addonId: String, providerId: String): InstalledNativeExtension? =
        store.getForProvider(addonId, providerId)

    fun readVerifiedPackageBytes(record: InstalledNativeExtension): Result<ByteArray> =
        store.readVerifiedPackageBytes(record)

    fun hasExecutableExtension(addonId: String, providerId: String? = null): Boolean {
        val record = if (!providerId.isNullOrBlank()) {
            store.getForProvider(addonId, providerId)
        } else {
            store.getByAddonId(addonId).firstOrNull()
        } ?: return false
        return record.nativeExecutionEnabled &&
            !record.securityReport.isBlocked &&
            record.userConsentedAtMs > 0L &&
            record.securityReport.dexEntryCount > 0
    }

    fun setExecutionEnabled(addonId: String, enabled: Boolean) {
        store.setExecutionEnabled(addonId, enabled)
        if (!enabled) {
            store.getByAddonId(addonId).forEach { unloadExtension(it.extensionId) }
        }
    }

    fun removeForAddon(addonId: String) {
        val removedIds = store.removeByAddonId(addonId)
        removedIds.forEach { unloadExtension(it) }
    }

    fun unloadExtension(extensionId: String) {
        backends.forEach { it.unloadPlugin(extensionId) }
        networkClients.remove(extensionId)?.clearCookies()
        failedLoadCooldowns.remove(extensionId)
    }

    suspend fun getOrLoadPlugin(addonId: String, providerId: String): Result<LoadedNativePlugin> =
        withContext(Dispatchers.IO) {
            val record = store.getForProvider(addonId, providerId)
                ?: return@withContext Result.failure(IllegalStateException("Native extension package is not installed."))
            if (record.userConsentedAtMs <= 0L) {
                return@withContext Result.failure(SecurityException("User consent required before running ${record.name}."))
            }
            if (!record.nativeExecutionEnabled) {
                return@withContext Result.failure(IllegalStateException("Native execution is disabled for ${record.name}."))
            }
            if (record.securityReport.isBlocked) {
                return@withContext Result.failure(SecurityException("Extension blocked: ${record.securityReport.blockReason}"))
            }

            val backend = backends.firstOrNull { it.ecosystem == record.ecosystem }
                ?: return@withContext Result.failure(IllegalStateException("No backend registered for ${record.ecosystem.displayName}."))

            val verifiedFile = store.getVerifiedPackageFile(record)
                .getOrElse { return@withContext Result.failure(it) }
            val odexDir = store.odexDir(record.extensionId)
            val netClient = networkClients.getOrPut(record.extensionId) {
                ExtensionNetworkClient(
                    baseOkHttpClient = baseOkHttpClient,
                    extensionId = record.extensionId,
                )
            }

            val existingCooldown = failedLoadCooldowns[record.extensionId]
            if (existingCooldown != null) {
                if (System.currentTimeMillis() < existingCooldown.retryAfterMs) {
                    return@withContext Result.failure(existingCooldown.error)
                }
                failedLoadCooldowns.remove(record.extensionId, existingCooldown)
            }

            backend.loadPlugin(record, verifiedFile, odexDir, netClient).onSuccess {
                failedLoadCooldowns.remove(record.extensionId)
                store.markLoaded(record.extensionId)
            }.onFailure { err ->
                if (err !is kotlinx.coroutines.CancellationException &&
                    err.cause !is kotlinx.coroutines.CancellationException
                ) {
                    failedLoadCooldowns[record.extensionId] = FailedLoadEntry(
                        error = err,
                        retryAfterMs = System.currentTimeMillis() + LOAD_FAILURE_COOLDOWN_MS,
                    )
                }
            }
        }

    suspend fun getHomePage(
        addonId: String,
        providerId: String,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    ): Result<List<NativeHomeSection>> {
        val plugin = getOrLoadPlugin(addonId, providerId).getOrElse { return Result.failure(it) }
        return plugin.getHomePage(timeoutMs)
    }

    suspend fun search(
        addonId: String,
        providerId: String,
        query: String,
        page: Int = 1,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    ): Result<List<NativeCatalogItem>> {
        val plugin = getOrLoadPlugin(addonId, providerId).getOrElse { return Result.failure(it) }
        return plugin.search(query, page, timeoutMs)
    }

    suspend fun loadDetails(
        addonId: String,
        providerId: String,
        url: String,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    ): Result<NativeDetailResult?> {
        val plugin = getOrLoadPlugin(addonId, providerId).getOrElse { return Result.failure(it) }
        return plugin.loadDetails(url, timeoutMs)
    }

    /**
     * Resolves playable streams and subtitles for Aperture's [PlaybackProviderManager].
     * Preserves headers, Referer, and isolated session Cookies on every extracted stream
     * and subtitle so ExoPlayer and [MediaDownloadManager] work seamlessly.
     */
    suspend fun resolveStreams(
        manifest: AddonManifest,
        provider: AddonProviderEntry,
        subjectId: String,
        season: Int,
        episode: Int,
        title: String,
        year: String = "",
        directDataUrl: String = "",
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    ): ProviderResolutionResult {
        val providerKey = "${manifest.id}:${provider.id}"
        val providerLabel = "${manifest.resolvedEcosystem.displayName} • ${provider.name}"

        val plugin = getOrLoadPlugin(manifest.id, provider.id).getOrElse { err ->
            return ProviderResolutionResult(
                providerId = providerKey,
                providerName = providerLabel,
                streams = emptyList(),
                subtitles = emptyList(),
                error = err.message ?: "Failed to load ${provider.name}",
                failureReason = ProviderFailureReason.UNSUPPORTED_RUNTIME,
            )
        }

        // Determine target episode/movie data URL
        val targetData: String = if (directDataUrl.isNotBlank()) {
            directDataUrl
        } else {
            val cleanQuery = title.trim().ifBlank { subjectId }
            val candidates = plugin.search(cleanQuery, 1, timeoutMs).getOrDefault(emptyList())
            val best = pickBestMatch(candidates, title, year)
                ?: return ProviderResolutionResult(
                    providerId = providerKey,
                    providerName = providerLabel,
                    streams = emptyList(),
                    subtitles = emptyList(),
                    error = "No matching title found on ${provider.name}",
                    failureReason = ProviderFailureReason.NO_MATCH,
                )
            val detail = plugin.loadDetails(best.url, timeoutMs).getOrNull()
                ?: return ProviderResolutionResult(
                    providerId = providerKey,
                    providerName = providerLabel,
                    streams = emptyList(),
                    subtitles = emptyList(),
                    error = "Could not load details from ${provider.name}",
                    failureReason = ProviderFailureReason.NO_STREAMS,
                )
            if (season > 0 && episode > 0 && detail.episodes.isNotEmpty()) {
                val epMatch = detail.episodes.firstOrNull {
                    (it.season == null || it.season == season) && it.episode == episode
                } ?: detail.episodes.firstOrNull { it.episode == episode }
                    ?: detail.episodes.getOrNull((episode - 1).coerceAtLeast(0))
                epMatch?.data.orEmpty()
            } else {
                detail.dataUrl.ifBlank { detail.episodes.firstOrNull()?.data.orEmpty() }
            }
        }

        if (targetData.isBlank()) {
            return ProviderResolutionResult(
                providerId = providerKey,
                providerName = providerLabel,
                streams = emptyList(),
                subtitles = emptyList(),
                error = "No playable episode/movie link data on ${provider.name}",
                failureReason = ProviderFailureReason.NO_STREAMS,
            )
        }

        val linksRes = plugin.loadLinks(targetData, timeoutMs).getOrElse { err ->
            return ProviderResolutionResult(
                providerId = providerKey,
                providerName = providerLabel,
                streams = emptyList(),
                subtitles = emptyList(),
                error = NativeExtensionSecurityGuard.sanitizeForLogging(err.message ?: "Link extraction failed."),
                failureReason = ProviderFailureReason.NETWORK_ERROR,
            )
        }

        val mappedStreams = linksRes.streams.mapIndexed { idx, s ->
            val qLabel = when {
                s.quality >= 2160 -> "4K (${s.quality}p)"
                s.quality > 0 -> "${s.quality}p"
                else -> "Auto"
            }
            val displayLabel = buildString {
                append(s.name)
                if (!s.name.contains("${s.quality}p", ignoreCase = true) &&
                    !(s.quality == 0 && s.name.contains("auto", ignoreCase = true))
                ) {
                    append(" • ")
                    append(qLabel)
                }
            }
            StreamSource(
                id = "${providerKey}_cs3_$idx",
                url = s.url,
                qualityLabel = displayLabel,
                resolution = s.quality,
                format = s.format,
                providerId = providerKey,
                providerName = providerLabel,
                headers = s.headers,
                container = s.container,
                mimeType = s.mimeType,
                kind = if (s.isLive) "live" else "",
                clearKeys = s.clearKeys,
            )
        }.distinctBy { "${it.url}|${it.resolution}|${it.headers.hashCode()}" }
            .sortedWith(compareByDescending<StreamSource> { it.resolution }.thenBy { it.format })

        val mappedSubs = linksRes.subtitles.mapIndexed { idx, sub ->
            SubtitleTrack(
                id = "${providerKey}_sub_$idx",
                languageCode = normalizeLanguageCode(sub.lang),
                languageName = sub.lang.ifBlank { "Unknown" },
                url = sub.url,
            )
        }.distinctBy { "${it.url}|${it.languageName.lowercase(Locale.ROOT)}" }

        return ProviderResolutionResult(
            providerId = providerKey,
            providerName = providerLabel,
            streams = mappedStreams,
            subtitles = mappedSubs,
            error = if (mappedStreams.isEmpty()) "No playable streams returned by ${provider.name}" else null,
            failureReason = if (mappedStreams.isNotEmpty()) ProviderFailureReason.NONE else ProviderFailureReason.NO_STREAMS,
        )
    }

    private fun normalizeLanguageCode(rawLang: String): String {
        val clean = rawLang.trim().lowercase(Locale.ROOT)
        if (clean.length in 2..3 && clean.all { it.isLetter() }) return clean
        return when {
            clean.contains("english") -> "en"
            clean.contains("spanish") || clean.contains("español") || clean.contains("latino") -> "es"
            clean.contains("hindi") -> "hi"
            clean.contains("japanese") || clean.contains("jpn") -> "ja"
            clean.contains("french") || clean.contains("français") -> "fr"
            clean.contains("german") || clean.contains("deutsch") -> "de"
            clean.contains("italian") || clean.contains("italiano") -> "it"
            clean.contains("portuguese") || clean.contains("português") -> "pt"
            clean.contains("arabic") -> "ar"
            clean.contains("korean") -> "ko"
            clean.contains("chinese") || clean.contains("mandarin") -> "zh"
            clean.contains("russian") -> "ru"
            clean.contains("indonesian") || clean.contains("bahasa") -> "id"
            clean.contains("turkish") -> "tr"
            clean.contains("tamil") -> "ta"
            clean.contains("telugu") -> "te"
            clean.contains("thai") -> "th"
            clean.contains("vietnamese") -> "vi"
            clean.contains("polish") -> "pl"
            clean.contains("dutch") -> "nl"
            clean.contains("malay") -> "ms"
            else -> clean.take(8).ifBlank { "und" }
        }
    }

    suspend fun testExtension(
        addonId: String,
        providerId: String,
        isPingOnly: Boolean,
        isFull: Boolean,
        query: String,
    ): Result<String> {
        val plugin = getOrLoadPlugin(addonId, providerId).getOrElse { return Result.failure(it) }
        if (isPingOnly) {
            return Result.success("Loaded ${plugin.name} (${plugin.mainUrl})")
        }
        val searchRes = plugin.search(query, 1, DEFAULT_TIMEOUT_MS).getOrElse { return Result.failure(it) }
        if (searchRes.isEmpty()) {
            return Result.failure(IllegalStateException("${plugin.name} loaded, but search returned 0 results for \"$query\"."))
        }
        if (!isFull) {
            return Result.success("${plugin.name} search returned ${searchRes.size} result(s)")
        }
        val first = searchRes.first()
        val detail = plugin.loadDetails(first.url, DEFAULT_TIMEOUT_MS).getOrNull()
            ?: return Result.failure(IllegalStateException("Search passed (${searchRes.size}), but load() failed for ${first.title}."))
        val epCount = detail.episodes.size
        return Result.success("Full test passed: ${searchRes.size} hits, loaded \"${detail.title}\" ($epCount ep)")
    }

    private fun pickBestMatch(
        candidates: List<NativeCatalogItem>,
        title: String,
        year: String,
    ): NativeCatalogItem? {
        if (candidates.isEmpty()) return null
        val normTitle = normalizeTitle(title)
        val yearInt = year.take(4).toIntOrNull()
        return candidates.maxByOrNull { item ->
            val normCand = normalizeTitle(item.title)
            var score = 0
            if (normCand == normTitle) score += 100
            else if (normCand.contains(normTitle) || normTitle.contains(normCand)) score += 60
            if (yearInt != null && item.year == yearInt) score += 25
            score
        } ?: candidates.first()
    }

    private fun normalizeTitle(raw: String): String =
        raw.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")

    private fun peekZipEntryNames(bytes: ByteArray): Set<String> = runCatching {
        val names = linkedSetOf<String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            var count = 0
            while (entry != null && count < NativeExtensionSecurityGuard.MAX_ZIP_ENTRIES) {
                if (!NativeExtensionSecurityGuard.isUnsafeZipEntryName(entry.name)) {
                    names.add(entry.name)
                }
                zis.closeEntry()
                entry = zis.nextEntry
                count++
            }
        }
        names
    }.getOrDefault(emptySet())

    companion object {
        private const val TAG = "NativeExtensionManager"
        const val DEFAULT_TIMEOUT_MS = 25_000L
        private const val LOAD_FAILURE_COOLDOWN_MS = 30_000L

        fun buildExtensionId(addonId: String, providerId: String): String =
            if (providerId.isBlank() || providerId == addonId) {
                addonId
            } else {
                "${addonId}__${providerId}"
            }
    }
}
