package dev.gabs.foreverahwatcher

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import dev.gabs.foreverahwatcher.domain.HistoryRange
import dev.gabs.foreverahwatcher.domain.allProfessionMaterialIds
import dev.gabs.foreverahwatcher.ui.MainTab
import dev.gabs.foreverahwatcher.ui.WatchlistViewModel
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class FreshInstallNetworkAuditTest {
    @Test
    fun freshInstallCachesCatalogQuotesAndProfessionChartsThenReopensWithZeroFetches() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        context.deleteDatabase("forever-ah.db")
        val professionIds = dev.gabs.foreverahwatcher.data.loadProfessionCatalog(context)
            .flatMap { profession ->
                profession.brackets.flatMap { bracket ->
                    bracket.mats.filter { it.source == dev.gabs.foreverahwatcher.domain.MatSource.AH }.map { it.itemId } +
                        bracket.outputs.map { it.itemId }
                }
            }
            .distinct()
        val api = FakeAhApi(professionIds + 2770L)
        val container = AppContainer(context, api.client())
        val viewModel = WatchlistViewModel(container)
        val materials = listOf(
            2318L to "Light Leather",
            2589L to "Linen Cloth",
            2770L to "Copper Ore",
            2447L to "Peacebloom",
            10940L to "Strange Dust",
        )

        waitUntil("initial houses and catalog") {
            assertFalse(
                "Catalog sync must never open a blocking modal dialog",
                viewModel.state.value.catalogProgress.visible,
            )
            viewModel.state.value.house?.houseKey == 18 &&
                !viewModel.state.value.catalogSyncing &&
                container.localStore.let { store ->
                    kotlinx.coroutines.runBlocking {
                        store.catalogIsFresh(18, api.snapshot)
                    }
                }
        }

        val afterLaunch = api.snapshotRequests()
        assertTrue(afterLaunch.any { it.contains("/v1/houses") && !it.contains("/houses/18/") })
        val pageSize = dev.gabs.foreverahwatcher.data.api.ForeverAhApi.MARKET_PAGE_SIZE
        val catalogPages = ((api.catalogSize() + pageSize - 1) / pageSize).coerceAtLeast(1)
        assertEquals(catalogPages, afterLaunch.count { it.contains("/market?limit=") })
        assertEquals(
            "Cold start must not eagerly fetch all 84 profession histories",
            0,
            afterLaunch.count { it.contains("/history") && it.contains("resolution=hour") },
        )
        assertEquals(0, afterLaunch.count { it.contains("/items/") && it.contains("/latest") })
        assertEquals(0, afterLaunch.count { it.contains("/items/") && it.contains("/stats") })

        viewModel.selectMainTab(MainTab.PROFESSIONS)
        waitUntil("profession quotes") { viewModel.state.value.professionQuotes.isNotEmpty() }
        viewModel.selectProfession("leatherworking")
        waitUntil("leatherworking quotes and lazy 30d median") {
            viewModel.state.value.selectedProfessionId == "leatherworking" &&
                viewModel.state.value.professionQuotes[2318L]?.median30d != null
        }
        val afterFirstProfessions = api.snapshotRequests()
        assertTrue(
            "Opening Professions should lazily fetch only needed histories on demand",
            afterFirstProfessions.count { it.contains("/history") } in 1..allProfessionMaterialIds(container.professions).size,
        )
        viewModel.selectMainTab(MainTab.WATCHLIST)
        viewModel.selectMainTab(MainTab.PROFESSIONS)
        waitUntil("leatherworking quotes cached") {
            viewModel.state.value.selectedProfessionId == "leatherworking" &&
                viewModel.state.value.professionQuotes[2318L]?.median30d != null
        }
        val afterSecondProfessions = api.snapshotRequests()
        assertEquals(
            "Reopening Professions should reuse cached quotes and lazily-fetched 30d histories",
            afterFirstProfessions.size,
            afterSecondProfessions.size,
        )

        materials.forEach { (itemId, name) ->
            val before = api.snapshotRequests().size
            val historyCached = kotlinx.coroutines.runBlocking {
                container.localStore.history(18, itemId, HistoryRange.DAYS_30, api.snapshot, force = false) != null
            }
            viewModel.openProfessionItem(itemId, name)
            waitUntil("$name overview") {
                viewModel.state.value.detail?.itemId == itemId &&
                    viewModel.state.value.detail?.latestCopper != null &&
                    viewModel.state.value.detail?.history != null &&
                    viewModel.state.value.detail?.insightsLoading == false
            }
            val opened = api.snapshotRequests().drop(before)
            assertEquals("$name latest should come from the catalog cache: $opened", 0, opened.count { it.contains("/items/") && it.contains("/latest") })
            assertEquals("$name stats should come from the catalog cache: $opened", 0, opened.count { it.contains("/items/") && it.contains("/stats") })
            if (historyCached) {
                assertEquals("$name history should come from the 30d cache: $opened", 0, opened.count { it.contains("/history") })
            } else {
                assertEquals("$name first chart open fetches 30d once: $opened", 1, opened.count { it.contains("/history") && it.contains("resolution=hour") })
            }
            assertEquals("$name metadata should come from the catalog: $opened", 0, opened.count { it.contains("/v1/items/$itemId") && !it.contains("/icon") })
            assertEquals("$name trading is the only first-open fetch besides a never-seen chart: $opened", 1, opened.count { it.contains("auctionhouse.tk.gg") })
            assertNotNull(viewModel.state.value.detail?.history)

            val beforeRanges = api.snapshotRequests().size
            listOf(HistoryRange.HOURS_24, HistoryRange.DAYS_7, HistoryRange.DAYS_30).forEach { range ->
                viewModel.selectHistoryRange(range)
                waitUntil("$name ${range.label}") {
                    viewModel.state.value.detail?.range == range &&
                        viewModel.state.value.detail?.history != null &&
                        viewModel.state.value.detail?.historyLoading == false
                }
            }
            assertEquals(
                "$name 24h/7d/30d must slice cached hourly history",
                0,
                api.snapshotRequests().drop(beforeRanges).count { it.contains("/history") },
            )

            viewModel.selectHistoryRange(HistoryRange.ALL)
            waitUntil("$name all") {
                viewModel.state.value.detail?.range == HistoryRange.ALL &&
                    viewModel.state.value.detail?.historyLoading == false &&
                    viewModel.state.value.detail?.history?.resolution == "day"
            }
            assertEquals(1, api.snapshotRequests().drop(beforeRanges).count { it.contains("resolution=day") })

            viewModel.closeDetail()
            val beforeReopen = api.snapshotRequests().size
            viewModel.openProfessionItem(itemId, name)
            waitUntil("$name reopen") {
                viewModel.state.value.detail?.itemId == itemId &&
                    viewModel.state.value.detail?.latestCopper != null &&
                    viewModel.state.value.detail?.history != null &&
                    viewModel.state.value.detail?.insightsLoading == false
            }
            assertEquals("$name re-entry must be local", beforeReopen, api.snapshotRequests().size)
            viewModel.closeDetail()
        }

        val beforeSnapshot = api.snapshotRequests().size
        api.snapshot = "2026-12-22T01:02:57Z"
        viewModel.refreshHouses()
        waitUntil("new snapshot catalog", timeoutMs = 40_000L) {
            viewModel.state.value.house?.lastSnapshot == api.snapshot &&
                !viewModel.state.value.catalogSyncing &&
                kotlinx.coroutines.runBlocking {
                    container.localStore.catalogIsFresh(18, api.snapshot)
                }
        }
        val snapshotRefresh = api.snapshotRequests().drop(beforeSnapshot)
        assertTrue("A new API snapshot must resync the catalog: $snapshotRefresh", snapshotRefresh.any { it.contains("/market?limit=") })
        assertEquals(
            "A new API snapshot must not eagerly recrawl profession histories: $snapshotRefresh",
            0,
            snapshotRefresh.count { it.contains("/history") && it.contains("resolution=hour") },
        )
        viewModel.openProfessionItem(2318L, "Light Leather")
        waitUntil("leather after new snapshot") {
            viewModel.state.value.detail?.itemId == 2318L &&
                viewModel.state.value.detail?.latestCopper != null &&
                viewModel.state.value.detail?.history != null &&
                viewModel.state.value.detail?.latestTs == api.snapshot
        }
        viewModel.closeDetail()
        val beforeRefreshOpen = api.snapshotRequests().size
        viewModel.openProfessionItem(2318L, "Light Leather")
        waitUntil("leather reopen after new snapshot") {
            viewModel.state.value.detail?.itemId == 2318L &&
                viewModel.state.value.detail?.latestCopper != null &&
                viewModel.state.value.detail?.history != null &&
                viewModel.state.value.detail?.latestTs == api.snapshot
        }
        assertEquals(
            "After the snapshot refresh lands, reopening leather stays local",
            beforeRefreshOpen,
            api.snapshotRequests().size,
        )
    }

    private fun waitUntil(label: String, timeoutMs: Long = 20_000L, condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
        while (System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(25)
        }
        throw AssertionError("Timed out waiting for $label")
    }
}

