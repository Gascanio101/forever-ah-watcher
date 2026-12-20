package dev.gabs.foreverahwatcher.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WatchDao {
    @Query("SELECT * FROM watches ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<WatchEntity>>

    @Query("SELECT * FROM watches WHERE enabled = 1")
    suspend fun enabled(): List<WatchEntity>

    @Query("SELECT * FROM watches WHERE houseKey = :houseKey")
    suspend fun byHouse(houseKey: Int): List<WatchEntity>

    @Query("SELECT * FROM watches WHERE itemId = :itemId AND houseKey = :houseKey LIMIT 1")
    suspend fun find(itemId: Long, houseKey: Int): WatchEntity?

    @Query("UPDATE watches SET categoryId = :categoryId WHERE id = :id")
    suspend fun setCategory(id: Long, categoryId: Long)

    @Insert
    suspend fun insert(entity: WatchEntity): Long

    @Update
    suspend fun update(entity: WatchEntity)

    @Delete
    suspend fun delete(entity: WatchEntity)
}
