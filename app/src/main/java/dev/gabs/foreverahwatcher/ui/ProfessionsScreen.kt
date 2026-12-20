package dev.gabs.foreverahwatcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import dev.gabs.foreverahwatcher.domain.BuyVerdict
import dev.gabs.foreverahwatcher.domain.MatBadge
import dev.gabs.foreverahwatcher.domain.MatSource
import dev.gabs.foreverahwatcher.domain.MedianWindow
import dev.gabs.foreverahwatcher.domain.PlannedMat
import dev.gabs.foreverahwatcher.domain.PriceBand
import dev.gabs.foreverahwatcher.domain.ProfessionFilter
import dev.gabs.foreverahwatcher.domain.HouseFaction
import dev.gabs.foreverahwatcher.domain.ProfessionPlan
import dev.gabs.foreverahwatcher.domain.TrainerSpot
import dev.gabs.foreverahwatcher.domain.bracketVerdictLabel
import dev.gabs.foreverahwatcher.domain.houseFaction
import dev.gabs.foreverahwatcher.domain.trainerUnlock
import dev.gabs.foreverahwatcher.domain.classifyPriceBand
import dev.gabs.foreverahwatcher.domain.buyNowCount
import dev.gabs.foreverahwatcher.domain.filterBracketMats
import dev.gabs.foreverahwatcher.domain.formatCopper
import dev.gabs.foreverahwatcher.domain.formatSignedPercent
import dev.gabs.foreverahwatcher.domain.planProfession
import dev.gabs.foreverahwatcher.domain.savingsLabel
import dev.gabs.foreverahwatcher.domain.verdictLabel

private val Gold = Color(0xFFE0B15A)
private val OpportunityPurple = Color(0xFFC084FC)
private val CheapGreen = Color(0xFF4ADE80)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfessionsScreen(state: UiState, viewModel: WatchlistViewModel) {
    val profession = state.professions.firstOrNull { it.id == state.selectedProfessionId }
        ?: state.professions.firstOrNull()
    val plan = remember(profession, state.ownedKeys, state.professionQuotes, state.medianWindow) {
        profession?.let { planProfession(it, state.ownedKeys, state.professionQuotes, state.medianWindow) }
    }
    val watchedIds = remember(state.watches, state.house?.houseKey) {
        val houseKey = state.house?.houseKey
        if (houseKey == null) emptySet() else state.watches.filter { it.houseKey == houseKey }.map { it.itemId }.toSet()
    }
    var zoomSpot by remember { mutableStateOf<TrainerSpot?>(null) }
    var neutralChoiceName by rememberSaveable { mutableStateOf(HouseFaction.ALLIANCE.name) }
    val neutralChoice = HouseFaction.entries.firstOrNull { it.name == neutralChoiceName } ?: HouseFaction.ALLIANCE
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Professions (1–300)") },
            actions = {
                IconButton(
                    onClick = { viewModel.refreshProfessions(force = true) },
                    enabled = !state.professionsLoading,
                ) {
                    if (state.professionsLoading) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh")
                    }
                }
            },
        )
        HouseBar(
            house = state.house,
            loading = state.loadingHouses,
            onClick = viewModel::openHouses,
            snapshot = plan?.snapshot,
        )
        if (!state.houseError.isNullOrBlank()) {
            HouseErrorBanner(state.houseError, onRetry = viewModel::refreshHouses)
        }
        ProfessionChips(
            names = state.professions.map { it.id to it.name },
            selectedId = state.selectedProfessionId,
            onSelect = viewModel::selectProfession,
        )
        when {
            profession == null || plan == null -> {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Profession list is unavailable.", style = MaterialTheme.typography.titleMedium)
                }
            }
            state.professionsLoading && state.professionQuotes.isEmpty() -> {
                Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Loading ${profession.name} prices…")
                }
            }
            !state.professionsError.isNullOrBlank() && state.professionQuotes.isEmpty() -> {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(state.professionsError, color = MaterialTheme.colorScheme.error)
                    Button(onClick = { viewModel.refreshProfessions(force = true) }) { Text("Try again") }
                }
            }
            else -> {
                ProfessionBody(
                    state = state,
                    plan = plan,
                    watchedIds = watchedIds,
                    viewModel = viewModel,
                    neutralChoice = neutralChoice,
                    onNeutralChoice = { neutralChoiceName = it.name },
                    onOpenMap = { zoomSpot = it },
                )
            }
        }
    }
    zoomSpot?.let { spot ->
        TrainerMapDialog(spot = spot, onDismiss = { zoomSpot = null })
    }
}

