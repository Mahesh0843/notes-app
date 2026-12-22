package com.padnotes.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF2F5DA8),
    onPrimary = Color.White,
    secondaryContainer = Color(0xFFDCE5F4),
    onSecondaryContainer = Color(0xFF1B3A6B),
    background = Color(0xFFF4F3F0),
    onBackground = Color(0xFF1C1B1A),
    surface = Color.White,
    onSurface = Color(0xFF1C1B1A),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF9DBCF0),
    onPrimary = Color(0xFF14305E),
    secondaryContainer = Color(0xFF2A3A56),
    onSecondaryContainer = Color(0xFFD5E2FA),
    background = Color(0xFF161616),
    onBackground = Color(0xFFECEAE6),
    surface = Color(0xFF222120),
    onSurface = Color(0xFFECEAE6),
)

@Composable
fun PadNotesTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
