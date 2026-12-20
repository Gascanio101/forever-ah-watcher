package dev.gabs.foreverahwatcher.domain

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Regions auctionhouse.tk.gg publishes. Korea, Taiwan, and unified houses are absent. */
private val TK_REGIONS = setOf("eu", "us")

private val TK_HOUSE_IDS = setOf(
    110, 111, 112, 113, 114, 115, 116, 117, 118, 119, 120, 121, 123, 124, 125,
)

private val BLACKWATER_HOUSE_IDS = setOf(116, 117, 118)

/** Stacking goods. Gear, recipes, and bags are non-commodities, and their sales are estimates. */
private val COMMODITY_CLASSES = setOf(
    "trade goods",
    "consumable",
    "gem",
    "projectile",
    "reagent",
)

/**
 * auctionhouse.tk.gg market key for a Forever AH house.
 * The live keys look like `eu-2-110`: region, Blizzard ruleset 2, and the Blizzard house id.
 * Returns null when that site does not cover the house.
 */
fun tkMarketKey(region: String, houseId: Int, houseType: String = "real"): String? {
    if (houseType.equals("unified", ignoreCase = true) || houseId == 0) return null
    val normalized = region.trim().lowercase(Locale.US)
    if (normalized !in TK_REGIONS || houseId !in TK_HOUSE_IDS) return null
    return "$normalized-2-$houseId"
}

fun tkMarketKey(house: House): String? = tkMarketKey(house.region, house.houseId, house.houseType)

/** Alliance and Horde take 5%. Blackwater, the neutral house, takes 15%. */
fun auctionCutPercent(houseId: Int): Int? {
    if (houseId !in TK_HOUSE_IDS) return null
    return if (houseId in BLACKWATER_HOUSE_IDS) 15 else 5
}

/**
 * Lowest whole-copper resale that still returns [buyCopper] after the auction cut.
 * The sale is rounded up so the copper left after the cut covers the buy price.
 */
fun breakEvenResale(buyCopper: Long, cutPercent: Int): Long? {
    if (buyCopper < 0 || cutPercent !in 0..99) return null
    if (buyCopper == 0L) return 0L
    val keep = 100 - cutPercent
    return (buyCopper * 100 + keep - 1) / keep
}

fun isCommodityClass(itemClass: String?): Boolean {
    val normalized = itemClass?.trim()?.lowercase(Locale.US) ?: return false
    return normalized in COMMODITY_CLASSES
}

data class TkHour(
    val epochMs: Long,
    val ask: Long?,
    val sold: Long?,
    val sure: Long?,
    val added: Long?,
)

data class TkBookLevel(
    val price: Long,
    val units: Long,
    val auctions: Long,
)

data class TkDailyCandle(
    val dayMs: Long,
    val close: Long?,
    val volume: Long?,
    val value: Long?,
)

data class TkItemHistory(
    val marketKey: String,
    val itemId: Long,
    val itemName: String?,
    val itemClass: String?,
    val hours: List<TkHour>,
    val book: List<TkBookLevel>,
    val daily: List<TkDailyCandle>,
) {
    val hasHistory: Boolean get() = hours.isNotEmpty() || book.isNotEmpty() || daily.isNotEmpty()
}

enum class SupplySignal {
    TIGHTENING,
    FLOODING,
    BALANCED,
    UNKNOWN,
}

data class FlowWindow(
    val sold: Long?,
    val sure: Long?,
    val added: Long?,
    val hoursUsed: Int,
    val hoursMissing: Int,
)

data class BookDepth(
    val floorPrice: Long,
    val floorUnits: Long,
    val floorAuctions: Long,
    val nearFloorUnits: Long,
    val wallPrice: Long?,
    val wallUnits: Long?,
    val thinFloor: Boolean,
    val summary: String,
)

data class TradingInsights(
    val marketKey: String,
    val commodity: Boolean,
    val lastHour: FlowWindow,
    val lastDay: FlowWindow,
    val recent: FlowWindow,
    val lastHourSignal: SupplySignal,
    val recentSignal: SupplySignal,
    val book: BookDepth?,
    val marketValue: Long?,
    val marketDays: Int,
    val currentPrice: Long?,
    val cutPercent: Int?,
    val breakEven: Long?,
)

fun supplySignal(added: Long?, sold: Long?): SupplySignal {
    if (added == null || sold == null) return SupplySignal.UNKNOWN
    return when {
        sold > added -> SupplySignal.TIGHTENING
        added > sold -> SupplySignal.FLOODING
        else -> SupplySignal.BALANCED
    }
}

