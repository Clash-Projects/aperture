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
        block: () -> T,
    ): T {
        val prevSink = currentSinkTL.get()
        val prevCtx = currentContextTL.get()
        currentSinkTL.set(sink)
        if (context != null) currentContextTL.set(context)
        return try {
            block()
        } finally {
            currentSinkTL.set(prevSink)
            currentContextTL.set(prevCtx)
        }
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
