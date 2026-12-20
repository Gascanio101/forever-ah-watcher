package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.data.api.ForeverAhException
import dev.gabs.foreverahwatcher.data.api.describeFailure
import dev.gabs.foreverahwatcher.data.api.itemSearchUrl
import dev.gabs.foreverahwatcher.data.api.parseApiError
import dev.gabs.foreverahwatcher.data.api.parseAuctions
import dev.gabs.foreverahwatcher.data.api.parseHistory
import dev.gabs.foreverahwatcher.data.api.parseLatestMin
import dev.gabs.foreverahwatcher.data.api.parseHouses
import dev.gabs.foreverahwatcher.data.api.parseItems
import dev.gabs.foreverahwatcher.data.api.parseJsonBody
import dev.gabs.foreverahwatcher.data.api.parseStats
import dev.gabs.foreverahwatcher.domain.House
import dev.gabs.foreverahwatcher.domain.houseLabel
import dev.gabs.foreverahwatcher.domain.houseSlug
import dev.gabs.foreverahwatcher.domain.housesForPicker
import dev.gabs.foreverahwatcher.domain.latestHourlySold
import dev.gabs.foreverahwatcher.domain.realmRuleset
import dev.gabs.foreverahwatcher.domain.rulesetName
import dev.gabs.foreverahwatcher.domain.selectHouse
import javax.net.ssl.SSLHandshakeException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fixtures are trimmed from live `https://forever-ah.com/v1` responses
 * captured on 2026-12-17. Extra fields are included on purpose.
 */
class ApiParseTest {
    @Test
    fun housesUseTheNumericKeyAndEu110IsAlliance() {
        val houses = parseHouses(parseJsonBody(HOUSES))
        assertEquals(3, houses.size)
        val selected = selectHouse(houses, savedKey = null)
        assertEquals(18, selected?.houseKey)
        assertEquals("eu-110", selected?.let(::houseSlug))
        assertEquals("PvP", selected?.let(::realmRuleset))
        assertEquals("EU · PvP · Alliance Auction House (#110)", selected?.let(::houseLabel))
        val pve = houses.first { it.houseKey == 19 }
        assertEquals("PvE", realmRuleset(pve))
        assertEquals("EU · PvE · Alliance Auction House (#111)", houseLabel(pve))
        assertEquals("EU · All Auction Houses", houseLabel(houses.first { it.houseType == "unified" }))
        assertEquals(19, selectHouse(houses, savedKey = 19)?.houseKey)
        assertEquals("eu-all", houseSlug(houses.first { it.houseType == "unified" }))
        assertEquals("PvP", rulesetName(1))
        assertEquals("Normal", rulesetName(2))
        assertEquals("PvP", realmRuleset(House(1, "eu", 1, 999, "Test", null, "real")))
        val groups = housesForPicker(houses).map { it.label }
        assertTrue(groups.contains("EU · PvP"))
        assertTrue(groups.contains("EU · PvE"))
        assertTrue(groups.contains("EU · All houses"))
    }

    @Test
    fun housesMayBeWrappedOrUseStringKeys() {
        val wrapped = """{"houses":[{"house_key":"18","region":"eu","ruleset_id":"2","house_id":"110","name":"Alliance Auction House","house_type":"real","future":true}],"extra":1}"""
        val houses = parseHouses(parseJsonBody(wrapped))
        assertEquals(18, houses.single().houseKey)
        assertEquals(110, houses.single().houseId)
    }

    @Test
    fun searchItemMatchesTheLiveShape() {
        val items = parseItems(parseJsonBody(SEARCH))
        assertEquals(2589L, items.single().itemId)
        assertEquals("Linen Cloth", items.single().name)
        assertEquals("COMMON", items.single().quality)
        assertTrue(items.single().hasIcon)
        val wrapped = parseItems(parseJsonBody("""{"items":$SEARCH}"""))
        assertEquals(2589L, wrapped.single().itemId)
        assertTrue(parseItems(parseJsonBody("[]")).isEmpty())
        val unexpected = assertThrows(ForeverAhException::class.java) {
            parseItems(parseJsonBody("""{"error":"nope"}"""))
        }
        assertTrue(unexpected.message!!.contains("unexpected"))
    }

