package com.aperture.app.data.update

import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AppUpdateErrorMapperTest {

    @Test
    fun mapsUnknownHostToOffline() {
        val kind = AppUpdateChecker.classifyUpdateError(UnknownHostException("github.com"))
        assertEquals(UpdateErrorKind.OFFLINE, kind)
        assertEquals("You're offline", kind.title)
        assertFalse(kind.description.contains("github.com"))
    }

    @Test
    fun mapsSocketTimeoutToTimeout() {
        val kind = AppUpdateChecker.classifyUpdateError(SocketTimeoutException("Read timed out"))
        assertEquals(UpdateErrorKind.TIMEOUT, kind)
        assertEquals("Connection took too long", kind.title)
    }

    @Test
    fun mapsConnectExceptionToConnectionFailed() {
        val kind = AppUpdateChecker.classifyUpdateError(ConnectException("refused"))
        assertEquals(UpdateErrorKind.CONNECTION_FAILED, kind)
        assertEquals("Couldn't connect", kind.title)
    }

    @Test
    fun mapsIoExceptionDifferentlyForDownloadVsCheck() {
        assertEquals(
            UpdateErrorKind.DOWNLOAD_INTERRUPTED,
            AppUpdateChecker.classifyUpdateError(IOException("stream reset"), isDownload = true),
        )
        assertEquals(
            UpdateErrorKind.CONNECTION_FAILED,
            AppUpdateChecker.classifyUpdateError(IOException("stream reset"), isDownload = false),
        )
    }

    @Test
    fun mapsInvalidApkAndStorageErrors() {
        assertEquals(
            UpdateErrorKind.INVALID_FILE,
            AppUpdateChecker.classifyUpdateError(IllegalStateException("Downloaded file is not a valid APK archive.")),
        )
        assertEquals(
            UpdateErrorKind.INSUFFICIENT_STORAGE,
            AppUpdateChecker.classifyUpdateError(IOException("ENOSPC: No space left on device")),
        )
    }

    @Test
    fun formatsPublishedIsoDateSafely() {
        assertEquals("2026-12-31", AppUpdateChecker.formatPublishedDate("2026-12-31T14:20:00Z"))
        assertEquals("", AppUpdateChecker.formatPublishedDate(""))
        assertEquals("", AppUpdateChecker.formatPublishedDate("invalid"))
    }
}
