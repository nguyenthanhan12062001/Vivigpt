package com.nexo.vivigpt.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Core brand signature shared across Light & Dark
val ViviIndigo = Color(0xFF5B4EF5)
val ViviViolet = Color(0xFF7B61FF)
val ViviCyan = Color(0xFF22B8CF)
val ViviSkyBlue = Color(0xFF38BDF8)

// Dark Obsidian & Neo-Glass tokens
val DarkCanvas = Color(0xFF0A0B18)
val DarkSurface = Color(0xFF111328)
val DarkSurfaceContainer = Color(0xFF161936)
val DarkSurfaceContainerHigh = Color(0xFF1D2147)
val DarkGlassSurface = Color(0xCC161936)
val DarkGlassBorder = Color(0x4D7B61FF)
val DarkUserBubble = Color(0xFFBDB5FF)
val DarkUserBubbleInk = Color(0xFF13152A)
val DarkAssistantCard = Color(0xEB151835)
val DarkAssistantCardInk = Color(0xFFF3F5FF)
val DarkTextPrimary = Color(0xFFF3F5FF)
val DarkTextSecondary = Color(0xFFA7B0D6)

// Light Alabaster & Cool Pearl Neo-Glass tokens
val LightCanvas = Color(0xFFF6F7FC)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceContainer = Color(0xFFEEF0FA)
val LightSurfaceContainerHigh = Color(0xFFE4E7F7)
val LightGlassSurface = Color(0xD9FFFFFF)
val LightGlassBorder = Color(0xFFDCE0F3)
val LightUserBubble = Color(0xFFE6E2FF)
val LightUserBubbleInk = Color(0xFF16182C)
val LightAssistantCard = Color(0xF5FFFFFF)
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
    ambientGlowStart = Color(0x555B4EF5),
    ambientGlowEnd = Color(0x4422B8CF),
    glassSurface = Color(0xBF151835),
    glassSurfaceElevated = Color(0xD91B1F42),
    glassBorder = Color(0x44818CF8),
    userBubbleContainer = DarkUserBubble,
    userBubbleContent = DarkUserBubbleInk,
    assistantCardContainer = DarkAssistantCard,
    assistantCardContent = DarkAssistantCardInk,
    tableHeaderContainer = Color(0xFF232752),
    success = ViviSuccess,
    warning = ViviWarning,
)

val LightGlassTokens = ViviGlassTokens(
    isDark = false,
    glassEnabled = true,
    canvasBackground = LightCanvas,
    ambientGlowStart = Color(0x337B61FF),
    ambientGlowEnd = Color(0x2E22B8CF),
    glassSurface = Color(0xD9FFFFFF),
    glassSurfaceElevated = Color(0xF2FFFFFF),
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
