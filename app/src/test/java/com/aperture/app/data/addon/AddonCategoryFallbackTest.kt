package com.aperture.app.data.addon

import com.aperture.app.domain.model.MediaCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddonCategoryFallbackTest {

    @Test
    fun sportsCatalogFallback_matchesOnlySportsAndNeverMoviesOrAnime() {
        val sports = setOf(AddonContentCategory.SPORTS)
        val movies = setOf(AddonContentCategory.MOVIES_TV)
        val anime = setOf(AddonContentCategory.ANIME)
        val manga = setOf(AddonContentCategory.MANGA)
        val novels = setOf(AddonContentCategory.NOVELS)

        assertTrue(sports.sharesCategoryWith(setOf(AddonContentCategory.SPORTS)))
        assertTrue(sports.sharesCategoryWith(setOf(AddonContentCategory.SPORTS, AddonContentCategory.MOVIES_TV)))
        assertFalse(sports.sharesCategoryWith(movies))
        assertFalse(sports.sharesCategoryWith(anime))
        assertFalse(sports.sharesCategoryWith(manga))
        assertFalse(sports.sharesCategoryWith(novels))
    }

    @Test
    fun stremioCatalog_matchesCategoriesFiltersOutMoviesFromMixedAddon() {
        val movieCatalog = StremioCatalogEntry(type = "movie", id = "top", name = "Popular Movies")
        val seriesCatalog = StremioCatalogEntry(type = "series", id = "top", name = "Popular Series")
        val sportsCatalog = StremioCatalogEntry(type = "sports", id = "live_matches", name = "Live Matches")
        val liveTvCatalog = StremioCatalogEntry(type = "live", id = "channels", name = "Sports Channels")

        val sportsOnly = setOf(AddonContentCategory.SPORTS)
        assertFalse(movieCatalog.matchesCategories(sportsOnly))
        assertFalse(seriesCatalog.matchesCategories(sportsOnly))
        assertTrue(sportsCatalog.matchesCategories(sportsOnly))
        assertTrue(liveTvCatalog.matchesCategories(sportsOnly))

        val moviesOnly = setOf(AddonContentCategory.MOVIES_TV)
        assertTrue(movieCatalog.matchesCategories(moviesOnly))
        assertTrue(seriesCatalog.matchesCategories(moviesOnly))
        assertFalse(sportsCatalog.matchesCategories(moviesOnly))
    }

    @Test
    fun isStreamCategoryCompatible_strictlyIsolatesSportsMangaAndNovels() {
        val sports = setOf(AddonContentCategory.SPORTS)
        val movies = setOf(AddonContentCategory.MOVIES_TV)
        val anime = setOf(AddonContentCategory.ANIME)
        val manga = setOf(AddonContentCategory.MANGA)
        val novels = setOf(AddonContentCategory.NOVELS)

        // Sports only resolves with Sports
        assertTrue(isStreamCategoryCompatible(sports, sports))
        assertTrue(isStreamCategoryCompatible(sports, setOf(AddonContentCategory.SPORTS, AddonContentCategory.MOVIES_TV)))
        assertFalse(isStreamCategoryCompatible(sports, movies))
        assertFalse(isStreamCategoryCompatible(sports, anime))
        assertFalse(isStreamCategoryCompatible(sports, manga))
        assertFalse(isStreamCategoryCompatible(sports, novels))

        // Movies/TV and Anime never fall back to Sports-only providers
        assertFalse(isStreamCategoryCompatible(movies, sports))
        assertFalse(isStreamCategoryCompatible(anime, sports))

        // Manga and Novels remain isolated
        assertTrue(isStreamCategoryCompatible(manga, manga))
        assertFalse(isStreamCategoryCompatible(manga, movies))
        assertTrue(isStreamCategoryCompatible(novels, novels))
        assertFalse(isStreamCategoryCompatible(novels, movies))

        // Anime keeps compatibility with multi-purpose Movies/TV stream addons
        assertTrue(isStreamCategoryCompatible(anime, movies))
        assertTrue(isStreamCategoryCompatible(movies, movies))
    }

    @Test
    fun addonContentCategoriesFor_mapsMediaCategoriesAccurately() {
        assertEquals(setOf(AddonContentCategory.SPORTS), addonContentCategoriesFor(MediaCategory.SPORTS))
        assertEquals(setOf(AddonContentCategory.ANIME), addonContentCategoriesFor(MediaCategory.ANIME))
        assertEquals(setOf(AddonContentCategory.MANGA), addonContentCategoriesFor(MediaCategory.MANGA))
        assertEquals(setOf(AddonContentCategory.NOVELS), addonContentCategoriesFor(MediaCategory.NOVEL))
        assertEquals(setOf(AddonContentCategory.MOVIES_TV), addonContentCategoriesFor(MediaCategory.MOVIE))
        assertEquals(setOf(AddonContentCategory.MOVIES_TV), addonContentCategoriesFor(MediaCategory.TV_SERIES))
    }
}
