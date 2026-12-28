package com.lagradost.cloudstream3.utils

import com.lagradost.cloudstream3.ErrorLoadingException
import com.lagradost.cloudstream3.app
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.pow

object M3u8Helper2 {
    private val ENCRYPTION_URL_IV_REGEX =
        Regex("#EXT-X-KEY:METHOD=([^,]+),URI=\"([^\"]+)\"(?:,IV=(.*))?")
    private val TS_EXTENSION_REGEX =
        Regex("""#EXTINF:(([0-9]*[.])?[0-9]+|).*\n(.+?\n)""")

    private fun toBytes16Big(n: Int): ByteArray = ByteArray(16) {
        val fixed = n / 256.0.pow(15 - it)
        (maxOf(0, fixed.toInt()) % 256).toByte()
    }

    private fun defaultIv(index: Int): ByteArray = toBytes16Big(index + 1)

    fun getDecrypted(
        secretKey: ByteArray,
        data: ByteArray,
        iv: ByteArray = byteArrayOf(),
        index: Int,
    ): ByteArray {
        val ivKey = if (iv.isEmpty()) defaultIv(index) else iv
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(secretKey, "AES"), IvParameterSpec(ivKey))
        return cipher.doFinal(data)
    }

    private fun resolveRelative(playlistUrl: String, entryUrl: String): String {
        val clean = entryUrl.trim()
        return when {
            clean.startsWith("http://", true) || clean.startsWith("https://", true) -> clean
            clean.startsWith("//") -> "https:$clean"
            clean.startsWith("/") -> {
                val scheme = playlistUrl.substringBefore("://", "https")
                val host = playlistUrl.substringAfter("://").substringBefore('/')
                "$scheme://$host$clean"
            }
            else -> playlistUrl.substringBeforeLast('/') + "/" + clean
        }
    }

    suspend fun generateM3u8(
        source: String,
        streamUrl: String,
        referer: String,
        quality: Int? = null,
        headers: Map<String, String> = mapOf(),
        name: String = source,
    ): List<ExtractorLink> {
        val mergedHeaders = headers.toMutableMap()
        if (referer.isNotBlank() && mergedHeaders.keys.none { it.equals("Referer", true) }) {
            mergedHeaders["Referer"] = referer
        }
        val streams = m3u8Generation(
            M3u8Helper.M3u8Stream(streamUrl = streamUrl, quality = quality, headers = mergedHeaders),
            returnThis = true,
        )
        return streams.map { stream ->
            val res = stream.quality ?: quality ?: Qualities.Unknown.value
            val displayName = if (streams.size > 1 && stream.quality != null) "$name ${stream.quality}p" else name
            ExtractorLink(
                source = source,
                name = displayName,
                url = stream.streamUrl,
                referer = referer,
                quality = res,
                type = ExtractorLinkType.M3U8,
                headers = stream.headers,
            )
        }
    }

    suspend fun m3u8Generation(
        m3u8: M3u8Helper.M3u8Stream,
        returnThis: Boolean = true,
    ): List<M3u8Helper.M3u8Stream> {
        val text = runCatching {
            app.get(m3u8.streamUrl, headers = m3u8.headers, verify = false).text
        }.getOrNull().orEmpty()
        val results = mutableListOf<M3u8Helper.M3u8Stream>()
        if (text.contains("#EXT-X-STREAM-INF")) {
            val lines = text.lines()
            var i = 0
            while (i < lines.size) {
                val line = lines[i].trim()
                if (line.startsWith("#EXT-X-STREAM-INF")) {
                    val res = Regex("""RESOLUTION=\d+x(\d+)""").find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()
                        ?: m3u8.quality
                    val nextLine = lines.getOrNull(i + 1)?.trim().orEmpty()
                    if (nextLine.isNotBlank() && !nextLine.startsWith("#")) {
                        results.add(
                            M3u8Helper.M3u8Stream(
                                streamUrl = resolveRelative(m3u8.streamUrl, nextLine),
                                quality = res,
                                headers = m3u8.headers,
                            ),
                        )
                    }
                    i += 2
                } else {
                    i++
                }
            }
        }
        if (results.isEmpty() && returnThis) {
            results.add(m3u8)
        } else if (results.isNotEmpty() && returnThis && results.none { it.streamUrl == m3u8.streamUrl }) {
            results.add(m3u8)
        }
        return results
    }

    data class TsLink(
        val url: String,
        val time: Double?,
    )

    data class LazyHlsDownloadData(
        private val encryptionData: ByteArray,
        private val encryptionIv: ByteArray,
        val isEncrypted: Boolean,
        val allTsLinks: List<TsLink>,
        val relativeUrl: String,
        val headers: Map<String, String>,
    ) {
        val size: Int get() = allTsLinks.size

        suspend fun resolveLinkWhileSafe(
            index: Int,
            tries: Int = 3,
            failDelay: Long = 3000,
            condition: () -> Boolean,
        ): ByteArray? {
            repeat(tries) {
                if (!condition()) return null
                try {
                    val out = resolveLink(index)
                    return if (condition()) out else null
                } catch (_: IllegalArgumentException) {
                    return null
                } catch (_: CancellationException) {
                    return null
                } catch (_: Throwable) {
                    delay(failDelay)
                }
            }
            return null
        }

        suspend fun resolveLinkSafe(
            index: Int,
            tries: Int = 3,
            failDelay: Long = 3000,
        ): ByteArray? {
            repeat(tries) {
                try {
                    return resolveLink(index)
                } catch (_: IllegalArgumentException) {
                    return null
                } catch (_: CancellationException) {
                    return null
                } catch (_: Throwable) {
                    delay(failDelay)
                }
            }
            return null
        }

        suspend fun resolveLink(index: Int): ByteArray {
            if (index < 0 || index >= size) throw IllegalArgumentException("index out of bounds")
            val ts = allTsLinks[index]
            val resp = app.get(ts.url, headers = headers, verify = false)
            val tsData = resp.body.bytes()
            if (tsData.isEmpty()) throw ErrorLoadingException("no data")
            if (tsData.size < 128 && tsData.all { it >= 0 }) throw ErrorLoadingException("ASCII found instead of data")
            return if (isEncrypted) getDecrypted(encryptionData, tsData, encryptionIv, index) else tsData
        }
    }

    suspend fun hslLazy(
        playlistStream: M3u8Helper.M3u8Stream,
        selectBest: Boolean = true,
        requireAudio: Boolean,
        depth: Int = 3,
    ): LazyHlsDownloadData {
        if (depth < 0) throw IllegalArgumentException("HLS playlist nesting depth exceeded")
        val text = app.get(playlistStream.streamUrl, headers = playlistStream.headers, verify = false).text
        if (text.contains("#EXT-X-STREAM-INF")) {
            val variants = m3u8Generation(playlistStream, returnThis = false)
            if (variants.isNotEmpty()) {
                val chosen = if (selectBest) variants.maxBy { it.quality ?: 0 } else variants.minBy { it.quality ?: Int.MAX_VALUE }
                return hslLazy(chosen, selectBest, requireAudio, depth - 1)
            }
        }
        var encIv = byteArrayOf()
        var encData = byteArrayOf()
        val match = ENCRYPTION_URL_IV_REGEX.find(text)?.groupValues
        val encrypted = !match.isNullOrEmpty()
        if (encrypted) {
            val keyUrl = resolveRelative(playlistStream.streamUrl, match!![2])
            encIv = match[3].encodeToByteArray()
            encData = app.get(keyUrl, headers = playlistStream.headers, verify = false).body.bytes()
        }
        val tsLinks = TS_EXTENSION_REGEX.findAll("$text\n").map { ts ->
            TsLink(
                url = resolveRelative(playlistStream.streamUrl, ts.groupValues[3].trim()),
                time = ts.groupValues[1].toDoubleOrNull(),
            )
        }.toList()
        if (tsLinks.isEmpty()) throw IllegalStateException("M3u8 must contain TS files")
        return LazyHlsDownloadData(
            encryptionData = encData,
            encryptionIv = encIv,
            isEncrypted = encrypted,
            allTsLinks = tsLinks,
            relativeUrl = playlistStream.streamUrl.substringBeforeLast('/'),
            headers = playlistStream.headers,
        )
    }
}
