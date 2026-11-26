package com.alva.companion.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Protocol Bench tokens — background, foreground, accent from the selected design.
val Background = Color(0xFF0E1116)
val Surface = Color(0xFF151A21)
val SurfaceHigh = Color(0xFF1D242D)
val Foreground = Color(0xFFE8EDF2)
val Heading = Color(0xFFF2F6FA)
val Muted = Color(0xFF8A97A5)
val Accent = Color(0xFF35D07F)
val AccentDim = Color(0xFF1E6B47)
val Border = Color(0xFF2A323C)
val Danger = Color(0xFFE5484D)

val Mono = FontFamily.Monospace

private val DarkScheme = darkColorScheme(
    primary = Accent,
    onPrimary = Color(0xFF062B1A),
    background = Background,
    onBackground = Foreground,
    surface = Surface,
    onSurface = Foreground,
    surfaceVariant = SurfaceHigh,
    onSurfaceVariant = Muted,
    outline = Border,
    error = Danger,
)

private val BenchTypography = Typography(
    displaySmall = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = Heading),
    titleLarge = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Heading),
    titleMedium = TextStyle(fontFamily = Mono, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Heading),
    bodyLarge = TextStyle(fontFamily = Mono, fontSize = 14.sp, color = Foreground),
    bodyMedium = TextStyle(fontFamily = Mono, fontSize = 12.sp, color = Foreground),
    bodySmall = TextStyle(fontFamily = Mono, fontSize = 11.sp, color = Muted),
    labelLarge = TextStyle(fontFamily = Mono, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = Heading),
    labelMedium = TextStyle(fontFamily = Mono, fontSize = 10.sp, color = Muted),
)

@Composable
fun AlvaCompanionTheme(content: @Composable () -> Unit) {
    // Instrument-panel look is dark-only by design; light system theme does not change it.
    isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = DarkScheme,
        typography = BenchTypography,
        content = content,
    )
}
