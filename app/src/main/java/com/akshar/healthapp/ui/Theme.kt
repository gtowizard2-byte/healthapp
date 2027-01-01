package com.akshar.healthapp.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Teal = Color(0xFF4FD6B6)
private val TealDark = Color(0xFF0E7C66)

private val Dark = darkColorScheme(
    primary = Teal, onPrimary = Color(0xFF00201A),
    primaryContainer = Color(0xFF1F4A42), onPrimaryContainer = Color(0xFFB7F2E3),
    secondary = Color(0xFF8FB8AE), tertiary = Color(0xFFF2B84B),
    background = Color(0xFF0F1416), onBackground = Color(0xFFE8EEEE),
    surface = Color(0xFF0F1416), onSurface = Color(0xFFE8EEEE),
    surfaceVariant = Color(0xFF26333A), onSurfaceVariant = Color(0xFF9DB0B0),
    surfaceContainerLowest = Color(0xFF0B0F10), surfaceContainerLow = Color(0xFF131A1D),
    surfaceContainer = Color(0xFF151C1F), surfaceContainerHigh = Color(0xFF182024),
    surfaceContainerHighest = Color(0xFF182024),
    outline = Color(0xFF3A4A50), outlineVariant = Color(0xFF26333A),
    error = Color(0xFFFF8A80),
)

private val Light = lightColorScheme(
    primary = TealDark, onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEFE5), onPrimaryContainer = Color(0xFF00201A),
    secondary = Color(0xFF4A635D), tertiary = Color(0xFF9A6A00),
    background = Color(0xFFF6F9F8), onBackground = Color(0xFF151C1F),
    surface = Color(0xFFF6F9F8), onSurface = Color(0xFF151C1F),
    surfaceVariant = Color(0xFFDDE7E5), onSurfaceVariant = Color(0xFF52625F),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF0F5F3),
    surfaceContainer = Color(0xFFEAF1EF), surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color.White,
    outline = Color(0xFFB4C3C0), outlineVariant = Color(0xFFDDE7E5),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(28.dp),
)

private val base = Typography()
private val AppType = base.copy(
    displayMedium = base.displayMedium.copy(fontWeight = FontWeight.Bold),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.3).sp),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelMedium = base.labelMedium.copy(letterSpacing = 0.4.sp),
)

/** Accent per section, so tiles and headings are easy to tell apart. */
object Accent {
    val steps = Color(0xFF4FD6B6); val food = Color(0xFFF2B84B); val gym = Color(0xFF7BD88F)
    val today = Color(0xFFFF9E80); val stretch = Color(0xFF9FA8FF); val meditate = Color(0xFFE58FD0); val weight = Color(0xFF6CC4F2)
}

@Composable
fun HealthTheme(theme: Int, content: @Composable () -> Unit) {
    val dark = theme != 1 // dark is the default look; 1 = light
    MaterialTheme(colorScheme = if (dark) Dark else Light, shapes = AppShapes, typography = AppType, content = content)
}
