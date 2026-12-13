package com.synapsemusic.dev2.model

import android.net.Uri

data class Track(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val contentUri: Uri,
    val albumArtUri: Uri?,
    val path: String,
    val sizeBytes: Long,
    val mimeType: String,
    val quality: AudioQuality,
    val genre: String = "Unbekannt",
    val trackNumber: Int = 0
) {
    val isRadio: Boolean
        get() = albumId == RADIO_ALBUM_ID

    companion object {
        const val RADIO_ALBUM_ID = -2L
    }
}

data class Album(
    val id: Long,
    val title: String,
    val artist: String,
    val trackCount: Int,
    val albumArtUri: Uri?,
    val hasHiResTracks: Boolean = false,
    val genre: String = "Unbekannt"
)

data class Artist(
    val id: Long,
    val name: String,
    val trackCount: Int,
    val albumCount: Int,
    val imageUri: Uri? = null
)

data class Genre(
    val name: String,
    val trackCount: Int,
    val albumCount: Int
)
