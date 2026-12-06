package com.synapsemusic.dev2.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.synapsemusic.dev2.SynapseApp
import com.synapsemusic.dev2.model.ParametricEqBand
import com.synapsemusic.dev2.model.ParametricEqConfig
import com.synapsemusic.dev2.model.ParametricEqDefaults
import com.synapsemusic.dev2.player.EqualizerManager
import com.synapsemusic.dev2.ui.theme.AppColorTheme
import com.synapsemusic.dev2.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as SynapseApp
    private val equalizerManager = EqualizerManager(application)

    val isAutoFetchMetadataEnabled: StateFlow<Boolean> = app.repository.isAutoFetchMetadataEnabled
    val autoFetchProgress: StateFlow<String?> = app.repository.autoFetchProgress
    val colorTheme: StateFlow<AppColorTheme> = app.repository.colorTheme
    val themeMode: StateFlow<AppThemeMode> = app.repository.themeMode
    val bitPerfectEnabled: StateFlow<Boolean> = app.repository.bitPerfectEnabled
    val pauseOnUnplug: StateFlow<Boolean> = app.repository.pauseOnUnplug
    val highResOffload: StateFlow<Boolean> = app.repository.highResOffload

    fun setAutoFetchMetadataEnabled(enabled: Boolean) {
        viewModelScope.launch {
            app.repository.setAutoFetchMetadataEnabled(enabled)
        }
    }

    fun setBitPerfectEnabled(enabled: Boolean) {
        app.repository.setBitPerfectEnabled(enabled)
    }

    fun setPauseOnUnplug(enabled: Boolean) {
        app.repository.setPauseOnUnplug(enabled)
    }

    fun setHighResOffload(enabled: Boolean) {
        app.repository.setHighResOffload(enabled)
    }

    fun setColorTheme(theme: AppColorTheme) {
        viewModelScope.launch {
            app.repository.setColorTheme(theme)
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            app.repository.setThemeMode(mode)
        }
    }

    fun fetchAllMissingMetadata() {
        viewModelScope.launch {
            app.repository.autoFetchMissingMetadata()
        }
    }

    private val _parametricEqConfig = MutableStateFlow(equalizerManager.loadConfig())
    val parametricEqConfig: StateFlow<ParametricEqConfig> = _parametricEqConfig.asStateFlow()

    private fun updateAndSync(newConfig: ParametricEqConfig, onSync: (ParametricEqConfig) -> Unit) {
        _parametricEqConfig.value = newConfig
        equalizerManager.saveAndApplyConfig(newConfig)
        onSync(newConfig)
    }

    fun setEqualizerEnabled(enabled: Boolean, onSync: (ParametricEqConfig) -> Unit) {
        updateAndSync(_parametricEqConfig.value.copy(enabled = enabled), onSync)
    }

    fun setPreAmpDb(preAmpDb: Float, onSync: (ParametricEqConfig) -> Unit) {
        val clamped = preAmpDb.coerceIn(ParametricEqDefaults.MIN_GAIN_DB, ParametricEqDefaults.MAX_GAIN_DB)
        updateAndSync(
            _parametricEqConfig.value.copy(
                preAmpDb = clamped,
                selectedPresetIndex = -1
            ),
            onSync
        )
    }

    fun autoAdjustPreAmp(onSync: (ParametricEqConfig) -> Unit) {
        val current = _parametricEqConfig.value
        val recommended = ParametricEqDefaults.calculateRecommendedPreAmp(current.bands)
        updateAndSync(
            current.copy(
                preAmpDb = recommended,
                selectedPresetIndex = -1
            ),
            onSync
        )
    }

    fun updateBand(updatedBand: ParametricEqBand, onSync: (ParametricEqConfig) -> Unit) {
        val current = _parametricEqConfig.value
        val updatedBands = current.bands.map { band ->
            if (band.index == updatedBand.index) updatedBand else band
        }
        updateAndSync(
            current.copy(
                bands = updatedBands,
                selectedPresetIndex = -1
            ),
            onSync
        )
    }

    fun setPreset(presetIndex: Int, onSync: (ParametricEqConfig) -> Unit) {
        val preset = ParametricEqDefaults.presets.getOrNull(presetIndex) ?: return
        val current = _parametricEqConfig.value
        updateAndSync(
            current.copy(
                preAmpDb = preset.preAmpDb,
                bands = preset.bands,
                selectedPresetIndex = presetIndex
            ),
            onSync
        )
    }

    fun resetBands(onSync: (ParametricEqConfig) -> Unit) {
        val current = _parametricEqConfig.value
        updateAndSync(
            current.copy(
                preAmpDb = 0f,
                bands = ParametricEqDefaults.defaultBands(),
                selectedPresetIndex = 0
            ),
            onSync
        )
    }
}
