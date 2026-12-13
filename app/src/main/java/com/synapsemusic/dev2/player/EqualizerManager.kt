package com.synapsemusic.dev2.player

import android.content.Context
import android.content.SharedPreferences
import com.synapsemusic.dev2.model.EqFilterType
import com.synapsemusic.dev2.model.ParametricEqBand
import com.synapsemusic.dev2.model.ParametricEqConfig
import com.synapsemusic.dev2.model.ParametricEqDefaults
import com.synapsemusic.dev2.model.ToneEqConfig
import com.synapsemusic.dev2.model.ToneEqDefaults

class EqualizerManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("synapse_equalizer_prefs", Context.MODE_PRIVATE)

    private var processor: ParametricEqAudioProcessor? = null

    fun attachProcessor(audioProcessor: ParametricEqAudioProcessor) {
        processor = audioProcessor
        audioProcessor.updateConfig(loadConfig())
        audioProcessor.updateToneConfig(loadToneConfig())
    }

    fun loadConfig(): ParametricEqConfig {
        val enabled = prefs.getBoolean(PREF_ENABLED, true)
        val preAmpDb = prefs.getFloat(PREF_PREAMP_DB, 0f)
            .coerceIn(ParametricEqDefaults.MIN_GAIN_DB, ParametricEqDefaults.MAX_GAIN_DB)
        val presetIndex = prefs.getInt(PREF_PRESET, 0)

        val defaults = ParametricEqDefaults.defaultBands()
        val bands = defaults.mapIndexed { idx, def ->
            val typeName = prefs.getString("${PREF_PEQ_BAND_PREFIX}${idx}_type", def.filterType.name)
            val filterType = runCatching { EqFilterType.valueOf(typeName ?: def.filterType.name) }
                .getOrDefault(def.filterType)
            val bandEnabled = prefs.getBoolean("${PREF_PEQ_BAND_PREFIX}${idx}_enabled", def.enabled)
            val freqHz = prefs.getFloat("${PREF_PEQ_BAND_PREFIX}${idx}_freq", def.frequencyHz)
                .coerceIn(ParametricEqDefaults.MIN_FREQ_HZ, ParametricEqDefaults.MAX_FREQ_HZ)
            val legacyGain = prefs.getFloat("eq_band_$idx", Float.NaN)
            val gainDb = prefs.getFloat(
                "${PREF_PEQ_BAND_PREFIX}${idx}_gain",
                if (!legacyGain.isNaN()) legacyGain else def.gainDb
            ).coerceIn(ParametricEqDefaults.MIN_GAIN_DB, ParametricEqDefaults.MAX_GAIN_DB)
            val qFactor = prefs.getFloat("${PREF_PEQ_BAND_PREFIX}${idx}_q", def.qFactor)
                .coerceIn(ParametricEqDefaults.MIN_Q, ParametricEqDefaults.MAX_Q)

            ParametricEqBand(
                index = idx,
                enabled = bandEnabled,
                filterType = filterType,
                frequencyHz = freqHz,
                gainDb = gainDb,
                qFactor = qFactor
            )
        }

        return ParametricEqConfig(
            enabled = enabled,
            preAmpDb = preAmpDb,
            bands = bands,
            selectedPresetIndex = presetIndex
        )
    }

    fun saveAndApplyConfig(config: ParametricEqConfig) {
        val editor = prefs.edit()
        editor.putBoolean(PREF_ENABLED, config.enabled)
        editor.putFloat(PREF_PREAMP_DB, config.preAmpDb)
        editor.putInt(PREF_PRESET, config.selectedPresetIndex)

        config.bands.forEachIndexed { idx, band ->
            editor.putBoolean("${PREF_PEQ_BAND_PREFIX}${idx}_enabled", band.enabled)
            editor.putString("${PREF_PEQ_BAND_PREFIX}${idx}_type", band.filterType.name)
            editor.putFloat("${PREF_PEQ_BAND_PREFIX}${idx}_freq", band.frequencyHz)
            editor.putFloat("${PREF_PEQ_BAND_PREFIX}${idx}_gain", band.gainDb)
            editor.putFloat("${PREF_PEQ_BAND_PREFIX}${idx}_q", band.qFactor)
        }
        editor.apply()

        processor?.updateConfig(config)
    }

    fun applyConfigToProcessorOnly(config: ParametricEqConfig) {
        processor?.updateConfig(config)
    }

    fun loadToneConfig(): ToneEqConfig {
        val enabled = prefs.getBoolean(PREF_TONE_ENABLED, true)
        val volumeDb = prefs.getFloat(PREF_TONE_VOLUME_DB, 0f)
            .coerceIn(ToneEqDefaults.MIN_VOLUME_DB, ToneEqDefaults.MAX_VOLUME_DB)
        val bassDb = prefs.getFloat(PREF_TONE_BASS_DB, 0f)
            .coerceIn(ToneEqDefaults.MIN_GAIN_DB, ToneEqDefaults.MAX_GAIN_DB)
        val trebleDb = prefs.getFloat(PREF_TONE_TREBLE_DB, 0f)
            .coerceIn(ToneEqDefaults.MIN_GAIN_DB, ToneEqDefaults.MAX_GAIN_DB)
        val presetIndex = prefs.getInt(PREF_TONE_GEQ_PRESET, 0)

        val bands = (0 until ToneEqDefaults.GRAPHIC_BAND_COUNT).map { idx ->
            prefs.getFloat("$PREF_TONE_GEQ_BAND_PREFIX$idx", 0f)
                .coerceIn(ToneEqDefaults.MIN_GAIN_DB, ToneEqDefaults.MAX_GAIN_DB)
        }

        return ToneEqConfig(
            enabled = enabled,
            volumeDb = volumeDb,
            bassDb = bassDb,
            trebleDb = trebleDb,
            graphicBands = bands,
            graphicPresetIndex = presetIndex
        )
    }

    fun saveAndApplyToneConfig(config: ToneEqConfig) {
        val editor = prefs.edit()
        editor.putBoolean(PREF_TONE_ENABLED, config.enabled)
        editor.putFloat(PREF_TONE_VOLUME_DB, config.volumeDb)
        editor.putFloat(PREF_TONE_BASS_DB, config.bassDb)
        editor.putFloat(PREF_TONE_TREBLE_DB, config.trebleDb)
        editor.putInt(PREF_TONE_GEQ_PRESET, config.graphicPresetIndex)
        config.graphicBands.forEachIndexed { idx, gain ->
            editor.putFloat("$PREF_TONE_GEQ_BAND_PREFIX$idx", gain)
        }
        editor.apply()

        processor?.updateToneConfig(config)
    }

    fun applyToneConfigToProcessorOnly(config: ToneEqConfig) {
        processor?.updateToneConfig(config)
    }

    /**
     * true, wenn EQ- oder Tone-DSP tatsächlich das Signal verändert.
     * Bei aktivem DSP darf kein Audio-Offload genutzt werden, da dieser die
     * AudioProcessor-Kette im AudioSink umgeht.
     */
    fun hasActiveDsp(): Boolean {
        val peq = loadConfig()
        val peqActive = peq.enabled && (
            kotlin.math.abs(peq.preAmpDb) >= 0.01f ||
                peq.bands.any { it.enabled && kotlin.math.abs(it.gainDb) >= 0.01f }
            )
        val tone = loadToneConfig()
        val toneActive = tone.enabled && (
            kotlin.math.abs(tone.volumeDb) >= 0.01f ||
                kotlin.math.abs(tone.bassDb) >= 0.01f ||
                kotlin.math.abs(tone.trebleDb) >= 0.01f ||
                tone.graphicBands.any { kotlin.math.abs(it) >= 0.01f }
            )
        return peqActive || toneActive
    }

    fun release() {
        processor = null
    }

    companion object {
        private const val PREF_ENABLED = "eq_enabled"
        private const val PREF_PRESET = "eq_preset"
        private const val PREF_PREAMP_DB = "peq_preamp_db"
        private const val PREF_PEQ_BAND_PREFIX = "peq_band_"
        private const val PREF_TONE_ENABLED = "tone_enabled"
        private const val PREF_TONE_VOLUME_DB = "tone_volume_db"
        private const val PREF_TONE_BASS_DB = "tone_bass_db"
        private const val PREF_TONE_TREBLE_DB = "tone_treble_db"
        private const val PREF_TONE_GEQ_PRESET = "tone_geq_preset"
        private const val PREF_TONE_GEQ_BAND_PREFIX = "tone_geq_band_"
    }
}
