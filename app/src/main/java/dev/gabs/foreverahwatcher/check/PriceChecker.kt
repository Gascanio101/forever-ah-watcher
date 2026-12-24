package dev.gabs.foreverahwatcher.check

import dev.gabs.foreverahwatcher.data.LotCodec
import dev.gabs.foreverahwatcher.data.api.ForeverAhApi
import dev.gabs.foreverahwatcher.data.api.ForeverAhException
import dev.gabs.foreverahwatcher.data.api.TkApi
import dev.gabs.foreverahwatcher.data.api.describeFailure
import dev.gabs.foreverahwatcher.data.db.WatchDao
import dev.gabs.foreverahwatcher.data.db.WatchEntity
import dev.gabs.foreverahwatcher.data.db.triggerMode
import dev.gabs.foreverahwatcher.domain.HistoryRange
import dev.gabs.foreverahwatcher.domain.HistorySeries
import dev.gabs.foreverahwatcher.domain.House
import dev.gabs.foreverahwatcher.domain.MarketQuote
import dev.gabs.foreverahwatcher.domain.SoldEstimate
import dev.gabs.foreverahwatcher.domain.SupplySignal
import dev.gabs.foreverahwatcher.domain.TkOverview
import dev.gabs.foreverahwatcher.domain.TkOverviewItem
import dev.gabs.foreverahwatcher.domain.auctionCutPercent
import dev.gabs.foreverahwatcher.domain.chunkItemIds
import dev.gabs.foreverahwatcher.domain.isCommodityClass
import dev.gabs.foreverahwatcher.domain.needsAuctionDetail
import dev.gabs.foreverahwatcher.domain.periodMedianCopper
import dev.gabs.foreverahwatcher.domain.priceNear
import dev.gabs.foreverahwatcher.domain.recommendTrade
import dev.gabs.foreverahwatcher.domain.supplySignal
import dev.gabs.foreverahwatcher.domain.tradeActionLabel
import dev.gabs.foreverahwatcher.domain.SoldSource
import dev.gabs.foreverahwatcher.domain.buildAlert
import dev.gabs.foreverahwatcher.domain.canDiffSnapshots
import dev.gabs.foreverahwatcher.domain.display
import dev.gabs.foreverahwatcher.domain.evaluateStreak
import dev.gabs.foreverahwatcher.domain.ITEM_CACHE_TTL_MS
import dev.gabs.foreverahwatcher.domain.latestHour
import dev.gabs.foreverahwatcher.domain.latestHourlySold
import dev.gabs.foreverahwatcher.domain.lowestBuyout
import dev.gabs.foreverahwatcher.domain.matchingUnits
import dev.gabs.foreverahwatcher.domain.meetsTarget
import dev.gabs.foreverahwatcher.domain.notificationSoldLabel
import dev.gabs.foreverahwatcher.domain.resolveSoldEstimate
import dev.gabs.foreverahwatcher.domain.shouldNotify
import dev.gabs.foreverahwatcher.domain.tkMarketKey
import kotlin.math.roundToLong
import dev.gabs.foreverahwatcher.notify.AlertNotifier
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

data class CheckRun(val attempted: Int, val retryableFailures: Int)

/**
 * Refreshes a house with one market batch per 40 items and one tk.gg overview.
 * Auction rows are fetched only when an enabled watch is at its target.
 * If the batch call fails, the older per-item path still runs.
 */
