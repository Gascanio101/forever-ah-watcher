package dev.gabs.foreverahwatcher.data.db

import androidx.room.Entity

@Entity(
    tableName = "owned_mats",
    primaryKeys = ["professionId", "bracketId", "itemId"],
)
data class OwnedMatEntity(
    val professionId: String,
    val bracketId: String,
    val itemId: Long,
)
