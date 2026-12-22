package dev.gabs.foreverahwatcher.domain

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * History ranges the item chart offers.
 *
 * Forever AH accepts `resolution=hour` for windows up to 62 days and answers
 * `hourly resolution is limited to 62 days; use resolution=day` beyond that.
 * 24h, 7d, and 30d stay hourly. All asks for daily points from before the
 * feed started, because omitting `from` only returns the default week.
 */
enum class HistoryRange(
    val label: String,
    val hours: Long?,
    val resolution: String,
) {
    HOURS_24("24h", 24, "hour"),
    DAYS_7("7d", 24 * 7, "hour"),
    DAYS_30("30d", 24 * 30, "hour"),
    ALL("All", null, "day"),
}

val DEFAULT_HISTORY_RANGE = HistoryRange.DAYS_7

/** Earlier than any Forever AH snapshot, so `All` returns the whole daily series. */
val HISTORY_ALL_FROM: Instant = Instant.parse("2020-01-01T00:00:00Z")

data class HistoryWindow(
    val resolution: String,
    val from: Instant,
    val to: Instant,
)

fun historyWindow(range: HistoryRange, now: Instant): HistoryWindow {
    val to = now.truncatedTo(ChronoUnit.MINUTES)
    val from = if (range.hours == null) HISTORY_ALL_FROM else to.minus(range.hours, ChronoUnit.HOURS)
    return HistoryWindow(resolution = range.resolution, from = from, to = to)
}

/** One plotted snapshot. [price] is the lowest buyout (`min_unit`). */
data class ChartSample(
    val epochMs: Long,
    val price: Long,
    val median: Long?,
    val quantity: Long?,
    val listings: Long?,
    val ts: String,
)

fun chartSamples(series: HistorySeries): List<ChartSample> {
    return series.points.mapNotNull { point ->
        val ts = point.ts ?: return@mapNotNull null
        val price = point.minUnit ?: return@mapNotNull null
        if (price < 0) return@mapNotNull null
        val epoch = parseInstant(ts)?.toEpochMilli() ?: return@mapNotNull null
        ChartSample(
            epochMs = epoch,
            price = price,
            median = point.medianUnit,
            quantity = point.quantity,
            listings = point.listings,
            ts = ts,
        )
    }
}

data class PriceScale(val min: Long, val max: Long) {
    val span: Long get() = (max - min).coerceAtLeast(1)
}

/**
 * Vertical range for the chart. A flat or single price is padded so the line
 * is not drawn on the edge. A watch target outside the prices is included so
 * the reference line stays visible. The floor never goes below 0.
 */
fun priceScale(prices: List<Long>, targetCopper: Long?): PriceScale? {
    if (prices.isEmpty()) return null
    var low = prices.min()
    var high = prices.max()
    if (targetCopper != null && targetCopper >= 0) {
        low = minOf(low, targetCopper)
        high = maxOf(high, targetCopper)
    }
    if (low == high) {
        val pad = maxOf(1L, high / 10)
        low -= pad
        high += pad
    } else {
        val pad = maxOf(1L, (high - low) / 12)
        low -= pad
        high += pad
    }
    return PriceScale(min = low.coerceAtLeast(0), max = high)
}

fun priceTicks(scale: PriceScale, count: Int = 4): List<Long> {
    val steps = count.coerceAtLeast(2)
    return (0 until steps).map { index ->
        scale.min + (scale.span * index) / (steps - 1)
    }.distinct()
}

/** 0 at the bottom of the scale, 1 at the top. */
fun priceFraction(price: Long, scale: PriceScale): Float {
    return ((price - scale.min).toFloat() / scale.span.toFloat()).coerceIn(0f, 1f)
}

data class ChartSummary(
    val low: Long,
    val high: Long,
    val latest: Long,
    val average: Long,
)

fun chartSummary(samples: List<ChartSample>): ChartSummary? {
    if (samples.isEmpty()) return null
    val prices = samples.map { it.price }
    return ChartSummary(
        low = prices.min(),
        high = prices.max(),
        latest = samples.last().price,
        average = prices.average().roundToLong(),
    )
}

