package com.lagradost.cloudstream3

import com.lagradost.cloudstream3.plugins.ExtensionRuntimeContextHolder
import com.lagradost.cloudstream3.utils.Coroutines.atomicListOf

/**
 * Compatibility facade for `com.lagradost.cloudstream3.APIHolder`.
 * Only exposes providers registered by the currently executing extension.
 */
object APIHolder {
    val unixTimeMS: Long
        get() = System.currentTimeMillis()

    val unixTime: Long
        get() = unixTimeMS / 1000L

    val allProviders: MutableList<MainAPI> = atomicListOf()
    val apis: MutableList<MainAPI> = atomicListOf()

    fun initAll() {}

    fun capitalize(str: String): String = capitalizeString(str)

    fun addPluginMapping(plugin: MainAPI) {
        if (allProviders.none { it === plugin || (it.name == plugin.name && it.mainUrl == plugin.mainUrl) }) {
            allProviders.add(plugin)
        }
        if (apis.none { it === plugin || (it.name == plugin.name && it.mainUrl == plugin.mainUrl) }) {
            apis.add(plugin)
        }
    }

    fun removePluginMapping(plugin: MainAPI) {
        apis.removeAll { it === plugin || (it.sourcePlugin != null && it.sourcePlugin == plugin.sourcePlugin && it.name == plugin.name) }
        allProviders.removeAll { it === plugin || (it.sourcePlugin != null && it.sourcePlugin == plugin.sourcePlugin && it.name == plugin.name) }
    }

    fun getApiFromNameNull(apiName: String?): MainAPI? {
        if (apiName.isNullOrBlank()) return null
        val scoped = ExtensionRuntimeContextHolder.currentSink()?.mainApis.orEmpty()
        return scoped.firstOrNull { it.name.equals(apiName, ignoreCase = true) }
            ?: allProviders.firstOrNull { it.name.equals(apiName, ignoreCase = true) }
    }

    fun getApiFromUrlNull(url: String?): MainAPI? {
        if (url.isNullOrBlank()) return null
        val scoped = ExtensionRuntimeContextHolder.currentSink()?.mainApis.orEmpty()
        return scoped.firstOrNull { it.mainUrl.isNotBlank() && url.startsWith(it.mainUrl, ignoreCase = true) }
            ?: allProviders.firstOrNull { it.mainUrl.isNotBlank() && url.startsWith(it.mainUrl, ignoreCase = true) }
    }

    suspend fun getCaptchaToken(url: String, key: String, referer: String? = null): String? = null

    suspend fun getTracker(
        titles: List<String>?,
        types: Set<TrackerType>?,
        year: Int?,
        forceReload: Boolean = false,
    ): Tracker? = null

    suspend fun getTracker(
        names: List<String>?,
        year: Int?,
        forceReload: Boolean = false,
    ): Tracker? = null
}

enum class TrackerType {
    Movie,
    TV,
    TV_SHORT,
    OVA,
    ONA,
    SPECIAL,
    MUSIC,
}

data class Tracker(
    val malId: Int? = null,
    val kitsuId: String? = null,
    val aniId: String? = null,
    val image: String? = null,
    val cover: String? = null,
    val name: String? = null,
)