    @Test
    fun searchUrlUsesPercentEncodedSpaces() {
        val url = itemSearchUrl("https://forever-ah.com", " linen cloth ")
        assertEquals("https://forever-ah.com/v1/items/search?q=linen%20cloth&limit=25", url.toString())
        assertFalse(url.toString().contains("+"))
        assertEquals("2589", itemSearchUrl("https://forever-ah.com", "2589").queryParameter("q"))
    }

    @Test
    fun certificateFailuresAreExplained() {
        val text = describeFailure(SSLHandshakeException("Trust anchor for certification path not found"))
        assertTrue(text.contains("certificate"))
        assertEquals("server busy, try again", describeFailure(ForeverAhException("server busy, try again")))
    }

    @Test
    fun auctionsKeepNullBidsGroupedCountsAndUnknownFields() {
        val page = parseAuctions(parseJsonBody(AUCTIONS))
        assertEquals("2026-12-17T18:02:57Z", page.asOf)
        assertEquals(328L, page.totalAuctions)
        assertEquals(36_884L, page.totalQuantity)
        assertEquals(2, page.lots.size)
        assertEquals(20L, page.lots[0].unitBuyout)
        assertEquals(12, page.lots[0].quantity)
        assertEquals(1, page.lots[0].count)
        assertEquals("MEDIUM", page.lots[0].timeLeft)
        assertEquals(380, page.lots[1].quantity * page.lots[1].count)
        assertTrue(page.complete.not())
    }

    @Test
    fun missingUnitBuyoutIsDerivedFromTheStackPrice() {
        val page = parseAuctions(
            parseJsonBody(
                """{"rows":[{"quantity":"4","buyout":"80","time_left":"LONG"}]}""",
            ),
        )
        assertEquals(20L, page.lots.single().unitBuyout)
        assertEquals(1, page.lots.single().count)
    }

    @Test
    fun aBadAuctionsPayloadDoesNotThrow() {
        val page = parseAuctions(parseJsonBody("""{"rows":"nope","as_of":null}"""))
        assertTrue(page.lots.isEmpty())
        assertNull(page.asOf)
    }

    @Test
    fun statsReadTheNestedEstimate() {
        val stats = parseStats(parseJsonBody(STATS))
        assertEquals(30L, stats.marketValue)
        assertEquals(31L, stats.historicalValue)
        assertEquals(-17.427, stats.trendPct!!, 0.001)
        assertEquals(67_334.001, stats.soldPerDay!!, 0.001)
        assertEquals(14, stats.daysSeen)
        val flat = parseStats(parseJsonBody("""{"sold_per_day":24,"market_value":1}"""))
        assertEquals(24.0, flat.soldPerDay!!, 0.001)
    }

    @Test
    fun latestPriceIsTheMinUnit() {
        val min = parseLatestMin(
            parseJsonBody(
                """{"ts":"2026-12-17T18:02:57Z","min_unit":20,"p10_unit":26,"median_unit":27,"mean_unit":2711383,"quantity":36884,"listings":328}""",
            ),
        )
        assertEquals(20L, min)
        assertNull(parseLatestMin(parseJsonBody("""{"ts":"2026-12-17T18:02:57Z","min_unit":null}""")))
    }

    @Test
    fun hourlyHistoryHasNoSoldFieldUntilOneIsAdded() {
        val series = parseHistory(parseJsonBody(HISTORY))
        assertEquals("hour", series.resolution)
        assertEquals("Linen Cloth", series.itemName)
        assertEquals(20L, series.points.last().minUnit)
        assertEquals(36_884L, series.points.last().quantity)
        assertNull(series.points.last().hourlySold)
        assertNull(latestHourlySold(series))

        val withSold = parseHistory(
            parseJsonBody(
                """
                {"resolution":"hour","points":[
                  {"ts":"2026-12-17T17:00:00Z","min_unit":23,"sold":4},
                  {"ts":"2026-12-17T18:02:57Z","min_unit":20,"sold_quantity":15,"volume":99,"unexpected":true}
                ]}
                """.trimIndent(),
            ),
        )
        assertEquals(15.0, withSold.points.last().hourlySold!!, 0.001)
        assertEquals(15.0, latestHourlySold(withSold)!!, 0.001)

        val daily = parseHistory(
            parseJsonBody("""{"resolution":"day","points":[{"ts":"2026-12-17T00:00:00Z","sold":80}]}"""),
        )
        assertEquals(80.0, daily.points.single().hourlySold!!, 0.001)
        assertNull(latestHourlySold(daily))
    }

