package com.aperture.app.data.addon

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.util.Locale

/**
 * Parses and normalizes declarative JSON addon manifests from either:
 * 1. Aperture native manifests (`REST_EMBED` / `REST_DIRECT`)
 * 2. Stremio-protocol HTTP JSON manifests (`manifest.json` with `resources`, `catalogs`, `types`, `idPrefixes`)
 *
 * Rejects JavaScript scraper plugins/registries (e.g., Nuvio `.js` scrapers) with a clear message.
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
                IllegalArgumentException("Manifest JSON must be non-empty and under 64 KB."),
            )
        }

        val rootElement = runCatching {
            json.parseToJsonElement(trimmed)
        }.getOrElse { err ->
            return Result.failure(
                IllegalArgumentException("Invalid manifest JSON: ${err.message?.take(120) ?: "parse error"}"),
            )
        }

        // Reject JSON arrays (common in Nuvio / CloudStream plugin repository indexes)
        if (rootElement is JsonArray) {
            return Result.failure(
                IllegalArgumentException(
                    "Provider repository lists and .js / .cs3 scraper bundles are not supported. Install an individual HTTPS manifest.json URL or Aperture .json manifest.",
                ),
            )
        }

        val obj = rootElement as? JsonObject
            ?: return Result.failure(IllegalArgumentException("Addon manifest must be a JSON object."))

        val rawType = (obj["type"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val rawUrlField = ((obj["url"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["downloadUrl"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["fileUrl"] as? JsonPrimitive)?.contentOrNull).orEmpty().lowercase(Locale.ROOT)

        // Reject CloudStream compiled .cs3 bytecode / APK plugin bundles (Google Play policy compliant)
        if (obj.containsKey("pluginLists") ||
            rawUrlField.endsWith(".cs3") ||
            rawUrlField.endsWith(".apk") ||
            trimmed.contains(".cs3", ignoreCase = true) && !obj.containsKey("resources") && !obj.containsKey("endpoints")
        ) {
            return Result.failure(
                IllegalArgumentException(
                    "CloudStream compiled .cs3 bytecode plugins cannot execute directly—install a CloudStream HTTPS / Stremio JSON bridge manifest.json instead.",
                ),
            )
        }

        // Reject Nuvio / JS scraper bundles
        if (rawType.equals("JS_PLUGIN", ignoreCase = true) ||
            obj.containsKey("scrapers") ||
            obj.containsKey("bundleUrl") ||
            obj.containsKey("scriptUrl") ||
            rawUrlField.endsWith(".js")
        ) {
            return Result.failure(
                IllegalArgumentException(
                    "Nuvio / JavaScript (.js) scraper scripts cannot execute directly—install a Nuvio HTTP / Stremio JSON manifest.json instead.",
                ),
            )
        }

        val explicitEcosystem = ecosystemHint.trim().ifBlank {
            ((obj["ecosystem"] as? JsonPrimitive)?.contentOrNull
                ?: (obj["platform"] as? JsonPrimitive)?.contentOrNull
                ?: (obj["sourceType"] as? JsonPrimitive)?.contentOrNull
                ?: (obj["client"] as? JsonPrimitive)?.contentOrNull)
                ?.trim()
                .orEmpty()
        }
        val extraProviders = parseProviderEntries(obj["providers"] ?: obj["sources"])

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
            val mergedProviders = if (parsed.providers.isNotEmpty()) parsed.providers else extraProviders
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
                        "Unrecognized addon JSON. Expected a Stremio, Nuvio, CloudStream, Zangetsu, or Aperture HTTPS manifest.json.",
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
                    providers = if (parsed.providers.isNotEmpty()) parsed.providers else extraProviders,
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
            providers = extraProviders,
            supportsDirectDownload = true,
            stremioResources = resources,
            stremioTypes = types,
            stremioCatalogs = catalogs,
            stremioIdPrefixes = idPrefixes,
            logoUrl = logoUrl,
        )

        return AddonValidator.validateManifest(manifest)
    }

    private fun parseProviderEntries(elem: JsonElement?): List<AddonProviderEntry> {
        val arr = elem as? JsonArray ?: return emptyList()
        return arr.mapNotNull { entry ->
            when (entry) {
                is JsonPrimitive -> {
                    val label = entry.contentOrNull?.trim().orEmpty()
                    if (label.isEmpty()) null else AddonProviderEntry(id = label.lowercase(Locale.ROOT), name = label)
                }
                is JsonObject -> {
                    val pId = (entry["id"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                    val pName = ((entry["name"] as? JsonPrimitive)?.contentOrNull
                        ?: (entry["title"] as? JsonPrimitive)?.contentOrNull
                        ?: (entry["label"] as? JsonPrimitive)?.contentOrNull)
                        ?.trim()
                        .orEmpty()
                    val pTypes = (parseStringArray(entry["types"]) + parseStringArray(entry["tvTypes"]))
                        .map { it.lowercase(Locale.ROOT) }
                        .distinct()
                    val pLangs = (parseStringArray(entry["languages"]) +
                        listOfNotNull((entry["lang"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }))
                        .map { it.lowercase(Locale.ROOT) }
                        .distinct()
                    if (pId.isEmpty() && pName.isEmpty()) {
                        null
                    } else {
                        AddonProviderEntry(
                            id = pId.ifBlank { pName.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9._-]+"), "-") },
                            name = pName.ifBlank { pId },
                            types = pTypes,
                            languages = pLangs,
                        )
                    }
                }
                else -> null
            }
        }.distinctBy { it.id.ifBlank { it.name.lowercase(Locale.ROOT) } }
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
        return if (noQueryOrFragment.endsWith("/manifest.json", ignoreCase = true)) {
            noQueryOrFragment.dropLast("/manifest.json".length)
        } else if (noQueryOrFragment.endsWith(".json", ignoreCase = true)) {
            noQueryOrFragment.substringBeforeLast('/')
        } else {
            noQueryOrFragment.trimEnd('/')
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
