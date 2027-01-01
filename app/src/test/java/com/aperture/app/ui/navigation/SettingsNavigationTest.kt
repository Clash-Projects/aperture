package com.aperture.app.ui.navigation

import com.aperture.app.data.addon.AddonContentCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class SettingsNavigationTest {

    @Test
    fun resolvesAllSupportedCategoryKeys() {
        assertEquals(AddonContentCategory.MOVIES_TV, resolveAddonCategoryOrDefault("movies_tv"))
        assertEquals(AddonContentCategory.ANIME, resolveAddonCategoryOrDefault("anime"))
        assertEquals(AddonContentCategory.MANGA, resolveAddonCategoryOrDefault("manga"))
        assertEquals(AddonContentCategory.NOVELS, resolveAddonCategoryOrDefault("novels"))
        assertEquals(AddonContentCategory.SPORTS, resolveAddonCategoryOrDefault("sports"))
        assertEquals(AddonContentCategory.LIVE, resolveAddonCategoryOrDefault("live"))
    }

    @Test
    fun resolvesCategoryNamesAndLabelsCaseInsensitively() {
        assertEquals(AddonContentCategory.MOVIES_TV, resolveAddonCategoryOrDefault("Movies & TV"))
        assertEquals(AddonContentCategory.MOVIES_TV, resolveAddonCategoryOrDefault("MOVIES_TV"))
        assertEquals(AddonContentCategory.ANIME, resolveAddonCategoryOrDefault("  Anime  "))
        assertEquals(AddonContentCategory.MANGA, resolveAddonCategoryOrDefault("Manga"))
        assertEquals(AddonContentCategory.NOVELS, resolveAddonCategoryOrDefault("Novels"))
        assertEquals(AddonContentCategory.SPORTS, resolveAddonCategoryOrDefault("SPORTS"))
        assertEquals(AddonContentCategory.LIVE, resolveAddonCategoryOrDefault("Live"))
    }

    @Test
    fun fallsBackGracefullyForMissingOrUnsupportedCategory() {
        assertEquals(AddonContentCategory.MOVIES_TV, resolveAddonCategoryOrDefault(null))
        assertEquals(AddonContentCategory.MOVIES_TV, resolveAddonCategoryOrDefault(""))
        assertEquals(AddonContentCategory.MOVIES_TV, resolveAddonCategoryOrDefault("   "))
        assertEquals(AddonContentCategory.MOVIES_TV, resolveAddonCategoryOrDefault("podcasts"))
        assertEquals(
            AddonContentCategory.ANIME,
            resolveAddonCategoryOrDefault("unknown_category", fallback = AddonContentCategory.ANIME),
        )
    }

    @Test
    fun targetsGenerateDistinctRequestIds() {
        val first = AddonsSettingsTarget(category = AddonContentCategory.MANGA, requestId = 1L)
        val second = AddonsSettingsTarget(category = AddonContentCategory.MANGA, requestId = 2L)
        assertNotEquals(first, second)
        assertEquals(first.category, second.category)
    }
}
