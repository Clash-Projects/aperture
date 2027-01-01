package com.aperture.app.ui.navigation

import com.aperture.app.data.addon.AddonContentCategory

/**
 * Navigation request targeting the Addon Settings screen directly, optionally
 * pre-selecting a specific [AddonContentCategory].
 *
 * [requestId] ensures repeated navigations to the same category still trigger
 * the destination effect inside Settings.
 */
data class AddonsSettingsTarget(
    val category: AddonContentCategory? = null,
    val requestId: Long = System.nanoTime(),
)

/**
 * Resolves a category identifier or label to a supported [AddonContentCategory],
 * falling back to [fallback] when missing or unsupported.
 */
fun resolveAddonCategoryOrDefault(
    categoryKey: String?,
    fallback: AddonContentCategory = AddonContentCategory.MOVIES_TV,
): AddonContentCategory {
    if (categoryKey.isNullOrBlank()) return fallback
    val normalized = categoryKey.trim().lowercase()
    return AddonContentCategory.entries.firstOrNull { category ->
        category.key.equals(normalized, ignoreCase = true) ||
            category.name.equals(normalized, ignoreCase = true) ||
            category.shortLabel.equals(normalized, ignoreCase = true) ||
            category.label.equals(normalized, ignoreCase = true)
    } ?: fallback
}
