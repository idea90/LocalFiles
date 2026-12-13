package io.github.idea90.localfiles.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// One deep green, one mint accent, warm off-white paper. Same colours as LocalScan and the app icon.
private val Green = Color(0xFF145C52)
private val GreenDark = Color(0xFF0D3F38)
private val Mint = Color(0xFF9FE2CF)
private val Paper = Color(0xFFF7F5EF)

private val Light = lightColorScheme(
    primary = Green,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEBE2),
    onPrimaryContainer = GreenDark,
    secondary = Color(0xFF4B635E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDE7E3),
    onSecondaryContainer = Color(0xFF1E2C29),
    background = Paper,
    onBackground = Color(0xFF1B1F1E),
    surface = Paper,
    onSurface = Color(0xFF1B1F1E),
    surfaceVariant = Color(0xFFE4E6E0),
    onSurfaceVariant = Color(0xFF555E5B),
    surfaceContainer = Color(0xFFEEEDE6),
    surfaceContainerHigh = Color(0xFFE8E7E0),
    outline = Color(0xFF7A8380),
    error = Color(0xFFB3261E),
)

private val Dark = darkColorScheme(
    primary = Mint,
    onPrimary = GreenDark,
    primaryContainer = Green,
    onPrimaryContainer = Color(0xFFCDEBE2),
    secondary = Color(0xFFB3CBC5),
    onSecondary = Color(0xFF1E3530),
    secondaryContainer = Color(0xFF34443F),
    onSecondaryContainer = Color(0xFFDDE7E3),
    background = Color(0xFF111413),
    onBackground = Color(0xFFE2E3DF),
    surface = Color(0xFF111413),
    onSurface = Color(0xFFE2E3DF),
    surfaceVariant = Color(0xFF2C3230),
    onSurfaceVariant = Color(0xFFBEC6C3),
    surfaceContainer = Color(0xFF1B1F1E),
    surfaceContainerHigh = Color(0xFF232826),
    outline = Color(0xFF889290),
    error = Color(0xFFF2B8B5),
)

@Composable
fun LocalFilesTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
