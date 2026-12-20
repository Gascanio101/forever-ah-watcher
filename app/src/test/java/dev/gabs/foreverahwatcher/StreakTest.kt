package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.domain.HOUR_TICK_MS
import dev.gabs.foreverahwatcher.domain.STREAK_GAP_RESET_MS
import dev.gabs.foreverahwatcher.domain.evaluateStreak
import dev.gabs.foreverahwatcher.domain.shouldNotify
import dev.gabs.foreverahwatcher.domain.streakPhrase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreakTest {
    private val t0 = 1_700_000_000_000L

    @Test
    fun firstHitStartsAtOneHourAndAlerts() {
        val decision = evaluateStreak(0, null, t0, meets = true)
        assertEquals(1, decision.hours)
        assertTrue(decision.hourlyTick)
        assertTrue(decision.notify)
        assertTrue(decision.advanceClock)
        assertEquals("At target: 1h", streakPhrase(decision.hours))
    }

    @Test
    fun firstMissDoesNotStartTheClock() {
        val decision = evaluateStreak(0, null, t0, meets = false)
        assertEquals(0, decision.hours)
        assertFalse(decision.notify)
        assertFalse(decision.advanceClock)
    }

    @Test
    fun refreshInsideTheHourDoesNotIncrementOrAlert() {
        val decision = evaluateStreak(3, t0, t0 + HOUR_TICK_MS - 1, meets = true)
        assertEquals(3, decision.hours)
        assertFalse(decision.hourlyTick)
        assertFalse(decision.notify)
        assertFalse(decision.advanceClock)
    }

    @Test
    fun nextHourIncrementsAndAlertsAgain() {
        val decision = evaluateStreak(3, t0, t0 + HOUR_TICK_MS, meets = true)
        assertEquals(4, decision.hours)
        assertTrue(decision.hourlyTick)
        assertTrue(decision.notify)
        assertTrue(decision.advanceClock)
        assertEquals("At target: 4h", streakPhrase(decision.hours))
    }

    @Test
    fun missResetsImmediately() {
        val soon = evaluateStreak(3, t0, t0 + 10 * 60_000, meets = false)
        assertEquals(0, soon.hours)
        assertFalse(soon.notify)
        assertFalse(soon.advanceClock)

        val hourly = evaluateStreak(3, t0, t0 + HOUR_TICK_MS, meets = false)
        assertEquals(0, hourly.hours)
        assertTrue(hourly.hourlyTick)
        assertTrue(hourly.advanceClock)
    }

    @Test
    fun comingBackBeforeTheNextHourStartsANewStreak() {
        val decision = evaluateStreak(0, t0, t0 + 20 * 60_000, meets = true)
        assertEquals(1, decision.hours)
        assertFalse(decision.hourlyTick)
        assertTrue(decision.notify)
        assertTrue(decision.advanceClock)
    }

    @Test
    fun aLongGapDoesNotInventTheMissedHours() {
        val decision = evaluateStreak(5, t0, t0 + STREAK_GAP_RESET_MS + 1, meets = true)
        assertEquals(1, decision.hours)
        assertTrue(decision.hourlyTick)
        assertTrue(decision.notify)
    }

    @Test
    fun hourlyAlertsAreNotSuppressedForTheSameSnapshot() {
        assertTrue(
            shouldNotify(
                meets = true,
                hourlyTick = true,
                decisionWantsNotify = true,
                explicitCheck = false,
                snapshotAsOf = "2026-12-17T18:02:57Z",
                lastNotifiedSnapshot = "2026-12-17T18:02:57Z",
            ),
        )
    }

    @Test
    fun explicitRefreshDoesNotRepeatTheSameSnapshot() {
        assertFalse(
            shouldNotify(
                meets = true,
                hourlyTick = false,
                decisionWantsNotify = false,
                explicitCheck = true,
                snapshotAsOf = "2026-12-17T18:02:57Z",
                lastNotifiedSnapshot = "2026-12-17T18:02:57Z",
            ),
        )
        assertTrue(
            shouldNotify(
                meets = true,
                hourlyTick = false,
                decisionWantsNotify = false,
                explicitCheck = true,
                snapshotAsOf = "2026-12-17T19:02:57Z",
                lastNotifiedSnapshot = "2026-12-17T18:02:57Z",
            ),
        )
    }

    @Test
    fun aMissNeverNotifies() {
        assertFalse(
            shouldNotify(
                meets = false,
                hourlyTick = true,
                decisionWantsNotify = true,
                explicitCheck = true,
                snapshotAsOf = "2026-12-17T19:02:57Z",
                lastNotifiedSnapshot = null,
            ),
        )
    }
}
