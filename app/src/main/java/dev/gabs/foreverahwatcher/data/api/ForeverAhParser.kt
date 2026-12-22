package dev.gabs.foreverahwatcher.data.api

import dev.gabs.foreverahwatcher.domain.AuctionLot
import dev.gabs.foreverahwatcher.domain.AuctionSnapshot
import dev.gabs.foreverahwatcher.domain.HistoryPoint
import dev.gabs.foreverahwatcher.domain.HistorySeries
import dev.gabs.foreverahwatcher.domain.House
import dev.gabs.foreverahwatcher.domain.ItemStats
import dev.gabs.foreverahwatcher.domain.ItemSummary
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/**
 * Lenient readers for the live Forever AH JSON.
 *
 * Verified against `https://forever-ah.com/v1/...` (the `/api/` path is the
 * docs page; `/api/v1/...` is not the JSON root). Unknown fields are ignored.
 * Missing fields become null or empty instead of failing the whole payload.
 * Numbers may arrive as integers, decimals, or numeric strings.
 */
private val HOURLY_SOLD_KEYS = listOf(
    "sold",
    "sold_quantity",
    "quantity_sold",
    "units_sold",
    "hourly_sold",
    "volume",
)

fun parseJsonBody(body: String): JsonElement {
    val trimmed = body.trim()
    if (trimmed.isEmpty()) throw ForeverAhException("Forever AH returned an empty response")
    return try {
        Json.parseToJsonElement(trimmed)
    } catch (_: Exception) {
        throw ForeverAhException("Forever AH sent a response the app couldn't read")
    }
}

fun parseApiError(body: String, code: Int): String {
    val trimmed = body.trim()
    if (trimmed.startsWith("{")) {
        try {
            val message = Json.parseToJsonElement(trimmed).asObj()?.stringOrNull("error")
            if (!message.isNullOrBlank()) return message
        } catch (_: Exception) {
            // Fall through to the raw body.
        }
    }
    if (trimmed.isNotBlank() && !trimmed.startsWith("<")) return trimmed.take(200)
    return "HTTP $code"
}

fun parseHouses(element: JsonElement): List<House> {
    val array = when (element) {
        is JsonArray -> element
        is JsonObject -> element.arr("houses") ?: element.arr("data")
            ?: throw ForeverAhException("Auction house list was not recognized")
        else -> throw ForeverAhException("Auction house list was not recognized")
    }
    return array.mapNotNull { row -> row.asObj()?.let(::parseHouse) }
}

private fun parseHouse(obj: JsonObject): House? {
    val key = obj.longOrNull("house_key")?.toInt() ?: return null
    return House(
        houseKey = key,
        region = obj.stringOrNull("region").orEmpty(),
        rulesetId = obj.longOrNull("ruleset_id")?.toInt() ?: -1,
        houseId = obj.longOrNull("house_id")?.toInt() ?: 0,
        name = obj.stringOrNull("name") ?: "Auction house",
        lastSnapshot = obj.stringOrNull("last_snapshot"),
        houseType = obj.stringOrNull("house_type") ?: "real",
    )
}

fun parseItemDetails(element: JsonElement): ItemSummary? {
    return (element as? JsonObject)?.let(::parseItem)
}

data class MarketPage(
    val asOf: String?,
    val total: Int,
    val items: List<ItemSummary>,
    val quotes: Map<Long, dev.gabs.foreverahwatcher.domain.MarketQuote> = emptyMap(),
    val stats: Map<Long, ItemStats> = emptyMap(),
)

fun parseMarketPage(element: JsonElement): MarketPage {
    val root = element as? JsonObject
    val rows = root?.arr("rows").orEmpty()
    val items = rows.mapNotNull { row ->
        val obj = row.asObj() ?: return@mapNotNull null
        val item = obj.obj("item") ?: obj
        parseItem(item)
    }
    val batch = parseMarketBatch(element)
    val stats = rows.mapNotNull { row ->
        val obj = row.asObj() ?: return@mapNotNull null
        val item = obj.obj("item") ?: obj
        val itemId = item.longOrNull("item_id") ?: obj.longOrNull("item_id") ?: return@mapNotNull null
        val statsObj = obj.obj("stats") ?: return@mapNotNull null
        itemId to parseStats(statsObj)
    }.toMap()
    return MarketPage(
        asOf = root?.stringOrNull("as_of") ?: batch.asOf,
        total = root?.longOrNull("total")?.toInt() ?: items.size,
        items = items,
        quotes = batch.quotes,
        stats = stats,
    )
}

fun parseItems(element: JsonElement): List<ItemSummary> {
    val array = when (element) {
        is JsonArray -> element
        is JsonObject -> element.arr("items") ?: element.arr("results")
            ?: throw ForeverAhException("Item search returned an unexpected response")
        else -> throw ForeverAhException("Item search returned an unexpected response")
    }
    return array.mapNotNull { row -> row.asObj()?.let(::parseItem) }
}

