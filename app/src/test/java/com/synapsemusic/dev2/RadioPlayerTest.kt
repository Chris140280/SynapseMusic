package com.synapsemusic.dev2

import com.synapsemusic.dev2.data.db.RadioStationDao
import com.synapsemusic.dev2.data.db.RadioStationEntity
import com.synapsemusic.dev2.data.network.RadioBrowserApi
import com.synapsemusic.dev2.data.repository.RadioRepository
import com.synapsemusic.dev2.model.RadioStation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

@RunWith(JUnit4::class)
class RadioPlayerTest {

    private class FakeRadioStationDao : RadioStationDao {
        private val items = MutableStateFlow<List<RadioStationEntity>>(emptyList())

        override fun getAllFavorites(): Flow<List<RadioStationEntity>> = items

        override fun getAllFavoritesSync(): List<RadioStationEntity> = items.value

        override fun getFavoriteByUuidSync(uuid: String): RadioStationEntity? =
            items.value.firstOrNull { it.stationuuid == uuid }

        override fun getAllFavoriteUuids(): Flow<List<String>> =
            items.map { list -> list.map { it.stationuuid } }

        override fun insertFavorite(station: RadioStationEntity) {
            items.value = items.value.filterNot { it.stationuuid == station.stationuuid } + station
        }

        override fun deleteFavorite(uuid: String) {
            items.value = items.value.filterNot { it.stationuuid == uuid }
        }

        override fun isFavorite(uuid: String): Boolean =
            items.value.any { it.stationuuid == uuid }
    }

    @Test
    fun radioStationTrackIdIsNegativeAndDeterministic() {
        val station = RadioStation(
            stationuuid = "9617a958-0601-11e8-ae97-52543be04c81",
            name = "Deutschlandfunk",
            url = "https://st01.sslstream.dlf.de/dlf/01/128/mp3/stream.mp3"
        )

        val id1 = station.toTrackId()
        val id2 = station.toTrackId()

        assertEquals(id1, id2)
        assertTrue("Radio track ID must be negative to avoid MediaStore collisions", id1 <= -1000L)
    }

    @Test
    fun playlistExtractionSupportsPlsAndM3u() {
        val api = RadioBrowserApi()

        val plsContent = """
            [playlist]
            NumberOfEntries=1
            File1=https://stream.example.com:8000/live.mp3
            Title1=Example Radio
        """.trimIndent()
        assertEquals("https://stream.example.com:8000/live.mp3", api.extractStreamUrlFromPlaylist(plsContent))

        val m3uContent = """
            #EXTM3U
            #EXTINF:-1,Example Jazz
            http://jazz.example.com/stream
        """.trimIndent()
        assertEquals("http://jazz.example.com/stream", api.extractStreamUrlFromPlaylist(m3uContent))

        assertNull(api.extractStreamUrlFromPlaylist("#EXTM3U\n# no stream here"))
    }

    @Test
    fun toggleFavoritePersistsAndRemovesStation() = runBlocking {
        val dao = FakeRadioStationDao()
        val repository = RadioRepository(dao)

        val station = RadioStation(
            stationuuid = "station-1",
            name = "SWR3",
            url = "https://liveradio.swr.de/sw282p3/swr3/play.mp3",
            tags = "pop,rock",
            country = "Germany",
            codec = "MP3",
            bitrate = 128
        )

        repository.toggleFavorite(station)
        val afterAdd = repository.favoriteStations.first()
        assertEquals(1, afterAdd.size)
        assertTrue(afterAdd.first().isFavorite)
        assertEquals("SWR3", afterAdd.first().name)

        repository.toggleFavorite(station)
        val afterRemove = repository.favoriteStations.first()
        assertTrue(afterRemove.isEmpty())
    }

    @Test
    fun addCustomFavoriteStoresValidStation() = runBlocking {
        val dao = FakeRadioStationDao()
        val repository = RadioRepository(dao)

        val added = repository.addCustomFavorite(
            name = "  My LoFi Radio ",
            streamUrl = " https://stream.lofi.fm/live.mp3 ",
            genre = "LoFi"
        )

        val favorites = repository.favoriteStations.first()
        assertEquals(1, favorites.size)
        assertEquals("My LoFi Radio", favorites.first().name)
        assertEquals("https://stream.lofi.fm/live.mp3", favorites.first().url)
        assertEquals("LoFi", favorites.first().tags)
        assertFalse(added.stationuuid.isBlank())
    }
}
