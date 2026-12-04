package com.synapsemusic.dev2.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.synapsemusic.dev2.model.RadioStation

@Entity(tableName = "favorite_radio_stations")
data class RadioStationEntity(
    @PrimaryKey val stationuuid: String,
    val name: String,
    val url: String,
    val favicon: String?,
    val tags: String,
    val country: String,
    val codec: String,
    val bitrate: Int,
    val votes: Int = 0,
    val addedTimestamp: Long = System.currentTimeMillis()
) {
    fun toDomainModel(): RadioStation {
        return RadioStation(
            stationuuid = stationuuid,
            name = name,
            url = url,
            favicon = favicon,
            tags = tags,
            country = country,
            codec = codec,
            bitrate = bitrate,
            votes = votes,
            isFavorite = true
        )
    }

    companion object {
        fun fromDomainModel(station: RadioStation): RadioStationEntity {
            return RadioStationEntity(
                stationuuid = station.stationuuid,
                name = station.name,
                url = station.url,
                favicon = station.favicon,
                tags = station.tags,
                country = station.country,
                codec = station.codec,
                bitrate = station.bitrate,
                votes = station.votes
            )
        }
    }
}