private fun parseItem(obj: JsonObject): ItemSummary? {
    val id = obj.longOrNull("item_id") ?: return null
    return ItemSummary(
        itemId = id,
        name = obj.stringOrNull("name") ?: "Item #$id",
        quality = obj.stringOrNull("quality"),
        itemClass = obj.stringOrNull("item_class"),
        itemSubclass = obj.stringOrNull("item_subclass"),
        hasIcon = obj.boolOrNull("has_icon") ?: true,
    )
}

fun parseAuctions(element: JsonElement): AuctionSnapshot {
    val obj = element as? JsonObject
    val rows = when (element) {
        is JsonArray -> element
        is JsonObject -> obj?.arr("rows") ?: JsonArray(emptyList())
        else -> JsonArray(emptyList())
    }
    return AuctionSnapshot(
        asOf = obj?.stringOrNull("as_of"),
        totalAuctions = obj?.longOrNull("total_auctions"),
        totalQuantity = obj?.longOrNull("total_quantity"),
        lots = rows.mapNotNull { row -> row.asObj()?.let(::parseLot) },
    )
}

private fun parseLot(obj: JsonObject): AuctionLot {
    val quantity = obj.longOrNull("quantity")?.toInt() ?: 0
    val explicitUnit = obj.longOrNull("unit_buyout")
    val buyout = obj.longOrNull("buyout")
    val unit = explicitUnit ?: if (buyout != null && quantity > 0) buyout / quantity else null
    val count = obj.longOrNull("count")?.toInt() ?: 1
    return AuctionLot(
        unitBuyout = unit,
        quantity = quantity,
        count = count,
        timeLeft = obj.stringOrNull("time_left"),
    )
}

fun parseStats(element: JsonElement): ItemStats {
    val root = element as? JsonObject
    val stats = root?.obj("stats") ?: root
    if (stats == null) {
        return ItemStats(null, null, null, null, null)
    }
    return ItemStats(
        marketValue = stats.longOrNull("market_value"),
        historicalValue = stats.longOrNull("historical_value"),
        trendPct = stats.doubleOrNull("trend_pct"),
        soldPerDay = stats.doubleOrNull("sold_per_day"),
        daysSeen = stats.longOrNull("days_seen")?.toInt(),
    )
}

fun parseLatestMin(element: JsonElement): Long? {
    if (element is JsonNull) return null
    return (element as? JsonObject)?.longOrNull("min_unit")
}

fun parseLatestTs(element: JsonElement): String? {
    if (element is JsonNull) return null
    return (element as? JsonObject)?.stringOrNull("ts")
}

fun parseMarketBatch(element: JsonElement): dev.gabs.foreverahwatcher.domain.MarketBatch {
    val root = element as? JsonObject
    val rows = root?.arr("rows").orEmpty()
    val quotes = rows.mapNotNull { row ->
        val obj = row.asObj() ?: return@mapNotNull null
        val item = obj.obj("item")
        val itemId = item?.longOrNull("item_id") ?: obj.longOrNull("item_id") ?: return@mapNotNull null
        val current = obj.obj("current")
        val stats = obj.obj("stats")
        itemId to dev.gabs.foreverahwatcher.domain.MarketQuote(
            itemId = itemId,
            name = item?.stringOrNull("name"),
            minUnit = current?.longOrNull("min_unit"),
            medianUnit = current?.longOrNull("median_unit"),
            quantity = current?.longOrNull("quantity"),
            listings = current?.longOrNull("listings"),
            ts = current?.stringOrNull("ts") ?: root?.stringOrNull("as_of"),
            marketValue = stats?.longOrNull("market_value"),
            trendPct = stats?.doubleOrNull("trend_pct"),
            soldPerDay = stats?.doubleOrNull("sold_per_day"),
        )
    }.toMap()
    return dev.gabs.foreverahwatcher.domain.MarketBatch(
        asOf = root?.stringOrNull("as_of"),
        quotes = quotes,
    )
}

fun parseHistory(element: JsonElement): HistorySeries {
    val obj = element as? JsonObject
    val points = obj?.arr("points") ?: JsonArray(emptyList())
    val itemName = obj?.obj("item")?.stringOrNull("name")
    return HistorySeries(
        resolution = obj?.stringOrNull("resolution"),
        points = points.mapNotNull { row -> row.asObj()?.let(::parseHistoryPoint) },
        itemName = itemName,
        from = obj?.stringOrNull("from"),
        to = obj?.stringOrNull("to"),
    )
}

private fun parseHistoryPoint(obj: JsonObject): HistoryPoint {
    return HistoryPoint(
        ts = obj.stringOrNull("ts"),
        minUnit = obj.longOrNull("min_unit"),
        medianUnit = obj.longOrNull("median_unit"),
        quantity = obj.longOrNull("quantity"),
        listings = obj.longOrNull("listings"),
        hourlySold = hourlySold(obj),
    )
}

private fun hourlySold(point: JsonObject): Double? {
    for (key in HOURLY_SOLD_KEYS) {
        val value = point.doubleOrNull(key) ?: continue
        if (value >= 0.0) return value
    }
    return null
}
