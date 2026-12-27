package com.lagradost.cloudstream3.utils

import android.content.Context
import com.lagradost.cloudstream3.CloudStreamApp
import kotlin.reflect.KClass
import kotlin.reflect.KProperty

const val DOWNLOAD_HEADER_CACHE = "download_header_cache"
const val DOWNLOAD_EPISODE_CACHE = "download_episode_cache"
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
        cache ?: CloudStreamApp.getKeyClass(key, klass.java)?.also { cache = it } ?: default

    operator fun setValue(self: Any?, property: KProperty<*>, t: T?) {
        cache = t
        if (t == null) CloudStreamApp.removeKey(key) else CloudStreamApp.setKeyClass(key, t)
    }
}

/**
 * Isolated per-extension compatibility facade for CloudStream's `DataStore`.
 * Delegates strictly to [CloudStreamApp]'s per-extension sandboxed store.
 */
object DataStore {
    fun <T : Any> Context.getKey(path: String, valueType: Class<T>): T? =
        CloudStreamApp.getKeyClass(path, valueType)

    fun <T : Any> Context.setKey(path: String, value: T) =
        CloudStreamApp.setKeyClass(path, value)

    fun <T> Context.setKey(folder: String, path: String, value: T) =
        CloudStreamApp.setKey(folder, path, value)

    inline fun <reified T : Any> Context.getKey(path: String): T? =
        CloudStreamApp.getKeyClass(path, T::class.java)

    inline fun <reified T : Any> Context.getKey(path: String, defVal: T?): T? =
        CloudStreamApp.getKeyClass(path, T::class.java) ?: defVal

    inline fun <reified T : Any> Context.getKey(folder: String, path: String): T? =
        CloudStreamApp.getKeyClass("$folder/$path", T::class.java)

    inline fun <reified T : Any> Context.getKey(folder: String, path: String, defVal: T?): T? =
        CloudStreamApp.getKeyClass("$folder/$path", T::class.java) ?: defVal

    fun Context.getKeys(folder: String): List<String> =
        CloudStreamApp.getKeys(folder)

    fun Context.removeKey(path: String) =
        CloudStreamApp.removeKey(path)

    fun Context.removeKey(folder: String, path: String) =
        CloudStreamApp.removeKey(folder, path)

    fun Context.removeKeys(folder: String): Int =
        CloudStreamApp.removeKeys(folder)
}
