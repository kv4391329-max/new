package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme =
  darkColorScheme(
    primary = EmeraldPrimaryDark,
    onPrimary = OnEmeraldDark,
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = OnEmeraldContainerDark,
    secondary = SkySecondaryDark,
    onSecondary = OnSkyDark,
    secondaryContainer = SkyContainerDark,
    onSecondaryContainer = OnSkyContainerDark,
    background = ObsidianBackground,
    onBackground = OnObsidianText,
    surface = ObsidianSurface,
    onSurface = OnObsidianText,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = OnObsidianMuted,
    outline = ObsidianOutline,
    error = StatusError,
  )

private val LightColorScheme =
  lightColorScheme(
    primary = EmeraldPrimaryLight,
    onPrimary = OnEmeraldLight,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = OnEmeraldContainerLight,
    secondary = SkySecondaryLight,
    onSecondary = OnSkyLight,
    secondaryContainer = SkyContainerLight,
    onSecondaryContainer = OnSkyContainerLight,
    background = CloudBackground,
    onBackground = OnCloudText,
    surface = CloudSurface,
    onSurface = OnCloudText,
    surfaceVariant = CloudSurfaceVariant,
    onSurfaceVariant = OnCloudMuted,
    outline = CloudOutline,
    error = StatusError,
  )

@Composable
fun RuVoiceImeTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

  MaterialTheme(
    colorScheme = colorScheme,
    typography = Typography,
    content = content,
  )
}
