package dev.gabs.foreverahwatcher.data

import dev.gabs.foreverahwatcher.data.api.SnapshotApi
import dev.gabs.foreverahwatcher.data.prefs.SettingsStore
import dev.gabs.foreverahwatcher.domain.House
import kotlinx.coroutines.CancellationException

sealed class SnapshotHydrateResult {
    data class Applied(
        val houses: List<House>,
        val housesRaw: String,
        val houseKey: Int,
        val lastSnapshot: String,
        val fetchedAtEpochMs: Long,
    ) : SnapshotHydrateResult()

    data class AlreadyCurrent(
        val houseKey: Int,
        val lastSnapshot: String,
        val fetchedAtEpochMs: Long,
    ) : SnapshotHydrateResult()

    data object Unavailable : SnapshotHydrateResult()
}

class SnapshotHydrator(
    private val api: SnapshotApi,
    private val store: LocalMarketStore,
    private val settings: SettingsStore,
    private val professions: () -> List<dev.gabs.foreverahwatcher.domain.Profession>,
) {
    suspend fun hydrate(
        houseKey: Int,
        onDownload: () -> Unit = {},
    ): SnapshotHydrateResult {
        return try {
            val manifest = api.fetchManifest()
            val entry = manifest.houses[houseKey] ?: return SnapshotHydrateResult.Unavailable
            val sync = store.catalogSync(houseKey)
            val housesCached = !settings.cachedHousesJson().isNullOrBlank()
            if (
                sync != null &&
                sync.complete &&
                !sync.snapshot.isNullOrBlank() &&
                sync.snapshot == entry.lastSnapshot &&
                housesCached
            ) {
                return SnapshotHydrateResult.AlreadyCurrent(
                    houseKey = houseKey,
                    lastSnapshot = entry.lastSnapshot,
                    fetchedAtEpochMs = sync.fetchedAtEpochMs,
                )
            }
            onDownload()
            val snapshot = api.fetchSnapshot(entry.file)
            if (snapshot.houseKey != houseKey) return SnapshotHydrateResult.Unavailable
            if (snapshot.lastSnapshot != entry.lastSnapshot) {
                // Manifest and file raced an hourly publish. Import the file we actually downloaded.
            }
            store.importHouseSnapshot(snapshot, professions())
            settings.setCachedHousesJson(snapshot.housesRaw)
            val imported = store.catalogSync(houseKey)
            SnapshotHydrateResult.Applied(
                houses = snapshot.houses,
                housesRaw = snapshot.housesRaw,
                houseKey = houseKey,
                lastSnapshot = snapshot.lastSnapshot,
                fetchedAtEpochMs = imported?.fetchedAtEpochMs ?: System.currentTimeMillis(),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            SnapshotHydrateResult.Unavailable
        }
    }
}
