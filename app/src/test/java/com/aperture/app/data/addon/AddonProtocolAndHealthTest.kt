package com.aperture.app.data.addon

import com.aperture.app.data.provider.JsReadingBridge
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AddonProtocolAndHealthTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Test
    fun `StremioResourceSpec enforces per-resource types and idPrefixes`() {
        val manifestJson = """
            {
              "id": "org.example.scoped",
              "name": "Scoped Stremio Addon",
              "version": "1.0.0",
              "baseUrl": "https://addon.example.com",
              "resources": [
                { "name": "meta", "types": ["movie"], "idPrefixes": ["tt"] },
                { "name": "stream", "types": ["series"], "idPrefixes": ["kitsu:"] },
                "subtitles"
              ],
              "types": ["movie", "series"],
              "catalogs": [
                {
                  "type": "movie",
                  "id": "discover",
                  "name": "Discover",
                  "extra": [
                    { "name": "search", "isRequired": true },
                    { "name": "genre", "options": ["Action", "Drama"] },
                    { "name": "skip" }
                  ]
                }
              ]
            }
        """.trimIndent()

        val manifest = AddonManifestParser.parse(manifestJson, json = json).getOrThrow()
        assertTrue(manifest.supportsStremioResource("meta", "movie", "tt1234567"))
        assertFalse(manifest.supportsStremioResource("meta", "series", "tt1234567"))
        assertFalse(manifest.supportsStremioResource("meta", "movie", "kitsu:123"))

        assertTrue(manifest.supportsStremioResource("stream", "series", "kitsu:42"))
        assertFalse(manifest.supportsStremioResource("stream", "series", "tt1234567"))
        assertTrue(manifest.supportsStremioSubtitles)

        val cat = manifest.stremioCatalogs.single()
        assertTrue(cat.supportsSearch)
        assertTrue(cat.requiresSearch)
        assertTrue(cat.supportsGenre)
        assertTrue(cat.supportsSkip)
        assertEquals(listOf("Action", "Drama"), cat.genres)
    }

    @Test
    fun `StremioHttpClient buildCatalogUrl encodes search genre and skip extras`() {
        val catalog = StremioCatalogEntry(
            type = "series",
            id = "top",
            name = "Top",
            supportsSearch = true,
            supportsGenre = true,
            supportsSkip = true,
        )
        val plain = StremioHttpClient.buildCatalogUrl("https://addon.example.com/", catalog)
        assertEquals("https://addon.example.com/catalog/series/top.json", plain)

        val filtered = StremioHttpClient.buildCatalogUrl(
            baseUrl = "https://addon.example.com",
            catalog = catalog,
            searchQuery = "Solo Leveling",
            genre = "Action",
            skip = 40,
        )
        assertEquals(
            "https://addon.example.com/catalog/series/top/search=Solo%20Leveling&genre=Action&skip=40.json",
            filtered,
        )
    }

    @Test
    fun `AddonManifestParser detects Zangetsu Sora Seanime LNReader and Legado formats`() {
        val zangetsuScript = """
            function getInfo() { return { name: "DemoZ", type: "anime" }; }
            function getVideoSources(epUrl) { return extractVideo(epUrl, {}); }
        """.trimIndent()
        val zManifest = AddonManifestParser.parse(zangetsuScript, "https://example.com/demoz.js", json).getOrThrow()
        assertEquals(AddonEcosystem.ZANGETSU, zManifest.resolvedEcosystem)
        assertEquals("zangetsu", zManifest.providers.single().scriptFormat)

        val soraScript = """
            async function extractEpisodes(url) { return []; }
            async function extractStreamUrl(url) { return "https://cdn.example.com/v.m3u8"; }
        """.trimIndent()
        val sManifest = AddonManifestParser.parse(soraScript, "https://example.com/sora_mod.js", json).getOrThrow()
        assertEquals(AddonEcosystem.OTHERS, sManifest.resolvedEcosystem)
        assertEquals("sora", sManifest.providers.single().scriptFormat)

        val lnScript = """
            exports.default = {
              id: "demo-novel",
              name: "Demo Novel",
              popularNovels: async function(page) { return []; },
              parseNovel: async function(path) { return {}; },
              parseChapter: async function(path) { return "<p>Hi</p>"; }
            };
        """.trimIndent()
        val lnManifest = AddonManifestParser.parse(lnScript, "https://example.com/novel.js", json).getOrThrow()
        assertEquals("lnreader", lnManifest.providers.single().scriptFormat)
        assertTrue(AddonContentCategory.NOVELS in lnManifest.supportedCategories())

        val legadoArray = """
            [
              {
                "bookSourceName": "Sample Novel Book",
                "bookSourceUrl": "https://books.example.com",
                "bookSourceGroup": "Light Novel",
                "ruleSearch": { "bookList": ".item" },
                "ruleContent": { "content": "#chapter" }
              }
            ]
        """.trimIndent()
        val legadoManifest = AddonManifestParser.parse(legadoArray, "https://example.com/books.json", json).getOrThrow()
        assertEquals("legado", legadoManifest.providers.single().format)
        assertEquals("legado", legadoManifest.providers.single().scriptFormat)
        assertTrue("novel" in legadoManifest.capabilities)
    }

    @Test
    fun `SourceHealthStore ranks fastest recent providers first and cools repeated timeouts`() {
        val store = SourceHealthStore()
        val now = 1_000_000L
        store.recordSuccess("slow", latencyMs = 1800L, nowMs = now)
        store.recordSuccess("fast", latencyMs = 120L, nowMs = now)
        store.recordFailure("dead", ProviderFailureReason.TIMED_OUT, nowMs = now)
        store.recordFailure("dead", ProviderFailureReason.TIMED_OUT, nowMs = now + 1000L)

        assertTrue(store.isCoolingDown("dead", nowMs = now + 5000L))
        assertFalse(store.isCoolingDown("fast", nowMs = now + 5000L))

        val ranked = store.rank(
            listOf("dead", "unknown", "slow", "fast"),
            keyOf = { it },
            nowMs = now + 5000L,
        )
        assertEquals(listOf("fast", "slow", "unknown", "dead"), ranked)
    }

    @Test
    fun `NuvioJsRunner parseJsSubtitles extracts top-level and per-stream subtitles`() {
        val raw = """
            {
              "streams": [
                {
                  "url": "https://cdn.example.net/master.m3u8",
                  "quality": "1080p",
                  "subtitles": [
                    { "url": "https://cdn.example.net/s1.vtt", "lang": "es", "label": "Spanish" }
                  ]
                }
              ],
              "subtitles": [
                { "url": "https://cdn.example.net/en.vtt", "lang": "en", "label": "English" }
              ]
            }
        """.trimIndent()
        val subs = NuvioJsRunner.parseJsSubtitles(raw, "nuvio:test", json)
        assertEquals(2, subs.size)
        assertEquals("English", subs[0].languageName)
        assertEquals("Spanish", subs[1].languageName)
    }

    @Test
    fun `JsReadingBridge parses manga pages with headers and rejects invalid novel chapter`() {
        val pagesJson = """
            {
              "data": [
                { "url": "https://img.example.com/1.webp", "headers": { "Referer": "https://manga.example.com/" } },
                "https://img.example.com/2.webp"
              ]
            }
        """.trimIndent()
        val pages = JsReadingBridge.parsePages(pagesJson, json).getOrThrow()
        assertEquals(2, pages.size)
        assertEquals("https://manga.example.com/", pages[0].headers["Referer"])

        val validChapter = JsReadingBridge.parseNovelContent(
            """{"data":"<p>Chapter text</p>"}""",
            fallbackTitle = "Ch 1",
            json = json,
        )
        assertTrue(validChapter.isSuccess)
        assertEquals("<p>Chapter text</p>", validChapter.getOrThrow().html)

        val brokenChapter = JsReadingBridge.parseNovelContent(
            """{"data":null}""",
            fallbackTitle = "Ch 1",
            json = json,
        )
        assertTrue(brokenChapter.isFailure)
        assertNotNull(brokenChapter.exceptionOrNull())
    }

    @Test
    fun `AddonManifestParser parses Zangetsu-style index json with sources file singular type and relative logo`() {
        val indexJson = """
            {
              "name": "Sample JS Providers",
              "description": "Demo repo using sources + file + singular type",
              "sources": [
                {
                  "id": "demo_anime",
                  "name": "Demo Anime",
                  "version": "1.0.2",
                  "type": "anime",
                  "lang": "en",
                  "file": "providers/demo_anime.js",
                  "logo": "icons/demo_anime.png",
                  "nsfw": false
                },
                {
                  "id": "demo_movie",
                  "name": "Demo Movie",
                  "version": "1.0.4",
                  "type": "movie",
                  "lang": "hi",
                  "file": "providers/demo_movie.js",
                  "nsfw": false
                }
              ]
            }
        """.trimIndent()

        val manifest = AddonManifestParser.parse(
            rawJson = indexJson,
            sourceUrl = "https://raw.example.com/owner/repo/main/index.json",
            json = json,
        ).getOrThrow()

        assertEquals(AddonManifest.TYPE_PROVIDER_REPO, manifest.type)
        assertEquals(2, manifest.providers.size)

        val anime = manifest.providers[0]
        assertEquals("https://raw.example.com/owner/repo/main/providers/demo_anime.js", anime.sourceUrl)
        assertEquals("https://raw.example.com/owner/repo/main/icons/demo_anime.png", anime.logoUrl)
        assertEquals(listOf("anime"), anime.types)
        assertEquals("js", anime.format)
        assertEquals("zangetsu", anime.scriptFormat)

        val movie = manifest.providers[1]
        assertEquals("https://raw.example.com/owner/repo/main/providers/demo_movie.js", movie.sourceUrl)
        assertEquals(listOf("movie"), movie.types)
        assertEquals(listOf("hi"), movie.languages)
    }

    @Test
    fun `AddonManifestParser resolves extractor file field and keeps REST_EMBED intact`() {
        val repoJson = """
            {
              "name": "Repo With Extractors",
              "sources": [{ "id": "s1", "name": "Src", "file": "providers/s1.js", "type": "anime" }],
              "extractors": [{ "id": "mp4up", "name": "Mp4upload", "hosts": ["mp4upload.com"], "file": "extractors/mp4upload.js" }]
            }
        """.trimIndent()
        val repo = AddonManifestParser.parse(
            rawJson = repoJson,
            sourceUrl = "https://raw.example.com/o/r/main/index.json",
            json = json,
        ).getOrThrow()
        assertEquals(1, repo.extractors.size)
        assertEquals("https://raw.example.com/o/r/main/extractors/mp4upload.js", repo.extractors[0].sourceUrl)

        val embedJson = """
            {
              "id": "pm.ani.official",
              "name": "Ani.pm",
              "version": "1.0.0",
              "type": "REST_EMBED",
              "baseUrl": "https://api.example.org",
              "sources": ["sub", "dub"],
              "endpoints": {
                "searchPath": "/search?q={query}",
                "detailPath": "/anime/{id}"
              }
            }
        """.trimIndent()
        val embed = AddonManifestParser.parse(rawJson = embedJson, json = json).getOrThrow()
        assertEquals(AddonManifest.TYPE_REST_EMBED, embed.type)
        assertTrue(!embed.isProviderRepo)
    }

    @Test
    fun `NuvioJsRunner parses Zangetsu home rows and detail episodes or chapters`() {
        val homeJson = """
            {
              "sections": [
                {
                  "title": "Trending Now",
                  "items": [
                    { "id": "abc", "title": "Show One", "url": "abc", "cover": "https://img.example.com/1.jpg", "type": "anime" }
                  ]
                }
              ]
            }
        """.trimIndent()
        val sections = NuvioJsRunner.parseJsHomeSections(homeJson, "Fallback", json).getOrThrow()
        assertEquals(1, sections.size)
        assertEquals("Trending Now", sections[0].title)
        assertEquals("Show One", sections[0].items[0].title)

        val detailJson = """
            {
              "detail": {
                "id": "abc",
                "title": "Show One",
                "url": "abc",
                "cover": "https://img.example.com/1.jpg",
                "description": "Synopsis",
                "genres": ["Action", "Fantasy"],
                "episodes": [
                  { "id": "ep1", "title": "Episode 1", "number": 1, "url": "proto://abc/sub/1" },
                  { "id": "ep2", "title": "Episode 2", "number": 2, "url": "proto://abc/sub/2" }
                ]
              }
            }
        """.trimIndent()
        val detail = NuvioJsRunner.parseJsDetail(detailJson, "abc", "Fallback", json).getOrThrow()
        assertEquals("Show One", detail.title)
        assertEquals(2, detail.episodes.size)
        assertEquals("proto://abc/sub/2", detail.episodes[1].url)

        val novelJson = """
            {
              "detail": {
                "name": "Sample Novel",
                "path": "novels/sample",
                "chapters": [
                  { "name": "Chapter 1", "path": "novels/sample/ch1", "chapterNumber": 1 }
                ]
              }
            }
        """.trimIndent()
        val novel = NuvioJsRunner.parseJsDetail(novelJson, "novels/sample", "Fallback", json).getOrThrow()
        assertEquals("Sample Novel", novel.title)
        assertEquals(1, novel.episodes.size)
        assertEquals("novels/sample/ch1", novel.episodes[0].url)
    }

    @Test
    fun `StremioProtocolParser formatVideoId handles IMDB Kitsu MAL AniList TMDB TVDB and movies`() {
        assertEquals("tt0903747:2:5", StremioProtocolParser.formatVideoId("tt0903747", 2, 5, isSeries = true))
        assertEquals("tt0903747:2:5", StremioProtocolParser.formatVideoId("tt0903747:2:5", 9, 9, isSeries = true))
        assertEquals("tt0133093", StremioProtocolParser.formatVideoId("tt0133093", 1, 1, isSeries = false))
        assertEquals("kitsu:12345:7", StremioProtocolParser.formatVideoId("kitsu:12345", 1, 7, isSeries = true))
        assertEquals("kitsu:12345:7", StremioProtocolParser.formatVideoId("kitsu:12345:7", 2, 3, isSeries = true))
        assertEquals("mal:5114:12", StremioProtocolParser.formatVideoId("mal:5114", 1, 12, isSeries = true))
        assertEquals("anilist:154587:4", StremioProtocolParser.formatVideoId("anilist:154587", 1, 4, isSeries = true))
        assertEquals("tmdb:1399:3:9", StremioProtocolParser.formatVideoId("tmdb:1399", 3, 9, isSeries = true))
        assertEquals("tvdb:81189:5:16", StremioProtocolParser.formatVideoId("tvdb:81189", 5, 16, isSeries = true))
        assertEquals("custom123:1:2", StremioProtocolParser.formatVideoId("custom123", 1, 2, isSeries = true))
    }

    @Test
    fun `AddonManifestParser extracts Stremio behaviorHints requiresGenre and querySuffix`() {
        val manifestJson = """
            {
              "id": "org.example.configurable",
              "name": "Configurable Addon",
              "version": "2.0.0",
              "types": ["movie", "series", "tv"],
              "behaviorHints": {
                "adult": true,
                "configurable": true,
                "configurationRequired": true
              },
              "resources": ["catalog", "stream"],
              "catalogs": [
                {
                  "type": "movie",
                  "id": "streaming",
                  "name": "Streaming",
                  "extra": [
                    { "name": "genre", "isRequired": true, "options": ["Netflix", "Prime"] }
                  ]
                },
                {
                  "type": "series",
                  "id": "legacy_req",
                  "name": "Legacy Required",
                  "extraRequired": ["genre"],
                  "genres": ["Drama", "Comedy"]
                }
              ]
            }
        """.trimIndent()

        val manifest = AddonManifestParser.parse(
            rawJson = manifestJson,
            sourceUrl = "https://addon.example.com/manifest.json?key=abc123",
            json = json,
        ).getOrThrow()

        assertTrue(manifest.isNsfw)
        assertTrue(manifest.stremioConfigurable)
        assertTrue(manifest.stremioConfigurationRequired)
        assertEquals("key=abc123", manifest.stremioQuerySuffix)
        assertTrue(manifest.stremioCatalogs[0].requiresGenre)
        assertTrue(manifest.stremioCatalogs[1].requiresGenre)
    }

    @Test
    fun `StremioProtocolParser parseMetaDetail keeps Season 0 Specials last singular genre defaultVideoId and embedded streams`() {
        val metaJson = """
            {
              "meta": {
                "id": "tt1234567",
                "type": "series",
                "name": "Example Show",
                "poster": "//img.example.com/poster.jpg",
                "genre": "Sci-Fi",
                "genres": ["Drama"],
                "behaviorHints": { "defaultVideoId": "tt1234567:1:1" },
                "videos": [
                  { "id": "tt1234567:0:1", "title": "Holiday Special", "season": 0, "episode": 1 },
                  {
                    "id": "tt1234567:1:1",
                    "title": "Pilot",
                    "season": 1,
                    "episode": 1,
                    "streams": [
                      { "url": "//cdn.example.com/pilot.m3u8", "title": "1080p HLS" }
                    ]
                  },
                  { "id": "tt1234567:2:1", "title": "Return", "season": 2, "episode": 1 }
                ]
              }
            }
        """.trimIndent()

        val manifest = AddonManifest(
            id = "org.example.meta",
            name = "Meta Addon",
            version = "1.0.0",
            type = AddonManifest.TYPE_STREMIO_HTTP,
            baseUrl = "https://meta.example.com",
        )
        val detail = StremioProtocolParser.parseMetaDetail(
            body = metaJson,
            fallbackType = "series",
            fallbackId = "tt1234567",
            allowNsfwContent = true,
            json = json,
            manifest = manifest,
        )
        assertNotNull(detail)
        detail!!
        assertEquals("https://img.example.com/poster.jpg", detail.posterUrl)
        assertEquals("tt1234567:1:1", detail.defaultVideoId)
        assertTrue(detail.genres.contains("Sci-Fi") && detail.genres.contains("Drama"))
        assertEquals(listOf(1, 2, 0), detail.seasons.keys.toList())
        assertEquals(1, detail.seasons[1]!!.single().streams.size)
        assertEquals("https://cdn.example.com/pilot.m3u8", detail.seasons[1]!!.single().streams.single().url)
    }

    @Test
    fun `StremioProtocolParser parseStreams handles ytId infoHash fileIdx proxyHeaders and ISO subtitle names`() {
        val body = """
            {
              "streams": [
                {
                  "name": "Direct",
                  "title": "Sample 4K",
                  "url": "https://cdn.example.com/movie.mkv",
                  "behaviorHints": {
                    "filename": "Sample.2025.2160p.WEB-DL.x265.mkv",
                    "videoSize": 2147483648,
                    "proxyHeaders": {
                      "request": {
                        "Host": "should-be-skipped.example.com",
                        "Connection": "keep-alive",
                        "Referer": "https://origin.example.com/"
                      }
                    }
                  },
                  "subtitles": [
                    { "url": "https://subs.example.com/en.srt", "lang": "eng" },
                    { "url": "https://subs.example.com/hi.srt", "lang": "hin" }
                  ]
                },
                {
                  "name": "Torrent A",
                  "infoHash": "0123456789abcdef0123456789abcdef01234567",
                  "fileIdx": 1,
                  "sources": ["tracker:udp://tracker.example.com:6969/announce"]
                },
                {
                  "name": "Torrent B",
                  "infoHash": "0123456789abcdef0123456789abcdef01234567",
                  "fileIdx": 2
                },
                {
                  "name": "YouTube",
                  "ytId": "dQw4w9WgXcQ"
                }
              ]
            }
        """.trimIndent()

        val manifest = AddonManifest(
            id = "org.example.streams",
            name = "Stream Addon",
            version = "1.0.0",
            type = AddonManifest.TYPE_STREMIO_HTTP,
            baseUrl = "https://stream.example.com",
        )
        val parsed = StremioProtocolParser.parseStreams(body, manifest, json)
        assertFalse(parsed.hadTorrentOnlyStreams)
        assertEquals(4, parsed.streams.size)

        val torrentOnly = StremioProtocolParser.parseStreams(
            """{"streams":[{"infoHash":"0123456789abcdef0123456789abcdef01234567"}]}""",
            manifest,
            json,
        )
        assertTrue(torrentOnly.hadTorrentOnlyStreams)

        val direct = parsed.streams.first { it.url.startsWith("https://cdn.example.com") }
        assertEquals(2160, direct.resolution)
        assertEquals(2147483648L, direct.sizeBytes)
        assertFalse(direct.headers.containsKey("Host"))
        assertFalse(direct.headers.containsKey("Connection"))
        assertEquals("https://origin.example.com/", direct.headers["Referer"])

        val magnets = parsed.streams.filter { it.format == "MAGNET" }
        assertEquals(2, magnets.size)
        assertEquals(1, com.aperture.app.data.debrid.DebridResolver.extractFileIndex(magnets[0].url))
        assertEquals(2, com.aperture.app.data.debrid.DebridResolver.extractFileIndex(magnets[1].url))

        val yt = parsed.streams.first { it.format == "EXTERNAL" }
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", yt.url)

        assertEquals(listOf("English", "Hindi"), parsed.subtitles.map { it.languageName })
    }

    @Test
    fun `supportsStremioSubtitlesFor and buildSubtitlesUrl enforce prefixes and encode extras`() {
        val manifestJson = """
            {
              "id": "org.example.subs",
              "name": "Subs Addon",
              "version": "1.0.0",
              "resources": [
                { "name": "subtitles", "types": ["movie", "series"], "idPrefixes": ["tt"] }
              ]
            }
        """.trimIndent()
        val manifest = AddonManifestParser.parse(manifestJson, "https://subs.example.com/manifest.json", json).getOrThrow()
        assertTrue(manifest.supportsStremioSubtitlesFor("movie", "tt0133093"))
        assertFalse(manifest.supportsStremioSubtitlesFor("movie", "kitsu:123"))

        val url = StremioProtocolParser.buildSubtitlesUrl(
            baseUrl = "https://subs.example.com",
            type = "movie",
            videoId = "tt0133093",
            filename = "The Matrix.mkv",
            videoSize = 123456L,
            querySuffix = "lang=en",
        )
        assertEquals(
            "https://subs.example.com/subtitles/movie/tt0133093/videoSize=123456&filename=The%20Matrix.mkv.json?lang=en",
            url,
        )
    }

    @Test
    fun `StremioProtocolParser parseMetaDetail extracts castMembers runtimeMinutes and contentRating`() {
        val metaJson = """
            {
              "meta": {
                "id": "tt0903747",
                "type": "series",
                "name": "Breaking Bad",
                "runtime": "47 min",
                "ageRating": "TV-MA",
                "credits_cast": [
                  { "name": "Bryan Cranston", "character": "Walter White" }
                ],
                "cast": ["Bryan Cranston", "Aaron Paul"],
                "videos": [
                  { "id": "tt0903747:1:1", "title": "Pilot", "season": 1, "episode": 1 }
                ]
              }
            }
        """.trimIndent()
        val manifest = AddonManifest(
            id = "org.example.cinemeta",
            name = "Cinemeta",
            version = "1.0.0",
            type = AddonManifest.TYPE_STREMIO_HTTP,
            baseUrl = "https://v3-cinemeta.strem.io",
        )
        val detail = StremioProtocolParser.parseMetaDetail(
            body = metaJson,
            fallbackType = "series",
            fallbackId = "tt0903747",
            allowNsfwContent = true,
            json = json,
            manifest = manifest,
        )!!
        assertEquals(47, detail.runtimeMinutes)
        assertEquals("TV-MA", detail.contentRating)
        assertTrue(detail.castMembers.any { it.name == "Bryan Cranston" && it.character == "Walter White" })
        assertTrue(detail.castMembers.any { it.name == "Aaron Paul" })
    }

    @Test
    fun `NuvioJsRunner parseJsDetail extracts multi-season episodes runtime year rating and cast`() {
        val raw = """
            {
              "detail": {
                "id": "show-42",
                "title": "Sample Drama",
                "year": "2023",
                "rating": "8.9",
                "runtime": 42,
                "cast": [
                  { "name": "Actor One", "character": "Lead", "avatarUrl": "https://img.example.com/a1.jpg" },
                  "Actor Two"
                ],
                "seasons": [
                  {
                    "seasonNumber": 1,
                    "episodes": [
                      { "id": "s1e1", "number": 1, "title": "Start", "url": "https://example.com/s1e1" }
                    ]
                  },
                  {
                    "seasonNumber": 2,
                    "episodes": [
                      { "id": "s2e1", "number": 1, "title": "Next", "url": "https://example.com/s2e1" },
                      { "id": "s2e2", "number": 2, "title": "Finale", "url": "https://example.com/s2e2" }
                    ]
                  }
                ]
              }
            }
        """.trimIndent()
        val detail = NuvioJsRunner.parseJsDetail(raw, "show-42", "Fallback", json).getOrThrow()
        assertEquals("2023", detail.releaseYear)
        assertEquals("8.9", detail.rating)
        assertEquals(42, detail.runtimeMinutes)
        assertEquals(2, detail.cast.size)
        assertEquals("Actor One", detail.cast[0].name)
        assertEquals("Lead", detail.cast[0].character)
        assertEquals(3, detail.episodes.size)
        assertEquals(1, detail.episodes[0].season)
        assertEquals(2, detail.episodes[1].season)
        assertEquals(2, detail.episodes[2].number)
    }

    @Test
    fun `AddonWatchHistoryRepository resolveAddonTarget routes addon items and preserves direct rest details`() {
        val stremioAddon = InstalledAddon(
            manifest = AddonManifest(
                id = "org.stremio.test",
                name = "Stremio Test",
                version = "1.0.0",
                type = AddonManifest.TYPE_STREMIO_HTTP,
                stremioResources = listOf("catalog", "meta", "stream"),
                baseUrl = "https://stremio.example.com",
            ),
            sourceUrl = "https://stremio.example.com/manifest.json",
            isEnabled = true,
        )
        val directMovieBox = InstalledAddon(
            manifest = AddonManifest(
                id = "com.moviebox.rest",
                name = "MovieBox",
                version = "1.0.0",
                type = AddonManifest.TYPE_REST_DIRECT,
                baseUrl = "https://moviebox.example.com",
                endpoints = AddonEndpoints(searchPath = "/search"),
            ),
            sourceUrl = "https://moviebox.example.com/manifest.json",
            isEnabled = true,
        )
        val attrs = mapOf(
            "tt0903747" to com.aperture.app.data.preferences.AddonWatchAttribution(
                addonId = "org.stremio.test",
                sourceItemId = "tt0903747",
            ),
            "mb-100" to com.aperture.app.data.preferences.AddonWatchAttribution(
                addonId = "com.moviebox.rest",
                sourceItemId = "mb-100",
            ),
            "anilist-99" to com.aperture.app.data.preferences.AddonWatchAttribution(
                addonId = AddonHubConfig.ANILIST_ANIME_CATALOG_ID,
                sourceItemId = "99",
            ),
        )
        val addons = listOf(stremioAddon, directMovieBox)

        assertEquals(
            "org.stremio.test" to "tt0903747",
            com.aperture.app.data.preferences.AddonWatchHistoryRepository.resolveAddonTarget("tt0903747", "", attrs, addons),
        )
        assertEquals(
            AddonHubConfig.ANILIST_ANIME_CATALOG_ID to "99",
            com.aperture.app.data.preferences.AddonWatchHistoryRepository.resolveAddonTarget("anilist-99", "", attrs, addons),
        )
        assertEquals(
            null,
            com.aperture.app.data.preferences.AddonWatchHistoryRepository.resolveAddonTarget("mb-100", "movie-slug", attrs, addons),
        )
    }

    @Test
    fun `NuvioJsRunner parseJsResult preserves container mimeType and headers for extensionless HLS streams`() {
        val raw = """
            {
              "streams": [
                {
                  "url": "https://media.settlar.io/v1/object/abc123def",
                  "quality": "1080p",
                  "container": "hls",
                  "mimeType": "application/x-mpegURL",
                  "headers": {
                    "referer": "https://embed.example.com/",
                    "Origin": "https://embed.example.com",
                    "user-agent": "Mozilla/5.0 ApertureTest"
                  }
                },
                {
                  "url": "https://cdn.example.net/video/direct",
                  "quality": "720p",
                  "container": "mp4",
                  "mimeType": "video/mp4"
                }
              ]
            }
        """.trimIndent()

        val (streams, err) = NuvioJsRunner.parseJsResult(
            rawResultJson = raw,
            providerId = "addon:test",
            providerName = "Test • JS",
            json = json,
        )
        assertEquals(null, err)
        assertEquals(2, streams.size)

        val hlsStream = streams[0]
        assertEquals("hls", hlsStream.container)
        assertEquals("application/x-mpegURL", hlsStream.mimeType)
        assertEquals("HLS", hlsStream.format)
        assertEquals("https://embed.example.com/", hlsStream.headers["Referer"])
        assertEquals("https://embed.example.com", hlsStream.headers["Origin"])
        assertEquals("Mozilla/5.0 ApertureTest", hlsStream.headers["User-Agent"])
        assertEquals(
            androidx.media3.common.MimeTypes.APPLICATION_M3U8,
            com.aperture.app.ui.screens.player.resolvePlaybackMimeType(hlsStream),
        )
        assertFalse(com.aperture.app.data.download.MediaDownloadManager.isDirectDownloadable(hlsStream))

        val mp4Stream = streams[1]
        assertEquals("mp4", mp4Stream.container)
        assertEquals("video/mp4", mp4Stream.mimeType)
        assertEquals("MP4", mp4Stream.format)
        assertEquals(null, com.aperture.app.ui.screens.player.resolvePlaybackMimeType(mp4Stream))
        assertEquals(
            androidx.media3.common.MimeTypes.APPLICATION_M3U8,
            com.aperture.app.ui.screens.player.resolvePlaybackMimeType(mp4Stream.copy(container = "", format = "", url = "https://cdn.example.com/master.m3u8")),
        )
        assertTrue(com.aperture.app.data.download.MediaDownloadManager.isDirectDownloadable(mp4Stream))
    }

    @Test
    fun `resolvePlaybackMimeType detects HLS from container mimeType or m3u8 URL`() {
        val byContainer = com.aperture.app.domain.model.StreamSource(
            id = "1",
            url = "https://media.settlar.io/v1/object/xyz",
            qualityLabel = "Auto",
            resolution = 1080,
            format = "MP4",
            providerId = "p",
            providerName = "P",
            container = "hls",
        )
        assertEquals(
            androidx.media3.common.MimeTypes.APPLICATION_M3U8,
            com.aperture.app.ui.screens.player.resolvePlaybackMimeType(byContainer),
        )

        val byMime = byContainer.copy(container = "", mimeType = "application/x-mpegURL")
        assertEquals(
            androidx.media3.common.MimeTypes.APPLICATION_M3U8,
            com.aperture.app.ui.screens.player.resolvePlaybackMimeType(byMime),
        )

        val byUrl = byContainer.copy(
            url = "https://cdn.example.com/playlist/master.m3u8?token=abc",
            container = "",
            mimeType = "",
        )
        assertEquals(
            androidx.media3.common.MimeTypes.APPLICATION_M3U8,
            com.aperture.app.ui.screens.player.resolvePlaybackMimeType(byUrl),
        )
    }
}
