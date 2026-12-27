package com.nexo.vivigpt.core.data

import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.AppLanguage
import com.nexo.vivigpt.core.model.AppSettingsState
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.ChatSessionSummary
import com.nexo.vivigpt.core.model.CustomOpenAiEndpoint
import com.nexo.vivigpt.core.model.GgufInspection
import com.nexo.vivigpt.core.model.HuggingFaceModelCandidate
import com.nexo.vivigpt.core.model.LocalEngineSettings
import com.nexo.vivigpt.core.model.LocalModelDownloadState
import com.nexo.vivigpt.core.model.LocalModelSpec
import com.nexo.vivigpt.core.model.MemoryCategory
import com.nexo.vivigpt.core.model.MemoryEntry
import com.nexo.vivigpt.core.model.ProviderUsageMetric
import com.nexo.vivigpt.core.model.SavedAnswer
import com.nexo.vivigpt.core.model.SearchDepth
import com.nexo.vivigpt.core.model.StatsPeriod
import com.nexo.vivigpt.core.model.SteeringMode
import com.nexo.vivigpt.core.model.ThemeMode
import com.nexo.vivigpt.core.model.ThinkingLevelOption
import com.nexo.vivigpt.core.model.TodoItem
import com.nexo.vivigpt.core.model.VoiceEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface SettingsRepository {
    val settings: Flow<AppSettingsState>

    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setDynamicColor(enabled: Boolean)
    suspend fun setGlassEnabled(enabled: Boolean)
    suspend fun setAppLanguage(language: AppLanguage)
    suspend fun setFirebaseFreeEnabled(enabled: Boolean)
    suspend fun setGeminiByokEnabled(enabled: Boolean)
    suspend fun setGeminiByokKey(key: String)
    suspend fun setGeminiByokModelId(modelId: String)
    suspend fun setGeminiDiscoveredModelsJson(json: String)
    suspend fun setGeminiSearchGroundingEnabled(enabled: Boolean)
    suspend fun setShowDeveloperMetrics(enabled: Boolean)
    suspend fun setKiloGatewayEnabled(enabled: Boolean)
    suspend fun addCustomEndpoint(endpoint: CustomOpenAiEndpoint)
    suspend fun removeCustomEndpoint(id: String)
    suspend fun setActiveModel(provider: AiProviderKind, modelId: String)
    suspend fun setThinkingLevel(level: ThinkingLevelOption)
    suspend fun setSearchDepth(depth: SearchDepth)
    suspend fun setKeylessMultiEngineSearch(enabled: Boolean)
    suspend fun setAllowWebSearchOnOfflineModels(enabled: Boolean)
    suspend fun setOfflineWebSearchToggleInChat(enabled: Boolean)
    suspend fun setSearchProvider(providerId: String)
    suspend fun setSearchApiKey(key: String)
    suspend fun setSearchApiKeyForProvider(providerId: String, key: String)
    suspend fun setVoiceEngine(engine: VoiceEngine)
    suspend fun setGroqApiKey(key: String)
    suspend fun setTtsRate(rate: Float)
    suspend fun setMemoryEnabled(enabled: Boolean)
    suspend fun setBiometricLockEnabled(enabled: Boolean)
    suspend fun setBiometricRelockMinutes(minutes: Int)
    suspend fun setPersonalizationId(id: String)
    suspend fun setKiloCatalogCache(catalogJson: String, updatedAtMs: Long)
    suspend fun setModelsDevCache(modelsDevJson: String, updatedAtMs: Long)
    suspend fun setModelVisibilityJson(json: String)
    suspend fun setFallbackPolicyJson(json: String)
    suspend fun setSteeringMode(mode: SteeringMode)
    suspend fun setAutoCompactTokens(tokens: Int)
    suspend fun setChatAgentsJson(json: String)
    suspend fun setActiveAgentId(agentId: String)
    suspend fun setAgentPermissionMode(mode: com.nexo.vivigpt.core.model.AgentPermissionMode)
    suspend fun setAgentSettingsAccess(access: com.nexo.vivigpt.core.model.AgentSettingsAccess)
    suspend fun setAgentMaxContextTokens(tokens: Int)
    suspend fun setAgentMaxIterations(iterations: Int)
    suspend fun setAgentStallTimeoutSeconds(seconds: Int)
    suspend fun setAgentDeferTools(enabled: Boolean)
    suspend fun setAgentRunTipsEnabled(enabled: Boolean)
    suspend fun setAgentAutoContinueQuestions(enabled: Boolean)
    suspend fun setAgentLiveUpdatesEnabled(enabled: Boolean)
    suspend fun setAgentResumePrompt(prompt: String)
    suspend fun setRemindersJson(json: String)
}

