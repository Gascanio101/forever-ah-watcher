package dev.gabs.foreverahwatcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import dev.gabs.foreverahwatcher.domain.TrendDirection
import dev.gabs.foreverahwatcher.domain.TrendReading
import dev.gabs.foreverahwatcher.domain.TrendSteepness
import dev.gabs.foreverahwatcher.domain.trendLabel

@Composable
fun TrendArrow(reading: TrendReading, showLabel: Boolean = true) {
    val color = steepnessColor(reading.steepness)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(Modifier.size(22.dp)) {
            val path = Path()
            val up = reading.direction != TrendDirection.DOWN
            if (reading.direction == TrendDirection.FLAT) {
                path.moveTo(size.width * 0.12f, size.height * 0.55f)
                path.quadraticTo(size.width * 0.5f, size.height * 0.45f, size.width * 0.82f, size.height * 0.55f)
            } else if (up) {
                path.moveTo(size.width * 0.12f, size.height * 0.78f)
                path.quadraticTo(size.width * 0.42f, size.height * 0.72f, size.width * 0.78f, size.height * 0.22f)
            } else {
                path.moveTo(size.width * 0.12f, size.height * 0.22f)
                path.quadraticTo(size.width * 0.42f, size.height * 0.28f, size.width * 0.78f, size.height * 0.78f)
            }
            drawPath(path, color, style = Stroke(width = 3.2f, cap = StrokeCap.Round))
            val tipX = size.width * 0.78f
            val tipY = when (reading.direction) {
                TrendDirection.DOWN -> size.height * 0.78f
                TrendDirection.FLAT -> size.height * 0.55f
                TrendDirection.UP -> size.height * 0.22f
            }
            val head = Path()
            if (reading.direction == TrendDirection.DOWN) {
                head.moveTo(tipX - 6f, tipY - 7f)
                head.lineTo(tipX, tipY)
                head.lineTo(tipX + 2f, tipY - 8f)
            } else {
                head.moveTo(tipX - 7f, tipY + 2f)
                head.lineTo(tipX, tipY)
                head.lineTo(tipX - 1f, tipY + 8f)
            }
            drawPath(head, color, style = Stroke(width = 3.2f, cap = StrokeCap.Round))
        }
        if (showLabel) {
            Text(trendLabel(reading.direction), color = color, style = MaterialTheme.typography.bodySmall)
        }
    }
}

fun steepnessColor(steepness: TrendSteepness): Color {
    return when (steepness) {
        TrendSteepness.SLIGHT -> Color(0xFF4ADE80)
        TrendSteepness.MEDIUM -> Color(0xFFF59E0B)
        TrendSteepness.STEEP -> Color(0xFFF87171)
    }
}
