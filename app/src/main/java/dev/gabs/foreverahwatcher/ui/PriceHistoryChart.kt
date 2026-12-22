package dev.gabs.foreverahwatcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.gabs.foreverahwatcher.domain.ChartSample
import dev.gabs.foreverahwatcher.domain.DAYS_7_SEGMENT_HOURS
import dev.gabs.foreverahwatcher.domain.HOURS_24_SEGMENT_HOURS
import dev.gabs.foreverahwatcher.domain.HistoryRange
import dev.gabs.foreverahwatcher.domain.HistorySeries
import dev.gabs.foreverahwatcher.domain.PriceScale
import dev.gabs.foreverahwatcher.domain.TimeMark
import dev.gabs.foreverahwatcher.domain.CHART_SLIDER_LATEST
import dev.gabs.foreverahwatcher.domain.chartScrollPlan
import dev.gabs.foreverahwatcher.domain.chartTimeBounds
import dev.gabs.foreverahwatcher.domain.chartVisibleFraction
import dev.gabs.foreverahwatcher.domain.inspectAfterRelease
import dev.gabs.foreverahwatcher.domain.inspectWhileDragging
import dev.gabs.foreverahwatcher.domain.sliderToScrollPx
import dev.gabs.foreverahwatcher.domain.formatCopper
import dev.gabs.foreverahwatcher.domain.formatHistoryTick
import dev.gabs.foreverahwatcher.domain.historyTickTimes
import dev.gabs.foreverahwatcher.domain.nearestSampleIndex
import dev.gabs.foreverahwatcher.domain.placeAxisLabels
import dev.gabs.foreverahwatcher.domain.priceFraction
import dev.gabs.foreverahwatcher.domain.priceScale
import dev.gabs.foreverahwatcher.domain.priceTicks
import dev.gabs.foreverahwatcher.domain.segmentMarks
import dev.gabs.foreverahwatcher.domain.timeFraction
import java.time.ZoneId

private val Y_AXIS_WIDTH = 72.dp
private val PLOT_RIGHT = 8.dp
private val PLOT_TOP = 8.dp

/**
 * Reusable [Path] instances for the series drawing. Paths are reset and refilled in place so that
 * dragging/scrubbing does not allocate three new paths per Canvas frame.
 */
private class ChartPaths {
    val line = Path()
    val area = Path()
    val median = Path()

    fun reset() {
        line.reset()
        area.reset()
        median.reset()
    }
}

/**
 * Memoizes [TextLayoutResult]s per exact string for a fixed [style], so repeated axis labels
 * ("22", "00", "02", ... "22", copper ticks, date labels) are measured once instead of per frame.
 */
@Composable
private fun rememberLabelMeasurer(style: TextStyle): (String) -> TextLayoutResult {
    val measurer: TextMeasurer = rememberTextMeasurer()
    val cache = remember(style) { HashMap<String, TextLayoutResult>() }
    return remember(style, measurer) {
        val measure: (String) -> TextLayoutResult = { text ->
            cache.getOrPut(text) { measurer.measure(text, style) }
        }
        measure
    }
}

@Composable
fun PriceHistoryChart(
    samples: List<ChartSample>,
    series: HistorySeries,
    range: HistoryRange,
    targetCopper: Long?,
    selectedIndex: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val prices = remember(samples) { samples.map { it.price } }
    val scale = remember(prices, targetCopper) { priceScale(prices, targetCopper) } ?: return
    val bounds = remember(samples, series) { chartTimeBounds(samples, series) } ?: return
    if (range == HistoryRange.DAYS_30 || range == HistoryRange.ALL) {
        FixedPriceHistoryChart(
            samples = samples,
            range = range,
            scale = scale,
            startMs = bounds.first,
            endMs = bounds.second,
            targetCopper = targetCopper,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            modifier = modifier,
        )
    } else {
        SegmentPriceHistoryChart(
            samples = samples,
            range = range,
            scale = scale,
            startMs = bounds.first,
            endMs = bounds.second,
            targetCopper = targetCopper,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            modifier = modifier,
        )
    }
}

