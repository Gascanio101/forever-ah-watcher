package dev.gabs.foreverahwatcher.domain

/** One auction house from `GET /v1/houses`. */
data class House(
    val houseKey: Int,
    val region: String,
    val rulesetId: Int,
    val houseId: Int,
    val name: String,
    val lastSnapshot: String?,
    val houseType: String,
)

data class ItemSummary(
    val itemId: Long,
    val name: String,
    val quality: String?,
    val itemClass: String?,
    val itemSubclass: String?,
    val hasIcon: Boolean,
)

/**
 * One grouped listing row.
 *
 * Forever AH groups identical auctions: [quantity] is the stack size and [count]
 * is how many such auctions are listed. Units in the row are `quantity * count`.
 * [unitBuyout] is copper per unit, or null for bid-only listings.
 */
data class AuctionLot(
    val unitBuyout: Long?,
    val quantity: Int,
    val count: Int,
    val timeLeft: String?,
)

data class AuctionSnapshot(
    val asOf: String?,
    val totalAuctions: Long?,
    val totalQuantity: Long?,
    val lots: List<AuctionLot>,
) {
    val complete: Boolean
        get() = snapshotIsComplete(totalAuctions, lots)
}

data class ItemStats(
    val marketValue: Long?,
    val historicalValue: Long?,
    val trendPct: Double?,
    val soldPerDay: Double?,
    val daysSeen: Int?,
)

data class HistoryPoint(
    val ts: String?,
    val minUnit: Long?,
    val medianUnit: Long?,
    val quantity: Long?,
    val listings: Long?,
    val hourlySold: Double?,
)

data class HistorySeries(
    val resolution: String?,
    val points: List<HistoryPoint>,
    val itemName: String?,
    val from: String? = null,
    val to: String? = null,
)

fun snapshotIsComplete(totalAuctions: Long?, lots: List<AuctionLot>): Boolean {
    if (totalAuctions == null) return true
    val seen = lots.sumOf { it.count.coerceAtLeast(0).toLong() }
    return seen >= totalAuctions
}
