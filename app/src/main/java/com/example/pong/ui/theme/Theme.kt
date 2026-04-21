package com.example.pong.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val PongDarkColorScheme = darkColorScheme(
    primary = Color.White,
    onPrimary = Color.Black,
    background = Color.Black,
    onBackground = Color.White,
    surface = Color(0xFF1A1A1A),
    onSurface = Color.White
)

@Composable
fun PongTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PongDarkColorScheme,
        typography = Typography,
        content = content
    )
}
