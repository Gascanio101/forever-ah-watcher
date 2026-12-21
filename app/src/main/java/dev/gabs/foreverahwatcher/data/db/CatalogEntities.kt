package dev.gabs.foreverahwatcher.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "catalog_items",
    indices = [Index(value = ["nameLower"])],
)
data class CatalogItemEntity(
    @PrimaryKey val itemId: Long,
    val name: String,
    val nameLower: String,
    val quality: String?,
    val itemClass: String?,
    val itemSubclass: String?,
    val hasIcon: Boolean,
)

@Entity(tableName = "catalog_sync")
data class CatalogSyncEntity(
    @PrimaryKey val houseKey: Int,
    val fetchedAtEpochMs: Long,
    val snapshot: String?,
    val itemCount: Int,
    val complete: Boolean,
)

@Entity(tableName = "payload_cache", primaryKeys = ["kind", "cacheKey"])
data class PayloadCacheEntity(
    val kind: String,
    val cacheKey: String,
    val json: String,
    val snapshot: String?,
    val fetchedAtEpochMs: Long,
)
