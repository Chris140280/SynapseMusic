package com.synapsemusic.dev2.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tracks")
data class TrackEntity(
    @PrimaryKey val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val contentUriString: String,
    val albumArtUriString: String?,
    val path: String,
    val sizeBytes: Long,
    val mimeType: String,
    val format: String,
    val sampleRate: Int,
    val bitDepth: Int,
    val bitrateKbps: Int,
    val isLossless: Boolean,
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val dateAdded: Long = System.currentTimeMillis(),
    val genre: String = "Unbekannt",
    val trackNumber: Int = 0
)
