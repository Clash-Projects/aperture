package com.aperture.app.ui.screens.search

import com.aperture.app.data.addon.AddonEndpoints
import com.aperture.app.data.addon.AddonHubConfig
import com.aperture.app.data.addon.AddonManifest
import com.aperture.app.data.addon.InstalledAddon
import com.aperture.app.data.remote.MediaApiConfig
import com.aperture.app.domain.model.MediaCategory
import com.aperture.app.domain.model.MediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTargetResolutionTest {

    private fun addon(
        id: String,
        name: String,
        type: String,
        enabled: Boolean = true,
        ecosystem: String = "",
        baseUrl: String = "https://example.com",
        description: String = "",
        searchPath: String = "",
        stremioTypes: List<String> = emptyList(),
    ): InstalledAddon = InstalledAddon(
        manifest = AddonManifest(
            id = id,
            name = name,
            type = type,
            ecosystem = ecosystem,
            baseUrl = baseUrl,
            description = description,
            endpoints = AddonEndpoints(searchPath = searchPath),
            stremioTypes = stremioTypes,
        ),
        isEnabled = enabled,
    )

    @Test
    fun `homeCatalogMode selects built-in AniList anime and manga catalogs`() {
        val stremio = addon(id = "stremio.cat", name = "Cinemeta", type = AddonManifest.TYPE_STREMIO_HTTP)

        val animeTarget = resolveActiveSearchTarget(
            addons = listOf(stremio),
            activeCatalogAddonId = "",
            activeHomeAddonId = stremio.manifest.id,
            homeCatalogMode = AddonHubConfig.ANILIST_ANIME_CATALOG_ID,
        )
        assertEquals(SearchTargetKind.ANILIST_ANIME, animeTarget.kind)
        assertEquals(AddonHubConfig.ANILIST_ANIME_CATALOG_ID, animeTarget.addonId)
        assertFalse(animeTarget.isManga)

        val mangaTarget = resolveActiveSearchTarget(
            addons = listOf(stremio),
            activeCatalogAddonId = "",
            activeHomeAddonId = stremio.manifest.id,
            homeCatalogMode = AddonHubConfig.ANILIST_MANGA_CATALOG_ID,
        )
        assertEquals(SearchTargetKind.ANILIST_MANGA, mangaTarget.kind)
        assertEquals(AddonHubConfig.ANILIST_MANGA_CATALOG_ID, mangaTarget.addonId)
        assertTrue(mangaTarget.isManga)
    }

    @Test
    fun `falls back to built-in anime catalog when no addons are enabled`() {
        val disabled = addon(id = "a", name = "A", type = AddonManifest.TYPE_STREMIO_HTTP, enabled = false)
        val target = resolveActiveSearchTarget(
            addons = listOf(disabled),
            activeCatalogAddonId = "a",
            activeHomeAddonId = "a",
            homeCatalogMode = "",
        )
        assertEquals(SearchTargetKind.ANILIST_ANIME, target.kind)
        assertEquals(AddonHubConfig.ANILIST_ANIME_CATALOG_ID, target.addonId)
    }

    @Test
    fun `activeHomeAddonId takes precedence over activeCatalogAddonId`() {
        val direct = addon(
            id = "direct",
            name = "Direct REST",
            type = AddonManifest.TYPE_REST_DIRECT,
            searchPath = "/search",
        )
        val stremio = addon(id = "stremio", name = "Stremio Catalog", type = AddonManifest.TYPE_STREMIO_HTTP)

        val target = resolveActiveSearchTarget(
            addons = listOf(direct, stremio),
            activeCatalogAddonId = direct.manifest.id,
            activeHomeAddonId = stremio.manifest.id,
            homeCatalogMode = "",
        )
        assertEquals(SearchTargetKind.STREMIO, target.kind)
        assertEquals(stremio.manifest.id, target.addonId)
        assertFalse(target.isDirectRest)
    }

    @Test
    fun `classifies direct REST, JS repo, manga-only, anime, and REST embed addons`() {
        val direct = addon(
            id = "direct",
            name = "Direct",
            type = AddonManifest.TYPE_REST_DIRECT,
            searchPath = "/search",
        )
        assertEquals(
            SearchTargetKind.DIRECT_REST,
            resolveActiveSearchTarget(listOf(direct), "", direct.manifest.id, "").kind,
        )

        val jsRepo = addon(id = "repo", name = "Nuvio Pack", type = AddonManifest.TYPE_PROVIDER_REPO)
        assertEquals(
            SearchTargetKind.JS_REPO,
            resolveActiveSearchTarget(listOf(jsRepo), "", jsRepo.manifest.id, "").kind,
        )

        val mangaAddon = addon(
            id = "manga.reader",
            name = "Manga Hub",
            type = AddonManifest.TYPE_REST_EMBED,
            description = "Read manga and manhwa",
        )
        val mangaTarget = resolveActiveSearchTarget(listOf(mangaAddon), "", mangaAddon.manifest.id, "")
        assertEquals(SearchTargetKind.ANILIST_MANGA, mangaTarget.kind)
        assertTrue(mangaTarget.isManga)

        val animeAddon = addon(
            id = "custom.anime",
            name = "Anime Bridge",
            type = AddonManifest.TYPE_REST_EMBED,
            ecosystem = "zangetsu",
            description = "Anime streaming bridge",
        )
        assertEquals(
            SearchTargetKind.ANILIST_ANIME,
            resolveActiveSearchTarget(listOf(animeAddon), "", animeAddon.manifest.id, "").kind,
        )

        val embedAddon = addon(
            id = "movies.embed",
            name = "Movies Bridge",
            type = AddonManifest.TYPE_REST_EMBED,
            description = "Movies and TV series",
        )
        assertEquals(
            SearchTargetKind.REST_EMBED,
            resolveActiveSearchTarget(listOf(embedAddon), "", embedAddon.manifest.id, "").kind,
        )
    }

    @Test
    fun `matchesSearchCategory filters movies, series, and anime properly`() {
        val movie = MediaItem(id = "1", title = "Dune", posterUrl = "", category = MediaCategory.MOVIE)
        val series = MediaItem(id = "2", title = "Breaking Bad", posterUrl = "", category = MediaCategory.TV_SERIES)
        val anime = MediaItem(id = "3", title = "Frieren", posterUrl = "", category = MediaCategory.ANIME)
        val animatedMovie = MediaItem(
            id = "4",
            title = "Spirited Away",
            posterUrl = "",
            category = MediaCategory.MOVIE,
            genres = listOf("Animation", "Fantasy"),
        )

        assertTrue(matchesSearchCategory(movie, MediaApiConfig.SubjectType.MOVIES))
        assertFalse(matchesSearchCategory(series, MediaApiConfig.SubjectType.MOVIES))

        assertTrue(matchesSearchCategory(series, MediaApiConfig.SubjectType.TV_SERIES))
        assertFalse(matchesSearchCategory(movie, MediaApiConfig.SubjectType.TV_SERIES))

        assertTrue(matchesSearchCategory(anime, MediaApiConfig.SubjectType.ANIME))
        assertTrue(matchesSearchCategory(animatedMovie, MediaApiConfig.SubjectType.ANIME))
        assertFalse(matchesSearchCategory(series, MediaApiConfig.SubjectType.ANIME))
        assertTrue(matchesSearchCategory(movie, MediaApiConfig.SubjectType.ALL))
    }
}
