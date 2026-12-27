package com.aperture.app.data.extension

import java.io.File

/**
 * Modular SPI for native extension ecosystems (CloudStream `.cs3`, and future
 * ecosystems such as Aniyomi/Tachiyomi/Mangayomi).
 */
interface NativeExtensionBackend {
    val ecosystem: NativeExtensionEcosystem

    /** Returns true when this backend handles the given file extension / ZIP contents. */
    fun canHandle(fileName: String, zipEntryNames: Set<String>): Boolean

    /** Inspects raw archive bytes WITHOUT executing any code or writing to disk. */
    fun inspectPackage(
        bytes: ByteArray,
        sourceUrl: String,
        isLocalImport: Boolean,
        declaredSha256: String? = null,
    ): Result<NativeExtensionPackageInspection>

    /** Loads a verified, read-only package file using an isolated network client. */
    suspend fun loadPlugin(
        record: InstalledNativeExtension,
        verifiedPackageFile: File,
        odexDirectory: File,
        networkClient: ExtensionNetworkClient,
    ): Result<LoadedNativePlugin>

    /** Unloads a loaded plugin and clears its references. */
    fun unloadPlugin(extensionId: String)
}

/**
 * Unified runtime interface exposed by any loaded native extension plugin.
 */
interface LoadedNativePlugin {
    val extensionId: String
    val name: String
    val mainUrl: String
    val lang: String
    val hasMainPage: Boolean
    val supportedTypes: Set<String>

    suspend fun getHomePage(timeoutMs: Long): Result<List<NativeHomeSection>>
    suspend fun search(query: String, page: Int = 1, timeoutMs: Long): Result<List<NativeCatalogItem>>
    suspend fun loadDetails(url: String, timeoutMs: Long): Result<NativeDetailResult?>
    suspend fun loadLinks(data: String, timeoutMs: Long): Result<NativeLinksResult>
    fun unload()
}
