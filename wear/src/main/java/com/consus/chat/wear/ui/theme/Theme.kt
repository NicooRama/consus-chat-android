package com.consus.chat.wear.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material.Colors
import androidx.wear.compose.material.MaterialTheme

private val ConsusColors = Colors(
    primary = Color(0xFF10A37F),
    primaryVariant = Color(0xFF0E8A6B),
    secondary = Color(0xFF2A2A2E),
    secondaryVariant = Color(0xFF1A1A1D),
    background = Color.Black,
    surface = Color(0xFF1A1A1D),
    error = Color(0xFFCF6679),
    onPrimary = Color.Black,
    onSecondary = Color(0xFFECECEC),
    onBackground = Color(0xFFECECEC),
    onSurface = Color(0xFFECECEC),
    onError = Color.Black,
)

@Composable
fun ConsusWatchTheme(content: @Composable () -> Unit) {
    MaterialTheme(colors = ConsusColors, content = content)
}
