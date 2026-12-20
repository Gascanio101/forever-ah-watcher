package dev.gabs.foreverahwatcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Hardware
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PrecisionManufacturing
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Science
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import dev.gabs.foreverahwatcher.domain.BuyVerdict
import dev.gabs.foreverahwatcher.domain.CashBack
import dev.gabs.foreverahwatcher.domain.HouseFaction
import dev.gabs.foreverahwatcher.domain.MatBadge
import dev.gabs.foreverahwatcher.domain.MatSource
import dev.gabs.foreverahwatcher.domain.MedianWindow
import dev.gabs.foreverahwatcher.domain.PlannedMat
import dev.gabs.foreverahwatcher.domain.PriceBand
import dev.gabs.foreverahwatcher.domain.ProfessionChoice
import dev.gabs.foreverahwatcher.domain.ProfessionFilter
import dev.gabs.foreverahwatcher.domain.ProfessionPlan
import dev.gabs.foreverahwatcher.domain.ProfessionSection
import dev.gabs.foreverahwatcher.domain.bracketVerdictLabel
import dev.gabs.foreverahwatcher.domain.buyNowCount
import dev.gabs.foreverahwatcher.domain.classifyPriceBand
import dev.gabs.foreverahwatcher.domain.filterBracketMats
import dev.gabs.foreverahwatcher.domain.formatCopper
import dev.gabs.foreverahwatcher.domain.formatNetCost
import dev.gabs.foreverahwatcher.domain.formatRecoveryPercent
import dev.gabs.foreverahwatcher.domain.formatSignedPercent
import dev.gabs.foreverahwatcher.domain.groupedCraftingChoices
import dev.gabs.foreverahwatcher.domain.houseFaction
import dev.gabs.foreverahwatcher.domain.planProfession
import dev.gabs.foreverahwatcher.domain.savingsLabel
import dev.gabs.foreverahwatcher.domain.trainerUnlock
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
    var zoomSpot by remember { mutableStateOf<dev.gabs.foreverahwatcher.domain.TrainerSpot?>(null) }
    var neutralChoiceName by rememberSaveable { mutableStateOf(HouseFaction.ALLIANCE.name) }
    val neutralChoice = HouseFaction.entries.firstOrNull { it.name == neutralChoiceName } ?: HouseFaction.ALLIANCE
    var dropdownOpen by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Professions (1–300)") },
            actions = {
                if (state.professionSection == ProfessionSection.CRAFTING) {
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
        ProfessionSectionSwitcher(
            section = state.professionSection,
            onSelect = {
                dropdownOpen = false
                viewModel.selectProfessionSection(it)
            },
        )
        if (state.professionSection == ProfessionSection.GATHERING) {
            GatheringBody(state = state, viewModel = viewModel, onOpenMap = { zoomSpot = it })
        } else {
            ProfessionDropdown(
                professions = state.professions,
                selectedId = profession?.id ?: state.selectedProfessionId,
                expanded = dropdownOpen,
                onToggle = { dropdownOpen = !dropdownOpen },
                onSelect = { id ->
                    dropdownOpen = false
                    viewModel.selectProfession(id)
                },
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
    }
    zoomSpot?.let { spot ->
        TrainerMapDialog(spot = spot, onDismiss = { zoomSpot = null })
    }
}

@Composable
private fun ProfessionSectionSwitcher(
    section: ProfessionSection,
    onSelect: (ProfessionSection) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SectionPill(
            label = "Crafting (8)",
            selected = section == ProfessionSection.CRAFTING,
            modifier = Modifier.weight(1f),
            onClick = { onSelect(ProfessionSection.CRAFTING) },
        )
        SectionPill(
            label = "Gathering (4)",
            selected = section == ProfessionSection.GATHERING,
            modifier = Modifier.weight(1f),
            onClick = { onSelect(ProfessionSection.GATHERING) },
        )
    }
}

@Composable
private fun SectionPill(
    label: String,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = if (selected) Gold else Color.Transparent,
    ) {
        Text(
            label,
            modifier = Modifier.padding(vertical = 10.dp).fillMaxWidth(),
            color = if (selected) Color(0xFF2A210F) else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
private fun ProfessionDropdown(
    professions: List<dev.gabs.foreverahwatcher.domain.Profession>,
    selectedId: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val selected = professions.firstOrNull { it.id == selectedId }
    val (primary, secondary) = groupedCraftingChoices(professions)
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            onClick = onToggle,
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = if (expanded) 1.5.dp else 1.dp,
                    color = if (expanded) Gold else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(16.dp),
                ),
        ) {
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProfessionIcon(selectedId)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(selected?.name ?: "Choose a profession", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        if (selected != null) {
                            Text(
                                if (selected.id in listOf("cooking", "first_aid")) "Secondary" else "Primary",
                                color = Gold,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                    Text(
                        "1–300 · Forever route · 8 professions",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse professions" else "Expand professions",
                    tint = Gold,
                )
            }
        }
        if (expanded) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    DropdownGroup("PRIMARY CRAFTING", primary.size, primary, selectedId, onSelect)
                    DropdownGroup("SECONDARY", secondary.size, secondary, selectedId, onSelect)
                }
            }
        }
    }
}

