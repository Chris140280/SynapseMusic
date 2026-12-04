package com.synapsemusic.dev2.model

import android.os.Bundle
import kotlin.math.max
import kotlin.math.roundToInt

enum class EqFilterType(val label: String, val shortLabel: String) {
    LOW_SHELF("Low-Shelf", "LS"),
    PEAKING("Peaking", "PK"),
    HIGH_SHELF("High-Shelf", "HS")
}

data class ParametricEqBand(
    val index: Int,
    val enabled: Boolean = true,
    val filterType: EqFilterType = EqFilterType.PEAKING,
    val frequencyHz: Float,
    val gainDb: Float = 0f,
    val qFactor: Float = 1.0f
)

data class ParametricEqConfig(
    val enabled: Boolean = true,
    val preAmpDb: Float = 0f,
    val bands: List<ParametricEqBand> = ParametricEqDefaults.defaultBands(),
    val selectedPresetIndex: Int = 0
) {
    fun toBundle(): Bundle {
        return Bundle().apply {
            putBoolean(KEY_ENABLED, enabled)
            putFloat(KEY_PREAMP, preAmpDb)
            putInt(KEY_PRESET, selectedPresetIndex)
            putInt(KEY_BAND_COUNT, bands.size)
            bands.forEachIndexed { idx, band ->
                putBoolean("${KEY_BAND_PREFIX}${idx}_enabled", band.enabled)
                putString("${KEY_BAND_PREFIX}${idx}_type", band.filterType.name)
                putFloat("${KEY_BAND_PREFIX}${idx}_freq", band.frequencyHz)
                putFloat("${KEY_BAND_PREFIX}${idx}_gain", band.gainDb)
                putFloat("${KEY_BAND_PREFIX}${idx}_q", band.qFactor)
            }
        }
    }

    companion object {
        private const val KEY_ENABLED = "peq_enabled"
        private const val KEY_PREAMP = "peq_preamp"
        private const val KEY_PRESET = "peq_preset"
        private const val KEY_BAND_COUNT = "peq_band_count"
        private const val KEY_BAND_PREFIX = "peq_band_"

        fun fromBundle(bundle: Bundle): ParametricEqConfig {
            val defaults = ParametricEqDefaults.defaultBands()
            val count = bundle.getInt(KEY_BAND_COUNT, defaults.size).coerceIn(1, 5)
            val bands = (0 until count).map { idx ->
                val def = defaults[idx]
                val typeName = bundle.getString("${KEY_BAND_PREFIX}${idx}_type", def.filterType.name)
                val filterType = runCatching { EqFilterType.valueOf(typeName) }.getOrDefault(def.filterType)
                ParametricEqBand(
                    index = idx,
                    enabled = bundle.getBoolean("${KEY_BAND_PREFIX}${idx}_enabled", def.enabled),
                    filterType = filterType,
                    frequencyHz = bundle.getFloat("${KEY_BAND_PREFIX}${idx}_freq", def.frequencyHz).coerceIn(20f, 20000f),
                    gainDb = bundle.getFloat("${KEY_BAND_PREFIX}${idx}_gain", def.gainDb).coerceIn(-15f, 15f),
                    qFactor = bundle.getFloat("${KEY_BAND_PREFIX}${idx}_q", def.qFactor).coerceIn(0.3f, 10f)
                )
            }
            return ParametricEqConfig(
                enabled = bundle.getBoolean(KEY_ENABLED, true),
                preAmpDb = bundle.getFloat(KEY_PREAMP, 0f).coerceIn(-15f, 15f),
                bands = bands,
                selectedPresetIndex = bundle.getInt(KEY_PRESET, -1)
            )
        }
    }
}

data class ParametricEqPreset(
    val name: String,
    val preAmpDb: Float,
    val bands: List<ParametricEqBand>
)

object ParametricEqDefaults {
    const val BAND_COUNT = 5
    const val MIN_FREQ_HZ = 20f
    const val MAX_FREQ_HZ = 20000f
    const val MIN_GAIN_DB = -15f
    const val MAX_GAIN_DB = 15f
    const val MIN_Q = 0.3f
    const val MAX_Q = 10f

    fun defaultBands(): List<ParametricEqBand> = listOf(
        ParametricEqBand(0, true, EqFilterType.LOW_SHELF, 60f, 0f, 0.71f),
        ParametricEqBand(1, true, EqFilterType.PEAKING, 230f, 0f, 1.0f),
        ParametricEqBand(2, true, EqFilterType.PEAKING, 910f, 0f, 1.0f),
        ParametricEqBand(3, true, EqFilterType.PEAKING, 3600f, 0f, 1.0f),
        ParametricEqBand(4, true, EqFilterType.HIGH_SHELF, 14000f, 0f, 0.71f)
    )

