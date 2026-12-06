package com.gostupid.launcher

import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape

/**
 * LightOS Design System — Material3 tokens
 *
 * True black (#000000) for lock screen OLED backgrounds.
 * Surface dark (#131313) for general surfaces.
 * White primary for text on dark backgrounds.
 * Monochrome palette with semantic token mapping.
 */
@OptIn(ExperimentalTextApi::class)
private fun variable(res: Int, weight: Int) =
    Font(res, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

// FontFamilies
/** The one typeface: Outfit (SIL Open Font License). Small labels stay in the typewriter face. */
val Outfit = FontFamily(
    Font(R.font.outfit_300, FontWeight.Light),
    Font(R.font.outfit_400, FontWeight.Normal),
    Font(R.font.outfit_500, FontWeight.Medium),
    Font(R.font.outfit_600, FontWeight.SemiBold),
    Font(R.font.outfit_700, FontWeight.Bold),
)
// Older screens name their headline and body faces separately; both are Outfit now.
val Grotesk = Outfit
val Geist = Outfit

val Mono = FontFamily(
    variable(R.font.jetbrains_mono, 400),
    variable(R.font.jetbrains_mono, 500),
    variable(R.font.jetbrains_mono, 600),
)

// LightOS ColorScheme — monochrome, true black for lock screen
private val LightOsColorScheme = darkColorScheme(
    // Primary = White (text on dark)
    primary = Color.White,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF1C1C1C), // surfaceContainer
    onPrimaryContainer = Color.White,

    // Secondary = Muted text
    secondary = Color(0xFFC8C6C5), // onSurfaceVariant
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF111111), // surfaceVariant
    onSecondaryContainer = Color.White,

    // Tertiary = Same as secondary for monochrome
    tertiary = Color(0xFFC8C6C5),
    onTertiary = Color.Black,

    // Background/Surface
    background = Color(0xFF000000), // surface
    onBackground = Color.White,
    surface = Color(0xFF000000),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF111111),
    onSurfaceVariant = Color(0xFFC8C6C5),
    surfaceContainer = Color(0xFF1C1C1C),
    surfaceContainerHigh = Color(0xFF383939),
    surfaceTint = Color.Transparent,

    // Outlines
    outline = Color(0xFF5A5A5A),
    outlineVariant = Color(0xFF343535),

    // Error
    error = Color(0xFFFFB4AB),
    onError = Color.Black,
)

/** Lock screen override: true black (#000000) for OLED */
val LockScreenColorScheme = LightOsColorScheme.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainer = Color(0xFF0A0A0A),
    surfaceContainerHigh = Color(0xFF1A1A1A),
)

