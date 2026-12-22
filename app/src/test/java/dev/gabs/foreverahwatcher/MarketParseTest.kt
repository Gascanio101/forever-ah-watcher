package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.data.api.parseJsonBody
import dev.gabs.foreverahwatcher.data.api.parseLatestTs
import dev.gabs.foreverahwatcher.data.api.parseMarketBatch
import dev.gabs.foreverahwatcher.data.api.parseMarketPage
import dev.gabs.foreverahwatcher.data.api.parseTkOverview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MarketParseTest {
    @Test
    fun marketBatchReadsPriceAndFourteenDayValue() {
        val batch = parseMarketBatch(parseJsonBody(MARKET_JSON))
        assertEquals("2026-12-19T16:00:00Z", batch.asOf)
        val linen = batch.quotes.getValue(2589)
        assertEquals("Linen Cloth", linen.name)
        assertEquals(4200L, linen.minUnit)
        assertEquals(500L, linen.medianUnit)
        assertEquals(10233L, linen.quantity)
        assertEquals(284L, linen.listings)
        assertEquals(5100L, linen.marketValue)
        assertEquals(-4.5, linen.trendPct!!, 0.01)
        assertEquals("2026-12-19T16:00:00Z", linen.ts)
        assertNull(batch.quotes[1])
        assertEquals("2026-12-19T16:00:00Z", parseLatestTs(parseJsonBody("""{"ts":"2026-12-19T16:00:00Z","min_unit":4200}""")))
        val page = parseMarketPage(parseJsonBody(MARKET_JSON))
        assertEquals("Linen Cloth", page.items.single().name)
        assertEquals(4200L, page.quotes.getValue(2589).minUnit)
        assertEquals(5100L, page.stats.getValue(2589).marketValue)
    }

    @Test
    fun overviewReadsSoldAddedAndLastHour() {
        val overview = parseTkOverview(parseJsonBody(OVERVIEW_JSON, source = "auctionhouse.tk.gg"), "eu-2-110")
        assertEquals("eu-2-110", overview.marketKey)
        val linen = overview.items.getValue(2589)
        assertEquals(4000L, linen.ask)
        assertEquals(900L, linen.sold24)
        assertEquals(700L, linen.sure24)
        assertEquals(1200L, linen.added24)
        assertEquals(40L, linen.soldLastHour)
        assertEquals(false, linen.nonCommodity)
        assertEquals(10L, linen.ask24hAgo)
        val sword = overview.items.getValue(25)
        assertEquals(true, sword.nonCommodity)
        assertNull(sword.sure24)
    }

    private companion object {
        const val MARKET_JSON = """
            {"house":18,"as_of":"2026-12-19T16:00:00Z","change_window_hours":24,"total":1,"rows":[
              {"item":{"item_id":2589,"name":"Linen Cloth"},
               "current":{"ts":"2026-12-19T16:00:00Z","min_unit":4200,"median_unit":500,"quantity":10233,"listings":284},
               "stats":{"market_value":5100,"trend_pct":-4.5,"sold_per_day":200.0}}
            ]}
        """
        const val OVERVIEW_JSON = """
            {"t":1734624000000,"house":{"key":"eu-2-110"},"f":["ask","vol24","sure24","added24"],
             "items":[
               {"id":2589,"cls":"Trade Goods","o":[4000,900,700,1200],"v":[10,20,40],"s":[10,20,30]},
               {"id":25,"cls":"Weapon","nc":1,"o":[90000,2,null,1],"v":[0,1]}
             ]}
        """
    }
}
