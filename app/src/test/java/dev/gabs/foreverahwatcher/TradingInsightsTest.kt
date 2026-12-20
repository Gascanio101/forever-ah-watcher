package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.data.api.parseJsonBody
import dev.gabs.foreverahwatcher.data.api.parseTkItemHistory
import dev.gabs.foreverahwatcher.data.api.parseTkMarkets
import dev.gabs.foreverahwatcher.domain.House
import dev.gabs.foreverahwatcher.domain.SoldEstimate
import dev.gabs.foreverahwatcher.domain.SoldSource
import dev.gabs.foreverahwatcher.domain.SupplySignal
import dev.gabs.foreverahwatcher.domain.TkBookLevel
import dev.gabs.foreverahwatcher.domain.TkDailyCandle
import dev.gabs.foreverahwatcher.domain.TkHour
import dev.gabs.foreverahwatcher.domain.TkItemHistory
import dev.gabs.foreverahwatcher.domain.auctionCutPercent
import dev.gabs.foreverahwatcher.domain.breakEvenResale
import dev.gabs.foreverahwatcher.domain.display
import dev.gabs.foreverahwatcher.domain.buildTradingInsights
import dev.gabs.foreverahwatcher.domain.flowWindow
import dev.gabs.foreverahwatcher.domain.marketValueFromDaily
import dev.gabs.foreverahwatcher.domain.notificationSoldLabel
import dev.gabs.foreverahwatcher.domain.summarizeBook
import dev.gabs.foreverahwatcher.domain.supplySignal
import dev.gabs.foreverahwatcher.domain.supplySignalText
import dev.gabs.foreverahwatcher.domain.tkMarketKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TradingInsightsTest {
    @Test
    fun euAndUsHousesMapToTkKeysAndOtherRegionsDoNot() {
        assertEquals("eu-2-110", tkMarketKey("eu", 110))
        assertEquals("eu-2-110", tkMarketKey(house(region = "EU", houseId = 110)))
        assertEquals("us-2-116", tkMarketKey("us", 116))
        assertEquals("eu-2-111", tkMarketKey("eu", 111))
        assertNull(tkMarketKey("kr", 110))
        assertNull(tkMarketKey("tw", 110))
        assertNull(tkMarketKey("eu", 0, houseType = "unified"))
        assertNull(tkMarketKey(house(region = "eu", houseId = 0, houseType = "unified")))
        assertNull(tkMarketKey("eu", 122))
    }

    @Test
    fun itemHistoryKeepsNullFlowFieldsAndReadsTheBook() {
        val history = parseTkItemHistory(parseJsonBody(ITEM_JSON), "eu-2-110", 2589)
        assertEquals("eu-2-110", history.marketKey)
        assertEquals(2589L, history.itemId)
        assertEquals("Trade Goods", history.itemClass)
        assertEquals(3, history.hours.size)
        assertEquals(1606L, history.hours[0].sold)
        assertEquals(634L, history.hours[0].sure)
        assertNull(history.hours[1].sold)
        assertNull(history.hours[1].sure)
        assertNull(history.hours[1].added)
        assertEquals(4164L, history.hours[2].sold)
        assertEquals(18L, history.book.first().price)
        assertEquals(505L, history.book.first().units)
        assertEquals(29L, history.daily.single().close)
        assertEquals(listOf("eu-2-110", "us-2-110"), parseTkMarkets(parseJsonBody(MARKETS_JSON)))
    }

    @Test
    fun nonCommodityHistoryIsMarkedEstimated() {
        val history = parseTkItemHistory(parseJsonBody(NC_JSON), "eu-2-110", 25)
        assertEquals("Weapon", history.itemClass)
        assertEquals(0L, history.hours.single().sure)
        val insights = buildTradingInsights(history, houseId = 110, currentPrice = 1223)
        assertFalse(insights.commodity)
        assertTrue(insights.lastHour.sold == 4L)
    }

    @Test
    fun supplySignalComparesAddedWithSold() {
        assertEquals(SupplySignal.TIGHTENING, supplySignal(added = 10, sold = 40))
        assertEquals(SupplySignal.FLOODING, supplySignal(added = 40, sold = 10))
        assertEquals(SupplySignal.BALANCED, supplySignal(added = 12, sold = 12))
        assertEquals(SupplySignal.UNKNOWN, supplySignal(added = null, sold = 4))
        assertEquals("Supply tightening — more bought than listed", supplySignalText(SupplySignal.TIGHTENING))
        assertEquals("Supply flooding — more listed than bought", supplySignalText(SupplySignal.FLOODING))
        assertEquals("Balanced", supplySignalText(SupplySignal.BALANCED))
    }

    @Test
    fun dayWindowLeavesOutAnHourBlizzardSkipped() {
        val end = 3_000L
        val hours = listOf(
            TkHour(1_000L, ask = 18, sold = 10, sure = 4, added = 3),
            TkHour(2_000L, ask = 18, sold = null, sure = null, added = null),
            TkHour(3_000L, ask = 19, sold = 7, sure = 2, added = 9),
        )
        val window = flowWindow(hours, endMs = end, windowMs = 3_000L)
        assertEquals(17L, window.sold)
        assertEquals(6L, window.sure)
        assertEquals(12L, window.added)
        assertEquals(1, window.hoursMissing)
    }

    @Test
    fun orderBookSummaryNamesAThinFloorAndTheWallAboveIt() {
        val book = listOf(
            TkBookLevel(price = 18, units = 20, auctions = 2),
            TkBookLevel(price = 19, units = 10, auctions = 1),
            TkBookLevel(price = 24, units = 400, auctions = 8),
        )
        val depth = summarizeBook(book, soldLastHour = 50)!!
        assertEquals(18L, depth.floorPrice)
        assertEquals(20L, depth.floorUnits)
        assertEquals(30L, depth.nearFloorUnits)
        assertEquals(24L, depth.wallPrice)
        assertEquals(400L, depth.wallUnits)
        assertTrue(depth.thinFloor)
        assertTrue(depth.summary.contains("thin"))
        assertTrue(depth.summary.contains("400"))

        val thick = summarizeBook(
            listOf(TkBookLevel(price = 18, units = 800, auctions = 20), TkBookLevel(price = 19, units = 10, auctions = 1)),
            soldLastHour = 40,
        )!!
        assertFalse(thick.thinFloor)
        assertTrue(thick.summary.contains("thick"))
    }

    @Test
    fun auctionCutBreakEvenRoundsUp() {
        assertEquals(5, auctionCutPercent(110))
        assertEquals(5, auctionCutPercent(113))
        assertEquals(15, auctionCutPercent(116))
        assertEquals(15, auctionCutPercent(118))
        assertNull(auctionCutPercent(0))
        assertEquals(106L, breakEvenResale(100, 5))
        assertEquals(118L, breakEvenResale(100, 15))
        assertEquals(19L, breakEvenResale(18, 5))
        assertEquals(100L, breakEvenResale(95, 5))
        assertEquals(0L, breakEvenResale(0, 5))
    }

    @Test
    fun fourteenDayMarketUsesVolumeWeightedDailyValue() {
        val day = 24L * 60L * 60L * 1000L
        val daily = listOf(
            TkDailyCandle(dayMs = 0L, close = 10, volume = 100, value = 1_000),
            TkDailyCandle(dayMs = 20 * day, close = 20, volume = 10, value = 200),
            TkDailyCandle(dayMs = 21 * day, close = 30, volume = 30, value = 900),
        )
        val market = marketValueFromDaily(daily, days = 14)!!
        assertEquals(28L, market.first)
        assertEquals(2, market.second)
    }

    @Test
    fun notificationPrefersTkSoldAndFallsBackWhenTheHourIsNull() {
        val fallback = SoldEstimate(40.0, SoldSource.SNAPSHOT_DIFF)
        assertEquals(
            "Sold last hr: 420 (310 confirmed)",
            notificationSoldLabel(420, 310, commodity = true, fallback = fallback),
        )
        assertEquals(
            "Sold last hr: 12 (estimated)",
            notificationSoldLabel(12, 0, commodity = false, fallback = fallback),
        )
        assertEquals(fallback.display(), notificationSoldLabel(null, null, commodity = true, fallback = fallback))
        assertTrue(notificationSoldLabel(null, 4, commodity = true, fallback = fallback).contains("listings disappeared"))
    }

    private fun house(region: String, houseId: Int, houseType: String = "real") = House(
        houseKey = 18,
        region = region,
        rulesetId = 2,
        houseId = houseId,
        name = "Alliance Auction House",
        lastSnapshot = null,
        houseType = houseType,
    )

    private companion object {
        const val MARKETS_JSON = """{"houses":[{"key":"eu-2-110"},{"key":"us-2-110"}],"now":1}"""

        const val ITEM_JSON = """
        {
          "house": {"key": "eu-2-110", "region": "eu", "house": 110},
          "item": {"id": 2589, "name": "Linen Cloth", "cls": "Trade Goods"},
          "f": ["ask", "sold", "sure", "added"],
          "series": {
            "t": [1000, 2000, 3000],
            "ask": [18, 22, 18],
            "sold": [1606, null, 4164],
            "sure": [634, null, 690],
            "added": [3292, null, 2309]
          },
          "book": [[18, 505, 26], [19, 96, 2]],
          "daily": {"f": ["d", "close", "vol", "value"], "rows": [[1000, 29, 100, 2900]]}
        }
        """

        const val NC_JSON = """
        {
          "house": {"key": "eu-2-110"},
          "item": {"id": 25, "name": "Worn Shortsword", "cls": "Weapon"},
          "f": ["ask", "sold", "sure", "added"],
          "series": {"t": [1000], "ask": [1223], "sold": [4], "sure": [0], "added": [1]},
          "book": [[1223, 1, 1]],
          "daily": {"f": ["d", "close", "vol", "value"], "rows": []}
        }
        """
    }
}