// LightOS Typography scale
val LightOsTypography = Typography(
    // Display — Space Grotesk for large headlines
    displayLarge = TextStyle(
        fontFamily = Grotesk, fontWeight = FontWeight.Medium, fontSize = 64.sp,
        lineHeight = 64.sp, letterSpacing = (-0.04).em, color = LightOsColorScheme.onSurface
    ),
    displayMedium = TextStyle(
        fontFamily = Grotesk, fontWeight = FontWeight.Medium, fontSize = 44.sp,
        lineHeight = 44.sp, letterSpacing = (-0.02).em, color = LightOsColorScheme.onSurface
    ),
    displaySmall = TextStyle(
        fontFamily = Grotesk, fontWeight = FontWeight.Medium, fontSize = 28.sp,
        letterSpacing = (-0.02).em, color = LightOsColorScheme.onSurface
    ),

    // Headlines
    headlineLarge = TextStyle(
        fontFamily = Grotesk, fontWeight = FontWeight.Medium, fontSize = 28.sp,
        letterSpacing = (-0.02).em, color = LightOsColorScheme.onSurface
    ),
    headlineMedium = TextStyle(
        fontFamily = Grotesk, fontWeight = FontWeight.Medium, fontSize = 24.sp,
        letterSpacing = (-0.02).em, color = LightOsColorScheme.onSurface
    ),

    // Titles
    titleLarge = TextStyle(
        fontFamily = Grotesk, fontWeight = FontWeight.Medium, fontSize = 22.sp,
        letterSpacing = (-0.01).em, color = LightOsColorScheme.onSurface
    ),
    titleMedium = TextStyle(
        fontFamily = Geist, fontWeight = FontWeight.Medium, fontSize = 17.sp,
        lineHeight = 26.sp, color = LightOsColorScheme.onSurface
    ),
    titleSmall = TextStyle(
        fontFamily = Geist, fontWeight = FontWeight.Medium, fontSize = 15.sp,
        lineHeight = 24.sp, color = LightOsColorScheme.onSurface
    ),

    // Body — Geist for readable text
    bodyLarge = TextStyle(
        fontFamily = Geist, fontWeight = FontWeight.Normal, fontSize = 17.sp,
        lineHeight = 26.sp, color = LightOsColorScheme.onSurface
    ),
    bodyMedium = TextStyle(
        fontFamily = Geist, fontWeight = FontWeight.Normal, fontSize = 15.sp,
        lineHeight = 24.sp, color = LightOsColorScheme.onSurface
    ),
    bodySmall = TextStyle(
        fontFamily = Geist, fontWeight = FontWeight.Normal, fontSize = 13.sp,
        lineHeight = 20.sp, color = LightOsColorScheme.onSurfaceVariant
    ),

    // Labels — JetBrains Mono for data/monospace
    labelLarge = TextStyle(
        fontFamily = Mono, fontWeight = FontWeight.SemiBold, fontSize = 12.sp,
        letterSpacing = 0.12.em, color = LightOsColorScheme.onSurfaceVariant
    ),
    labelMedium = TextStyle(
        fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 11.sp,
        letterSpacing = 0.12.em, color = LightOsColorScheme.onSurfaceVariant
    ),
    labelSmall = TextStyle(
        fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 9.sp,
        letterSpacing = 0.12.em, color = LightOsColorScheme.outline
    ),
)

// LightOS Shape scale
val LightOsShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),   // Chips, small buttons
    small = RoundedCornerShape(8.dp),         // Text fields, search bars
    medium = RoundedCornerShape(12.dp),       // Cards, tiles, sheets
    large = RoundedCornerShape(16.dp),        // Modal sheets, large cards
    extraLarge = RoundedCornerShape(28.dp),   // Full-screen containers
)

/** GoTheme composable — wraps MaterialTheme with LightOS tokens */
@Composable
fun GoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightOsColorScheme,
        typography = LightOsTypography,
        shapes = LightOsShapes,
        content = content
    )
}

/** Lock screen theme — true black for OLED */
@Composable
fun GoThemeLockScreen(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LockScreenColorScheme,
        typography = LightOsTypography,
        shapes = LightOsShapes,
        content = content
    )
}

/** CompositionLocal for quick access to design tokens */
data class DesignTokens(
    val spacing: SpacingTokens = SpacingTokens(),
    val elevation: ElevationTokens = ElevationTokens(),
)

data class SpacingTokens(
    val xs: androidx.compose.ui.unit.Dp = 4.dp,      // 4
    val sm: androidx.compose.ui.unit.Dp = 8.dp,      // 8
    val md: androidx.compose.ui.unit.Dp = 12.dp,     // 12
    val lg: androidx.compose.ui.unit.Dp = 16.dp,     // 16
    val xl: androidx.compose.ui.unit.Dp = 24.dp,     // 24 (screen padding)
    val xxl: androidx.compose.ui.unit.Dp = 32.dp,    // 32
    val xxxl: androidx.compose.ui.unit.Dp = 48.dp,   // 48
)

data class ElevationTokens(
    val level0: androidx.compose.ui.unit.Dp = 0.dp,
    val level1: androidx.compose.ui.unit.Dp = 1.dp,
    val level2: androidx.compose.ui.unit.Dp = 4.dp,
    val level3: androidx.compose.ui.unit.Dp = 8.dp,
    val level4: androidx.compose.ui.unit.Dp = 16.dp,
)

val LocalDesignTokens = staticCompositionLocalOf { DesignTokens() }

@Composable
fun ProvideDesignTokens(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDesignTokens provides DesignTokens(), content = content)
}