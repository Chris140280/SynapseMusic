package com.synapsemusic.dev2.data.preferences

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.core.content.edit
import androidx.core.net.toUri
import com.synapsemusic.dev2.model.MusicFolder
import com.synapsemusic.dev2.ui.theme.AppColorTheme
import com.synapsemusic.dev2.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class MusicFolderPreferences(private val context: Context) {

    private val prefs = context.getSharedPreferences("synapse_music_folders", Context.MODE_PRIVATE)

    private val _folders = MutableStateFlow<List<MusicFolder>>(loadFolders())
    val folders: StateFlow<List<MusicFolder>> = _folders.asStateFlow()

    private val _isFilterEnabled = MutableStateFlow(prefs.getBoolean(KEY_FILTER_ENABLED, false))
    val isFilterEnabled: StateFlow<Boolean> = _isFilterEnabled.asStateFlow()

    private val _isAutoFetchMetadataEnabled = MutableStateFlow(prefs.getBoolean(KEY_AUTO_FETCH_METADATA, true))
    val isAutoFetchMetadataEnabled: StateFlow<Boolean> = _isAutoFetchMetadataEnabled.asStateFlow()

    private val _colorTheme = MutableStateFlow(
        try {
            AppColorTheme.valueOf(prefs.getString(KEY_COLOR_THEME, AppColorTheme.PURPLE.name) ?: AppColorTheme.PURPLE.name)
        } catch (_: Exception) {
            AppColorTheme.PURPLE
        }
    )
    val colorTheme: StateFlow<AppColorTheme> = _colorTheme.asStateFlow()

    private val _themeMode = MutableStateFlow(
        try {
            AppThemeMode.valueOf(prefs.getString(KEY_THEME_MODE, AppThemeMode.DARK.name) ?: AppThemeMode.DARK.name)
        } catch (_: Exception) {
            AppThemeMode.DARK
        }
    )
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _bitPerfectEnabled = MutableStateFlow(prefs.getBoolean(KEY_BIT_PERFECT, true))
    val bitPerfectEnabled: StateFlow<Boolean> = _bitPerfectEnabled.asStateFlow()

    private val _pauseOnUnplug = MutableStateFlow(prefs.getBoolean(KEY_PAUSE_ON_UNPLUG, true))
    val pauseOnUnplug: StateFlow<Boolean> = _pauseOnUnplug.asStateFlow()

    private val _highResOffload = MutableStateFlow(prefs.getBoolean(KEY_HIGH_RES_OFFLOAD, false))
    val highResOffload: StateFlow<Boolean> = _highResOffload.asStateFlow()

    fun setAutoFetchMetadataEnabled(enabled: Boolean) {
        _isAutoFetchMetadataEnabled.value = enabled
        prefs.edit { putBoolean(KEY_AUTO_FETCH_METADATA, enabled) }
    }

    fun setColorTheme(theme: AppColorTheme) {
        _colorTheme.value = theme
        prefs.edit { putString(KEY_COLOR_THEME, theme.name) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        _themeMode.value = mode
        prefs.edit { putString(KEY_THEME_MODE, mode.name) }
    }

    fun setBitPerfectEnabled(enabled: Boolean) {
        _bitPerfectEnabled.value = enabled
        prefs.edit { putBoolean(KEY_BIT_PERFECT, enabled) }
    }

    fun setPauseOnUnplug(enabled: Boolean) {
        _pauseOnUnplug.value = enabled
        prefs.edit { putBoolean(KEY_PAUSE_ON_UNPLUG, enabled) }
    }

    fun setHighResOffload(enabled: Boolean) {
        _highResOffload.value = enabled
        prefs.edit { putBoolean(KEY_HIGH_RES_OFFLOAD, enabled) }
    }

    fun addFolderUri(uri: Uri): MusicFolder? {
        try {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
        } catch (_: Exception) {}

        val newFolder = FolderUriHelper.createMusicFolder(context, uri)
        addFolder(newFolder)
        return newFolder
    }

    fun addFolder(folder: MusicFolder) {
        val current = _folders.value.toMutableList()
        val exists = current.any {
            it.uriString == folder.uriString ||
                    (it.resolvedPath.isNotBlank() && it.resolvedPath.equals(folder.resolvedPath, ignoreCase = true))
        }
        if (!exists) {
            current.add(folder)
            saveFolders(current)
            _folders.value = current
            setFilterEnabled(true)
        }
    }

    fun removeFolder(folder: MusicFolder) {
        val current = _folders.value.toMutableList()
        current.removeAll { it.uriString == folder.uriString || it.resolvedPath == folder.resolvedPath }
        saveFolders(current)
        _folders.value = current

        if (current.isEmpty()) {
            setFilterEnabled(false)
        }

        try {
            val uri = folder.uriString.toUri()
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            context.contentResolver.releasePersistableUriPermission(uri, flags)
        } catch (_: Exception) {}
    }

    fun setFilterEnabled(enabled: Boolean) {
        _isFilterEnabled.value = enabled
        prefs.edit { putBoolean(KEY_FILTER_ENABLED, enabled) }
    }

    fun getSuggestedFolders(): List<MusicFolder> {
        val list = mutableListOf<MusicFolder>()
        val extStorage = Environment.getExternalStorageDirectory()

        val musicDir = File(extStorage, "Music")
        if (musicDir.exists()) {
            list.add(
                MusicFolder(
                    uriString = Uri.fromFile(musicDir).toString(),
                    displayName = "Music",
                    resolvedPath = musicDir.absolutePath
                )
            )
        }

        val downloadDir = File(extStorage, "Download")
        if (downloadDir.exists()) {
            list.add(
                MusicFolder(
                    uriString = Uri.fromFile(downloadDir).toString(),
                    displayName = "Download",
                    resolvedPath = downloadDir.absolutePath
                )
            )
        }

        return list
    }

    private fun loadFolders(): List<MusicFolder> {
        val jsonString = prefs.getString(KEY_FOLDERS_JSON, null) ?: return emptyList()
        val result = mutableListOf<MusicFolder>()
        try {
            val jsonArray = JSONArray(jsonString)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                result.add(
                    MusicFolder(
                        uriString = obj.optString("uriString", ""),
                        displayName = obj.optString("displayName", "Musikordner"),
                        resolvedPath = obj.optString("resolvedPath", "")
                    )
                )
            }
        } catch (_: Exception) {}
        return result
    }

    private fun saveFolders(folders: List<MusicFolder>) {
        val jsonArray = JSONArray()
        for (folder in folders) {
            val obj = JSONObject().apply {
                put("uriString", folder.uriString)
                put("displayName", folder.displayName)
                put("resolvedPath", folder.resolvedPath)
            }
            jsonArray.put(obj)
        }
        prefs.edit { putString(KEY_FOLDERS_JSON, jsonArray.toString()) }
    }

    companion object {
        private const val KEY_FOLDERS_JSON = "selected_music_folders"
        private const val KEY_FILTER_ENABLED = "filter_by_folders_enabled"
        private const val KEY_AUTO_FETCH_METADATA = "auto_fetch_metadata_enabled"
        private const val KEY_COLOR_THEME = "app_color_theme"
        private const val KEY_THEME_MODE = "app_theme_mode"
        private const val KEY_BIT_PERFECT = "audio_bit_perfect"
        private const val KEY_PAUSE_ON_UNPLUG = "audio_pause_on_unplug"
        private const val KEY_HIGH_RES_OFFLOAD = "audio_high_res_offload"
    }
}
