package com.aperture.app.data.addon

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AddonValidatorTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private fun validAniPmManifest(): AddonManifest = AddonManifest(
        id = "pm.ani.official",
        name = "Ani.pm Official",
        version = "1.0.0",
        description = "Official Ani.pm Partner API + Embed SDK",
        type = AddonManifest.TYPE_REST_EMBED,
        baseUrl = "https://ani.pm/api/partner/v1/",
        capabilities = listOf("search", "detail", "lookup", "embed_playback"),
        safetyParam = AddonSafetyParam(query = "adult", safeValue = "0"),
        endpoints = AddonEndpoints(
            searchPath = "/titles?q={query}&limit={limit}",
            detailPath = "/series/{id}",
            lookupPath = "/lookup?mal={mal}",
            embedSdkUrl = "https://ani.pm/embed/sdk/v1.js",
            embedPageTemplate = "",
        ),
        allowedEmbedHosts = listOf("ani.pm", "anipm.pk"),
        supportsDirectDownload = false,
    )

    @Test
    fun `validateManifest accepts valid AniPm manifest and normalizes baseUrl`() {
        val result = AddonValidator.validateManifest(validAniPmManifest())
        assertTrue(result.isSuccess)
        val manifest = result.getOrThrow()
        assertEquals("https://ani.pm/api/partner/v1", manifest.baseUrl)
        assertEquals("REST_EMBED", manifest.type)
        assertTrue(manifest.allowedEmbedHosts.contains("ani.pm"))
        assertTrue(manifest.allowedEmbedHosts.contains("anipm.pk"))
        assertTrue(manifest.isEmbedOnly)
    }

    @Test
    fun `validateManifest rejects invalid id and unsupported type`() {
        assertTrue(AddonValidator.validateManifest(validAniPmManifest().copy(id = "x")).isFailure)
        assertTrue(AddonValidator.validateManifest(validAniPmManifest().copy(id = "bad id!")).isFailure)
        assertTrue(AddonValidator.validateManifest(validAniPmManifest().copy(type = "JS_PLUGIN")).isFailure)
    }

    @Test
    fun `validateHttpsPublicUrl rejects http, localhost, private IPs, and trackers`() {
        assertNull(AddonValidator.validateHttpsPublicUrl("http://ani.pm/api/partner/v1"))
        assertNull(AddonValidator.validateHttpsPublicUrl("https://localhost:8443/api"))
        assertNull(AddonValidator.validateHttpsPublicUrl("https://127.0.0.1/api"))
        assertNull(AddonValidator.validateHttpsPublicUrl("https://10.0.0.5/api"))
        assertNull(AddonValidator.validateHttpsPublicUrl("https://192.168.1.10/api"))
        assertNull(AddonValidator.validateHttpsPublicUrl("https://169.254.169.254/latest/meta-data"))
        assertNull(AddonValidator.validateHttpsPublicUrl("https://172.16.0.1/api"))
        assertNull(AddonValidator.validateHttpsPublicUrl("https://100.64.0.1/api"))
        assertNull(AddonValidator.validateHttpsPublicUrl("https://doubleclick.net/api"))
        assertNull(AddonValidator.validateHttpsPublicUrl("https://google-analytics.com/collect"))
        assertNotNull(AddonValidator.validateHttpsPublicUrl("https://ani.pm/api/partner/v1"))
    }

    @Test
    fun `applySafetyParam appends adult=0 only when nsfw disallowed and absent`() {
        val sp = AddonSafetyParam(query = "adult", safeValue = "0")
        val added = AddonValidator.applySafetyParam(
            url = "https://ani.pm/api/partner/v1/titles?q=naruto&limit=20",
            safetyParam = sp,
            allowNsfwContent = false,
        )
        assertTrue(added.contains("adult=0"))

        val alreadyPresent = AddonValidator.applySafetyParam(
            url = "https://ani.pm/api/partner/v1/titles?q=naruto&adult=0",
            safetyParam = sp,
            allowNsfwContent = false,
        )
        assertEquals(1, Regex("adult=").findAll(alreadyPresent).count())

        val nsfwAllowed = AddonValidator.applySafetyParam(
            url = "https://ani.pm/api/partner/v1/titles?q=naruto",
            safetyParam = sp,
            allowNsfwContent = true,
        )
        assertFalse(nsfwAllowed.contains("adult="))
    }

    @Test
    fun `isHostAllowedForEmbed allows exact and subdomain matches and blocks external or tracker hosts`() {
        val hosts = listOf("ani.pm", "anipm.pk")
        assertTrue(AddonValidator.isHostAllowedForEmbed("https://ani.pm/embed/sdk/v1.js", hosts))
        assertTrue(AddonValidator.isHostAllowedForEmbed("https://cdn.anipm.pk/player", hosts))
        assertFalse(AddonValidator.isHostAllowedForEmbed("http://ani.pm/embed", hosts))
        assertFalse(AddonValidator.isHostAllowedForEmbed("https://evil.example.com/embed", hosts))
        assertFalse(AddonValidator.isHostAllowedForEmbed("https://popads.net/pop", hosts))
        assertFalse(AddonValidator.isHostAllowedForEmbed("https://ads.ani.pm/banner", hosts))
    }

    @Test
    fun `parseSearchResults parses defensive shapes and filters adult titles when safe mode enabled`() {
        val manifest = AddonValidator.validateManifest(validAniPmManifest()).getOrThrow()
        val payload = """
            {
              "titles": [
                {
                  "id": "101",
                  "title": { "english": "Frieren", "romaji": "Sousou no Frieren" },
                  "poster": "https://cdn.anipm.pk/frieren.jpg",
                  "year": "2023",
                  "adult": false
                },
                {
                  "id": "102",
                  "title": "Adult Sample",
                  "poster": "https://cdn.anipm.pk/adult.jpg",
                  "isAdult": true
                }
              ]
            }
        """.trimIndent()

        val safeList = RestEmbedAddonClient.parseSearchResults(payload, manifest, allowNsfwContent = false, json = json)
        assertEquals(1, safeList.size)
        assertEquals("Frieren", safeList.first().title)
        assertEquals("pm.ani.official:101", safeList.first().detailPath)

        val fullList = RestEmbedAddonClient.parseSearchResults(payload, manifest, allowNsfwContent = true, json = json)
        assertEquals(2, fullList.size)
    }

    @Test
    fun `parseSeriesDetail maps episodes and malId safely`() {
        val manifest = AddonValidator.validateManifest(validAniPmManifest()).getOrThrow()
        val payload = """
            {
              "data": {
                "id": "52991",
                "title": { "english": "Frieren: Beyond Journey's End" },
                "synopsis": "An elf mage reflects on mortality.",
                "coverImage": { "large": "https://cdn.anipm.pk/frieren-lg.jpg" },
                "totalEpisodes": 28,
                "malId": 52991,
                "adult": false
              }
            }
        """.trimIndent()

        val detail = RestEmbedAddonClient.parseSeriesDetail(payload, fallbackId = "fallback", manifest = manifest, json = json)
        assertNotNull(detail)
        assertEquals("52991", detail!!.animeId)
        assertEquals(28, detail.totalEpisodes)
        assertEquals(52991, detail.malId)
        assertFalse(detail.isAdult)
    }

    @Test
    fun `validateManifest handles websiteUrl and AddonHubConfig urls are valid HTTPS`() {
        val withSite = validAniPmManifest().copy(websiteUrl = "https://anipm.pk/")
        val validated = AddonValidator.validateManifest(withSite).getOrThrow()
        assertEquals("https://anipm.pk/", validated.websiteUrl)
        assertTrue(AddonValidator.isHostAllowedForEmbed("https://anipm.pk/", validated.allowedEmbedHosts))

        val badSite = validAniPmManifest().copy(websiteUrl = "http://anipm.pk/")
        assertTrue(AddonValidator.validateManifest(badSite).isFailure)

        assertNotNull(AddonValidator.validateHttpsPublicUrl(AddonHubConfig.ANIPM_MANIFEST_URL))
        assertNotNull(AddonValidator.validateHttpsPublicUrl(AddonHubConfig.ADDONS_REPO_URL))
    }

    @Test
    fun `normalizeManifestInputUrl converts stremio scheme to https`() {
        assertEquals(
            "https://v3-cinemeta.strem.io/manifest.json",
            AddonValidator.normalizeManifestInputUrl("stremio://v3-cinemeta.strem.io/manifest.json"),
        )
        assertEquals(
            "https://example.com/addon/manifest.json",
            AddonValidator.normalizeManifestInputUrl("  https://example.com/addon/manifest.json  "),
        )
    }

    @Test
    fun `AddonManifestParser parses Stremio HTTP manifest from URL and detects search catalogs`() {
        val stremioJson = """
            {
              "id": "com.linvo.cinemeta",
              "version": "3.0.14",
              "name": "Cinemeta",
              "description": "The official addon for movie and series catalogs",
              "logo": "https://v3-cinemeta.strem.io/logo.png",
              "resources": [
                "catalog",
                { "name": "meta", "types": ["movie", "series"], "idPrefixes": ["tt"] },
                "stream"
              ],
              "types": ["movie", "series"],
              "idPrefixes": ["tt"],
              "catalogs": [
                {
                  "type": "movie",
                  "id": "top",
                  "name": "Popular Movies",
                  "extra": [{ "name": "search", "isRequired": false }]
                },
                {
                  "type": "series",
                  "id": "top",
                  "name": "Popular Series",
                  "extraSupported": ["search", "genre"]
                }
              ]
            }
        """.trimIndent()

        val result = AddonManifestParser.parse(
            rawJson = stremioJson,
            sourceUrl = "https://v3-cinemeta.strem.io/manifest.json",
            json = json,
        )
        assertTrue(result.isSuccess)
        val manifest = result.getOrThrow()
        assertEquals(AddonManifest.TYPE_STREMIO_HTTP, manifest.type)
        assertEquals("https://v3-cinemeta.strem.io", manifest.baseUrl)
        assertEquals("https://v3-cinemeta.strem.io/logo.png", manifest.logoUrl)
        assertTrue(manifest.isStremioHttp)
        assertTrue(manifest.supportsStremioStream)
        assertTrue(manifest.supportsStremioMeta)
        assertFalse(manifest.isEmbedOnly)
        assertEquals(2, manifest.stremioCatalogs.size)
        assertTrue(manifest.stremioCatalogs.all { it.supportsSearch })
    }

    @Test
    fun `AddonManifestParser rejects Nuvio JS scrapers and local Stremio manifests without baseUrl`() {
        val nuvioArray = """[{"id":"nuvio.test","scriptUrl":"https://example.com/a.js"}]"""
        assertTrue(AddonManifestParser.parse(nuvioArray, json = json).isFailure)

        val nuvioObject = """{"id":"nuvio.plugin","name":"Nuvio JS","scrapers":[{"name":"test"}]}"""
        assertTrue(AddonManifestParser.parse(nuvioObject, json = json).isFailure)

        val jsPlugin = """{"id":"bad.js","name":"JS Plugin","type":"JS_PLUGIN","baseUrl":"https://example.com"}"""
        assertTrue(AddonManifestParser.parse(jsPlugin, json = json).isFailure)

        val localStremioMissingBase = """
            {
              "id": "org.example.stremio",
              "name": "Stream Provider",
              "version": "1.0.0",
              "resources": ["stream"],
              "types": ["movie"],
              "catalogs": []
            }
        """.trimIndent()
        assertTrue(AddonManifestParser.parse(localStremioMissingBase, sourceUrl = "", json = json).isFailure)

        val localStremioWithBase = """
            {
              "id": "org.example.stremio",
              "name": "Stream Provider",
              "version": "1.0.0",
              "baseUrl": "https://example.com/addon",
              "resources": ["stream"],
              "types": ["movie"],
              "catalogs": []
            }
        """.trimIndent()
        val parsedLocal = AddonManifestParser.parse(localStremioWithBase, sourceUrl = "", json = json)
        assertTrue(parsedLocal.isSuccess)
        assertEquals("https://example.com/addon", parsedLocal.getOrThrow().baseUrl)
        assertTrue(parsedLocal.getOrThrow().supportsStremioStream)
    }
}
