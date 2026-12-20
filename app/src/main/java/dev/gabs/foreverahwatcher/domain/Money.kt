package dev.gabs.foreverahwatcher.domain

import java.text.NumberFormat
import java.util.Locale

/** 1 gold = 100 silver = 10,000 copper. */
const val COPPER_PER_SILVER = 100L
const val COPPER_PER_GOLD = 10_000L

data class Gsc(val gold: Long, val silver: Long, val copper: Long)

fun toCopper(gold: Long, silver: Long, copper: Long): Long {
    val g = gold.coerceIn(0, 999_999_999)
    val s = silver.coerceIn(0, 999_999)
    val c = copper.coerceIn(0, 999_999)
    return g * COPPER_PER_GOLD + s * COPPER_PER_SILVER + c
}

fun splitCopper(totalCopper: Long): Gsc {
    val value = when {
        totalCopper == Long.MIN_VALUE -> return Gsc(0, 0, 0)
        totalCopper < 0 -> -totalCopper
        else -> totalCopper
    }
    val gold = value / COPPER_PER_GOLD
    val silver = (value % COPPER_PER_GOLD) / COPPER_PER_SILVER
    val copper = value % COPPER_PER_SILVER
    return Gsc(gold, silver, copper)
}

/**
 * Compact WoW price: `12g 34s 56c`. Zero denominations are omitted, so
 * 1 gold and 5 copper is `1g 5c`. Zero itself is `0c`.
 */
fun formatCopper(copper: Long): String {
    if (copper < 0) {
        if (copper == Long.MIN_VALUE) return "-${formatCopper(Long.MAX_VALUE)}"
        return "-${formatCopper(-copper)}"
    }
    val parts = splitCopper(copper)
    val out = ArrayList<String>(3)
    if (parts.gold > 0) out += "${groupGold(parts.gold)}g"
    if (parts.silver > 0) out += "${parts.silver}s"
    if (parts.copper > 0 || out.isEmpty()) out += "${parts.copper}c"
    return out.joinToString(" ")
}

private fun groupGold(gold: Long): String {
    if (gold < 1000) return gold.toString()
    return NumberFormat.getIntegerInstance(Locale.US).format(gold)
}
