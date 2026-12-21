package com.aperture.app.data.addon

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.Locale

/**
 * Parses and normalizes addon manifests & provider packages across:
 * 1. Aperture native manifests (`REST_EMBED` / `REST_DIRECT`)
 * 2. Stremio-protocol HTTP JSON manifests (`manifest.json` with `resources`, `catalogs`, `types`)
 * 3. Multi-provider repositories & lists (Nuvio `manifest.json`/`scrapers`, CloudStream `repo.json`/`plugins.json`)
 * 4. Standalone JavaScript provider files (`.js`) and CloudStream `.cs3` metadata descriptors
 */
object AddonManifestParser {

    fun parse(
        rawJson: String,
        sourceUrl: String = "",
        json: Json,
        ecosystemHint: String = "",
    ): Result<AddonManifest> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty() || trimmed.toByteArray(Charsets.UTF_8).size > AddonValidator.MAX_MANIFEST_BYTES) {
            return Result.failure(
                IllegalArgumentException("Addon file/manifest must be non-empty and under 256 KB."),
            )
        }

        // Handle standalone JavaScript provider files (.js) directly
        if (looksLikeJavaScriptPlugin(trimmed, sourceUrl)) {
            return parseJavaScriptPlugin(trimmed, sourceUrl, ecosystemHint)
        }

        val rootElement = runCatching {
            json.parseToJsonElement(trimmed)
        }.getOrElse { err ->
            return Result.failure(
                IllegalArgumentException("Invalid addon manifest: ${err.message?.take(120) ?: "parse error"}"),
            )
        }

        // Handle root JSON arrays (CloudStream plugins.json, Nuvio providers.json, provider lists)
        if (rootElement is JsonArray) {
            return parseProviderArrayRepository(
                array = rootElement,
                sourceUrl = sourceUrl,
                ecosystemHint = ecosystemHint,
            )
        }

        val obj = rootElement as? JsonObject
            ?: return Result.failure(IllegalArgumentException("Addon manifest must be a JSON object, provider array, or .js/.cs3 package."))

        val rawType = (obj["type"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val explicitEcosystem = ecosystemHint.trim().ifBlank {
            ((obj["ecosystem"] as? JsonPrimitive)?.contentOrNull
                ?: (obj["platform"] as? JsonPrimitive)?.contentOrNull
                ?: (obj["sourceType"] as? JsonPrimitive)?.contentOrNull
                ?: (obj["client"] as? JsonPrimitive)?.contentOrNull)
                ?.trim()
                .orEmpty()
        }

        val inferredBaseUrl = resolveBaseUrlOrFallback(obj, sourceUrl)
        val combinedProviders = parseProviderEntries(
            elem = obj["providers"] ?: obj["scrapers"] ?: obj["plugins"] ?: obj["sources"],
            fallbackBaseUrl = inferredBaseUrl,
        )
        val pluginListUrls = parseStringArray(obj["pluginLists"])
            .mapNotNull { resolveRelativeOrAbsoluteUrl(it, inferredBaseUrl) }
            .distinct()

        // CloudStream / Nuvio multi-provider repository manifest (repo.json, scrapers manifest, pluginLists, .cs3/.js manifest)
        val isRepoOrScriptManifest = obj.containsKey("pluginLists") ||
            obj.containsKey("scrapers") ||
            obj.containsKey("plugins") ||
            rawType.equals("JS_PLUGIN", ignoreCase = true) ||
            rawType.equals(AddonManifest.TYPE_PROVIDER_REPO, ignoreCase = true) ||
            ((obj.containsKey("internalName") || obj.containsKey("tvTypes")) && !obj.containsKey("resources")) ||
            ((obj.containsKey("bundleUrl") || obj.containsKey("scriptUrl") || obj.containsKey("filename")) && !obj.containsKey("endpoints"))

        if (isRepoOrScriptManifest && !obj.containsKey("endpoints") && !obj.containsKey("resources")) {
            return parseRepositoryObjectManifest(
                obj = obj,
                sourceUrl = sourceUrl,
                inferredBaseUrl = inferredBaseUrl,
                explicitEcosystem = explicitEcosystem,
                providers = combinedProviders,
                pluginListUrls = pluginListUrls,
            )
        }

        val isExplicitAperture = obj.containsKey("endpoints") ||
            rawType.equals(AddonManifest.TYPE_REST_EMBED, ignoreCase = true) ||
            rawType.equals(AddonManifest.TYPE_REST_DIRECT, ignoreCase = true) ||
            rawType.equals(AddonManifest.TYPE_STREMIO_HTTP, ignoreCase = true)

        if (isExplicitAperture) {
            val parsed = runCatching {
                json.decodeFromString(AddonManifest.serializer(), trimmed)
            }.getOrElse { err ->
                return Result.failure(
                    IllegalArgumentException("Invalid manifest JSON: ${err.message?.take(120) ?: "parse error"}"),
                )
            }
            val mergedProviders = if (parsed.providers.isNotEmpty()) parsed.providers else combinedProviders
            val detectedEco = AddonEcosystem.detect(
                explicitEcosystem = explicitEcosystem.ifBlank { parsed.ecosystem },
                type = parsed.type,
                id = parsed.id,
                name = parsed.name,
                description = parsed.description,
                baseUrl = parsed.baseUrl,
                sourceUrl = sourceUrl,
            )
            val enrichedCaps = buildList {
                addAll(parsed.capabilities)
                if (parsed.endpoints.streamPath.isNotBlank() && none { it.equals("stream", ignoreCase = true) }) {
                    add("stream")
                }
            }
            return AddonValidator.validateManifest(
                parsed.copy(
                    ecosystem = detectedEco.key,
                    providers = mergedProviders,
                    capabilities = enrichedCaps,
                ),
            )
        }

        // Detect Stremio-protocol HTTP JSON manifest (`resources`, `catalogs`, `types`, `idPrefixes`)
        // Used across Stremio, Nuvio HTTP, CloudStream HTTP bridge, and Zangetsu HTTP manifests
        val looksLikeStremio = obj.containsKey("resources") ||
            obj.containsKey("catalogs") ||
            obj.containsKey("types") ||
            obj.containsKey("idPrefixes")

        if (!looksLikeStremio) {
            val parsed = runCatching {
                json.decodeFromString(AddonManifest.serializer(), trimmed)
            }.getOrElse {
                return Result.failure(
                    IllegalArgumentException(
                        "Unrecognized addon manifest. Expected a Stremio, Nuvio, CloudStream, Zangetsu, or Aperture manifest.",
                    ),
                )
            }
            return AddonValidator.validateManifest(
                parsed.copy(
                    ecosystem = AddonEcosystem.detect(
                        explicitEcosystem = explicitEcosystem.ifBlank { parsed.ecosystem },
                        type = parsed.type,
                        id = parsed.id,
                        name = parsed.name,
                        description = parsed.description,
                        baseUrl = parsed.baseUrl,
                        sourceUrl = sourceUrl,
                    ).key,
                    providers = if (parsed.providers.isNotEmpty()) parsed.providers else combinedProviders,
                ),
            )
        }

        val id = (obj["id"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val name = (obj["name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val version = (obj["version"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty().ifBlank { "1.0.0" }
        val description = (obj["description"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val websiteUrl = ((obj["homepage"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["website"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["websiteUrl"] as? JsonPrimitive)?.contentOrNull)
            ?.trim()
            .orEmpty()
        val logoUrl = ((obj["logo"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["icon"] as? JsonPrimitive)?.contentOrNull)
            ?.trim()
            .orEmpty()

        val resolvedBaseUrl = resolveStremioBaseUrl(obj, sourceUrl)
            ?: return Result.failure(
                IllegalArgumentException(
                    "This addon manifest has no server baseUrl inside the file. Install it via its HTTPS manifest.json URL, or add \"baseUrl\": \"https://...\" to the JSON.",
                ),
            )

        val resources = parseStremioResources(obj["resources"])
        val types = parseStringArray(obj["types"]).map { it.lowercase(Locale.ROOT) }
        val idPrefixes = parseStringArray(obj["idPrefixes"])
        val catalogs = parseStremioCatalogs(obj["catalogs"])

        val detectedEcosystem = AddonEcosystem.detect(
            explicitEcosystem = explicitEcosystem,
            type = AddonManifest.TYPE_STREMIO_HTTP,
            id = id,
            name = name,
            description = description,
            baseUrl = resolvedBaseUrl,
            sourceUrl = sourceUrl,
        )

        val manifest = AddonManifest(
            id = id,
            name = name,
            version = version,
            description = description,
            type = AddonManifest.TYPE_STREMIO_HTTP,
            ecosystem = detectedEcosystem.key,
            baseUrl = resolvedBaseUrl,
            websiteUrl = websiteUrl,
            capabilities = buildList {
                if (catalogs.isNotEmpty() || "catalog" in resources) add("catalog")
                if ("meta" in resources) add("meta")
                if ("stream" in resources || (resources.isEmpty() && catalogs.isEmpty())) add("stream")
                if ("subtitles" in resources) add("subtitles")
            },
            providers = combinedProviders,
            supportsDirectDownload = true,
            stremioResources = resources,
            stremioTypes = types,
            stremioCatalogs = catalogs,
            stremioIdPrefixes = idPrefixes,
            logoUrl = logoUrl,
        )

        return AddonValidator.validateManifest(manifest)
    }

    private fun parseProviderArrayRepository(
        array: JsonArray,
        sourceUrl: String,
        ecosystemHint: String,
    ): Result<AddonManifest> {
        val baseFromSource = sourceUrl.takeIf { it.isNotBlank() }?.let {
            AddonValidator.validateHttpsPublicUrl(stripManifestSuffix(it))?.trimEnd('/')
        }
        val parsedProviders = parseProviderEntries(array, baseFromSource.orEmpty())
        if (parsedProviders.isEmpty()) {
            return Result.failure(IllegalArgumentException("Provider list is empty or contains no valid providers."))
        }

        val firstProviderHostUrl = parsedProviders.firstNotNullOfOrNull { entry ->
            entry.sourceUrl.toHttpUrlOrNull()?.let { url -> "${url.scheme}://${url.host}" }
        }
        val baseUrl = baseFromSource ?: firstProviderHostUrl ?: "https://addons.aperture.local"

        val hasCs3 = parsedProviders.any { it.format == "cs3" }
        val hasJs = parsedProviders.any { it.format == "js" }
        val detectedEco = AddonEcosystem.detect(
            explicitEcosystem = ecosystemHint.ifBlank {
                when {
                    hasCs3 -> AddonEcosystem.CLOUDSTREAM.key
                    hasJs -> AddonEcosystem.NUVIO.key
                    else -> ""
                }
            },
            type = AddonManifest.TYPE_PROVIDER_REPO,
            id = "",
            name = parsedProviders.first().name,
            description = "",
            baseUrl = baseUrl,
            sourceUrl = sourceUrl,
        )

        val derivedName = sourceUrl.toHttpUrlOrNull()?.let { url ->
            val seg = url.pathSegments.lastOrNull {
                it.isNotBlank() && !it.equals("plugins.json", true) && !it.equals("providers.json", true) && !it.equals("manifest.json", true)
            }
            seg?.substringBeforeLast('.')?.replace('-', ' ')?.replaceFirstChar { it.uppercase() }
                ?: "${detectedEco.displayName} (${url.host})"
        } ?: "${detectedEco.displayName} Providers (${parsedProviders.size})"

        val derivedId = buildStableId(
            seed = sourceUrl.ifBlank { "${detectedEco.key}.${parsedProviders.first().id}" },
            prefix = detectedEco.key,
        )

        return AddonValidator.validateManifest(
            AddonManifest(
                id = derivedId,
                name = derivedName.take(78),
                version = "1.0.0",
                description = "${parsedProviders.size} providers imported from ${detectedEco.displayName} list.",
                type = AddonManifest.TYPE_PROVIDER_REPO,
                ecosystem = detectedEco.key,
                baseUrl = baseUrl,
                websiteUrl = sourceUrl,
                capabilities = listOf("stream", "providers"),
                providers = parsedProviders,
                supportsDirectDownload = true,
            ),
        )
    }

    private fun parseRepositoryObjectManifest(
        obj: JsonObject,
        sourceUrl: String,
        inferredBaseUrl: String,
        explicitEcosystem: String,
        providers: List<AddonProviderEntry>,
        pluginListUrls: List<String>,
    ): Result<AddonManifest> {
        val rawName = ((obj["name"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["title"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["internalName"] as? JsonPrimitive)?.contentOrNull)
            ?.trim()
            .orEmpty()
            .ifBlank { "Custom Provider Pack" }

        val rawId = ((obj["id"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["internalName"] as? JsonPrimitive)?.contentOrNull)
            ?.trim()
            .orEmpty()
            .let(::sanitizeIdToken)
            .ifBlank { buildStableId(sourceUrl.ifBlank { rawName }, prefix = "repo") }

        val version = (obj["version"] as? JsonPrimitive)?.let { prim ->
            prim.contentOrNull?.trim()?.takeIf { it.isNotBlank() && it != "null" }
                ?: prim.intOrNull?.toString()
        } ?: "1.0.0"

        val description = (obj["description"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val logoUrl = ((obj["logo"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["icon"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["iconUrl"] as? JsonPrimitive)?.contentOrNull)
            ?.trim()
            .orEmpty()

        val websiteUrl = ((obj["homepage"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["website"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["websiteUrl"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["repositoryUrl"] as? JsonPrimitive)?.contentOrNull)
            ?.trim()
            .orEmpty()

        val singleScriptUrl = ((obj["scriptUrl"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["bundleUrl"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["filename"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["url"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["downloadUrl"] as? JsonPrimitive)?.contentOrNull)
            ?.trim()
            .orEmpty()
            .let { resolveRelativeOrAbsoluteUrl(it, inferredBaseUrl).orEmpty() }

        val effectiveProviders = if (providers.isNotEmpty()) {
            providers
        } else if (pluginListUrls.isEmpty()) {
            val singleTypes = (parseStringArray(obj["supportedTypes"]) +
                parseStringArray(obj["tvTypes"]) +
                parseStringArray(obj["types"]))
                .map { it.lowercase(Locale.ROOT) }
                .distinct()
            val singleLang = listOfNotNull((obj["language"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() })
            val format = detectProviderFormat(singleScriptUrl, inferredBaseUrl)
            listOf(
                AddonProviderEntry(
                    id = rawId,
                    name = rawName,
                    types = singleTypes,
                    languages = singleLang,
                    sourceUrl = singleScriptUrl.ifBlank { sourceUrl },
                    format = format,
                    logoUrl = logoUrl,
                    description = description,
                    isEnabled = ((obj["status"] as? JsonPrimitive)?.intOrNull ?: 1) != 0,
                ),
            )
        } else {
            emptyList()
        }

        val hasCs3 = pluginListUrls.isNotEmpty() ||
            effectiveProviders.any { it.format == "cs3" } ||
            singleScriptUrl.endsWith(".cs3", ignoreCase = true) ||
            obj.containsKey("internalName") ||
            obj.containsKey("tvTypes")
        val hasJs = effectiveProviders.any { it.format == "js" } ||
            singleScriptUrl.endsWith(".js", ignoreCase = true) ||
            obj.containsKey("scrapers")

        val detectedEco = AddonEcosystem.detect(
            explicitEcosystem = explicitEcosystem.ifBlank {
                when {
                    hasCs3 -> AddonEcosystem.CLOUDSTREAM.key
                    hasJs -> AddonEcosystem.NUVIO.key
                    else -> ""
                }
            },
            type = AddonManifest.TYPE_PROVIDER_REPO,
            id = rawId,
            name = rawName,
            description = description,
            baseUrl = inferredBaseUrl,
            sourceUrl = sourceUrl,
        )

        val validBase = AddonValidator.validateHttpsPublicUrl(inferredBaseUrl)?.trimEnd('/')
            ?: effectiveProviders.firstNotNullOfOrNull { p ->
                p.sourceUrl.toHttpUrlOrNull()?.let { "${it.scheme}://${it.host}" }
            }
            ?: pluginListUrls.firstNotNullOfOrNull { listUrl ->
                listUrl.toHttpUrlOrNull()?.let { "${it.scheme}://${it.host}" }
            }
            ?: "https://addons.aperture.local"

        return AddonValidator.validateManifest(
            AddonManifest(
                id = rawId,
                name = rawName.take(80),
                version = version.take(32),
                description = description.take(240),
                type = AddonManifest.TYPE_PROVIDER_REPO,
                ecosystem = detectedEco.key,
                baseUrl = validBase,
                websiteUrl = websiteUrl,
                capabilities = listOf("stream", "providers"),
                providers = effectiveProviders,
                pluginLists = pluginListUrls,
                supportsDirectDownload = true,
                logoUrl = logoUrl,
            ),
        )
    }

    private fun parseJavaScriptPlugin(
        rawScript: String,
        sourceUrl: String,
        ecosystemHint: String,
    ): Result<AddonManifest> {
        val fileName = sourceUrl.toHttpUrlOrNull()?.pathSegments?.lastOrNull { it.isNotBlank() }
            ?.substringBeforeLast('.')
            .orEmpty()

        val nameMatch = Regex("""(?:@name|name\s*:)\s*['"]?([^\r\n'"]+)['"]?""", RegexOption.IGNORE_CASE)
            .find(rawScript)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val idMatch = Regex("""(?:@id|id\s*:)\s*['"]?([a-zA-Z0-9._-]+)['"]?""", RegexOption.IGNORE_CASE)
            .find(rawScript)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val versionMatch = Regex("""(?:@version|version\s*:)\s*['"]?([0-9][0-9a-zA-Z._-]*)['"]?""", RegexOption.IGNORE_CASE)
            .find(rawScript)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val descMatch = Regex("""(?:@description|description\s*:)\s*['"]([^'"]{2,160})['"]""", RegexOption.IGNORE_CASE)
            .find(rawScript)?.groupValues?.getOrNull(1)?.trim().orEmpty()

        val resolvedName = nameMatch.ifBlank {
            fileName.replace('-', ' ').replace('_', ' ').replaceFirstChar { it.uppercase() }
        }.ifBlank { "JS Stream Provider" }

        val resolvedId = sanitizeIdToken(idMatch).ifBlank {
            buildStableId(sourceUrl.ifBlank { resolvedName }, prefix = "nuvio.js")
        }

        val detectedTypes = buildList {
            if (rawScript.contains("movie", ignoreCase = true)) add("movie")
            if (rawScript.contains("series", ignoreCase = true) || rawScript.contains("\"tv\"", ignoreCase = true)) add("series")
            if (rawScript.contains("anime", ignoreCase = true)) add("anime")
        }.ifEmpty { listOf("movie", "series") }

        val baseFromSource = sourceUrl.takeIf { it.isNotBlank() }?.let {
            AddonValidator.validateHttpsPublicUrl(stripManifestSuffix(it))?.trimEnd('/')
        } ?: "https://addons.aperture.local"

        val eco = AddonEcosystem.detect(
            explicitEcosystem = ecosystemHint.ifBlank { AddonEcosystem.NUVIO.key },
            type = AddonManifest.TYPE_PROVIDER_REPO,
            id = resolvedId,
            name = resolvedName,
            description = descMatch,
            baseUrl = baseFromSource,
            sourceUrl = sourceUrl,
        )

        val provider = AddonProviderEntry(
            id = resolvedId,
            name = resolvedName.take(64),
            types = detectedTypes,
            languages = listOf("en"),
            sourceUrl = AddonValidator.validateHttpsPublicUrl(sourceUrl).orEmpty(),
            format = "js",
            description = descMatch.ifBlank { "Nuvio JavaScript provider" },
            isEnabled = true,
            inlineScript = rawScript.take(AddonValidator.MAX_INLINE_SCRIPT_CHARS),
        )

        return AddonValidator.validateManifest(
            AddonManifest(
                id = resolvedId,
                name = resolvedName.take(80),
                version = versionMatch.ifBlank { "1.0.0" }.take(32),
                description = descMatch.ifBlank { "JavaScript provider installed in ${eco.displayName} mode." }.take(240),
                type = AddonManifest.TYPE_PROVIDER_REPO,
                ecosystem = eco.key,
                baseUrl = baseFromSource,
                websiteUrl = AddonValidator.validateHttpsPublicUrl(sourceUrl).orEmpty(),
                capabilities = listOf("stream", "providers"),
                providers = listOf(provider),
                supportsDirectDownload = true,
            ),
        )
    }

    private fun looksLikeJavaScriptPlugin(trimmed: String, sourceUrl: String): Boolean {
        val cleanSource = sourceUrl.substringBefore('?').substringBefore('#')
        if (cleanSource.endsWith(".js", ignoreCase = true) && !trimmed.startsWith("{") && !trimmed.startsWith("[")) {
            return true
        }
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) return false
        return trimmed.contains("getStreams", ignoreCase = false) ||
            trimmed.contains("module.exports", ignoreCase = false) ||
            trimmed.contains("exports.", ignoreCase = false) ||
            trimmed.contains("async function", ignoreCase = false) ||
            trimmed.contains("function ", ignoreCase = false) ||
            trimmed.startsWith("//") ||
            trimmed.startsWith("/*")
    }

    private fun parseProviderEntries(
        elem: JsonElement?,
        fallbackBaseUrl: String = "",
    ): List<AddonProviderEntry> {
        val arr = elem as? JsonArray ?: return emptyList()
        return arr.mapNotNull { entry ->
            when (entry) {
                is JsonPrimitive -> {
                    val label = entry.contentOrNull?.trim().orEmpty()
                    if (label.isEmpty()) null else AddonProviderEntry(id = label.lowercase(Locale.ROOT), name = label)
                }
                is JsonObject -> {
                    val pId = ((entry["id"] as? JsonPrimitive)?.contentOrNull
                        ?: (entry["internalName"] as? JsonPrimitive)?.contentOrNull)
                        ?.trim()
                        .orEmpty()
                    val pName = ((entry["name"] as? JsonPrimitive)?.contentOrNull
                        ?: (entry["title"] as? JsonPrimitive)?.contentOrNull
                        ?: (entry["label"] as? JsonPrimitive)?.contentOrNull
                        ?: (entry["internalName"] as? JsonPrimitive)?.contentOrNull)
                        ?.trim()
                        .orEmpty()
                    val pTypes = (parseStringArray(entry["types"]) +
                        parseStringArray(entry["tvTypes"]) +
                        parseStringArray(entry["supportedTypes"]))
                        .map { it.lowercase(Locale.ROOT) }
                        .distinct()
                    val pLangs = (parseStringArray(entry["languages"]) +
                        listOfNotNull(
                            ((entry["lang"] as? JsonPrimitive)?.contentOrNull
                                ?: (entry["language"] as? JsonPrimitive)?.contentOrNull)
                                ?.trim()
                                ?.takeIf { it.isNotEmpty() },
                        ))
                        .map { it.lowercase(Locale.ROOT) }
                        .distinct()

                    val rawEntryUrl = ((entry["url"] as? JsonPrimitive)?.contentOrNull
                        ?: (entry["scriptUrl"] as? JsonPrimitive)?.contentOrNull
                        ?: (entry["filename"] as? JsonPrimitive)?.contentOrNull
                        ?: (entry["downloadUrl"] as? JsonPrimitive)?.contentOrNull
                        ?: (entry["manifestUrl"] as? JsonPrimitive)?.contentOrNull)
                        ?.trim()
                        .orEmpty()

                    val resolvedEntryUrl = resolveRelativeOrAbsoluteUrl(rawEntryUrl, fallbackBaseUrl).orEmpty()
                    val streamPath = (entry["streamPath"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                    val logo = ((entry["logo"] as? JsonPrimitive)?.contentOrNull
                        ?: (entry["iconUrl"] as? JsonPrimitive)?.contentOrNull
                        ?: (entry["icon"] as? JsonPrimitive)?.contentOrNull)
                        ?.trim()
                        .orEmpty()
                    val desc = (entry["description"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                    val enabledFlag = (entry["enabled"] as? JsonPrimitive)?.booleanOrNull
                        ?: (((entry["status"] as? JsonPrimitive)?.intOrNull ?: 1) != 0)
                    val explicitFormat = (entry["format"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                    val detectedFormat = explicitFormat.ifBlank {
                        detectProviderFormat(resolvedEntryUrl.ifBlank { rawEntryUrl }, streamPath)
                    }

                    if (pId.isEmpty() && pName.isEmpty()) {
                        null
                    } else {
                        AddonProviderEntry(
                            id = pId.ifBlank { pName.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9._-]+"), "-") },
                            name = pName.ifBlank { pId },
                            types = pTypes,
                            languages = pLangs,
                            sourceUrl = resolvedEntryUrl,
                            streamPath = streamPath,
                            format = detectedFormat,
                            logoUrl = logo,
                            description = desc,
                            isEnabled = enabledFlag,
                        )
                    }
                }
                else -> null
            }
        }.distinctBy { it.id.ifBlank { it.name.lowercase(Locale.ROOT) } }
    }

    private fun detectProviderFormat(urlOrPath: String, streamPath: String = ""): String {
        val clean = urlOrPath.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
        return when {
            clean.endsWith(".js") -> "js"
            clean.endsWith(".cs3") || clean.endsWith(".apk") -> "cs3"
            streamPath.isNotBlank() -> "rest"
            clean.endsWith("/manifest.json") -> "stremio"
            clean.isNotBlank() -> "json"
            else -> "http"
        }
    }

    private fun resolveBaseUrlOrFallback(obj: JsonObject, sourceUrl: String): String {
        val explicit = ((obj["baseUrl"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["transportUrl"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["repositoryUrl"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["url"] as? JsonPrimitive)?.contentOrNull)
            ?.trim()
            ?.takeIf { it.isNotBlank() && !it.endsWith(".cs3", true) && !it.endsWith(".js", true) }

        val candidate = explicit ?: sourceUrl.takeIf { it.isNotBlank() } ?: return "https://addons.aperture.local"
        return AddonValidator.validateHttpsPublicUrl(stripManifestSuffix(candidate))?.trimEnd('/')
            ?: "https://addons.aperture.local"
    }

    private fun resolveRelativeOrAbsoluteUrl(raw: String, baseUrl: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        AddonValidator.validateHttpsPublicUrl(trimmed)?.let { return it }
        if (baseUrl.isBlank() || baseUrl == "https://addons.aperture.local") return null
        val joined = if (trimmed.startsWith("/")) {
            "${baseUrl.trimEnd('/')}$trimmed"
        } else {
            "${baseUrl.trimEnd('/')}/$trimmed"
        }
        return AddonValidator.validateHttpsPublicUrl(joined)
    }

    private fun sanitizeIdToken(raw: String): String =
        raw.trim().replace(Regex("[^a-zA-Z0-9._-]"), ".").trim('.')

    private fun buildStableId(seed: String, prefix: String): String {
        val slug = seed.lowercase(Locale.ROOT)
            .removePrefix("https://")
            .removePrefix("http://")
            .replace(Regex("[^a-z0-9._-]+"), ".")
            .trim('.')
            .take(56)
        val candidate = if (slug.length >= 3) slug else "$prefix.${Integer.toUnsignedString(seed.hashCode())}"
        return candidate.take(78)
    }

    private fun resolveStremioBaseUrl(obj: JsonObject, sourceUrl: String): String? {
        val explicit = ((obj["baseUrl"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["transportUrl"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["url"] as? JsonPrimitive)?.contentOrNull)
            ?.trim()
            ?.takeIf { it.isNotBlank() }

        if (explicit != null) {
            val cleaned = stripManifestSuffix(explicit)
            return AddonValidator.validateHttpsPublicUrl(cleaned)?.trimEnd('/')
        }

        if (sourceUrl.isNotBlank()) {
            val cleaned = stripManifestSuffix(sourceUrl)
            return AddonValidator.validateHttpsPublicUrl(cleaned)?.trimEnd('/')
        }

        return null
    }

    private fun stripManifestSuffix(rawUrl: String): String {
        val noQueryOrFragment = rawUrl.substringBefore('#').substringBefore('?').trim()
        return when {
            noQueryOrFragment.endsWith("/manifest.json", ignoreCase = true) ->
                noQueryOrFragment.dropLast("/manifest.json".length)
            noQueryOrFragment.endsWith(".json", ignoreCase = true) ||
                noQueryOrFragment.endsWith(".js", ignoreCase = true) ||
                noQueryOrFragment.endsWith(".cs3", ignoreCase = true) ->
                noQueryOrFragment.substringBeforeLast('/')
            else -> noQueryOrFragment.trimEnd('/')
        }
    }

    private fun parseStremioResources(elem: JsonElement?): List<String> {
        val arr = elem as? JsonArray ?: return emptyList()
        return arr.mapNotNull { entry ->
            when (entry) {
                is JsonPrimitive -> entry.contentOrNull?.trim()?.lowercase(Locale.ROOT)
                is JsonObject -> (entry["name"] as? JsonPrimitive)?.contentOrNull?.trim()?.lowercase(Locale.ROOT)
                else -> null
            }
        }.filter { it.isNotEmpty() }.distinct()
    }

    private fun parseStringArray(elem: JsonElement?): List<String> {
        val arr = elem as? JsonArray ?: return emptyList()
        return arr.mapNotNull { entry ->
            (entry as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        }.distinct()
    }

    private fun parseStremioCatalogs(elem: JsonElement?): List<StremioCatalogEntry> {
        val arr = elem as? JsonArray ?: return emptyList()
        return arr.mapNotNull { entry ->
            val obj = entry as? JsonObject ?: return@mapNotNull null
            val catId = (obj["id"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val catType = (obj["type"] as? JsonPrimitive)?.contentOrNull?.trim()
                ?.lowercase(Locale.ROOT)
                ?.ifBlank { "movie" }
                ?: "movie"
            val catName = (obj["name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (catId.isEmpty()) return@mapNotNull null

            val extraArr = obj["extra"] as? JsonArray
            val extraHasSearch = extraArr?.any { ex ->
                when (ex) {
                    is JsonObject -> (ex["name"] as? JsonPrimitive)?.contentOrNull.equals("search", ignoreCase = true)
                    is JsonPrimitive -> ex.contentOrNull.equals("search", ignoreCase = true)
                    else -> false
                }
            } == true
            val extraSupportedHasSearch = parseStringArray(obj["extraSupported"])
                .any { it.equals("search", ignoreCase = true) }

            StremioCatalogEntry(
                type = catType,
                id = catId,
                name = catName.ifBlank { "${catType.replaceFirstChar { it.uppercase() }} ($catId)" },
                supportsSearch = extraHasSearch || extraSupportedHasSearch,
            )
        }.distinctBy { "${it.type}:${it.id}" }
    }
}
