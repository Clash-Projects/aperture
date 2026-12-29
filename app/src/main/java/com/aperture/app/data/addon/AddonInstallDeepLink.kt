package com.aperture.app.data.addon

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale

enum class AddonDeepLinkKind {
    ADDON,
    REPO,
}

data class AddonInstallDeepLink(
    val targetUrl: String,
    val kind: AddonDeepLinkKind,
    val ecosystemHint: String = "",
)

/**
 * Pure Kotlin parser for `aperture://install?url=...`, `aperture://addon?url=...`,
 * and `aperture://repo?url=...` deep links launched from addon catalog websites.
 */
object AddonInstallDeepLinkParser {

    private val SUPPORTED_HOSTS = setOf("install", "addon", "repo")
    private val URL_QUERY_KEYS = listOf("url", "manifest", "repo", "link")
    private val ECOSYSTEM_QUERY_KEYS = listOf("ecosystem", "eco")

    private val REPO_FILENAME_REGEX = Regex(
        """^(repo|index|plugins)\.json$""",
        RegexOption.IGNORE_CASE,
    )

    fun isLikelyRepoUrl(url: String): Boolean {
        val cleanPath = url.substringBefore('?').substringBefore('#').trimEnd('/')
        val fileName = cleanPath.substringAfterLast('/', "")
        return REPO_FILENAME_REGEX.matches(fileName)
    }

    fun parse(rawUri: String): AddonInstallDeepLink? {
        val trimmed = rawUri.trim()
        if (trimmed.isEmpty()) return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        if (!uri.scheme.equals("aperture", ignoreCase = true)) return null
        val host = uri.host?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (host !in SUPPORTED_HOSTS) return null

        val params = parseQueryParams(uri.rawQuery)
        val rawTarget = URL_QUERY_KEYS.firstNotNullOfOrNull { key ->
            params[key]?.trim()?.takeIf { it.isNotEmpty() }
        } ?: return null

        val normalized = AddonValidator.normalizeManifestInputUrl(rawTarget)
        val validated = AddonValidator.validateAddonEndpointUrl(normalized) ?: return null

        val ecoHint = ECOSYSTEM_QUERY_KEYS.firstNotNullOfOrNull { key ->
            params[key]?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
        }.orEmpty()

        val kind = when {
            host == "repo" || isLikelyRepoUrl(validated) -> AddonDeepLinkKind.REPO
            else -> AddonDeepLinkKind.ADDON
        }

        return AddonInstallDeepLink(
            targetUrl = validated,
            kind = kind,
            ecosystemHint = ecoHint,
        )
    }

    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            if (pair.isBlank()) continue
            val eqIdx = pair.indexOf('=')
            val rawKey = if (eqIdx >= 0) pair.substring(0, eqIdx) else pair
            val rawValue = if (eqIdx >= 0) pair.substring(eqIdx + 1) else ""
            val key = decodePart(rawKey).trim().lowercase(Locale.ROOT)
            val value = decodePart(rawValue)
            if (key.isNotEmpty() && !out.containsKey(key)) {
                out[key] = value
            }
        }
        return out
    }

    private fun decodePart(raw: String): String =
        runCatching { URLDecoder.decode(raw, StandardCharsets.UTF_8.name()) }.getOrDefault(raw)
}
