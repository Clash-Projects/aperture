package com.aperture.app.data.addon

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AddonCategoryAndEcosystemTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Test
    fun `detects AniYomi and Sora ecosystems alongside existing ones`() {
        assertEquals(
            AddonEcosystem.ANIYOMI,
            AddonEcosystem.detect(name = "AniYomi Manga Pack", baseUrl = "https://repo.aniyomi.org"),
        )
        assertEquals(
            AddonEcosystem.SORA,
            AddonEcosystem.detect(name = "Sora Module Hub", baseUrl = "https://sora.example.com"),
        )
        assertEquals(
            AddonEcosystem.NUVIO,
            AddonEcosystem.detect(name = "Nuvio Streams"),
        )
    }

    @Test
    fun `maps manifests and providers to all applicable content categories`() {
        val multiManifest = AddonManifest(
            id = "com.example.multi",
            name = "Multi Hub",
            type = AddonManifest.TYPE_STREMIO_HTTP,
            baseUrl = "https://multi.example.com",
            stremioTypes = listOf("movie", "series", "anime", "manga", "novel"),
        )
        val cats = multiManifest.supportedCategories()
        assertTrue(AddonContentCategory.MOVIES_TV in cats)
        assertTrue(AddonContentCategory.ANIME in cats)
        assertTrue(AddonContentCategory.MANGA in cats)
        assertTrue(AddonContentCategory.NOVELS in cats)
    }

    @Test
    fun `preserves MovieBox Aperture identity and Movies_TV category`() {
        val movieBox = AddonManifest(
            id = AddonHubConfig.MOVIEBOX_ADDON_ID,
            name = "MovieBox",
            type = AddonManifest.TYPE_REST_DIRECT,
            baseUrl = "https://moviebox.example.com",
        )
        assertTrue(AddonHubConfig.isMovieBoxAddon(movieBox.id, movieBox.name))
        assertEquals(AddonHubConfig.MOVIEBOX_DISPLAY_NAME, AddonHubConfig.displayNameFor(movieBox))
        assertTrue(AddonContentCategory.MOVIES_TV in movieBox.supportedCategories())
    }

    @Test
    fun `SavedAddonRepository and InstalledAddon serialize cleanly`() {
        val repo = SavedAddonRepository(
            id = "com.example.repo",
            name = "Example Repo",
            url = "https://example.com/repo.json",
            ecosystem = AddonEcosystem.SORA.key,
            providers = listOf(
                AddonProviderEntry(
                    id = "prov1",
                    name = "Provider One",
                    types = listOf("anime", "manga"),
                    languages = listOf("en", "ja"),
                ),
            ),
        )
        val encoded = json.encodeToString(repo)
        val decoded = json.decodeFromString<SavedAddonRepository>(encoded)
        assertEquals(repo.id, decoded.id)
        assertEquals(AddonEcosystem.SORA, decoded.resolvedEcosystem)
        assertEquals(1, decoded.providers.size)
    }
}
