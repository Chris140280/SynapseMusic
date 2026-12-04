package com.synapsemusic.dev2

import com.synapsemusic.dev2.model.Album
import com.synapsemusic.dev2.model.Artist
import com.synapsemusic.dev2.model.Genre
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

@RunWith(JUnit4::class)
class MusicGroupingTest {

    data class TestTrack(
        val id: Long,
        val title: String,
        val artist: String,
        val album: String,
        val albumId: Long,
        val genre: String
    )

    @Test
    fun testGroupingByAlbumArtistAndGenre() {
        val tracks = listOf(
            TestTrack(1, "Track 1", "Pink Floyd", "The Dark Side of the Moon", 101, "Progressive Rock"),
            TestTrack(2, "Track 2", "Pink Floyd", "The Dark Side of the Moon", 101, "Progressive Rock"),
            TestTrack(3, "Track 3", "Pink Floyd", "Wish You Were Here", 102, "Progressive Rock"),
            TestTrack(4, "Miles Run the Voodoo Down", "Miles Davis", "Bitches Brew", 201, "Jazz Fusion"),
            TestTrack(5, "So What", "Miles Davis", "Kind of Blue", 202, "Jazz")
        )

        // Group by Albums
        val albums = tracks.groupBy { it.albumId }.map { (albumId, albumTracks) ->
            val first = albumTracks.first()
            Album(
                id = albumId,
                title = first.album,
                artist = first.artist,
                trackCount = albumTracks.size,
                albumArtUri = null,
                hasHiResTracks = false,
                genre = first.genre
            )
        }.sortedBy { it.title }

        assertEquals(4, albums.size)
        val albumMap = albums.associateBy { it.id }
        assertEquals(2, albumMap[101L]?.trackCount)
        assertEquals("The Dark Side of the Moon", albumMap[101L]?.title)
        assertEquals("Progressive Rock", albumMap[101L]?.genre)

        // Group by Artists
        val artists = tracks.groupBy { it.artist }.entries.mapIndexed { index, entry ->
            val albumCount = entry.value.map { it.albumId }.distinct().size
            Artist(
                id = index.toLong(),
                name = entry.key,
                trackCount = entry.value.size,
                albumCount = albumCount
            )
        }.sortedBy { it.name }

        assertEquals(2, artists.size)
        val artistMap = artists.associateBy { it.name }
        assertEquals(3, artistMap["Pink Floyd"]?.trackCount)
        assertEquals(2, artistMap["Pink Floyd"]?.albumCount)
        assertEquals(2, artistMap["Miles Davis"]?.trackCount)
        assertEquals(2, artistMap["Miles Davis"]?.albumCount)

        // Group by Genre (Stil)
        val genres = tracks.groupBy { it.genre.ifBlank { "Unbekannt" } }.entries.map { (genreName, genreTracks) ->
            val albumCount = genreTracks.map { it.albumId }.distinct().size
            Genre(
                name = genreName,
                trackCount = genreTracks.size,
                albumCount = albumCount
            )
        }.sortedBy { it.name }

        assertEquals(3, genres.size)
        val genreMap = genres.associateBy { it.name }
        assertEquals(3, genreMap["Progressive Rock"]?.trackCount)
        assertEquals(2, genreMap["Progressive Rock"]?.albumCount)
        assertEquals(1, genreMap["Jazz Fusion"]?.trackCount)
        assertEquals(1, genreMap["Jazz"]?.trackCount)
    }
}
