package com.aperture.app.ui.screens.player

import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.source.BehindLiveWindowException
import com.aperture.app.domain.model.StreamSource
import java.io.IOException
import java.util.Base64
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClearKeyDrmHelperTest {

    private val dummyKid = "00112233445566778899aabbccddeeff"
    private val dummyKey = "ffeeddccbbaa99887766554433221100"

    @Test
    fun isValidHex32_and_hexToBytes_validateProperly() {
        assertTrue(ClearKeyDrmHelper.isValidHex32(dummyKid))
        assertTrue(ClearKeyDrmHelper.isValidHex32(dummyKid.uppercase()))
        assertFalse(ClearKeyDrmHelper.isValidHex32("001122"))
        assertFalse(ClearKeyDrmHelper.isValidHex32("zz112233445566778899aabbccddeeff"))

        val bytes = ClearKeyDrmHelper.hexToBytes("00112233445566778899aabbccddeeff")
        assertEquals(16, bytes.size)
        assertArrayEquals(
            byteArrayOf(
                0x00, 0x11, 0x22, 0x33, 0x44, 0x55, 0x66, 0x77,
                0x88.toByte(), 0x99.toByte(), 0xaa.toByte(), 0xbb.toByte(),
                0xcc.toByte(), 0xdd.toByte(), 0xee.toByte(), 0xff.toByte(),
            ),
            bytes,
        )
    }

    @Test
    fun sanitizeClearKeys_skipsMalformedEntriesWithoutCrashing() {
        val raw = mapOf(
            dummyKid.uppercase() to dummyKey.uppercase(),
            "short_kid" to dummyKey,
            dummyKid to "not-a-valid-hex-value-at-all-1234",
            "0123456789abcdef0123456789abcdef" to "   ",
        )
        val sanitized = ClearKeyDrmHelper.sanitizeClearKeys(raw)
        assertEquals(1, sanitized.size)
        assertEquals(dummyKey, sanitized[dummyKid])
    }

    @Test
    fun buildClearKeyJwkJson_buildsUnpaddedBase64UrlJwkPayload() {
        val jwk = ClearKeyDrmHelper.buildClearKeyJwkJson(
            mapOf(
                dummyKid to dummyKey,
                "bad" to "value",
            ),
        )
        assertNotNull(jwk)
        val expectedKidB64 = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(ClearKeyDrmHelper.hexToBytes(dummyKid))
        val expectedKeyB64 = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(ClearKeyDrmHelper.hexToBytes(dummyKey))

        assertEquals(
            """{"keys":[{"kty":"oct","kid":"$expectedKidB64","k":"$expectedKeyB64"}],"type":"temporary"}""",
            jwk,
        )
        assertFalse(expectedKidB64.contains("="))
        assertFalse(expectedKeyB64.contains("="))
        assertNull(ClearKeyDrmHelper.buildClearKeyJwkJson(mapOf("invalid" to "pair")))
    }

    @Test
    fun redactSensitiveInfo_redactsCookiesTokensAndClearKeyHex() {
        val raw = """
            Cookie: __hdnea__=st=12345~exp=99999~hmac=abcdef; session=secret
            drm={"$dummyKid":"$dummyKey"}
            clearKey=$dummyKey
        """.trimIndent()

        val redacted = ClearKeyDrmHelper.redactSensitiveInfo(raw)
        assertFalse(redacted.contains("secret"))
        assertFalse(redacted.contains("hmac=abcdef"))
        assertFalse(redacted.contains(dummyKey))
        assertTrue(redacted.contains("[REDACTED]"))
    }

    @Test
    fun isBehindLiveWindow_detectsWrappedException() {
        val wrapped = RuntimeException("outer", BehindLiveWindowException())
        assertTrue(ClearKeyDrmHelper.isBehindLiveWindow(wrapped))
        assertFalse(ClearKeyDrmHelper.isBehindLiveWindow(IOException("network error")))
    }

    @Test
    fun formatFriendlyPlaybackError_mapsHttpStatusCodesForLiveAndVod() {
        val err403 = ClearKeyDrmHelper.formatFriendlyHttpError(403, null, isLive = true)
        assertTrue(err403.contains("403"))
        assertTrue(err403.contains("blocked or expired", ignoreCase = true))
        assertTrue(err403.contains("channel", ignoreCase = true))

        val err451 = ClearKeyDrmHelper.formatFriendlyHttpError(451, null, isLive = true)
        assertTrue(err451.contains("451"))
        assertTrue(err451.contains("geo-restricted", ignoreCase = true))

        val err401 = ClearKeyDrmHelper.formatFriendlyHttpError(401, null, isLive = true)
        assertTrue(err401.contains("401"))

        val err503 = ClearKeyDrmHelper.formatFriendlyHttpError(503, null, isLive = false)
        assertTrue(err503.contains("503"))

        val redactedFallback = ClearKeyDrmHelper.formatFriendlyPlaybackError(
            IOException("Failed with Cookie: __hdnea__=st=1~exp=2~hmac=secret"),
            isLive = true,
        )
        assertFalse(redactedFallback.contains("hmac=secret"))
        assertTrue(redactedFallback.contains("[REDACTED]"))
        assertTrue(redactedFallback.contains("channel", ignoreCase = true))
    }

    @Test
    fun resolvePlaybackMimeType_prioritizesExplicitMimeAndHandlesProxyUrls() {
        val explicitDash = StreamSource(
            id = "1",
            url = "https://example.com/api/proxy?u=abc123",
            qualityLabel = "Auto",
            resolution = 0,
            format = "MP4",
            codec = "",
            providerId = "p",
            providerName = "Test",
            mimeType = "application/dash+xml",
        )
        assertEquals(MimeTypes.APPLICATION_MPD, resolvePlaybackMimeType(explicitDash))

        val explicitHls = explicitDash.copy(
            id = "2",
            mimeType = "application/x-mpegURL",
        )
        assertEquals(MimeTypes.APPLICATION_M3U8, resolvePlaybackMimeType(explicitHls))

        val proxyContainerDash = explicitDash.copy(
            id = "3",
            mimeType = "",
            container = "dash",
            format = "",
        )
        assertEquals(MimeTypes.APPLICATION_MPD, resolvePlaybackMimeType(proxyContainerDash))

        val pathM3u8 = explicitDash.copy(
            id = "4",
            url = "https://example.com/live/ch1.m3u8?token=xyz",
            mimeType = "",
            container = "",
            format = "",
        )
        assertEquals(MimeTypes.APPLICATION_M3U8, resolvePlaybackMimeType(pathM3u8))

        val queryIgnored = explicitDash.copy(
            id = "5",
            url = "https://example.com/api/stream?ref=foo.mpd",
            mimeType = "",
            container = "",
            format = "",
        )
        assertNull(resolvePlaybackMimeType(queryIgnored))
    }
}
