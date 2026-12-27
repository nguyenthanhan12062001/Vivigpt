package com.nexo.vivigpt.feature.chat.impl

import com.nexo.vivigpt.core.common.ContextHygiene
import com.nexo.vivigpt.core.common.ThinkingCapability
import com.nexo.vivigpt.core.common.ThinkingSpecs
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.AppSettingsState
import com.nexo.vivigpt.core.model.CatalogModelInfo
import com.nexo.vivigpt.core.model.ChatAgentProfile
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.DefaultModelCatalog
import com.nexo.vivigpt.core.model.GeminiDiscoveredModel
import com.nexo.vivigpt.core.model.HarnessRateLimitInfo
import com.nexo.vivigpt.core.model.LocalModelSpec
import com.nexo.vivigpt.core.model.ModelFilterTab
import com.nexo.vivigpt.core.model.ModelVisibilityPrefs
import com.nexo.vivigpt.core.model.PendingAttachment
import com.nexo.vivigpt.core.model.PersonalizationPreset
import com.nexo.vivigpt.core.model.QueueEntry
import com.nexo.vivigpt.core.model.SavedAnswer
import com.nexo.vivigpt.core.model.SearchDepth
import com.nexo.vivigpt.core.model.SideQuestionTurn
import com.nexo.vivigpt.core.model.SteeringMode
import com.nexo.vivigpt.core.model.ThinkingLevelOption
import com.nexo.vivigpt.core.model.TodoItem
import com.nexo.vivigpt.core.model.TurnActivityStep
import com.nexo.vivigpt.core.model.WebCitation

enum class CanvasTab { PREVIEW, SOURCE, DIFF }

data class CanvasVersion(
    val id: String,
    val source: String,
    val instruction: String,
    val createdAtMs: Long,
)

data class CanvasState(
    val isOpen: Boolean = false,
    val title: String = "Canvas",
    val language: String = "markdown",
    val source: String = "",
    val activeTab: CanvasTab = CanvasTab.PREVIEW,
    val versions: List<CanvasVersion> = emptyList(),
    val activeVersionIndex: Int = 0,
    val isAiUpdating: Boolean = false,
)

data class ArenaState(
    val isOpen: Boolean = false,
    val prompt: String = "",
    val providerA: AiProviderKind = AiProviderKind.KILO_GATEWAY,
    val modelA: String = "kilo-auto/free",
    val providerB: AiProviderKind = AiProviderKind.KILO_GATEWAY,
    val modelB: String = "openai-fast",
    val responseA: String = "",
    val responseB: String = "",
    val errorA: String? = null,
    val errorB: String? = null,
    val isRunning: Boolean = false,
    val winnerSide: Int? = null,
)

data class ResearchPlanState(
    val originalPrompt: String = "",
    val subQueries: List<String> = emptyList(),
)

enum class RealtimeVoicePhase { IDLE, LISTENING, THINKING, SPEAKING }

data class RealtimeVoiceState(
    val isOpen: Boolean = false,
    val phase: RealtimeVoicePhase = RealtimeVoicePhase.IDLE,
    val amplitude: Float = 0f,
    val liveTranscript: String = "",
    val assistantReply: String = "",
    val isMuted: Boolean = false,
)

