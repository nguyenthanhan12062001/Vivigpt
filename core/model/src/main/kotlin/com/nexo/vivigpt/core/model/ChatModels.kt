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
data class ChatTurnMetrics(
    val inputTokens: Long = 0L,
    val outputTokens: Long = 0L,
    val cachedTokens: Long = 0L,
    val elapsedMs: Long = 0L,
    val modelUsed: String = "",
    val provider: AiProviderKind = AiProviderKind.GEMINI_FREE_FIREBASE,
    val estimatedCostUsd: Double? = null,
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
