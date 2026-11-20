package dev.chf.synapsemusic.data.preferences

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import dev.chf.synapsemusic.model.MusicFolder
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
            val uri = Uri.parse(folder.uriString)
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            context.contentResolver.releasePersistableUriPermission(uri, flags)
        } catch (_: Exception) {}
    }

    fun setFilterEnabled(enabled: Boolean) {
        _isFilterEnabled.value = enabled
        prefs.edit().putBoolean(KEY_FILTER_ENABLED, enabled).apply()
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
        prefs.edit().putString(KEY_FOLDERS_JSON, jsonArray.toString()).apply()
    }

    companion object {
        private const val KEY_FOLDERS_JSON = "selected_music_folders"
        private const val KEY_FILTER_ENABLED = "filter_by_folders_enabled"
    }
}
