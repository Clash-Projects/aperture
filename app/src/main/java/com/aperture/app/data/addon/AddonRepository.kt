package com.aperture.app.data.addon

import android.content.Context
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aperture.app.data.logging.AppLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private val Context.addonsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "aperture_addons",
)

/**
 * Manages user-installed declarative JSON addons (e.g., Ani.pm official REST+Embed manifest).
 *
 * Stored in an isolated DataStore (`aperture_addons`) so existing Room v4 tables
 * require no migration. Never loads executable code.
 */
@Singleton
class AddonRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    baseOkHttpClient: OkHttpClient,
    private val json: Json,
    private val appLogger: AppLogger,
) {
    private object Keys {
        val INSTALLED_ADDONS_JSON = stringPreferencesKey("installed_addons_json")
        val ACTIVE_CATALOG_ADDON_ID = stringPreferencesKey("active_catalog_addon_id")
        val ACTIVE_HOME_ADDON_ID = stringPreferencesKey("active_home_addon_id")
    }

    private val httpClient: OkHttpClient = baseOkHttpClient.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    val addons: Flow<List<InstalledAddon>> = context.addonsDataStore.data.map { prefs ->
        decodeAddons(prefs[Keys.INSTALLED_ADDONS_JSON].orEmpty())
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
        return enabledDirect.firstOrNull { it.manifest.id == preferredId }
            ?: enabledDirect.first()
    }

    suspend fun getEnabledAddons(): List<InstalledAddon> =
        addons.first().filter { it.isEnabled }

    suspend fun getAddonById(id: String): InstalledAddon? =
        addons.first().firstOrNull { it.manifest.id == id }

    suspend fun installFromUrl(
        rawUrl: String,
        ecosystemHint: String = "",
    ): Result<InstalledAddon> = withContext(Dispatchers.IO) {
        val validUrl = AddonValidator.validateHttpsPublicUrl(rawUrl)
            ?: return@withContext Result.failure(
                IllegalArgumentException("Enter a valid public HTTPS or stremio:// manifest URL (no trackers or local IPs)."),
            )

        val candidateUrls = buildList {
            add(validUrl)
            val withoutQuery = validUrl.substringBefore('?').trimEnd('/')
            if (!withoutQuery.endsWith(".json", ignoreCase = true)) {
                add("$withoutQuery/manifest.json")
            }
        }

        var lastError: Throwable? = null
        for (targetUrl in candidateUrls) {
            val fetchRes = fetchManifestString(targetUrl)
            val rawJson = fetchRes.getOrNull()
            if (rawJson == null) {
                lastError = fetchRes.exceptionOrNull()
            } else {
                val parsed = installFromJson(
                    rawJson = rawJson,
                    sourceUrl = targetUrl,
                    ecosystemHint = ecosystemHint,
                )
                if (parsed.isSuccess || targetUrl == candidateUrls.last()) {
                    return@withContext parsed
                }
                lastError = parsed.exceptionOrNull()
            }
        }

        Result.failure(
            lastError ?: IllegalStateException("Could not fetch addon manifest from URL."),
        )
    }

    private fun fetchManifestString(targetUrl: String): Result<String> {
        val request = Request.Builder()
            .url(targetUrl)
            .header("Accept", "application/json")
            .get()
            .build()

        return try {
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return Result.failure(
                        IllegalStateException("Could not fetch addon manifest (HTTP ${resp.code})."),
                    )
                }
                val declaredLen = resp.body?.contentLength() ?: -1L
                if (declaredLen > AddonValidator.MAX_MANIFEST_BYTES) {
                    return Result.failure(
                        IllegalArgumentException("Addon manifest exceeds 64 KB limit."),
                    )
                }
                val body = resp.body
                val bytes = if (body == null) {
                    ByteArray(0)
                } else {
                    val maxRead = AddonValidator.MAX_MANIFEST_BYTES + 1
                    body.source().use { src ->
                        src.request(maxRead.toLong())
                        val size = minOf(src.buffer.size, maxRead.toLong()).toInt()
                        src.buffer.readByteArray(size.toLong())
                    }
                }
                if (bytes.isEmpty() || bytes.size > AddonValidator.MAX_MANIFEST_BYTES) {
                    return Result.failure(
                        IllegalArgumentException("Addon manifest must be between 1 byte and 64 KB."),
                    )
                }
                Result.success(bytes.toString(Charsets.UTF_8))
            }
        } catch (e: Exception) {
            appLogger.w(TAG, "Failed fetching addon manifest: ${e.javaClass.simpleName}")
            Result.failure(
                IllegalStateException(e.message ?: "Network error while fetching addon manifest."),
            )
        }
    }

    suspend fun installFromUri(
        uri: Uri,
        ecosystemHint: String = "",
    ): Result<InstalledAddon> = withContext(Dispatchers.IO) {
        val bytes = try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val buffer = java.io.ByteArrayOutputStream()
                val chunk = ByteArray(4096)
                var total = 0
                while (true) {
                    val read = input.read(chunk)
                    if (read <= 0) break
                    total += read
                    if (total > AddonValidator.MAX_MANIFEST_BYTES) {
                        return@withContext Result.failure(
                            IllegalArgumentException("Addon manifest file exceeds 64 KB limit."),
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

        val rawText = bytes.toString(Charsets.UTF_8)
        val trimmedStart = rawText.trimStart()
        if (!trimmedStart.startsWith("{") && !trimmedStart.startsWith("[")) {
            return@withContext Result.failure(
                IllegalArgumentException(
                    "Unsupported file. Script/binary plugins (.js / .cs3 / .apk) are not supported—upload a .json manifest for Stremio, Nuvio, CloudStream, Zangetsu, or Aperture.",
                ),
            )
        }

        installFromJson(rawJson = rawText, sourceUrl = "", ecosystemHint = ecosystemHint)
    }

    suspend fun installFromJson(
        rawJson: String,
        sourceUrl: String = "",
        ecosystemHint: String = "",
    ): Result<InstalledAddon> = withContext(Dispatchers.IO) {
        val validated = AddonManifestParser.parse(
            rawJson = rawJson,
            sourceUrl = sourceUrl,
            json = json,
            ecosystemHint = ecosystemHint,
        ).getOrElse { err ->
            return@withContext Result.failure(err)
        }

        val now = System.currentTimeMillis()
        val entry = InstalledAddon(
            manifest = validated,
            sourceUrl = sourceUrl,
            isEnabled = true,
            installedAtMs = now,
            lastRefreshedAtMs = now,
        )

        upsertAddon(entry)
        appLogger.i(TAG, "Installed addon '${validated.id}' v${validated.version} (${validated.resolvedEcosystem.displayName} / ${validated.type})")
        Result.success(entry)
    }

    suspend fun refreshAddon(addonId: String): Result<InstalledAddon> {
        val existing = getAddonById(addonId)
            ?: return Result.failure(IllegalArgumentException("Addon not found."))
        if (existing.sourceUrl.isBlank()) {
            return Result.failure(IllegalArgumentException("This addon was imported locally and has no remote URL to refresh."))
        }
        return installFromUrl(
            rawUrl = existing.sourceUrl,
            ecosystemHint = existing.manifest.ecosystem,
        ).map { updated ->
            val merged = updated.copy(
                isEnabled = existing.isEnabled,
                installedAtMs = existing.installedAtMs,
            )
            upsertAddon(merged)
            merged
        }
    }

    suspend fun setAddonEnabled(addonId: String, enabled: Boolean) {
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

    suspend fun removeAddon(addonId: String) {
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

    private suspend fun upsertAddon(entry: InstalledAddon) {
        context.addonsDataStore.edit { prefs ->
            val current = decodeAddons(prefs[Keys.INSTALLED_ADDONS_JSON].orEmpty())
            val existingIdx = current.indexOfFirst { it.manifest.id == entry.manifest.id }
            val updated = if (existingIdx >= 0) {
                val previous = current[existingIdx]
                current.toMutableList().apply {
                    this[existingIdx] = entry.copy(
                        installedAtMs = previous.installedAtMs.takeIf { it > 0L } ?: entry.installedAtMs,
                    )
                }
            } else {
                current + entry
            }
            prefs[Keys.INSTALLED_ADDONS_JSON] = encodeAddons(updated)
        }
    }

    private fun decodeAddons(raw: String): List<InstalledAddon> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<InstalledAddon>>(raw)
        }.getOrDefault(emptyList())
    }

    private fun encodeAddons(list: List<InstalledAddon>): String =
        json.encodeToString(list)

    private companion object {
        const val TAG = "AddonRepository"
    }
}
