package com.synapsemusic.dev2.data.repository

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.synapsemusic.dev2.data.db.TrackDao
import com.synapsemusic.dev2.data.db.TrackEntity
import com.synapsemusic.dev2.data.network.AlbumMetadataFetcher
import com.synapsemusic.dev2.data.network.ArtistImageFetcher
import com.synapsemusic.dev2.data.network.OnlineAlbumMetadata
import com.synapsemusic.dev2.data.preferences.MusicFolderPreferences
import com.synapsemusic.dev2.data.scanner.MediaStoreScanner
import com.synapsemusic.dev2.model.Album
import com.synapsemusic.dev2.model.Artist
import com.synapsemusic.dev2.model.AudioQuality
import com.synapsemusic.dev2.model.Genre
import com.synapsemusic.dev2.model.MusicFolder
import com.synapsemusic.dev2.ui.theme.AppColorTheme
import com.synapsemusic.dev2.ui.theme.AppThemeMode
import com.synapsemusic.dev2.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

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

    private val metadataFetcher = AlbumMetadataFetcher(context)
    private val artistImageFetcher = ArtistImageFetcher(context)

    /** Gecachtes Artist-Bild (sofort verfügbar, null wenn noch nicht geladen). */
    fun getCachedArtistImage(artistName: String): Uri? = artistImageFetcher.getCachedArtistImage(artistName)

    /** Lädt das Artist-Bild von Deezer / Wikimedia Commons (lädt bei Bedarf herunter). */
    suspend fun fetchArtistImage(artistName: String): Uri? = artistImageFetcher.fetchArtistImage(artistName)

    val selectedFolders: StateFlow<List<MusicFolder>> = folderPreferences.folders
    val isFilterByFolderEnabled: StateFlow<Boolean> = folderPreferences.isFilterEnabled
    val isAutoFetchMetadataEnabled: StateFlow<Boolean> = folderPreferences.isAutoFetchMetadataEnabled
    val colorTheme: StateFlow<AppColorTheme> = folderPreferences.colorTheme
    val themeMode: StateFlow<AppThemeMode> = folderPreferences.themeMode
    val bitPerfectEnabled: StateFlow<Boolean> = folderPreferences.bitPerfectEnabled
    val pauseOnUnplug: StateFlow<Boolean> = folderPreferences.pauseOnUnplug
    val highResOffload: StateFlow<Boolean> = folderPreferences.highResOffload

    private val _autoFetchProgress = MutableStateFlow<String?>(null)
    val autoFetchProgress: StateFlow<String?> = _autoFetchProgress.asStateFlow()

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
        tracks.asSequence().groupBy { it.albumId }.map { (albumId, albumTracks) ->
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
        tracks.groupBy { it.artist }.entries.map { entry ->
            val albumCount = entry.value.map { it.albumId }.distinct().size
            Artist(
                id = entry.key.hashCode().toLong(),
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
        val hasAudioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }
        if (!hasAudioPermission) {
            _scanState.value = LibraryScanState.Error("Speicherberechtigung fehlt – vorhandene Bibliothek bleibt erhalten.")
            return
        }

        _scanState.value = LibraryScanState.Scanning
        try {
            val folders = folderPreferences.folders.value
            val filterEnabled = folderPreferences.isFilterEnabled.value
            val scanned = withContext(Dispatchers.IO) {
                scanner.scanStorage(
                    selectedFolders = folders,
                    filterByFolders = filterEnabled
                )
            }
            withContext(Dispatchers.IO) {
                if (scanned.isNotEmpty()) {
                    val existingById = trackDao.getAllTracksSync().associateBy { it.id }
                    val mergedTracks = scanned.map { scannedTrack ->
                        val existing = existingById[scannedTrack.id]
                        if (existing != null) {
                            val hasCustomCover = !existing.albumArtUriString.isNullOrBlank() &&
                                !existing.albumArtUriString.startsWith("content://media/external/audio/albumart")
                            scannedTrack.copy(
                                isFavorite = existing.isFavorite,
                                playCount = existing.playCount,
                                dateAdded = existing.dateAdded,
                                albumArtUriString = if (hasCustomCover) existing.albumArtUriString else scannedTrack.albumArtUriString,
                                genre = if (scannedTrack.genre == "Unbekannt" && existing.genre.isNotBlank() && existing.genre != "Unbekannt") {
                                    existing.genre
                                } else {
                                    scannedTrack.genre
                                }
                            )
                        } else {
                            scannedTrack
                        }
                    }
                    trackDao.insertTracks(mergedTracks)
                    val scannedIdsSet = mergedTracks.map { it.id }.toSet()
                    val existingIds = trackDao.getAllTrackIdsSync()
                    val toDelete = existingIds.filter { it !in scannedIdsSet }
                    if (toDelete.isNotEmpty()) {
                        toDelete.chunked(500).forEach { chunk ->
                            trackDao.deleteTracksByIds(chunk)
                        }
                    }
                } else {
                    // Veraltete Einträge bereinigen, falls alle Dateien gelöscht wurden
                    val existingCount = trackDao.getTrackCount()
                    if (existingCount > 0) {
                        trackDao.deleteAllTracks()
                    }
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

    fun setAutoFetchMetadataEnabled(enabled: Boolean) {
        folderPreferences.setAutoFetchMetadataEnabled(enabled)
    }

    suspend fun setColorTheme(theme: AppColorTheme) {
        folderPreferences.setColorTheme(theme)
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        folderPreferences.setThemeMode(mode)
    }

    fun setBitPerfectEnabled(enabled: Boolean) {
        folderPreferences.setBitPerfectEnabled(enabled)
    }

    fun setPauseOnUnplug(enabled: Boolean) {
        folderPreferences.setPauseOnUnplug(enabled)
    }

    fun setHighResOffload(enabled: Boolean) {
        folderPreferences.setHighResOffload(enabled)
    }

    suspend fun updateTrackTags(
        trackId: Long,
        title: String,
        artist: String,
        album: String,
        genre: String,
        trackNumber: Int
    ) = withContext(Dispatchers.IO) {
        trackDao.updateTrackMetadata(trackId, title, artist, album, genre, trackNumber)
    }

    suspend fun updateTrackTagsWithCover(
        trackId: Long,
        albumId: Long,
        title: String,
        artist: String,
        album: String,
        genre: String,
        trackNumber: Int,
        coverUri: Uri?
    ) = withContext(Dispatchers.IO) {
        if (coverUri != null) {
            try {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(coverUri, flags)
            } catch (_: Exception) {}
        }
        val artStr = coverUri?.toString()
        trackDao.updateTrackMetadataWithArt(trackId, title, artist, album, genre, trackNumber, artStr)
        if (artStr != null) {
            trackDao.updateAlbumArt(albumId, artStr)
        }
    }

    suspend fun setCustomAlbumCover(albumId: Long, coverUri: Uri) = withContext(Dispatchers.IO) {
        try {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(coverUri, flags)
        } catch (_: Exception) {}
        trackDao.updateAlbumArt(albumId, coverUri.toString())
    }

    suspend fun searchAndApplyAlbumMetadata(
        albumTitle: String,
        artistName: String,
        albumId: Long
    ): Result<OnlineAlbumMetadata> = withContext(Dispatchers.IO) {
        try {
            val meta = metadataFetcher.fetchAlbumMetadata(albumTitle, artistName, albumId)
            if (meta != null && (meta.localCoverUri != null || meta.coverUrl != null || !meta.genre.isNullOrBlank())) {
                val artUriStr = meta.localCoverUri?.toString() ?: meta.coverUrl
                trackDao.updateAlbumMetadata(albumId, artUriStr, meta.genre)
                // Artist-Bild gleich mitladen (Deezer / Wikimedia Commons)
                artistImageFetcher.fetchArtistImage(artistName)
                Result.success(meta)
            } else {
                Result.failure(Exception("Keine Metadaten oder Cover gefunden."))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun autoFetchMissingMetadata(): Int = withContext(Dispatchers.IO) {
        try {
            val tracks = trackDao.getAllTracksSync()
            val albumGroups = tracks.groupBy { it.albumId }
            var updatedCount = 0
            var current = 0
            val total = albumGroups.size

            albumGroups.forEach { (albumId, albumTracks) ->
                current++
                val first = albumTracks.first()
                _autoFetchProgress.value = "Suche Cover & Info ($current/$total): ${first.album}"

                val meta = metadataFetcher.fetchAlbumMetadata(first.album, first.artist, albumId)
                if (meta != null && (meta.localCoverUri != null || meta.coverUrl != null || !meta.genre.isNullOrBlank())) {
                    val artUriStr = meta.localCoverUri?.toString() ?: meta.coverUrl
                    trackDao.updateAlbumMetadata(albumId, artUriStr, meta.genre)
                    updatedCount++
                }
                // MusicBrainz Rate-Limiting berücksichtigen (1 Sekunde Pause)
                delay(1000)
            }

            // Danach Artist-Bilder für alle eindeutigen Künstler laden (Deezer / Wikimedia Commons)
            val distinctArtists = tracks
                .map { it.artist }
                .distinct()
                .filter { it.isNotBlank() && !it.equals("Unbekannter Künstler", ignoreCase = true) }
            var artistIndex = 0
            distinctArtists.forEach { artist ->
                artistIndex++
                _autoFetchProgress.value = "Suche Artist-Bild ($artistIndex/${distinctArtists.size}): $artist"
                artistImageFetcher.fetchArtistImage(artist)
                delay(500)
            }
            _autoFetchProgress.value = null
            updatedCount
        } catch (_: Exception) {
            _autoFetchProgress.value = null
            0
        }
    }

    suspend fun toggleFavorite(trackId: Long, isFavorite: Boolean) = withContext(Dispatchers.IO) {
        trackDao.setFavorite(trackId, isFavorite)
    }

    suspend fun onTrackPlayed(trackId: Long) = withContext(Dispatchers.IO) {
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
            contentUri = contentUriString.toUri(),
            albumArtUri = albumArtUriString?.toUri(),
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
            genre = genre,
            trackNumber = trackNumber
        )
    }
}
