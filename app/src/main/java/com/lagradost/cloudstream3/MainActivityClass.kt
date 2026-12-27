package com.lagradost.cloudstream3

import android.app.Activity
import com.lagradost.cloudstream3.utils.Event

/**
 * Safe compatibility stub for `com.lagradost.cloudstream3.MainActivity` class
 * (distinct from `MainActivityKt.getApp()` in `MainActivity.kt`).
 * Never exposes Aperture's real Activity to extensions.
 */
open class MainActivity : Activity() {
    companion object {
        val afterPluginsLoadedEvent = Event<Boolean>()
        val reloadHomeEvent = Event<Boolean>()
        val afterRepositoryLoadedEvent = Event<Boolean>()
    }
}
