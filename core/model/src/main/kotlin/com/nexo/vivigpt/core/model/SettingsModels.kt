package com.nexo.vivigpt.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    AMOLED,
}

@Serializable
enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    VIETNAMESE("vi"),
    ENGLISH("en"),
}

@Serializable
enum class VoiceEngine {
    INBUILT,
    GROQ_WHISPER,
}

@Serializable
data class CustomOpenAiEndpoint(
    val id: String,
    val name: String,
    val baseUrl: String,
    val apiKey: String,
    val modelId: String,
    val isAnthropic: Boolean = false,
)

@Serializable
data class AppSettingsState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val glassEnabled: Boolean = true,
    val appLanguage: AppLanguage = AppLanguage.SYSTEM,
    val firebaseFreeEnabled: Boolean = true,
    val geminiByokEnabled: Boolean = true,
    val geminiByokKey: String = "",
    val geminiByokModelId: String = "gemini-4-hydrogen",
    val kiloGatewayEnabled: Boolean = true,
    val customEndpoints: List<CustomOpenAiEndpoint> = emptyList(),
    val activeProvider: AiProviderKind = AiProviderKind.GEMINI_FREE_FIREBASE,
    val activeModelId: String = "gemini-4-hydrogen",
    val thinkingLevel: ThinkingLevelOption = ThinkingLevelOption.LOW,
    val searchDepth: SearchDepth = SearchDepth.AUTO,
    val keylessMultiEngineSearch: Boolean = true,
    val allowWebSearchOnOfflineModels: Boolean = false,
    val offlineWebSearchToggleInChat: Boolean = false,
    val voiceEngine: VoiceEngine = VoiceEngine.INBUILT,
    val groqApiKey: String = "",
    val ttsRate: Float = 1.0f,
    val memoryEnabled: Boolean = true,
    val biometricLockEnabled: Boolean = false,
    val personalizationId: String = "default",
)

@Serializable
enum class LocalModelDownloadState {
    NOT_DOWNLOADED,
    DOWNLOADING,
    PAUSED,
    READY,
}

@Serializable
data class LocalModelSpec(
    val id: String,
    val name: String,
    val quantId: String,
    val sizeBytes: Long,
    val sizeLabel: String,
    val minRamGb: Int,
    val contextLength: Int = 4096,
    val downloadProgress: Float = 0f,
    val speedMbPerSec: Float = 0f,
    val state: LocalModelDownloadState = LocalModelDownloadState.NOT_DOWNLOADED,
    val localFilePath: String? = null,
)

@Serializable
data class LocalEngineSettings(
    val contextLength: Int = 4096,
    val cpuThreads: Int = 4,
    val maxOutputTokens: Int = 1024,
    val preferGpuVulkan: Boolean = true,
)

@Serializable
enum class MemoryCategory {
    PREFERENCE,
    FACT,
    PROJECT,
    STYLE,
}

@Serializable
data class MemoryEntry(
    val id: String,
    val content: String,
    val category: MemoryCategory,
    val isPinned: Boolean = false,
    val createdAtMs: Long = 0L,
)

@Serializable
enum class StatsPeriod {
    TODAY,
    WEEK,
    MONTH,
    ALL,
}

@Serializable
data class ProviderUsageMetric(
    val provider: AiProviderKind,
    val modelId: String,
    val requests: Long,
    val inputTokens: Long,
    val outputTokens: Long,
    val cachedTokens: Long,
)
