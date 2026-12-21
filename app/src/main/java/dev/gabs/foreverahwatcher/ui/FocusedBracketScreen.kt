package dev.gabs.foreverahwatcher.ui

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import dev.gabs.foreverahwatcher.domain.BracketGuideSection
import dev.gabs.foreverahwatcher.domain.BracketPlan
import dev.gabs.foreverahwatcher.domain.BracketProgress
import dev.gabs.foreverahwatcher.domain.CraftSourceType
import dev.gabs.foreverahwatcher.domain.HouseFaction
import dev.gabs.foreverahwatcher.domain.ProfessionCraft
import dev.gabs.foreverahwatcher.domain.ProfessionRecipe
import dev.gabs.foreverahwatcher.domain.RecipeSource
import dev.gabs.foreverahwatcher.domain.RecipeSourceType
import dev.gabs.foreverahwatcher.domain.TrainerSpot
import dev.gabs.foreverahwatcher.domain.TrainerUnlock
import dev.gabs.foreverahwatcher.domain.bracketGuideChipLabel
import dev.gabs.foreverahwatcher.domain.bracketGuideChips
import dev.gabs.foreverahwatcher.domain.CraftTap
import dev.gabs.foreverahwatcher.domain.craftInitials
import dev.gabs.foreverahwatcher.domain.craftSourceLabel
import dev.gabs.foreverahwatcher.domain.craftTap
import dev.gabs.foreverahwatcher.domain.filterBracketMats
import dev.gabs.foreverahwatcher.domain.focusedBracketCostPill
import dev.gabs.foreverahwatcher.domain.focusedBracketSubtitle
import dev.gabs.foreverahwatcher.domain.focusedBracketTitle
import dev.gabs.foreverahwatcher.domain.ProfessionFilter
import dev.gabs.foreverahwatcher.domain.recipeFactionLabel
import dev.gabs.foreverahwatcher.domain.recipeSourceLabel
import dev.gabs.foreverahwatcher.domain.recipeSourcePlace
import dev.gabs.foreverahwatcher.domain.scaledCraftQuantity
import dev.gabs.foreverahwatcher.domain.showsBracketSection
import dev.gabs.foreverahwatcher.domain.toTrainerSpot

private val Gold = Color(0xFFE0B15A)
private val AllianceBlue = Color(0xFF93C5FD)
private val HordeRed = Color(0xFFFCA5A5)
private val PillShape = RoundedCornerShape(50)

