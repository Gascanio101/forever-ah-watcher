package dev.gabs.foreverahwatcher.domain

import kotlin.math.abs
import kotlin.math.roundToInt

const val MIN_MAP_ZOOM = 1.0f
const val MAX_MAP_ZOOM = 4.0f
const val DOUBLE_TAP_MAP_ZOOM = 2.2f
const val MAP_ZOOM_STEP = 0.2f
const val DEFAULT_MAP_ZOOM = DOUBLE_TAP_MAP_ZOOM

data class MapPan(
    val x: Float,
    val y: Float,
)

fun clampMapZoom(zoom: Float): Float {
    if (zoom.isNaN() || zoom.isInfinite()) return MIN_MAP_ZOOM
    return zoom.coerceIn(MIN_MAP_ZOOM, MAX_MAP_ZOOM)
}

fun stepMapZoom(zoom: Float, direction: Int): Float {
    val delta = if (direction >= 0) MAP_ZOOM_STEP else -MAP_ZOOM_STEP
    return clampMapZoom(((zoom + delta) * 10f).roundToInt() / 10f)
}

fun nextDoubleTapZoom(current: Float): Float {
    val zoom = clampMapZoom(current)
    return if (abs(zoom - MIN_MAP_ZOOM) <= 0.05f) DOUBLE_TAP_MAP_ZOOM else MIN_MAP_ZOOM
}

fun formatMapZoom(zoom: Float): String {
    val rounded = (clampMapZoom(zoom) * 10f).roundToInt() / 10f
    return if (rounded % 1f == 0f) "${rounded.toInt()}×" else String.format(java.util.Locale.US, "%.1f×", rounded)
}

/**
 * Clamp pan so a map that fills the viewport at 1× stays covering the viewport
 * after it is scaled from the center.
 */
fun clampMapPan(
    panX: Float,
    panY: Float,
    zoom: Float,
    viewportWidth: Float,
    viewportHeight: Float,
): MapPan {
    val z = clampMapZoom(zoom)
    val extraX = ((viewportWidth * z) - viewportWidth).coerceAtLeast(0f) / 2f
    val extraY = ((viewportHeight * z) - viewportHeight).coerceAtLeast(0f) / 2f
    return MapPan(
        x = panX.coerceIn(-extraX, extraX),
        y = panY.coerceIn(-extraY, extraY),
    )
}

fun panToCenterPin(
    pinFractionX: Float,
    pinFractionY: Float,
    zoom: Float,
    viewportWidth: Float,
    viewportHeight: Float,
): MapPan {
    val z = clampMapZoom(zoom)
    val panX = (0.5f - pinFractionX) * viewportWidth * z
    val panY = (0.5f - pinFractionY) * viewportHeight * z
    return clampMapPan(panX, panY, z, viewportWidth, viewportHeight)
}

fun pinScreenOffset(
    pinFractionX: Float,
    pinFractionY: Float,
    zoom: Float,
    panX: Float,
    panY: Float,
    viewportWidth: Float,
    viewportHeight: Float,
): MapPan {
    val z = clampMapZoom(zoom)
    val pan = clampMapPan(panX, panY, z, viewportWidth, viewportHeight)
    val mapWidth = viewportWidth * z
    val mapHeight = viewportHeight * z
    val left = (viewportWidth - mapWidth) / 2f + pan.x
    val top = (viewportHeight - mapHeight) / 2f + pan.y
    return MapPan(
        x = left + pinFractionX.coerceIn(0f, 1f) * mapWidth,
        y = top + pinFractionY.coerceIn(0f, 1f) * mapHeight,
    )
}
