package com.synapsemusic.dev2.model

import android.os.Bundle
import kotlin.math.roundToInt

/**
 * Lautstärke-, Bass-/Höhen-Regler und grafischer 10-Band-Equalizer.
 * Wird als zusätzliche DSP-Stufe vor dem parametrischen EQ angewendet.
 */
data class ToneEqConfig(
    val enabled: Boolean = true,
    val volumeDb: Float = 0f,
    val bassDb: Float = 0f,
    val trebleDb: Float = 0f,
    val graphicBands: List<Float> = List(ToneEqDefaults.GRAPHIC_BAND_COUNT) { 0f },
    val graphicPresetIndex: Int = 0
) {
    fun toBundle(): Bundle {
        return Bundle().apply {
            putBoolean(KEY_ENABLED, enabled)
            putFloat(KEY_VOLUME_DB, volumeDb)
            putFloat(KEY_BASS_DB, bassDb)
            putFloat(KEY_TREBLE_DB, trebleDb)
            putInt(KEY_PRESET, graphicPresetIndex)
            putInt(KEY_BAND_COUNT, graphicBands.size)
            graphicBands.forEachIndexed { idx, gain ->
                putFloat("$KEY_BAND_PREFIX$idx", gain)
            }
        }
    }

    companion object {
        private const val KEY_ENABLED = "tone_enabled"
        private const val KEY_VOLUME_DB = "tone_volume_db"
        private const val KEY_BASS_DB = "tone_bass_db"
        private const val KEY_TREBLE_DB = "tone_treble_db"
        private const val KEY_PRESET = "tone_geq_preset"
        private const val KEY_BAND_COUNT = "tone_geq_band_count"
        private const val KEY_BAND_PREFIX = "tone_geq_band_"

        fun fromBundle(bundle: Bundle): ToneEqConfig {
            val count = bundle.getInt(KEY_BAND_COUNT, ToneEqDefaults.GRAPHIC_BAND_COUNT)
                .coerceIn(1, ToneEqDefaults.GRAPHIC_BAND_COUNT)
            val bands = (0 until count).map { idx ->
                bundle.getFloat("$KEY_BAND_PREFIX$idx", 0f)
                    .coerceIn(ToneEqDefaults.MIN_GAIN_DB, ToneEqDefaults.MAX_GAIN_DB)
            }.toMutableList()
            while (bands.size < ToneEqDefaults.GRAPHIC_BAND_COUNT) bands.add(0f)

            return ToneEqConfig(
                enabled = bundle.getBoolean(KEY_ENABLED, true),
                volumeDb = bundle.getFloat(KEY_VOLUME_DB, 0f)
                    .coerceIn(ToneEqDefaults.MIN_VOLUME_DB, ToneEqDefaults.MAX_VOLUME_DB),
                bassDb = bundle.getFloat(KEY_BASS_DB, 0f)
                    .coerceIn(ToneEqDefaults.MIN_GAIN_DB, ToneEqDefaults.MAX_GAIN_DB),
                trebleDb = bundle.getFloat(KEY_TREBLE_DB, 0f)
                    .coerceIn(ToneEqDefaults.MIN_GAIN_DB, ToneEqDefaults.MAX_GAIN_DB),
                graphicBands = bands,
                graphicPresetIndex = bundle.getInt(KEY_PRESET, -1)
            )
        }
    }
}

data class GraphicEqPreset(
    val name: String,
    val bandGainsDb: List<Float>
)

object ToneEqDefaults {
    const val GRAPHIC_BAND_COUNT = 10
    const val MIN_GAIN_DB = -15f
    const val MAX_GAIN_DB = 15f
    const val MIN_VOLUME_DB = -60f
    const val MAX_VOLUME_DB = 6f

    const val BASS_FREQ_HZ = 100f
    const val TREBLE_FREQ_HZ = 10000f
    const val BASS_Q = 0.71f
    const val TREBLE_Q = 0.71f
    const val GRAPHIC_BAND_Q = 1.2f

    /** ISO-Oktavband-Mittenfrequenzen des grafischen EQ. */
    val GRAPHIC_BAND_FREQS_HZ: List<Float> = listOf(
        31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f
    )

    fun defaultGraphicBands(): List<Float> = List(GRAPHIC_BAND_COUNT) { 0f }

    val graphicPresets: List<GraphicEqPreset> = listOf(
        GraphicEqPreset("Flach", defaultGraphicBands()),
        GraphicEqPreset(
            "Bass-Boost",
            listOf(9f, 8f, 6f, 4f, 2f, 0f, 0f, 0f, 0f, -1f)
        ),
        GraphicEqPreset(
            "Höhen-Boost",
            listOf(-1f, 0f, 0f, 1f, 2f, 3f, 4f, 5f, 6f, 7f)
        ),
        GraphicEqPreset(
            "Vocal",
            listOf(-3f, -2f, 0f, 2f, 4f, 4f, 3f, 1f, 0f, -1f)
        ),
        GraphicEqPreset(
            "Loudness",
            listOf(6f, 5f, 3f, 1f, 0f, 0f, 1f, 2f, 3f, 4f)
        ),
        GraphicEqPreset(
            "Rock",
            listOf(5f, 4f, 2f, 0f, -2f, -2f, 0f, 2f, 3f, 4f)
        )
    )

    fun formatBandFrequency(freqHz: Float): String {
        val rounded = freqHz.roundToInt()
        return if (rounded >= 1000) {
            val kHz = freqHz / 1000f
            if (kHz >= 10f) "${kHz.roundToInt()}k" else String.format(java.util.Locale.US, "%.1fk", kHz)
        } else {
            "$rounded"
        }
    }

    fun formatVolume(volumeDb: Float): String {
        if (volumeDb <= MIN_VOLUME_DB + 0.5f) return "Stumm"
        return String.format(java.util.Locale.US, "%+.0f dB", volumeDb)
    }
}