class PriceChecker(
    private val api: ForeverAhApi,
    private val tkApi: TkApi,
    private val dao: WatchDao,
    private val notifier: AlertNotifier,
    private val houseLabelFor: (houseKey: Int) -> String = { "House $it" },
    private val houseFor: (houseKey: Int) -> House? = { null },
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private val gate = Mutex()
    private var overviewKey: String? = null
    private var overviewAt = 0L
    private var overviewCache: TkOverview? = null

    suspend fun checkEnabled(): CheckRun = gate.withLock {
        checkList(dao.enabled(), explicit = false)
    }

    suspend fun checkHouse(
        houseKey: Int,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): CheckRun = gate.withLock {
        checkList(dao.byHouse(houseKey), explicit = true, onProgress = onProgress)
    }

    private suspend fun checkList(
        watches: List<WatchEntity>,
        explicit: Boolean,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): CheckRun {
        val counter = java.util.concurrent.atomic.AtomicInteger(0)
        onProgress(0, watches.size)
        var retryable = 0
        for ((houseKey, group) in watches.groupBy { it.houseKey }) {
            val batch = loadMarket(houseKey, group.map { it.itemId })
            val overview = loadOverview(houseKey)
            val watchGate = Semaphore(4)
            val results = coroutineScope {
                group.map { watch ->
                    async {
                        try {
                            watchGate.withPermit {
                                try {
                                    val quote = batch?.second?.get(watch.itemId)
                                    val updated = if (batch != null && quote != null) {
                                        evaluateFromBatch(watch, explicit, batch.first, quote, overview?.items?.get(watch.itemId))
                                    } else {
                                        evaluate(watch, explicit)
                                    }
                                    dao.update(fillHistoryCache(updated))
                                    false
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    runCatching {
                                        dao.updateCheckError(
                                            id = watch.id,
                                            lastCheckedAtEpochMs = clock(),
                                            lastError = describeFailure(e),
                                        )
                                    }
                                    e.isRetryable()
                                }
                            }
                        } finally {
                            onProgress(counter.incrementAndGet(), watches.size)
                        }
                    }
                }.awaitAll()
            }
            retryable += results.count { it }
        }
        return CheckRun(attempted = watches.size, retryableFailures = retryable)
    }

    private suspend fun loadMarket(houseKey: Int, itemIds: List<Long>): Pair<String?, Map<Long, MarketQuote>>? {
        val chunks = chunkItemIds(itemIds)
        if (chunks.isEmpty()) return null to emptyMap()
        val gate = Semaphore(4)
        val results = coroutineScope {
            chunks.map { chunk ->
                async {
                    gate.withPermit {
                        try {
                            Result.success(api.market(houseKey, chunk))
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Result.failure(e)
                        }
                    }
                }
            }.awaitAll()
        }
        val quotes = LinkedHashMap<Long, MarketQuote>()
        var asOf: String? = null
        var failures = 0
        results.forEach { result ->
            val batch = result.getOrNull()
            if (batch == null) {
                failures++
                return@forEach
            }
            quotes.putAll(batch.quotes)
            asOf = batch.asOf ?: asOf
        }
        if (failures == results.size && itemIds.isNotEmpty()) return null
        return asOf to quotes
    }

    private suspend fun loadOverview(houseKey: Int): TkOverview? {
        val house = houseFor(houseKey) ?: return null
        val key = tkMarketKey(house) ?: return null
        val now = clock()
        if (overviewKey == key && overviewCache != null && now - overviewAt <= ITEM_CACHE_TTL_MS) {
            return overviewCache
        }
        return try {
            val overview = tkApi.overview(key)
            overviewKey = key
            overviewAt = now
            overviewCache = overview
            overview
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            overviewCache.takeIf { overviewKey == key }
        }
    }

    private suspend fun evaluateFromBatch(
        watch: WatchEntity,
        explicit: Boolean,
        asOf: String?,
        quote: MarketQuote?,
        flow: TkOverviewItem?,
    ): WatchEntity {
        val now = clock()
        if (quote == null) {
            return watch.copy(lastCheckedAtEpochMs = now, lastError = "Not in the market snapshot")
        }
        val mode = watch.triggerMode()
        val lowest = quote.minUnit
        val meets = meetsTarget(mode, lowest, watch.targetCopper)
        var matches = watch.lastMatchUnits ?: 0L
        var snapshotJson = watch.snapshotJson
        var snapshotComplete = watch.snapshotComplete
        if (needsAuctionDetail(watch.enabled, meets)) {
            val page = api.auctions(watch.houseKey, watch.itemId)
            matches = matchingUnits(mode, page.lots, watch.targetCopper)
            snapshotJson = LotCodec.encode(page.lots)
            snapshotComplete = page.complete
        }
        val snapshot = quote.ts ?: asOf
        val sameSnapshot = snapshot != null && snapshot == watch.snapshotAsOf
        val commodity = flow?.let { !it.nonCommodity && (it.itemClass == null || isCommodityClass(it.itemClass)) } ?: true
        val sold24 = flow?.sold24 ?: quote.soldPerDay?.takeIf { it > 0.0 }?.roundToLong()
        var soldLabel = when {
            sameSnapshot && !watch.soldLabel.isNullOrBlank() -> watch.soldLabel
            flow?.soldLastHour != null -> notificationSoldLabel(
                tkSold = flow.soldLastHour,
                tkSure = null,
                commodity = commodity,
                fallback = SoldEstimate(quote.soldPerDay?.div(24.0), SoldSource.DAILY_RATE),
            )
            quote.soldPerDay != null -> SoldEstimate(quote.soldPerDay / 24.0, SoldSource.DAILY_RATE).display()
            else -> watch.soldLabel
        }
        val supply = supplySignal(flow?.added24, flow?.sold24)
        val houseId = houseFor(watch.houseKey)?.houseId ?: 0
        val advice = recommendTrade(
            priceCopper = lowest,
            marketValueCopper = quote.marketValue,
            cutPercent = auctionCutPercent(houseId),
            sold24 = sold24,
            supply = supply,
        )
        val decision = if (watch.enabled) {
            evaluateStreak(
                previousHours = watch.consecutiveHours,
                lastTickAtEpochMs = watch.lastTickAtEpochMs,
                nowEpochMs = now,
                meets = meets,
            )
        } else {
            null
        }
        val notify = watch.enabled && shouldNotify(
            meets = meets,
            hourlyTick = decision?.hourlyTick == true,
            decisionWantsNotify = decision?.notify == true,
            explicitCheck = explicit,
            snapshotAsOf = snapshot,
            lastNotifiedSnapshot = watch.lastNotifiedSnapshot,
        )
        if (watch.enabled && !meets) notifier.cancel(watch.id)
        if (notify) {
            val confirmed = tkLatestHour(watch)
            if (confirmed?.sold != null) {
                soldLabel = notificationSoldLabel(
                    tkSold = confirmed.sold,
                    tkSure = confirmed.sure,
                    commodity = confirmed.commodity,
                    fallback = SoldEstimate(flow?.soldLastHour?.toDouble() ?: quote.soldPerDay?.div(24.0), SoldSource.DAILY_RATE),
                )
            }
            notifier.show(
                watch.id,
                buildAlert(
                    itemName = quote.name?.takeIf { it.isNotBlank() } ?: watch.name,
                    mode = mode,
                    currentCopper = lowest,
                    targetCopper = watch.targetCopper,
                    matchUnits = matches,
                    consecutiveHours = decision?.hours ?: watch.consecutiveHours,
                    soldLabel = soldLabel ?: SoldEstimate(null, SoldSource.FIRST_CHECK).display(),
                    houseLabel = houseLabelFor(watch.houseKey),
                ),
            )
        }
        val liquidity = when {
            flow?.sold24 != null && (flow.nonCommodity || flow.sure24 == null) -> "${flow.sold24} sold in 24h, estimated"
            flow?.sold24 != null -> "${flow.sold24} sold in 24h, ${flow.sure24} confirmed"
            sold24 != null -> "About $sold24 sold per day"
            else -> null
        }
        return watch.copy(
            name = quote.name?.takeIf { it.isNotBlank() } ?: watch.name,
            consecutiveHours = decision?.hours ?: watch.consecutiveHours,
            lastTickAtEpochMs = if (decision?.advanceClock == true) now else watch.lastTickAtEpochMs,
            lastNotifiedSnapshot = when {
                !watch.enabled -> watch.lastNotifiedSnapshot
                !meets -> null
                notify -> snapshot ?: watch.lastNotifiedSnapshot
                else -> watch.lastNotifiedSnapshot
            },
            lastCheckedAtEpochMs = now,
            lastLowestCopper = lowest,
            lastMatchUnits = matches,
            soldEstimateUnits = flow?.soldLastHour?.toDouble() ?: quote.soldPerDay?.div(24.0) ?: watch.soldEstimateUnits,
            soldSource = if (flow?.soldLastHour != null) "TK_HOURLY" else watch.soldSource,
            soldLabel = soldLabel,
            snapshotJson = snapshotJson,
            snapshotAsOf = snapshot ?: watch.snapshotAsOf,
            snapshotComplete = snapshotComplete,
            lastError = null,
            marketValueCopper = quote.marketValue,
            trendPct = quote.trendPct,
            sold24 = sold24,
            sure24 = flow?.sure24,
            added24 = flow?.added24,
            supplySignal = supply.takeIf { it != SupplySignal.UNKNOWN }?.name,
            recommendation = tradeActionLabel(advice.action),
            recommendationReason = advice.reason,
            dataAsOf = snapshot,
            liquidityLabel = liquidity,
            listedUnits = quote.quantity ?: flow?.listed,
            listingCount = quote.listings ?: flow?.listings,
            price24hAgoCopper = flow?.ask24hAgo ?: watch.price24hAgoCopper,
            soldLastHour = flow?.soldLastHour,
            median24Copper = watch.median24Copper ?: quote.medianUnit ?: flow?.median,
            median7dCopper = watch.median7dCopper ?: quote.medianUnit ?: flow?.median,
            median30dCopper = watch.median30dCopper ?: quote.medianUnit ?: flow?.median,
        )
    }

    private suspend fun fillHistoryCache(watch: WatchEntity): WatchEntity {
        val series = loadMedianHistory(watch.houseKey, watch.itemId) ?: return watch
        val end = series.points.mapNotNull { point ->
            point.ts?.let { runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull() }
        }.maxOrNull() ?: return watch
        return watch.copy(
            median24Copper = periodMedianCopper(series.points, end, 24) ?: watch.median24Copper,
            median7dCopper = periodMedianCopper(series.points, end, 24 * 7) ?: watch.median7dCopper,
            median30dCopper = periodMedianCopper(series.points, end, 24 * 30) ?: watch.median30dCopper,
            price24hAgoCopper = priceNear(series.points, end - 24L * 60L * 60L * 1000L) ?: watch.price24hAgoCopper,
            listedUnits = watch.listedUnits ?: series.points.lastOrNull()?.quantity,
            listingCount = watch.listingCount ?: series.points.lastOrNull()?.listings,
        )
    }

    private suspend fun loadMedianHistory(houseKey: Int, itemId: Long): HistorySeries? {
        for (range in listOf(HistoryRange.DAYS_30, HistoryRange.DAYS_7, HistoryRange.HOURS_24)) {
            try {
                val series = api.history(houseKey, itemId, range)
                if (series.points.isNotEmpty()) return series
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Try a shorter window if the longer history is busy.
            }
        }
        return null
    }

    private suspend fun evaluate(watch: WatchEntity, explicit: Boolean): WatchEntity {
        val now = clock()
        val mode = watch.triggerMode()
        val (page, stats, history) = coroutineScope {
            val pageCall = async {
                try {
                    api.auctions(watch.houseKey, watch.itemId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (e.isRetryable()) throw e
                    null
                }
            }
            val statsCall = async {
                try {
                    api.stats(watch.houseKey, watch.itemId)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }
            val historyCall = async {
                try {
                    api.historyHourly(watch.houseKey, watch.itemId)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }
            Triple(pageCall.await(), statsCall.await(), historyCall.await())
        }

        val name = history?.itemName?.takeIf { it.isNotBlank() } ?: watch.name
        if (page == null) {
            val fallback = history?.points?.lastOrNull()?.minUnit
            return watch.copy(
                name = name,
                lastCheckedAtEpochMs = now,
                lastLowestCopper = fallback ?: watch.lastLowestCopper,
                lastError = "Listings unavailable",
            )
        }

        val lots = page.lots
        val lowest = lowestBuyout(lots)
        val matches = matchingUnits(mode, lots, watch.targetCopper)
        val meets = meetsTarget(mode, lowest, watch.targetCopper)
        val sameSnapshot = page.asOf != null && page.asOf == watch.snapshotAsOf
        val estimate = if (sameSnapshot && !watch.soldLabel.isNullOrBlank()) {
            null
        } else {
            val previous = LotCodec.decode(watch.snapshotJson)
            val hadPrevious = !watch.snapshotAsOf.isNullOrBlank() && !watch.snapshotJson.isNullOrBlank()
            val diffAllowed = page.complete &&
                watch.snapshotComplete &&
                canDiffSnapshots(watch.snapshotAsOf, page.asOf)
            resolveSoldEstimate(
                hourlyHistorySold = latestHourlySold(history),
                hadPreviousSnapshot = hadPrevious,
                diffAllowed = diffAllowed,
                previousLots = previous,
                currentLots = lots,
                soldPerDay = stats?.soldPerDay,
            )
        }
        val fallback = estimate ?: SoldEstimate(watch.soldEstimateUnits, soldSourceOf(watch.soldSource))
        val tkHour = if (estimate == null) null else tkLatestHour(watch)
        val soldLabel = if (estimate == null) {
            watch.soldLabel
        } else {
            notificationSoldLabel(
                tkSold = tkHour?.sold,
                tkSure = tkHour?.sure,
                commodity = tkHour?.commodity ?: true,
                fallback = fallback,
            )
        }
        val soldUnits = tkHour?.sold?.toDouble() ?: estimate?.units ?: watch.soldEstimateUnits
        val soldSource = when {
            tkHour?.sold != null -> "TK_HOURLY"
            else -> estimate?.source?.name ?: watch.soldSource
        }

        val decision = if (watch.enabled) {
            evaluateStreak(
                previousHours = watch.consecutiveHours,
                lastTickAtEpochMs = watch.lastTickAtEpochMs,
                nowEpochMs = now,
                meets = meets,
            )
        } else {
            null
        }
        val notify = watch.enabled && shouldNotify(
            meets = meets,
            hourlyTick = decision?.hourlyTick == true,
            decisionWantsNotify = decision?.notify == true,
            explicitCheck = explicit,
            snapshotAsOf = page.asOf,
            lastNotifiedSnapshot = watch.lastNotifiedSnapshot,
        )
        if (watch.enabled && !meets) notifier.cancel(watch.id)
        if (notify) {
            notifier.show(
                watch.id,
                buildAlert(
                    itemName = name,
                    mode = mode,
                    currentCopper = lowest,
                    targetCopper = watch.targetCopper,
                    matchUnits = matches,
                    consecutiveHours = decision?.hours ?: watch.consecutiveHours,
                    soldLabel = soldLabel ?: SoldEstimate(null, SoldSource.FIRST_CHECK).display(),
                    houseLabel = houseLabelFor(watch.houseKey),
                ),
            )
        }

        val marketValue = stats?.marketValue ?: watch.marketValueCopper
        val sold24 = stats?.soldPerDay?.takeIf { it > 0.0 }?.roundToLong() ?: watch.sold24
        val advice = recommendTrade(
            priceCopper = lowest,
            marketValueCopper = marketValue,
            cutPercent = auctionCutPercent(houseFor(watch.houseKey)?.houseId ?: 0),
            sold24 = sold24,
            supply = SupplySignal.UNKNOWN,
        )
        return watch.copy(
            name = name,
            consecutiveHours = decision?.hours ?: watch.consecutiveHours,
            lastTickAtEpochMs = if (decision?.advanceClock == true) now else watch.lastTickAtEpochMs,
            lastNotifiedSnapshot = when {
                !watch.enabled -> watch.lastNotifiedSnapshot
                !meets -> null
                notify -> page.asOf ?: watch.lastNotifiedSnapshot
                else -> watch.lastNotifiedSnapshot
            },
            lastCheckedAtEpochMs = now,
            lastLowestCopper = lowest,
            lastMatchUnits = matches,
            soldEstimateUnits = soldUnits,
            soldSource = soldSource,
            soldLabel = soldLabel,
            snapshotJson = LotCodec.encode(lots),
            snapshotAsOf = page.asOf ?: watch.snapshotAsOf,
            snapshotComplete = page.complete,
            lastError = null,
            marketValueCopper = marketValue,
            trendPct = stats?.trendPct ?: watch.trendPct,
            sold24 = sold24,
            recommendation = tradeActionLabel(advice.action),
            recommendationReason = advice.reason,
            dataAsOf = page.asOf ?: watch.dataAsOf,
            liquidityLabel = sold24?.let { "About $it sold per day" } ?: watch.liquidityLabel,
            listedUnits = page.totalQuantity ?: watch.listedUnits,
            listingCount = page.totalAuctions ?: watch.listingCount,
        )
    }

    private suspend fun tkLatestHour(watch: WatchEntity): TkHourSale? {
        val house = houseFor(watch.houseKey) ?: return null
        val key = tkMarketKey(house) ?: return null
        return try {
            val history = tkApi.itemHistory(key, watch.itemId, hours = 3)
            val hour = latestHour(history.hours) ?: return null
            TkHourSale(
                sold = hour.sold,
                sure = hour.sure,
                commodity = history.itemClass?.let(::isCommodityClass) ?: (hour.sure != 0L),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
}

private data class TkHourSale(val sold: Long?, val sure: Long?, val commodity: Boolean)

private fun soldSourceOf(raw: String?): SoldSource {
    return SoldSource.entries.firstOrNull { it.name == raw } ?: SoldSource.UNAVAILABLE
}

private fun Exception.isRetryable(): Boolean {
    return this is IOException || (this is ForeverAhException && retryable)
}
