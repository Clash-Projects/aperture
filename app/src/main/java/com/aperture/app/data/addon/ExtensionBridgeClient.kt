package com.aperture.app.data.addon

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shared IPC protocol matching the companion Aperture Extension APK (`com.aperture.extension`).
 * Keep these constants strictly in sync with `ExtensionBridgeContract` in Aperture-Extension.
 */
object ExtensionBridgeContract {
    const val BRIDGE_PACKAGE = "com.aperture.extension"
    const val AUTHORITY = "com.aperture.extension.provider"
    const val PROTOCOL_VERSION = 1

    const val ACTION_OPEN_BRIDGE = "com.aperture.extension.ACTION_OPEN_BRIDGE"
    const val ACTION_SYNC_COMPLETED = "com.aperture.extension.ACTION_SYNC_COMPLETED"

    const val METHOD_PING = "ping"
    const val METHOD_LIST_EXTENSIONS = "list_extensions"
    const val METHOD_LIST_REPOS = "list_repos"
    const val METHOD_ADD_REPO = "add_repo"
    const val METHOD_REMOVE_REPO = "remove_repo"
    const val METHOD_SYNC_INSTALLED = "sync_installed"
    const val METHOD_DISCOVER_EXTERNAL = "discover_external"

    const val KEY_OK = "ok"
    const val KEY_ERROR = "error"
    const val KEY_PROTOCOL_VERSION = "protocol_version"
    const val KEY_BRIDGE_VERSION_NAME = "bridge_version_name"
    const val KEY_BRIDGE_VERSION_CODE = "bridge_version_code"
    const val KEY_SUPPORTED_BACKENDS = "supported_backends"
    const val KEY_JSON_PAYLOAD = "json_payload"
    const val KEY_REPO_URL = "repo_url"
    const val KEY_REPO_NAME = "repo_name"
    const val KEY_REPO_TYPE = "repo_type"
    const val KEY_EXTENSION_COUNT = "extension_count"

    val PROVIDER_URI: Uri = Uri.parse("content://$AUTHORITY")
}

@Serializable
data class BridgeStatus(
    val installed: Boolean,
    val compatible: Boolean = false,
    val protocolVersion: Int = 0,
    val versionName: String = "",
    val versionCode: Long = 0L,
    val supportedBackends: List<String> = emptyList(),
    val extensionCount: Int = 0,
    val error: String? = null,
)

@Serializable
data class BridgeRepoRecord(
    val url: String,
    val name: String = "",
    val type: String = "auto",
    val addedAtMs: Long = 0L,
)

@Serializable
data class BridgeExtensionRecord(
    val id: String,
    val name: String,
    val version: String = "1.0.0",
    val type: String = "manga",
    val lang: String = "all",
    val nsfw: Boolean = false,
    val backend: String = "external_apk",
    val packageName: String = "",
    val sourceUrl: String = "",
    val iconUrl: String = "",
)

/**
 * Client for communicating with the companion Aperture Extension APK over its exported
 * [android.content.ContentProvider]. Safe to call even when the bridge APK is not installed.
 */
