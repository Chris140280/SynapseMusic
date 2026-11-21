package dev.chf.synapsemusic.player

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.Equalizer
import android.util.Log

class EqualizerManager(context: Context) {
    private var equalizer: Equalizer? = null
    private val TAG = "EqualizerManager"
    private val prefs: SharedPreferences = context.getSharedPreferences("synapse_equalizer_prefs", Context.MODE_PRIVATE)

    var isEnabled: Boolean
        get() = prefs.getBoolean(PREF_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(PREF_ENABLED, value).apply()
            try {
                equalizer?.enabled = value
            } catch (e: Exception) {
                Log.e(TAG, "Error setting equalizer enabled state", e)
            }
        }

    private var _currentPreset: Int
        get() = prefs.getInt(PREF_PRESET, -1)
        set(value) {
            prefs.edit().putInt(PREF_PRESET, value).apply()
        }

    val currentPreset: Int get() = _currentPreset

    fun initialize(audioSessionId: Int) {
        try {
            release()
            if (audioSessionId < 0) return

            val eq = Equalizer(0, audioSessionId)
            equalizer = eq
            eq.enabled = isEnabled

            val numBands = eq.numberOfBands.toInt()
            val preset = _currentPreset

            if (preset >= 0 && preset < eq.numberOfPresets.toInt()) {
                try {
                    eq.usePreset(preset.toShort())
                } catch (e: Exception) {
                    Log.e(TAG, "Error applying preset $preset", e)
                }
            } else {
                for (i in 0 until numBands) {
                    val savedGain = getBandLevel(i)
                    setBandLevelInternal(i, savedGain)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize Equalizer with sessionId: $audioSessionId", e)
        }
    }

    fun getNumberOfBands(): Int {
        return equalizer?.numberOfBands?.toInt() ?: DEFAULT_BAND_COUNT
    }

    fun getBandLevelRange(): Pair<Float, Float> {
        val range = equalizer?.bandLevelRange
        return if (range != null && range.size >= 2) {
            Pair(range[0] / 100f, range[1] / 100f)
        } else {
            Pair(-15f, 15f)
        }
    }

    fun getCenterFrequencyLabel(bandIndex: Int): String {
        val eq = equalizer
        if (eq != null && bandIndex in 0 until eq.numberOfBands.toInt()) {
            val milliHz = eq.getCenterFreq(bandIndex.toShort())
            val hz = milliHz / 1000
            return if (hz >= 1000) {
                val kHz = hz / 1000f
                if (kHz % 1f == 0f) "${kHz.toInt()} kHz" else "${String.format("%.1f", kHz)} kHz"
            } else {
                "$hz Hz"
            }
        }
        return when (bandIndex) {
            0 -> "60 Hz"
            1 -> "230 Hz"
            2 -> "910 Hz"
            3 -> "3.6 kHz"
            4 -> "14 kHz"
            else -> "Band ${bandIndex + 1}"
        }
    }

    fun getBandLevel(bandIndex: Int): Float {
        val saved = prefs.getFloat(PREF_BAND_PREFIX + bandIndex, Float.NaN)
        if (!saved.isNaN()) return saved

        val eq = equalizer
        if (eq != null && bandIndex in 0 until eq.numberOfBands.toInt()) {
            try {
                return eq.getBandLevel(bandIndex.toShort()) / 100f
            } catch (e: Exception) {
                Log.e(TAG, "Error reading band level", e)
            }
        }
        return 0f
    }

    fun setBandLevel(bandIndex: Int, gainDb: Float) {
        prefs.edit().putFloat(PREF_BAND_PREFIX + bandIndex, gainDb).apply()
        _currentPreset = -1
        setBandLevelInternal(bandIndex, gainDb)
    }

    private fun setBandLevelInternal(bandIndex: Int, gainDb: Float) {
        val eq = equalizer ?: return
        if (bandIndex in 0 until eq.numberOfBands.toInt()) {
            try {
                val range = eq.bandLevelRange
                val minMb = range[0]
                val maxMb = range[1]
                val millibel = (gainDb * 100).toInt().coerceIn(minMb.toInt(), maxMb.toInt())
                eq.setBandLevel(bandIndex.toShort(), millibel.toShort())
            } catch (e: Exception) {
                Log.e(TAG, "Error setting band level for band $bandIndex", e)
            }
        }
    }

    fun getPresets(): List<String> {
        val eq = equalizer
        if (eq != null) {
            val list = mutableListOf<String>()
            for (i in 0 until eq.numberOfPresets.toInt()) {
                try {
                    list.add(eq.getPresetName(i.toShort()))
                } catch (e: Exception) {
                    list.add("Preset ${i + 1}")
                }
            }
            return list
        }
        return listOf("Flach", "Klassik", "Dance", "Hip-Hop", "Jazz", "Pop", "Rock")
    }

    fun usePreset(presetIndex: Int) {
        _currentPreset = presetIndex
        val eq = equalizer
        if (eq != null && presetIndex in 0 until eq.numberOfPresets.toInt()) {
            try {
                eq.usePreset(presetIndex.toShort())
                for (i in 0 until eq.numberOfBands.toInt()) {
                    val levelDb = eq.getBandLevel(i.toShort()) / 100f
                    prefs.edit().putFloat(PREF_BAND_PREFIX + i, levelDb).apply()
                }
                return
            } catch (e: Exception) {
                Log.e(TAG, "Error applying preset $presetIndex on equalizer", e)
            }
        }

        // Fallback preset gains when equalizer instance is null or offloaded
        val defaultPresetGains = getDefaultPresetGains(presetIndex)
        for (i in defaultPresetGains.indices) {
            prefs.edit().putFloat(PREF_BAND_PREFIX + i, defaultPresetGains[i]).apply()
        }
    }

    private fun getDefaultPresetGains(presetIndex: Int): List<Float> {
        return when (presetIndex) {
            0 -> listOf(0f, 0f, 0f, 0f, 0f)            // Flach / Flat
            1 -> listOf(4.8f, 3.6f, 0f, 2.4f, 3.6f)    // Klassik
            2 -> listOf(6f, 0f, 2.4f, 3.6f, 1.2f)      // Dance
            3 -> listOf(5.4f, 3f, 0f, 1.8f, 3f)        // Hip-Hop
            4 -> listOf(3.6f, 2.4f, -1.2f, 2.4f, 4.8f)  // Jazz
            5 -> listOf(-1.2f, 1.8f, 4.8f, 1.8f, -1.2f) // Pop
            6 -> listOf(4.8f, 3f, -1.2f, 2.4f, 4.8f)   // Rock
            else -> listOf(0f, 0f, 0f, 0f, 0f)
        }
    }

    fun resetBands() {
        val count = getNumberOfBands()
        for (i in 0 until count) {
            setBandLevel(i, 0f)
        }
        _currentPreset = -1
    }

    fun release() {
        try {
            equalizer?.release()
        } catch (e: Exception) {
            Log.e(TAG, "Error releasing equalizer", e)
        }
        equalizer = null
    }

    companion object {
        private const val PREF_ENABLED = "eq_enabled"
        private const val PREF_PRESET = "eq_preset"
        private const val PREF_BAND_PREFIX = "eq_band_"
        private const val DEFAULT_BAND_COUNT = 5
    }
}