fun supplySignalText(signal: SupplySignal): String {
    return when (signal) {
        SupplySignal.TIGHTENING -> "Supply tightening — more bought than listed"
        SupplySignal.FLOODING -> "Supply flooding — more listed than bought"
        SupplySignal.BALANCED -> "Balanced"
        SupplySignal.UNKNOWN -> "Supply signal unavailable for this hour"
    }
}

/**
 * Sum flow over the hours whose snapshot falls in (`endMs` - [windowMs], `endMs`].
 * A null sold, sure, or added means Blizzard skipped a snapshot, so that hour is left out
 * and counted in [FlowWindow.hoursMissing].
 */
fun flowWindow(hours: List<TkHour>, endMs: Long, windowMs: Long): FlowWindow {
    val start = endMs - windowMs
    var sold = 0L
    var sure = 0L
    var added = 0L
    var soldSeen = false
    var sureSeen = false
    var addedSeen = false
    var used = 0
    var missing = 0
    for (hour in hours) {
        if (hour.epochMs <= start || hour.epochMs > endMs) continue
        if (hour.sold == null && hour.sure == null && hour.added == null) {
            missing++
            continue
        }
        used++
        if (hour.sold == null) {
            missing++
        } else {
            sold += hour.sold
            soldSeen = true
        }
        if (hour.sure != null) {
            sure += hour.sure
            sureSeen = true
        }
        if (hour.added != null) {
            added += hour.added
            addedSeen = true
        }
    }
    return FlowWindow(
        sold = sold.takeIf { soldSeen },
        sure = sure.takeIf { sureSeen },
        added = added.takeIf { addedSeen },
        hoursUsed = used,
        hoursMissing = missing,
    )
}

fun latestHour(hours: List<TkHour>): TkHour? = hours.maxByOrNull { it.epochMs }

/**
 * Units stacked at the lowest price, and within 5% of it, plus the cheapest thick wall above that floor.
 * The floor is thin when it holds fewer units than sold in the last hour, or less than a third of that wall.
 */
fun summarizeBook(book: List<TkBookLevel>, soldLastHour: Long?): BookDepth? {
    val levels = book.filter { it.price >= 0 && it.units > 0 }.sortedBy { it.price }
    val floor = levels.firstOrNull() ?: return null
    // At least 1 copper, so a cheap floor still counts the next price step as nearby.
    val nearCap = floor.price + maxOf(1L, (floor.price * 5) / 100)
    val nearUnits = levels.filter { it.price <= nearCap }.sumOf { it.units }
    val above = levels.drop(1).take(5)
    val wall = above.maxByOrNull { it.units }
    val thin = when {
        soldLastHour != null && soldLastHour > 0 && floor.units < soldLastHour -> true
        wall != null && floor.units * 3 < wall.units -> true
        else -> false
    }
    val thick = !thin && (soldLastHour == null || floor.units >= soldLastHour)
    val summary = buildString {
        append(formatUnits(floor.units))
        append(" units at the floor of ")
        append(formatCopper(floor.price))
        append(". ")
        append(formatUnits(nearUnits))
        append(" units sit within 5% of that price. ")
        if (wall != null) {
            append("The cheapest wall above the floor is ")
            append(formatUnits(wall.units))
            append(" units at ")
            append(formatCopper(wall.price))
            append(". ")
        }
        append(
            when {
                thin -> "The floor is thin, so a small buy can clear it."
                thick -> "The floor is thick, so undercutting has to chew through that stack."
                else -> "The floor is neither thin nor a heavy wall."
            },
        )
    }
    return BookDepth(
        floorPrice = floor.price,
        floorUnits = floor.units,
        floorAuctions = floor.auctions,
        nearFloorUnits = nearUnits,
        wallPrice = wall?.price,
        wallUnits = wall?.units,
        thinFloor = thin,
        summary = summary,
    )
}

/** Volume-weighted average paid over the latest [days] daily candles. Falls back to the median close. */
fun marketValueFromDaily(daily: List<TkDailyCandle>, days: Int = 14): Pair<Long, Int>? {
    if (daily.isEmpty() || days <= 0) return null
    val latest = daily.maxOf { it.dayMs }
    val windowStart = latest - (days - 1L) * 24L * 60L * 60L * 1000L
    val window = daily.filter { it.dayMs >= windowStart }
    if (window.isEmpty()) return null
    var value = 0L
    var volume = 0L
    for (candle in window) {
        val vol = candle.volume ?: continue
        val paid = candle.value ?: continue
        if (vol <= 0 || paid < 0) continue
        volume += vol
        value += paid
    }
    if (volume > 0) return (value.toDouble() / volume.toDouble()).roundToLong() to window.size
    val closes = window.mapNotNull { it.close }.sorted()
    if (closes.isEmpty()) return null
    return closes[closes.size / 2] to window.size
}

