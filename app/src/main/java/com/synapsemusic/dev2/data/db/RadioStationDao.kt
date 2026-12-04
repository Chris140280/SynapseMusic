package com.synapsemusic.dev2.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RadioStationDao {
    @Query("SELECT * FROM favorite_radio_stations ORDER BY addedTimestamp DESC")
    fun getAllFavorites(): Flow<List<RadioStationEntity>>

    @Query("SELECT * FROM favorite_radio_stations ORDER BY addedTimestamp DESC")
    fun getAllFavoritesSync(): List<RadioStationEntity>

    @Query("SELECT * FROM favorite_radio_stations WHERE stationuuid = :uuid LIMIT 1")
    fun getFavoriteByUuidSync(uuid: String): RadioStationEntity?

    @Query("SELECT stationuuid FROM favorite_radio_stations")
    fun getAllFavoriteUuids(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertFavorite(station: RadioStationEntity)

    @Query("DELETE FROM favorite_radio_stations WHERE stationuuid = :uuid")
    fun deleteFavorite(uuid: String)

    @Query("SELECT EXISTS(SELECT 1 FROM favorite_radio_stations WHERE stationuuid = :uuid)")
    fun isFavorite(uuid: String): Boolean
}
