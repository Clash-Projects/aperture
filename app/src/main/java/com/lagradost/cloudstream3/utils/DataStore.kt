package com.lagradost.cloudstream3.utils

import android.content.Context
import android.content.SharedPreferences
import com.aperture.app.data.extension.ExtensionContextWrapper
import com.lagradost.cloudstream3.CloudStreamApp.Companion.getKeyClass
import com.lagradost.cloudstream3.CloudStreamApp.Companion.removeKey
import com.lagradost.cloudstream3.CloudStreamApp.Companion.setKeyClass
import com.lagradost.cloudstream3.mvvm.logError
import com.lagradost.cloudstream3.plugins.ExtensionRuntimeContextHolder
import com.lagradost.cloudstream3.utils.AppUtils.parseJson
import com.lagradost.cloudstream3.utils.AppUtils.toJson
import kotlin.reflect.KClass
import kotlin.reflect.KProperty

const val DOWNLOAD_HEADER_CACHE = "download_header_cache"
const val DOWNLOAD_HEADER_CACHE_BACKUP = "BACKUP_download_header_cache"
const val DOWNLOAD_EPISODE_CACHE = "download_episode_cache"
const val DOWNLOAD_EPISODE_CACHE_BACKUP = "BACKUP_download_episode_cache"
const val VIDEO_PLAYER_BRIGHTNESS = "video_player_alpha_key"
const val USER_SELECTED_HOMEPAGE_API = "home_api_used"
const val USER_PROVIDER_API = "user_custom_sites"
const val PREFERENCES_NAME = "rebuild_preference"

class PreferenceDelegate<T : Any>(
    val key: String,
    val default: T,
) {
    private val klass: KClass<out T> = default::class
    private var cache: T? = null

    operator fun getValue(self: Any?, property: KProperty<*>): T =
        cache ?: getKeyClass(key, klass.java)?.also { cache = it } ?: default

    operator fun setValue(self: Any?, property: KProperty<*>, t: T?) {
        cache = t
        if (t == null) removeKey(key) else setKeyClass(key, t)
    }
}

data class Editor(
    val editor: SharedPreferences.Editor,
) {
    fun <T> setKeyRaw(path: String, value: T) {
        @Suppress("UNCHECKED_CAST")
        if (isStringSet(value)) {
            editor.putStringSet(path, value as Set<String>)
        } else {
            when (value) {
                is Boolean -> editor.putBoolean(path, value)
                is Int -> editor.putInt(path, value)
                is String -> editor.putString(path, value)
                is Float -> editor.putFloat(path, value)
                is Long -> editor.putLong(path, value)
            }
        }
    }

    private fun isStringSet(value: Any?): Boolean =
        value is Set<*> && value.filterIsInstance<String>().size == value.size

    fun apply() {
        editor.apply()
    }
}

/**
 * Compatibility implementation matching official CloudStream `com.lagradost.cloudstream3.utils.DataStore`.
 *
 * SECURITY BOUNDARY:
 * Always resolves [SharedPreferences] through the active extension's [ExtensionContextWrapper]
 * so extensions get their own isolated `ext_<safeId>_rebuild_preference` store and can NEVER
 * read or mutate Aperture's private preferences, tokens, or account settings.
 */
object DataStore {
    val mapper = com.lagradost.cloudstream3.mapper

    private fun resolveIsolatedContext(context: Context): Context = when {
        context is ExtensionContextWrapper -> context
        else -> ExtensionRuntimeContextHolder.currentContext()
            ?: ExtensionContextWrapper(context, "default_cs3")
    }

    private fun getPreferences(context: Context): SharedPreferences =
        resolveIsolatedContext(context).getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun Context.getSharedPrefs(): SharedPreferences = getPreferences(this)

    fun Context.getDefaultSharedPrefs(): SharedPreferences =
        resolveIsolatedContext(this).getSharedPreferences("${PREFERENCES_NAME}_default", Context.MODE_PRIVATE)

    fun getFolderName(folder: String, path: String): String =
        "${folder.trimEnd('/')}/${path.trimStart('/')}"

    fun editor(context: Context, isEditingAppSettings: Boolean = false): Editor {
        val prefs = if (isEditingAppSettings) {
            context.getDefaultSharedPrefs()
        } else {
            context.getSharedPrefs()
        }
        return Editor(prefs.edit())
    }

    fun Context.getKeys(folder: String): List<String> {
        val fixedFolder = folder.trimEnd('/') + "/"
        return this.getSharedPrefs().all.keys.filter { it.startsWith(fixedFolder) }
    }

    fun Context.containsKey(folder: String, path: String): Boolean =
        containsKey(getFolderName(folder, path))

    fun Context.containsKey(path: String): Boolean =
        getSharedPrefs().contains(path)

    fun Context.removeKey(folder: String, path: String) {
        removeKey(getFolderName(folder, path))
    }

    fun Context.removeKey(path: String) {
        try {
            val prefs = getSharedPrefs()
            if (prefs.contains(path)) {
                prefs.edit().remove(path).apply()
            }
        } catch (e: Exception) {
            logError(e)
        }
    }

    fun Context.removeKeys(folder: String): Int {
        val keys = getKeys(folder)
        return try {
            val ed = getSharedPrefs().edit()
            keys.forEach { ed.remove(it) }
            ed.apply()
            keys.size
        } catch (e: Exception) {
            logError(e)
            0
        }
    }

    fun <T> Context.setKey(path: String, value: T) {
        try {
            getSharedPrefs().edit().putString(path, value?.toJson()).apply()
        } catch (e: Exception) {
            logError(e)
        }
    }

    fun <T : Any> Context.getKey(path: String, valueType: Class<T>): T? = try {
        val raw = getSharedPrefs().getString(path, null) ?: return null
        AppUtils.parseJsonClass(raw, valueType)
    } catch (_: Exception) {
        null
    }

    fun <T> Context.setKey(folder: String, path: String, value: T) {
        setKey(getFolderName(folder, path), value)
    }

    inline fun <reified T : Any> String.toKotlinObject(): T = parseJson(this)

    fun <T : Any> String.toKotlinObject(valueType: Class<T>): T =
        AppUtils.parseJsonClass(this, valueType)

    inline fun <reified T : Any> Context.getKey(path: String, defVal: T?): T? = try {
        val raw = getSharedPrefs().getString(path, null) ?: return defVal
        AppUtils.parseJsonClass(raw, T::class.java)
    } catch (_: Exception) {
        defVal
    }

    inline fun <reified T : Any> Context.getKey(path: String): T? =
        getKey(path, null)

    inline fun <reified T : Any> Context.getKey(folder: String, path: String): T? =
        getKey(getFolderName(folder, path), null)

    inline fun <reified T : Any> Context.getKey(folder: String, path: String, defVal: T?): T? =
        getKey(getFolderName(folder, path), defVal) ?: defVal
}
