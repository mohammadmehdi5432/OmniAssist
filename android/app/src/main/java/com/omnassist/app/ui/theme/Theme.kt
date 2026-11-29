package com.omnassist.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Teal = Color(0xFF0F3D3E)
private val Mist = Color(0xFFE8F4F3)
private val Sand = Color(0xFFF7F3EC)
private val Ink = Color(0xFF142126)
private val Accent = Color(0xFFC45C26)

private val LightColors = lightColorScheme(
    primary = Teal,
    onPrimary = Color.White,
    secondary = Accent,
    onSecondary = Color.White,
    background = Sand,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = Mist,
    onSurfaceVariant = Ink.copy(alpha = 0.75f),
)

private val DarkColors = darkColorScheme(
    primary = Mist,
    onPrimary = Teal,
    secondary = Accent,
    onSecondary = Color.White,
    background = Color(0xFF10181A),
    onBackground = Mist,
    surface = Color(0xFF1A2426),
    onSurface = Mist,
    surfaceVariant = Color(0xFF243033),
    onSurfaceVariant = Mist.copy(alpha = 0.8f),
)

@Composable
fun OmniAssistTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        content = content,
    )
}
