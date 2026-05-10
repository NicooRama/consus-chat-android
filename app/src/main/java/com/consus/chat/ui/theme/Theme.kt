package com.consus.chat.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val ConsusGreen = Color(0xFF10A37F)
private val ConsusGreenDark = Color(0xFF0E8A6B)

private val DarkColors = darkColorScheme(
    primary = ConsusGreen,
    onPrimary = Color.Black,
    secondary = ConsusGreenDark,
    background = Color(0xFF0E0E10),
    onBackground = Color(0xFFECECEC),
    surface = Color(0xFF1A1A1D),
    onSurface = Color(0xFFECECEC),
    surfaceVariant = Color(0xFF2A2A2E),
    onSurfaceVariant = Color(0xFFD0D0D0),
)

private val LightColors = lightColorScheme(
    primary = ConsusGreen,
    onPrimary = Color.White,
    secondary = ConsusGreenDark,
    background = Color(0xFFF7F7F8),
    onBackground = Color(0xFF111111),
    surface = Color.White,
    onSurface = Color(0xFF111111),
    surfaceVariant = Color(0xFFEDEDED),
    onSurfaceVariant = Color(0xFF333333),
)

@Composable
fun ConsusChatTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
