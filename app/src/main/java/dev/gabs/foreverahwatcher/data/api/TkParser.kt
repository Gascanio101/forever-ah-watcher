package dev.gabs.foreverahwatcher.data.api

import dev.gabs.foreverahwatcher.domain.TkBookLevel
import dev.gabs.foreverahwatcher.domain.TkDailyCandle
import dev.gabs.foreverahwatcher.domain.TkHour
import dev.gabs.foreverahwatcher.domain.TkItemHistory
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Lenient reader for `GET /api/m/{key}/item/{id}`.
 * Hourly stats are parallel arrays named by `f`. A null flow field means the
 * previous snapshot was missing, and it stays null instead of becoming zero.
 */
fun parseTkItemHistory(element: JsonElement, fallbackKey: String, itemId: Long): TkItemHistory {
    val root = element as? JsonObject ?: throw ForeverAhException("auctionhouse.tk.gg sent a response the app couldn't read")
    val house = root.obj("house")
    val item = root.obj("item")
    val names = root.arr("f")?.mapNotNull { (it as? JsonPrimitive)?.content }.orEmpty()
    val series = root.obj("series")
    val times = series?.arr("t").orEmpty()
    val columns = names.associateWith { name -> series?.arr(name) }
    val hours = times.mapIndexedNotNull { index, raw ->
        val epoch = raw.longValue() ?: return@mapIndexedNotNull null
        TkHour(
            epochMs = epoch,
            ask = columns["ask"].longAt(index),
            sold = columns["sold"].longAt(index),
            sure = columns["sure"].longAt(index),
            added = columns["added"].longAt(index),
        )
    }
    val book = root.arr("book")?.mapNotNull { row ->
        val cells = row as? JsonArray ?: return@mapNotNull null
        val price = cells.getOrNull(0).longValue() ?: return@mapNotNull null
        val units = cells.getOrNull(1).longValue() ?: return@mapNotNull null
        val auctions = cells.getOrNull(2).longValue() ?: 0L
        TkBookLevel(price = price, units = units, auctions = auctions)
    }.orEmpty()
    val dailyRoot = root.obj("daily")
    val dailyNames = dailyRoot?.arr("f")?.mapNotNull { (it as? JsonPrimitive)?.content }.orEmpty()
    val dailyIndex = dailyNames.withIndex().associate { it.value to it.index }
    val daily = dailyRoot?.arr("rows")?.mapNotNull { row ->
        val cells = row as? JsonArray ?: return@mapNotNull null
        val day = cells.longAtName(dailyIndex, "d") ?: return@mapNotNull null
        TkDailyCandle(
            dayMs = day,
            close = cells.longAtName(dailyIndex, "close"),
            volume = cells.longAtName(dailyIndex, "vol"),
            value = cells.longAtName(dailyIndex, "value"),
        )
    }.orEmpty()
    return TkItemHistory(
        marketKey = house?.stringOrNull("key") ?: fallbackKey,
        itemId = item?.longOrNull("id") ?: itemId,
        itemName = item?.stringOrNull("name"),
        itemClass = item?.stringOrNull("cls"),
        hours = hours,
        book = book,
        daily = daily,
    )
}

fun parseTkOverview(element: JsonElement, fallbackKey: String): dev.gabs.foreverahwatcher.domain.TkOverview {
    val root = element as? JsonObject ?: throw ForeverAhException("auctionhouse.tk.gg sent a response the app couldn't read")
    val names = root.arr("f")?.mapNotNull { (it as? JsonPrimitive)?.content }.orEmpty()
    val index = names.withIndex().associate { it.value to it.index }
    val house = root.obj("house")
    val items = root.arr("items")?.mapNotNull { row ->
        val obj = row.asObj() ?: return@mapNotNull null
        val id = obj.longOrNull("id") ?: return@mapNotNull null
        val values = obj.arr("o")
        val soldHours = obj.arr("v")
        val asks = obj.arr("s")
        id to dev.gabs.foreverahwatcher.domain.TkOverviewItem(
            itemId = id,
            itemClass = obj.stringOrNull("cls"),
            nonCommodity = (obj.longOrNull("nc") ?: 0L) == 1L,
            ask = values.longField(index, "ask"),
            median = values.longField(index, "median"),
            listed = values.longField(index, "listed"),
            listings = values.longField(index, "listings"),
            sold24 = values.longField(index, "vol24"),
            sure24 = values.longField(index, "sure24"),
            added24 = values.longField(index, "added24"),
            soldLastHour = soldHours?.lastOrNull().longValue(),
            ask24hAgo = asks?.firstOrNull().longValue(),
        )
    }?.toMap().orEmpty()
    return dev.gabs.foreverahwatcher.domain.TkOverview(
        marketKey = house?.stringOrNull("key") ?: fallbackKey,
        snapshotMs = root.longOrNull("t") ?: house?.longOrNull("snapshot"),
        items = items,
    )
}

fun parseTkMarkets(element: JsonElement): List<String> {
    val root = element as? JsonObject ?: return emptyList()
    return root.arr("houses")?.mapNotNull { row -> row.asObj()?.stringOrNull("key") }.orEmpty()
}

private fun JsonArray?.longAt(index: Int): Long? = this?.getOrNull(index).longValue()

private fun JsonArray?.longField(index: Map<String, Int>, name: String): Long? {
    val at = index[name] ?: return null
    return this?.getOrNull(at).longValue()
}

private fun JsonArray.longAtName(index: Map<String, Int>, name: String): Long? {
    val at = index[name] ?: return null
    return getOrNull(at).longValue()
}

private fun JsonElement?.longValue(): Long? {
    if (this == null || this is JsonNull) return null
    val primitive = this as? JsonPrimitive ?: return null
    val text = primitive.content.trim()
    if (text.isEmpty() || text == "null") return null
    text.toLongOrNull()?.let { return it }
    return text.toDoubleOrNull()?.toLong()
}
