package com.nexo.vivigpt.core.designsystem.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.nexo.vivigpt.core.model.ThemeMode

private val ViviDarkScheme = darkColorScheme(
    primary = ViviIndigo,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF28245E),
    onPrimaryContainer = Color(0xFFE4E0FF),
    secondary = ViviCyan,
    onSecondary = Color(0xFF002026),
    secondaryContainer = Color(0xFF15384B),
    onSecondaryContainer = Color(0xFFBDF2FC),
    tertiary = ViviViolet,
    onTertiary = Color.White,
    background = DarkCanvas,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceContainerLow = Color(0xFF11142B),
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFF252A56),
    onSurfaceVariant = DarkTextSecondary,
    outlineVariant = Color(0xFF2F3666),
    error = ViviError,
    onError = Color.White,
)

private val ViviAmoledScheme = ViviDarkScheme.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLow = Color(0xFF090A12),
    surfaceContainer = Color(0xFF0E101E),
    surfaceContainerHigh = Color(0xFF15182B),
)

private val ViviLightScheme = lightColorScheme(
    primary = ViviIndigo,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6E2FF),
    onPrimaryContainer = Color(0xFF1D175A),
    secondary = Color(0xFF0891B2),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD8F3FA),
    onSecondaryContainer = Color(0xFF0B3542),
    tertiary = ViviViolet,
    onTertiary = Color.White,
    background = LightCanvas,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceContainerLow = Color(0xFFF2F4FC),
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFFD9DDF0),
    onSurfaceVariant = LightTextSecondary,
    outlineVariant = LightGlassBorder,
    error = ViviError,
    onError = Color.White,
)

@Composable
fun ViviTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    glassEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            val base = if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if (themeMode == ThemeMode.AMOLED) base.copy(background = Color.Black, surface = Color.Black) else base
        }
        themeMode == ThemeMode.AMOLED -> ViviAmoledScheme
        isDark -> ViviDarkScheme
        else -> ViviLightScheme
    }

    val glassTokens = when {
        themeMode == ThemeMode.AMOLED -> DarkGlassTokens.copy(
            canvasBackground = Color.Black,
            glassEnabled = glassEnabled,
            glassSurface = if (glassEnabled) Color(0xB80E101E) else Color(0xFF121424),
            glassSurfaceElevated = if (glassEnabled) Color(0xE014172B) else Color(0xFF171A30),
            assistantCardContainer = if (glassEnabled) Color(0xEB0E101E) else Color(0xFF101322),
            tableHeaderContainer = Color(0xFF1B1F3B),
        )
        isDark -> DarkGlassTokens.copy(
            glassEnabled = glassEnabled,
            glassSurface = if (glassEnabled) DarkGlassTokens.glassSurface else DarkSurfaceContainer,
            glassSurfaceElevated = if (glassEnabled) DarkGlassTokens.glassSurfaceElevated else DarkSurfaceContainerHigh,
            assistantCardContainer = if (glassEnabled) DarkGlassTokens.assistantCardContainer else DarkSurfaceContainer,
        )
        else -> LightGlassTokens.copy(
            glassEnabled = glassEnabled,
            glassSurface = if (glassEnabled) LightGlassTokens.glassSurface else LightSurface,
            glassSurfaceElevated = if (glassEnabled) LightGlassTokens.glassSurfaceElevated else LightSurfaceContainer,
            assistantCardContainer = if (glassEnabled) LightGlassTokens.assistantCardContainer else LightSurface,
        )
    }

    CompositionLocalProvider(LocalViviGlass provides glassTokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ViviTypography,
            content = content,
        )
    }
}
