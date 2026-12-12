package com.dayline.calendar.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val NightBackground = Color(0xFF0D1018)
val NightSurface = Color(0xFF151B27)
val NightSurfaceRaised = Color(0xFF1C2433)
val NightOutline = Color(0xFF2B3547)
val InkPrimary = Color(0xFFF2F2FA)
val InkSecondary = Color(0xFFA7B0C2)
val AccentLavender = Color(0xFFA99BFF)
val AccentMint = Color(0xFF83D9C8)
val AccentCoral = Color(0xFFFFA88D)

private val DaylineDarkColors = darkColorScheme(
    primary = AccentLavender,
    onPrimary = Color(0xFF171329),
    secondary = AccentMint,
    onSecondary = Color(0xFF10231F),
    tertiary = AccentCoral,
    background = NightBackground,
    onBackground = InkPrimary,
    surface = NightSurface,
    onSurface = InkPrimary,
    surfaceVariant = NightSurfaceRaised,
    onSurfaceVariant = InkSecondary,
    outline = NightOutline,
    error = Color(0xFFFF8585)
)

@Composable
fun DaylineTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DaylineDarkColors,
        content = content
    )
}
