package com.aperture.app.data.addon

import com.aperture.app.domain.model.MediaCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class M3uPlaylistParserTest {

    @Test
    fun looksLikeM3uPlaylist_detectsValidPlaylistsAndRejectsJson() {
        val m3u = """
            #EXTM3U
            #EXTINF:-1 tvg-logo="https://img.example.com/espn.png" group-title="Football",ESPN Live HD
            https://live.example.com/espn/index.m3u8
        """.trimIndent()

        assertTrue(M3uPlaylistParser.looksLikeM3uPlaylist(m3u))
        assertTrue(M3uPlaylistParser.looksLikeM3uPlaylist("https://live.example.com/stream.m3u8", "https://host.example.com/sports.m3u8"))
        assertFalse(M3uPlaylistParser.looksLikeM3uPlaylist("""{"id":"com.example","name":"Movie Addon"}""", "https://host.example.com/manifest.json"))
    }

    @Test
    fun parseEntries_extractsMetadataHeadersAndClassifiesLiveHighlightsReplays() {
        val m3u = """
            #EXTM3U
            #EXTINF:-1 tvg-id="espn1" tvg-logo="https://cdn.example.com/espn.png" group-title="Premier League",Sky Sports Live HD
            #EXTVLCOPT:http-referrer=https://sports.example.com/
            #EXTVLCOPT:http-user-agent=AperturePlayer/2.0
            https://stream.example.com/live/sky.m3u8
            #EXTINF:420 tvg-logo="https://cdn.example.com/hl.png" group-title="Premier League",Arsenal vs Liverpool Extended Highlights
            https://cdn.example.com/vod/ars-liv-highlights.mp4
            #EXTINF:5400 group-title="Formula 1",Monaco GP Full Match Replay
            https://cdn.example.com/vod/monaco-replay.mp4
            #EXTINF:-1 group-title="Premier League",Duplicate Sky Sports
            https://stream.example.com/live/sky.m3u8
        """.trimIndent()

        val entries = M3uPlaylistParser.parseEntries(m3u, "https://host.example.com/sports.m3u")
        assertEquals(3, entries.size)

        val live = entries[0]
        assertEquals("Sky Sports Live HD", live.title)
        assertEquals("Premier League", live.groupTitle)
        assertEquals("https://cdn.example.com/espn.png", live.logoUrl)
        assertEquals("espn1", live.tvgId)
        assertEquals("https://sports.example.com/", live.headers["Referer"])
        assertEquals("AperturePlayer/2.0", live.headers["User-Agent"])
        assertTrue(live.isLive)
        assertFalse(live.isHighlight)
        assertEquals("LIVE", live.badgeLabel)

        val highlight = entries[1]
        assertTrue(highlight.isHighlight)
        assertFalse(highlight.isLive)
        assertEquals("HIGHLIGHT", highlight.badgeLabel)

        val replay = entries[2]
        assertTrue(replay.isReplay)
        assertFalse(replay.isLive)
        assertEquals("REPLAY", replay.badgeLabel)
    }

    @Test
    fun parseEntries_handlesSingleHlsMediaPlaylistAsLiveStream() {
        val mediaPlaylist = """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXT-X-TARGETDURATION:6
            #EXTINF:6.0,
            segment0.ts
            #EXTINF:6.0,
            segment1.ts
        """.trimIndent()

        val entries = M3uPlaylistParser.parseEntries(mediaPlaylist, "https://live.example.com/championship_feed.m3u8")
        assertEquals(1, entries.size)
        assertTrue(entries[0].isLive)
        assertEquals("https://live.example.com/championship_feed.m3u8", entries[0].streamUrl)
        assertEquals("LIVE", entries[0].badgeLabel)
    }

    @Test
    fun toHomeFeed_createsLiveNowHighlightsAndLeagueSectionsWithSportsCategory() {
        val m3u = """
            #EXTM3U
            #EXTINF:-1 tvg-logo="https://cdn.example.com/a.png" group-title="NBA",NBA TV Live
            https://stream.example.com/nba.m3u8
            #EXTINF:300 group-title="NBA",Lakers vs Celtics Highlights
            https://cdn.example.com/lakers.mp4
        """.trimIndent()

        val entries = M3uPlaylistParser.parseEntries(m3u)
        val (banners, sections) = M3uPlaylistParser.toHomeFeed(entries, "Sports Hub")

        assertEquals(1, banners.size)
        assertEquals(listOf("Live Now", "Highlights & Replays", "NBA"), sections.map { it.title })
        assertTrue(sections.flatMap { it.items }.all { it.category == MediaCategory.SPORTS })
        assertEquals("LIVE", sections[0].items[0].cornerBadge)
        assertEquals("HIGHLIGHT", sections[1].items[0].cornerBadge)
    }

    @Test
    fun toStreamSource_preservesHeadersAndDetectsContainer() {
        val liveEntry = M3uChannelEntry(
            id = "abc123",
            title = "Match 1080p Live",
            streamUrl = "https://live.example.com/match.m3u8",
            headers = mapOf("Referer" to "https://ref.example.com/"),
            isLive = true,
        )
        val liveStream = M3uPlaylistParser.toStreamSource(liveEntry, "sports.m3u.test", "Sports Test")
        assertEquals("hls", liveStream.container)
        assertEquals("application/x-mpegURL", liveStream.mimeType)
        assertEquals("https://ref.example.com/", liveStream.headers["Referer"])
        assertEquals(1080, liveStream.resolution)

        val vodEntry = M3uChannelEntry(
            id = "def456",
            title = "Goals Recap Highlight",
            streamUrl = "https://cdn.example.com/recap.mp4",
            isLive = false,
            isHighlight = true,
        )
        val vodStream = M3uPlaylistParser.toStreamSource(vodEntry, "sports.m3u.test", "Sports Test")
        assertEquals("mp4", vodStream.container)
        assertEquals("video/mp4", vodStream.mimeType)
    }

    @Test
    fun addonContentCategory_classifiesSportsAndPreservesOtherCategories() {
        assertEquals(
            setOf(AddonContentCategory.SPORTS, AddonContentCategory.LIVE),
            AddonContentCategory.fromRawTypes(listOf("sports", "live", "highlights")),
        )
        assertEquals(
            setOf(AddonContentCategory.MOVIES_TV, AddonContentCategory.LIVE),
            AddonContentCategory.fromRawTypes(listOf("movie", "series", "iptv")),
        )
        assertEquals(
            setOf(AddonContentCategory.LIVE, AddonContentCategory.SPORTS),
            AddonContentCategory.fromRawTypes(emptyList(), name = "Global Football IPTV"),
        )
        assertEquals(
            AddonContentCategory.LIVE,
            AddonContentCategory.fromRawTypes(listOf("live")).primaryCategory(),
        )
        assertEquals(
            setOf(AddonContentCategory.ANIME),
            AddonContentCategory.fromRawTypes(listOf("anime")),
        )
        assertEquals(MediaCategory.SPORTS, StremioHttpClient.categoryForStremioType("sports"))
        assertEquals(MediaCategory.SPORTS, StremioHttpClient.categoryForStremioType("live"))
        assertEquals(MediaCategory.SPORTS, StremioHttpClient.categoryForStremioType("highlights"))
        assertEquals(MediaCategory.SPORTS, MediaCategory.fromSubjectType(13))
    }
}
