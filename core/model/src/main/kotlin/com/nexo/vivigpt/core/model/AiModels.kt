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
    XHIGH("XHigh"),
    MAX("Max"),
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
enum class ModelFilterTab {
    ALL,
    STARRED,
    RECENT,
    THINKING,
}

@Serializable
enum class SteeringMode {
    AH_AUTO,
    AFTER_TASK,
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
    val contextLength: Int = 128_000,
)

@Serializable
data class CatalogModelInfo(
    val id: String,
    val displayName: String,
    val provider: AiProviderKind = AiProviderKind.KILO_GATEWAY,
    val isFree: Boolean = true,
    val supportsTools: Boolean = true,
    val supportsVision: Boolean = false,
    val supportsThinking: Boolean = false,
    val supportedThinkingLevels: List<ThinkingLevelOption> = emptyList(),
    val defaultThinkingLevel: ThinkingLevelOption = ThinkingLevelOption.OFF,
    val contextLength: Int = 128_000,
    val inputUsdPerM: Double? = null,
    val outputUsdPerM: Double? = null,
    val cachedInputUsdPerM: Double? = null,
    val cacheWriteUsdPerM: Double? = null,
    val description: String = "",
) {
    fun toModelOption(badgeOverride: String? = null): ModelOption = ModelOption(
        id = id,
        displayName = displayName,
        provider = provider,
        badgeText = badgeOverride ?: if (isFree) "Free" else "Live",
        supportsThinking = supportsThinking,
        supportedThinkingLevels = if (supportsThinking) {
            supportedThinkingLevels.ifEmpty {
                listOf(ThinkingLevelOption.LOW, ThinkingLevelOption.MEDIUM, ThinkingLevelOption.HIGH)
            }
        } else {
            emptyList()
        },
        defaultThinkingLevel = if (supportsThinking) defaultThinkingLevel else ThinkingLevelOption.OFF,
        supportsTools = supportsTools,
        supportsImages = supportsVision,
        isOffline = false,
        contextLength = contextLength,
    )
}

@Serializable
data class ModelVisibilityPrefs(
    val starredIds: Set<String> = emptySet(),
    val hiddenIds: Set<String> = emptySet(),
    val recentIds: List<String> = emptyList(),
)

@Serializable
data class FallbackTarget(
    val provider: AiProviderKind,
    val modelId: String,
    val label: String = "",
)

@Serializable
data class FallbackPolicy(
    val enabled: Boolean = true,
    val maxFallbacks: Int = 4,
    val targets: List<FallbackTarget> = emptyList(),
)

@Serializable
data class HarnessRateLimitInfo(
    val modelId: String,
    val isQuotaExhausted: Boolean,
    val retryAfterSeconds: Int? = null,
    val detail: String = "",
)

@Serializable
data class GeminiDiscoveredModel(
    val id: String,
    val displayName: String,
    val description: String = "",
    val inputTokenLimit: Int = 1_000_000,
    val outputTokenLimit: Int = 65_536,
    val supportsThinking: Boolean = false,
    val supportedThinkingLevels: List<ThinkingLevelOption> = emptyList(),
)

@Serializable
enum class GeminiKeyHealthStatus {
    VALID,
    INVALID_KEY,
    QUOTA_EXCEEDED,
    LOCATION_BLOCKED,
    NETWORK_ERROR,
}

@Serializable
data class GeminiKeyVerificationItem(
    val maskedKey: String,
    val status: GeminiKeyHealthStatus,
    val httpCode: Int? = null,
    val message: String = "",
)

@Serializable
data class GeminiVerificationReport(
    val discoveredModels: List<GeminiDiscoveredModel>,
    val keyResults: List<GeminiKeyVerificationItem>,
    val selectedModelFound: Boolean,
    val selectedModelId: String,
    val endpoint: String = "https://generativelanguage.googleapis.com/v1beta/models",
) {
    val validKeyCount: Int
        get() = keyResults.count { it.status == GeminiKeyHealthStatus.VALID }

    val totalKeyCount: Int
        get() = keyResults.size

    val modelCount: Int
        get() = discoveredModels.size
}

