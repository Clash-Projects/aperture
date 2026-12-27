package com.lagradost.cloudstream3

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import com.lagradost.api.Log
import com.lagradost.cloudstream3.plugins.ExtensionRuntimeContextHolder
import com.lagradost.cloudstream3.utils.AppUtils
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Isolated compatibility facade for `com.lagradost.cloudstream3.CloudStreamApp`.
 *
 * SECURITY BOUNDARY:
 * - Never exposes Aperture's real [Application] context or `SharedPreferences`.
 * - Scopes all `getKey` / `setKey` / `removeKey` / `getKeys` calls strictly to
 *   the active extension's own ID and sandboxed `filesDir/ext_sandbox/<extId>/files/cs_kv.json`.
 * - `openBrowser` is safely ignored so extensions cannot hijack navigation.
 */
open class CloudStreamApp : Application() {
    companion object {
        private const val TAG = "CloudStreamAppCompat"
        private const val KV_FILE_NAME = "cs_kv.json"

        // In-memory cache keyed by extensionId -> (key -> jsonValue)
        private val stores = ConcurrentHashMap<String, ConcurrentHashMap<String, String>>()

        tailrec fun Context.getActivity(): Activity? = when (this) {
            is Activity -> this
            is ContextWrapper -> baseContext.getActivity()
            else -> null
        }

        val context: Context?
            get() = ExtensionRuntimeContextHolder.currentContext()

        private fun currentExtensionKey(): String =
            ExtensionRuntimeContextHolder.currentExtensionId()?.takeIf { it.isNotBlank() } ?: "__ephemeral__"

        private fun kvFileForCurrentExtension(): File? {
            val ctx = ExtensionRuntimeContextHolder.currentContext() ?: return null
            val dir = ctx.filesDir ?: return null
            if (!dir.exists()) dir.mkdirs()
            return File(dir, KV_FILE_NAME)
        }

        private fun storeFor(extId: String): ConcurrentHashMap<String, String> {
            return stores.getOrPut(extId) {
                val loaded = ConcurrentHashMap<String, String>()
                if (extId != "__ephemeral__") {
                    val file = kvFileForCurrentExtension()
                    if (file != null && file.isFile && file.length() <= 1024 * 1024) {
                        runCatching {
                            val obj = JSONObject(file.readText(Charsets.UTF_8))
                            val keys = obj.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                loaded[k] = obj.getString(k)
                            }
                        }
                    }
                }
                loaded
            }
        }

        private fun persist(extId: String, map: ConcurrentHashMap<String, String>) {
            if (extId == "__ephemeral__") return
            val file = kvFileForCurrentExtension() ?: return
            runCatching {
                val obj = JSONObject()
                map.forEach { (k, v) -> obj.put(k, v) }
                val tmp = File(file.parentFile, "$KV_FILE_NAME.tmp")
                tmp.writeText(obj.toString(), Charsets.UTF_8)
                tmp.renameTo(file)
            }
        }

        private fun fullKey(folder: String, path: String): String =
            "${folder.trimEnd('/')}/${path.trimStart('/')}"

        fun <T : Any> getKeyClass(path: String, valueType: Class<T>): T? {
            val raw = storeFor(currentExtensionKey())[path] ?: return null
            return runCatching { AppUtils.parseJsonClass(raw, valueType) }.getOrNull()
        }

        fun <T : Any> setKeyClass(path: String, value: T) {
            val extId = currentExtensionKey()
            val map = storeFor(extId)
            runCatching {
                map[path] = AppUtils.writeJson(value)
                persist(extId, map)
            }
        }

        fun <T> setKey(path: String, value: T) {
            val extId = currentExtensionKey()
            val map = storeFor(extId)
            if (value == null) {
                map.remove(path)
            } else {
                runCatching { map[path] = AppUtils.writeJson(value) }
            }
            persist(extId, map)
        }

        fun <T> setKey(folder: String, path: String, value: T) {
            setKey(fullKey(folder, path), value)
        }

        inline fun <reified T : Any> getKey(path: String, defVal: T?): T? =
            getKeyClass(path, T::class.java) ?: defVal

        inline fun <reified T : Any> getKey(path: String): T? =
            getKeyClass(path, T::class.java)

        inline fun <reified T : Any> getKey(folder: String, path: String): T? =
            getKeyClass("$folder/$path", T::class.java)

        inline fun <reified T : Any> getKey(folder: String, path: String, defVal: T?): T? =
            getKeyClass("$folder/$path", T::class.java) ?: defVal

        fun getKeys(folder: String): List<String> {
            val prefix = "${folder.trimEnd('/')}/"
            return storeFor(currentExtensionKey()).keys.filter { it.startsWith(prefix) }
        }

        fun removeKey(folder: String, path: String) {
            removeKey(fullKey(folder, path))
        }

        fun removeKey(path: String) {
            val extId = currentExtensionKey()
            val map = storeFor(extId)
            map.remove(path)
            persist(extId, map)
        }

        fun removeKeys(folder: String): Int {
            val extId = currentExtensionKey()
            val map = storeFor(extId)
            val prefix = "${folder.trimEnd('/')}/"
            val toRemove = map.keys.filter { it.startsWith(prefix) }
            toRemove.forEach { map.remove(it) }
            persist(extId, map)
            return toRemove.size
        }

        fun clearExtensionStore(extensionId: String) {
            stores.remove(extensionId)
        }

        fun openBrowser(url: String, fallbackWebView: Boolean = false) {
            Log.i(TAG, "Blocked extension openBrowser request")
        }

        fun openBrowser(url: String, activity: Activity?) {
            Log.i(TAG, "Blocked extension openBrowser request")
        }
    }
}
