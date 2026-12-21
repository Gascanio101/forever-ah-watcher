package dev.gabs.foreverahwatcher.domain

import java.time.Instant
import java.time.temporal.ChronoUnit

/** Forever AH publishes a new snapshot about once an hour. */
const val HOURLY_CACHE_TTL_MS = 60L * 60L * 1000L

fun hourlyCacheIsFresh(
    fetchedAtEpochMs: Long?,
    nowEpochMs: Long,
    ttlMs: Long = HOURLY_CACHE_TTL_MS,
): Boolean {
    if (fetchedAtEpochMs == null || fetchedAtEpochMs <= 0L) return false
    return nowEpochMs - fetchedAtEpochMs <= ttlMs
}

fun hourlyCacheIsFresh(
    stamp: CacheStamp?,
    nowEpochMs: Long,
    snapshot: String?,
    ttlMs: Long = HOURLY_CACHE_TTL_MS,
): Boolean {
    if (stamp == null) return false
    if (!hourlyCacheIsFresh(stamp.fetchedAtEpochMs, nowEpochMs, ttlMs)) return false
    if (!snapshot.isNullOrBlank() && !stamp.snapshot.isNullOrBlank() && stamp.snapshot != snapshot) return false
    return true
}

/**
 * A shorter hourly window can be sliced from a longer cached series.
 * 24h comes from 7d or 30d. 7d comes from 30d. Daily All stays on its own fetch.
 */
fun historyDonors(range: HistoryRange): List<HistoryRange> {
    return when (range) {
        HistoryRange.HOURS_24 -> listOf(HistoryRange.DAYS_7, HistoryRange.DAYS_30)
        HistoryRange.DAYS_7 -> listOf(HistoryRange.DAYS_30)
        HistoryRange.DAYS_30, HistoryRange.ALL -> emptyList()
    }
}

fun sliceHistory(
    series: HistorySeries,
    range: HistoryRange,
    now: Instant,
): HistorySeries {
    val hours = range.hours ?: return series
    val window = historyWindow(range, now)
    val startMs = window.from.toEpochMilli()
    val endMs = window.to.toEpochMilli()
    val points = series.points.filter { point ->
        val epoch = point.ts?.let { raw -> runCatching { Instant.parse(raw).toEpochMilli() }.getOrNull() }
            ?: return@filter false
        epoch in startMs..endMs
    }
    return series.copy(
        resolution = range.resolution,
        points = points,
        from = window.from.truncatedTo(ChronoUnit.SECONDS).toString(),
        to = window.to.truncatedTo(ChronoUnit.SECONDS).toString(),
    )
}

fun catalogSyncIsFresh(
    fetchedAtEpochMs: Long?,
    complete: Boolean,
    nowEpochMs: Long,
    ttlMs: Long = HOURLY_CACHE_TTL_MS,
): Boolean = complete && hourlyCacheIsFresh(fetchedAtEpochMs, nowEpochMs, ttlMs)
