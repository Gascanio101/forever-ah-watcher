package dev.gabs.foreverahwatcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.sp
import dev.gabs.foreverahwatcher.domain.CraftBreakEven
import dev.gabs.foreverahwatcher.domain.MarginStepMode
import dev.gabs.foreverahwatcher.domain.SellTarget
import dev.gabs.foreverahwatcher.domain.formatCopper
import dev.gabs.foreverahwatcher.domain.formatSignedCopper

private val Gold = Color(0xFFE0B15A)
private val Green = Color(0xFF4ADE80)
private val CardBg = Color(0xFF161310)
private val PillShape = RoundedCornerShape(50)

@Composable
fun CraftBreakEvenCard(
    card: CraftBreakEven,
    stepMode: MarginStepMode,
    onSellTarget: (SellTarget) -> Unit,
    onStepMode: (MarginStepMode) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            color = if (card.liveAboveBreakEven) Color(0xFF3A1C1C) else Color(0xFF1C3A24),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                (if (card.liveAboveBreakEven) "⚠ " else "✓ ") + card.banner,
                modifier = Modifier.padding(12.dp),
                color = if (card.liveAboveBreakEven) MaterialTheme.colorScheme.error else Green,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Surface(color = CardBg, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Break-even & margin thresholds", fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Sell to", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TargetChip("Vendor", card.sellTarget == SellTarget.VENDOR) { onSellTarget(SellTarget.VENDOR) }
                    TargetChip("AH (−5%)", card.sellTarget == SellTarget.AH) { onSellTarget(SellTarget.AH) }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Steps", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TargetChip("5%", stepMode == MarginStepMode.FIVE) { onStepMode(MarginStepMode.FIVE) }
                    TargetChip("10%", stepMode == MarginStepMode.TEN) { onStepMode(MarginStepMode.TEN) }
                }
                Text(
                    "Revenue ${formatCopper(card.netRevenueCopper)} − vendor reagents ${formatCopper(card.vendorReagentCostCopper)} = max mat budget",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(Modifier.fillMaxWidth()) {
                    Text("Target", Modifier.weight(1.2f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Max total mat cost", Modifier.weight(1.3f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Max buy / unit", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                ThresholdRow(
                    label = "Break-even",
                    total = card.breakEvenTotalCopper,
                    perUnit = card.breakEvenPerUnitCopper,
                    beaten = card.livePrimaryUnitCopper != null && !card.liveAboveBreakEven,
                )
                card.steps.forEach { step ->
                    ThresholdRow(
                        label = "+${step.stepPct}%",
                        total = step.maxTotalMatCostCopper,
                        perUnit = step.maxBuyPerUnitCopper,
                        beaten = step.beaten,
                    )
                }
                val qty = card.primaryMat?.quantity ?: 1
                Text(
                    "${stepMode.shortLabel} mode shows ${card.steps.joinToString(" / ") { "+${it.stepPct}%" }}. Vendor mode: break-even ${formatCopper(card.breakEvenTotalCopper)} ÷ ${qty} = ${formatCopper(card.breakEvenPerUnitCopper)}/unit.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    SummaryMetric("Live mat cost", card.liveMatCostCopper?.let(::formatCopper) ?: "—")
                    SummaryMetric("Revenue", formatCopper(card.netRevenueCopper))
                    SummaryMetric(
                        "Net",
                        card.liveNetCopper?.let(::formatSignedCopper) ?: "—",
                        valueColor = if ((card.liveNetCopper ?: 0L) >= 0L) Green else MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun TargetChip(label: String, selected: Boolean, onClick: () -> Unit) {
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
private fun ThresholdRow(label: String, total: Long, perUnit: Long, beaten: Boolean) {
    val color = if (beaten) Green else MaterialTheme.colorScheme.onSurface
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1.2f), color = color, fontWeight = if (beaten) FontWeight.SemiBold else FontWeight.Normal)
        Text(formatCopper(total), Modifier.weight(1.3f), color = color)
        Text(formatCopper(perUnit), Modifier.weight(1f), color = color)
    }
}

@Composable
private fun SummaryMetric(label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, color = valueColor, fontWeight = FontWeight.SemiBold)
    }
}
