package dev.gabs.foreverahwatcher.domain

import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

const val CRAFT_AH_CUT = 0.05
const val MOTE_OF_MAGIC_ID = 900_001L
const val STRANGE_DUST_ID = 10_940L
const val MIN_MOVER_QUANTITY = 5L
const val TOP_MOVERS_LIMIT = 60
const val CRAFT_FLIPS_LIMIT = 80

enum class ProfitMode { CRAFT_FLIPS, TOP_MOVERS }

enum class CraftSellFilter { BEST, VENDOR, AH }

enum class MoverFilter { ALL, DROPS, RISERS }

enum class SellTarget { VENDOR, AH }

enum class MarginStepMode(val percents: List<Int>) {
    FIVE(listOf(5, 10, 15)),
    TEN(listOf(10, 20, 30)),
    ;

    val label: String get() = if (this == FIVE) "5% steps" else "10% steps"
    val shortLabel: String get() = if (this == FIVE) "5%" else "10%"
}

data class CatalogMarketQuote(
    val itemId: Long,
    val name: String,
    val minUnit: Long?,
    val marketValue: Long?,
    val quantity: Long?,
)

data class CraftMat(
    val itemId: Long,
    val name: String,
    val quantity: Int,
    val source: MatSource,
    val vendorCopper: Long? = null,
)

data class CraftRecipe(
    val itemId: Long,
    val name: String,
    val professionId: String,
    val professionName: String,
    val yield: Int = 1,
    val matsSummary: String,
    val vendorSellCopper: Long,
    val mats: List<CraftMat>,
)

data class CraftFlip(
    val rank: Int,
    val recipe: CraftRecipe,
    val matCostCopper: Long,
    val sellTarget: SellTarget,
    val revenueCopper: Long,
    val netCopper: Long,
    val marginPct: Double?,
    val primaryMat: CraftMat?,
    val maxBuyPerUnitCopper: Long?,
)

data class TopMover(
    val quote: CatalogMarketQuote,
    val deltaPct: Double,
    val drop: Boolean,
)

data class MarginStepRow(
    val stepPct: Int,
    val maxTotalMatCostCopper: Long,
    val maxBuyPerUnitCopper: Long,
    val beaten: Boolean,
)

data class CraftBreakEven(
    val recipe: CraftRecipe,
    val sellTarget: SellTarget,
    val vendorRevenueCopper: Long,
    val ahRevenueCopper: Long?,
    val netRevenueCopper: Long,
    val vendorReagentCostCopper: Long,
    val otherAhMatCostCopper: Long,
    val breakEvenTotalMatBudgetCopper: Long,
    val primaryMat: CraftMat?,
    val breakEvenTotalCopper: Long,
    val breakEvenPerUnitCopper: Long,
    val steps: List<MarginStepRow>,
    val liveMatCostCopper: Long?,
    val livePrimaryUnitCopper: Long?,
    val liveNetCopper: Long?,
    val liveAboveBreakEven: Boolean,
    val banner: String,
)

fun ahNetRevenueCopper(ahBuyoutCopper: Long?): Long? {
    val buyout = ahBuyoutCopper?.takeIf { it > 0L } ?: return null
    return (buyout.toDouble() * (1.0 - CRAFT_AH_CUT)).roundToLong().coerceAtLeast(0L)
}

fun vendorReagentCostCopper(recipe: CraftRecipe): Long {
    return recipe.mats.filter { it.source == MatSource.VENDOR }.sumOf { mat ->
        (mat.vendorCopper ?: 0L) * mat.quantity.coerceAtLeast(0).toLong()
    }
}

fun quotedUnitCopper(
    itemId: Long,
    quotes: Map<Long, CatalogMarketQuote>,
): Long? {
    quotes[itemId]?.minUnit?.takeIf { it > 0L }?.let { return it }
    if (itemId == MOTE_OF_MAGIC_ID) {
        val dust = quotes[STRANGE_DUST_ID]?.minUnit?.takeIf { it > 0L } ?: return null
        return (dust / 3.0).roundToLong().coerceAtLeast(1L)
    }
    return null
}

fun craftMatCostCopper(
    recipe: CraftRecipe,
    quotes: Map<Long, CatalogMarketQuote>,
): Long? {
    var total = 0L
    recipe.mats.forEach { mat ->
        val unit = when (mat.source) {
            MatSource.VENDOR -> mat.vendorCopper ?: return null
            MatSource.AH -> quotedUnitCopper(mat.itemId, quotes) ?: return null
        }
        total += unit * mat.quantity.coerceAtLeast(0).toLong()
    }
    return total
}

