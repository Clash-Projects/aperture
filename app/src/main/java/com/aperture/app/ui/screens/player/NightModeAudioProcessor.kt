package com.aperture.app.ui.screens.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.aperture.app.domain.model.AudioNightMode
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Pure-Kotlin real-time dynamic range compressor (Audio Night Mode) for Media3/ExoPlayer.
 *
 * Designed for movie watching:
 * - Linked-channel peak envelope follower preserves stereo/surround imaging.
 * - Soft-knee downward compression tames sudden loud sounds (explosions, gunfire, swells).
 * - Noise-floor-gated makeup gain lifts quiet dialogue without pumping hiss in silence.
 * - Gentle 2 kHz peaking presence EQ enhances speech clarity.
 * - Fast peak limiter + transparent soft-clipper prevents digital clipping on transients.
 * - Smooth bypass/preset crossfade avoids clicks when toggling live during playback.
 */
@OptIn(UnstableApi::class)
class NightModeAudioProcessor(
    private val modeProvider: () -> AudioNightMode,
) : BaseAudioProcessor() {

    private data class Params(
        val thresholdDb: Float,
        val ratio: Float,
        val kneeDb: Float,
        val attackMs: Float,
        val releaseMs: Float,
        val makeupDb: Float,
        val voiceBoostDb: Float,
        val bassCutDb: Float,
        val ceilingDb: Float,
    )

    private var sampleRate: Int = 0
    private var channelCount: Int = 0
    private var encoding: Int = C.ENCODING_INVALID

    private var lastMode: AudioNightMode = AudioNightMode.OFF
    private var activeParams: Params = paramsFor(AudioNightMode.MEDIUM)

    // Pre-allocated per-channel state (updated only in onConfigure / onReset)
    private var z1: FloatArray = FloatArray(0)
    private var z2: FloatArray = FloatArray(0)
    private var lsZ1: FloatArray = FloatArray(0)
    private var lsZ2: FloatArray = FloatArray(0)
    private var frameDry: FloatArray = FloatArray(0)
    private var frameWet: FloatArray = FloatArray(0)

    // Biquad peaking EQ coefficients (Direct Form II Transposed) — speech clarity
    private var b0: Float = 1f
    private var b1: Float = 0f
    private var b2: Float = 0f
    private var a1: Float = 0f
    private var a2: Float = 0f
    private var eqEnabled: Boolean = false

    // Biquad low-shelf cut coefficients (Direct Form II Transposed) — bass explosion rumble control
    private var lsB0: Float = 1f
    private var lsB1: Float = 0f
    private var lsB2: Float = 0f
    private var lsA1: Float = 0f
    private var lsA2: Float = 0f
    private var bassShelfEnabled: Boolean = false

    // Envelope & gain smoother coefficients
    private var attackCoeff: Float = 0f
    private var releaseCoeff: Float = 0f
    private var gainSmoothCoeff: Float = 0f
    private var limAttackCoeff: Float = 0f
    private var limReleaseCoeff: Float = 0f
    private var mixSmoothCoeff: Float = 0f
    private var ceilingLin: Float = 0.891f

    // Runtime DSP state
    private var envelope: Float = 0f
    private var targetCompGain: Float = 1f
    private var compGain: Float = 1f
    private var limiterGain: Float = 1f
    private var wetMix: Float = 0f
    private var controlCounter: Int = 0

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val supported = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        if (!supported || inputAudioFormat.channelCount <= 0 || inputAudioFormat.sampleRate <= 0) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        encoding = inputAudioFormat.encoding

        if (z1.size != channelCount) {
            z1 = FloatArray(channelCount)
            z2 = FloatArray(channelCount)
            lsZ1 = FloatArray(channelCount)
            lsZ2 = FloatArray(channelCount)
            frameDry = FloatArray(channelCount)
            frameWet = FloatArray(channelCount)
        } else {
            z1.fill(0f)
            z2.fill(0f)
            lsZ1.fill(0f)
            lsZ2.fill(0f)
        }

        val currentMode = modeProvider()
        lastMode = currentMode
        if (currentMode != AudioNightMode.OFF) {
            activeParams = paramsFor(currentMode)
            wetMix = 1f
        } else {
            wetMix = 0f
        }
        recomputeCoefficients(activeParams)
        resetEnvelopes()
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val mode = modeProvider()
        if (mode != lastMode) {
            lastMode = mode
            if (mode != AudioNightMode.OFF) {
                activeParams = paramsFor(mode)
                recomputeCoefficients(activeParams)
            }
            controlCounter = 0
        }

        val targetMix = if (mode == AudioNightMode.OFF) 0f else 1f
        val output = replaceOutputBuffer(remaining)
        inputBuffer.order(ByteOrder.nativeOrder())
        output.order(ByteOrder.nativeOrder())

        // Fast bulk pass-through when Off and crossfade has completely settled.
        if (targetMix == 0f && wetMix <= MIX_EPSILON) {
            wetMix = 0f
            copyBufferAliasSafe(inputBuffer, output, remaining)
            output.flip()
            return
        }

        val bytesPerSample = if (encoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val frameSize = channelCount * bytesPerSample
        val isFloat = encoding == C.ENCODING_PCM_FLOAT

        while (inputBuffer.remaining() >= frameSize) {
            var peak = 0f
            for (ch in 0 until channelCount) {
                val sample = if (isFloat) {
                    inputBuffer.float
                } else {
                    inputBuffer.short * INV_SHORT_MAX
                }
                val safeSample = if (sample.isFinite()) sample else 0f
                frameDry[ch] = safeSample
                val absSample = abs(safeSample)
                if (absSample > peak) peak = absSample
            }

            // Linked-channel envelope follower (keeps stereo/surround image stable)
            val envCoeff = if (peak > envelope) attackCoeff else releaseCoeff
            envelope = envCoeff * envelope + (1f - envCoeff) * peak

            // Update compressor target gain at control rate (~0.17 ms at 48 kHz)
            if (controlCounter == 0) {
                targetCompGain = computeTargetGain(envelope, activeParams)
            }
            controlCounter = (controlCounter + 1) and CONTROL_MASK

            // Smooth gain and bypass mix per frame to eliminate zipper noise / clicks
            compGain = gainSmoothCoeff * compGain + (1f - gainSmoothCoeff) * targetCompGain
            wetMix = mixSmoothCoeff * wetMix + (1f - mixSmoothCoeff) * targetMix

            // Apply compression + bass rumble cut + dialogue presence EQ per channel
            var postPeak = 0f
            for (ch in 0 until channelCount) {
                var processed = frameDry[ch] * compGain
                if (bassShelfEnabled) {
                    val y = lsB0 * processed + lsZ1[ch]
                    lsZ1[ch] = lsB1 * processed - lsA1 * y + lsZ2[ch]
                    lsZ2[ch] = lsB2 * processed - lsA2 * y
                    processed = if (y.isFinite()) y else 0f
                }
                if (eqEnabled) {
                    val y = b0 * processed + z1[ch]
                    z1[ch] = b1 * processed - a1 * y + z2[ch]
                    z2[ch] = b2 * processed - a2 * y
                    processed = if (y.isFinite()) y else 0f
                }
                frameWet[ch] = processed
                val absProc = abs(processed)
                if (absProc > postPeak) postPeak = absProc
            }

            // Fast lookahead-free peak limiter
            val desiredLim = if (postPeak > ceilingLin) ceilingLin / postPeak else 1f
            val limCoeff = if (desiredLim < limiterGain) limAttackCoeff else limReleaseCoeff
            limiterGain = limCoeff * limiterGain + (1f - limCoeff) * desiredLim

            // Blend dry/wet and apply final transparent soft-clip safety ceiling
            val mix = wetMix
            for (ch in 0 until channelCount) {
                val wet = frameWet[ch] * limiterGain
                val outSample = softClip(frameDry[ch] + (wet - frameDry[ch]) * mix)
                if (isFloat) {
                    output.putFloat(outSample)
                } else {
                    val pcm16 = (outSample * SHORT_MAX).toInt().coerceIn(-32768, 32767)
                    output.putShort(pcm16.toShort())
                }
            }
        }

        // Always drain any unexpected trailing partial bytes so the pipeline can never wedge.
        while (inputBuffer.hasRemaining()) {
            output.put(inputBuffer.get())
        }

        if (targetMix == 0f && wetMix <= MIX_EPSILON) {
            wetMix = 0f
            resetEnvelopes()
            z1.fill(0f)
            z2.fill(0f)
            lsZ1.fill(0f)
            lsZ2.fill(0f)
        }

        output.flip()
    }

    override fun onFlush() {
        // Clear delay lines and envelopes on seek/format flush, keeping user mode & format intact.
        z1.fill(0f)
        z2.fill(0f)
        lsZ1.fill(0f)
        lsZ2.fill(0f)
        resetEnvelopes()
        val currentMode = modeProvider()
        lastMode = currentMode
        if (currentMode != AudioNightMode.OFF) {
            activeParams = paramsFor(currentMode)
            recomputeCoefficients(activeParams)
            wetMix = 1f
        } else {
            wetMix = 0f
        }
    }

    override fun onReset() {
        sampleRate = 0
        channelCount = 0
        encoding = C.ENCODING_INVALID
        lastMode = AudioNightMode.OFF
        z1 = FloatArray(0)
        z2 = FloatArray(0)
        lsZ1 = FloatArray(0)
        lsZ2 = FloatArray(0)
        frameDry = FloatArray(0)
        frameWet = FloatArray(0)
        eqEnabled = false
        bassShelfEnabled = false
        wetMix = 0f
        resetEnvelopes()
    }

    private fun resetEnvelopes() {
        envelope = 0f
        targetCompGain = 1f
        compGain = 1f
        limiterGain = 1f
        controlCounter = 0
    }

    private fun recomputeCoefficients(params: Params) {
        if (sampleRate <= 0) return
        attackCoeff = timeCoeff(params.attackMs, sampleRate)
        releaseCoeff = timeCoeff(params.releaseMs, sampleRate)
        gainSmoothCoeff = timeCoeff(GAIN_SMOOTH_MS, sampleRate)
        limAttackCoeff = timeCoeff(LIMITER_ATTACK_MS, sampleRate)
        limReleaseCoeff = timeCoeff(LIMITER_RELEASE_MS, sampleRate)
        mixSmoothCoeff = timeCoeff(MIX_SMOOTH_MS, sampleRate)
        ceilingLin = dbToLinear(params.ceilingDb)

        if (params.voiceBoostDb <= 0.01f) {
            eqEnabled = false
            b0 = 1f; b1 = 0f; b2 = 0f; a1 = 0f; a2 = 0f
        } else {
            // Audio EQ Cookbook peaking EQ centered at 2.2 kHz (speech intelligibility zone)
            val centerHz = VOICE_FREQ_HZ.coerceAtMost(sampleRate * 0.4)
            val a = 10.0.pow(params.voiceBoostDb / 40.0)
            val w0 = 2.0 * PI * centerHz / sampleRate
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / (2.0 * VOICE_Q)
            val a0 = 1.0 + alpha / a
            b0 = ((1.0 + alpha * a) / a0).toFloat()
            b1 = ((-2.0 * cosW0) / a0).toFloat()
            b2 = ((1.0 - alpha * a) / a0).toFloat()
            a1 = ((-2.0 * cosW0) / a0).toFloat()
            a2 = ((1.0 - alpha / a) / a0).toFloat()
            eqEnabled = true
        }

        if (abs(params.bassCutDb) <= 0.01f) {
            bassShelfEnabled = false
            lsB0 = 1f; lsB1 = 0f; lsB2 = 0f; lsA1 = 0f; lsA2 = 0f
        } else {
            // Audio EQ Cookbook low-shelf cut at 130 Hz (tames explosion/rumble boom)
            val shelfHz = BASS_SHELF_HZ.coerceAtMost(sampleRate * 0.25)
            val a = 10.0.pow(params.bassCutDb / 40.0)
            val w0 = 2.0 * PI * shelfHz / sampleRate
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val sqrtA = sqrt(a)
            val alpha = sinW0 / (2.0 * BASS_SHELF_Q)
            val twoSqrtAAlpha = 2.0 * sqrtA * alpha
            val a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
            lsB0 = (a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha) / a0).toFloat()
            lsB1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0) / a0).toFloat()
            lsB2 = (a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha) / a0).toFloat()
            lsA1 = (-2.0 * ((a - 1.0) + (a + 1.0) * cosW0) / a0).toFloat()
            lsA2 = (((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha) / a0).toFloat()
            bassShelfEnabled = true
        }
    }

    private fun computeTargetGain(env: Float, params: Params): Float {
        if (env <= 1e-6f) return 1f
        val envDb = 20f * log10(env)
        val halfKnee = params.kneeDb * 0.5f
        val overDb = envDb - params.thresholdDb
        val slope = 1f - 1f / params.ratio

        val gainReductionDb = when {
            overDb <= -halfKnee -> 0f
            overDb >= halfKnee -> overDb * slope
            else -> {
                val x = overDb + halfKnee
                (x * x / (2f * params.kneeDb)) * slope
            }
        }

        // Taper makeup gain off in near-silence so background hiss is never amplified.
        val makeupScale = when {
            envDb <= NOISE_FLOOR_LOW_DB -> 0f
            envDb >= NOISE_FLOOR_HIGH_DB -> 1f
            else -> (envDb - NOISE_FLOOR_LOW_DB) / (NOISE_FLOOR_HIGH_DB - NOISE_FLOOR_LOW_DB)
        }

        val totalGainDb = params.makeupDb * makeupScale - gainReductionDb
        return dbToLinear(totalGainDb).coerceIn(MIN_COMP_GAIN, MAX_COMP_GAIN)
    }

    private fun copyBufferAliasSafe(src: ByteBuffer, dst: ByteBuffer, size: Int) {
        if (src === dst) {
            dst.position(0)
            dst.limit(size)
            src.position(size)
            return
        }
        dst.put(src)
    }

    companion object {
        private const val INV_SHORT_MAX = 1f / 32768f
        private const val SHORT_MAX = 32767f
        private const val CONTROL_MASK = 7 // Update target gain every 8 frames
        private const val MIX_EPSILON = 0.0005f

        private const val VOICE_FREQ_HZ = 2200.0
        private const val VOICE_Q = 0.75
        private const val BASS_SHELF_HZ = 130.0
        private const val BASS_SHELF_Q = 0.707

        private const val GAIN_SMOOTH_MS = 2.5f
        private const val LIMITER_ATTACK_MS = 0.2f
        private const val LIMITER_RELEASE_MS = 65f
        private const val MIX_SMOOTH_MS = 18f

        private const val NOISE_FLOOR_LOW_DB = -68f
        private const val NOISE_FLOOR_HIGH_DB = -54f

        private const val MIN_COMP_GAIN = 0.04f
        private const val MAX_COMP_GAIN = 8.0f

        private const val CLIP_KNEE = 0.95f
        private const val CLIP_HEADROOM = 1f - CLIP_KNEE

        private fun paramsFor(mode: AudioNightMode): Params = when (mode) {
            AudioNightMode.OFF,
            AudioNightMode.LOW,
            -> Params(
                thresholdDb = -22f,
                ratio = 3.5f,
                kneeDb = 6f,
                attackMs = 8f,
                releaseMs = 180f,
                makeupDb = 5.0f,
                voiceBoostDb = 2.5f,
                bassCutDb = -2.0f,
                ceilingDb = -1.0f,
            )

            AudioNightMode.MEDIUM -> Params(
                thresholdDb = -30f,
                ratio = 7.0f,
                kneeDb = 8f,
                attackMs = 4f,
                releaseMs = 260f,
                makeupDb = 10.0f,
                voiceBoostDb = 4.5f,
                bassCutDb = -4.0f,
                ceilingDb = -0.8f,
            )

            AudioNightMode.HIGH -> Params(
                thresholdDb = -38f,
                ratio = 14.0f,
                kneeDb = 10f,
                attackMs = 2.5f,
                releaseMs = 360f,
                makeupDb = 15.0f,
                voiceBoostDb = 6.5f,
                bassCutDb = -6.5f,
                ceilingDb = -0.6f,
            )
        }

        private fun timeCoeff(timeMs: Float, sampleRate: Int): Float {
            val samples = (timeMs * 0.001f) * sampleRate
            if (samples <= 1f) return 0f
            return exp(-1.0 / samples).toFloat()
        }

        private fun dbToLinear(db: Float): Float = 10.0.pow(db / 20.0).toFloat()

        private fun softClip(x: Float): Float {
            if (!x.isFinite()) return 0f
            val a = abs(x)
            if (a <= CLIP_KNEE) return x
            val excess = (a - CLIP_KNEE) / CLIP_HEADROOM
            val limited = CLIP_KNEE + CLIP_HEADROOM * tanh(excess)
            return if (x < 0f) -limited else limited
        }
    }
}
