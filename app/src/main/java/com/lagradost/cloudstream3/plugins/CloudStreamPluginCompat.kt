package com.lagradost.cloudstream3.plugins

import android.content.Context
import android.content.res.Resources
import com.aperture.app.data.extension.ExtensionNetworkClient
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.utils.ExtractorApi
import kotlinx.coroutines.ThreadContextElement
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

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
 * Propagates the currently executing extension's isolated [ExtensionNetworkClient]
 * and [PluginRegistrationSink] across both synchronous calls and coroutine suspensions.
 */
object ExtensionRuntimeContextHolder {
    private val currentNetworkTL = ThreadLocal<ExtensionNetworkClient?>()
    private val currentSinkTL = ThreadLocal<PluginRegistrationSink?>()

    fun currentNetworkClient(): ExtensionNetworkClient? = currentNetworkTL.get()
    fun currentSink(): PluginRegistrationSink? = currentSinkTL.get()

    fun <T> withLoadingSink(sink: PluginRegistrationSink, block: () -> T): T {
        val prev = currentSinkTL.get()
        currentSinkTL.set(sink)
        return try {
            block()
        } finally {
            currentSinkTL.set(prev)
        }
    }

    fun asCoroutineContext(
        networkClient: ExtensionNetworkClient,
        sink: PluginRegistrationSink,
    ): CoroutineContext = ExtensionThreadElement(networkClient, sink)

    private class ExtensionThreadElement(
        private val networkClient: ExtensionNetworkClient,
        private val sink: PluginRegistrationSink,
    ) : AbstractCoroutineContextElement(Key),
        ThreadContextElement<Pair<ExtensionNetworkClient?, PluginRegistrationSink?>> {

        companion object Key : CoroutineContext.Key<ExtensionThreadElement>

        override fun updateThreadContext(
            context: CoroutineContext,
        ): Pair<ExtensionNetworkClient?, PluginRegistrationSink?> {
            val prev = currentNetworkTL.get() to currentSinkTL.get()
            currentNetworkTL.set(networkClient)
            currentSinkTL.set(sink)
            return prev
        }

        override fun restoreThreadContext(
            context: CoroutineContext,
            oldState: Pair<ExtensionNetworkClient?, PluginRegistrationSink?>,
        ) {
            currentNetworkTL.set(oldState.first)
            currentSinkTL.set(oldState.second)
        }
    }
}

abstract class BasePlugin {
    var resources: Resources? = null
    var openSettings: ((context: Context) -> Unit)? = null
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
        ExtensionRuntimeContextHolder.currentSink()?.mainApis?.add(element)
    }

    fun registerExtractorAPI(element: ExtractorApi) {
        ExtensionRuntimeContextHolder.currentSink()?.extractorApis?.add(element)
    }
}

/**
 * Legacy CloudStream alias extending [BasePlugin] for older `.cs3` plugins.
 */
abstract class Plugin : BasePlugin()
