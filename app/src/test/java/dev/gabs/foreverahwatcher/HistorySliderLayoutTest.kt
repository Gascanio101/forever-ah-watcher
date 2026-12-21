package dev.gabs.foreverahwatcher

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import dev.gabs.foreverahwatcher.domain.CHART_SLIDER_WIDTH_FRACTION
import dev.gabs.foreverahwatcher.domain.HistoryRange
import dev.gabs.foreverahwatcher.domain.chartScrollPlan
import dev.gabs.foreverahwatcher.domain.chartVisibleFraction
import dev.gabs.foreverahwatcher.domain.sliderWindow
import dev.gabs.foreverahwatcher.ui.HISTORY_SLIDER_TAG
import dev.gabs.foreverahwatcher.ui.HistoryRangeSlider
import dev.gabs.foreverahwatcher.ui.theme.ForeverAhTheme
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HistorySliderLayoutTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun sliderIsSeventyPercentCenteredAndHighlightsTheVisibleWindowAt360dp() {
        val start = Instant.parse("2026-12-12T15:37:00Z").toEpochMilli()
        val end = start + 7L * 24L * 60L * 60L * 1000L
        val plan = chartScrollPlan(HistoryRange.DAYS_7, start, end, viewportWidthPx = 280f, hourLabelMinPx = 36f)
        val visible = chartVisibleFraction(plan, 280f)
        assertEquals(3f / 7f, visible, 0.02f)
        val latest = sliderWindow(1f, visible)
        assertEquals(3f / 7f, latest.width, 0.02f)
        assertEquals(1f, latest.end, 0.02f)

        compose.setContent {
            ForeverAhTheme {
                Box(Modifier.width(360.dp)) {
                    HistoryRangeSlider(
                        slider = 1f,
                        visibleFraction = visible,
                        onSliderChange = {},
                        modifier = Modifier.width(360.dp),
                    )
                }
            }
        }
        val slider = compose.onNodeWithTag(HISTORY_SLIDER_TAG, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val expectedWidth = 360.dp * CHART_SLIDER_WIDTH_FRACTION
        assertEquals(expectedWidth.value, slider.width.value, 2f)
        val leftInset = slider.left
        val rightInset = 360.dp - slider.right
        assertEquals(leftInset.value, rightInset.value, 2f)
        assertTrue("Slider should sit inset from the 360dp edges", leftInset >= 48.dp)
        assertTrue(slider.right <= 360.dp)
    }
}
