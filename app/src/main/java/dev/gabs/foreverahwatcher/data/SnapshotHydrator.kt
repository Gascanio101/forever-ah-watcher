package dev.gabs.foreverahwatcher.data

import dev.gabs.foreverahwatcher.data.api.ForeverAhApi
import dev.gabs.foreverahwatcher.data.api.SnapshotApi
import dev.gabs.foreverahwatcher.data.prefs.SettingsStore
import dev.gabs.foreverahwatcher.domain.House
import dev.gabs.foreverahwatcher.domain.localSnapshotMatches
import dev.gabs.foreverahwatcher.domain.manifestSnapshotIsStale
import java.time.Instant
import kotlinx.coroutines.CancellationException

sealed class SnapshotHydrateResult {
    data class Applied(
        val houses: List<House>,
        val housesRaw: String,
        val houseKey: Int,
        val lastSnapshot: String,
        val fetchedAtEpochMs: Long,
        val isStale: Boolean = false,
        val liveSnapshot: String? = null,
    ) : SnapshotHydrateResult()

    data class AlreadyCurrent(
        val houseKey: Int,
        val lastSnapshot: String,
        val fetchedAtEpochMs: Long,
    ) : SnapshotHydrateResult()

    data class LiveApi(
        val houses: List<House>,
        val housesRaw: String,
        val houseKey: Int,
        val lastSnapshot: String?,
    ) : SnapshotHydrateResult()

    data object Unavailable : SnapshotHydrateResult()
}

class SnapshotHydrator(
    private val api: SnapshotApi,
    private val store: LocalMarketStore,
    private val settings: SettingsStore,
    private val professions: () -> List<dev.gabs.foreverahwatcher.domain.Profession>,
    private val liveApi: ForeverAhApi,
    private val clock: () -> Instant = Instant::now,
) {
    suspend fun hydrate(
        houseKey: Int,
        onDownload: () -> Unit = {},
        onBytes: (downloaded: Long, total: Long) -> Unit = { _, _ -> },
        onImportStart: () -> Unit = {},
    ): SnapshotHydrateResult {
        return try {
            hydrateInternal(houseKey, onDownload, onBytes, onImportStart)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            SnapshotHydrateResult.Unavailable
        }
    }

    private suspend fun hydrateInternal(
        houseKey: Int,
        onDownload: () -> Unit,
        onBytes: (downloaded: Long, total: Long) -> Unit = { _, _ -> },
        onImportStart: () -> Unit = {},
    ): SnapshotHydrateResult {
        val now = clock()
        val manifest = try {
            api.fetchManifest()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        val entry = manifest?.houses?.get(houseKey)
        val manifestStale = entry != null && manifestSnapshotIsStale(entry.lastSnapshot, now)
        val sync = store.catalogSync(houseKey)
        val housesCached = !settings.cachedHousesJson().isNullOrBlank()
        val localComplete = sync != null &&
            sync.complete &&
            !sync.snapshot.isNullOrBlank() &&
            housesCached

        if (entry != null && !manifestStale) {
            if (localComplete && localSnapshotMatches(sync?.snapshot, entry.lastSnapshot)) {
                return SnapshotHydrateResult.AlreadyCurrent(
                    houseKey = houseKey,
                    lastSnapshot = entry.lastSnapshot,
                    fetchedAtEpochMs = sync!!.fetchedAtEpochMs,
                )
            }
            return downloadAndImport(
                houseKey = houseKey,
                entry = entry,
                onDownload = onDownload,
                onBytes = onBytes,
                onImportStart = onImportStart,
            )
        }

        val live = try {
            liveApi.fetchHouses()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (entry != null && !localSnapshotMatches(sync?.snapshot, entry.lastSnapshot)) {
                return downloadAndImport(
                    houseKey = houseKey,
                    entry = entry,
                    onDownload = onDownload,
                    isStale = true,
                    onBytes = onBytes,
                    onImportStart = onImportStart,
                )
            }
            return SnapshotHydrateResult.Unavailable
        }
        settings.setCachedHousesJson(live.raw)
        val liveSnapshot = live.houses.firstOrNull { it.houseKey == houseKey }?.lastSnapshot
        if (localComplete && localSnapshotMatches(sync?.snapshot, liveSnapshot)) {
            return SnapshotHydrateResult.AlreadyCurrent(
                houseKey = houseKey,
                lastSnapshot = liveSnapshot!!,
                fetchedAtEpochMs = sync!!.fetchedAtEpochMs,
            )
        }
        // Hybrid stale hydration: the manifest is behind, but the published snapshot file
        // is a known-good full catalog. Import it now (7,500+ items + 84 histories in <1s)
        // rather than stalling on a slow live 84-chart sync.
        if (
            manifestStale &&
            entry != null &&
            (!localComplete || !localSnapshotMatches(sync?.snapshot, entry.lastSnapshot))
        ) {
            return downloadAndImport(
                houseKey = houseKey,
                entry = entry,
                onDownload = onDownload,
                isStale = true,
                liveSnapshot = liveSnapshot,
                onBytes = onBytes,
                onImportStart = onImportStart,
            )
        }
        if (
            entry != null &&
            !liveSnapshot.isNullOrBlank() &&
            entry.lastSnapshot == liveSnapshot &&
            !localSnapshotMatches(sync?.snapshot, liveSnapshot)
        ) {
            return downloadAndImport(
                houseKey = houseKey,
                entry = entry,
                onDownload = onDownload,
                onBytes = onBytes,
                onImportStart = onImportStart,
            )
        }
        return SnapshotHydrateResult.LiveApi(
            houses = live.houses,
            housesRaw = live.raw,
            houseKey = houseKey,
            lastSnapshot = liveSnapshot,
        )
    }

    private suspend fun downloadAndImport(
        houseKey: Int,
        entry: SnapshotHouseEntry,
        onDownload: () -> Unit,
        isStale: Boolean = false,
        liveSnapshot: String? = null,
        onBytes: (downloaded: Long, total: Long) -> Unit = { _, _ -> },
        onImportStart: () -> Unit = {},
    ): SnapshotHydrateResult {
        onDownload()
        val snapshot = api.fetchSnapshot(entry.file, onBytes)
        if (snapshot.houseKey != houseKey) return SnapshotHydrateResult.Unavailable
        if (snapshot.lastSnapshot != entry.lastSnapshot) {
            // Manifest and file raced an hourly publish. Import the file we actually downloaded.
        }
        onImportStart()
        store.importHouseSnapshot(snapshot, professions())
        settings.setCachedHousesJson(snapshot.housesRaw)
        val imported = store.catalogSync(houseKey)
        return SnapshotHydrateResult.Applied(
            houses = snapshot.houses,
            housesRaw = snapshot.housesRaw,
            houseKey = houseKey,
            lastSnapshot = snapshot.lastSnapshot,
            fetchedAtEpochMs = imported?.fetchedAtEpochMs ?: System.currentTimeMillis(),
            isStale = isStale,
            liveSnapshot = liveSnapshot,
        )
    }
}
