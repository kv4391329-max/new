package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val LocalTextFieldFocusReporter = compositionLocalOf<(Boolean) -> Unit> { {} }

fun Modifier.trackTextFocus(): Modifier = composed {
    val reportFocus = LocalTextFieldFocusReporter.current
    var wasFocused by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        onDispose {
            if (wasFocused) reportFocus(false)
        }
    }
    this.onFocusChanged { state ->
        val now = state.isFocused
        if (now != wasFocused) {
            wasFocused = now
            reportFocus(now)
        }
    }
}

private val StudioDarkColorScheme = darkColorScheme(
    primary = StudioCyan,
    onPrimary = Color(0xFF00242A),
    primaryContainer = Color(0xFF003B46),
    onPrimaryContainer = Color(0xFFA6F4FF),
    secondary = StudioAmber,
    onSecondary = Color(0xFF281900),
    secondaryContainer = Color(0xFF3E2B00),
    onSecondaryContainer = Color(0xFFFFDEA6),
    tertiary = StudioViolet,
    onTertiary = Color(0xFF1F004D),
    background = StudioObsidian,
    onBackground = StudioTextPrimary,
    surface = StudioPanelDark,
    onSurface = StudioTextPrimary,
    surfaceVariant = StudioPanelElevated,
    onSurfaceVariant = StudioTextSecondary,
    outline = StudioBorder,
    outlineVariant = StudioBorderSubtle,
    error = StudioPlayheadRed,
    onError = Color.White,
)

private val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(18.dp),
)

@Composable
fun KinoCutTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StudioDarkColorScheme,
        typography = Typography,
        shapes = StudioShapes,
        content = content
    )
}
