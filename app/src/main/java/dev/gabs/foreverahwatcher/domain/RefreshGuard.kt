package dev.gabs.foreverahwatcher.domain

/**
 * Manual refresh may hit the network only when this scope has never been
 * fetched, or the latest successful fetch is at least one hour old.
 */
fun manualRefreshAllowed(
    fetchedAtEpochMs: Long?,
    nowEpochMs: Long,
    ttlMs: Long = HOURLY_CACHE_TTL_MS,
): Boolean {
    if (fetchedAtEpochMs == null || fetchedAtEpochMs <= 0L) return true
    return nowEpochMs - fetchedAtEpochMs >= ttlMs
}

fun latestFetchEpochMs(fetchedAtEpochMs: List<Long?>): Long? {
    return fetchedAtEpochMs.filterNotNull().filter { it > 0L }.maxOrNull()
}

fun alreadyUpToDateToast(fetchedAtEpochMs: Long, nowEpochMs: Long): String {
    val ageMs = (nowEpochMs - fetchedAtEpochMs).coerceAtLeast(0L)
    val ageLabel = if (ageMs < 60_000L) {
        "updated just now"
    } else {
        "updated ${ageMs / 60_000L}m ago"
    }
    return "Already up to date — AH updates hourly ($ageLabel)"
}

data class CatalogSyncProgress(
    val running: Boolean = false,
    val visible: Boolean = false,
    val page: Int = 0,
    val pageCount: Int = 0,
    val itemsCached: Int = 0,
    val sampleName: String? = null,
    val totalItems: Int = 0,
) {
    val percent: Int?
        get() = if (pageCount <= 0) null else ((page * 100) / pageCount).coerceIn(0, 100)

    val pageLabel: String
        get() = if (pageCount > 0) "Fetching page $page / $pageCount" else "Fetching catalog…"

    val itemsLabel: String
        get() = "$itemsCached items cached"
}
