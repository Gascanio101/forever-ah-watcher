package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.domain.HistoryPoint
import dev.gabs.foreverahwatcher.domain.MedianWindow
import dev.gabs.foreverahwatcher.domain.PriceBand
import dev.gabs.foreverahwatcher.domain.TrendDirection
import dev.gabs.foreverahwatcher.domain.TrendSteepness
import dev.gabs.foreverahwatcher.domain.breakEvenResale
import dev.gabs.foreverahwatcher.domain.classifyPriceBand
import dev.gabs.foreverahwatcher.domain.medianFor
import dev.gabs.foreverahwatcher.domain.percentDelta
import dev.gabs.foreverahwatcher.domain.periodMedianCopper
import dev.gabs.foreverahwatcher.domain.priceTrend
import dev.gabs.foreverahwatcher.domain.supplyTrend
import dev.gabs.foreverahwatcher.domain.watchlistNeedsRefresh
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PriceBandTest {
    @Test
    fun fourBandsUseTheSelectedMedianAndCustomOpportunityThreshold() {
        assertEquals(PriceBand.OPPORTUNITY, classifyPriceBand(60, 100, 40))
        assertEquals(PriceBand.CHEAP, classifyPriceBand(85, 100, 40))
        assertEquals(PriceBand.FAIR, classifyPriceBand(95, 100, 40))
        assertEquals(PriceBand.FAIR, classifyPriceBand(109, 100, 40))
        assertEquals(PriceBand.HIGH, classifyPriceBand(110, 100, 40))
        assertEquals(PriceBand.OPPORTUNITY, classifyPriceBand(85, 100, 15))
        assertEquals(PriceBand.UNKNOWN, classifyPriceBand(430, null, 40))
        assertEquals(-17.0, percentDelta(83, 100)!!, 0.01)
        assertEquals(513L, medianFor(MedianWindow.DAYS_7, 504, 513, 520))
        assertEquals(504L, medianFor(MedianWindow.HOURS_24, 504, 513, 520))
        assertEquals(520L, medianFor(MedianWindow.DAYS_30, 504, 513, 520))
    }

    @Test
    fun periodMedianUsesHourlyMedianPricesInsideTheWindow() {
        val end = Instant.parse("2026-12-19T17:00:00Z").toEpochMilli()
        val points = listOf(
            point("2026-12-19T16:00:00Z", 430, 500),
            point("2026-12-18T16:00:00Z", 420, 510),
            point("2026-12-12T17:00:00Z", 508, 590),
            point("2026-11-20T17:00:00Z", 600, 640),
        )
        assertEquals(500L, periodMedianCopper(points, end, 24))
        assertEquals(510L, periodMedianCopper(points, end, 24 * 7))
        assertEquals(590L, periodMedianCopper(points, end, 24 * 30))
    }

    @Test
    fun supplyTrendSteepnessFollowsTheSoldVersusSuppliedGap() {
        val slight = supplyTrend(105, 100)!!
        assertEquals(TrendDirection.UP, slight.direction)
        assertEquals(TrendSteepness.SLIGHT, slight.steepness)
        val medium = supplyTrend(70, 100)!!
        assertEquals(TrendDirection.DOWN, medium.direction)
        assertEquals(TrendSteepness.MEDIUM, medium.steepness)
        val steep = supplyTrend(20, 100)!!
        assertEquals(TrendSteepness.STEEP, steep.steepness)
        assertEquals(TrendDirection.DOWN, priceTrend(430, 508)!!.direction)
    }

    @Test
    fun breakEvenUsesFivePercentOnFactionHousesAndFifteenOnBlackwater() {
        assertEquals(453L, breakEvenResale(430, 5))
        assertEquals(506L, breakEvenResale(430, 15))
    }

    @Test
    fun watchlistRefreshRunsWhenCacheIsEmptyOrStale() {
        val now = 1_000_000L
        assertTrue(watchlistNeedsRefresh(listOf(null), now))
        assertTrue(watchlistNeedsRefresh(listOf(now - 61 * 60 * 1000L), now))
        assertFalse(watchlistNeedsRefresh(listOf(now - 16 * 60 * 1000L), now))
        assertFalse(watchlistNeedsRefresh(listOf(now - 60_000L), now))
        assertFalse(watchlistNeedsRefresh(emptyList(), now))
    }

    private fun point(ts: String, min: Long, median: Long) = HistoryPoint(ts, min, median, null, null, null)
}
