package dev.chf.synapsemusic.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import dev.chf.synapsemusic.player.EqualizerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val equalizerManager = EqualizerManager(application)

    private val _isEqualizerEnabled = MutableStateFlow(equalizerManager.isEnabled)
    val isEqualizerEnabled: StateFlow<Boolean> = _isEqualizerEnabled.asStateFlow()

    private val _bandLevels = MutableStateFlow(
        List(equalizerManager.getNumberOfBands()) { i -> equalizerManager.getBandLevel(i) }
    )
    val bandLevels: StateFlow<List<Float>> = _bandLevels.asStateFlow()

    private val _bandLabels = MutableStateFlow(
        List(equalizerManager.getNumberOfBands()) { i -> equalizerManager.getCenterFrequencyLabel(i) }
    )
    val bandLabels: StateFlow<List<String>> = _bandLabels.asStateFlow()

    private val _selectedPreset = MutableStateFlow(equalizerManager.currentPreset)
    val selectedPreset: StateFlow<Int> = _selectedPreset.asStateFlow()

    val presets: List<String> = equalizerManager.getPresets()

    fun setEqualizerEnabled(enabled: Boolean, onCommand: (Boolean) -> Unit) {
        _isEqualizerEnabled.value = enabled
        equalizerManager.isEnabled = enabled
        onCommand(enabled)
    }

    fun setBandLevel(bandIndex: Int, gainDb: Float, onCommand: (Int, Float) -> Unit) {
        val list = _bandLevels.value.toMutableList()
        if (bandIndex in list.indices) {
            list[bandIndex] = gainDb
            _bandLevels.value = list
            _selectedPreset.value = -1
            equalizerManager.setBandLevel(bandIndex, gainDb)
            onCommand(bandIndex, gainDb)
        }
    }

    fun setPreset(presetIndex: Int, onCommand: (Int) -> Unit) {
        _selectedPreset.value = presetIndex
        equalizerManager.usePreset(presetIndex)
        val numBands = equalizerManager.getNumberOfBands()
        _bandLevels.value = List(numBands) { i -> equalizerManager.getBandLevel(i) }
        onCommand(presetIndex)
    }

    fun resetBands(onCommand: () -> Unit) {
        equalizerManager.resetBands()
        _selectedPreset.value = -1
        val numBands = equalizerManager.getNumberOfBands()
        _bandLevels.value = List(numBands) { 0f }
        onCommand()
    }
}
