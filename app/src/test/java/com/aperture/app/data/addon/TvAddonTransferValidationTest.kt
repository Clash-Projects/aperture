package com.aperture.app.data.addon

import com.aperture.app.domain.model.PlayerUiScale
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class TvAddonTransferValidationTest {

    @Test
    fun playerUiScale_resolvesPresetsAndDefaults() {
        assertEquals(PlayerUiScale.SMALL, PlayerUiScale.fromKey("small"))
        assertEquals(PlayerUiScale.NORMAL, PlayerUiScale.fromKey("normal"))
        assertEquals(PlayerUiScale.ZOOMED, PlayerUiScale.fromKey("ZOOMED"))
        assertEquals(PlayerUiScale.NORMAL, PlayerUiScale.fromKey("unknown"))
        assertEquals(PlayerUiScale.NORMAL, PlayerUiScale.fromKey(null))
        assertTrue(PlayerUiScale.SMALL.factor < PlayerUiScale.NORMAL.factor)
        assertTrue(PlayerUiScale.ZOOMED.factor > PlayerUiScale.NORMAL.factor)
    }

    @Test
    fun sessionTokens_matchOnlyWhenExact() {
        val token = TvTransferSecurity.generateSessionToken()
        assertEquals(32, token.length)
        assertTrue(TvTransferSecurity.tokensMatch(token, token))
        assertFalse(TvTransferSecurity.tokensMatch(token, token.dropLast(1) + if (token.last() == '0') '1' else '0'))
        assertFalse(TvTransferSecurity.tokensMatch(token, ""))
        assertFalse(TvTransferSecurity.tokensMatch(token, null))
        assertFalse(TvTransferSecurity.tokensMatch("", ""))
    }

    @Test
    fun publicUrlValidator_allowsPublicUrlsAndBlocksLocalTargets() {
        assertNotNull(TvTransferSecurity.validatePublicHttpUrl("https://example.com/repo.json", resolveDns = false))
        assertNotNull(TvTransferSecurity.validatePublicHttpUrl("stremio://example.com/manifest.json", resolveDns = false))
        assertNull(TvTransferSecurity.validatePublicHttpUrl("http://127.0.0.1:8080/repo.json", resolveDns = false))
        assertNull(TvTransferSecurity.validatePublicHttpUrl("http://localhost/manifest.json", resolveDns = false))
        assertNull(TvTransferSecurity.validatePublicHttpUrl("http://192.168.1.25/repo.json", resolveDns = false))
        assertNull(TvTransferSecurity.validatePublicHttpUrl("http://10.0.0.2/repo.json", resolveDns = false))
        assertNull(TvTransferSecurity.validatePublicHttpUrl("http://169.254.169.254/latest/meta-data/", resolveDns = false))
        assertNull(TvTransferSecurity.validatePublicHttpUrl("http://[::1]/repo.json", resolveDns = false))
        assertNull(TvTransferSecurity.validatePublicHttpUrl("https://user:pass@example.com/repo.json", resolveDns = false))
        assertNull(TvTransferSecurity.validatePublicHttpUrl("file:///etc/passwd", resolveDns = false))
        assertNull(TvTransferSecurity.validatePublicHttpUrl("javascript:alert(1)", resolveDns = false))
    }

    @Test
    fun disallowedIp_blocksPrivateAndLoopbackRanges() {
        assertTrue(TvTransferSecurity.isDisallowedIp(InetAddress.getByName("127.0.0.1")))
        assertTrue(TvTransferSecurity.isDisallowedIp(InetAddress.getByName("10.1.2.3")))
        assertTrue(TvTransferSecurity.isDisallowedIp(InetAddress.getByName("172.16.0.1")))
        assertTrue(TvTransferSecurity.isDisallowedIp(InetAddress.getByName("192.168.0.10")))
        assertTrue(TvTransferSecurity.isDisallowedIp(InetAddress.getByName("100.64.0.1")))
        assertTrue(TvTransferSecurity.isDisallowedIp(InetAddress.getByName("169.254.169.254")))
        assertTrue(TvTransferSecurity.isDisallowedIp(InetAddress.getByName("::1")))
        assertFalse(TvTransferSecurity.isDisallowedIp(InetAddress.getByName("93.184.216.34")))
    }

    @Test
    fun parseRepository_withAddonsArray_extractsManifestUrlsAndLogos() {
        val sample = """
            {
              "id": "com.aperture.addons.official",
              "name": "Aperture Official Addons Repo",
              "description": "All-in-one repository feed",
              "version": "1.0",
              "addons": [
                {
                  "id": "com.aperture.moviebox",
                  "name": "MovieBox Aperture",
                  "type": "REST_DIRECT",
                  "ecosystem": "aperture",
                  "logoUrl": "https://raw.githubusercontent.com/Ayush9942/Aperture-addons-/main/addons/moviebox/logo.png",
                  "manifestUrl": "https://raw.githubusercontent.com/Ayush9942/Aperture-addons-/main/addons/moviebox/manifest.json"
                },
                {
                  "id": "pm.ani.official",
                  "name": "Ani.pm (Official Anime API)",
                  "type": "REST_EMBED",
                  "ecosystem": "aperture",
                  "logoUrl": "https://raw.githubusercontent.com/Ayush9942/Aperture-addons-/main/addons/anipm/logo.png",
                  "manifestUrl": "https://raw.githubusercontent.com/Ayush9942/Aperture-addons-/main/addons/anipm/manifest.json"
                }
              ]
            }
        """.trimIndent()
        val parsed = AddonManifestParser.parse(
            rawJson = sample,
            sourceUrl = "https://raw.githubusercontent.com/Ayush9942/Aperture-addons-/main/repo.json",
            json = Json { ignoreUnknownKeys = true },
        ).getOrThrow()

        assertEquals("com.aperture.addons.official", parsed.id)
        assertEquals(AddonManifest.TYPE_PROVIDER_REPO, parsed.type)
        assertEquals(2, parsed.providers.size)
        assertEquals(
            "https://raw.githubusercontent.com/Ayush9942/Aperture-addons-/main/addons/moviebox/manifest.json",
            parsed.providers[0].sourceUrl,
        )
        assertEquals(
            "https://raw.githubusercontent.com/Ayush9942/Aperture-addons-/main/addons/moviebox/logo.png",
            parsed.providers[0].logoUrl,
        )
        assertEquals("rest", parsed.providers[0].format)
        assertEquals("REST", parsed.providers[0].displayFormatBadge(parsed.resolvedEcosystem))
        assertEquals("rest", parsed.providers[1].format)
        assertEquals("REST", parsed.providers[1].displayFormatBadge(parsed.resolvedEcosystem))
        assertTrue("rest_embed" !in parsed.providers[1].types)
        assertEquals(setOf(AddonContentCategory.ANIME), parsed.providers[1].supportedCategories(parsed))
    }

    @Test
    fun detectProviderFormat_andDisplayBadge_doNotLabelApertureOrGitHubManifestsAsStremio() {
        val repoJson = """
            {
              "id": "com.aperture.addons.official",
              "name": "Aperture Official Addons Repo",
              "ecosystem": "aperture",
              "addons": [
                {
                  "id": "hdhub4u",
                  "name": "HDHub4u",
                  "manifestUrl": "https://raw.githubusercontent.com/Ayush9942/Aperture-addons-/main/addons/hdhub4u/manifest.json"
                },
                {
                  "id": "anipm_js",
                  "name": "Anipm Redesign",
                  "manifestUrl": "https://raw.githubusercontent.com/Ayush9942/Aperture-addons-/main/addons/anipm/plugin.js"
                },
                {
                  "id": "stremio_live",
                  "name": "Cinemeta",
                  "manifestUrl": "https://v3-cinemeta.strem.io/manifest.json"
                }
              ]
            }
        """.trimIndent()
        val parsed = AddonManifestParser.parse(
            rawJson = repoJson,
            sourceUrl = "https://raw.githubusercontent.com/Ayush9942/Aperture-addons-/main/repo.json",
            json = Json { ignoreUnknownKeys = true },
        ).getOrThrow()

        assertEquals(AddonEcosystem.APERTURE, parsed.resolvedEcosystem)
        assertEquals("json", parsed.providers[0].format)
        assertEquals("JSON", parsed.providers[0].displayFormatBadge(parsed.resolvedEcosystem))
        assertEquals("js", parsed.providers[1].format)
        assertEquals("JS", parsed.providers[1].displayFormatBadge(parsed.resolvedEcosystem))
        assertEquals("stremio", parsed.providers[2].format)
        assertEquals("STREMIO", parsed.providers[2].displayFormatBadge(AddonEcosystem.STREMIO))

        // Legacy persisted "stremio" format on already-installed entries is normalized for display
        val legacyStaticGit = AddonProviderEntry(
            id = "multimovies",
            name = "MultiMovies",
            sourceUrl = "https://raw.githubusercontent.com/Ayush9942/Aperture-addons-/main/addons/multimovies/manifest.json",
            format = "stremio",
        )
        assertEquals("JSON", legacyStaticGit.displayFormatBadge(AddonEcosystem.APERTURE))

        val legacyApertureCustomDomain = AddonProviderEntry(
            id = "vegamovies",
            name = "VegaMovies",
            sourceUrl = "https://vegamovies.example.com/manifest.json",
            format = "stremio",
        )
        assertEquals("APERTURE", legacyApertureCustomDomain.displayFormatBadge(AddonEcosystem.APERTURE))
    }

    @Test
    fun pairingCode_generatesFormatsAndMatchesInConstantTime() {
        val code = TvTransferSecurity.generatePairingCode()
        assertEquals(6, code.length)
        assertTrue(code.all { it.isDigit() })
        val formatted = TvTransferSecurity.formatPairingCode(code)
        assertEquals(7, formatted.length)
        assertEquals(' ', formatted[3])
        assertTrue(TvTransferSecurity.codesMatch(code, formatted))
        assertTrue(TvTransferSecurity.codesMatch(code, " ${code.substring(0, 3)}-${code.substring(3)} "))
        val wrong = code.dropLast(1) + if (code.last() == '0') '1' else '0'
        assertFalse(TvTransferSecurity.codesMatch(code, wrong))
        assertFalse(TvTransferSecurity.codesMatch(code, "12345"))
        assertFalse(TvTransferSecurity.codesMatch("", "123456"))
    }

    @Test
    fun parseManualTvAddress_acceptsOnlyPrivateLanIpv4() {
        assertEquals("192.168.1.45" to 47831, TvTransferSecurity.parseManualTvAddress("192.168.1.45"))
        assertEquals("192.168.1.45" to 47832, TvTransferSecurity.parseManualTvAddress("http://192.168.1.45:47832/"))
        assertEquals("10.0.0.12" to 47831, TvTransferSecurity.parseManualTvAddress("10.0.0.12:47831"))
        assertNull(TvTransferSecurity.parseManualTvAddress("127.0.0.1:47831"))
        assertNull(TvTransferSecurity.parseManualTvAddress("93.184.216.34:47831"))
        assertNull(TvTransferSecurity.parseManualTvAddress("example.com:47831"))
        assertNull(TvTransferSecurity.parseManualTvAddress("192.168.1.45:80"))
        assertNull(TvTransferSecurity.parseManualTvAddress("user:pass@192.168.1.45:47831"))
    }
}
