package com.worldiptvbest.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.worldiptvbest.app.data.settings.ThemeMode

object WibColors {
    val Black = Color(0xFF05060A)
    val Surface = Color(0xFF0D1018)
    val SurfaceHigh = Color(0xFF151A26)
    val ElectricBlue = Color(0xFF1E90FF)
    val ElectricBlueLight = Color(0xFF5CB3FF)
    val Purple = Color(0xFF7B2FF7)
    val PurpleLight = Color(0xFFA772FF)
    val White = Color(0xFFFFFFFF)
    val Muted = Color(0xFF9AA3B5)
    val Live = Color(0xFFFF3B5C)

    val brandGradient = Brush.linearGradient(listOf(ElectricBlue, Purple))
    val heroScrim = Brush.verticalGradient(listOf(Color.Transparent, Black.copy(alpha = 0.6f), Black))
}

private val DarkScheme = darkColorScheme(
    primary = WibColors.ElectricBlue,
    onPrimary = WibColors.White,
    primaryContainer = Color(0xFF0B3A6B),
    onPrimaryContainer = WibColors.White,
    secondary = WibColors.Purple,
    onSecondary = WibColors.White,
    secondaryContainer = Color(0xFF3A1673),
    onSecondaryContainer = WibColors.White,
    tertiary = WibColors.PurpleLight,
    background = WibColors.Black,
    onBackground = WibColors.White,
    surface = WibColors.Surface,
    onSurface = WibColors.White,
    surfaceVariant = WibColors.SurfaceHigh,
    onSurfaceVariant = WibColors.Muted,
    surfaceContainer = WibColors.Surface,
    surfaceContainerHigh = WibColors.SurfaceHigh,
    surfaceContainerLow = Color(0xFF090C12),
    outline = Color(0xFF2A3142),
    error = WibColors.Live
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF0A6FD6),
    onPrimary = WibColors.White,
    primaryContainer = Color(0xFFD6E8FF),
    onPrimaryContainer = Color(0xFF00264D),
    secondary = WibColors.Purple,
    onSecondary = WibColors.White,
    secondaryContainer = Color(0xFFEADDFF),
    onSecondaryContainer = Color(0xFF25005A),
    background = Color(0xFFF6F7FB),
    onBackground = Color(0xFF0B0D12),
    surface = WibColors.White,
    onSurface = Color(0xFF0B0D12),
    surfaceVariant = Color(0xFFE8EBF2),
    onSurfaceVariant = Color(0xFF4A5263),
    outline = Color(0xFFC3C8D4),
    error = Color(0xFFD1123A)
)

private val AppTypography = Typography(
    headlineLarge = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
)

@Composable
fun WorldTheme(themeMode: String, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        else -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (dark) DarkScheme else LightScheme,
        typography = AppTypography,
        content = content
    )
}
