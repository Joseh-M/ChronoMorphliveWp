package com.chronomorph.livewp.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val ChronoDarkScheme = darkColorScheme(
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF04131C),
    secondary = Color(0xFFA855F7),
    onSecondary = Color(0xFF19062E),
    tertiary = Color(0xFF10B981),
    background = Color(0xFF070A12),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF0E1422),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1B2438),
    onSurfaceVariant = Color(0xFFCBD5E1)
)

@Composable
fun ChronoMorphTheme(content: @Composable () -> Unit) {
    // Dark-mode first and consumer-ready across all screens
    MaterialTheme(
        colorScheme = ChronoDarkScheme,
        content = content
    )
}