/**
 * Sample closest to a horizontal position. [fraction] is 0 at the left of the
 * plot and 1 at the right, measured across the sample timestamps.
 */
fun nearestSampleIndex(samples: List<ChartSample>, fraction: Float): Int? {
    if (samples.isEmpty()) return null
    if (samples.size == 1) return 0
    val start = samples.first().epochMs
    val end = samples.last().epochMs
    if (end <= start) return 0
    val target = start + ((end - start) * fraction.coerceIn(0f, 1f)).toLong()
    var best = 0
    var bestDistance = Long.MAX_VALUE
    samples.forEachIndexed { index, sample ->
        val distance = kotlin.math.abs(sample.epochMs - target)
        if (distance < bestDistance) {
            bestDistance = distance
            best = index
        }
    }
    return best
}

fun chartTimeBounds(samples: List<ChartSample>, series: HistorySeries): Pair<Long, Long>? {
    if (samples.isEmpty()) return null
    val from = series.from?.let(::parseInstant)?.toEpochMilli()
    val to = series.to?.let(::parseInstant)?.toEpochMilli()
    val start = from ?: samples.first().epochMs
    val end = to ?: samples.last().epochMs
    if (end <= start) {
        val only = samples.first().epochMs
        return (only - 3_600_000L) to (only + 3_600_000L)
    }
    return start to end
}

fun timeFraction(epochMs: Long, startMs: Long, endMs: Long): Float {
    if (endMs <= startMs) return 0.5f
    return ((epochMs - startMs).toFloat() / (endMs - startMs).toFloat()).coerceIn(0f, 1f)
}

/** 7d is drawn so this much time fills the visible plot. The rest scrolls. */
const val DAYS_7_VIEWPORT_MS = 3L * 24L * 60L * 60L * 1000L

const val DAYS_7_SEGMENT_HOURS = 6
const val HOURS_24_SEGMENT_HOURS = 2
const val HOURS_24_SEGMENT_COUNT = 12

/**
 * One vertical gridline. Day dividers are local midnights. Hour labels are
 * two-digit `HH` on both the 6-hour and 2-hour grids so 24h ticks stay short
 * enough for a phone-width plot.
 */
data class TimeMark(
    val epochMs: Long,
    val dayDivider: Boolean,
    val hourLabel: String,
    val dateLabel: String?,
)

fun segmentMarks(startMs: Long, endMs: Long, segmentHours: Int, zone: ZoneId): List<TimeMark> {
    if (endMs <= startMs || segmentHours <= 0) return emptyList()
    val end = Instant.ofEpochMilli(endMs).atZone(zone)
    var cursor = firstSegmentBoundary(Instant.ofEpochMilli(startMs).atZone(zone), segmentHours)
    val hourFormat = DateTimeFormatter.ofPattern("HH", Locale.US)
    val dateFormat = DateTimeFormatter.ofPattern("EEE d", Locale.US)
    val marks = ArrayList<TimeMark>()
    while (!cursor.isAfter(end)) {
        val midnight = cursor.hour == 0 && cursor.minute == 0
        marks += TimeMark(
            epochMs = cursor.toInstant().toEpochMilli(),
            dayDivider = midnight,
            hourLabel = cursor.format(hourFormat),
            dateLabel = if (midnight) cursor.format(dateFormat) else null,
        )
        val next = cursor.plusHours(segmentHours.toLong())
        if (!next.isAfter(cursor)) break
        cursor = next
    }
    return marks
}

private fun firstSegmentBoundary(start: ZonedDateTime, segmentHours: Int): ZonedDateTime {
    val truncated = start.truncatedTo(ChronoUnit.HOURS)
    val remainder = truncated.hour % segmentHours
    val aligned = if (remainder == 0) truncated else truncated.plusHours((segmentHours - remainder).toLong())
    return if (aligned.toInstant().isBefore(start.toInstant())) {
        aligned.plusHours(segmentHours.toLong())
    } else {
        aligned
    }
}

