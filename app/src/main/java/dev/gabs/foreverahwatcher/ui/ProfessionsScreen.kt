package dev.gabs.foreverahwatcher.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import dev.gabs.foreverahwatcher.domain.BracketPlan
import dev.gabs.foreverahwatcher.domain.BracketProgress
import dev.gabs.foreverahwatcher.domain.BuyVerdict
import dev.gabs.foreverahwatcher.domain.CashBack
import dev.gabs.foreverahwatcher.domain.DEFAULT_SKILL_LEVEL
import dev.gabs.foreverahwatcher.domain.HouseFaction
import dev.gabs.foreverahwatcher.domain.MAX_SKILL_LEVEL
import dev.gabs.foreverahwatcher.domain.MIN_SKILL_LEVEL
import dev.gabs.foreverahwatcher.domain.MatBadge
import dev.gabs.foreverahwatcher.domain.MatSource
import dev.gabs.foreverahwatcher.domain.MedianWindow
import dev.gabs.foreverahwatcher.domain.PhaseScope
import dev.gabs.foreverahwatcher.domain.PlannedMat
import dev.gabs.foreverahwatcher.domain.PriceBand
import dev.gabs.foreverahwatcher.domain.ProfessionChoice
import dev.gabs.foreverahwatcher.domain.ProfessionFilter
import dev.gabs.foreverahwatcher.domain.ProfessionPlan
import dev.gabs.foreverahwatcher.domain.ProfessionSection
import dev.gabs.foreverahwatcher.domain.SKILL_PHASES
import dev.gabs.foreverahwatcher.domain.bracketVerdictLabel
import dev.gabs.foreverahwatcher.domain.buyNowCount
import dev.gabs.foreverahwatcher.domain.cashBackForScope
import dev.gabs.foreverahwatcher.domain.clampSkillLevel
import dev.gabs.foreverahwatcher.domain.classifyPriceBand
import dev.gabs.foreverahwatcher.domain.filterBracketMats
import dev.gabs.foreverahwatcher.domain.formatCopper
import dev.gabs.foreverahwatcher.domain.formatNetCost
import dev.gabs.foreverahwatcher.domain.formatRecoveryPercent
import dev.gabs.foreverahwatcher.domain.formatSignedPercent
import dev.gabs.foreverahwatcher.domain.groupedCraftingChoices
import dev.gabs.foreverahwatcher.domain.houseFaction
import dev.gabs.foreverahwatcher.domain.partialPhaseBadge
import dev.gabs.foreverahwatcher.domain.phasePillLabel
import dev.gabs.foreverahwatcher.domain.phaseScopeFor
import dev.gabs.foreverahwatcher.domain.planProfession
import dev.gabs.foreverahwatcher.domain.remainingPercentLabel
import dev.gabs.foreverahwatcher.domain.remainingRangeLabel
import dev.gabs.foreverahwatcher.domain.savingsForScope
import dev.gabs.foreverahwatcher.domain.savingsLabel
import dev.gabs.foreverahwatcher.domain.scopeSummaryLabel
import dev.gabs.foreverahwatcher.domain.skillPhase
import dev.gabs.foreverahwatcher.domain.trainerUnlock
import dev.gabs.foreverahwatcher.domain.verdictLabel

