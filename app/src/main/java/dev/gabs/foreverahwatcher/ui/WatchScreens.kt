package dev.gabs.foreverahwatcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import dev.gabs.foreverahwatcher.data.db.WatchEntity
import dev.gabs.foreverahwatcher.domain.House
import dev.gabs.foreverahwatcher.domain.ItemSummary
import dev.gabs.foreverahwatcher.domain.MedianWindow
import dev.gabs.foreverahwatcher.domain.PriceBand
import dev.gabs.foreverahwatcher.domain.TriggerMode
import dev.gabs.foreverahwatcher.domain.WatchCategory
import dev.gabs.foreverahwatcher.domain.classifyPriceBand
import dev.gabs.foreverahwatcher.domain.formatCopper
import dev.gabs.foreverahwatcher.domain.formatSignedPercent
import dev.gabs.foreverahwatcher.domain.formatUnits
import dev.gabs.foreverahwatcher.domain.houseLabel
import dev.gabs.foreverahwatcher.domain.houseSlug
import dev.gabs.foreverahwatcher.domain.housesForPicker
import dev.gabs.foreverahwatcher.domain.medianFor
import dev.gabs.foreverahwatcher.domain.percentDelta
import dev.gabs.foreverahwatcher.domain.priceTrend
import dev.gabs.foreverahwatcher.domain.toCopper
import androidx.compose.ui.graphics.Color
import dev.gabs.foreverahwatcher.ui.theme.qualityColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForeverAhRoot(
    viewModel: WatchlistViewModel,
    onAllowNotifications: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    LaunchedEffect(state.message?.id) {
        val message = state.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message.text)
        viewModel.consumeMessage()
    }
    LaunchedEffect(Unit) {
        viewModel.toasts.collect { text ->
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        }
    }
    BackHandler(
        enabled = state.detail != null || state.showSearch || state.editing != null || state.showHouses ||
            state.showAbout || state.categoryEditor != null || state.confirmDeleteCategory != null ||
            state.focusedBracketId != null,
    ) {
        when {
            state.confirmDelete -> viewModel.dismissDelete()
            state.editing != null -> viewModel.dismissEditor()
            state.confirmDeleteCategory != null -> viewModel.dismissDeleteCategory()
            state.categoryEditor != null -> viewModel.dismissCategoryEditor()
            state.showAbout -> viewModel.dismissAbout()
            state.showHouses -> viewModel.dismissHouses()
            state.detail != null -> viewModel.closeDetail()
            state.showSearch -> viewModel.closeSearch()
            state.focusedBracketId != null -> viewModel.closeFocusedBracket()
        }
    }
    val onMainScreen = state.detail == null && !state.showSearch
    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (onMainScreen) {
                NavigationBar {
                    NavigationBarItem(
                        selected = state.mainTab == MainTab.WATCHLIST,
                        onClick = { viewModel.selectMainTab(MainTab.WATCHLIST) },
                        icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Watchlist") },
                        label = { Text("Watchlist") },
                    )
                    NavigationBarItem(
                        selected = state.mainTab == MainTab.PROFESSIONS,
                        onClick = { viewModel.selectMainTab(MainTab.PROFESSIONS) },
                        icon = { Icon(Icons.Filled.Build, contentDescription = "Professions") },
                        label = { Text("Professions") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color(0xFFE0B15A),
                            selectedTextColor = Color(0xFFE0B15A),
                            indicatorColor = Color(0xFF4A3818),
                        ),
                    )
                }
            }
        },
        floatingActionButton = {
            if (onMainScreen && state.mainTab == MainTab.WATCHLIST) {
                FloatingActionButton(onClick = viewModel::openSearch) {
                    Icon(Icons.Filled.Add, contentDescription = "Search items")
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (onMainScreen) {
                UpdateBanner(
                    state = state,
                    onUpdate = viewModel::startUpdate,
                    onDismiss = viewModel::dismissUpdateBanner,
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (state.detail != null) {
                    ItemDetailScreen(state, viewModel)
                } else if (state.showSearch) {
                    SearchScreen(state, viewModel)
                } else if (state.mainTab == MainTab.PROFESSIONS) {
                    ProfessionsScreen(state, viewModel)
                } else {
                    WatchlistScreen(
                        state = state,
                        viewModel = viewModel,
                        onAllowNotifications = onAllowNotifications,
                        onOpenNotificationSettings = onOpenNotificationSettings,
                    )
                }
            }
        }
    }
        if (state.showHouses) {
        HouseSheet(
            houses = state.houses,
            selectedKey = state.house?.houseKey,
            loading = state.loadingHouses,
            error = state.houseError,
            onSelect = viewModel::selectHouse,
            onDismiss = viewModel::dismissHouses,
            onRetry = viewModel::refreshHouses,
        )
    }
    val editing = state.editing
    if (editing != null) {
        EditSheet(
            draft = editing,
            categories = state.categories,
            onDraft = viewModel::updateDraft,
            onDismiss = viewModel::dismissEditor,
            onSave = viewModel::saveDraft,
            onDelete = viewModel::requestDelete,
        )
    }
    val categoryEditor = state.categoryEditor
    if (categoryEditor != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissCategoryEditor,
            title = { Text(if (categoryEditor.id == null) "New category" else "Rename category") },
            text = {
                OutlinedTextField(
                    value = categoryEditor.name,
                    onValueChange = viewModel::updateCategoryName,
                    label = { Text("Name") },
                    singleLine = true,
                )
            },
            confirmButton = { TextButton(onClick = viewModel::saveCategory) { Text("Save") } },
            dismissButton = { TextButton(onClick = viewModel::dismissCategoryEditor) { Text("Cancel") } },
        )
    }
    val deletingCategory = state.confirmDeleteCategory
    if (deletingCategory != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissDeleteCategory,
            title = { Text("Delete ${deletingCategory.name}?") },
            text = { Text("Items in this category move back to Favourites.") },
            confirmButton = { TextButton(onClick = viewModel::deleteCategory) { Text("Delete") } },
            dismissButton = { TextButton(onClick = viewModel::dismissDeleteCategory) { Text("Keep") } },
        )
    }
    if (state.showAbout) {
        AboutDialog(
            state = state,
            onCheckUpdates = { viewModel.checkForUpdates(manual = true) },
            onUpdate = viewModel::startUpdate,
            onDismiss = viewModel::dismissAbout,
        )
    }
    CatalogSyncDialog(
        progress = state.catalogProgress,
        onHide = viewModel::hideCatalogProgress,
    )
    if (state.confirmDelete && editing != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissDelete,
            title = { Text("Remove ${editing.name}?") },
            text = { Text("It will leave the watchlist and stop alerting.") },
            confirmButton = {
                TextButton(onClick = viewModel::deleteEditing) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDelete) { Text("Keep") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WatchlistScreen(
    state: UiState,
    viewModel: WatchlistViewModel,
    onAllowNotifications: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
) {
    val house = state.house
    val houseWatches = if (house == null) emptyList() else state.watches.filter { it.houseKey == house.houseKey }
    val visible = houseWatches.filter { it.categoryId == state.selectedCategoryId }
    val otherHouses = if (house == null) 0 else state.watches.count { it.houseKey != house.houseKey }
    var expandedId by remember { mutableStateOf<Long?>(null) }
    var managing by remember { mutableStateOf<WatchCategory?>(null) }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Forever AH Watcher") },
            actions = {
                IconButton(onClick = viewModel::checkNow, enabled = !state.checking) {
                    if (state.checking) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.Refresh, contentDescription = "Check now")
                    }
                }
                IconButton(onClick = viewModel::openAbout) {
                    Icon(Icons.Filled.Info, contentDescription = "About")
                }
            },
        )
        HouseBar(
            house = house,
            loading = state.loadingHouses,
            onClick = viewModel::openHouses,
            snapshot = house?.lastSnapshot,
        )
        if (!state.houseError.isNullOrBlank()) {
            HouseErrorBanner(state.houseError, onRetry = viewModel::refreshHouses)
        }
        if (!state.notificationsEnabled) {
            NotificationBanner(onAllowNotifications, onOpenNotificationSettings)
        }
        CategoryBar(
            categories = state.categories,
            selectedId = state.selectedCategoryId,
            onSelect = {
                expandedId = null
                viewModel.selectCategory(it)
            },
            onAdd = viewModel::beginCreateCategory,
            onManage = { managing = it },
        )
        MedianBar(
            selected = state.medianWindow,
            onSelect = viewModel::selectMedianWindow,
        )
        PullToRefreshBox(
            isRefreshing = state.checking,
            onRefresh = viewModel::checkNow,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (otherHouses > 0) {
                    item {
                        Text(
                            "$otherHouses ${if (otherHouses == 1) "watch is" else "watches are"} on other houses.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (visible.isEmpty()) {
                    item {
                        EmptyWatchlist(
                            loading = state.loadingHouses && house == null,
                            categoryName = state.categories.firstOrNull { it.id == state.selectedCategoryId }?.name,
                            houseHasWatches = houseWatches.isNotEmpty(),
                        )
                    }
                } else {
                    items(visible, key = { it.id }) { watch ->
                        WatchCard(
                            watch = watch,
                            medianWindow = state.medianWindow,
                            checking = state.checking,
                            categories = state.categories,
                            iconUrl = viewModel.iconUrl(watch.itemId),
                            expanded = expandedId == watch.id,
                            onToggleExpand = { expandedId = if (expandedId == watch.id) null else watch.id },
                            onOpen = { viewModel.openWatchDetail(watch) },
                            onMove = { viewModel.moveWatch(watch, it) },
                            onRetry = viewModel::checkNow,
                        )
                    }
                }
                item { FooterCredit() }
            }
        }
    }
    val manage = managing
    if (manage != null) {
        AlertDialog(
            onDismissRequest = { managing = null },
            title = { Text(manage.name) },
            text = { Text(if (manage.builtIn) "Favourites is the default list and stays available." else "Rename this category or delete it. Items move back to Favourites.") },
            confirmButton = {
                if (!manage.builtIn) {
                    TextButton(onClick = {
                        managing = null
                        viewModel.beginRenameCategory(manage)
                    }) { Text("Rename") }
                } else {
                    TextButton(onClick = { managing = null }) { Text("Close") }
                }
            },
            dismissButton = {
                if (!manage.builtIn) {
                    TextButton(onClick = {
                        managing = null
                        viewModel.requestDeleteCategory(manage)
                    }) { Text("Delete") }
                }
            },
        )
    }
}

