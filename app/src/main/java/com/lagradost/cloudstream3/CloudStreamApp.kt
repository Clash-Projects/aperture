package com.lagradost.cloudstream3

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import com.lagradost.api.Log
import com.lagradost.cloudstream3.plugins.ExtensionRuntimeContextHolder
import com.lagradost.cloudstream3.utils.AppUtils
import com.lagradost.cloudstream3.utils.DataStore.getKeys as dsGetKeys
import com.lagradost.cloudstream3.utils.DataStore.getKey as dsGetKey
import com.lagradost.cloudstream3.utils.DataStore.removeKey as dsRemoveKey
import com.lagradost.cloudstream3.utils.DataStore.removeKeys as dsRemoveKeys
import com.lagradost.cloudstream3.utils.DataStore.setKey as dsSetKey
import java.util.concurrent.ConcurrentHashMap

/**
 * Isolated compatibility facade for `com.lagradost.cloudstream3.CloudStreamApp`.
 *
 * SECURITY BOUNDARY:
 * - Never exposes Aperture's real [Application] context or `SharedPreferences`.
 * - Delegates all `getKey` / `setKey` / `removeKey` / `getKeys` calls through [com.lagradost.cloudstream3.utils.DataStore]
 *   on the active extension's sandboxed `ExtensionContextWrapper` so both APIs share the exact same
 *   per-extension isolated store (`ext_<safeId>_rebuild_preference`).
 */
open class CloudStreamApp : Application() {
    companion object {
        private const val TAG = "CloudStreamAppCompat"

        // Ephemeral fallback when no ExtensionContextWrapper is active on the current thread
        private val ephemeralStore = ConcurrentHashMap<String, String>()

        tailrec fun Context.getActivity(): Activity? = when (this) {
            is Activity -> this
            is ContextWrapper -> baseContext.getActivity()
            else -> null
        }

        val context: Context?
            get() = ExtensionRuntimeContextHolder.currentContext()

        fun <T : Any> getKeyClass(path: String, valueType: Class<T>): T? {
            val ctx = context
            if (ctx != null) return ctx.dsGetKey(path, valueType)
            val raw = ephemeralStore[path] ?: return null
            return runCatching { AppUtils.parseJsonClass(raw, valueType) }.getOrNull()
        }

        fun <T : Any> setKeyClass(path: String, value: T) {
            val ctx = context
            if (ctx != null) {
                ctx.dsSetKey(path, value)
            } else {
                runCatching { ephemeralStore[path] = AppUtils.writeJson(value) }
            }
        }

        fun <T> setKey(path: String, value: T) {
            val ctx = context
            if (ctx != null) {
                if (value == null) ctx.dsRemoveKey(path) else ctx.dsSetKey(path, value)
            } else if (value == null) {
                ephemeralStore.remove(path)
            } else {
                runCatching { ephemeralStore[path] = AppUtils.writeJson(value) }
            }
        }

        fun <T> setKey(folder: String, path: String, value: T) {
            setKey("${folder.trimEnd('/')}/${path.trimStart('/')}", value)
        }

        inline fun <reified T : Any> getKey(path: String, defVal: T?): T? =
            getKeyClass(path, T::class.java) ?: defVal

        inline fun <reified T : Any> getKey(path: String): T? =
            getKeyClass(path, T::class.java)

        inline fun <reified T : Any> getKey(folder: String, path: String): T? =
            getKeyClass("${folder.trimEnd('/')}/${path.trimStart('/')}", T::class.java)

        inline fun <reified T : Any> getKey(folder: String, path: String, defVal: T?): T? =
            getKeyClass("${folder.trimEnd('/')}/${path.trimStart('/')}", T::class.java) ?: defVal

        fun getKeys(folder: String): List<String> {
            val ctx = context
            if (ctx != null) return ctx.dsGetKeys(folder)
            val prefix = "${folder.trimEnd('/')}/"
            return ephemeralStore.keys.filter { it.startsWith(prefix) }
        }

        fun removeKey(folder: String, path: String) {
            removeKey("${folder.trimEnd('/')}/${path.trimStart('/')}")
        }

        fun removeKey(path: String) {
            val ctx = context
            if (ctx != null) ctx.dsRemoveKey(path) else ephemeralStore.remove(path)
        }

        fun removeKeys(folder: String): Int {
            val ctx = context
            if (ctx != null) return ctx.dsRemoveKeys(folder)
            val prefix = "${folder.trimEnd('/')}/"
            val keys = ephemeralStore.keys.filter { it.startsWith(prefix) }
            keys.forEach { ephemeralStore.remove(it) }
            return keys.size
        }

        fun clearExtensionStore(extensionId: String) {
            // Persisted SharedPreferences remain isolated per extension; clear ephemeral fallback only.
            if (extensionId.isBlank()) ephemeralStore.clear()
        }

        fun openBrowser(url: String, fallbackWebView: Boolean = false) {
            Log.i(TAG, "Blocked extension openBrowser request")
        }

        fun openBrowser(url: String, activity: Activity?) {
            Log.i(TAG, "Blocked extension openBrowser request")
        }
    }
}
