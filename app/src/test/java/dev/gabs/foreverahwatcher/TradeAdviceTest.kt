package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.domain.SupplySignal
import dev.gabs.foreverahwatcher.domain.TradeAction
import dev.gabs.foreverahwatcher.domain.breakEvenResale
import dev.gabs.foreverahwatcher.domain.recommendTrade
import dev.gabs.foreverahwatcher.domain.tradeActionLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TradeAdviceTest {
    @Test
    fun unlistedOrMissingMarketHolds() {
        assertEquals(TradeAction.HOLD, recommendTrade(null, 10_000, 5, 20, SupplySignal.BALANCED).action)
        assertEquals(TradeAction.HOLD, recommendTrade(9_000, null, 5, 20, SupplySignal.BALANCED).action)
        assertTrue(recommendTrade(null, 10_000, 5, 20, SupplySignal.BALANCED).reason.contains("Not listed"))
    }

    @Test
    fun noRecentSalesHoldsEvenWhenCheap() {
        val advice = recommendTrade(8_000, 10_000, 5, 0, SupplySignal.TIGHTENING)
        assertEquals(TradeAction.HOLD, advice.action)
        assertTrue(advice.reason.contains("Few recent sales"))
    }

    @Test
    fun clearDiscountThatCoversTheCutIsABuy() {
        val advice = recommendTrade(10_000, 12_000, 5, 40, SupplySignal.TIGHTENING)
        assertEquals(TradeAction.BUY, advice.action)
        assertEquals("Buy", tradeActionLabel(advice.action))
        assertTrue(advice.reason.contains("5%"))
        assertTrue(advice.reason.contains("tightening"))
        assertTrue(breakEvenResale(10_000, 5)!! <= 12_000)
    }

    @Test
    fun blackwaterCutCanTurnASmallDiscountIntoHold() {
        val alliance = recommendTrade(11_000, 12_000, 5, 40, SupplySignal.BALANCED)
        val blackwater = recommendTrade(11_000, 12_000, 15, 40, SupplySignal.BALANCED)
        assertEquals(TradeAction.BUY, alliance.action)
        assertEquals(TradeAction.HOLD, blackwater.action)
        assertTrue(blackwater.reason.contains("15%"))
        assertTrue(breakEvenResale(11_000, 15)!! > 12_000)
    }

    @Test
    fun clearPremiumWithSalesIsASell() {
        val advice = recommendTrade(13_000, 12_000, 5, 12, SupplySignal.FLOODING)
        assertEquals(TradeAction.SELL, advice.action)
        assertTrue(advice.reason.contains("above"))
    }

    @Test
    fun priceNearMarketHoldsAndFloodingSaysSo() {
        val close = recommendTrade(12_200, 12_000, 5, 12, SupplySignal.BALANCED)
        assertEquals(TradeAction.HOLD, close.action)
        val flooded = recommendTrade(12_200, 12_000, 5, 12, SupplySignal.FLOODING)
        assertEquals(TradeAction.HOLD, flooded.action)
        assertTrue(flooded.reason.contains("flooding"))
    }
}
