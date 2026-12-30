package com.example.melody.app.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val MelodyColors = darkColorScheme(
    primary = Color(0xFF9EE7D1),
    onPrimary = Color(0xFF09271F),
    secondary = Color(0xFFC3B5FF),
    onSecondary = Color(0xFF241A4A),
    background = Color(0xFF0C0E14),
    onBackground = Color(0xFFF2F3F8),
    surface = Color(0xFF171A23),
    onSurface = Color(0xFFF2F3F8),
    surfaceVariant = Color(0xFF222632),
    onSurfaceVariant = Color(0xFFB7BCCB),
    outline = Color(0xFF404654),
)

@Composable
fun MelodyTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = MelodyColors, content = content)
}
