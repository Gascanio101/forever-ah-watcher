package dev.gabs.foreverahwatcher.domain

import kotlin.math.abs
import kotlin.math.roundToInt

const val DEFAULT_OPPORTUNITY_THRESHOLD_PCT = 40
const val CHEAP_DELTA_PCT = -10
const val HIGH_DELTA_PCT = 10

enum class MedianWindow(val label: String) {
    HOURS_24("24h"),
    DAYS_7("7d"),
    DAYS_30("30d"),
}

val DEFAULT_MEDIAN_WINDOW = MedianWindow.DAYS_7

enum class PriceBand {
    OPPORTUNITY,
    CHEAP,
    FAIR,
    HIGH,
    UNKNOWN,
}

enum class TrendDirection {
    UP,
    DOWN,
    FLAT,
}

enum class TrendSteepness {
    SLIGHT,
    MEDIUM,
    STEEP,
}

data class TrendReading(
    val direction: TrendDirection,
    val steepness: TrendSteepness,
    val changePct: Double,
)

fun cleanOpportunityThreshold(raw: Int): Int = raw.coerceIn(1, 90)

fun percentDelta(priceCopper: Long?, medianCopper: Long?): Double? {
    if (priceCopper == null || medianCopper == null || medianCopper <= 0L || priceCopper < 0L) return null
    return ((priceCopper - medianCopper).toDouble() / medianCopper.toDouble()) * 100.0
}

/**
 * Four price bands against the selected period median.
 * Opportunity is at or below the item's threshold. Cheap runs from -10%
 * down to just above that threshold. Fair is -9% through +9%. High is +10% and up.
 */
fun classifyPriceBand(
    priceCopper: Long?,
    medianCopper: Long?,
    opportunityThresholdPct: Int = DEFAULT_OPPORTUNITY_THRESHOLD_PCT,
): PriceBand {
    val delta = percentDelta(priceCopper, medianCopper) ?: return PriceBand.UNKNOWN
    val threshold = cleanOpportunityThreshold(opportunityThresholdPct)
    return when {
        delta <= -threshold -> PriceBand.OPPORTUNITY
        delta <= CHEAP_DELTA_PCT -> PriceBand.CHEAP
        delta < HIGH_DELTA_PCT -> PriceBand.FAIR
        else -> PriceBand.HIGH
    }
}

fun formatSignedPercent(deltaPct: Double?): String {
    if (deltaPct == null) return ""
    val rounded = deltaPct.roundToInt()
    return if (rounded > 0) "(+$rounded%)" else "($rounded%)"
}

fun medianFor(window: MedianWindow, median24: Long?, median7d: Long?, median30d: Long?): Long? {
    return when (window) {
        MedianWindow.HOURS_24 -> median24
        MedianWindow.DAYS_7 -> median7d
        MedianWindow.DAYS_30 -> median30d
    }
}

/** Median of the hourly median prices inside [hours], falling back to the lowest buyout. */
fun periodMedianCopper(points: List<HistoryPoint>, endEpochMs: Long, hours: Long): Long? {
    if (hours <= 0L) return null
    val start = endEpochMs - hours * 60L * 60L * 1000L
    val values = points.mapNotNull { point ->
        val epoch = point.epochMs() ?: return@mapNotNull null
        if (epoch < start || epoch > endEpochMs) return@mapNotNull null
        point.medianUnit ?: point.minUnit
    }.sorted()
    if (values.isEmpty()) return null
    return values[values.size / 2]
}

fun priceNear(points: List<HistoryPoint>, targetEpochMs: Long): Long? {
    val dated = points.mapNotNull { point ->
        val epoch = point.epochMs() ?: return@mapNotNull null
        val price = point.minUnit ?: return@mapNotNull null
        epoch to price
    }
    if (dated.isEmpty()) return null
    return dated.minBy { abs(it.first - targetEpochMs) }.second
}

fun priceTrend(currentCopper: Long?, earlierCopper: Long?): TrendReading? {
    val change = percentDelta(currentCopper, earlierCopper) ?: return null
    val direction = when {
        change > 0.5 -> TrendDirection.UP
        change < -0.5 -> TrendDirection.DOWN
        else -> TrendDirection.FLAT
    }
    return TrendReading(direction, steepnessFor(abs(change)), change)
}

/**
 * Supply trend from units sold versus units listed.
 * More sold than supplied is uptrending. Steepness follows the size of that gap.
 */
fun supplyTrend(sold: Long?, added: Long?): TrendReading? {
    if (sold == null || added == null) return null
    val base = maxOf(sold, added, 1L).toDouble()
    val change = ((sold - added).toDouble() / base) * 100.0
    val direction = when {
        sold > added -> TrendDirection.UP
        added > sold -> TrendDirection.DOWN
        else -> TrendDirection.FLAT
    }
    return TrendReading(direction, steepnessFor(abs(change)), change)
}

fun steepnessFor(absChangePct: Double): TrendSteepness {
    return when {
        absChangePct < 15.0 -> TrendSteepness.SLIGHT
        absChangePct < 40.0 -> TrendSteepness.MEDIUM
        else -> TrendSteepness.STEEP
    }
}

fun trendLabel(direction: TrendDirection): String {
    return when (direction) {
        TrendDirection.UP -> "Uptrending"
        TrendDirection.DOWN -> "Downtrending"
        TrendDirection.FLAT -> "Flat"
    }
}

fun watchlistNeedsRefresh(
    lastCheckedAtEpochMs: List<Long?>,
    nowEpochMs: Long,
    ttlMs: Long = ITEM_CACHE_TTL_MS,
): Boolean {
    if (lastCheckedAtEpochMs.isEmpty()) return false
    return lastCheckedAtEpochMs.any { checked ->
        checked == null || nowEpochMs - checked > ttlMs
    }
}

private fun HistoryPoint.epochMs(): Long? {
    val raw = ts ?: return null
    return runCatching { java.time.Instant.parse(raw).toEpochMilli() }.getOrNull()
}
