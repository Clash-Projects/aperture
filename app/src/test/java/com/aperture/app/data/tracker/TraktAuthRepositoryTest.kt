package com.aperture.app.data.tracker

import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TraktAuthRepositoryTest {

    @Test
    fun sha256Base64Url_matchesRfc7636Vector() {
        // RFC 7636 Appendix B test vector
        val verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        val expectedChallenge = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"
        assertEquals(expectedChallenge, TraktAuthRepository.sha256Base64Url(verifier))
    }

    @Test
    fun generateRandomUrlSafe_producesUrlSafeUniqueStrings() {
        val a = TraktAuthRepository.generateRandomUrlSafe(32)
        val b = TraktAuthRepository.generateRandomUrlSafe(32)
        assertNotEquals(a, b)
        assertTrue(a.matches(Regex("^[A-Za-z0-9_-]+$")))
        assertTrue(a.length >= 40)
    }

    @Test
    fun buildTokenExchangePayload_alwaysIncludesGrantType() {
        val payload = TraktAuthRepository.buildTokenExchangePayload(
            code = "auth-code-123",
            clientId = "client-456",
            redirectUri = TraktAuthRepository.REDIRECT_URI,
            codeVerifier = "verifier-789",
        )
        assertEquals("authorization_code", payload["grant_type"]?.jsonPrimitive?.content)
        assertEquals("auth-code-123", payload["code"]?.jsonPrimitive?.content)
        assertEquals("client-456", payload["client_id"]?.jsonPrimitive?.content)
        assertEquals(TraktAuthRepository.REDIRECT_URI, payload["redirect_uri"]?.jsonPrimitive?.content)
        assertEquals("verifier-789", payload["code_verifier"]?.jsonPrimitive?.content)
    }
}
