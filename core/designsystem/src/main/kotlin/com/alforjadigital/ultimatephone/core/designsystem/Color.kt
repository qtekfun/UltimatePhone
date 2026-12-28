package com.alforjadigital.ultimatephone.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * The brand palette: the green of the launcher icon with its mint, and a blue for what must stand apart from both. The tonal
 * values follow Material's tones and are checked against WCAG AA by `BrandColorsTest`. The brand scheme is the default;
 * "Use system colours" switches to Material You instead.
 */
object BrandColors {
    /** Background of the launcher icon. */
    val Green = Color(0xFF0C7A3E)

    /** Second colour of the launcher icon. Decorative glows and the ringing pulse; text never sits on it without a check. */
    val Mint = Color(0xFF8FE8B0)
}

/** Light brand scheme. Green primary, grey-green secondary, blue tertiary, near-white green-tinted surfaces. */
internal val LightBrandColorScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF0C7A3E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF9CF6B4),
    onPrimaryContainer = Color(0xFF00210C),
    inversePrimary = Color(0xFF82D99A),
    secondary = Color(0xFF4E6354),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCDE8D1),
    onSecondaryContainer = Color(0xFF0C1F12),
    tertiary = Color(0xFF2F6573),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFBEEAF6),
    onTertiaryContainer = Color(0xFF001F26),
    background = Color(0xFFF5FBF3),
    onBackground = Color(0xFF171D18),
    surface = Color(0xFFF5FBF3),
    onSurface = Color(0xFF171D18),
    surfaceVariant = Color(0xFFDCE5DA),
    onSurfaceVariant = Color(0xFF414942),
    surfaceTint = Color(0xFF0C7A3E),
    inverseSurface = Color(0xFF2C322D),
    inverseOnSurface = Color(0xFFECF2EA),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    outline = Color(0xFF5F6960),
    outlineVariant = Color(0xFFC1C9BF),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFF5FBF3),
    surfaceDim = Color(0xFFD5DCD3),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEFF5ED),
    surfaceContainer = Color(0xFFE9F0E7),
    surfaceContainerHigh = Color(0xFFE3EAE1),
    surfaceContainerHighest = Color(0xFFDEE6DC)
)

/** Dark brand scheme: the same hues, with a light green primary on near-black surfaces. */
internal val DarkBrandColorScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFF82D99A),
    onPrimary = Color(0xFF00391A),
    primaryContainer = Color(0xFF00522A),
    onPrimaryContainer = Color(0xFF9CF6B4),
    inversePrimary = Color(0xFF0C7A3E),
    secondary = Color(0xFFB4CCB8),
    onSecondary = Color(0xFF203527),
    secondaryContainer = Color(0xFF374B3B),
    onSecondaryContainer = Color(0xFFD1E8D3),
    tertiary = Color(0xFFA2CEDB),
    onTertiary = Color(0xFF013641),
    tertiaryContainer = Color(0xFF1F4D58),
    onTertiaryContainer = Color(0xFFBEEAF6),
    background = Color(0xFF0F1510),
    onBackground = Color(0xFFDFE4DC),
    surface = Color(0xFF0F1510),
    onSurface = Color(0xFFDFE4DC),
    surfaceVariant = Color(0xFF414942),
    onSurfaceVariant = Color(0xFFC1C9BF),
    surfaceTint = Color(0xFF82D99A),
    inverseSurface = Color(0xFFDFE4DC),
    inverseOnSurface = Color(0xFF2C322D),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF8B938A),
    outlineVariant = Color(0xFF414942),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF353B35),
    surfaceDim = Color(0xFF0F1510),
    surfaceContainerLowest = Color(0xFF0A0F0B),
    surfaceContainerLow = Color(0xFF171D18),
    surfaceContainer = Color(0xFF1B211C),
    surfaceContainerHigh = Color(0xFF252B26),
    surfaceContainerHighest = Color(0xFF303630)
)

/** The brand colour scheme for a light or a dark theme. */
fun brandColorScheme(dark: Boolean): ColorScheme = if (dark) DarkBrandColorScheme else LightBrandColorScheme
