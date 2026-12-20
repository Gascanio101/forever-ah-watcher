package dev.gabs.foreverahwatcher.domain

enum class MatSource { AH, VENDOR }

enum class ProfessionFilter { ALL, BUY_NOW, REMAINING }

enum class BuyVerdict { BUY_NOW, BUY_DIPS, WAIT }

enum class MatBadge { BUY, FAIR, WAIT }

data class ProfessionMat(
    val itemId: Long,
    val name: String,
    val quantity: Int,
    val source: MatSource,
    val vendorCopper: Long?,
    val note: String?,
)

data class ProfessionBracket(
    val id: String,
    val tier: String,
    val range: String,
    val mats: List<ProfessionMat>,
    val outputs: List<ProfessionOutput> = emptyList(),
    val recipesSummary: String = "",
)

data class Profession(
    val id: String,
    val name: String,
    val notes: String,
    val brackets: List<ProfessionBracket>,
)

data class ProfessionQuote(
    val itemId: Long,
    val minUnit: Long?,
    val median24: Long?,
    val median7d: Long?,
    val median30d: Long?,
    val snapshot: String?,
)

data class PlannedMat(
    val bracketId: String,
    val mat: ProfessionMat,
    val owned: Boolean,
    val unitCopper: Long?,
    val medianCopper: Long?,
    val stackCopper: Long?,
    val medianStackCopper: Long?,
    val deltaPct: Double?,
    val band: PriceBand,
    val badge: MatBadge?,
)

data class BracketPlan(
    val bracket: ProfessionBracket,
    val mats: List<PlannedMat>,
    val remainingCopper: Long,
    val medianRemainingCopper: Long,
    val ownedCount: Int,
    val opportunityCount: Int,
    val cheapCount: Int,
    val highCount: Int,
    val verdict: BuyVerdict,
    val deltaPct: Double?,
    val cashBack: CashBack,
)

data class ProfessionPlan(
    val profession: Profession,
    val brackets: List<BracketPlan>,
    val remainingCopper: Long,
    val medianRemainingCopper: Long,
    val savingsCopper: Long,
    val ownedCount: Int,
    val matCount: Int,
    val cheapCount: Int,
    val verdict: BuyVerdict,
    val bestDips: List<PlannedMat>,
    val snapshot: String?,
    val cashBack: CashBack,
)

fun ownedKey(professionId: String, bracketId: String, itemId: Long): String {
    return "$professionId|$bracketId|$itemId"
}

fun professionMaterialAhIds(profession: Profession): List<Long> {
    return profession.brackets.flatMap { bracket ->
        bracket.mats.filter { it.source == MatSource.AH }.map { it.itemId }
    }.distinct()
}

fun professionOutputIds(profession: Profession): List<Long> {
    return profession.brackets.flatMap { bracket -> bracket.outputs.map { it.itemId } }.distinct()
}

/** Auction materials plus crafted outputs, so one market batch covers cost and cash-back. */
fun professionAhIds(profession: Profession): List<Long> {
    return (professionMaterialAhIds(profession) + professionOutputIds(profession)).distinct()
}

fun matBadge(band: PriceBand): MatBadge? {
    return when (band) {
        PriceBand.OPPORTUNITY, PriceBand.CHEAP -> MatBadge.BUY
        PriceBand.FAIR -> MatBadge.FAIR
        PriceBand.HIGH -> MatBadge.WAIT
        PriceBand.UNKNOWN -> null
    }
}

fun verdictFor(buyCount: Int, pricedCount: Int): BuyVerdict {
    if (pricedCount <= 0 || buyCount <= 0) return BuyVerdict.WAIT
    if (buyCount == pricedCount) return BuyVerdict.BUY_NOW
    return BuyVerdict.BUY_DIPS
}

fun verdictLabel(verdict: BuyVerdict, cheapCount: Int): String {
    return when (verdict) {
        BuyVerdict.BUY_NOW -> "BUY NOW"
        BuyVerdict.BUY_DIPS -> "BUY DIPS · $cheapCount CHEAP"
        BuyVerdict.WAIT -> "WAIT"
    }
}

fun bracketVerdictLabel(verdict: BuyVerdict): String {
    return when (verdict) {
        BuyVerdict.BUY_NOW -> "BUY NOW"
        BuyVerdict.BUY_DIPS -> "BUY DIPS"
        BuyVerdict.WAIT -> "WAIT"
    }
}

fun savingsLabel(savingsCopper: Long, windowLabel: String): String {
    return when {
        savingsCopper > 0L -> "Save ~${formatCopper(savingsCopper)} vs $windowLabel median"
        savingsCopper < 0L -> "~${formatCopper(-savingsCopper)} over $windowLabel median"
        else -> "In line with $windowLabel median"
    }
}