/** 30d and All: one screen wide. The price readout follows a finger drag. */
@Composable
private fun FixedPriceHistoryChart(
    samples: List<ChartSample>,
    range: HistoryRange,
    scale: PriceScale,
    startMs: Long,
    endMs: Long,
    targetCopper: Long?,
    selectedIndex: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier,
) {
    val line = MaterialTheme.colorScheme.primary
    val median = MaterialTheme.colorScheme.secondary
    val grid = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val targetColor = MaterialTheme.colorScheme.tertiary
    val labelStyle = TextStyle(color = labelColor, fontSize = 11.sp)
    val measureLabel = rememberLabelMeasurer(labelStyle)
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 10f)) }
    val paths = remember { ChartPaths() }
    val density = LocalDensity.current
    val zone = remember { ZoneId.systemDefault() }

    fun indexAt(x: Float, width: Float, left: Float, right: Float): Int? {
        val plot = (width - left - right).coerceAtLeast(1f)
        val fraction = ((x - left) / plot).coerceIn(0f, 1f)
        if (samples.size == 1 || endMs <= startMs) return nearestSampleIndex(samples, fraction)
        val epoch = startMs + ((endMs - startMs) * fraction).toLong()
        val sampleStart = samples.first().epochMs
        val sampleEnd = samples.last().epochMs
        val sampleFraction = if (sampleEnd <= sampleStart) {
            0.5f
        } else {
            ((epoch - sampleStart).toFloat() / (sampleEnd - sampleStart).toFloat()).coerceIn(0f, 1f)
        }
        return nearestSampleIndex(samples, sampleFraction)
    }

    Canvas(
        modifier
            .fillMaxSize()
            .pointerInput(samples, startMs, endMs) {
                fun selectAt(x: Float) {
                    val left = with(density) { Y_AXIS_WIDTH.toPx() }
                    val right = with(density) { PLOT_RIGHT.toPx() }
                    val index = indexAt(x, size.width.toFloat(), left, right)
                    onSelect(inspectWhileDragging(index).selectedIndex)
                }
                detectDragGestures(
                    onDragStart = { offset -> selectAt(offset.x) },
                    onDragEnd = { onSelect(inspectAfterRelease().selectedIndex) },
                    onDragCancel = { onSelect(inspectAfterRelease().selectedIndex) },
                ) { change, _ ->
                    change.consume()
                    selectAt(change.position.x)
                }
            },
    ) {
        val left = Y_AXIS_WIDTH.toPx()
        val right = PLOT_RIGHT.toPx()
        val top = PLOT_TOP.toPx()
        val bottom = 28.dp.toPx()
        val plotWidth = (size.width - left - right).coerceAtLeast(1f)
        val plotHeight = (size.height - top - bottom).coerceAtLeast(1f)

        fun xOf(epochMs: Long): Float = left + timeFraction(epochMs, startMs, endMs) * plotWidth
        fun yOf(price: Long): Float = top + (1f - priceFraction(price, scale)) * plotHeight

        priceTicks(scale).forEach { tick ->
            val y = yOf(tick)
            drawLine(grid, Offset(left, y), Offset(size.width - right, y), strokeWidth = 1f)
            val text = measureLabel(formatCopper(tick))
            drawText(
                textLayoutResult = text,
                topLeft = Offset(
                    (left - text.size.width - 6.dp.toPx()).coerceAtLeast(0f),
                    y - text.size.height / 2f,
                ),
            )
        }
        val ticks = historyTickTimes(startMs, endMs)
        val tickTexts = ticks.map { tick -> measureLabel(formatHistoryTick(tick, range, zone)) }
        val tickLefts = placeAxisLabels(
            centersPx = ticks.map(::xOf),
            widthsPx = tickTexts.map { it.size.width.toFloat() },
            minLeftPx = left,
            maxRightPx = size.width - right,
            minGapPx = 4.dp.toPx(),
        )
        tickTexts.forEachIndexed { index, text ->
            drawText(
                textLayoutResult = text,
                topLeft = Offset(tickLefts[index], size.height - bottom + 6.dp.toPx()),
            )
        }

        drawSeries(samples, paths, ::xOf, ::yOf, top + plotHeight, line, median)
        drawTarget(targetCopper, ::yOf, left, size.width - right, targetColor, dashEffect)
        drawSelection(samples, selectedIndex, ::xOf, ::yOf, top, top + plotHeight, line)
    }
}

