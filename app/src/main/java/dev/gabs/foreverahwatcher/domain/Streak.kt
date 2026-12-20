package dev.gabs.foreverahwatcher.domain

/** WorkManager can fire a little early; 50 minutes still counts as the next hour. */
const val HOUR_TICK_MS = 50L * 60L * 1000L

/**
 * If the previous counted check is older than this, the hours in between were
 * not observed, so a new success starts again at 1h instead of adding the gap.
 */
const val STREAK_GAP_RESET_MS = 3L * 60L * 60L * 1000L

data class StreakDecision(
    val hours: Int,
    /** True when this observation is the hourly counter tick (first check, or ≥ [HOUR_TICK_MS]). */
    val hourlyTick: Boolean,
    /**
     * True when the streak itself wants an alert (hourly tick, or a streak that
     * just started again). Explicit "Check now" alerts are decided separately.
     */
    val notify: Boolean,
    val advanceClock: Boolean,
)

/**
 * Consecutive hours at the target.
 *
 * An hourly tick that still meets the target increments the counter (the first
 * one sets it to 1). Any check that misses resets it to 0 immediately. A manual
 * refresh inside the same hour does not increment. A gap longer than
 * [STREAK_GAP_RESET_MS] starts the streak over at 1, because the missed hours
 * were not seen.
 *
 * If the price misses and then meets again before the next hour, the streak
 * starts at 1h right away so the return is visible, and the following hour
 * becomes 2h.
 */
fun evaluateStreak(
    previousHours: Int,
    lastTickAtEpochMs: Long?,
    nowEpochMs: Long,
    meets: Boolean,
): StreakDecision {
    val previous = previousHours.coerceAtLeast(0)
    val elapsed = lastTickAtEpochMs?.let { nowEpochMs - it }
    val hourlyTick = elapsed == null || elapsed >= HOUR_TICK_MS

    if (!meets) {
        return StreakDecision(
            hours = 0,
            hourlyTick = hourlyTick && elapsed != null,
            notify = false,
            advanceClock = hourlyTick && elapsed != null,
        )
    }

    if (!hourlyTick) {
        if (previous == 0) {
            return StreakDecision(
                hours = 1,
                hourlyTick = false,
                notify = true,
                advanceClock = true,
            )
        }
        return StreakDecision(
            hours = previous,
            hourlyTick = false,
            notify = false,
            advanceClock = false,
        )
    }

    val gapTooLarge = elapsed != null && elapsed > STREAK_GAP_RESET_MS
    val hours = if (previous == 0 || gapTooLarge) 1 else previous + 1
    return StreakDecision(
        hours = hours,
        hourlyTick = true,
        notify = true,
        advanceClock = true,
    )
}

/**
 * Hourly ticks always alert while the target is met, including when the same
 * snapshot was already notified. Other alerts (a streak restart, or an explicit
 * Check now) fire once per auction snapshot so pull-to-refresh does not stack
 * duplicates.
 */
fun shouldNotify(
    meets: Boolean,
    hourlyTick: Boolean,
    decisionWantsNotify: Boolean,
    explicitCheck: Boolean,
    snapshotAsOf: String?,
    lastNotifiedSnapshot: String?,
): Boolean {
    if (!meets) return false
    if (hourlyTick) return true
    if (!decisionWantsNotify && !explicitCheck) return false
    if (snapshotAsOf != null && snapshotAsOf == lastNotifiedSnapshot) return false
    return true
}
