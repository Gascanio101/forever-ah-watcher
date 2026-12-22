package dev.gabs.foreverahwatcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.gabs.foreverahwatcher.domain.FlowWindow
import dev.gabs.foreverahwatcher.domain.HistoryRange
import dev.gabs.foreverahwatcher.domain.PriceBand
import dev.gabs.foreverahwatcher.domain.SupplySignal
import dev.gabs.foreverahwatcher.domain.TradeAction
import dev.gabs.foreverahwatcher.domain.auctionCutPercent
import dev.gabs.foreverahwatcher.domain.breakEvenResale
import dev.gabs.foreverahwatcher.domain.chartSamples
import dev.gabs.foreverahwatcher.domain.chartSummary
import dev.gabs.foreverahwatcher.domain.classifyPriceBand
import dev.gabs.foreverahwatcher.domain.formatCopper
import dev.gabs.foreverahwatcher.domain.formatHistoryInstant
import dev.gabs.foreverahwatcher.domain.formatSignedPercent
import dev.gabs.foreverahwatcher.domain.formatUnits
import dev.gabs.foreverahwatcher.domain.houseLabel
import dev.gabs.foreverahwatcher.domain.percentDelta
import dev.gabs.foreverahwatcher.domain.recommendTrade
import dev.gabs.foreverahwatcher.domain.streakPhrase
import dev.gabs.foreverahwatcher.domain.supplyTrend
import dev.gabs.foreverahwatcher.domain.targetPhrase
import dev.gabs.foreverahwatcher.domain.unlistedItemMessage
import dev.gabs.foreverahwatcher.domain.tradeActionLabel
import dev.gabs.foreverahwatcher.ui.theme.qualityColor
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemDetailScreen(
    state: UiState,
    viewModel: WatchlistViewModel,
) {
    val detail = state.detail ?: return
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            windowInsets = WindowInsets(0, 0, 0, 0),
            title = {
                Text(detail.name, maxLines = 1, overflow = TextOverflow.Ellipsis, color = qualityColor(detail.quality))
            },
            navigationIcon = {
                IconButton(onClick = viewModel::closeDetail) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            actions = {
                IconButton(onClick = viewModel::refreshDetail) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh item")
                }
            },
        )
        TabRow(selectedTabIndex = detail.tab.ordinal) {
            Tab(
                selected = detail.tab == DetailTab.OVERVIEW,
                onClick = { viewModel.showDetailTab(DetailTab.OVERVIEW) },
                text = { Text("Overview") },
            )
            Tab(
                selected = detail.tab == DetailTab.HISTORY,
                onClick = { viewModel.showDetailTab(DetailTab.HISTORY) },
                text = { Text("Price history") },
            )
            Tab(
                selected = detail.tab == DetailTab.TRADING,
                onClick = { viewModel.showDetailTab(DetailTab.TRADING) },
                text = { Text("Trading") },
            )
        }
        when (detail.tab) {
            DetailTab.HISTORY -> HistoryTab(detail, viewModel)
            DetailTab.TRADING -> TradingTab(state, detail, viewModel)
            DetailTab.OVERVIEW -> OverviewTab(state, detail, viewModel)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OverviewTab(state: UiState, detail: ItemDetailState, viewModel: WatchlistViewModel) {
    val house = state.houses.firstOrNull { it.houseKey == detail.houseKey } ?: state.house
    val watch = state.watches.firstOrNull { it.id == detail.watchId }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ItemThumb(
                url = viewModel.iconUrl(detail.itemId),
                quality = detail.quality,
                contentDescription = detail.name,
                size = 56.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(detail.name, style = MaterialTheme.typography.titleLarge, color = qualityColor(detail.quality))
                Text("#${detail.itemId}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!detail.subtitle.isNullOrBlank()) {
                    Text(detail.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    house?.let(::houseLabel) ?: "House ${detail.houseKey}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (detail.latestLoading && detail.latestCopper == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        val latest = when {
            detail.latestError != null && detail.latestCopper == null -> detail.latestError
            detail.latestCopper == null && (detail.latestLoading || detail.latestTs == null) -> "Looking up the current lowest price…"
            detail.latestCopper == null -> unlistedItemMessage(detail.latestCopper, detail.history?.let(::chartSamples).orEmpty().isEmpty())
                ?: "Not listed in this house right now."
            else -> "Lowest buyout ${formatCopper(detail.latestCopper)}"
        }
        Text(latest, style = MaterialTheme.typography.titleMedium)
        if (detail.latestError != null && detail.latestCopper != null) {
            Text(detail.latestError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        Text(
            formatDataTime(detail.latestTs ?: watch?.dataAsOf, watch?.lastCheckedAtEpochMs),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text("Watchlist", style = MaterialTheme.typography.titleMedium)
        if (watch == null) {
            Text("Not on the watchlist for this house.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = viewModel::editDetailItem, modifier = Modifier.fillMaxWidth()) {
                Text("Watch this item")
            }
        } else {
            if (detail.targetCopper != null && detail.targetMode != null) {
                Text(targetPhrase(detail.targetMode, detail.targetCopper), color = MaterialTheme.colorScheme.primary)
            }
            Text(streakPhrase(watch.consecutiveHours), fontWeight = FontWeight.Medium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (watch.enabled) "Alerts on" else "Alerts paused", Modifier.weight(1f))
                Switch(checked = watch.enabled, onCheckedChange = viewModel::toggleDetailWatch)
            }
            OpportunityThresholdField(
                value = watch.opportunityThresholdPct,
                onSave = viewModel::setDetailOpportunityThreshold,
            )
            Text("Category", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                state.categories.forEach { category ->
                    FilterChip(
                        selected = watch.categoryId == category.id,
                        onClick = { viewModel.setDetailCategory(category.id) },
                        label = { Text(category.name) },
                    )
                }
            }
            OutlinedButton(onClick = viewModel::editDetailItem, modifier = Modifier.fillMaxWidth()) {
                Text("Edit buy or sell target")
            }
            OutlinedButton(onClick = viewModel::removeDetailWatch, modifier = Modifier.fillMaxWidth()) {
                Text("Remove from watchlist")
            }
        }
        Text("Item", style = MaterialTheme.typography.titleMedium)
        Text("Quality ${detail.quality ?: "unknown"}")
        Text("Item id ${detail.itemId}")
        if (!detail.subtitle.isNullOrBlank()) Text(detail.subtitle)
        detail.craftBreakEven?.let { card ->
            CraftBreakEvenCard(
                card = card,
                stepMode = state.marginStepMode,
                onSellTarget = viewModel::selectSellTarget,
                onStepMode = viewModel::selectMarginStepMode,
            )
        }
    }
}

@Composable
private fun OpportunityThresholdField(value: Int, onSave: (Int) -> Unit) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            text = raw.filter { it.isDigit() }.take(2)
            text.toIntOrNull()?.let(onSave)
        },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Opportunity at or below −%") },
        singleLine = true,
    )
}

@Composable
private fun TradingTab(state: UiState, detail: ItemDetailState, viewModel: WatchlistViewModel) {
    val house = state.houses.firstOrNull { it.houseKey == detail.houseKey } ?: state.house
    val insights = detail.insights
    val market = detail.marketValue ?: insights?.marketValue
    val price = detail.latestCopper ?: insights?.currentPrice
    val supply = insights?.lastDay?.let { window ->
        dev.gabs.foreverahwatcher.domain.supplySignal(window.added, window.sold)
    } ?: SupplySignal.UNKNOWN
    val waiting = (detail.latestLoading && price == null) || (detail.insightsLoading && insights == null && price == null)
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when {
            waiting -> {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("Loading market data…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            detail.latestError != null && price == null -> {
                Text(detail.latestError, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = viewModel::refreshDetail) { Text("Try again") }
            }
            else -> {
                val advice = recommendTrade(
                    priceCopper = price,
                    marketValueCopper = market,
                    cutPercent = house?.let { auctionCutPercent(it.houseId) },
                    sold24 = insights?.lastDay?.sold,
                    supply = supply,
                )
                RecommendationBanner(
                    action = advice.action,
                    reason = advice.reason,
                    updated = formatSnapshotClock(detail.latestTs, state.watches.firstOrNull { it.id == detail.watchId }?.lastCheckedAtEpochMs),
                )
            }
        }
        when {
            detail.insightsLoading && insights == null -> {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("Loading supply and the order book…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            detail.insightsError != null -> {
                Text(detail.insightsError, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = viewModel::retryInsights) { Text("Try again") }
            }
            detail.insightsNote != null -> {
                Text(detail.insightsNote, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (insights != null) {
            Hairline()
            Text("SUPPLY", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SupplyCard("Last hour", insights.lastHour, Modifier.weight(1f))
                SupplyCard("Last 24h", insights.lastDay, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                TrendArrow(dev.gabs.foreverahwatcher.domain.TrendReading(dev.gabs.foreverahwatcher.domain.TrendDirection.UP, dev.gabs.foreverahwatcher.domain.TrendSteepness.SLIGHT, 0.0), showLabel = false)
                Text("Slight", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("·", color = MaterialTheme.colorScheme.onSurfaceVariant)
                TrendArrow(dev.gabs.foreverahwatcher.domain.TrendReading(dev.gabs.foreverahwatcher.domain.TrendDirection.UP, dev.gabs.foreverahwatcher.domain.TrendSteepness.MEDIUM, 0.0), showLabel = false)
                Text("Medium", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("·", color = MaterialTheme.colorScheme.onSurfaceVariant)
                TrendArrow(dev.gabs.foreverahwatcher.domain.TrendReading(dev.gabs.foreverahwatcher.domain.TrendDirection.UP, dev.gabs.foreverahwatcher.domain.TrendSteepness.STEEP, 0.0), showLabel = false)
                Text("Steep", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Hairline()
            Text("MARKET & DEPTH", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MarketCard(price, market, Modifier.weight(1f))
                DepthCard(insights, Modifier.weight(1f))
            }
            Hairline()
            Text("BREAK-EVEN", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            BreakEvenCard(price ?: insights.book?.floorPrice, house?.houseId)
        }
    }
}

@Composable
private fun Hairline() {
    HorizontalDivider(thickness = 1.dp, color = Color.White.copy(alpha = 0.08f))
}

@Composable
private fun RecommendationBanner(action: TradeAction, reason: String, updated: String) {
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.surfaceVariant, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(color = colors.primary, shape = MaterialTheme.shapes.small) {
                Text(
                    tradeActionLabel(action).uppercase(),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    color = colors.onPrimary,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(reason, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                Text("Updated $updated", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SupplyCard(title: String, window: FlowWindow, modifier: Modifier) {
    val trend = supplyTrend(window.sold, window.added)
    Surface(modifier = modifier, color = Color(0xFF161310), shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(window.sold?.let { "${formatUnits(it)} sold" } ?: "Sold —", fontWeight = FontWeight.Medium)
            Text(window.added?.let { "${formatUnits(it)} supplied" } ?: "Supplied —", color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (trend != null) TrendArrow(trend) else Text("Trend —", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun MarketCard(price: Long?, market: Long?, modifier: Modifier) {
    val delta = percentDelta(price, market)
    val band = classifyPriceBand(price, market)
    Surface(modifier = modifier, color = Color(0xFF161310), shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("vs 14d market value", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                formatSignedPercent(delta).ifBlank { "—" },
                color = if (band == PriceBand.UNKNOWN) MaterialTheme.colorScheme.onSurface else priceBandColor(band),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(market?.let { "Avg ${formatCopper(it)}" } ?: "Avg —", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DepthCard(insights: dev.gabs.foreverahwatcher.domain.TradingInsights, modifier: Modifier) {
    val book = insights.book
    val label = when {
        book == null -> "No book"
        book.thinFloor -> "Thin floor"
        else -> "Depth"
    }
    Surface(modifier = modifier, color = Color(0xFF161310), shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Order book", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(label, fontWeight = FontWeight.Medium)
            Text(
                if (book == null) "—" else "${formatUnits(book.floorUnits)} units",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                if (book == null) "Listings —" else "${formatUnits(book.floorAuctions)} listings",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BreakEvenCard(floor: Long?, houseId: Int?) {
    val cut = houseId?.let(::auctionCutPercent)
    val breakEven = if (floor != null && cut != null) breakEvenResale(floor, cut) else null
    Surface(color = Color(0xFF161310), shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (floor == null || breakEven == null || cut == null) {
                Text("Break-even needs a current floor price.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Buy at ${formatCopper(floor)} → Break even at ", style = MaterialTheme.typography.bodyLarge)
                    Text(formatCopper(breakEven), color = Color(0xFFE0B15A), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                }
                val house = if (cut == 15) "Blackwater" else "faction"
                Text(
                    "Includes the $cut% $house Auction House cut",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun HistoryTab(detail: ItemDetailState, viewModel: WatchlistViewModel) {
    val samples = remember(detail.history) { detail.history?.let(::chartSamples).orEmpty() }
    val summary = remember(samples) { chartSummary(samples) }
    val zone = remember { ZoneId.systemDefault() }
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HistoryRange.entries.forEach { range ->
                FilterChip(
                    selected = detail.range == range,
                    onClick = { viewModel.selectHistoryRange(range) },
                    label = { Text(range.label) },
                )
            }
        }
        Text(
            if (detail.range.resolution == "day") "Daily lowest buyout" else "Lowest buyout, each snapshot",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (detail.historyLoading) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        val error = detail.historyError
        when {
            error != null && detail.history == null -> {
                Text(error, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = viewModel::retryHistory) { Text("Try again") }
            }
            detail.historyLoading && detail.history == null -> {
                Text("Loading price history…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            detail.history != null && samples.isEmpty() -> {
                Text("No price history for this item in this house during this range.")
            }
            detail.history != null && summary != null -> {
                SummaryRow(summary.low, summary.high, summary.latest, summary.average, detail.marketValue)
                if (detail.targetCopper != null) {
                    Text(
                        "Dashed line: your target ${formatCopper(detail.targetCopper)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Lowest", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                    Text("Median", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelMedium)
                }
                PriceHistoryChart(
                    samples = samples,
                    series = detail.history,
                    range = detail.range,
                    targetCopper = detail.targetCopper,
                    selectedIndex = detail.selectedIndex,
                    onSelect = viewModel::selectHistoryPoint,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
                val selected = detail.selectedIndex?.let { samples.getOrNull(it) }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .height(72.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (selected != null) {
                        val daily = detail.history.resolution.equals("day", ignoreCase = true)
                        Text(formatHistoryInstant(selected.epochMs, daily, zone), fontWeight = FontWeight.Medium)
                        Text("Lowest ${formatCopper(selected.price)}" + (selected.median?.let { " · Median ${formatCopper(it)}" } ?: ""))
                        val quantity = selected.quantity?.let { "$it listed" }
                        val listings = selected.listings?.let { "$it auctions" }
                        val extra = listOfNotNull(quantity, listings).joinToString(" · ")
                        if (extra.isNotEmpty()) {
                            Text(extra, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        Text(
                            if (detail.range == HistoryRange.DAYS_7 || detail.range == HistoryRange.HOURS_24) {
                                "Drag across the chart to read a price. The slider moves the chart when it is wider than the screen."
                            } else {
                                "Drag across the chart to read a price."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(low: Long, high: Long, latest: Long, average: Long, market: Long?) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("Low ${formatCopper(low)}   High ${formatCopper(high)}", style = MaterialTheme.typography.bodyMedium)
        Text("Latest ${formatCopper(latest)}   Average ${formatCopper(average)}", style = MaterialTheme.typography.bodyMedium)
        if (market != null) {
            Text("Market ${formatCopper(market)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}
