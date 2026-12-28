package com.lagradost.cloudstream3.plugins

import android.content.Context
import android.content.res.Resources
import com.aperture.app.data.extension.ExtensionNetworkClient
import com.fasterxml.jackson.annotation.JsonProperty
import com.lagradost.api.Log
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.utils.ExtractorApi
import com.lagradost.cloudstream3.utils.extractorApis
import kotlinx.coroutines.ThreadContextElement
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

const val PLUGIN_TAG = "PluginInstance"

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class CloudstreamPlugin

/**
 * Per-extension registration sink so loaded [MainAPI] and [ExtractorApi] instances
 * are strictly tracked per extension ID and cleanly dropped on unload/remove.
 */
class PluginRegistrationSink(val extensionId: String) {
    val mainApis = CopyOnWriteArrayList<MainAPI>()
    val extractorApis = CopyOnWriteArrayList<ExtractorApi>()

    fun clear() {
        mainApis.clear()
        extractorApis.clear()
    }
}

/**
 * Propagates the currently executing extension's isolated [ExtensionNetworkClient],
 * [PluginRegistrationSink], and sandboxed [Context] across synchronous calls and
 * coroutine suspensions so extensions never touch Aperture's real context or credentials.
 */
object ExtensionRuntimeContextHolder {
    private val currentNetworkTL = ThreadLocal<ExtensionNetworkClient?>()
    private val currentSinkTL = ThreadLocal<PluginRegistrationSink?>()
    private val currentContextTL = ThreadLocal<Context?>()

    fun currentNetworkClient(): ExtensionNetworkClient? = currentNetworkTL.get()
    fun currentSink(): PluginRegistrationSink? = currentSinkTL.get()
    fun currentContext(): Context? = currentContextTL.get()
    fun currentExtensionId(): String? = currentSinkTL.get()?.extensionId

    fun <T> withLoadingSink(
        sink: PluginRegistrationSink,
        context: Context? = null,
        networkClient: ExtensionNetworkClient? = null,
        block: () -> T,
    ): T {
        val prevSink = currentSinkTL.get()
        val prevCtx = currentContextTL.get()
        val prevNet = currentNetworkTL.get()
        currentSinkTL.set(sink)
        if (context != null) currentContextTL.set(context)
        if (networkClient != null) currentNetworkTL.set(networkClient)
        return try {
            block()
        } finally {
            currentSinkTL.set(prevSink)
            currentContextTL.set(prevCtx)
            currentNetworkTL.set(prevNet)
        }
    }

    fun captureCurrentCoroutineContext(): CoroutineContext {
        val net = currentNetworkTL.get() ?: return kotlin.coroutines.EmptyCoroutineContext
        val sink = currentSinkTL.get() ?: return kotlin.coroutines.EmptyCoroutineContext
        return ExtensionThreadElement(net, sink, currentContextTL.get())
    }

    fun asCoroutineContext(
        networkClient: ExtensionNetworkClient,
        sink: PluginRegistrationSink,
        context: Context? = null,
    ): CoroutineContext = ExtensionThreadElement(networkClient, sink, context)

    private class ExtensionThreadElement(
        private val networkClient: ExtensionNetworkClient,
        private val sink: PluginRegistrationSink,
        private val extContext: Context?,
    ) : AbstractCoroutineContextElement(Key),
        ThreadContextElement<Triple<ExtensionNetworkClient?, PluginRegistrationSink?, Context?>> {

        companion object Key : CoroutineContext.Key<ExtensionThreadElement>

        override fun updateThreadContext(
            context: CoroutineContext,
        ): Triple<ExtensionNetworkClient?, PluginRegistrationSink?, Context?> {
            val prev = Triple(currentNetworkTL.get(), currentSinkTL.get(), currentContextTL.get())
            currentNetworkTL.set(networkClient)
            currentSinkTL.set(sink)
            currentContextTL.set(extContext)
            return prev
        }

        override fun restoreThreadContext(
            context: CoroutineContext,
            oldState: Triple<ExtensionNetworkClient?, PluginRegistrationSink?, Context?>,
        ) {
            currentNetworkTL.set(oldState.first)
            currentSinkTL.set(oldState.second)
            currentContextTL.set(oldState.third)
        }
    }
}

