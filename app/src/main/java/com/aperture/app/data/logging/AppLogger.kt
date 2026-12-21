package com.aperture.app.data.logging

import android.content.Context
import android.os.Build
import com.aperture.app.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppLogger @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val lock = Any()
    private val logDir = File(context.filesDir, "logs").apply { mkdirs() }
    private val primaryLog = File(logDir, "aperture.log")
    private val backupLog = File(logDir, "aperture.log.1")

    // Keep total log storage capped around ~3.5 - 4 MB
    private val maxSingleFileBytes = 2L * 1024L * 1024L
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val sw = StringWriter()
            throwable.printStackTrace(PrintWriter(sw))
            log(
                level = "CRASH",
                tag = "UncaughtException",
                message = "Thread=${thread.name} App=${BuildConfig.VERSION_NAME}(${BuildConfig.VERSION_CODE}) Device=${Build.MANUFACTURER} ${Build.MODEL} SDK=${Build.VERSION.SDK_INT}\n$sw",
            )
            previous?.uncaughtException(thread, throwable)
        }
        i("AppLogger", "Aperture ${BuildConfig.VERSION_NAME} started (SDK ${Build.VERSION.SDK_INT})")
    }

    fun i(tag: String, message: String) = log("INFO", tag, message)
    fun w(tag: String, message: String) = log("WARN", tag, message)
    fun e(tag: String, message: String, throwable: Throwable? = null) {
        val extra = if (throwable != null) {
            val sw = StringWriter()
            throwable.printStackTrace(PrintWriter(sw))
            "\n$sw"
        } else ""
        log("ERROR", tag, "$message$extra")
    }

    private fun log(level: String, tag: String, message: String) {
        val line = "${dateFormat.format(Date())} [$level/$tag] $message\n"
        synchronized(lock) {
            runCatching {
                if (primaryLog.exists() && primaryLog.length() + line.length > maxSingleFileBytes) {
                    if (backupLog.exists()) backupLog.delete()
                    primaryLog.renameTo(backupLog)
                }
                primaryLog.appendText(line)
            }
        }
    }

    fun getTotalLogBytes(): Long = synchronized(lock) {
        (if (primaryLog.exists()) primaryLog.length() else 0L) +
            (if (backupLog.exists()) backupLog.length() else 0L)
    }

    fun readRecentLogs(maxChars: Int = 60_000): String = synchronized(lock) {
        val sb = StringBuilder()
        if (backupLog.exists()) {
            sb.append(runCatching { backupLog.readText() }.getOrDefault(""))
        }
        if (primaryLog.exists()) {
            sb.append(runCatching { primaryLog.readText() }.getOrDefault(""))
        }
        val text = sb.toString()
        if (text.length <= maxChars) text else text.takeLast(maxChars)
    }

    /**
     * Streams the full diagnostic log history (backup + primary log files in chronological order)
     * into a shareable file under cacheDir/shared_logs/ without loading up to 4 MB into memory.
     */
    fun exportFullLogFile(): File = synchronized(lock) {
        val shareDir = File(context.cacheDir, "shared_logs").apply { mkdirs() }
        shareDir.listFiles()?.forEach { runCatching { it.delete() } }

        val timestampForName = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outFile = File(shareDir, "aperture_logs_$timestampForName.txt")
        val exportedAt = dateFormat.format(Date())
        val totalBytes = (if (backupLog.exists()) backupLog.length() else 0L) +
            (if (primaryLog.exists()) primaryLog.length() else 0L)

        outFile.outputStream().buffered().use { out ->
            val header = buildString {
                appendLine("=== Aperture Diagnostic Logs ===")
                appendLine("Exported: $exportedAt")
                appendLine("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                appendLine("Android SDK: ${Build.VERSION.SDK_INT} (${Build.VERSION.RELEASE})")
                appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
                appendLine("Log Size: $totalBytes bytes")
                appendLine("================================")
                appendLine()
            }
            out.write(header.toByteArray(Charsets.UTF_8))

            var wroteAny = false
            if (backupLog.exists() && backupLog.length() > 0L) {
                backupLog.inputStream().buffered().use { it.copyTo(out) }
                wroteAny = true
            }
            if (primaryLog.exists() && primaryLog.length() > 0L) {
                primaryLog.inputStream().buffered().use { it.copyTo(out) }
                wroteAny = true
            }
            if (!wroteAny) {
                out.write("No logs recorded yet.\n".toByteArray(Charsets.UTF_8))
            }
            out.flush()
        }
        outFile
    }

    fun clearLogs() {
        synchronized(lock) {
            runCatching {
                if (primaryLog.exists()) primaryLog.delete()
                if (backupLog.exists()) backupLog.delete()
            }
        }
        i("AppLogger", "Logs cleared by user")
    }
}
