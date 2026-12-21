package com.aperture.app.data.analytics

import com.aperture.app.data.network.TrackerBlocker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InstallCounterValidatorTest {

    @Test
    fun liveWorkerEndpointIsAllowedByTrackerBlockerAndNormalized() {
        val endpoint = InstallCounterValidator.buildEndpointUrl(
            baseUrl = "https://aperture-download-track.ayushranjan1492008.workers.dev/",
            path = "/api/install",
        )
        assertEquals("https://aperture-download-track.ayushranjan1492008.workers.dev/api/install", endpoint)
        assertFalse(TrackerBlocker.isBlockedUrl(endpoint!!))
    }

    @Test
    fun rejectsNonHttpsOrBlankEndpoint() {
        assertNull(InstallCounterValidator.buildEndpointUrl("", "/api/install"))
        assertNull(InstallCounterValidator.buildEndpointUrl("http://example.workers.dev", "/api/install"))
    }

    @Test
    fun validatesAppIdAndVersionCodeAndUuidV4() {
        assertTrue(InstallCounterValidator.isValidAppId("com.aperture.app"))
        assertFalse(InstallCounterValidator.isValidAppId("aperture"))
        assertFalse(InstallCounterValidator.isValidAppId("1com.aperture.app"))

        assertTrue(InstallCounterValidator.isValidUuidV4("550e8400-e29b-41d4-a716-446655440000"))
        assertFalse(InstallCounterValidator.isValidUuidV4("550e8400-e29b-11d4-a716-446655440000"))
        assertFalse(InstallCounterValidator.isValidUuidV4("not-a-uuid"))

        assertTrue(InstallCounterValidator.isValidVersionCode(1))
        assertTrue(InstallCounterValidator.isValidVersionCode(Int.MAX_VALUE))
        assertFalse(InstallCounterValidator.isValidVersionCode(0))
        assertFalse(InstallCounterValidator.isValidVersionCode(-1))
    }

    @Test
    fun sanitizesAppVersionToMatchWorkerRegex() {
        assertEquals("1.0.0", InstallCounterValidator.sanitizeAppVersion("1.0.0"))
        assertEquals("1.2.3-beta-1", InstallCounterValidator.sanitizeAppVersion(" 1.2.3 beta 1 "))
        assertEquals("1.0.0", InstallCounterValidator.sanitizeAppVersion("---"))
    }

    @Test
    fun detectsAppUpdateForReRegistration() {
        // Fresh install (not registered yet) uses initial install flow, not update rotation
        assertFalse(InstallCounterValidator.shouldRotateForUpdate(isRegistered = false, registeredVersionCode = 0, currentVersionCode = 1))
        // Normal reopen on same version must not rotate
        assertFalse(InstallCounterValidator.shouldRotateForUpdate(isRegistered = true, registeredVersionCode = 1, currentVersionCode = 1))
        // Downgrade must not rotate
        assertFalse(InstallCounterValidator.shouldRotateForUpdate(isRegistered = true, registeredVersionCode = 2, currentVersionCode = 1))
        // Already-registered legacy v1 without saved code must not double-count on same v1
        assertFalse(InstallCounterValidator.shouldRotateForUpdate(isRegistered = true, registeredVersionCode = 0, currentVersionCode = 1))
        // Actual update from v1 -> v2 rotates UUID and registers silently
        assertTrue(InstallCounterValidator.shouldRotateForUpdate(isRegistered = true, registeredVersionCode = 1, currentVersionCode = 2))
    }
}
