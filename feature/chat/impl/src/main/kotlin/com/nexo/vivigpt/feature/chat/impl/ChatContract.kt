package com.nexo.vivigpt.feature.chat.impl

import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.AppSettingsState
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.LocalModelSpec
import com.nexo.vivigpt.core.model.PersonalizationPreset
import com.nexo.vivigpt.core.model.SavedAnswer
import com.nexo.vivigpt.core.model.SearchDepth
import com.nexo.vivigpt.core.model.ThinkingLevelOption

data class ChatUiState(
    val sessionId: String? = null,
    val sessionTitle: String = "",
    val messages: List<ChatMessage> = emptyList(),
    val composerText: String = "",
    val quotedSnippet: String? = null,
    val attachedFileNames: List<String> = emptyList(),
    val isGenerating: Boolean = false,
    val settings: AppSettingsState = AppSettingsState(),
    val firebaseBuildEnabled: Boolean = true,
    val localModels: List<LocalModelSpec> = emptyList(),
    val savedAnswers: List<SavedAnswer> = emptyList(),
    val isModelPickerOpen: Boolean = false,
    val isSideQuestionOpen: Boolean = false,
    val sideQuestionInput: String = "",
    val sideQuestionAnswer: String = "",
    val isSideQuestionLoading: Boolean = false,
    val isPromptImproveOpen: Boolean = false,
    val improvedPromptDraft: String = "",
    val isPromptImproving: Boolean = false,
    val isFindBarOpen: Boolean = false,
    val findQuery: String = "",
    val speakingMessageId: String? = null,
    val isListeningVoice: Boolean = false,
    val isPinned: Boolean = false,
    val smartQuotaMode: Boolean = true,
    val compactionSummary: String = "",
    val sessionInputTokens: Long = 0L,
    val sessionOutputTokens: Long = 0L,
    val sessionCachedTokens: Long = 0L,
    val lastSavedContextTokens: Long = 0L,
    val compactedTurnCount: Int = 0,
    val isQuotaSheetOpen: Boolean = false,
) {
    val activeModelLabel: String
        get() = when (settings.activeProvider) {
            AiProviderKind.GEMINI_FREE_FIREBASE -> "Gemini 4 Hydrogen"
            AiProviderKind.GEMINI_BYOK -> when (settings.activeModelId) {
                "gemini-helium" -> "Gemini Helium"
                "gemini-3.5-flash-lite" -> "Gemini 3.5 Flash-Lite"
                else -> "Gemini 4 Hydrogen"
            }
            AiProviderKind.KILO_GATEWAY -> "Kilo Auto"
            AiProviderKind.OPENAI_COMPAT, AiProviderKind.ANTHROPIC_COMPAT -> settings.activeModelId
            AiProviderKind.LOCAL_GGUF -> localModels.firstOrNull { it.id == settings.activeModelId }?.name
                ?: "Qwen3-4B-Q4_K_M"
        }

    val activeBadgeLabel: String
        get() = when (settings.activeProvider) {
            AiProviderKind.GEMINI_FREE_FIREBASE -> "Free"
            AiProviderKind.GEMINI_BYOK -> "BYOK"
            AiProviderKind.KILO_GATEWAY -> "Free"
            AiProviderKind.OPENAI_COMPAT, AiProviderKind.ANTHROPIC_COMPAT -> "Custom"
            AiProviderKind.LOCAL_GGUF -> "GGUF"
        }

    val showOfflineWebSearchToggle: Boolean
        get() = settings.activeProvider == AiProviderKind.LOCAL_GGUF || settings.allowWebSearchOnOfflineModels

    val sessionTotalTokens: Long
        get() = sessionInputTokens + sessionOutputTokens

    val cacheHitPercent: Int
        get() = if (sessionInputTokens <= 0L || sessionCachedTokens <= 0L) {
            0
        } else {
            ((sessionCachedTokens * 100L) / sessionInputTokens).toInt().coerceIn(0, 100)
        }
}

