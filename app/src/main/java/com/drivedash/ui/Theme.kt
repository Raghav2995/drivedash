package com.drivedash.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drivedash.domain.ThemeMode
import com.drivedash.domain.ThemePalette

private fun ocean(dark: Boolean): ColorScheme = if (dark) darkColorScheme(
    primary = Color(0xFF7DD9FA), onPrimary = Color(0xFF003548),
    secondary = Color(0xFF73DDBB), onSecondary = Color(0xFF00382B),
    tertiary = Color(0xFF9DBBFF),
    background = Color(0xFF0B1119), surface = Color(0xFF101821),
    surfaceContainerLow = Color(0xFF161F2B), surfaceContainerHigh = Color(0xFF222F40),
) else lightColorScheme(
    primary = Color(0xFF006A8C), onPrimary = Color.White,
    secondary = Color(0xFF006B52), onSecondary = Color.White,
    tertiary = Color(0xFF425F9D),
    background = Color(0xFFF4F9FC), surface = Color(0xFFFBFCFF),
    surfaceContainerLow = Color(0xFFEAF2F7), surfaceContainerHigh = Color(0xFFDCE8EF),
)

private fun ember(dark: Boolean): ColorScheme = if (dark) darkColorScheme(
    primary = Color(0xFFFFBB73), onPrimary = Color(0xFF4A2500),
    secondary = Color(0xFFFFA5B0), onSecondary = Color(0xFF511D28),
    tertiary = Color(0xFFE4C0FF),
    background = Color(0xFF17100F), surface = Color(0xFF201716),
    surfaceContainerLow = Color(0xFF2A1D1C), surfaceContainerHigh = Color(0xFF3A2926),
) else lightColorScheme(
    primary = Color(0xFF965000), onPrimary = Color.White,
    secondary = Color(0xFFA33E52), onSecondary = Color.White,
    tertiary = Color(0xFF684A8D),
    background = Color(0xFFFFF8F4), surface = Color(0xFFFFFBF8),
    surfaceContainerLow = Color(0xFFF7ECE6), surfaceContainerHigh = Color(0xFFEEDDD4),
)

private val base = Typography()
private val AppTypography = base.copy(
    displayMedium = base.displayMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-1).sp),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    labelMedium = base.labelMedium.copy(letterSpacing = 0.8.sp),
)

@Composable
fun DriveDashTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    palette: ThemePalette = ThemePalette.OCEAN,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val scheme = when (palette) {
        ThemePalette.OCEAN -> ocean(dark)
        ThemePalette.EMBER -> ember(dark)
    }
    MaterialTheme(
        colorScheme = scheme, typography = AppTypography,
        shapes = Shapes(large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(28.dp)),
        content = content,
    )
}
