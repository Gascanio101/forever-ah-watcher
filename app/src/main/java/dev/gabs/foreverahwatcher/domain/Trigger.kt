package dev.gabs.foreverahwatcher.domain

import java.text.NumberFormat
import java.util.Locale

enum class TriggerMode {
    BUY,
    SELL,
}

/**
 * Buy alerts when the cheapest buyout is at or below the target.
 * Sell alerts when the cheapest buyout is at or above the target.
 * No buyout (empty house, or bid-only) does not meet either target.
 */
fun meetsTarget(mode: TriggerMode, lowestBuyoutCopper: Long?, targetCopper: Long): Boolean {
    val price = lowestBuyoutCopper ?: return false
    if (price < 0) return false
    return when (mode) {
        TriggerMode.BUY -> price <= targetCopper
        TriggerMode.SELL -> price >= targetCopper
    }
}

fun lowestBuyout(lots: List<AuctionLot>): Long? {
    return lots.mapNotNull { it.unitBuyout }.filter { it >= 0 }.minOrNull()
}

/** Units (stack size × grouped auction count) whose unit buyout meets the target. */
fun matchingUnits(mode: TriggerMode, lots: List<AuctionLot>, targetCopper: Long): Long {
    var total = 0L
    for (lot in lots) {
        val price = lot.unitBuyout ?: continue
        if (price < 0) continue
        val hit = when (mode) {
            TriggerMode.BUY -> price <= targetCopper
            TriggerMode.SELL -> price >= targetCopper
        }
        if (!hit) continue
        val units = lot.quantity.coerceAtLeast(0).toLong() * lot.count.coerceAtLeast(0).toLong()
        total += units
    }
    return total
}

fun targetPhrase(mode: TriggerMode, targetCopper: Long): String {
    val price = formatCopper(targetCopper)
    return when (mode) {
        TriggerMode.BUY -> "Buy ≤ $price"
        TriggerMode.SELL -> "Sell ≥ $price"
    }
}

fun matchPhrase(mode: TriggerMode, units: Long): String {
    val n = NumberFormat.getIntegerInstance(Locale.US).format(units)
    return when (mode) {
        TriggerMode.BUY -> "$n items at or below target"
        TriggerMode.SELL -> "$n items at or above target"
    }
}

fun streakPhrase(hours: Int): String = "At target: ${hours.coerceAtLeast(0)}h"
