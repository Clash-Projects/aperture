package com.aperture.app.data.addon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AddonUpdateTest {

    @Test
    fun `isRemoteVersionUpdate detects semver and non-semver upgrades while ignoring equal versions`() {
        assertFalse(AddonRepository.isRemoteVersionUpdate("2.0.0", "2.0.0"))
        assertFalse(AddonRepository.isRemoteVersionUpdate("v2.0.0", "2.0.0"))
        assertFalse(AddonRepository.isRemoteVersionUpdate("2.0.0", "V2.0.0"))
        assertFalse(AddonRepository.isRemoteVersionUpdate("2.0.1", "2.0.0"))
        assertFalse(AddonRepository.isRemoteVersionUpdate("1.0.0", ""))

        assertTrue(AddonRepository.isRemoteVersionUpdate("2.0.0", "2.0.1"))
        assertTrue(AddonRepository.isRemoteVersionUpdate("2.0.9", "2.1.0"))
        assertTrue(AddonRepository.isRemoteVersionUpdate("1.9.0", "1.10.0"))
        assertTrue(AddonRepository.isRemoteVersionUpdate("1.0", "1.0.1"))
        assertTrue(AddonRepository.isRemoteVersionUpdate("2026.01.01-alpha", "2026.01.02-beta"))
    }

    @Test
    fun `normalizeVersionToken trims whitespace and leading v prefix`() {
        assertEquals("2.0.1", AddonRepository.normalizeVersionToken("  v2.0.1 "))
        assertEquals("2.0.1", AddonRepository.normalizeVersionToken("V2.0.1"))
        assertEquals("1.0.0", AddonRepository.normalizeVersionToken("1.0.0"))
    }

    @Test
    fun `SourceHealthStore clearKeys removes cooldowns for updated addon without affecting others`() {
        val store = SourceHealthStore()
        val now = 10_000L

        store.recordFailure("addon.a:prov1", ProviderFailureReason.TIMED_OUT, nowMs = now)
        store.recordFailure("addon.a:prov1", ProviderFailureReason.TIMED_OUT, nowMs = now + 100L)
        store.recordFailure("addon.b:prov1", ProviderFailureReason.TIMED_OUT, nowMs = now)
        store.recordFailure("addon.b:prov1", ProviderFailureReason.TIMED_OUT, nowMs = now + 100L)

        assertTrue(store.isCoolingDown("addon.a:prov1", nowMs = now + 200L))
        assertTrue(store.isCoolingDown("addon.b:prov1", nowMs = now + 200L))

        store.clearKeys(listOf("addon.a", "addon.a:prov1"))

        assertFalse(store.isCoolingDown("addon.a:prov1", nowMs = now + 200L))
        assertNull(store.snapshot("addon.a:prov1"))
        assertTrue(store.isCoolingDown("addon.b:prov1", nowMs = now + 200L))
    }
}
