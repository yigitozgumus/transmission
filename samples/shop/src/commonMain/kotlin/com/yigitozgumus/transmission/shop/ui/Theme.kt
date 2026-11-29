package com.yigitozgumus.transmission.shop.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF6B4226),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF3DFD2),
    onPrimaryContainer = Color(0xFF2B1608),
    secondary = Color(0xFF2E6B5E),
    secondaryContainer = Color(0xFFD3ECE4),
    onSecondaryContainer = Color(0xFF0B2620),
    tertiary = Color(0xFF7A5A00),
    tertiaryContainer = Color(0xFFFFE8A8),
    background = Color(0xFFFFFBF8),
    surface = Color(0xFFFFFBF8),
    surfaceVariant = Color(0xFFF2E9E3),
    error = Color(0xFFB3261E),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFE7BFA5),
    onPrimary = Color(0xFF3F2210),
    primaryContainer = Color(0xFF55331C),
    onPrimaryContainer = Color(0xFFF3DFD2),
    secondary = Color(0xFF9BD3C4),
    secondaryContainer = Color(0xFF1D4F44),
    onSecondaryContainer = Color(0xFFD3ECE4),
    tertiary = Color(0xFFEFC34A),
    tertiaryContainer = Color(0xFF5C4300),
)

@Composable
fun ShopTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}
