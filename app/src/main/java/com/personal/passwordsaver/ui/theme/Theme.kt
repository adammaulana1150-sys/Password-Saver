package com.personal.passwordsaver.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColorScheme = lightColorScheme(
    primary = MainButtonColor,
    onPrimary = TextColor,
    primaryContainer = MainButtonColor,
    onPrimaryContainer = TextColor,
    background = BackgroundColor,
    onBackground = TextColor,
    surface = BackgroundColor,
    onSurface = TextColor,
    surfaceVariant = SurfaceVariantColor,
    onSurfaceVariant = TextColor,
    outline = OutlineColor
)

@Composable
fun PasswordSaverTheme(
    content: @Composable () -> Unit
) {
    // Light theme only
    MaterialTheme(
        colorScheme = LightColorScheme,
        typography = Typography,
        content = content
    )
}
