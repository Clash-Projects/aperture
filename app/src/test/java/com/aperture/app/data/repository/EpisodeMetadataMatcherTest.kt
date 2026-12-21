package com.aperture.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EpisodeMetadataMatcherTest {

    @Test
    fun `cleans language tags and extracts season suffix`() {
        assertEquals(
            "Attack on Titan Season 2",
            EpisodeMetadataMatcher.cleanShowTitle("Attack on Titan Season 2 [Hindi] (Dub)"),
        )
        assertEquals(
            "Attack on Titan",
            EpisodeMetadataMatcher.stripSeasonSuffix("Attack on Titan Season 2"),
        )
        assertEquals(
            2,
            EpisodeMetadataMatcher.extractSeasonNumber("Attack on Titan Season 2"),
        )
    }

    @Test
    fun `scores exact title and matching year highest`() {
        val exactMatch = EpisodeMetadataMatcher.scoreCandidate(
            query = "Breaking Bad",
            candidateTitles = listOf("Breaking Bad"),
            targetYear = 2008,
            candidateYear = 2008,
        )
        val wrongShow = EpisodeMetadataMatcher.scoreCandidate(
            query = "Breaking Bad",
            candidateTitles = listOf("Breaking In"),
            targetYear = 2008,
            candidateYear = 2011,
        )
        assertTrue(exactMatch >= EpisodeMetadataMatcher.MIN_MATCH_SCORE)
        assertTrue(wrongShow < EpisodeMetadataMatcher.MIN_MATCH_SCORE)
        assertTrue(exactMatch > wrongShow)
    }
}
