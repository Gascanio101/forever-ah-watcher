package dev.gabs.foreverahwatcher.domain

import kotlin.math.roundToLong

/** Alliance and Horde auction houses take a 5% cut on a successful sale. */
const val PROFESSION_AH_CUT = 0.05

data class ProfessionOutput(
    val itemId: Long,
    val name: String,
    val quantity: Int,
    val vendorSellCopper: Long,
    val note: String? = null,
)

data class CashBack(
    val materialCostCopper: Long,
    val vendorRecoveryCopper: Long,
    val ahRecoveryCopper: Long,
    val vendorNetCopper: Long,
    val ahNetCopper: Long,
    val vendorRecoveryPct: Double?,
    val ahRecoveryPct: Double?,
) {
    val ahProfit: Boolean get() = ahRecoveryCopper > materialCostCopper
    val vendorProfit: Boolean get() = vendorRecoveryCopper > materialCostCopper
}

fun recoveryPercent(recoveryCopper: Long, materialCostCopper: Long): Double? {
    if (materialCostCopper <= 0L) return null
    return (recoveryCopper.toDouble() / materialCostCopper.toDouble()) * 100.0
}

fun formatRecoveryPercent(percent: Double?): String {
    if (percent == null || percent.isNaN() || percent.isInfinite()) return "—"
    return "${percent.roundToLong()}%"
}

/**
 * Unit copper recovered by selling one crafted item on the auction house after
 * the 5% cut. Falls back to the NPC vendor price when the item has no AH
 * listing, or when the AH net is below what a vendor would pay.
 */
fun ahNetUnitCopper(vendorSellCopper: Long, ahMinBuyoutCopper: Long?): Long {
    val vendor = vendorSellCopper.coerceAtLeast(0L)
    val buyout = ahMinBuyoutCopper?.takeIf { it > 0L } ?: return vendor
    val afterCut = (buyout.toDouble() * (1.0 - PROFESSION_AH_CUT)).roundToLong().coerceAtLeast(0L)
    return maxOf(vendor, afterCut)
}

fun vendorRecoveryCopper(outputs: List<ProfessionOutput>): Long {
    return outputs.sumOf { output ->
        output.vendorSellCopper.coerceAtLeast(0L) * output.quantity.coerceAtLeast(0).toLong()
    }
}

fun ahRecoveryCopper(
    outputs: List<ProfessionOutput>,
    quotes: Map<Long, ProfessionQuote>,
): Long {
    return outputs.sumOf { output ->
        val unit = ahNetUnitCopper(output.vendorSellCopper, quotes[output.itemId]?.minUnit)
        unit * output.quantity.coerceAtLeast(0).toLong()
    }
}

fun cashBackFor(
    materialCostCopper: Long,
    outputs: List<ProfessionOutput>,
    quotes: Map<Long, ProfessionQuote>,
): CashBack {
    val cost = materialCostCopper.coerceAtLeast(0L)
    val vendor = vendorRecoveryCopper(outputs)
    val ah = ahRecoveryCopper(outputs, quotes)
    return CashBack(
        materialCostCopper = cost,
        vendorRecoveryCopper = vendor,
        ahRecoveryCopper = ah,
        vendorNetCopper = cost - vendor,
        ahNetCopper = cost - ah,
        vendorRecoveryPct = recoveryPercent(vendor, cost),
        ahRecoveryPct = recoveryPercent(ah, cost),
    )
}

fun formatNetCost(netCopper: Long): String {
    return if (netCopper < 0L) "Profit +${formatCopper(-netCopper)}" else formatCopper(netCopper)
}
