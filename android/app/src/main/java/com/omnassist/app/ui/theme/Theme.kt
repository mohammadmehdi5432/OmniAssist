package com.omnassist.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.omnassist.app.R

/** Yekan Bakh — primary UI font (Persian + Latin). */
val OmniFont = FontFamily(
    Font(R.font.yekanbakh_regular, FontWeight.Normal),
    Font(R.font.yekanbakh_regular, FontWeight.Medium),
    Font(R.font.yekanbakh_bold, FontWeight.SemiBold),
    Font(R.font.yekanbakh_bold, FontWeight.Bold),
)

private val Navy = Color(0xFF0B1F33)
private val Blue = Color(0xFF2F6FED)
private val BlueDeep = Color(0xFF1D4ED8)
private val Sky = Color(0xFFEEF3FF)
private val Mist = Color(0xFFF3F5F9)
private val Line = Color(0xFFD8DEE9)
private val Body = Color(0xFF243247)
private val Mute = Color(0xFF6B778C)

private val LightColors = lightColorScheme(
    primary = Blue,
    onPrimary = Color.White,
    primaryContainer = Sky,
    onPrimaryContainer = BlueDeep,
    secondary = Navy,
    onSecondary = Color.White,
    background = Mist,
    onBackground = Navy,
    surface = Color.White,
    onSurface = Body,
    surfaceVariant = Sky,
    onSurfaceVariant = Mute,
    outline = Line,
    error = Color(0xFFC62828),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8BB4FF),
    onPrimary = Color(0xFF07111F),
    primaryContainer = Color(0xFF1A2F55),
    onPrimaryContainer = Color(0xFFDCE8FF),
    secondary = Color(0xFFD7E3F4),
    onSecondary = Color(0xFF0B1F33),
    background = Color(0xFF0A121C),
    onBackground = Color(0xFFE8EEF7),
    surface = Color(0xFF121C2A),
    onSurface = Color(0xFFE8EEF7),
    surfaceVariant = Color(0xFF1B2838),
    onSurfaceVariant = Color(0xFF9AA8BC),
    outline = Color(0xFF334155),
    error = Color(0xFFFF8A80),
)

private val Type = Typography(
    displaySmall = TextStyle(fontFamily = OmniFont, fontWeight = FontWeight.Bold, fontSize = 28.sp, letterSpacing = (-0.4).sp),
    headlineMedium = TextStyle(fontFamily = OmniFont, fontWeight = FontWeight.Bold, fontSize = 24.sp),
    titleLarge = TextStyle(fontFamily = OmniFont, fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
    titleMedium = TextStyle(fontFamily = OmniFont, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyLarge = TextStyle(fontFamily = OmniFont, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 26.sp),
    bodyMedium = TextStyle(fontFamily = OmniFont, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = OmniFont, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = OmniFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
)

@Composable
fun OmniAssistTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        typography = Type,
        content = content,
    )
}
