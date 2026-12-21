package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.domain.DOUBLE_TAP_MAP_ZOOM
import dev.gabs.foreverahwatcher.domain.MAX_MAP_ZOOM
import dev.gabs.foreverahwatcher.domain.MIN_MAP_ZOOM
import dev.gabs.foreverahwatcher.domain.clampMapPan
import dev.gabs.foreverahwatcher.domain.clampMapZoom
import dev.gabs.foreverahwatcher.domain.formatMapZoom
import dev.gabs.foreverahwatcher.domain.nextDoubleTapZoom
import dev.gabs.foreverahwatcher.domain.panToCenterPin
import dev.gabs.foreverahwatcher.domain.pinFraction
import dev.gabs.foreverahwatcher.domain.pinScreenOffset
import dev.gabs.foreverahwatcher.domain.stepMapZoom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapZoomTest {
    @Test
    fun zoomStaysBetweenOneAndFourAndDoubleTapToggles() {
        assertEquals(MIN_MAP_ZOOM, clampMapZoom(0.2f), 0.0001f)
        assertEquals(MAX_MAP_ZOOM, clampMapZoom(9f), 0.0001f)
        assertEquals(2.2f, clampMapZoom(2.2f), 0.0001f)
        assertEquals(MIN_MAP_ZOOM, clampMapZoom(Float.NaN), 0.0001f)
        assertEquals(DOUBLE_TAP_MAP_ZOOM, nextDoubleTapZoom(1.0f), 0.0001f)
        assertEquals(MIN_MAP_ZOOM, nextDoubleTapZoom(2.2f), 0.0001f)
        assertEquals(MIN_MAP_ZOOM, nextDoubleTapZoom(3.4f), 0.0001f)
        assertEquals(1.2f, stepMapZoom(1.0f, 1), 0.0001f)
        assertEquals(1.0f, stepMapZoom(1.0f, -1), 0.0001f)
        assertEquals(4.0f, stepMapZoom(4.0f, 1), 0.0001f)
        assertEquals("1×", formatMapZoom(1.0f))
        assertEquals("2.2×", formatMapZoom(2.2f))
        assertEquals("4×", formatMapZoom(4.0f))
    }

    @Test
    fun panIsClampedSoTheMapStaysInViewAndThePinStaysLocked() {
        val width = 360f
        val height = 500f
        val rest = clampMapPan(80f, -40f, 1.0f, width, height)
        assertEquals(0f, rest.x, 0.0001f)
        assertEquals(0f, rest.y, 0.0001f)

        val zoom = 2.2f
        val extraX = ((width * zoom) - width) / 2f
        val extraY = ((height * zoom) - height) / 2f
        val overflow = clampMapPan(10_000f, -10_000f, zoom, width, height)
        assertEquals(extraX, overflow.x, 0.01f)
        assertEquals(-extraY, overflow.y, 0.01f)

        val pinX = pinFraction(66.4)
        val pinY = pinFraction(54.4)
        val centered = panToCenterPin(pinX, pinY, zoom, width, height)
        val screen = pinScreenOffset(pinX, pinY, zoom, centered.x, centered.y, width, height)
        assertEquals(width / 2f, screen.x, 1.5f)
        assertEquals(height / 2f, screen.y, 1.5f)

        val unzoomed = pinScreenOffset(pinX, pinY, 1.0f, 0f, 0f, width, height)
        assertEquals(width * pinX, unzoomed.x, 0.01f)
        assertEquals(height * pinY, unzoomed.y, 0.01f)

        val zoomed = pinScreenOffset(pinX, pinY, zoom, 0f, 0f, width, height)
        val expectedX = (width - width * zoom) / 2f + pinX * width * zoom
        val expectedY = (height - height * zoom) / 2f + pinY * height * zoom
        assertEquals(expectedX, zoomed.x, 0.01f)
        assertEquals(expectedY, zoomed.y, 0.01f)
        assertTrue(centered.x in -extraX..extraX)
        assertTrue(centered.y in -extraY..extraY)
    }
}
