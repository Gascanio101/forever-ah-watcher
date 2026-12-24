package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.domain.CatalogSyncProgress
import dev.gabs.foreverahwatcher.ui.ActiveFetchStatus
import dev.gabs.foreverahwatcher.ui.FetchPercentTracker
import dev.gabs.foreverahwatcher.ui.ItemDetailState
import dev.gabs.foreverahwatcher.ui.UiState
import dev.gabs.foreverahwatcher.ui.activeFetchStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Pure JVM tests for the bottom fetch progress bar state mapping
 * (Forever AH Watcher v1.8.2).
 *
 * These cover:
 *  - the idle case (nothing to show -> null)
 *  - each of the seven fetch sources and their percent math
 *  - the documented priority order
 *  - clamping to 0..100
 *  - the fact that a plain `catalogSyncing = true` does NOT activate the bar
 *  - the monotonic behaviour of [FetchPercentTracker]
 */
class FetchStatusTest {

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    private fun idleCatalogProgress() = CatalogSyncProgress(
        running = false,
        visible = false,
        page = 0,
        pageCount = 0,
        itemsCached = 0,
        totalItems = 0,
    )

    private fun uiState(
        catalogProgress: CatalogSyncProgress = idleCatalogProgress(),
        catalogSyncing: Boolean = false,
        checking: Boolean = false,
        watchCheckDone: Int = 0,
        watchCheckTotal: Int = 0,
        professionsLoading: Boolean = false,
        professionsDone: Int = 0,
        professionsTotal: Int = 0,
        professionChartsLoading: Boolean = false,
        professionChartsDone: Int = 0,
        professionChartsTotal: Int = 0,
        updateDownloading: Boolean = false,
        updateProgress: Int? = null,
        snapshotDownloadedBytes: Long = 0L,
        snapshotTotalBytes: Long = 0L,
        snapshotImporting: Boolean = false,
        detail: ItemDetailState? = null,
    ): UiState = UiState(
        house = null,
        loadingHouses = false,
        categories = emptyList(),
        watches = emptyList(),
        catalogProgress = catalogProgress,
        catalogSyncing = catalogSyncing,
        checking = checking,
        watchCheckDone = watchCheckDone,
        watchCheckTotal = watchCheckTotal,
        professionsLoading = professionsLoading,
        professionsDone = professionsDone,
        professionsTotal = professionsTotal,
        professionChartsLoading = professionChartsLoading,
        professionChartsDone = professionChartsDone,
        professionChartsTotal = professionChartsTotal,
        updateDownloading = updateDownloading,
        updateProgress = updateProgress,
        snapshotDownloadedBytes = snapshotDownloadedBytes,
        snapshotTotalBytes = snapshotTotalBytes,
        snapshotImporting = snapshotImporting,
        detail = detail,
    )

    // ------------------------------------------------------------------
    // idle
    // ------------------------------------------------------------------

    @Test
    fun idleStateProducesNoFetchStatus() {
        assertNull(activeFetchStatus(uiState()))
    }

    @Test
    fun catalogSyncingWithoutRunningCatalogProgressDoesNotActivateBar() {
        assertNull(
            activeFetchStatus(
                uiState(
                    catalogSyncing = true,
                    catalogProgress = idleCatalogProgress(),
                )
            )
        )
    }

    // ------------------------------------------------------------------
    // snapshot
    // ------------------------------------------------------------------

    @Test
    fun snapshotHalfDownloadedYieldsFortyTwoPercent() {
        val status = activeFetchStatus(
            uiState(
                snapshotDownloadedBytes = 500L,
                snapshotTotalBytes = 1000L,
                catalogProgress = CatalogSyncProgress(
                    running = true,
                    visible = true,
                    page = 0,
                    pageCount = 0,
                    itemsCached = 0,
                    totalItems = 0,
                    phase = "snapshot",
                ),
            )
        )
        assertNotNull(status)
        assertEquals("snapshot", status?.key)
        assertEquals("Loading market snapshot", status?.message)
        // 500 * 85 / 1000 == 42
        assertEquals(42, status?.percent)
    }

