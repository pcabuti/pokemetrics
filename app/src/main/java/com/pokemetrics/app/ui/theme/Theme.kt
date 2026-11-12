package com.pokemetrics.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle

// Paleta propia: rojo Pokédex sobre grises cálidos neutros (sin el morado de
// serie de Material 3). Sigue el modo oscuro del sistema.

private val Light = lightColorScheme(
    primary = Color(0xFFC0333A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD7),
    onPrimaryContainer = Color(0xFF410006),
    secondary = Color(0xFF4A5A6A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDE5EF),
    onSecondaryContainer = Color(0xFF14202B),
    tertiary = Color(0xFF2F7A68),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFCDEBE2),
    onTertiaryContainer = Color(0xFF00201A),
    background = Color(0xFFFAF8F7),
    onBackground = Color(0xFF1D1B1A),
    surface = Color(0xFFFAF8F7),
    onSurface = Color(0xFF1D1B1A),
    surfaceVariant = Color(0xFFEFEAE8),
    onSurfaceVariant = Color(0xFF57514F),
    outline = Color(0xFF8A8280),
    outlineVariant = Color(0xFFD9D2CF),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF5F2F1),
    surfaceContainer = Color(0xFFF0EDEC),
    surfaceContainerHigh = Color(0xFFEAE6E5),
    surfaceContainerHighest = Color(0xFFE4E0DF),
    surfaceBright = Color(0xFFFAF8F7),
    surfaceDim = Color(0xFFDCD8D7),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFFFB3AD),
    onPrimary = Color(0xFF68000F),
    primaryContainer = Color(0xFF8F1A23),
    onPrimaryContainer = Color(0xFFFFDAD7),
    secondary = Color(0xFFB9C8D8),
    onSecondary = Color(0xFF23323F),
    secondaryContainer = Color(0xFF3A4957),
    onSecondaryContainer = Color(0xFFDDE5EF),
    tertiary = Color(0xFF8ED3C0),
    onTertiary = Color(0xFF00382E),
    tertiaryContainer = Color(0xFF155244),
    onTertiaryContainer = Color(0xFFCDEBE2),
    background = Color(0xFF141313),
    onBackground = Color(0xFFE7E2E0),
    surface = Color(0xFF141313),
    onSurface = Color(0xFFE7E2E0),
    surfaceVariant = Color(0xFF2B2928),
    onSurfaceVariant = Color(0xFFCBC4C1),
    outline = Color(0xFF948E8B),
    outlineVariant = Color(0xFF45403E),
    surfaceContainerLowest = Color(0xFF0F0E0E),
    surfaceContainerLow = Color(0xFF1C1B1A),
    surfaceContainer = Color(0xFF201F1E),
    surfaceContainerHigh = Color(0xFF2A2928),
    surfaceContainerHighest = Color(0xFF353433),
    surfaceBright = Color(0xFF3A3938),
    surfaceDim = Color(0xFF141313),
)

@Composable
fun PokemetricsTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}

/** Números que no bailan: todas las cifras del mismo ancho. */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")
