package dev.gabs.foreverahwatcher.data

import dev.gabs.foreverahwatcher.data.api.ForeverAhException
import dev.gabs.foreverahwatcher.data.api.parseHistory
import dev.gabs.foreverahwatcher.data.api.parseHouses
import dev.gabs.foreverahwatcher.domain.HistorySeries
import dev.gabs.foreverahwatcher.domain.House
import dev.gabs.foreverahwatcher.domain.ItemStats
import dev.gabs.foreverahwatcher.domain.ItemSummary
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

const val SNAPSHOT_SCHEMA_VERSION = 1

data class SnapshotHouseEntry(
    val houseKey: Int,
    val lastSnapshot: String,
    val file: String,
    val itemCount: Int,
    val historyCount: Int,
    val bytesGz: Long,
)

data class SnapshotManifest(
    val schemaVersion: Int,
    val generatedAt: String?,
    val housesUpdatedAt: String?,
    val houses: Map<Int, SnapshotHouseEntry>,
)

data class SnapshotMarketItem(
    val item: ItemSummary,
    val minUnit: Long?,
    val medianUnit: Long?,
    val quantity: Long?,
    val ts: String?,
    val stats: ItemStats,
)

data class HouseSnapshot(
    val schemaVersion: Int,
    val houseKey: Int,
    val lastSnapshot: String,
    val generatedAt: String?,
    val housesRaw: String,
    val houses: List<House>,
    val marketItems: List<SnapshotMarketItem>,
    val professionHistory30d: Map<Long, HistorySeries>,
)

fun parseSnapshotManifest(element: JsonElement): SnapshotManifest {
    val root = element as? JsonObject ?: throw ForeverAhException("Snapshot manifest was not an object")
    val schema = root.long("schema_version")?.toInt() ?: 0
    if (schema != SNAPSHOT_SCHEMA_VERSION) {
        throw ForeverAhException("Snapshot manifest schema $schema is not supported")
    }
    val housesObj = root["houses"] as? JsonObject
        ?: throw ForeverAhException("Snapshot manifest is missing houses")
    val houses = housesObj.mapNotNull { (key, value) ->
        val houseKey = key.toIntOrNull() ?: return@mapNotNull null
        val obj = value as? JsonObject ?: return@mapNotNull null
        val lastSnapshot = obj.string("last_snapshot") ?: return@mapNotNull null
        val file = obj.string("file") ?: "snapshot-house-$houseKey.json.gz"
        houseKey to SnapshotHouseEntry(
            houseKey = houseKey,
            lastSnapshot = lastSnapshot,
            file = file,
            itemCount = obj.long("item_count")?.toInt() ?: 0,
            historyCount = obj.long("history_count")?.toInt() ?: 0,
            bytesGz = obj.long("bytes_gz") ?: 0L,
        )
    }.toMap()
    if (houses.isEmpty()) throw ForeverAhException("Snapshot manifest has no houses")
    return SnapshotManifest(
        schemaVersion = schema,
        generatedAt = root.string("generated_at"),
        housesUpdatedAt = root.string("houses_updated_at"),
        houses = houses,
    )
}

fun parseHouseSnapshot(element: JsonElement): HouseSnapshot {
    val root = element as? JsonObject ?: throw ForeverAhException("House snapshot was not an object")
    val schema = root.long("schema_version")?.toInt() ?: 0
    if (schema != SNAPSHOT_SCHEMA_VERSION) {
        throw ForeverAhException("House snapshot schema $schema is not supported")
    }
    val houseKey = root.long("house_key")?.toInt()
        ?: throw ForeverAhException("House snapshot is missing house_key")
    val lastSnapshot = root.string("last_snapshot")
        ?: throw ForeverAhException("House snapshot is missing last_snapshot")
    val housesElement = root["houses"] ?: throw ForeverAhException("House snapshot is missing houses")
    val houses = parseHouses(housesElement)
    val housesRaw = when (housesElement) {
        is JsonArray -> housesElement.toString()
        is JsonObject -> (housesElement["houses"] ?: housesElement["data"] ?: housesElement).toString()
        else -> throw ForeverAhException("House snapshot houses were not recognized")
    }
    val marketItems = (root["market_items"] as? JsonArray).orEmpty().mapNotNull { row ->
        (row as? JsonObject)?.let(::parseSnapshotMarketItem)
    }
    if (marketItems.isEmpty()) throw ForeverAhException("House snapshot has no market items")
    val historyObj = root["profession_history_30d"] as? JsonObject
    val histories = historyObj?.mapNotNull { (key, value) ->
        val itemId = key.toLongOrNull() ?: return@mapNotNull null
        itemId to parseHistory(value)
    }?.toMap().orEmpty()
    return HouseSnapshot(
        schemaVersion = schema,
        houseKey = houseKey,
        lastSnapshot = lastSnapshot,
        generatedAt = root.string("generated_at"),
        housesRaw = housesRaw,
        houses = houses,
        marketItems = marketItems,
        professionHistory30d = histories,
    )
}

private fun parseSnapshotMarketItem(obj: JsonObject): SnapshotMarketItem? {
    val itemId = obj.long("item_id") ?: return null
    return SnapshotMarketItem(
        item = ItemSummary(
            itemId = itemId,
            name = obj.string("name") ?: "Item #$itemId",
            quality = obj.string("quality"),
            itemClass = obj.string("item_class"),
            itemSubclass = obj.string("item_subclass"),
            hasIcon = obj.bool("has_icon") ?: true,
        ),
        minUnit = obj.long("min_unit"),
        medianUnit = obj.long("median_unit"),
        quantity = obj.long("quantity"),
        ts = obj.string("ts"),
        stats = ItemStats(
            marketValue = obj.long("market_value"),
            historicalValue = obj.long("historical_value"),
            trendPct = obj.double("trend_pct"),
            soldPerDay = obj.double("sold_per_day"),
            daysSeen = obj.long("days_seen")?.toInt(),
        ),
    )
}

private fun JsonObject.string(name: String): String? {
    val primitive = this[name] as? JsonPrimitive ?: return null
    val text = primitive.content
    return text.takeIf { it.isNotBlank() && it != "null" }
}

private fun JsonObject.long(name: String): Long? {
    val primitive = this[name] as? JsonPrimitive ?: return null
    val text = primitive.content.trim()
    if (text.isEmpty() || text == "null") return null
    return text.toLongOrNull() ?: text.toDoubleOrNull()?.toLong()
}

private fun JsonObject.double(name: String): Double? {
    val primitive = this[name] as? JsonPrimitive ?: return null
    val text = primitive.content.trim()
    if (text.isEmpty() || text == "null") return null
    return text.toDoubleOrNull()
}

private fun JsonObject.bool(name: String): Boolean? {
    val primitive = this[name] as? JsonPrimitive ?: return null
    return when (primitive.content.lowercase()) {
        "true" -> true
        "false" -> false
        else -> null
    }
}