    @Test
    fun snapshotImportingReportsNinetyPercent() {
        val status = activeFetchStatus(
            uiState(
                snapshotImporting = true,
                catalogProgress = CatalogSyncProgress(
                    running = true,
                    visible = true,
                    page = 0,
                    pageCount = 0,
                    itemsCached = 0,
                    totalItems = 0,
                    phase = "snapshot",
                ),
            )
        )
        assertEquals("snapshot", status?.key)
        assertEquals(90, status?.percent)
    }

    @Test
    fun snapshotWithUnknownTotalReportsZeroPercent() {
        val status = activeFetchStatus(
            uiState(
                snapshotDownloadedBytes = 900L,
                snapshotTotalBytes = 0L,
                catalogProgress = CatalogSyncProgress(
                    running = true,
                    visible = true,
                    page = 0,
                    pageCount = 0,
                    itemsCached = 0,
                    totalItems = 0,
                    phase = "snapshot",
                ),
            )
        )
        assertEquals("snapshot", status?.key)
        assertEquals(0, status?.percent)
    }

    // ------------------------------------------------------------------
    // catalog
    // ------------------------------------------------------------------

    @Test
    fun catalogUsesCachedItemsOverTotalItems() {
        val status = activeFetchStatus(
            uiState(
                catalogProgress = CatalogSyncProgress(
                    running = true,
                    visible = true,
                    page = 3,
                    pageCount = 77,
                    itemsCached = 3200,
                    totalItems = 7642,
                ),
            )
        )
        assertEquals("catalog", status?.key)
        assertEquals("Updating item catalog", status?.message)
        // 3200 * 100 / 7642 == 41
        assertEquals(41, status?.percent)
    }

    @Test
    fun catalogFallsBackToPagePercentWhenTotalItemsUnknown() {
        val status = activeFetchStatus(
            uiState(
                catalogProgress = CatalogSyncProgress(
                    running = true,
                    visible = true,
                    page = 12,
                    pageCount = 38,
                    itemsCached = 0,
                    totalItems = 0,
                ),
            )
        )
        assertEquals("catalog", status?.key)
        // 12 * 100 / 38 == 31
        assertEquals(31, status?.percent)
    }

    // ------------------------------------------------------------------
    // watchlist / professions / charts
    // ------------------------------------------------------------------

    @Test
    fun watchlistCheckProgress() {
        val status = activeFetchStatus(
            uiState(checking = true, watchCheckDone = 3, watchCheckTotal = 8)
        )
        assertEquals("watchlist", status?.key)
        assertEquals("Refreshing watchlist", status?.message)
        // 3 * 100 / 8 == 37
        assertEquals(37, status?.percent)
    }

    @Test
    fun watchlistCheckWithUnknownTotalIsZero() {
        val status = activeFetchStatus(uiState(checking = true, watchCheckDone = 0, watchCheckTotal = 0))
        assertEquals("watchlist", status?.key)
        assertEquals(0, status?.percent)
    }

    @Test
    fun professionPricesProgress() {
        val status = activeFetchStatus(
            uiState(professionsLoading = true, professionsDone = 5, professionsTotal = 12)
        )
        assertEquals("professions", status?.key)
        assertEquals("Updating profession prices", status?.message)
        assertEquals(41, status?.percent)
    }

    @Test
    fun professionChartsProgress() {
        val status = activeFetchStatus(
            uiState(
                professionChartsLoading = true,
                professionChartsDone = 2,
                professionChartsTotal = 6,
            )
        )
        assertEquals("professionCharts", status?.key)
        assertEquals("Loading profession charts", status?.message)
        assertEquals(33, status?.percent)
    }

    // ------------------------------------------------------------------
    // detail
    // ------------------------------------------------------------------

    @Test
    fun detailLoadingUsesFinishedLoadsOverTotalExpectedLoads() {
        val status = activeFetchStatus(
            uiState(
                detail = ItemDetailState(
                    itemId = 2589L,
                    name = "Linen Cloth",
                    quality = "COMMON",
                    subtitle = null,
                    houseKey = 18,
                    detailLoadsFinished = 1,
                    latestLoading = true,
                    historyLoading = true,
                )
            )
        )
        assertNotNull(status)
        assertEquals("detail:2589:18", status?.key)
        assertEquals("Loading item data", status?.message)
        // 1 * 100 / (1 + 2) == 33
        assertEquals(33, status?.percent)
    }

