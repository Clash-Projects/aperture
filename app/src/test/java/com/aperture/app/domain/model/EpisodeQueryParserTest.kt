package com.aperture.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpisodeQueryParserTest {

    @Test
    fun `matches exact episode first and filters matching numbers in long anime`() {
        val result = EpisodeQueryParser.filterEpisodes(
            query = "21",
            availableSeasons = listOf(1),
            currentSeason = 1,
            totalEpisodes = 220,
        )
        assertNull(result.targetSeason)
        assertEquals(21, result.exactEpisode)
        assertEquals(21, result.filteredEpisodes.first())
        assertEquals(true, 121 in result.filteredEpisodes)
        assertEquals(true, 218 in result.filteredEpisodes)
        assertEquals(false, 15 in result.filteredEpisodes)
    }

    @Test
    fun `parses season and episode prefixes like ep 145 and s2e5`() {
        val epPrefix = EpisodeQueryParser.filterEpisodes(
            query = "ep 145",
            availableSeasons = listOf(1),
            currentSeason = 1,
            totalEpisodes = 220,
        )
        assertEquals(145, epPrefix.exactEpisode)
        assertEquals(listOf(145), epPrefix.filteredEpisodes)

        val seQuery = EpisodeQueryParser.filterEpisodes(
            query = "s2e5",
            availableSeasons = listOf(1, 2, 3),
            currentSeason = 1,
            totalEpisodes = 24,
        )
        assertEquals(2, seQuery.targetSeason)
        assertEquals(5, seQuery.exactEpisode)
        assertEquals(listOf(5, 15), seQuery.filteredEpisodes)
    }

    @Test
    fun `matches episodes by title case-insensitively`() {
        val titles = mapOf(
            1 to "Pilot",
            2 to "Cat's in the Bag...",
            3 to "...And the Bag's in the River",
            4 to "Cancer Man",
        )
        val result = EpisodeQueryParser.filterEpisodes(
            query = "bag",
            availableSeasons = listOf(1),
            currentSeason = 1,
            totalEpisodes = 4,
            episodeTitles = titles,
        )
        assertNull(result.targetSeason)
        assertEquals(2, result.exactEpisode)
        assertEquals(listOf(2, 3), result.filteredEpisodes)
    }

    @Test
    fun `supports sparse and zero-indexed addon episode lists`() {
        val sparse = listOf(0, 1, 2, 10, 11, 101)
        val result = EpisodeQueryParser.filterEpisodes(
            query = "10",
            availableSeasons = listOf(1),
            currentSeason = 1,
            totalEpisodes = sparse.size,
            availableEpisodes = sparse,
        )
        assertEquals(10, result.exactEpisode)
        assertEquals(listOf(10, 101), result.filteredEpisodes)

        val special = EpisodeQueryParser.filterEpisodes(
            query = "0",
            availableSeasons = listOf(1),
            currentSeason = 1,
            totalEpisodes = sparse.size,
            availableEpisodes = sparse,
        )
        assertEquals(0, special.exactEpisode)
        assertEquals(listOf(0, 10, 101), special.filteredEpisodes)
    }

    @Test
    fun `parses season-only queries and chapter prefixes`() {
        val seasonOnly = EpisodeQueryParser.filterEpisodes(
            query = "season 3",
            availableSeasons = listOf(1, 2, 3),
            currentSeason = 1,
            totalEpisodes = 12,
        )
        assertEquals(3, seasonOnly.targetSeason)
        assertNull(seasonOnly.exactEpisode)
        assertEquals(12, seasonOnly.filteredEpisodes.size)

        val chapter = EpisodeQueryParser.filterEpisodes(
            query = "ch 42",
            availableSeasons = emptyList(),
            currentSeason = 1,
            totalEpisodes = 100,
        )
        assertEquals(42, chapter.exactEpisode)
        assertEquals(listOf(42), chapter.filteredEpisodes)
    }

    @Test
    fun `matches episode overviews after titles and handles long anime`() {
        val titles = mapOf(
            1 to "Dawn of Adventure",
            2 to "The Sky Falls",
        )
        val overviews = mapOf(
            1 to "A young pirate sets sail.",
            2 to "The dawn breaks over the fortress.",
        )
        val textMatch = EpisodeQueryParser.filterEpisodes(
            query = "dawn",
            availableSeasons = listOf(1),
            currentSeason = 1,
            totalEpisodes = 2,
            episodeTitles = titles,
            episodeOverviews = overviews,
        )
        assertEquals(1, textMatch.exactEpisode)
        assertEquals(listOf(1, 2), textMatch.filteredEpisodes)

        val longAnime = EpisodeQueryParser.filterEpisodes(
            query = "ep 1071",
            availableSeasons = listOf(1),
            currentSeason = 1,
            totalEpisodes = 1120,
        )
        assertEquals(1071, longAnime.exactEpisode)
        assertEquals(listOf(1071), longAnime.filteredEpisodes)
    }
}
