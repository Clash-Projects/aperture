package com.aperture.app.data.addon

import com.aperture.app.data.provider.JsReadingBridge
import com.aperture.app.domain.model.MediaCategory
import com.aperture.app.domain.model.MediaItem
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingManifestContractTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Test
    fun `manifest parses reading config fields and applies headers uniformly`() {
        val raw = """
            {
              "id": "org.example.manga",
              "name": "Example Manga",
              "version": "1.0.0",
              "contentType": "manga",
              "capabilities": ["catalog", "search", "detail", "chapters", "pages"],
              "defaultReferer": "https://origin.example.com/",
              "defaultOrigin": "https://origin.example.com",
              "requiresReferer": true,
              "imageHeaders": {
                "Accept": "image/webp,*/*"
              },
              "homeRows": [
                { "id": "latest", "title": "Latest Releases" },
                { "id": "popular", "title": "Top Series" }
              ],
              "providers": [
                {
                  "id": "prov_a",
                  "name": "Provider A",
                  "url": "https://cdn.example.com/prov_a.js",
                  "contentType": "manga",
                  "capabilities": ["pages"]
                }
              ]
            }
        """.trimIndent()

        val manifest = AddonManifestParser.parse(raw, "https://cdn.example.com/manifest.json", json).getOrThrow()
        assertEquals("manga", manifest.resolvedContentType())
        assertEquals(listOf("Latest Releases", "Top Series"), manifest.homeRows.map { it.displayTitle })
        assertTrue(manifest.requiresReferer)

        val headersWithReferer = resolveManifestImageHeaders(manifest, manifest.providers.single())
        assertEquals("image/webp,*/*", headersWithReferer["Accept"])
        assertEquals("https://origin.example.com", headersWithReferer["Origin"])
        assertEquals("https://origin.example.com/", headersWithReferer["Referer"])

        val noRefManifest = manifest.copy(requiresReferer = false)
        val headersWithoutReferer = resolveManifestImageHeaders(noRefManifest)
        assertEquals("https://origin.example.com", headersWithoutReferer["Origin"])
        assertFalse(headersWithoutReferer.containsKey("Referer"))
    }

    @Test
    fun `install rejects capability mismatch and blocks video addon in manga`() {
        val brokenMangaScript = """
            // name: Broken Manga
            // contentType: manga
            // capabilities: ["pages"]
            function getHome() { return []; }
        """.trimIndent()
        val parsedBroken = AddonManifestParser.parse(brokenMangaScript, "https://example.com/broken.js", json)
        assertTrue(parsedBroken.isFailure)
        assertTrue(parsedBroken.exceptionOrNull()?.message.orEmpty().contains("getPages"))

        val validMangaScript = """
            // name: Valid Manga
            // contentType: manga
            // capabilities: ["pages"]
            function getPages(url) { return [{ url: "https://img.example.com/1.png", index: 0 }]; }
        """.trimIndent()
        val parsedValid = AddonManifestParser.parse(validMangaScript, "https://example.com/valid.js", json)
        assertTrue(parsedValid.isSuccess)
        assertEquals("manga", parsedValid.getOrThrow().resolvedContentType())

        val classMangaScript = """
            class DefaultExtension extends MProvider {
                async getPopular(page) { return { list: [], hasNextPage: false }; }
                async search(query, page) { return { list: [], hasNextPage: false }; }
                async getDetail(url) { return { name: "", chapters: [] }; }
                async getPageList(url) { return [{ url: "https://img.example.com/1.png" }]; }
            }
        """.trimIndent()
        val parsedClass = AddonManifestParser.parse(classMangaScript, "https://example.com/class-manga.js", json)
        assertTrue(parsedClass.isSuccess)
        assertEquals("manga", parsedClass.getOrThrow().resolvedContentType())

        val videoManifest = AddonManifest(
            id = "org.example.video",
            name = "Video Addon",
            baseUrl = "https://video.example.com",
            contentType = "video",
            capabilities = listOf("stream"),
        )
        val blocked = AddonCapabilityValidator.validateInstallForCategory(videoManifest, AddonContentCategory.MANGA)
        assertTrue(blocked.isFailure)
        val allowed = AddonCapabilityValidator.validateInstallForCategory(videoManifest, AddonContentCategory.MOVIES_TV)
        assertTrue(allowed.isSuccess)
    }

    @Test
    fun `JsReadingBridge sorts pages by index rejects blank url rejects zero chapters and parses text html`() {
        val outOfOrder = """
            {
              "data": [
                { "url": "https://img.example.com/p2.png", "index": 2 },
                { "url": "https://img.example.com/p0.png", "index": 0 },
                { "url": "https://img.example.com/p1.png", "index": 1 }
              ]
            }
        """.trimIndent()
        val pages = JsReadingBridge.parsePages(outOfOrder, json, mapOf("Referer" to "https://ref.example.com/")).getOrThrow()
        assertEquals(listOf(0, 1, 2), pages.map { it.index })
        assertEquals("https://img.example.com/p0.png", pages.first().url)
        assertEquals("https://ref.example.com/", pages.first().headers["Referer"])

        val missingUrl = """{ "data": [{ "index": 0 }] }"""
        assertTrue(JsReadingBridge.parsePages(missingUrl, json).isFailure)

        val zeroPages = """{ "data": [] }"""
        assertTrue(JsReadingBridge.parsePages(zeroPages, json).isFailure)

        val zeroChapters = """{ "data": [] }"""
        assertTrue(JsReadingBridge.parseChapters(zeroChapters, json).isFailure)

        val validChapters = """
            {
              "data": [
                { "id": "c1", "number": "1", "title": "Opening", "url": "https://ex.com/ch1", "volume": "1", "date": "2026-01-01" }
              ]
            }
        """.trimIndent()
        val chapters = JsReadingBridge.parseChapters(validChapters, json).getOrThrow()
        assertEquals(1, chapters.size)
        assertEquals("1", chapters.single().volume)
        assertEquals("2026-01-01", chapters.single().date)

        val plainNovel = """{ "data": { "title": "Ch 1", "text": "Hello world", "html": "" } }"""
        val novelContent = JsReadingBridge.parseNovelContent(plainNovel, "Fallback", json).getOrThrow()
        assertEquals("Ch 1", novelContent.title)
        assertEquals("Hello world", novelContent.text)
    }

    @Test
    fun `JsReadingBridge parses object-wrapped and baseUrl-chapter page payloads without hardcoded hosts`() {
        val wrappedPages = """
            {
              "data": {
                "headers": { "Referer": "https://src.example.org/" },
                "pages": [
                  { "image": "https://cdn.example.org/p1.webp", "index": 0 },
                  { "href": "https://cdn.example.org/p2.webp", "index": 1 }
                ]
              }
            }
        """.trimIndent()
        val parsedWrapped = JsReadingBridge.parsePages(wrappedPages, json).getOrThrow()
        assertEquals(listOf("https://cdn.example.org/p1.webp", "https://cdn.example.org/p2.webp"), parsedWrapped.map { it.url })
        assertEquals("https://src.example.org/", parsedWrapped.first().headers["Referer"])

        val serverPayload = """
            {
              "data": {
                "result": "ok",
                "baseUrl": "https://node.example.net/",
                "chapter": {
                  "hash": "abc123",
                  "data": ["1-a.jpg", "2-b.jpg"],
                  "dataSaver": ["1-s.jpg"]
                }
              }
            }
        """.trimIndent()
        val parsedServer = JsReadingBridge.parsePages(serverPayload, json).getOrThrow()
        assertEquals(
            listOf(
                "https://node.example.net/data/abc123/1-a.jpg",
                "https://node.example.net/data/abc123/2-b.jpg",
            ),
            parsedServer.map { it.url },
        )

        val saverOnlyPayload = """
            {
              "data": {
                "baseUrl": "https://node.example.net",
                "chapter": {
                  "hash": "xyz789",
                  "data": [],
                  "dataSaver": ["page1.jpg"]
                }
              }
            }
        """.trimIndent()
        val parsedSaver = JsReadingBridge.parsePages(saverOnlyPayload, json).getOrThrow()
        assertEquals(listOf("https://node.example.net/data-saver/xyz789/page1.jpg"), parsedSaver.map { it.url })
    }

    @Test
    fun `ReadingCatalogMerger uses allSettled orders by homeRows deduplicates by url and separates empty states`() {
        val itemShared = MediaItem(id = "a1", detailPath = "https://ex.com/title-1", title = "Title One", posterUrl = "", category = MediaCategory.MANGA)
        val itemUnique = MediaItem(id = "b2", detailPath = "https://ex.com/title-2", title = "Title Two", posterUrl = "", category = MediaCategory.MANGA)

        val p1 = ReadingProviderHomeResult(
            providerKey = "m1:p1",
            providerName = "Good Provider",
            homeRows = listOf(
                AddonHomeRowSpec(id = "popular", title = "Popular"),
                AddonHomeRowSpec(id = "latest", title = "Latest"),
            ),
            sectionsResult = Result.success(
                listOf(
                    JsHomeSection("latest", listOf(JsCatalogItem("1", "Title One", "https://ex.com/title-1"))),
                    JsHomeSection("popular", listOf(JsCatalogItem("2", "Title Two", "https://ex.com/title-2"))),
                ),
            ),
            itemsBySection = { sec ->
                sec.items.map { if (it.url == itemShared.detailPath) itemShared else itemUnique }
            },
            itemUrlKey = { it.detailPath },
        )
        val p2Broken = ReadingProviderHomeResult(
            providerKey = "m2:p2",
            providerName = "Broken Provider",
            homeRows = emptyList(),
            sectionsResult = Result.failure(IllegalStateException("HTTP 500")),
            itemsBySection = { emptyList() },
        )
        val p3Duplicate = ReadingProviderHomeResult(
            providerKey = "m3:p3",
            providerName = "Dup Provider",
            homeRows = emptyList(),
            sectionsResult = Result.success(
                listOf(JsHomeSection("latest", listOf(JsCatalogItem("dup", "Title One Dup", "https://ex.com/title-1")))),
            ),
            itemsBySection = { listOf(itemShared.copy(id = "dup")) },
            itemUrlKey = { it.detailPath },
        )

        val merged = ReadingCatalogMerger.mergeHomeRows(listOf(p1, p2Broken, p3Duplicate))
        assertEquals(listOf("Popular", "Latest"), merged.sections.map { it.title })
        assertEquals(1, merged.sections[1].items.size)
        assertEquals(1, merged.errors.size)

        val noProvMsg = ReadingCatalogMerger.emptyStateMessage("manga", hasInstalledProvider = false)
        val emptyProvMsg = ReadingCatalogMerger.emptyStateMessage("manga", hasInstalledProvider = true)
        assertTrue(noProvMsg.contains("No manga provider installed", ignoreCase = true))
        assertTrue(emptyProvMsg.contains("Provider returned nothing", ignoreCase = true))
    }

    @Test
    fun `SourceHealthStore triggers auto-disable after 5 consecutive failures`() {
        val store = SourceHealthStore()
        for (i in 1..4) {
            assertFalse(
                "Failure $i should not disable yet",
                store.recordFailureWithThreshold("addon:p1", ProviderFailureReason.NETWORK_ERROR),
            )
        }
        assertTrue(
            "Failure 5 must trigger auto-disable",
            store.recordFailureWithThreshold("addon:p1", ProviderFailureReason.NETWORK_ERROR),
        )
    }

    @Test
    fun `novel manifests and lnreader plugins route to NOVELS and reject video addons`() {
        val lnReaderScript = """
            // name: Example Light Novel
            // Mentions movie adaptation and series metadata in comments
            async function popularNovels(page) { return []; }
            async function parseNovel(path) { return { name: "Test", chapters: [] }; }
            async function parseChapter(path) { return "<p>Hello</p>"; }
        """.trimIndent()
        val lnManifest = AddonManifestParser.parse(lnReaderScript, "https://example.com/ln.js", json).getOrThrow()
        assertEquals("novel", lnManifest.resolvedContentType())
        assertEquals("novel", lnManifest.providers.single().resolvedContentType(lnManifest))
        assertTrue(AddonContentCategory.NOVELS in lnManifest.supportedCategories())
        assertTrue(AddonCapabilityValidator.validateInstallForCategory(lnManifest, AddonContentCategory.NOVELS).isSuccess)
        assertTrue(AddonCapabilityValidator.validateInstallForCategory(lnManifest, AddonContentCategory.MANGA).isFailure)
        assertTrue(AddonCapabilityValidator.validateInstallForCategory(lnManifest, AddonContentCategory.MOVIES_TV).isFailure)

        val videoManifest = AddonManifest(
            id = "org.example.video.novelcheck",
            name = "Video Addon",
            baseUrl = "https://video.example.com",
            contentType = "video",
            capabilities = listOf("stream"),
        )
        assertTrue(AddonCapabilityValidator.validateInstallForCategory(videoManifest, AddonContentCategory.NOVELS).isFailure)

        val contentNovelScript = """
            // name: Standard Novel
            // contentType: novel
            // capabilities: ["content"]
            function getChapterContent(url) { return { title: "Ch 1", text: "Body", html: "" }; }
        """.trimIndent()
        val contentManifest = AddonManifestParser.parse(contentNovelScript, "https://example.com/novel.js", json).getOrThrow()
        assertEquals("novel", contentManifest.resolvedContentType())
        assertTrue(AddonCapabilityValidator.validateInstallForCategory(contentManifest, AddonContentCategory.NOVELS).isSuccess)
    }

    @Test
    fun `manga extension repos classify as manga without stream capability and parse clean names`() {
        val jsRepoJson = """
            [
              {
                "name": "Example Manga Source",
                "id": "example-manga-en",
                "lang": "en",
                "version": "1.2.0",
                "typeCode": 0,
                "sourceCodeLanguage": 1,
                "sourceCodeUrl": "https://example.com/extensions/example.js",
                "baseUrl": "https://reader.example.com"
              }
            ]
        """.trimIndent()
        val jsRepo = AddonManifestParser.parse(jsRepoJson, "https://example.com/my-manga-repo/index.json", json).getOrThrow()
        assertEquals("My manga repo", jsRepo.name)
        assertTrue("manga" in jsRepo.capabilities)
        assertTrue("pages" in jsRepo.capabilities)
        assertFalse("stream" in jsRepo.capabilities)
        assertEquals("manga", jsRepo.providers.single().contentType)
        assertEquals("js", jsRepo.providers.single().format)

        val apkRepoJson = """
            [
              {
                "name": "Example Reader",
                "pkg": "eu.example.extension.en.reader",
                "apk": "example-reader-v1.0.apk",
                "lang": "en",
                "version": "1.0.0",
                "nsfw": 0,
                "sources": [
                  { "name": "Example Reader", "lang": "en", "baseUrl": "https://site.example.org" }
                ]
              }
            ]
        """.trimIndent()
        val apkRepo = AddonManifestParser.parse(apkRepoJson, "https://example.com/community-manga/index.min.json", json).getOrThrow()
        assertEquals("Community manga", apkRepo.name)
        assertTrue("manga" in apkRepo.capabilities)
        assertFalse("stream" in apkRepo.capabilities)
        assertEquals("manga", apkRepo.providers.single().contentType)
        assertEquals("apk", apkRepo.providers.single().format)
    }

    @Test
    fun `raw js manga plugins exporting alternate chapter and page methods auto-detect cleanly`() {
        val script = """
            // name: Alt Manga Plugin
            async function search(q) { return []; }
            async function findChapters(url) { return []; }
            async function findChapterPages(url) { return []; }
        """.trimIndent()
        val manifest = AddonManifestParser.parse(script, "https://example.com/alt-manga.js", json).getOrThrow()
        assertEquals("manga", manifest.resolvedContentType())
        assertTrue("pages" in manifest.capabilities)
        assertTrue("chapters" in manifest.capabilities)
        assertFalse("stream" in manifest.capabilities)

        val wrappedChapters = """
            {
              "data": {
                "chapters": [
                  { "id": "c1", "url": "https://example.com/c/1", "name": "One", "chapter": "12" }
                ]
              }
            }
        """.trimIndent()
        val parsed = JsReadingBridge.parseChapters(wrappedChapters, json).getOrThrow()
        assertEquals(1, parsed.size)
        assertEquals("12", parsed.single().number)
    }
}
