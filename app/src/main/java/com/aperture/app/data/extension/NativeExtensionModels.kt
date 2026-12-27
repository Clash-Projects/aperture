package com.aperture.app.data.extension

import kotlinx.serialization.Serializable

/**
 * Supported native extension ecosystems. Add new enum entries and register a
 * matching [NativeExtensionBackend] in [NativeExtensionManager] to expand
 * Aperture's runtime without modifying existing callers.
 */
enum class NativeExtensionEcosystem(
    val key: String,
    val displayName: String,
    val fileExtensions: Set<String>,
) {
    CLOUDSTREAM(
        key = "cloudstream",
        displayName = "CloudStream",
        fileExtensions = setOf("cs3"),
    ),
    ;

    companion object {
        fun fromKey(raw: String?): NativeExtensionEcosystem? {
            val clean = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.key == clean }
        }
    }
}

/**
 * Transparent trust classification displayed before and after installing a native extension.
 */
enum class NativeExtensionTrustLevel(val label: String, val badgeText: String) {
    HTTPS_HASH_VERIFIED(
        label = "HTTPS • Checksum Verified",
        badgeText = "VERIFIED",
    ),
    HTTPS_UNVERIFIED(
        label = "HTTPS • Unverified Publisher",
        badgeText = "UNVERIFIED",
    ),
    LOCAL_FILE(
        label = "Local File Import",
        badgeText = "LOCAL",
    ),
    HTTP_INSECURE(
        label = "HTTP (Unencrypted Source)",
        badgeText = "HTTP",
    ),
    UNTRUSTED(
        label = "Blocked / Integrity Failed",
        badgeText = "BLOCKED",
    ),
}

@Serializable
data class NativeExtensionSecurityReport(
    val sha256: String,
    val declaredSha256: String = "",
    val hashMatched: Boolean = false,
    val archiveBytes: Long = 0L,
    val uncompressedBytes: Long = 0L,
    val entryCount: Int = 0,
    val dexEntryCount: Int = 0,
    val hasNativeSoLibs: Boolean = false,
    val nativeSoPaths: List<String> = emptyList(),
    val requiresResources: Boolean = false,
    val zipSlipDetected: Boolean = false,
    val zipBombSuspected: Boolean = false,
    val suspiciousMarkers: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val isBlocked: Boolean = false,
    val blockReason: String = "",
    val trustLevel: NativeExtensionTrustLevel = NativeExtensionTrustLevel.UNTRUSTED,
) {
    val integritySummary: String
        get() = when {
            isBlocked -> "Blocked: $blockReason"
            declaredSha256.isNotBlank() && hashMatched -> "SHA-256 matches repository checksum"
            declaredSha256.isNotBlank() && !hashMatched -> "SHA-256 mismatch with repository checksum"
            else -> "SHA-256 pinned locally on install (no publisher checksum)"
        }
}

@Serializable
data class NativeExtensionManifest(
    val id: String,
    val name: String,
    val version: String = "1.0.0",
    val versionCode: Int = 1,
    val pluginClassName: String = "",
    val requiresResources: Boolean = false,
    val description: String = "",
    val authors: List<String> = emptyList(),
    val tvTypes: List<String> = emptyList(),
    val lang: String = "",
    val iconUrl: String = "",
    val fileSize: Long = 0L,
    val apiVersion: Int = 1,
    val isNsfw: Boolean = false,
    val ecosystemKey: String = NativeExtensionEcosystem.CLOUDSTREAM.key,
) {
    val ecosystem: NativeExtensionEcosystem
        get() = NativeExtensionEcosystem.fromKey(ecosystemKey) ?: NativeExtensionEcosystem.CLOUDSTREAM
}

/**
 * Result of static inspection performed BEFORE asking the user for consent or saving code.
 */
data class NativeExtensionPackageInspection(
    val manifest: NativeExtensionManifest,
    val securityReport: NativeExtensionSecurityReport,
    val sourceUrl: String,
    val originHost: String,
    val rawBytes: ByteArray,
    val isLocalImport: Boolean,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is NativeExtensionPackageInspection) return false
        return manifest == other.manifest &&
            securityReport == other.securityReport &&
            sourceUrl == other.sourceUrl &&
            originHost == other.originHost &&
            isLocalImport == other.isLocalImport
    }

    override fun hashCode(): Int = securityReport.sha256.hashCode()
}

