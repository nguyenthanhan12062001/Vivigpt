package com.nexo.vivigpt.core.llm

import com.nexo.vivigpt.core.model.AppSettingsState
import com.nexo.vivigpt.core.model.CatalogModelInfo
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.GeminiVerificationReport
import com.nexo.vivigpt.core.model.HarnessRateLimitInfo
import com.nexo.vivigpt.core.model.PendingAttachment
import com.nexo.vivigpt.core.model.WebCitation
import kotlinx.coroutines.flow.Flow

sealed interface LlmStreamEvent {
    data class Delta(val textChunk: String) : LlmStreamEvent
    data class ReasoningDelta(val textChunk: String) : LlmStreamEvent
    data class Completed(
        val fullText: String,
        val modelUsed: String,
        val inputTokens: Long = 0L,
        val outputTokens: Long = 0L,
        val cachedTokens: Long = 0L,
        val cacheWriteTokens: Long = 0L,
        val cacheReported: Boolean = false,
        val reasoningText: String = "",
        val reasoningTokens: Long = 0L,
        val fallbackModelUsed: String? = null,
        val groundingCitations: List<WebCitation> = emptyList(),
    ) : LlmStreamEvent
}

class AiGatewayException(
    val code: ErrorCode,
    message: String,
    cause: Throwable? = null,
    val harnessLimitInfo: HarnessRateLimitInfo? = null,
) : Exception(message, cause) {
    enum class ErrorCode {
        FIREBASE_DISABLED,
        MISSING_BYOK_KEY,
        INVALID_API_KEY,
        MODEL_NOT_FOUND,
        QUOTA_EXCEEDED,
        SAFETY_BLOCKED,
        LOCATION_BLOCKED,
        OFFLINE_ENGINE_PENDING,
        TIMEOUT,
        HARNESS_FREE_LIMIT,
        NETWORK_OR_API,
    }
}

data class GeneratedImageResult(
    val bytes: ByteArray,
    val mimeType: String,
    val revisedPrompt: String = "",
    val modelUsed: String = "",
)

interface AiGateway {
    fun streamChat(
        history: List<ChatMessage>,
        userPrompt: String,
        systemInstruction: String,
        settings: AppSettingsState,
        attachments: List<PendingAttachment> = emptyList(),
        sessionSeed: String = "default",
    ): Flow<LlmStreamEvent>

    suspend fun generateImage(
        prompt: String,
        settings: AppSettingsState,
    ): Result<GeneratedImageResult>

    suspend fun verifyGeminiByokKey(apiKey: String): Result<Int>

    suspend fun verifyGeminiByokDetailed(
        apiKey: String,
        selectedModelId: String = "gemini-2.5-flash",
    ): Result<GeminiVerificationReport>

    suspend fun pingGeminiByok(
        apiKey: String,
        modelId: String,
    ): Result<String>

    suspend fun fetchEndpointModels(
        baseUrl: String,
        apiKey: String,
        isAnthropic: Boolean,
    ): Result<List<String>>

    suspend fun fetchKiloFreeCatalog(): Result<List<CatalogModelInfo>>

    suspend fun fetchModelsDevCatalog(): Result<Map<String, CatalogModelInfo>>
}