@Composable
internal fun HouseBar(house: House?, loading: Boolean, onClick: () -> Unit, snapshot: String? = null) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    house?.let(::houseLabel) ?: if (loading) "Loading auction houses…" else "Choose an auction house",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (house != null) {
                    Text(
                        "${houseSlug(house)} · key ${house.houseKey}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!snapshot.isNullOrBlank()) {
                        Text(
                            formatDataTime(snapshot, null),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Change auction house")
        }
    }
}

@Composable
internal fun HouseErrorBanner(message: String, onRetry: () -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.errorContainer) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(message, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onRetry) { Text("Try again") }
        }
    }
}

@Composable
private fun NotificationBanner(onAllow: () -> Unit, onSettings: () -> Unit) {
    Card(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Allow notifications for hourly alerts", style = MaterialTheme.typography.titleMedium)
            Text(
                "Checks still run without permission. Android 13 and later asks before the app can post price alerts.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onAllow) { Text("Allow") }
                OutlinedButton(onClick = onSettings) { Text("Settings") }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CategoryBar(
    categories: List<WatchCategory>,
    selectedId: Long,
    onSelect: (Long) -> Unit,
    onAdd: () -> Unit,
    onManage: (WatchCategory) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        categories.forEach { category ->
            FilterChip(
                selected = category.id == selectedId,
                onClick = { onSelect(category.id) },
                label = { Text(category.name) },
                modifier = Modifier.combinedClickable(
                    onClick = { onSelect(category.id) },
                    onLongClick = { onManage(category) },
                ),
            )
        }
        IconButton(onClick = onAdd) {
            Icon(Icons.Filled.Add, contentDescription = "Add category")
        }
    }
}

@Composable
private fun EmptyWatchlist(loading: Boolean, categoryName: String?, houseHasWatches: Boolean) {
    Column(Modifier.padding(vertical = 32.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (loading) {
            CircularProgressIndicator()
            Spacer(Modifier.height(12.dp))
        }
        Text(
            if (houseHasWatches) "No items in ${categoryName ?: "this category"}" else "No watched items yet",
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            if (houseHasWatches) {
                "Move an item here from its card, or add a new watch while this category is selected."
            } else {
                "Search by name or item id, then set a buy or sell target. Enabled items are checked about once an hour."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MedianBar(selected: MedianWindow, onSelect: (MedianWindow) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("vs median:", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            MedianWindow.entries.forEach { window ->
                FilterChip(
                    selected = selected == window,
                    onClick = { onSelect(window) },
                    label = { Text(window.label) },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            ColorKeyDot(PriceBand.OPPORTUNITY, "≤−40%")
            ColorKeyDot(PriceBand.CHEAP, "Cheap")
            ColorKeyDot(PriceBand.FAIR, "Fair")
            ColorKeyDot(PriceBand.HIGH, "High")
        }
    }
}

@Composable
internal fun ColorKeyDot(band: PriceBand, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(priceBandColor(band)))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun WatchCard(
    watch: WatchEntity,
    medianWindow: MedianWindow,
    checking: Boolean,
    categories: List<WatchCategory>,
    iconUrl: String,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onOpen: () -> Unit,
    onMove: (Long) -> Unit,
    onRetry: () -> Unit,
) {
    val median = medianFor(medianWindow, watch.median24Copper, watch.median7dCopper, watch.median30dCopper)
    val delta = percentDelta(watch.lastLowestCopper, median)
    val band = classifyPriceBand(watch.lastLowestCopper, median, watch.opportunityThresholdPct)
    val loading = watch.lastCheckedAtEpochMs == null && watch.lastLowestCopper == null
    Card(Modifier.fillMaxWidth().animateContentSize().clickable(onClick = onToggleExpand)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ItemIcon(iconUrl, watch.quality, watch.name)
                Spacer(Modifier.width(12.dp))
                Text(
                    watch.name,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = qualityColor(watch.quality),
                )
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        cardPriceLine(watch, delta, loading, checking),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = if (band == PriceBand.UNKNOWN) MaterialTheme.colorScheme.onSurface else priceBandColor(band),
                    )
                    Text(
                        if (loading) "Loading…" else formatSnapshotClock(watch.dataAsOf, watch.lastCheckedAtEpochMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!watch.lastError.isNullOrBlank() && watch.lastLowestCopper == null) {
                Text(watch.lastError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = onRetry) { Text("Try again") }
            }
            if (expanded) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MetricColumn("Sold (24h)", watch.sold24?.let(::formatUnits) ?: if (loading || checking) "…" else "—")
                    MetricColumn(
                        "Listings",
                        watch.listedUnits?.let(::formatUnits) ?: if (loading || checking) "…" else "—",
                        watch.listingCount?.let { "${formatUnits(it)} listings" },
                    )
                    val trend = priceTrend(watch.lastLowestCopper, watch.price24hAgoCopper)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Trend (24h)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (trend == null) {
                            Text(if (loading || checking) "…" else "—", style = MaterialTheme.typography.bodyMedium)
                        } else {
                            TrendArrow(trend)
                        }
                    }
                }
                if (categories.size > 1) {
                    Text("Move to", style = MaterialTheme.typography.labelLarge)
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        categories.forEach { category ->
                            FilterChip(
                                selected = watch.categoryId == category.id,
                                onClick = { onMove(category.id) },
                                label = { Text(category.name) },
                            )
                        }
                    }
                }
                Button(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
                    Text("Open details")
                }
            }
        }
    }
}

@Composable
private fun MetricColumn(label: String, value: String, detail: String? = null) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        if (!detail.isNullOrBlank()) {
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun cardPriceLine(watch: WatchEntity, delta: Double?, loading: Boolean, checking: Boolean): String {
    if (loading) return if (checking) "Loading…" else "—"
    val price = watch.lastLowestCopper ?: return if (!watch.lastError.isNullOrBlank()) "Unavailable" else "Not listed"
    val pct = formatSignedPercent(delta)
    return if (pct.isBlank()) formatCopper(price) else "${formatCopper(price)} $pct"
}

fun priceBandColor(band: PriceBand): Color {
    return when (band) {
        PriceBand.OPPORTUNITY -> Color(0xFFC084FC)
        PriceBand.CHEAP -> Color(0xFF4ADE80)
        PriceBand.FAIR -> Color(0xFFFACC15)
        PriceBand.HIGH -> Color(0xFFF87171)
        PriceBand.UNKNOWN -> Color(0xFFD0C4B4)
    }
}

@Composable
private fun ItemIcon(url: String, quality: String?, name: String) {
    ItemThumb(url = url, quality = quality, contentDescription = name, size = 48.dp)
}

@Composable
private fun FooterCredit() {
    Text(
        "Prices from Forever AH. Trading flow from auctionhouse.tk.gg. Both use Blizzard's Battle.net API. Requests are spaced to about one per second.",
        modifier = Modifier.padding(top = 12.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchScreen(state: UiState, viewModel: WatchlistViewModel) {
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Add an item") },
            navigationIcon = {
                IconButton(onClick = viewModel::closeSearch) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
        )
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = viewModel::onSearchQuery,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            label = { Text("Name or item id") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        )
        if (state.searching) {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
        }
        Text(
            buildString {
                append("Type at least two letters, or a numeric item id. Search runs on the local catalog")
                if (state.catalogCount > 0) append(" (${state.catalogCount} items)")
                append(".")
                if (state.catalogSyncing) append(" Updating the catalog…")
                state.catalogUpdatedAtEpochMs?.let { append(" ${formatChecked(it)}.") }
            },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val searchError = state.searchError
        if (!searchError.isNullOrBlank()) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(searchError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { viewModel.onSearchQuery(state.searchQuery) }) { Text("Try again") }
            }
        } else if (state.searchSettled && !state.searching && state.searchResults.isEmpty()) {
            Text(
                "No items match \"${state.searchQuery.trim()}\".",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 24.dp)) {
            itemsIndexed(state.searchResults, key = { index, item -> "${item.itemId}-$index" }) { _, item ->
                SearchRow(item, viewModel.iconUrl(item.itemId)) { viewModel.openItemDetail(item) }
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun SearchRow(item: ItemSummary, iconUrl: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ItemThumb(url = iconUrl, quality = item.quality, contentDescription = null, size = 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.name, color = qualityColor(item.quality), maxLines = 1, overflow = TextOverflow.Ellipsis)
            val meta = listOfNotNull(item.itemClass, item.itemSubclass, "#${item.itemId}").joinToString(" · ")
            Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun ItemThumb(url: String, quality: String?, contentDescription: String?, size: androidx.compose.ui.unit.Dp) {
    val shape = RoundedCornerShape(8.dp)
    AsyncImage(
        model = url,
        contentDescription = contentDescription,
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, qualityColor(quality), shape),
        contentScale = ContentScale.Crop,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HouseSheet(
    houses: List<House>,
    selectedKey: Int?,
    loading: Boolean,
    error: String?,
    onSelect: (House) -> Unit,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            Text(
                "Auction house",
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                "The default is EU PvP Alliance #110 (eu-110, house key 18).",
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (houses.isEmpty()) {
                Column(Modifier.padding(20.dp)) {
                    if (loading) {
                        CircularProgressIndicator()
                    } else {
                        Text(error ?: "The house list hasn't loaded.")
                        TextButton(onClick = onRetry) { Text("Try again") }
                    }
                }
            } else {
                housesForPicker(houses).forEach { group ->
                    Text(
                        group.label,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    group.houses.forEach { house ->
                        val selected = house.houseKey == selectedKey
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(house) }
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(houseLabel(house), fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                                Text(
                                    "${houseSlug(house)} · key ${house.houseKey}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (selected) Text("Selected", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditSheet(
    draft: EditDraft,
    categories: List<WatchCategory>,
    onDraft: ((EditDraft) -> EditDraft) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
) {
    val preview = formatCopper(
        toCopper(parseAmount(draft.gold), parseAmount(draft.silver), parseAmount(draft.copper)),
    )
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(draft.name, style = MaterialTheme.typography.titleLarge, color = qualityColor(draft.quality))
            Text("#${draft.itemId}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = draft.mode == TriggerMode.BUY,
                    onClick = { onDraft { it.copy(mode = TriggerMode.BUY) } },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                ) { Text("Buy") }
                SegmentedButton(
                    selected = draft.mode == TriggerMode.SELL,
                    onClick = { onDraft { it.copy(mode = TriggerMode.SELL) } },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                ) { Text("Sell") }
            }
            Text(
                if (draft.mode == TriggerMode.BUY) {
                    "Alert when the lowest buyout is at or below this price."
                } else {
                    "Alert when the lowest buyout is at or above this price."
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyField("Gold", draft.gold, Modifier.weight(1f)) { value ->
                    onDraft { it.copy(gold = digits(value, 9)) }
                }
                MoneyField("Silver", draft.silver, Modifier.weight(1f)) { value ->
                    onDraft { it.copy(silver = digits(value, 6)) }
                }
                MoneyField("Copper", draft.copper, Modifier.weight(1f)) { value ->
                    onDraft { it.copy(copper = digits(value, 6)) }
                }
            }
            Text(preview, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(
                value = draft.opportunityThresholdPct.toString(),
                onValueChange = { raw ->
                    val digits = raw.filter { it.isDigit() }.take(2)
                    val parsed = digits.toIntOrNull() ?: return@OutlinedTextField
                    onDraft { it.copy(opportunityThresholdPct = parsed.coerceIn(1, 90)) }
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Opportunity at or below −%") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            if (draft.loadingPrice) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            if (!draft.priceHint.isNullOrBlank()) {
                Text(draft.priceHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("Category", style = MaterialTheme.typography.labelLarge)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                categories.forEach { category ->
                    FilterChip(
                        selected = draft.categoryId == category.id,
                        onClick = { onDraft { it.copy(categoryId = category.id) } },
                        label = { Text(category.name) },
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Enabled", Modifier.weight(1f))
                Switch(checked = draft.enabled, onCheckedChange = { enabled -> onDraft { it.copy(enabled = enabled) } })
            }
            Button(onClick = onSave, modifier = Modifier.fillMaxWidth()) { Text("Save watch") }
            if (draft.existingId != null) {
                OutlinedButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) { Text("Remove") }
            }
        }
    }
}

@Composable
private fun MoneyField(label: String, value: String, modifier: Modifier, onValue: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        modifier = modifier,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

@Composable
private fun AboutDialog(
    state: UiState,
    onCheckUpdates: () -> Unit,
    onUpdate: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        title = { Text("About") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Version v${dev.gabs.foreverahwatcher.BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleSmall)
                Text(
                    when {
                        state.updateChecking -> "Checking for updates…"
                        state.availableUpdate != null -> "Update to v${state.availableUpdate.versionName}"
                        !state.updateStatus.isNullOrBlank() -> state.updateStatus
                        else -> "Check GitHub Releases for a newer APK."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onCheckUpdates, enabled = !state.updateChecking && !state.updateDownloading) {
                        Text("Check for updates")
                    }
                    if (state.availableUpdate != null) {
                        Button(onClick = onUpdate, enabled = !state.updateDownloading) {
                            Text("Update to v${state.availableUpdate.versionName}")
                        }
                    }
                }
                if (state.updateDownloading) {
                    val progress = state.updateProgress
                    if (progress != null) {
                        LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                        Text("Downloading… $progress%", style = MaterialTheme.typography.bodySmall)
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text("Downloading…", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text("Forever AH Watcher checks WoW: Forever auction prices and notifies you each hour a buy or sell target is still met.")
                Text("Price data comes from Forever AH (forever-ah.com), which uses Blizzard's Battle.net API. Prices are copper per unit: 1 gold = 100 silver = 10,000 copper. This app is not affiliated with Blizzard, Forever AH, or auctionhouse.tk.gg.")
                Text("Hourly sales, supply, and the order book come from auctionhouse.tk.gg. That site covers EU and US houses. Korea, Taiwan, and the combined All Auction Houses views are not on it. Sales there are inferred from Blizzard snapshots. Confirmed sales apply to commodities; other items are estimates.")
                Text("The default house is EU PvP Alliance #110, slug eu-110, house key 18, and auctionhouse.tk.gg key eu-2-110. Forever AH's ruleset_id is currently 2 for every house, so the PvP, PvE, and Roleplay labels come from the Blizzard house id.")
                Text("When auctionhouse.tk.gg has the latest hour, notifications use that sold count. Otherwise the app compares listing snapshots, or uses the daily sold estimate divided by 24.")
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("forever-ah.com/api", style = MaterialTheme.typography.bodySmall)
                        Text("auctionhouse.tk.gg/data", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
    )
}

private fun digits(raw: String, max: Int): String = raw.filter { it.isDigit() }.take(max)

private fun parseAmount(raw: String): Long = raw.filter { it.isDigit() }.toLongOrNull() ?: 0L
