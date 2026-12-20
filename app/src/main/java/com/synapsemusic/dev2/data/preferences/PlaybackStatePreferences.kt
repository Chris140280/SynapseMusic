package com.synapsemusic.dev2.data.preferences

import android.content.Context
import androidx.core.content.edit
import androidx.media3.common.Player
import org.json.JSONArray

data class SavedPlaybackState(
    val queueMediaIds: List<String>,
    val startIndex: Int,
    val positionMs: Long,
    val shuffleEnabled: Boolean,
    val repeatMode: Int
)

/**
 * Speichert die letzte Wiedergabe-Queue und Position für Playback Resumption
 * (z. B. beim erneuten Einsteigen ins Auto oder Neustart über Android Auto).
 */
class PlaybackStatePreferences(context: Context) {

    private val prefs = context.getSharedPreferences("synapse_playback_state", Context.MODE_PRIVATE)

    fun saveState(
        queueMediaIds: List<String>,
        currentIndex: Int,
        positionMs: Long,
        shuffleEnabled: Boolean,
        repeatMode: Int
    ) {
        if (queueMediaIds.isEmpty()) return

        val safeIndex = currentIndex.coerceIn(0, queueMediaIds.lastIndex)
        val startSlice = (safeIndex - MAX_SAVED_ITEMS / 2).coerceAtLeast(0)
        val endSlice = (startSlice + MAX_SAVED_ITEMS).coerceAtMost(queueMediaIds.size)
        val sliced = queueMediaIds.subList(startSlice, endSlice)
        val adjustedIndex = (safeIndex - startSlice).coerceIn(0, sliced.lastIndex)

        val jsonArray = JSONArray()
        for (id in sliced) {
            jsonArray.put(id)
        }

        prefs.edit {
            putString(KEY_QUEUE_IDS, jsonArray.toString())
            putInt(KEY_CURRENT_INDEX, adjustedIndex)
            putLong(KEY_POSITION_MS, positionMs.coerceAtLeast(0L))
            putBoolean(KEY_SHUFFLE_ENABLED, shuffleEnabled)
            putInt(KEY_REPEAT_MODE, repeatMode)
        }
    }

    fun loadState(): SavedPlaybackState? {
        val raw = prefs.getString(KEY_QUEUE_IDS, null) ?: return null
        val ids = mutableListOf<String>()
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val id = array.optString(i, "")
                if (id.isNotBlank()) ids.add(id)
            }
        } catch (_: Exception) {
            return null
        }
        if (ids.isEmpty()) return null

        val index = prefs.getInt(KEY_CURRENT_INDEX, 0).coerceIn(0, ids.lastIndex)
        val pos = prefs.getLong(KEY_POSITION_MS, 0L).coerceAtLeast(0L)
        val shuffle = prefs.getBoolean(KEY_SHUFFLE_ENABLED, false)
        val repeat = prefs.getInt(KEY_REPEAT_MODE, Player.REPEAT_MODE_OFF)

        return SavedPlaybackState(
            queueMediaIds = ids,
            startIndex = index,
            positionMs = pos,
            shuffleEnabled = shuffle,
            repeatMode = repeat
        )
    }

    companion object {
        private const val MAX_SAVED_ITEMS = 100
        private const val KEY_QUEUE_IDS = "queue_media_ids"
        private const val KEY_CURRENT_INDEX = "current_index"
        private const val KEY_POSITION_MS = "position_ms"
        private const val KEY_SHUFFLE_ENABLED = "shuffle_enabled"
        private const val KEY_REPEAT_MODE = "repeat_mode"
    }
}
