package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.data.decodeHistory
import dev.gabs.foreverahwatcher.data.decodeLatest
import dev.gabs.foreverahwatcher.data.encodeHistory
import dev.gabs.foreverahwatcher.data.encodeLatest
import dev.gabs.foreverahwatcher.domain.HistoryPoint
import dev.gabs.foreverahwatcher.domain.HistoryRange
import dev.gabs.foreverahwatcher.domain.HistorySeries
import dev.gabs.foreverahwatcher.domain.ItemSummary
import dev.gabs.foreverahwatcher.domain.catalogSyncIsFresh
import dev.gabs.foreverahwatcher.domain.historyDonors
import dev.gabs.foreverahwatcher.domain.historyNetworkRange
import dev.gabs.foreverahwatcher.domain.hourlyCacheIsFresh
import dev.gabs.foreverahwatcher.domain.payloadIsReusable
import dev.gabs.foreverahwatcher.domain.mergeCatalog
import dev.gabs.foreverahwatcher.domain.searchCatalog
import dev.gabs.foreverahwatcher.domain.topN
import dev.gabs.foreverahwatcher.domain.sliceHistory
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalSearchAndCacheTest {
    private val catalog = listOf(
        item(2589, "Linen Cloth"),
        item(2592, "Wool Cloth"),
        item(6218, "Runed Copper Rod"),
        item(4306, "Silk Cloth"),
        item(14047, "Runecloth"),
    )

    @Test
    fun localSearchRanksIdPrefixAndSubstringWithoutANetworkCall() {
        assertEquals(listOf(2589L), searchCatalog(catalog, "2589").map { it.itemId })
        assertEquals("Linen Cloth", searchCatalog(catalog, "linen").single().name)
        assertEquals(listOf("Runecloth", "Runed Copper Rod"), searchCatalog(catalog, "rune").map { it.name })
        assertTrue(searchCatalog(catalog, "cloth").map { it.name }.containsAll(listOf("Linen Cloth", "Wool Cloth", "Silk Cloth")))
        assertTrue(searchCatalog(catalog, "x").isEmpty())
        assertTrue(searchCatalog(catalog, "zz").isEmpty())
        assertEquals(listOf("Linen Cloth", "Runecloth", "Silk Cloth"), searchCatalog(catalog, "cloth", limit = 3).map { it.name })
    }

    @Test
    fun topNKeepsTheSameOrderAsAFullSort() {
        val values = listOf(9, 1, 7, 3, 3, 8, 2, 5)
        val order = compareBy<Int> { it }
        assertEquals(values.sortedWith(order).take(3), topN(values, 3, order))
        assertEquals(values.sortedWith(order), topN(values, 20, order))
        assertTrue(topN(values, 0, order).isEmpty())
        val byLengthThenName = compareBy<String> { it.length }.thenBy { it }
        val names = listOf("Wool Cloth", "Silk Cloth", "Linen Cloth", "Runecloth", "Felt")
        assertEquals(names.sortedWith(byLengthThenName).take(2), topN(names, 2, byLengthThenName))
    }

    @Test
    fun hourlyCacheHitsUntilTheWindowExpiresAndManualRefreshBypassesIt() {
        val now = 20_000_000L
        assertTrue(hourlyCacheIsFresh(now - 15 * 60_000L, now))
        assertTrue(hourlyCacheIsFresh(now - 59 * 60_000L, now))
        assertFalse(hourlyCacheIsFresh(now - 61 * 60_000L, now))
        assertFalse(hourlyCacheIsFresh(null, now))
        assertTrue(
            payloadIsReusable(
                fetchedAtEpochMs = now - 3 * 60 * 60_000L,
                cachedSnapshot = "snap-1",
                currentSnapshot = "snap-1",
                nowEpochMs = now,
            ),
        )
        assertFalse(
            payloadIsReusable(
                fetchedAtEpochMs = now - 1_000L,
                cachedSnapshot = "snap-1",
                currentSnapshot = "snap-2",
                nowEpochMs = now,
            ),
        )
        assertTrue(catalogSyncIsFresh(now - 10_000L, complete = true, nowEpochMs = now))
        assertTrue(
            catalogSyncIsFresh(
                fetchedAtEpochMs = now - 3 * 60 * 60_000L,
                complete = true,
                nowEpochMs = now,
                snapshot = "snap-1",
                currentSnapshot = "snap-1",
            ),
        )
        assertFalse(catalogSyncIsFresh(now - 10_000L, complete = false, nowEpochMs = now))
        assertEquals(HistoryRange.DAYS_30, historyNetworkRange(HistoryRange.HOURS_24))
        assertEquals(HistoryRange.DAYS_30, historyNetworkRange(HistoryRange.DAYS_7))
        assertEquals(HistoryRange.ALL, historyNetworkRange(HistoryRange.ALL))
        assertFalse(shouldReadCache(force = true, fetchedAt = now - 1_000L, now = now))
        assertTrue(shouldReadCache(force = false, fetchedAt = now - 1_000L, now = now))
    }

    @Test
    fun twentyFourHourHistoryIsSlicedFromCachedSevenDayWithoutARefetch() {
        val now = Instant.parse("2026-12-21T18:00:00Z")
        val week = HistorySeries(
            resolution = "hour",
            points = listOf(
                point("2026-12-14T18:00:00Z", 10),
                point("2026-12-20T17:00:00Z", 20),
                point("2026-12-21T12:00:00Z", 30),
                point("2026-12-21T18:00:00Z", 40),
            ),
            itemName = "Linen Cloth",
            from = "2026-12-14T18:00:00Z",
            to = "2026-12-21T18:00:00Z",
        )
        assertEquals(listOf(HistoryRange.DAYS_7, HistoryRange.DAYS_30), historyDonors(HistoryRange.HOURS_24))
        assertEquals(listOf(HistoryRange.DAYS_30), historyDonors(HistoryRange.DAYS_7))
        assertTrue(historyDonors(HistoryRange.DAYS_30).isEmpty())
        val day = sliceHistory(week, HistoryRange.HOURS_24, now)
        assertEquals(listOf(30L, 40L), day.points.map { it.minUnit })
        val again = sliceHistory(week, HistoryRange.DAYS_7, now)
        assertEquals(4, again.points.size)
        val encoded = encodeHistory(week)
        assertEquals(week.points.map { it.minUnit }, decodeHistory(encoded).points.map { it.minUnit })
        val latest = decodeLatest(encodeLatest(CachedLatest(140, "2026-12-21T18:02:50Z")))
        assertEquals(140L, latest.copper)
        assertEquals("2026-12-21T18:02:50Z", latest.ts)
        assertNull(decodeLatest(encodeLatest(CachedLatest(null, null))).copper)
    }

    @Test
    fun catalogMergeKeepsRicherItemMetadata() {
        val merged = mergeCatalog(
            listOf(item(2589, "Linen Cloth")),
            listOf(ItemSummary(2589, "Linen Cloth", "COMMON", "Trade Goods", "Cloth", true)),
        )
        assertEquals("COMMON", merged.single().quality)
        assertEquals("Cloth", merged.single().itemSubclass)
    }

    private fun shouldReadCache(force: Boolean, fetchedAt: Long, now: Long): Boolean {
        return !force && hourlyCacheIsFresh(fetchedAt, now)
    }

    private fun item(id: Long, name: String) = ItemSummary(id, name, null, null, null, true)

    private fun point(ts: String, min: Long) = HistoryPoint(ts, min, min, 10, 2, null)
}
