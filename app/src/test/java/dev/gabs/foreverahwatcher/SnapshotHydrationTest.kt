package dev.gabs.foreverahwatcher

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import dev.gabs.foreverahwatcher.domain.HistoryRange
import dev.gabs.foreverahwatcher.domain.allProfessionMaterialIds
import dev.gabs.foreverahwatcher.domain.professionAhIds
import dev.gabs.foreverahwatcher.ui.MainTab
import dev.gabs.foreverahwatcher.ui.WatchlistViewModel
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SnapshotHydrationTest {
    @Test
    fun freshInstallHydratesFromManifestAndGzipThenReopensLocally() {
        val env = TestEnv(snapshotMode = SnapshotMode.AVAILABLE)
        env.use {
            waitUntil("snapshot hydration") {
                env.viewModel.state.value.house?.houseKey == 18 &&
                    !env.viewModel.state.value.catalogSyncing &&
                    kotlinx.coroutines.runBlocking {
                        env.container.localStore.catalogIsFresh(18, env.api.snapshot) &&
                            allProfessionMaterialIds(env.container.professions).all { id ->
                                env.container.localStore.history(18, id, HistoryRange.DAYS_30, env.api.snapshot, force = false) != null
                            }
                    }
            }

            val launch = env.api.requests()
            val snapshotCalls = launch.filter { it.contains("ah-snapshots") }
            assertEquals("fresh install should fetch manifest + gzip only: $snapshotCalls", 2, snapshotCalls.size)
            assertEquals(1, snapshotCalls.count { it.contains("manifest.json") })
            assertEquals(1, snapshotCalls.count { it.contains("snapshot-house-18.json.gz") })
            assertEquals(0, launch.count { it.contains("forever-ah.com") })
            assertEquals(0, launch.count { it.contains("/market?limit=") })
            assertEquals(0, launch.count { it.contains("/history") && it.contains("forever-ah.com") })

            val linen = kotlinx.coroutines.runBlocking { env.container.localStore.searchLocal("linen") }
            assertTrue(linen.any { it.itemId == 2589L && it.name == "Linen Cloth" })
            assertTrue(env.viewModel.state.value.catalogCount >= env.api.catalogSize())

            env.viewModel.selectMainTab(MainTab.PROFESSIONS)
            waitUntil("profession quotes from snapshot") {
                env.viewModel.state.value.professionQuotes.isNotEmpty() &&
                    env.viewModel.state.value.professionQuotes.values.any { it.minUnit != null }
            }
            env.viewModel.selectProfession("leatherworking")
            waitUntil("leatherworking quotes") {
                env.viewModel.state.value.selectedProfessionId == "leatherworking" &&
                    env.viewModel.state.value.professionQuotes.containsKey(2318L)
            }
            assertEquals(
                "Professions should reuse snapshot quotes and 30d history",
                launch.size,
                env.api.requests().size,
            )

            val materials = allProfessionMaterialIds(env.container.professions).take(5)
            materials.forEach { itemId ->
                val before = env.api.requests().size
                env.viewModel.openProfessionItem(itemId, "Item $itemId")
                waitUntil("item $itemId overview") {
                    env.viewModel.state.value.detail?.itemId == itemId &&
                        env.viewModel.state.value.detail?.latestCopper != null &&
                        env.viewModel.state.value.detail?.history != null &&
                        env.viewModel.state.value.detail?.insightsLoading == false
                }
                val opened = env.api.requests().drop(before)
                assertEquals("item $itemId latest from snapshot: $opened", 0, opened.count { it.contains("/latest") })
                assertEquals("item $itemId stats from snapshot: $opened", 0, opened.count { it.contains("/stats") })
                assertEquals("item $itemId history from snapshot: $opened", 0, opened.count { it.contains("/history") && it.contains("resolution=hour") })
                listOf(HistoryRange.HOURS_24, HistoryRange.DAYS_7, HistoryRange.DAYS_30).forEach { range ->
                    env.viewModel.selectHistoryRange(range)
                    waitUntil("item $itemId ${range.label}") {
                        env.viewModel.state.value.detail?.range == range &&
                            env.viewModel.state.value.detail?.history != null &&
                            env.viewModel.state.value.detail?.historyLoading == false
                    }
                }
                env.viewModel.closeDetail()
            }
            assertEquals(
                0,
                env.api.requests().count { it.contains("forever-ah.com") && (it.contains("/market") || it.contains("/history") || it.contains("/latest") || it.contains("/stats")) },
            )
            assertTrue(professionAhIds(env.container.professions.first { it.id == "leatherworking" }).isNotEmpty())
        }
    }

    @Test
    fun sameSnapshotRelaunchAndManualRefreshOnlyCheckManifest() {
        val env = TestEnv(snapshotMode = SnapshotMode.AVAILABLE)
        env.use {
            waitUntil("first hydration") {
                env.viewModel.state.value.house?.houseKey == 18 &&
                    kotlinx.coroutines.runBlocking { env.container.localStore.catalogIsFresh(18, env.api.snapshot) }
            }
            env.insertWatch()
            waitUntil("watch inserted") { env.viewModel.state.value.watches.isNotEmpty() }

            val relaunchApi = env.api.copyCounting()
            val relaunch = WatchlistViewModel(AppContainer(env.context, relaunchApi.client()))
            val relaunchToasts = CopyOnWriteArrayList<String>()
            val relaunchScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
            relaunchScope.launch { relaunch.toasts.collect { relaunchToasts += it } }
            waitUntil("relaunch local load") {
                relaunch.state.value.house?.houseKey == 18 &&
                    !relaunch.state.value.loadingHouses &&
                    relaunch.state.value.watches.isNotEmpty() &&
                    kotlinx.coroutines.runBlocking { env.container.localStore.catalogIsFresh(18, env.api.snapshot) }
            }
            val relaunchCalls = relaunchApi.requests().filter { it.contains("ah-snapshots") || it.contains("forever-ah.com") }
            assertEquals("relaunch should only check manifest: $relaunchCalls", 1, relaunchCalls.count { it.contains("manifest.json") })
            assertEquals(0, relaunchCalls.count { it.contains("snapshot-house-18.json.gz") })
            assertEquals(0, relaunchCalls.count { it.contains("forever-ah.com") })

            val beforeRefresh = relaunchApi.requests().size
            relaunch.checkNow()
            waitUntil("up to date toast") { relaunchToasts.any { it.startsWith("Already up to date — AH updates hourly") } }
            relaunchScope.cancel()
            val refreshCalls = relaunchApi.requests().drop(beforeRefresh).filter { it.contains("ah-snapshots") || it.contains("forever-ah.com") }
            assertEquals("manual refresh should only check manifest: $refreshCalls", 1, refreshCalls.count { it.contains("manifest.json") })
            assertEquals(0, refreshCalls.count { it.contains("snapshot-house-18.json.gz") })
            assertEquals(0, refreshCalls.count { it.contains("forever-ah.com") })
        }
    }

    @Test
    fun staleManifestFallsBackToLiveHousesAndDirectRefresh() {
        val env = TestEnv(snapshotMode = SnapshotMode.AVAILABLE)
        env.use {
            waitUntil("first hydration") {
                env.viewModel.state.value.house?.houseKey == 18 &&
                    kotlinx.coroutines.runBlocking { env.container.localStore.catalogIsFresh(18, env.api.snapshot) }
            }
            env.insertWatch()
            waitUntil("watch inserted") { env.viewModel.state.value.watches.isNotEmpty() }

            val local = env.api.snapshot
            val stale = Instant.parse(local).minus(4, ChronoUnit.HOURS).toString()
            val live = Instant.parse(local).plus(1, ChronoUnit.HOURS).toString()
            env.api.snapshot = stale
            env.api.manifestSnapshot = stale
            env.api.liveSnapshot = live

            val refreshApi = env.api.copyCounting()
            refreshApi.snapshot = stale
            refreshApi.manifestSnapshot = stale
            refreshApi.liveSnapshot = live
            val refresh = WatchlistViewModel(AppContainer(env.context, refreshApi.client()))
            waitUntil("stale relaunch", timeoutMs = 40_000L) {
                refresh.state.value.house?.houseKey == 18 &&
                    !refresh.state.value.loadingHouses &&
                    !refresh.state.value.catalogSyncing &&
                    refresh.state.value.watches.isNotEmpty() &&
                    refreshApi.requests().any { it.contains("/v1/houses") && !it.contains("/houses/18/") } &&
                    refreshApi.requests().any { it.contains("snapshot-house-18.json.gz") }
            }
            val launchCalls = refreshApi.requests()
            assertTrue("stale manifest should query live houses: $launchCalls", launchCalls.any { it.contains("/v1/houses") && !it.contains("/houses/18/") })
            assertTrue(
                "stale manifest should hydrate the published gzip immediately: $launchCalls",
                launchCalls.any { it.contains("snapshot-house-18.json.gz") },
            )
            assertEquals(
                "hybrid stale hydration should not block on a live catalog crawl: $launchCalls",
                0,
                launchCalls.count { it.contains("/market?limit=") },
            )
            assertTrue(
                kotlinx.coroutines.runBlocking { env.container.localStore.catalogIsFresh(18, stale) },
            )

            refreshApi.liveSnapshot = Instant.now().plus(1, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS).toString()
            val beforeRefresh = refreshApi.requests().size
            refresh.checkNow()
            waitUntil("live refresh", timeoutMs = 40_000L) {
                refreshApi.requests().drop(beforeRefresh).any { it.contains("/v1/houses") && !it.contains("/houses/18/") }
            }
            val refreshCalls = refreshApi.requests().drop(beforeRefresh)
            assertTrue(refreshCalls.any { it.contains("manifest.json") })
            assertTrue(refreshCalls.any { it.contains("/v1/houses") && !it.contains("/houses/18/") })
            assertEquals(0, refreshCalls.count { it.contains("snapshot-house-18.json.gz") })
        }
    }

    @Test
    fun staleManifestOnFreshInstallHydratesGzipWithoutLiveChartCrawl() {
        val stale = Instant.now().minus(4, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS).toString()
        val live = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString()
        val env = TestEnv(
            snapshotMode = SnapshotMode.AVAILABLE,
            initialSnapshot = stale,
            initialManifestSnapshot = stale,
            initialLiveSnapshot = live,
        )
        env.use {
            waitUntil("hybrid stale hydration", timeoutMs = 40_000L) {
                env.viewModel.state.value.house?.houseKey == 18 &&
                    !env.viewModel.state.value.catalogSyncing &&
                    kotlinx.coroutines.runBlocking { env.container.localStore.catalogIsFresh(18, stale) }
            }
            val calls = env.api.requests()
            assertTrue(calls.any { it.contains("manifest.json") })
            assertTrue("stale first launch should still confirm live houses: $calls", calls.any { it.contains("/v1/houses") && !it.contains("/houses/18/") })
            assertEquals(1, calls.count { it.contains("snapshot-house-18.json.gz") })
            assertEquals("stale gzip should hydrate Room without an 84-chart crawl: $calls", 0, calls.count { it.contains("/market?limit=") })
            assertEquals(0, calls.count { it.contains("/history") && it.contains("forever-ah.com") })
        }
    }

    @Test
    fun staleManifestStillBlocksRefreshWhenLocalCacheMatchesLiveSnapshot() {
        val env = TestEnv(snapshotMode = SnapshotMode.AVAILABLE)
        env.use {
            waitUntil("first hydration") {
                env.viewModel.state.value.house?.houseKey == 18 &&
                    kotlinx.coroutines.runBlocking { env.container.localStore.catalogIsFresh(18, env.api.snapshot) }
            }
            env.insertWatch()
            waitUntil("watch inserted") { env.viewModel.state.value.watches.isNotEmpty() }

            val live = env.api.snapshot
            val stale = Instant.now().minus(4, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS).toString()
            val refreshApi = env.api.copyCounting()
            refreshApi.snapshot = live
            refreshApi.manifestSnapshot = stale
            refreshApi.liveSnapshot = live
            val refresh = WatchlistViewModel(AppContainer(env.context, refreshApi.client()))
            val toasts = CopyOnWriteArrayList<String>()
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
            scope.launch { refresh.toasts.collect { toasts += it } }
            waitUntil("relaunch against stale manifest") {
                refresh.state.value.house?.houseKey == 18 &&
                    !refresh.state.value.loadingHouses &&
                    !refresh.state.value.catalogSyncing &&
                    refresh.state.value.watches.isNotEmpty()
            }
            val launchCalls = refreshApi.requests()
            assertTrue(launchCalls.any { it.contains("manifest.json") })
            assertTrue("stale manifest should confirm the live snapshot: $launchCalls", launchCalls.any { it.contains("/v1/houses") && !it.contains("/houses/18/") })
            assertEquals(0, launchCalls.count { it.contains("/market?limit=") })

            val beforeRefresh = refreshApi.requests().size
            refresh.checkNow()
            waitUntil("up to date toast") { toasts.any { it.startsWith("Already up to date — AH updates hourly") } }
            scope.cancel()
            val refreshCalls = refreshApi.requests().drop(beforeRefresh)
            assertTrue(refreshCalls.any { it.contains("manifest.json") })
            assertTrue(refreshCalls.any { it.contains("/v1/houses") && !it.contains("/houses/18/") })
            assertEquals(0, refreshCalls.count { it.contains("snapshot-house-18.json.gz") })
            assertEquals(0, refreshCalls.count { it.contains("/market?limit=") })
        }
    }

    @Test
    fun snapshot404FallsBackToDirectForeverAhSync() {
        val env = TestEnv(snapshotMode = SnapshotMode.MISSING)
        env.use {
            waitUntil("fallback catalog", timeoutMs = 40_000L) {
                env.viewModel.state.value.house?.houseKey == 18 &&
                    !env.viewModel.state.value.catalogSyncing &&
                    kotlinx.coroutines.runBlocking {
                        env.container.localStore.catalogIsFresh(18, env.api.snapshot) &&
                            allProfessionMaterialIds(env.container.professions).all { id ->
                                env.container.localStore.history(18, id, HistoryRange.DAYS_30, env.api.snapshot, force = false) != null
                            }
                    }
            }
            val calls = env.api.requests()
            assertTrue(calls.any { it.contains("manifest.json") })
            assertTrue(calls.any { it.contains("/v1/houses") && !it.contains("/houses/18/") })
            assertTrue(calls.any { it.contains("/market?limit=") })
            assertTrue(calls.any { it.contains("/history") && it.contains("resolution=hour") })
        }
    }

    @Test
    fun houseMissingFromManifestFallsBackToDirectForeverAhSync() {
        val env = TestEnv(snapshotMode = SnapshotMode.AVAILABLE, savedHouseKey = 19)
        env.use {
            waitUntil("other house fallback", timeoutMs = 40_000L) {
                env.viewModel.state.value.house?.houseKey == 19 &&
                    !env.viewModel.state.value.catalogSyncing &&
                    kotlinx.coroutines.runBlocking {
                        env.container.localStore.catalogIsFresh(19, env.api.snapshot)
                    }
            }
            val calls = env.api.requests()
            assertTrue(calls.any { it.contains("manifest.json") })
            assertEquals(0, calls.count { it.contains("snapshot-house-18.json.gz") })
            assertTrue(calls.any { it.contains("/v1/houses/19/market?limit=") })
        }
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

private enum class SnapshotMode { AVAILABLE, MISSING }

private class TestEnv(
    snapshotMode: SnapshotMode,
    savedHouseKey: Int? = null,
    initialSnapshot: String? = null,
    initialManifestSnapshot: String? = null,
    initialLiveSnapshot: String? = null,
) {
    val context: Application = ApplicationProvider.getApplicationContext()
    val api: FakeSnapshotApi
    val container: AppContainer
    val viewModel: WatchlistViewModel
    val toasts = CopyOnWriteArrayList<String>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    init {
        context.deleteDatabase("forever-ah.db")
        context.getSharedPreferences("forever_ah", 0).edit().clear().commit()
        if (savedHouseKey != null) {
            context.getSharedPreferences("forever_ah", 0).edit().putInt("house_key", savedHouseKey).commit()
        }
        val professionIds = allProfessionMaterialIds(
            dev.gabs.foreverahwatcher.data.loadProfessionCatalog(context),
        )
        api = FakeSnapshotApi(professionIds, snapshotMode)
        if (initialSnapshot != null) api.snapshot = initialSnapshot
        if (initialManifestSnapshot != null) api.manifestSnapshot = initialManifestSnapshot
        if (initialLiveSnapshot != null) api.liveSnapshot = initialLiveSnapshot
        container = AppContainer(context, api.client())
        viewModel = WatchlistViewModel(container)
        scope.launch { viewModel.toasts.collect { toasts += it } }
    }

    fun insertWatch() {
        kotlinx.coroutines.runBlocking {
            container.database.watchDao().insert(
                dev.gabs.foreverahwatcher.data.db.WatchEntity(
                    itemId = 2589,
                    name = "Linen Cloth",
                    quality = "COMMON",
                    houseKey = 18,
                    targetCopper = 50,
                    mode = "BUY",
                    enabled = true,
                    lastCheckedAtEpochMs = System.currentTimeMillis(),
                    snapshotAsOf = api.snapshot,
                    lastLowestCopper = 18,
                ),
            )
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    fun use(block: TestEnv.() -> Unit) {
        try {
            block()
        } finally {
            scope.cancel()
        }
    }
}

private class FakeSnapshotApi(
    private val professionIds: List<Long>,
    private val snapshotMode: SnapshotMode,
) {
    @Volatile
    var snapshot: String = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString()
    @Volatile
    var manifestSnapshot: String? = null
    @Volatile
    var liveSnapshot: String? = null
    private val recorded = CopyOnWriteArrayList<String>()
    private val items = catalogItems(professionIds)

    fun catalogSize(): Int = items.size

    fun requests(): List<String> = recorded.toList()

    fun copyCounting(): FakeSnapshotApi {
        val copy = FakeSnapshotApi(professionIds, snapshotMode)
        copy.snapshot = snapshot
        copy.manifestSnapshot = manifestSnapshot
        copy.liveSnapshot = liveSnapshot
        return copy
    }

    fun client(): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val url = chain.request().url.toString()
                recorded += url
                val bytes = bytesFor(url)
                val code = if (bytes == null) 404 else 200
                val media = when {
                    url.endsWith(".gz") -> "application/gzip"
                    else -> "application/json"
                }
                val body = (bytes ?: """{"error":"missing"}""".toByteArray()).toResponseBody(media.toMediaType())
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message(if (code == 200) "OK" else "missing")
                    .body(body)
                    .build()
            })
            .build()
    }

    private fun bytesFor(url: String): ByteArray? {
        val text = bodyFor(url) ?: return gzipBody(url)
        return text.toByteArray()
    }

    private fun gzipBody(url: String): ByteArray? {
        if (snapshotMode != SnapshotMode.AVAILABLE) return null
        if (!url.contains("snapshot-house-18.json.gz")) return null
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(snapshotJson().toByteArray()) }
        return out.toByteArray()
    }

    private fun bodyFor(url: String): String? {
        val snap = snapshot
        val manifestSnap = manifestSnapshot ?: snap
        val liveSnap = liveSnapshot ?: snap
        return when {
            url.contains("api.github.com") -> null
            url.contains("manifest.json") && url.contains("ah-snapshots") -> {
                if (snapshotMode != SnapshotMode.AVAILABLE) null else manifest(manifestSnap)
            }
            url.endsWith("/v1/houses") || url.contains("/v1/houses?") -> houses(liveSnap)
            url.contains("/market?limit=") -> marketPage(liveSnap, url)
            url.contains("/market?ids=") -> marketIds(liveSnap, url)
            url.contains("/history") && url.contains("resolution=day") -> history(url, liveSnap, daily = true)
            url.contains("/history") -> history(url, liveSnap, daily = false)
            url.contains("/latest") -> latest(url, liveSnap)
            url.contains("/stats") -> """{"stats":{"market_value":91,"historical_value":93,"trend_pct":-1.0,"days_seen":14,"sold_per_day":10.0}}"""
            url.contains("/v1/items/") && !url.contains("/icon") -> item(url)
            url.contains("auctionhouse.tk.gg/api/m/") -> tkItem(url)
            else -> null
        }
    }

    private fun manifest(snap: String) = """
        {"schema_version":1,"generated_at":"$snap","houses_updated_at":"$snap","houses":{"18":{"last_snapshot":"$snap","file":"snapshot-house-18.json.gz","item_count":${items.size},"history_count":${professionIds.size},"bytes_gz":100}}}
    """.trimIndent()

    private fun snapshotJson(): String {
        val snap = snapshot
        val market = items.joinToString(",") { item ->
            """{"item_id":${item.id},"name":"${item.name}","quality":"COMMON","has_icon":true,"item_class":"Trade Goods","item_subclass":"${item.subclass}","min_unit":${item.price},"median_unit":${item.price + 5},"quantity":100,"ts":"$snap","market_value":${item.price + 8},"historical_value":${item.price + 9},"trend_pct":-2.0,"days_seen":14,"sold_per_day":20.0}"""
        }
        val histories = professionIds.distinct().joinToString(",") { id ->
            """"$id":{"resolution":"hour","item":{"name":"Item $id"},"from":"2026-12-15T10:00:00Z","to":"$snap","points":[{"ts":"$snap","min_unit":75,"median_unit":90,"quantity":10,"listings":2},{"ts":"2026-12-21T09:02:30Z","min_unit":70,"median_unit":88,"quantity":11,"listings":2}]}"""
        }
        return """{"schema_version":1,"house_key":18,"last_snapshot":"$snap","generated_at":"$snap","houses":${houses(snap)},"market_items":[$market],"profession_history_30d":{$histories}}"""
    }

    private fun houses(snap: String) = """
        [{"house_key":18,"region":"eu","ruleset_id":2,"house_id":110,"name":"Alliance Auction House","last_snapshot":"$snap","house_type":"real"},{"house_key":19,"region":"eu","ruleset_id":2,"house_id":111,"name":"Alliance Auction House","last_snapshot":"$snap","house_type":"real"}]
    """.trimIndent()

    private fun marketPage(snap: String, url: String): String {
        val houseKey = Regex("/houses/(\\d+)/market").find(url)?.groupValues?.get(1)?.toIntOrNull() ?: 18
        val offset = Regex("offset=(\\d+)").find(url)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val limit = Regex("limit=(\\d+)").find(url)?.groupValues?.get(1)?.toIntOrNull() ?: 100
        return marketJson(snap, houseKey, items.drop(offset).take(limit), items.size)
    }

    private fun marketIds(snap: String, url: String): String {
        val houseKey = Regex("/houses/(\\d+)/market").find(url)?.groupValues?.get(1)?.toIntOrNull() ?: 18
        val ids = url.substringAfter("ids=").substringBefore("&").split(",").mapNotNull { it.toLongOrNull() }.toSet()
        val rows = items.filter { it.id in ids }
        return marketJson(snap, houseKey, rows, rows.size)
    }

    private fun marketJson(snap: String, houseKey: Int, rowsForPage: List<FakeItem>, total: Int): String {
        val rows = rowsForPage.joinToString(",") { item ->
            """{"item":{"item_id":${item.id},"name":"${item.name}","quality":"COMMON","item_class":"Trade Goods","item_subclass":"${item.subclass}","has_icon":true},"current":{"ts":"$snap","min_unit":${item.price},"median_unit":${item.price + 5},"quantity":100,"listings":10},"stats":{"market_value":${item.price + 8},"historical_value":${item.price + 9},"trend_pct":-2.0,"days_seen":14,"sold_per_day":20.0}}"""
        }
        return """{"house":{"house_key":$houseKey,"last_snapshot":"$snap"},"as_of":"$snap","total":$total,"rows":[$rows]}"""
    }

    private fun history(url: String, snap: String, daily: Boolean): String {
        val itemId = ITEM_ID.find(url)?.groupValues?.get(1) ?: "0"
        val pointTs = if (daily) "2026-12-21T00:00:00Z" else snap
        return """{"resolution":"${if (daily) "day" else "hour"}","item":{"name":"Item $itemId"},"points":[{"ts":"$pointTs","min_unit":75,"median_unit":90,"quantity":10,"listings":2}]}"""
    }

    private fun latest(url: String, snap: String): String {
        val itemId = ITEM_ID.find(url)?.groupValues?.get(1)?.toLongOrNull()
        val price = items.firstOrNull { it.id == itemId }?.price ?: 1
        return """{"ts":"$snap","min_unit":$price}"""
    }

    private fun item(url: String): String {
        val itemId = url.substringAfter("/v1/items/").substringBefore("/").substringBefore("?")
        val found = items.firstOrNull { it.id.toString() == itemId }
        return """{"item_id":$itemId,"name":"${found?.name ?: "Item $itemId"}","quality":"COMMON","item_class":"Trade Goods","item_subclass":"${found?.subclass ?: "Cloth"}","has_icon":true}"""
    }

    private fun tkItem(url: String): String {
        val itemId = url.substringAfter("/item/").substringBefore("?")
        return """{"house":{"key":"eu-2-110","snapshot":1797897763000},"item":{"id":$itemId,"name":"Item $itemId","cls":"Trade Goods"},"f":["ask","sold","sure","added"],"series":{"t":[1797897763000],"ask":[75],"sold":[10],"sure":[8],"added":[4]},"book":[[75,10,1]],"daily":{"f":["d","close","vol","value"],"rows":[[1797811200000,75,10,750]]}}"""
    }

    private data class FakeItem(val id: Long, val name: String, val subclass: String, val price: Int)

    companion object {
        private val ITEM_ID = Regex("/items/(\\d+)")
        private val NAMED = listOf(
            FakeItem(2318, "Light Leather", "Leather", 75),
            FakeItem(2589, "Linen Cloth", "Cloth", 18),
            FakeItem(2770, "Copper Ore", "Metal & Stone", 199),
            FakeItem(2447, "Peacebloom", "Herb", 12),
            FakeItem(10940, "Strange Dust", "Enchanting", 144),
        )

        private fun catalogItems(professionIds: List<Long>): List<FakeItem> {
            val named = NAMED.associateBy { it.id }
            val extras = professionIds.distinct().map { id -> named[id] ?: FakeItem(id, "Item $id", "Trade Goods", 50) }
            return (NAMED + extras).distinctBy { it.id }
        }
    }
}
