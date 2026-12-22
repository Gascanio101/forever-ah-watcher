package dev.gabs.foreverahwatcher.data

import dev.gabs.foreverahwatcher.CachedLatest
import dev.gabs.foreverahwatcher.data.api.ForeverAhApi
import dev.gabs.foreverahwatcher.data.db.CatalogDao
import dev.gabs.foreverahwatcher.data.db.CatalogQuoteEntity
import dev.gabs.foreverahwatcher.data.db.CatalogSyncEntity
import dev.gabs.foreverahwatcher.data.db.PayloadCacheEntity
import dev.gabs.foreverahwatcher.domain.CatalogMarketQuote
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
import dev.gabs.foreverahwatcher.domain.periodMedianCopper
import dev.gabs.foreverahwatcher.domain.professionAhIds
import dev.gabs.foreverahwatcher.domain.professionCatalogItems
import dev.gabs.foreverahwatcher.domain.searchCatalog
import dev.gabs.foreverahwatcher.domain.searchQueryReady
import dev.gabs.foreverahwatcher.domain.sliceHistory
import dev.gabs.foreverahwatcher.data.db.ProfessionDao
import dev.gabs.foreverahwatcher.data.db.ProfessionQuoteEntity
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

class LocalMarketStore(
    private val dao: CatalogDao,
    private val api: ForeverAhApi,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val professionDao: ProfessionDao? = null,
    private val transact: suspend (suspend () -> Unit) -> Unit = { work -> work() },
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
        val existing = dao.sync(houseKey)
        if (!force && existing != null && catalogIsFresh(houseKey, currentSnapshot ?: existing.snapshot)) {
            return existing
        }
        val first = api.marketPage(houseKey, ForeverAhApi.MARKET_PAGE_SIZE, 0)
        val snapshot = first.asOf ?: existing?.snapshot
        val total = first.total.coerceAtLeast(0)
        val pageCount = if (total <= 0) 1 else ((total + ForeverAhApi.MARKET_PAGE_SIZE - 1) / ForeverAhApi.MARKET_PAGE_SIZE)
        if (!force && existing?.complete == true && !first.asOf.isNullOrBlank() && existing.snapshot == first.asOf) {
            return existing
        }
        var stored = 0
        catalogGate.withLock {
            transact {
                if (first.items.isNotEmpty()) {
                    dao.upsertItems(first.items.map(::catalogEntity))
                    persistMarketQuotes(houseKey, first.quotes, first.stats, snapshot)
                }
                stored = dao.itemCount()
                dao.saveSync(
                    CatalogSyncEntity(
                        houseKey = houseKey,
                        fetchedAtEpochMs = clock(),
                        snapshot = snapshot,
                        itemCount = stored,
                        complete = false,
                    ),
                )
            }
        }
        onProgress(
            CatalogSyncProgress(
                running = true,
                visible = false,
                page = 1,
                pageCount = pageCount,
                itemsCached = stored,
                sampleName = first.items.lastOrNull()?.name,
                totalItems = total,
            ),
        )

        val offsets = ArrayList<Int>()
        if (first.items.isNotEmpty() && first.items.size >= ForeverAhApi.MARKET_PAGE_SIZE) {
            var offset = first.items.size
            while (offset < total) {
                offsets += offset
                offset += ForeverAhApi.MARKET_PAGE_SIZE
            }
        }
        if (offsets.isNotEmpty()) {
            val fetchGate = Semaphore(3)
            val pages = coroutineScope {
                offsets.map { start ->
                    async {
                        fetchGate.withPermit {
                            api.marketPage(houseKey, ForeverAhApi.MARKET_PAGE_SIZE, start)
                        }
                    }
                }.awaitAll()
            }
            var pageIndex = 1
            pages.chunked(PAGE_PERSIST_BATCH).forEach { batch ->
                var sampleName: String? = null
                catalogGate.withLock {
                    transact {
                        batch.forEach { page ->
                            pageIndex += 1
                            if (page.items.isEmpty()) return@forEach
                            dao.upsertItems(page.items.map(::catalogEntity))
                            persistMarketQuotes(houseKey, page.quotes, page.stats, snapshot)
                            stored += page.items.size
                            sampleName = page.items.lastOrNull()?.name
                        }
                    }
                }
                onProgress(
                    CatalogSyncProgress(
                        running = true,
                        visible = false,
                        page = pageIndex,
                        pageCount = pageCount,
                        itemsCached = stored,
                        sampleName = sampleName,
                        totalItems = total,
                    ),
                )
            }
        }

        val done = CatalogSyncEntity(
            houseKey = houseKey,
            fetchedAtEpochMs = clock(),
            snapshot = snapshot,
            itemCount = dao.itemCount(),
            complete = true,
        )
        catalogGate.withLock {
            transact { dao.saveSync(done) }
        }
        onProgress(
            CatalogSyncProgress(
                running = false,
                visible = false,
                page = pageCount,
                pageCount = pageCount,
                itemsCached = done.itemCount,
                totalItems = total,
            ),
        )
        return done
    }

    suspend fun importHouseSnapshot(
        snapshot: HouseSnapshot,
        professions: List<Profession>,
    ) {
        catalogGate.withLock {
            transact {
                val now = clock()
                val houseKey = snapshot.houseKey
                val lastSnapshot = snapshot.lastSnapshot
                snapshot.marketItems.chunked(IMPORT_CHUNK).forEach { chunk ->
                    dao.upsertItems(chunk.map { catalogEntity(it.item) })
                }
                val payloads = ArrayList<PayloadCacheEntity>(
                    snapshot.marketItems.size * 2 + snapshot.professionHistory30d.size,
                )
                val catalogQuotes = ArrayList<CatalogQuoteEntity>(snapshot.marketItems.size)
                snapshot.marketItems.forEach { row ->
                    val ts = row.ts ?: lastSnapshot
                    payloads += PayloadCacheEntity(
                        kind = KIND_LATEST,
                        cacheKey = itemCacheKey(houseKey, row.item.itemId),
                        json = encodeLatest(CachedLatest(row.minUnit, ts)),
                        snapshot = lastSnapshot,
                        fetchedAtEpochMs = now,
                    )
                    catalogQuotes += CatalogQuoteEntity(
                        houseKey = houseKey,
                        itemId = row.item.itemId,
                        minUnit = row.minUnit,
                        marketValue = row.stats.marketValue,
                        quantity = row.quantity,
                        snapshot = lastSnapshot,
                        fetchedAtEpochMs = now,
                    )
                    if (row.stats.marketValue != null ||
                        row.stats.historicalValue != null ||
                        row.stats.trendPct != null ||
                        row.stats.soldPerDay != null ||
                        row.stats.daysSeen != null
                    ) {
                        payloads += PayloadCacheEntity(
                            kind = KIND_STATS,
                            cacheKey = itemCacheKey(houseKey, row.item.itemId),
                            json = encodeStats(row.stats),
                            snapshot = lastSnapshot,
                            fetchedAtEpochMs = now,
                        )
                    }
                }
                snapshot.professionHistory30d.forEach { (itemId, series) ->
                    payloads += PayloadCacheEntity(
                        kind = KIND_HISTORY,
                        cacheKey = historyCacheKey(houseKey, itemId, HistoryRange.DAYS_30.name),
                        json = encodeHistory(series),
                        snapshot = lastSnapshot,
                        fetchedAtEpochMs = now,
                    )
                }
                payloads.chunked(IMPORT_CHUNK).forEach { dao.savePayloads(it) }
                catalogQuotes.chunked(IMPORT_CHUNK).forEach { dao.saveQuotes(it) }
                val marketById = snapshot.marketItems.associateBy { it.item.itemId }
                val quoteIds = professions.flatMap(::professionAhIds).distinct()
                val quotes = quoteIds.map { itemId ->
                    val row = marketById[itemId]
                    val series = snapshot.professionHistory30d[itemId]
                    val end = series?.points?.mapNotNull { point ->
                        point.ts?.let { raw -> runCatching { Instant.parse(raw).toEpochMilli() }.getOrNull() }
                    }?.maxOrNull()
                    ProfessionQuoteEntity(
                        houseKey = houseKey,
                        itemId = itemId,
                        minUnit = row?.minUnit,
                        median24 = end?.let { periodMedianCopper(series!!.points, it, 24) } ?: row?.medianUnit,
                        median7d = end?.let { periodMedianCopper(series!!.points, it, 24 * 7) } ?: row?.medianUnit,
                        median30d = end?.let { periodMedianCopper(series!!.points, it, 24 * 30) } ?: row?.medianUnit,
                        snapshot = lastSnapshot,
                        fetchedAtEpochMs = now,
                    )
                }
                if (quotes.isNotEmpty()) professionDao?.saveQuotes(quotes)
                dao.saveSync(
                    CatalogSyncEntity(
                        houseKey = houseKey,
                        fetchedAtEpochMs = now,
                        snapshot = lastSnapshot,
                        itemCount = dao.itemCount(),
                        complete = true,
                    ),
                )
            }
        }
    }

    suspend fun latest(houseKey: Int, itemId: Long, snapshot: String?, force: Boolean): CachedLatest? {
        if (force) return null
        val row = freshPayload(KIND_LATEST, itemCacheKey(houseKey, itemId), snapshot) ?: return null
        return decodeLatest(row.json)
    }

    suspend fun latestBatch(
        houseKey: Int,
        itemIds: List<Long>,
        currentSnapshot: String?,
        force: Boolean,
    ): Map<Long, CachedLatest> {
        if (force || itemIds.isEmpty()) return emptyMap()
        val now = clock()
        val out = HashMap<Long, CachedLatest>(itemIds.size)
        itemIds.chunked(LATEST_BATCH_KEYS).forEach { chunk ->
            val keys = chunk.map { itemCacheKey(houseKey, it) }
            dao.payloadsByKeys(KIND_LATEST, keys).forEach { row ->
                if (!payloadIsReusable(row.fetchedAtEpochMs, row.snapshot, currentSnapshot, now)) return@forEach
                val itemId = row.cacheKey.substringAfter(':').toLongOrNull() ?: return@forEach
                out[itemId] = decodeLatest(row.json)
            }
        }
        return out
    }

    suspend fun saveLatest(houseKey: Int, itemId: Long, value: CachedLatest, snapshot: String?) {
        savePayload(KIND_LATEST, itemCacheKey(houseKey, itemId), encodeLatest(value), snapshot)
        val previous = dao.quote(houseKey, itemId)
        dao.saveQuote(
            CatalogQuoteEntity(
                houseKey = houseKey,
                itemId = itemId,
                minUnit = value.copper,
                marketValue = previous?.marketValue,
                quantity = previous?.quantity,
                snapshot = snapshot ?: value.ts,
                fetchedAtEpochMs = clock(),
            ),
        )
    }

    suspend fun stats(houseKey: Int, itemId: Long, snapshot: String?, force: Boolean): ItemStats? {
        if (force) return null
        val row = freshPayload(KIND_STATS, itemCacheKey(houseKey, itemId), snapshot) ?: return null
        return decodeStats(row.json)
    }

    suspend fun saveStats(houseKey: Int, itemId: Long, stats: ItemStats, snapshot: String?) {
        savePayload(KIND_STATS, itemCacheKey(houseKey, itemId), encodeStats(stats), snapshot)
        val previous = dao.quote(houseKey, itemId)
        dao.saveQuote(
            CatalogQuoteEntity(
                houseKey = houseKey,
                itemId = itemId,
                minUnit = previous?.minUnit,
                marketValue = stats.marketValue ?: previous?.marketValue,
                quantity = previous?.quantity,
                snapshot = snapshot ?: previous?.snapshot,
                fetchedAtEpochMs = clock(),
            ),
        )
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
        val now = clock()
        val rows = ArrayList<CatalogQuoteEntity>(quotes.size)
        quotes.forEach { (itemId, quote) ->
            val ts = quote.ts ?: snapshot
            savePayload(KIND_LATEST, itemCacheKey(houseKey, itemId), encodeLatest(CachedLatest(quote.minUnit, ts)), snapshot ?: ts)
            stats[itemId]?.let { savePayload(KIND_STATS, itemCacheKey(houseKey, itemId), encodeStats(it), snapshot ?: ts) }
            rows += CatalogQuoteEntity(
                houseKey = houseKey,
                itemId = itemId,
                minUnit = quote.minUnit,
                marketValue = stats[itemId]?.marketValue ?: quote.marketValue,
                quantity = quote.quantity,
                snapshot = snapshot ?: ts,
                fetchedAtEpochMs = now,
            )
        }
        if (rows.isNotEmpty()) dao.saveQuotes(rows)
    }

    suspend fun catalogQuotes(houseKey: Int): List<CatalogMarketQuote> {
        ensureCatalogQuotes(houseKey)
        return dao.quoteRows(houseKey).map { row ->
            CatalogMarketQuote(
                itemId = row.itemId,
                name = row.name,
                minUnit = row.minUnit,
                marketValue = row.marketValue,
                quantity = row.quantity,
            )
        }
    }

    suspend fun catalogQuoteMap(houseKey: Int): Map<Long, CatalogMarketQuote> {
        return catalogQuotes(houseKey).associateBy { it.itemId }
    }

    private suspend fun ensureCatalogQuotes(houseKey: Int) {
        if (dao.quoteCount(houseKey) > 0) return
        val prefix = "$houseKey:"
        val latest = dao.payloadsForHouse(KIND_LATEST, prefix)
        if (latest.isEmpty()) return
        val stats = dao.payloadsForHouse(KIND_STATS, prefix).associateBy { it.cacheKey }
        val now = clock()
        val rows = latest.mapNotNull { payload ->
            val itemId = payload.cacheKey.substringAfter(':').toLongOrNull() ?: return@mapNotNull null
            val decoded = decodeLatest(payload.json)
            val stat = stats[payload.cacheKey]?.let { decodeStats(it.json) }
            CatalogQuoteEntity(
                houseKey = houseKey,
                itemId = itemId,
                minUnit = decoded.copper,
                marketValue = stat?.marketValue,
                quantity = null,
                snapshot = payload.snapshot,
                fetchedAtEpochMs = payload.fetchedAtEpochMs.takeIf { it > 0L } ?: now,
            )
        }
        if (rows.isNotEmpty()) dao.saveQuotes(rows)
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
        private const val IMPORT_CHUNK = 400
        private const val LATEST_BATCH_KEYS = 500
        private const val PAGE_PERSIST_BATCH = 4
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
