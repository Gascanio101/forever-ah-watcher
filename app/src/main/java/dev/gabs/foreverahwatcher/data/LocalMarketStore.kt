package dev.gabs.foreverahwatcher.data

import dev.gabs.foreverahwatcher.CachedLatest
import dev.gabs.foreverahwatcher.data.api.ForeverAhApi
import dev.gabs.foreverahwatcher.data.db.CatalogDao
import dev.gabs.foreverahwatcher.data.db.CatalogSyncEntity
import dev.gabs.foreverahwatcher.data.db.PayloadCacheEntity
import dev.gabs.foreverahwatcher.domain.HistoryRange
import dev.gabs.foreverahwatcher.domain.HistorySeries
import dev.gabs.foreverahwatcher.domain.ItemStats
import dev.gabs.foreverahwatcher.domain.ItemSummary
import dev.gabs.foreverahwatcher.domain.LOCAL_SEARCH_LIMIT
import dev.gabs.foreverahwatcher.domain.Profession
import dev.gabs.foreverahwatcher.domain.TkItemHistory
import dev.gabs.foreverahwatcher.domain.CatalogSyncProgress
import dev.gabs.foreverahwatcher.domain.catalogSyncIsFresh
import dev.gabs.foreverahwatcher.domain.escapeLike
import dev.gabs.foreverahwatcher.domain.historyCacheKey
import dev.gabs.foreverahwatcher.domain.historyDonors
import dev.gabs.foreverahwatcher.domain.itemCacheKey
import dev.gabs.foreverahwatcher.domain.payloadIsReusable
import dev.gabs.foreverahwatcher.domain.normalizeSearchQuery
import dev.gabs.foreverahwatcher.domain.professionCatalogItems
import dev.gabs.foreverahwatcher.domain.searchCatalog
import dev.gabs.foreverahwatcher.domain.searchQueryReady
import dev.gabs.foreverahwatcher.domain.sliceHistory
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class LocalMarketStore(
    private val dao: CatalogDao,
    private val api: ForeverAhApi,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private val catalogGate = Mutex()

    suspend fun seedProfessionCatalog(professions: List<Profession>) {
        val items = professionCatalogItems(professions)
        if (items.isNotEmpty()) dao.upsertItems(items.map(::catalogEntity))
    }

    suspend fun rememberItems(items: List<ItemSummary>) {
        if (items.isEmpty()) return
        dao.upsertItems(items.map(::catalogEntity))
    }

    suspend fun searchLocal(query: String, limit: Int = LOCAL_SEARCH_LIMIT): List<ItemSummary> {
        val trimmed = normalizeSearchQuery(query)
        if (!searchQueryReady(trimmed)) return emptyList()
        val needle = escapeLike(trimmed.lowercase())
        val rows = dao.search(needle, trimmed, limit).map(::catalogSummary)
        return searchCatalog(rows, trimmed, limit).ifEmpty { rows.take(limit) }
    }

    suspend fun catalogCount(): Int = dao.itemCount()

    suspend fun catalogSync(houseKey: Int): CatalogSyncEntity? = dao.sync(houseKey)

    suspend fun catalogIsFresh(houseKey: Int, currentSnapshot: String? = null, now: Long = clock()): Boolean {
        val sync = dao.sync(houseKey) ?: return false
        return catalogSyncIsFresh(
            fetchedAtEpochMs = sync.fetchedAtEpochMs,
            complete = sync.complete,
            nowEpochMs = now,
            snapshot = sync.snapshot,
            currentSnapshot = currentSnapshot,
        )
    }

    suspend fun item(itemId: Long): ItemSummary? = dao.find(itemId)?.let(::catalogSummary)

    suspend fun detailFetchedAt(houseKey: Int, itemId: Long): Long? {
        val latest = dao.payload(KIND_LATEST, itemCacheKey(houseKey, itemId))?.fetchedAtEpochMs
        val history30 = dao.payload(KIND_HISTORY, historyCacheKey(houseKey, itemId, HistoryRange.DAYS_30.name))?.fetchedAtEpochMs
        val history7 = dao.payload(KIND_HISTORY, historyCacheKey(houseKey, itemId, HistoryRange.DAYS_7.name))?.fetchedAtEpochMs
        return listOfNotNull(latest, history30, history7).maxOrNull()
    }

    suspend fun syncCatalog(
        houseKey: Int,
        force: Boolean = false,
        currentSnapshot: String? = null,
        onProgress: (CatalogSyncProgress) -> Unit = {},
    ): CatalogSyncEntity {
        return catalogGate.withLock {
            val existing = dao.sync(houseKey)
            if (!force && existing != null && catalogIsFresh(houseKey, currentSnapshot ?: existing.snapshot)) {
                return@withLock existing
            }
            var offset = 0
            var total = Int.MAX_VALUE
            var snapshot: String? = existing?.snapshot
            var stored = dao.itemCount()
            var pageIndex = 0
            onProgress(
                CatalogSyncProgress(
                    running = true,
                    visible = true,
                    page = 0,
                    pageCount = 0,
                    itemsCached = stored,
                ),
            )
            while (offset < total) {
                val page = api.marketPage(houseKey, ForeverAhApi.MARKET_PAGE_SIZE, offset)
                snapshot = page.asOf ?: snapshot
                total = page.total.coerceAtLeast(0)
                val pageCount = if (total <= 0) 1 else ((total + ForeverAhApi.MARKET_PAGE_SIZE - 1) / ForeverAhApi.MARKET_PAGE_SIZE)
                pageIndex += 1
                if (page.items.isEmpty()) break
                dao.upsertItems(page.items.map(::catalogEntity))
                persistMarketQuotes(houseKey, page.quotes, page.stats, snapshot)
                stored = dao.itemCount()
                offset += page.items.size
                dao.saveSync(
                    CatalogSyncEntity(
                        houseKey = houseKey,
                        fetchedAtEpochMs = clock(),
                        snapshot = snapshot,
                        itemCount = stored,
                        complete = false,
                    ),
                )
                onProgress(
                    CatalogSyncProgress(
                        running = true,
                        visible = true,
                        page = pageIndex,
                        pageCount = pageCount,
                        itemsCached = stored,
                        sampleName = page.items.lastOrNull()?.name,
                        totalItems = total,
                    ),
                )
                if (page.items.size < ForeverAhApi.MARKET_PAGE_SIZE) break
            }
            val done = CatalogSyncEntity(
                houseKey = houseKey,
                fetchedAtEpochMs = clock(),
                snapshot = snapshot,
                itemCount = dao.itemCount(),
                complete = true,
            )
            dao.saveSync(done)
            done
        }
    }

    suspend fun latest(houseKey: Int, itemId: Long, snapshot: String?, force: Boolean): CachedLatest? {
        if (force) return null
        val row = freshPayload(KIND_LATEST, itemCacheKey(houseKey, itemId), snapshot) ?: return null
        return decodeLatest(row.json)
    }

    suspend fun saveLatest(houseKey: Int, itemId: Long, value: CachedLatest, snapshot: String?) {
        savePayload(KIND_LATEST, itemCacheKey(houseKey, itemId), encodeLatest(value), snapshot)
    }

    suspend fun stats(houseKey: Int, itemId: Long, snapshot: String?, force: Boolean): ItemStats? {
        if (force) return null
        val row = freshPayload(KIND_STATS, itemCacheKey(houseKey, itemId), snapshot) ?: return null
        return decodeStats(row.json)
    }

    suspend fun saveStats(houseKey: Int, itemId: Long, stats: ItemStats, snapshot: String?) {
        savePayload(KIND_STATS, itemCacheKey(houseKey, itemId), encodeStats(stats), snapshot)
    }

    suspend fun history(
        houseKey: Int,
        itemId: Long,
        range: HistoryRange,
        snapshot: String?,
        force: Boolean,
        now: Instant = Instant.now(),
    ): HistorySeries? {
        if (force) return null
        freshPayload(KIND_HISTORY, historyCacheKey(houseKey, itemId, range.name), snapshot)?.let {
            val series = decodeHistory(it.json)
            return if (range.hours != null) sliceHistory(series, range, now) else series
        }
        for (donor in historyDonors(range)) {
            val cached = freshPayload(KIND_HISTORY, historyCacheKey(houseKey, itemId, donor.name), snapshot) ?: continue
            return sliceHistory(decodeHistory(cached.json), range, now)
        }
        return null
    }

    suspend fun saveHistory(houseKey: Int, itemId: Long, range: HistoryRange, series: HistorySeries, snapshot: String?) {
        savePayload(KIND_HISTORY, historyCacheKey(houseKey, itemId, range.name), encodeHistory(series), snapshot)
    }

    suspend fun tkHistory(cacheKey: String, marketKey: String, itemId: Long, snapshot: String?, force: Boolean): TkItemHistory? {
        if (force) return null
        val row = freshPayload(KIND_TK, cacheKey, snapshot) ?: return null
        return decodeTkHistory(row.json, marketKey, itemId)
    }

    suspend fun saveTkHistory(cacheKey: String, rawJson: String, snapshot: String?) {
        savePayload(KIND_TK, cacheKey, rawJson, snapshot)
    }

    suspend fun payloadFetchedAt(kind: String, cacheKey: String): Long? {
        return dao.payload(kind, cacheKey)?.fetchedAtEpochMs
    }

    suspend fun persistMarketQuotes(
        houseKey: Int,
        quotes: Map<Long, dev.gabs.foreverahwatcher.domain.MarketQuote>,
        stats: Map<Long, ItemStats>,
        snapshot: String?,
    ) {
        quotes.forEach { (itemId, quote) ->
            val ts = quote.ts ?: snapshot
            saveLatest(houseKey, itemId, CachedLatest(quote.minUnit, ts), snapshot ?: ts)
            stats[itemId]?.let { saveStats(houseKey, itemId, it, snapshot ?: ts) }
        }
    }

    private suspend fun freshPayload(kind: String, cacheKey: String, snapshot: String?): PayloadCacheEntity? {
        val row = dao.payload(kind, cacheKey) ?: return null
        if (!payloadIsReusable(row.fetchedAtEpochMs, row.snapshot, snapshot, clock())) return null
        return row
    }

    private suspend fun savePayload(kind: String, cacheKey: String, json: String, snapshot: String?) {
        dao.savePayload(
            PayloadCacheEntity(
                kind = kind,
                cacheKey = cacheKey,
                json = json,
                snapshot = snapshot,
                fetchedAtEpochMs = clock(),
            ),
        )
    }

    companion object {
        const val KIND_LATEST = "latest"
        const val KIND_STATS = "stats"
        const val KIND_HISTORY = "history"
        const val KIND_TK = "tk"
    }
}

suspend fun LocalMarketStore.syncCatalogQuietly(
    houseKey: Int,
    force: Boolean,
    currentSnapshot: String? = null,
    onProgress: (CatalogSyncProgress) -> Unit = {},
) {
    try {
        syncCatalog(houseKey, force, currentSnapshot, onProgress)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // Keep whatever pages already landed. Search still uses the local rows.
    }
}
