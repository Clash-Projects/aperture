package com.aperture.app.data.addon

import com.aperture.app.data.network.TrackerBlocker
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.InetAddress
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

@Serializable
data class AddonSafetyParam(
    val query: String = "adult",
    val safeValue: String = "0",
)

@Serializable
data class AddonEndpoints(
    val searchPath: String = "",
    val detailPath: String = "",
    val lookupPath: String = "",
    val homePath: String = "",
    val trendingPath: String = "",
    val popularPath: String = "",
    val latestPath: String = "",
    val embedSdkUrl: String = "",
    val embedPageTemplate: String = "",
)

@Serializable
data class StremioCatalogEntry(
    val type: String = "movie",
    val id: String = "",
    val name: String = "",
    val supportsSearch: Boolean = false,
)

@Serializable
data class AddonManifest(
    val id: String,
    val name: String,
    val version: String = "1.0.0",
    val description: String = "",
    val type: String = TYPE_REST_EMBED,
    val baseUrl: String,
    val websiteUrl: String = "",
    val capabilities: List<String> = emptyList(),
    val safetyParam: AddonSafetyParam? = null,
    val endpoints: AddonEndpoints = AddonEndpoints(),
    val allowedEmbedHosts: List<String> = emptyList(),
    val supportsDirectDownload: Boolean = false,
    val stremioResources: List<String> = emptyList(),
    val stremioTypes: List<String> = emptyList(),
    val stremioCatalogs: List<StremioCatalogEntry> = emptyList(),
    val stremioIdPrefixes: List<String> = emptyList(),
    val logoUrl: String = "",
) {
    val isEmbedOnly: Boolean
        get() = type.equals(TYPE_REST_EMBED, ignoreCase = true) ||
            (!isStremioHttp && !supportsDirectDownload)

    val isDirectRestCatalog: Boolean
        get() = type.equals(TYPE_REST_DIRECT, ignoreCase = true) && endpoints.searchPath.isNotBlank()

    val isStremioHttp: Boolean
        get() = type.equals(TYPE_STREMIO_HTTP, ignoreCase = true)

    val supportsStremioStream: Boolean
        get() = isStremioHttp && (
            stremioResources.any { it.equals("stream", ignoreCase = true) } ||
                (stremioResources.isEmpty() && stremioCatalogs.isEmpty())
            )

    val supportsStremioMeta: Boolean
        get() = isStremioHttp && stremioResources.any { it.equals("meta", ignoreCase = true) }

    val supportsStremioSubtitles: Boolean
        get() = isStremioHttp && stremioResources.any { it.equals("subtitles", ignoreCase = true) }

    companion object {
        const val TYPE_REST_EMBED = "REST_EMBED"
        const val TYPE_REST_DIRECT = "REST_DIRECT"
        const val TYPE_STREMIO_HTTP = "STREMIO_HTTP"
    }
}

data class FeaturedAddon(
    val id: String,
    val name: String,
    val description: String,
    val manifestUrl: String,
    val typeBadge: String,
    val isMovieBox: Boolean,
)

object AddonHubConfig {
    const val ANIPM_ADDON_ID = "pm.ani.official"
    const val ANIPM_ADDON_NAME = "Ani.pm"
    const val ANIPM_MANIFEST_URL =
        "https://raw.githubusercontent.com/Ayush9942/Aperture-addons-/main/addons/anipm/manifest.json"
    const val MOVIEBOX_ADDON_ID = "ph.moviebox.aperture"
    const val MOVIEBOX_DISPLAY_NAME = "MovieBox Aperture"
    const val MOVIEBOX_MANIFEST_URL =
        "https://raw.githubusercontent.com/Ayush9942/Aperture-addons-/main/addons/moviebox/manifest.json"
    const val ADDONS_REPO_URL = "https://ayush9942.github.io/Aperture-addons-/"

    val featuredAddons: List<FeaturedAddon> = listOf(
        FeaturedAddon(
            id = MOVIEBOX_ADDON_ID,
            name = MOVIEBOX_DISPLAY_NAME,
            description = "Movies, TV shows, anime & direct downloads",
            manifestUrl = MOVIEBOX_MANIFEST_URL,
            typeBadge = "Catalog",
            isMovieBox = true,
        ),
        FeaturedAddon(
            id = ANIPM_ADDON_ID,
            name = ANIPM_ADDON_NAME,
            description = "Anime catalog with AniList UI & playback",
            manifestUrl = ANIPM_MANIFEST_URL,
            typeBadge = "Anime",
            isMovieBox = false,
        ),
    )

