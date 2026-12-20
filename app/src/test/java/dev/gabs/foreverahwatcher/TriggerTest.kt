package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.domain.AuctionLot
import dev.gabs.foreverahwatcher.domain.TriggerMode
import dev.gabs.foreverahwatcher.domain.lowestBuyout
import dev.gabs.foreverahwatcher.domain.matchPhrase
import dev.gabs.foreverahwatcher.domain.matchingUnits
import dev.gabs.foreverahwatcher.domain.meetsTarget
import dev.gabs.foreverahwatcher.domain.targetPhrase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TriggerTest {
    @Test
    fun buyTriggersAtOrBelowTarget() {
        assertTrue(meetsTarget(TriggerMode.BUY, 20, 20))
        assertTrue(meetsTarget(TriggerMode.BUY, 19, 20))
        assertFalse(meetsTarget(TriggerMode.BUY, 21, 20))
        assertFalse(meetsTarget(TriggerMode.BUY, null, 20))
    }

    @Test
    fun sellTriggersAtOrAboveTarget() {
        assertTrue(meetsTarget(TriggerMode.SELL, 50, 50))
        assertTrue(meetsTarget(TriggerMode.SELL, 80, 50))
        assertFalse(meetsTarget(TriggerMode.SELL, 49, 50))
        assertFalse(meetsTarget(TriggerMode.SELL, null, 50))
    }

    @Test
    fun lowestBuyoutIgnoresBidOnlyAndNegative() {
        val lots = listOf(
            AuctionLot(unitBuyout = null, quantity = 1, count = 1, timeLeft = "LONG"),
            AuctionLot(unitBuyout = -1, quantity = 1, count = 1, timeLeft = "LONG"),
            AuctionLot(unitBuyout = 26, quantity = 20, count = 19, timeLeft = "MEDIUM"),
            AuctionLot(unitBuyout = 20, quantity = 12, count = 1, timeLeft = "MEDIUM"),
        )
        assertEquals(20L, lowestBuyout(lots))
        assertNull(lowestBuyout(emptyList()))
    }

    @Test
    fun matchingUnitsUseStackSizeTimesCount() {
        val lots = listOf(
            AuctionLot(unitBuyout = 20, quantity = 12, count = 1, timeLeft = "MEDIUM"),
            AuctionLot(unitBuyout = 20, quantity = 9, count = 2, timeLeft = "LONG"),
            AuctionLot(unitBuyout = 26, quantity = 20, count = 19, timeLeft = "MEDIUM"),
            AuctionLot(unitBuyout = null, quantity = 5, count = 1, timeLeft = "LONG"),
        )
        assertEquals(12L + 18L, matchingUnits(TriggerMode.BUY, lots, 20))
        assertEquals(12L + 18L + 380L, matchingUnits(TriggerMode.SELL, lots, 20))
        assertEquals(380L, matchingUnits(TriggerMode.SELL, lots, 26))
        assertEquals(0L, matchingUnits(TriggerMode.BUY, lots, 19))
    }

    @Test
    fun phrasesNameTheInequality() {
        assertEquals("Buy ≤ 25c", targetPhrase(TriggerMode.BUY, 25))
        assertEquals("Sell ≥ 1g", targetPhrase(TriggerMode.SELL, 10_000))
        assertEquals("1,240 items at or below target", matchPhrase(TriggerMode.BUY, 1240))
        assertEquals("3 items at or above target", matchPhrase(TriggerMode.SELL, 3))
    }
}