    val presets: List<ParametricEqPreset> = listOf(
        ParametricEqPreset(
            name = "Flach",
            preAmpDb = 0f,
            bands = defaultBands()
        ),
        ParametricEqPreset(
            name = "Heavy Metal 🤘",
            preAmpDb = -4.5f,
            bands = listOf(
                ParametricEqBand(0, true, EqFilterType.LOW_SHELF, 65f, 6.5f, 0.71f),
                ParametricEqBand(1, true, EqFilterType.PEAKING, 250f, 3.5f, 1.1f),
                ParametricEqBand(2, true, EqFilterType.PEAKING, 850f, -3.0f, 1.4f),
                ParametricEqBand(3, true, EqFilterType.PEAKING, 3500f, 5.0f, 1.2f),
                ParametricEqBand(4, true, EqFilterType.HIGH_SHELF, 12000f, 6.0f, 0.71f)
            )
        ),
        ParametricEqPreset(
            name = "Bass Boost",
            preAmpDb = -5.5f,
            bands = listOf(
                ParametricEqBand(0, true, EqFilterType.LOW_SHELF, 80f, 7.5f, 0.71f),
                ParametricEqBand(1, true, EqFilterType.PEAKING, 180f, 3.5f, 1.0f),
                ParametricEqBand(2, true, EqFilterType.PEAKING, 910f, 0f, 1.0f),
                ParametricEqBand(3, true, EqFilterType.PEAKING, 3600f, 0f, 1.0f),
                ParametricEqBand(4, true, EqFilterType.HIGH_SHELF, 14000f, 1.0f, 0.71f)
            )
        ),
        ParametricEqPreset(
            name = "Vocal",
            preAmpDb = -2.5f,
            bands = listOf(
                ParametricEqBand(0, true, EqFilterType.LOW_SHELF, 90f, -4.0f, 0.71f),
                ParametricEqBand(1, true, EqFilterType.PEAKING, 300f, -2.0f, 1.2f),
                ParametricEqBand(2, true, EqFilterType.PEAKING, 1800f, 4.0f, 1.1f),
                ParametricEqBand(3, true, EqFilterType.PEAKING, 4200f, 3.5f, 1.4f),
                ParametricEqBand(4, true, EqFilterType.HIGH_SHELF, 12000f, 1.5f, 0.71f)
            )
        ),
        ParametricEqPreset(
            name = "Klassik",
            preAmpDb = -3.0f,
            bands = listOf(
                ParametricEqBand(0, true, EqFilterType.LOW_SHELF, 70f, 3.5f, 0.71f),
                ParametricEqBand(1, true, EqFilterType.PEAKING, 250f, 1.5f, 0.9f),
                ParametricEqBand(2, true, EqFilterType.PEAKING, 1000f, 0f, 1.0f),
                ParametricEqBand(3, true, EqFilterType.PEAKING, 4000f, 2.5f, 1.0f),
                ParametricEqBand(4, true, EqFilterType.HIGH_SHELF, 13000f, 4.0f, 0.71f)
            )
        ),
        ParametricEqPreset(
            name = "Electronic",
            preAmpDb = -4.5f,
            bands = listOf(
                ParametricEqBand(0, true, EqFilterType.LOW_SHELF, 60f, 6.5f, 0.8f),
                ParametricEqBand(1, true, EqFilterType.PEAKING, 220f, -1.5f, 1.2f),
                ParametricEqBand(2, true, EqFilterType.PEAKING, 1000f, 1.5f, 1.0f),
                ParametricEqBand(3, true, EqFilterType.PEAKING, 4500f, 4.0f, 1.1f),
                ParametricEqBand(4, true, EqFilterType.HIGH_SHELF, 12000f, 5.0f, 0.71f)
            )
        ),
        ParametricEqPreset(
            name = "Jazz",
            preAmpDb = -2.5f,
            bands = listOf(
                ParametricEqBand(0, true, EqFilterType.LOW_SHELF, 85f, 3.5f, 0.71f),
                ParametricEqBand(1, true, EqFilterType.PEAKING, 350f, 2.0f, 1.0f),
                ParametricEqBand(2, true, EqFilterType.PEAKING, 1100f, -1.5f, 1.2f),
                ParametricEqBand(3, true, EqFilterType.PEAKING, 3200f, 2.5f, 1.1f),
                ParametricEqBand(4, true, EqFilterType.HIGH_SHELF, 11000f, 4.0f, 0.71f)
            )
        ),
        ParametricEqPreset(
            name = "Rock",
            preAmpDb = -3.5f,
            bands = listOf(
                ParametricEqBand(0, true, EqFilterType.LOW_SHELF, 75f, 5.0f, 0.71f),
                ParametricEqBand(1, true, EqFilterType.PEAKING, 240f, 2.5f, 1.0f),
                ParametricEqBand(2, true, EqFilterType.PEAKING, 950f, -2.0f, 1.3f),
                ParametricEqBand(3, true, EqFilterType.PEAKING, 3600f, 3.5f, 1.1f),
                ParametricEqBand(4, true, EqFilterType.HIGH_SHELF, 12000f, 4.5f, 0.71f)
            )
        )
    )

    fun calculateRecommendedPreAmp(bands: List<ParametricEqBand>): Float {
        val peakGain = bands
            .filter { it.enabled && it.gainDb > 0f }
            .maxOfOrNull { it.gainDb } ?: 0f
        return -max(0f, peakGain).coerceIn(0f, 15f)
    }

    fun formatFrequency(freqHz: Float): String {
        val rounded = freqHz.roundToInt()
        return if (rounded >= 1000) {
            val kHz = freqHz / 1000f
            if (kHz >= 10f) "${kHz.roundToInt()} kHz"
            else String.format(java.util.Locale.US, "%.1f kHz", kHz)
        } else {
            "$rounded Hz"
        }
    }
}
