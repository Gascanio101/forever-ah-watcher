package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.data.api.historyUrl
import dev.gabs.foreverahwatcher.data.api.parseHistory
import dev.gabs.foreverahwatcher.data.api.parseJsonBody
import dev.gabs.foreverahwatcher.domain.ChartSample
import dev.gabs.foreverahwatcher.domain.HISTORY_ALL_FROM
import dev.gabs.foreverahwatcher.domain.HistoryRange
import dev.gabs.foreverahwatcher.domain.DAYS_7_SEGMENT_HOURS
import dev.gabs.foreverahwatcher.domain.DAYS_7_VIEWPORT_MS
import dev.gabs.foreverahwatcher.domain.HOURS_24_SEGMENT_HOURS
import dev.gabs.foreverahwatcher.domain.CHART_SLIDER_LATEST
import dev.gabs.foreverahwatcher.domain.chartSamples
import dev.gabs.foreverahwatcher.domain.inspectAfterRelease
import dev.gabs.foreverahwatcher.domain.inspectWhileDragging
import dev.gabs.foreverahwatcher.domain.scrollPxToSlider
import dev.gabs.foreverahwatcher.domain.sliderToScrollPx
import dev.gabs.foreverahwatcher.domain.CHART_SLIDER_WIDTH_FRACTION
import dev.gabs.foreverahwatcher.domain.chartVisibleFraction
import dev.gabs.foreverahwatcher.domain.sliderWindow
import dev.gabs.foreverahwatcher.domain.chartScrollPlan
import dev.gabs.foreverahwatcher.domain.chartSummary
import dev.gabs.foreverahwatcher.domain.formatCopper
import dev.gabs.foreverahwatcher.domain.formatHistoryTick
import dev.gabs.foreverahwatcher.domain.historyWindow
import dev.gabs.foreverahwatcher.domain.nearestSampleIndex
import dev.gabs.foreverahwatcher.domain.placeAxisLabels
import dev.gabs.foreverahwatcher.domain.priceFraction
import dev.gabs.foreverahwatcher.domain.priceScale
import dev.gabs.foreverahwatcher.domain.segmentMarks
import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryChartTest {
    private val now = Instant.parse("2026-12-19T15:37:00Z")

    @Test
    fun shortRangesAreHourlyAndAllIsDaily() {
        val day = historyWindow(HistoryRange.HOURS_24, now)
        assertEquals("hour", day.resolution)
        assertEquals(Instant.parse("2026-12-18T15:37:00Z"), day.from)
        assertEquals(now, day.to)

        val week = historyWindow(HistoryRange.DAYS_7, now)
        assertEquals("hour", week.resolution)
        assertEquals(Instant.parse("2026-12-12T15:37:00Z"), week.from)

        val month = historyWindow(HistoryRange.DAYS_30, now)
        assertEquals("hour", month.resolution)
        assertEquals(Instant.parse("2026-11-19T15:37:00Z"), month.from)
        assertTrue(month.from.isAfter(now.minusSeconds(62L * 24 * 3600)))

        val all = historyWindow(HistoryRange.ALL, now)
        assertEquals("day", all.resolution)
        assertEquals(HISTORY_ALL_FROM, all.from)
        assertEquals(now, all.to)
    }

    @Test
    fun historyUrlCarriesResolutionAndRange() {
        val window = historyWindow(HistoryRange.DAYS_7, now)
        val url = historyUrl("https://forever-ah.com", 18, 2589, window.resolution, window.from, window.to)
        assertEquals("/v1/houses/18/items/2589/history", url.encodedPath)
        assertEquals("hour", url.queryParameter("resolution"))
        assertEquals("2026-12-12T15:37:00Z", url.queryParameter("from"))
        assertEquals("2026-12-19T15:37:00Z", url.queryParameter("to"))

        val all = historyWindow(HistoryRange.ALL, now)
        val allUrl = historyUrl("https://forever-ah.com", 18, 2589, all.resolution, all.from, all.to)
        assertEquals("day", allUrl.queryParameter("resolution"))
        assertEquals("2020-01-01T00:00:00Z", allUrl.queryParameter("from"))
    }

    @Test
    fun dailyHistoryParsesTheLiveShape() {
        val series = parseHistory(parseJsonBody(DAILY))
        assertEquals("day", series.resolution)
        assertEquals("Linen Cloth", series.itemName)
        assertEquals("2025-11-14T15:36:51Z", series.from)
        assertEquals(2, series.points.size)
        assertEquals("2026-11-14T00:00:00Z", series.points[0].ts)
        assertEquals(20L, series.points[0].minUnit)
        assertEquals(30L, series.points[0].medianUnit)
        assertEquals(21_478L, series.points[0].quantity)
        assertEquals(649L, series.points[0].listings)
        assertEquals(15L, series.points[1].minUnit)
    }

    @Test
    fun emptyHistoryHasNoChart() {
        val series = parseHistory(parseJsonBody("""{"resolution":"hour","points":[]}"""))
        assertTrue(chartSamples(series).isEmpty())
        assertNull(chartSummary(emptyList()))
        assertNull(priceScale(emptyList(), targetCopper = 20))
        assertNull(nearestSampleIndex(emptyList(), 0.4f))
    }

    @Test
    fun aSinglePointAndAFlatPriceStillGetAScale() {
        val single = priceScale(listOf(20), targetCopper = null)
        assertNotNull(single)
        assertTrue(single!!.min < 20)
        assertTrue(single.max > 20)
        assertEquals(0.5f, priceFraction(20, single), 0.02f)

        val flat = priceScale(listOf(40, 40, 40), targetCopper = null)!!
        assertTrue(flat.max > flat.min)
        assertEquals(0, nearestSampleIndex(listOf(sample(0, 40)), 0.9f))
    }

    @Test
    fun targetOutsideThePricesStaysOnTheScale() {
        val scale = priceScale(listOf(20, 30), targetCopper = 80)!!
        assertTrue(scale.min <= 20)
        assertTrue(scale.max >= 80)
        assertTrue(priceFraction(80, scale) > priceFraction(30, scale))
    }

    @Test
    fun summaryAndInspectionUseTheLowestBuyout() {
        val samples = listOf(sample(0, 30), sample(1_000, 10), sample(2_000, 20))
        val summary = chartSummary(samples)!!
        assertEquals(10L, summary.low)
        assertEquals(30L, summary.high)
        assertEquals(20L, summary.latest)
        assertEquals(20L, summary.average)
        assertEquals(0, nearestSampleIndex(samples, 0f))
        assertEquals(1, nearestSampleIndex(samples, 0.5f))
        assertEquals(2, nearestSampleIndex(samples, 1f))
        assertEquals("22c", formatCopper(22))
        assertEquals("1g 5c", formatCopper(10_005))
        assertEquals(
            "15",
            formatHistoryTick(Instant.parse("2026-12-19T15:37:00Z").toEpochMilli(), HistoryRange.HOURS_24, ZoneOffset.UTC),
        )
        assertEquals(
            "14 Nov",
            formatHistoryTick(Instant.parse("2026-11-14T00:00:00Z").toEpochMilli(), HistoryRange.ALL, ZoneOffset.UTC),
        )
    }

    @Test
    fun sevenDayGridUsesSixHourMarksAndMidnightDividers() {
        val start = Instant.parse("2026-12-12T15:37:00Z").toEpochMilli()
        val end = Instant.parse("2026-12-19T15:37:00Z").toEpochMilli()
        val marks = segmentMarks(start, end, DAYS_7_SEGMENT_HOURS, ZoneOffset.UTC)
        assertEquals(Instant.parse("2026-12-12T18:00:00Z").toEpochMilli(), marks.first().epochMs)
        assertEquals(Instant.parse("2026-12-19T12:00:00Z").toEpochMilli(), marks.last().epochMs)
        marks.zipWithNext().forEach { (left, right) ->
            assertEquals(6L * 60L * 60L * 1000L, right.epochMs - left.epochMs)
        }
        val midnights = marks.filter { it.dayDivider }
        assertEquals(7, midnights.size)
        assertEquals("Sun 13", midnights.first().dateLabel)
        assertEquals("Sat 19", midnights.last().dateLabel)
        assertEquals("00", midnights.first().hourLabel)
        assertTrue(marks.filter { !it.dayDivider }.all { it.dateLabel == null })
        assertTrue(marks.filter { !it.dayDivider }.all { it.hourLabel in setOf("06", "12", "18") })
    }

    @Test
    fun dayGridUsesTwoHourMarks() {
        val start = Instant.parse("2026-12-18T15:37:00Z").toEpochMilli()
        val end = Instant.parse("2026-12-19T15:37:00Z").toEpochMilli()
        val marks = segmentMarks(start, end, HOURS_24_SEGMENT_HOURS, ZoneOffset.UTC)
        assertEquals(12, marks.size)
        assertEquals(Instant.parse("2026-12-18T16:00:00Z").toEpochMilli(), marks.first().epochMs)
        assertEquals(Instant.parse("2026-12-19T14:00:00Z").toEpochMilli(), marks.last().epochMs)
        marks.zipWithNext().forEach { (left, right) ->
            assertEquals(2L * 60L * 60L * 1000L, right.epochMs - left.epochMs)
        }
        assertEquals("16", marks.first().hourLabel)
        val midnight = marks.single { it.dayDivider }
        assertEquals("00", midnight.hourLabel)
        assertEquals("Sat 19", midnight.dateLabel)
        assertTrue(marks.all { it.hourLabel.length == 2 && it.hourLabel.all(Char::isDigit) })
    }

    @Test
    fun axisLabelsStayInsideTheCanvasAndKeepAMinimumGap() {
        val widths = List(12) { 18f }
        val centers = (0 until 12).map { index -> index * 22f }
        val lefts = placeAxisLabels(
            centersPx = centers,
            widthsPx = widths,
            minLeftPx = 0f,
            maxRightPx = 264f,
            minGapPx = 4f,
        )
        assertEquals(12, lefts.size)
        assertTrue(lefts.first() >= 0f)
        assertTrue(lefts.last() + widths.last() <= 264f)
        lefts.zipWithNext().forEachIndexed { index, (left, right) ->
            assertTrue(right >= left + widths[index] + 4f - 0.01f)
        }

        val edgeCenters = listOf(0f, 20f, 250f, 264f)
        val edgeWidths = listOf(18f, 18f, 18f, 18f)
        val edgeLefts = placeAxisLabels(edgeCenters, edgeWidths, 0f, 264f, 4f)
        assertEquals(0f, edgeLefts.first(), 0.01f)
        assertTrue(edgeLefts.last() + 18f <= 264f + 0.01f)
        edgeLefts.zipWithNext().forEachIndexed { index, (left, right) ->
            assertTrue(right + 0.01f >= left + edgeWidths[index] + 4f)
        }
    }

    @Test
    fun sevenDayViewportShowsTheLastThreeDays() {
        val start = Instant.parse("2026-12-12T15:37:00Z").toEpochMilli()
        val end = start + 7L * 24L * 60L * 60L * 1000L
        val viewport = 300f
        val plan = chartScrollPlan(HistoryRange.DAYS_7, start, end, viewport, hourLabelMinPx = 36f)
        assertTrue(plan.scrolls)
        assertEquals(viewport * 7f / 3f, plan.plotWidthPx, 0.01f)
        assertEquals(plan.plotWidthPx - viewport, plan.initialScrollPx, 0.01f)
        val visibleStart = start + ((plan.initialScrollPx / plan.plotWidthPx) * (end - start)).toLong()
        assertEquals(end - DAYS_7_VIEWPORT_MS, visibleStart)
        val visibleMs = ((viewport / plan.plotWidthPx) * (end - start)).toLong()
        assertEquals(DAYS_7_VIEWPORT_MS, visibleMs)
    }

    @Test
    fun twentyFourHoursScrollsOnlyWhenHourLabelsWouldCollide() {
        val start = Instant.parse("2026-12-18T15:37:00Z").toEpochMilli()
        val end = Instant.parse("2026-12-19T15:37:00Z").toEpochMilli()
        val phonePlot = 264f
        val label = 36f
        val phone = chartScrollPlan(HistoryRange.HOURS_24, start, end, phonePlot, label)
        assertTrue(phone.scrolls)
        assertEquals(label * 12f, phone.plotWidthPx, 0.01f)
        assertEquals(phone.plotWidthPx - phonePlot, phone.initialScrollPx, 0.01f)

        val wide = chartScrollPlan(HistoryRange.HOURS_24, start, end, 800f, label)
        assertTrue(!wide.scrolls)
        assertEquals(800f, wide.plotWidthPx, 0.01f)
        assertEquals(0f, wide.initialScrollPx, 0.01f)
    }

    @Test
    fun sliderMapsOntoTheScrollRangeAndOpensAtTheLatestEdge() {
        assertEquals(0, sliderToScrollPx(0f, 400))
        assertEquals(400, sliderToScrollPx(1f, 400))
        assertEquals(200, sliderToScrollPx(0.5f, 400))
        assertEquals(400, sliderToScrollPx(1.4f, 400))
        assertEquals(0, sliderToScrollPx(-0.2f, 400))
        assertEquals(0, sliderToScrollPx(1f, 0))
        assertEquals(1f, scrollPxToSlider(400, 400), 0.001f)
        assertEquals(0f, scrollPxToSlider(0, 400), 0.001f)
        assertEquals(CHART_SLIDER_LATEST, scrollPxToSlider(0, 0), 0.001f)

        val start = Instant.parse("2026-12-12T15:37:00Z").toEpochMilli()
        val end = start + 7L * 24L * 60L * 60L * 1000L
        val plan = chartScrollPlan(HistoryRange.DAYS_7, start, end, 300f, hourLabelMinPx = 36f)
        val maxScroll = (plan.plotWidthPx - 300f).roundToInt()
        assertEquals(maxScroll, sliderToScrollPx(plan.initialScrollPx / maxScroll, maxScroll))
        assertEquals(maxScroll, sliderToScrollPx(CHART_SLIDER_LATEST, maxScroll))
        assertEquals(0.70f, CHART_SLIDER_WIDTH_FRACTION, 0.0f)
        val visible = chartVisibleFraction(plan, 300f)
        assertEquals(3f / 7f, visible, 0.02f)
        val earliest = sliderWindow(0f, visible)
        val latestWindow = sliderWindow(1f, visible)
        assertEquals(0f, earliest.start, 0.001f)
        assertEquals(3f / 7f, earliest.end, 0.02f)
        assertEquals(1f, latestWindow.end, 0.001f)
        assertEquals(3f / 7f, latestWindow.width, 0.02f)
    }

    @Test
    fun priceReadoutShowsOnlyWhileDragging() {
        val dragging = inspectWhileDragging(4)
        assertEquals(4, dragging.selectedIndex)
        assertTrue(dragging.showReadout)

        val released = inspectAfterRelease()
        assertEquals(null, released.selectedIndex)
        assertTrue(!released.showReadout)

        val cancelled = inspectAfterRelease()
        assertEquals(null, cancelled.selectedIndex)
        assertTrue(!cancelled.showReadout)
    }

    @Test
    fun monthAndAllStayOneScreenWide() {
        val start = Instant.parse("2026-11-19T15:37:00Z").toEpochMilli()
        val end = Instant.parse("2026-12-19T15:37:00Z").toEpochMilli()
        listOf(HistoryRange.DAYS_30, HistoryRange.ALL).forEach { range ->
            val plan = chartScrollPlan(range, start, end, 280f, 36f)
            assertTrue(!plan.scrolls)
            assertEquals(280f, plan.plotWidthPx, 0.01f)
            assertEquals(0f, plan.initialScrollPx, 0.01f)
        }
    }

    private fun sample(epochMs: Long, price: Long) = ChartSample(
        epochMs = epochMs,
        price = price,
        median = price + 2,
        quantity = 10,
        listings = 2,
        ts = "2026-12-19T00:00:00Z",
    )

    private companion object {
        val DAILY = """
            {
              "resolution":"day",
              "from":"2025-11-14T15:36:51Z",
              "to":"2026-12-19T15:36:51Z",
              "item":{"item_id":2589,"name":"Linen Cloth","quality":"COMMON"},
              "points":[
                {"ts":"2026-11-14T00:00:00Z","min_unit":20,"p10_unit":27,"median_unit":30,"mean_unit":2141,"quantity":21478,"listings":649},
                {"ts":"2026-12-19T00:00:00Z","min_unit":15,"p10_unit":22,"median_unit":24,"mean_unit":105,"quantity":43848,"listings":460}
              ]
            }
        """.trimIndent()
    }
}
