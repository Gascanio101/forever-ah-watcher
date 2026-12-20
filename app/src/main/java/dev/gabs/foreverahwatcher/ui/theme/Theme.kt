package dev.gabs.foreverahwatcher.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

private val Gold = Color(0xFFE0B15A)
private val Ink = Color(0xFF2A210F)
private val Parchment = Color(0xFFF3EADF)
private val Muted = Color(0xFFD0C4B4)

private val DarkColors = darkColorScheme(
    primary = Gold,
    onPrimary = Ink,
    primaryContainer = Color(0xFF4A3818),
    onPrimaryContainer = Color(0xFFFFE3AE),
    secondary = Color(0xFFB7C7A3),
    onSecondary = Color(0xFF1C2616),
    secondaryContainer = Color(0xFF2A3824),
    onSecondaryContainer = Color(0xFFD7E8C8),
    background = Color(0xFF12100E),
    onBackground = Parchment,
    surface = Color(0xFF1C1916),
    onSurface = Parchment,
    surfaceVariant = Color(0xFF2A2622),
    onSurfaceVariant = Muted,
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    outline = Color(0xFF5C5348),
)

private val AppTypography = Typography().let { base ->
    base.copy(
        headlineSmall = base.headlineSmall.copy(
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.SemiBold,
        ),
        titleLarge = base.titleLarge.copy(
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.SemiBold,
        ),
    )
}

@Composable
fun ForeverAhTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        typography = AppTypography,
        content = content,
    )
}

fun qualityColor(quality: String?): Color {
    return when (quality?.uppercase()) {
        "POOR" -> Color(0xFF9D9D9D)
        "COMMON" -> Color(0xFFFFF8EA)
        "UNCOMMON" -> Color(0xFF1EFF6A)
        "RARE" -> Color(0xFF4C9DFF)
        "EPIC" -> Color(0xFFC077FF)
        "LEGENDARY" -> Color(0xFFFF9A3C)
        "ARTIFACT" -> Color(0xFFE6CC80)
        "HEIRLOOM" -> Color(0xFF5CDBFF)
        else -> Color(0xFF8A8175)
    }
}