/**
 * How wide the plot is, and where it opens.
 *
 * 30d and All stay one screen wide. 7d is scaled so three days fill the
 * viewport and the remainder sits to the left. 24h stays one screen wide when
 * twelve hour labels fit, and otherwise grows just enough for those labels.
 * A scrolling chart opens at the right edge, on the latest prices.
 */
data class ChartScrollPlan(
    val scrolls: Boolean,
    val plotWidthPx: Float,
    val initialScrollPx: Float,
)

fun chartScrollPlan(
    range: HistoryRange,
    startMs: Long,
    endMs: Long,
    viewportWidthPx: Float,
    hourLabelMinPx: Float,
): ChartScrollPlan {
    val viewport = viewportWidthPx.coerceAtLeast(1f)
    return when (range) {
        HistoryRange.DAYS_30, HistoryRange.ALL -> ChartScrollPlan(
            scrolls = false,
            plotWidthPx = viewport,
            initialScrollPx = 0f,
        )
        HistoryRange.DAYS_7 -> {
            val span = (endMs - startMs).coerceAtLeast(1L).toFloat()
            val plot = viewport * span / DAYS_7_VIEWPORT_MS.toFloat()
            val width = plot.coerceAtLeast(viewport)
            val scrolls = width > viewport + 1f
            ChartScrollPlan(
                scrolls = scrolls,
                plotWidthPx = width,
                initialScrollPx = if (scrolls) width - viewport else 0f,
            )
        }
        HistoryRange.HOURS_24 -> {
            val needed = hourLabelMinPx.coerceAtLeast(1f) * HOURS_24_SEGMENT_COUNT
            val scrolls = needed > viewport + 1f
            val width = if (scrolls) needed else viewport
            ChartScrollPlan(
                scrolls = scrolls,
                plotWidthPx = width,
                initialScrollPx = if (scrolls) width - viewport else 0f,
            )
        }
    }
}

/** Slider 0 is the earliest edge. Slider 1 is the latest edge. */
const val CHART_SLIDER_LATEST = 1f

/** The pan slider is this fraction of the chart width, centered, so edge drags miss the system back gesture. */
const val CHART_SLIDER_WIDTH_FRACTION = 0.70f

data class SliderWindow(
    val start: Float,
    val end: Float,
) {
    val width: Float get() = (end - start).coerceAtLeast(0f)
}

/**
 * Visible window on the pan track. [visibleFraction] is viewport / plot width,
 * so a 7-day chart showing 3 days highlights 3/7 of the track. [slider] 0 is
 * the earliest edge and 1 is the latest edge.
 */
fun sliderWindow(slider: Float, visibleFraction: Float): SliderWindow {
    val visible = visibleFraction.coerceIn(0.05f, 1f)
    if (visible >= 0.999f) return SliderWindow(0f, 1f)
    val travel = 1f - visible
    val start = slider.coerceIn(0f, 1f) * travel
    return SliderWindow(start = start, end = start + visible)
}

fun sliderFromWindowStart(start: Float, visibleFraction: Float): Float {
    val visible = visibleFraction.coerceIn(0.05f, 1f)
    if (visible >= 0.999f) return CHART_SLIDER_LATEST
    val travel = 1f - visible
    return (start / travel).coerceIn(0f, 1f)
}

fun chartVisibleFraction(plan: ChartScrollPlan, viewportWidthPx: Float): Float {
    if (!plan.scrolls || plan.plotWidthPx <= 0f) return 1f
    return (viewportWidthPx / plan.plotWidthPx).coerceIn(0.05f, 1f)
}

fun sliderToScrollPx(slider: Float, maxScrollPx: Int): Int {
    if (maxScrollPx <= 0) return 0
    return (slider.coerceIn(0f, 1f) * maxScrollPx).roundToInt().coerceIn(0, maxScrollPx)
}

fun scrollPxToSlider(scrollPx: Int, maxScrollPx: Int): Float {
    if (maxScrollPx <= 0) return CHART_SLIDER_LATEST
    return (scrollPx.toFloat() / maxScrollPx.toFloat()).coerceIn(0f, 1f)
}

