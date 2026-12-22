package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.domain.MANIFEST_STALE_AFTER_MS
import dev.gabs.foreverahwatcher.domain.localSnapshotMatches
import dev.gabs.foreverahwatcher.domain.manifestSnapshotIsStale
import dev.gabs.foreverahwatcher.domain.manualRefreshAllowed
import dev.gabs.foreverahwatcher.domain.snapshotIsNewer
import java.time.Instant
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SnapshotFreshnessTest {
    private val now = Instant.parse("2026-12-22T14:12:00Z")

    @Test
    fun manifestOlderThanSeventyMinutesIsStale() {
        assertTrue(manifestSnapshotIsStale("2026-12-22T10:02:31Z", now))
        assertTrue(manifestSnapshotIsStale(null, now))
        assertTrue(manifestSnapshotIsStale("not-a-timestamp", now))
        assertFalse(manifestSnapshotIsStale("2026-12-22T13:10:00Z", now))
        assertFalse(
            manifestSnapshotIsStale(
                now.minusMillis(MANIFEST_STALE_AFTER_MS).toString(),
                now,
            ),
        )
        assertTrue(
            manifestSnapshotIsStale(
                now.minusMillis(MANIFEST_STALE_AFTER_MS + 1_000L).toString(),
                now,
            ),
        )
    }

    @Test
    fun liveSnapshotNewerThanLocalCacheAllowsRefresh() {
        val local = "2026-12-22T10:02:31Z"
        val live = "2026-12-22T14:02:34Z"
        assertTrue(snapshotIsNewer(live, local))
        assertFalse(localSnapshotMatches(local, live))
        assertTrue(
            manualRefreshAllowed(
                fetchedAtEpochMs = now.toEpochMilli() - 5 * 60_000L,
                nowEpochMs = now.toEpochMilli(),
                cachedSnapshot = local,
                currentSnapshot = live,
            ),
        )
    }

    @Test
    fun matchingLiveSnapshotKeepsTheHourlyCooldown() {
        val live = "2026-12-22T14:02:34Z"
        assertTrue(localSnapshotMatches(live, live))
        assertFalse(snapshotIsNewer(live, live))
        assertFalse(
            manualRefreshAllowed(
                fetchedAtEpochMs = now.toEpochMilli() - 12 * 60_000L,
                nowEpochMs = now.toEpochMilli(),
                cachedSnapshot = live,
                currentSnapshot = live,
            ),
        )
    }
}
