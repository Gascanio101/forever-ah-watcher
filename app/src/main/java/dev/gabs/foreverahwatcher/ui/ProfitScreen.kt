package dev.gabs.foreverahwatcher.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.gabs.foreverahwatcher.domain.CraftFlip
import dev.gabs.foreverahwatcher.domain.CraftSellFilter
import dev.gabs.foreverahwatcher.domain.MarginStepMode
import dev.gabs.foreverahwatcher.domain.MoverFilter
import dev.gabs.foreverahwatcher.domain.ProfitMode
import dev.gabs.foreverahwatcher.domain.SellTarget
import dev.gabs.foreverahwatcher.domain.TopMover
import dev.gabs.foreverahwatcher.domain.formatCopper
import dev.gabs.foreverahwatcher.domain.formatMarginPercent
import dev.gabs.foreverahwatcher.domain.formatSignedCopper
import dev.gabs.foreverahwatcher.domain.formatUnits
import dev.gabs.foreverahwatcher.domain.houseLabel
import kotlin.math.abs
import kotlin.math.roundToInt

private val Gold = Color(0xFFE0B15A)
private val Ink = Color(0xFF2A210F)
private val CardBg = Color(0xFF161310)
private val Green = Color(0xFF4ADE80)
private val PillShape = RoundedCornerShape(50)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfitScreen(state: UiState, viewModel: WatchlistViewModel) {
    ProfitFinderContent(
        houseLabel = state.house?.let(::houseLabel) ?: "Local catalog",
        snapshot = state.house?.lastSnapshot,
        mode = state.profitMode,
        craftFilter = state.craftSellFilter,
        moverFilter = state.moverFilter,
        marginStepMode = state.marginStepMode,
        craftFlips = state.craftFlips,
        topMovers = state.topMovers,
        loading = state.profitLoading,
        catalogReady = state.catalogCount > 0,
        onMode = viewModel::selectProfitMode,
        onCraftFilter = viewModel::selectCraftSellFilter,
        onMoverFilter = viewModel::selectMoverFilter,
        onToggleMarginStep = viewModel::toggleMarginStepMode,
        onOpenCraft = { flip -> viewModel.openProfitItem(flip.recipe.itemId, flip.recipe.name) },
        onOpenMover = { mover -> viewModel.openProfitItem(mover.quote.itemId, mover.quote.name) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfitFinderContent(
    houseLabel: String,
    snapshot: String?,
    mode: ProfitMode,
    craftFilter: CraftSellFilter,
    moverFilter: MoverFilter,
    marginStepMode: MarginStepMode,
    craftFlips: List<CraftFlip>,
    topMovers: List<TopMover>,
    loading: Boolean,
    catalogReady: Boolean,
    onMode: (ProfitMode) -> Unit,
    onCraftFilter: (CraftSellFilter) -> Unit,
    onMoverFilter: (MoverFilter) -> Unit,
    onToggleMarginStep: () -> Unit,
    onOpenCraft: (CraftFlip) -> Unit,
    onOpenMover: (TopMover) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            windowInsets = WindowInsets(0, 0, 0, 0),
            title = {
                Column {
                    Text("Profit Finder", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (mode == ProfitMode.CRAFT_FLIPS) {
                            "Ranked by net profit · latest snapshot"
                        } else {
                            "Current buyout vs. market value"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
        )
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                listOfNotNull(houseLabel, snapshot?.let { "snapshot $it" }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = mode == ProfitMode.CRAFT_FLIPS,
                    onClick = { onMode(ProfitMode.CRAFT_FLIPS) },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = Gold,
                        activeContentColor = Ink,
                    ),
                ) { Text("Craft Flips", maxLines = 1) }
                SegmentedButton(
                    selected = mode == ProfitMode.TOP_MOVERS,
                    onClick = { onMode(ProfitMode.TOP_MOVERS) },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = Gold,
                        activeContentColor = Ink,
                    ),
                ) { Text("Top Movers", maxLines = 1) }
            }
            if (mode == ProfitMode.CRAFT_FLIPS) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProfitPill("Best", craftFilter == CraftSellFilter.BEST) { onCraftFilter(CraftSellFilter.BEST) }
                    ProfitPill("Vendor Only", craftFilter == CraftSellFilter.VENDOR) { onCraftFilter(CraftSellFilter.VENDOR) }
                    ProfitPill("AH −5%", craftFilter == CraftSellFilter.AH) { onCraftFilter(CraftSellFilter.AH) }
                    Spacer(Modifier.weight(1f))
                    ProfitPill(marginStepMode.label, selected = true, onClick = onToggleMarginStep)
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ProfitPill("All", moverFilter == MoverFilter.ALL) { onMoverFilter(MoverFilter.ALL) }
                    ProfitPill("Drops (Buy)", moverFilter == MoverFilter.DROPS) { onMoverFilter(MoverFilter.DROPS) }
                    ProfitPill("Risers (Sell)", moverFilter == MoverFilter.RISERS) { onMoverFilter(MoverFilter.RISERS) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        when {
            loading -> Text(
                "Reading the local catalog…",
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            !catalogReady -> Text(
                "Hydrate the hourly snapshot to rank crafts and movers from the local catalog.",
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            mode == ProfitMode.CRAFT_FLIPS && craftFlips.isEmpty() -> Text(
                "No craft flips have both material costs and a sell price in the local catalog yet.",
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            mode == ProfitMode.TOP_MOVERS && topMovers.isEmpty() -> Text(
                "No liquid drops or risers in the local catalog after noise filtering.",
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            mode == ProfitMode.CRAFT_FLIPS -> LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(craftFlips, key = { it.recipe.itemId }) { flip ->
                    CraftFlipCard(flip, onClick = { onOpenCraft(flip) })
                }
            }
            else -> LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(topMovers, key = { it.quote.itemId }) { mover ->
                    TopMoverCard(mover, onClick = { onOpenMover(mover) })
                }
            }
        }
    }
}

@Composable
private fun ProfitPill(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1, fontSize = 12.sp) },
        shape = PillShape,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = Color(0xFF4A3818),
            selectedLabelColor = Gold,
        ),
    )
}

@Composable
fun CraftFlipCard(flip: CraftFlip, onClick: () -> Unit) {
    Surface(
        color = CardBg,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "#${flip.rank} ${flip.recipe.name}",
                    modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Surface(color = Color(0xFF243044), shape = PillShape) {
                    Text(
                        flip.recipe.professionName,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        color = Color(0xFF9EC1FF),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                }
            }
            Text(
                flip.recipe.matsSummary.ifBlank { flip.recipe.mats.joinToString(" + ") { "${it.quantity}× ${it.name}" } },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Metric("Mat cost", formatCopper(flip.matCostCopper))
                Metric(
                    if (flip.sellTarget == SellTarget.VENDOR) "Vendor" else "AH −5%",
                    formatCopper(flip.revenueCopper),
                )
                Column(horizontalAlignment = Alignment.End) {
                    Text("Net", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            formatSignedCopper(flip.netCopper),
                            color = if (flip.netCopper >= 0L) Green else MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Surface(
                            color = if (flip.netCopper >= 0L) Color(0xFF1C3A24) else Color(0xFF3A1C1C),
                            shape = PillShape,
                        ) {
                            Text(
                                formatMarginPercent(flip.marginPct),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                color = if (flip.netCopper >= 0L) Green else MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
            }
            flip.maxBuyPerUnitCopper?.let { maxBuy ->
                Text(
                    "Max buy/unit ${formatCopper(maxBuy)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun TopMoverCard(mover: TopMover, onClick: () -> Unit) {
    val quote = mover.quote
    val pillColor = if (mover.drop) Green else Gold
    val arrow = if (mover.drop) "▼" else "▲"
    val pct = abs(mover.deltaPct).roundToInt()
    Surface(
        color = CardBg,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    quote.name,
                    modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Surface(color = pillColor.copy(alpha = 0.16f), shape = PillShape) {
                    Text(
                        "$arrow $pct%",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        color = pillColor,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Metric("Buyout", quote.minUnit?.let(::formatCopper) ?: "—")
                Metric("Market value", quote.marketValue?.let(::formatCopper) ?: "—")
                Metric("Available", quote.quantity?.let(::formatUnits) ?: "—")
            }
            Text(
                if (mover.drop) "Below market — buy signal" else "Above market — sell signal",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Metric(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
fun MainBottomBar(
    selected: MainTab,
    onSelect: (MainTab) -> Unit,
) {
    NavigationBar {
        BottomTab(MainTab.WATCHLIST, selected, "Watchlist", onSelect) {
            Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Watchlist")
        }
        BottomTab(MainTab.PROFIT, selected, "Profit", onSelect) {
            Icon(Icons.Filled.Star, contentDescription = "Profit")
        }
        BottomTab(MainTab.PROFESSIONS, selected, "Professions", onSelect) {
            Icon(Icons.Filled.Build, contentDescription = "Professions")
        }
    }
}

@Composable
private fun RowScope.BottomTab(
    tab: MainTab,
    selected: MainTab,
    label: String,
    onSelect: (MainTab) -> Unit,
    icon: @Composable () -> Unit,
) {
    NavigationBarItem(
        selected = selected == tab,
        onClick = { onSelect(tab) },
        icon = icon,
        label = {
            Text(
                label,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                fontSize = 11.sp,
            )
        },
        alwaysShowLabel = true,
        colors = NavigationBarItemDefaults.colors(
            selectedIconColor = Gold,
            selectedTextColor = Gold,
            indicatorColor = Color(0xFF4A3818),
        ),
    )
}
