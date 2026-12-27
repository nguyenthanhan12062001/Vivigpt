package com.nexo.vivigpt.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Core brand signature shared across Light & Dark
val ViviIndigo = Color(0xFF6366F1)
val ViviViolet = Color(0xFF7B61FF)
val ViviCyan = Color(0xFF22B8CF)
val ViviSkyBlue = Color(0xFF38BDF8)

// Dark Obsidian & Editorial Canvas tokens
val DarkCanvas = Color(0xFF0B0D17)
val DarkSurface = Color(0xFF101322)
val DarkSurfaceContainer = Color(0xFF14172A)
val DarkSurfaceContainerHigh = Color(0xFF1A1E36)
val DarkGlassSurface = Color(0xCC14172A)
val DarkGlassBorder = Color(0x1FFFFFFF)
val DarkUserBubble = Color(0xFF262A4A)
val DarkUserBubbleInk = Color(0xFFF2F4FF)
val DarkAssistantCard = Color.Transparent
val DarkAssistantCardInk = Color(0xFFF3F5FF)
val DarkTextPrimary = Color(0xFFF3F5FF)
val DarkTextSecondary = Color(0xFFA7B0D6)

// Light Alabaster & Cool Pearl tokens
val LightCanvas = Color(0xFFF7F8FC)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceContainer = Color(0xFFEEF0FA)
val LightSurfaceContainerHigh = Color(0xFFE5E8F5)
val LightGlassSurface = Color(0xD9FFFFFF)
val LightGlassBorder = Color(0x1A141628)
val LightUserBubble = Color(0xFFEEF0FA)
val LightUserBubbleInk = Color(0xFF141628)
val LightAssistantCard = Color.Transparent
val LightAssistantCardInk = Color(0xFF141628)
val LightTextPrimary = Color(0xFF141628)
val LightTextSecondary = Color(0xFF5A6185)

// Semantic status tones
val ViviSuccess = Color(0xFF22C55E)
val ViviWarning = Color(0xFFF59E0B)
val ViviError = Color(0xFFEF4444)

@Immutable
data class ViviGlassTokens(
    val isDark: Boolean,
    val glassEnabled: Boolean,
    val canvasBackground: Color,
    val ambientGlowStart: Color,
    val ambientGlowEnd: Color,
    val glassSurface: Color,
    val glassSurfaceElevated: Color,
    val glassBorder: Color,
    val userBubbleContainer: Color,
    val userBubbleContent: Color,
    val assistantCardContainer: Color,
    val assistantCardContent: Color,
    val tableHeaderContainer: Color,
    val success: Color,
    val warning: Color,
)

val DarkGlassTokens = ViviGlassTokens(
    isDark = true,
    glassEnabled = true,
    canvasBackground = DarkCanvas,
    ambientGlowStart = Color(0x1E6366F1),
    ambientGlowEnd = Color(0x1822B8CF),
    glassSurface = Color(0xCC14172A),
    glassSurfaceElevated = Color(0xE6181C33),
    glassBorder = DarkGlassBorder,
    userBubbleContainer = DarkUserBubble,
    userBubbleContent = DarkUserBubbleInk,
    assistantCardContainer = DarkAssistantCard,
    assistantCardContent = DarkAssistantCardInk,
    tableHeaderContainer = Color(0xFF1F2442),
    success = ViviSuccess,
    warning = ViviWarning,
)

val LightGlassTokens = ViviGlassTokens(
    isDark = false,
    glassEnabled = true,
    canvasBackground = LightCanvas,
    ambientGlowStart = Color(0x147B61FF),
    ambientGlowEnd = Color(0x1222B8CF),
    glassSurface = Color(0xD9FFFFFF),
    glassSurfaceElevated = Color(0xF5FFFFFF),
    glassBorder = LightGlassBorder,
    userBubbleContainer = LightUserBubble,
    userBubbleContent = LightUserBubbleInk,
    assistantCardContainer = LightAssistantCard,
    assistantCardContent = LightAssistantCardInk,
    tableHeaderContainer = Color(0xFFECE9FE),
    success = Color(0xFF16A34A),
    warning = Color(0xFFD97706),
)

val LocalViviGlass = staticCompositionLocalOf { DarkGlassTokens }
