package com.synapsemusic.dev2.data.scanner

import android.content.ContentUris
import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.core.net.toUri
import android.os.Build
import android.provider.MediaStore
import com.synapsemusic.dev2.data.db.TrackEntity
import com.synapsemusic.dev2.model.MusicFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

class MediaStoreScanner(private val context: Context) {

    suspend fun scanStorage(
        selectedFolders: List<MusicFolder> = emptyList(),
        filterByFolders: Boolean = false
    ): List<TrackEntity> = withContext(Dispatchers.IO) {
        val tracks = mutableListOf<TrackEntity>()
        val projectionList = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.TRACK
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            projectionList.add(MediaStore.Audio.Media.GENRE)
        }

        val projection = projectionList.toTypedArray()
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"

        val cursor = context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            null,
            sortOrder
        )

        val artworkUri = "content://media/external/audio/albumart".toUri()

        cursor?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val durationCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val dataCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            val sizeCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val mimeCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
            val trackCol = c.getColumnIndex(MediaStore.Audio.Media.TRACK)
            val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                c.getColumnIndex(MediaStore.Audio.Media.GENRE)
            } else -1

            while (c.moveToNext()) {
                val path = c.getString(dataCol) ?: ""

                // Falls Ordner-Filter aktiv ist, prüfen ob der Pfad in einem ausgewählten Ordner liegt
                if (filterByFolders && selectedFolders.isNotEmpty()) {
                    val matchesFolder = selectedFolders.any { folder ->
                        val cleanPath = folder.resolvedPath.trimEnd('/')
                        if (cleanPath.isNotEmpty()) {
                            path.startsWith(cleanPath, ignoreCase = true)
                        } else {
                            path.contains("/${folder.displayName}/", ignoreCase = true)
                        }
                    }
                    if (!matchesFolder) {
                        continue
                    }
                }

                val id = c.getLong(idCol)
                val title = c.getString(titleCol) ?: "Unbekannter Titel"
                val artist = c.getString(artistCol) ?: "Unbekannter Künstler"
                val album = c.getString(albumCol) ?: "Unbekanntes Album"
                val albumId = c.getLong(albumIdCol)
                val duration = c.getLong(durationCol)
                val size = c.getLong(sizeCol)
                val mimeType = c.getString(mimeCol) ?: "audio/*"
                val rawTrack = if (trackCol >= 0) c.getInt(trackCol) else 0
                val trackNumber = if (rawTrack > 1000) rawTrack % 1000 else rawTrack
                val rawGenre = if (genreCol >= 0) c.getString(genreCol) else null

                val contentUri = ContentUris.withAppendedId(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    id
                )
                val albumArtUri = ContentUris.withAppendedId(artworkUri, albumId)

                val audioDetails = extractAudioDetails(path, mimeType, contentUri, rawGenre)

                tracks.add(
                    TrackEntity(
                        id = id,
                        title = title,
                        artist = artist,
                        album = album,
                        albumId = albumId,
                        durationMs = duration,
                        contentUriString = contentUri.toString(),
                        albumArtUriString = albumArtUri.toString(),
                        path = path,
                        sizeBytes = size,
                        mimeType = mimeType,
                        format = audioDetails.format,
                        sampleRate = audioDetails.sampleRate,
                        bitDepth = audioDetails.bitDepth,
                        bitrateKbps = audioDetails.bitrateKbps,
                        isLossless = audioDetails.isLossless,
                        genre = audioDetails.genre,
                        trackNumber = trackNumber
                    )
                )
            }
        }

        // Falls Ordner ausgewählt sind, diese auch direkt auf dem Dateisystem durchsuchen
        // (um auch Dateien zu finden, die MediaStore eventuell noch nicht indexiert hat)
        if (filterByFolders && selectedFolders.isNotEmpty()) {
            val existingPaths = tracks.asSequence().map { it.path }.toSet()
            for (folder in selectedFolders) {
                if (folder.resolvedPath.isNotBlank()) {
                    val dir = File(folder.resolvedPath)
                    if (dir.exists() && dir.isDirectory) {
                        scanFolderDirectly(dir, existingPaths, tracks, artworkUri)
                    }
                }
            }
        }

        tracks
    }

    private val audioExtensions = setOf(
        "FLAC", "MP3", "WAV", "ALAC", "M4A", "AAC", "OGG", "OPUS", "DSF", "DFF", "AIF", "AIFF"
    )

    private fun scanFolderDirectly(
        directory: File,
        existingPaths: Set<String>,
        tracks: MutableList<TrackEntity>,
        artworkUri: Uri
    ) {
        val addedPaths = existingPaths.toMutableSet()
        try {
            directory.walkTopDown()
                .maxDepth(10)
                .filter { it.isFile && it.extension.uppercase() in audioExtensions }
                .forEach { file ->
                    val filePath = file.absolutePath
                    if (addedPaths.add(filePath)) {
                        val track = parseTrackFromFile(file, artworkUri)
                        if (track != null) {
                            tracks.add(track)
                        }
                    }
                }
        } catch (_: Exception) {}
    }

    private fun parseTrackFromFile(file: File, artworkUri: Uri): TrackEntity? {
        return try {
            val path = file.absolutePath
            val ext = file.extension.uppercase()
            val mimeType = when (ext) {
                "FLAC" -> "audio/flac"
                "MP3" -> "audio/mpeg"
                "WAV" -> "audio/wav"
                "M4A", "AAC", "ALAC" -> "audio/mp4"
                "OPUS", "OGG" -> "audio/ogg"
                "DSF", "DFF" -> "audio/dsd"
                else -> "audio/*"
            }
            val contentUri = Uri.fromFile(file)

            var title = file.nameWithoutExtension
            var artist = "Unbekannter Künstler"
            var album = file.parentFile?.name ?: "Unbekanntes Album"
            var duration = 0L
            var rawGenre: String? = null
            var trackNumber = 0

            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(path)
                val metaTitle = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                if (!metaTitle.isNullOrBlank()) title = metaTitle.trim()

                val metaArtist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                if (!metaArtist.isNullOrBlank()) artist = metaArtist.trim()

                val metaAlbum = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                if (!metaAlbum.isNullOrBlank()) album = metaAlbum.trim()

                val metaDuration = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                if (metaDuration != null) duration = metaDuration.toLongOrNull() ?: 0L

                val metaTrack = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
                if (!metaTrack.isNullOrBlank()) {
                    val cleanTrack = metaTrack.split("/").first().trim().toIntOrNull()
                    if (cleanTrack != null) trackNumber = cleanTrack
                }

                rawGenre = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
            } catch (_: Exception) {
            } finally {
                try {
                    mmr.release()
                } catch (_: Exception) {}
            }

            val audioDetails = extractAudioDetails(path, mimeType, contentUri, rawGenre)
            val id = abs(path.hashCode().toLong().let { if (it == Long.MIN_VALUE) 0L else it })
            val albumId = abs(album.hashCode().toLong().let { if (it == Long.MIN_VALUE) 0L else it })
            val albumArtUri = ContentUris.withAppendedId(artworkUri, albumId)

            TrackEntity(
                id = id,
                title = title,
                artist = artist,
                album = album,
                albumId = albumId,
                durationMs = duration,
                contentUriString = contentUri.toString(),
                albumArtUriString = albumArtUri.toString(),
                path = path,
                sizeBytes = file.length(),
                mimeType = mimeType,
                format = audioDetails.format,
                sampleRate = audioDetails.sampleRate,
                bitDepth = audioDetails.bitDepth,
                bitrateKbps = audioDetails.bitrateKbps,
                isLossless = audioDetails.isLossless,
                genre = audioDetails.genre,
                trackNumber = trackNumber
            )
        } catch (_: Exception) {
            null
        }
    }

    private data class ExtractedDetails(
        val format: String,
        val sampleRate: Int,
        val bitDepth: Int,
        val bitrateKbps: Int,
        val isLossless: Boolean,
        val genre: String
    )

    private fun extractAudioDetails(
        filePath: String,
        mimeType: String,
        contentUri: Uri,
        mediaStoreGenre: String?
    ): ExtractedDetails {
        var format: String
        var sampleRate = 44100
        var bitDepth = 16
        var bitrate = 320
        var isLossless = false
        var genreCandidate = mediaStoreGenre?.trim()

        val ext = File(filePath).extension.uppercase()

        when {
            ext == "FLAC" || mimeType.contains("flac") -> {
                format = "FLAC"
                isLossless = true
                bitDepth = 24
            }
            ext == "ALAC" || mimeType.contains("alac") -> {
                format = "ALAC"
                isLossless = true
            }
            ext == "WAV" || mimeType.contains("wav") -> {
                format = "WAV"
                isLossless = true
            }
            ext in listOf("DSF", "DFF") || mimeType.contains("dsd") -> {
                format = "DSD"
                sampleRate = 2822400
                bitDepth = 1
                isLossless = true
                return ExtractedDetails(
                    format = format,
                    sampleRate = sampleRate,
                    bitDepth = bitDepth,
                    bitrateKbps = 5645,
                    isLossless = true,
                    genre = cleanGenre(genreCandidate)
                )
            }
            ext == "OPUS" || mimeType.contains("opus") -> {
                format = "OPUS"
                sampleRate = 48000
                isLossless = false
            }
            ext in listOf("M4A", "AAC") || mimeType.contains("mp4") || mimeType.contains("aac") -> {
                format = "AAC"
                isLossless = false
            }
            ext == "MP3" || mimeType.contains("mp3") -> {
                format = "MP3"
                isLossless = false
            }
            else -> {
                format = ext.ifEmpty { "AUDIO" }
            }
        }

        // Hardware-Details via MediaExtractor ermitteln
        val extractor = MediaExtractor()
        try {
            val fileObj = File(filePath)
            if (fileObj.exists() && fileObj.isFile) {
                extractor.setDataSource(filePath)
            } else {
                extractor.setDataSource(context, contentUri, null)
            }
            val numTracks = extractor.trackCount
            for (i in 0 until numTracks) {
                val mediaFormat = extractor.getTrackFormat(i)
                val trackMime = mediaFormat.getString(MediaFormat.KEY_MIME) ?: ""
                if (trackMime.startsWith("audio/")) {
                    if (mediaFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        sampleRate = mediaFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    }
                    if (mediaFormat.containsKey(MediaFormat.KEY_BIT_RATE)) {
                        bitrate = mediaFormat.getInteger(MediaFormat.KEY_BIT_RATE) / 1000
                    }
                    if (mediaFormat.containsKey("bit-width")) {
                        bitDepth = mediaFormat.getInteger("bit-width")
                    } else if (mediaFormat.containsKey("pcm-encoding")) {
                        val encoding = mediaFormat.getInteger("pcm-encoding")
                        bitDepth = when (encoding) {
                            android.media.AudioFormat.ENCODING_PCM_8BIT -> 8
                            android.media.AudioFormat.ENCODING_PCM_16BIT -> 16
                            android.media.AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
                            android.media.AudioFormat.ENCODING_PCM_32BIT -> 32
                            android.media.AudioFormat.ENCODING_PCM_FLOAT -> 32
                            else -> 16
                        }
                    }
                    break
                }
            }
        } catch (_: Exception) {
            // Fallback auf MediaMetadataRetriever
            val mmr = MediaMetadataRetriever()
            try {
                val fileObj = File(filePath)
                if (fileObj.exists() && fileObj.isFile) {
                    mmr.setDataSource(filePath)
                } else {
                    mmr.setDataSource(context, contentUri)
                }
                val brStr = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                if (brStr != null) {
                    bitrate = brStr.toIntOrNull()?.div(1000) ?: bitrate
                }
                if (genreCandidate.isNullOrBlank()) {
                    genreCandidate = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
                }
            } catch (_: Exception) {
            } finally {
                try {
                    mmr.release()
                } catch (_: Exception) {}
            }
        } finally {
            try {
                extractor.release()
            } catch (_: Exception) {}
        }

        // Falls Genre noch fehlt, mit MediaMetadataRetriever auslesen
        if (genreCandidate.isNullOrBlank()) {
            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(context, contentUri)
                genreCandidate = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
            } catch (_: Exception) {
            } finally {
                try {
                    mmr.release()
                } catch (_: Exception) {}
            }
        }

        return ExtractedDetails(
            format = format,
            sampleRate = sampleRate,
            bitDepth = bitDepth,
            bitrateKbps = bitrate,
            isLossless = isLossless,
            genre = cleanGenre(genreCandidate)
        )
    }

    private fun cleanGenre(raw: String?): String {
        if (raw.isNullOrBlank()) return "Unbekannt"
        val trimmed = raw.trim()
        val numericMatch = Regex("""^\(?(\d+)\)?$""").find(trimmed)
        if (numericMatch != null) {
            val code = numericMatch.groupValues[1].toIntOrNull()
            if (code != null && code in ID3_GENRES.indices) {
                return ID3_GENRES[code]
            }
        }
        return trimmed.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }

    companion object {
        private val ID3_GENRES = listOf(
            "Blues", "Classic Rock", "Country", "Dance", "Disco", "Funk", "Grunge", "Hip-Hop",
            "Jazz", "Metal", "New Age", "Oldies", "Other", "Pop", "R&B", "Rap", "Reggae",
            "Rock", "Techno", "Industrial", "Alternative", "Ska", "Death Metal", "Pranks",
            "Soundtrack", "Euro-Techno", "Ambient", "Trip-Hop", "Vocal", "Jazz+Funk", "Fusion",
            "Trance", "Classical", "Instrumental", "Acid", "House", "Game", "Sound Clip",
            "Gospel", "Noise", "AlternRock", "Bass", "Soul", "Punk", "Space", "Meditative",
            "Instrumental Pop", "Instrumental Rock", "Ethnic", "Gothic", "Darkwave",
            "Techno-Industrial", "Electronic", "Pop-Folk", "Eurodance", "Dream", "Southern Rock",
            "Comedy", "Cult", "Gangsta", "Top 40", "Christian Rap", "Pop/Funk", "Jungle",
            "Native American", "Cabaret", "New Wave", "Psychadelic", "Rave", "Showtunes",
            "Trailer", "Lo-Fi", "Tribal", "Acid Punk", "Acid Jazz", "Polka", "Retro",
            "Musical", "Rock & Roll", "Hard Rock"
        )
    }
}