private class FakeAhApi(
    extraIds: List<Long> = emptyList(),
) {
    @Volatile
    var snapshot: String = "2026-12-21T22:02:57Z"
    private val requests = CopyOnWriteArrayList<String>()
    private val items = catalogItems(extraIds)

    fun catalogSize(): Int = items.size

    fun snapshotRequests(): List<String> = requests.toList()

    fun client(): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val url = chain.request().url.toString()
                requests += url
                val body = bodyFor(url)
                val code = if (body == null) 404 else 200
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message(if (code == 200) "OK" else "missing")
                    .body((body ?: """{"error":"missing"}""").toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()
    }

    private fun bodyFor(url: String): String? {
        val snap = snapshot
        return when {
            url.contains("api.github.com") -> null
            url.endsWith("/v1/houses") || url.contains("/v1/houses?") -> houses(snap)
            url.contains("/v1/houses/18/market?limit=") -> marketPage(snap, url)
            url.contains("/v1/houses/18/market?ids=") -> marketIds(snap, url)
            url.contains("/history") && url.contains("resolution=day") -> history(url, snap, daily = true)
            url.contains("/history") -> history(url, snap, daily = false)
            url.contains("/latest") -> latest(url, snap)
            url.contains("/stats") -> """{"stats":{"market_value":91,"historical_value":93,"trend_pct":-1.0,"days_seen":14,"sold_per_day":10.0}}"""
            url.contains("/v1/items/") && !url.contains("/icon") -> item(url)
            url.contains("auctionhouse.tk.gg/api/m/") -> tkItem(url)
            else -> null
        }
    }

    private fun houses(snap: String) = """
        [{"house_key":18,"region":"eu","ruleset_id":2,"house_id":110,"name":"Alliance Auction House","last_snapshot":"$snap","house_type":"real"}]
    """.trimIndent()

    private fun marketPage(snap: String, url: String): String {
        val offset = Regex("offset=(\\d+)").find(url)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val limit = Regex("limit=(\\d+)").find(url)?.groupValues?.get(1)?.toIntOrNull() ?: 100
        return marketJson(snap, items.drop(offset).take(limit), items.size)
    }

    private fun marketIds(snap: String, url: String): String {
        val ids = url.substringAfter("ids=").substringBefore("&").split(",").mapNotNull { it.toLongOrNull() }.toSet()
        val rows = items.filter { it.id in ids }
        return marketJson(snap, rows, rows.size)
    }

    private fun marketJson(snap: String, rowsForPage: List<FakeItem>, total: Int): String {
        val rows = rowsForPage.joinToString(",") { item ->
            """{"item":{"item_id":${item.id},"name":"${item.name}","quality":"COMMON","item_class":"Trade Goods","item_subclass":"${item.subclass}","has_icon":true},"current":{"ts":"$snap","min_unit":${item.price},"median_unit":${item.price + 5},"quantity":100,"listings":10},"stats":{"market_value":${item.price + 8},"historical_value":${item.price + 9},"trend_pct":-2.0,"days_seen":14,"sold_per_day":20.0}}"""
        }
        return """{"house":{"house_key":18,"last_snapshot":"$snap"},"as_of":"$snap","total":$total,"rows":[$rows]}"""
    }

    private fun history(url: String, snap: String, daily: Boolean): String {
        val itemId = ITEM_ID.find(url)?.groupValues?.get(1) ?: "0"
        val pointTs = if (daily) "2026-12-21T00:00:00Z" else snap
        return """{"resolution":"${if (daily) "day" else "hour"}","item":{"name":"Item $itemId"},"points":[{"ts":"$pointTs","min_unit":75,"median_unit":90,"quantity":10,"listings":2}]}"""
    }

    private fun latest(url: String, snap: String): String {
        val itemId = ITEM_ID.find(url)?.groupValues?.get(1)?.toLongOrNull()
        val price = ITEMS.firstOrNull { it.id == itemId }?.price ?: 1
        return """{"ts":"$snap","min_unit":$price}"""
    }

    private fun item(url: String): String {
        val itemId = url.substringAfter("/v1/items/").substringBefore("/").substringBefore("?")
        val found = ITEMS.firstOrNull { it.id.toString() == itemId }
        return """{"item_id":$itemId,"name":"${found?.name ?: "Item $itemId"}","quality":"COMMON","item_class":"Trade Goods","item_subclass":"${found?.subclass ?: "Cloth"}","has_icon":true}"""
    }

    private fun tkItem(url: String): String {
        val itemId = url.substringAfter("/item/").substringBefore("?")
        return """{"house":{"key":"eu-2-110","snapshot":1797897763000},"item":{"id":$itemId,"name":"Item $itemId","cls":"Trade Goods"},"f":["ask","sold","sure","added"],"series":{"t":[1797897763000],"ask":[75],"sold":[10],"sure":[8],"added":[4]},"book":[[75,10,1]],"daily":{"f":["d","close","vol","value"],"rows":[[1797811200000,75,10,750]]}}"""
    }

    private data class FakeItem(val id: Long, val name: String, val subclass: String, val price: Int)

    companion object {
        private val ITEM_ID = Regex("/items/(\\d+)")
        private val ITEMS = listOf(
            FakeItem(2318, "Light Leather", "Leather", 75),
            FakeItem(2589, "Linen Cloth", "Cloth", 18),
            FakeItem(2770, "Copper Ore", "Metal & Stone", 199),
            FakeItem(2447, "Peacebloom", "Herb", 12),
            FakeItem(10940, "Strange Dust", "Enchanting", 144),
            FakeItem(4304, "Thick Leather", "Leather", 435),
        )
        private val PROFESSION_MAT_IDS = listOf(
            1210, 5500, 6338, 6371, 7971, 8153, 10938, 10939, 10940, 10978, 10998, 11082, 11083, 11128, 11134, 11135, 11137, 11144, 11174, 11175, 11178,
            2589, 2592, 3182, 4306, 4338, 7080, 9210, 14047, 14227, 14343,
            783, 2318, 4232, 4234, 4235, 4304, 8170, 8171, 12803, 12804, 12810, 15408, 15409, 15422,
            765, 785, 2447, 2449, 2450, 3356, 3357, 3358, 3820, 3821, 6359, 8838, 8839, 13422,
            2835, 2836, 2838, 2841, 2842, 3575, 3859, 3860, 7910, 7912, 7989, 11186, 12359, 12365,
            2589, 2835, 2836, 2838, 2840, 2841, 2842, 3575, 3577, 3859, 3860, 4338, 7912, 12359, 12365, 14047,
            4603, 5504, 6289, 6291, 6308, 7974, 12184, 12207, 13759,
        )

        private fun catalogItems(extraIds: List<Long>): List<FakeItem> {
            val named = ITEMS.associateBy { it.id }
            val extras = (PROFESSION_MAT_IDS.map { it.toLong() } + extraIds).distinct().map { id ->
                named[id] ?: FakeItem(id, "Item $id", "Trade Goods", 50)
            }
            return (ITEMS + extras).distinctBy { it.id }
        }
    }
}
