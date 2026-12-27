package com.aperture.app.data.extension

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class CloudStreamSearchFallbackTest {

    @Test
    fun pagedSearchResultsReturnDirectlyWithoutCallingFallbacks() = runBlocking {
        var legacyCalls = 0
        var quickCalls = 0
        val result = executeCloudStreamSearch(
            page = 1,
            overridesPagedSearch = true,
            hasQuickSearch = true,
            searchPaged = { listOf("a", "b") },
            searchLegacy = {
                legacyCalls++
                listOf("legacy")
            },
            quickSearch = {
                quickCalls++
                listOf("quick")
            },
        )
        assertEquals(listOf("a", "b"), result)
        assertEquals(0, legacyCalls)
        assertEquals(0, quickCalls)
    }

    @Test
    fun pagedNotImplementedFallsBackToLegacySearch() = runBlocking {
        var legacyCalls = 0
        val result = executeCloudStreamSearch(
            page = 1,
            overridesPagedSearch = true,
            hasQuickSearch = false,
            searchPaged = { throw NotImplementedError("paged not supported") },
            searchLegacy = {
                legacyCalls++
                listOf("legacy-hit")
            },
            quickSearch = { emptyList() },
        )
        assertEquals(listOf("legacy-hit"), result)
        assertEquals(1, legacyCalls)
    }

    @Test
    fun pagedNullOnPage1IgnoresLegacyNotImplementedAndTriesQuickSearch() = runBlocking {
        var quickCalls = 0
        val result = executeCloudStreamSearch(
            page = 1,
            overridesPagedSearch = true,
            hasQuickSearch = true,
            searchPaged = { null },
            searchLegacy = { throw NotImplementedError("legacy not supported") },
            quickSearch = {
                quickCalls++
                listOf("quick-hit")
            },
        )
        assertEquals(listOf("quick-hit"), result)
        assertEquals(1, quickCalls)
    }

    @Test
    fun nonOverriddenPagedSearchDoesNotDoubleCallLegacyOnNull() = runBlocking {
        var legacyCalls = 0
        var quickCalls = 0
        val result = executeCloudStreamSearch(
            page = 1,
            overridesPagedSearch = false,
            hasQuickSearch = true,
            searchPaged = { null },
            searchLegacy = {
                legacyCalls++
                listOf("should-not-run")
            },
            quickSearch = {
                quickCalls++
                listOf("quick-hit")
            },
        )
        assertEquals(listOf("quick-hit"), result)
        assertEquals(0, legacyCalls)
        assertEquals(1, quickCalls)
    }

    @Test
    fun realSearchErrorIsRethrownAndNotMaskedByQuickSearch() = runBlocking {
        var quickCalls = 0
        try {
            executeCloudStreamSearch(
                page = 1,
                overridesPagedSearch = true,
                hasQuickSearch = true,
                searchPaged = { throw IOException("HTTP 503") },
                searchLegacy = { listOf("should-not-run") },
                quickSearch = {
                    quickCalls++
                    listOf("should-not-run")
                },
            )
            fail("Expected IOException to be rethrown")
        } catch (err: IOException) {
            assertTrue(err.message.orEmpty().contains("503"))
        }
        assertEquals(0, quickCalls)
    }

    @Test
    fun pageGreaterThan1DoesNotFallBackToLegacyOrQuickSearch() = runBlocking {
        var legacyCalls = 0
        var quickCalls = 0
        val result = executeCloudStreamSearch<String>(
            page = 2,
            overridesPagedSearch = true,
            hasQuickSearch = true,
            searchPaged = { emptyList() },
            searchLegacy = {
                legacyCalls++
                listOf("legacy")
            },
            quickSearch = {
                quickCalls++
                listOf("quick")
            },
        )
        assertTrue(result.isEmpty())
        assertEquals(0, legacyCalls)
        assertEquals(0, quickCalls)
    }

    @Test
    fun cancellationExceptionIsRethrownImmediately() = runBlocking {
        var legacyCalls = 0
        try {
            executeCloudStreamSearch<String>(
                page = 1,
                overridesPagedSearch = true,
                hasQuickSearch = true,
                searchPaged = { throw CancellationException("timed out") },
                searchLegacy = {
                    legacyCalls++
                    listOf("legacy")
                },
                quickSearch = { emptyList() },
            )
            fail("Expected CancellationException to be rethrown")
        } catch (_: CancellationException) {
            // Expected
        }
        assertEquals(0, legacyCalls)
    }
}
