package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme =
  darkColorScheme(
    primary = Color(0xFF38BDF8), // Cyan Accent
    secondary = Color(0xFF818CF8), // Indigo Accent
    tertiary = Color(0xFFEC4899), // Pink Accent
    background = Color(0xFF0B1120), // Deep Slate Navy background
    surface = Color(0xFF0F172A), // Slate Card/Surface
    onPrimary = Color.Black,
    onSecondary = Color.White,
    onBackground = Color(0xFFE2E8F0),
    onSurface = Color(0xFFF1F5F9)
  )

private val LightColorScheme = DarkColorScheme // Enforce dark theme as per prompt request

@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = true, // Force Dark theme
  dynamicColor: Boolean = false, // Disable dynamic color to maintain strict blueprint visual scheme
  content: @Composable () -> Unit,
) {
  val colorScheme = DarkColorScheme

  MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
