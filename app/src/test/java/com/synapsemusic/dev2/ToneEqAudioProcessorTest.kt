package com.synapsemusic.dev2

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.synapsemusic.dev2.model.ToneEqConfig
import com.synapsemusic.dev2.model.ToneEqDefaults
import com.synapsemusic.dev2.player.ParametricEqAudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@RunWith(JUnit4::class)
class ToneEqAudioProcessorTest {

    @Test
    fun volumeBassAndTrebleResponsesAreAccurate() {
        val config = ToneEqConfig(
            enabled = true,
            volumeDb = -6f,
            bassDb = 6f,
            trebleDb = -6f,
            graphicBands = ToneEqDefaults.defaultGraphicBands()
        )

        // Bass-Boost: tiefes Frequenzband nahe +6 dB, Mitten annähernd unverändert
        val bassAt40 = ParametricEqAudioProcessor.computeToneResponseDb(config, 40.0, 48000.0)
        val bassAt1k = ParametricEqAudioProcessor.computeToneResponseDb(config, 1000.0, 48000.0)
        assertTrue("Bass boost should raise 40 Hz, was $bassAt40", bassAt40 > -6f + 4.5f)
        assertTrue("Bass shelf should leave 1 kHz near volume-only, was $bassAt1k", abs(bassAt1k - (-6f)) < 1.0)

        // Treble-Cut: 16 kHz deutlich abgesenkt, 100 Hz annähernd unbeeindruckt
        val trebleAt16k = ParametricEqAudioProcessor.computeToneResponseDb(config, 16000.0, 48000.0)
        val trebleAt100 = ParametricEqAudioProcessor.computeToneResponseDb(config, 100.0, 48000.0)
        assertTrue("Treble cut should lower 16 kHz, was $trebleAt16k", trebleAt16k < -6f - 4.5f)
        // 100 Hz liegt an der Bass-Eckfrequenz (halber Shelf-Gain ~+3 dB) + Volume -6 dB -> ca. -3 dB
        assertTrue("Treble shelf should barely affect 100 Hz, was $trebleAt100", trebleAt100 in -4.5..-1.5)
    }

    @Test
    fun graphicEqBandBoostsOnlyItsCenterFrequency() {
        val bands = ToneEqDefaults.defaultGraphicBands().toMutableList()
        bands[5] = 10f // 1 kHz Band auf +10 dB
        val config = ToneEqConfig(enabled = true, graphicBands = bands)

        val at1k = ParametricEqAudioProcessor.computeToneResponseDb(config, 1000.0, 48000.0)
        val at100 = ParametricEqAudioProcessor.computeToneResponseDb(config, 100.0, 48000.0)
        val at10k = ParametricEqAudioProcessor.computeToneResponseDb(config, 10000.0, 48000.0)
        assertEquals(10.0, at1k, 0.5)
        assertTrue("100 Hz should stay near 0 dB, was $at100", abs(at100) < 1.5)
        assertTrue("10 kHz should stay near 0 dB, was $at10k", abs(at10k) < 1.5)
    }

    @Test
    fun disabledToneConfigIsUnity() {
        val disabled = ToneEqConfig(enabled = false, volumeDb = -12f, bassDb = 8f, trebleDb = 8f)
        assertEquals(0.0, ParametricEqAudioProcessor.computeToneResponseDb(disabled, 100.0), 0.001)
        assertEquals(0.0, ParametricEqAudioProcessor.computeToneResponseDb(disabled, 10000.0), 0.001)
    }

    @Test
    fun processorAppliesVolumeAndToneToPcm16() {
        val processor = ParametricEqAudioProcessor()
        val sampleRate = 48000
        val format = AudioProcessor.AudioFormat(sampleRate, 1, C.ENCODING_PCM_16BIT)
        processor.configure(format)
        processor.flush()

        val volumeOnly = ToneEqConfig(
            enabled = true,
            volumeDb = -6f,
            bassDb = 0f,
            trebleDb = 0f,
            graphicBands = ToneEqDefaults.defaultGraphicBands()
        )
        processor.updateToneConfig(volumeOnly)
        processor.flush()

        val sampleCount = 2048
        val inputBuffer = ByteBuffer.allocateDirect(sampleCount * 2).order(ByteOrder.nativeOrder())
        for (i in 0 until sampleCount) {
            val s = (0.5 * sin(2.0 * PI * 1000.0 * i / sampleRate) * 32768.0).toInt().toShort()
            inputBuffer.putShort(s)
        }
        inputBuffer.flip()
        val inputRms = computePcm16Rms(inputBuffer.duplicate().order(ByteOrder.nativeOrder()))

        processor.queueInput(inputBuffer.duplicate().order(ByteOrder.nativeOrder()))
        val output = processor.getOutput().order(ByteOrder.nativeOrder())
        val outputRms = computePcm16Rms(output)

        // -6 dB entspricht halber Amplitude
        val ratio = outputRms / inputRms
        assertTrue("Expected ~0.5x RMS for -6 dB volume, got $ratio", ratio in 0.45..0.56)
    }

    private fun computePcm16Rms(buffer: ByteBuffer): Double {
        var sumSq = 0.0
        var count = 0
        while (buffer.remaining() >= 2) {
            val v = buffer.short.toDouble() / 32768.0
            sumSq += v * v
            count++
        }
        return if (count > 0) kotlin.math.sqrt(sumSq / count) else 0.0
    }
}
