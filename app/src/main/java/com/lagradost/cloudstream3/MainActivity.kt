@file:JvmName("MainActivityKt")

package com.lagradost.cloudstream3

import com.lagradost.cloudstream3.plugins.ExtensionRuntimeContextHolder
import com.lagradost.nicehttp.Requests

/**
 * Provides the exact JVM facade `com.lagradost.cloudstream3.MainActivityKt.getApp()`
 * that compiled CloudStream `.cs3` plugins call for HTTP requests.
 *
 * Delegates every call to the currently executing extension's isolated
 * [com.aperture.app.data.extension.ExtensionNetworkClient] (SSRF-blocked,
 * tracker-blocked, cookie-isolated, zero Aperture credentials).
 */
val app: Requests = Requests().apply {
    attachNetworkClientProvider { ExtensionRuntimeContextHolder.currentNetworkClient() }
}
