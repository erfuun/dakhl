package com.hesab.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

val LocalAppleColors = staticCompositionLocalOf { LightApplePalette }

object AppleTheme {
  val colors: AppleColorPalette
    @Composable get() = LocalAppleColors.current
}

private val LightColorScheme =
  lightColorScheme(
    primary = LightApplePalette.systemBlue,
    onPrimary = Color.White,
    primaryContainer = LightApplePalette.systemBlue,
    onPrimaryContainer = Color.White,
    secondary = LightApplePalette.systemIndigo,
    onSecondary = Color.White,
    background = LightApplePalette.groupedBackground,
    onBackground = LightApplePalette.label,
    surface = LightApplePalette.cardBackground,
    onSurface = LightApplePalette.label,
    surfaceVariant = LightApplePalette.fill,
    onSurfaceVariant = LightApplePalette.secondaryLabel,
    surfaceContainerLow = LightApplePalette.cardBackground,
    surfaceContainer = LightApplePalette.cardBackground,
    surfaceContainerHigh = LightApplePalette.elevatedBackground,
    surfaceContainerHighest = LightApplePalette.fill,
    outline = LightApplePalette.separator,
    outlineVariant = LightApplePalette.separator,
    error = LightApplePalette.systemRed,
    onError = Color.White,
  )

private val DarkColorScheme =
  darkColorScheme(
    primary = DarkApplePalette.systemBlue,
    onPrimary = Color.White,
    primaryContainer = DarkApplePalette.systemBlue,
    onPrimaryContainer = Color.White,
    secondary = DarkApplePalette.systemIndigo,
    onSecondary = Color.White,
    background = DarkApplePalette.groupedBackground,
    onBackground = DarkApplePalette.label,
    surface = DarkApplePalette.cardBackground,
    onSurface = DarkApplePalette.label,
    surfaceVariant = DarkApplePalette.fill,
    onSurfaceVariant = DarkApplePalette.secondaryLabel,
    surfaceContainerLow = DarkApplePalette.cardBackground,
    surfaceContainer = DarkApplePalette.cardBackground,
    surfaceContainerHigh = DarkApplePalette.elevatedBackground,
    surfaceContainerHighest = DarkApplePalette.fill,
    outline = DarkApplePalette.separator,
    outlineVariant = DarkApplePalette.separator,
    error = DarkApplePalette.systemRed,
    onError = Color.White,
  )

@Composable
fun HesabTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val applePalette = if (darkTheme) DarkApplePalette else LightApplePalette
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

  CompositionLocalProvider(
    LocalLayoutDirection provides LayoutDirection.Rtl,
    LocalAppleColors provides applePalette,
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = Typography,
      content = content,
    )
  }
}
