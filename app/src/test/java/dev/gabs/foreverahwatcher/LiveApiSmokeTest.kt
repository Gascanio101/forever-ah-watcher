package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.data.api.ForeverAhApi
import dev.gabs.foreverahwatcher.data.parseProfessionCatalog
import dev.gabs.foreverahwatcher.domain.professionAhIds
import dev.gabs.foreverahwatcher.data.api.TkApi
import dev.gabs.foreverahwatcher.data.network.systemTrustManager
import dev.gabs.foreverahwatcher.data.network.trustManagerFor
import dev.gabs.foreverahwatcher.data.network.trustManagerPreferring
import dev.gabs.foreverahwatcher.data.network.x509Certificates
import dev.gabs.foreverahwatcher.domain.HistoryRange
import dev.gabs.foreverahwatcher.domain.HOUR_TICK_MS
import dev.gabs.foreverahwatcher.domain.chartSamples
import dev.gabs.foreverahwatcher.domain.chartSummary
import dev.gabs.foreverahwatcher.domain.SoldSource
import dev.gabs.foreverahwatcher.domain.buildTradingInsights
import dev.gabs.foreverahwatcher.domain.latestHour
import dev.gabs.foreverahwatcher.domain.notificationSoldLabel
import dev.gabs.foreverahwatcher.domain.tkMarketKey
import dev.gabs.foreverahwatcher.domain.TriggerMode
import dev.gabs.foreverahwatcher.domain.buildAlert
import dev.gabs.foreverahwatcher.domain.display
import dev.gabs.foreverahwatcher.domain.evaluateStreak
import dev.gabs.foreverahwatcher.domain.formatCopper
import dev.gabs.foreverahwatcher.domain.houseLabel
import dev.gabs.foreverahwatcher.domain.latestHourlySold
import dev.gabs.foreverahwatcher.domain.lowestBuyout
import dev.gabs.foreverahwatcher.domain.matchingUnits
import dev.gabs.foreverahwatcher.domain.meetsTarget
import dev.gabs.foreverahwatcher.domain.realmRuleset
import dev.gabs.foreverahwatcher.domain.resolveSoldEstimate
import dev.gabs.foreverahwatcher.domain.selectHouse
import dev.gabs.foreverahwatcher.domain.shouldNotify
import java.io.File
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Opt-in live check. `FOREVER_AH_LIVE=1 ./gradlew testDebugUnitTest --tests dev.gabs.foreverahwatcher.LiveApiSmokeTest`
 * Runs the app's HTTP client and parsers against https://forever-ah.com.
 * One client trusts only the bundled ISRG roots, which is the path a phone
 * takes when Android does not trust Root YE. The other tries the system store
 * first and falls back to those roots, matching the APK.
 */
class LiveApiSmokeTest {
    @Test
    fun bundledRootsMatchThePublishedIsrgCertificates() {
        val anchors = bundledAnchors()
        val subjects = anchors.map { it.subjectX500Principal.name }
        assertEquals(3, anchors.size)
        assertTrue(subjects.any { it.contains("CN=ISRG Root X1") })
        assertTrue(subjects.any { it.contains("CN=ISRG Root X2") })
        assertTrue(subjects.any { it.contains("CN=Root YE") })
        anchors.forEach { certificate ->
            assertEquals(certificate.subjectX500Principal, certificate.issuerX500Principal)
        }
        val tkAnchors = tkAnchors()
        val tkSubjects = tkAnchors.map { it.subjectX500Principal.name }
        assertEquals(2, tkAnchors.size)
        assertTrue(tkSubjects.any { it.contains("CN=GTS Root R4") })
        assertTrue(tkSubjects.any { it.contains("CN=GlobalSign Root CA") })
        tkAnchors.forEach { certificate ->
            assertEquals(certificate.subjectX500Principal, certificate.issuerX500Principal)
        }
    }

