package dev.gabs.foreverahwatcher.domain

import java.time.Instant

/**
 * GitHub `manifest.json` can lag Forever AH when the hourly snapshot workflow
 * skips a run. After this age the app asks the live `/v1/houses` feed.
 */
const val MANIFEST_STALE_AFTER_MS = 70L * 60L * 1000L

fun manifestSnapshotIsStale(
    lastSnapshot: String?,
    now: Instant,
    maxAgeMs: Long = MANIFEST_STALE_AFTER_MS,
): Boolean {
    val instant = lastSnapshot?.let(::parseInstant) ?: return true
    return now.toEpochMilli() - instant.toEpochMilli() > maxAgeMs
}

fun snapshotIsNewer(candidate: String?, baseline: String?): Boolean {
    if (candidate.isNullOrBlank()) return false
    if (baseline.isNullOrBlank()) return true
    val candidateInstant = parseInstant(candidate)
    val baselineInstant = parseInstant(baseline)
    if (candidateInstant != null && baselineInstant != null) {
        return candidateInstant.isAfter(baselineInstant)
    }
    return candidate != baseline
}

fun localSnapshotMatches(localSnapshot: String?, currentSnapshot: String?): Boolean {
    return !localSnapshot.isNullOrBlank() &&
        !currentSnapshot.isNullOrBlank() &&
        localSnapshot == currentSnapshot
}
