package com.dshmobile.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val DeepSeekBlue = Color(0xFF4D6BFE)

private val LightColors = lightColorScheme(
    primary = DeepSeekBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDFE5FF),
    onPrimaryContainer = Color(0xFF0B1E63),
    secondary = Color(0xFF5B6291),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE2E5F8),
    onSecondaryContainer = Color(0xFF1E2449),
    background = Color(0xFFF7F8FC),
    onBackground = Color(0xFF15161C),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF15161C),
    surfaceVariant = Color(0xFFE7E9F2),
    onSurfaceVariant = Color(0xFF444A5B),
    outline = Color(0xFF73798B),
    outlineVariant = Color(0xFFC7CEDC),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF2F4FA),
    surfaceContainer = Color(0xFFEDF0F7),
    surfaceContainerHigh = Color(0xFFE7EAF2),
    surfaceContainerHighest = Color(0xFFE1E5EE),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB4C2FF),
    onPrimary = Color(0xFF12246B),
    primaryContainer = Color(0xFF233A9C),
    onPrimaryContainer = Color(0xFFDDE3FF),
    secondary = Color(0xFFC0C6E8),
    onSecondary = Color(0xFF2B3155),
    secondaryContainer = Color(0xFF41476C),
    onSecondaryContainer = Color(0xFFE2E5F8),
    background = Color(0xFF0F1117),
    onBackground = Color(0xFFE4E6EF),
    surface = Color(0xFF151821),
    onSurface = Color(0xFFE4E6EF),
    surfaceVariant = Color(0xFF2A2E3A),
    onSurfaceVariant = Color(0xFFC4C8D7),
    outline = Color(0xFF8E95A9),
    outlineVariant = Color(0xFF454C5D),
    surfaceContainerLowest = Color(0xFF0B0D13),
    surfaceContainerLow = Color(0xFF151821),
    surfaceContainer = Color(0xFF1B1F2A),
    surfaceContainerHigh = Color(0xFF242936),
    surfaceContainerHighest = Color(0xFF2D3342),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)

@Composable
fun DshMobileTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
