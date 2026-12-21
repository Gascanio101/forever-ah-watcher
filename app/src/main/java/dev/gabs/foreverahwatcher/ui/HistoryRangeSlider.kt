package dev.gabs.foreverahwatcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.gabs.foreverahwatcher.domain.CHART_SLIDER_WIDTH_FRACTION
import dev.gabs.foreverahwatcher.domain.sliderFromWindowStart
import dev.gabs.foreverahwatcher.domain.sliderWindow

const val HISTORY_SLIDER_TAG = "history-range-slider"
const val HISTORY_SLIDER_WINDOW_TAG = "history-range-window"

@Composable
fun HistoryRangeSlider(
    slider: Float,
    visibleFraction: Float,
    onSliderChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val rest = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val window = sliderWindow(slider, visibleFraction)
    Box(
        modifier = modifier.fillMaxWidth().height(36.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth(CHART_SLIDER_WIDTH_FRACTION)
                .height(28.dp)
                .testTag(HISTORY_SLIDER_TAG)
                .semantics { contentDescription = "Price history range" }
                .pointerInput(visibleFraction) {
                    fun updateAt(x: Float) {
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        val visible = visibleFraction.coerceIn(0.05f, 1f)
                        val start = ((x / width) - visible / 2f).coerceIn(0f, 1f - visible)
                        onSliderChange(sliderFromWindowStart(start, visible))
                    }
                    detectTapGestures { offset -> updateAt(offset.x) }
                }
                .pointerInput(visibleFraction) {
                    fun updateAt(x: Float) {
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        val visible = visibleFraction.coerceIn(0.05f, 1f)
                        val start = ((x / width) - visible / 2f).coerceIn(0f, 1f - visible)
                        onSliderChange(sliderFromWindowStart(start, visible))
                    }
                    detectHorizontalDragGestures(
                        onDragStart = { offset -> updateAt(offset.x) },
                    ) { change, _ ->
                        change.consume()
                        updateAt(change.position.x)
                    }
                },
        ) {
            val trackHeight = 8.dp.toPx()
            val top = (size.height - trackHeight) / 2f
            val radius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
            drawRoundRect(
                color = rest,
                topLeft = Offset(0f, top),
                size = Size(size.width, trackHeight),
                cornerRadius = radius,
            )
            val windowLeft = window.start * size.width
            val windowWidth = (window.width * size.width).coerceAtLeast(trackHeight)
            drawRoundRect(
                color = accent,
                topLeft = Offset(windowLeft, top),
                size = Size(windowWidth.coerceAtMost(size.width - windowLeft), trackHeight),
                cornerRadius = radius,
            )
        }
        Box(
            Modifier
                .fillMaxWidth(CHART_SLIDER_WIDTH_FRACTION)
                .height(1.dp)
                .testTag(HISTORY_SLIDER_WINDOW_TAG),
        )
    }
}
