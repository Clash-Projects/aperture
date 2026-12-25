package com.aperture.app.ui.components

import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val tintCache = LruCache<String, Int>(256)

/** Main color of an artwork, dark enough to sit behind white text. Keeps the last color while a new one loads. */
@Composable
fun rememberArtworkTint(url: String): Color {
    val context = LocalContext.current
    val tint by produceState(tintCache.get(url)?.let { Color(it) } ?: Color.Unspecified, url) {
        val cached = tintCache.get(url)
        if (cached != null || url.isBlank()) {
            value = cached?.let { Color(it) } ?: Color.Unspecified
            return@produceState
        }
        val request = ImageRequest.Builder(context)
            .data(url)
            .size(40)
            .allowHardware(false)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .build()
        val bitmap = (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap ?: return@produceState
        val argb = withContext(Dispatchers.Default) {
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            ambientColor(pixels)
        }
        tintCache.put(url, argb)
        value = Color(argb)
    }
    return tint
}

private const val HUE_BUCKETS = 12
private const val TINT_PEAK = 112.0

/** Averages the strongest hue group (not the whole image, which turns to mud) and fixes its brightness. */
internal fun ambientColor(pixels: IntArray): Int {
    val sums = Array(HUE_BUCKETS) { DoubleArray(4) }
    for (pixel in pixels) {
        val r = pixel shr 16 and 0xFF
        val g = pixel shr 8 and 0xFF
        val b = pixel and 0xFF
        val max = maxOf(r, g, b)
        val spread = max - minOf(r, g, b)
        val hue = when {
            spread == 0 -> 0.0
            max == r -> ((g - b).toDouble() / spread + 6) % 6
            max == g -> (b - r).toDouble() / spread + 2
            else -> (r - g).toDouble() / spread + 4
        }
        val saturation = if (max == 0) 0.0 else spread.toDouble() / max
        val weight = 0.01 + saturation * saturation * max / 255.0
        val bucket = sums[(hue / 6 * HUE_BUCKETS).toInt().coerceIn(0, HUE_BUCKETS - 1)]
        bucket[0] += r * weight
        bucket[1] += g * weight
        bucket[2] += b * weight
        bucket[3] += weight
    }
    val strongest = sums.maxBy { it[3] }
    val peak = maxOf(strongest[0], strongest[1], strongest[2])
    if (peak <= 0.0) return 0xFF1A1A1E.toInt()
    fun channel(index: Int) = (strongest[index] / peak * TINT_PEAK).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (channel(0) shl 16) or (channel(1) shl 8) or channel(2)
}
