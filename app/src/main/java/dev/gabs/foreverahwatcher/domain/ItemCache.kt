package dev.gabs.foreverahwatcher.domain

/** Detail data stays reusable for this long when the house snapshot has not changed. */
const val ITEM_CACHE_TTL_MS = HOURLY_CACHE_TTL_MS

data class CacheStamp(
    val fetchedAtEpochMs: Long,
    val snapshot: String?,
)

fun cacheIsFresh(
    stamp: CacheStamp?,
    nowEpochMs: Long,
    snapshot: String?,
    ttlMs: Long = ITEM_CACHE_TTL_MS,
): Boolean {
    if (stamp == null) return false
    if (nowEpochMs - stamp.fetchedAtEpochMs > ttlMs) return false
    if (!snapshot.isNullOrBlank() && !stamp.snapshot.isNullOrBlank() && stamp.snapshot != snapshot) return false
    return true
}

class ItemMemoryCache<K, V>(
    private val ttlMs: Long = ITEM_CACHE_TTL_MS,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private data class Entry<V>(val value: V, val stamp: CacheStamp)

    private val entries = LinkedHashMap<K, Entry<V>>()

    @Synchronized
    fun get(key: K, snapshot: String? = null): V? {
        val entry = entries[key] ?: return null
        if (!cacheIsFresh(entry.stamp, clock(), snapshot, ttlMs)) {
            entries.remove(key)
            return null
        }
        return entry.value
    }

    @Synchronized
    fun put(key: K, value: V, snapshot: String?) {
        entries[key] = Entry(value, CacheStamp(clock(), snapshot))
    }

    @Synchronized
    fun remove(key: K) {
        entries.remove(key)
    }
}

/** Split a watchlist id list into batch requests the market endpoint can take. */
fun chunkItemIds(ids: List<Long>, size: Int = MARKET_ID_CHUNK): List<List<Long>> {
    if (ids.isEmpty() || size <= 0) return emptyList()
    return ids.distinct().chunked(size)
}

const val MARKET_ID_CHUNK = 40

/** Auction rows are fetched only when an enabled watch is at its target and an alert may fire. */
fun needsAuctionDetail(enabled: Boolean, meetsTarget: Boolean): Boolean = enabled && meetsTarget

enum class DetailFetch {
    LATEST,
    STATS,
    INSIGHTS,
    HISTORY,
}

/** Opening an item starts price, stats, trading data, and the default 7d chart together. */
fun fetchesWhenOpeningDetail(): List<DetailFetch> = listOf(
    DetailFetch.LATEST,
    DetailFetch.STATS,
    DetailFetch.INSIGHTS,
    DetailFetch.HISTORY,
)

fun itemCacheKey(houseKey: Int, itemId: Long): String = "$houseKey:$itemId"

fun historyCacheKey(houseKey: Int, itemId: Long, range: String): String = "$houseKey:$itemId:$range"

/** How many market batch calls a watchlist of [itemCount] items needs. */
fun marketRequestCount(itemCount: Int, chunkSize: Int = MARKET_ID_CHUNK): Int {
    if (itemCount <= 0) return 0
    return chunkItemIds(List(itemCount) { it.toLong() + 1L }, chunkSize).size
}
