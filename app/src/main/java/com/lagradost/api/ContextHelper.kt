package com.lagradost.api

import com.lagradost.cloudstream3.plugins.ExtensionRuntimeContextHolder

/**
 * Isolated compatibility facade for `com.lagradost.api.ContextHelper`.
 * Never exposes Aperture's real Activity/Application context to extensions.
 */
fun setContext(context: Any?) {
    // Intentionally ignored to preserve extension isolation.
}

fun getContext(): Any? = ExtensionRuntimeContextHolder.currentContext()