/**
 * Persisted record for a user-approved native extension package.
 */
@Serializable
data class InstalledNativeExtension(
    val extensionId: String,
    val addonId: String,
    val providerId: String,
    val ecosystemKey: String = NativeExtensionEcosystem.CLOUDSTREAM.key,
    val name: String,
    val version: String = "1.0.0",
    val versionCode: Int = 1,
    val pluginClassName: String = "",
    val sha256: String,
    val declaredSha256: String = "",
    val sourceUrl: String = "",
    val originHost: String = "",
    val trustLevel: NativeExtensionTrustLevel = NativeExtensionTrustLevel.UNTRUSTED,
    val userConsentedAtMs: Long = 0L,
    val nativeExecutionEnabled: Boolean = false,
    val securityReport: NativeExtensionSecurityReport,
    val installedAtMs: Long = 0L,
    val lastLoadedAtMs: Long = 0L,
) {
    val ecosystem: NativeExtensionEcosystem
        get() = NativeExtensionEcosystem.fromKey(ecosystemKey) ?: NativeExtensionEcosystem.CLOUDSTREAM
}

/**
 * Thrown by [com.aperture.app.data.addon.AddonRepository] when installing a native
 * extension package so the Addons dialog can display explicit consent, integrity
 * details, and the honest non-sandbox disclosure before writing or loading DEX code.
 */
class NativeExtensionConsentRequiredException(
    val inspection: NativeExtensionPackageInspection,
    val consentToken: String,
    val ecosystemHint: String = "",
    val isUpdate: Boolean = false,
    val updateWarning: String = "",
) : IllegalStateException(
    buildString {
        append("Consent required before installing native extension ")
        append(inspection.manifest.name)
        if (updateWarning.isNotBlank()) {
            append(": ")
            append(updateWarning)
        }
    },
)

// --- Unified Runtime DTOs (ecosystem-agnostic) ---

data class NativeCatalogItem(
    val title: String,
    val url: String,
    val posterUrl: String = "",
    val posterHeaders: Map<String, String> = emptyMap(),
    val type: String = "movie",
    val year: Int? = null,
    val quality: String = "",
    val rating: String = "",
    val dubStatus: List<String> = emptyList(),
)

data class NativeHomeSection(
    val name: String,
    val items: List<NativeCatalogItem>,
    val isHorizontal: Boolean = false,
    val hasNext: Boolean = false,
)

data class NativeEpisode(
    val name: String,
    val data: String,
    val season: Int? = null,
    val episode: Int? = null,
    val posterUrl: String = "",
    val description: String = "",
    val rating: String = "",
    val airDate: String = "",
    val runtimeMinutes: Int? = null,
    val language: String = "",
)

data class NativeActor(
    val name: String,
    val role: String = "",
    val imageUrl: String = "",
)

data class NativeDetailResult(
    val title: String,
    val url: String,
    val type: String = "movie",
    val posterUrl: String = "",
    val posterHeaders: Map<String, String> = emptyMap(),
    val backgroundPosterUrl: String = "",
    val plot: String = "",
    val year: Int? = null,
    val rating: String = "",
    val tags: List<String> = emptyList(),
    val durationMinutes: Int? = null,
    val dataUrl: String = "",
    val episodes: List<NativeEpisode> = emptyList(),
    val episodesByLanguage: Map<String, List<NativeEpisode>> = emptyMap(),
    val seasonNames: Map<Int, String> = emptyMap(),
    val recommendations: List<NativeCatalogItem> = emptyList(),
    val actors: List<String> = emptyList(),
    val actorDetails: List<NativeActor> = emptyList(),
    val imdbId: String = "",
    val tmdbId: String = "",
    val malId: String = "",
    val anilistId: String = "",
    val kitsuId: String = "",
    val status: String = "",
    val trailerUrl: String = "",
)

data class NativeStream(
    val source: String,
    val name: String,
    val url: String,
    val quality: Int = 0,
    val format: String = "MP4",
    val referer: String = "",
    val headers: Map<String, String> = emptyMap(),
    val mimeType: String = "",
    val container: String = "",
    val isLive: Boolean = false,
    val clearKeys: Map<String, String> = emptyMap(),
)

data class NativeSubtitle(
    val lang: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
)

data class NativeLinksResult(
    val streams: List<NativeStream>,
    val subtitles: List<NativeSubtitle>,
    val handled: Boolean,
)
