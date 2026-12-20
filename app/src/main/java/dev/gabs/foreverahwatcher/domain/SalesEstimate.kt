package dev.gabs.foreverahwatcher.domain

import java.text.NumberFormat
import java.time.Duration
import java.time.Instant
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

enum class SoldSource {
    HOURLY_HISTORY,
    SNAPSHOT_DIFF,
    DAILY_RATE,
    FIRST_CHECK,
    UNAVAILABLE,
}

data class SoldEstimate(
    val units: Double?,
    val source: SoldSource,
)

fun isAtLeastTwoHoursLeft(timeLeft: String?): Boolean {
    return timeLeft.equals("LONG", ignoreCase = true) ||
        timeLeft.equals("VERY_LONG", ignoreCase = true)
}

/**
 * Units that disappeared between two hourly snapshots while they still had at
 * least two hours left (LONG or VERY_LONG). Those listings were bought or
 * cancelled; they did not simply expire.
 *
 * Listings have no stable auction id, so rows are matched on unit price and
 * stack size. The current side counts every time-left bucket, because a LONG
 * listing can age into MEDIUM within the hour and still be the same stack.
 */
fun estimateSoldFromSnapshots(previous: List<AuctionLot>, current: List<AuctionLot>): Long {
    val previousUnits = eligibleUnitsByStack(previous, longLivedOnly = true)
    val currentUnits = eligibleUnitsByStack(current, longLivedOnly = false)
    var sold = 0L
    for ((key, before) in previousUnits) {
        val after = currentUnits[key] ?: 0L
        if (before > after) sold += before - after
    }
    return sold
}

private fun eligibleUnitsByStack(
    lots: List<AuctionLot>,
    longLivedOnly: Boolean,
): Map<Pair<Long, Int>, Long> {
    val totals = HashMap<Pair<Long, Int>, Long>()
    for (lot in lots) {
        val price = lot.unitBuyout ?: continue
        if (price < 0) continue
        if (longLivedOnly && !isAtLeastTwoHoursLeft(lot.timeLeft)) continue
        val units = lot.quantity.coerceAtLeast(0).toLong() * lot.count.coerceAtLeast(0).toLong()
        if (units == 0L) continue
        val key = price to lot.quantity.coerceAtLeast(0)
        totals[key] = (totals[key] ?: 0L) + units
    }
    return totals
}

/**
 * Prefer an hourly sold field when Forever AH exposes one. Otherwise diff
 * complete snapshots about an hour apart. With no prior snapshot, say so and
 * fall back to `sold_per_day / 24` when that estimate exists.
 */
fun resolveSoldEstimate(
    hourlyHistorySold: Double?,
    hadPreviousSnapshot: Boolean,
    diffAllowed: Boolean,
    previousLots: List<AuctionLot>,
    currentLots: List<AuctionLot>,
    soldPerDay: Double?,
): SoldEstimate {
    if (hourlyHistorySold != null && hourlyHistorySold >= 0.0) {
        return SoldEstimate(hourlyHistorySold, SoldSource.HOURLY_HISTORY)
    }
    if (diffAllowed) {
        return SoldEstimate(
            estimateSoldFromSnapshots(previousLots, currentLots).toDouble(),
            SoldSource.SNAPSHOT_DIFF,
        )
    }
    val perHour = soldPerDay?.takeIf { it >= 0.0 }?.div(24.0)
    if (!hadPreviousSnapshot) {
        return SoldEstimate(perHour, SoldSource.FIRST_CHECK)
    }
    if (perHour != null) {
        return SoldEstimate(perHour, SoldSource.DAILY_RATE)
    }
    return SoldEstimate(null, SoldSource.UNAVAILABLE)
}

fun latestHourlySold(series: HistorySeries?): Double? {
    if (series == null) return null
    val resolution = series.resolution
    if (resolution != null && !resolution.equals("hour", ignoreCase = true)) return null
    return series.points.lastOrNull()?.hourlySold?.takeIf { it >= 0.0 }
}

/** True when two snapshot timestamps are different and roughly one hour apart. */
fun canDiffSnapshots(previousAsOf: String?, currentAsOf: String?): Boolean {
    if (previousAsOf.isNullOrBlank() || currentAsOf.isNullOrBlank()) return false
    if (previousAsOf == currentAsOf) return false
    val previous = parseInstant(previousAsOf) ?: return false
    val current = parseInstant(currentAsOf) ?: return false
    val minutes = Duration.between(previous, current).toMinutes()
    return minutes in 30..180
}

fun parseInstant(text: String): Instant? {
    return try {
        Instant.parse(text)
    } catch (_: Exception) {
        null
    }
}

fun formatEstimateUnits(units: Double): String {
    if (abs(units) >= 100.0) {
        return NumberFormat.getIntegerInstance(Locale.US).format(units.roundToLong())
    }
    val nearest = units.roundToLong()
    if (abs(units - nearest) < 0.05) return nearest.toString()
    return String.format(Locale.US, "%.1f", units)
}

fun SoldEstimate.display(): String {
    return when (source) {
        SoldSource.HOURLY_HISTORY ->
            "Est. sold ~${formatEstimateUnits(units ?: 0.0)} last hour (hourly history)"
        SoldSource.SNAPSHOT_DIFF ->
            "Est. sold ~${formatEstimateUnits(units ?: 0.0)} last hour (listings disappeared with ≥2h left)"
        SoldSource.DAILY_RATE ->
            "Est. sold ~${formatEstimateUnits(units ?: 0.0)}/hour (daily estimate ÷ 24)"
        SoldSource.FIRST_CHECK ->
            if (units != null) {
                "First check · ~${formatEstimateUnits(units)}/hour (daily estimate ÷ 24)"
            } else {
                "First check"
            }
        SoldSource.UNAVAILABLE -> "Estimate unavailable"
    }
}