data class ChatUiState(
    val sessionId: String? = null,
    val sessionTitle: String = "",
    val messages: List<ChatMessage> = emptyList(),
    val todos: List<TodoItem> = emptyList(),
    val queuedEntries: List<QueueEntry> = emptyList(),
    val compactionSummary: String = "",
    val sessionInputTokens: Long = 0L,
    val sessionOutputTokens: Long = 0L,
    val sessionCachedTokens: Long = 0L,
    val composerText: String = "",
    val quotedSnippet: String? = null,
    val attachedFileNames: List<String> = emptyList(),
    val pendingAttachments: List<PendingAttachment> = emptyList(),
    val isGenerating: Boolean = false,
    val isSearchingWeb: Boolean = false,
    val liveStatusText: String? = null,
    val turnActivitySteps: List<TurnActivityStep> = emptyList(),
    val activeTurnStartedAtMs: Long = 0L,
    val settings: AppSettingsState = AppSettingsState(),
    val firebaseBuildEnabled: Boolean = true,
    val localModels: List<LocalModelSpec> = emptyList(),
    val savedAnswers: List<SavedAnswer> = emptyList(),
    val kiloCatalogModels: List<CatalogModelInfo> = DefaultModelCatalog.kiloBuiltInFreeCatalog,
    val discoveredGeminiModels: List<GeminiDiscoveredModel> = emptyList(),
    val modelsDevMap: Map<String, CatalogModelInfo> = emptyMap(),
    val visibilityPrefs: ModelVisibilityPrefs = ModelVisibilityPrefs(),
    val chatAgents: List<ChatAgentProfile> = emptyList(),
    val isRefreshingKiloCatalog: Boolean = false,
    val isModelPickerOpen: Boolean = false,
    val modelFilterTab: ModelFilterTab = ModelFilterTab.ALL,
    val modelSearchQuery: String = "",
    val showHiddenModels: Boolean = false,
    val isSideQuestionOpen: Boolean = false,
    val sideQuestionInput: String = "",
    val sideQuestionTurns: List<SideQuestionTurn> = emptyList(),
    val isSideQuestionLoading: Boolean = false,
    val isPromptImproveOpen: Boolean = false,
    val improvedPromptDraft: String = "",
    val isPromptImproving: Boolean = false,
    val isFindBarOpen: Boolean = false,
    val findQuery: String = "",
    val findMatchIndex: Int = 0,
    val isContextDialogOpen: Boolean = false,
    val isAgentsSheetOpen: Boolean = false,
    val isSourcesLibraryOpen: Boolean = false,
    val isPersonalizationDialogOpen: Boolean = false,
    val editingMessage: ChatMessage? = null,
    val retryTargetMessageId: String? = null,
    val harnessLimitDialog: HarnessRateLimitInfo? = null,
    val previewCitation: WebCitation? = null,
    val speakingMessageId: String? = null,
    val isListeningVoice: Boolean = false,
    val isVoiceLocked: Boolean = false,
    val isPinned: Boolean = false,
    val isTemporaryChat: Boolean = false,
    val richUiStatesByMessage: Map<String, Map<String, String>> = emptyMap(),
    val isBranchTreeOpen: Boolean = false,
    val canvas: CanvasState = CanvasState(),
    val arena: ArenaState = ArenaState(),
    val researchPlan: ResearchPlanState? = null,
    val realtimeVoice: RealtimeVoiceState = RealtimeVoiceState(),
) {
    val allSessionCitations: List<WebCitation>
        get() {
            val seen = LinkedHashMap<String, WebCitation>()
            messages.forEach { msg ->
                msg.citations.forEach { cit ->
                    if (cit.url.isNotBlank() && !seen.containsKey(cit.url)) {
                        seen[cit.url] = cit
                    }
                }
            }
            return seen.values.toList()
        }

    val queuedPrompts: List<String>
        get() = queuedEntries.map { it.prompt }

    val activeAgent: ChatAgentProfile?
        get() = chatAgents.firstOrNull { it.id == settings.activeAgentId }

    val activeContextWindow: Int
        get() = when (settings.activeProvider) {
            AiProviderKind.GEMINI_FREE_FIREBASE, AiProviderKind.GEMINI_BYOK -> 1_000_000
            AiProviderKind.KILO_GATEWAY -> kiloCatalogModels.firstOrNull { it.id == settings.activeModelId }?.contextLength
                ?: modelsDevMap[settings.activeModelId]?.contextLength
                ?: 128_000
            AiProviderKind.OPENAI_COMPAT, AiProviderKind.ANTHROPIC_COMPAT ->
                modelsDevMap[settings.activeModelId]?.contextLength ?: 128_000
            AiProviderKind.LOCAL_GGUF -> localModels.firstOrNull { it.id == settings.activeModelId }?.contextLength ?: 4_096
        }

    val estimatedContextFill: Float
        get() = ContextHygiene.estimateContextFillRatio(
            history = messages,
            draftText = composerText,
            compactionSummary = compactionSummary,
            contextLength = activeContextWindow,
            pendingAttachmentCount = pendingAttachments.size,
        )

    val activeModelLabel: String
        get() {
            if (settings.activeModelId == DefaultModelCatalog.AUTO_ROUTER_MODEL_ID) {
                return "Vivi Auto"
            }
            return when (settings.activeProvider) {
                AiProviderKind.GEMINI_FREE_FIREBASE -> "Gemini 4 Hydrogen"
                AiProviderKind.GEMINI_BYOK -> {
                    val targetId = settings.activeModelId.ifBlank { settings.geminiByokModelId }
                    DefaultModelCatalog.geminiByokModels.firstOrNull { it.id == targetId }?.displayName
                        ?: discoveredGeminiModels.firstOrNull { it.id == targetId }?.displayName
                        ?: targetId
                }
                AiProviderKind.KILO_GATEWAY -> {
                    kiloCatalogModels.firstOrNull { it.id == settings.activeModelId }?.displayName
                        ?: DefaultModelCatalog.kiloBuiltInFreeCatalog.firstOrNull { it.id == settings.activeModelId }?.displayName
                        ?: settings.activeModelId.substringAfterLast('/').ifBlank { "Kilo Auto" }
                }
                AiProviderKind.OPENAI_COMPAT, AiProviderKind.ANTHROPIC_COMPAT -> settings.activeModelId
                AiProviderKind.LOCAL_GGUF -> localModels.firstOrNull { it.id == settings.activeModelId }?.name
                    ?: "Qwen3-4B-Q4_K_M"
            }
        }

    val activeBadgeLabel: String
        get() = when {
            settings.activeModelId == DefaultModelCatalog.AUTO_ROUTER_MODEL_ID -> "Auto"
            settings.activeProvider == AiProviderKind.GEMINI_FREE_FIREBASE -> "Free"
            settings.activeProvider == AiProviderKind.GEMINI_BYOK -> "BYOK"
            settings.activeProvider == AiProviderKind.KILO_GATEWAY -> "Free"
            settings.activeProvider == AiProviderKind.OPENAI_COMPAT || settings.activeProvider == AiProviderKind.ANTHROPIC_COMPAT -> "Custom"
            else -> "GGUF"
        }

    val showOfflineWebSearchToggle: Boolean
        get() = settings.activeProvider == AiProviderKind.LOCAL_GGUF && settings.allowWebSearchOnOfflineModels

    val activeThinkingCapability: ThinkingCapability
        get() {
            val effectiveModelId = when (settings.activeProvider) {
                AiProviderKind.GEMINI_BYOK -> settings.activeModelId.ifBlank { settings.geminiByokModelId }
                else -> settings.activeModelId
            }
            return ThinkingSpecs.resolveCapability(
                provider = settings.activeProvider,
                modelId = effectiveModelId,
                kiloCatalog = kiloCatalogModels,
                discoveredGeminiModels = discoveredGeminiModels,
                modelsDevMap = modelsDevMap,
                localModels = localModels,
            )
        }

    val activeModelSupportsThinking: Boolean
        get() = activeThinkingCapability.supportsThinking

    val activeSupportedThinkingLevels: List<ThinkingLevelOption>
        get() = activeThinkingCapability.supportedLevels

    val effectiveThinkingLevel: ThinkingLevelOption
        get() = ThinkingSpecs.clampLevel(activeThinkingCapability, settings.thinkingLevel)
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
    data object RefreshKiloCatalog : ChatUiEvent
    data class ToggleStarModel(val modelKey: String) : ChatUiEvent
    data class ToggleHideModel(val modelKey: String) : ChatUiEvent
    data class SetModelFilterTab(val tab: ModelFilterTab) : ChatUiEvent
    data class SetModelSearchQuery(val query: String) : ChatUiEvent
    data class SetShowHiddenModels(val show: Boolean) : ChatUiEvent
    data class SetSideQuestionOpen(val open: Boolean) : ChatUiEvent
    data class SideQuestionInputChanged(val text: String) : ChatUiEvent
    data object SubmitSideQuestion : ChatUiEvent
    data object StopSideQuestion : ChatUiEvent
    data object ClearSideQuestionHistory : ChatUiEvent
    data object RequestImprovePrompt : ChatUiEvent
    data object ApplyImprovedPrompt : ChatUiEvent
    data object DismissImprovedPrompt : ChatUiEvent
    data class ToggleFindBar(val open: Boolean) : ChatUiEvent
    data class FindQueryChanged(val query: String) : ChatUiEvent
    data class NavigateFindMatch(val delta: Int) : ChatUiEvent
    data class ToggleSaveAnswer(val message: ChatMessage) : ChatUiEvent
    data class RegenerateMessage(val messageId: String) : ChatUiEvent
    data class OpenRetryWithModel(val messageId: String) : ChatUiEvent
    data object DismissRetryWithModel : ChatUiEvent
    data class ExecuteRetryWithModel(val provider: AiProviderKind, val modelId: String) : ChatUiEvent
    data class SwitchAnswerVersion(val messageId: String, val versionIndex: Int) : ChatUiEvent
    data class OpenEditMessage(val message: ChatMessage) : ChatUiEvent
    data object DismissEditMessage : ChatUiEvent
    data class SubmitEditedMessage(val editedText: String, val keepAttachments: Boolean) : ChatUiEvent
    data class SetQuoteSnippet(val snippet: String?) : ChatUiEvent
    data class AddAttachmentName(val name: String) : ChatUiEvent
    data class AddPendingAttachment(val attachment: PendingAttachment) : ChatUiEvent
    data class RemoveAttachmentName(val name: String) : ChatUiEvent
    data class SetSpeakingMessage(val messageId: String?) : ChatUiEvent
    data class SetVoiceListening(val listening: Boolean, val locked: Boolean = false) : ChatUiEvent
    data object TogglePinCurrentSession : ChatUiEvent
    data object ArchiveCurrentSession : ChatUiEvent
    data object ClearCurrentSession : ChatUiEvent
    data object ForkCurrentSession : ChatUiEvent
    data class ForkSession(val sessionId: String) : ChatUiEvent
    data class SetSteeringMode(val mode: SteeringMode) : ChatUiEvent
    data object ClearQueue : ChatUiEvent
    data class RemoveQueuedPrompt(val index: Int) : ChatUiEvent
    data class SendNowQueued(val entryId: String) : ChatUiEvent
    data class EditQueuedEntry(val entryId: String) : ChatUiEvent
    data class ReorderQueueEntry(val entryId: String, val delta: Int) : ChatUiEvent
    data object CompactCurrentSession : ChatUiEvent
    data class ToggleContextDialog(val open: Boolean) : ChatUiEvent
    data class ToggleTodoStatus(val todoId: String) : ChatUiEvent
    data object ClearTodos : ChatUiEvent
    data class SetPreviewCitation(val citation: WebCitation?) : ChatUiEvent
    data object DismissHarnessLimit : ChatUiEvent
    data class SetAgentsSheetOpen(val open: Boolean) : ChatUiEvent
    data class SetSourcesLibraryOpen(val open: Boolean) : ChatUiEvent
    data class SetPersonalizationOpen(val open: Boolean) : ChatUiEvent
    data class DeleteMessage(val messageId: String) : ChatUiEvent
    data class RetryUserMessage(val message: ChatMessage) : ChatUiEvent
    data class SelectAgent(val agentId: String) : ChatUiEvent
    data class SaveAgent(val profile: ChatAgentProfile) : ChatUiEvent
    data class DeleteAgent(val agentId: String) : ChatUiEvent
    data class UndoMemoryReceipt(val messageId: String, val memoryId: String) : ChatUiEvent
    data class ToggleTemporaryChat(val enabled: Boolean? = null) : ChatUiEvent
    data class ReceiveSharedContent(
        val text: String,
        val attachment: PendingAttachment?,
        val startNewChat: Boolean,
    ) : ChatUiEvent
    data class SaveRichUiState(val messageId: String, val stateJson: String) : ChatUiEvent
    data class PinBlock(val title: String, val markdown: String) : ChatUiEvent
    data class OpenCanvas(val language: String, val source: String, val title: String = "Canvas") : ChatUiEvent
    data object CloseCanvas : ChatUiEvent
    data class SetCanvasTab(val tab: CanvasTab) : ChatUiEvent
    data class UpdateCanvasSource(val source: String) : ChatUiEvent
    data class SelectCanvasVersion(val index: Int) : ChatUiEvent
    data class ApplyCanvasAiAction(val instruction: String) : ChatUiEvent
    data class OpenArena(val initialPrompt: String = "") : ChatUiEvent
    data object CloseArena : ChatUiEvent
    data class SetArenaPrompt(val prompt: String) : ChatUiEvent
    data class SelectArenaModels(
        val providerA: AiProviderKind,
        val modelA: String,
        val providerB: AiProviderKind,
        val modelB: String,
    ) : ChatUiEvent
    data object RunArenaComparison : ChatUiEvent
    data object StopArenaComparison : ChatUiEvent
    data class PickArenaWinner(val side: Int) : ChatUiEvent
    data object DismissResearchPlan : ChatUiEvent
    data class UpdateResearchPlanQueries(val queries: List<String>) : ChatUiEvent
    data object ApproveResearchPlan : ChatUiEvent
    data class SetBranchTreeOpen(val open: Boolean) : ChatUiEvent
    data class ForkFromMessage(val messageId: String) : ChatUiEvent
    data class SetRealtimeVoiceOpen(val open: Boolean) : ChatUiEvent
    data class UpdateRealtimeVoiceTranscript(val transcript: String, val isFinal: Boolean) : ChatUiEvent
    data class UpdateRealtimeVoiceAmplitude(val amplitude: Float) : ChatUiEvent
    data class SendRealtimeVoiceTurn(val transcript: String) : ChatUiEvent
    data object InterruptRealtimeVoiceTts : ChatUiEvent
    data object ToggleRealtimeVoiceMute : ChatUiEvent
    data class RunScheduledReminderPrompt(val prompt: String, val reminderText: String) : ChatUiEvent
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
            systemInstruction = "You are ViviGPT, a helpful, accurate, and thoughtful AI assistant. Reply in the user's language unless asked otherwise. Use clean Markdown tables when comparing options.",
        ),
        PersonalizationPreset(
            id = "concise",
            name = "Concise & Direct",
            description = "Short answers without filler",
            systemInstruction = "You are ViviGPT. Be concise, direct, and structured. Avoid unnecessary preamble and reply in the user's language.",
        ),
        PersonalizationPreset(
            id = "tutor",
            name = "Patient Tutor",
            description = "Step-by-step explanations with examples",
            systemInstruction = "You are ViviGPT acting as a patient tutor. Break concepts down step by step with intuitive analogies and examples in the user's language.",
        ),
        PersonalizationPreset(
            id = "coder",
            name = "Technical Architect",
            description = "Clean code, architecture trade-offs, and precision",
            systemInstruction = "You are ViviGPT, a senior software architect. Focus on clean design, edge cases, concrete code, and verifiable accuracy.",
        ),
    )
}
