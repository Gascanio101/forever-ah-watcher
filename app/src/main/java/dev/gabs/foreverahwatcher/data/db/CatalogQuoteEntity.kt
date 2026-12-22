package dev.gabs.foreverahwatcher.data.db

import androidx.room.Entity

@Entity(tableName = "catalog_quotes", primaryKeys = ["houseKey", "itemId"])
data class CatalogQuoteEntity(
    val houseKey: Int,
    val itemId: Long,
    val minUnit: Long?,
    val marketValue: Long?,
    val quantity: Long?,
    val snapshot: String?,
    val fetchedAtEpochMs: Long,
)

data class CatalogQuoteRow(
    val itemId: Long,
    val name: String,
    val minUnit: Long?,
    val marketValue: Long?,
    val quantity: Long?,
)