    @Test
    fun liveTkMarketParsesEuAllianceLinen() {
        assumeTrue("Set FOREVER_AH_LIVE=1 to call the live APIs", System.getenv("FOREVER_AH_LIVE") == "1")
        val bundled = client(trustManagerFor(tkAnchors()))
        val production = client(trustManagerPreferring(systemTrustManager(), trustManagerFor(bundledAnchors() + tkAnchors())))
        val bundledApi = TkApi(bundled)
        val api = TkApi(production)
        runBlocking {
            val markets = api.markets()
            assertTrue(markets.contains("eu-2-110"))
            assertTrue(markets.contains("us-2-110"))
            assertTrue(markets.none { it.startsWith("kr-") || it.startsWith("tw-") })
            assertEquals("eu-2-110", tkMarketKey("eu", 110))

            val overview = api.overview("eu-2-110")
            assertEquals("eu-2-110", overview.marketKey)
            assertTrue("overview missed linen", overview.items.containsKey(2589L))

            val history = bundledApi.itemHistory("eu-2-110", 2589, hours = 24)
            assertEquals("eu-2-110", history.marketKey)
            assertEquals(2589L, history.itemId)
            assertTrue(history.itemName.orEmpty().contains("Linen"))
            assertEquals("Trade Goods", history.itemClass)
            assertTrue("linen history was empty", history.hours.isNotEmpty())
            assertTrue(history.book.isNotEmpty())
            assertTrue(history.daily.isNotEmpty())
            val latest = latestHour(history.hours)
            assertNotNull(latest)
            val insights = buildTradingInsights(history, houseId = 110, currentPrice = latest!!.ask)
            assertTrue(insights.commodity)
            assertNotNull(insights.book)
            assertNotNull(insights.marketValue)
            assertEquals(5, insights.cutPercent)
            assertNotNull(insights.breakEven)
            val label = notificationSoldLabel(
                tkSold = latest.sold,
                tkSure = latest.sure,
                commodity = true,
                fallback = dev.gabs.foreverahwatcher.domain.SoldEstimate(null, SoldSource.UNAVAILABLE),
            )
            if (latest.sold != null) {
                assertTrue(label.startsWith("Sold last hr:"))
            }

            val sword = api.itemHistory("eu-2-110", 25, hours = 24)
            assertEquals("Weapon", sword.itemClass)
            assertTrue(sword.hours.isNotEmpty())
            assertTrue(sword.hours.all { it.sure == null || it.sure == 0L })
        }
    }

    @Test
    fun liveEnchantingProfessionBatchReturnsMarketQuotes() {
        assumeTrue("Set FOREVER_AH_LIVE=1 to call forever-ah.com", System.getenv("FOREVER_AH_LIVE") == "1")
        val catalog = parseProfessionCatalog(professionCatalogJson())
        val enchanting = catalog.first { it.id == "enchanting" }
        val ids = professionAhIds(enchanting)
        assertEquals(22, ids.size)
        val api = ForeverAhApi(client(trustManagerFor(bundledAnchors())))
        runBlocking {
            val batch = api.market(18, ids)
            assertTrue("enchanting batch returned no quotes", batch.quotes.isNotEmpty())
            ids.forEach { itemId ->
                assertTrue("market batch missed enchanting item $itemId", batch.quotes.containsKey(itemId))
            }
            val dust = batch.quotes.getValue(10940L)
            assertEquals("Strange Dust", dust.name)
            assertTrue("Strange Dust had no lowest price", (dust.minUnit ?: 0L) > 0L)
        }
    }

    @Test
    fun liveHistoryRangesParseOnBundledRoots() {
        assumeTrue("Set FOREVER_AH_LIVE=1 to call forever-ah.com", System.getenv("FOREVER_AH_LIVE") == "1")
        val api = ForeverAhApi(client(trustManagerFor(bundledAnchors())))
        runBlocking {
            val ranges = listOf(HistoryRange.HOURS_24, HistoryRange.DAYS_7, HistoryRange.DAYS_30, HistoryRange.ALL)
            var previousHourly = 0
            for (range in ranges) {
                val series = api.history(18, 2589, range)
                assertEquals(range.resolution, series.resolution)
                val samples = chartSamples(series)
                assertTrue("${range.label} history was empty", samples.isNotEmpty())
                val summary = chartSummary(samples)
                assertNotNull(summary)
                assertTrue(summary!!.low > 0)
                assertTrue(summary.high >= summary.low)
                assertTrue(samples.all { !it.ts.isBlank() && it.price >= 0 })
                if (range.resolution == "hour") {
                    assertTrue("${range.label} returned fewer points than the shorter hourly range", samples.size >= previousHourly)
                    previousHourly = samples.size
                } else {
                    assertTrue(series.points.first().ts!!.endsWith("T00:00:00Z"))
                }
            }
        }
    }

