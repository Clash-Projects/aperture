package com.aperture.app.data.extension

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages read-only on-disk storage, SHA-256 pinning, ODEX cache directories,
 * and metadata index for installed native extensions.
 *
 * All files live under `filesDir/native_ext/` and `filesDir/ext_sandbox/` (both
 * explicitly excluded from Android backup & device transfer in `backup_rules.xml`
 * and `data_extraction_rules.xml`).
 */
@Singleton
class NativeExtensionStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
) {
    private val lock = Any()

    private val rootDir: File
        get() = File(context.filesDir, ROOT_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    private val sandboxRootDir: File
        get() = File(context.filesDir, SANDBOX_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    private val indexFile: File
        get() = File(rootDir, INDEX_FILE_NAME)

    fun extensionDir(extensionId: String): File =
        File(rootDir, NativeExtensionSecurityGuard.sanitizeExtensionDirSegment(extensionId)).apply {
            if (!exists()) mkdirs()
        }

    fun odexDir(extensionId: String): File =
        File(extensionDir(extensionId), "odex").apply {
            if (!exists()) mkdirs()
        }

    fun packageFile(extensionId: String, fileExt: String = "cs3"): File {
        val cleanExt = fileExt.trim().lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "cs3" }
        return File(extensionDir(extensionId), "plugin.$cleanExt")
    }

    /**
     * Atomically writes the extension archive and marks it read-only (`setReadOnly()`)
     * as required by Android 14+ (API 34+) dynamic code loading enforcement.
     */
    fun saveVerifiedPackage(
        record: InstalledNativeExtension,
        bytes: ByteArray,
    ): Result<File> = synchronized(lock) {
        runCatching {
            val computed = NativeExtensionSecurityGuard.sha256Hex(bytes)
            require(NativeExtensionSecurityGuard.constantTimeHashEquals(computed, record.sha256)) {
                "Integrity mismatch while saving package."
            }
            val dir = extensionDir(record.extensionId)
            val ext = record.ecosystem.fileExtensions.firstOrNull() ?: "cs3"
            val target = File(dir, "plugin.$ext")
            val tmp = File(dir, "plugin.$ext.tmp")

            // Remove read-only flag from previous version if overwriting on update
            if (target.exists()) {
                runCatching { target.setWritable(true) }
                target.delete()
            }
            // Clear stale odex bytecode on update
            odexDir(record.extensionId).listFiles()?.forEach { it.deleteRecursively() }

            tmp.writeBytes(bytes)
            val moved = tmp.renameTo(target)
            if (!moved) {
                target.writeBytes(bytes)
                tmp.delete()
            }
            target.setReadOnly()

            val current = readIndexLocked().toMutableList()
            current.removeAll { it.extensionId == record.extensionId }
            current.add(record)
            writeIndexLocked(current)
            target
        }
    }

    /**
     * Verifies the stored package's SHA-256 hash on disk before returning it for loading.
     * Ensures the file is read-only and refuses to load tampered or missing archives.
     */
    fun getVerifiedPackageFile(record: InstalledNativeExtension): Result<File> = synchronized(lock) {
        val ext = record.ecosystem.fileExtensions.firstOrNull() ?: "cs3"
        val target = packageFile(record.extensionId, ext)
        if (!target.exists() || !target.isFile) {
            return@synchronized Result.failure(IllegalStateException("Stored extension package is missing."))
        }
        val actualHash = runCatching { NativeExtensionSecurityGuard.sha256Hex(target) }.getOrNull()
            ?: return@synchronized Result.failure(IllegalStateException("Could not verify package integrity."))
        if (!NativeExtensionSecurityGuard.constantTimeHashEquals(actualHash, record.sha256)) {
            return@synchronized Result.failure(
                SecurityException("Extension package integrity check failed (file modified on disk). Remove and reinstall."),
            )
        }
        // Ensure read-only for Android 14+ W^X dynamic code loading
        if (target.canWrite()) {
            target.setReadOnly()
        }
        Result.success(target)
    }

    /**
     * Reads raw bytes of a verified installed extension package (for peer LAN transfer).
     */
    fun readVerifiedPackageBytes(record: InstalledNativeExtension): Result<ByteArray> = synchronized(lock) {
        getVerifiedPackageFile(record).mapCatching { file -> file.readBytes() }
    }

    fun getAll(): List<InstalledNativeExtension> = synchronized(lock) {
        readIndexLocked()
    }

    fun getByAddonId(addonId: String): List<InstalledNativeExtension> = synchronized(lock) {
        readIndexLocked().filter { it.addonId == addonId }
    }

    fun getByExtensionId(extensionId: String): InstalledNativeExtension? = synchronized(lock) {
        readIndexLocked().firstOrNull { it.extensionId == extensionId }
    }

    fun getForProvider(addonId: String, providerId: String): InstalledNativeExtension? = synchronized(lock) {
        val all = readIndexLocked()
        all.firstOrNull { it.addonId == addonId && it.providerId == providerId }
            ?: all.firstOrNull { it.addonId == addonId }
    }

    fun setExecutionEnabled(addonId: String, enabled: Boolean) = synchronized(lock) {
        val updated = readIndexLocked().map { rec ->
            if (rec.addonId == addonId) rec.copy(nativeExecutionEnabled = enabled) else rec
        }
        writeIndexLocked(updated)
    }

    fun setProviderExecutionEnabled(addonId: String, providerId: String, enabled: Boolean) = synchronized(lock) {
        val updated = readIndexLocked().map { rec ->
            if (rec.addonId == addonId && rec.providerId == providerId) {
                rec.copy(nativeExecutionEnabled = enabled)
            } else {
                rec
            }
        }
        writeIndexLocked(updated)
    }

    fun markLoaded(extensionId: String) = synchronized(lock) {
        val now = System.currentTimeMillis()
        val updated = readIndexLocked().map { rec ->
            if (rec.extensionId == extensionId) rec.copy(lastLoadedAtMs = now) else rec
        }
        writeIndexLocked(updated)
    }

    fun removeByAddonId(addonId: String): List<String> = synchronized(lock) {
        val current = readIndexLocked()
        val toRemove = current.filter { it.addonId == addonId }
        val kept = current.filterNot { it.addonId == addonId }
        toRemove.forEach { rec -> deleteFilesLocked(rec.extensionId) }
        writeIndexLocked(kept)
        toRemove.map { it.extensionId }
    }

    fun removeByExtensionId(extensionId: String) = synchronized(lock) {
        val kept = readIndexLocked().filterNot { it.extensionId == extensionId }
        deleteFilesLocked(extensionId)
        writeIndexLocked(kept)
    }

    private fun deleteFilesLocked(extensionId: String) {
        val safe = NativeExtensionSecurityGuard.sanitizeExtensionDirSegment(extensionId)
        runCatching { File(rootDir, safe).deleteRecursively() }
        runCatching { File(sandboxRootDir, safe).deleteRecursively() }
    }

    private fun readIndexLocked(): List<InstalledNativeExtension> {
        if (!indexFile.exists() || !indexFile.isFile) return emptyList()
        return runCatching {
            val raw = indexFile.readText(Charsets.UTF_8)
            if (raw.isBlank()) emptyList() else json.decodeFromString<List<InstalledNativeExtension>>(raw)
        }.getOrDefault(emptyList())
    }

    private fun writeIndexLocked(records: List<InstalledNativeExtension>) {
        runCatching {
            val tmp = File(rootDir, "$INDEX_FILE_NAME.tmp")
            tmp.writeText(json.encodeToString(records), Charsets.UTF_8)
            if (!tmp.renameTo(indexFile)) {
                indexFile.writeText(json.encodeToString(records), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    companion object {
        private const val ROOT_DIR_NAME = "native_ext"
        private const val SANDBOX_DIR_NAME = "ext_sandbox"
        private const val INDEX_FILE_NAME = "native_extensions_index.json"
    }
}
