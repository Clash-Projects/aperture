package com.aperture.app.data.addon

import com.aperture.app.domain.model.HomeSection
import com.aperture.app.domain.model.MediaItem
import java.util.Locale

data class ReadingProviderHomeResult(
    val providerKey: String,
    val providerName: String,
    val homeRows: List<AddonHomeRowSpec>,
    val sectionsResult: Result<List<JsHomeSection>>,
    val itemsBySection: (JsHomeSection) -> List<MediaItem>,
    val itemUrlKey: (MediaItem) -> String = { it.detailPath.ifBlank { it.id } },
)

data class MergedReadingHome(
    val sections: List<HomeSection>,
    val errors: List<String>,
)

/**
 * Pure, site-agnostic catalog merging helpers for addon-driven Manga and Novel homes & search.
 * - Uses `allSettled` semantics so one failing provider never blanks the catalog.
 * - Labels and orders rows strictly from manifest `homeRows`.
 * - Deduplicates items strictly by URL.
 */
object ReadingCatalogMerger {

    fun mergeHomeRows(
        results: List<ReadingProviderHomeResult>,
    ): MergedReadingHome {
        if (results.isEmpty()) {
            return MergedReadingHome(sections = emptyList(), errors = emptyList())
        }

        val errors = mutableListOf<String>()
        val orderedSpecs = mutableListOf<AddonHomeRowSpec>()
        val seenSpecKeys = mutableSetOf<String>()
        results.forEach { res ->
            res.homeRows.forEach { spec ->
                val normKey = normalizeRowKey(spec.id.ifBlank { spec.key }.ifBlank { spec.title })
                if (normKey.isNotEmpty() && seenSpecKeys.add(normKey)) {
                    orderedSpecs.add(spec)
                }
            }
        }

        val specByNormKey = orderedSpecs.associateBy {
            normalizeRowKey(it.id.ifBlank { it.key }.ifBlank { it.title })
        }
        val specTitleByNormKey = orderedSpecs.associate {
            normalizeRowKey(it.id.ifBlank { it.key }.ifBlank { it.title }) to it.displayTitle
        }

        // Preserve insertion order for rows not explicitly listed in homeRows.
        val bucketTitles = linkedMapOf<String, String>()
        val bucketItems = linkedMapOf<String, MutableList<MediaItem>>()
        val bucketSeenUrls = linkedMapOf<String, MutableSet<String>>()

        // Seed buckets in manifest homeRows order first.
        orderedSpecs.forEach { spec ->
            val key = normalizeRowKey(spec.id.ifBlank { spec.key }.ifBlank { spec.title })
            if (key.isNotEmpty()) {
                bucketTitles[key] = spec.displayTitle
                bucketItems[key] = mutableListOf()
                bucketSeenUrls[key] = mutableSetOf()
            }
        }

        results.forEach { providerRes ->
            val secList = providerRes.sectionsResult.getOrElse { err ->
                errors.add("${providerRes.providerName}: ${err.message ?: "failed"}")
                return@forEach
            }
            if (secList.isEmpty()) {
                errors.add("${providerRes.providerName} returned nothing.")
                return@forEach
            }
            secList.forEach { sec ->
                val rawTitle = sec.title.trim().ifBlank { providerRes.providerName }
                val rawKey = normalizeRowKey(rawTitle)
                val matchedKey = when {
                    rawKey in specByNormKey -> rawKey
                    else -> {
                        orderedSpecs.firstOrNull { spec ->
                            val sk = normalizeRowKey(spec.id)
                            val st = normalizeRowKey(spec.title)
                            val sky = normalizeRowKey(spec.key)
                            rawKey == sk || rawKey == st || rawKey == sky
                        }?.let { normalizeRowKey(it.id.ifBlank { it.key }.ifBlank { it.title }) }
                            ?: rawKey
                    }
                }
                val displayTitle = specTitleByNormKey[matchedKey] ?: rawTitle
                bucketTitles.putIfAbsent(matchedKey, displayTitle)
                val itemsList = bucketItems.getOrPut(matchedKey) { mutableListOf() }
                val seenUrls = bucketSeenUrls.getOrPut(matchedKey) { mutableSetOf() }
                providerRes.itemsBySection(sec).forEach { item ->
                    val urlKey = providerRes.itemUrlKey(item).trim()
                    if (urlKey.isNotEmpty() && seenUrls.add(urlKey)) {
                        itemsList.add(item)
                    }
                }
            }
        }

        val finalSections = bucketItems.mapNotNull { (key, list) ->
            if (list.isEmpty()) null else HomeSection(bucketTitles[key] ?: key, list.toList())
        }
        return MergedReadingHome(sections = finalSections, errors = errors)
    }

    fun mergeSearchResults(
        results: List<Pair<String, Result<List<MediaItem>>>>,
        itemUrlKey: (MediaItem) -> String = { it.detailPath.ifBlank { it.id } },
    ): Pair<List<MediaItem>, List<String>> {
        val merged = mutableListOf<MediaItem>()
        val seenUrls = mutableSetOf<String>()
        val errors = mutableListOf<String>()
        results.forEach { (providerName, res) ->
            val items = res.getOrElse { err ->
                errors.add("$providerName: ${err.message ?: "search failed"}")
                return@forEach
            }
            items.forEach { item ->
                val urlKey = itemUrlKey(item).trim()
                if (urlKey.isNotEmpty() && seenUrls.add(urlKey)) {
                    merged.add(item)
                }
            }
        }
        return merged to errors
    }

    /**
     * Produces a clear, distinct message for "no provider installed" vs "provider returned nothing".
     */
    fun emptyStateMessage(
        categoryLabel: String,
        hasInstalledProvider: Boolean,
        errors: List<String> = emptyList(),
    ): String = when {
        !hasInstalledProvider ->
            "No $categoryLabel provider installed. Install a $categoryLabel addon in Settings → Addons to browse titles."
        errors.isNotEmpty() ->
            "Provider returned nothing for $categoryLabel (${errors.joinToString("; ")})."
        else ->
            "Provider returned nothing for $categoryLabel. Pull to retry."
    }

    private fun normalizeRowKey(raw: String): String =
        raw.trim().lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").trim('_')
}