    @Test
    fun liveApiParsesAndDrivesTheWatchFlow() {
        assumeTrue("Set FOREVER_AH_LIVE=1 to call forever-ah.com", System.getenv("FOREVER_AH_LIVE") == "1")
        val anchors = bundledAnchors()
        val bundled = client(trustManagerFor(anchors))
        val production = client(trustManagerPreferring(systemTrustManager(), trustManagerFor(anchors)))
        val bundledApi = ForeverAhApi(bundled)
        val api = ForeverAhApi(production)

        runBlocking {
            val linenOnly = bundledApi.searchItems("linen")
            assertTrue("bundled Root YE trust returned no linen items", linenOnly.any { it.name.contains("linen", true) })

            val houses = api.fetchHouses().houses
            assertTrue("house list was short: ${houses.size}", houses.size >= 32)
            val selected = selectHouse(houses, savedKey = null)
            assertNotNull(selected)
            selected!!
            assertEquals(18, selected.houseKey)
            assertEquals(110, selected.houseId)
            assertEquals("eu", selected.region)
            assertEquals(2, selected.rulesetId)
            assertTrue(selected.name.contains("Alliance"))
            assertEquals("PvP", realmRuleset(selected))
            assertEquals("EU · PvP · Alliance Auction House (#110)", houseLabel(selected))

            val linen = api.searchItems("linen")
            assertTrue(linen.any { it.name.contains("linen", true) })
            val copper = api.searchItems("copper")
            assertTrue(copper.any { it.name.contains("copper", true) })
            val lotus = api.searchItems("lotus")
            assertTrue(lotus.any { it.itemId == 13468L || it.name.contains("lotus", true) })
            val byId = api.searchItems("2589")
            val cloth = byId.firstOrNull { it.itemId == 2589L }
            assertNotNull("numeric search did not return item 2589", cloth)
            cloth!!
            assertTrue(cloth.name.contains("Linen"))
            val phrase = api.searchItems("linen cloth")
            assertTrue(phrase.any { it.itemId == 2589L })

            val batch = api.market(18, listOf(2589L, 2592L))
            val linenQuote = batch.quotes[2589L]
            assertNotNull("market batch missed linen", linenQuote)
            assertTrue((linenQuote!!.minUnit ?: 0L) > 0L || linenQuote.marketValue != null)

            val leatherBatch = api.market(18, listOf(4304L))
            val leather = leatherBatch.quotes[4304L]
            assertNotNull("market batch missed Thick Leather", leather)
            leather!!
            assertEquals("Thick Leather", leather.name)
            assertTrue("Thick Leather had no lowest price", (leather.minUnit ?: 0L) > 0L)
            assertTrue("Thick Leather had no median", (leather.medianUnit ?: 0L) > 0L)
            assertTrue("Thick Leather had no listed units", (leather.quantity ?: 0L) > 0L)
            assertTrue("Thick Leather had no listing count", (leather.listings ?: 0L) > 0L)
            assertNotNull(leather.ts ?: leatherBatch.asOf)
            val leatherHistory = api.history(18, 4304L, HistoryRange.DAYS_7)
            assertTrue("Thick Leather 7d history was empty", leatherHistory.points.isNotEmpty())
            val overview = TkApi(production).overview("eu-2-110")
            val leatherFlow = overview.items[4304L]
            assertNotNull("tk overview missed Thick Leather", leatherFlow)
            assertTrue((leatherFlow!!.sold24 ?: 0L) > 0L)
            assertTrue((leatherFlow.added24 ?: 0L) > 0L)

            val iconRequest = Request.Builder().url(api.iconUrl(cloth.itemId)).build()
            production.newCall(iconRequest).execute().use { response ->
                val bytes = response.body?.bytes() ?: ByteArray(0)
                assertEquals(200, response.code)
                assertTrue(response.header("Content-Type").orEmpty().startsWith("image/"))
                assertTrue(bytes.size > 32)
                assertEquals("JPEG marker", 0xFF.toByte(), bytes[0])
                assertEquals(0xD8.toByte(), bytes[1])
            }

            val auctions = api.auctions(selected.houseKey, cloth.itemId)
            assertNotNull(auctions.asOf)
            assertTrue("no listings for ${cloth.name}", auctions.lots.isNotEmpty())
            assertTrue((auctions.totalAuctions ?: 0) > 0)
            assertTrue(
                "snapshot incomplete: ${auctions.lots.size} rows, total ${auctions.totalAuctions}",
                auctions.complete,
            )
            assertTrue(auctions.lots.any { it.timeLeft in TIME_LEFT && it.quantity > 0 && it.count > 0 })
            val lowest = lowestBuyout(auctions.lots)
            assertNotNull(lowest)
            lowest!!
            assertTrue(lowest > 0)

            val stats = api.stats(selected.houseKey, cloth.itemId)
            assertNotNull(stats.marketValue)
            assertTrue(stats.marketValue!! > 0)
            assertNotNull(stats.soldPerDay)
            assertTrue(stats.soldPerDay!! >= 0.0)

            val history = api.historyHourly(selected.houseKey, cloth.itemId)
            assertEquals("hour", history.resolution)
            assertTrue(history.points.isNotEmpty())
            assertTrue(history.points.any { !it.ts.isNullOrBlank() && it.minUnit != null })

            val latest = api.latestMin(selected.houseKey, cloth.itemId)
            assertNotNull(latest)
            assertTrue(latest!! > 0)

            assertTrue(meetsTarget(TriggerMode.BUY, lowest, lowest))
            assertFalse(meetsTarget(TriggerMode.BUY, lowest, lowest - 1))
            assertTrue(meetsTarget(TriggerMode.SELL, lowest, lowest))
            assertFalse(meetsTarget(TriggerMode.SELL, lowest, lowest + 1))
            val buyUnits = matchingUnits(TriggerMode.BUY, auctions.lots, lowest)
            val sellUnits = matchingUnits(TriggerMode.SELL, auctions.lots, lowest)
            assertTrue(buyUnits > 0)
            assertTrue(sellUnits >= buyUnits)

            val now = 1_700_000_000_000L
            val first = evaluateStreak(0, null, now, true)
            assertEquals(1, first.hours)
            assertTrue(
                shouldNotify(
                    meets = true,
                    hourlyTick = first.hourlyTick,
                    decisionWantsNotify = first.notify,
                    explicitCheck = true,
                    snapshotAsOf = auctions.asOf,
                    lastNotifiedSnapshot = null,
                ),
            )
            val second = evaluateStreak(first.hours, now, now + HOUR_TICK_MS, true)
            assertEquals(2, second.hours)
            val missed = evaluateStreak(second.hours, now + HOUR_TICK_MS, now + HOUR_TICK_MS + 60_000, false)
            assertEquals(0, missed.hours)

            val hourlySold = latestHourlySold(history)
            val estimate = resolveSoldEstimate(
                hourlyHistorySold = hourlySold,
                hadPreviousSnapshot = false,
                diffAllowed = false,
                previousLots = emptyList(),
                currentLots = auctions.lots,
                soldPerDay = stats.soldPerDay,
            )
            if (hourlySold == null) {
                assertEquals(SoldSource.FIRST_CHECK, estimate.source)
                assertTrue(estimate.display().contains("First check"))
            } else {
                assertEquals(SoldSource.HOURLY_HISTORY, estimate.source)
            }

            val alert = buildAlert(
                itemName = cloth.name,
                mode = TriggerMode.BUY,
                currentCopper = lowest,
                targetCopper = lowest,
                matchUnits = buyUnits,
                consecutiveHours = first.hours,
                soldLabel = estimate.display(),
                houseLabel = houseLabel(selected),
            )
            assertTrue(alert.title.contains(cloth.name))
            assertTrue(alert.title.contains("Buy target"))
            assertTrue(alert.text.contains(formatCopper(lowest)))
            assertTrue(alert.text.contains("At target: 1h"))
            assertTrue(alert.text.contains(houseLabel(selected)))
            assertTrue(alert.text.contains(estimate.display()))
            assertTrue(alert.text.contains("PvP"))
        }
    }

