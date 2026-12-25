package com.aperture.app.ui.screens.player

import com.aperture.app.data.repository.EpisodeMetadataMatcher
import com.aperture.app.domain.model.EpisodeMetadata
import com.aperture.app.domain.model.SeasonInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerSeriesNavigationTest {

    @Test
    fun `findNextEpisodeTarget advances within season and rolls over to next season`() {
        val seasons = listOf(
            SeasonInfo(seasonNumber = 2, totalEpisodes = 8, resolutions = listOf(1080)),
            SeasonInfo(seasonNumber = 1, totalEpisodes = 10, resolutions = listOf(1080)),
            SeasonInfo(seasonNumber = 0, totalEpisodes = 2, resolutions = emptyList()),
        )

        // Mid-season advance
        assertEquals(
            1 to 5,
            PlayerSeriesNavigation.findNextEpisodeTarget(
                currentSeason = 1,
                currentEpisode = 4,
                seasons = seasons,
                totalEpisodesInSeason = 10,
            ),
        )

        // End of season rolls over to Episode 1 of Season 2
        assertEquals(
            2 to 1,
            PlayerSeriesNavigation.findNextEpisodeTarget(
                currentSeason = 1,
                currentEpisode = 10,
                seasons = seasons,
                totalEpisodesInSeason = 10,
            ),
        )

        // Unknown episode count falls back to incrementing current episode
        assertEquals(
            1 to 3,
            PlayerSeriesNavigation.findNextEpisodeTarget(
                currentSeason = 1,
                currentEpisode = 2,
                seasons = emptyList(),
                totalEpisodesInSeason = 0,
            ),
        )

        // Final episode of final season returns null (does not roll into season 0 specials)
        assertNull(
            PlayerSeriesNavigation.findNextEpisodeTarget(
                currentSeason = 2,
                currentEpisode = 8,
                seasons = seasons,
                totalEpisodesInSeason = 8,
            ),
        )

        // Movies (season <= 0) have no next episode
        assertNull(
            PlayerSeriesNavigation.findNextEpisodeTarget(
                currentSeason = 0,
                currentEpisode = 0,
                seasons = seasons,
                totalEpisodesInSeason = 0,
            ),
        )
    }

    @Test
    fun `findPreviousEpisodeTarget steps back and crosses into prior season finale`() {
        val seasons = listOf(
            SeasonInfo(seasonNumber = 1, totalEpisodes = 12, resolutions = emptyList()),
            SeasonInfo(seasonNumber = 2, totalEpisodes = 6, resolutions = emptyList()),
        )

        assertEquals(
            2 to 2,
            PlayerSeriesNavigation.findPreviousEpisodeTarget(
                currentSeason = 2,
                currentEpisode = 3,
                seasons = seasons,
            ),
        )

        assertEquals(
            1 to 12,
            PlayerSeriesNavigation.findPreviousEpisodeTarget(
                currentSeason = 2,
                currentEpisode = 1,
                seasons = seasons,
            ),
        )

        assertNull(
            PlayerSeriesNavigation.findPreviousEpisodeTarget(
                currentSeason = 1,
                currentEpisode = 1,
                seasons = seasons,
            ),
        )
    }

    @Test
    fun `mergeSeasons and mergeEpisodeMetadataBySeason preserve richer metadata and sort specials last`() {
        val mergedSeasons = PlayerSeriesNavigation.mergeSeasons(
            primary = listOf(
                SeasonInfo(seasonNumber = 0, totalEpisodes = 2, resolutions = emptyList()),
                SeasonInfo(seasonNumber = 2, totalEpisodes = 5, resolutions = emptyList()),
                SeasonInfo(seasonNumber = 1, totalEpisodes = 10, resolutions = listOf(1080)),
            ),
            secondary = listOf(
                SeasonInfo(seasonNumber = 2, totalEpisodes = 8, resolutions = listOf(720)),
                SeasonInfo(seasonNumber = 3, totalEpisodes = 4, resolutions = emptyList()),
            ),
        )

        assertEquals(listOf(1, 2, 3, 0), mergedSeasons.map { it.seasonNumber })
        assertEquals(8, mergedSeasons.first { it.seasonNumber == 2 }.totalEpisodes)
        assertEquals(listOf(720), mergedSeasons.first { it.seasonNumber == 2 }.resolutions)

        val mergedMeta = PlayerSeriesNavigation.mergeEpisodeMetadataBySeason(
            existing = mapOf(
                1 to mapOf(
                    1 to EpisodeMetadata(
                        seasonNumber = 1,
                        episodeNumber = 1,
                        title = "Pilot",
                        overview = "",
                        durationMinutes = 0,
                        thumbnailUrl = "",
                    ),
                ),
            ),
            incoming = mapOf(
                1 to mapOf(
                    1 to EpisodeMetadata(
                        seasonNumber = 1,
                        episodeNumber = 1,
                        title = "Ignored Title",
                        overview = "Opening story",
                        durationMinutes = 48,
                        thumbnailUrl = "https://img.example/ep1.jpg",
                        isFiller = true,
                    ),
                    2 to EpisodeMetadata(
                        seasonNumber = 1,
                        episodeNumber = 2,
                        title = "Episode Two",
                    ),
                ),
                2 to mapOf(
                    1 to EpisodeMetadata(
                        seasonNumber = 2,
                        episodeNumber = 1,
                        title = "Season 2 Premiere",
                    ),
                ),
            ),
        )

        assertEquals(listOf(1, 2), mergedMeta.keys.toList())
        val ep1 = mergedMeta[1]!![1]!!
        assertEquals("Pilot", ep1.title)
        assertEquals("Opening story", ep1.overview)
        assertEquals(48, ep1.durationMinutes)
        assertEquals("https://img.example/ep1.jpg", ep1.thumbnailUrl)
        assertEquals(true, ep1.isFiller)
        assertEquals("Season 2 Premiere", mergedMeta[2]!![1]!!.title)
    }

    @Test
    fun `decodeJsDetailPath parses encoded js detail identifiers`() {
        assertEquals(
            Triple("addon_1", "moviebox", "https://example.com/show/42"),
            PlayerSeriesNavigation.decodeJsDetailPath("js::addon_1::moviebox::https://example.com/show/42"),
        )
        assertNull(PlayerSeriesNavigation.decodeJsDetailPath("tt1234567"))
        assertNull(PlayerSeriesNavigation.decodeJsDetailPath("js::addon_1::moviebox::"))
    }

    @Test
    fun `resolveEpisodePosterUrl prefers episode thumbnail then falls back to series poster and backdrop`() {
        val epWithThumb = EpisodeMetadata(
            seasonNumber = 1,
            episodeNumber = 1,
            title = "Pilot",
            thumbnailUrl = "https://img.example/ep1.jpg",
        )
        assertEquals(
            "https://img.example/ep1.jpg",
            PlayerSeriesNavigation.resolveEpisodePosterUrl(
                metadata = epWithThumb,
                seriesPosterUrl = "https://img.example/poster.jpg",
                seriesBackdropUrl = "https://img.example/backdrop.jpg",
            ),
        )

        val epWithoutThumb = EpisodeMetadata(
            seasonNumber = 1,
            episodeNumber = 2,
            title = "Second",
            thumbnailUrl = "",
        )
        assertEquals(
            "https://img.example/poster.jpg",
            PlayerSeriesNavigation.resolveEpisodePosterUrl(
                metadata = epWithoutThumb,
                seriesPosterUrl = "https://img.example/poster.jpg",
                seriesBackdropUrl = "https://img.example/backdrop.jpg",
            ),
        )

        assertEquals(
            "https://img.example/backdrop.jpg",
            PlayerSeriesNavigation.resolveEpisodePosterUrl(
                metadata = null,
                seriesPosterUrl = "",
                seriesBackdropUrl = "https://img.example/backdrop.jpg",
            ),
        )

        assertEquals(
            "",
            PlayerSeriesNavigation.resolveEpisodePosterUrl(
                metadata = null,
                seriesPosterUrl = "",
                seriesBackdropUrl = "",
            ),
        )
    }

    @Test
    fun `filterEpisodes matches episode number shorthand title and overview`() {
        val episodes = (1..15).toList()
        val meta = mapOf(
            1 to EpisodeMetadata(1, 1, "Winter Is Coming", overview = "Lord Stark is summoned"),
            2 to EpisodeMetadata(1, 2, "The Kingsroad", overview = "Heading south"),
            12 to EpisodeMetadata(1, 12, "Baelor", overview = "A shocking turn"),
        )

        assertEquals(episodes, PlayerSeriesNavigation.filterEpisodes(episodes, meta, "   ", seasonNumber = 1))
        assertEquals(listOf(2, 12), PlayerSeriesNavigation.filterEpisodes(episodes, meta, "2", seasonNumber = 1))
        assertEquals(listOf(12), PlayerSeriesNavigation.filterEpisodes(episodes, meta, "E12", seasonNumber = 1))
        assertEquals(listOf(12), PlayerSeriesNavigation.filterEpisodes(episodes, meta, "S1E12", seasonNumber = 1))
        assertEquals(listOf(2), PlayerSeriesNavigation.filterEpisodes(episodes, meta, "kingsroad", seasonNumber = 1))
        assertEquals(listOf(1), PlayerSeriesNavigation.filterEpisodes(episodes, meta, "stark", seasonNumber = 1))
        assertEquals(emptyList<Int>(), PlayerSeriesNavigation.filterEpisodes(episodes, meta, "nonexistent", seasonNumber = 1))
    }

    @Test
    fun `resolveSeasonEpisodeNumbers preserves offset episode numbering in later seasons`() {
        val season2Meta = (25..36).associateWith { ep ->
            EpisodeMetadata(seasonNumber = 2, episodeNumber = ep, title = "Episode $ep")
        }

        assertEquals(
            (25..36).toList(),
            PlayerSeriesNavigation.resolveSeasonEpisodeNumbers(
                seasonNumber = 2,
                totalEpisodesInSeason = 12,
                seasonMeta = season2Meta,
                currentSeason = 2,
                currentEpisode = 27,
            ),
        )

        // Standard 1-based season still returns 1..12
        val season1Meta = (1..12).associateWith { ep ->
            EpisodeMetadata(seasonNumber = 1, episodeNumber = ep, title = "Ep $ep")
        }
        assertEquals(
            (1..12).toList(),
            PlayerSeriesNavigation.resolveSeasonEpisodeNumbers(
                seasonNumber = 1,
                totalEpisodesInSeason = 12,
                seasonMeta = season1Meta,
                currentSeason = 1,
                currentEpisode = 1,
            ),
        )

        // Next / Previous episode navigation respects offset episode ranges
        val seasons = listOf(
            SeasonInfo(seasonNumber = 1, totalEpisodes = 24, resolutions = emptyList()),
            SeasonInfo(seasonNumber = 2, totalEpisodes = 12, resolutions = emptyList()),
        )
        val metaBySeason = mapOf(
            1 to (1..24).associateWith { EpisodeMetadata(1, it, "Ep $it") },
            2 to season2Meta,
        )
        assertEquals(
            2 to 26,
            PlayerSeriesNavigation.findNextEpisodeTarget(
                currentSeason = 2,
                currentEpisode = 25,
                seasons = seasons,
                totalEpisodesInSeason = 12,
                episodeMetadataBySeason = metaBySeason,
            ),
        )
        assertEquals(
            2 to 25,
            PlayerSeriesNavigation.findNextEpisodeTarget(
                currentSeason = 1,
                currentEpisode = 24,
                seasons = seasons,
                totalEpisodesInSeason = 24,
                episodeMetadataBySeason = metaBySeason,
            ),
        )
        assertEquals(
            1 to 24,
            PlayerSeriesNavigation.findPreviousEpisodeTarget(
                currentSeason = 2,
                currentEpisode = 25,
                seasons = seasons,
                episodeMetadataBySeason = metaBySeason,
            ),
        )
    }

    @Test
    fun `seasonAlignmentBonus prefers matching season entries over season 1 when requesting later seasons`() {
        val season1Score = EpisodeMetadataMatcher.scoreCandidate(
            query = "Jujutsu Kaisen Season 2",
            candidateTitles = listOf("Jujutsu Kaisen"),
            targetYear = null,
            candidateYear = null,
        ) + EpisodeMetadataMatcher.seasonAlignmentBonus(
            candidateTitles = listOf("Jujutsu Kaisen"),
            requestedSeason = 2,
        )
        val season2Score = EpisodeMetadataMatcher.scoreCandidate(
            query = "Jujutsu Kaisen Season 2",
            candidateTitles = listOf("Jujutsu Kaisen 2nd Season"),
            targetYear = null,
            candidateYear = null,
        ) + EpisodeMetadataMatcher.seasonAlignmentBonus(
            candidateTitles = listOf("Jujutsu Kaisen 2nd Season"),
            requestedSeason = 2,
        )

        assertTrue(season1Score < EpisodeMetadataMatcher.MIN_MATCH_SCORE)
        assertTrue(season2Score >= EpisodeMetadataMatcher.MIN_MATCH_SCORE)
        assertTrue(season2Score > season1Score)
    }
}
