package com.nga.forumlite.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** 深色模式偏好（设置页控制；接入 DataStore 前使用系统跟随） */
enum class DarkThemePref { SYSTEM, LIGHT, DARK }

private val LightColorScheme =
    lightColorScheme(
        primary = NgaPrimary,
        onPrimary = Color.White,
        secondary = NgaSecondary,
        onSecondary = Color.White,
        background = NgaBackgroundLight,
        onBackground = NgaTextPrimaryLight,
        surface = NgaSurfaceLight,
        onSurface = NgaTextPrimaryLight,
        surfaceVariant = Color(0xFFF0EDE4),
        onSurfaceVariant = NgaTextSecondaryLight,
        error = NgaPrimary,
    )

private val DarkColorScheme =
    darkColorScheme(
        primary = NgaPrimaryDark,
        onPrimary = Color.White,
        secondary = NgaSecondaryDark,
        onSecondary = Color.Black,
        background = NgaBackgroundDark,
        onBackground = NgaTextPrimaryDark,
        surface = NgaSurfaceDark,
        onSurface = NgaTextPrimaryDark,
        surfaceVariant = Color(0xFF2A2A2A),
        onSurfaceVariant = NgaTextSecondaryDark,
        error = NgaPrimaryDark,
    )

@Composable
fun NgaTheme(
    darkPref: DarkThemePref = DarkThemePref.SYSTEM,
    fontLevel: Int = 3,
    content: @Composable () -> Unit,
) {
    val dark =
        when (darkPref) {
            DarkThemePref.SYSTEM -> isSystemInDarkTheme()
            DarkThemePref.LIGHT -> false
            DarkThemePref.DARK -> true
        }
    MaterialTheme(
        colorScheme = if (dark) DarkColorScheme else LightColorScheme,
        typography = scaledTypography(fontSizeScale(fontLevel)),
        content = content,
    )
}
