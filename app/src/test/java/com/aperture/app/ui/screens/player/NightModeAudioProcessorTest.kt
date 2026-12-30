package com.aperture.app.ui.screens.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.aperture.app.domain.model.AudioNightMode
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(UnstableApi::class)
class NightModeAudioProcessorTest {

    private fun pcm16Buffer(samples: ShortArray): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
        samples.forEach { buf.putShort(it) }
        buf.flip()
        return buf
    }

    private fun pcmFloatBuffer(samples: FloatArray): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(samples.size * 4).order(ByteOrder.nativeOrder())
        samples.forEach { buf.putFloat(it) }
        buf.flip()
        return buf
    }

    private fun sinePcm16(
        amplitude: Float,
        freqHz: Double,
        sampleRate: Int,
        frames: Int,
        channels: Int = 2,
    ): ShortArray {
        val out = ShortArray(frames * channels)
        for (i in 0 until frames) {
            val v = (amplitude * sin(2.0 * PI * freqHz * i / sampleRate) * 32767.0)
                .toInt().coerceIn(-32768, 32767).toShort()
            for (ch in 0 until channels) {
                out[i * channels + ch] = v
            }
        }
        return out
    }

    private fun processPcm16(
        processor: NightModeAudioProcessor,
        input: ShortArray,
    ): ShortArray {
        val buf = pcm16Buffer(input)
        processor.queueInput(buf)
        assertEquals("Processor must consume entire input buffer", 0, buf.remaining())
        val out = processor.output.order(ByteOrder.nativeOrder())
        val result = ShortArray(out.remaining() / 2)
        for (i in result.indices) {
            result[i] = out.short
        }
        return result
    }

    private fun rmsDb(samples: ShortArray, startFrame: Int, channels: Int = 2): Double {
        val startIdx = startFrame * channels
        var sumSq = 0.0
        var count = 0
        for (i in startIdx until samples.size) {
            val v = samples[i] / 32768.0
            sumSq += v * v
            count++
        }
        val rms = sqrt(sumSq / count.coerceAtLeast(1))
        return 20.0 * log10(rms.coerceAtLeast(1e-9))
    }

    private fun dbToLinear(db: Float): Float = Math.pow(10.0, db / 20.0).toFloat()

    @Test
    fun `AudioNightMode fromKey resolves valid keys and defaults to OFF`() {
        assertEquals(AudioNightMode.OFF, AudioNightMode.fromKey(null))
        assertEquals(AudioNightMode.OFF, AudioNightMode.fromKey(""))
        assertEquals(AudioNightMode.OFF, AudioNightMode.fromKey("unknown"))
        assertEquals(AudioNightMode.LOW, AudioNightMode.fromKey("low"))
        assertEquals(AudioNightMode.MEDIUM, AudioNightMode.fromKey("MEDIUM"))
        assertEquals(AudioNightMode.HIGH, AudioNightMode.fromKey(" high "))
    }

    @Test
    fun `off mode passes PCM16 through bit-for-bit`() {
        val processor = NightModeAudioProcessor { AudioNightMode.OFF }
        val fmt = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)
        assertEquals(fmt, processor.configure(fmt))
        processor.flush()
        assertTrue(processor.isActive)

        val input = sinePcm16(amplitude = 0.25f, freqHz = 1000.0, sampleRate = 48_000, frames = 2048)
        val output = processPcm16(processor, input)
        assertEquals(input.size, output.size)
        assertTrue("OFF mode must be bit-exact passthrough", input.contentEquals(output))
    }

    @Test
    fun `unsupported encoding is declined cleanly`() {
        val processor = NightModeAudioProcessor { AudioNightMode.HIGH }
        val ac3Format = AudioProcessor.AudioFormat(48_000, 6, C.ENCODING_AC3)
        assertEquals(AudioProcessor.AudioFormat.NOT_SET, processor.configure(ac3Format))
        assertFalse(processor.isActive)
    }

    @Test
    fun `quiet dialogue is boosted progressively across low medium high`() {
        val sampleRate = 48_000
        val frames = 12_000 // 250 ms
        val quietInput = sinePcm16(
            amplitude = dbToLinear(-35f),
            freqHz = 1000.0,
            sampleRate = sampleRate,
            frames = frames,
        )

        val levels = AudioNightMode.entries.associateWith { mode ->
            val processor = NightModeAudioProcessor { mode }
            processor.configure(AudioProcessor.AudioFormat(sampleRate, 2, C.ENCODING_PCM_16BIT))
            processor.flush()
            val out = processPcm16(processor, quietInput)
            rmsDb(out, startFrame = frames / 2)
        }

        assertTrue("LOW (${levels[AudioNightMode.LOW]}) > OFF (${levels[AudioNightMode.OFF]})",
            levels.getValue(AudioNightMode.LOW) > levels.getValue(AudioNightMode.OFF) + 1.0)
        assertTrue("MEDIUM (${levels[AudioNightMode.MEDIUM]}) > LOW (${levels[AudioNightMode.LOW]})",
            levels.getValue(AudioNightMode.MEDIUM) > levels.getValue(AudioNightMode.LOW) + 1.0)
        assertTrue("HIGH (${levels[AudioNightMode.HIGH]}) > MEDIUM (${levels[AudioNightMode.MEDIUM]})",
            levels.getValue(AudioNightMode.HIGH) > levels.getValue(AudioNightMode.MEDIUM) + 1.0)
    }

    @Test
    fun `loud peaks are attenuated and dynamic range shrinks across presets`() {
        val sampleRate = 48_000
        val frames = 24_000 // 500 ms so envelopes settle fully
        val quietInput = sinePcm16(dbToLinear(-36f), freqHz = 1000.0, sampleRate = sampleRate, frames = frames)
        val loudInput = sinePcm16(dbToLinear(-3f), freqHz = 120.0, sampleRate = sampleRate, frames = frames)

        val ranges = AudioNightMode.entries.associateWith { mode ->
            val quietProc = NightModeAudioProcessor { mode }
            quietProc.configure(AudioProcessor.AudioFormat(sampleRate, 2, C.ENCODING_PCM_16BIT))
            quietProc.flush()
            val quietDb = rmsDb(processPcm16(quietProc, quietInput), startFrame = frames / 2)

            val loudProc = NightModeAudioProcessor { mode }
            loudProc.configure(AudioProcessor.AudioFormat(sampleRate, 2, C.ENCODING_PCM_16BIT))
            loudProc.flush()
            val loudDb = rmsDb(processPcm16(loudProc, loudInput), startFrame = frames / 2)

            loudDb - quietDb
        }

        val offRange = ranges.getValue(AudioNightMode.OFF)
        val lowRange = ranges.getValue(AudioNightMode.LOW)
        val medRange = ranges.getValue(AudioNightMode.MEDIUM)
        val highRange = ranges.getValue(AudioNightMode.HIGH)

        assertTrue("LOW range ($lowRange) < OFF range ($offRange)", lowRange < offRange - 4.0)
        assertTrue("MEDIUM range ($medRange) < LOW range ($lowRange)", medRange < lowRange - 4.0)
        assertTrue("HIGH range ($highRange) < MEDIUM range ($medRange)", highRange < medRange - 4.0)
    }

    @Test
    fun `pure silence stays silent in high mode without hiss pumping`() {
        val processor = NightModeAudioProcessor { AudioNightMode.HIGH }
        processor.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT))
        processor.flush()

        val silence = ShortArray(4800)
        val out = processPcm16(processor, silence)
        assertTrue("Silence must remain silent", out.all { it == 0.toShort() })
    }

    @Test
    fun `float PCM transient never clips or emits NaN`() {
        val processor = NightModeAudioProcessor { AudioNightMode.HIGH }
        processor.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT))
        processor.flush()

        val samples = FloatArray(4096) { idx ->
            when {
                idx < 2000 -> 0.01f * sin(2.0 * PI * 1000.0 * idx / 48_000).toFloat()
                idx in 2000..2020 -> if (idx % 2 == 0) 1.0f else -1.0f // violent transient
                else -> 0.5f * sin(2.0 * PI * 150.0 * idx / 48_000).toFloat()
            }
        }
        val buf = pcmFloatBuffer(samples)
        processor.queueInput(buf)
        assertEquals(0, buf.remaining())

        val out = processor.output.order(ByteOrder.nativeOrder())
        while (out.hasRemaining()) {
            val s = out.float
            assertTrue("Output sample must be finite", s.isFinite())
            assertTrue("Output sample $s must stay within [-1, 1]", abs(s) <= 1.0f)
        }
    }

    @Test
    fun `runtime mode switch takes effect mid-stream without flush`() {
        var mode = AudioNightMode.OFF
        val processor = NightModeAudioProcessor { mode }
        processor.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT))
        processor.flush()

        val quiet = sinePcm16(dbToLinear(-35f), freqHz = 1000.0, sampleRate = 48_000, frames = 8000)
        val offOut = processPcm16(processor, quiet)
        val offDb = rmsDb(offOut, startFrame = 4000)

        mode = AudioNightMode.HIGH
        val highOut = processPcm16(processor, quiet)
        val highDb = rmsDb(highOut, startFrame = 4000)

        assertTrue("Switching to HIGH mid-stream must boost quiet signal ($highDb vs $offDb)", highDb > offDb + 6.0)
    }

    private fun channelRmsDb(samples: ShortArray, channel: Int, channels: Int, startFrame: Int): Double {
        var sumSq = 0.0
        var count = 0
        var frame = startFrame
        val totalFrames = samples.size / channels
        while (frame < totalFrames) {
            val v = samples[frame * channels + channel] / 32768.0
            sumSq += v * v
            count++
            frame++
        }
        val rms = sqrt(sumSq / count.coerceAtLeast(1))
        return 20.0 * log10(rms.coerceAtLeast(1e-9))
    }

    @Test
    fun `multichannel 5_1 preserves symmetric image when channels match`() {
        val processor = NightModeAudioProcessor { AudioNightMode.MEDIUM }
        processor.configure(AudioProcessor.AudioFormat(48_000, 6, C.ENCODING_PCM_16BIT))
        processor.flush()

        val input = sinePcm16(dbToLinear(-12f), freqHz = 500.0, sampleRate = 48_000, frames = 2048, channels = 6)
        val out = processPcm16(processor, input)
        assertEquals(input.size, out.size)
        for (frame in 0 until 2048) {
            val base = frame * 6
            assertEquals("Front L/R channels must stay identical at frame $frame", out[base], out[base + 1])
            assertEquals("Surround L/R channels must stay identical at frame $frame", out[base + 4], out[base + 5])
        }

        val frontDb = channelRmsDb(out, channel = 0, channels = 6, startFrame = 1024)
        val centerDb = channelRmsDb(out, channel = 2, channels = 6, startFrame = 1024)
        val lfeDb = channelRmsDb(out, channel = 3, channels = 6, startFrame = 1024)
        val surroundDb = channelRmsDb(out, channel = 4, channels = 6, startFrame = 1024)

        assertTrue("Center ($centerDb) must be boosted above Front ($frontDb)", centerDb > frontDb + 4.0)
        assertTrue("Surround ($surroundDb) must be attenuated below Front ($frontDb)", surroundDb < frontDb - 2.0)
        assertTrue("LFE ($lfeDb) must be attenuated below Surround ($surroundDb)", lfeDb < surroundDb - 2.0)
    }

    @Test
    fun `stereo mid side boosts centered dialogue over wide ambience`() {
        val sampleRate = 48_000
        val frames = 12_000
        val amplitude = dbToLinear(-24f)

        val midOnly = ShortArray(frames * 2)
        val sideOnly = ShortArray(frames * 2)
        for (i in 0 until frames) {
            val s = (amplitude * sin(2.0 * PI * 1000.0 * i / sampleRate) * 32767.0)
                .toInt().coerceIn(-32768, 32767).toShort()
            midOnly[i * 2] = s
            midOnly[i * 2 + 1] = s
            sideOnly[i * 2] = s
            sideOnly[i * 2 + 1] = (-s.toInt()).coerceIn(-32768, 32767).toShort()
        }

        val midProc = NightModeAudioProcessor { AudioNightMode.MEDIUM }
        midProc.configure(AudioProcessor.AudioFormat(sampleRate, 2, C.ENCODING_PCM_16BIT))
        midProc.flush()
        val midDb = rmsDb(processPcm16(midProc, midOnly), startFrame = frames / 2)

        val sideProc = NightModeAudioProcessor { AudioNightMode.MEDIUM }
        sideProc.configure(AudioProcessor.AudioFormat(sampleRate, 2, C.ENCODING_PCM_16BIT))
        sideProc.flush()
        val sideDb = rmsDb(processPcm16(sideProc, sideOnly), startFrame = frames / 2)

        assertTrue("Centered dialogue ($midDb) must stand out above wide ambience ($sideDb)", midDb > sideDb + 4.0)
    }
}