private val Gold = Color(0xFFE0B15A)
private val OpportunityPurple = Color(0xFFC084FC)
private val CheapGreen = Color(0xFF4ADE80)
private val CompactShape = RoundedCornerShape(10.dp)
private val PillShape = RoundedCornerShape(50)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfessionsScreen(state: UiState, viewModel: WatchlistViewModel) {
    val profession = state.professions.firstOrNull { it.id == state.selectedProfessionId }
        ?: state.professions.firstOrNull()
    val plan = remember(profession, state.ownedKeys, state.professionQuotes, state.medianWindow, state.skillLevel) {
        profession?.let {
            planProfession(it, state.ownedKeys, state.professionQuotes, state.medianWindow, state.skillLevel)
        }
    }
    var phaseScopeName by rememberSaveable(profession?.id) { mutableStateOf(PhaseScope.FULL_REMAINING.name) }
    val phaseScope = PhaseScope.entries.firstOrNull { it.name == phaseScopeName } ?: PhaseScope.FULL_REMAINING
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
            title = { Text("Professions (1–300)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                    phaseScopeName = PhaseScope.FULL_REMAINING.name
                    viewModel.selectProfession(id)
                },
            )
            if (profession != null) {
                SkillLevelBar(
                    professionId = profession.id,
                    skillLevel = state.skillLevel,
                    onSkillLevel = viewModel::setSkillLevel,
                )
            }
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
                        phaseScope = phaseScope,
                        onPhaseScope = { phaseScopeName = it.name },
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
internal fun ProfessionSectionSwitcher(
    section: ProfessionSection,
    onSelect: (ProfessionSection) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .height(40.dp)
            .clip(PillShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SectionPill(
            label = "Crafting (8)",
            selected = section == ProfessionSection.CRAFTING,
            modifier = Modifier.weight(1f).fillMaxHeight(),
            onClick = { onSelect(ProfessionSection.CRAFTING) },
        )
        SectionPill(
            label = "Gathering (4)",
            selected = section == ProfessionSection.GATHERING,
            modifier = Modifier.weight(1f).fillMaxHeight(),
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
        shape = PillShape,
        color = if (selected) Gold else Color.Transparent,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                label,
                color = if (selected) Color(0xFF2A210F) else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun ProfessionDropdown(
    professions: List<dev.gabs.foreverahwatcher.domain.Profession>,
    selectedId: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val selected = professions.firstOrNull { it.id == selectedId }
    val (primary, secondary) = groupedCraftingChoices(professions)
    val matCount = selected?.brackets?.sumOf { it.mats.size } ?: 0
    Column(
        Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            onClick = onToggle,
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp, max = 64.dp)
                .border(
                    width = if (expanded) 1.5.dp else 1.dp,
                    color = if (expanded) Gold else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(16.dp),
                ),
        ) {
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProfessionIcon(selectedId)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            selected?.name ?: "Choose a profession",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (selected != null) {
                            CompactTag(
                                text = if (selected.id in listOf("cooking", "first_aid")) "Secondary" else "Primary",
                                color = Gold,
                            )
                        }
                    }
                    Text(
                        if (matCount > 0) "1–300 · Forever route · $matCount mats" else "1–300 · Forever route · 8 professions",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
            ) {
                Column(Modifier.padding(vertical = 6.dp)) {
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
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
        )
        Text("$count", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    choices.forEach { choice ->
        val selected = choice.id == selectedId
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { onSelect(choice.id) }
                .background(if (selected) Gold.copy(alpha = 0.10f) else Color.Transparent)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProfessionIcon(choice.id)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        choice.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (choice.isNew) {
                        CompactTag(text = "NEW", color = CheapGreen)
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
    phaseScope: PhaseScope,
    onPhaseScope: (PhaseScope) -> Unit,
) {
    val buyNow = buyNowCount(plan)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 24.dp),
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
            SummaryCard(
                plan = plan,
                window = state.medianWindow,
                skillLevel = state.skillLevel,
                phaseScope = phaseScope,
                onPhaseScope = onPhaseScope,
                onOpenDip = viewModel::openProfessionItem,
            )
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
                    skillLevel = state.skillLevel,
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
                            compact = true,
                        )
                    }
                }
                items(visible, key = { "${it.bracketId}-${it.mat.itemId}" }) { row ->
                    MatRow(
                        row = row,
                        partial = bracket.progress == BracketProgress.PARTIAL,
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
internal fun SkillLevelBar(
    professionId: String,
    skillLevel: Int,
    onSkillLevel: (Int) -> Unit,
) {
    val focusManager = LocalFocusManager.current
    var draft by remember(professionId) { mutableStateOf(skillLevel.toString()) }
    var focused by remember(professionId) { mutableStateOf(false) }
    LaunchedEffect(skillLevel, professionId, focused) {
        if (!focused) draft = skillLevel.toString()
    }
    fun commit(raw: String) {
        val parsed = raw.toIntOrNull()
        if (parsed != null) onSkillLevel(clampSkillLevel(parsed))
        else onSkillLevel(skillLevel)
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .then(
                if (skillLevel > 1) {
                    Modifier.border(1.dp, Gold.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                } else {
                    Modifier
                },
            ),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Column(Modifier.width(64.dp)) {
                Text(
                    "CURRENT",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 8.sp,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    "SKILL LEVEL",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 8.sp,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            SkillStepButton("−5") {
                val next = clampSkillLevel(skillLevel - 5)
                draft = next.toString()
                onSkillLevel(next)
            }
            SkillLevelField(
                value = draft,
                focused = focused,
                onValueChange = { raw ->
                    val digits = raw.filter { it.isDigit() }.take(3)
                    draft = digits
                    val parsed = digits.toIntOrNull()
                    if (parsed != null && parsed in MIN_SKILL_LEVEL..MAX_SKILL_LEVEL) {
                        onSkillLevel(parsed)
                    }
                },
                onFocusChanged = { isFocused ->
                    focused = isFocused
                    if (!isFocused) {
                        if (draft.isBlank()) {
                            draft = skillLevel.toString()
                        } else {
                            commit(draft)
                            draft = clampSkillLevel(draft.toIntOrNull() ?: skillLevel).toString()
                        }
                    }
                },
                onDone = {
                    commit(draft)
                    focusManager.clearFocus()
                },
            )
            SkillStepButton("+5") {
                val next = clampSkillLevel(skillLevel + 5)
                draft = next.toString()
                onSkillLevel(next)
            }
            if (skillLevel > 1) {
                CompactAction(
                    label = "Reset",
                    onClick = {
                        draft = DEFAULT_SKILL_LEVEL.toString()
                        onSkillLevel(DEFAULT_SKILL_LEVEL)
                    },
                )
            }
            Spacer(Modifier.weight(1f))
            Surface(shape = PillShape, color = Gold.copy(alpha = 0.18f)) {
                Text(
                    "$skillLevel → 300",
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                    color = Gold,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun SkillLevelField(
    value: String,
    focused: Boolean,
    onValueChange: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    onDone: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .width(52.dp)
            .height(36.dp),
        shape = CompactShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, if (focused) Gold else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxSize()
                .onFocusChanged { onFocusChanged(it.isFocused) }
                .padding(horizontal = 4.dp),
            singleLine = true,
            textStyle = TextStyle(
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            ),
            cursorBrush = SolidColor(Gold),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            decorationBox = { inner ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    inner()
                }
            },
        )
    }
}

@Composable
private fun SkillStepButton(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .height(32.dp)
            .widthIn(min = 30.dp),
        shape = CompactShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Box(Modifier.padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun CompactAction(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.height(32.dp),
        shape = CompactShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Box(Modifier.padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun SummaryCard(
    plan: ProfessionPlan,
    window: MedianWindow,
    skillLevel: Int,
    phaseScope: PhaseScope,
    onPhaseScope: (PhaseScope) -> Unit,
    onOpenDip: (Long, String) -> Unit,
) {
    val cash = cashBackForScope(plan, phaseScope)
    val savings = savingsForScope(plan, phaseScope)
    val scopeLabel = scopeSummaryLabel(phaseScope, skillLevel)
    val costTitle = if (phaseScope == PhaseScope.FULL_REMAINING && skillLevel > 1) {
        "Remaining cost · $scopeLabel"
    } else {
        "Total material cost · $scopeLabel"
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PhaseScopePills(
                plan = plan,
                skillLevel = skillLevel,
                selected = phaseScope,
                onSelect = onPhaseScope,
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        costTitle.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        formatCopper(cash.materialCostCopper),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        savingsLabel(savings, window.label),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (savings >= 0L) CheapGreen else Color(0xFFF87171),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                VerdictPill(verdictLabel(plan.verdict, plan.cheapCount), plan.verdict)
            }
            CashBackRows(cash)
            val progress = if (plan.matCount == 0) 0f else plan.ownedCount.toFloat() / plan.matCount.toFloat()
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(4.dp).clip(PillShape))
            Text(
                "Owned ${plan.ownedCount} / ${plan.matCount} mats",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            if (plan.bestDips.isNotEmpty()) {
                Text("Best dips right now", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    plan.bestDips.forEach { dip ->
                        val color = if (dip.band == PriceBand.OPPORTUNITY) OpportunityPurple else CheapGreen
                        Surface(
                            modifier = Modifier.clip(PillShape).clickable {
                                onOpenDip(dip.mat.itemId, dip.mat.name)
                            },
                            color = color.copy(alpha = 0.18f),
                            shape = PillShape,
                        ) {
                            Text(
                                "${dip.mat.name} ${formatSignedPercent(dip.deltaPct)}",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                color = color,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
            PhaseBreakdownRow(
                plan = plan,
                selected = phaseScope,
                onSelect = onPhaseScope,
            )
        }
    }
}

@Composable
private fun PhaseScopePills(
    plan: ProfessionPlan,
    skillLevel: Int,
    selected: PhaseScope,
    onSelect: (PhaseScope) -> Unit,
) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PhasePill(
            label = remainingRangeLabel(skillLevel),
            selected = selected == PhaseScope.FULL_REMAINING,
            completed = false,
            onClick = { onSelect(PhaseScope.FULL_REMAINING) },
        )
        SKILL_PHASES.forEach { phase ->
            val scope = phaseScopeFor(phase.id)
            val bracket = plan.brackets.firstOrNull { it.bracket.id == phase.id }
            val completed = bracket?.progress == BracketProgress.COMPLETED
            PhasePill(
                label = phasePillLabel(phase, skillLevel),
                selected = selected == scope,
                completed = completed,
                onClick = { onSelect(scope) },
            )
        }
    }
}

@Composable
private fun PhasePill(
    label: String,
    selected: Boolean,
    completed: Boolean,
    onClick: () -> Unit,
) {
    val muted = completed && !selected
    Surface(
        onClick = onClick,
        modifier = Modifier.height(32.dp),
        shape = PillShape,
        color = when {
            selected -> Gold
            completed -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            else -> MaterialTheme.colorScheme.surfaceVariant
        },
    ) {
        Box(Modifier.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
            Text(
                label,
                color = when {
                    selected -> Color(0xFF2A210F)
                    muted -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                textDecoration = if (completed) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun PhaseBreakdownRow(
    plan: ProfessionPlan,
    selected: PhaseScope,
    onSelect: (PhaseScope) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        plan.brackets.forEach { bracket ->
            PhaseTile(
                bracket = bracket,
                selected = selected == phaseScopeFor(bracket.bracket.id),
                modifier = Modifier.weight(1f),
                onClick = { onSelect(phaseScopeFor(bracket.bracket.id)) },
            )
        }
    }
}

@Composable
private fun PhaseTile(
    bracket: BracketPlan,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val cash = bracket.cashBack
    val border = when {
        selected -> Gold
        bracket.progress == BracketProgress.PARTIAL -> Gold.copy(alpha = 0.7f)
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    }
    Surface(
        onClick = onClick,
        modifier = modifier.border(1.dp, border, RoundedCornerShape(12.dp)),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) Gold.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                bracket.bracket.range.substringAfter("–").ifBlank { bracket.bracket.range },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                maxLines = 1,
                softWrap = false,
                color = if (bracket.progress == BracketProgress.COMPLETED) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
            when (bracket.progress) {
                BracketProgress.COMPLETED -> {
                    Text(
                        "Done ✓",
                        color = CheapGreen,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                BracketProgress.PARTIAL -> {
                    Text(
                        remainingPercentLabel(bracket.remainingFraction),
                        color = Gold,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "~${formatCopper(bracket.remainingCopper)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        formatNetCost(cash.ahNetCopper),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (cash.ahProfit) CheapGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                BracketProgress.FULL -> {
                    Text(
                        formatCopper(bracket.remainingCopper),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "AH ${formatRecoveryPercent(cash.ahRecoveryPct)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        formatNetCost(cash.ahNetCopper),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (cash.ahProfit) CheapGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun CashBackRows(cash: CashBack) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CashBackMeter(
            label = "Sell crafts to Vendor",
            value = "${formatCopper(cash.vendorRecoveryCopper)} (${formatRecoveryPercent(cash.vendorRecoveryPct)} back)",
            fraction = recoveryFraction(cash.vendorRecoveryCopper, cash.materialCostCopper),
            color = Gold,
        )
        CashBackMeter(
            label = "Sell crafts on AH (−5% cut)",
            value = "${formatCopper(cash.ahRecoveryCopper)} (${formatRecoveryPercent(cash.ahRecoveryPct)} back)",
            fraction = recoveryFraction(cash.ahRecoveryCopper, cash.materialCostCopper),
            color = CheapGreen,
        )
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = CheapGreen.copy(alpha = 0.12f),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Est. net cost (AH)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        formatNetCost(cash.ahNetCopper),
                        color = if (cash.ahProfit) CheapGreen else MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        "Vendor ${formatNetCost(cash.vendorNetCopper)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (cash.vendorProfit) CheapGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun CashBackMeter(label: String, value: String, fraction: Float, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            Text(
                value,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
            )
        }
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(PillShape),
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
    }
}

private fun recoveryFraction(recoveryCopper: Long, materialCostCopper: Long): Float {
    if (materialCostCopper <= 0L) return 0f
    return (recoveryCopper.toFloat() / materialCostCopper.toFloat()).coerceIn(0f, 1f)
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
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompactFilterChip("All", filter == ProfessionFilter.ALL) { onFilter(ProfessionFilter.ALL) }
            CompactFilterChip("Buy now ($buyNow)", filter == ProfessionFilter.BUY_NOW) { onFilter(ProfessionFilter.BUY_NOW) }
            CompactFilterChip("Remaining", filter == ProfessionFilter.REMAINING) { onFilter(ProfessionFilter.REMAINING) }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("vs", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            MedianWindow.entries.forEach { option ->
                CompactFilterChip(option.label, window == option) { onWindow(option) }
            }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ColorKeyDot(PriceBand.OPPORTUNITY, "≤−40% Opp")
            ColorKeyDot(PriceBand.CHEAP, "Cheap")
            ColorKeyDot(PriceBand.FAIR, "Fair")
            ColorKeyDot(PriceBand.HIGH, "High")
        }
    }
}

@Composable
private fun CompactFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.height(32.dp),
        shape = PillShape,
        color = if (selected) Gold else MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            Text(
                label,
                color = if (selected) Color(0xFF2A210F) else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun BracketHeader(
    plan: BracketPlan,
    skillLevel: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val band = classifyPriceBand(
        plan.remainingCopper.takeIf { plan.medianRemainingCopper > 0L },
        plan.medianRemainingCopper.takeIf { it > 0L },
    )
    val cash = plan.cashBack
    val completed = plan.progress == BracketProgress.COMPLETED
    val partial = plan.progress == BracketProgress.PARTIAL
    val phase = skillPhase(plan.bracket.id)
    Card(
        Modifier
            .fillMaxWidth()
            .alpha(if (completed) 0.62f else 1f)
            .then(
                if (partial) Modifier.border(1.5.dp, Gold, RoundedCornerShape(12.dp)) else Modifier,
            )
            .clickable(onClick = onToggle),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        "${plan.bracket.range} · ${plan.bracket.tier}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (completed) "Skill ${phase?.max ?: ""} reached" else "${formatCopper(plan.remainingCopper)} remaining",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (completed) {
                    CompactTag(text = "DONE", color = CheapGreen)
                } else if (partial && phase != null) {
                    CompactTag(
                        text = partialPhaseBadge(skillLevel, phase.max, plan.remainingFraction),
                        color = Gold,
                    )
                } else {
                    Text(
                        formatSignedPercent(plan.deltaPct),
                        color = priceBandColor(band),
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Spacer(Modifier.width(6.dp))
                    VerdictPill(bracketVerdictLabel(plan.verdict), plan.verdict)
                }
                Icon(
                    if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Vendor ${formatRecoveryPercent(cash.vendorRecoveryPct)} · AH ${formatRecoveryPercent(cash.ahRecoveryPct)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                Text(
                    formatNetCost(cash.ahNetCopper),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (cash.ahProfit) CheapGreen else MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Text(
                "${plan.ownedCount} of ${plan.mats.size} owned · ${plan.opportunityCount} opp · ${plan.cheapCount} cheap · ${plan.highCount} high",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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
    partial: Boolean,
    watched: Boolean,
    iconUrl: String,
    onOwned: (Boolean) -> Unit,
    onOpen: () -> Unit,
    onWatch: () -> Unit,
) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Row(
            Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = row.owned, onCheckedChange = onOwned)
            AsyncImage(
                model = iconUrl,
                contentDescription = row.mat.name,
                modifier = Modifier.size(36.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                contentScale = ContentScale.Crop,
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                val shownQty = if (partial && !row.owned) row.remainingQuantity else row.mat.quantity
                Text(
                    "×$shownQty ${row.mat.name}",
                    style = MaterialTheme.typography.titleSmall,
                    textDecoration = if (row.owned) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (partial && !row.owned && row.remainingQuantity != row.mat.quantity) {
                    Text(
                        "of ${row.mat.quantity}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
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
                    val total = if (shownQty > 1 && row.stackCopper != null) " · ${formatCopper(row.stackCopper)}" else ""
                    CompactTag(text = "Vendor · $unit$total", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    val unit = row.unitCopper?.let(::formatCopper) ?: "Not listed"
                    val pct = formatSignedPercent(row.deltaPct)
                    Text(
                        if (pct.isBlank()) unit else "$unit $pct",
                        color = if (row.band == PriceBand.UNKNOWN) MaterialTheme.colorScheme.onSurface else priceBandColor(row.band),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (row.stackCopper != null) {
                        Text(
                            "Stack ${formatCopper(row.stackCopper)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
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
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    IconButton(onClick = onWatch, modifier = Modifier.size(36.dp)) {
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
    CompactTag(text = label, color = color)
}

@Composable
private fun CompactTag(text: String, color: Color) {
    Surface(shape = PillShape, color = color.copy(alpha = 0.18f)) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            color = color,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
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