object DefaultModelCatalog {
    const val AUTO_ROUTER_MODEL_ID = "auto"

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
        contextLength = 1_000_000,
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
        contextLength = 1_000_000,
    )

    val geminiByokModels = listOf(
        ModelOption(
            id = "gemini-2.5-flash",
            displayName = "Gemini 2.5 Flash",
            provider = AiProviderKind.GEMINI_BYOK,
            badgeText = "BYOK",
            supportedThinkingLevels = listOf(
                ThinkingLevelOption.OFF,
                ThinkingLevelOption.MINIMAL,
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
            ),
            defaultThinkingLevel = ThinkingLevelOption.LOW,
            contextLength = 1_048_576,
        ),
        ModelOption(
            id = "gemini-2.5-pro",
            displayName = "Gemini 2.5 Pro",
            provider = AiProviderKind.GEMINI_BYOK,
            badgeText = "BYOK",
            supportedThinkingLevels = listOf(
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
            ),
            defaultThinkingLevel = ThinkingLevelOption.MEDIUM,
            contextLength = 1_048_576,
        ),
        ModelOption(
            id = "gemini-2.5-flash-lite",
            displayName = "Gemini 2.5 Flash-Lite",
            provider = AiProviderKind.GEMINI_BYOK,
            badgeText = "BYOK",
            supportedThinkingLevels = listOf(
                ThinkingLevelOption.OFF,
                ThinkingLevelOption.MINIMAL,
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
            ),
            defaultThinkingLevel = ThinkingLevelOption.MINIMAL,
            contextLength = 1_048_576,
        ),
        ModelOption(
            id = "gemini-2.0-flash",
            displayName = "Gemini 2.0 Flash",
            provider = AiProviderKind.GEMINI_BYOK,
            badgeText = "BYOK",
            supportsThinking = false,
            supportedThinkingLevels = emptyList(),
            defaultThinkingLevel = ThinkingLevelOption.OFF,
            contextLength = 1_048_576,
        ),
        ModelOption(
            id = "gemini-4-hydrogen",
            displayName = "Gemini 4 Hydrogen (Preview)",
            provider = AiProviderKind.GEMINI_BYOK,
            badgeText = "BYOK",
            contextLength = 1_000_000,
        ),
        ModelOption(
            id = "gemini-helium",
            displayName = "Gemini Helium (Preview)",
            provider = AiProviderKind.GEMINI_BYOK,
            badgeText = "BYOK",
            supportedThinkingLevels = listOf(
                ThinkingLevelOption.MINIMAL,
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
                ThinkingLevelOption.XHIGH,
            ),
            defaultThinkingLevel = ThinkingLevelOption.HIGH,
            contextLength = 1_000_000,
        ),
        ModelOption(
            id = "gemini-3.5-flash-lite",
            displayName = "Gemini 3.5 Flash-Lite (Preview)",
            provider = AiProviderKind.GEMINI_BYOK,
            badgeText = "BYOK",
            supportedThinkingLevels = listOf(
                ThinkingLevelOption.MINIMAL,
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
            ),
            defaultThinkingLevel = ThinkingLevelOption.MINIMAL,
            contextLength = 1_000_000,
        ),
    )

    val kiloGateway = ModelOption(
        id = "kilo-auto/free",
        displayName = "Kilo Auto",
        provider = AiProviderKind.KILO_GATEWAY,
        badgeText = "Free",
        supportsThinking = true,
        supportedThinkingLevels = listOf(
            ThinkingLevelOption.OFF,
            ThinkingLevelOption.LOW,
            ThinkingLevelOption.MEDIUM,
            ThinkingLevelOption.HIGH,
        ),
        defaultThinkingLevel = ThinkingLevelOption.LOW,
        supportsImages = false,
        contextLength = 200_000,
    )

    val pollinationsFast = ModelOption(
        id = "openai-fast",
        displayName = "Pollinations GPT-4o Mini",
        provider = AiProviderKind.KILO_GATEWAY,
        badgeText = "Free",
        supportsThinking = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.OFF,
        supportsTools = true,
        supportsImages = false,
        contextLength = 128_000,
    )

    val kiloBuiltInFreeCatalog: List<CatalogModelInfo> = listOf(
        CatalogModelInfo(
            id = "kilo-auto/free",
            displayName = "Kilo Auto",
            provider = AiProviderKind.KILO_GATEWAY,
            isFree = true,
            supportsTools = true,
            supportsVision = false,
            supportsThinking = true,
            supportedThinkingLevels = listOf(
                ThinkingLevelOption.OFF,
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
            ),
            defaultThinkingLevel = ThinkingLevelOption.LOW,
            contextLength = 200_000,
            description = "Kilo automatic free router",
        ),
        CatalogModelInfo(
            id = "openai-fast",
            displayName = "Pollinations GPT-4o Mini",
            provider = AiProviderKind.KILO_GATEWAY,
            isFree = true,
            supportsTools = true,
            supportsVision = false,
            supportsThinking = false,
            contextLength = 128_000,
            description = "Keyless Pollinations fast endpoint",
        ),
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
        contextLength = 4_096,
    )

    val defaultModel: ModelOption = geminiFreePrimary

    fun buildModelOption(
        id: String,
        displayName: String = id.substringAfterLast('/'),
        provider: AiProviderKind = AiProviderKind.KILO_GATEWAY,
        supportsThinking: Boolean = false,
        supportsImages: Boolean = false,
        contextLength: Int = 128_000,
    ): ModelOption = ModelOption(
        id = id,
        displayName = displayName,
        provider = provider,
        badgeText = if (provider == AiProviderKind.KILO_GATEWAY || provider == AiProviderKind.GEMINI_FREE_FIREBASE) "Free" else "Custom",
        supportsThinking = supportsThinking,
        supportedThinkingLevels = if (supportsThinking) {
            listOf(ThinkingLevelOption.LOW, ThinkingLevelOption.MEDIUM, ThinkingLevelOption.HIGH)
        } else {
            emptyList()
        },
        defaultThinkingLevel = if (supportsThinking) ThinkingLevelOption.MEDIUM else ThinkingLevelOption.OFF,
        supportsTools = true,
        supportsImages = supportsImages,
        contextLength = contextLength,
    )
}

@Serializable
enum class SearchProviderKind(val id: String, val displayName: String) {
    KEYLESS("keyless", "Keyless Multi-Engine"),
    TAVILY("tavily", "Tavily"),
    BRAVE("brave", "Brave Search"),
    SERPER("serper", "Serper (Google)"),
    SERPAPI("serpapi", "SerpAPI"),
    EXA("exa", "Exa AI"),
    JINA("jina", "Jina Search"),
    FIRECRAWL("firecrawl", "Firecrawl"),
    PERPLEXITY("perplexity", "Perplexity Sonar"),
    ;

    companion object {
        fun fromId(id: String): SearchProviderKind =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: KEYLESS
    }
}
