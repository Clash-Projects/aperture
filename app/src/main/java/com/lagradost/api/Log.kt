package com.lagradost.api

import com.aperture.app.data.extension.NativeExtensionSecurityGuard

/**
 * Compatibility wrapper for CloudStream's `com.lagradost.api.Log`.
 * All messages are sanitized before hitting logcat so extensions cannot dump secrets.
 */
object Log {
    fun d(tag: String, message: String) {
        android.util.Log.d(tag, NativeExtensionSecurityGuard.sanitizeForLogging(message))
    }

    fun i(tag: String, message: String) {
        android.util.Log.i(tag, NativeExtensionSecurityGuard.sanitizeForLogging(message))
    }

    fun w(tag: String, message: String) {
        android.util.Log.w(tag, NativeExtensionSecurityGuard.sanitizeForLogging(message))
    }

    fun e(tag: String, message: String, tr: Throwable? = null) {
        val clean = NativeExtensionSecurityGuard.sanitizeForLogging(message)
        if (tr != null) android.util.Log.e(tag, clean, tr) else android.util.Log.e(tag, clean)
    }
}
