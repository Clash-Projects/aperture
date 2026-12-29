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
                IllegalArgumentException("Addon file/manifest must be non-empty and under 8 MB."),
            )
        }

        // Handle M3U / M3U8 sports & live TV playlists directly
        if (M3uPlaylistParser.looksLikeM3uPlaylist(trimmed, sourceUrl)) {
            return parseM3uPlaylist(trimmed, sourceUrl, ecosystemHint)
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
        val preMaintainer = extractMaintainer(obj, sourceUrl)
        val preName = ((obj["name"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["title"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["internalName"] as? JsonPrimitive)?.contentOrNull)
            ?.trim()
            .orEmpty()
        val preId = ((obj["id"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["internalName"] as? JsonPrimitive)?.contentOrNull)
            ?.trim()
            .orEmpty()
        val preEcosystem = AddonEcosystem.detect(
            explicitEcosystem = explicitEcosystem,
            type = rawType,
            id = preId,
            name = preName,
            description = (obj["description"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty(),
            baseUrl = inferredBaseUrl,
            sourceUrl = sourceUrl,
            maintainer = preMaintainer,
        ).takeIf { it != AddonEcosystem.OTHERS }?.key.orEmpty()
        val combinedProviders = parseProviderEntries(
            elem = obj["providers"] ?: obj["scrapers"] ?: obj["plugins"] ?: obj["sources"] ?: obj["addons"],
            fallbackBaseUrl = inferredBaseUrl,
            defaultMaintainer = preMaintainer,
            defaultEcosystem = preEcosystem,
        )
        val pluginListUrls = parseStringArray(obj["pluginLists"])
            .mapNotNull { resolveRelativeOrAbsoluteUrl(it, inferredBaseUrl) }
            .distinct()

        // Multi-provider repository manifest (repo.json, index.json, scrapers manifest, pluginLists, .cs3/.js manifest)
        val isRepoOrScriptManifest = obj.containsKey("pluginLists") ||
            obj.containsKey("scrapers") ||
            obj.containsKey("plugins") ||
            obj.containsKey("sources") ||
            obj.containsKey("providers") ||
            obj.containsKey("addons") ||
            obj.containsKey("extractors") ||
            rawType.equals("JS_PLUGIN", ignoreCase = true) ||
            rawType.equals(AddonManifest.TYPE_PROVIDER_REPO, ignoreCase = true) ||
            ((obj.containsKey("internalName") || obj.containsKey("tvTypes")) && !obj.containsKey("resources")) ||
            ((obj.containsKey("bundleUrl") || obj.containsKey("scriptUrl") || obj.containsKey("filename") || obj.containsKey("file")) && !obj.containsKey("endpoints"))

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
            val detectedMaintainer = extractMaintainer(obj, sourceUrl).ifBlank { parsed.maintainer }
            val detectedEco = AddonEcosystem.detect(
                explicitEcosystem = explicitEcosystem.ifBlank { parsed.ecosystem },
                type = parsed.type,
                id = parsed.id,
                name = parsed.name,
                description = parsed.description,
                baseUrl = parsed.baseUrl,
                sourceUrl = sourceUrl,
                maintainer = detectedMaintainer,
            )
            val enrichedCaps = buildList {
                addAll(parsed.capabilities)
                if (parsed.endpoints.streamPath.isNotBlank() && none { it.equals("stream", ignoreCase = true) }) {
                    add("stream")
                }
            }
            val detectedNsfw = extractNsfwFlag(obj) || parsed.isNsfw
            val parsedHomeRows = parseHomeRows(obj["homeRows"]).ifEmpty { parsed.homeRows }
            val parsedImageHeaders = parseStringMap(obj["imageHeaders"]).ifEmpty { parsed.imageHeaders }
            val parsedDefaultReferer = ((obj["defaultReferer"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty())
                .ifBlank { parsed.defaultReferer }
            val parsedDefaultOrigin = ((obj["defaultOrigin"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty())
                .ifBlank { parsed.defaultOrigin }
            val parsedRequiresReferer = ((obj["requiresReferer"] as? JsonPrimitive)?.booleanOrNull) ?: parsed.requiresReferer
            val parsedContentType = ((obj["contentType"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty())
                .ifBlank { parsed.contentType }
            return AddonValidator.validateManifest(
                parsed.copy(
                    ecosystem = detectedEco.key,
                    providers = mergedProviders,
                    capabilities = enrichedCaps,
                    maintainer = detectedMaintainer,
                    isNsfw = detectedNsfw,
                    contentType = parsedContentType,
                    homeRows = parsedHomeRows,
                    defaultReferer = parsedDefaultReferer,
                    defaultOrigin = parsedDefaultOrigin,
                    imageHeaders = parsedImageHeaders,
                    requiresReferer = parsedRequiresReferer,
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
            val detectedMaintainer = extractMaintainer(obj, sourceUrl).ifBlank { parsed.maintainer }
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
                        maintainer = detectedMaintainer,
                    ).key,
                    providers = if (parsed.providers.isNotEmpty()) parsed.providers else combinedProviders,
                    maintainer = detectedMaintainer,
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
                    "This addon manifest has no server baseUrl inside the file. Install it via its manifest.json URL, or add \"baseUrl\" to the JSON.",
                ),
            )

        val resources = parseStremioResources(obj["resources"])
        val resourceSpecs = parseStremioResourceSpecs(obj["resources"])
        val types = parseStringArray(obj["types"]).map { it.lowercase(Locale.ROOT) }
        val idPrefixes = parseStringArray(obj["idPrefixes"])
        val catalogs = parseStremioCatalogs(obj["catalogs"])
        val configFields = parseConfigFields(obj["config"] ?: obj["settings"])
        val behaviorHints = obj["behaviorHints"] as? JsonObject
        val isConfigurable = (behaviorHints?.get("configurable") as? JsonPrimitive)?.booleanOrNull == true
        val isConfigRequired = (behaviorHints?.get("configurationRequired") as? JsonPrimitive)?.booleanOrNull == true
        val querySuffix = extractStremioQuerySuffix(obj, sourceUrl)
        val maintainer = extractMaintainer(obj, sourceUrl)
        val isNsfw = extractNsfwFlag(obj)

        val detectedEcosystem = AddonEcosystem.detect(
            explicitEcosystem = explicitEcosystem,
            type = AddonManifest.TYPE_STREMIO_HTTP,
            id = id,
            name = name,
            description = description,
            baseUrl = resolvedBaseUrl,
            sourceUrl = sourceUrl,
            maintainer = maintainer,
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
            configFields = configFields,
            supportsDirectDownload = true,
            stremioResources = resources,
            stremioResourceSpecs = resourceSpecs,
            stremioTypes = types,
            stremioCatalogs = catalogs,
            stremioIdPrefixes = idPrefixes,
            stremioConfigurable = isConfigurable,
            stremioConfigurationRequired = isConfigRequired,
            stremioQuerySuffix = querySuffix,
            logoUrl = logoUrl,
            maintainer = maintainer,
            isNsfw = isNsfw,
        )

        return AddonValidator.validateManifest(manifest)
    }

    private fun parseProviderArrayRepository(
        array: JsonArray,
        sourceUrl: String,
        ecosystemHint: String,
    ): Result<AddonManifest> {
        val baseFromSource = sourceUrl.takeIf { it.isNotBlank() }?.let {
            AddonValidator.validateAddonEndpointUrl(stripManifestSuffix(it))?.trimEnd('/')
        }
        val repoMaintainer = extractMaintainerFromUrl(sourceUrl)
        val looksLikeLegado = array.any { elem ->
            val obj = elem as? JsonObject ?: return@any false
            obj.containsKey("bookSourceUrl") && (obj.containsKey("ruleSearch") || obj.containsKey("ruleContent") || obj.containsKey("bookSourceName"))
        }
        val looksLikeKeiyoushiOrAniyomi = !looksLikeLegado && array.any { elem ->
            val obj = elem as? JsonObject ?: return@any false
            obj.containsKey("pkg") && (obj.containsKey("apk") || obj.containsKey("sources"))
        }
        val looksLikeMangayomi = !looksLikeLegado && !looksLikeKeiyoushiOrAniyomi && array.any { elem ->
            val obj = elem as? JsonObject ?: return@any false
            obj.containsKey("sourceCodeUrl") && (
                obj.containsKey("name") ||
                    obj.containsKey("typeCode") ||
                    obj.containsKey("itemType") ||
                    obj.containsKey("apiUrl") ||
                    obj.containsKey("lang")
                )
        }
        val parsedProviders = when {
            looksLikeLegado -> parseLegadoBookSourceEntries(array, repoMaintainer)
            looksLikeKeiyoushiOrAniyomi -> parseKeiyoushiAniyomiEntries(array, baseFromSource.orEmpty(), sourceUrl, repoMaintainer)
            looksLikeMangayomi -> parseMangayomiEntries(array, baseFromSource.orEmpty(), repoMaintainer)
            else -> parseProviderEntries(array, baseFromSource.orEmpty(), repoMaintainer, ecosystemHint)
        }
        if (parsedProviders.isEmpty()) {
            return Result.failure(IllegalArgumentException("Provider list is empty or contains no valid providers."))
        }

        val firstProviderHostUrl = parsedProviders.firstNotNullOfOrNull { entry ->
            entry.sourceUrl.toHttpUrlOrNull()?.let { url -> "${url.scheme}://${url.host}" }
        }
        val baseUrl = baseFromSource ?: firstProviderHostUrl ?: "https://addons.aperture.local"

        val hasCs3 = parsedProviders.any { it.format == "cs3" }
        val hasJs = parsedProviders.any { it.format == "js" }
        val hasApk = parsedProviders.any { it.format == "apk" } || looksLikeKeiyoushiOrAniyomi
        val detectedEco = AddonEcosystem.detect(
            explicitEcosystem = ecosystemHint.ifBlank {
                when {
                    hasApk || looksLikeMangayomi -> AddonEcosystem.OTHERS.key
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
            maintainer = repoMaintainer,
        )

        val derivedName = sourceUrl.toHttpUrlOrNull()?.let { url ->
            val seg = url.pathSegments.lastOrNull {
                it.isNotBlank() &&
                    !it.equals("plugins.json", true) &&
                    !it.equals("providers.json", true) &&
                    !it.equals("manifest.json", true) &&
                    !it.equals("repo.json", true) &&
                    !it.equals("index.json", true) &&
                    !it.equals("index.min.json", true)
            }
            seg?.substringBeforeLast('.')?.replace('-', ' ')?.replace('_', ' ')?.replaceFirstChar { it.uppercase() }
                ?: "${detectedEco.displayName} (${url.host})"
        } ?: "${detectedEco.displayName} Providers (${parsedProviders.size})"

        val derivedId = buildStableId(
            seed = sourceUrl.ifBlank { "${detectedEco.key}.${parsedProviders.first().id}" },
            prefix = detectedEco.key,
        )

        val capabilities = buildList {
            if (parsedProviders.any { "novel" in it.types || it.scriptFormat == "lnreader" || it.scriptFormat == "legado" }) add("novel")
            if (parsedProviders.any { "manga" in it.types || "pages" in it.capabilities || it.contentType.equals("manga", true) }) add("manga")
            if (parsedProviders.any { "pages" in it.capabilities }) add("pages")
            if (parsedProviders.any { "content" in it.capabilities }) add("content")
            if (parsedProviders.any { t -> t.types.any { it.equals("sports", true) || it.equals("sport", true) || it.equals("live", true) || it.equals("iptv", true) || it.equals("highlights", true) || it.equals("highlight", true) } }) add("sports")
            if (parsedProviders.any { p ->
                    val isReadingOnly = p.scriptFormat == "lnreader" ||
                        p.scriptFormat == "legado" ||
                        p.contentType.equals("manga", true) ||
                        p.contentType.equals("novel", true) ||
                        ("manga" in p.types && p.types.none { it in setOf("movie", "series", "tv", "anime", "video", "sports", "live") }) ||
                        ("novel" in p.types && p.types.none { it in setOf("movie", "series", "tv", "anime", "video", "sports", "live") })
                    !isReadingOnly
                }
            ) {
                add("stream")
            }
            add("providers")
        }.distinct()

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
                capabilities = capabilities,
                providers = parsedProviders,
                supportsDirectDownload = true,
                maintainer = repoMaintainer,
                isNsfw = parsedProviders.any { it.isNsfw },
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
            ?.replace("%size%", "128")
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
            val rawObjType = (obj["type"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val format = detectProviderFormat(
                urlOrPath = singleScriptUrl.ifBlank { sourceUrl },
                streamPath = "",
                entryType = rawObjType,
                entryEcosystem = explicitEcosystem,
                parentEcosystem = explicitEcosystem,
                hasEndpoints = obj.containsKey("endpoints"),
                hasStremioKeys = obj.containsKey("resources") || obj.containsKey("catalogs"),
            )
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
        val parsedExtractors = parseExtractors(obj["extractors"], inferredBaseUrl)
        val parsedConfigFields = parseConfigFields(obj["config"] ?: obj["settings"] ?: obj["userConfig"])
        val hasExtractors = parsedExtractors.isNotEmpty()

        val repoMaintainer = extractMaintainer(obj, sourceUrl)
        val detectedEco = AddonEcosystem.detect(
            explicitEcosystem = explicitEcosystem.ifBlank {
                when {
                    hasExtractors -> AddonEcosystem.ZANGETSU.key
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
            maintainer = repoMaintainer,
        )

        val validBase = AddonValidator.validateAddonEndpointUrl(inferredBaseUrl)?.trimEnd('/')
            ?: effectiveProviders.firstNotNullOfOrNull { p ->
                p.sourceUrl.toHttpUrlOrNull()?.let { "${it.scheme}://${it.host}" }
            }
            ?: pluginListUrls.firstNotNullOfOrNull { listUrl ->
                listUrl.toHttpUrlOrNull()?.let { "${it.scheme}://${it.host}" }
            }
            ?: "https://addons.aperture.local"

        val isNsfw = extractNsfwFlag(obj)
        val repoTypes = (parseStringArray(obj["types"]) + parseStringArray(obj["tvTypes"]))
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() }
            .distinct()
        val repoCatalogs = parseStremioCatalogs(obj["catalogs"])
        val declaredCaps = parseStringArray(obj["capabilities"]).map { it.trim().lowercase(Locale.ROOT) }
        val parsedContentType = (obj["contentType"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val parsedHomeRows = parseHomeRows(obj["homeRows"])
        val parsedDefaultReferer = (obj["defaultReferer"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val parsedDefaultOrigin = (obj["defaultOrigin"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val parsedImageHeaders = parseStringMap(obj["imageHeaders"])
        val parsedRequiresReferer = (obj["requiresReferer"] as? JsonPrimitive)?.booleanOrNull ?: false

        val normalizedCaps = if (declaredCaps.isNotEmpty()) {
            declaredCaps.distinct()
        } else {
            buildList {
                val lowerContent = parsedContentType.lowercase(Locale.ROOT)
                val hasManga = lowerContent == "manga" || repoTypes.any { it in setOf("manga", "manhwa", "manhua", "comic") } ||
                    effectiveProviders.any { p -> p.contentType.equals("manga", true) || "pages" in p.capabilities || "manga" in p.types }
                val hasNovel = lowerContent == "novel" || repoTypes.any { it in setOf("novel", "lightnovel", "webnovel") } ||
                    effectiveProviders.any { p -> p.contentType.equals("novel", true) || "content" in p.capabilities || "novel" in p.types }
                if (hasManga) {
                    add("manga")
                    add("pages")
                }
                if (hasNovel) {
                    add("novel")
                    add("content")
                }
                if (!hasManga && !hasNovel) add("stream")
                add("providers")
                if (repoCatalogs.isNotEmpty()) add("catalog")
                if (repoTypes.any { it in setOf("sport", "sports", "live", "iptv", "highlight", "highlights") }) add("sports")
            }.distinct()
        }

        val normalizedContentType = parsedContentType.ifBlank {
            when {
                "pages" in normalizedCaps && "content" !in normalizedCaps -> "manga"
                "content" in normalizedCaps && "pages" !in normalizedCaps -> "novel"
                else -> ""
            }
        }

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
                capabilities = normalizedCaps,
                providers = effectiveProviders,
                extractors = parsedExtractors,
                configFields = parsedConfigFields,
                pluginLists = pluginListUrls,
                supportsDirectDownload = true,
                stremioTypes = repoTypes,
                stremioCatalogs = repoCatalogs,
                logoUrl = logoUrl,
                maintainer = repoMaintainer,
                isNsfw = isNsfw,
                contentType = normalizedContentType,
                homeRows = parsedHomeRows,
                defaultReferer = parsedDefaultReferer,
                defaultOrigin = parsedDefaultOrigin,
                imageHeaders = parsedImageHeaders,
                requiresReferer = parsedRequiresReferer,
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
            if (rawScript.contains("manga", ignoreCase = true) || rawScript.contains("findChapters", ignoreCase = false)) add("manga")
            if (rawScript.contains("novel", ignoreCase = true) || rawScript.contains("parseNovel", ignoreCase = false) || rawScript.contains("parseChapter", ignoreCase = false)) add("novel")
            if (rawScript.contains("sport", ignoreCase = true) || rawScript.contains("highlight", ignoreCase = true) || rawScript.contains("livestream", ignoreCase = true) || rawScript.contains("iptv", ignoreCase = true)) add("sports")
        }.distinct().ifEmpty { listOf("movie", "series") }

        val detectedScriptFormat = detectJsScriptFormat(rawScript, ecosystemHint)

        val baseFromSource = sourceUrl.takeIf { it.isNotBlank() }?.let {
            AddonValidator.validateAddonEndpointUrl(stripManifestSuffix(it))?.trimEnd('/')
        } ?: "https://addons.aperture.local"

        val maintainerMatch = Regex("""(?:@author|author\s*:)\s*['"]?([^\r\n'"]+)['"]?""", RegexOption.IGNORE_CASE)
            .find(rawScript)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            .ifBlank { extractMaintainerFromUrl(sourceUrl) }

        val eco = AddonEcosystem.detect(
            explicitEcosystem = ecosystemHint.ifBlank {
                when (detectedScriptFormat) {
                    "zangetsu" -> AddonEcosystem.ZANGETSU.key
                    "sora", "lnreader" -> AddonEcosystem.OTHERS.key
                    else -> AddonEcosystem.NUVIO.key
                }
            },
            type = AddonManifest.TYPE_PROVIDER_REPO,
            id = resolvedId,
            name = resolvedName,
            description = descMatch,
            baseUrl = baseFromSource,
            sourceUrl = sourceUrl,
            maintainer = maintainerMatch,
        )

        val safeSource = AddonValidator.validateAddonEndpointUrl(sourceUrl).orEmpty()

        val explicitCapsMatch = Regex("""capabilities\s*:\s*\[([^\]]*)\]""", RegexOption.IGNORE_CASE)
            .find(rawScript)?.groupValues?.getOrNull(1)
        val explicitCaps = explicitCapsMatch
            ?.let { inner ->
                Regex("""["']([^"']+)["']""").findAll(inner).map { it.groupValues[1].trim().lowercase(Locale.ROOT) }.toList()
            }.orEmpty()
        val explicitContentType = Regex("""contentType\s*:\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            .find(rawScript)?.groupValues?.getOrNull(1)?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val explicitDefaultReferer = Regex("""defaultReferer\s*:\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            .find(rawScript)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val explicitDefaultOrigin = Regex("""defaultOrigin\s*:\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            .find(rawScript)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val explicitRequiresReferer = Regex("""requiresReferer\s*:\s*(true|false)""", RegexOption.IGNORE_CASE)
            .find(rawScript)?.groupValues?.getOrNull(1)?.equals("true", ignoreCase = true) ?: false

        // Validate explicitly declared capabilities against actual exported functions on install.
        if (explicitCaps.isNotEmpty()) {
            AddonCapabilityValidator.validateCapabilitiesForScript(
                scriptCode = rawScript,
                declaredCapabilities = explicitCaps,
                addonName = resolvedName,
            ).getOrElse { return Result.failure(it) }
        }

        val resolvedCapabilities = if (explicitCaps.isNotEmpty()) {
            explicitCaps.distinct()
        } else {
            buildList {
                val hasPagesFn = AddonCapabilityValidator.isFunctionExported(rawScript, "getPages") ||
                    AddonCapabilityValidator.isFunctionExported(rawScript, "getPageList") ||
                    AddonCapabilityValidator.isFunctionExported(rawScript, "findChapterPages")
                val hasChaptersFn = AddonCapabilityValidator.isFunctionExported(rawScript, "getChapters") ||
                    AddonCapabilityValidator.isFunctionExported(rawScript, "findChapters") ||
                    AddonCapabilityValidator.isFunctionExported(rawScript, "extractChapters")
                val hasContentFn = AddonCapabilityValidator.isFunctionExported(rawScript, "getChapterContent") ||
                    AddonCapabilityValidator.isFunctionExported(rawScript, "parseChapter")
                if (hasPagesFn) add("pages")
                if (hasChaptersFn) add("chapters")
                if (hasContentFn) add("content")
                if (detectedScriptFormat == "lnreader" || "novel" in detectedTypes) add("novel")
                if ("manga" in detectedTypes || hasPagesFn) add("manga")
                if ("sports" in detectedTypes) add("sports")
                if (detectedScriptFormat != "lnreader" && "pages" !in this && "content" !in this) add("stream")
                add("providers")
            }.distinct()
        }

        val resolvedContentType = explicitContentType.ifBlank {
            when {
                "pages" in resolvedCapabilities -> "manga"
                "content" in resolvedCapabilities -> "novel"
                detectedScriptFormat == "lnreader" -> "novel"
                else -> ""
            }
        }

        val finalTypes = when (resolvedContentType) {
            "manga" -> (listOf("manga") + detectedTypes.filter { it == "manga" }).distinct()
            "novel" -> (listOf("novel") + detectedTypes.filter { it == "novel" }).distinct()
            else -> detectedTypes
        }

        val provider = AddonProviderEntry(
            id = resolvedId,
            name = resolvedName.take(64),
            types = finalTypes,
            languages = listOf("en"),
            sourceUrl = safeSource,
            format = "js",
            scriptFormat = detectedScriptFormat,
            description = descMatch.ifBlank { "JavaScript provider ($detectedScriptFormat)" },
            isEnabled = true,
            inlineScript = rawScript,
            maintainer = maintainerMatch,
            contentType = resolvedContentType,
            capabilities = resolvedCapabilities,
            defaultReferer = explicitDefaultReferer,
            defaultOrigin = explicitDefaultOrigin,
            requiresReferer = explicitRequiresReferer,
        )

        return AddonValidator.validateManifest(
            AddonManifest(
                id = resolvedId,
                name = resolvedName.take(80),
                version = versionMatch.ifBlank { "1.0.0" }.take(32),
                description = descMatch.ifBlank { "JavaScript provider ($detectedScriptFormat) in ${eco.displayName} mode." }.take(240),
                type = AddonManifest.TYPE_PROVIDER_REPO,
                ecosystem = eco.key,
                baseUrl = baseFromSource,
                websiteUrl = safeSource,
                capabilities = resolvedCapabilities,
                providers = listOf(provider),
                supportsDirectDownload = true,
                maintainer = maintainerMatch,
                contentType = resolvedContentType,
                defaultReferer = explicitDefaultReferer,
                defaultOrigin = explicitDefaultOrigin,
                requiresReferer = explicitRequiresReferer,
            ),
        )
    }

    private fun parseM3uPlaylist(
        rawPlaylist: String,
        sourceUrl: String,
        ecosystemHint: String,
    ): Result<AddonManifest> {
        val entries = M3uPlaylistParser.parseEntries(rawPlaylist, sourceUrl)
        if (entries.isEmpty()) {
            return Result.failure(
                IllegalArgumentException("Playlist contains no valid HTTP/HTTPS live or video streams."),
            )
        }
        val derivedName = M3uPlaylistParser.derivePlaylistName(sourceUrl)
            .ifBlank {
                if (entries.size == 1) entries.first().title else "Sports Live Playlist"
            }
            .take(80)
        val resolvedId = buildStableId(sourceUrl.ifBlank { derivedName }, prefix = "sports.m3u")
        val safeSource = AddonValidator.validateAddonEndpointUrl(sourceUrl).orEmpty()
        val baseUrl = safeSource.toHttpUrlOrNull()?.let { "${it.scheme}://${it.host}" }
            ?: "https://addons.aperture.local"
        val liveCount = entries.count { it.isLive && !it.isHighlight && !it.isReplay }
        val highlightCount = entries.count { it.isHighlight || it.isReplay }
        val descParts = buildList {
            if (liveCount > 0) add("$liveCount live")
            if (highlightCount > 0) add("$highlightCount highlights/replays")
            if (isEmpty()) add("${entries.size} streams")
        }
        val description = "Sports M3U playlist (${descParts.joinToString(", ")}).".take(240)
        val firstLogo = entries.firstOrNull { it.logoUrl.isNotBlank() }?.logoUrl.orEmpty()
        val provider = AddonProviderEntry(
            id = resolvedId,
            name = derivedName.take(64),
            types = listOf("sports", "live", "highlights"),
            languages = listOf("en"),
            sourceUrl = safeSource,
            format = "m3u",
            scriptFormat = "m3u",
            logoUrl = firstLogo,
            description = description,
            isEnabled = true,
            inlineScript = rawPlaylist.take(AddonValidator.MAX_INLINE_SCRIPT_CHARS),
        )
        val eco = ecosystemHint.trim().ifBlank { AddonEcosystem.APERTURE.key }
        return AddonValidator.validateManifest(
            AddonManifest(
                id = resolvedId,
                name = derivedName,
                version = "1.0.0",
                description = description,
                type = AddonManifest.TYPE_IPTV_M3U,
                ecosystem = eco,
                baseUrl = baseUrl,
                websiteUrl = safeSource,
                capabilities = listOf("sports", "live", "highlights", "iptv", "stream"),
                providers = listOf(provider),
                logoUrl = firstLogo,
                supportsDirectDownload = false,
            ),
        )
    }

    internal fun detectJsScriptFormat(rawScript: String, ecosystemHint: String = ""): String {
        val hint = ecosystemHint.trim().lowercase(Locale.ROOT)
        return when {
            rawScript.contains("popularNovels", false) ||
                rawScript.contains("parseNovel", false) ||
                rawScript.contains("parseChapter", false) -> "lnreader"
            rawScript.contains("findEpisodeServer", false) ||
                rawScript.contains("findChapterPages", false) ||
                (rawScript.contains("findEpisodes", false) && rawScript.contains("search(", false)) -> "seanime"
            rawScript.contains("extractEpisodes", false) ||
                rawScript.contains("extractChapters", false) ||
                rawScript.contains("extractStreamUrl", false) ||
                rawScript.contains("searchResults", false) -> "sora"
            rawScript.contains("getVideoSources", false) &&
                (rawScript.contains("getInfo", false) || rawScript.contains("getDetail", false)) -> "zangetsu"
            rawScript.contains("getStreams", false) -> "nuvio"
            hint.contains("zangetsu") -> "zangetsu"
            hint.contains("sora") -> "sora"
            hint.contains("seanime") -> "seanime"
            hint.contains("lnreader") -> "lnreader"
            else -> "nuvio"
        }
    }

    private fun looksLikeJavaScriptPlugin(trimmed: String, sourceUrl: String): Boolean {
        val cleanSource = sourceUrl.substringBefore('?').substringBefore('#')
        if (cleanSource.endsWith(".js", ignoreCase = true) && !trimmed.startsWith("{") && !trimmed.startsWith("[")) {
            return true
        }
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) return false
        return trimmed.contains("getStreams", ignoreCase = false) ||
            trimmed.contains("getVideoSources", ignoreCase = false) ||
            trimmed.contains("extractEpisodes", ignoreCase = false) ||
            trimmed.contains("extractChapters", ignoreCase = false) ||
            trimmed.contains("findEpisodes", ignoreCase = false) ||
            trimmed.contains("findChapters", ignoreCase = false) ||
            trimmed.contains("findChapterPages", ignoreCase = false) ||
            trimmed.contains("getChapters", ignoreCase = false) ||
            trimmed.contains("getPages", ignoreCase = false) ||
            trimmed.contains("getPageList", ignoreCase = false) ||
            trimmed.contains("getPopular", ignoreCase = false) ||
            trimmed.contains("getLatestUpdates", ignoreCase = false) ||
            trimmed.contains("extends MProvider", ignoreCase = false) ||
            trimmed.contains("class DefaultExtension", ignoreCase = false) ||
            trimmed.contains("popularNovels", ignoreCase = false) ||
            trimmed.contains("parseChapter", ignoreCase = false) ||
            trimmed.contains("module.exports", ignoreCase = false) ||
            trimmed.contains("exports.", ignoreCase = false) ||
            trimmed.contains("async function", ignoreCase = false) ||
            trimmed.contains("function ", ignoreCase = false) ||
            trimmed.startsWith("//") ||
            trimmed.startsWith("/*")
    }

    private fun parseLegadoBookSourceEntries(
        arr: JsonArray,
        defaultMaintainer: String,
    ): List<AddonProviderEntry> {
        return arr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val name = (obj["bookSourceName"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val url = (obj["bookSourceUrl"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (name.isEmpty() && url.isEmpty()) return@mapNotNull null
            val safeUrl = AddonValidator.validateAddonEndpointUrl(url).orEmpty()
            val group = (obj["bookSourceGroup"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val enabled = (obj["enabled"] as? JsonPrimitive)?.booleanOrNull ?: true
            val isNsfw = extractNsfwFlag(obj) || group.contains("18+", true) || group.contains("nsfw", true)
            AddonProviderEntry(
                id = buildStableId(url.ifBlank { name }, prefix = "legado"),
                name = name.ifBlank { url }.take(64),
                types = listOf("novel"),
                languages = listOf("en"),
                sourceUrl = safeUrl,
                format = "legado",
                scriptFormat = "legado",
                description = group.ifBlank { "Legado book source descriptor" }.take(240),
                isEnabled = enabled,
                maintainer = defaultMaintainer,
                isNsfw = isNsfw,
                contentType = "novel",
                capabilities = listOf("novel", "content"),
            )
        }.distinctBy { it.id }
    }

    private fun parseMangayomiEntries(
        arr: JsonArray,
        fallbackBaseUrl: String,
        defaultMaintainer: String,
    ): List<AddonProviderEntry> {
        return arr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val rawName = (obj["name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val rawId = (obj["id"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val rawSourceCodeUrl = (obj["sourceCodeUrl"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val rawBaseUrl = ((obj["baseUrl"] as? JsonPrimitive)?.contentOrNull
                ?: (obj["apiUrl"] as? JsonPrimitive)?.contentOrNull)
                ?.trim()
                .orEmpty()
            if (rawName.isEmpty() && rawSourceCodeUrl.isEmpty() && rawBaseUrl.isEmpty()) return@mapNotNull null

            val resolvedCodeUrl = resolveRelativeOrAbsoluteUrl(rawSourceCodeUrl, fallbackBaseUrl).orEmpty()
            val resolvedSiteUrl = AddonValidator.validateAddonEndpointUrl(rawBaseUrl).orEmpty()
            val finalSourceUrl = resolvedCodeUrl.ifBlank { resolvedSiteUrl }.ifBlank { fallbackBaseUrl }
            val lang = (obj["lang"] as? JsonPrimitive)?.contentOrNull?.trim()?.lowercase(Locale.ROOT).orEmpty()
            val version = (obj["version"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val iconUrl = (obj["iconUrl"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val isNsfw = extractNsfwFlag(obj)
            val isEnabled = (obj["enabled"] as? JsonPrimitive)?.booleanOrNull ?: true

            val typeCodeInt = (obj["typeCode"] as? JsonPrimitive)?.intOrNull
                ?: (obj["itemType"] as? JsonPrimitive)?.intOrNull
            val typeCodeStr = ((obj["typeCode"] as? JsonPrimitive)?.contentOrNull
                ?: (obj["itemType"] as? JsonPrimitive)?.contentOrNull)
                ?.trim()
                ?.lowercase(Locale.ROOT)
                .orEmpty()
            val isMangaBool = (obj["isManga"] as? JsonPrimitive)?.booleanOrNull
            val sourceCodeLang = (obj["sourceCodeLanguage"] as? JsonPrimitive)?.intOrNull
            val sourceCodeLangStr = (obj["sourceCodeLanguage"] as? JsonPrimitive)?.contentOrNull?.trim()?.lowercase(Locale.ROOT).orEmpty()
            val isJsCode = sourceCodeLang == 1 ||
                sourceCodeLangStr == "javascript" ||
                sourceCodeLangStr == "js" ||
                resolvedCodeUrl.substringBefore('?').substringBefore('#').endsWith(".js", ignoreCase = true)

            val inferredTypes = when {
                typeCodeInt == 0 || typeCodeStr == "manga" || typeCodeStr == "manhwa" ||
                    typeCodeStr == "manhua" || typeCodeStr == "comic" -> listOf("manga")
                typeCodeInt == 2 || typeCodeStr == "novel" || typeCodeStr == "lightnovel" ||
                    typeCodeStr == "webnovel" -> listOf("novel")
                typeCodeInt == 3 || typeCodeStr.contains("movie") || typeCodeStr.contains("series") ||
                    typeCodeStr == "tv" || typeCodeStr == "video" ->
                    listOf("movie", "series")
                typeCodeInt == 1 || typeCodeStr == "anime" -> listOf("anime")
                isMangaBool == false -> listOf("anime")
                else -> listOf("manga")
            }

            val entryFormat = if (isJsCode) "js" else "mangayomi"
            val descText = buildString {
                if (version.isNotBlank()) append("v$version")
                if (resolvedSiteUrl.isNotBlank()) {
                    if (isNotEmpty()) append(" • ")
                    append(resolvedSiteUrl.removePrefix("https://").removePrefix("http://"))
                }
                if (isEmpty()) append("Mangayomi extension descriptor")
            }

            val stableId = sanitizeIdToken(rawId).ifBlank {
                buildStableId(resolvedCodeUrl.ifBlank { rawBaseUrl }.ifBlank { rawName }, prefix = "mangayomi")
            }

            val entryContentType = when {
                "novel" in inferredTypes -> "novel"
                "manga" in inferredTypes -> "manga"
                else -> ""
            }
            val entryCapabilities = when {
                isJsCode && entryContentType == "manga" -> listOf("manga", "chapters", "pages")
                isJsCode && entryContentType == "novel" -> listOf("novel", "chapters", "content")
                entryContentType == "manga" -> listOf("manga")
                entryContentType == "novel" -> listOf("novel")
                else -> emptyList()
            }

            AddonProviderEntry(
                id = stableId,
                name = rawName.ifBlank { stableId }.take(64),
                types = inferredTypes,
                languages = if (lang.isNotBlank()) listOf(lang) else emptyList(),
                sourceUrl = finalSourceUrl,
                format = entryFormat,
                scriptFormat = "mangayomi",
                logoUrl = iconUrl,
                description = descText.take(240),
                isEnabled = isEnabled,
                maintainer = extractMaintainer(obj, finalSourceUrl).ifBlank { defaultMaintainer },
                isNsfw = isNsfw,
                contentType = entryContentType,
                capabilities = entryCapabilities,
            )
        }.distinctBy { it.id }
    }

    private fun parseKeiyoushiAniyomiEntries(
        arr: JsonArray,
        fallbackBaseUrl: String,
        sourceUrl: String,
        defaultMaintainer: String,
    ): List<AddonProviderEntry> {
        val isMangaSource = sourceUrl.contains("keiyoushi", ignoreCase = true) ||
            sourceUrl.contains("tachiyomi", ignoreCase = true) ||
            sourceUrl.contains("manga", ignoreCase = true)
        return arr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val rawName = (obj["name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val cleanName = listOf(
                "Tachiyomi:", "TachiyomiSY:", "TachiyomiJ2K:", "TachiyomiAZ:",
                "Aniyomi:", "Mihon:", "Komikku:", "Animiru:", "Anikku:", "Kuukiyomi:",
            ).fold(rawName) { acc, prefix ->
                if (acc.startsWith(prefix, ignoreCase = true)) acc.substring(prefix.length).trim() else acc
            }.ifBlank { rawName }
            val pkg = (obj["pkg"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val apk = (obj["apk"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val lang = (obj["lang"] as? JsonPrimitive)?.contentOrNull?.trim()?.lowercase(Locale.ROOT).orEmpty()
            val version = (obj["version"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val nsfwFlag = extractNsfwFlag(obj)
            val sources = obj["sources"] as? JsonArray
            val sourceObjects = sources?.mapNotNull { it as? JsonObject }.orEmpty()
            val firstSourceObj = sourceObjects.firstOrNull()
            val firstSourceBase = (firstSourceObj?.get("baseUrl") as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val sourceLangs = sourceObjects.mapNotNull { srcObj ->
                (srcObj["lang"] as? JsonPrimitive)?.contentOrNull?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
            }

            if (cleanName.isEmpty() && pkg.isEmpty()) return@mapNotNull null

            val isAnimePkg = pkg.contains("animeextension", ignoreCase = true) ||
                (!isMangaSource && (
                    rawName.startsWith("Aniyomi:", ignoreCase = true) ||
                        rawName.startsWith("Animiru:", ignoreCase = true) ||
                        rawName.startsWith("Anikku:", ignoreCase = true) ||
                        rawName.startsWith("Kuukiyomi:", ignoreCase = true)
                    ))
            val isNovelPkg = pkg.contains("novel", ignoreCase = true) ||
                sourceUrl.contains("novel", ignoreCase = true)
            val inferredTypes = when {
                isNovelPkg -> listOf("novel")
                isAnimePkg -> listOf("anime")
                isMangaSource || pkg.contains("tachiyomi.extension", ignoreCase = true) -> listOf("manga")
                else -> listOf("manga")
            }

            val apkDownloadUrl = if (apk.isNotBlank() && fallbackBaseUrl.isNotBlank()) {
                val repoRoot = fallbackBaseUrl.trimEnd('/')
                resolveRelativeOrAbsoluteUrl("apk/$apk", repoRoot)
                    ?: resolveRelativeOrAbsoluteUrl(apk, repoRoot)
            } else {
                null
            }
            val resolvedUrl = AddonValidator.validateAddonEndpointUrl(firstSourceBase)
                ?: apkDownloadUrl
                ?: fallbackBaseUrl
            val iconUrl = if (pkg.isNotBlank() && fallbackBaseUrl.isNotBlank()) {
                resolveRelativeOrAbsoluteUrl("icon/$pkg.png", fallbackBaseUrl.trimEnd('/')).orEmpty()
            } else {
                ""
            }
            val languages = (listOf(lang) + sourceLangs).filter { it.isNotBlank() }.distinct()
            val descText = buildString {
                if (version.isNotBlank()) append("v$version")
                if (sourceObjects.size > 1) {
                    if (isNotEmpty()) append(" • ")
                    append("${sourceObjects.size} sources")
                }
                if (firstSourceBase.isNotBlank()) {
                    if (isNotEmpty()) append(" • ")
                    append(firstSourceBase.removePrefix("https://").removePrefix("http://"))
                }
            }

            val entryContentType = when {
                "novel" in inferredTypes -> "novel"
                "manga" in inferredTypes -> "manga"
                else -> ""
            }
            AddonProviderEntry(
                id = pkg.ifBlank { cleanName.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9._-]+"), "-") },
                name = cleanName,
                types = inferredTypes,
                languages = languages,
                sourceUrl = resolvedUrl,
                format = "apk",
                logoUrl = iconUrl,
                description = descText,
                isEnabled = true,
                maintainer = defaultMaintainer,
                isNsfw = nsfwFlag,
                contentType = entryContentType,
                capabilities = if (entryContentType.isNotBlank()) listOf(entryContentType) else emptyList(),
            )
        }.distinctBy { it.id }
    }

    private fun parseProviderEntries(
        elem: JsonElement?,
        fallbackBaseUrl: String = "",
        defaultMaintainer: String = "",
        defaultEcosystem: String = "",
    ): List<AddonProviderEntry> {
        val arr = elem as? JsonArray ?: return emptyList()
        val protocolTypes = setOf(
            "rest_direct",
            "rest_embed",
            "stremio_http",
            "provider_repo",
            "js_plugin",
        )
        return arr.mapNotNull { entry ->
            when (entry) {
                is JsonPrimitive -> {
                    val label = entry.contentOrNull?.trim().orEmpty()
                    if (label.isEmpty()) null else AddonProviderEntry(
                        id = label.lowercase(Locale.ROOT),
                        name = label,
                        maintainer = defaultMaintainer,
                    )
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
                    val entryProtocolType = (entry["type"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                    val entryEcosystem = ((entry["ecosystem"] as? JsonPrimitive)?.contentOrNull
                        ?: (entry["platform"] as? JsonPrimitive)?.contentOrNull
                        ?: (entry["sourceType"] as? JsonPrimitive)?.contentOrNull
                        ?: (entry["client"] as? JsonPrimitive)?.contentOrNull)
                        ?.trim()
                        .orEmpty()
                    val pTypes = (parseStringArray(entry["types"]) +
                        parseStringArray(entry["tvTypes"]) +
                        parseStringArray(entry["supportedTypes"]) +
                        listOfNotNull(
                            entryProtocolType.takeIf {
                                it.isNotEmpty() && it.lowercase(Locale.ROOT) !in protocolTypes
                            },
                        ))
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
                        ?: (entry["file"] as? JsonPrimitive)?.contentOrNull
                        ?: (entry["filename"] as? JsonPrimitive)?.contentOrNull
                        ?: (entry["downloadUrl"] as? JsonPrimitive)?.contentOrNull
                        ?: (entry["manifestUrl"] as? JsonPrimitive)?.contentOrNull)
                        ?.trim()
                        .orEmpty()

                    val resolvedEntryUrl = resolveRelativeOrAbsoluteUrl(rawEntryUrl, fallbackBaseUrl).orEmpty()
                    val streamPath = (entry["streamPath"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                    val rawLogo = ((entry["logo"] as? JsonPrimitive)?.contentOrNull
                        ?: (entry["logoUrl"] as? JsonPrimitive)?.contentOrNull
                        ?: (entry["iconUrl"] as? JsonPrimitive)?.contentOrNull
                        ?: (entry["icon"] as? JsonPrimitive)?.contentOrNull)
                        ?.trim()
                        ?.replace("%size%", "128")
                        .orEmpty()
                    val logo = if (rawLogo.isNotEmpty()) {
                        resolveRelativeOrAbsoluteUrl(rawLogo, fallbackBaseUrl).orEmpty()
                    } else {
                        ""
                    }
                    val desc = (entry["description"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                    val enabledFlag = (entry["enabled"] as? JsonPrimitive)?.booleanOrNull
                        ?: (((entry["status"] as? JsonPrimitive)?.intOrNull ?: 1) != 0)
                    val explicitFormat = (entry["format"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                    val hasEndpoints = entry.containsKey("endpoints")
                    val hasStremioKeys = entry.containsKey("resources") ||
                        entry.containsKey("catalogs") ||
                        entry.containsKey("idPrefixes")
                    val detectedFormat = explicitFormat.ifBlank {
                        detectProviderFormat(
                            urlOrPath = resolvedEntryUrl.ifBlank { rawEntryUrl },
                            streamPath = streamPath,
                            entryType = entryProtocolType,
                            entryEcosystem = entryEcosystem,
                            parentEcosystem = defaultEcosystem,
                            hasEndpoints = hasEndpoints,
                            hasStremioKeys = hasStremioKeys,
                        )
                    }
                    val explicitScriptFormat = (entry["scriptFormat"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                    val detectedScriptFormat = explicitScriptFormat.ifBlank {
                        if (detectedFormat == "js" && rawEntryUrl.replace('\\', '/').startsWith("providers/", ignoreCase = true)) {
                            "zangetsu"
                        } else {
                            ""
                        }
                    }
                    val entryMaintainer = extractMaintainer(entry, resolvedEntryUrl).ifBlank { defaultMaintainer }
                    val entryNsfw = extractNsfwFlag(entry)
                    val entryContentType = (entry["contentType"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                    val entryCapabilities = parseStringArray(entry["capabilities"]).map { it.trim().lowercase(Locale.ROOT) }
                    val entryHomeRows = parseHomeRows(entry["homeRows"])
                    val entryDefaultReferer = (entry["defaultReferer"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                    val entryDefaultOrigin = (entry["defaultOrigin"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                    val entryImageHeaders = parseStringMap(entry["imageHeaders"])
                    val entryRequiresReferer = (entry["requiresReferer"] as? JsonPrimitive)?.booleanOrNull ?: false
                    val entrySha256 = ((entry["sha256"] as? JsonPrimitive)?.contentOrNull
                        ?: (entry["checksum"] as? JsonPrimitive)?.contentOrNull
                        ?: (entry["hash"] as? JsonPrimitive)?.contentOrNull)
                        ?.trim()
                        .orEmpty()

                    val routedTypes = buildList {
                        addAll(pTypes)
                        val lowerCt = entryContentType.lowercase(Locale.ROOT)
                        if (lowerCt == "manga" || "pages" in entryCapabilities) add("manga")
                        if (lowerCt == "novel" || "content" in entryCapabilities) add("novel")
                    }.distinct()

                    if (pId.isEmpty() && pName.isEmpty()) {
                        null
                    } else {
                        AddonProviderEntry(
                            id = pId.ifBlank { pName.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9._-]+"), "-") },
                            name = pName.ifBlank { pId },
                            types = routedTypes,
                            languages = pLangs,
                            sourceUrl = resolvedEntryUrl,
                            streamPath = streamPath,
                            format = detectedFormat,
                            scriptFormat = detectedScriptFormat,
                            logoUrl = logo,
                            description = desc,
                            isEnabled = enabledFlag,
                            maintainer = entryMaintainer,
                            isNsfw = entryNsfw,
                            contentType = entryContentType,
                            capabilities = entryCapabilities,
                            homeRows = entryHomeRows,
                            defaultReferer = entryDefaultReferer,
                            defaultOrigin = entryDefaultOrigin,
                            imageHeaders = entryImageHeaders,
                            requiresReferer = entryRequiresReferer,
                            sha256 = entrySha256,
                        )
                    }
                }
                else -> null
            }
        }.distinctBy { it.id.ifBlank { it.name.lowercase(Locale.ROOT) } }
    }

    internal fun detectProviderFormat(
        urlOrPath: String,
        streamPath: String = "",
        entryType: String = "",
        entryEcosystem: String = "",
        parentEcosystem: String = "",
        hasEndpoints: Boolean = false,
        hasStremioKeys: Boolean = false,
    ): String {
        val trimmedUrl = urlOrPath.trim()
        val clean = trimmedUrl.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
        val cleanType = entryType.trim().uppercase(Locale.ROOT)
        val eco = AddonEcosystem.fromKey(entryEcosystem)
            ?: AddonEcosystem.fromKey(parentEcosystem)
        return when {
            clean.endsWith(".js") || cleanType == "JS_PLUGIN" -> "js"
            clean.endsWith(".cs3") || clean.endsWith(".apk") -> "cs3"
            cleanType == AddonManifest.TYPE_REST_DIRECT ||
                cleanType == AddonManifest.TYPE_REST_EMBED ||
                streamPath.isNotBlank() ||
                hasEndpoints -> "rest"
            cleanType == AddonManifest.TYPE_STREMIO_HTTP ||
                hasStremioKeys ||
                trimmedUrl.startsWith("stremio://", ignoreCase = true) -> "stremio"
            clean.endsWith("/manifest.json") -> when {
                AddonValidator.isStaticGitManifestHost(trimmedUrl) -> "json"
                eco == AddonEcosystem.STREMIO -> "stremio"
                else -> "stremio"
            }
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
            ?.takeIf { it.isNotBlank() && !it.endsWith(".cs3", true) && !it.endsWith(".js", true) && !it.endsWith(".apk", true) }

        val candidate = explicit ?: sourceUrl.takeIf { it.isNotBlank() } ?: return "https://addons.aperture.local"
        return AddonValidator.validateAddonEndpointUrl(stripManifestSuffix(candidate))?.trimEnd('/')
            ?: "https://addons.aperture.local"
    }

    private fun resolveRelativeOrAbsoluteUrl(raw: String, baseUrl: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        AddonValidator.validateAddonEndpointUrl(trimmed)?.let { return it }
        if (baseUrl.isBlank() || baseUrl == "https://addons.aperture.local") return null
        val joined = if (trimmed.startsWith("/")) {
            "${baseUrl.trimEnd('/')}$trimmed"
        } else {
            "${baseUrl.trimEnd('/')}/$trimmed"
        }
        return AddonValidator.validateAddonEndpointUrl(joined)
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
            return AddonValidator.validateAddonEndpointUrl(cleaned)?.trimEnd('/')
        }

        if (sourceUrl.isNotBlank()) {
            val cleaned = stripManifestSuffix(sourceUrl)
            return AddonValidator.validateAddonEndpointUrl(cleaned)?.trimEnd('/')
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
                noQueryOrFragment.endsWith(".cs3", ignoreCase = true) ||
                noQueryOrFragment.endsWith(".apk", ignoreCase = true) ->
                noQueryOrFragment.substringBeforeLast('/')
            else -> noQueryOrFragment.trimEnd('/')
        }
    }

    private fun extractMaintainer(obj: JsonObject, sourceUrl: String): String {
        val raw = ((obj["maintainer"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["author"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["creator"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["owner"] as? JsonPrimitive)?.contentOrNull)
            ?.trim()
            ?.takeIf { it.isNotBlank() }
        if (raw != null) return raw.removePrefix("@").take(48)
        return extractMaintainerFromUrl(sourceUrl)
    }

    private fun extractMaintainerFromUrl(rawUrl: String): String {
        val parsed = rawUrl.trim().toHttpUrlOrNull() ?: return ""
        val host = parsed.host.lowercase(Locale.ROOT)
        val segments = parsed.pathSegments.filter { it.isNotBlank() }
        val firstSeg = segments.firstOrNull() ?: return ""
        return when {
            host == "cdn.jsdelivr.net" && firstSeg.equals("gh", ignoreCase = true) ->
                segments.getOrNull(1)?.removePrefix("@")?.take(48).orEmpty()
            host == "raw.githubusercontent.com" ||
                host == "github.com" ||
                host == "codeberg.org" ||
                host == "gitlab.com" ||
                host == "gitea.com" ||
                host == "git.disroot.org" ->
                firstSeg.removePrefix("@").take(48)
            else -> ""
        }
    }

    private fun extractStremioQuerySuffix(obj: JsonObject, sourceUrl: String): String {
        val explicit = ((obj["baseUrl"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["transportUrl"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["url"] as? JsonPrimitive)?.contentOrNull)
            ?.trim()
            .orEmpty()
        val candidate = explicit.ifBlank { sourceUrl.trim() }
        val withoutFragment = candidate.substringBefore('#')
        val qIdx = withoutFragment.indexOf('?')
        return if (qIdx >= 0 && qIdx < withoutFragment.lastIndex) {
            withoutFragment.substring(qIdx + 1).trim()
        } else {
            ""
        }
    }

    private fun extractNsfwFlag(obj: JsonObject): Boolean {
        fun JsonPrimitive.isTruthyFlag(): Boolean {
            if (booleanOrNull == true) return true
            if ((intOrNull ?: 0) > 0) return true
            return when (contentOrNull?.trim()?.lowercase(Locale.ROOT)) {
                "1", "true", "yes", "nsfw", "adult", "r18", "18+" -> true
                else -> false
            }
        }
        val behaviorHints = obj["behaviorHints"] as? JsonObject
        if ((behaviorHints?.get("adult") as? JsonPrimitive)?.isTruthyFlag() == true) return true
        val prim = (obj["nsfw"] ?: obj["isNsfw"] ?: obj["isAdult"] ?: obj["adult"]) as? JsonPrimitive
        if (prim?.isTruthyFlag() == true) return true
        val ageRating = ((obj["ageRating"] ?: obj["contentRating"]) as? JsonPrimitive)
            ?.contentOrNull?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return ageRating in setOf("18+", "r18", "nc-17", "x", "adult", "ao")
    }

    private fun normalizeStremioResourceName(raw: String): String =
        when (val clean = raw.trim().lowercase(Locale.ROOT)) {
            "streams" -> "stream"
            "subtitle" -> "subtitles"
            "catalogs" -> "catalog"
            else -> clean
        }

    private fun parseStremioResources(elem: JsonElement?): List<String> {
        val arr = elem as? JsonArray ?: return emptyList()
        return arr.mapNotNull { entry ->
            when (entry) {
                is JsonPrimitive -> entry.contentOrNull?.let(::normalizeStremioResourceName)
                is JsonObject -> (entry["name"] as? JsonPrimitive)?.contentOrNull?.let(::normalizeStremioResourceName)
                else -> null
            }
        }.filter { it.isNotEmpty() }.distinct()
    }

    private fun parseStremioResourceSpecs(elem: JsonElement?): List<StremioResourceSpec> {
        val arr = elem as? JsonArray ?: return emptyList()
        return arr.mapNotNull { entry ->
            when (entry) {
                is JsonPrimitive -> {
                    val name = entry.contentOrNull?.let(::normalizeStremioResourceName).orEmpty()
                    if (name.isEmpty()) null else StremioResourceSpec(name = name)
                }
                is JsonObject -> {
                    val name = (entry["name"] as? JsonPrimitive)?.contentOrNull?.let(::normalizeStremioResourceName).orEmpty()
                    if (name.isEmpty()) null else StremioResourceSpec(
                        name = name,
                        types = parseStringArray(entry["types"]).map { it.lowercase(Locale.ROOT) },
                        idPrefixes = parseStringArray(entry["idPrefixes"]),
                    )
                }
                else -> null
            }
        }
    }

    private fun parseExtractors(elem: JsonElement?, fallbackBaseUrl: String): List<AddonExtractorEntry> {
        val arr = elem as? JsonArray ?: return emptyList()
        return arr.mapNotNull { entry ->
            val obj = entry as? JsonObject ?: return@mapNotNull null
            val rawUrl = ((obj["url"] as? JsonPrimitive)?.contentOrNull
                ?: (obj["scriptUrl"] as? JsonPrimitive)?.contentOrNull
                ?: (obj["file"] as? JsonPrimitive)?.contentOrNull
                ?: (obj["filename"] as? JsonPrimitive)?.contentOrNull)
                ?.trim()
                .orEmpty()
            val resolvedUrl = resolveRelativeOrAbsoluteUrl(rawUrl, fallbackBaseUrl).orEmpty()
            val id = (obj["id"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val name = ((obj["name"] as? JsonPrimitive)?.contentOrNull
                ?: (obj["title"] as? JsonPrimitive)?.contentOrNull)
                ?.trim()
                .orEmpty()
            val hosts = parseStringArray(obj["hosts"] ?: obj["domains"])
            if (id.isEmpty() && name.isEmpty() && resolvedUrl.isEmpty()) null
            else AddonExtractorEntry(
                id = id.ifBlank { name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9._-]+"), "-") },
                name = name.ifBlank { id },
                hosts = hosts,
                sourceUrl = resolvedUrl,
            )
        }.distinctBy { it.id.ifBlank { it.sourceUrl } }
    }

    private fun parseConfigFields(elem: JsonElement?): List<AddonSettingSpec> {
        val arr = when (elem) {
            is JsonArray -> elem
            is JsonObject -> elem["fields"] as? JsonArray
            else -> null
        } ?: return emptyList()
        return arr.mapNotNull { entry ->
            val obj = entry as? JsonObject ?: return@mapNotNull null
            val key = ((obj["key"] as? JsonPrimitive)?.contentOrNull
                ?: (obj["name"] as? JsonPrimitive)?.contentOrNull)
                ?.trim()
                .orEmpty()
            if (key.isEmpty()) return@mapNotNull null
            val title = ((obj["title"] as? JsonPrimitive)?.contentOrNull
                ?: (obj["label"] as? JsonPrimitive)?.contentOrNull)
                ?.trim()
                .orEmpty()
                .ifBlank { key }
            val type = (obj["type"] as? JsonPrimitive)?.contentOrNull?.trim()?.lowercase(Locale.ROOT).orEmpty().ifBlank { "text" }
            val defaultVal = (obj["default"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val options = parseStringArray(obj["options"])
            val required = (obj["required"] as? JsonPrimitive)?.booleanOrNull == true
            AddonSettingSpec(
                key = key,
                title = title,
                type = type,
                defaultValue = defaultVal,
                options = options,
                required = required,
            )
        }.distinctBy { it.key }
    }

    private fun parseStringArray(elem: JsonElement?): List<String> {
        val arr = elem as? JsonArray ?: return emptyList()
        return arr.mapNotNull { entry ->
            (entry as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        }.distinct()
    }

    private fun parseStringMap(elem: JsonElement?): Map<String, String> {
        val obj = elem as? JsonObject ?: return emptyMap()
        return obj.entries.mapNotNull { (k, v) ->
            val valStr = (v as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (k.isBlank() || valStr.isEmpty()) null else k.trim() to valStr
        }.toMap()
    }

    private fun parseHomeRows(elem: JsonElement?): List<AddonHomeRowSpec> {
        val arr = elem as? JsonArray ?: return emptyList()
        return arr.mapNotNull { entry ->
            when (entry) {
                is JsonPrimitive -> {
                    val label = entry.contentOrNull?.trim().orEmpty()
                    if (label.isEmpty()) null else AddonHomeRowSpec(id = label, title = label)
                }
                is JsonObject -> {
                    val id = ((entry["id"] as? JsonPrimitive)?.contentOrNull
                        ?: (entry["key"] as? JsonPrimitive)?.contentOrNull).orEmpty().trim()
                    val title = ((entry["title"] as? JsonPrimitive)?.contentOrNull
                        ?: (entry["label"] as? JsonPrimitive)?.contentOrNull
                        ?: (entry["name"] as? JsonPrimitive)?.contentOrNull).orEmpty().trim()
                    val key = ((entry["key"] as? JsonPrimitive)?.contentOrNull).orEmpty().trim()
                    val type = ((entry["type"] as? JsonPrimitive)?.contentOrNull).orEmpty().trim()
                    if (id.isEmpty() && title.isEmpty() && key.isEmpty()) {
                        null
                    } else {
                        AddonHomeRowSpec(
                            id = id.ifBlank { key.ifBlank { title } },
                            title = title.ifBlank { id.ifBlank { key } },
                            key = key,
                            type = type,
                        )
                    }
                }
                else -> null
            }
        }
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
            var hasSearch = false
            var hasGenre = false
            var hasSkip = false
            var requiresSearch = false
            var requiresGenre = false
            val genreOptions = mutableListOf<String>()

            extraArr?.forEach { ex ->
                when (ex) {
                    is JsonObject -> {
                        val exName = (ex["name"] as? JsonPrimitive)?.contentOrNull?.trim()?.lowercase(Locale.ROOT).orEmpty()
                        val isReq = (ex["isRequired"] as? JsonPrimitive)?.booleanOrNull == true
                        when (exName) {
                            "search" -> {
                                hasSearch = true
                                if (isReq) requiresSearch = true
                            }
                            "genre" -> {
                                hasGenre = true
                                if (isReq) requiresGenre = true
                                genreOptions.addAll(parseStringArray(ex["options"]))
                            }
                            "skip" -> hasSkip = true
                        }
                    }
                    is JsonPrimitive -> {
                        when (ex.contentOrNull?.trim()?.lowercase(Locale.ROOT)) {
                            "search" -> hasSearch = true
                            "genre" -> hasGenre = true
                            "skip" -> hasSkip = true
                        }
                    }
                    else -> Unit
                }
            }
            val extraSupported = parseStringArray(obj["extraSupported"]).map { it.lowercase(Locale.ROOT) }
            val extraRequired = parseStringArray(obj["extraRequired"]).map { it.lowercase(Locale.ROOT) }
            if ("search" in extraSupported) hasSearch = true
            if ("genre" in extraSupported) hasGenre = true
            if ("skip" in extraSupported) hasSkip = true
            if ("search" in extraRequired) {
                hasSearch = true
                requiresSearch = true
            }
            if ("genre" in extraRequired) {
                hasGenre = true
                requiresGenre = true
            }
            genreOptions.addAll(parseStringArray(obj["genres"]))

            StremioCatalogEntry(
                type = catType,
                id = catId,
                name = catName.ifBlank { "${catType.replaceFirstChar { it.uppercase() }} ($catId)" },
                supportsSearch = hasSearch,
                supportsGenre = hasGenre,
                supportsSkip = hasSkip,
                requiresSearch = requiresSearch,
                requiresGenre = requiresGenre,
                genres = genreOptions.distinct(),
            )
        }.distinctBy { "${it.type}:${it.id}" }
    }
}
