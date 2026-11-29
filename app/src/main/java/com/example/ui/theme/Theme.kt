package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val ArushiDarkColorScheme =
  darkColorScheme(
    primary = AuroraTeal,
    onPrimary = VoidMidnight,
    secondary = ElectricViolet,
    onSecondary = TextPrimary,
    tertiary = WarmCoral,
    background = VoidMidnight,
    onBackground = TextPrimary,
    surface = DeepSlate,
    onSurface = TextPrimary,
    surfaceVariant = ElevatedSlate,
    onSurfaceVariant = TextSecondary,
    error = CrimsonAlert,
    onError = VoidMidnight,
    outline = GlassBorder,
  )

@Composable
fun ArushiTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = ArushiDarkColorScheme,
    typography = ArushiTypography,
    content = content,
  )
}
