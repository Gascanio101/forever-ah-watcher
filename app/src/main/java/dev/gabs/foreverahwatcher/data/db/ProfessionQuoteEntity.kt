package dev.gabs.foreverahwatcher.data.db

import androidx.room.Entity

@Entity(
    tableName = "profession_quotes",
    primaryKeys = ["houseKey", "itemId"],
)
data class ProfessionQuoteEntity(
    val houseKey: Int,
    val itemId: Long,
    val minUnit: Long?,
    val median24: Long?,
    val median7d: Long?,
    val median30d: Long?,
    val snapshot: String?,
    val fetchedAtEpochMs: Long,
)
