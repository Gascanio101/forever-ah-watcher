package dev.gabs.foreverahwatcher.domain

import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * Fallback age window used only when the current API snapshot is unknown.
 * Forever AH publishes a new snapshot about once an hour, but a house can
 * keep the same `last_snapshot` for longer than 60 minutes.
 */
const val HOURLY_CACHE_TTL_MS = 60L * 60L * 1000L

fun hourlyCacheIsFresh(
    fetchedAtEpochMs: Long?,
    nowEpochMs: Long,
    ttlMs: Long = HOURLY_CACHE_TTL_MS,
): Boolean {
    if (fetchedAtEpochMs == null || fetchedAtEpochMs <= 0L) return false
    return nowEpochMs - fetchedAtEpochMs <= ttlMs
}

/**
 * Cached payloads stay reusable while they belong to the current API snapshot.
 * Age is only a fallback when either snapshot id is missing.
 */
fun payloadIsReusable(
    fetchedAtEpochMs: Long?,
    cachedSnapshot: String?,
    currentSnapshot: String?,
    nowEpochMs: Long,
    ttlMs: Long = HOURLY_CACHE_TTL_MS,
): Boolean {
    if (fetchedAtEpochMs == null || fetchedAtEpochMs <= 0L) return false
    if (!currentSnapshot.isNullOrBlank() && !cachedSnapshot.isNullOrBlank()) {
        return cachedSnapshot == currentSnapshot
    }
    return hourlyCacheIsFresh(fetchedAtEpochMs, nowEpochMs, ttlMs)
}

fun hourlyCacheIsFresh(
    stamp: CacheStamp?,
    nowEpochMs: Long,
    snapshot: String?,
    ttlMs: Long = HOURLY_CACHE_TTL_MS,
): Boolean {
    if (stamp == null) return false
    return payloadIsReusable(stamp.fetchedAtEpochMs, stamp.snapshot, snapshot, nowEpochMs, ttlMs)
}

/**
 * Hourly 24h / 7d / 30d windows share the same snapshot resolution.
 * Fetch 30d once; slice the shorter charts locally. All stays daily.
 */
fun historyNetworkRange(range: HistoryRange): HistoryRange {
    return if (range == HistoryRange.ALL) HistoryRange.ALL else HistoryRange.DAYS_30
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
    snapshot: String? = null,
    currentSnapshot: String? = null,
    ttlMs: Long = HOURLY_CACHE_TTL_MS,
): Boolean = complete && payloadIsReusable(fetchedAtEpochMs, snapshot, currentSnapshot, nowEpochMs, ttlMs)

fun allProfessionMaterialIds(professions: List<Profession>): List<Long> {
    return professions.flatMap(::professionMaterialAhIds).distinct()
}
