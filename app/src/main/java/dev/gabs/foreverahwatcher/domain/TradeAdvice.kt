package dev.gabs.foreverahwatcher.domain

enum class TradeAction {
    BUY,
    SELL,
    HOLD,
}

data class TradeAdvice(
    val action: TradeAction,
    val reason: String,
)

/**
 * Plain Buy / Sell / Hold call from the current price, the 14-day market value,
 * the auction cut, recent sales, and supply flow.
 *
 * Buy only when the price is clearly under market, reselling at market still
 * covers the cut, and the item has actually sold recently. Sell when the price
 * is clearly over market and buyers are active. Otherwise hold.
 */
fun recommendTrade(
    priceCopper: Long?,
    marketValueCopper: Long?,
    cutPercent: Int?,
    sold24: Long?,
    supply: SupplySignal,
): TradeAdvice {
    if (priceCopper == null || priceCopper <= 0L) {
        return TradeAdvice(TradeAction.HOLD, "Not listed right now, so there is nothing to buy or sell.")
    }
    if (marketValueCopper == null || marketValueCopper <= 0L) {
        return TradeAdvice(TradeAction.HOLD, "No 14-day market value yet, so the price has nothing to compare with.")
    }
    val cut = cutPercent ?: 5
    val breakEven = breakEvenResale(priceCopper, cut) ?: priceCopper
    val liquid = (sold24 ?: 0L) > 0L
    val discount = (marketValueCopper - priceCopper).toDouble() / marketValueCopper.toDouble()
    val premium = (priceCopper - marketValueCopper).toDouble() / marketValueCopper.toDouble()
    if (!liquid) {
        return TradeAdvice(TradeAction.HOLD, "Few recent sales, so this price may sit unsold.")
    }
    if (discount >= 0.08 && breakEven <= marketValueCopper) {
        val flow = if (supply == SupplySignal.TIGHTENING) " Supply is tightening." else ""
        return TradeAdvice(
            TradeAction.BUY,
            "Price is below the 14-day market value, and reselling at market still covers the $cut% cut.$flow",
        )
    }
    if (discount >= 0.08 && breakEven > marketValueCopper) {
        return TradeAdvice(
            TradeAction.HOLD,
            "The price is under market, but the $cut% cut means a resale at market would not break even.",
        )
    }
    if (premium >= 0.08) {
        return TradeAdvice(
            TradeAction.SELL,
            "Price is above the 14-day market value, a better moment to sell than to buy.",
        )
    }
    if (supply == SupplySignal.FLOODING) {
        return TradeAdvice(TradeAction.HOLD, "Supply is flooding and the price is close to market, so waiting is safer.")
    }
    return TradeAdvice(TradeAction.HOLD, "Price is close to the 14-day market value after the $cut% auction cut.")
}

fun tradeActionLabel(action: TradeAction): String = when (action) {
    TradeAction.BUY -> "Buy"
    TradeAction.SELL -> "Sell"
    TradeAction.HOLD -> "Hold"
}