fun planProfession(
    profession: Profession,
    owned: Set<String>,
    quotes: Map<Long, ProfessionQuote>,
    window: MedianWindow,
): ProfessionPlan {
    val brackets = profession.brackets.map { bracket ->
        planBracket(profession.id, bracket, owned, quotes, window)
    }
    val rows = brackets.flatMap { it.mats }
    val unownedAh = rows.filter { !it.owned && it.mat.source == MatSource.AH }
    val priced = unownedAh.filter { it.badge != null }
    val buyCount = priced.count { it.badge == MatBadge.BUY }
    val remaining = brackets.sumOf { it.remainingCopper }
    val medianRemaining = brackets.sumOf { it.medianRemainingCopper }
    val dips = unownedAh
        .filter { it.band == PriceBand.OPPORTUNITY || it.band == PriceBand.CHEAP }
        .sortedWith(compareBy<PlannedMat> { it.deltaPct ?: 0.0 }.thenBy { it.mat.name })
        .distinctBy { it.mat.itemId }
        .take(3)
    return ProfessionPlan(
        profession = profession,
        brackets = brackets,
        remainingCopper = remaining,
        medianRemainingCopper = medianRemaining,
        savingsCopper = medianRemaining - remaining,
        ownedCount = rows.count { it.owned },
        matCount = rows.size,
        cheapCount = buyCount,
        verdict = verdictFor(buyCount, priced.size),
        bestDips = dips,
        snapshot = quotes.values.mapNotNull { it.snapshot }.maxOrNull(),
        cashBack = cashBackFor(
            materialCostCopper = remaining,
            outputs = profession.brackets.flatMap { it.outputs },
            quotes = quotes,
        ),
    )
}

fun filterBracketMats(bracket: BracketPlan, filter: ProfessionFilter): List<PlannedMat> {
    return when (filter) {
        ProfessionFilter.ALL -> bracket.mats
        ProfessionFilter.REMAINING -> bracket.mats.filter { !it.owned }
        ProfessionFilter.BUY_NOW -> bracket.mats.filter {
            !it.owned && it.mat.source == MatSource.AH && it.badge == MatBadge.BUY
        }
    }
}

fun buyNowCount(plan: ProfessionPlan): Int {
    return plan.brackets.sumOf { bracket -> filterBracketMats(bracket, ProfessionFilter.BUY_NOW).size }
}

private fun planBracket(
    professionId: String,
    bracket: ProfessionBracket,
    owned: Set<String>,
    quotes: Map<Long, ProfessionQuote>,
    window: MedianWindow,
): BracketPlan {
    val mats = bracket.mats.map { mat ->
        val isOwned = ownedKey(professionId, bracket.id, mat.itemId) in owned
        if (mat.source == MatSource.VENDOR) {
            val unit = mat.vendorCopper
            PlannedMat(
                bracketId = bracket.id,
                mat = mat,
                owned = isOwned,
                unitCopper = unit,
                medianCopper = unit,
                stackCopper = unit?.times(mat.quantity.toLong()),
                medianStackCopper = unit?.times(mat.quantity.toLong()),
                deltaPct = null,
                band = PriceBand.UNKNOWN,
                badge = null,
            )
        } else {
            val quote = quotes[mat.itemId]
            val median = quote?.let { medianFor(window, it.median24, it.median7d, it.median30d) }
            val band = classifyPriceBand(quote?.minUnit, median)
            PlannedMat(
                bracketId = bracket.id,
                mat = mat,
                owned = isOwned,
                unitCopper = quote?.minUnit,
                medianCopper = median,
                stackCopper = quote?.minUnit?.times(mat.quantity.toLong()),
                medianStackCopper = median?.times(mat.quantity.toLong()),
                deltaPct = percentDelta(quote?.minUnit, median),
                band = band,
                badge = matBadge(band),
            )
        }
    }
    val remainingRows = mats.filter { !it.owned }
    val unownedAh = remainingRows.filter { it.mat.source == MatSource.AH }
    val priced = unownedAh.filter { it.badge != null }
    val buyCount = priced.count { it.badge == MatBadge.BUY }
    val remaining = remainingRows.sumOf { it.stackCopper ?: 0L }
    val medianRemaining = remainingRows.sumOf { it.medianStackCopper ?: it.stackCopper ?: 0L }
    return BracketPlan(
        bracket = bracket,
        mats = mats,
        remainingCopper = remaining,
        medianRemainingCopper = medianRemaining,
        ownedCount = mats.count { it.owned },
        opportunityCount = unownedAh.count { it.band == PriceBand.OPPORTUNITY },
        cheapCount = unownedAh.count { it.band == PriceBand.CHEAP },
        highCount = unownedAh.count { it.band == PriceBand.HIGH },
        verdict = verdictFor(buyCount, priced.size),
        deltaPct = percentDelta(remaining.takeIf { medianRemaining > 0L }, medianRemaining.takeIf { it > 0L }),
        cashBack = cashBackFor(remaining, bracket.outputs, quotes),
    )
}