    fun isAniPmAddon(id: String, name: String): Boolean =
        id == ANIPM_ADDON_ID ||
            id.contains("anipm", ignoreCase = true) ||
            name.contains("ani.pm", ignoreCase = true)

    fun isMovieBoxAddon(id: String, name: String): Boolean =
        id == MOVIEBOX_ADDON_ID ||
            id.contains("moviebox", ignoreCase = true) ||
            name.contains("moviebox", ignoreCase = true)

    fun displayNameFor(manifest: AddonManifest): String =
        if (isMovieBoxAddon(manifest.id, manifest.name)) MOVIEBOX_DISPLAY_NAME else manifest.name
}

@Serializable
data class InstalledAddon(
    val manifest: AddonManifest,
    val sourceUrl: String = "",
    val isEnabled: Boolean = true,
    val installedAtMs: Long = 0L,
    val lastRefreshedAtMs: Long = 0L,
)

/**
 * Strict validator and URL builder for declarative JSON addons.
 * Rejects non-HTTPS URLs, private/loopback/metadata addresses, tracker domains,
 * oversized payloads, and invalid manifest identifiers.
 */
object AddonValidator {

    const val MAX_MANIFEST_BYTES = 64 * 1024 // 64 KB
    private val ID_REGEX = Regex("^[a-zA-Z0-9][a-zA-Z0-9._-]{2,79}\$")
    private val ALLOWED_TYPES = setOf(
        AddonManifest.TYPE_REST_EMBED,
        AddonManifest.TYPE_REST_DIRECT,
        AddonManifest.TYPE_STREMIO_HTTP,
    )
    private val SAFE_QUERY_KEY_REGEX = Regex("^[a-zA-Z0-9_-]{1,32}\$")
    private val SAFE_QUERY_VALUE_REGEX = Regex("^[a-zA-Z0-9._-]{1,32}\$")

