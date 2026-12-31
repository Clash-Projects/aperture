package com.aperture.app.data.logging

import com.aperture.app.data.extension.NativeExtensionSecurityGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AppLoggerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val sampleLog = """
        2026-12-30 10:00:00.001 [INFO/AppLogger] Aperture started
        2026-12-30 10:00:01.100 [WARN/TrackerBlock] Blocked tracker host=ads.example.com
        2026-12-30 10:00:02.200 [ERROR/MediaHttpClient] Request failed
        java.io.IOException: timeout
            at okhttp3.internal.connection.RealCall.execute(RealCall.kt:150)
        2026-12-30 10:00:03.300 [CRASH/UncaughtException] Thread=main
        java.lang.IllegalStateException: boom
            at com.aperture.app.MainActivity.onCreate(MainActivity.kt:42)
        2026-12-30 10:00:04.400 [INFO/NuvioJsRunner] Executed script
        2026-12-30 10:00:05.500 [INFO/Player] Console [JS] message logged
        2026-12-30 10:00:06.600 [INFO/StremioHttpClient] Loaded catalog
        2026-12-30 10:00:07.700 [WARN/DebridResolver] Rate limited
        2026-12-30 10:00:08.800 [INFO/CloudStreamRuntime] Plugin ready
        2026-12-30 10:00:09.900 [INFO/NativeExtensionManager] Verified hash
    """.trimIndent() + "\n"

    @Test
    fun `filterLogText groups multiline stack traces with their headers`() {
        val crashes = AppLogger.filterLogText(sampleLog, DiagnosticsLogFilter.CRASHES)
        assertTrue(crashes.contains("[CRASH/UncaughtException]"))
        assertTrue(crashes.contains("java.lang.IllegalStateException: boom"))
        assertTrue(crashes.contains("MainActivity.onCreate"))
        assertFalse(crashes.contains("[ERROR/MediaHttpClient]"))
        assertFalse(crashes.contains("[INFO/AppLogger]"))

        val errors = AppLogger.filterLogText(sampleLog, DiagnosticsLogFilter.ERRORS)
        assertTrue(errors.contains("[ERROR/MediaHttpClient]"))
        assertTrue(errors.contains("java.io.IOException: timeout"))
        assertTrue(errors.contains("[CRASH/UncaughtException]"))
        assertTrue(errors.contains("java.lang.IllegalStateException: boom"))
        assertFalse(errors.contains("[WARN/TrackerBlock]"))
    }

    @Test
    fun `filterLogText classifies JS and ADDONS entries accurately`() {
        val js = AppLogger.filterLogText(sampleLog, DiagnosticsLogFilter.JS)
        assertTrue(js.contains("NuvioJsRunner"))
        assertTrue(js.contains("[JS] message logged"))
        assertFalse(js.contains("StremioHttpClient"))
        assertFalse(js.contains("CloudStreamRuntime"))

        val addons = AppLogger.filterLogText(sampleLog, DiagnosticsLogFilter.ADDONS)
        assertTrue(addons.contains("NuvioJsRunner"))
        assertTrue(addons.contains("StremioHttpClient"))
        assertTrue(addons.contains("DebridResolver"))
        assertTrue(addons.contains("CloudStreamRuntime"))
        assertTrue(addons.contains("NativeExtensionManager"))
        assertFalse(addons.contains("[WARN/TrackerBlock]"))
        assertFalse(addons.contains("[ERROR/MediaHttpClient]"))
    }

    @Test
    fun `filterLogText truncates to trailing maxChars and handles empty input`() {
        assertEquals("", AppLogger.filterLogText("", DiagnosticsLogFilter.ALL))

        val truncatedAll = AppLogger.filterLogText(sampleLog, DiagnosticsLogFilter.ALL, maxChars = 40)
        assertEquals(40, truncatedAll.length)
        assertEquals(sampleLog.takeLast(40), truncatedAll)

        val filteredFull = AppLogger.filterLogText(sampleLog, DiagnosticsLogFilter.ADDONS)
        val filteredTruncated = AppLogger.filterLogText(sampleLog, DiagnosticsLogFilter.ADDONS, maxChars = 50)
        assertEquals(50, filteredTruncated.length)
        assertEquals(filteredFull.takeLast(50), filteredTruncated)
    }

    @Test
    fun `readCombinedLogText and summarizeLogText aggregate backup before primary`() {
        val backup = tempFolder.newFile("aperture.log.1")
        val primary = tempFolder.newFile("aperture.log")
        backup.writeText(
            """
            2026-12-30 09:00:00.000 [WARN/AddonRepository] Old warning
            2026-12-30 09:00:01.000 [ERROR/StremioHttpClient] Old error
            at java.net.Socket.connect(Socket.java:10)
            """.trimIndent() + "\n",
        )
        primary.writeText(sampleLog)

        val combined = AppLogger.readCombinedLogText(backup, primary)
        assertTrue(
            "Backup log entries must appear before primary log entries",
            combined.indexOf("Old warning") < combined.indexOf("Aperture started"),
        )

        val summary = AppLogger.summarizeLogText(combined)
        assertEquals(1, summary.crashes)
        assertEquals(2, summary.errors)
        assertEquals(3, summary.warnings)
        assertEquals(2, summary.jsEvents)
        // Backup: AddonRepository, StremioHttpClient (2)
        // Primary: NuvioJsRunner, StremioHttpClient, CloudStreamRuntime, NativeExtensionManager (4)
        // Note: DebridResolver is matched by filterLogText(ADDONS) but not counted in summarizeLogText.
        assertEquals(6, summary.addonEvents)
    }

    @Test
    fun `sanitizeForLogging redacts auth headers cookies and secret query params`() {
        val raw = "Authorization: Bearer secret_token_123 Cookie: session=abc https://example.com/api?api_key=mysecret&page=2"
        val safe = NativeExtensionSecurityGuard.sanitizeForLogging(raw)

        assertFalse(safe.contains("secret_token_123"))
        assertFalse(safe.contains("session=abc"))
        assertFalse(safe.contains("mysecret"))
        assertTrue(safe.contains("page=2"))
    }
}
