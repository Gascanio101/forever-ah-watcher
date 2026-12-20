package dev.gabs.foreverahwatcher.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.gabs.foreverahwatcher.domain.HouseFaction
import dev.gabs.foreverahwatcher.domain.TrainerSpot
import dev.gabs.foreverahwatcher.domain.gatheringChoices
import dev.gabs.foreverahwatcher.domain.gatheringFaction
import dev.gabs.foreverahwatcher.domain.gatheringUnlocks
import dev.gabs.foreverahwatcher.domain.houseFaction
import dev.gabs.foreverahwatcher.domain.professionDisplayName
import dev.gabs.foreverahwatcher.domain.professionSubtitle

private val Gold = Color(0xFFE0B15A)

@Composable
fun GatheringBody(
    state: UiState,
    viewModel: WatchlistViewModel,
    onOpenMap: (TrainerSpot) -> Unit,
) {
    val houseFaction = houseFaction(state.house)
    val faction = gatheringFaction(houseFaction, state.gatheringFactionOverride)
    val unlocks = gatheringUnlocks(state.trainers, state.selectedGatheringId)
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            gatheringChoices().forEach { choice ->
                FilterChip(
                    selected = choice.id == state.selectedGatheringId,
                    onClick = { viewModel.selectGathering(choice.id) },
                    label = { Text(choice.name) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Gold,
                        selectedLabelColor = Color(0xFF2A210F),
                    ),
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${professionDisplayName(state.selectedGatheringId)} trainers",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FactionSwitchPill(
                    label = "Alliance",
                    selected = faction == HouseFaction.ALLIANCE,
                    onClick = { viewModel.selectGatheringFaction(HouseFaction.ALLIANCE) },
                )
                FactionSwitchPill(
                    label = "Horde",
                    selected = faction == HouseFaction.HORDE,
                    onClick = { viewModel.selectGatheringFaction(HouseFaction.HORDE) },
                )
            }
        }
        Text(
            professionSubtitle(state.selectedGatheringId) +
                ". Herbalism, Mining & Skinning capital city trainers teach all ranks 1–300. Fishing uses a vendor book (150) & quest (225).",
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (unlocks.isEmpty()) {
            Text(
                "Trainer locations are unavailable.",
                modifier = Modifier.padding(24.dp),
                style = MaterialTheme.typography.titleMedium,
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(unlocks, key = { "${it.professionId}-${it.bracketId}" }) { unlock ->
                    TrainerUnlockCard(
                        unlock = unlock,
                        houseFaction = faction,
                        neutralChoice = faction,
                        onNeutralChoice = {},
                        onOpenMap = onOpenMap,
                    )
                }
            }
        }
    }
}

@Composable
private fun FactionSwitchPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) Color(0xFF1E3A5F) else MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Text(
            label.uppercase(),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            color = if (selected) Color(0xFF93C5FD) else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
