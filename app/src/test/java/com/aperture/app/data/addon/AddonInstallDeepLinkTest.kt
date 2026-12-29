package com.aperture.app.data.addon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AddonInstallDeepLinkTest {

    @Test
    fun `parse extracts addon manifest url from aperture install link`() {
        val raw = "aperture://install?url=https%3A%2F%2Fexample.org%2Fitem.json"
        val parsed = AddonInstallDeepLinkParser.parse(raw)
        assertNotNull(parsed)
        assertEquals(
            "https://example.org/item.json",
            parsed?.targetUrl,
        )
        assertEquals(AddonDeepLinkKind.ADDON, parsed?.kind)
        assertEquals("", parsed?.ecosystemHint)
    }

    @Test
    fun `parse detects repository urls automatically and honors repo host`() {
        val repoFile = "aperture://install?url=https%3A%2F%2Fexample.org%2Findex.json"
        val parsedRepo = AddonInstallDeepLinkParser.parse(repoFile)
        assertNotNull(parsedRepo)
        assertEquals(AddonDeepLinkKind.REPO, parsedRepo?.kind)

        val repoHost = "aperture://repo?url=https%3A%2F%2Fexample.org%2Fcustom-feed.json&eco=stremio"
        val parsedHost = AddonInstallDeepLinkParser.parse(repoHost)
        assertNotNull(parsedHost)
        assertEquals(AddonDeepLinkKind.REPO, parsedHost?.kind)
        assertEquals("stremio", parsedHost?.ecosystemHint)
    }

    @Test
    fun `parse rejects unsafe or unrelated uris`() {
        assertNull(AddonInstallDeepLinkParser.parse("aperture://trakt/callback?code=abc"))
        assertNull(AddonInstallDeepLinkParser.parse("aperture://install"))
        assertNull(AddonInstallDeepLinkParser.parse("aperture://install?url=javascript%3Aalert(1)"))
        assertNull(AddonInstallDeepLinkParser.parse("aperture://install?url=file%3A%2F%2F%2Fetc%2Fpasswd"))
        assertNull(AddonInstallDeepLinkParser.parse("https://example.org/install"))
    }
}