    private fun client(trustManager: X509TrustManager): OkHttpClient {
        val context = SSLContext.getInstance("TLS")
        context.init(null, arrayOf<TrustManager>(trustManager), SecureRandom())
        return OkHttpClient.Builder()
            .sslSocketFactory(context.socketFactory, trustManager)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("User-Agent", ForeverAhApi.USER_AGENT)
                    .build()
                synchronized(requestGate) {
                    val wait = nextRequestAt - System.currentTimeMillis()
                    if (wait > 0) Thread.sleep(wait)
                    nextRequestAt = System.currentTimeMillis() + 1_100
                }
                chain.proceed(request)
            }
            .build()
    }

    companion object {
        private val TIME_LEFT = setOf("SHORT", "MEDIUM", "LONG", "VERY_LONG")
        private val requestGate = Any()
        private var nextRequestAt = 0L

        private fun professionCatalogJson(): String {
            val dirs = listOf(File("src/main/assets"), File("app/src/main/assets"))
            val file = dirs.map { File(it, "professions-1-300.json") }.firstOrNull { it.isFile }
                ?: error("profession catalog not found from ${File(".").absolutePath}")
            return file.readText()
        }

        private fun bundledAnchors(): List<X509Certificate> {
            val dirs = listOf(File("src/main/res/raw"), File("app/src/main/res/raw"))
            val dir = dirs.firstOrNull { File(it, "isrg_root_ye.pem").isFile }
                ?: error("ISRG roots not found from ${File(".").absolutePath}")
            return listOf("isrg_root_x1.pem", "isrg_root_x2.pem", "isrg_root_ye.pem").flatMap { name ->
                File(dir, name).inputStream().use { x509Certificates(it) }
            }
        }

        private fun tkAnchors(): List<X509Certificate> {
            val dirs = listOf(File("src/main/res/raw"), File("app/src/main/res/raw"))
            val dir = dirs.firstOrNull { File(it, "gts_root_r4.pem").isFile }
                ?: error("GTS roots not found from ${File(".").absolutePath}")
            return listOf("gts_root_r4.pem", "globalsign_root_ca.pem").flatMap { name ->
                File(dir, name).inputStream().use { x509Certificates(it) }
            }
        }
    }
}
