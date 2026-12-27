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
    val useResponsesApi: Boolean = false,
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
    val biometricRelockMinutes: Int = 5,
    val personalizationId: String = "default",
    val searchProvider: String = "keyless",
    val searchApiKey: String = "",
    val searchApiKeysByProvider: Map<String, String> = emptyMap(),
    val kiloCatalogJson: String = "[]",
    val kiloCatalogUpdatedAtMs: Long = 0L,
    val modelsDevJson: String = "{}",
    val modelsDevUpdatedAtMs: Long = 0L,
    val modelVisibilityJson: String = "{}",
    val fallbackPolicyJson: String = "{}",
    val steeringMode: SteeringMode = SteeringMode.AFTER_TASK,
    val autoCompactTokens: Int = 0,
    val chatAgentsJson: String = "[]",
    val activeAgentId: String = "",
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
    val downloadUrl: String? = null,
    val architecture: String = "",
    val ggufVersion: Int = 0,
    val tensorCount: Long = 0L,
)

@Serializable
data class HuggingFaceModelCandidate(
    val repoId: String,
    val fileName: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val downloads: Long = 0L,
    val likes: Long = 0L,
)

@Serializable
data class GgufInspection(
    val valid: Boolean,
    val version: Int = 0,
    val tensorCount: Long = 0L,
    val kvCount: Long = 0L,
    val architecture: String = "",
    val modelName: String = "",
    val contextLength: Int = 0,
    val error: String? = null,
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
    val useCount: Int = 0,
    val lastUsedAtMs: Long = 0L,
    val consolidatedInto: String? = null,
    val isSummary: Boolean = false,
    val section: String = "",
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
    val cacheWriteTokens: Long = 0L,
    val cacheReportedCount: Long = 0L,
)