/**
 * Price readout is shown only while a finger is dragging across the chart.
 * Lifting or cancelling the drag clears the selection.
 */
data class ChartInspectState(
    val selectedIndex: Int?,
    val showReadout: Boolean,
)

fun inspectWhileDragging(index: Int?): ChartInspectState {
    return ChartInspectState(selectedIndex = index, showReadout = index != null)
}

fun inspectAfterRelease(): ChartInspectState {
    return ChartInspectState(selectedIndex = null, showReadout = false)
}

fun historyTickTimes(startMs: Long, endMs: Long, count: Int = 4): List<Long> {
    val steps = count.coerceAtLeast(2)
    if (endMs <= startMs) return listOf(startMs)
    return (0 until steps).map { index ->
        startMs + ((endMs - startMs) * index) / (steps - 1)
    }
}

fun formatHistoryTick(epochMs: Long, range: HistoryRange, zone: ZoneId): String {
    val daily = range.resolution == "day"
    val zoned = Instant.ofEpochMilli(epochMs).atZone(if (daily) ZoneOffset.UTC else zone)
    val pattern = when (range) {
        HistoryRange.HOURS_24 -> "HH"
        HistoryRange.DAYS_7 -> "EEE d"
        HistoryRange.DAYS_30, HistoryRange.ALL -> "d MMM"
    }
    return zoned.format(DateTimeFormatter.ofPattern(pattern))
}

/**
 * Left edge of each x-axis label after centering on its tick, then clamping
 * so the first and last labels stay inside the canvas and neighbors keep
 * [minGapPx] between them.
 */
fun placeAxisLabels(
    centersPx: List<Float>,
    widthsPx: List<Float>,
    minLeftPx: Float,
    maxRightPx: Float,
    minGapPx: Float,
): List<Float> {
    val count = minOf(centersPx.size, widthsPx.size)
    if (count == 0) return emptyList()
    val gap = minGapPx.coerceAtLeast(0f)
    val leftBound = minLeftPx
    val rightBound = maxRightPx.coerceAtLeast(leftBound)
    val lefts = FloatArray(count)
    for (index in 0 until count) {
        val width = widthsPx[index].coerceAtLeast(0f)
        val maxLeft = (rightBound - width).coerceAtLeast(leftBound)
        lefts[index] = (centersPx[index] - width / 2f).coerceIn(leftBound, maxLeft)
    }
    for (index in 1 until count) {
        val minLeft = lefts[index - 1] + widthsPx[index - 1].coerceAtLeast(0f) + gap
        if (lefts[index] < minLeft) lefts[index] = minLeft
    }
    val last = count - 1
    val lastWidth = widthsPx[last].coerceAtLeast(0f)
    val lastMaxLeft = (rightBound - lastWidth).coerceAtLeast(leftBound)
    if (lefts[last] > lastMaxLeft) lefts[last] = lastMaxLeft
    for (index in last - 1 downTo 0) {
        val width = widthsPx[index].coerceAtLeast(0f)
        val maxLeft = lefts[index + 1] - gap - width
        if (lefts[index] > maxLeft) lefts[index] = maxLeft
        if (lefts[index] < leftBound) lefts[index] = leftBound
    }
    for (index in 1 until count) {
        val minLeft = lefts[index - 1] + widthsPx[index - 1].coerceAtLeast(0f) + gap
        if (lefts[index] < minLeft) lefts[index] = minLeft
        val width = widthsPx[index].coerceAtLeast(0f)
        val maxLeft = (rightBound - width).coerceAtLeast(leftBound)
        if (lefts[index] > maxLeft) lefts[index] = maxLeft
    }
    return lefts.toList()
}

fun formatHistoryInstant(epochMs: Long, daily: Boolean, zone: ZoneId): String {
    val zoned = Instant.ofEpochMilli(epochMs).atZone(if (daily) ZoneOffset.UTC else zone)
    val pattern = if (daily) "d MMM yyyy" else "d MMM yyyy HH:mm"
    return zoned.format(DateTimeFormatter.ofPattern(pattern))
}
