package dev.gabs.foreverahwatcher.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import dev.gabs.foreverahwatcher.domain.HouseFaction
import dev.gabs.foreverahwatcher.domain.TrainerSpot
import dev.gabs.foreverahwatcher.domain.TrainerUnlock
import dev.gabs.foreverahwatcher.domain.pinFraction
import dev.gabs.foreverahwatcher.domain.rankLabel
import dev.gabs.foreverahwatcher.domain.selectTrainerSpot
import dev.gabs.foreverahwatcher.domain.showsFactionToggle
import dev.gabs.foreverahwatcher.domain.trainerCoords
import dev.gabs.foreverahwatcher.domain.trainerPlace
import dev.gabs.foreverahwatcher.domain.unlockCaption
import dev.gabs.foreverahwatcher.domain.unlockKindLabel
import kotlin.math.roundToInt

private val Gold = Color(0xFFE0B15A)
private val PinRed = Color(0xFFE23B3B)

@Composable
fun TrainerUnlockCard(
    unlock: TrainerUnlock,
    houseFaction: HouseFaction,
    neutralChoice: HouseFaction,
    onNeutralChoice: (HouseFaction) -> Unit,
    onOpenMap: (TrainerSpot) -> Unit,
    rankCaption: String? = null,
    compact: Boolean = false,
) {
    val spot = selectTrainerSpot(unlock, houseFaction, neutralChoice) ?: return
    Card(Modifier.fillMaxWidth().clickable { onOpenMap(spot) }) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    if (compact) {
                        "${unlockCaption(unlock.thresholdLabel)} · ${spot.npcName}"
                    } else {
                        rankCaption ?: rankLabel(unlock.bracketId)
                    },
                    color = Gold,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (!compact) {
                    UnlockKindBadge(unlockKindLabel(spot.kind))
                }
                MapActionPill(onClick = { onOpenMap(spot) })
            }
            if (unlock.both != null && !compact) {
                FactionPill("Both factions")
            } else if (showsFactionToggle(unlock, houseFaction)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CompactFactionChip(
                        label = "Alliance",
                        selected = neutralChoice != HouseFaction.HORDE,
                        onClick = { onNeutralChoice(HouseFaction.ALLIANCE) },
                    )
                    CompactFactionChip(
                        label = "Horde",
                        selected = neutralChoice == HouseFaction.HORDE,
                        onClick = { onNeutralChoice(HouseFaction.HORDE) },
                    )
                }
            }
            if (compact) {
                Text(
                    "${trainerPlace(spot)} (${trainerCoords(spot)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Text(spot.npcName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${trainerPlace(spot)} (${trainerCoords(spot)})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!spot.note.isNullOrBlank()) {
                    Text(
                        spot.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TrainerMap(
                    spot = spot,
                    pulsing = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenMap(spot) },
                )
            }
        }
    }
}

@Composable
private fun MapActionPill(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.height(28.dp),
        shape = RoundedCornerShape(50),
        color = Gold.copy(alpha = 0.16f),
    ) {
        Box(Modifier.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
            Text(
                "Map ↗",
                color = Gold,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun CompactFactionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.height(28.dp),
        shape = RoundedCornerShape(50),
        color = if (selected) Gold else MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Box(Modifier.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
            Text(
                label,
                color = if (selected) Color(0xFF2A210F) else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
fun TrainerMapDialog(spot: TrainerSpot, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TrainerMap(
                    spot = spot,
                    pulsing = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(3f / 2f)
                        .clip(RoundedCornerShape(10.dp)),
                )
                Text(spot.npcName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(trainerPlace(spot), style = MaterialTheme.typography.bodyLarge)
                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceVariant) {
                    Text(
                        trainerCoords(spot),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                if (!spot.note.isNullOrBlank()) {
                    Text(
                        spot.note,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text("Close")
                }
            }
        }
    }
}

@Composable
private fun TrainerMap(spot: TrainerSpot, pulsing: Boolean, modifier: Modifier) {
    val density = LocalDensity.current
    val pinSize = if (pulsing) 22.dp else 14.dp
    val pinPx = with(density) { pinSize.toPx() }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
        AsyncImage(
            model = spot.mapUrl,
            contentDescription = "${spot.zone} map",
            modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.FillBounds,
        )
        BoxWithConstraints(Modifier.matchParentSize()) {
            val x = constraints.maxWidth * pinFraction(spot.x)
            val y = constraints.maxHeight * pinFraction(spot.y)
            MapPin(
                pulsing = pulsing,
                modifier = Modifier
                    .size(pinSize)
                    .offset {
                        IntOffset(
                            (x - pinPx / 2f).roundToInt(),
                            (y - pinPx / 2f).roundToInt(),
                        )
                    },
            )
        }
    }
}

@Composable
private fun MapPin(pulsing: Boolean, modifier: Modifier) {
    val pulse = if (pulsing) {
        val transition = rememberInfiniteTransition(label = "trainer-pin")
        val value by transition.animateFloat(
            initialValue = 0.72f,
            targetValue = 1.18f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
            label = "trainer-pin-scale",
        )
        value
    } else {
        1f
    }
    Canvas(modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension / 2f
        drawCircle(Gold.copy(alpha = 0.35f), radius = radius * pulse, center = center)
        drawCircle(Gold, radius = radius * 0.62f, center = center)
        drawCircle(PinRed, radius = radius * 0.34f, center = center)
    }
}

@Composable
private fun FactionPill(label: String) {
    Surface(shape = RoundedCornerShape(50), color = Gold.copy(alpha = 0.16f)) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            color = Gold,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
internal fun UnlockKindBadge(label: String) {
    Surface(shape = RoundedCornerShape(50), color = Gold.copy(alpha = 0.16f)) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            color = Gold,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
        )
    }
}
