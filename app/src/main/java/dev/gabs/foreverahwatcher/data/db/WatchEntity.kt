package dev.gabs.foreverahwatcher.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.gabs.foreverahwatcher.domain.TriggerMode

@Entity(
    tableName = "watches",
    indices = [
        Index(value = ["itemId", "houseKey"], unique = true),
        Index(value = ["enabled"]),
        Index(value = ["houseKey"]),
    ],
)
data class WatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemId: Long,
    val name: String,
    val quality: String?,
    val houseKey: Int,
    val targetCopper: Long,
    val mode: String,
    val enabled: Boolean,
    val consecutiveHours: Int = 0,
    val lastTickAtEpochMs: Long? = null,
    val lastNotifiedSnapshot: String? = null,
    val lastCheckedAtEpochMs: Long? = null,
    val lastLowestCopper: Long? = null,
    val lastMatchUnits: Long? = null,
    val soldEstimateUnits: Double? = null,
    val soldSource: String? = null,
    val soldLabel: String? = null,
    val snapshotJson: String? = null,
    val snapshotAsOf: String? = null,
    val snapshotComplete: Boolean = false,
    val lastError: String? = null,
    val categoryId: Long = 1,
    val marketValueCopper: Long? = null,
    val trendPct: Double? = null,
    val sold24: Long? = null,
    val sure24: Long? = null,
    val added24: Long? = null,
    val supplySignal: String? = null,
    val recommendation: String? = null,
    val recommendationReason: String? = null,
    val dataAsOf: String? = null,
    val liquidityLabel: String? = null,
    @ColumnInfo(defaultValue = "40")
    val opportunityThresholdPct: Int = 40,
    val median24Copper: Long? = null,
    val median7dCopper: Long? = null,
    val median30dCopper: Long? = null,
    val listedUnits: Long? = null,
    val listingCount: Long? = null,
    val price24hAgoCopper: Long? = null,
    val soldLastHour: Long? = null,
    val addedLastHour: Long? = null,
)

fun WatchEntity.triggerMode(): TriggerMode {
    return if (mode == TriggerMode.SELL.name) TriggerMode.SELL else TriggerMode.BUY
}
