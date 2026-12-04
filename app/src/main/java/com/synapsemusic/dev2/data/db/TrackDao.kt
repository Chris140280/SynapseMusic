package com.synapsemusic.dev2.data.db

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackDao {

    @Query("SELECT * FROM tracks ORDER BY title ASC")
    fun getAllTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE isFavorite = 1 ORDER BY title ASC")
    fun getFavoriteTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE albumId = :albumId ORDER BY title ASC")
    fun getTracksForAlbum(albumId: Long): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE artist = :artist ORDER BY title ASC")
    fun getTracksForArtist(artist: String): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE isLossless = 1 AND (sampleRate >= 48000 OR bitDepth >= 24) ORDER BY title ASC")
    fun getHiResTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE genre = :genre ORDER BY title ASC")
    fun getTracksForGenre(genre: String): Flow<List<TrackEntity>>

    @Query("SELECT DISTINCT genre FROM tracks WHERE genre != '' ORDER BY genre ASC")
    fun getAllGenres(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertTracks(tracks: List<TrackEntity>)

    @Query("UPDATE tracks SET isFavorite = :isFavorite WHERE id = :trackId")
    fun setFavorite(trackId: Long, isFavorite: Boolean)

    @Query("UPDATE tracks SET playCount = playCount + 1 WHERE id = :trackId")
    fun incrementPlayCount(trackId: Long)

    @Query("SELECT id FROM tracks")
    fun getAllTrackIdsSync(): List<Long>

    @Query("DELETE FROM tracks WHERE id IN (:ids)")
    fun deleteTracksByIds(ids: List<Long>)

    @Query("DELETE FROM tracks WHERE id NOT IN (:currentIds)")
    fun deleteOldTracks(currentIds: List<Long>)

    @Query("DELETE FROM tracks")
    fun deleteAllTracks()

    @Query("SELECT COUNT(*) FROM tracks")
    fun getTrackCount(): Int

    @Query("SELECT * FROM tracks ORDER BY title ASC")
    fun getAllTracksSync(): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE id = :trackId LIMIT 1")
    fun getTrackByIdSync(trackId: Long): TrackEntity?

    @Query("SELECT * FROM tracks WHERE isFavorite = 1 ORDER BY title ASC")
    fun getFavoriteTracksSync(): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE playCount > 0 ORDER BY playCount DESC, title ASC LIMIT 50")
    fun getMostPlayedTracksSync(): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE albumId = :albumId ORDER BY trackNumber ASC, title ASC")
    fun getTracksForAlbumSync(albumId: Long): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE artist = :artist ORDER BY album ASC, trackNumber ASC, title ASC")
    fun getTracksForArtistSync(artist: String): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE isLossless = 1 AND (sampleRate >= 48000 OR bitDepth >= 24) ORDER BY title ASC")
    fun getHiResTracksSync(): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE genre = :genre ORDER BY title ASC")
    fun getTracksForGenreSync(genre: String): List<TrackEntity>

    @Query("SELECT DISTINCT genre FROM tracks WHERE genre != '' ORDER BY genre ASC")
    fun getAllGenresSync(): List<String>

    @Query("SELECT * FROM tracks WHERE title LIKE '%' || :query || '%' OR artist LIKE '%' || :query || '%' OR album LIKE '%' || :query || '%' OR genre LIKE '%' || :query || '%' ORDER BY title ASC")
    fun searchTracksSync(query: String): List<TrackEntity>

    @Query("UPDATE tracks SET albumArtUriString = :albumArtUriString WHERE albumId = :albumId")
    fun updateAlbumArt(albumId: Long, albumArtUriString: String)

    @Query("UPDATE tracks SET albumArtUriString = CASE WHEN :albumArtUriString IS NOT NULL THEN :albumArtUriString ELSE albumArtUriString END, genre = CASE WHEN :genre IS NOT NULL AND :genre != '' THEN :genre ELSE genre END WHERE albumId = :albumId")
    fun updateAlbumMetadata(albumId: Long, albumArtUriString: String?, genre: String?)

    @Query("UPDATE tracks SET title = :title, artist = :artist, album = :album, genre = :genre, trackNumber = :trackNumber WHERE id = :trackId")
    fun updateTrackMetadata(trackId: Long, title: String, artist: String, album: String, genre: String, trackNumber: Int)

    @Query("UPDATE tracks SET title = :title, artist = :artist, album = :album, genre = :genre, trackNumber = :trackNumber, albumArtUriString = COALESCE(:artUri, albumArtUriString) WHERE id = :trackId")
    fun updateTrackMetadataWithArt(trackId: Long, title: String, artist: String, album: String, genre: String, trackNumber: Int, artUri: String?)
}
