package com.lagradost.cloudstream3.utils

import android.content.Context
import androidx.annotation.StringRes
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Minimal thread-safe compatibility implementation of `com.lagradost.cloudstream3.utils.Event`.
 */
class Event<T> {
    private val observers = CopyOnWriteArraySet<(T) -> Unit>()

    operator fun plusAssign(observer: (T) -> Unit) {
        observers.add(observer)
    }

    operator fun minusAssign(observer: (T) -> Unit) {
        observers.remove(observer)
    }

    operator fun invoke(value: T) {
        observers.forEach { obs ->
            runCatching { obs(value) }
        }
    }
}

sealed class UiText {
    data class DynamicString(val value: String) : UiText()
    class StringResource(@StringRes val resId: Int, vararg val args: Any) : UiText()

    fun asString(context: Context?): String = when (this) {
        is DynamicString -> value
        is StringResource -> context?.let { runCatching { it.getString(resId, *args) }.getOrNull() } ?: ""
    }
}

fun txt(value: String): UiText = UiText.DynamicString(value)
fun txt(@StringRes value: Int, vararg args: Any): UiText = UiText.StringResource(value, *args)
