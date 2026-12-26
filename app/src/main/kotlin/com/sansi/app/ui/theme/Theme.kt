package com.sansi.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.sansi.app.data.ThemeMode

@Immutable
data class ZenPalette(
    val isDark: Boolean,
    val bg: Color,
    val border: Color,
    val fg: Color,
    val muted: Color,
    val primaryBg: Color,
    val primaryFg: Color,
    val navPill: Color,
)

val LightZenPalette = ZenPalette(
    isDark = false,
    bg = Color(0xFFFFFFFF),
    border = Color(0xFFE5E5E5),
    fg = Color(0xFF111111),
    muted = Color(0xFF737373),
    primaryBg = Color(0xFF111111),
    primaryFg = Color(0xFFFFFFFF),
    navPill = Color(0xFFF0F0F0),
)

val DarkZenPalette = ZenPalette(
    isDark = true,
    bg = Color(0xFF000000),
    border = Color(0xFF262626),
    fg = Color(0xFFFFFFFF),
    muted = Color(0xFF8E8E93),
    primaryBg = Color(0xFFFFFFFF),
    primaryFg = Color(0xFF000000),
    navPill = Color(0xFF2C2C2E),
)

val LocalZenPalette = staticCompositionLocalOf { LightZenPalette }

private val ZenTypographyDefinition = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = 1.0.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 38.sp,
        letterSpacing = 0.9.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 25.sp,
        lineHeight = 34.sp,
        letterSpacing = 0.8.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.7.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.7.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 25.sp,
        letterSpacing = 0.8.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.8.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.95.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.8.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.85.sp,
    ),
)

@Composable
fun resolveIsDarkTheme(themeMode: ThemeMode): Boolean {
    return when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
}

@Composable
fun Theme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val dark = resolveIsDarkTheme(themeMode)
    val palette = if (dark) DarkZenPalette else LightZenPalette

    val m3Scheme = if (dark) {
        darkColorScheme(
            background = palette.bg,
            surface = palette.bg,
            surfaceVariant = palette.bg,
            onBackground = palette.fg,
            onSurface = palette.fg,
            onSurfaceVariant = palette.muted,
            primary = palette.primaryBg,
            onPrimary = palette.primaryFg,
            outline = palette.border,
            outlineVariant = palette.border,
        )
    } else {
        lightColorScheme(
            background = palette.bg,
            surface = palette.bg,
            surfaceVariant = palette.bg,
            onBackground = palette.fg,
            onSurface = palette.fg,
            onSurfaceVariant = palette.muted,
            primary = palette.primaryBg,
            onPrimary = palette.primaryFg,
            outline = palette.border,
            outlineVariant = palette.border,
        )
    }

    CompositionLocalProvider(LocalZenPalette provides palette) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = ZenTypographyDefinition,
            content = content,
        )
    }
}
