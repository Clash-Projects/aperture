package com.aperture.app.data.tracker

import com.aperture.app.data.local.WatchProgressEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class TraktHistoryPayloadTest {
    private fun entry(id: String, season: Int, episode: Int) = WatchProgressEntity(
        key = "$id:$season:$episode",
        subjectId = id,
        title = "Title",
        posterUrl = "",
        backdropUrl = "",
        categoryValue = 0,
        season = season,
        episode = episode,
        positionMs = 1,
        durationMs = 1,
        lastWatchedAtMs = 0L,
        completed = true,
    )

    @Test
    fun `groups episodes by show and season`() {
        val payload = TraktHistorySync.historyPayload(
            listOf(entry("tt0000001", 0, 0), entry("embed:x:tt0000002", 1, 1), entry("tt0000002", 1, 2)),
        )
        val at = "\"watched_at\":\"1970-01-01T00:00:00Z\""
        assertEquals(
            "{\"movies\":[{$at,\"ids\":{\"imdb\":\"tt0000001\"}}]," +
                "\"shows\":[{\"ids\":{\"imdb\":\"tt0000002\"},\"seasons\":[{\"number\":1," +
                "\"episodes\":[{\"number\":1,$at},{\"number\":2,$at}]}]}]}",
            payload.toString(),
        )
    }
}