    fun normalizeManifestInputUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        return if (trimmed.startsWith("stremio://", ignoreCase = true)) {
            "https://${trimmed.substring("stremio://".length)}"
        } else {
            trimmed
        }
    }

    fun validateHttpsPublicUrl(rawUrl: String): String? {
        val trimmed = normalizeManifestInputUrl(rawUrl)
        if (trimmed.isEmpty() || trimmed.length > 1024) return null
        val parsed = trimmed.toHttpUrlOrNull() ?: return null
        if (!parsed.isHttps) return null

        val host = parsed.host.lowercase(Locale.ROOT).trimEnd('.')
        if (host.isEmpty() || isPrivateOrLocalHost(host)) return null
        if (TrackerBlocker.isBlocked(parsed)) return null

        return parsed.toString()
    }

    fun validateManifest(manifest: AddonManifest): Result<AddonManifest> {
        val cleanId = manifest.id.trim()
        if (!ID_REGEX.matches(cleanId)) {
            return Result.failure(IllegalArgumentException("Invalid addon ID. Use 3–80 letters, digits, '.', '_', or '-'."))
        }

        val cleanName = manifest.name.trim()
        if (cleanName.isEmpty() || cleanName.length > 80) {
            return Result.failure(IllegalArgumentException("Addon name must be between 1 and 80 characters."))
        }

        val normalizedType = manifest.type.trim().uppercase(Locale.ROOT)
        if (normalizedType !in ALLOWED_TYPES) {
            return Result.failure(IllegalArgumentException("Unsupported addon type: ${manifest.type}."))
        }

        val validBaseUrl = validateHttpsPublicUrl(manifest.baseUrl)?.trimEnd('/')
            ?: return Result.failure(IllegalArgumentException("Addon baseUrl must be a public HTTPS URL (no trackers or local IPs)."))

        val rawWebsiteUrl = manifest.websiteUrl.trim()
        val validWebsiteUrl = if (rawWebsiteUrl.isNotEmpty()) {
            validateHttpsPublicUrl(rawWebsiteUrl)
                ?: return Result.failure(IllegalArgumentException("Addon websiteUrl must be a public HTTPS URL."))
        } else {
            ""
        }

        val sdkUrl = manifest.endpoints.embedSdkUrl.trim()
        val validSdkUrl = if (sdkUrl.isNotEmpty()) {
            validateHttpsPublicUrl(sdkUrl)
                ?: return Result.failure(IllegalArgumentException("embedSdkUrl must be a public HTTPS URL."))
        } else {
            ""
        }

        val pageTemplate = manifest.endpoints.embedPageTemplate.trim()
        if (pageTemplate.isNotEmpty()) {
            val probeUrl = pageTemplate
                .replace("{id}", "1")
                .replace("{subjectId}", "1")
                .replace("{detailPath}", "sample")
                .replace("{anime}", "1")
                .replace("{episode}", "1")
                .replace("{season}", "1")
                .replace("{lang}", "sub")
            if (validateHttpsPublicUrl(probeUrl) == null) {
                return Result.failure(IllegalArgumentException("embedPageTemplate must resolve to a public HTTPS URL."))
            }
        }

        val sanitizedHosts = manifest.allowedEmbedHosts
            .map { it.trim().lowercase(Locale.ROOT).trimEnd('.') }
            .filter { it.isNotEmpty() && !isPrivateOrLocalHost(it) && !TrackerBlocker.isBlockedHost(it) }
            .distinct()

        // Ensure base host (and website/SDK hosts if provided) are included in allowed embed hosts when absent
        val derivedHosts = buildSet {
            addAll(sanitizedHosts)
            validBaseUrl.toHttpUrlOrNull()?.host?.lowercase(Locale.ROOT)?.let(::add)
            if (validWebsiteUrl.isNotEmpty()) {
                validWebsiteUrl.toHttpUrlOrNull()?.host?.lowercase(Locale.ROOT)?.let(::add)
            }
            if (validSdkUrl.isNotEmpty()) {
                validSdkUrl.toHttpUrlOrNull()?.host?.lowercase(Locale.ROOT)?.let(::add)
            }
        }.filter { !isPrivateOrLocalHost(it) && !TrackerBlocker.isBlockedHost(it) }

        val cleanSafety = manifest.safetyParam?.let { sp ->
            val key = sp.query.trim()
            val value = sp.safeValue.trim()
            if (SAFE_QUERY_KEY_REGEX.matches(key) && SAFE_QUERY_VALUE_REGEX.matches(value)) {
                AddonSafetyParam(query = key, safeValue = value)
            } else {
                null
            }
        }

        val validLogoUrl = manifest.logoUrl.trim().takeIf { it.isNotEmpty() }?.let { rawLogo ->
            validateHttpsPublicUrl(rawLogo).orEmpty()
        }.orEmpty()

        val cleanStremioCatalogs = manifest.stremioCatalogs
            .mapNotNull { cat ->
                val catId = cat.id.trim()
                val catType = cat.type.trim().lowercase(Locale.ROOT).ifBlank { "movie" }
                if (catId.isEmpty()) null
                else StremioCatalogEntry(
                    type = catType,
                    id = catId,
                    name = cat.name.trim().ifBlank { "$catType ($catId)" },
                    supportsSearch = cat.supportsSearch,
                )
            }
            .distinctBy { "${it.type}:${it.id}" }

        return Result.success(
            manifest.copy(
                id = cleanId,
                name = cleanName,
                version = manifest.version.trim().ifBlank { "1.0.0" }.take(32),
                description = manifest.description.trim().take(240),
                type = normalizedType,
                baseUrl = validBaseUrl,
                websiteUrl = validWebsiteUrl,
                capabilities = manifest.capabilities.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }.distinct(),
                safetyParam = cleanSafety,
                endpoints = manifest.endpoints.copy(
                    searchPath = manifest.endpoints.searchPath.trim(),
                    detailPath = manifest.endpoints.detailPath.trim(),
                    lookupPath = manifest.endpoints.lookupPath.trim(),
                    homePath = manifest.endpoints.homePath.trim(),
                    trendingPath = manifest.endpoints.trendingPath.trim(),
                    popularPath = manifest.endpoints.popularPath.trim(),
                    latestPath = manifest.endpoints.latestPath.trim(),
                    embedSdkUrl = validSdkUrl,
                    embedPageTemplate = pageTemplate,
                ),
                allowedEmbedHosts = derivedHosts,
                stremioResources = manifest.stremioResources
                    .map { it.trim().lowercase(Locale.ROOT) }
                    .filter { it.isNotEmpty() }
                    .distinct(),
                stremioTypes = manifest.stremioTypes
                    .map { it.trim().lowercase(Locale.ROOT) }
                    .filter { it.isNotEmpty() }
                    .distinct(),
                stremioCatalogs = cleanStremioCatalogs,
                stremioIdPrefixes = manifest.stremioIdPrefixes
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct(),
                logoUrl = validLogoUrl,
            ),
        )
    }

    fun isHostAllowedForEmbed(urlString: String, allowedHosts: List<String>): Boolean {
        val parsed = urlString.trim().toHttpUrlOrNull() ?: return false
        if (!parsed.isHttps) return false
        val host = parsed.host.lowercase(Locale.ROOT).trimEnd('.')
        if (isPrivateOrLocalHost(host) || TrackerBlocker.isBlocked(parsed)) return false
        if (allowedHosts.isEmpty()) return false
        return allowedHosts.any { rawAllowed ->
            val allowed = rawAllowed.lowercase(Locale.ROOT).trimEnd('.')
            host == allowed || host.endsWith(".$allowed")
        }
    }

    fun applySafetyParam(
        url: String,
        safetyParam: AddonSafetyParam?,
        allowNsfwContent: Boolean,
    ): String {
        if (allowNsfwContent || safetyParam == null) return url
        val parsed = url.toHttpUrlOrNull() ?: return url
        if (parsed.queryParameter(safetyParam.query) != null) return url
        return parsed.newBuilder()
            .addQueryParameter(safetyParam.query, safetyParam.safeValue)
            .build()
            .toString()
    }

    fun extractHost(rawUrl: String): String? {
        val parsed = rawUrl.trim().toHttpUrlOrNull() ?: return null
        return parsed.host.lowercase(Locale.ROOT).trimEnd('.').takeIf { it.isNotEmpty() }
    }

    fun extractOrigin(rawUrl: String): String? {
        val parsed = rawUrl.trim()
            .replace("{id}", "1")
            .replace("{subjectId}", "1")
            .replace("{detailPath}", "sample")
            .replace("{anime}", "1")
            .replace("{episode}", "1")
            .replace("{season}", "1")
            .replace("{lang}", "en")
            .toHttpUrlOrNull() ?: return null
        if (!parsed.isHttps) return null
        val host = parsed.host.lowercase(Locale.ROOT).trimEnd('.')
        if (host.isEmpty() || isPrivateOrLocalHost(host) || TrackerBlocker.isBlocked(parsed)) return null
        val defaultPort = parsed.port == 443
        return if (defaultPort) "https://$host" else "https://$host:${parsed.port}"
    }

    fun resolveTemplate(template: String, params: Map<String, String>): String {
        var resolved = template
        params.forEach { (key, value) ->
            val encoded = URLEncoder.encode(value, StandardCharsets.UTF_8.name())
            resolved = resolved.replace("{$key}", encoded)
        }
        return resolved
    }

    internal fun isPrivateOrLocalHost(rawHost: String): Boolean {
        val host = rawHost.lowercase(Locale.ROOT).trim('[', ']', '.')
        if (host.isEmpty()) return true
        if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) return true

        // Fast literal IPv4 checks (avoids DNS calls on JVM/Android)
        val ipv4Parts = host.split('.')
        if (ipv4Parts.size == 4 && ipv4Parts.all { it.toIntOrNull() in 0..255 }) {
            val a = ipv4Parts[0].toInt()
            val b = ipv4Parts[1].toInt()
            return a == 0 ||
                a == 10 ||
                a == 127 ||
                (a == 169 && b == 254) ||
                (a == 172 && b in 16..31) ||
                (a == 192 && b == 168) ||
                (a == 100 && b in 64..127)
        }

        // Literal IPv6 checks
        if (host.contains(':')) {
            return runCatching {
                val addr = InetAddress.getByName(host)
                addr.isAnyLocalAddress ||
                    addr.isLoopbackAddress ||
                    addr.isLinkLocalAddress ||
                    addr.isSiteLocalAddress
            }.getOrDefault(true)
        }

        return false
    }
}
