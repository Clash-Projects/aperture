package com.aperture.app.ui.components

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal const val DEFAULT_ENTRANCE_STAGGER_MS = 35
internal const val DEFAULT_ENTRANCE_MAX_STAGGER_ITEMS = 6
internal const val MOBILE_ENTRANCE_ALPHA_DURATION_MS = 280
internal const val TV_ENTRANCE_ALPHA_DURATION_MS = 190
internal const val MOBILE_ENTRANCE_INITIAL_SCALE = 0.96f

internal val MobileEntranceSpring: SpringSpec<Float> = spring(
    dampingRatio = 0.86f,
    stiffness = 360f,
)

/** Returns true when the user has disabled system animator duration scale (reduced motion). */
internal fun isReducedMotionEnabled(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}.getOrDefault(false)

/**
 * Applies a subtle one-shot entrance animation when content genuinely enters the UI.
 *
 * - Mobile: soft fade (0 -> 1), gentle scale (0.96 -> 1), and 6dp upward glide with very low overshoot.
 * - Android TV: restrained fade-only so D-pad focus geometry never jumps.
 * - Reduced motion: renders immediately at final resting state.
 * - Uses [rememberSaveable] keyed by [key] so items do not replay during recomposition, scrolling, or returning.
 */
fun Modifier.apertureContentEntrance(
    key: Any? = Unit,
    index: Int = 0,
    maxStaggerItems: Int = DEFAULT_ENTRANCE_MAX_STAGGER_ITEMS,
    staggerStepMs: Int = DEFAULT_ENTRANCE_STAGGER_MS,
): Modifier = composed {
    val context = LocalContext.current
    val isTv = LocalIsTv.current
    val reduceMotion = remember(context) { isReducedMotionEnabled(context) }

    if (reduceMotion) {
        return@composed this
    }

    val saveKey = key?.toString().orEmpty()
    val hasEnteredState = rememberSaveable(saveKey) { mutableStateOf(false) }
    val offsetPx = with(LocalDensity.current) { 6.dp.toPx() }
    val staggerDelayMs = if (index in 0 until maxStaggerItems) {
        (index * staggerStepMs).let { if (isTv) it.coerceAtMost(90) else it }
    } else {
        0
    }

    val alphaAnim = remember(saveKey) { Animatable(if (hasEnteredState.value) 1f else 0f) }
    val progressAnim = remember(saveKey) { Animatable(if (hasEnteredState.value) 1f else 0f) }

    LaunchedEffect(saveKey) {
        if (hasEnteredState.value) {
            alphaAnim.snapTo(1f)
            progressAnim.snapTo(1f)
            return@LaunchedEffect
        }
        if (staggerDelayMs > 0) {
            delay(staggerDelayMs.toLong())
        }
        if (isTv) {
            progressAnim.snapTo(1f)
            alphaAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = TV_ENTRANCE_ALPHA_DURATION_MS, easing = FastOutSlowInEasing),
            )
        } else {
            launch {
                alphaAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = MOBILE_ENTRANCE_ALPHA_DURATION_MS, easing = FastOutSlowInEasing),
                )
            }
            progressAnim.animateTo(
                targetValue = 1f,
                animationSpec = MobileEntranceSpring,
            )
        }
        hasEnteredState.value = true
    }

    this.graphicsLayer {
        alpha = alphaAnim.value
        if (!isTv) {
            val p = progressAnim.value
            val scale = MOBILE_ENTRANCE_INITIAL_SCALE + (1f - MOBILE_ENTRANCE_INITIAL_SCALE) * p
            scaleX = scale
            scaleY = scale
            translationY = (1f - p) * offsetPx
        }
    }
}