    // ------------------------------------------------------------------
    // update
    // ------------------------------------------------------------------

    @Test
    fun updateDownloadProgress() {
        val status = activeFetchStatus(
            uiState(updateDownloading = true, updateProgress = 67)
        )
        assertEquals("update", status?.key)
        assertEquals("Downloading update", status?.message)
        assertEquals(67, status?.percent)
    }

    @Test
    fun updateDownloadWithoutProgressIsZero() {
        val status = activeFetchStatus(uiState(updateDownloading = true, updateProgress = null))
        assertEquals("update", status?.key)
        assertEquals(0, status?.percent)
    }

    // ------------------------------------------------------------------
    // priority + clamping
    // ------------------------------------------------------------------

    @Test
    fun snapshotWinsOverCatalogAndWatchlist() {
        val status = activeFetchStatus(
            uiState(
                checking = true,
                watchCheckDone = 1,
                watchCheckTotal = 1,
                catalogProgress = CatalogSyncProgress(
                    running = true,
                    visible = true,
                    page = 1,
                    pageCount = 2,
                    itemsCached = 10,
                    totalItems = 100,
                    phase = "snapshot",
                ),
                snapshotDownloadedBytes = 100L,
                snapshotTotalBytes = 1000L,
            )
        )
        assertEquals("snapshot", status?.key)
    }

    @Test
    fun catalogWinsOverWatchlist() {
        val status = activeFetchStatus(
            uiState(
                checking = true,
                watchCheckDone = 1,
                watchCheckTotal = 1,
                catalogProgress = CatalogSyncProgress(
                    running = true,
                    visible = true,
                    page = 1,
                    pageCount = 4,
                    itemsCached = 250,
                    totalItems = 1000,
                ),
            )
        )
        assertEquals("catalog", status?.key)
    }

    @Test
    fun percentIsClampedToHundredWhenCountersOvershoot() {
        val status = activeFetchStatus(
            uiState(checking = true, watchCheckDone = 12, watchCheckTotal = 8)
        )
        assertEquals(100, status?.percent)
    }

    @Test
    fun percentIsClampedToHundredForCatalogOvershoot() {
        val status = activeFetchStatus(
            uiState(
                catalogProgress = CatalogSyncProgress(
                    running = true,
                    visible = true,
                    page = 0,
                    pageCount = 0,
                    itemsCached = 9999,
                    totalItems = 100,
                )
            )
        )
        assertEquals(100, status?.percent)
    }

    // ------------------------------------------------------------------
    // tracker
    // ------------------------------------------------------------------

    @Test
    fun trackerNeverDecreasesPercentForSameKey() {
        val tracker = FetchPercentTracker()
        assertEquals(10, tracker.track(ActiveFetchStatus("catalog", "Updating item catalog", 10))?.percent)
        assertEquals(45, tracker.track(ActiveFetchStatus("catalog", "Updating item catalog", 45))?.percent)
        // A dip for the same key must be smoothed away.
        assertEquals(45, tracker.track(ActiveFetchStatus("catalog", "Updating item catalog", 5))?.percent)
        assertEquals(100, tracker.track(ActiveFetchStatus("catalog", "Updating item catalog", 100))?.percent)
    }

    @Test
    fun trackerResetsWhenKeyChanges() {
        val tracker = FetchPercentTracker()
        tracker.track(ActiveFetchStatus("catalog", "Updating item catalog", 90))
        // Different phase: a low percent is legitimate again.
        assertEquals(4, tracker.track(ActiveFetchStatus("watchlist", "Refreshing watchlist", 4))?.percent)
        assertEquals(70, tracker.track(ActiveFetchStatus("watchlist", "Refreshing watchlist", 70))?.percent)
    }

    @Test
    fun trackerResetsAfterNullStatus() {
        val tracker = FetchPercentTracker()
        tracker.track(ActiveFetchStatus("catalog", "Updating item catalog", 88))
        assertNull(tracker.track(null))
        // After the bar disappears the next status starts from scratch.
        assertEquals(7, tracker.track(ActiveFetchStatus("catalog", "Updating item catalog", 7))?.percent)
    }
}
