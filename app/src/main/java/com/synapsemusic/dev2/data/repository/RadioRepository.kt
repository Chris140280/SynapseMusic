package com.synapsemusic.dev2.data.repository

import com.synapsemusic.dev2.data.db.RadioStationDao
import com.synapsemusic.dev2.data.db.RadioStationEntity
import com.synapsemusic.dev2.data.network.RadioBrowserApi
import com.synapsemusic.dev2.model.RadioStation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

class RadioRepository(
    private val radioStationDao: RadioStationDao
) {
    private val api = RadioBrowserApi()

    val favoriteStations: Flow<List<RadioStation>> = radioStationDao.getAllFavorites().map { entities ->
        entities.map { it.toDomainModel() }
    }

    val favoriteUuids: Flow<Set<String>> = radioStationDao.getAllFavoriteUuids().map { list ->
        list.toSet()
    }

    suspend fun toggleFavorite(station: RadioStation) = withContext(Dispatchers.IO) {
        val isFav = radioStationDao.isFavorite(station.stationuuid)
        if (isFav) {
            radioStationDao.deleteFavorite(station.stationuuid)
        } else {
            radioStationDao.insertFavorite(RadioStationEntity.fromDomainModel(station))
        }
    }

    suspend fun addCustomFavorite(
        name: String,
        streamUrl: String,
        genre: String = "Web Radio"
    ): RadioStation = withContext(Dispatchers.IO) {
        val station = RadioStation(
            stationuuid = "custom-${UUID.randomUUID()}",
            name = name.trim(),
            url = streamUrl.trim(),
            tags = genre.trim(),
            country = "Custom",
            codec = "STREAM",
            bitrate = 128,
            isFavorite = true
        )
        radioStationDao.insertFavorite(RadioStationEntity.fromDomainModel(station))
        station
    }

    suspend fun resolveStationForPlayback(station: RadioStation): RadioStation {
        val resolvedUrl = api.resolvePlaylistUrlIfNeeded(station.url)
        return if (resolvedUrl != station.url) {
            station.copy(url = resolvedUrl)
        } else {
            station
        }
    }

    suspend fun searchStations(query: String = "", tag: String = ""): Result<List<RadioStation>> {
        return try {
            val rawStations = if (query.isBlank() && tag.isBlank()) {
                api.getTopVotedStations()
            } else {
                api.searchStations(query = query, tag = tag)
            }

            val currentFavUuids = favoriteUuids.first()
            val mappedStations = rawStations.map { station ->
                station.copy(isFavorite = currentFavUuids.contains(station.stationuuid))
            }

            Result.success(mappedStations)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
