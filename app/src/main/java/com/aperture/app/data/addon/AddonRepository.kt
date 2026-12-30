package com.aperture.app.data.addon

import android.content.Context
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aperture.app.data.extension.NativeExtensionConsentRequiredException
import com.aperture.app.data.extension.NativeExtensionManager
import com.aperture.app.data.extension.NativeExtensionPackageInspection
import com.aperture.app.data.extension.NativeExtensionSecurityGuard
import com.aperture.app.data.logging.AppLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.CacheControl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

private val Context.addonsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "aperture_addons",
)

/**
 * Manages user-installed addons across Stremio, Nuvio, CloudStream, Zangetsu, and Aperture.
 * Supports JSON manifests, provider repository arrays, `.js` provider descriptors/scripts,
 * and `.cs3` ZIP metadata descriptors (strictly skipping `.dex`/executable code).
 *
 * Stored in an isolated DataStore (`aperture_addons`) so existing Room v4 tables
 * require no migration.
 */
@Singleton
class AddonRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    baseOkHttpClient: OkHttpClient,
    private val json: Json,
    private val appLogger: AppLogger,
    private val scriptStore: AddonScriptStore,
    private val nativeExtensionManager: NativeExtensionManager,
    private val sourceHealthStore: SourceHealthStore = SourceHealthStore(),
) {
    private object Keys {
        val INSTALLED_ADDONS_JSON = stringPreferencesKey("installed_addons_json")
        val ACTIVE_CATALOG_ADDON_ID = stringPreferencesKey("active_catalog_addon_id")
        val ACTIVE_HOME_ADDON_ID = stringPreferencesKey("active_home_addon_id")
        val SAVED_REPOSITORIES_JSON = stringPreferencesKey("saved_repositories_json")
    }

    private val httpClient: OkHttpClient = baseOkHttpClient.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    val addons: Flow<List<InstalledAddon>> = context.addonsDataStore.data.map { prefs ->
        decodeAddons(prefs[Keys.INSTALLED_ADDONS_JSON].orEmpty())
    }

    val repositories: Flow<List<SavedAddonRepository>> = context.addonsDataStore.data.map { prefs ->
        decodeRepositories(prefs[Keys.SAVED_REPOSITORIES_JSON].orEmpty())
    }

    val activeCatalogAddonId: Flow<String> = context.addonsDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_CATALOG_ADDON_ID].orEmpty()
    }

    val activeHomeAddonId: Flow<String> = context.addonsDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_HOME_ADDON_ID].orEmpty()
    }

    suspend fun setActiveCatalogAddonId(addonId: String) {
        context.addonsDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_CATALOG_ADDON_ID] = addonId.trim()
        }
    }

    suspend fun setActiveHomeAddonId(addonId: String) {
        context.addonsDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_HOME_ADDON_ID] = addonId.trim()
        }
    }

    suspend fun getActiveCatalogAddon(): InstalledAddon? {
        val prefs = context.addonsDataStore.data.first()
        val list = decodeAddons(prefs[Keys.INSTALLED_ADDONS_JSON].orEmpty())
        val enabledDirect = list.filter { it.isEnabled && it.manifest.isDirectRestCatalog }
        if (enabledDirect.isEmpty()) return null
        val preferredId = prefs[Keys.ACTIVE_CATALOG_ADDON_ID].orEmpty()
        return AddonHubConfig.selectPreferredDirectCatalogAddon(enabledDirect, preferredId)
    }

    suspend fun getEnabledAddons(): List<InstalledAddon> =
        addons.first().filter { it.isEnabled }

    suspend fun getAddonById(id: String): InstalledAddon? =
        addons.first().firstOrNull { it.manifest.id == id }

    fun readCachedScript(addonId: String, providerId: String): String? =
        scriptStore.readScript(addonId, providerId)

    fun readCachedExtractorScript(addonId: String, extractorId: String): String? =
        scriptStore.readExtractorScript(addonId, extractorId)

    /**
     * Imports repositories transferred over local Wi-Fi from a paired device.
     * Skips invalid URLs/manifests cleanly and merges with existing entries.
     */
    suspend fun importTransferredRepositories(repos: List<SavedAddonRepository>): Int = withContext(Dispatchers.IO) {
        var imported = 0
        for (repo in repos) {
            if (repo.id.isBlank() && repo.url.isBlank()) continue
            val safeUrl = if (repo.url.isNotBlank()) {
                AddonValidator.validateAddonEndpointUrl(repo.url) ?: continue
            } else {
                ""
            }
            val validatedManifest = repo.manifest?.let { rawManifest ->
                AddonValidator.validateManifest(rawManifest).getOrNull()
            }
            val cleaned = repo.copy(
                url = safeUrl,
                manifest = validatedManifest,
                lastFetchedAtMs = System.currentTimeMillis(),
            )
            saveRepositoryEntry(cleaned)
            imported++
        }
        if (imported > 0) {
            appLogger.i(TAG, "Imported $imported transferred repository(ies)")
        }
        imported
    }

    /**
     * Imports a standard (non-native) addon transferred over local Wi-Fi from a paired device,
     * preserving enabled state, provider toggles, preferred language, repository link, and cached JS scripts.
     */
    suspend fun importTransferredAddon(
        addon: InstalledAddon,
        inlineScripts: Map<String, String> = emptyMap(),
        extractorScripts: Map<String, String> = emptyMap(),
    ): Result<InstalledAddon> = withContext(Dispatchers.IO) {
        val validated = AddonValidator.validateManifest(addon.manifest)
            .getOrElse { return@withContext Result.failure(it) }
        val safeSourceUrl = if (addon.sourceUrl.isNotBlank()) {
            AddonValidator.validateAddonEndpointUrl(addon.sourceUrl).orEmpty()
        } else {
            ""
        }

        val compactedProviders = validated.providers.map { prov ->
            val transferredScript = inlineScripts[prov.id]?.takeIf { it.isNotBlank() }
                ?: prov.inlineScript.takeIf { it.isNotBlank() }
            if (transferredScript != null && transferredScript.length <= AddonValidator.MAX_INLINE_SCRIPT_CHARS) {
                runCatching {
                    scriptStore.saveScript(validated.id, prov.id, transferredScript)
                    if (prov.sourceUrl.isNotBlank()) {
                        scriptStore.putCachedRemoteScript(prov.sourceUrl, transferredScript)
                    }
                }
                prov.copy(inlineScript = "")
            } else {
                prov
            }
        }
        val compactedExtractors = validated.extractors.map { ext ->
            val transferredScript = extractorScripts[ext.id]?.takeIf { it.isNotBlank() }
                ?: ext.inlineScript.takeIf { it.isNotBlank() }
            if (transferredScript != null && transferredScript.length <= AddonValidator.MAX_INLINE_SCRIPT_CHARS) {
                runCatching {
                    scriptStore.saveExtractorScript(validated.id, ext.id, transferredScript)
                    if (ext.sourceUrl.isNotBlank()) {
                        scriptStore.putCachedRemoteScript(ext.sourceUrl, transferredScript)
                    }
                }
                ext.copy(inlineScript = "")
            } else {
                ext
            }
        }

        val now = System.currentTimeMillis()
        val entry = InstalledAddon(
            manifest = validated.copy(
                providers = compactedProviders,
                extractors = compactedExtractors,
            ),
            sourceUrl = safeSourceUrl,
            isEnabled = addon.isEnabled,
            installedAtMs = addon.installedAtMs.takeIf { it > 0L } ?: now,
            lastRefreshedAtMs = now,
            repositoryId = addon.repositoryId,
            preferredLanguage = addon.preferredLanguage.trim().lowercase(Locale.ROOT),
            availableUpdateVersion = "",
        )
        upsertAddon(entry)
        appLogger.i(TAG, "Imported transferred addon '${entry.manifest.id}' (${entry.manifest.resolvedProviders.size} providers, enabled=${entry.isEnabled})")
        Result.success(entry)
    }

    /**
     * Upserts a native (.cs3) addon record after explicit user consent and verified package install.
     */
    suspend fun importTransferredNativeAddon(addon: InstalledAddon): Result<InstalledAddon> = withContext(Dispatchers.IO) {
        val validated = AddonValidator.validateManifest(addon.manifest)
            .getOrElse { return@withContext Result.failure(it) }
        val safeSourceUrl = if (addon.sourceUrl.isNotBlank()) {
            AddonValidator.validateAddonEndpointUrl(addon.sourceUrl).orEmpty()
        } else {
            ""
        }
        val now = System.currentTimeMillis()
        val entry = InstalledAddon(
            manifest = validated,
            sourceUrl = safeSourceUrl,
            isEnabled = addon.isEnabled,
            installedAtMs = addon.installedAtMs.takeIf { it > 0L } ?: now,
            lastRefreshedAtMs = now,
            repositoryId = addon.repositoryId,
            preferredLanguage = addon.preferredLanguage.trim().lowercase(Locale.ROOT),
            availableUpdateVersion = "",
        )
        upsertAddon(entry)
        appLogger.i(TAG, "Imported transferred native addon '${entry.manifest.id}' (enabled=${entry.isEnabled})")
        Result.success(entry)
    }

    suspend fun installFromUrl(
        rawUrl: String,
        ecosystemHint: String = "",
        forceNetwork: Boolean = false,
        declaredSha256: String? = null,
    ): Result<InstalledAddon> = withContext(Dispatchers.IO) {
        val validUrl = AddonValidator.validateAddonEndpointUrl(rawUrl)
            ?: return@withContext Result.failure(
                IllegalArgumentException("Enter a valid HTTP, HTTPS, or stremio:// addon URL."),
            )
        val candidateUrls = buildCandidateUrls(validUrl)
        var lastError: Throwable? = null
        for (targetUrl in candidateUrls) {
            val fetchRes = fetchAddonPayload(targetUrl, forceNetwork = forceNetwork)
            val bytes = fetchRes.getOrNull()
            if (bytes == null) {
                lastError = fetchRes.exceptionOrNull()
                continue
            }
            if (nativeExtensionManager.isNativeExtensionArchive(targetUrl, bytes)) {
                val inspection = nativeExtensionManager.inspectPackage(
                    bytes = bytes,
                    sourceUrl = targetUrl,
                    isLocalImport = false,
                    declaredSha256 = declaredSha256,
                ).getOrElse { return@withContext Result.failure(it) }
                if (inspection.securityReport.isBlocked) {
                    return@withContext Result.failure(
                        SecurityException(inspection.securityReport.blockReason.ifBlank { "Native extension blocked by security checks." }),
                    )
                }
                val token = nativeExtensionManager.stagePendingConsent(inspection, ecosystemHint)
                return@withContext Result.failure(
                    NativeExtensionConsentRequiredException(
                        inspection = inspection,
                        consentToken = token,
                        ecosystemHint = ecosystemHint,
                    ),
                )
            }
            val parsed = parseManifestFromPayloadBytes(
                bytes = bytes,
                sourceUrl = targetUrl,
                ecosystemHint = ecosystemHint,
                forceNetwork = forceNetwork,
            )
            if (parsed.isSuccess) {
                return@withContext installManifestOrSplitGroup(
                    validated = parsed.getOrThrow(),
                    sourceUrl = targetUrl,
                    ecosystemHint = ecosystemHint,
                    overwriteCachedScripts = forceNetwork,
                    forceNetwork = forceNetwork,
                )
            }
            lastError = parsed.exceptionOrNull()
        }
        Result.failure(lastError ?: IllegalStateException("Could not fetch addon from URL."))
    }

    /**
     * Completes installation of a native extension package AFTER explicit user consent.
     */
    suspend fun confirmNativeExtensionInstall(
        consentToken: String,
        consentedSha256: String,
        repositoryId: String = "",
        preferredLanguage: String = "",
    ): Result<InstalledAddon> = withContext(Dispatchers.IO) {
        val pending = nativeExtensionManager.getPendingConsent(consentToken)
            ?: return@withContext Result.failure(
                IllegalStateException("Consent session expired. Please select the extension again."),
            )
        nativeExtensionManager.clearPendingConsent(consentToken)

        val inspection = pending.inspection
        val manifestFromPkg = inspection.manifest
        val effectiveSource = if (inspection.isLocalImport) "" else inspection.sourceUrl
        // CloudStream .cs3 internal manifest.json typically omits iconUrl/description/tvTypes/lang.
        // Fall back to metadata provided by the user's saved repository entry (never hardcoded).
        val matchingRepoEntry = runCatching {
            val allRepos = repositories.first()
            val candidateRepos = if (repositoryId.isNotBlank()) {
                allRepos.filter { it.id == repositoryId } + allRepos.filter { it.id != repositoryId }
            } else {
                allRepos
            }
            val normEffectiveUrl = effectiveSource.substringBefore('?').substringBefore('#').trimEnd('/').lowercase(Locale.ROOT)
            val normPkgName = manifestFromPkg.name.trim().lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
            candidateRepos.firstNotNullOfOrNull { repo ->
                repo.providers.firstOrNull { prov ->
                    val normProvUrl = prov.sourceUrl.substringBefore('?').substringBefore('#').trimEnd('/').lowercase(Locale.ROOT)
                    (normEffectiveUrl.isNotEmpty() && normProvUrl == normEffectiveUrl) ||
                        (normPkgName.isNotEmpty() && prov.name.trim().lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "") == normPkgName)
                }?.let { repo to it }
            }
        }.getOrNull()
        val matchedRepo = matchingRepoEntry?.first
        val matchedProvider = matchingRepoEntry?.second
        val resolvedRepoId = repositoryId.ifBlank { matchedRepo?.id.orEmpty() }
        val resolvedIconUrl = manifestFromPkg.iconUrl
            .ifBlank { matchedProvider?.logoUrl.orEmpty() }
            .replace("%size%", "128")
        val resolvedDescription = manifestFromPkg.description
            .ifBlank { matchedProvider?.description.orEmpty() }
        val resolvedMaintainer = manifestFromPkg.authors.firstOrNull().orEmpty()
            .ifBlank { matchedProvider?.maintainer.orEmpty() }
            .ifBlank { matchedRepo?.manifest?.maintainer.orEmpty() }
        val entryTypes = manifestFromPkg.tvTypes
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() }
            .ifEmpty { matchedProvider?.types.orEmpty() }
            .ifEmpty { listOf("movie") }
        val entryLangs = if (manifestFromPkg.lang.isNotBlank()) {
            listOf(manifestFromPkg.lang.lowercase(Locale.ROOT))
        } else {
            matchedProvider?.languages.orEmpty()
        }
        val cleanLang = preferredLanguage.trim().lowercase(Locale.ROOT)
        val mergedLangs = if (cleanLang.isNotEmpty() && entryLangs.none { it.equals(cleanLang, true) }) {
            (listOf(cleanLang) + entryLangs).distinct()
        } else {
            entryLangs
        }

        val providerEntry = AddonProviderEntry(
            id = manifestFromPkg.id,
            name = manifestFromPkg.name,
            types = entryTypes,
            languages = mergedLangs,
            sourceUrl = effectiveSource,
            format = "cs3",
            logoUrl = resolvedIconUrl,
            description = resolvedDescription,
            isEnabled = true,
            maintainer = resolvedMaintainer,
            isNsfw = manifestFromPkg.isNsfw || (matchedProvider?.isNsfw == true),
            sha256 = inspection.securityReport.sha256,
        )

        val builtManifest = AddonManifest(
            id = manifestFromPkg.id,
            name = manifestFromPkg.name,
            version = manifestFromPkg.version,
            description = resolvedDescription,
            type = AddonManifest.TYPE_PROVIDER_REPO,
            ecosystem = pending.ecosystemHint.ifBlank { AddonEcosystem.CLOUDSTREAM.key },
            baseUrl = "https://addons.aperture.local",
            providers = listOf(providerEntry),
            logoUrl = resolvedIconUrl,
            maintainer = resolvedMaintainer,
            isNsfw = manifestFromPkg.isNsfw || (matchedProvider?.isNsfw == true),
            sha256 = inspection.securityReport.sha256,
        )

        val validated = AddonValidator.validateManifest(builtManifest)
            .getOrElse { return@withContext Result.failure(it) }

        nativeExtensionManager.installConsentedPackage(
            addonId = validated.id,
            providerId = providerEntry.id,
            inspection = inspection,
            consentedSha256 = consentedSha256,
        ).getOrElse { return@withContext Result.failure(it) }

        saveInstalledManifest(
            validated = validated,
            sourceUrl = effectiveSource,
            overwriteCachedScripts = true,
            preserveExisting = getAddonById(validated.id)?.copy(
                repositoryId = resolvedRepoId.ifBlank { getAddonById(validated.id)?.repositoryId.orEmpty() },
                preferredLanguage = cleanLang.ifBlank { getAddonById(validated.id)?.preferredLanguage.orEmpty() },
            ) ?: if (resolvedRepoId.isNotBlank() || cleanLang.isNotBlank()) {
                InstalledAddon(
                    manifest = validated,
                    sourceUrl = effectiveSource,
                    isEnabled = true,
                    repositoryId = resolvedRepoId,
                    preferredLanguage = cleanLang,
                )
            } else {
                null
            },
        )
    }

    fun cancelNativeExtensionInstall(consentToken: String) {
        nativeExtensionManager.clearPendingConsent(consentToken)
    }

    private suspend fun fetchAndParseManifestFromUrl(
        rawUrl: String,
        ecosystemHint: String = "",
        forceNetwork: Boolean = false,
    ): Result<Pair<AddonManifest, String>> {
        val validUrl = AddonValidator.validateAddonEndpointUrl(rawUrl)
            ?: return Result.failure(
                IllegalArgumentException("Enter a valid HTTP, HTTPS, or stremio:// addon URL."),
            )

        val candidateUrls = buildCandidateUrls(validUrl)

        var lastError: Throwable? = null
        for (targetUrl in candidateUrls) {
            val fetchRes = fetchAddonPayload(targetUrl, forceNetwork = forceNetwork)
            val bytes = fetchRes.getOrNull()
            if (bytes == null) {
                lastError = fetchRes.exceptionOrNull()
            } else {
                val parsed = parseManifestFromPayloadBytes(
                    bytes = bytes,
                    sourceUrl = targetUrl,
                    ecosystemHint = ecosystemHint,
                    forceNetwork = forceNetwork,
                )
                if (parsed.isSuccess) {
                    return Result.success(parsed.getOrThrow() to targetUrl)
                }
                lastError = parsed.exceptionOrNull()
            }
        }

        return Result.failure(
            lastError ?: IllegalStateException("Could not fetch addon from URL."),
        )
    }

    private fun buildCandidateUrls(validUrl: String): List<String> = buildList {
        add(validUrl)
        val withoutQuery = validUrl.substringBefore('?').trimEnd('/')
        val hasFileExt = withoutQuery.endsWith(".json", ignoreCase = true) ||
            withoutQuery.endsWith(".js", ignoreCase = true) ||
            withoutQuery.endsWith(".cs3", ignoreCase = true) ||
            withoutQuery.endsWith(".apk", ignoreCase = true) ||
            withoutQuery.endsWith(".m3u", ignoreCase = true) ||
            withoutQuery.endsWith(".m3u8", ignoreCase = true)
        if (!hasFileExt) {
            val queryPart = validUrl.substringAfter('?', "")
            val suffix = if (queryPart.isNotEmpty()) "/manifest.json?$queryPart" else "/manifest.json"
            add("$withoutQuery$suffix")
        }
    }

    private fun fetchAddonPayload(
        targetUrl: String,
        maxBytes: Int = MAX_CS3_ARCHIVE_BYTES,
        forceNetwork: Boolean = false,
    ): Result<ByteArray> {
        val requestBuilder = Request.Builder()
            .url(targetUrl)
            .header("Accept", "application/json, text/javascript, application/javascript, application/zip, */*")
            .get()
        if (forceNetwork) {
            requestBuilder
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("Cache-Control", "no-cache")
                .header("Pragma", "no-cache")
        }
        val request = requestBuilder.build()

        return try {
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return Result.failure(
                        IllegalStateException("Could not fetch addon manifest (HTTP ${resp.code})."),
                    )
                }
                val declaredLen = resp.body?.contentLength() ?: -1L
                if (declaredLen > maxBytes) {
                    return Result.failure(
                        IllegalArgumentException("Addon file exceeds maximum allowed size."),
                    )
                }
                val body = resp.body
                val bytes = if (body == null) {
                    ByteArray(0)
                } else {
                    val maxRead = maxBytes + 1
                    body.source().use { src ->
                        src.request(maxRead.toLong())
                        val size = minOf(src.buffer.size, maxRead.toLong()).toInt()
                        src.buffer.readByteArray(size.toLong())
                    }
                }
                if (bytes.isEmpty() || bytes.size > maxBytes) {
                    return Result.failure(
                        IllegalArgumentException("Addon payload must be between 1 byte and ${maxBytes / 1024} KB."),
                    )
                }
                Result.success(bytes)
            }
        } catch (e: Exception) {
            appLogger.w(TAG, "Failed fetching addon payload: ${e.javaClass.simpleName}")
            Result.failure(
                IllegalStateException(e.message ?: "Network error while fetching addon."),
            )
        }
    }

    suspend fun installFromUri(
        uri: Uri,
        ecosystemHint: String = "",
    ): Result<InstalledAddon> = withContext(Dispatchers.IO) {
        val bytes = try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(4096)
                var total = 0
                while (true) {
                    val read = input.read(chunk)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_CS3_ARCHIVE_BYTES) {
                        return@withContext Result.failure(
                            IllegalArgumentException("Addon file exceeds 4 MB limit."),
                        )
                    }
                    buffer.write(chunk, 0, read)
                }
                buffer.toByteArray()
            } ?: return@withContext Result.failure(
                IllegalArgumentException("Unable to open the selected file."),
            )
        } catch (e: Exception) {
            appLogger.w(TAG, "Failed reading addon file URI: ${e.javaClass.simpleName}")
            return@withContext Result.failure(
                IllegalStateException("Could not read the selected addon file."),
            )
        }

        if (bytes.isEmpty()) {
            return@withContext Result.failure(
                IllegalArgumentException("Selected addon file is empty."),
            )
        }

        val hintName = uri.lastPathSegment.orEmpty()
        val pseudoSource = if (hintName.endsWith(".js", true) ||
            hintName.endsWith(".cs3", true) ||
            hintName.endsWith(".apk", true) ||
            hintName.endsWith(".m3u", true) ||
            hintName.endsWith(".m3u8", true)
        ) {
            "https://local.import/${hintName.substringAfterLast('/')}"
        } else {
            ""
        }

        if (nativeExtensionManager.isNativeExtensionArchive(hintName, bytes)) {
            val inspection = nativeExtensionManager.inspectPackage(
                bytes = bytes,
                sourceUrl = pseudoSource,
                isLocalImport = true,
                declaredSha256 = null,
            ).getOrElse { return@withContext Result.failure(it) }
            if (inspection.securityReport.isBlocked) {
                return@withContext Result.failure(
                    SecurityException(inspection.securityReport.blockReason.ifBlank { "Native extension blocked by security checks." }),
                )
            }
            val token = nativeExtensionManager.stagePendingConsent(inspection, ecosystemHint)
            return@withContext Result.failure(
                NativeExtensionConsentRequiredException(
                    inspection = inspection,
                    consentToken = token,
                    ecosystemHint = ecosystemHint,
                ),
            )
        }

        installFromPayloadBytes(
            bytes = bytes,
            sourceUrl = pseudoSource,
            ecosystemHint = ecosystemHint,
            clearPseudoSource = true,
        )
    }

    private fun parseManifestFromPayloadBytes(
        bytes: ByteArray,
        sourceUrl: String,
        ecosystemHint: String,
        clearPseudoSource: Boolean = false,
        forceNetwork: Boolean = false,
    ): Result<AddonManifest> {
        val effectiveSourceUrl = if (clearPseudoSource) "" else sourceUrl
        if (isZipArchive(bytes)) {
            val cleanName = sourceUrl.substringAfterLast('/').substringBefore('?')
            val isApkArchive = cleanName.endsWith(".apk", ignoreCase = true)
            val defaultEco = when {
                ecosystemHint.isNotBlank() -> ecosystemHint
                isApkArchive -> AddonEcosystem.OTHERS.key
                else -> AddonEcosystem.CLOUDSTREAM.key
            }
            val cs3Json = extractCs3MetadataJson(bytes)
                ?: buildFallbackArchiveManifestJson(cleanName, defaultEco, isApkArchive)
            val parsedArchive = AddonManifestParser.parse(
                rawJson = cs3Json,
                sourceUrl = sourceUrl,
                json = json,
                ecosystemHint = defaultEco,
            ).getOrElse { return Result.failure(it) }

            val entryFormat = if (isApkArchive) "apk" else "cs3"
            val markedProviders = parsedArchive.resolvedProviders.map { p ->
                p.copy(
                    format = entryFormat,
                    sourceUrl = p.sourceUrl.ifBlank { effectiveSourceUrl },
                )
            }
            return Result.success(
                parsedArchive.copy(
                    ecosystem = defaultEco,
                    providers = markedProviders,
                ),
            )
        }

        if (bytes.size > AddonValidator.MAX_MANIFEST_BYTES) {
            return Result.failure(
                IllegalArgumentException("Addon manifest/script exceeds 8 MB limit."),
            )
        }

        val rawText = bytes.toString(Charsets.UTF_8)
        return parseManifestFromJson(
            rawJson = rawText,
            sourceUrl = sourceUrl,
            ecosystemHint = ecosystemHint,
            forceNetwork = forceNetwork,
        )
    }

    private fun parseManifestFromJson(
        rawJson: String,
        sourceUrl: String = "",
        ecosystemHint: String = "",
        forceNetwork: Boolean = false,
    ): Result<AddonManifest> {
        var validated = AddonManifestParser.parse(
            rawJson = rawJson,
            sourceUrl = sourceUrl,
            json = json,
            ecosystemHint = ecosystemHint,
        ).getOrElse { err ->
            return Result.failure(err)
        }

        // If this is a CloudStream / multi-list repository with pluginLists, resolve those provider lists now
        if (validated.pluginLists.isNotEmpty()) {
            val aggregatedProviders = mutableListOf<AddonProviderEntry>()
            aggregatedProviders.addAll(validated.providers)
            validated.pluginLists.take(MAX_PLUGIN_LISTS).forEach { listUrl ->
                val listBytes = fetchAddonPayload(
                    targetUrl = listUrl,
                    maxBytes = AddonValidator.MAX_MANIFEST_BYTES,
                    forceNetwork = forceNetwork,
                ).getOrNull() ?: return@forEach
                val listText = listBytes.toString(Charsets.UTF_8)
                AddonManifestParser.parse(
                    rawJson = listText,
                    sourceUrl = listUrl,
                    json = json,
                    ecosystemHint = validated.ecosystem,
                ).getOrNull()?.let { parsedList ->
                    aggregatedProviders.addAll(parsedList.providers)
                }
            }
            if (aggregatedProviders.isNotEmpty()) {
                validated = validated.copy(
                    providers = aggregatedProviders.distinctBy {
                        it.id.ifBlank { it.name.lowercase(Locale.ROOT) }
                    },
                )
            }
        }

        return Result.success(validated)
    }

    private suspend fun installFromPayloadBytes(
        bytes: ByteArray,
        sourceUrl: String,
        ecosystemHint: String,
        clearPseudoSource: Boolean = false,
    ): Result<InstalledAddon> {
        val validated = parseManifestFromPayloadBytes(
            bytes = bytes,
            sourceUrl = sourceUrl,
            ecosystemHint = ecosystemHint,
            clearPseudoSource = clearPseudoSource,
        ).getOrElse { return Result.failure(it) }
        val savedUrl = if (clearPseudoSource) "" else sourceUrl
        return installManifestOrSplitGroup(
            validated = validated,
            sourceUrl = savedUrl,
            ecosystemHint = ecosystemHint,
        )
    }

    suspend fun installFromJson(
        rawJson: String,
        sourceUrl: String = "",
        ecosystemHint: String = "",
        clearSourceUrl: Boolean = false,
    ): Result<InstalledAddon> = withContext(Dispatchers.IO) {
        val validated = parseManifestFromJson(
            rawJson = rawJson,
            sourceUrl = sourceUrl,
            ecosystemHint = ecosystemHint,
        ).getOrElse { return@withContext Result.failure(it) }
        val savedUrl = if (clearSourceUrl) "" else sourceUrl
        installManifestOrSplitGroup(
            validated = validated,
            sourceUrl = savedUrl,
            ecosystemHint = ecosystemHint,
        )
    }

    /**
     * When a repository/group manifest contains multiple providers, downloads and installs
     * every single provider concurrently as its own standalone [InstalledAddon] instead of
     * bundling them all inside one group entry.
     */
    private suspend fun installManifestOrSplitGroup(
        validated: AddonManifest,
        sourceUrl: String,
        ecosystemHint: String = "",
        overwriteCachedScripts: Boolean = false,
        forceNetwork: Boolean = false,
        repositoryId: String = "",
        preferredLanguage: String = "",
    ): Result<InstalledAddon> {
        val providers = validated.providers
        if (!validated.isProviderRepo || providers.size <= 1) {
            return saveInstalledManifest(
                validated = validated,
                sourceUrl = sourceUrl,
                overwriteCachedScripts = overwriteCachedScripts,
                forceNetwork = forceNetwork,
            )
        }

        // Persist the parent repository metadata when available so updates/re-installs still work.
        if (sourceUrl.isNotBlank() && repositoryId.isBlank()) {
            val now = System.currentTimeMillis()
            saveRepositoryEntry(
                SavedAddonRepository(
                    id = validated.id,
                    name = AddonHubConfig.displayNameFor(validated),
                    url = sourceUrl,
                    ecosystem = validated.ecosystem,
                    description = validated.description,
                    logoUrl = validated.logoUrl,
                    providers = providers,
                    manifest = validated,
                    addedAtMs = now,
                    lastFetchedAtMs = now,
                ),
            )
        }

        val effectiveRepoId = repositoryId.ifBlank { if (sourceUrl.isNotBlank()) validated.id else "" }
        val effectiveEco = ecosystemHint.ifBlank { validated.ecosystem }
        return installProvidersIndividually(
            parentManifest = validated,
            providers = providers,
            repoUrl = sourceUrl,
            repositoryId = effectiveRepoId,
            ecosystemHint = effectiveEco,
            preferredLanguage = preferredLanguage,
            overwriteCachedScripts = overwriteCachedScripts,
            forceNetwork = forceNetwork,
        )
    }

    private suspend fun installProvidersIndividually(
        parentManifest: AddonManifest,
        providers: List<AddonProviderEntry>,
        repoUrl: String,
        repositoryId: String,
        ecosystemHint: String,
        preferredLanguage: String = "",
        overwriteCachedScripts: Boolean = true,
        forceNetwork: Boolean = true,
    ): Result<InstalledAddon> = coroutineScope {
        val semaphore = Semaphore(MAX_CONCURRENT_GROUP_INSTALLS)
        val cleanLang = preferredLanguage.trim().lowercase(Locale.ROOT)
        val results = providers.map { rawProv ->
            async {
                semaphore.withPermit {
                    val langs = if (cleanLang.isNotEmpty() && rawProv.languages.none { it.equals(cleanLang, true) }) {
                        (listOf(cleanLang) + rawProv.languages).distinct()
                    } else {
                        rawProv.languages
                    }
                    val prov = rawProv.copy(isEnabled = true, languages = langs)
                    val cleanProvUrl = prov.sourceUrl.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
                    val isCs3 = (cleanProvUrl.endsWith(".cs3") || prov.format.equals("cs3", ignoreCase = true)) &&
                        prov.sourceUrl.isNotBlank()
                    val isJsonManifest = cleanProvUrl.endsWith(".json") && prov.sourceUrl.isNotBlank()

                    when {
                        isCs3 -> installFromUrl(
                            rawUrl = prov.sourceUrl,
                            ecosystemHint = ecosystemHint,
                            forceNetwork = forceNetwork,
                            declaredSha256 = prov.sha256.takeIf { it.isNotBlank() },
                        )
                        isJsonManifest -> {
                            installFromUrl(
                                rawUrl = prov.sourceUrl,
                                ecosystemHint = ecosystemHint,
                                forceNetwork = forceNetwork,
                            ).onSuccess { addon ->
                                val enriched = addon.copy(
                                    repositoryId = repositoryId.ifBlank { addon.repositoryId },
                                    preferredLanguage = cleanLang.ifBlank { addon.preferredLanguage },
                                )
                                upsertAddon(enriched)
                            }
                        }
                        else -> {
                            val standaloneManifest = buildStandaloneManifest(parentManifest, prov)
                            val existing = getAddonById(standaloneManifest.id)
                            val itemSourceUrl = prov.sourceUrl.ifBlank { repoUrl }
                            saveInstalledManifest(
                                validated = standaloneManifest,
                                sourceUrl = itemSourceUrl,
                                overwriteCachedScripts = overwriteCachedScripts,
                                forceNetwork = forceNetwork,
                                replaceTargetAddonId = existing?.manifest?.id,
                                preserveExisting = existing?.copy(
                                    repositoryId = repositoryId.ifBlank { existing.repositoryId },
                                    preferredLanguage = cleanLang.ifBlank { existing.preferredLanguage },
                                ) ?: InstalledAddon(
                                    manifest = standaloneManifest,
                                    sourceUrl = itemSourceUrl,
                                    isEnabled = true,
                                    repositoryId = repositoryId,
                                    preferredLanguage = cleanLang,
                                ),
                            )
                        }
                    }
                }
            }
        }.awaitAll()

        val consentRequired = results.firstNotNullOfOrNull {
            it.exceptionOrNull() as? NativeExtensionConsentRequiredException
        }
        val firstSuccess = results.firstNotNullOfOrNull { it.getOrNull() }
        val lastError = results.lastOrNull { it.isFailure }?.exceptionOrNull()

        val installedCount = results.count { it.isSuccess }
        val pendingConsentCount = results.count { it.exceptionOrNull() is NativeExtensionConsentRequiredException }
        appLogger.i(
            TAG,
            if (pendingConsentCount > 0 && installedCount == 0) {
                "Awaiting consent for $pendingConsentCount native extension(s) from '${parentManifest.name}'"
            } else {
                "Installed $installedCount/${providers.size} standalone addon(s) from '${parentManifest.name}'"
            },
        )

        when {
            firstSuccess != null -> Result.success(firstSuccess)
            consentRequired != null -> Result.failure(consentRequired)
            else -> Result.failure(lastError ?: IllegalStateException("Could not install addons from group."))
        }
    }

    private fun buildStandaloneManifest(
        parentManifest: AddonManifest,
        provider: AddonProviderEntry,
    ): AddonManifest {
        val rawId = provider.id.trim().ifBlank {
            provider.name.trim().lowercase(Locale.ROOT).replace(Regex("[^a-z0-9._-]+"), "-")
        }
        val normalizedId = rawId
            .replace(Regex("[^a-zA-Z0-9._-]"), ".")
            .trim('.')
            .let { if (it.length < 3) "${parentManifest.id}.$it" else it }
            .take(80)
            .ifBlank { "${parentManifest.id}.item" }
        val safeName = provider.name.trim().ifBlank { normalizedId }.take(80)
        val mergedCaps = provider.capabilities.ifEmpty { parentManifest.capabilities }
        val mergedRows = provider.homeRows.ifEmpty { parentManifest.homeRows }
        val mergedBase = provider.sourceUrl
            .takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
            ?.substringBeforeLast('/')
            ?.takeIf { it.isNotBlank() }
            ?: parentManifest.baseUrl

        val candidate = parentManifest.copy(
            id = normalizedId,
            name = safeName,
            description = provider.description.ifBlank { parentManifest.description },
            type = AddonManifest.TYPE_PROVIDER_REPO,
            baseUrl = mergedBase,
            capabilities = mergedCaps,
            providers = listOf(provider),
            logoUrl = provider.logoUrl.ifBlank { parentManifest.logoUrl },
            maintainer = provider.maintainer.ifBlank { parentManifest.maintainer },
            isNsfw = provider.isNsfw,
            contentType = provider.contentType.ifBlank { parentManifest.contentType },
            homeRows = mergedRows,
            defaultReferer = provider.defaultReferer.ifBlank { parentManifest.defaultReferer },
            defaultOrigin = provider.defaultOrigin.ifBlank { parentManifest.defaultOrigin },
            imageHeaders = provider.imageHeaders.ifEmpty { parentManifest.imageHeaders },
            requiresReferer = provider.requiresReferer || parentManifest.requiresReferer,
            sha256 = provider.sha256.ifBlank { parentManifest.sha256 },
            pluginLists = emptyList(),
        )
        return AddonValidator.validateManifest(candidate).getOrDefault(candidate)
    }

    private suspend fun saveInstalledManifest(
        validated: AddonManifest,
        sourceUrl: String,
        overwriteCachedScripts: Boolean = false,
        forceNetwork: Boolean = false,
        replaceTargetAddonId: String? = null,
        preserveExisting: InstalledAddon? = null,
    ): Result<InstalledAddon> {
        val now = System.currentTimeMillis()
        var prefetchedCount = 0
        val prefetchLimit = if (overwriteCachedScripts) MAX_UPDATE_PREFETCH_SCRIPTS else MAX_PREFETCH_SCRIPTS
        val compactedProviders = validated.providers.map { prov ->
            val declaredCaps = (prov.capabilities.ifEmpty { validated.capabilities })
            val isReadingDeclared = declaredCaps.any { it.equals("pages", true) || it.equals("content", true) }
            val savedFromInline = prov.inlineScript.isNotBlank()
            if (savedFromInline && isReadingDeclared) {
                AddonCapabilityValidator.validateCapabilitiesForScript(
                    scriptCode = prov.inlineScript,
                    declaredCapabilities = declaredCaps,
                    addonName = prov.name.ifBlank { validated.name },
                ).getOrElse { return Result.failure(it) }
            }
            val savedInline = if (savedFromInline) {
                runCatching {
                    scriptStore.saveScript(validated.id, prov.id, prov.inlineScript)
                    scriptStore.putCachedRemoteScript(prov.sourceUrl, prov.inlineScript)
                    prov.copy(inlineScript = "")
                }.getOrDefault(prov)
            } else {
                prov
            }
            val shouldPrefetch = !savedFromInline &&
                prefetchedCount < prefetchLimit &&
                (overwriteCachedScripts || savedInline.isEnabled) &&
                (savedInline.format.equals("js", ignoreCase = true) ||
                    savedInline.scriptFormat in setOf("zangetsu", "nuvio", "sora", "seanime", "lnreader")) &&
                savedInline.sourceUrl.isNotBlank() &&
                (overwriteCachedScripts || scriptStore.readScript(validated.id, savedInline.id).isNullOrBlank())
            if (shouldPrefetch) {
                prefetchedCount++
                val safeUrl = AddonValidator.validateAddonEndpointUrl(savedInline.sourceUrl)
                if (safeUrl != null) {
                    val bytes = fetchAddonPayload(
                        targetUrl = safeUrl,
                        maxBytes = AddonValidator.MAX_INLINE_SCRIPT_CHARS,
                        forceNetwork = forceNetwork,
                    ).getOrNull()
                    val code = bytes?.toString(Charsets.UTF_8)
                    if (!code.isNullOrBlank() && code.length <= AddonValidator.MAX_INLINE_SCRIPT_CHARS) {
                        if (isReadingDeclared) {
                            AddonCapabilityValidator.validateCapabilitiesForScript(
                                scriptCode = code,
                                declaredCapabilities = declaredCaps,
                                addonName = savedInline.name.ifBlank { validated.name },
                            ).getOrElse { return Result.failure(it) }
                        }
                        runCatching {
                            scriptStore.saveScript(validated.id, savedInline.id, code)
                            scriptStore.putCachedRemoteScript(safeUrl, code)
                        }
                    }
                }
            }
            savedInline
        }
        val compactedExtractors = validated.extractors.map { ext ->
            val savedFromInline = ext.inlineScript.isNotBlank()
            val savedInline = if (savedFromInline) {
                runCatching {
                    scriptStore.saveExtractorScript(validated.id, ext.id, ext.inlineScript)
                    scriptStore.putCachedRemoteScript(ext.sourceUrl, ext.inlineScript)
                    ext.copy(inlineScript = "")
                }.getOrDefault(ext)
            } else {
                ext
            }
            val shouldPrefetch = !savedFromInline &&
                prefetchedCount < prefetchLimit &&
                savedInline.sourceUrl.isNotBlank() &&
                (overwriteCachedScripts || scriptStore.readExtractorScript(validated.id, savedInline.id).isNullOrBlank())
            if (shouldPrefetch) {
                prefetchedCount++
                val safeUrl = AddonValidator.validateAddonEndpointUrl(savedInline.sourceUrl)
                if (safeUrl != null) {
                    val bytes = fetchAddonPayload(
                        targetUrl = safeUrl,
                        maxBytes = AddonValidator.MAX_INLINE_SCRIPT_CHARS,
                        forceNetwork = forceNetwork,
                    ).getOrNull()
                    val code = bytes?.toString(Charsets.UTF_8)
                    if (!code.isNullOrBlank() && code.length <= AddonValidator.MAX_INLINE_SCRIPT_CHARS) {
                        runCatching {
                            scriptStore.saveExtractorScript(validated.id, savedInline.id, code)
                            scriptStore.putCachedRemoteScript(safeUrl, code)
                        }
                    }
                }
            }
            savedInline
        }
        val compactedManifest = validated.copy(
            providers = compactedProviders,
            extractors = compactedExtractors,
        )
        val entry = InstalledAddon(
            manifest = compactedManifest,
            sourceUrl = sourceUrl,
            isEnabled = preserveExisting?.isEnabled ?: true,
            installedAtMs = preserveExisting?.installedAtMs?.takeIf { it > 0L } ?: now,
            lastRefreshedAtMs = now,
            repositoryId = preserveExisting?.repositoryId.orEmpty(),
            preferredLanguage = preserveExisting?.preferredLanguage.orEmpty(),
            availableUpdateVersion = "",
        )

        upsertAddon(entry, replaceTargetAddonId = replaceTargetAddonId)
        appLogger.i(
            TAG,
            "Saved addon '${validated.id}' v${validated.version} (${validated.resolvedEcosystem.displayName} / ${validated.type}, ${validated.resolvedProviders.size} providers, prefetched $prefetchedCount scripts)",
        )
        return Result.success(entry)
    }

    suspend fun refreshAddon(addonId: String): Result<InstalledAddon> = withContext(Dispatchers.IO) {
        val existing = getAddonById(addonId)
            ?: return@withContext Result.failure(IllegalArgumentException("Addon not found."))
        val linkedRepo = if (existing.repositoryId.isNotBlank()) {
            repositories.first().firstOrNull { it.id == existing.repositoryId }
        } else {
            null
        }
        val effectiveSourceUrl = existing.sourceUrl.ifBlank { linkedRepo?.url.orEmpty() }
        if (effectiveSourceUrl.isBlank()) {
            return@withContext Result.failure(
                IllegalArgumentException("This addon was imported locally and has no remote URL to refresh."),
            )
        }

        // Handle native .cs3 extension updates with strict integrity & impersonation checks
        val installedNative = nativeExtensionManager.getInstalledForAddon(addonId).firstOrNull()
        if (installedNative != null && effectiveSourceUrl.isNotBlank()) {
            val bytes = fetchAddonPayload(effectiveSourceUrl, forceNetwork = true)
                .getOrElse { return@withContext Result.failure(it) }
            if (nativeExtensionManager.isNativeExtensionArchive(effectiveSourceUrl, bytes)) {
                val declaredHash = existing.manifest.providers
                    .firstOrNull { it.id == installedNative.providerId }?.sha256
                    ?.ifBlank { existing.manifest.sha256 }
                val newInspection = nativeExtensionManager.inspectPackage(
                    bytes = bytes,
                    sourceUrl = effectiveSourceUrl,
                    isLocalImport = false,
                    declaredSha256 = declaredHash,
                ).getOrElse { return@withContext Result.failure(it) }
                val updateWarning = nativeExtensionManager.validateUpdate(
                    addonId = addonId,
                    providerId = installedNative.providerId,
                    newInspection = newInspection,
                    newSourceUrl = effectiveSourceUrl,
                )
                if (newInspection.securityReport.isBlocked) {
                    return@withContext Result.failure(
                        SecurityException(newInspection.securityReport.blockReason.ifBlank { "Update blocked by security checks." }),
                    )
                }
                if (updateWarning != null) {
                    val token = nativeExtensionManager.stagePendingConsent(newInspection, existing.manifest.ecosystem)
                    return@withContext Result.failure(
                        NativeExtensionConsentRequiredException(
                            inspection = newInspection,
                            consentToken = token,
                            ecosystemHint = existing.manifest.ecosystem,
                            isUpdate = true,
                            updateWarning = updateWarning,
                        ),
                    )
                }
                nativeExtensionManager.installConsentedPackage(
                    addonId = addonId,
                    providerId = installedNative.providerId,
                    inspection = newInspection,
                    consentedSha256 = newInspection.securityReport.sha256,
                ).getOrElse { return@withContext Result.failure(it) }
                val updatedManifest = existing.manifest.copy(
                    version = newInspection.manifest.version,
                    description = newInspection.manifest.description.ifBlank { existing.manifest.description },
                    sha256 = newInspection.securityReport.sha256,
                    providers = existing.manifest.providers.map { p ->
                        if (p.id == installedNative.providerId) {
                            p.copy(sha256 = newInspection.securityReport.sha256)
                        } else {
                            p
                        }
                    },
                )
                return@withContext saveInstalledManifest(
                    validated = updatedManifest,
                    sourceUrl = effectiveSourceUrl,
                    overwriteCachedScripts = true,
                    forceNetwork = true,
                    replaceTargetAddonId = addonId,
                    preserveExisting = existing,
                )
            }
        }

        val (remoteManifest, resolvedSourceUrl) = fetchAndParseManifestFromUrl(
            rawUrl = effectiveSourceUrl,
            ecosystemHint = existing.manifest.ecosystem,
            forceNetwork = true,
        ).getOrElse { return@withContext Result.failure(it) }

        val isRepoSubset = existing.repositoryId.isNotBlank() &&
            linkedRepo != null &&
            effectiveSourceUrl == linkedRepo.url &&
            remoteManifest.isProviderRepo &&
            existing.manifest.providers.isNotEmpty() &&
            remoteManifest.providers.size > existing.manifest.providers.size

        if (linkedRepo != null && effectiveSourceUrl == linkedRepo.url && remoteManifest.isProviderRepo) {
            val now = System.currentTimeMillis()
            val refreshedRepo = linkedRepo.copy(
                name = AddonHubConfig.displayNameFor(remoteManifest),
                description = remoteManifest.description,
                logoUrl = remoteManifest.logoUrl,
                providers = remoteManifest.resolvedProviders,
                manifest = remoteManifest,
                lastFetchedAtMs = now,
            )
            saveRepositoryEntry(refreshedRepo)
        }

        val previousDisabledIds = existing.manifest.providers
            .filter { !it.isEnabled }
            .map { it.id }
            .toSet()
        val existingProviderIds = existing.manifest.providers.map { it.id }.toSet()

        val nextProviders = when {
            isRepoSubset -> {
                val matched = remoteManifest.providers.filter { it.id in existingProviderIds }
                val baseList = matched.ifEmpty { remoteManifest.providers }
                baseList.map { prov ->
                    val prevProv = existing.manifest.providers.firstOrNull { it.id == prov.id }
                    val cleanLang = existing.preferredLanguage.trim().lowercase(Locale.ROOT)
                    val mergedLangs = if (cleanLang.isNotEmpty() && prov.languages.none { it.equals(cleanLang, true) }) {
                        (listOf(cleanLang) + prov.languages).distinct()
                    } else {
                        prov.languages
                    }
                    prov.copy(
                        isEnabled = prevProv?.isEnabled ?: prov.isEnabled,
                        languages = mergedLangs,
                    )
                }
            }
            remoteManifest.providers.isNotEmpty() -> {
                remoteManifest.providers.map { prov ->
                    if (prov.id in previousDisabledIds) prov.copy(isEnabled = false) else prov
                }
            }
            else -> emptyList()
        }

        val mergedManifest = remoteManifest.copy(providers = nextProviders)

        // Purge all stale disk + memory script caches and health cooldowns before writing the new version.
        val scriptUrlsToInvalidate = buildSet {
            add(effectiveSourceUrl)
            add(resolvedSourceUrl)
            existing.manifest.providers.forEach { if (it.sourceUrl.isNotBlank()) add(it.sourceUrl) }
            existing.manifest.extractors.forEach { if (it.sourceUrl.isNotBlank()) add(it.sourceUrl) }
            mergedManifest.providers.forEach { if (it.sourceUrl.isNotBlank()) add(it.sourceUrl) }
            mergedManifest.extractors.forEach { if (it.sourceUrl.isNotBlank()) add(it.sourceUrl) }
        }
        scriptStore.invalidateRemoteScripts(scriptUrlsToInvalidate)
        scriptStore.clearRemoteScriptCache()
        scriptStore.deleteScriptsForAddon(addonId)
        if (mergedManifest.id != addonId) {
            scriptStore.deleteScriptsForAddon(mergedManifest.id)
        }

        val healthKeysToClear = buildSet {
            add(addonId)
            add(mergedManifest.id)
            existing.manifest.resolvedProviders.forEach { p ->
                add(p.id)
                add("$addonId:${p.id}")
            }
            mergedManifest.resolvedProviders.forEach { p ->
                add(p.id)
                add("${mergedManifest.id}:${p.id}")
            }
        }
        sourceHealthStore.clearKeys(healthKeysToClear)

        saveInstalledManifest(
            validated = mergedManifest,
            sourceUrl = resolvedSourceUrl,
            overwriteCachedScripts = true,
            forceNetwork = true,
            replaceTargetAddonId = addonId,
            preserveExisting = existing,
        )
    }

    suspend fun setAddonEnabled(addonId: String, enabled: Boolean) {
        nativeExtensionManager.setExecutionEnabled(addonId, enabled)
        context.addonsDataStore.edit { prefs ->
            val current = decodeAddons(prefs[Keys.INSTALLED_ADDONS_JSON].orEmpty())
            val updated = current.map { addon ->
                if (addon.manifest.id == addonId) addon.copy(isEnabled = enabled) else addon
            }
            prefs[Keys.INSTALLED_ADDONS_JSON] = encodeAddons(updated)
            if (!enabled && prefs[Keys.ACTIVE_CATALOG_ADDON_ID] == addonId) {
                prefs[Keys.ACTIVE_CATALOG_ADDON_ID] = updated
                    .firstOrNull { it.isEnabled && it.manifest.isDirectRestCatalog }
                    ?.manifest?.id.orEmpty()
            } else if (enabled) {
                val target = updated.firstOrNull { it.manifest.id == addonId }
                if (target != null && target.manifest.isDirectRestCatalog &&
                    prefs[Keys.ACTIVE_CATALOG_ADDON_ID].isNullOrBlank()
                ) {
                    prefs[Keys.ACTIVE_CATALOG_ADDON_ID] = addonId
                }
            }
            if (!enabled && prefs[Keys.ACTIVE_HOME_ADDON_ID] == addonId) {
                prefs[Keys.ACTIVE_HOME_ADDON_ID] = updated
                    .firstOrNull { it.isEnabled && it.manifest.isDirectRestCatalog }
                    ?.manifest?.id
                    ?: updated.firstOrNull { it.isEnabled }?.manifest?.id.orEmpty()
            } else if (enabled && prefs[Keys.ACTIVE_HOME_ADDON_ID].isNullOrBlank()) {
                prefs[Keys.ACTIVE_HOME_ADDON_ID] = addonId
            }
        }
    }

    suspend fun setProviderEnabled(addonId: String, providerId: String, enabled: Boolean) {
        if (enabled) {
            sourceHealthStore.clearKeys(listOf(providerId, "$addonId:$providerId"))
        }
        context.addonsDataStore.edit { prefs ->
            val current = decodeAddons(prefs[Keys.INSTALLED_ADDONS_JSON].orEmpty())
            val updated = current.map { addon ->
                if (addon.manifest.id != addonId) {
                    addon
                } else {
                    val baseProviders = addon.manifest.resolvedProviders
                    val nextProviders = baseProviders.map { prov ->
                        if (prov.id == providerId) prov.copy(isEnabled = enabled) else prov
                    }
                    addon.copy(
                        manifest = addon.manifest.copy(providers = nextProviders),
                    )
                }
            }
            prefs[Keys.INSTALLED_ADDONS_JSON] = encodeAddons(updated)
        }
    }

    fun recordProviderSuccess(addonId: String, providerId: String, latencyMs: Long = 1L) {
        val key = "$addonId:$providerId"
        sourceHealthStore.recordSuccess(key, latencyMs)
    }

    /**
     * Logs provider id, url, and status on every failure. After 5 consecutive failures,
     * persistently disables the provider so it must be re-enabled manually.
     */
    suspend fun recordProviderFailureAndAutoDisable(
        addonId: String,
        providerId: String,
        url: String,
        status: String,
        reason: ProviderFailureReason = ProviderFailureReason.NETWORK_ERROR,
    ): Boolean {
        val key = "$addonId:$providerId"
        appLogger.w(TAG, "Provider failure id=$key url=$url status=$status")
        val shouldDisable = sourceHealthStore.recordFailureWithThreshold(key, reason)
        if (shouldDisable) {
            appLogger.w(
                TAG,
                "Auto-disabling provider id=$key after ${SourceHealthStore.AUTO_DISABLE_FAILURE_THRESHOLD} consecutive failures (last url=$url status=$status). Re-enable manually in Addons.",
            )
            setProviderEnabled(addonId = addonId, providerId = providerId, enabled = false)
        }
        return shouldDisable
    }

    suspend fun setAllProvidersEnabled(addonId: String, enabled: Boolean) {
        context.addonsDataStore.edit { prefs ->
            val current = decodeAddons(prefs[Keys.INSTALLED_ADDONS_JSON].orEmpty())
            val updated = current.map { addon ->
                if (addon.manifest.id != addonId) {
                    addon
                } else {
                    val nextProviders = addon.manifest.resolvedProviders.map { prov ->
                        prov.copy(isEnabled = enabled)
                    }
                    addon.copy(
                        manifest = addon.manifest.copy(providers = nextProviders),
                    )
                }
            }
            prefs[Keys.INSTALLED_ADDONS_JSON] = encodeAddons(updated)
        }
    }

    suspend fun removeAddon(addonId: String) {
        val existing = getAddonById(addonId)
        if (existing != null) {
            val urls = buildList {
                existing.manifest.providers.forEach { if (it.sourceUrl.isNotBlank()) add(it.sourceUrl) }
                existing.manifest.extractors.forEach { if (it.sourceUrl.isNotBlank()) add(it.sourceUrl) }
            }
            scriptStore.invalidateRemoteScripts(urls)
            sourceHealthStore.clearKeys(
                buildSet {
                    add(addonId)
                    existing.manifest.resolvedProviders.forEach { p ->
                        add(p.id)
                        add("$addonId:${p.id}")
                    }
                },
            )
        }
        scriptStore.deleteScriptsForAddon(addonId)
        nativeExtensionManager.removeForAddon(addonId)
        context.addonsDataStore.edit { prefs ->
            val current = decodeAddons(prefs[Keys.INSTALLED_ADDONS_JSON].orEmpty())
            val updated = current.filterNot { it.manifest.id == addonId }
            prefs[Keys.INSTALLED_ADDONS_JSON] = encodeAddons(updated)
            if (prefs[Keys.ACTIVE_CATALOG_ADDON_ID] == addonId) {
                prefs[Keys.ACTIVE_CATALOG_ADDON_ID] = updated
                    .firstOrNull { it.isEnabled && it.manifest.isDirectRestCatalog }
                    ?.manifest?.id.orEmpty()
            }
            if (prefs[Keys.ACTIVE_HOME_ADDON_ID] == addonId) {
                prefs[Keys.ACTIVE_HOME_ADDON_ID] = updated
                    .firstOrNull { it.isEnabled && it.manifest.isDirectRestCatalog }
                    ?.manifest?.id
                    ?: updated.firstOrNull { it.isEnabled }?.manifest?.id.orEmpty()
            }
        }
        appLogger.i(TAG, "Removed addon '$addonId'")
    }

    private suspend fun upsertAddon(
        entry: InstalledAddon,
        replaceTargetAddonId: String? = null,
    ) {
        context.addonsDataStore.edit { prefs ->
            val current = decodeAddons(prefs[Keys.INSTALLED_ADDONS_JSON].orEmpty())
            val targetId = replaceTargetAddonId ?: entry.manifest.id
            val existingIdx = current.indexOfFirst { it.manifest.id == targetId }
                .takeIf { it >= 0 }
                ?: current.indexOfFirst { it.manifest.id == entry.manifest.id }
            val updated = if (existingIdx >= 0) {
                val previous = current[existingIdx]
                val nextEntry = entry.copy(
                    installedAtMs = previous.installedAtMs.takeIf { it > 0L } ?: entry.installedAtMs,
                    repositoryId = entry.repositoryId.ifBlank { previous.repositoryId },
                    preferredLanguage = entry.preferredLanguage.ifBlank { previous.preferredLanguage },
                    availableUpdateVersion = "",
                )
                current.toMutableList().apply {
                    this[existingIdx] = nextEntry
                    // Remove any duplicate if manifest ID changed during refresh
                    if (replaceTargetAddonId != null && entry.manifest.id != replaceTargetAddonId) {
                        for (i in indices.reversed()) {
                            if (i != existingIdx && this[i].manifest.id == entry.manifest.id) {
                                removeAt(i)
                            }
                        }
                    }
                }
            } else {
                current + entry
            }
            prefs[Keys.INSTALLED_ADDONS_JSON] = encodeAddons(updated)
            if (replaceTargetAddonId != null && entry.manifest.id != replaceTargetAddonId) {
                if (prefs[Keys.ACTIVE_CATALOG_ADDON_ID] == replaceTargetAddonId) {
                    prefs[Keys.ACTIVE_CATALOG_ADDON_ID] = entry.manifest.id
                }
                if (prefs[Keys.ACTIVE_HOME_ADDON_ID] == replaceTargetAddonId) {
                    prefs[Keys.ACTIVE_HOME_ADDON_ID] = entry.manifest.id
                }
            }
        }
    }

    suspend fun fetchRepositoryFromUrl(
        rawUrl: String,
        ecosystemHint: String = "",
        forceNetwork: Boolean = false,
    ): Result<SavedAddonRepository> = withContext(Dispatchers.IO) {
        val validUrl = AddonValidator.validateAddonEndpointUrl(rawUrl)
            ?: return@withContext Result.failure(
                IllegalArgumentException("Enter a valid HTTP, HTTPS, or stremio:// repository URL."),
            )

        val candidateUrls = buildList {
            add(validUrl)
            val withoutQuery = validUrl.substringBefore('?').trimEnd('/')
            val hasFileExt = withoutQuery.endsWith(".json", ignoreCase = true) ||
                withoutQuery.endsWith(".js", ignoreCase = true) ||
                withoutQuery.endsWith(".cs3", ignoreCase = true) ||
                withoutQuery.endsWith(".apk", ignoreCase = true)
            if (!hasFileExt) {
                add("$withoutQuery/manifest.json")
                add("$withoutQuery/repo.json")
                add("$withoutQuery/index.json")
                add("$withoutQuery/index.min.json")
            }
        }

        var lastError: Throwable? = null
        for (targetUrl in candidateUrls) {
            val bytes = fetchAddonPayload(targetUrl, forceNetwork = forceNetwork).getOrElse {
                lastError = it
                null
            } ?: continue
            if (bytes.size > AddonValidator.MAX_MANIFEST_BYTES && !isZipArchive(bytes)) {
                lastError = IllegalArgumentException("Repository manifest exceeds 8 MB limit.")
                continue
            }
            val rawText = if (isZipArchive(bytes)) {
                val cleanName = targetUrl.substringAfterLast('/').substringBefore('?')
                val isApk = cleanName.endsWith(".apk", ignoreCase = true)
                val eco = ecosystemHint.ifBlank { if (isApk) AddonEcosystem.OTHERS.key else AddonEcosystem.CLOUDSTREAM.key }
                extractCs3MetadataJson(bytes) ?: buildFallbackArchiveManifestJson(cleanName, eco, isApk)
            } else {
                bytes.toString(Charsets.UTF_8)
            }
            val parsed = parseAndSaveRepository(
                rawJson = rawText,
                sourceUrl = targetUrl,
                ecosystemHint = ecosystemHint,
                forceNetwork = forceNetwork,
            )
            if (parsed.isSuccess || targetUrl == candidateUrls.last()) {
                return@withContext parsed
            }
            lastError = parsed.exceptionOrNull()
        }

        Result.failure(lastError ?: IllegalStateException("Could not fetch repository from URL."))
    }

    suspend fun fetchRepositoryFromJson(
        rawJson: String,
        sourceUrl: String = "",
        ecosystemHint: String = "",
    ): Result<SavedAddonRepository> = withContext(Dispatchers.IO) {
        parseAndSaveRepository(
            rawJson = rawJson,
            sourceUrl = sourceUrl,
            ecosystemHint = ecosystemHint,
        )
    }

    suspend fun fetchRepositoryFromUri(
        uri: Uri,
        ecosystemHint: String = "",
    ): Result<SavedAddonRepository> = withContext(Dispatchers.IO) {
        val bytes = try {
            val maxRead = maxOf(MAX_CS3_ARCHIVE_BYTES, AddonValidator.MAX_MANIFEST_BYTES)
            context.contentResolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > maxRead) {
                        return@withContext Result.failure(IllegalArgumentException("File exceeds maximum allowed size."))
                    }
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            } ?: return@withContext Result.failure(IllegalArgumentException("Unable to open selected file."))
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (e: Exception) {
            return@withContext Result.failure(IllegalStateException("Could not read selected file."))
        }
        if (bytes.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Selected file is empty."))
        }
        val cleanName = uri.lastPathSegment.orEmpty().substringAfterLast('/')
        val isApk = cleanName.endsWith(".apk", ignoreCase = true)
        val rawText = if (isZipArchive(bytes)) {
            val eco = ecosystemHint.ifBlank { if (isApk) AddonEcosystem.OTHERS.key else AddonEcosystem.CLOUDSTREAM.key }
            extractCs3MetadataJson(bytes) ?: buildFallbackArchiveManifestJson(cleanName, eco, isApk)
        } else {
            if (bytes.size > AddonValidator.MAX_MANIFEST_BYTES) {
                return@withContext Result.failure(IllegalArgumentException("File exceeds 8 MB limit."))
            }
            bytes.toString(Charsets.UTF_8)
        }
        parseAndSaveRepository(
            rawJson = rawText,
            sourceUrl = "",
            ecosystemHint = ecosystemHint,
        )
    }

    private suspend fun parseAndSaveRepository(
        rawJson: String,
        sourceUrl: String,
        ecosystemHint: String,
        forceNetwork: Boolean = false,
    ): Result<SavedAddonRepository> {
        var validated = AddonManifestParser.parse(
            rawJson = rawJson,
            sourceUrl = sourceUrl,
            json = json,
            ecosystemHint = ecosystemHint,
        ).getOrElse { return Result.failure(it) }

        if (validated.pluginLists.isNotEmpty()) {
            val aggregated = mutableListOf<AddonProviderEntry>()
            aggregated.addAll(validated.providers)
            validated.pluginLists.take(MAX_PLUGIN_LISTS).forEach { listUrl ->
                val listBytes = fetchAddonPayload(
                    targetUrl = listUrl,
                    maxBytes = AddonValidator.MAX_MANIFEST_BYTES,
                    forceNetwork = forceNetwork,
                ).getOrNull() ?: return@forEach
                AddonManifestParser.parse(
                    rawJson = listBytes.toString(Charsets.UTF_8),
                    sourceUrl = listUrl,
                    json = json,
                    ecosystemHint = validated.ecosystem,
                ).getOrNull()?.let { parsedList ->
                    aggregated.addAll(parsedList.providers)
                }
            }
            if (aggregated.isNotEmpty()) {
                validated = validated.copy(
                    providers = aggregated.distinctBy { it.id.ifBlank { it.name.lowercase(Locale.ROOT) } },
                )
            }
        }

        val now = System.currentTimeMillis()
        val resolvedProviders = validated.resolvedProviders
        val repo = SavedAddonRepository(
            id = validated.id,
            name = AddonHubConfig.displayNameFor(validated),
            url = sourceUrl,
            ecosystem = validated.ecosystem,
            description = validated.description,
            logoUrl = validated.logoUrl,
            providers = resolvedProviders,
            manifest = validated,
            addedAtMs = now,
            lastFetchedAtMs = now,
        )

        saveRepositoryEntry(repo)
        appLogger.i(TAG, "Fetched repository '${repo.name}' (${resolvedProviders.size} providers)")
        return Result.success(repo)
    }

    private suspend fun saveRepositoryEntry(repo: SavedAddonRepository) {
        context.addonsDataStore.edit { prefs ->
            val current = decodeRepositories(prefs[Keys.SAVED_REPOSITORIES_JSON].orEmpty())
            val idx = current.indexOfFirst { it.id == repo.id || (repo.url.isNotBlank() && it.url == repo.url) }
            val updated = if (idx >= 0) {
                val prev = current[idx]
                current.toMutableList().apply {
                    this[idx] = repo.copy(addedAtMs = prev.addedAtMs.takeIf { it > 0L } ?: repo.addedAtMs)
                }
            } else {
                current + repo
            }
            prefs[Keys.SAVED_REPOSITORIES_JSON] = encodeRepositories(updated)
        }
    }

    suspend fun refreshRepository(repoId: String): Result<SavedAddonRepository> {
        val existing = repositories.first().firstOrNull { it.id == repoId }
            ?: return Result.failure(IllegalArgumentException("Repository not found."))
        if (existing.url.isBlank()) {
            return Result.failure(IllegalArgumentException("Locally imported repository has no remote URL."))
        }
        return fetchRepositoryFromUrl(existing.url, existing.ecosystem, forceNetwork = true)
    }

    suspend fun removeRepository(repoId: String) {
        context.addonsDataStore.edit { prefs ->
            val current = decodeRepositories(prefs[Keys.SAVED_REPOSITORIES_JSON].orEmpty())
            prefs[Keys.SAVED_REPOSITORIES_JSON] = encodeRepositories(current.filterNot { it.id == repoId })
        }
    }

    /**
     * Clears cached repository listings shown in the Addons Download tab while keeping
     * all installed addons intact.
     */
    suspend fun clearSavedRepositories() {
        context.addonsDataStore.edit { prefs ->
            prefs[Keys.SAVED_REPOSITORIES_JSON] = encodeRepositories(emptyList())
        }
    }

    suspend fun installSelectedProvidersFromRepository(
        repoId: String,
        selectedProviderIds: Set<String>,
        preferredLanguage: String = "",
    ): Result<InstalledAddon> = withContext(Dispatchers.IO) {
        if (selectedProviderIds.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Select at least one provider to install."))
        }
        val repo = repositories.first().firstOrNull { it.id == repoId }
            ?: return@withContext Result.failure(IllegalArgumentException("Repository not found."))
        val baseManifest = repo.manifest
            ?: return@withContext Result.failure(IllegalArgumentException("Repository manifest is missing."))

        val chosenProviders = repo.providers.filter { it.id in selectedProviderIds }
        if (chosenProviders.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("No matching providers found in repository."))
        }

        val cleanLang = preferredLanguage.trim().lowercase(Locale.ROOT)
        installProvidersIndividually(
            parentManifest = baseManifest,
            providers = chosenProviders,
            repoUrl = repo.url,
            repositoryId = repo.id,
            ecosystemHint = repo.ecosystem,
            preferredLanguage = cleanLang,
            overwriteCachedScripts = true,
            forceNetwork = true,
        )
    }

    suspend fun setAddonPreferredLanguage(addonId: String, language: String) {
        val cleanLang = language.trim().lowercase(Locale.ROOT)
        context.addonsDataStore.edit { prefs ->
            val current = decodeAddons(prefs[Keys.INSTALLED_ADDONS_JSON].orEmpty())
            val updated = current.map { addon ->
                if (addon.manifest.id == addonId) addon.copy(preferredLanguage = cleanLang) else addon
            }
            prefs[Keys.INSTALLED_ADDONS_JSON] = encodeAddons(updated)
        }
    }

    suspend fun reorderAddons(orderedIds: List<String>) {
        context.addonsDataStore.edit { prefs ->
            val current = decodeAddons(prefs[Keys.INSTALLED_ADDONS_JSON].orEmpty())
            val byId = current.associateBy { it.manifest.id }
            val reordered = buildList {
                orderedIds.forEach { id -> byId[id]?.let(::add) }
                current.forEach { addon ->
                    if (addon.manifest.id !in orderedIds) add(addon)
                }
            }
            prefs[Keys.INSTALLED_ADDONS_JSON] = encodeAddons(reordered)
        }
    }

    suspend fun moveAddon(addonId: String, direction: Int) {
        context.addonsDataStore.edit { prefs ->
            val current = decodeAddons(prefs[Keys.INSTALLED_ADDONS_JSON].orEmpty()).toMutableList()
            val idx = current.indexOfFirst { it.manifest.id == addonId }
            if (idx < 0) return@edit
            val targetIdx = (idx + direction).coerceIn(0, current.lastIndex)
            if (targetIdx == idx) return@edit
            val item = current.removeAt(idx)
            current.add(targetIdx, item)
            prefs[Keys.INSTALLED_ADDONS_JSON] = encodeAddons(current)
        }
    }

    suspend fun checkForAddonUpdates(): Result<Int> = withContext(Dispatchers.IO) {
        val current = addons.first()
        val repoMap = repositories.first().associateBy { it.id }
        var updatesFound = 0
        var remoteCount = 0
        var successCount = 0
        var lastError: Throwable? = null

        val updatedList = current.map { addon ->
            val effectiveUrl = addon.sourceUrl.ifBlank { repoMap[addon.repositoryId]?.url.orEmpty() }
            if (effectiveUrl.isBlank()) return@map addon
            remoteCount++
            val remoteRes = fetchAndParseManifestFromUrl(
                rawUrl = effectiveUrl,
                ecosystemHint = addon.manifest.ecosystem,
                forceNetwork = true,
            )
            val remoteManifest = remoteRes.getOrNull()?.first
            if (remoteManifest == null) {
                lastError = remoteRes.exceptionOrNull()
                return@map addon
            }
            successCount++
            val hasUpdate = isRemoteVersionUpdate(
                localVersion = addon.manifest.version,
                remoteVersion = remoteManifest.version,
            )
            if (hasUpdate) {
                updatesFound++
                addon.copy(availableUpdateVersion = remoteManifest.version)
            } else {
                addon.copy(availableUpdateVersion = "")
            }
        }
        context.addonsDataStore.edit { prefs ->
            prefs[Keys.INSTALLED_ADDONS_JSON] = encodeAddons(updatedList)
        }
        if (remoteCount > 0 && successCount == 0 && lastError != null) {
            Result.failure(lastError!!)
        } else {
            Result.success(updatesFound)
        }
    }

    suspend fun updateAllPendingAddons(): Result<Int> = withContext(Dispatchers.IO) {
        val repoMap = repositories.first().associateBy { it.id }
        var targets = addons.first().filter {
            (it.sourceUrl.isNotBlank() || !repoMap[it.repositoryId]?.url.isNullOrBlank()) &&
                it.availableUpdateVersion.isNotBlank()
        }
        if (targets.isEmpty()) {
            val checkRes = checkForAddonUpdates()
            if (checkRes.isFailure) {
                return@withContext Result.failure(
                    checkRes.exceptionOrNull() ?: IllegalStateException("Could not check addon updates."),
                )
            }
            targets = addons.first().filter {
                (it.sourceUrl.isNotBlank() || !repoMap[it.repositoryId]?.url.isNullOrBlank()) &&
                    it.availableUpdateVersion.isNotBlank()
            }
        }
        if (targets.isEmpty()) {
            return@withContext Result.success(0)
        }

        var updatedCount = 0
        var lastError: Throwable? = null
        targets.forEach { addon ->
            refreshAddon(addon.manifest.id)
                .onSuccess { updatedCount++ }
                .onFailure { lastError = it }
        }
        if (updatedCount == 0 && lastError != null) {
            Result.failure(lastError!!)
        } else {
            Result.success(updatedCount)
        }
    }

    suspend fun testAddon(
        addonId: String,
        mode: AddonTestMode = AddonTestMode.BASIC,
        query: String = "Chainsaw Man",
    ): AddonTestResult = withContext(Dispatchers.IO) {
        val addon = getAddonById(addonId)
            ?: return@withContext AddonTestResult(
                addonId = addonId,
                addonName = addonId,
                isSuccess = false,
                mode = mode,
                message = "Addon not found.",
            )
        val manifest = addon.manifest
        val displayName = AddonHubConfig.displayNameFor(manifest)
        val caps = buildList {
            if (manifest.isDirectRestCatalog || manifest.stremioCatalogs.isNotEmpty() || "catalog" in manifest.capabilities || manifest.endpoints.trendingPath.isNotBlank() || manifest.endpoints.homePath.isNotBlank()) add("Catalog")
            if (manifest.supportsStremioMeta || manifest.endpoints.detailPath.isNotBlank() || "meta" in manifest.capabilities) add("Metadata")
            if (manifest.supportsStreamResolution) add("Stream")
            if (manifest.supportsStremioSubtitles || "subtitles" in manifest.capabilities) add("Subtitles")
            if (manifest.endpoints.searchPath.isNotBlank() || manifest.stremioCatalogs.any { it.supportsSearch }) add("Search")
            if (manifest.isEmbedOnly) add("Embed")
        }.distinct()
        val providers = manifest.resolvedProviders
        val enabledCount = providers.count { it.isEnabled }
        val cleanQuery = query.trim().ifBlank { "Chainsaw Man" }

        val startNs = System.nanoTime()
        return@withContext try {
            when {
                manifest.isDirectRestCatalog -> testDirectRestAddon(
                    manifest = manifest,
                    displayName = displayName,
                    caps = caps,
                    enabledCount = enabledCount,
                    totalCount = providers.size,
                    mode = mode,
                    cleanQuery = cleanQuery,
                    startNs = startNs,
                )
                manifest.isStremioHttp -> testStremioAddon(
                    manifest = manifest,
                    displayName = displayName,
                    caps = caps,
                    enabledCount = enabledCount,
                    totalCount = providers.size,
                    mode = mode,
                    cleanQuery = cleanQuery,
                    startNs = startNs,
                )
                manifest.isIptvM3u -> testIptvM3uAddon(
                    addon = addon,
                    displayName = displayName,
                    caps = caps,
                    enabledCount = enabledCount,
                    totalCount = providers.size,
                    startNs = startNs,
                )
                manifest.isProviderRepo -> testProviderRepoAddon(
                    addon = addon,
                    displayName = displayName,
                    caps = caps,
                    enabledCount = enabledCount,
                    totalCount = providers.size,
                    mode = mode,
                    cleanQuery = cleanQuery,
                    startNs = startNs,
                )
                else -> testRestEmbedAddon(
                    addon = addon,
                    displayName = displayName,
                    caps = caps,
                    enabledCount = enabledCount,
                    totalCount = providers.size,
                    mode = mode,
                    cleanQuery = cleanQuery,
                    startNs = startNs,
                )
            }
        } catch (e: Exception) {
            val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            AddonTestResult(
                addonId = manifest.id,
                addonName = displayName,
                isSuccess = false,
                latencyMs = latencyMs,
                capabilities = caps,
                enabledProviders = enabledCount,
                totalProviders = providers.size,
                message = e.message ?: e.javaClass.simpleName,
                mode = mode,
            )
        }
    }

    private fun testDirectRestAddon(
        manifest: AddonManifest,
        displayName: String,
        caps: List<String>,
        enabledCount: Int,
        totalCount: Int,
        mode: AddonTestMode,
        cleanQuery: String,
        startNs: Long,
    ): AddonTestResult {
        val apiBase = manifest.baseUrl.trim().trimEnd('/')
        val homePath = manifest.endpoints.homePath.trim().ifBlank { "/wefeed-h5-bff/web/home" }
        val searchPath = manifest.endpoints.searchPath.trim().ifBlank { "/wefeed-h5-bff/web/subject/search" }
        val embedHost = AddonValidator.extractHost(manifest.endpoints.embedPageTemplate)
        val apiHost = AddonValidator.extractHost(apiBase)
        val cleanHosts = manifest.allowedEmbedHosts
            .map { it.trim().lowercase(Locale.ROOT).trimEnd('.') }
            .filter { it.isNotEmpty() }
            .distinct()
        val hostPool = cleanHosts
            .filter { it != embedHost && it != apiHost }
            .ifEmpty { cleanHosts.filter { it != embedHost } }
            .ifEmpty { listOfNotNull(apiHost) }

        val tzId = TimeZone.getDefault().id
        val userAgent = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
        var lastStatus: Int? = null
        var lastErr = "No reachable host"

        for (rawHost in hostPool.ifEmpty { listOf("") }) {
            val host = rawHost.removePrefix("https://").removePrefix("http://").trimEnd('/')
            val encHost = java.net.URLEncoder.encode(host, "UTF-8")
            val homeUrl = if (host.isNotBlank()) "$apiBase$homePath?host=$encHost" else "$apiBase$homePath"
            val reqBuilder = Request.Builder()
                .url(homeUrl)
                .header("User-Agent", userAgent)
                .header("X-Client-Info", """{"timezone":"$tzId"}""")
                .header("X-Request-Lang", "en")
                .header("Accept", "application/json")
                .get()
            if (host.isNotBlank()) {
                reqBuilder.header("Referer", "https://$host/")
                reqBuilder.header("Origin", "https://$host")
            }

            try {
                val (homeOk, homeCode, token) = httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    val xUser = resp.header("x-user")
                    val headerTok = if (!xUser.isNullOrBlank()) {
                        runCatching {
                            json.parseToJsonElement(xUser).jsonObject["token"]?.jsonPrimitive?.content.orEmpty()
                        }.getOrDefault("")
                    } else ""
                    val cookieTok = if (headerTok.isBlank()) {
                        resp.headers("set-cookie").firstNotNullOfOrNull { c ->
                            Regex("token=([^;]+)").find(c)?.groupValues?.getOrNull(1)
                        }.orEmpty()
                    } else ""
                    Triple(resp.isSuccessful, resp.code, headerTok.ifBlank { cookieTok })
                }
                lastStatus = homeCode
                if (!homeOk) {
                    lastErr = "Home returned HTTP $homeCode"
                    continue
                }
                if (mode == AddonTestMode.PING) {
                    val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                    return AddonTestResult(
                        addonId = manifest.id,
                        addonName = displayName,
                        isSuccess = true,
                        httpStatus = homeCode,
                        latencyMs = latencyMs,
                        capabilities = caps,
                        enabledProviders = enabledCount,
                        totalProviders = totalCount,
                        message = "Aperture API reachable (HTTP $homeCode) • ${latencyMs}ms",
                        mode = mode,
                    )
                }

                // BASIC / FULL: verify authenticated search endpoint via POST (matching MediaRepository.search)
                val searchUrl = if (host.isNotBlank()) "$apiBase$searchPath?host=$encHost" else "$apiBase$searchPath"
                val payload = """{"keyword":${kotlinx.serialization.json.JsonPrimitive(cleanQuery)},"page":1,"perPage":5}"""
                val searchReqBuilder = Request.Builder()
                    .url(searchUrl)
                    .header("User-Agent", userAgent)
                    .header("X-Client-Info", """{"timezone":"$tzId"}""")
                    .header("X-Request-Lang", "en")
                    .header("Accept", "application/json")
                    .header("Content-Type", "application/json")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                if (host.isNotBlank()) {
                    searchReqBuilder.header("Referer", "https://$host/")
                    searchReqBuilder.header("Origin", "https://$host")
                }
                if (token.isNotBlank()) {
                    searchReqBuilder.header("Authorization", "Bearer $token")
                }
                httpClient.newCall(searchReqBuilder.build()).execute().use { sResp ->
                    val sBody = sResp.body?.string().orEmpty()
                    val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                    val ok = sResp.isSuccessful && sBody.isNotBlank()
                    val msg = if (ok) {
                        if (mode == AddonTestMode.FULL) {
                            "Full query \"$cleanQuery\" passed (HTTP ${sResp.code}, ${sBody.length} B)"
                        } else {
                            "Aperture API & search working (HTTP ${sResp.code})"
                        }
                    } else {
                        "Search endpoint returned HTTP ${sResp.code}"
                    }
                    return AddonTestResult(
                        addonId = manifest.id,
                        addonName = displayName,
                        isSuccess = ok,
                        httpStatus = sResp.code,
                        latencyMs = latencyMs,
                        capabilities = caps,
                        enabledProviders = enabledCount,
                        totalProviders = totalCount,
                        message = "$msg • ${latencyMs}ms",
                        mode = mode,
                    )
                }
            } catch (e: Exception) {
                lastErr = e.message ?: e.javaClass.simpleName
            }
        }

        val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        return AddonTestResult(
            addonId = manifest.id,
            addonName = displayName,
            isSuccess = false,
            httpStatus = lastStatus,
            latencyMs = latencyMs,
            capabilities = caps,
            enabledProviders = enabledCount,
            totalProviders = totalCount,
            message = "$lastErr • ${latencyMs}ms",
            mode = mode,
        )
    }

    private fun testStremioAddon(
        manifest: AddonManifest,
        displayName: String,
        caps: List<String>,
        enabledCount: Int,
        totalCount: Int,
        mode: AddonTestMode,
        cleanQuery: String,
        startNs: Long,
    ): AddonTestResult {
        val base = manifest.baseUrl.trimEnd('/')
        val querySuffix = manifest.stremioQuerySuffix.takeIf { it.isNotBlank() }?.let { "?$it" }.orEmpty()
        val manifestUrl = "$base/manifest.json$querySuffix"
        val userAgent = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
        val req = Request.Builder()
            .url(manifestUrl)
            .header("Accept", "application/json, */*")
            .header("User-Agent", userAgent)
            .get()
            .build()
        return httpClient.newCall(req).execute().use { resp ->
            val manifestBody = resp.body?.string().orEmpty()
            var finalOk = resp.isSuccessful && manifestBody.isNotBlank()
            var finalStatus = resp.code
            var msg = when {
                finalOk && manifest.stremioConfigurationRequired ->
                    "Reachable (HTTP ${resp.code}), but addon requires configuration URL"
                finalOk -> "Stremio manifest reachable (HTTP ${resp.code})"
                else -> "Manifest returned HTTP ${resp.code}"
            }

            if (finalOk && mode != AddonTestMode.PING && !manifest.stremioConfigurationRequired && manifest.stremioCatalogs.isNotEmpty()) {
                val cat = manifest.stremioCatalogs.firstOrNull { mode == AddonTestMode.FULL && it.supportsSearch }
                    ?: manifest.stremioCatalogs.firstOrNull { !it.requiresSearch && (!it.requiresGenre || it.genres.isNotEmpty()) }
                    ?: manifest.stremioCatalogs.first()
                val rawCatUrl = StremioHttpClient.buildCatalogUrl(
                    baseUrl = base,
                    catalog = cat,
                    searchQuery = if (cat.requiresSearch || (mode == AddonTestMode.FULL && cat.supportsSearch)) cleanQuery else null,
                    genre = if (cat.requiresGenre) cat.genres.firstOrNull() else null,
                    querySuffix = manifest.stremioQuerySuffix,
                )
                val catReq = Request.Builder()
                    .url(rawCatUrl)
                    .header("Accept", "application/json, */*")
                    .header("User-Agent", userAgent)
                    .get()
                    .build()
                httpClient.newCall(catReq).execute().use { cResp ->
                    val cBody = cResp.body?.string().orEmpty()
                    finalStatus = cResp.code
                    finalOk = cResp.isSuccessful && cBody.isNotBlank()
                    msg = if (finalOk) {
                        if (mode == AddonTestMode.FULL) {
                            "Full catalog \"${cat.name}\" passed (HTTP ${cResp.code}, ${cBody.length} B)"
                        } else {
                            "Catalog \"${cat.name}\" reachable (HTTP ${cResp.code})"
                        }
                    } else {
                        "Catalog returned HTTP ${cResp.code}"
                    }
                }
            }
            val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            AddonTestResult(
                addonId = manifest.id,
                addonName = displayName,
                isSuccess = finalOk,
                httpStatus = finalStatus,
                latencyMs = latencyMs,
                capabilities = caps,
                enabledProviders = enabledCount,
                totalProviders = totalCount,
                message = "$msg • ${latencyMs}ms",
                mode = mode,
            )
        }
    }

    suspend fun readSavedProviderContent(addonId: String, providerId: String): String? =
        scriptStore.readScript(addonId, providerId)

    private suspend fun testIptvM3uAddon(
        addon: InstalledAddon,
        displayName: String,
        caps: List<String>,
        enabledCount: Int,
        totalCount: Int,
        startNs: Long,
    ): AddonTestResult {
        val manifest = addon.manifest
        val sourceUrl = addon.sourceUrl.ifBlank { manifest.websiteUrl }
        var status: Int? = null
        val playlistText = if (sourceUrl.isNotBlank() && AddonValidator.validateAddonEndpointUrl(sourceUrl) != null) {
            runCatching {
                val req = Request.Builder().url(sourceUrl).get().build()
                httpClient.newCall(req).execute().use { resp ->
                    status = resp.code
                    if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
                }
            }.getOrDefault("")
        } else {
            ""
        }
        val effectiveText = playlistText.ifBlank {
            val provId = manifest.resolvedProviders.firstOrNull()?.id.orEmpty()
            try {
                scriptStore.readScript(manifest.id, provId).orEmpty()
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Throwable) {
                ""
            }
        }
        val entries = M3uPlaylistParser.parseEntries(effectiveText, sourceUrl)
        val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        val ok = entries.isNotEmpty()
        return AddonTestResult(
            addonId = manifest.id,
            addonName = displayName,
            isSuccess = ok,
            httpStatus = status,
            latencyMs = latencyMs,
            capabilities = caps,
            enabledProviders = enabledCount,
            totalProviders = totalCount,
            message = if (ok) {
                "${entries.size} sports/live streams ready • ${latencyMs}ms"
            } else {
                "No valid streams found in playlist • ${latencyMs}ms"
            },
            mode = AddonTestMode.BASIC,
        )
    }

    private suspend fun testProviderRepoAddon(
        addon: InstalledAddon,
        displayName: String,
        caps: List<String>,
        enabledCount: Int,
        totalCount: Int,
        mode: AddonTestMode,
        cleanQuery: String = "Inception",
        startNs: Long,
    ): AddonTestResult {
        val manifest = addon.manifest
        val providers = manifest.resolvedProviders
        var finalOk = true
        var finalStatus: Int? = null
        val messages = mutableListOf<String>()

        if (addon.sourceUrl.isNotBlank() && AddonValidator.validateAddonEndpointUrl(addon.sourceUrl) != null) {
            val req = Request.Builder()
                .url(addon.sourceUrl)
                .header("Accept", "application/json, text/javascript, application/javascript, */*")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                finalStatus = resp.code
                finalOk = resp.isSuccessful
                messages.add(if (resp.isSuccessful) "Index reachable (HTTP ${resp.code})" else "Index returned HTTP ${resp.code}")
            }
        } else {
            messages.add("Local package ($enabledCount/$totalCount active)")
        }

        if (finalOk) {
            val nativeTarget = providers.firstOrNull {
                it.isEnabled && it.format.equals("cs3", true) &&
                    nativeExtensionManager.hasExecutableExtension(manifest.id, it.id)
            }
            if (nativeTarget != null) {
                val testRes = nativeExtensionManager.testExtension(
                    addonId = manifest.id,
                    providerId = nativeTarget.id,
                    isPingOnly = mode == AddonTestMode.PING,
                    isFull = mode == AddonTestMode.FULL,
                    query = cleanQuery,
                )
                testRes.onSuccess { msg ->
                    messages.add(msg)
                }.onFailure { err ->
                    finalOk = false
                    messages.add(err.message ?: "Native extension test failed")
                }
            } else if (mode != AddonTestMode.PING) {
            val targetJs = providers.firstOrNull {
                it.isEnabled && (it.format.equals("js", true) || it.scriptFormat in setOf("zangetsu", "nuvio", "sora", "seanime", "lnreader"))
            }
            if (targetJs != null) {
                val cached = scriptStore.readScript(manifest.id, targetJs.id)
                val scriptText = when {
                    targetJs.inlineScript.isNotBlank() -> targetJs.inlineScript
                    !cached.isNullOrBlank() -> cached
                    targetJs.sourceUrl.isNotBlank() && AddonValidator.validateAddonEndpointUrl(targetJs.sourceUrl) != null -> {
                        val sReq = Request.Builder()
                            .url(targetJs.sourceUrl)
                            .header("Accept", "application/javascript, text/javascript, text/plain, */*")
                            .get()
                            .build()
                        httpClient.newCall(sReq).execute().use { sResp ->
                            finalStatus = sResp.code
                            if (sResp.isSuccessful) sResp.body?.string().orEmpty() else {
                                finalOk = false
                                messages.add("${targetJs.name} script HTTP ${sResp.code}")
                                ""
                            }
                        }
                    }
                    else -> ""
                }
                if (scriptText.isNotBlank()) {
                    val detectedExports = listOf(
                        "getHome", "popular", "search", "searchResults", "getDetail",
                        "getEpisodes", "getVideoSources", "getStreams", "extractStreamUrl",
                        "findEpisodes", "findEpisodeServer", "popularNovels", "parseNovel", "parseChapter",
                    ).filter { fn -> scriptText.contains(fn, ignoreCase = false) }
                    if (mode == AddonTestMode.FULL) {
                        messages.add("${targetJs.name} exports: ${detectedExports.take(5).joinToString(", ").ifBlank { "none detected" }}")
                    } else {
                        messages.add("${targetJs.name} JS ready (${scriptText.length} B)")
                    }
                }
            } else {
                messages.add("$enabledCount/$totalCount descriptors ready")
            }
            }
        }

        val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        return AddonTestResult(
            addonId = manifest.id,
            addonName = displayName,
            isSuccess = finalOk,
            httpStatus = finalStatus,
            latencyMs = latencyMs,
            capabilities = caps,
            enabledProviders = enabledCount,
            totalProviders = totalCount,
            message = "${messages.joinToString(" • ")} • ${latencyMs}ms",
            mode = mode,
        )
    }

    private fun testRestEmbedAddon(
        addon: InstalledAddon,
        displayName: String,
        caps: List<String>,
        enabledCount: Int,
        totalCount: Int,
        mode: AddonTestMode,
        cleanQuery: String,
        startNs: Long,
    ): AddonTestResult {
        val manifest = addon.manifest
        val base = manifest.baseUrl.trimEnd('/')
        val ep = manifest.endpoints
        val functionalTemplate = listOf(
            ep.searchPath to mapOf("query" to cleanQuery, "q" to cleanQuery, "limit" to "5"),
            ep.trendingPath to emptyMap(),
            ep.popularPath to emptyMap(),
            ep.homePath to emptyMap(),
            ep.detailPath to mapOf("id" to "1", "anime" to "1"),
        ).firstOrNull { it.first.isNotBlank() }

        val probeCandidates = buildList {
            if (mode != AddonTestMode.PING && functionalTemplate != null) {
                val resolved = AddonValidator.resolveTemplate(functionalTemplate.first, functionalTemplate.second)
                val full = if (resolved.startsWith("http://", true) || resolved.startsWith("https://", true)) {
                    resolved
                } else {
                    "$base${if (resolved.startsWith("/")) resolved else "/$resolved"}"
                }
                add(AddonValidator.applySafetyParam(full, manifest.safetyParam, allowNsfwContent = false))
            }
            if (addon.sourceUrl.isNotBlank()) add(addon.sourceUrl)
            if (functionalTemplate != null) {
                val resolved = AddonValidator.resolveTemplate(functionalTemplate.first, functionalTemplate.second)
                val full = if (resolved.startsWith("http://", true) || resolved.startsWith("https://", true)) {
                    resolved
                } else {
                    "$base${if (resolved.startsWith("/")) resolved else "/$resolved"}"
                }
                add(AddonValidator.applySafetyParam(full, manifest.safetyParam, allowNsfwContent = false))
            }
            add(base)
        }.distinct().filter { AddonValidator.validateAddonEndpointUrl(it) != null }

        var lastStatus: Int? = null
        var lastErr = "No valid endpoint configured"
        for (url in probeCandidates) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json, text/html, */*")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    lastStatus = resp.code
                    if (resp.isSuccessful) {
                        val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                        val detailMsg = when {
                            mode == AddonTestMode.FULL && functionalTemplate != null ->
                                "Full query \"$cleanQuery\" passed (HTTP ${resp.code}, ${body.length} B)"
                            mode == AddonTestMode.BASIC && functionalTemplate != null ->
                                "Endpoint reachable (HTTP ${resp.code})"
                            else -> "Reachable (HTTP ${resp.code})"
                        }
                        return AddonTestResult(
                            addonId = manifest.id,
                            addonName = displayName,
                            isSuccess = true,
                            httpStatus = resp.code,
                            latencyMs = latencyMs,
                            capabilities = caps,
                            enabledProviders = enabledCount,
                            totalProviders = totalCount,
                            message = "$detailMsg • ${latencyMs}ms",
                            mode = mode,
                        )
                    } else {
                        lastErr = "Endpoint returned HTTP ${resp.code}"
                    }
                }
            } catch (e: Exception) {
                lastErr = e.message ?: e.javaClass.simpleName
            }
        }

        val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        return AddonTestResult(
            addonId = manifest.id,
            addonName = displayName,
            isSuccess = false,
            httpStatus = lastStatus,
            latencyMs = latencyMs,
            capabilities = caps,
            enabledProviders = enabledCount,
            totalProviders = totalCount,
            message = "$lastErr • ${latencyMs}ms",
            mode = mode,
        )
    }

    private fun buildFallbackArchiveManifestJson(
        fileName: String,
        ecosystem: String,
        isApk: Boolean,
    ): String {
        val baseTitle = fileName
            .substringBeforeLast('.')
            .replace('-', ' ')
            .replace('_', ' ')
            .trim()
            .ifBlank { if (isApk) "Extension APK" else "CloudStream Package" }
        val safeId = baseTitle
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9._-]+"), ".")
            .trim('.')
            .ifBlank { if (isApk) "apk.extension" else "cs3.extension" }
        val formatTag = if (isApk) "apk" else "cs3"
        return """{"id":"$safeId","name":"$baseTitle","version":"1.0.0","ecosystem":"$ecosystem","type":"PROVIDER_REPO","baseUrl":"https://addons.aperture.local","providers":[{"id":"$safeId","name":"$baseTitle","format":"$formatTag","types":["${if (isApk) "manga" else "movie"}"]}]}"""
    }

    private fun normalizeProviderEntryFormat(provider: AddonProviderEntry): AddonProviderEntry {
        if (!provider.format.equals("stremio", ignoreCase = true)) return provider
        val explicitlyStremio = provider.id.contains("stremio", ignoreCase = true) ||
            provider.name.contains("stremio", ignoreCase = true) ||
            provider.sourceUrl.contains("stremio", ignoreCase = true)
        if (explicitlyStremio) return provider
        return when {
            provider.streamPath.isNotBlank() ||
                AddonHubConfig.isAniPmAddon(provider.id, provider.name) ||
                AddonHubConfig.isMovieBoxAddon(provider.id, provider.name) ->
                provider.copy(format = "rest")
            AddonValidator.isStaticGitManifestHost(provider.sourceUrl) ->
                provider.copy(format = "json")
            else -> provider
        }
    }

    private fun decodeAddons(raw: String): List<InstalledAddon> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<InstalledAddon>>(raw).map { addon ->
                val providers = addon.manifest.providers
                if (providers.any { it.format.equals("stremio", ignoreCase = true) }) {
                    addon.copy(
                        manifest = addon.manifest.copy(
                            providers = providers.map(::normalizeProviderEntryFormat),
                        ),
                    )
                } else {
                    addon
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeAddons(list: List<InstalledAddon>): String =
        json.encodeToString(list)

    private fun decodeRepositories(raw: String): List<SavedAddonRepository> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<SavedAddonRepository>>(raw).map { repo ->
                val nextProviders = repo.providers.map(::normalizeProviderEntryFormat)
                val nextManifest = repo.manifest?.let { m ->
                    if (m.providers.any { it.format.equals("stremio", ignoreCase = true) }) {
                        m.copy(providers = m.providers.map(::normalizeProviderEntryFormat))
                    } else {
                        m
                    }
                }
                repo.copy(providers = nextProviders, manifest = nextManifest)
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeRepositories(list: List<SavedAddonRepository>): String =
        json.encodeToString(list)

    companion object {
        private const val TAG = "AddonRepository"
        private const val MAX_CS3_ARCHIVE_BYTES = 16 * 1024 * 1024 // 16 MB
        private const val MAX_PLUGIN_LISTS = 6
        private const val MAX_PREFETCH_SCRIPTS = 24
        private const val MAX_UPDATE_PREFETCH_SCRIPTS = 64
        private const val MAX_CONCURRENT_GROUP_INSTALLS = 6

        internal fun normalizeVersionToken(raw: String): String =
            raw.trim().removePrefix("v").removePrefix("V").trim()

        internal fun isRemoteVersionUpdate(localVersion: String, remoteVersion: String): Boolean {
            val remoteNorm = normalizeVersionToken(remoteVersion)
            if (remoteNorm.isEmpty()) return false
            val localNorm = normalizeVersionToken(localVersion)
            if (localNorm.isEmpty()) return true
            if (remoteNorm.equals(localNorm, ignoreCase = true)) return false

            val localCore = localNorm.substringBefore('-').substringBefore('+')
            val remoteCore = remoteNorm.substringBefore('-').substringBefore('+')
            val localParts = localCore.split('.').map { it.toIntOrNull() }
            val remoteParts = remoteCore.split('.').map { it.toIntOrNull() }
            if (localParts.all { it != null } && remoteParts.all { it != null }) {
                val maxLen = maxOf(localParts.size, remoteParts.size)
                for (i in 0 until maxLen) {
                    val l = localParts.getOrNull(i) ?: 0
                    val r = remoteParts.getOrNull(i) ?: 0
                    if (r != l) return r > l
                }
                return remoteNorm != localNorm
            }
            return true
        }

        internal fun isZipArchive(bytes: ByteArray): Boolean =
            bytes.size >= 4 &&
                bytes[0] == 0x50.toByte() &&
                bytes[1] == 0x4B.toByte()

        /**
         * Safely reads ONLY `manifest.json` or `plugin.json` from a CloudStream `.cs3` ZIP archive.
         * Never extracts or executes `classes.dex` or native binaries.
         */
        internal fun extractCs3MetadataJson(zipBytes: ByteArray): String? {
            if (!isZipArchive(zipBytes)) return null
            return runCatching {
                ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val name = entry.name.substringAfterLast('/').lowercase(Locale.ROOT)
                        if (!entry.isDirectory && (name == "manifest.json" || name == "plugin.json")) {
                            val out = ByteArrayOutputStream()
                            val buf = ByteArray(2048)
                            var total = 0
                            while (true) {
                                val read = zis.read(buf)
                                if (read <= 0) break
                                total += read
                                if (total > 64 * 1024) break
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
        }
    }
}