fun primaryAhMat(recipe: CraftRecipe): CraftMat? {
    return recipe.mats
        .filter { it.source == MatSource.AH && it.quantity > 0 }
        .maxWithOrNull(compareBy<CraftMat> { it.quantity }.thenBy { it.itemId })
}

fun otherAhMatCostCopper(
    recipe: CraftRecipe,
    quotes: Map<Long, CatalogMarketQuote>,
    primary: CraftMat?,
): Long? {
    var total = 0L
    recipe.mats.filter { it.source == MatSource.AH && it.itemId != primary?.itemId }.forEach { mat ->
        val unit = quotedUnitCopper(mat.itemId, quotes) ?: return null
        total += unit * mat.quantity.coerceAtLeast(0).toLong()
    }
    return total
}

fun defaultSellTarget(vendorRevenueCopper: Long, ahRevenueCopper: Long?): SellTarget {
    val ah = ahRevenueCopper ?: return SellTarget.VENDOR
    return if (ah >= vendorRevenueCopper) SellTarget.AH else SellTarget.VENDOR
}

fun revenueForTarget(
    recipe: CraftRecipe,
    quotes: Map<Long, CatalogMarketQuote>,
    target: SellTarget,
): Long? {
    val yield = recipe.yield.coerceAtLeast(1).toLong()
    return when (target) {
        SellTarget.VENDOR -> recipe.vendorSellCopper.takeIf { it > 0L }?.times(yield)
        SellTarget.AH -> ahNetRevenueCopper(quotes[recipe.itemId]?.minUnit)?.times(yield)
    }
}

fun marginPercent(netCopper: Long, matCostCopper: Long): Double? {
    if (matCostCopper <= 0L) return null
    return (netCopper.toDouble() / matCostCopper.toDouble()) * 100.0
}

fun formatMarginPercent(percent: Double?): String {
    if (percent == null || percent.isNaN() || percent.isInfinite()) return "—"
    val rounded = (percent * 10.0).roundToInt() / 10.0
    val sign = if (rounded > 0) "+" else ""
    return "$sign${"%.1f".format(rounded)}%"
}

fun formatSignedCopper(copper: Long): String {
    return if (copper > 0L) "+${formatCopper(copper)}" else formatCopper(copper)
}

fun copperPerUnit(totalCopper: Long, quantity: Int): Long {
    val qty = quantity.coerceAtLeast(1)
    return (totalCopper.toDouble() / qty.toDouble()).roundToLong()
}

fun stepBudgetCopper(breakEvenCopper: Long, stepPct: Int): Long {
    return (breakEvenCopper.toDouble() * (1.0 - stepPct / 100.0)).roundToLong().coerceAtLeast(0L)
}

/**
 * Returns the top [limit] elements in [comparator] order without sorting the
 * whole list. Ties break exactly as [comparator] specifies.
 */
internal fun <T> topN(items: List<T>, limit: Int, comparator: Comparator<T>): List<T> {
    if (limit <= 0) return emptyList()
    if (items.isEmpty()) return emptyList()
    if (items.size <= limit) return items.sortedWith(comparator)
    val worstFirst = Comparator<T> { a, b -> comparator.compare(b, a) }
    val heap = PriorityQueue<T>(limit, worstFirst)
    items.forEach { item ->
        heap.add(item)
        if (heap.size > limit) heap.poll()
    }
    return heap.sortedWith(comparator)
}

private class CraftMatBreakdown(
    val totalCostCopper: Long,
    val vendorCostCopper: Long,
    val otherAhCostCopper: Long,
    val primary: CraftMat?,
)

private fun craftMatBreakdown(
    recipe: CraftRecipe,
    quotes: Map<Long, CatalogMarketQuote>,
): CraftMatBreakdown? {
    val primary = primaryAhMat(recipe)
    var total = 0L
    var vendorCost = 0L
    var otherAhCost = 0L
    recipe.mats.forEach { mat ->
        val unit = when (mat.source) {
            MatSource.VENDOR -> mat.vendorCopper ?: return null
            MatSource.AH -> quotedUnitCopper(mat.itemId, quotes) ?: return null
        }
        val cost = unit * mat.quantity.coerceAtLeast(0).toLong()
        total += cost
        when {
            mat.source == MatSource.VENDOR -> vendorCost += cost
            mat.itemId != primary?.itemId -> otherAhCost += cost
        }
    }
    return CraftMatBreakdown(
        totalCostCopper = total,
        vendorCostCopper = vendorCost,
        otherAhCostCopper = otherAhCost,
        primary = primary,
    )
}

