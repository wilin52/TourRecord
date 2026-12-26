package com.wilin.tourrecord.ui.theme

import android.app.Activity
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

private val LightColorScheme = lightColorScheme(
    primary = SkyBlueDeep,
    onPrimary = Color.White,
    primaryContainer = SkyBlueSoft,
    onPrimaryContainer = Color(0xFF00344A),
    secondary = SkyBlue,
    onSecondary = Color(0xFF002B3A),
    secondaryContainer = Color(0xFFD8F3FF),
    onSecondaryContainer = Color(0xFF083A4D),
    tertiary = Color(0xFF4CAF93),
    onTertiary = Color.White,
    background = SkyBlueMist,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = Color(0xFFEAF6FC),
    onSurfaceVariant = InkMuted,
    outline = SkyBlueBorder,
    outlineVariant = Color(0xFFE4F1F7),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
)

private val DarkColorScheme = darkColorScheme(
    primary = SkyBlue,
    onPrimary = Color(0xFF002B3A),
    primaryContainer = Color(0xFF004D66),
    onPrimaryContainer = Color(0xFFCDEFFF),
    secondary = Color(0xFF7FD4F5),
    onSecondary = Color(0xFF002B3A),
    secondaryContainer = Color(0xFF0B3B4D),
    onSecondaryContainer = Color(0xFFCDEFFF),
    tertiary = Color(0xFF7ED9BE),
    onTertiary = Color(0xFF00382C),
    background = DarkBackground,
    onBackground = DarkInk,
    surface = DarkSurface,
    onSurface = DarkInk,
    surfaceVariant = Color(0xFF1B3540),
    onSurfaceVariant = DarkMuted,
    outline = Color(0xFF2F4F5C),
    outlineVariant = Color(0xFF243F4A),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

@Composable
fun TourRecordTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content,
    )
}
