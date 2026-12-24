package dev.gabs.foreverahwatcher.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.gabs.foreverahwatcher.data.db.WatchEntity
import dev.gabs.foreverahwatcher.domain.FAVOURITES_CATEGORY_ID
import dev.gabs.foreverahwatcher.domain.House
import dev.gabs.foreverahwatcher.domain.MedianWindow
import dev.gabs.foreverahwatcher.domain.WatchCategory
import dev.gabs.foreverahwatcher.domain.formatCopper
import dev.gabs.foreverahwatcher.ui.theme.qualityColor

const val FETCH_STATUS_BAR_TAG = "fetch-status-bar"

/**
 * Pure, non-interactive bottom progress read-out for whatever fetch is currently active.
 * Renders nothing when [status] is null. Never consumes touch input and never dismisses itself.
 *
 * Layout (top to bottom):
 *  1. 1dp hairline divider
 *  2. 2dp determinate [LinearProgressIndicator] (full width)
 *  3. 34dp row: message (ellipsis) + percent
 *
 * Set [includeBottomInset] to true when hosted directly at the screen edge (e.g. above a
 * navigation bar) so the status bar background extends under the system insets.
 */
@Composable
fun FetchStatusBar(
    status: ActiveFetchStatus?,
    modifier: Modifier = Modifier,
    includeBottomInset: Boolean = false,
) {
    if (status == null) return
    val progress = status.percent / 100f
    val animated by animateFloatAsState(
        targetValue = progress,
        label = "fetch-status-bar-progress",
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .then(if (includeBottomInset) Modifier.navigationBarsPadding() else Modifier)
            .testTag(FETCH_STATUS_BAR_TAG)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f) },
    ) {
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
        )
        LinearProgressIndicator(
            progress = { animated },
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Butt,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = status.message,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = "${status.percent}%",
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                textAlign = TextAlign.End,
                modifier = Modifier.widthIn(min = 40.dp),
            )
        }
    }
}

/**
 * Static mock of the real ForeverAhRoot watchlist layout (no ViewModel, no theme wrapping —
 * callers such as the screenshot test supply the theme). Used by previews and Robolectric
 * layout tests to assert the fetch bar never shifts the screen content.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FetchBarPreviewScaffold(state: UiState, status: ActiveFetchStatus?) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(onClick = {}) {
                Icon(Icons.Filled.Add, contentDescription = "Search items")
            }
        },
        bottomBar = {
            Column {
                FetchStatusBar(status)
                MainBottomBar(selected = MainTab.WATCHLIST, onSelect = {})
            }
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("Forever AH Watcher") },
                actions = {
                    IconButton(onClick = {}) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Check now")
                    }
                    IconButton(onClick = {}) {
                        Icon(Icons.Filled.Info, contentDescription = "About")
                    }
                },
            )
            HouseBar(
                house = state.house ?: PreviewHouse,
                loading = false,
                onClick = {},
                snapshot = state.house?.lastSnapshot,
            )
            PreviewCategoryRow(state.categories, state.selectedCategoryId)
            PreviewMedianRow(state.medianWindow)
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.watches.ifEmpty { PreviewWatches }, key = { it.id }) { watch ->
                    PreviewWatchCard(watch)
                }
            }
        }
    }
}

@Composable
private fun PreviewCategoryRow(
    categories: List<WatchCategory>,
    selectedId: Long?,
) {
    val source = categories.ifEmpty { PreviewCategories }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        source.forEach { category ->
            FilterChip(
                selected = category.id == selectedId,
                onClick = {},
                label = { Text(category.name) },
            )
        }
        IconButton(onClick = {}) {
            Icon(Icons.Filled.Add, contentDescription = "Add category")
        }
    }
}

@Composable
private fun PreviewMedianRow(selected: MedianWindow) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "vs median:",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        MedianWindow.entries.forEach { window ->
            FilterChip(
                selected = window == selected,
                onClick = {},
                label = { Text(window.label) },
            )
        }
    }
}

@Composable
private fun PreviewWatchCard(watch: WatchEntity) {
    Card(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = watch.name,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                color = qualityColor(watch.quality),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = watch.lastLowestCopper?.let { formatCopper(it) } ?: "—",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

private val PreviewHouse = House(
    houseKey = 1,
    region = "EU",
    rulesetId = 1,
    houseId = 1,
    name = "Area 52",
    lastSnapshot = null,
    houseType = "alliance",
)

private val PreviewCategories = listOf(
    WatchCategory(FAVOURITES_CATEGORY_ID, "Favourites", true, 0),
    WatchCategory(2L, "Flips", false, 1),
    WatchCategory(3L, "Movers", false, 2),
)

private val PreviewWatches = listOf(
    WatchEntity(
        id = 1,
        itemId = 101,
        name = "Linen Cloth",
        quality = "COMMON",
        houseKey = 1,
        targetCopper = 25_00,
        mode = "BUY",
        enabled = true,
        lastLowestCopper = 18_40,
    ),
    WatchEntity(
        id = 2,
        itemId = 102,
        name = "Small Brilliant Chromatic Shard",
        quality = "UNCOMMON",
        houseKey = 1,
        targetCopper = 400_00,
        mode = "BUY",
        enabled = true,
        lastLowestCopper = 260_50,
    ),
)
