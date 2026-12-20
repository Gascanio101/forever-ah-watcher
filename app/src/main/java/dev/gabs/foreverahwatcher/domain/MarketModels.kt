package dev.gabs.foreverahwatcher.domain

data class MarketQuote(
    val itemId: Long,
    val name: String?,
    val minUnit: Long?,
    val medianUnit: Long?,
    val quantity: Long?,
    val listings: Long?,
    val ts: String?,
    val marketValue: Long?,
    val trendPct: Double?,
    val soldPerDay: Double?,
)

data class MarketBatch(
    val asOf: String?,
    val quotes: Map<Long, MarketQuote>,
)

data class TkOverviewItem(
    val itemId: Long,
    val itemClass: String?,
    val nonCommodity: Boolean,
    val ask: Long?,
    val median: Long?,
    val listed: Long?,
    val listings: Long?,
    val sold24: Long?,
    val sure24: Long?,
    val added24: Long?,
    val soldLastHour: Long?,
    val ask24hAgo: Long?,
)

data class TkOverview(
    val marketKey: String,
    val snapshotMs: Long?,
    val items: Map<Long, TkOverviewItem>,
)
