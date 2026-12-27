package com.nexo.vivigpt.feature.chat.impl

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nexo.vivigpt.core.common.SettingsJsonCodecs
import com.nexo.vivigpt.core.common.ThinkingSpecs
import com.nexo.vivigpt.core.common.UserQuoteFormatter
import com.nexo.vivigpt.core.data.ChatRepository
import com.nexo.vivigpt.core.data.LocalModelRepository
import com.nexo.vivigpt.core.data.MemoryRepository
import com.nexo.vivigpt.core.data.SettingsRepository
import com.nexo.vivigpt.core.data.UsageRepository
import com.nexo.vivigpt.core.llm.AiGateway
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.feature.web.api.WebGroundingBridge
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ChatViewModel(
    private val initialSessionId: String?,
    private val firebaseBuildEnabled: Boolean,
    private val chatRepository: ChatRepository,
    private val settingsRepository: SettingsRepository,
    private val memoryRepository: MemoryRepository,
    private val usageRepository: UsageRepository,
    private val localModelRepository: LocalModelRepository,
    private val aiGateway: AiGateway,
    private val webGroundingBridge: WebGroundingBridge? = null,
    private val appContext: Context? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ChatUiState(
            sessionId = initialSessionId,
            firebaseBuildEnabled = firebaseBuildEnabled,
        ),
    )
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private val _effects = Channel<ChatEffect>(Channel.BUFFERED)
    val effects: Flow<ChatEffect> = _effects.receiveAsFlow()

    private val emitEffect: suspend (ChatEffect) -> Unit = { _effects.send(it) }

    private val catalogCoordinator = ChatCatalogAndModelCoordinator(
        scope = viewModelScope,
        firebaseBuildEnabled = firebaseBuildEnabled,
        settingsRepository = settingsRepository,
        aiGateway = aiGateway,
        uiState = _uiState,
        emitEffect = emitEffect,
    )

    private lateinit var streamingCoordinator: ChatStreamingCoordinator

    private val sessionManager = ChatSessionManager(
        scope = viewModelScope,
        chatRepository = chatRepository,
        appContext = appContext,
        uiState = _uiState,
        isGenerationActive = { ::streamingCoordinator.isInitialized && streamingCoordinator.isGenerationActive },
        stopGeneration = { if (::streamingCoordinator.isInitialized) streamingCoordinator.stopGeneration() },
        emitEffect = emitEffect,
    )

    private val canvasArenaCoordinator = ChatCanvasAndArenaCoordinator(
        scope = viewModelScope,
        firebaseBuildEnabled = firebaseBuildEnabled,
        aiGateway = aiGateway,
        sessionManager = sessionManager,
        uiState = _uiState,
        stopGeneration = { streamingCoordinator.stopGeneration() },
        dispatchPrompt = { raw, skipResearchPlan, customSearchQueries, onVoiceReplyReady ->
            streamingCoordinator.dispatchPromptInternal(
                raw = raw,
                skipResearchPlan = skipResearchPlan,
                customSearchQueries = customSearchQueries,
                onVoiceReplyReady = onVoiceReplyReady,
            )
        },
        emitEffect = emitEffect,
    )

    private val attachmentAndMemoryHandler = ChatAttachmentAndMemoryHandler(
        scope = viewModelScope,
        chatRepository = chatRepository,
        settingsRepository = settingsRepository,
        memoryRepository = memoryRepository,
        aiGateway = aiGateway,
        sessionManager = sessionManager,
        hasWebGroundingBridge = webGroundingBridge != null,
        appContext = appContext,
        uiState = _uiState,
        emitEffect = emitEffect,
        onSubmitSideQuestion = { canvasArenaCoordinator.submitSideQuestion() },
        onOpenArena = { canvasArenaCoordinator.openArena(it) },
        onOpenRealtimeVoice = { onEvent(ChatUiEvent.SetRealtimeVoiceOpen(true)) },
        onHandleImagine = { streamingCoordinator.handleImagineCommand(it) },
        onClearCurrentSession = { onEvent(ChatUiEvent.ClearCurrentSession) },
        onOpenModelPicker = { onEvent(ChatUiEvent.SetModelPickerOpen(true)) },
        onImprovePrompt = { canvasArenaCoordinator.improveCurrentPrompt() },
        onDispatchPrompt = { streamingCoordinator.dispatchPromptInternal(it) },
    )

    private val turnStreamExecutor = ChatTurnStreamExecutor(
        firebaseBuildEnabled = firebaseBuildEnabled,
        chatRepository = chatRepository,
        memoryRepository = memoryRepository,
        usageRepository = usageRepository,
        aiGateway = aiGateway,
        webGroundingBridge = webGroundingBridge,
        sessionManager = sessionManager,
        appContext = appContext,
        uiState = _uiState,
        onDrainQueueEntry = { entry ->
            streamingCoordinator.dispatchPromptInternal(
                raw = entry.prompt,
                customAttachments = entry.attachments,
                customQuote = entry.quotedText,
            )
        },
    )

    init {
        streamingCoordinator = ChatStreamingCoordinator(
            scope = viewModelScope,
            chatRepository = chatRepository,
            aiGateway = aiGateway,
            hasWebGroundingBridge = webGroundingBridge != null,
            appContext = appContext,
            sessionManager = sessionManager,
            attachmentAndMemoryHandler = attachmentAndMemoryHandler,
            turnStreamExecutor = turnStreamExecutor,
            uiState = _uiState,
            emitEffect = emitEffect,
        )
        viewModelScope.launch {
            combine(
                settingsRepository.settings,
                localModelRepository.models,
                chatRepository.savedAnswers,
                chatRepository.sessions,
            ) { settings, localModels, saved, sessions ->
                Quad(settings, localModels, saved, sessions)
            }.collectLatest { (settings, localModels, saved, sessions) ->
                if (!firebaseBuildEnabled && settings.activeProvider == AiProviderKind.GEMINI_FREE_FIREBASE) {
                    val fallbackProvider = if (settings.geminiByokKey.isNotBlank()) {
                        AiProviderKind.GEMINI_BYOK
                    } else {
                        AiProviderKind.KILO_GATEWAY
                    }
                    val fallbackModelId = if (fallbackProvider == AiProviderKind.GEMINI_BYOK) {
                        settings.geminiByokModelId.ifBlank { "gemini-4-hydrogen" }
                    } else {
                        "kilo-auto/free"
                    }
                    settingsRepository.setActiveModel(fallbackProvider, fallbackModelId)
                    return@collectLatest
                }
                val currentSession = sessions.firstOrNull { it.id == _uiState.value.sessionId }
                val modelsDevMap = SettingsJsonCodecs.decodeModelsDevMap(settings.modelsDevJson)
                val kiloCatalog = SettingsJsonCodecs.decodeKiloCatalog(settings.kiloCatalogJson).map { item ->
                    ThinkingSpecs.enrichCatalogModel(item, modelsDevMap)
                }
                val discoveredGemini = SettingsJsonCodecs.decodeGeminiDiscoveredModels(settings.geminiDiscoveredModelsJson)
                val visibilityPrefs = SettingsJsonCodecs.decodeModelVisibility(settings.modelVisibilityJson)
                val chatAgents = SettingsJsonCodecs.decodeChatAgents(settings.chatAgentsJson)
                _uiState.update { state ->
                    state.copy(
                        settings = settings,
                        localModels = localModels,
                        savedAnswers = saved,
                        kiloCatalogModels = kiloCatalog,
                        discoveredGeminiModels = discoveredGemini,
                        modelsDevMap = modelsDevMap,
                        visibilityPrefs = visibilityPrefs,
                        chatAgents = chatAgents,
                        sessionTitle = currentSession?.title.orEmpty(),
                        isPinned = currentSession?.isPinned ?: false,
                        compactionSummary = currentSession?.compactionSummary.orEmpty(),
                        sessionInputTokens = currentSession?.totalInputTokens ?: 0L,
                        sessionOutputTokens = currentSession?.totalOutputTokens ?: 0L,
                        sessionCachedTokens = currentSession?.totalCachedTokens ?: 0L,
                    )
                }
            }
        }
        sessionManager.observeSession(initialSessionId)
    }

    suspend fun fetchPreviewPage(url: String): Result<String> {
        val bridge = webGroundingBridge
            ?: return Result.failure(UnsupportedOperationException("Web grounding unavailable"))
        val tavilyKey = _uiState.value.settings.searchApiKeysByProvider["tavily"]
            ?: _uiState.value.settings.searchApiKey
        return bridge.fetchPage(url = url, tavilyExtractKey = tavilyKey)
    }

    fun onEvent(event: ChatUiEvent) {
        when (event) {
            is ChatUiEvent.OpenSession -> sessionManager.observeSession(event.sessionId)
            ChatUiEvent.StartNewChat -> {
                streamingCoordinator.stopGeneration()
                _uiState.update { it.copy(queuedEntries = emptyList()) }
                sessionManager.observeSession(null)
            }
            is ChatUiEvent.ComposerTextChanged -> _uiState.update { it.copy(composerText = event.text) }
            is ChatUiEvent.PrefillPrompt -> _uiState.update { it.copy(composerText = event.text) }
            is ChatUiEvent.SendMessage -> streamingCoordinator.sendPrompt(event.overrideText)
            ChatUiEvent.StopGeneration -> streamingCoordinator.stopGeneration()
            is ChatUiEvent.SelectModel -> catalogCoordinator.selectModel(event.provider, event.modelId)
            is ChatUiEvent.SetThinkingLevel -> viewModelScope.launch { settingsRepository.setThinkingLevel(event.level) }
            is ChatUiEvent.SetSearchDepth -> viewModelScope.launch { settingsRepository.setSearchDepth(event.depth) }
            is ChatUiEvent.ToggleOfflineWebSearch -> viewModelScope.launch {
                settingsRepository.setOfflineWebSearchToggleInChat(event.enabled)
            }
            is ChatUiEvent.SetPersonalization -> viewModelScope.launch {
                settingsRepository.setPersonalizationId(event.presetId)
            }
            is ChatUiEvent.SetModelPickerOpen -> {
                _uiState.update { it.copy(isModelPickerOpen = event.open) }
                if (event.open) catalogCoordinator.refreshKiloCatalogIfStale(force = false)
            }
            ChatUiEvent.RefreshKiloCatalog -> catalogCoordinator.refreshKiloCatalogIfStale(force = true)
            is ChatUiEvent.ToggleStarModel -> catalogCoordinator.toggleStarModel(event.modelKey)
            is ChatUiEvent.ToggleHideModel -> catalogCoordinator.toggleHideModel(event.modelKey)
            is ChatUiEvent.SetModelFilterTab -> _uiState.update { it.copy(modelFilterTab = event.tab) }
            is ChatUiEvent.SetModelSearchQuery -> _uiState.update { it.copy(modelSearchQuery = event.query) }
            is ChatUiEvent.SetShowHiddenModels -> _uiState.update { it.copy(showHiddenModels = event.show) }
            is ChatUiEvent.SetSideQuestionOpen -> _uiState.update {
                it.copy(
                    isSideQuestionOpen = event.open,
                    sideQuestionInput = if (event.open) it.sideQuestionInput else "",
                )
            }
            is ChatUiEvent.SideQuestionInputChanged -> _uiState.update { it.copy(sideQuestionInput = event.text) }
            ChatUiEvent.SubmitSideQuestion -> canvasArenaCoordinator.submitSideQuestion()
            ChatUiEvent.StopSideQuestion -> canvasArenaCoordinator.stopSideQuestion()
            ChatUiEvent.ClearSideQuestionHistory -> _uiState.update {
                it.copy(sideQuestionTurns = emptyList())
            }
            ChatUiEvent.RequestImprovePrompt -> canvasArenaCoordinator.improveCurrentPrompt()
            ChatUiEvent.ApplyImprovedPrompt -> _uiState.update {
                it.copy(composerText = it.improvedPromptDraft, isPromptImproveOpen = false)
            }
            ChatUiEvent.DismissImprovedPrompt -> _uiState.update { it.copy(isPromptImproveOpen = false) }
            is ChatUiEvent.ToggleFindBar -> _uiState.update {
                it.copy(
                    isFindBarOpen = event.open,
                    findQuery = if (event.open) it.findQuery else "",
                    findMatchIndex = 0,
                )
            }
            is ChatUiEvent.FindQueryChanged -> _uiState.update {
                it.copy(findQuery = event.query, findMatchIndex = 0)
            }
            is ChatUiEvent.NavigateFindMatch -> sessionManager.navigateFindMatch(event.delta)
            is ChatUiEvent.ToggleSaveAnswer -> viewModelScope.launch {
                if (_uiState.value.isTemporaryChat) {
                    _effects.send(ChatEffect.ShowMessage("Temporary chat cannot bookmark answers"))
                    return@launch
                }
                val sid = _uiState.value.sessionId ?: return@launch
                chatRepository.toggleSaveAnswer(sid, event.message)
            }
            is ChatUiEvent.RegenerateMessage -> streamingCoordinator.regenerateAssistantMessage(event.messageId, overrideSettings = null)
            is ChatUiEvent.OpenRetryWithModel -> _uiState.update { it.copy(retryTargetMessageId = event.messageId) }
            ChatUiEvent.DismissRetryWithModel -> _uiState.update { it.copy(retryTargetMessageId = null) }
            is ChatUiEvent.ExecuteRetryWithModel -> {
                val targetId = _uiState.value.retryTargetMessageId ?: return
                _uiState.update { it.copy(retryTargetMessageId = null) }
                val overrideSettings = _uiState.value.settings.copy(
                    activeProvider = event.provider,
                    activeModelId = event.modelId,
                )
                streamingCoordinator.regenerateAssistantMessage(targetId, overrideSettings = overrideSettings)
            }
            is ChatUiEvent.SwitchAnswerVersion -> sessionManager.switchVersion(event.messageId, event.versionIndex)
            is ChatUiEvent.OpenEditMessage -> _uiState.update { it.copy(editingMessage = event.message) }
            ChatUiEvent.DismissEditMessage -> _uiState.update { it.copy(editingMessage = null) }
            is ChatUiEvent.SubmitEditedMessage -> streamingCoordinator.submitEditedMessage(event.editedText, event.keepAttachments)
            is ChatUiEvent.SetQuoteSnippet -> _uiState.update { it.copy(quotedSnippet = event.snippet) }
            is ChatUiEvent.AddAttachmentName -> _uiState.update {
                it.copy(attachedFileNames = (it.attachedFileNames + event.name).distinct())
            }
            is ChatUiEvent.AddPendingAttachment -> _uiState.update { state ->
                val updatedPending = (state.pendingAttachments.filterNot { it.displayName == event.attachment.displayName } + event.attachment)
                    .takeLast(5)
                state.copy(
                    pendingAttachments = updatedPending,
                    attachedFileNames = updatedPending.map { it.displayName },
                )
            }
            is ChatUiEvent.RemoveAttachmentName -> _uiState.update { state ->
                state.copy(
                    attachedFileNames = state.attachedFileNames - event.name,
                    pendingAttachments = state.pendingAttachments.filterNot { it.displayName == event.name },
                )
            }
            is ChatUiEvent.SetSpeakingMessage -> _uiState.update { it.copy(speakingMessageId = event.messageId) }
            is ChatUiEvent.SetVoiceListening -> _uiState.update {
                it.copy(isListeningVoice = event.listening, isVoiceLocked = if (event.listening) event.locked else false)
            }
            ChatUiEvent.TogglePinCurrentSession -> viewModelScope.launch {
                _uiState.value.sessionId?.let { chatRepository.togglePinSession(it) }
            }
            ChatUiEvent.ArchiveCurrentSession -> viewModelScope.launch {
                _uiState.value.sessionId?.let {
                    chatRepository.archiveSession(it)
                    sessionManager.observeSession(null)
                }
            }
            ChatUiEvent.ClearCurrentSession -> {
                streamingCoordinator.stopGeneration()
                _uiState.update { it.copy(queuedEntries = emptyList()) }
                sessionManager.observeSession(null)
            }
            ChatUiEvent.ForkCurrentSession -> _uiState.value.sessionId?.let(sessionManager::forkSession)
            is ChatUiEvent.ForkSession -> sessionManager.forkSession(event.sessionId)
            is ChatUiEvent.SetSteeringMode -> viewModelScope.launch { settingsRepository.setSteeringMode(event.mode) }
            ChatUiEvent.ClearQueue -> _uiState.update { it.copy(queuedEntries = emptyList()) }
            is ChatUiEvent.RemoveQueuedPrompt -> _uiState.update { state ->
                val list = state.queuedEntries.toMutableList()
                if (event.index in list.indices) list.removeAt(event.index)
                state.copy(queuedEntries = list)
            }
            is ChatUiEvent.SendNowQueued -> streamingCoordinator.sendQueuedImmediately(event.entryId)
            is ChatUiEvent.EditQueuedEntry -> streamingCoordinator.editQueuedEntry(event.entryId)
            is ChatUiEvent.ReorderQueueEntry -> streamingCoordinator.reorderQueueEntry(event.entryId, event.delta)
            ChatUiEvent.CompactCurrentSession -> attachmentAndMemoryHandler.compactCurrentSession()
            is ChatUiEvent.ToggleContextDialog -> _uiState.update { it.copy(isContextDialogOpen = event.open) }
            is ChatUiEvent.ToggleTodoStatus -> sessionManager.toggleTodoStatus(event.todoId)
            ChatUiEvent.ClearTodos -> viewModelScope.launch {
                if (_uiState.value.isTemporaryChat) {
                    _uiState.update { it.copy(todos = emptyList()) }
                    return@launch
                }
                _uiState.value.sessionId?.let { chatRepository.saveTodos(it, emptyList()) }
            }
            is ChatUiEvent.SetPreviewCitation -> _uiState.update { it.copy(previewCitation = event.citation) }
            ChatUiEvent.DismissHarnessLimit -> _uiState.update { it.copy(harnessLimitDialog = null) }
            is ChatUiEvent.SetAgentsSheetOpen -> _uiState.update { it.copy(isAgentsSheetOpen = event.open) }
            is ChatUiEvent.SetSourcesLibraryOpen -> _uiState.update { it.copy(isSourcesLibraryOpen = event.open) }
            is ChatUiEvent.SetPersonalizationOpen -> _uiState.update { it.copy(isPersonalizationDialogOpen = event.open) }
            is ChatUiEvent.DeleteMessage -> sessionManager.deleteMessage(event.messageId)
            is ChatUiEvent.RetryUserMessage -> {
                if (!_uiState.value.isGenerating) {
                    val cleanBody = UserQuoteFormatter.displayBody(event.message.text, event.message.quotedText)
                    if (cleanBody.isNotBlank()) {
                        streamingCoordinator.dispatchPromptInternal(
                            raw = cleanBody,
                            customQuote = event.message.quotedText,
                        )
                    }
                }
            }
            is ChatUiEvent.SelectAgent -> viewModelScope.launch {
                settingsRepository.setActiveAgentId(event.agentId)
                _uiState.update { it.copy(isAgentsSheetOpen = false) }
            }
            is ChatUiEvent.SaveAgent -> catalogCoordinator.saveAgent(event.profile)
            is ChatUiEvent.DeleteAgent -> catalogCoordinator.deleteAgent(event.agentId)
            is ChatUiEvent.UndoMemoryReceipt -> attachmentAndMemoryHandler.undoMemoryReceipt(event.messageId, event.memoryId)
            is ChatUiEvent.ToggleTemporaryChat -> sessionManager.toggleTemporaryChat(event.enabled)
            is ChatUiEvent.ReceiveSharedContent -> sessionManager.handleSharedContent(
                text = event.text,
                attachment = event.attachment,
                startNewChat = event.startNewChat,
            )
            is ChatUiEvent.SaveRichUiState -> sessionManager.handleSaveRichUiState(event.messageId, event.stateJson)
            is ChatUiEvent.PinBlock -> sessionManager.handlePinBlock(event.title, event.markdown)
            is ChatUiEvent.OpenCanvas -> canvasArenaCoordinator.openCanvas(event.language, event.source, event.title)
            ChatUiEvent.CloseCanvas -> _uiState.update { it.copy(canvas = it.canvas.copy(isOpen = false)) }
            is ChatUiEvent.SetCanvasTab -> _uiState.update { it.copy(canvas = it.canvas.copy(activeTab = event.tab)) }
            is ChatUiEvent.UpdateCanvasSource -> _uiState.update { it.copy(canvas = it.canvas.copy(source = event.source)) }
            is ChatUiEvent.SelectCanvasVersion -> _uiState.update { st ->
                val ver = st.canvas.versions.getOrNull(event.index) ?: return@update st
                st.copy(canvas = st.canvas.copy(activeVersionIndex = event.index, source = ver.source))
            }
            is ChatUiEvent.ApplyCanvasAiAction -> canvasArenaCoordinator.applyCanvasAiAction(event.instruction)
            is ChatUiEvent.OpenArena -> canvasArenaCoordinator.openArena(event.initialPrompt)
            ChatUiEvent.CloseArena -> canvasArenaCoordinator.closeArena()
            is ChatUiEvent.SetArenaPrompt -> _uiState.update { it.copy(arena = it.arena.copy(prompt = event.prompt)) }
            is ChatUiEvent.SelectArenaModels -> _uiState.update {
                it.copy(
                    arena = it.arena.copy(
                        providerA = event.providerA,
                        modelA = event.modelA,
                        providerB = event.providerB,
                        modelB = event.modelB,
                    ),
                )
            }
            ChatUiEvent.RunArenaComparison -> canvasArenaCoordinator.runArenaComparison()
            ChatUiEvent.StopArenaComparison -> canvasArenaCoordinator.stopArenaComparison()
            is ChatUiEvent.PickArenaWinner -> canvasArenaCoordinator.pickArenaWinner(event.side)
            ChatUiEvent.DismissResearchPlan -> _uiState.update { it.copy(researchPlan = null) }
            is ChatUiEvent.UpdateResearchPlanQueries -> _uiState.update {
                it.copy(researchPlan = it.researchPlan?.copy(subQueries = event.queries))
            }
            ChatUiEvent.ApproveResearchPlan -> canvasArenaCoordinator.approveResearchPlan()
            is ChatUiEvent.SetBranchTreeOpen -> _uiState.update { it.copy(isBranchTreeOpen = event.open) }
            is ChatUiEvent.ForkFromMessage -> sessionManager.forkSession(
                sourceSessionId = _uiState.value.sessionId ?: "",
                upToMessageId = event.messageId,
            )
            is ChatUiEvent.SetRealtimeVoiceOpen -> _uiState.update {
                it.copy(
                    realtimeVoice = if (event.open) {
                        RealtimeVoiceState(isOpen = true, phase = RealtimeVoicePhase.LISTENING)
                    } else {
                        RealtimeVoiceState(isOpen = false)
                    },
                )
            }
            is ChatUiEvent.UpdateRealtimeVoiceTranscript -> _uiState.update {
                it.copy(realtimeVoice = it.realtimeVoice.copy(liveTranscript = event.transcript))
            }
            is ChatUiEvent.UpdateRealtimeVoiceAmplitude -> _uiState.update {
                it.copy(realtimeVoice = it.realtimeVoice.copy(amplitude = event.amplitude))
            }
            is ChatUiEvent.SendRealtimeVoiceTurn -> canvasArenaCoordinator.sendRealtimeVoiceTurn(event.transcript)
            ChatUiEvent.InterruptRealtimeVoiceTts -> viewModelScope.launch {
                _effects.send(ChatEffect.StopSpeaking)
                _uiState.update {
                    it.copy(
                        realtimeVoice = it.realtimeVoice.copy(
                            phase = if (it.realtimeVoice.isMuted) RealtimeVoicePhase.IDLE else RealtimeVoicePhase.LISTENING,
                        ),
                    )
                }
            }
            ChatUiEvent.ToggleRealtimeVoiceMute -> _uiState.update { st ->
                val nextMuted = !st.realtimeVoice.isMuted
                val nextPhase = when {
                    nextMuted && st.realtimeVoice.phase == RealtimeVoicePhase.LISTENING -> RealtimeVoicePhase.IDLE
                    !nextMuted && st.realtimeVoice.phase == RealtimeVoicePhase.IDLE -> RealtimeVoicePhase.LISTENING
                    else -> st.realtimeVoice.phase
                }
                st.copy(
                    realtimeVoice = st.realtimeVoice.copy(
                        isMuted = nextMuted,
                        phase = nextPhase,
                    ),
                )
            }
            is ChatUiEvent.RunScheduledReminderPrompt -> canvasArenaCoordinator.runScheduledReminderPrompt(
                prompt = event.prompt,
                reminderText = event.reminderText,
            )
        }
    }

    companion object {
        fun factory(
            initialSessionId: String?,
            firebaseBuildEnabled: Boolean,
            chatRepository: ChatRepository,
            settingsRepository: SettingsRepository,
            memoryRepository: MemoryRepository,
            usageRepository: UsageRepository,
            localModelRepository: LocalModelRepository,
            aiGateway: AiGateway,
            webGroundingBridge: WebGroundingBridge? = null,
            appContext: Context? = null,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = ChatViewModel(
                initialSessionId = initialSessionId,
                firebaseBuildEnabled = firebaseBuildEnabled,
                chatRepository = chatRepository,
                settingsRepository = settingsRepository,
                memoryRepository = memoryRepository,
                usageRepository = usageRepository,
                localModelRepository = localModelRepository,
                aiGateway = aiGateway,
                webGroundingBridge = webGroundingBridge,
                appContext = appContext,
            ) as T
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