/**
 * Compatibility mirror of official CloudStream's `PluginManager` registry,
 * populated as Aperture loads/unloads verified `.cs3` extensions.
 */
object PluginManager {
    const val TAG = "PluginManager"

    @Volatile
    var currentlyLoading: String? = null

    val plugins: MutableMap<String, BasePlugin> = ConcurrentHashMap()
    val urlPlugins: MutableMap<String, BasePlugin> = ConcurrentHashMap()

    @Volatile
    var loadedLocalPlugins: Boolean = true

    @Volatile
    var loadedOnlinePlugins: Boolean = true

    fun isSafeMode(): Boolean = false

    fun getPluginsOnline(): Array<PluginData> = emptyArray()

    fun getPluginsLocal(): Array<PluginData> = emptyArray()

    internal fun registerLoaded(filePath: String, sourceUrl: String?, plugin: BasePlugin) {
        plugins[filePath] = plugin
        urlPlugins[sourceUrl?.takeIf { it.isNotBlank() } ?: filePath] = plugin
    }

    internal fun unregisterLoaded(filePath: String, plugin: BasePlugin) {
        plugins.remove(filePath)
        urlPlugins.entries.removeIf { it.value === plugin }
        val key = plugin.filename ?: filePath
        APIHolder.allProviders.removeAll { it.sourcePlugin == key }
        APIHolder.apis.removeAll { it.sourcePlugin == key }
        extractorApis.removeAll { it.sourcePlugin == key }
    }
}

@Serializable
data class PluginData(
    @JsonProperty("internalName") @SerialName("internalName") val internalName: String = "",
    @JsonProperty("url") @SerialName("url") val url: String? = null,
    @JsonProperty("isOnline") @SerialName("isOnline") val isOnline: Boolean = true,
    @JsonProperty("filePath") @SerialName("filePath") val filePath: String = "",
    @JsonProperty("version") @SerialName("version") val version: Int = 1,
)

abstract class BasePlugin {
    @Suppress("unused")
    var __filename: String?
        get() = filename
        set(value) {
            filename = value
        }

    var filename: String? = null

    open fun load() {}
    open fun load(context: Context) {
        load()
    }

    open fun beforeUnload() {}
    open fun beforeUnload(context: Context) {
        beforeUnload()
    }

    fun registerMainAPI(element: MainAPI) {
        Log.i(PLUGIN_TAG, "Adding ${element.name} (${element.mainUrl}) MainAPI")
        element.sourcePlugin = this.filename
        runCatching { element.init() }
        ExtensionRuntimeContextHolder.currentSink()?.mainApis?.add(element)
        APIHolder.allProviders.add(element)
        APIHolder.addPluginMapping(element)
    }

    fun registerExtractorAPI(element: ExtractorApi) {
        Log.i(PLUGIN_TAG, "Adding ${element.name} (${element.mainUrl}) ExtractorApi")
        element.sourcePlugin = this.filename
        ExtensionRuntimeContextHolder.currentSink()?.extractorApis?.add(element)
        extractorApis.add(element)
    }

    @Serializable
    class Manifest {
        @JsonProperty("name") @SerialName("name")
        var name: String? = null

        @JsonProperty("pluginClassName") @SerialName("pluginClassName")
        var pluginClassName: String? = null

        @JsonProperty("requiresResources") @SerialName("requiresResources")
        var requiresResources: Boolean = false

        @JsonProperty("version") @SerialName("version")
        var version: Int? = null
    }
}

/**
 * Legacy CloudStream alias extending [BasePlugin] for `.cs3` plugins.
 */
abstract class Plugin : BasePlugin() {
    var resources: Resources? = null
    var openSettings: ((context: Context) -> Unit)? = null

    fun registerVideoClickAction(element: Any) {
        Log.i(PLUGIN_TAG, "VideoClickAction ignored in headless extension runtime")
    }
}
