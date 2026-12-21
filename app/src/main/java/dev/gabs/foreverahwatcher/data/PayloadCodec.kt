package dev.gabs.foreverahwatcher.data

import dev.gabs.foreverahwatcher.CachedLatest
import dev.gabs.foreverahwatcher.data.api.parseHistory
import dev.gabs.foreverahwatcher.data.api.parseJsonBody
import dev.gabs.foreverahwatcher.data.api.parseStats
import dev.gabs.foreverahwatcher.data.api.parseTkItemHistory
import dev.gabs.foreverahwatcher.domain.HistoryPoint
import dev.gabs.foreverahwatcher.domain.HistorySeries
import dev.gabs.foreverahwatcher.domain.ItemStats
import dev.gabs.foreverahwatcher.domain.ItemSummary
import dev.gabs.foreverahwatcher.domain.TkItemHistory
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

fun encodeLatest(value: CachedLatest): String {
    return buildJsonObject {
        if (value.copper == null) put("copper", JsonNull) else put("copper", value.copper)
        if (value.ts == null) put("ts", JsonNull) else put("ts", value.ts)
    }.toString()
}

fun decodeLatest(json: String): CachedLatest {
    val obj = parseJsonBody(json) as? JsonObject ?: return CachedLatest(null, null)
    val copper = (obj["copper"] as? JsonPrimitive)?.content?.toLongOrNull()
    val ts = (obj["ts"] as? JsonPrimitive)?.content?.takeIf { it != "null" }
    return CachedLatest(copper, ts)
}

fun encodeStats(stats: ItemStats): String {
    return buildJsonObject {
        stats.marketValue?.let { put("market_value", it) }
        stats.historicalValue?.let { put("historical_value", it) }
        stats.trendPct?.let { put("trend_pct", it) }
        stats.soldPerDay?.let { put("sold_per_day", it) }
        stats.daysSeen?.let { put("days_seen", it) }
    }.toString()
}

fun decodeStats(json: String): ItemStats = parseStats(parseJsonBody(json))

fun encodeHistory(series: HistorySeries): String {
    return buildJsonObject {
        series.resolution?.let { put("resolution", it) }
        series.from?.let { put("from", it) }
        series.to?.let { put("to", it) }
        series.itemName?.let { name ->
            put("item", buildJsonObject { put("name", name) })
        }
        put(
            "points",
            buildJsonArray {
                series.points.forEach { point -> add(encodeHistoryPoint(point)) }
            },
        )
    }.toString()
}

fun decodeHistory(json: String): HistorySeries = parseHistory(parseJsonBody(json))

fun decodeTkHistory(json: String, marketKey: String, itemId: Long): TkItemHistory {
    return parseTkItemHistory(parseJsonBody(json, source = "auctionhouse.tk.gg"), marketKey, itemId)
}

fun catalogEntity(item: ItemSummary) = dev.gabs.foreverahwatcher.data.db.CatalogItemEntity(
    itemId = item.itemId,
    name = item.name,
    nameLower = item.name.lowercase(),
    quality = item.quality,
    itemClass = item.itemClass,
    itemSubclass = item.itemSubclass,
    hasIcon = item.hasIcon,
)

fun catalogSummary(row: dev.gabs.foreverahwatcher.data.db.CatalogItemEntity) = ItemSummary(
    itemId = row.itemId,
    name = row.name,
    quality = row.quality,
    itemClass = row.itemClass,
    itemSubclass = row.itemSubclass,
    hasIcon = row.hasIcon,
)

private fun encodeHistoryPoint(point: HistoryPoint) = buildJsonObject {
    point.ts?.let { put("ts", it) }
    point.minUnit?.let { put("min_unit", it) }
    point.medianUnit?.let { put("median_unit", it) }
    point.quantity?.let { put("quantity", it) }
    point.listings?.let { put("listings", it) }
    point.hourlySold?.let { put("sold", it) }
}
