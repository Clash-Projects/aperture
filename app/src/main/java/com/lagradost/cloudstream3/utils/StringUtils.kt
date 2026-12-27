package com.lagradost.cloudstream3.utils

import java.net.URLDecoder
import java.net.URLEncoder

object StringUtils {
    fun String.decodeUrl(): String =
        runCatching { URLDecoder.decode(this, Charsets.UTF_8.name()) }.getOrDefault(this)

    fun String.encodeUrl(): String =
        runCatching { URLEncoder.encode(this, Charsets.UTF_8.name()) }.getOrDefault(this)

    fun String.encodeUri(): String = encodeUrl()

    fun String.decodeUri(): String = decodeUrl()
}