@Composable
private fun SegmentPriceHistoryChart(
    samples: List<ChartSample>,
    range: HistoryRange,
    scale: PriceScale,
    startMs: Long,
    endMs: Long,
    targetCopper: Long?,
    selectedIndex: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier,
) {
    val zone = remember { ZoneId.systemDefault() }
    val segmentHours = if (range == HistoryRange.DAYS_7) DAYS_7_SEGMENT_HOURS else HOURS_24_SEGMENT_HOURS
    val marks = remember(startMs, endMs, segmentHours, zone) {
        segmentMarks(startMs, endMs, segmentHours, zone)
    }
    val bottom = if (range == HistoryRange.DAYS_7) 46.dp else 28.dp
    val hourStyle = TextStyle(color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
    val measureLabel = rememberLabelMeasurer(hourStyle)
    val density = LocalDensity.current
    val scroll = rememberScrollState()
    var slider by remember(range, startMs, endMs) { mutableFloatStateOf(CHART_SLIDER_LATEST) }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val viewportDp = (maxWidth - Y_AXIS_WIDTH).coerceAtLeast(1.dp)
        val viewportWidthPx = with(density) { viewportDp.toPx() }
        val labelMinPx = measureLabel("22").size.width + with(density) { 8.dp.toPx() }
        val plan = remember(range, startMs, endMs, viewportWidthPx, labelMinPx) {
            chartScrollPlan(
                range = range,
                startMs = startMs,
                endMs = endMs,
                viewportWidthPx = viewportWidthPx,
                hourLabelMinPx = labelMinPx,
            )
        }
        LaunchedEffect(range, startMs, endMs, plan.scrolls, slider) {
            if (plan.scrolls && scroll.maxValue > 0) {
                scroll.scrollTo(sliderToScrollPx(slider, scroll.maxValue))
            }
        }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.weight(1f).fillMaxWidth()) {
                YAxisLabels(scale = scale, bottom = bottom, modifier = Modifier.width(Y_AXIS_WIDTH).fillMaxHeight())
                val plotModifier = if (plan.scrolls) {
                    // Finger drags on the plot inspect prices. The slider below moves the viewport.
                    Modifier.weight(1f).fillMaxHeight().horizontalScroll(scroll, enabled = false)
                } else {
                    Modifier.weight(1f).fillMaxHeight()
                }
                Box(plotModifier) {
                    SegmentPlot(
                        samples = samples,
                        scale = scale,
                        startMs = startMs,
                        endMs = endMs,
                        marks = marks,
                        showDates = range == HistoryRange.DAYS_7,
                        bottom = bottom,
                        targetCopper = targetCopper,
                        selectedIndex = selectedIndex,
                        onSelect = onSelect,
                        modifier = if (plan.scrolls) {
                            Modifier
                                .width(with(density) { plan.plotWidthPx.toDp() })
                                .fillMaxHeight()
                        } else {
                            Modifier.fillMaxSize()
                        },
                    )
                }
            }
            if (plan.scrolls) {
                HistoryRangeSlider(
                    slider = slider,
                    visibleFraction = chartVisibleFraction(plan, with(density) { viewportDp.toPx() }),
                    onSliderChange = { slider = it },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun YAxisLabels(scale: PriceScale, bottom: Dp, modifier: Modifier) {
    val grid = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val labelStyle = TextStyle(color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
    val measureLabel = rememberLabelMeasurer(labelStyle)
    Canvas(modifier) {
        val top = PLOT_TOP.toPx()
        val plotHeight = (size.height - top - bottom.toPx()).coerceAtLeast(1f)
        fun yOf(price: Long): Float = top + (1f - priceFraction(price, scale)) * plotHeight
        priceTicks(scale).forEach { tick ->
            val y = yOf(tick)
            val text = measureLabel(formatCopper(tick))
            drawText(
                textLayoutResult = text,
                topLeft = Offset(
                    (size.width - text.size.width - 6.dp.toPx()).coerceAtLeast(0f),
                    y - text.size.height / 2f,
                ),
            )
        }
        drawLine(grid, Offset(size.width - 1f, top), Offset(size.width - 1f, top + plotHeight), strokeWidth = 1f)
    }
}

@Composable
private fun SegmentPlot(
    samples: List<ChartSample>,
    scale: PriceScale,
    startMs: Long,
    endMs: Long,
    marks: List<TimeMark>,
    showDates: Boolean,
    bottom: Dp,
    targetCopper: Long?,
    selectedIndex: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier,
) {
    val line = MaterialTheme.colorScheme.primary
    val median = MaterialTheme.colorScheme.secondary
    val grid = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val dayLine = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val dateColor = MaterialTheme.colorScheme.onSurface
    val targetColor = MaterialTheme.colorScheme.tertiary
    val hourStyle = TextStyle(color = labelColor, fontSize = 11.sp)
    val dateStyle = TextStyle(color = dateColor, fontSize = 11.sp)
    val measureHour = rememberLabelMeasurer(hourStyle)
    val measureDate = rememberLabelMeasurer(dateStyle)
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 10f)) }
    val paths = remember { ChartPaths() }
    val density = LocalDensity.current

    fun indexAt(x: Float, width: Float): Int? {
        val plot = (width - with(density) { PLOT_RIGHT.toPx() }).coerceAtLeast(1f)
        val fraction = (x / plot).coerceIn(0f, 1f)
        if (samples.size == 1 || endMs <= startMs) return nearestSampleIndex(samples, fraction)
        val epoch = startMs + ((endMs - startMs) * fraction).toLong()
        val sampleStart = samples.first().epochMs
        val sampleEnd = samples.last().epochMs
        val sampleFraction = if (sampleEnd <= sampleStart) {
            0.5f
        } else {
            ((epoch - sampleStart).toFloat() / (sampleEnd - sampleStart).toFloat()).coerceIn(0f, 1f)
        }
        return nearestSampleIndex(samples, sampleFraction)
    }

    Canvas(
        modifier.pointerInput(samples, startMs, endMs) {
            fun selectAt(x: Float) {
                onSelect(inspectWhileDragging(indexAt(x, size.width.toFloat())).selectedIndex)
            }
            detectDragGestures(
                onDragStart = { offset -> selectAt(offset.x) },
                onDragEnd = { onSelect(inspectAfterRelease().selectedIndex) },
                onDragCancel = { onSelect(inspectAfterRelease().selectedIndex) },
            ) { change, _ ->
                change.consume()
                selectAt(change.position.x)
            }
        },
    ) {
        val right = PLOT_RIGHT.toPx()
        val top = PLOT_TOP.toPx()
        val bottomPx = bottom.toPx()
        val plotWidth = (size.width - right).coerceAtLeast(1f)
        val plotHeight = (size.height - top - bottomPx).coerceAtLeast(1f)
        fun xOf(epochMs: Long): Float = timeFraction(epochMs, startMs, endMs) * plotWidth
        fun yOf(price: Long): Float = top + (1f - priceFraction(price, scale)) * plotHeight

        priceTicks(scale).forEach { tick ->
            val y = yOf(tick)
            drawLine(grid, Offset(0f, y), Offset(size.width - right, y), strokeWidth = 1f)
        }
        marks.forEach { mark ->
            val x = xOf(mark.epochMs)
            drawLine(
                color = if (mark.dayDivider) dayLine else grid,
                start = Offset(x, top),
                end = Offset(x, top + plotHeight),
                strokeWidth = if (mark.dayDivider) 2.5.dp.toPx() else 1.dp.toPx(),
            )
        }
        val hourTexts = marks.map { mark -> measureHour(mark.hourLabel) }
        val hourLefts = placeAxisLabels(
            centersPx = marks.map { mark -> xOf(mark.epochMs) },
            widthsPx = hourTexts.map { it.size.width.toFloat() },
            minLeftPx = 0f,
            maxRightPx = size.width - right,
            minGapPx = 4.dp.toPx(),
        )
        val hourY = if (showDates) size.height - bottomPx + 20.dp.toPx() else size.height - bottomPx + 6.dp.toPx()
        hourTexts.forEachIndexed { index, hour ->
            drawText(hour, topLeft = Offset(hourLefts[index], hourY))
        }
        if (showDates) {
            val dateMarks = marks.mapIndexedNotNull { index, mark ->
                val date = mark.dateLabel ?: return@mapIndexedNotNull null
                Triple(index, mark, measureDate(date))
            }
            val dateLefts = placeAxisLabels(
                centersPx = dateMarks.map { (_, mark, _) -> xOf(mark.epochMs) },
                widthsPx = dateMarks.map { (_, _, text) -> text.size.width.toFloat() },
                minLeftPx = 0f,
                maxRightPx = size.width - right,
                minGapPx = 6.dp.toPx(),
            )
            dateMarks.forEachIndexed { dateIndex, (_, _, dateText) ->
                drawText(dateText, topLeft = Offset(dateLefts[dateIndex], size.height - bottomPx + 4.dp.toPx()))
            }
        }

        drawSeries(samples, paths, ::xOf, ::yOf, top + plotHeight, line, median)
        drawTarget(targetCopper, ::yOf, 0f, size.width - right, targetColor, dashEffect)
        drawSelection(samples, selectedIndex, ::xOf, ::yOf, top, top + plotHeight, line)
    }
}

private fun DrawScope.drawSeries(
    samples: List<ChartSample>,
    paths: ChartPaths,
    xOf: (Long) -> Float,
    yOf: (Long) -> Float,
    baseline: Float,
    line: Color,
    median: Color,
) {
    if (samples.size < 2) {
        val sample = samples.first()
        drawCircle(line, radius = 5.dp.toPx(), center = Offset(xOf(sample.epochMs), yOf(sample.price)))
        return
    }
    val linePath = paths.line
    val area = paths.area
    paths.reset()
    samples.forEachIndexed { index, sample ->
        val x = xOf(sample.epochMs)
        val y = yOf(sample.price)
        if (index == 0) {
            linePath.moveTo(x, y)
            area.moveTo(x, y)
        } else {
            linePath.lineTo(x, y)
            area.lineTo(x, y)
        }
    }
    area.lineTo(xOf(samples.last().epochMs), baseline)
    area.lineTo(xOf(samples.first().epochMs), baseline)
    area.close()
    drawPath(area, line.copy(alpha = 0.18f))

    val medianPath = paths.median
    var medianStarted = false
    samples.forEach { sample ->
        val value = sample.median ?: return@forEach
        val x = xOf(sample.epochMs)
        val y = yOf(value)
        if (!medianStarted) {
            medianPath.moveTo(x, y)
            medianStarted = true
        } else {
            medianPath.lineTo(x, y)
        }
    }
    if (medianStarted) {
        drawPath(medianPath, median, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
    }
    drawPath(linePath, line, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
}

private fun DrawScope.drawTarget(
    targetCopper: Long?,
    yOf: (Long) -> Float,
    left: Float,
    right: Float,
    color: Color,
    pathEffect: PathEffect,
) {
    if (targetCopper == null || targetCopper < 0) return
    val y = yOf(targetCopper)
    drawLine(
        color = color,
        start = Offset(left, y),
        end = Offset(right, y),
        strokeWidth = 2.dp.toPx(),
        pathEffect = pathEffect,
    )
}

private fun DrawScope.drawSelection(
    samples: List<ChartSample>,
    selectedIndex: Int?,
    xOf: (Long) -> Float,
    yOf: (Long) -> Float,
    top: Float,
    bottom: Float,
    line: Color,
) {
    val selected = selectedIndex?.let { samples.getOrNull(it) } ?: return
    val x = xOf(selected.epochMs)
    drawLine(Color.White.copy(alpha = 0.7f), Offset(x, top), Offset(x, bottom), strokeWidth = 1.5f)
    drawCircle(line, radius = 5.dp.toPx(), center = Offset(x, yOf(selected.price)))
}
