package dev.gabs.foreverahwatcher.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfessionDao {
    @Query("SELECT * FROM owned_mats")
    fun observeOwned(): Flow<List<OwnedMatEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun markOwned(row: OwnedMatEntity)

    @Query("DELETE FROM owned_mats WHERE professionId = :professionId AND bracketId = :bracketId AND itemId = :itemId")
    suspend fun clearOwned(professionId: String, bracketId: String, itemId: Long)

    @Query("SELECT * FROM profession_quotes WHERE houseKey = :houseKey")
    suspend fun quotes(houseKey: Int): List<ProfessionQuoteEntity>

    @Query("SELECT * FROM profession_quotes WHERE houseKey = :houseKey AND itemId IN (:itemIds)")
    suspend fun quotesForItems(houseKey: Int, itemIds: List<Long>): List<ProfessionQuoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveQuotes(rows: List<ProfessionQuoteEntity>)
}
