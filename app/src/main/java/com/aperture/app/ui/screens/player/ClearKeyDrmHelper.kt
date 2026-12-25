package com.aperture.app.ui.screens.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.LocalMediaDrmCallback
import androidx.media3.exoplayer.source.BehindLiveWindowException
import java.util.Base64

/**
 * Helper utilities for W3C ClearKey DRM construction, live error classification,
 * and redaction of sensitive headers/keys in logs.
 */
object ClearKeyDrmHelper {

    private val HEX_32_REGEX = Regex("^[0-9a-fA-F]{32}$")
    private val COOKIE_HEADER_REGEX = Regex("""(?i)(cookie\s*[:=]\s*)[^\r\n]+""")
    private val HDNEA_TOKEN_REGEX = Regex("""(?i)(__hdnea__=)[^&\s;"']+""")
    private val CLEARKEY_FIELD_REGEX = Regex("""(?i)("?(?:clearKeys?|kid|k)"?\s*[:=]\s*["']?)[0-9a-fA-F]{32}""")
    private val CLEARKEY_PAIR_REGEX = Regex("""(?i)([0-9a-f]{32})("\s*:\s*")([0-9a-f]{32})""")

    fun isValidHex32(raw: String): Boolean = HEX_32_REGEX.matches(raw.trim())

    fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        require(isValidHex32(clean)) { "Expected 32-character hex ClearKey value" }
        val result = ByteArray(16)
        for (i in 0 until 16) {
            val high = Character.digit(clean[i * 2], 16)
            val low = Character.digit(clean[i * 2 + 1], 16)
            result[i] = ((high shl 4) or low).toByte()
        }
        return result
    }

    fun sanitizeClearKeys(raw: Map<String, String>?): Map<String, String> {
        if (raw.isNullOrEmpty()) return emptyMap()
        val valid = LinkedHashMap<String, String>()
        for ((rawKid, rawKey) in raw) {
            val kid = rawKid.trim().lowercase()
            val key = rawKey.trim().lowercase()
            if (isValidHex32(kid) && isValidHex32(key)) {
                valid[kid] = key
            }
        }
        return valid
    }

    fun buildClearKeyJwkJson(clearKeys: Map<String, String>): String? {
        val valid = sanitizeClearKeys(clearKeys)
        if (valid.isEmpty()) return null
        val encoder = Base64.getUrlEncoder().withoutPadding()
        val keysJson = valid.entries.joinToString(",") { (kidHex, keyHex) ->
            val kidB64 = encoder.encodeToString(hexToBytes(kidHex))
            val keyB64 = encoder.encodeToString(hexToBytes(keyHex))
            """{"kty":"oct","kid":"$kidB64","k":"$keyB64"}"""
        }
        return """{"keys":[$keysJson],"type":"temporary"}"""
    }

    @OptIn(UnstableApi::class)
    fun buildClearKeyDrmSessionManager(clearKeys: Map<String, String>): DefaultDrmSessionManager? {
        val jwkJson = buildClearKeyJwkJson(clearKeys) ?: return null
        val callback = LocalMediaDrmCallback(jwkJson.toByteArray(Charsets.UTF_8))
        return DefaultDrmSessionManager.Builder()
            .setUuidAndExoMediaDrmProvider(C.CLEARKEY_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
            .setMultiSession(true)
            .build(callback)
    }

    @OptIn(UnstableApi::class)
    fun isBehindLiveWindow(error: Throwable?): Boolean {
        var cause = error
        var depth = 0
        while (cause != null && depth < 12) {
            if (cause is BehindLiveWindowException) return true
            cause = cause.cause
            depth++
        }
        return false
    }

    @OptIn(UnstableApi::class)
    fun findHttpStatusCode(error: Throwable?): Int? {
        var cause = error
        var depth = 0
        while (cause != null && depth < 12) {
            if (cause is HttpDataSource.InvalidResponseCodeException) {
                return cause.responseCode
            }
            cause = cause.cause
            depth++
        }
        return null
    }

    @OptIn(UnstableApi::class)
    fun formatFriendlyPlaybackError(error: Throwable, isLive: Boolean): String {
        return formatFriendlyHttpError(
            statusCode = findHttpStatusCode(error),
            fallbackMessage = error.localizedMessage,
            isLive = isLive,
        )
    }

    internal fun formatFriendlyHttpError(
        statusCode: Int?,
        fallbackMessage: String?,
        isLive: Boolean,
    ): String {
        val switchHint = if (isLive) "Try another channel or server." else "Try another source or server."
        return when (statusCode) {
            401 -> "Stream authentication expired (HTTP 401). Reload the stream or $switchHint"
            403 -> "Stream blocked or expired (HTTP 403). $switchHint"
            404 -> "Stream not found or offline (HTTP 404). $switchHint"
            429 -> "Too many requests to the stream server (HTTP 429). Please wait or $switchHint"
            451 -> "This stream is geo-restricted in your region (HTTP 451). $switchHint"
            in 500..599 -> "Stream server error (HTTP $statusCode). $switchHint"
            else -> {
                val base = fallbackMessage?.takeIf { it.isNotBlank() } ?: "Playback failed."
                val redacted = redactSensitiveInfo(base)
                if (isLive) "$redacted $switchHint" else redacted
            }
        }
    }

    fun redactSensitiveInfo(input: String): String {
        if (input.isBlank()) return input
        return input
            .replace(COOKIE_HEADER_REGEX, "$1[REDACTED]")
            .replace(HDNEA_TOKEN_REGEX, "$1[REDACTED]")
            .replace(CLEARKEY_FIELD_REGEX, "$1[REDACTED]")
            .replace(CLEARKEY_PAIR_REGEX, "$1$2[REDACTED]")
    }
}