@Composable
private fun DropdownGroup(
    title: String,
    count: Int,
    choices: List<ProfessionChoice>,
    selectedId: String,
    onSelect: (String) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("$count", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    choices.forEach { choice ->
        val selected = choice.id == selectedId
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { onSelect(choice.id) }
                .background(if (selected) Gold.copy(alpha = 0.10f) else Color.Transparent)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProfessionIcon(choice.id)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(choice.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    if (choice.isNew) {
                        Surface(shape = RoundedCornerShape(50), color = CheapGreen.copy(alpha = 0.18f)) {
                            Text(
                                "NEW",
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                color = CheapGreen,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                Text(
                    choice.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (selected) {
                Icon(Icons.Filled.Check, contentDescription = "Selected", tint = Gold)
            }
        }
    }
}

@Composable
private fun ProfessionIcon(id: String) {
    val (icon, tint) = professionIcon(id)
    Box(
        Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

private fun professionIcon(id: String): Pair<ImageVector, Color> {
    return when (id) {
        "alchemy" -> Icons.Filled.Science to Color(0xFF4ADE80)
        "blacksmithing" -> Icons.Filled.Hardware to Color(0xFFFB923C)
        "enchanting" -> Icons.Filled.AutoFixHigh to Color(0xFFC084FC)
        "engineering" -> Icons.Filled.PrecisionManufacturing to Color(0xFFFACC15)
        "leatherworking" -> Icons.Filled.ContentCut to Color(0xFFD6B48A)
        "tailoring" -> Icons.Filled.Checkroom to Color(0xFF60A5FA)
        "cooking" -> Icons.Filled.Restaurant to Color(0xFFFB7185)
        "first_aid" -> Icons.Filled.MedicalServices to Color(0xFFF472B6)
        else -> Icons.Filled.Science to Gold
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
    onOpenMap: (dev.gabs.foreverahwatcher.domain.TrainerSpot) -> Unit,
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
private fun SummaryCard(
    plan: ProfessionPlan,
    window: MedianWindow,
    onOpenDip: (Long, String) -> Unit,
) {
    val cash = plan.cashBack
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Total material cost · 1–300", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        formatCopper(cash.materialCostCopper),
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
            CashBackRows(cash)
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
private fun CashBackRows(cash: CashBack) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        CashBackLine(
            label = "Sell crafts to Vendor",
            value = "${formatCopper(cash.vendorRecoveryCopper)} (${formatRecoveryPercent(cash.vendorRecoveryPct)} back)",
        )
        CashBackLine(
            label = "Sell crafts on AH (−5% cut)",
            value = "${formatCopper(cash.ahRecoveryCopper)} (${formatRecoveryPercent(cash.ahRecoveryPct)} back)",
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Est. net cost (AH)", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    formatNetCost(cash.ahNetCopper),
                    color = if (cash.ahProfit) CheapGreen else MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Vendor net ${formatNetCost(cash.vendorNetCopper)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (cash.vendorProfit) CheapGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CashBackLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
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
    val cash = plan.cashBack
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
                    formatSignedPercent(plan.deltaPct),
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
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "Vendor ${formatRecoveryPercent(cash.vendorRecoveryPct)} · AH ${formatRecoveryPercent(cash.ahRecoveryPct)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    formatNetCost(cash.ahNetCopper),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (cash.ahProfit) CheapGreen else MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium,
                )
            }
            Text(
                "${plan.ownedCount} of ${plan.mats.size} owned · ${plan.opportunityCount} opp · ${plan.cheapCount} cheap · ${plan.highCount} high",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (plan.bracket.recipesSummary.isNotBlank()) {
                Text(
                    plan.bracket.recipesSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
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