@Composable
internal fun FocusedBracketGuide(
    professionName: String,
    plan: BracketPlan,
    @Suppress("UNUSED_PARAMETER") skillLevel: Int,
    section: BracketGuideSection,
    trainer: TrainerUnlock?,
    houseFaction: HouseFaction,
    neutralChoice: HouseFaction,
    watchedIds: Set<Long>,
    professionFilter: ProfessionFilter,
    iconUrl: (Long) -> String,
    onBack: () -> Unit,
    onSection: (BracketGuideSection) -> Unit,
    onNeutralChoice: (HouseFaction) -> Unit,
    onOpenMap: (TrainerSpot) -> Unit,
    onOwned: (Long, Boolean) -> Unit,
    onOpenItem: (Long, String) -> Unit,
    onWatch: (Long, String) -> Unit,
) {
    val hasRecipes = plan.bracket.recipes.isNotEmpty()
    val chips = bracketGuideChips(hasRecipes)
    val selected = if (section == BracketGuideSection.RECIPES && !hasRecipes) BracketGuideSection.ALL else section
    val uriHandler = LocalUriHandler.current
    var craftInfo by remember { mutableStateOf<CraftTap.CraftInfo?>(null) }
    Column(Modifier.fillMaxSize()) {
        FocusedBracketTopBar(
            title = focusedBracketTitle(professionName, plan.bracket.range),
            subtitle = focusedBracketSubtitle(plan.bracket.tier),
            costPill = focusedBracketCostPill(plan.remainingCopper, plan.cashBack.ahRecoveryPct),
            onBack = onBack,
        )
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            chips.forEach { chip ->
                GuideChip(
                    label = bracketGuideChipLabel(chip),
                    selected = selected == chip,
                    onClick = { onSection(chip) },
                )
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (showsBracketSection(selected, BracketGuideSection.CRAFTS)) {
                item(key = "crafts-header") {
                    SectionHeader(
                        title = "ITEMS TO CRAFT",
                        trailing = "${plan.bracket.crafts.size} steps · tap an item for prices",
                    )
                }
                items(plan.bracket.crafts, key = { "craft-${it.skillRange}-${it.name}" }) { craft ->
                    CraftStepRow(
                        craft = craft,
                        quantity = scaledCraftQuantity(craft.quantity, plan.remainingFraction, plan.progress),
                        iconUrl = craft.itemId?.let(iconUrl),
                        onOpenWowhead = { openExternal(uriHandler, craft.wowheadUrl) },
                        onOpen = {
                            when (val tap = craftTap(craft)) {
                                is CraftTap.ItemDetail -> onOpenItem(tap.itemId, tap.name)
                                is CraftTap.CraftInfo -> craftInfo = tap
                            }
                        },
                    )
                }
                if (plan.bracket.recipesSummary.isNotBlank() && selected == BracketGuideSection.ALL) {
                    item(key = "crafts-note") {
                        Text(
                            plan.bracket.recipesSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (hasRecipes && showsBracketSection(selected, BracketGuideSection.RECIPES)) {
                item(key = "recipes-header") {
                    SectionHeader(
                        title = "REQUIRED RECIPES",
                        trailing = "${plan.bracket.recipes.size} recipes",
                    )
                }
                plan.bracket.recipes.forEach { recipe ->
                    item(key = "recipe-${recipe.name}") {
                        RecipeGuideBlock(
                            recipe = recipe,
                            onOpenWowhead = { openExternal(uriHandler, recipe.wowheadUrl) },
                            onOpenMap = onOpenMap,
                        )
                    }
                }
            }
            if (showsBracketSection(selected, BracketGuideSection.MATERIALS)) {
                val visible = filterBracketMats(plan, professionFilter).ifEmpty { plan.mats }
                item(key = "mats-header") {
                    SectionHeader(
                        title = "MATERIALS NEEDED",
                        trailing = "${visible.size} of ${plan.mats.size} shown",
                    )
                }
                items(visible, key = { "mat-${it.bracketId}-${it.mat.itemId}" }) { row ->
                    MatRow(
                        row = row,
                        partial = plan.progress == BracketProgress.PARTIAL,
                        watched = row.mat.itemId in watchedIds,
                        iconUrl = iconUrl(row.mat.itemId),
                        onOwned = { onOwned(row.mat.itemId, it) },
                        onOpen = { onOpenItem(row.mat.itemId, row.mat.name) },
                        onWatch = { onWatch(row.mat.itemId, row.mat.name) },
                    )
                }
            }
            if (showsBracketSection(selected, BracketGuideSection.TRAINER)) {
                item(key = "trainer-header") {
                    SectionHeader(title = "TIER TRAINER", trailing = plan.bracket.tier)
                }
                item(key = "trainer-card") {
                    if (trainer != null) {
                        TrainerUnlockCard(
                            unlock = trainer,
                            houseFaction = houseFaction,
                            neutralChoice = neutralChoice,
                            onNeutralChoice = onNeutralChoice,
                            onOpenMap = onOpenMap,
                        )
                    } else {
                        Card(Modifier.fillMaxWidth()) {
                            Text(
                                "Apprentice trainers are in the starting cities. Journeyman unlocks at 75.",
                                modifier = Modifier.padding(12.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
    val info = craftInfo
    if (info != null) {
        AlertDialog(
            onDismissRequest = { craftInfo = null },
            title = { Text(info.name) },
            text = {
                Text(
                    buildString {
                        if (info.spellOnly) {
                            append("This craft is a spell or enchant, so it has no auction-house item to open.")
                            if (info.spellId != null) append(" Spell ${info.spellId}.")
                        } else {
                            append("This craft has no auction-house item to open.")
                        }
                        if (info.matsSummary.isNotBlank()) append(" ${info.matsSummary}.")
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        openExternal(uriHandler, info.wowheadUrl)
                        craftInfo = null
                    },
                ) { Text("Wowhead ↗") }
            },
            dismissButton = {
                TextButton(onClick = { craftInfo = null }) { Text("Close") }
            },
        )
    }
}

@Composable
private fun FocusedBracketTopBar(
    title: String,
    subtitle: String,
    costPill: String,
    onBack: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to professions", tint = Gold)
        }
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Surface(shape = PillShape, color = Gold.copy(alpha = 0.16f), modifier = Modifier.height(28.dp)) {
            Box(Modifier.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                Text(
                    costPill,
                    color = Gold,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun GuideChip(label: String, selected: Boolean, onClick: () -> Unit) {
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
private fun SectionHeader(title: String, trailing: String) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = Gold,
            maxLines = 1,
            softWrap = false,
        )
        Text(
            trailing,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun CraftStepRow(
    craft: ProfessionCraft,
    quantity: Int,
    iconUrl: String?,
    onOpenWowhead: () -> Unit,
    onOpen: () -> Unit = onOpenWowhead,
) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.height(28.dp),
            ) {
                Box(Modifier.padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
                    Text(
                        craft.skillRange,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            CraftIcon(name = craft.name, iconUrl = iconUrl)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "×$quantity ${craft.name}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 6.dp),
                    )
                    ExternalLinkButton(onClick = onOpenWowhead)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SourceBadge(
                        text = craftSourceLabel(craft.sourceType),
                        color = if (craft.sourceType == CraftSourceType.RECIPE) Gold else Color(0xFF86EFAC),
                    )
                    Text(
                        craft.matsSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun CraftIcon(name: String, iconUrl: String?) {
    Box(
        Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (!iconUrl.isNullOrBlank()) {
            AsyncImage(
                model = iconUrl,
                contentDescription = name,
                modifier = Modifier.size(32.dp),
                contentScale = ContentScale.Crop,
            )
        } else {
            Text(
                craftInitials(name),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = Gold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
internal fun RecipeGuideBlock(
    recipe: ProfessionRecipe,
    onOpenWowhead: () -> Unit,
    onOpenMap: (TrainerSpot) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    recipe.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val teaches = buildString {
                    if (recipe.teaches.isNotBlank()) append("Teaches ${recipe.teaches}")
                    if (recipe.skillRange.isNotBlank()) {
                        if (isNotEmpty()) append(" · ")
                        append(recipe.skillRange)
                    }
                }
                if (teaches.isNotBlank()) {
                    Text(
                        teaches,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (recipe.wowheadUrl.isNotBlank()) {
                ExternalLinkButton(onClick = onOpenWowhead)
            }
        }
        recipe.sources.forEach { source ->
            RecipeSourceCard(
                source = source,
                recipeUrl = recipe.wowheadUrl,
                onOpenMap = onOpenMap,
            )
        }
    }
}

@Composable
internal fun RecipeSourceCard(
    source: RecipeSource,
    recipeUrl: String,
    onOpenMap: (TrainerSpot) -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val spot = source.toTrainerSpot()
    Card(
        Modifier
            .fillMaxWidth()
            .then(if (spot != null) Modifier.clickable { onOpenMap(spot) } else Modifier),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SourceBadge(text = recipeSourceLabel(source.type), color = Gold)
                recipeFactionLabel(source.faction)?.let { faction ->
                    SourceBadge(
                        text = faction,
                        color = if (faction == "HORDE") HordeRed else AllianceBlue,
                    )
                }
                Spacer(Modifier.weight(1f))
                when {
                    spot != null -> MapActionPill(onClick = { onOpenMap(spot) })
                    source.type == RecipeSourceType.AH && recipeUrl.isNotBlank() -> {
                        Surface(
                            onClick = { openExternal(uriHandler, recipeUrl) },
                            modifier = Modifier.height(28.dp),
                            shape = PillShape,
                            color = Gold.copy(alpha = 0.16f),
                        ) {
                            Box(Modifier.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    "Prices ↗",
                                    color = Gold,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }
            Text(
                source.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            recipeSourcePlace(source)?.let { place ->
                Text(
                    place,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!source.note.isNullOrBlank()) {
                Text(
                    source.note,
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
private fun SourceBadge(text: String, color: Color) {
    Surface(shape = PillShape, color = color.copy(alpha = 0.16f)) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            color = color,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun ExternalLinkButton(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.height(28.dp),
        shape = PillShape,
        color = Gold.copy(alpha = 0.16f),
    ) {
        Box(Modifier.padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
            Text(
                "↗",
                color = Gold,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

private fun openExternal(uriHandler: androidx.compose.ui.platform.UriHandler, url: String) {
    if (url.isBlank()) return
    runCatching { uriHandler.openUri(url) }
}
