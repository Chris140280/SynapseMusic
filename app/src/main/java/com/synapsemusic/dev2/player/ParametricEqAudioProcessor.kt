package com.synapsemusic.dev2.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.synapsemusic.dev2.model.EqFilterType
import com.synapsemusic.dev2.model.ParametricEqBand
import com.synapsemusic.dev2.model.ParametricEqConfig
import com.synapsemusic.dev2.model.ParametricEqDefaults
import com.synapsemusic.dev2.model.ToneEqConfig
import com.synapsemusic.dev2.model.ToneEqDefaults
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

data class BiquadCoefficients(
    val b0: Double,
    val b1: Double,
    val b2: Double,
    val a1: Double,
    val a2: Double
) {
    fun magnitudeSquaredAt(omega: Double): Double {
        val cos1 = cos(omega)
        val sin1 = sin(omega)
        val cos2 = cos(2.0 * omega)
        val sin2 = sin(2.0 * omega)

        val numReal = b0 + b1 * cos1 + b2 * cos2
        val numImag = b1 * sin1 + b2 * sin2
        val denReal = 1.0 + a1 * cos1 + a2 * cos2
        val denImag = a1 * sin1 + a2 * sin2

        val numMag2 = numReal * numReal + numImag * numImag
        val denMag2 = (denReal * denReal + denImag * denImag).coerceAtLeast(1e-24)
        return numMag2 / denMag2
    }

    companion object {
        val UNITY = BiquadCoefficients(1.0, 0.0, 0.0, 0.0, 0.0)

        fun fromBand(band: ParametricEqBand, sampleRateHz: Double): BiquadCoefficients {
            if (!band.enabled || abs(band.gainDb) < 0.01f || sampleRateHz <= 0.0) {
                return UNITY
            }

            val nyquistSafeMax = (sampleRateHz * 0.45).coerceAtLeast(100.0)
            val f0 = band.frequencyHz.toDouble().coerceIn(10.0, nyquistSafeMax)
            val q = band.qFactor.toDouble().coerceIn(0.1, 18.0)
            val a = 10.0.pow(band.gainDb.toDouble() / 40.0)
            val omega0 = 2.0 * PI * f0 / sampleRateHz
            val cosW = cos(omega0)
            val sinW = sin(omega0)
            val alpha = sinW / (2.0 * q)

            val b0: Double
            val b1: Double
            val b2: Double
            val a0: Double
            val a1: Double
            val a2: Double

            when (band.filterType) {
                EqFilterType.PEAKING -> {
                    b0 = 1.0 + alpha * a
                    b1 = -2.0 * cosW
                    b2 = 1.0 - alpha * a
                    a0 = 1.0 + alpha / a
                    a1 = -2.0 * cosW
                    a2 = 1.0 - alpha / a
                }
                EqFilterType.LOW_SHELF -> {
                    val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                    b0 = a * ((a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha)
                    b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW)
                    b2 = a * ((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha)
                    a0 = (a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha
                    a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW)
                    a2 = (a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha
                }
                EqFilterType.HIGH_SHELF -> {
                    val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                    b0 = a * ((a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha)
                    b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW)
                    b2 = a * ((a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha)
                    a0 = (a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha
                    a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW)
                    a2 = (a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha
                }
            }

            return BiquadCoefficients(
                b0 = b0 / a0,
                b1 = b1 / a0,
                b2 = b2 / a0,
                a1 = a1 / a0,
                a2 = a2 / a0
            )
        }
    }
}

@OptIn(UnstableApi::class)
class ParametricEqAudioProcessor : BaseAudioProcessor() {

    private val configRef = AtomicReference(ParametricEqConfig())
    private var appliedConfig: ParametricEqConfig? = null

    private val toneConfigRef = AtomicReference(ToneEqConfig())
    private var appliedToneConfig: ToneEqConfig? = null

    private var preAmpLinear: Double = 1.0
    private var coeffs: Array<BiquadCoefficients> = Array(ParametricEqDefaults.BAND_COUNT) { BiquadCoefficients.UNITY }

    // Tone stage: [0] = Bass (Low-Shelf), [1] = Treble (High-Shelf), [2..11] = grafische EQ-Bänder
    private var volumeLinear: Double = 1.0
    private var toneCoeffs: Array<BiquadCoefficients> = Array(TONE_STAGE_COUNT) { BiquadCoefficients.UNITY }

    // Transposed Direct Form II delay states: [band][channel]
    private var z1: Array<DoubleArray> = Array(ParametricEqDefaults.BAND_COUNT) { DoubleArray(2) }
    private var z2: Array<DoubleArray> = Array(ParametricEqDefaults.BAND_COUNT) { DoubleArray(2) }
    private var toneZ1: Array<DoubleArray> = Array(TONE_STAGE_COUNT) { DoubleArray(2) }
    private var toneZ2: Array<DoubleArray> = Array(TONE_STAGE_COUNT) { DoubleArray(2) }

    fun updateConfig(config: ParametricEqConfig) {
        configRef.set(config)
    }

    fun getConfig(): ParametricEqConfig = configRef.get()

    fun updateToneConfig(config: ToneEqConfig) {
        toneConfigRef.set(config)
    }

    fun getToneConfig(): ToneEqConfig = toneConfigRef.get()

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val encoding = inputAudioFormat.encoding
        val supported = encoding == C.ENCODING_PCM_16BIT ||
            encoding == C.ENCODING_PCM_24BIT ||
            encoding == C.ENCODING_PCM_32BIT ||
            encoding == C.ENCODING_PCM_FLOAT

        if (!supported || inputAudioFormat.channelCount <= 0 || inputAudioFormat.sampleRate <= 0) {
            return AudioProcessor.AudioFormat.NOT_SET
        }

        ensureStateCapacity(inputAudioFormat.channelCount)
        recomputeCoefficients(configRef.get(), inputAudioFormat.sampleRate.toDouble())
        recomputeToneCoefficients(toneConfigRef.get(), inputAudioFormat.sampleRate.toDouble())
        return inputAudioFormat
    }

    override fun onFlush() {
        resetStates()
        if (inputAudioFormat != AudioProcessor.AudioFormat.NOT_SET) {
            recomputeCoefficients(configRef.get(), inputAudioFormat.sampleRate.toDouble())
            recomputeToneCoefficients(toneConfigRef.get(), inputAudioFormat.sampleRate.toDouble())
        }
    }

    override fun onReset() {
        resetStates()
        appliedConfig = null
        appliedToneConfig = null
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val currentConfig = configRef.get()
        if (currentConfig !== appliedConfig) {
            recomputeCoefficients(currentConfig, inputAudioFormat.sampleRate.toDouble())
        }
        val currentToneConfig = toneConfigRef.get()
        if (currentToneConfig !== appliedToneConfig) {
            recomputeToneCoefficients(currentToneConfig, inputAudioFormat.sampleRate.toDouble())
        }

        val outBuffer = replaceOutputBuffer(remaining)
        outBuffer.order(ByteOrder.nativeOrder())

        if ((!currentConfig.enabled || isUnityConfig(currentConfig)) &&
            (!currentToneConfig.enabled || isUnityToneConfig(currentToneConfig))
        ) {
            outBuffer.put(inputBuffer)
            outBuffer.flip()
            return
        }

        val channels = inputAudioFormat.channelCount
        ensureStateCapacity(channels)

        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> processPcm16(inputBuffer, outBuffer, channels)
            C.ENCODING_PCM_FLOAT -> processPcmFloat(inputBuffer, outBuffer, channels)
            C.ENCODING_PCM_24BIT -> processPcm24(inputBuffer, outBuffer, channels)
            C.ENCODING_PCM_32BIT -> processPcm32(inputBuffer, outBuffer, channels)
            else -> outBuffer.put(inputBuffer)
        }

        outBuffer.flip()
    }

    private fun processPcm16(input: ByteBuffer, output: ByteBuffer, channels: Int) {
        while (input.remaining() >= 2 * channels) {
            for (ch in 0 until channels) {
                val sample = input.short.toDouble() / 32768.0
                val processed = processSample(sample, ch)
                val outShort = (processed * 32768.0).toInt().coerceIn(-32768, 32767).toShort()
                output.putShort(outShort)
            }
        }
    }

    private fun processPcmFloat(input: ByteBuffer, output: ByteBuffer, channels: Int) {
        while (input.remaining() >= 4 * channels) {
            for (ch in 0 until channels) {
                val sample = input.float.toDouble()
                val processed = processSample(sample, ch)
                output.putFloat(processed.toFloat())
            }
        }
    }

    private fun processPcm24(input: ByteBuffer, output: ByteBuffer, channels: Int) {
        val isLittleEndian = input.order() == ByteOrder.LITTLE_ENDIAN
        while (input.remaining() >= 3 * channels) {
            for (ch in 0 until channels) {
                val b0 = input.get().toInt() and 0xFF
                val b1 = input.get().toInt() and 0xFF
                val b2 = input.get().toInt() and 0xFF
                val raw = if (isLittleEndian) {
                    (b2 shl 24) or (b1 shl 16) or (b0 shl 8)
                } else {
                    (b0 shl 24) or (b1 shl 16) or (b2 shl 8)
                }
                val sample = (raw shr 8).toDouble() / 8388608.0
                val processed = processSample(sample, ch)
                val outInt = (processed * 8388608.0).toInt().coerceIn(-8388608, 8388607)
                if (isLittleEndian) {
                    output.put((outInt and 0xFF).toByte())
                    output.put(((outInt shr 8) and 0xFF).toByte())
                    output.put(((outInt shr 16) and 0xFF).toByte())
                } else {
                    output.put(((outInt shr 16) and 0xFF).toByte())
                    output.put(((outInt shr 8) and 0xFF).toByte())
                    output.put((outInt and 0xFF).toByte())
                }
            }
        }
    }

    private fun processPcm32(input: ByteBuffer, output: ByteBuffer, channels: Int) {
        while (input.remaining() >= 4 * channels) {
            for (ch in 0 until channels) {
                val sample = input.int.toDouble() / 2147483648.0
                val processed = processSample(sample, ch)
                val scaled = (processed * 2147483648.0).coerceIn(-2147483648.0, 2147483647.0)
                output.putInt(scaled.toInt())
            }
        }
    }

    private fun processSample(inputSample: Double, channel: Int): Double {
        var x = inputSample * preAmpLinear * volumeLinear
        for (b in 0 until toneCoeffs.size) {
            val c = toneCoeffs[b]
            val z1Arr = toneZ1[b]
            val z2Arr = toneZ2[b]
            val y = c.b0 * x + z1Arr[channel]
            z1Arr[channel] = c.b1 * x - c.a1 * y + z2Arr[channel]
            z2Arr[channel] = c.b2 * x - c.a2 * y
            x = y
        }
        val bandCount = coeffs.size
        for (b in 0 until bandCount) {
            val c = coeffs[b]
            val z1Arr = z1[b]
            val z2Arr = z2[b]
            val y = c.b0 * x + z1Arr[channel]
            z1Arr[channel] = c.b1 * x - c.a1 * y + z2Arr[channel]
            z2Arr[channel] = c.b2 * x - c.a2 * y
            x = y
        }
        return softLimit(x)
    }

    private fun softLimit(x: Double): Double {
        val threshold = 0.98
        val absX = abs(x)
        if (absX <= threshold) return x
        val excess = absX - threshold
        val limited = threshold + (1.0 - threshold) * tanh(excess / (1.0 - threshold))
        return if (x >= 0.0) limited else -limited
    }

    private fun ensureStateCapacity(channels: Int) {
        if (z1.isNotEmpty() && z1[0].size >= channels) {
            if (toneZ1.isNotEmpty() && toneZ1[0].size >= channels) return
        }
        z1 = Array(ParametricEqDefaults.BAND_COUNT) { DoubleArray(channels) }
        z2 = Array(ParametricEqDefaults.BAND_COUNT) { DoubleArray(channels) }
        toneZ1 = Array(TONE_STAGE_COUNT) { DoubleArray(channels) }
        toneZ2 = Array(TONE_STAGE_COUNT) { DoubleArray(channels) }
    }

    private fun resetStates() {
        for (b in z1.indices) {
            z1[b].fill(0.0)
            z2[b].fill(0.0)
        }
        for (b in toneZ1.indices) {
            toneZ1[b].fill(0.0)
            toneZ2[b].fill(0.0)
        }
    }

    private fun recomputeCoefficients(config: ParametricEqConfig, sampleRateHz: Double) {
        appliedConfig = config
        if (!config.enabled) {
            preAmpLinear = 1.0
            for (i in 0 until ParametricEqDefaults.BAND_COUNT) coeffs[i] = BiquadCoefficients.UNITY
            return
        }
        preAmpLinear = 10.0.pow(config.preAmpDb.toDouble() / 20.0)
        for (i in 0 until ParametricEqDefaults.BAND_COUNT) {
            val band = config.bands.getOrNull(i)
            coeffs[i] = if (band != null) {
                BiquadCoefficients.fromBand(band, sampleRateHz)
            } else {
                BiquadCoefficients.UNITY
            }
        }
    }

    private fun recomputeToneCoefficients(config: ToneEqConfig, sampleRateHz: Double) {
        appliedToneConfig = config
        if (!config.enabled) {
            volumeLinear = 1.0
            for (i in 0 until TONE_STAGE_COUNT) toneCoeffs[i] = BiquadCoefficients.UNITY
            return
        }
        volumeLinear = 10.0.pow(config.volumeDb.toDouble() / 20.0)
        toneCoeffs[0] = BiquadCoefficients.fromBand(
            ParametricEqBand(0, true, EqFilterType.LOW_SHELF, ToneEqDefaults.BASS_FREQ_HZ, config.bassDb, ToneEqDefaults.BASS_Q),
            sampleRateHz
        )
        toneCoeffs[1] = BiquadCoefficients.fromBand(
            ParametricEqBand(1, true, EqFilterType.HIGH_SHELF, ToneEqDefaults.TREBLE_FREQ_HZ, config.trebleDb, ToneEqDefaults.TREBLE_Q),
            sampleRateHz
        )
        for (i in 0 until ToneEqDefaults.GRAPHIC_BAND_COUNT) {
            val freq = ToneEqDefaults.GRAPHIC_BAND_FREQS_HZ.getOrNull(i) ?: 1000f
            val gain = config.graphicBands.getOrNull(i) ?: 0f
            toneCoeffs[2 + i] = BiquadCoefficients.fromBand(
                ParametricEqBand(2 + i, true, EqFilterType.PEAKING, freq, gain, ToneEqDefaults.GRAPHIC_BAND_Q),
                sampleRateHz
            )
        }
    }

    private fun isUnityConfig(config: ParametricEqConfig): Boolean {
        if (abs(config.preAmpDb) >= 0.01f) return false
        return config.bands.none { it.enabled && abs(it.gainDb) >= 0.01f }
    }

    private fun isUnityToneConfig(config: ToneEqConfig): Boolean {
        if (abs(config.volumeDb) >= 0.01f) return false
        if (abs(config.bassDb) >= 0.01f) return false
        if (abs(config.trebleDb) >= 0.01f) return false
        return config.graphicBands.none { abs(it) >= 0.01f }
    }

    companion object {
        const val TONE_STAGE_COUNT = 2 + ToneEqDefaults.GRAPHIC_BAND_COUNT

        /**
         * Frequenzgang der Tone-Stufe (Volume + Bass + Treble + grafischer EQ) in dB.
         */
        fun computeToneResponseDb(
            config: ToneEqConfig,
            freqHz: Double,
            sampleRateHz: Double = 48000.0
        ): Double {
            if (!config.enabled) return 0.0
            val omega = 2.0 * PI * freqHz / sampleRateHz
            var totalMag2 = 1.0

            val bass = ParametricEqBand(0, true, EqFilterType.LOW_SHELF, ToneEqDefaults.BASS_FREQ_HZ, config.bassDb, ToneEqDefaults.BASS_Q)
            val treble = ParametricEqBand(1, true, EqFilterType.HIGH_SHELF, ToneEqDefaults.TREBLE_FREQ_HZ, config.trebleDb, ToneEqDefaults.TREBLE_Q)
            totalMag2 *= BiquadCoefficients.fromBand(bass, sampleRateHz).magnitudeSquaredAt(omega)
            totalMag2 *= BiquadCoefficients.fromBand(treble, sampleRateHz).magnitudeSquaredAt(omega)
            for (i in 0 until ToneEqDefaults.GRAPHIC_BAND_COUNT) {
                val freq = ToneEqDefaults.GRAPHIC_BAND_FREQS_HZ.getOrNull(i) ?: 1000f
                val gain = config.graphicBands.getOrNull(i) ?: 0f
                val band = ParametricEqBand(2 + i, true, EqFilterType.PEAKING, freq, gain, ToneEqDefaults.GRAPHIC_BAND_Q)
                totalMag2 *= BiquadCoefficients.fromBand(band, sampleRateHz).magnitudeSquaredAt(omega)
            }
            val eqDb = 10.0 * log10(totalMag2.coerceAtLeast(1e-24))
            return (config.volumeDb + eqDb).coerceIn(-60.0, 30.0)
        }

        fun computeCombinedResponseDb(
            config: ParametricEqConfig,
            freqHz: Double,
            sampleRateHz: Double = 48000.0
        ): Double {
            if (!config.enabled) return 0.0
            val omega = 2.0 * PI * freqHz / sampleRateHz
            var totalMag2 = 1.0
            for (band in config.bands) {
                val c = BiquadCoefficients.fromBand(band, sampleRateHz)
                totalMag2 *= c.magnitudeSquaredAt(omega)
            }
            val eqDb = 10.0 * log10(totalMag2.coerceAtLeast(1e-24))
            return (config.preAmpDb + eqDb).coerceIn(-30.0, 30.0)
        }

        fun computeBandResponseDb(
            band: ParametricEqBand,
            freqHz: Double,
            sampleRateHz: Double = 48000.0
        ): Double {
            val omega = 2.0 * PI * freqHz / sampleRateHz
            val c = BiquadCoefficients.fromBand(band, sampleRateHz)
            return (10.0 * log10(c.magnitudeSquaredAt(omega).coerceAtLeast(1e-24))).coerceIn(-30.0, 30.0)
        }
    }
}