sealed interface ChatUiEvent {
    data class OpenSession(val sessionId: String?) : ChatUiEvent
    data object StartNewChat : ChatUiEvent
    data class ComposerTextChanged(val text: String) : ChatUiEvent
    data class PrefillPrompt(val text: String) : ChatUiEvent
    data class SendMessage(val overrideText: String? = null) : ChatUiEvent
    data object StopGeneration : ChatUiEvent
    data class SelectModel(val provider: AiProviderKind, val modelId: String) : ChatUiEvent
    data class SetThinkingLevel(val level: ThinkingLevelOption) : ChatUiEvent
    data class SetSearchDepth(val depth: SearchDepth) : ChatUiEvent
    data class ToggleOfflineWebSearch(val enabled: Boolean) : ChatUiEvent
    data class SetPersonalization(val presetId: String) : ChatUiEvent
    data class SetModelPickerOpen(val open: Boolean) : ChatUiEvent
    data class SetSideQuestionOpen(val open: Boolean) : ChatUiEvent
    data class SideQuestionInputChanged(val text: String) : ChatUiEvent
    data object SubmitSideQuestion : ChatUiEvent
    data object RequestImprovePrompt : ChatUiEvent
    data object ApplyImprovedPrompt : ChatUiEvent
    data object DismissImprovedPrompt : ChatUiEvent
    data class ToggleFindBar(val open: Boolean) : ChatUiEvent
    data class FindQueryChanged(val query: String) : ChatUiEvent
    data class ToggleSaveAnswer(val message: ChatMessage) : ChatUiEvent
    data class RegenerateMessage(val messageId: String) : ChatUiEvent
    data class SwitchAnswerVersion(val messageId: String, val versionIndex: Int) : ChatUiEvent
    data class SetQuoteSnippet(val snippet: String?) : ChatUiEvent
    data class AddAttachmentName(val name: String) : ChatUiEvent
    data class RemoveAttachmentName(val name: String) : ChatUiEvent
    data class SetSpeakingMessage(val messageId: String?) : ChatUiEvent
    data class SetVoiceListening(val listening: Boolean) : ChatUiEvent
    data object TogglePinCurrentSession : ChatUiEvent
    data object ArchiveCurrentSession : ChatUiEvent
    data object ClearCurrentSession : ChatUiEvent
    data class ToggleSmartQuotaMode(val enabled: Boolean) : ChatUiEvent
    data class SetQuotaSheetOpen(val open: Boolean) : ChatUiEvent
    data object CompactContextNow : ChatUiEvent
}

sealed interface ChatEffect {
    data class ShowMessage(val message: String) : ChatEffect
    data class SpeakText(val messageId: String, val text: String, val rate: Float) : ChatEffect
    data object StopSpeaking : ChatEffect
    data object NavigateToLocalModels : ChatEffect
    data object NavigateToProviders : ChatEffect
}

object PersonalizationPresets {
    val all = listOf(
        PersonalizationPreset(
            id = "default",
            name = "Balanced Assistant",
            description = "Helpful, clear, well-structured answers",
            systemInstruction = "You are ViviGpt, a helpful, accurate, and thoughtful AI assistant. Reply in the user's language unless asked otherwise. Use clean Markdown tables when comparing options.",
        ),
        PersonalizationPreset(
            id = "concise",
            name = "Concise & Direct",
            description = "Short answers without filler",
            systemInstruction = "You are ViviGpt. Be concise, direct, and structured. Avoid unnecessary preamble and reply in the user's language.",
        ),
        PersonalizationPreset(
            id = "tutor",
            name = "Patient Tutor",
            description = "Step-by-step explanations with examples",
            systemInstruction = "You are ViviGpt acting as a patient tutor. Break concepts down step by step with intuitive analogies and examples in the user's language.",
        ),
        PersonalizationPreset(
            id = "coder",
            name = "Technical Architect",
            description = "Clean code, architecture trade-offs, and precision",
            systemInstruction = "You are ViviGpt, a senior software architect. Focus on clean design, edge cases, concrete code, and verifiable accuracy.",
        ),
    )
}
