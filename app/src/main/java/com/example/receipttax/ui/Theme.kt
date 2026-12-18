package com.example.receipttax.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import java.util.Locale

private val LightColors = lightColorScheme(
    primary = Color(0xFF2F7BFF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE8FF),
    onPrimaryContainer = Color(0xFF0B2A66),
    background = Color(0xFFF4F8FF),
    onBackground = Color(0xFF1B2433),
    surface = Color.White,
    onSurface = Color(0xFF1B2433),
    surfaceVariant = Color(0xFFE8EEFA),
    onSurfaceVariant = Color(0xFF5B6678),
    outline = Color(0xFFB9C4D8),
    error = Color(0xFFD32F2F),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7DB0FF),
    onPrimary = Color(0xFF0B1A33),
    primaryContainer = Color(0xFF1E3A6B),
    onPrimaryContainer = Color(0xFFDCE8FF),
    background = Color(0xFF0E1522),
    onBackground = Color(0xFFE6ECF7),
    surface = Color(0xFF172033),
    onSurface = Color(0xFFE6ECF7),
    surfaceVariant = Color(0xFF222D45),
    onSurfaceVariant = Color(0xFFA9B4C8),
    outline = Color(0xFF3B4863),
    error = Color(0xFFFF6B6B),
)

@Composable
fun AppTheme(mode: String, content: @Composable () -> Unit) {
    val dark = when (mode) {
        "LIGHT" -> false
        "DARK" -> true
        else -> isSystemInDarkTheme()
    }
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
}

@Composable
fun cardColors(): CardColors = CardDefaults.cardColors(
    containerColor = MaterialTheme.colorScheme.surface,
    contentColor = MaterialTheme.colorScheme.onSurface,
)

fun yen(n: Int): String = String.format(Locale.JAPAN, "%,d 円", n)
