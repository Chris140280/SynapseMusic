package com.synapsemusic.dev2.model

import android.net.Uri
import androidx.core.net.toUri

data class RadioStation(
    val stationuuid: String,
    val name: String,
    val url: String,
    val favicon: String? = null,
    val tags: String = "",
    val country: String = "",
    val codec: String = "MP3",
    val bitrate: Int = 128,
    val votes: Int = 0,
    val isFavorite: Boolean = false
) {
    fun toTrackId(): Long {
        return -(stationuuid.hashCode().toLong() and 0x7FFFFFFFL) - 1000L
    }

    fun toTrack(): Track {
        val cleanTags = tags.split(",")
            .map { it.trim().capitalizeFirst() }
            .filter { it.isNotEmpty() }
            .take(3)
            .joinToString(", ")

        val genreLabel = if (cleanTags.isNotEmpty()) cleanTags else "Web Radio"
        val countryLabel = if (country.isNotBlank()) " • $country" else ""

        val normalizedCodec = codec.ifBlank { "MP3" }.uppercase()
        val streamQuality = AudioQuality(
            format = normalizedCodec,
            sampleRate = 44100,
            bitDepth = 16,
            bitrateKbps = if (bitrate > 0) bitrate else 128,
            isLossless = normalizedCodec == "FLAC"
        )

        val resolvedMimeType = when (normalizedCodec) {
            "AAC", "AAC+" -> "audio/aac"
            "OGG", "VORBIS" -> "audio/ogg"
            "OPUS" -> "audio/opus"
            "FLAC" -> "audio/flac"
            else -> "audio/mpeg"
        }

        return Track(
            id = toTrackId(),
            title = name,
            artist = "Radio$countryLabel",
            album = genreLabel,
            albumId = Track.RADIO_ALBUM_ID,
            durationMs = 0L, // Live Radio Stream
            contentUri = url.toUri(),
            albumArtUri = favicon?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) },
            path = url,
            sizeBytes = 0L,
            mimeType = resolvedMimeType,
            quality = streamQuality,
            genre = genreLabel,
            trackNumber = 0
        )
    }
}

private fun String.capitalizeFirst(): String {
    return replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
}
