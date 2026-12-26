package com.nexo.vivigpt.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class AiProviderKind {
    GEMINI_FREE_FIREBASE,
    GEMINI_BYOK,
    KILO_GATEWAY,
    OPENAI_COMPAT,
    ANTHROPIC_COMPAT,
    LOCAL_GGUF,
}

@Serializable
enum class ThinkingLevelOption(val label: String) {
    OFF("Off"),
    MINIMAL("Minimal"),
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High"),
}

@Serializable
enum class SearchDepth {
    OFF,
    INSTANT,
    AUTO,
    DEEP,
    DEEP_RESEARCH,
    MAX_RESEARCH,
}

@Serializable
data class ModelOption(
    val id: String,
    val displayName: String,
    val provider: AiProviderKind,
    val badgeText: String,
    val supportsThinking: Boolean = true,
    val supportedThinkingLevels: List<ThinkingLevelOption> = listOf(
        ThinkingLevelOption.LOW,
        ThinkingLevelOption.MEDIUM,
        ThinkingLevelOption.HIGH,
    ),
    val defaultThinkingLevel: ThinkingLevelOption = ThinkingLevelOption.LOW,
    val supportsTools: Boolean = true,
    val supportsImages: Boolean = true,
    val isOffline: Boolean = false,
)

object DefaultModelCatalog {
    val geminiFreePrimary = ModelOption(
        id = "gemini-4-hydrogen",
        displayName = "Gemini 4 Hydrogen",
        provider = AiProviderKind.GEMINI_FREE_FIREBASE,
        badgeText = "Free",
        supportedThinkingLevels = listOf(
            ThinkingLevelOption.LOW,
            ThinkingLevelOption.MEDIUM,
            ThinkingLevelOption.HIGH,
        ),
        defaultThinkingLevel = ThinkingLevelOption.LOW,
    )

    val geminiFreeFallback = ModelOption(
        id = "gemini-3.5-flash-lite",
        displayName = "Gemini 3.5 Flash-Lite",
        provider = AiProviderKind.GEMINI_FREE_FIREBASE,
        badgeText = "Free",
        supportedThinkingLevels = listOf(
            ThinkingLevelOption.MINIMAL,
            ThinkingLevelOption.LOW,
            ThinkingLevelOption.MEDIUM,
            ThinkingLevelOption.HIGH,
        ),
        defaultThinkingLevel = ThinkingLevelOption.MINIMAL,
    )

    val geminiByokModels = listOf(
        ModelOption(
            id = "gemini-4-hydrogen",
            displayName = "Gemini 4 Hydrogen",
            provider = AiProviderKind.GEMINI_BYOK,
            badgeText = "BYOK",
        ),
        ModelOption(
            id = "gemini-helium",
            displayName = "Gemini Helium",
            provider = AiProviderKind.GEMINI_BYOK,
            badgeText = "BYOK",
        ),
        ModelOption(
            id = "gemini-3.5-flash-lite",
            displayName = "Gemini 3.5 Flash-Lite",
            provider = AiProviderKind.GEMINI_BYOK,
            badgeText = "BYOK",
            supportedThinkingLevels = listOf(
                ThinkingLevelOption.MINIMAL,
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
            ),
            defaultThinkingLevel = ThinkingLevelOption.MINIMAL,
        ),
    )

    val kiloGateway = ModelOption(
        id = "kilo-auto/free",
        displayName = "Kilo Auto",
        provider = AiProviderKind.KILO_GATEWAY,
        badgeText = "Free",
        supportsThinking = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.OFF,
        supportsImages = false,
    )

    val offlineQwen4B = ModelOption(
        id = "qwen3-4b-q4_k_m",
        displayName = "Qwen3-4B-Q4_K_M",
        provider = AiProviderKind.LOCAL_GGUF,
        badgeText = "~2.4 GB",
        supportsThinking = true,
        supportedThinkingLevels = listOf(ThinkingLevelOption.OFF, ThinkingLevelOption.LOW),
        defaultThinkingLevel = ThinkingLevelOption.LOW,
        supportsTools = true,
        supportsImages = false,
        isOffline = true,
    )

    val defaultModel: ModelOption = geminiFreePrimary
}

@Serializable
enum class SearchProviderKind(val id: String, val displayName: String) {
    KEYLESS("keyless", "Keyless Multi-Engine"),
    TAVILY("tavily", "Tavily"),
    BRAVE("brave", "Brave Search"),
    SERPER("serper", "Serper (Google)"),
    EXA("exa", "Exa AI"),
    ;

    companion object {
        fun fromId(id: String): SearchProviderKind =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: KEYLESS
    }
}