@Singleton
class ExtensionBridgeClient @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun isBridgeInstalled(): Boolean = runCatching {
        context.packageManager.getPackageInfo(ExtensionBridgeContract.BRIDGE_PACKAGE, 0)
        true
    }.getOrDefault(false)

    suspend fun ping(): BridgeStatus = withContext(Dispatchers.IO) {
        if (!isBridgeInstalled()) {
            return@withContext BridgeStatus(installed = false)
        }
        val bundle = callProvider(ExtensionBridgeContract.METHOD_PING)
            ?: return@withContext BridgeStatus(
                installed = true,
                error = "Unable to reach Aperture Extension provider.",
            )
        if (!bundle.getBoolean(ExtensionBridgeContract.KEY_OK, false)) {
            return@withContext BridgeStatus(
                installed = true,
                error = bundle.getString(ExtensionBridgeContract.KEY_ERROR),
            )
        }
        val proto = bundle.getInt(ExtensionBridgeContract.KEY_PROTOCOL_VERSION, 0)
        BridgeStatus(
            installed = true,
            compatible = proto == ExtensionBridgeContract.PROTOCOL_VERSION,
            protocolVersion = proto,
            versionName = bundle.getString(ExtensionBridgeContract.KEY_BRIDGE_VERSION_NAME).orEmpty(),
            versionCode = bundle.getLong(ExtensionBridgeContract.KEY_BRIDGE_VERSION_CODE, 0L),
            supportedBackends = bundle.getStringArrayList(ExtensionBridgeContract.KEY_SUPPORTED_BACKENDS).orEmpty(),
            extensionCount = bundle.getInt(ExtensionBridgeContract.KEY_EXTENSION_COUNT, 0),
        )
    }

    suspend fun listExtensions(): Result<List<BridgeExtensionRecord>> = withContext(Dispatchers.IO) {
        val bundle = callProvider(ExtensionBridgeContract.METHOD_LIST_EXTENSIONS)
            ?: return@withContext Result.failure(IllegalStateException("Aperture Extension bridge unavailable."))
        decodeList(bundle)
    }

    suspend fun syncInstalledExtensions(): Result<List<BridgeExtensionRecord>> = withContext(Dispatchers.IO) {
        val bundle = callProvider(ExtensionBridgeContract.METHOD_SYNC_INSTALLED)
            ?: return@withContext Result.failure(IllegalStateException("Aperture Extension bridge unavailable."))
        decodeList(bundle)
    }

    suspend fun listRepos(): Result<List<BridgeRepoRecord>> = withContext(Dispatchers.IO) {
        val bundle = callProvider(ExtensionBridgeContract.METHOD_LIST_REPOS)
            ?: return@withContext Result.failure(IllegalStateException("Aperture Extension bridge unavailable."))
        decodeRepos(bundle)
    }

    suspend fun addRepo(url: String, name: String = "", type: String = "auto"): Result<List<BridgeRepoRecord>> =
        withContext(Dispatchers.IO) {
            val extras = Bundle().apply {
                putString(ExtensionBridgeContract.KEY_REPO_URL, url.trim())
                putString(ExtensionBridgeContract.KEY_REPO_NAME, name.trim())
                putString(ExtensionBridgeContract.KEY_REPO_TYPE, type.trim().ifBlank { "auto" })
            }
            val bundle = callProvider(ExtensionBridgeContract.METHOD_ADD_REPO, extras = extras)
                ?: return@withContext Result.failure(IllegalStateException("Aperture Extension bridge unavailable."))
            decodeRepos(bundle)
        }

    suspend fun removeRepo(url: String): Result<List<BridgeRepoRecord>> = withContext(Dispatchers.IO) {
        val extras = Bundle().apply {
            putString(ExtensionBridgeContract.KEY_REPO_URL, url.trim())
        }
        val bundle = callProvider(ExtensionBridgeContract.METHOD_REMOVE_REPO, extras = extras)
            ?: return@withContext Result.failure(IllegalStateException("Aperture Extension bridge unavailable."))
        decodeRepos(bundle)
    }

    fun openBridgeApp(): Boolean = runCatching {
        val intent = Intent(ExtensionBridgeContract.ACTION_OPEN_BRIDGE).apply {
            setPackage(ExtensionBridgeContract.BRIDGE_PACKAGE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    private fun callProvider(method: String, arg: String? = null, extras: Bundle? = null): Bundle? =
        runCatching {
            context.contentResolver.call(ExtensionBridgeContract.PROVIDER_URI, method, arg, extras)
        }.getOrNull()

    private fun decodeList(bundle: Bundle): Result<List<BridgeExtensionRecord>> {
        if (!bundle.getBoolean(ExtensionBridgeContract.KEY_OK, false)) {
            return Result.failure(IllegalStateException(bundle.getString(ExtensionBridgeContract.KEY_ERROR) ?: "Bridge call failed."))
        }
        val raw = bundle.getString(ExtensionBridgeContract.KEY_JSON_PAYLOAD).orEmpty()
        return runCatching { json.decodeFromString<List<BridgeExtensionRecord>>(raw) }
    }

    private fun decodeRepos(bundle: Bundle): Result<List<BridgeRepoRecord>> {
        if (!bundle.getBoolean(ExtensionBridgeContract.KEY_OK, false)) {
            return Result.failure(IllegalStateException(bundle.getString(ExtensionBridgeContract.KEY_ERROR) ?: "Bridge call failed."))
        }
        val raw = bundle.getString(ExtensionBridgeContract.KEY_JSON_PAYLOAD).orEmpty()
        return runCatching { json.decodeFromString<List<BridgeRepoRecord>>(raw) }
    }
}