fun rankCraftFlips(
    recipes: List<CraftRecipe>,
    quotes: Map<Long, CatalogMarketQuote>,
    filter: CraftSellFilter,
    limit: Int = CRAFT_FLIPS_LIMIT,
): List<CraftFlip> {
    val rows = ArrayList<CraftFlip>(recipes.size)
    recipes.forEach { recipe ->
        val breakdown = craftMatBreakdown(recipe, quotes) ?: return@forEach
        val vendorRevenue = revenueForTarget(recipe, quotes, SellTarget.VENDOR)
        val ahRevenue = revenueForTarget(recipe, quotes, SellTarget.AH)
        val chosen = when (filter) {
            CraftSellFilter.VENDOR -> vendorRevenue?.let { SellTarget.VENDOR to it }
            CraftSellFilter.AH -> ahRevenue?.let { SellTarget.AH to it }
            CraftSellFilter.BEST -> {
                val vendor = vendorRevenue
                val ah = ahRevenue
                when {
                    vendor == null && ah == null -> null
                    vendor == null -> SellTarget.AH to ah!!
                    ah == null -> SellTarget.VENDOR to vendor
                    ah >= vendor -> SellTarget.AH to ah
                    else -> SellTarget.VENDOR to vendor
                }
            }
        } ?: return@forEach
        val (target, revenue) = chosen
        val net = revenue - breakdown.totalCostCopper
        val budget = (revenue - breakdown.vendorCostCopper).coerceAtLeast(0L)
        val primaryBudget = (budget - breakdown.otherAhCostCopper).coerceAtLeast(0L)
        val maxBuy = breakdown.primary?.let { copperPerUnit(primaryBudget, it.quantity) }
        rows += CraftFlip(
            rank = 0,
            recipe = recipe,
            matCostCopper = breakdown.totalCostCopper,
            sellTarget = target,
            revenueCopper = revenue,
            netCopper = net,
            marginPct = marginPercent(net, breakdown.totalCostCopper),
            primaryMat = breakdown.primary,
            maxBuyPerUnitCopper = maxBuy,
        )
    }
    val order = compareByDescending<CraftFlip> { it.netCopper }
        .thenByDescending { it.marginPct ?: Double.NEGATIVE_INFINITY }
        .thenBy { it.recipe.name }
    return topN(rows, limit, order).mapIndexed { index, row -> row.copy(rank = index + 1) }
}

fun moverDeltaPct(minUnit: Long, marketValue: Long): Double {
    return ((minUnit - marketValue).toDouble() / marketValue.toDouble()) * 100.0
}

fun isNoisyMover(quote: CatalogMarketQuote): Boolean {
    val minUnit = quote.minUnit ?: return true
    val market = quote.marketValue ?: return true
    if (minUnit <= 0L || market <= 0L) return true
    val delta = moverDeltaPct(minUnit, market)
    if (delta <= -99.0) return true
    val quantity = quote.quantity
    if (quantity != null && quantity < MIN_MOVER_QUANTITY) return true
    return false
}

fun rankTopMovers(
    quotes: List<CatalogMarketQuote>,
    filter: MoverFilter,
    limit: Int = TOP_MOVERS_LIMIT,
): List<TopMover> {
    val rows = ArrayList<TopMover>(quotes.size)
    quotes.forEach { quote ->
        if (isNoisyMover(quote)) return@forEach
        val minUnit = quote.minUnit ?: return@forEach
        val market = quote.marketValue ?: return@forEach
        val delta = moverDeltaPct(minUnit, market)
        if (delta == 0.0) return@forEach
        val drop = delta < 0.0
        val keep = when (filter) {
            MoverFilter.ALL -> true
            MoverFilter.DROPS -> drop
            MoverFilter.RISERS -> !drop
        }
        if (!keep) return@forEach
        rows += TopMover(quote = quote, deltaPct = delta, drop = drop)
    }
    val order = compareByDescending<TopMover> { abs(it.deltaPct) }
        .thenByDescending { it.quote.quantity ?: 0L }
        .thenBy { it.quote.name }
    return topN(rows, limit, order)
}

