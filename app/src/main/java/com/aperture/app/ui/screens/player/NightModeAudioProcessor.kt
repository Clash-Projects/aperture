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
 * Pure-Kotlin real-time Dialogue Clarity & Dynamic Range Compressor (Audio Night Mode)
 * for Media3/ExoPlayer.
 *
 * Specifically tuned so movie dialogue stays crisp and understandable over loud music,
 * explosions, gunfire, and rumble:
 * - Stereo Mid/Side dialogue focus: lifts centered speech (Mid) while pulling back wide
 *   stereo music & effects (Side).
 * - Surround 5.1/7.1 channel balance: boosts the Center dialogue channel (ch 2) while
 *   attenuating LFE rumble (ch 3) and rear/surround ambience (ch 4+).
 * - 3-band speech EQ: low-shelf rumble cut (200 Hz), vocal-presence boost (2.3 kHz),
 *   and high-shelf harshness control (6 kHz).
 * - Fast linked-channel soft-knee compressor + peak limiter + transparent soft clipper.
 * - Click-free live switching & bypass crossfade.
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
        val trebleCutDb: Float,
        val midBoostDb: Float,
        val sideCutDb: Float,
        val centerBoostDb: Float,
        val lfeCutDb: Float,
        val surroundCutDb: Float,
        val ceilingDb: Float,
    )

    private var sampleRate: Int = 0
    private var channelCount: Int = 0
    private var encoding: Int = C.ENCODING_INVALID

    private var lastMode: AudioNightMode = AudioNightMode.OFF
    private var activeParams: Params = paramsFor(AudioNightMode.MEDIUM)

    // Pre-allocated per-channel state (allocated only in onConfigure / onReset)
    private var z1: FloatArray = FloatArray(0)
    private var z2: FloatArray = FloatArray(0)
    private var lsZ1: FloatArray = FloatArray(0)
    private var lsZ2: FloatArray = FloatArray(0)
    private var hsZ1: FloatArray = FloatArray(0)
    private var hsZ2: FloatArray = FloatArray(0)
    private var frameDry: FloatArray = FloatArray(0)
    private var frameWet: FloatArray = FloatArray(0)

    // Biquad peaking EQ (speech presence @ 2.3 kHz)
    private var b0: Float = 1f
    private var b1: Float = 0f
    private var b2: Float = 0f
    private var a1: Float = 0f
    private var a2: Float = 0f
    private var eqEnabled: Boolean = false

    // Biquad low-shelf cut (rumble / explosion control @ 200 Hz)
    private var lsB0: Float = 1f
    private var lsB1: Float = 0f
    private var lsB2: Float = 0f
    private var lsA1: Float = 0f
    private var lsA2: Float = 0f
    private var bassShelfEnabled: Boolean = false

    // Biquad high-shelf cut (hiss / cymbal / gunshot sizzle @ 6 kHz)
    private var hsB0: Float = 1f
    private var hsB1: Float = 0f
    private var hsB2: Float = 0f
    private var hsA1: Float = 0f
    private var hsA2: Float = 0f
    private var highShelfEnabled: Boolean = false

    // Spatial dialogue-focus linear gains
    private var midBoostLin: Float = 1f
    private var sideCutLin: Float = 1f
    private var centerBoostLin: Float = 1f
    private var lfeCutLin: Float = 1f
    private var surroundCutLin: Float = 1f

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
            hsZ1 = FloatArray(channelCount)
            hsZ2 = FloatArray(channelCount)
            frameDry = FloatArray(channelCount)
            frameWet = FloatArray(channelCount)
        } else {
            clearFilterStates()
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
        val isStereo = channelCount == 2
        val isSurround = channelCount >= 6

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
                // Ignore LFE subwoofer channel when tracking dialogue/mix envelope
                if (!isSurround || ch != 3) {
                    val absSample = abs(safeSample)
                    if (absSample > peak) peak = absSample
                }
            }

            // Linked-channel envelope follower (keeps imaging solid)
            val envCoeff = if (peak > envelope) attackCoeff else releaseCoeff
            envelope = envCoeff * envelope + (1f - envCoeff) * peak

            if (controlCounter == 0) {
                targetCompGain = computeTargetGain(envelope, activeParams)
            }
            controlCounter = (controlCounter + 1) and CONTROL_MASK

            compGain = gainSmoothCoeff * compGain + (1f - gainSmoothCoeff) * targetCompGain
            wetMix = mixSmoothCoeff * wetMix + (1f - mixSmoothCoeff) * targetMix

            // Stage 1: Spatial dialogue separation (Mid/Side for stereo; Center boost / LFE & surround cut for 5.1/7.1)
            if (isStereo) {
                val mid = 0.5f * (frameDry[0] + frameDry[1]) * midBoostLin
                val side = 0.5f * (frameDry[0] - frameDry[1]) * sideCutLin
                frameWet[0] = (mid + side) * compGain
                frameWet[1] = (mid - side) * compGain
            } else {
                for (ch in 0 until channelCount) {
                    val chGain = if (isSurround) {
                        when (ch) {
                            2 -> centerBoostLin // Center dialogue channel
                            3 -> lfeCutLin      // LFE explosion rumble
                            else -> if (ch >= 4) surroundCutLin else 1f // Surrounds / background music
                        }
                    } else {
                        1f
                    }
                    frameWet[ch] = frameDry[ch] * chGain * compGain
                }
            }

            // Stage 2: 3-band speech clarity EQ + peak measurement
            var postPeak = 0f
            for (ch in 0 until channelCount) {
                var processed = frameWet[ch]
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
                if (highShelfEnabled) {
                    val y = hsB0 * processed + hsZ1[ch]
                    hsZ1[ch] = hsB1 * processed - hsA1 * y + hsZ2[ch]
                    hsZ2[ch] = hsB2 * processed - hsA2 * y
                    processed = if (y.isFinite()) y else 0f
                }
                frameWet[ch] = processed
                val absProc = abs(processed)
                if (absProc > postPeak) postPeak = absProc
            }

            // Stage 3: Fast lookahead-free peak limiter
            val desiredLim = if (postPeak > ceilingLin) ceilingLin / postPeak else 1f
            val limCoeff = if (desiredLim < limiterGain) limAttackCoeff else limReleaseCoeff
            limiterGain = limCoeff * limiterGain + (1f - limCoeff) * desiredLim

            // Stage 4: Blend dry/wet and apply transparent soft-clip ceiling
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

        // Always drain any trailing partial bytes to uphold Media3's contract.
        while (inputBuffer.hasRemaining()) {
            output.put(inputBuffer.get())
        }

        if (targetMix == 0f && wetMix <= MIX_EPSILON) {
            wetMix = 0f
            resetEnvelopes()
            clearFilterStates()
        }

        output.flip()
    }

    override fun onFlush() {
        clearFilterStates()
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
        hsZ1 = FloatArray(0)
        hsZ2 = FloatArray(0)
        frameDry = FloatArray(0)
        frameWet = FloatArray(0)
        eqEnabled = false
        bassShelfEnabled = false
        highShelfEnabled = false
        wetMix = 0f
        resetEnvelopes()
    }

    private fun clearFilterStates() {
        z1.fill(0f)
        z2.fill(0f)
        lsZ1.fill(0f)
        lsZ2.fill(0f)
        hsZ1.fill(0f)
        hsZ2.fill(0f)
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

        midBoostLin = dbToLinear(params.midBoostDb)
        sideCutLin = dbToLinear(params.sideCutDb)
        centerBoostLin = dbToLinear(params.centerBoostDb)
        lfeCutLin = dbToLinear(params.lfeCutDb)
        surroundCutLin = dbToLinear(params.surroundCutDb)

        // Peaking EQ @ 2.3 kHz (vocal clarity / consonant intelligibility)
        if (abs(params.voiceBoostDb) <= 0.01f) {
            eqEnabled = false
            b0 = 1f; b1 = 0f; b2 = 0f; a1 = 0f; a2 = 0f
        } else {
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

        // Low-shelf cut @ 200 Hz (tames booming bass, explosions, muddy music masking speech)
        if (abs(params.bassCutDb) <= 0.01f) {
            bassShelfEnabled = false
            lsB0 = 1f; lsB1 = 0f; lsB2 = 0f; lsA1 = 0f; lsA2 = 0f
        } else {
            val shelfHz = BASS_SHELF_HZ.coerceAtMost(sampleRate * 0.25)
            val a = 10.0.pow(params.bassCutDb / 40.0)
            val w0 = 2.0 * PI * shelfHz / sampleRate
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val sqrtA = sqrt(a)
            val alpha = sinW0 / (2.0 * SHELF_Q)
            val twoSqrtAAlpha = 2.0 * sqrtA * alpha
            val a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
            lsB0 = (a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha) / a0).toFloat()
            lsB1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0) / a0).toFloat()
            lsB2 = (a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha) / a0).toFloat()
            lsA1 = (-2.0 * ((a - 1.0) + (a + 1.0) * cosW0) / a0).toFloat()
            lsA2 = (((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha) / a0).toFloat()
            bassShelfEnabled = true
        }

        // High-shelf cut @ 6 kHz (softens harsh sizzle, hiss, cymbals & gunfire crack)
        if (abs(params.trebleCutDb) <= 0.01f) {
            highShelfEnabled = false
            hsB0 = 1f; hsB1 = 0f; hsB2 = 0f; hsA1 = 0f; hsA2 = 0f
        } else {
            val shelfHz = HIGH_SHELF_HZ.coerceAtMost(sampleRate * 0.42)
            val a = 10.0.pow(params.trebleCutDb / 40.0)
            val w0 = 2.0 * PI * shelfHz / sampleRate
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val sqrtA = sqrt(a)
            val alpha = sinW0 / (2.0 * SHELF_Q)
            val twoSqrtAAlpha = 2.0 * sqrtA * alpha
            val a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
            hsB0 = (a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha) / a0).toFloat()
            hsB1 = (-2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0) / a0).toFloat()
            hsB2 = (a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha) / a0).toFloat()
            hsA1 = (2.0 * ((a - 1.0) - (a + 1.0) * cosW0) / a0).toFloat()
            hsA2 = (((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha) / a0).toFloat()
            highShelfEnabled = true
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

        // Taper makeup gain off in near-silence so background hiss is never pumped.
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
        private const val CONTROL_MASK = 7
        private const val MIX_EPSILON = 0.0005f

        private const val VOICE_FREQ_HZ = 2300.0
        private const val VOICE_Q = 0.72
        private const val BASS_SHELF_HZ = 200.0
        private const val HIGH_SHELF_HZ = 6000.0
        private const val SHELF_Q = 0.707

        private const val GAIN_SMOOTH_MS = 2.5f
        private const val LIMITER_ATTACK_MS = 0.2f
        private const val LIMITER_RELEASE_MS = 65f
        private const val MIX_SMOOTH_MS = 18f

        private const val NOISE_FLOOR_LOW_DB = -66f
        private const val NOISE_FLOOR_HIGH_DB = -52f

        private const val MIN_COMP_GAIN = 0.04f
        private const val MAX_COMP_GAIN = 6.0f

        private const val CLIP_KNEE = 0.94f
        private const val CLIP_HEADROOM = 1f - CLIP_KNEE

        private fun paramsFor(mode: AudioNightMode): Params = when (mode) {
            AudioNightMode.OFF,
            AudioNightMode.LOW,
            -> Params(
                thresholdDb = -22f,
                ratio = 4.0f,
                kneeDb = 6f,
                attackMs = 6f,
                releaseMs = 180f,
                makeupDb = 3.5f,
                voiceBoostDb = 3.5f,
                bassCutDb = -3.5f,
                trebleCutDb = -1.5f,
                midBoostDb = 1.5f,
                sideCutDb = -1.5f,
                centerBoostDb = 3.0f,
                lfeCutDb = -3.5f,
                surroundCutDb = -1.5f,
                ceilingDb = -1.0f,
            )

            AudioNightMode.MEDIUM -> Params(
                thresholdDb = -28f,
                ratio = 7.5f,
                kneeDb = 8f,
                attackMs = 3.5f,
                releaseMs = 240f,
                makeupDb = 6.5f,
                voiceBoostDb = 6.0f,
                bassCutDb = -7.0f,
                trebleCutDb = -3.0f,
                midBoostDb = 3.0f,
                sideCutDb = -3.5f,
                centerBoostDb = 6.0f,
                lfeCutDb = -7.0f,
                surroundCutDb = -3.5f,
                ceilingDb = -0.8f,
            )

            AudioNightMode.HIGH -> Params(
                thresholdDb = -34f,
                ratio = 14.0f,
                kneeDb = 10f,
                attackMs = 2.0f,
                releaseMs = 320f,
                makeupDb = 9.0f,
                voiceBoostDb = 8.5f,
                bassCutDb = -11.0f,
                trebleCutDb = -4.5f,
                midBoostDb = 4.5f,
                sideCutDb = -6.0f,
                centerBoostDb = 9.0f,
                lfeCutDb = -11.0f,
                surroundCutDb = -6.0f,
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
