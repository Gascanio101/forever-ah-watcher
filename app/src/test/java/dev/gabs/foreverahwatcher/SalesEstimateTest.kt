package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.data.LotCodec
import dev.gabs.foreverahwatcher.domain.AuctionLot
import dev.gabs.foreverahwatcher.domain.SoldSource
import dev.gabs.foreverahwatcher.domain.canDiffSnapshots
import dev.gabs.foreverahwatcher.domain.display
import dev.gabs.foreverahwatcher.domain.estimateSoldFromSnapshots
import dev.gabs.foreverahwatcher.domain.formatEstimateUnits
import dev.gabs.foreverahwatcher.domain.resolveSoldEstimate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SalesEstimateTest {
    @Test
    fun disappearedLongLivedStacksAreEstimatedSold() {
        val previous = listOf(
            AuctionLot(20, quantity = 10, count = 2, timeLeft = "LONG"),
            AuctionLot(20, quantity = 10, count = 1, timeLeft = "MEDIUM"),
            AuctionLot(30, quantity = 5, count = 1, timeLeft = "VERY_LONG"),
            AuctionLot(40, quantity = 4, count = 1, timeLeft = "SHORT"),
            AuctionLot(null, quantity = 8, count = 1, timeLeft = "LONG"),
        )
        val current = listOf(
            // The LONG stack aged into MEDIUM and half of it is gone: 20 - 10 = 10.
            AuctionLot(20, quantity = 10, count = 1, timeLeft = "MEDIUM"),
            AuctionLot(30, quantity = 5, count = 1, timeLeft = "LONG"),
            AuctionLot(50, quantity = 1, count = 1, timeLeft = "LONG"),
        )
        assertEquals(10L, estimateSoldFromSnapshots(previous, current))
    }

    @Test
    fun aFullyMissingLongStackCountsEveryUnit() {
        val previous = listOf(AuctionLot(15, quantity = 4, count = 3, timeLeft = "long"))
        assertEquals(12L, estimateSoldFromSnapshots(previous, emptyList()))
    }

    @Test
    fun newListingsDoNotCreateNegativeSales() {
        val previous = listOf(AuctionLot(15, quantity = 1, count = 1, timeLeft = "VERY_LONG"))
        val current = listOf(AuctionLot(15, quantity = 1, count = 5, timeLeft = "VERY_LONG"))
        assertEquals(0L, estimateSoldFromSnapshots(previous, current))
    }

    @Test
    fun differentStackSizesAreTrackedSeparately() {
        val previous = listOf(
            AuctionLot(20, quantity = 1, count = 5, timeLeft = "LONG"),
            AuctionLot(20, quantity = 20, count = 1, timeLeft = "LONG"),
        )
        val current = listOf(AuctionLot(20, quantity = 1, count = 5, timeLeft = "MEDIUM"))
        assertEquals(20L, estimateSoldFromSnapshots(previous, current))
    }

    @Test
    fun hourlyHistoryWinsOverASnapshotDiff() {
        val previous = listOf(AuctionLot(10, quantity = 9, count = 1, timeLeft = "LONG"))
        val estimate = resolveSoldEstimate(
            hourlyHistorySold = 12.5,
            hadPreviousSnapshot = true,
            diffAllowed = true,
            previousLots = previous,
            currentLots = emptyList(),
            soldPerDay = 240.0,
        )
        assertEquals(SoldSource.HOURLY_HISTORY, estimate.source)
        assertEquals(12.5, estimate.units!!, 0.001)
        assertEquals("Est. sold ~12.5 last hour (hourly history)", estimate.display())
    }

    @Test
    fun snapshotDiffIsUsedWhenHistoryHasNoSoldField() {
        val previous = listOf(AuctionLot(10, quantity = 4, count = 1, timeLeft = "VERY_LONG"))
        val estimate = resolveSoldEstimate(
            hourlyHistorySold = null,
            hadPreviousSnapshot = true,
            diffAllowed = true,
            previousLots = previous,
            currentLots = emptyList(),
            soldPerDay = 240.0,
        )
        assertEquals(SoldSource.SNAPSHOT_DIFF, estimate.source)
        assertEquals(4.0, estimate.units!!, 0.001)
        assertTrue(estimate.display().contains("≥2h"))
    }

    @Test
    fun firstCheckUsesTheDailyRateAndSaysSo() {
        val withDaily = resolveSoldEstimate(
            hourlyHistorySold = null,
            hadPreviousSnapshot = false,
            diffAllowed = false,
            previousLots = emptyList(),
            currentLots = emptyList(),
            soldPerDay = 240.0,
        )
        assertEquals(SoldSource.FIRST_CHECK, withDaily.source)
        assertEquals(10.0, withDaily.units!!, 0.001)
        assertTrue(withDaily.display().startsWith("First check"))

        val bare = resolveSoldEstimate(
            hourlyHistorySold = null,
            hadPreviousSnapshot = false,
            diffAllowed = false,
            previousLots = emptyList(),
            currentLots = emptyList(),
            soldPerDay = null,
        )
        assertEquals(SoldSource.FIRST_CHECK, bare.source)
        assertNull(bare.units)
        assertEquals("First check", bare.display())
    }

    @Test
    fun incompleteHistoryFallsBackToTheDailyRate() {
        val estimate = resolveSoldEstimate(
            hourlyHistorySold = null,
            hadPreviousSnapshot = true,
            diffAllowed = false,
            previousLots = emptyList(),
            currentLots = emptyList(),
            soldPerDay = 48.0,
        )
        assertEquals(SoldSource.DAILY_RATE, estimate.source)
        assertEquals(2.0, estimate.units!!, 0.001)
        assertTrue(estimate.display().contains("daily estimate"))
    }

    @Test
    fun snapshotWindowIsAboutOneHour() {
        assertTrue(canDiffSnapshots("2026-12-17T17:02:57Z", "2026-12-17T18:02:57Z"))
        assertTrue(canDiffSnapshots("2026-12-17T17:00:00Z", "2026-12-17T17:30:00Z"))
        assertTrue(canDiffSnapshots("2026-12-17T15:00:00Z", "2026-12-17T18:00:00Z"))
        assertFalse(canDiffSnapshots("2026-12-17T17:40:00Z", "2026-12-17T18:00:00Z"))
        assertFalse(canDiffSnapshots("2026-12-17T12:00:00Z", "2026-12-17T18:00:00Z"))
        assertFalse(canDiffSnapshots("2026-12-17T18:02:57Z", "2026-12-17T18:02:57Z"))
        assertFalse(canDiffSnapshots(null, "2026-12-17T18:02:57Z"))
        assertFalse(canDiffSnapshots("not-a-time", "2026-12-17T18:02:57Z"))
    }

    @Test
    fun estimateNumbersStayReadable() {
        assertEquals("12.5", formatEstimateUnits(12.5))
        assertEquals("10", formatEstimateUnits(10.0))
        assertEquals("2,806", formatEstimateUnits(67334.00147678272 / 24.0))
    }

    @Test
    fun storedLotsRoundTrip() {
        val lots = listOf(
            AuctionLot(20, 12, 1, "MEDIUM"),
            AuctionLot(null, 5, 2, null),
        )
        assertEquals(lots, LotCodec.decode(LotCodec.encode(lots)))
        assertEquals(emptyList<AuctionLot>(), LotCodec.decode("not json"))
        assertEquals(emptyList<AuctionLot>(), LotCodec.decode(null))
    }
}
