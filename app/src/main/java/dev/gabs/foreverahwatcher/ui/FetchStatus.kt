package dev.gabs.foreverahwatcher.ui

data class ActiveFetchStatus(
    val key: String,
    val message: String,
    val percent: Int,
)

class FetchPercentTracker {
    private var key: String? = null
    private var maxPercent: Int = 0

    fun track(status: ActiveFetchStatus?): ActiveFetchStatus? {
        if (status == null) {
            key = null
            maxPercent = 0
            return null
        }
        val percent = status.percent.coerceIn(0, 100)
        if (key != status.key) {
            key = status.key
            maxPercent = percent
            return status.copy(percent = percent)
        }
        if (percent > maxPercent) {
            maxPercent = percent
        }
        return status.copy(percent = maxPercent)
    }
}

fun activeFetchStatus(state: UiState): ActiveFetchStatus? {
    val status = when {
        state.catalogProgress.running && state.catalogProgress.phase == "snapshot" -> {
            val percent = when {
                state.snapshotImporting -> 90
                state.snapshotTotalBytes > 0 ->
                    (state.snapshotDownloadedBytes * 85 / state.snapshotTotalBytes).toInt()
                else -> 0
            }
            ActiveFetchStatus(
                key = "snapshot",
                message = "Loading market snapshot",
                percent = percent,
            )
        }

        state.catalogProgress.running -> {
            val p = state.catalogProgress
            ActiveFetchStatus(
                key = "catalog",
                message = "Updating item catalog",
                percent = if (p.totalItems > 0) p.itemsCached * 100 / p.totalItems else (p.percent ?: 0),
            )
        }

        state.checking -> ActiveFetchStatus(
            key = "watchlist",
            message = "Refreshing watchlist",
            percent = if (state.watchCheckTotal > 0) state.watchCheckDone * 100 / state.watchCheckTotal else 0,
        )

        state.professionsLoading -> ActiveFetchStatus(
            key = "professions",
            message = "Updating profession prices",
            percent = if (state.professionsTotal > 0) state.professionsDone * 100 / state.professionsTotal else 0,
        )

        state.professionChartsLoading -> ActiveFetchStatus(
            key = "professionCharts",
            message = "Loading profession charts",
            percent = if (state.professionChartsTotal > 0)
                state.professionChartsDone * 100 / state.professionChartsTotal else 0,
        )

        isDetailActive(state) -> {
            val detail = state.detail!!
            val pending = listOf(
                detail.latestLoading,
                detail.historyLoading,
                detail.insightsLoading,
            ).count { it }
            ActiveFetchStatus(
                key = "detail:${detail.itemId}:${detail.houseKey}",
                message = "Loading item data",
                percent = detail.detailLoadsFinished * 100 / (detail.detailLoadsFinished + pending),
            )
        }

        state.updateDownloading -> ActiveFetchStatus(
            key = "update",
            message = "Downloading update",
            percent = state.updateProgress ?: 0,
        )

        else -> null
    }
    return status?.copy(percent = status.percent.coerceIn(0, 100))
}

private fun isDetailActive(state: UiState): Boolean {
    val detail = state.detail ?: return false
    return detail.latestLoading || detail.historyLoading || detail.insightsLoading
}
