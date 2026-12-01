package com.nispax.lockd.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LockdColors = darkColorScheme(
    primary = Color(0xFFE5E5E8),
    onPrimary = Color(0xFF0B0C0E),
    secondary = Color(0xFFAAAAB2),
    onSecondary = Color(0xFF101114),
    background = Color(0xFF08090B),
    onBackground = Color(0xFFF2F2F4),
    surface = Color(0xFF111216),
    onSurface = Color(0xFFF2F2F4),
    surfaceVariant = Color(0xFF1B1C21),
    onSurfaceVariant = Color(0xFFB2B2BA),
    outline = Color(0xFF34353B)
)

@Composable
fun LockdTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LockdColors, content = content)
}
