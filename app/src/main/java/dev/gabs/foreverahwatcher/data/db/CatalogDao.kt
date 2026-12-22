package dev.gabs.foreverahwatcher.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface CatalogDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItems(rows: List<CatalogItemEntity>)

    @Query("SELECT COUNT(*) FROM catalog_items")
    suspend fun itemCount(): Int

    @Query("SELECT * FROM catalog_items WHERE itemId = :itemId LIMIT 1")
    suspend fun find(itemId: Long): CatalogItemEntity?

    @Query("SELECT * FROM catalog_items")
    suspend fun allItems(): List<CatalogItemEntity>

    @Query(
        """
        SELECT * FROM catalog_items
        WHERE nameLower LIKE '%' || :needle || '%' ESCAPE '\'
           OR CAST(itemId AS TEXT) = :raw
           OR CAST(itemId AS TEXT) LIKE '%' || :raw || '%'
        ORDER BY
          CASE
            WHEN CAST(itemId AS TEXT) = :raw THEN 0
            WHEN nameLower = :needle THEN 1
            WHEN nameLower LIKE :needle || '%' ESCAPE '\' THEN 2
            ELSE 3
          END,
          name COLLATE NOCASE
        LIMIT :limit
        """,
    )
    suspend fun search(needle: String, raw: String, limit: Int): List<CatalogItemEntity>

    @Query("SELECT * FROM catalog_sync WHERE houseKey = :houseKey LIMIT 1")
    suspend fun sync(houseKey: Int): CatalogSyncEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSync(row: CatalogSyncEntity)

    @Query("SELECT * FROM payload_cache WHERE kind = :kind AND cacheKey = :cacheKey LIMIT 1")
    suspend fun payload(kind: String, cacheKey: String): PayloadCacheEntity?

    @Query("SELECT * FROM payload_cache WHERE kind = :kind AND cacheKey IN (:cacheKeys)")
    suspend fun payloadsByKeys(kind: String, cacheKeys: List<String>): List<PayloadCacheEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun savePayload(row: PayloadCacheEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun savePayloads(rows: List<PayloadCacheEntity>)

    @Query("DELETE FROM payload_cache WHERE kind = :kind AND cacheKey = :cacheKey")
    suspend fun deletePayload(kind: String, cacheKey: String)

    @Query("SELECT * FROM payload_cache WHERE kind = :kind AND cacheKey LIKE :prefix || '%'")
    suspend fun payloadsForHouse(kind: String, prefix: String): List<PayloadCacheEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveQuotes(rows: List<CatalogQuoteEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveQuote(row: CatalogQuoteEntity)

    @Query("SELECT COUNT(*) FROM catalog_quotes WHERE houseKey = :houseKey")
    suspend fun quoteCount(houseKey: Int): Int

    @Query("SELECT * FROM catalog_quotes WHERE houseKey = :houseKey AND itemId = :itemId LIMIT 1")
    suspend fun quote(houseKey: Int, itemId: Long): CatalogQuoteEntity?

    @Query("SELECT * FROM catalog_quotes WHERE houseKey = :houseKey AND itemId IN (:itemIds)")
    suspend fun quotesForItems(houseKey: Int, itemIds: List<Long>): List<CatalogQuoteEntity>

    @Query(
        """
        SELECT i.itemId AS itemId, i.name AS name, q.minUnit AS minUnit,
               q.marketValue AS marketValue, q.quantity AS quantity
        FROM catalog_quotes q
        INNER JOIN catalog_items i ON i.itemId = q.itemId
        WHERE q.houseKey = :houseKey
        """,
    )
    suspend fun quoteRows(houseKey: Int): List<CatalogQuoteRow>
}
