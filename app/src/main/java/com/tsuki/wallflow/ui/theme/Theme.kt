package com.tsuki.wallflow.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.tsuki.wallflow.data.ThemeMode

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8B6CFF),
    onPrimary = Color(0xFF12081F),
    primaryContainer = Color(0xFF2A1D4D),
    secondary = Color(0xFF3DDCFF),
    background = Color(0xFF08080C),
    onBackground = Color(0xFFF2F1F7),
    surface = Color(0xFF111119),
    onSurface = Color(0xFFF2F1F7),
    surfaceVariant = Color(0xFF1B1B26),
    onSurfaceVariant = Color(0xFFB6B4C4),
    outline = Color(0xFF2E2E3D)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF5B3DF5),
    background = Color(0xFFF7F6FB),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFEDEAF6)
)

private val AppTypography = Typography(
    displaySmall = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    bodyMedium = TextStyle(fontSize = 14.sp),
    bodySmall = TextStyle(fontSize = 12.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.5.sp)
)

@Composable
fun WallFlowTheme(mode: ThemeMode = ThemeMode.DARK, accent: Long = 0xFF7C4DFF, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val base = if (dark) DarkColors else LightColors
    val colors = base.copy(primary = Color(accent.toInt()))
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) WindowCompat.setDecorFitsSystemWindows(window, false)
        }
    }
    MaterialTheme(colorScheme = colors, typography = AppTypography, content = content)
}
