package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.domain.CatalogSyncProgress
import dev.gabs.foreverahwatcher.domain.alreadyUpToDateToast
import dev.gabs.foreverahwatcher.domain.latestFetchEpochMs
import dev.gabs.foreverahwatcher.domain.manualRefreshAllowed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RefreshGuardTest {
    @Test
    fun manualRefreshHitsTheNetworkOnlyWhenTheScopeIsAtLeastOneHourOld() {
        val now = 20_000_000L
        assertTrue(manualRefreshAllowed(null, now))
        assertTrue(manualRefreshAllowed(0L, now))
        assertFalse(manualRefreshAllowed(now - 12 * 60_000L, now))
        assertFalse(manualRefreshAllowed(now - 59 * 60_000L, now))
        assertTrue(manualRefreshAllowed(now - 60 * 60_000L, now))
        assertTrue(manualRefreshAllowed(now - 61 * 60_000L, now))
        assertFalse(
            manualRefreshAllowed(
                now - 3 * 60 * 60_000L,
                now,
                cachedSnapshot = "snap-1",
                currentSnapshot = "snap-1",
            ),
        )
        assertTrue(
            manualRefreshAllowed(
                now - 1_000L,
                now,
                cachedSnapshot = "snap-1",
                currentSnapshot = "snap-2",
            ),
        )
        assertEquals(now - 1_000L, latestFetchEpochMs(listOf(null, now - 5_000L, now - 1_000L)))
        assertNull(latestFetchEpochMs(listOf(null, 0L)))
    }

    @Test
    fun upToDateToastExplainsTheHourlyWindowAndAge() {
        val now = 10_000_000L
        assertEquals(
            "Already up to date — AH updates hourly (updated just now)",
            alreadyUpToDateToast(now - 15_000L, now),
        )
        assertEquals(
            "Already up to date — AH updates hourly (updated 12m ago)",
            alreadyUpToDateToast(now - 12 * 60_000L, now),
        )
    }

    @Test
    fun catalogProgressReportsPagesItemsAndPercent() {
        val progress = CatalogSyncProgress(
            running = true,
            visible = true,
            page = 12,
            pageCount = 77,
            itemsCached = 1200,
            sampleName = "Linen Cloth",
            totalItems = 7629,
        )
        assertEquals("Fetching page 12 / 77", progress.pageLabel)
        assertEquals("1200 items cached", progress.itemsLabel)
        assertEquals(15, progress.percent)
        assertEquals("Fetching catalog…", CatalogSyncProgress(running = true).pageLabel)
        assertEquals(
            "Caching profession charts 3 / 84",
            CatalogSyncProgress(running = true, page = 3, pageCount = 84, phase = "history").pageLabel,
        )
    }
}
