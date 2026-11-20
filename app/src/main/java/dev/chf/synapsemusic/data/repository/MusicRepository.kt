package dev.chf.synapsemusic.data.repository

import android.content.Context
import android.net.Uri
import dev.chf.synapsemusic.data.db.TrackDao
import dev.chf.synapsemusic.data.db.TrackEntity
import dev.chf.synapsemusic.data.preferences.MusicFolderPreferences
import dev.chf.synapsemusic.data.scanner.MediaStoreScanner
import dev.chf.synapsemusic.model.Album
import dev.chf.synapsemusic.model.Artist
import dev.chf.synapsemusic.model.AudioQuality
import dev.chf.synapsemusic.model.Genre
import dev.chf.synapsemusic.model.MusicFolder
import dev.chf.synapsemusic.model.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

/** Repräsentiert den aktuellen Zustand des Bibliotheks-Scans. */
sealed class LibraryScanState {
    /** Noch kein Scan gestartet oder Datenbank leer und Berechtigung fehlt noch. */
    object Idle : LibraryScanState()
    /** Scan läuft gerade. */
    object Scanning : LibraryScanState()
    /** Scan abgeschlossen – [trackCount] gibt die gefundene Anzahl an. */
    data class Done(val trackCount: Int) : LibraryScanState()
    /** Scan fehlgeschlagen mit [message]. */
    data class Error(val message: String) : LibraryScanState()
}

class MusicRepository(
    private val trackDao: TrackDao,
    private val context: Context
) {
    private val scanner = MediaStoreScanner(context)
    val folderPreferences = MusicFolderPreferences(context)

    val selectedFolders: StateFlow<List<MusicFolder>> = folderPreferences.folders
    val isFilterByFolderEnabled: StateFlow<Boolean> = folderPreferences.isFilterEnabled

    private val _scanState = MutableStateFlow<LibraryScanState>(LibraryScanState.Idle)
    val scanState: StateFlow<LibraryScanState> = _scanState.asStateFlow()

    val allTracks: Flow<List<Track>> = trackDao.getAllTracks().map { list ->
        list.map { it.toDomainModel() }
    }

    val hiResTracks: Flow<List<Track>> = trackDao.getHiResTracks().map { list ->
        list.map { it.toDomainModel() }
    }

    val favoriteTracks: Flow<List<Track>> = trackDao.getFavoriteTracks().map { list ->
        list.map { it.toDomainModel() }
    }

    val albums: Flow<List<Album>> = allTracks.map { tracks ->
        tracks.groupBy { it.albumId }.map { (albumId, albumTracks) ->
            val first = albumTracks.first()
            Album(
                id = albumId,
                title = first.album,
                artist = first.artist,
                trackCount = albumTracks.size,
                albumArtUri = first.albumArtUri,
                hasHiResTracks = albumTracks.any { it.quality.tier.name.startsWith("HI_RES") },
                genre = first.genre
            )
        }.sortedBy { it.title }
    }

    val artists: Flow<List<Artist>> = allTracks.map { tracks ->
        tracks.groupBy { it.artist }.entries.mapIndexed { index, entry ->
            val albumCount = entry.value.map { it.albumId }.distinct().size
            Artist(
                id = index.toLong(),
                name = entry.key,
                trackCount = entry.value.size,
                albumCount = albumCount
            )
        }.sortedBy { it.name }
    }

    val genres: Flow<List<Genre>> = allTracks.map { tracks ->
        tracks.groupBy { it.genre.ifBlank { "Unbekannt" } }.entries.map { (genreName, genreTracks) ->
            val albumCount = genreTracks.map { it.albumId }.distinct().size
            Genre(
                name = genreName,
                trackCount = genreTracks.size,
                albumCount = albumCount
            )
        }.sortedBy { it.name }
    }

    /**
     * Scannt den Gerätespeicher via MediaStore (und ausgewählte lokale Ordner)
     * und speichert die gefundenen Tracks in der lokalen Datenbank.
     */
    suspend fun refreshLibrary() {
        _scanState.value = LibraryScanState.Scanning
        try {
            val folders = folderPreferences.folders.value
            val filterEnabled = folderPreferences.isFilterEnabled.value
            val scanned = scanner.scanStorage(
                selectedFolders = folders,
                filterByFolders = filterEnabled
            )
            if (scanned.isNotEmpty()) {
                trackDao.insertTracks(scanned)
                val scannedIds = scanned.map { it.id }
                trackDao.deleteOldTracks(scannedIds)
            } else {
                // Veraltete Einträge bereinigen, falls alle Dateien gelöscht wurden
                val existingCount = trackDao.getTrackCount()
                if (existingCount > 0) {
                    trackDao.deleteAllTracks()
                }
            }
            _scanState.value = LibraryScanState.Done(scanned.size)
        } catch (e: Exception) {
            _scanState.value = LibraryScanState.Error(e.message ?: "Unbekannter Fehler")
        }
    }

    suspend fun addFolderUri(uri: Uri): MusicFolder? {
        val folder = folderPreferences.addFolderUri(uri)
        refreshLibrary()
        return folder
    }

    suspend fun removeFolder(folder: MusicFolder) {
        folderPreferences.removeFolder(folder)
        refreshLibrary()
    }

    suspend fun setFilterByFolderEnabled(enabled: Boolean) {
        folderPreferences.setFilterEnabled(enabled)
        refreshLibrary()
    }

    fun getSuggestedFolders(): List<MusicFolder> {
        return folderPreferences.getSuggestedFolders()
    }

    suspend fun toggleFavorite(trackId: Long, isFavorite: Boolean) {
        trackDao.setFavorite(trackId, isFavorite)
    }

    suspend fun onTrackPlayed(trackId: Long) {
        trackDao.incrementPlayCount(trackId)
    }

    private fun TrackEntity.toDomainModel(): Track {
        return Track(
            id = id,
            title = title,
            artist = artist,
            album = album,
            albumId = albumId,
            durationMs = durationMs,
            contentUri = Uri.parse(contentUriString),
            albumArtUri = albumArtUriString?.let { Uri.parse(it) },
            path = path,
            sizeBytes = sizeBytes,
            mimeType = mimeType,
            quality = AudioQuality(
                format = format,
                sampleRate = sampleRate,
                bitDepth = bitDepth,
                bitrateKbps = bitrateKbps,
                isLossless = isLossless
            ),
            genre = genre
        )
    }
}