fun priceVsMarketText(price: Long, market: Long): String {
    if (market <= 0) return "${formatCopper(price)} compared with the 14-day market value."
    val pct = ((price - market).toDouble() / market.toDouble()) * 100.0
    val rounded = abs(pct).roundToInt()
    val relation = when {
        rounded == 0 -> "in line with"
        pct < 0 -> "$rounded% below"
        else -> "$rounded% above"
    }
    return "${formatCopper(price)} is $relation the 14-day market value of ${formatCopper(market)}."
}

fun buildTradingInsights(
    history: TkItemHistory,
    houseId: Int,
    currentPrice: Long?,
): TradingInsights {
    val latest = latestHour(history.hours)
    val end = latest?.epochMs ?: 0L
    val lastHour = if (latest == null) {
        FlowWindow(null, null, null, 0, 0)
    } else {
        FlowWindow(
            sold = latest.sold,
            sure = latest.sure,
            added = latest.added,
            hoursUsed = if (latest.sold != null || latest.added != null) 1 else 0,
            hoursMissing = if (latest.sold == null && latest.added == null) 1 else 0,
        )
    }
    val dayMs = 24L * 60L * 60L * 1000L
    val lastDay = if (latest == null) FlowWindow(null, null, null, 0, 0) else flowWindow(history.hours, end, dayMs)
    val recent = if (latest == null) FlowWindow(null, null, null, 0, 0) else flowWindow(history.hours, end, 6L * 60L * 60L * 1000L)
    val market = marketValueFromDaily(history.daily)
    val price = currentPrice ?: latest?.ask
    val cut = auctionCutPercent(houseId)
    val breakEven = if (price != null && cut != null) breakEvenResale(price, cut) else null
    return TradingInsights(
        marketKey = history.marketKey,
        commodity = isCommodityClass(history.itemClass),
        lastHour = lastHour,
        lastDay = lastDay,
        recent = recent,
        lastHourSignal = supplySignal(lastHour.added, lastHour.sold),
        recentSignal = supplySignal(recent.added, recent.sold),
        book = summarizeBook(history.book, lastHour.sold),
        marketValue = market?.first,
        marketDays = market?.second ?: 0,
        currentPrice = price,
        cutPercent = cut,
        breakEven = breakEven,
    )
}

fun salesLine(window: FlowWindow, commodity: Boolean, label: String): String {
    val sold = window.sold
    if (sold == null) {
        return if (window.hoursMissing > 0) {
            "$label: no comparable snapshot, so sales for that hour are unknown."
        } else {
            "$label: no sales figure yet."
        }
    }
    val sure = window.sure
    val confirmed = when {
        !commodity -> "estimated, because this is not a commodity"
        sure != null -> "${formatUnits(sure)} confirmed"
        else -> "confirmed count unavailable"
    }
    val missing = if (window.hoursMissing > 0) {
        " ${window.hoursMissing} hour${if (window.hoursMissing == 1) "" else "s"} had no comparison and ${if (window.hoursMissing == 1) "is" else "are"} left out."
    } else {
        ""
    }
    return "$label: ${formatUnits(sold)} sold ($confirmed).$missing"
}

fun supplyLine(window: FlowWindow, signal: SupplySignal, label: String): String {
    val added = window.added
    val sold = window.sold
    if (added == null || sold == null) return "$label: ${supplySignalText(SupplySignal.UNKNOWN)}."
    return "$label: ${formatUnits(added)} listed, ${formatUnits(sold)} sold. ${supplySignalText(signal)}."
}

fun cutLine(insights: TradingInsights): String? {
    val price = insights.currentPrice ?: return null
    val cut = insights.cutPercent ?: return null
    val breakEven = insights.breakEven ?: return null
    val house = if (cut == 15) "Blackwater" else "Alliance and Horde"
    return "Buying at ${formatCopper(price)} breaks even at ${formatCopper(breakEven)} after the $cut% $house cut."
}

/**
 * Notification sold line. Prefer auctionhouse.tk.gg's hourly sold count.
 * A null hour, or a failed lookup, keeps the snapshot-diff or daily-rate estimate.
 */
fun notificationSoldLabel(
    tkSold: Long?,
    tkSure: Long?,
    commodity: Boolean,
    fallback: SoldEstimate,
): String {
    if (tkSold == null || tkSold < 0) return fallback.display()
    val sold = formatUnits(tkSold)
    return if (!commodity) {
        "Sold last hr: $sold (estimated)"
    } else if (tkSure != null && tkSure >= 0) {
        "Sold last hr: $sold (${formatUnits(tkSure)} confirmed)"
    } else {
        "Sold last hr: $sold"
    }
}

fun formatUnits(units: Long): String {
    return java.text.NumberFormat.getIntegerInstance(Locale.US).format(units)
}
