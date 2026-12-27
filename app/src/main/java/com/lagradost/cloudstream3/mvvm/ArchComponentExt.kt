package com.lagradost.cloudstream3.mvvm

import com.lagradost.api.Log
import com.lagradost.cloudstream3.ErrorLoadingException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

const val DEBUG_EXCEPTION = "THIS IS A DEBUG EXCEPTION!"
const val DEBUG_PRINT = "DEBUG PRINT"

class DebugException(message: String) : Exception("$DEBUG_EXCEPTION\n$message")

inline fun debugException(message: () -> String) {
    // No-op in production extension host
}

inline fun debugPrint(tag: String = DEBUG_PRINT, message: () -> String) {
    // No-op in production extension host
}

inline fun debugWarning(message: () -> String) {
    // No-op in production extension host
}

inline fun debugAssert(assert: () -> Boolean, message: () -> String) {
    // No-op in production extension host
}

inline fun debugWarning(assert: () -> Boolean, message: () -> String) {
    // No-op in production extension host
}

sealed class Resource<out T> {
    data class Success<out T>(val value: T) : Resource<T>()
    data class Failure(
        val isNetworkError: Boolean,
        val errorString: String,
    ) : Resource<Nothing>()

    data class Loading(val url: String? = null) : Resource<Nothing>()

    companion object {
        fun <T> fromResult(result: Result<T>): Resource<T> {
            val value = result.getOrNull()
            return if (value != null) {
                Success(value)
            } else {
                throwAbleToResource(result.exceptionOrNull() ?: Exception("Unknown extension error"))
            }
        }
    }
}

fun logError(throwable: Throwable) {
    Log.w("ApiError", "safeApiCall: ${throwable.javaClass.simpleName}: ${throwable.message.orEmpty()}")
}

fun <T> normalSafeApiCall(apiCall: () -> T): T? = safe(apiCall)

fun <T> safe(apiCall: () -> T): T? = try {
    apiCall.invoke()
} catch (throwable: Throwable) {
    if (throwable is CancellationException) throw throwable
    logError(throwable)
    null
}

suspend fun <T> safeAsync(apiCall: suspend () -> T): T? = try {
    apiCall.invoke()
} catch (throwable: Throwable) {
    if (throwable is CancellationException) throw throwable
    logError(throwable)
    null
}

suspend fun <T> suspendSafeApiCall(apiCall: suspend () -> T): T? = safeAsync(apiCall)

fun Throwable.getAllMessages(): String =
    (this.message ?: "") + (this.cause?.getAllMessages()?.let { "\n$it" } ?: "")

fun Throwable.getStackTracePretty(showMessage: Boolean = true): String {
    val prefix = if (showMessage) this.message?.let { "$it\n" } ?: "" else ""
    return prefix + this.stackTraceToString()
        .lines()
        .mapNotNull { line ->
            val trimmed = line.trim()
            if (!trimmed.startsWith("at ")) return@mapNotNull null
            Regex("""\(([^)]+)\)$""").find(trimmed)?.groupValues?.get(1)?.replace(":", " ")
        }
        .joinToString("\n")
}

fun <T> safeFail(throwable: Throwable): Resource<T> =
    Resource.Failure(false, throwable.getStackTracePretty())

fun CoroutineScope.launchSafe(
    context: CoroutineContext = EmptyCoroutineContext,
    start: CoroutineStart = CoroutineStart.DEFAULT,
    block: suspend CoroutineScope.() -> Unit,
): Job = this.launch(context, start) {
    try {
        block()
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        logError(throwable)
    }
}

fun <T> throwAbleToResource(throwable: Throwable): Resource<T> = when (throwable) {
    is NullPointerException -> {
        val traceLine = throwable.stackTraceToString()
            .lines()
            .firstOrNull { it.contains("provider.kt", ignoreCase = true) }
            ?.let { Regex("""\(([^)]+)\)$""").find(it)?.groupValues?.get(1) }
        if (traceLine != null) {
            Resource.Failure(
                false,
                "NullPointerException at $traceLine\nSite might have updated or added Cloudflare/DDOS protection",
            )
        } else {
            safeFail(throwable)
        }
    }
    is ErrorLoadingException -> Resource.Failure(
        true,
        throwable.message ?: "Error loading, try again later.",
    )
    is NotImplementedError -> Resource.Failure(false, "This operation is not implemented.")
    is CancellationException -> throwable.cause?.let { throwAbleToResource(it) } ?: safeFail(throwable)
    else -> Resource.Failure(false, throwable.message ?: throwable.javaClass.simpleName)
}

suspend fun <T> safeApiCall(apiCall: suspend () -> T): Resource<T> =
    withContext(Dispatchers.IO) {
        try {
            Resource.Success(apiCall.invoke())
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            logError(throwable)
            throwAbleToResource(throwable)
        }
    }
