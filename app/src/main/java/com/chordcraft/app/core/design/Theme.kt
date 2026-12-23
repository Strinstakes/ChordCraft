package com.chordcraft.app.core.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val ObsidianBg = Color(0xFF0B1218)
val StudioSurface = Color(0xFF111B24)
val StudioSurfaceHigh = Color(0xFF182531)
val StudioSurfaceHighest = Color(0xFF20303F)
val EmeraldAccent = Color(0xFF22C55E)
val AmberRoot = Color(0xFFF59E0B)
val SkyWave = Color(0xFF38BDF8)
val CoralWarn = Color(0xFFEF4444)

private val ChordCraftColorScheme = darkColorScheme(
    primary = EmeraldAccent,
    onPrimary = Color(0xFF052E16),
    primaryContainer = Color(0xFF14532D),
    onPrimaryContainer = Color(0xFFDCFCE7),
    secondary = SkyWave,
    onSecondary = Color(0xFF082F49),
    secondaryContainer = Color(0xFF0C4A6E),
    onSecondaryContainer = Color(0xFFE0F2FE),
    tertiary = AmberRoot,
    onTertiary = Color(0xFF451A03),
    background = ObsidianBg,
    onBackground = Color(0xFFF1F5F9),
    surface = StudioSurface,
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = StudioSurfaceHigh,
    onSurfaceVariant = Color(0xFF94A3B8),
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceHigh,
    surfaceContainerHigh = StudioSurfaceHighest,
    error = CoralWarn,
    outline = Color(0xFF334155)
)

@Composable
fun ChordCraftTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ChordCraftColorScheme,
        typography = Typography(),
        content = content
    )
}