fun craftBreakEven(
    recipe: CraftRecipe,
    quotes: Map<Long, CatalogMarketQuote>,
    sellTarget: SellTarget,
    stepMode: MarginStepMode,
): CraftBreakEven? {
    val vendorRevenue = revenueForTarget(recipe, quotes, SellTarget.VENDOR) ?: 0L
    val ahRevenue = revenueForTarget(recipe, quotes, SellTarget.AH)
    val netRevenue = when (sellTarget) {
        SellTarget.VENDOR -> vendorRevenue.takeIf { it > 0L } ?: return null
        SellTarget.AH -> ahRevenue ?: return null
    }
    val breakdown = craftMatBreakdown(recipe, quotes)
    val vendorCost = breakdown?.vendorCostCopper ?: vendorReagentCostCopper(recipe)
    val budget = (netRevenue - vendorCost).coerceAtLeast(0L)
    val primary = breakdown?.primary ?: primaryAhMat(recipe)
    val otherAh = breakdown?.otherAhCostCopper ?: (otherAhMatCostCopper(recipe, quotes, primary) ?: 0L)
    val primaryBudget = (budget - otherAh).coerceAtLeast(0L)
    val qty = primary?.quantity ?: 1
    val perUnit = copperPerUnit(primaryBudget, qty)
    val livePrimary = primary?.let { quotedUnitCopper(it.itemId, quotes) }
    val liveCost = breakdown?.totalCostCopper ?: craftMatCostCopper(recipe, quotes)
    val liveNet = liveCost?.let { netRevenue - it }
    val steps = stepMode.percents.map { step ->
        val maxTotal = stepBudgetCopper(primaryBudget, step)
        val maxBuy = copperPerUnit(maxTotal, qty)
        val beaten = livePrimary != null && livePrimary <= maxBuy
        MarginStepRow(
            stepPct = step,
            maxTotalMatCostCopper = maxTotal,
            maxBuyPerUnitCopper = maxBuy,
            beaten = beaten,
        )
    }
    val above = livePrimary != null && livePrimary > perUnit
    val banner = breakEvenBanner(
        matName = primary?.name ?: recipe.name,
        livePrimary = livePrimary,
        breakEvenPerUnit = perUnit,
        steps = steps,
        aboveBreakEven = above,
    )
    return CraftBreakEven(
        recipe = recipe,
        sellTarget = sellTarget,
        vendorRevenueCopper = vendorRevenue,
        ahRevenueCopper = ahRevenue,
        netRevenueCopper = netRevenue,
        vendorReagentCostCopper = vendorCost,
        otherAhMatCostCopper = otherAh,
        breakEvenTotalMatBudgetCopper = budget,
        primaryMat = primary,
        breakEvenTotalCopper = primaryBudget,
        breakEvenPerUnitCopper = perUnit,
        steps = steps,
        liveMatCostCopper = liveCost,
        livePrimaryUnitCopper = livePrimary,
        liveNetCopper = liveNet,
        liveAboveBreakEven = above,
        banner = banner,
    )
}

fun breakEvenBanner(
    matName: String,
    livePrimary: Long?,
    breakEvenPerUnit: Long,
    steps: List<MarginStepRow>,
    aboveBreakEven: Boolean,
): String {
    if (livePrimary == null) {
        return "$matName has no live AH price, so the margin steps cannot be checked yet."
    }
    if (aboveBreakEven) {
        return "$matName now ${formatCopper(livePrimary)} — above break-even ${formatCopper(breakEvenPerUnit)}."
    }
    val beaten = steps.lastOrNull { it.beaten }
    return if (beaten != null) {
        "$matName now ${formatCopper(livePrimary)} — below break-even ${formatCopper(breakEvenPerUnit)} and past the +${beaten.stepPct}% step (≤ ${formatCopper(beaten.maxBuyPerUnitCopper)} margin)"
    } else {
        "$matName now ${formatCopper(livePrimary)} — below break-even ${formatCopper(breakEvenPerUnit)}."
    }
}

fun parseMarginStepMode(raw: String?): MarginStepMode {
    return if (raw.equals("10", ignoreCase = true) || raw.equals("TEN", ignoreCase = true)) {
        MarginStepMode.TEN
    } else {
        MarginStepMode.FIVE
    }
}

fun parseSellTarget(raw: String?): SellTarget? {
    return when (raw?.uppercase()) {
        "VENDOR" -> SellTarget.VENDOR
        "AH" -> SellTarget.AH
        else -> null
    }
}
