package com.lagradost.cloudstream3.utils

import io.ktor.http.decodeURLQueryComponent
import io.ktor.http.encodeURLParameter

object StringUtils {
    fun String.decodeUrl(): String =
        runCatching { this.decodeURLQueryComponent() }.getOrDefault(this)

    fun String.encodeUrl(): String =
        runCatching { this.encodeURLParameter() }.getOrDefault(this)

    fun String.encodeUri(): String = encodeUrl()

    fun String.decodeUri(): String = decodeUrl()
}
