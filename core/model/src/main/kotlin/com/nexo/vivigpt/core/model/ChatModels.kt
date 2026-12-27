package com.nexo.vivigpt.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class MessageRole {
    USER,
    ASSISTANT,
    SYSTEM,
}

@Serializable
data class WebCitation(
    val title: String,
    val url: String,
    val domain: String,
    val snippet: String = "",
    val imageUrl: String = "",
)

@Serializable
data class ComparisonTable(
    val title: String,
    val headers: List<String>,
    val rows: List<List<String>>,
)

@Serializable
data class AnswerVersion(
    val id: String,
    val text: String,
    val reasoningText: String = "",
    val reasoningDurationMs: Long = 0L,
    val citations: List<WebCitation> = emptyList(),
    val modelDisplayName: String = "",
    val createdAtMs: Long = 0L,
)

@Serializable
data class TurnActivityStep(
    val label: String,
    val detail: String = "",
    val done: Boolean = true,
    val isError: Boolean = false,
)

@Serializable
data class ChatTurnMetrics(
    val inputTokens: Long = 0L,
    val outputTokens: Long = 0L,
    val cachedTokens: Long = 0L,
    val cacheWriteTokens: Long = 0L,
    val cacheReported: Boolean = false,
    val isDeepSeekOffPeak: Boolean = false,
    val elapsedMs: Long = 0L,
    val modelUsed: String = "",
    val provider: AiProviderKind = AiProviderKind.GEMINI_FREE_FIREBASE,
    val estimatedCostUsd: Double? = null,
    val fallbackModelUsed: String? = null,
    val reasoningTokens: Long = 0L,
    val activitySteps: List<TurnActivityStep> = emptyList(),
    val rawErrorDetail: String? = null,
    val stoppedByUser: Boolean = false,
    val attachmentLocalFiles: Map<String, String> = emptyMap(),
)

@Serializable
enum class TodoStatus {
    PENDING,
    IN_PROGRESS,
    COMPLETED,
}

@Serializable
data class TodoItem(
    val id: String,
    val content: String,
    val status: TodoStatus = TodoStatus.PENDING,
)

@Serializable
data class ChatMessage(
    val id: String,
    val role: MessageRole,
    val text: String,
    val reasoningText: String = "",
    val reasoningDurationMs: Long = 0L,
    val citations: List<WebCitation> = emptyList(),
    val comparisonTable: ComparisonTable? = null,
    val versions: List<AnswerVersion> = emptyList(),
    val activeVersionIndex: Int = 0,
    val isSaved: Boolean = false,
    val isStreaming: Boolean = false,
    val isError: Boolean = false,
    val modelDisplayName: String = "",
    val quotedText: String? = null,
    val attachments: List<String> = emptyList(),
    val createdAtMs: Long = 0L,
    val turnMetrics: ChatTurnMetrics? = null,
    val memoryReceiptText: String? = null,
    val memoryReceiptId: String? = null,
)

@Serializable
data class SideQuestionTurn(
    val id: String,
    val role: MessageRole,
    val text: String,
    val reasoningText: String = "",
    val isStreaming: Boolean = false,
    val isError: Boolean = false,
    val warmPrefixCached: Boolean = false,
    val createdAtMs: Long = 0L,
)

@Serializable
data class QueueEntry(
    val id: String,
    val prompt: String,
    val attachments: List<PendingAttachment> = emptyList(),
    val quotedText: String? = null,
    val createdAtMs: Long = 0L,
)

@Serializable
data class ChatAgentProfile(
    val id: String,
    val name: String,
    val description: String = "",
    val instructions: String = "",
    val knowledgeNote: String = "",
    val starterPrompts: List<String> = emptyList(),
    val preferredModelId: String? = null,
)

@Serializable
data class ChatSessionSummary(
    val id: String,
    val title: String,
    val preview: String,
    val updatedAtMs: Long,
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val isGenerating: Boolean = false,
    val provider: AiProviderKind = AiProviderKind.GEMINI_FREE_FIREBASE,
    val compactionSummary: String = "",
    val totalInputTokens: Long = 0L,
    val totalOutputTokens: Long = 0L,
    val totalCachedTokens: Long = 0L,
)

@Serializable
data class SavedAnswer(
    val id: String,
    val sessionId: String,
    val title: String,
    val content: String,
    val savedAtMs: Long,
)

@Serializable
enum class StarterAction {
    EXPLAIN,
    IDEAS,
    DRAFT,
    DEEP_ANALYZE,
}

@Serializable
data class PersonalizationPreset(
    val id: String,
    val name: String,
    val description: String,
    val systemInstruction: String,
)

@Serializable
data class PendingAttachment(
    val id: String,
    val displayName: String,
    val mimeType: String,
    val isImage: Boolean,
    val base64Data: String = "",
    val extractedText: String = "",
    val sizeBytes: Long = 0L,
    val localPath: String = "",
)
