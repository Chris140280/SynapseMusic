package com.synapsemusic.dev2.player

import android.content.Context
import android.content.SharedPreferences
import com.synapsemusic.dev2.model.EqFilterType
import com.synapsemusic.dev2.model.ParametricEqBand
import com.synapsemusic.dev2.model.ParametricEqConfig
import com.synapsemusic.dev2.model.ParametricEqDefaults

class EqualizerManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("synapse_equalizer_prefs", Context.MODE_PRIVATE)

    private var processor: ParametricEqAudioProcessor? = null

    fun attachProcessor(audioProcessor: ParametricEqAudioProcessor) {
        processor = audioProcessor
        audioProcessor.updateConfig(loadConfig())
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

    fun release() {
        processor = null
    }

    companion object {
        private const val PREF_ENABLED = "eq_enabled"
        private const val PREF_PRESET = "eq_preset"
        private const val PREF_PREAMP_DB = "peq_preamp_db"
        private const val PREF_PEQ_BAND_PREFIX = "peq_band_"
    }
}