interface ChatRepository {
    val sessions: StateFlow<List<ChatSessionSummary>>
    val savedAnswers: StateFlow<List<SavedAnswer>>

    fun observeMessages(sessionId: String): Flow<List<ChatMessage>>
    fun observeTodos(sessionId: String): Flow<List<TodoItem>>
    suspend fun createSession(title: String, provider: AiProviderKind): String
    suspend fun saveMessage(sessionId: String, message: ChatMessage)
    suspend fun updateMessage(sessionId: String, message: ChatMessage)
    suspend fun setSessionGenerating(sessionId: String, generating: Boolean)
    suspend fun setCompactionSummary(sessionId: String, summary: String)
    suspend fun addSessionTokens(sessionId: String, inputTokens: Long, outputTokens: Long, cachedTokens: Long)
    suspend fun saveTodos(sessionId: String, todos: List<TodoItem>)
    suspend fun togglePinSession(sessionId: String)
    suspend fun archiveSession(sessionId: String)
    suspend fun deleteSession(sessionId: String)
    suspend fun toggleSaveAnswer(sessionId: String, message: ChatMessage)
    suspend fun deleteMessage(sessionId: String, messageId: String)
    suspend fun searchMessages(query: String): List<ChatSessionSummary>
    fun observeRichUiStates(messageId: String): Flow<Map<String, String>>
    suspend fun saveRichUiState(messageId: String, blockId: String, stateJson: String)
    suspend fun saveSnippet(sessionId: String, snippetId: String, title: String, content: String)
    suspend fun saveDocChunks(sessionId: String, docName: String, chunks: List<String>)
    suspend fun searchDocChunks(sessionId: String, query: String, limit: Int = 5): List<Pair<String, String>>
}

interface MemoryRepository {
    val memories: StateFlow<List<MemoryEntry>>
    suspend fun addMemory(
        content: String,
        category: MemoryCategory = MemoryCategory.FACT,
        sourceSessionId: String? = null,
    ): MemoryEntry?
    suspend fun togglePin(id: String)
    suspend fun deleteMemory(id: String)
    suspend fun recordMemoryUsage(ids: List<String>)
    suspend fun consolidateMemories(): Int
    suspend fun restoreConsolidatedMemories(): Int
}

interface UsageRepository {
    val metrics: StateFlow<List<ProviderUsageMetric>>
    fun observeMetricsForPeriod(period: StatsPeriod): Flow<List<ProviderUsageMetric>>
    suspend fun recordUsage(
        provider: AiProviderKind,
        modelId: String,
        inputTokens: Long,
        outputTokens: Long,
        cachedTokens: Long = 0L,
        cacheWriteTokens: Long = 0L,
        cacheReported: Boolean = false,
        sessionId: String? = null,
    )
}

interface WebCacheRepository {
    suspend fun getValid(cacheKey: String, nowMs: Long = System.currentTimeMillis()): String?
    suspend fun put(cacheKey: String, kind: String, payloadJson: String, ttlMs: Long)
    suspend fun pruneExpired(nowMs: Long = System.currentTimeMillis())
    suspend fun clearAll()
}

interface LocalModelRepository {
    val models: StateFlow<List<LocalModelSpec>>
    val engineSettings: StateFlow<LocalEngineSettings>

    suspend fun importGgufModel(
        name: String,
        filePath: String,
        sizeBytes: Long,
        inspection: GgufInspection? = null,
    )
    suspend fun addRemoteCandidate(candidate: HuggingFaceModelCandidate): String
    suspend fun requestDownloadToggle(modelId: String)
    suspend fun updateModelTransfer(
        modelId: String,
        state: LocalModelDownloadState,
        progress: Float,
        speedMbPerSec: Float,
        localFilePath: String? = null,
        inspection: GgufInspection? = null,
    )
    suspend fun removeModel(modelId: String)
    suspend fun updateEngineSettings(settings: LocalEngineSettings)
}
