package com.lagradost.cloudstream3

import android.app.Activity
import android.content.Context
import android.content.res.Resources
import android.util.DisplayMetrics
import androidx.annotation.StringRes
import com.lagradost.api.Log
import com.lagradost.cloudstream3.utils.Event
import com.lagradost.cloudstream3.utils.UiText

/**
 * Safe compatibility facade for `com.lagradost.cloudstream3.CommonActivity`.
 * Never exposes Aperture's real [Activity] reference to third-party extension bytecode.
 */
object CommonActivity {
    const val TAG = "CommonActivityCompat"

    var activity: Activity? = null
    val displayMetrics: DisplayMetrics get() = Resources.getSystem().displayMetrics
    val screenWidth: Int get() = displayMetrics.widthPixels
    val screenHeight: Int get() = displayMetrics.heightPixels
    val screenWidthWithOrientation: Int get() = screenWidth
    val screenHeightWithOrientation: Int get() = screenHeight
    var isPipDesired: Boolean = false
    var isInPIPMode: Boolean = false

    val onColorSelectedEvent = Event<Pair<Int, Int>>()
    val onDialogDismissedEvent = Event<Int>()

    fun setActivityInstance(newActivity: Activity?) {
        // Ignored intentionally to prevent leaking Aperture's Activity to extensions.
    }

    fun showToast(@StringRes message: Int, duration: Int? = null) {
        Log.i(TAG, "Extension toast suppressed (resId=$message)")
    }

    fun showToast(message: String?, duration: Int? = null) {
        if (!message.isNullOrBlank()) Log.i(TAG, "Extension toast: $message")
    }

    fun showToast(message: UiText?, duration: Int? = null) {
        if (message != null) Log.i(TAG, "Extension toast suppressed")
    }

    fun showToast(act: Activity?, text: UiText, duration: Int) {
        Log.i(TAG, "Extension toast suppressed")
    }

    fun showToast(act: Activity?, @StringRes message: Int, duration: Int? = null) {
        Log.i(TAG, "Extension toast suppressed (resId=$message)")
    }

    fun showToast(act: Activity?, message: String?, duration: Int? = null) {
        if (!message.isNullOrBlank()) Log.i(TAG, "Extension toast: $message")
    }

    fun setLocale(context: Context?, languageTag: String?) {
        // Ignored intentionally so extensions cannot alter Aperture's app locale.
    }
}