@Composable
private fun ProfessionBody(
    state: UiState,
    plan: ProfessionPlan,
    watchedIds: Set<Long>,
    viewModel: WatchlistViewModel,
    neutralChoice: HouseFaction,
    onNeutralChoice: (HouseFaction) -> Unit,
    onOpenMap: (TrainerSpot) -> Unit,
) {
    val buyNow = buyNowCount(plan)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (!state.professionsError.isNullOrBlank()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(state.professionsError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { viewModel.refreshProfessions(force = true) }) { Text("Try again") }
                }
            }
        }
        item {
            SummaryCard(plan = plan, window = state.medianWindow, onOpenDip = viewModel::openProfessionItem)
        }
        item {
            FilterBar(
                filter = state.professionFilter,
                buyNow = buyNow,
                window = state.medianWindow,
                onFilter = viewModel::selectProfessionFilter,
                onWindow = viewModel::selectMedianWindow,
            )
        }
        if (plan.profession.notes.isNotBlank()) {
            item {
                Text(
                    plan.profession.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        plan.brackets.forEach { bracket ->
            val visible = filterBracketMats(bracket, state.professionFilter)
            if (state.professionFilter != ProfessionFilter.ALL && visible.isEmpty()) return@forEach
            item(key = "header-${bracket.bracket.id}") {
                BracketHeader(
                    plan = bracket,
                    expanded = bracket.bracket.id in state.expandedBrackets,
                    onToggle = { viewModel.toggleBracket(bracket.bracket.id) },
                )
            }
            if (bracket.bracket.id in state.expandedBrackets) {
                val unlock = trainerUnlock(state.trainers, plan.profession.id, bracket.bracket.id)
                if (unlock != null) {
                    item(key = "trainer-${bracket.bracket.id}") {
                        TrainerUnlockCard(
                            unlock = unlock,
                            houseFaction = houseFaction(state.house),
                            neutralChoice = neutralChoice,
                            onNeutralChoice = onNeutralChoice,
                            onOpenMap = onOpenMap,
                        )
                    }
                }
                items(visible, key = { "${it.bracketId}-${it.mat.itemId}" }) { row ->
                    MatRow(
                        row = row,
                        watched = row.mat.itemId in watchedIds,
                        iconUrl = viewModel.iconUrl(row.mat.itemId),
                        onOwned = { viewModel.toggleOwned(row.bracketId, row.mat.itemId, it) },
                        onOpen = { viewModel.openProfessionItem(row.mat.itemId, row.mat.name) },
                        onWatch = { viewModel.toggleProfessionWatch(row.mat.itemId, row.mat.name) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfessionChips(
    names: List<Pair<String, String>>,
    selectedId: String,
    onSelect: (String) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        names.forEach { (id, name) ->
            FilterChip(
                selected = id == selectedId,
                onClick = { onSelect(id) },
                label = { Text(name) },
            )
        }
    }
}

@Composable
private fun SummaryCard(
    plan: ProfessionPlan,
    window: MedianWindow,
    onOpenDip: (Long, String) -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("1–300 remaining", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        formatCopper(plan.remainingCopper),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        savingsLabel(plan.savingsCopper, window.label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (plan.savingsCopper >= 0L) CheapGreen else Color(0xFFF87171),
                    )
                }
                VerdictPill(verdictLabel(plan.verdict, plan.cheapCount), plan.verdict)
            }
            val progress = if (plan.matCount == 0) 0f else plan.ownedCount.toFloat() / plan.matCount.toFloat()
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            Text(
                "Owned ${plan.ownedCount} / ${plan.matCount} mats",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (plan.bestDips.isNotEmpty()) {
                Text("Best dips right now", style = MaterialTheme.typography.labelLarge)
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    plan.bestDips.forEach { dip ->
                        val color = if (dip.band == PriceBand.OPPORTUNITY) OpportunityPurple else CheapGreen
                        Surface(
                            modifier = Modifier.clip(RoundedCornerShape(50)).clickable {
                                onOpenDip(dip.mat.itemId, dip.mat.name)
                            },
                            color = color.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(50),
                        ) {
                            Text(
                                "${dip.mat.name} ${formatSignedPercent(dip.deltaPct)}",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                color = color,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterBar(
    filter: ProfessionFilter,
    buyNow: Int,
    window: MedianWindow,
    onFilter: (ProfessionFilter) -> Unit,
    onWindow: (MedianWindow) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(selected = filter == ProfessionFilter.ALL, onClick = { onFilter(ProfessionFilter.ALL) }, label = { Text("All") })
            FilterChip(
                selected = filter == ProfessionFilter.BUY_NOW,
                onClick = { onFilter(ProfessionFilter.BUY_NOW) },
                label = { Text("Buy now ($buyNow)") },
            )
            FilterChip(
                selected = filter == ProfessionFilter.REMAINING,
                onClick = { onFilter(ProfessionFilter.REMAINING) },
                label = { Text("Remaining") },
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("vs", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            MedianWindow.entries.forEach { option ->
                FilterChip(
                    selected = window == option,
                    onClick = { onWindow(option) },
                    label = { Text(option.label) },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            ColorKeyDot(PriceBand.OPPORTUNITY, "≤−40% Opp")
            ColorKeyDot(PriceBand.CHEAP, "Cheap")
            ColorKeyDot(PriceBand.FAIR, "Fair")
            ColorKeyDot(PriceBand.HIGH, "High")
        }
    }
}

@Composable
private fun BracketHeader(
    plan: dev.gabs.foreverahwatcher.domain.BracketPlan,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val band = classifyPriceBand(
        plan.remainingCopper.takeIf { plan.medianRemainingCopper > 0L },
        plan.medianRemainingCopper.takeIf { it > 0L },
    )
    Card(Modifier.fillMaxWidth().clickable(onClick = onToggle)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${plan.bracket.range} · ${plan.bracket.tier}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "${formatCopper(plan.remainingCopper)} remaining",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Text(
                    formatSignedPercent(plan.deltaPct).ifBlank { "—" },
                    color = priceBandColor(band),
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.width(8.dp))
                VerdictPill(bracketVerdictLabel(plan.verdict), plan.verdict)
                Icon(
                    if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                )
            }
            Text(
                "${plan.ownedCount} of ${plan.mats.size} owned · ${plan.opportunityCount} opp · ${plan.cheapCount} cheap · ${plan.highCount} high",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MatRow(
    row: PlannedMat,
    watched: Boolean,
    iconUrl: String,
    onOwned: (Boolean) -> Unit,
    onOpen: () -> Unit,
    onWatch: () -> Unit,
) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = row.owned, onCheckedChange = onOwned)
            AsyncImage(
                model = iconUrl,
                contentDescription = row.mat.name,
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                contentScale = ContentScale.Crop,
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "×${row.mat.quantity} ${row.mat.name}",
                    style = MaterialTheme.typography.titleSmall,
                    textDecoration = if (row.owned) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!row.mat.note.isNullOrBlank()) {
                    Text(
                        row.mat.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (row.mat.source == MatSource.VENDOR) {
                    val unit = row.unitCopper?.let(::formatCopper) ?: "—"
                    val total = if (row.mat.quantity > 1 && row.stackCopper != null) " · ${formatCopper(row.stackCopper)}" else ""
                    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Text(
                            "Vendor · $unit$total",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                } else {
                    val unit = row.unitCopper?.let(::formatCopper) ?: "Not listed"
                    val pct = formatSignedPercent(row.deltaPct)
                    Text(
                        if (pct.isBlank()) unit else "$unit $pct",
                        color = if (row.band == PriceBand.UNKNOWN) MaterialTheme.colorScheme.onSurface else priceBandColor(row.band),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    if (row.stackCopper != null) {
                        Text(
                            "Stack ${formatCopper(row.stackCopper)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (row.mat.source == MatSource.AH) {
                Column(horizontalAlignment = Alignment.End) {
                    row.badge?.let { badge ->
                        Text(
                            badge.name,
                            color = badgeColor(badge),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    IconButton(onClick = onWatch) {
                        Icon(
                            if (watched) Icons.Filled.Notifications else Icons.Outlined.Notifications,
                            contentDescription = if (watched) "Remove from watchlist" else "Add to watchlist",
                            tint = if (watched) Gold else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VerdictPill(label: String, verdict: BuyVerdict) {
    val color = when (verdict) {
        BuyVerdict.BUY_NOW -> CheapGreen
        BuyVerdict.BUY_DIPS -> Gold
        BuyVerdict.WAIT -> Color(0xFFF87171)
    }
    Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = 0.18f)) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            color = color,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private fun badgeColor(badge: MatBadge): Color {
    return when (badge) {
        MatBadge.BUY -> CheapGreen
        MatBadge.FAIR -> Color(0xFFFACC15)
        MatBadge.WAIT -> Color(0xFFF87171)
    }
}
