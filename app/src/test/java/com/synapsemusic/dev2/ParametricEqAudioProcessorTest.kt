package com.synapsemusic.dev2

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.synapsemusic.dev2.model.EqFilterType
import com.synapsemusic.dev2.model.ParametricEqBand
import com.synapsemusic.dev2.model.ParametricEqConfig
import com.synapsemusic.dev2.model.ParametricEqDefaults
import com.synapsemusic.dev2.player.ParametricEqAudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

@RunWith(JUnit4::class)
class ParametricEqAudioProcessorTest {

    @Test
    fun peakingAndShelfBiquadResponsesAreAccurate() {
        val bands = listOf(
            ParametricEqBand(0, true, EqFilterType.LOW_SHELF, 80f, 6.0f, 0.71f),
            ParametricEqBand(1, true, EqFilterType.PEAKING, 1000f, 6.0f, 1.5f),
            ParametricEqBand(2, true, EqFilterType.PEAKING, 3000f, 0f, 1.0f),
            ParametricEqBand(3, true, EqFilterType.PEAKING, 6000f, 0f, 1.0f),
            ParametricEqBand(4, true, EqFilterType.HIGH_SHELF, 10000f, -6.0f, 0.71f)
        )

        val peakAt1k = ParametricEqAudioProcessor.computeBandResponseDb(bands[1], 1000.0, 48000.0)
        assertEquals(6.0, peakAt1k, 0.05)

        val lowShelfAt20 = ParametricEqAudioProcessor.computeBandResponseDb(bands[0], 20.0, 48000.0)
        val lowShelfAt10k = ParametricEqAudioProcessor.computeBandResponseDb(bands[0], 10000.0, 48000.0)
        assertTrue("Low shelf should boost sub-bass near +6 dB, was $lowShelfAt20", lowShelfAt20 > 5.5)
        assertTrue("Low shelf should be flat at 10kHz, was $lowShelfAt10k", kotlin.math.abs(lowShelfAt10k) < 0.1)

        val highShelfAt18k = ParametricEqAudioProcessor.computeBandResponseDb(bands[4], 18000.0, 48000.0)
        val highShelfAt100 = ParametricEqAudioProcessor.computeBandResponseDb(bands[4], 100.0, 48000.0)
        assertTrue("High shelf should attenuate 18kHz near -6 dB, was $highShelfAt18k", highShelfAt18k < -5.2)
        assertTrue("High shelf should be flat at 100Hz, was $highShelfAt100", kotlin.math.abs(highShelfAt100) < 0.1)
    }

    @Test
    fun preAmpOffsetsCombinedResponseAndAutoHeadroomCalculatesPeak() {
        val bands = ParametricEqDefaults.defaultBands().mapIndexed { index, band ->
            if (index == 0) band.copy(gainDb = 6.5f)
            else if (index == 3) band.copy(gainDb = 4.0f)
            else band
        }

        val recommendedPreAmp = ParametricEqDefaults.calculateRecommendedPreAmp(bands)
        assertEquals(-6.5f, recommendedPreAmp, 0.01f)

        val flatWithPreAmp = ParametricEqConfig(
            enabled = true,
            preAmpDb = -4.5f,
            bands = ParametricEqDefaults.defaultBands()
        )
        assertEquals(-4.5, ParametricEqAudioProcessor.computeCombinedResponseDb(flatWithPreAmp, 1000.0), 0.01)
    }

    @Test
    fun audioProcessorAppliesPreAmpAndEqToPcm16AndBypassWorks() {
        val processor = ParametricEqAudioProcessor()
        val sampleRate = 48000
        val format = AudioProcessor.AudioFormat(sampleRate, 1, C.ENCODING_PCM_16BIT)
        processor.configure(format)
        processor.flush()

        // Generate 1 kHz sine wave at 0.25 amplitude
        val sampleCount = 2048
        val inputBuffer = ByteBuffer.allocateDirect(sampleCount * 2).order(ByteOrder.nativeOrder())
        for (i in 0 until sampleCount) {
            val s = (0.25 * sin(2.0 * PI * 1000.0 * i / sampleRate) * 32768.0).toInt().toShort()
            inputBuffer.putShort(s)
        }
        inputBuffer.flip()

        // 1) Bypass when disabled -> bit-identical output
        processor.updateConfig(ParametricEqConfig(enabled = false, preAmpDb = 6f))
        processor.queueInput(inputBuffer.duplicate().order(ByteOrder.nativeOrder()))
        val bypassOut = processor.getOutput().order(ByteOrder.nativeOrder())
        val inputRms = computePcm16Rms(inputBuffer.duplicate().order(ByteOrder.nativeOrder()))
        val bypassRms = computePcm16Rms(bypassOut)
        assertEquals(inputRms, bypassRms, 1e-6)

        // 2) Enabled with +6 dB Pre-Amp -> roughly 2x RMS amplitude
        processor.updateConfig(
            ParametricEqConfig(
                enabled = true,
                preAmpDb = 6.0f,
                bands = ParametricEqDefaults.defaultBands()
            )
        )
        processor.queueInput(inputBuffer.duplicate().order(ByteOrder.nativeOrder()))
        val boostedOut = processor.getOutput().order(ByteOrder.nativeOrder())
        val boostedRms = computePcm16Rms(boostedOut)
        val ratio = boostedRms / inputRms
        assertTrue("Expected ~2.0x RMS for +6 dB Pre-Amp, got $ratio", ratio in 1.9..2.1)
    }

    private fun computePcm16Rms(buffer: ByteBuffer): Double {
        var sumSq = 0.0
        var count = 0
        while (buffer.remaining() >= 2) {
            val v = buffer.short.toDouble() / 32768.0
            sumSq += v * v
            count++
        }
        return if (count > 0) sqrt(sumSq / count) else 0.0
    }
}