    @Test
    fun errorsComeFromTheErrorFieldOrPlainText() {
        assertEquals("house 999999 not found", parseApiError("""{"error":"house 999999 not found"}""", 404))
        assertEquals("server busy, try again", parseApiError("""{"error":"server busy, try again"}""", 503))
        assertTrue(parseApiError("Invalid URL: Cannot parse value `eu-110` to a `i32`", 400).contains("eu-110"))
    }

    private companion object {
        val HOUSES = """
            [
              {"house_key":33,"region":"eu","ruleset_id":2,"house_id":0,"name":"All Auction Houses","last_snapshot":"2026-12-17T18:03:01Z","house_type":"unified"},
              {"house_key":19,"region":"eu","ruleset_id":2,"house_id":111,"name":"Alliance Auction House","last_snapshot":"2026-12-17T18:02:57Z","house_type":"real"},
              {"house_key":18,"region":"eu","ruleset_id":2,"house_id":110,"name":"Alliance Auction House","last_snapshot":"2026-12-17T18:02:57Z","house_type":"real"}
            ]
        """.trimIndent()

        val SEARCH = """
            [{
              "item_id":2589,
              "name":"Linen Cloth",
              "quality":"COMMON",
              "item_class":"Trade Goods",
              "item_subclass":"Cloth",
              "item_level":5,
              "item_class_id":7,
              "item_subclass_id":5,
              "required_level":0,
              "sell_price":13,
              "purchase_price":55,
              "purchase_quantity":1,
              "has_icon":true
            }]
        """.trimIndent()

        val AUCTIONS = """
            {
              "as_of":"2026-12-17T18:02:57Z",
              "total_auctions":328,
              "total_quantity":36884,
              "future_field":{"ok":true},
              "rows":[
                {"house_key":18,"house_id":110,"house_name":"Alliance Auction House","quantity":12,"bid":null,"buyout":240,"unit_bid":null,"unit_buyout":20,"time_left":"MEDIUM","count":1},
                {"house_key":18,"house_id":110,"house_name":"Alliance Auction House","quantity":20,"bid":null,"buyout":520,"unit_bid":null,"unit_buyout":26,"time_left":"MEDIUM","count":19}
              ]
            }
        """.trimIndent()

        val STATS = """
            {
              "house_key":18,
              "computed_at":"2026-12-16T23:46:22.411184Z",
              "stats":{
                "market_value":30,
                "historical_value":31,
                "trend_pct":-17.42738589211619,
                "days_seen":14,
                "sold_per_day":67334.00147678272
              }
            }
        """.trimIndent()

        val HISTORY = """
            {
              "item":{"item_id":2589,"name":"Linen Cloth","quality":"COMMON","has_icon":true},
              "house":{"house_key":18,"region":"eu","ruleset_id":2,"house_id":110,"name":"Alliance Auction House","house_type":"real"},
              "resolution":"hour",
              "from":"2026-12-17T12:00:00Z",
              "to":"2026-12-17T18:45:00Z",
              "points":[
                {"ts":"2026-12-17T12:02:35Z","min_unit":23,"p10_unit":26,"median_unit":27,"mean_unit":2954498,"quantity":33848,"listings":318},
                {"ts":"2026-12-17T18:02:57Z","min_unit":20,"p10_unit":26,"median_unit":27,"mean_unit":2711383,"quantity":36884,"listings":328}
              ]
            }
        """.trimIndent()
    }
}
