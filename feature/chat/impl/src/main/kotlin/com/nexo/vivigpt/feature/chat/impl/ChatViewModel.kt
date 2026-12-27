package com.nexo.vivigpt.feature.chat.impl

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nexo.vivigpt.core.common.ContextHygiene
import com.nexo.vivigpt.core.common.MemoryAutoExtractor
import com.nexo.vivigpt.core.common.ModelPricing
import com.nexo.vivigpt.core.common.SearchPassages
import com.nexo.vivigpt.core.common.SettingsJsonCodecs
import com.nexo.vivigpt.core.common.UserQuoteFormatter
import com.nexo.vivigpt.core.data.ChatRepository
import com.nexo.vivigpt.core.data.LocalModelRepository
import com.nexo.vivigpt.core.data.MemoryRepository
import com.nexo.vivigpt.core.data.SettingsRepository
import com.nexo.vivigpt.core.data.UsageRepository
import com.nexo.vivigpt.core.llm.AiGateway
import com.nexo.vivigpt.core.llm.AiGatewayException
import com.nexo.vivigpt.core.llm.LlmStreamEvent
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.AnswerVersion
import com.nexo.vivigpt.core.model.AppSettingsState
import com.nexo.vivigpt.core.model.ChatAgentProfile
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.ChatTurnMetrics
import com.nexo.vivigpt.core.model.MessageRole
import com.nexo.vivigpt.core.model.PendingAttachment
import com.nexo.vivigpt.core.model.QueueEntry
import com.nexo.vivigpt.core.model.SearchDepth
import com.nexo.vivigpt.core.model.SideQuestionTurn
import com.nexo.vivigpt.core.model.SteeringMode
import com.nexo.vivigpt.core.model.TodoItem
import com.nexo.vivigpt.core.model.TodoStatus
import com.nexo.vivigpt.core.model.TurnActivityStep
import com.nexo.vivigpt.core.model.WebCitation
import com.nexo.vivigpt.feature.web.api.WebGroundingBridge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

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

    private var messagesJob: Job? = null
    private var todosJob: Job? = null
    private var generationJob: Job? = null
    private var sideQuestionJob: Job? = null

    init {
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
                val kiloCatalog = SettingsJsonCodecs.decodeKiloCatalog(settings.kiloCatalogJson)
                val modelsDevMap = SettingsJsonCodecs.decodeModelsDevMap(settings.modelsDevJson)
                val visibilityPrefs = SettingsJsonCodecs.decodeModelVisibility(settings.modelVisibilityJson)
                val chatAgents = SettingsJsonCodecs.decodeChatAgents(settings.chatAgentsJson)
                _uiState.update { state ->
                    state.copy(
                        settings = settings,
                        localModels = localModels,
                        savedAnswers = saved,
                        kiloCatalogModels = kiloCatalog,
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
        observeSession(initialSessionId)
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
            is ChatUiEvent.OpenSession -> observeSession(event.sessionId)
            ChatUiEvent.StartNewChat -> {
                stopGeneration()
                _uiState.update { it.copy(queuedEntries = emptyList()) }
                observeSession(null)
            }
            is ChatUiEvent.ComposerTextChanged -> _uiState.update { it.copy(composerText = event.text) }
            is ChatUiEvent.PrefillPrompt -> _uiState.update { it.copy(composerText = event.text) }
            is ChatUiEvent.SendMessage -> sendPrompt(event.overrideText)
            ChatUiEvent.StopGeneration -> stopGeneration()
            is ChatUiEvent.SelectModel -> selectModel(event.provider, event.modelId)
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
                if (event.open) refreshKiloCatalogIfStale(force = false)
            }
            ChatUiEvent.RefreshKiloCatalog -> refreshKiloCatalogIfStale(force = true)
            is ChatUiEvent.ToggleStarModel -> toggleStarModel(event.modelKey)
            is ChatUiEvent.ToggleHideModel -> toggleHideModel(event.modelKey)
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
            ChatUiEvent.SubmitSideQuestion -> submitSideQuestion()
            ChatUiEvent.StopSideQuestion -> {
                sideQuestionJob?.cancel()
                _uiState.update { st ->
                    st.copy(
                        isSideQuestionLoading = false,
                        sideQuestionTurns = st.sideQuestionTurns.map { t ->
                            if (t.isStreaming) t.copy(isStreaming = false) else t
                        },
                    )
                }
            }
            ChatUiEvent.ClearSideQuestionHistory -> _uiState.update {
                it.copy(sideQuestionTurns = emptyList())
            }
            ChatUiEvent.RequestImprovePrompt -> improveCurrentPrompt()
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
            is ChatUiEvent.NavigateFindMatch -> navigateFindMatch(event.delta)
            is ChatUiEvent.ToggleSaveAnswer -> viewModelScope.launch {
                val sid = _uiState.value.sessionId ?: return@launch
                chatRepository.toggleSaveAnswer(sid, event.message)
            }
            is ChatUiEvent.RegenerateMessage -> regenerateAssistantMessage(event.messageId, overrideSettings = null)
            is ChatUiEvent.OpenRetryWithModel -> _uiState.update { it.copy(retryTargetMessageId = event.messageId) }
            ChatUiEvent.DismissRetryWithModel -> _uiState.update { it.copy(retryTargetMessageId = null) }
            is ChatUiEvent.ExecuteRetryWithModel -> {
                val targetId = _uiState.value.retryTargetMessageId ?: return
                _uiState.update { it.copy(retryTargetMessageId = null) }
                val overrideSettings = _uiState.value.settings.copy(
                    activeProvider = event.provider,
                    activeModelId = event.modelId,
                )
                regenerateAssistantMessage(targetId, overrideSettings = overrideSettings)
            }
            is ChatUiEvent.SwitchAnswerVersion -> switchVersion(event.messageId, event.versionIndex)
            is ChatUiEvent.OpenEditMessage -> _uiState.update { it.copy(editingMessage = event.message) }
            ChatUiEvent.DismissEditMessage -> _uiState.update { it.copy(editingMessage = null) }
            is ChatUiEvent.SubmitEditedMessage -> submitEditedMessage(event.editedText, event.keepAttachments)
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
                    observeSession(null)
                }
            }
            ChatUiEvent.ClearCurrentSession -> {
                stopGeneration()
                _uiState.update { it.copy(queuedEntries = emptyList()) }
                observeSession(null)
            }
            ChatUiEvent.ForkCurrentSession -> _uiState.value.sessionId?.let(::forkSession)
            is ChatUiEvent.ForkSession -> forkSession(event.sessionId)
            is ChatUiEvent.SetSteeringMode -> viewModelScope.launch { settingsRepository.setSteeringMode(event.mode) }
            ChatUiEvent.ClearQueue -> _uiState.update { it.copy(queuedEntries = emptyList()) }
            is ChatUiEvent.RemoveQueuedPrompt -> _uiState.update { state ->
                val list = state.queuedEntries.toMutableList()
                if (event.index in list.indices) list.removeAt(event.index)
                state.copy(queuedEntries = list)
            }
            is ChatUiEvent.SendNowQueued -> sendQueuedImmediately(event.entryId)
            is ChatUiEvent.EditQueuedEntry -> editQueuedEntry(event.entryId)
            is ChatUiEvent.ReorderQueueEntry -> reorderQueueEntry(event.entryId, event.delta)
            ChatUiEvent.CompactCurrentSession -> compactCurrentSession()
            is ChatUiEvent.ToggleContextDialog -> _uiState.update { it.copy(isContextDialogOpen = event.open) }
            is ChatUiEvent.ToggleTodoStatus -> toggleTodoStatus(event.todoId)
            ChatUiEvent.ClearTodos -> viewModelScope.launch {
                _uiState.value.sessionId?.let { chatRepository.saveTodos(it, emptyList()) }
            }
            is ChatUiEvent.SetPreviewCitation -> _uiState.update { it.copy(previewCitation = event.citation) }
            ChatUiEvent.DismissHarnessLimit -> _uiState.update { it.copy(harnessLimitDialog = null) }
            is ChatUiEvent.SetAgentsSheetOpen -> _uiState.update { it.copy(isAgentsSheetOpen = event.open) }
            is ChatUiEvent.SetSourcesLibraryOpen -> _uiState.update { it.copy(isSourcesLibraryOpen = event.open) }
            is ChatUiEvent.SetPersonalizationOpen -> _uiState.update { it.copy(isPersonalizationDialogOpen = event.open) }
            is ChatUiEvent.DeleteMessage -> deleteMessage(event.messageId)
            is ChatUiEvent.RetryUserMessage -> {
                if (!_uiState.value.isGenerating) {
                    val cleanBody = UserQuoteFormatter.displayBody(event.message.text, event.message.quotedText)
                    if (cleanBody.isNotBlank()) {
                        dispatchPromptInternal(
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
            is ChatUiEvent.SaveAgent -> saveAgent(event.profile)
            is ChatUiEvent.DeleteAgent -> deleteAgent(event.agentId)
            is ChatUiEvent.UndoMemoryReceipt -> undoMemoryReceipt(event.messageId, event.memoryId)
            is ChatUiEvent.ReceiveSharedContent -> handleSharedContent(
                text = event.text,
                attachment = event.attachment,
                startNewChat = event.startNewChat,
            )
        }
    }

    private fun deleteMessage(messageId: String) {
        val sid = _uiState.value.sessionId ?: return
        viewModelScope.launch {
            chatRepository.deleteMessage(sid, messageId)
        }
    }

    private fun handleSharedContent(
        text: String,
        attachment: PendingAttachment?,
        startNewChat: Boolean,
    ) {
        if (startNewChat) {
            stopGeneration()
            observeSession(null)
        }
        _uiState.update { state ->
            val updatedAttachments = if (attachment != null) {
                (state.pendingAttachments.filterNot { it.displayName == attachment.displayName } + attachment).takeLast(5)
            } else {
                state.pendingAttachments
            }
            val mergedText = if (text.isNotBlank()) {
                if (state.composerText.isBlank() || startNewChat) text else "${state.composerText}\n\n$text"
            } else {
                state.composerText
            }
            state.copy(
                composerText = mergedText,
                pendingAttachments = updatedAttachments,
                attachedFileNames = updatedAttachments.map { it.displayName },
            )
        }
    }

    private fun selectModel(provider: AiProviderKind, modelId: String) {
        if (!firebaseBuildEnabled && provider == AiProviderKind.GEMINI_FREE_FIREBASE) return
        viewModelScope.launch {
            settingsRepository.setActiveModel(provider, modelId)
            if (provider == AiProviderKind.GEMINI_BYOK) {
                settingsRepository.setGeminiByokModelId(modelId)
            }
            val key = "${provider.name}::$modelId"
            val currentPrefs = _uiState.value.visibilityPrefs
            val nextRecent = (listOf(key) + currentPrefs.recentIds.filterNot { it == key }).take(8)
            settingsRepository.setModelVisibilityJson(
                SettingsJsonCodecs.encodeModelVisibility(currentPrefs.copy(recentIds = nextRecent)),
            )
            _uiState.update { it.copy(isModelPickerOpen = false, harnessLimitDialog = null) }
        }
    }

    private fun toggleStarModel(modelKey: String) {
        viewModelScope.launch {
            val prefs = _uiState.value.visibilityPrefs
            val nextStarred = if (modelKey in prefs.starredIds) prefs.starredIds - modelKey else prefs.starredIds + modelKey
            settingsRepository.setModelVisibilityJson(
                SettingsJsonCodecs.encodeModelVisibility(prefs.copy(starredIds = nextStarred)),
            )
        }
    }

    private fun toggleHideModel(modelKey: String) {
        viewModelScope.launch {
            val prefs = _uiState.value.visibilityPrefs
            val nextHidden = if (modelKey in prefs.hiddenIds) prefs.hiddenIds - modelKey else prefs.hiddenIds + modelKey
            settingsRepository.setModelVisibilityJson(
                SettingsJsonCodecs.encodeModelVisibility(prefs.copy(hiddenIds = nextHidden)),
            )
        }
    }

    private fun refreshKiloCatalogIfStale(force: Boolean) {
        val now = System.currentTimeMillis()
        val settings = _uiState.value.settings
        val kiloStale = now - settings.kiloCatalogUpdatedAtMs > 6 * 3600_000L || settings.kiloCatalogJson == "[]"
        val modelsDevStale = now - settings.modelsDevUpdatedAtMs > 24 * 3600_000L || settings.modelsDevJson == "{}"
        if (!force && !kiloStale && !modelsDevStale) return
        if (_uiState.value.isRefreshingKiloCatalog) return

        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingKiloCatalog = true) }
            if (force || kiloStale) {
                aiGateway.fetchKiloFreeCatalog().onSuccess { list ->
                    settingsRepository.setKiloCatalogCache(SettingsJsonCodecs.encodeKiloCatalog(list), System.currentTimeMillis())
                }.onFailure { err ->
                    if (force) _effects.send(ChatEffect.ShowMessage(err.message ?: "Kilo catalog unavailable"))
                }
            }
            if (force || modelsDevStale) {
                aiGateway.fetchModelsDevCatalog().onSuccess { map ->
                    settingsRepository.setModelsDevCache(SettingsJsonCodecs.encodeModelsDevMap(map), System.currentTimeMillis())
                }
            }
            _uiState.update { it.copy(isRefreshingKiloCatalog = false) }
        }
    }

    private fun saveAgent(profile: ChatAgentProfile) {
        viewModelScope.launch {
            val clean = profile.copy(
                id = profile.id.ifBlank { UUID.randomUUID().toString() },
                name = profile.name.trim().ifBlank { "Custom Agent" },
            )
            val updated = _uiState.value.chatAgents.filterNot { it.id == clean.id } + clean
            settingsRepository.setChatAgentsJson(SettingsJsonCodecs.encodeChatAgents(updated))
            settingsRepository.setActiveAgentId(clean.id)
        }
    }

    private fun deleteAgent(agentId: String) {
        viewModelScope.launch {
            val updated = _uiState.value.chatAgents.filterNot { it.id == agentId }
            settingsRepository.setChatAgentsJson(SettingsJsonCodecs.encodeChatAgents(updated))
            if (_uiState.value.settings.activeAgentId == agentId) {
                settingsRepository.setActiveAgentId("")
            }
        }
    }

    private fun navigateFindMatch(delta: Int) {
        val st = _uiState.value
        val needle = st.findQuery.trim()
        if (needle.isEmpty()) return
        val count = st.messages.count { it.text.contains(needle, ignoreCase = true) }
        if (count <= 0) return
        val next = (st.findMatchIndex + delta).mod(count)
        _uiState.update { it.copy(findMatchIndex = next) }
    }

    private fun observeSession(sessionId: String?) {
        messagesJob?.cancel()
        todosJob?.cancel()
        val matched = chatRepository.sessions.value.firstOrNull { it.id == sessionId }
        _uiState.update {
            it.copy(
                sessionId = sessionId,
                sessionTitle = matched?.title.orEmpty(),
                isPinned = matched?.isPinned ?: false,
                compactionSummary = matched?.compactionSummary.orEmpty(),
                sessionInputTokens = matched?.totalInputTokens ?: 0L,
                sessionOutputTokens = matched?.totalOutputTokens ?: 0L,
                sessionCachedTokens = matched?.totalCachedTokens ?: 0L,
                messages = emptyList(),
                todos = emptyList(),
                isGenerating = false,
                isSearchingWeb = false,
                isFindBarOpen = false,
                findQuery = "",
                findMatchIndex = 0,
            )
        }
        if (sessionId == null) return
        messagesJob = viewModelScope.launch {
            chatRepository.observeMessages(sessionId).collectLatest { list ->
                val isIdle = !_uiState.value.isGenerating && generationJob?.isActive != true
                val sanitizedList = if (isIdle) {
                    val orphans = list.filter { it.isStreaming }
                    if (orphans.isNotEmpty()) {
                        orphans.forEach { stale ->
                            runCatching {
                                chatRepository.updateMessage(
                                    sessionId,
                                    stale.copy(
                                        isStreaming = false,
                                        turnMetrics = (stale.turnMetrics ?: ChatTurnMetrics()).copy(stoppedByUser = true),
                                    ),
                                )
                            }
                        }
                        runCatching { chatRepository.setSessionGenerating(sessionId, false) }
                        list.map { msg ->
                            if (msg.isStreaming) {
                                msg.copy(
                                    isStreaming = false,
                                    turnMetrics = (msg.turnMetrics ?: ChatTurnMetrics()).copy(stoppedByUser = true),
                                )
                            } else {
                                msg
                            }
                        }
                    } else {
                        list
                    }
                } else {
                    list
                }
                _uiState.update { it.copy(messages = sanitizedList) }
            }
        }
        todosJob = viewModelScope.launch {
            chatRepository.observeTodos(sessionId).collectLatest { list ->
                _uiState.update { it.copy(todos = list) }
            }
        }
    }

    private fun sendPrompt(overrideText: String?) {
        val raw = (overrideText ?: _uiState.value.composerText).trim()
        if (raw.isEmpty()) return

        if (handleSlashCommand(raw, overrideText == null)) return

        if (_uiState.value.isGenerating) {
            if (_uiState.value.settings.steeringMode == SteeringMode.AH_AUTO) {
                val attachments = _uiState.value.pendingAttachments
                val quote = _uiState.value.quotedSnippet
                if (overrideText == null) _uiState.update { it.copy(composerText = "") }
                stopGeneration()
                dispatchPromptInternal(raw, customAttachments = attachments, customQuote = quote)
            } else {
                val state = _uiState.value
                val entry = QueueEntry(
                    id = UUID.randomUUID().toString(),
                    prompt = raw,
                    attachments = state.pendingAttachments,
                    quotedText = state.quotedSnippet,
                    createdAtMs = System.currentTimeMillis(),
                )
                _uiState.update {
                    it.copy(
                        composerText = if (overrideText == null) "" else it.composerText,
                        pendingAttachments = if (overrideText == null) emptyList() else it.pendingAttachments,
                        attachedFileNames = if (overrideText == null) emptyList() else it.attachedFileNames,
                        quotedSnippet = if (overrideText == null) null else it.quotedSnippet,
                        queuedEntries = it.queuedEntries + entry,
                    )
                }
            }
            return
        }

        dispatchPromptInternal(raw)
    }

    private fun handleSlashCommand(raw: String, clearComposer: Boolean): Boolean {
        when {
            raw.equals("/btw", ignoreCase = true) || raw.startsWith("/btw ", ignoreCase = true) -> {
                val inlineQ = raw.removePrefix("/btw").trim()
                _uiState.update {
                    it.copy(composerText = "", isSideQuestionOpen = true, sideQuestionInput = inlineQ)
                }
                if (inlineQ.isNotEmpty()) submitSideQuestion()
                return true
            }
            raw.equals("/compact", ignoreCase = true) -> {
                if (clearComposer) _uiState.update { it.copy(composerText = "") }
                compactCurrentSession()
                return true
            }
            raw.startsWith("/autocompact", ignoreCase = true) -> {
                val num = raw.removePrefix("/autocompact").trim().toIntOrNull()
                if (clearComposer) _uiState.update { it.copy(composerText = "") }
                viewModelScope.launch {
                    val threshold = (num ?: 24_000).coerceAtLeast(0)
                    settingsRepository.setAutoCompactTokens(threshold)
                    _effects.send(ChatEffect.ShowMessage("Auto-compact set to $threshold tokens"))
                }
                return true
            }
            raw.equals("/env", ignoreCase = true) || raw.equals("/doctor", ignoreCase = true) -> {
                if (clearComposer) _uiState.update { it.copy(composerText = "") }
                val report = if (raw.equals("/env", ignoreCase = true)) {
                    ChatCommandHelper.buildEnvDiagnosticReport(_uiState.value, webGroundingBridge != null)
                } else {
                    ChatCommandHelper.buildDoctorReport(_uiState.value, webGroundingBridge != null)
                }
                viewModelScope.launch {
                    val sid = ensureSessionExists(raw.lowercase())
                    chatRepository.saveMessage(
                        sid,
                        ChatMessage(
                            id = UUID.randomUUID().toString(),
                            role = MessageRole.ASSISTANT,
                            text = report,
                            modelDisplayName = "ViviGPT Diagnostics",
                            createdAtMs = System.currentTimeMillis(),
                        ),
                    )
                }
                return true
            }
            raw.equals("/agents", ignoreCase = true) -> {
                if (clearComposer) _uiState.update { it.copy(composerText = "") }
                _uiState.update { it.copy(isAgentsSheetOpen = true) }
                return true
            }
            raw.equals("/cost", ignoreCase = true) || raw.equals("/context", ignoreCase = true) -> {
                if (clearComposer) _uiState.update { it.copy(composerText = "") }
                _uiState.update { it.copy(isContextDialogOpen = true) }
                return true
            }
            raw.equals("/clear", ignoreCase = true) -> {
                if (clearComposer) _uiState.update { it.copy(composerText = "") }
                onEvent(ChatUiEvent.ClearCurrentSession)
                return true
            }
            raw.equals("/models", ignoreCase = true) -> {
                if (clearComposer) _uiState.update { it.copy(composerText = "") }
                onEvent(ChatUiEvent.SetModelPickerOpen(true))
                return true
            }
            raw.equals("/improve", ignoreCase = true) -> {
                if (clearComposer) _uiState.update { it.copy(composerText = "") }
                improveCurrentPrompt()
                return true
            }
            raw.startsWith("/remind", ignoreCase = true) -> {
                val reminderRaw = raw.removePrefix("/remind").trim()
                if (reminderRaw.isNotEmpty()) {
                    viewModelScope.launch {
                        val sid = ensureSessionExists(reminderRaw.take(42))
                        val parsed = com.nexo.vivigpt.core.common.ReminderTimeResolver.parseQuickCommand(reminderRaw)
                        if (parsed != null) {
                            val (triggerMs, repeat, cleanText) = parsed
                            val record = com.nexo.vivigpt.core.model.ReminderRecord(
                                id = UUID.randomUUID().toString(),
                                text = cleanText,
                                triggerAtMs = triggerMs,
                                repeat = repeat,
                                enabled = true,
                                sessionId = sid,
                                createdAtMs = System.currentTimeMillis(),
                            )
                            val current = com.nexo.vivigpt.core.common.SettingsJsonCodecs.decodeReminders(
                                _uiState.value.settings.remindersJson,
                            )
                            settingsRepository.setRemindersJson(
                                com.nexo.vivigpt.core.common.SettingsJsonCodecs.encodeReminders(current + record),
                            )
                            appContext?.let { ctx ->
                                com.nexo.vivigpt.core.data.ViviReminderScheduler.schedule(ctx, record)
                            }
                            val updatedTodos = _uiState.value.todos + TodoItem(
                                id = record.id,
                                content = cleanText,
                                status = TodoStatus.PENDING,
                            )
                            chatRepository.saveTodos(sid, updatedTodos)
                            val label = com.nexo.vivigpt.core.common.ReminderTimeResolver.formatTimestamp(triggerMs)
                            _effects.send(ChatEffect.ShowMessage("Reminder scheduled ($label): $cleanText"))
                        }
                    }
                }
                if (clearComposer) _uiState.update { it.copy(composerText = "") }
                return true
            }
            raw.startsWith("/tools", ignoreCase = true) -> {
                val query = raw.removePrefix("/tools").trim()
                viewModelScope.launch {
                    val sid = ensureSessionExists("Tools")
                    val results = com.nexo.vivigpt.core.common.ViviToolCatalog.search(query, limit = 12)
                    val report = buildString {
                        appendLine("## Available Tools (/tools${if (query.isNotEmpty()) " $query" else ""})")
                        results.forEach { t ->
                            val flags = listOfNotNull(
                                "deferred".takeIf { t.deferred },
                                "approval".takeIf { t.requiresApproval },
                                "read-only".takeIf { t.readOnly },
                            ).joinToString(", ")
                            appendLine("- **`${t.name}`** *($flags)* — ${t.summary}")
                        }
                    }
                    chatRepository.saveMessage(
                        sid,
                        ChatMessage(
                            id = UUID.randomUUID().toString(),
                            role = MessageRole.ASSISTANT,
                            text = report,
                            modelDisplayName = "ViviGPT Tools",
                            createdAtMs = System.currentTimeMillis(),
                        ),
                    )
                }
                if (clearComposer) _uiState.update { it.copy(composerText = "") }
                return true
            }
            raw.startsWith("/recall", ignoreCase = true) -> {
                val query = raw.removePrefix("/recall").trim()
                viewModelScope.launch {
                    val sid = ensureSessionExists("Chat Recall")
                    val hits = com.nexo.vivigpt.core.common.ChatRecallEngine.rankSessions(
                        query = query,
                        sessions = chatRepository.sessions.value,
                        limit = 8,
                    )
                    val report = buildString {
                        appendLine("## Chat Recall (/recall $query)")
                        if (hits.isEmpty()) {
                            appendLine("No matching conversations found.")
                        } else {
                            hits.forEach { hit ->
                                appendLine("- **${hit.sessionTitle}** — ${hit.snippet}")
                            }
                        }
                    }
                    chatRepository.saveMessage(
                        sid,
                        ChatMessage(
                            id = UUID.randomUUID().toString(),
                            role = MessageRole.ASSISTANT,
                            text = report,
                            modelDisplayName = "ViviGPT Recall",
                            createdAtMs = System.currentTimeMillis(),
                        ),
                    )
                }
                if (clearComposer) _uiState.update { it.copy(composerText = "") }
                return true
            }
            raw.startsWith("/alarm", ignoreCase = true) -> {
                val body = raw.removePrefix("/alarm").trim()
                val match = Regex("""^(\d{1,2}):(\d{2})(?:\s+(.+))?$""").find(body)
                viewModelScope.launch {
                    val ctx = appContext
                    if (ctx == null || match == null) {
                        _effects.send(ChatEffect.ShowMessage("Usage: /alarm HH:MM [label]"))
                    } else {
                        val h = match.groupValues[1].toInt()
                        val m = match.groupValues[2].toInt()
                        val label = match.groupValues[3].trim().ifBlank { "ViviGPT" }
                        val ok = com.nexo.vivigpt.core.data.ViviClockIntents.setAlarm(ctx, h, m, label)
                        _effects.send(ChatEffect.ShowMessage(if (ok) "Opening Clock alarm %02d:%02d".format(h, m) else "Clock app unavailable"))
                    }
                }
                if (clearComposer) _uiState.update { it.copy(composerText = "") }
                return true
            }
            raw.startsWith("/timer", ignoreCase = true) -> {
                val mins = raw.removePrefix("/timer").trim().split(' ').firstOrNull()?.toIntOrNull()
                viewModelScope.launch {
                    val ctx = appContext
                    if (ctx == null || mins == null || mins <= 0) {
                        _effects.send(ChatEffect.ShowMessage("Usage: /timer <minutes>"))
                    } else {
                        val ok = com.nexo.vivigpt.core.data.ViviClockIntents.setTimer(ctx, mins * 60, "ViviGPT Timer")
                        _effects.send(ChatEffect.ShowMessage(if (ok) "Opening Clock timer (${mins}m)" else "Clock app unavailable"))
                    }
                }
                if (clearComposer) _uiState.update { it.copy(composerText = "") }
                return true
            }
            raw.startsWith("/plan", ignoreCase = true) || raw.startsWith("/goal", ignoreCase = true) -> {
                val isGoal = raw.startsWith("/goal", ignoreCase = true)
                val body = raw.removePrefix(if (isGoal) "/goal" else "/plan").trim()
                    .ifBlank { if (isGoal) "Set clear session goals" else "Break down next steps" }
                viewModelScope.launch {
                    val sid = ensureSessionExists(body.take(42))
                    val steps = listOf(
                        TodoItem(UUID.randomUUID().toString(), body, TodoStatus.IN_PROGRESS),
                        TodoItem(UUID.randomUUID().toString(), "Verify key facts & trade-offs", TodoStatus.PENDING),
                        TodoItem(UUID.randomUUID().toString(), "Finalize concise summary", TodoStatus.PENDING),
                    )
                    chatRepository.saveTodos(sid, steps)
                }
                if (clearComposer) _uiState.update { it.copy(composerText = "") }
                dispatchPromptInternal(
                    if (isGoal) "Help me achieve this goal with a focused checklist:\n$body"
                    else "Create a clear, step-by-step action plan for:\n$body",
                )
                return true
            }
            else -> return false
        }
    }

    private fun sendQueuedImmediately(entryId: String) {
        val entry = _uiState.value.queuedEntries.firstOrNull { it.id == entryId } ?: return
        _uiState.update { state ->
            state.copy(queuedEntries = state.queuedEntries.filterNot { it.id == entryId })
        }
        stopGeneration()
        dispatchPromptInternal(
            raw = entry.prompt,
            customAttachments = entry.attachments,
            customQuote = entry.quotedText,
        )
    }

    private fun editQueuedEntry(entryId: String) {
        val entry = _uiState.value.queuedEntries.firstOrNull { it.id == entryId } ?: return
        _uiState.update { state ->
            state.copy(
                queuedEntries = state.queuedEntries.filterNot { it.id == entryId },
                composerText = entry.prompt,
                pendingAttachments = entry.attachments,
                attachedFileNames = entry.attachments.map { it.displayName },
                quotedSnippet = entry.quotedText,
            )
        }
    }

    private fun reorderQueueEntry(entryId: String, delta: Int) {
        _uiState.update { state ->
            val list = state.queuedEntries.toMutableList()
            val idx = list.indexOfFirst { it.id == entryId }
            val targetIdx = (idx + delta).coerceIn(0, list.lastIndex.coerceAtLeast(0))
            if (idx >= 0 && idx != targetIdx) {
                val moved = list.removeAt(idx)
                list.add(targetIdx, moved)
            }
            state.copy(queuedEntries = list)
        }
    }

    private fun submitEditedMessage(editedText: String, keepAttachments: Boolean) {
        val target = _uiState.value.editingMessage ?: return
        val clean = editedText.trim()
        _uiState.update { it.copy(editingMessage = null) }
        if (clean.isEmpty()) return
        val keptNames = if (keepAttachments) target.attachments else emptyList()
        _uiState.update { it.copy(attachedFileNames = keptNames) }
        dispatchPromptInternal(raw = clean, customQuote = target.quotedText)
    }

    private suspend fun ensureSessionExists(titleHint: String): String {
        val existing = _uiState.value.sessionId
        if (existing != null) return existing
        val created = chatRepository.createSession(
            title = titleHint.take(42).ifBlank { "New Chat" },
            provider = _uiState.value.settings.activeProvider,
        )
        observeSession(created)
        return created
    }

    private fun dispatchPromptInternal(
        raw: String,
        customAttachments: List<PendingAttachment>? = null,
        customQuote: String? = null,
    ) {
        val state = _uiState.value
        val quote = customQuote ?: state.quotedSnippet
        val pendingPayloads = customAttachments ?: state.pendingAttachments
        val attachments = pendingPayloads.map { it.displayName }.ifEmpty { state.attachedFileNames }
        val effectivePrompt = buildString {
            if (!quote.isNullOrBlank()) append("> ").append(quote.replace("\n", "\n> ")).append("\n\n")
            append(raw)
        }

        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            val sid = state.sessionId ?: chatRepository.createSession(
                title = raw.take(42),
                provider = state.settings.activeProvider,
            ).also { observeSession(it) }

            var savedMemReceiptText: String? = null
            var savedMemReceiptId: String? = null
            if (state.settings.memoryEnabled) {
                val extracted = MemoryAutoExtractor.extract(raw)
                if (extracted != null) {
                    val inserted = memoryRepository.addMemory(extracted.content, extracted.category)
                    if (inserted != null) {
                        savedMemReceiptText = inserted.content
                        savedMemReceiptId = inserted.id
                    }
                }
                val usedIds = memoryRepository.memories.value
                    .filter { it.consolidatedInto == null }
                    .take(10)
                    .map { it.id }
                if (usedIds.isNotEmpty()) memoryRepository.recordMemoryUsage(usedIds)
            }

            // Auto-compact if explicit token threshold or default char threshold exceeded
            val estHistoryTokens = state.messages.sumOf { ContextHygiene.estimateTokenCount(it.text, it.attachments.size) }
            val hitCustomThreshold = state.settings.autoCompactTokens > 0 && estHistoryTokens >= state.settings.autoCompactTokens
            val hitDefaultThreshold = state.messages.size >= 14 && state.messages.sumOf { it.text.length } >= 24_000
            if ((hitCustomThreshold || hitDefaultThreshold) && state.compactionSummary.isBlank() && state.messages.size >= 4) {
                val autoSummary = ChatCommandHelper.buildHeuristicSummary(state.compactionSummary, state.messages)
                if (autoSummary.isNotBlank()) {
                    chatRepository.setCompactionSummary(sid, autoSummary)
                    _uiState.update { it.copy(compactionSummary = autoSummary) }
                    _effects.send(ChatEffect.ShowMessage("Context auto-compacted to stay within limits"))
                }
            }

            val attachmentFiles = pendingPayloads
                .filter { it.isImage && it.localPath.isNotBlank() }
                .associate { it.displayName to it.localPath }
            val userMsg = ChatMessage(
                id = UUID.randomUUID().toString(),
                role = MessageRole.USER,
                text = effectivePrompt,
                quotedText = quote,
                attachments = attachments,
                createdAtMs = System.currentTimeMillis(),
                memoryReceiptText = savedMemReceiptText,
                memoryReceiptId = savedMemReceiptId,
                turnMetrics = if (attachmentFiles.isNotEmpty()) {
                    ChatTurnMetrics(attachmentLocalFiles = attachmentFiles)
                } else {
                    null
                },
            )
            val assistantMsgId = UUID.randomUUID().toString()
            val placeholderAssistant = ChatMessage(
                id = assistantMsgId,
                role = MessageRole.ASSISTANT,
                text = "",
                isStreaming = true,
                modelDisplayName = state.activeModelLabel,
                createdAtMs = System.currentTimeMillis(),
            )

            _uiState.update {
                it.copy(
                    composerText = if (customAttachments == null) "" else it.composerText,
                    quotedSnippet = null,
                    attachedFileNames = emptyList(),
                    pendingAttachments = emptyList(),
                    isGenerating = true,
                )
            }
            // Clear any previously stuck streaming placeholders in this session before starting a new turn.
            val staleStreaming = state.messages.filter { it.isStreaming }
            staleStreaming.forEach { stale ->
                runCatching {
                    chatRepository.updateMessage(
                        sid,
                        stale.copy(
                            isStreaming = false,
                            turnMetrics = (stale.turnMetrics ?: ChatTurnMetrics()).copy(stoppedByUser = true),
                        ),
                    )
                }
            }
            chatRepository.saveMessage(sid, userMsg)
            chatRepository.saveMessage(sid, placeholderAssistant)
            chatRepository.setSessionGenerating(sid, true)

            streamIntoAssistantMessage(
                sessionId = sid,
                assistantMessage = placeholderAssistant,
                history = state.messages,
                prompt = effectivePrompt,
                attachments = pendingPayloads,
            )
        }
    }

    private fun undoMemoryReceipt(messageId: String, memoryId: String) {
        val sid = _uiState.value.sessionId ?: return
        viewModelScope.launch {
            memoryRepository.deleteMemory(memoryId)
            val msg = _uiState.value.messages.firstOrNull { it.id == messageId } ?: return@launch
            chatRepository.updateMessage(sid, msg.copy(memoryReceiptText = null, memoryReceiptId = null))
        }
    }

    private fun regenerateAssistantMessage(messageId: String, overrideSettings: AppSettingsState?) {
        val state = _uiState.value
        val sid = state.sessionId ?: return
        if (state.isGenerating) return
        val snapshot = state.messages.toList()
        val index = snapshot.indexOfFirst { it.id == messageId }
        if (index <= 0 || index >= snapshot.size) return
        val prevUserIndex = snapshot.take(index).indexOfLast { it.role == MessageRole.USER }
        if (prevUserIndex < 0) return
        val previousUser = snapshot[prevUserIndex]
        val priorHistory = snapshot.take(prevUserIndex).toList()
        val target = snapshot[index]
        val existingVersions = if (target.versions.isEmpty() && !target.isError && target.text.isNotBlank()) {
            listOf(
                AnswerVersion(
                    id = UUID.randomUUID().toString(),
                    text = target.text,
                    reasoningText = target.reasoningText,
                    reasoningDurationMs = target.reasoningDurationMs,
                    citations = target.citations,
                    modelDisplayName = target.modelDisplayName,
                    createdAtMs = target.createdAtMs,
                ),
            )
        } else {
            target.versions
        }

        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            _uiState.update { it.copy(isGenerating = true, liveStatusText = "Connecting...") }
            val labelOverride = overrideSettings?.activeModelId ?: state.activeModelLabel
            val streamingCopy = target.copy(
                text = "",
                reasoningText = "",
                isStreaming = true,
                isError = false,
                versions = existingVersions,
                modelDisplayName = labelOverride,
                turnMetrics = null,
            )
            try {
                chatRepository.setSessionGenerating(sid, true)
                chatRepository.updateMessage(sid, streamingCopy)
                streamIntoAssistantMessage(
                    sessionId = sid,
                    assistantMessage = streamingCopy,
                    history = priorHistory,
                    prompt = previousUser.text,
                    appendAsNewVersion = true,
                    settingsOverride = overrideSettings,
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                runCatching {
                    chatRepository.updateMessage(
                        sid,
                        streamingCopy.copy(
                            text = mapGatewayError(e),
                            isStreaming = false,
                            isError = true,
                            turnMetrics = ChatTurnMetrics(
                                modelUsed = labelOverride,
                                provider = (overrideSettings ?: state.settings).activeProvider,
                                rawErrorDetail = buildRawErrorDetail(e),
                            ),
                        ),
                    )
                    chatRepository.setSessionGenerating(sid, false)
                }
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        isSearchingWeb = false,
                        liveStatusText = null,
                        turnActivitySteps = emptyList(),
                        activeTurnStartedAtMs = 0L,
                    )
                }
            }
        }
    }

    private suspend fun streamIntoAssistantMessage(
        sessionId: String,
        assistantMessage: ChatMessage,
        history: List<ChatMessage>,
        prompt: String,
        appendAsNewVersion: Boolean = false,
        attachments: List<PendingAttachment> = emptyList(),
        settingsOverride: AppSettingsState? = null,
    ) {
        val startedMs = System.currentTimeMillis()
        val settings = settingsOverride ?: _uiState.value.settings
        val modelsDevMap = _uiState.value.modelsDevMap
        val buffer = StringBuilder()
        val reasoningBuffer = StringBuilder()
        var citations: List<WebCitation> = emptyList()
        var deepReadExcerpts = ""
        var wasCancelled = false
        val activitySteps = mutableListOf<TurnActivityStep>()

        fun pushActivity(statusText: String?) {
            _uiState.update {
                it.copy(
                    liveStatusText = statusText,
                    turnActivitySteps = activitySteps.toList(),
                    activeTurnStartedAtMs = startedMs,
                )
            }
        }

        ChatGenerationService.start(appContext, assistantMessage.modelDisplayName)
        pushActivity("Connecting...")

        try {
            val isOffline = settings.activeProvider == AiProviderKind.LOCAL_GGUF
            val isExplicitWebFollowUp = ChatCommandHelper.isFollowUpSearchCommand(prompt)
            val shouldSearchWeb = webGroundingBridge != null && if (isOffline) {
                settings.allowWebSearchOnOfflineModels && settings.offlineWebSearchToggleInChat
            } else {
                when (settings.searchDepth) {
                    SearchDepth.OFF -> false
                    SearchDepth.AUTO -> isExplicitWebFollowUp || ChatCommandHelper.shouldAutoSearchWeb(prompt)
                    else -> true
                }
            }
            if (shouldSearchWeb) {
                _uiState.update { it.copy(isSearchingWeb = true) }
                val effectiveDepth = if (settings.searchDepth == SearchDepth.OFF) {
                    SearchDepth.AUTO
                } else {
                    settings.searchDepth
                }
                val promptUrls = ChatCommandHelper.extractUrls(prompt)
                val searchQuery = ChatCommandHelper.resolveWebSearchQuery(prompt, history, isExplicitWebFollowUp)
                    .replace(Regex("""https?://\S+"""), " ")
                    .trim()
                    .ifBlank { prompt }
                activitySteps += TurnActivityStep(
                    label = "Searching web",
                    detail = searchQuery.take(64),
                    done = false,
                )
                pushActivity("Searching web...")
                val providerApiKey = settings.searchApiKeysByProvider[settings.searchProvider]
                    ?.takeIf { it.isNotBlank() } ?: settings.searchApiKey
                val primaryResults = webGroundingBridge?.search(
                    query = searchQuery.take(240),
                    depth = effectiveDepth,
                    providerId = settings.searchProvider,
                    apiKey = providerApiKey,
                )?.getOrNull().orEmpty()
                // Fallback to keyless multi-engine search if a keyed provider fails or returns empty.
                val searchResults = if (primaryResults.isNotEmpty() || settings.searchProvider.equals("keyless", ignoreCase = true)) {
                    primaryResults
                } else {
                    webGroundingBridge?.search(
                        query = searchQuery.take(240),
                        depth = effectiveDepth,
                        providerId = "keyless",
                        apiKey = "",
                    )?.getOrNull().orEmpty()
                }
                val directCitations = promptUrls.map { url ->
                    val domain = runCatching { java.net.URI(url).host.orEmpty().removePrefix("www.") }.getOrDefault(url)
                    WebCitation(title = domain, url = url, domain = domain, snippet = "Direct URL provided by user")
                }
                citations = (directCitations + searchResults).distinctBy { it.url.trimEnd('/').lowercase() }
                activitySteps[activitySteps.lastIndex] = activitySteps.last().copy(
                    done = true,
                    detail = if (citations.isNotEmpty()) "${citations.size} sources found" else "No external results",
                )
                pushActivity(if (citations.isNotEmpty()) "Found ${citations.size} sources" else "Analyzing...")

                if (citations.isNotEmpty()) {
                    val fetchCount = when (effectiveDepth) {
                        SearchDepth.MAX_RESEARCH -> 4
                        SearchDepth.DEEP_RESEARCH, SearchDepth.DEEP -> 3
                        else -> 2
                    }
                    val tavilyKey = settings.searchApiKeysByProvider["tavily"] ?: settings.searchApiKey
                    activitySteps += TurnActivityStep(
                        label = "Reading sources",
                        detail = "Top $fetchCount pages",
                        done = false,
                    )
                    pushActivity("Reading $fetchCount sources...")
                    val targets = citations.take(fetchCount)
                    val excerpts = coroutineScope {
                        targets.mapIndexed { idx, source ->
                            async {
                                val pageText = withTimeoutOrNull(6_500L) {
                                    webGroundingBridge?.fetchPage(source.url, tavilyExtractKey = tavilyKey)?.getOrNull()
                                }.orEmpty()
                                if (pageText.isBlank()) return@async null
                                val paragraphs = pageText.split(Regex("\\n{2,}|\\n"))
                                    .map { it.trim() }
                                    .filter { it.length > 40 }
                                val passage = if (paragraphs.isNotEmpty()) {
                                    SearchPassages.topPassages(prompt, paragraphs, limit = 4)
                                        .joinToString("\n")
                                        .take(1_400)
                                } else {
                                    pageText.take(1_000)
                                }
                                "[Source ${idx + 1} full read: ${source.domain} — ${source.url}]\n$passage"
                            }
                        }.awaitAll().filterNotNull()
                    }
                    activitySteps[activitySteps.lastIndex] = activitySteps.last().copy(
                        done = true,
                        detail = "${excerpts.size} pages digested",
                    )
                    deepReadExcerpts = excerpts.joinToString("\n\n")
                }
                _uiState.update { it.copy(isSearchingWeb = false) }
            }

            activitySteps += TurnActivityStep(
                label = "Generating with ${assistantMessage.modelDisplayName}",
                detail = "",
                done = false,
            )
            pushActivity("Thinking...")

            val systemInstruction = ChatCommandHelper.buildSystemInstruction(
                state = _uiState.value,
                memoryRepository = memoryRepository,
            )
            val dynamicContext = ChatCommandHelper.buildTurnDynamicContext(
                state = _uiState.value,
                memoryRepository = memoryRepository,
                citations = citations,
                deepReadExcerpts = deepReadExcerpts,
            )
            val outgoingPrompt = if (dynamicContext.isNotBlank()) {
                "$dynamicContext\n\nUser request:\n$prompt"
            } else {
                prompt
            }

            var writingPhaseAnnounced = false
            aiGateway.streamChat(
                history = history,
                userPrompt = outgoingPrompt,
                systemInstruction = systemInstruction,
                settings = settings,
                attachments = attachments,
                sessionSeed = sessionId,
            ).collect { event ->
                when (event) {
                    is LlmStreamEvent.ReasoningDelta -> {
                        reasoningBuffer.append(event.textChunk)
                        if (!writingPhaseAnnounced) {
                            pushActivity("Thinking...")
                        }
                        chatRepository.updateMessage(
                            sessionId,
                            assistantMessage.copy(
                                text = buffer.toString(),
                                reasoningText = reasoningBuffer.toString(),
                                citations = citations,
                                isStreaming = true,
                            ),
                        )
                    }
                    is LlmStreamEvent.Delta -> {
                        buffer.append(event.textChunk)
                        if (!writingPhaseAnnounced) {
                            writingPhaseAnnounced = true
                            pushActivity("Writing response...")
                        }
                        chatRepository.updateMessage(
                            sessionId,
                            assistantMessage.copy(
                                text = buffer.toString(),
                                reasoningText = reasoningBuffer.toString(),
                                citations = citations,
                                isStreaming = true,
                            ),
                        )
                    }
                    is LlmStreamEvent.Completed -> {
                        val completedAt = System.currentTimeMillis()
                        val elapsed = (completedAt - startedMs).coerceAtLeast(300L)
                        val finalReasoning = event.reasoningText.ifBlank { reasoningBuffer.toString() }
                        val finalizedSteps = activitySteps.map { step ->
                            if (step.done) step else step.copy(done = true)
                        }
                        val newVersion = AnswerVersion(
                            id = UUID.randomUUID().toString(),
                            text = event.fullText,
                            reasoningText = finalReasoning,
                            reasoningDurationMs = elapsed,
                            citations = citations,
                            modelDisplayName = event.modelUsed,
                            createdAtMs = completedAt,
                        )
                        val updatedVersions = if (appendAsNewVersion) assistantMessage.versions + newVersion else listOf(newVersion)
                        val turnMetrics = ChatTurnMetrics(
                            inputTokens = event.inputTokens,
                            outputTokens = event.outputTokens,
                            cachedTokens = event.cachedTokens,
                            cacheWriteTokens = event.cacheWriteTokens,
                            cacheReported = event.cacheReported,
                            isDeepSeekOffPeak = "deepseek" in event.modelUsed.lowercase() && ModelPricing.isDeepSeekOffPeakUtc(completedAt),
                            elapsedMs = elapsed,
                            modelUsed = event.modelUsed,
                            provider = settings.activeProvider,
                            estimatedCostUsd = ModelPricing.estimateTurnCostUsd(
                                modelId = event.modelUsed,
                                provider = settings.activeProvider,
                                inputTokens = event.inputTokens,
                                outputTokens = event.outputTokens,
                                cachedTokens = event.cachedTokens,
                                cacheWriteTokens = event.cacheWriteTokens,
                                epochMs = completedAt,
                                dynamicOverrides = modelsDevMap,
                            ),
                            fallbackModelUsed = event.fallbackModelUsed,
                            reasoningTokens = event.reasoningTokens.takeIf { it > 0L }
                                ?: ContextHygiene.estimateTokenCount(finalReasoning, 0),
                            activitySteps = finalizedSteps,
                        )
                        chatRepository.updateMessage(
                            sessionId,
                            assistantMessage.copy(
                                text = event.fullText,
                                reasoningText = finalReasoning,
                                reasoningDurationMs = elapsed,
                                citations = citations,
                                isStreaming = false,
                                isError = false,
                                modelDisplayName = event.modelUsed,
                                versions = updatedVersions,
                                activeVersionIndex = updatedVersions.lastIndex.coerceAtLeast(0),
                                turnMetrics = turnMetrics,
                            ),
                        )
                        chatRepository.addSessionTokens(sessionId, event.inputTokens, event.outputTokens, event.cachedTokens)
                        usageRepository.recordUsage(
                            provider = settings.activeProvider,
                            modelId = event.modelUsed,
                            inputTokens = event.inputTokens,
                            outputTokens = event.outputTokens,
                            cachedTokens = event.cachedTokens,
                            cacheWriteTokens = event.cacheWriteTokens,
                            cacheReported = event.cacheReported,
                            sessionId = sessionId,
                        )
                    }
                }
            }
        } catch (ce: CancellationException) {
            wasCancelled = true
            val partial = buffer.toString()
            val elapsed = (System.currentTimeMillis() - startedMs).coerceAtLeast(300L)
            val interruptedSteps = activitySteps.mapIndexed { idx, step ->
                if (!step.done && idx == activitySteps.lastIndex) step.copy(detail = "Stopped by user") else step
            }
            withContext(NonCancellable) {
                chatRepository.updateMessage(
                    sessionId,
                    assistantMessage.copy(
                        text = partial.ifBlank { assistantMessage.text },
                        reasoningText = reasoningBuffer.toString(),
                        reasoningDurationMs = elapsed,
                        citations = citations,
                        isStreaming = false,
                        turnMetrics = ChatTurnMetrics(
                            elapsedMs = elapsed,
                            modelUsed = assistantMessage.modelDisplayName,
                            provider = settings.activeProvider,
                            stoppedByUser = true,
                            reasoningTokens = ContextHygiene.estimateTokenCount(reasoningBuffer.toString(), 0),
                            activitySteps = interruptedSteps,
                        ),
                    ),
                )
            }
            throw ce
        } catch (e: Exception) {
            if (e is AiGatewayException && e.code == AiGatewayException.ErrorCode.HARNESS_FREE_LIMIT && e.harnessLimitInfo != null) {
                _uiState.update { it.copy(harnessLimitDialog = e.harnessLimitInfo) }
            }
            val rawDetail = buildRawErrorDetail(e)
            val errSteps = activitySteps.mapIndexed { idx, step ->
                if (!step.done && idx == activitySteps.lastIndex) step.copy(done = true, isError = true) else step
            }
            withContext(NonCancellable) {
                runCatching {
                    chatRepository.updateMessage(
                        sessionId,
                        assistantMessage.copy(
                            text = mapGatewayError(e),
                            reasoningText = reasoningBuffer.toString(),
                            citations = citations,
                            isStreaming = false,
                            isError = true,
                            turnMetrics = ChatTurnMetrics(
                                elapsedMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(100L),
                                modelUsed = assistantMessage.modelDisplayName,
                                provider = settings.activeProvider,
                                rawErrorDetail = rawDetail,
                                activitySteps = errSteps,
                            ),
                        ),
                    )
                }
            }
        } finally {
            ChatGenerationService.stop(appContext)
            var nextEntry: QueueEntry? = null
            withContext(NonCancellable) {
                chatRepository.setSessionGenerating(sessionId, false)
            }
            _uiState.update { state ->
                val remaining = if (!wasCancelled && state.queuedEntries.isNotEmpty() && state.sessionId == sessionId) {
                    nextEntry = state.queuedEntries.first()
                    state.queuedEntries.drop(1)
                } else {
                    state.queuedEntries
                }
                state.copy(
                    isGenerating = false,
                    isSearchingWeb = false,
                    liveStatusText = null,
                    turnActivitySteps = emptyList(),
                    activeTurnStartedAtMs = 0L,
                    queuedEntries = remaining,
                )
            }
            nextEntry?.let { entry ->
                dispatchPromptInternal(entry.prompt, customAttachments = entry.attachments, customQuote = entry.quotedText)
            }
        }
    }

    private fun switchVersion(messageId: String, versionIndex: Int) {
        val sid = _uiState.value.sessionId ?: return
        val msg = _uiState.value.messages.firstOrNull { it.id == messageId } ?: return
        val target = msg.versions.getOrNull(versionIndex) ?: return
        viewModelScope.launch {
            chatRepository.updateMessage(
                sid,
                msg.copy(
                    text = target.text,
                    reasoningText = target.reasoningText,
                    reasoningDurationMs = target.reasoningDurationMs,
                    citations = target.citations,
                    modelDisplayName = target.modelDisplayName,
                    activeVersionIndex = versionIndex,
                ),
            )
        }
    }

    private fun forkSession(sourceSessionId: String) {
        viewModelScope.launch {
            val sourceMeta = chatRepository.sessions.value.firstOrNull { it.id == sourceSessionId }
            val sourceMessages = chatRepository.observeMessages(sourceSessionId).first()
            val newTitle = "${sourceMeta?.title ?: "Chat"} (Fork)".take(60)
            val newId = chatRepository.createSession(newTitle, sourceMeta?.provider ?: _uiState.value.settings.activeProvider)
            sourceMessages.forEach { msg ->
                chatRepository.saveMessage(newId, msg.copy(id = UUID.randomUUID().toString(), isStreaming = false, isSaved = false))
            }
            if (!sourceMeta?.compactionSummary.isNullOrBlank()) {
                chatRepository.setCompactionSummary(newId, sourceMeta?.compactionSummary.orEmpty())
            }
            observeSession(newId)
            _effects.send(ChatEffect.ShowMessage("Forked: $newTitle"))
        }
    }

    private fun compactCurrentSession() {
        val state = _uiState.value
        val sid = state.sessionId ?: return
        if (state.messages.size < 4) {
            viewModelScope.launch { _effects.send(ChatEffect.ShowMessage("Need at least 4 messages to compact.")) }
            return
        }
        viewModelScope.launch {
            val heuristic = ChatCommandHelper.buildHeuristicSummary(state.compactionSummary, state.messages)
            val transcript = state.messages.take((state.messages.size - 2).coerceAtLeast(2)).joinToString("\n") { msg ->
                val role = if (msg.role == MessageRole.USER) "User" else "Assistant"
                "$role: ${msg.text.replace('\n', ' ').take(400)}"
            }.take(6000)
            val summaryBuffer = StringBuilder()
            val summary = runCatching {
                aiGateway.streamChat(
                    history = emptyList(),
                    userPrompt = "Summarize key facts, decisions, user preferences, and open questions in 4-6 concise bullets:\n\n$transcript",
                    systemInstruction = "Output only concise summary bullets in the conversation's primary language.",
                    settings = state.settings,
                    sessionSeed = sid,
                ).collect { ev ->
                    when (ev) {
                        is LlmStreamEvent.Delta -> summaryBuffer.append(ev.textChunk)
                        is LlmStreamEvent.Completed -> {
                            summaryBuffer.clear()
                            summaryBuffer.append(ev.fullText)
                        }
                        is LlmStreamEvent.ReasoningDelta -> Unit
                    }
                }
                summaryBuffer.toString().trim().take(2000)
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: heuristic

            chatRepository.setCompactionSummary(sid, summary)
            _uiState.update { it.copy(compactionSummary = summary) }
            _effects.send(ChatEffect.ShowMessage("Conversation compacted into summary memory."))
        }
    }

    private fun toggleTodoStatus(todoId: String) {
        val sid = _uiState.value.sessionId ?: return
        val updated = _uiState.value.todos.map { item ->
            if (item.id != todoId) item
            else item.copy(
                status = when (item.status) {
                    TodoStatus.PENDING -> TodoStatus.IN_PROGRESS
                    TodoStatus.IN_PROGRESS -> TodoStatus.COMPLETED
                    TodoStatus.COMPLETED -> TodoStatus.PENDING
                },
            )
        }
        viewModelScope.launch { chatRepository.saveTodos(sid, updated) }
    }

    private fun stopGeneration() {
        val runningJob = generationJob
        generationJob = null
        val sid = _uiState.value.sessionId
        val streamingIds = _uiState.value.messages.filter { it.isStreaming }.map { it.id }.toSet()
        runningJob?.cancel()
        ChatGenerationService.stop(appContext)
        _uiState.update { state ->
            state.copy(
                isGenerating = false,
                isSearchingWeb = false,
                liveStatusText = null,
                turnActivitySteps = emptyList(),
                activeTurnStartedAtMs = 0L,
                messages = state.messages.map {
                    if (it.isStreaming || it.id in streamingIds) {
                        it.copy(
                            isStreaming = false,
                            turnMetrics = (it.turnMetrics ?: ChatTurnMetrics()).copy(stoppedByUser = true),
                        )
                    } else {
                        it
                    }
                },
            )
        }
        // Immediately persist stopped state to Room without blocking on network socket teardown.
        viewModelScope.launch {
            if (sid != null) {
                val nowStreaming = runCatching {
                    chatRepository.observeMessages(sid).first().filter { it.isStreaming || it.id in streamingIds }
                }.getOrDefault(emptyList())
                nowStreaming.forEach {
                    runCatching {
                        chatRepository.updateMessage(
                            sid,
                            it.copy(
                                isStreaming = false,
                                turnMetrics = (it.turnMetrics ?: ChatTurnMetrics()).copy(stoppedByUser = true),
                            ),
                        )
                    }
                }
                chatRepository.setSessionGenerating(sid, false)
            }
            // Sweep again once the cancelled job finishes winding down.
            runCatching { runningJob?.join() }
            if (sid != null) {
                val leftover = runCatching {
                    chatRepository.observeMessages(sid).first().filter { it.isStreaming }
                }.getOrDefault(emptyList())
                leftover.forEach {
                    runCatching {
                        chatRepository.updateMessage(
                            sid,
                            it.copy(
                                isStreaming = false,
                                turnMetrics = (it.turnMetrics ?: ChatTurnMetrics()).copy(stoppedByUser = true),
                            ),
                        )
                    }
                }
                chatRepository.setSessionGenerating(sid, false)
            }
        }
    }

    private fun submitSideQuestion() {
        val question = _uiState.value.sideQuestionInput.trim()
        if (question.isEmpty() || _uiState.value.isSideQuestionLoading) return
        sideQuestionJob?.cancel()
        val warmPrefix = _uiState.value.messages.isNotEmpty()
        val userTurn = SideQuestionTurn(
            id = UUID.randomUUID().toString(),
            role = MessageRole.USER,
            text = question,
            createdAtMs = System.currentTimeMillis(),
        )
        val assistantId = UUID.randomUUID().toString()
        val assistantPlaceholder = SideQuestionTurn(
            id = assistantId,
            role = MessageRole.ASSISTANT,
            text = "",
            isStreaming = true,
            warmPrefixCached = warmPrefix,
            createdAtMs = System.currentTimeMillis(),
        )
        val priorHistory = _uiState.value.messages.takeLast(8) + _uiState.value.sideQuestionTurns.map { t ->
            ChatMessage(id = t.id, role = t.role, text = t.text, createdAtMs = t.createdAtMs)
        }
        _uiState.update {
            it.copy(
                sideQuestionInput = "",
                isSideQuestionLoading = true,
                sideQuestionTurns = it.sideQuestionTurns + userTurn + assistantPlaceholder,
            )
        }

        sideQuestionJob = viewModelScope.launch {
            val state = _uiState.value
            val buffer = StringBuilder()
            try {
                aiGateway.streamChat(
                    history = priorHistory,
                    userPrompt = question,
                    systemInstruction = "Answer this quick side question briefly and accurately without drifting from the context.",
                    settings = state.settings,
                    sessionSeed = state.sessionId ?: "btw_session",
                ).collect { event ->
                    when (event) {
                        is LlmStreamEvent.ReasoningDelta -> Unit
                        is LlmStreamEvent.Delta -> {
                            buffer.append(event.textChunk)
                            updateBtwTurn(assistantId) { it.copy(text = buffer.toString()) }
                        }
                        is LlmStreamEvent.Completed -> {
                            updateBtwTurn(assistantId) { it.copy(text = event.fullText, isStreaming = false) }
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                updateBtwTurn(assistantId) { it.copy(text = mapGatewayError(e), isStreaming = false, isError = true) }
            } finally {
                _uiState.update { it.copy(isSideQuestionLoading = false) }
            }
        }
    }

    private fun updateBtwTurn(turnId: String, transform: (SideQuestionTurn) -> SideQuestionTurn) {
        _uiState.update { state ->
            state.copy(
                sideQuestionTurns = state.sideQuestionTurns.map { if (it.id == turnId) transform(it) else it },
            )
        }
    }

    private fun improveCurrentPrompt() {
        val draft = _uiState.value.composerText.trim()
        if (draft.isEmpty() || _uiState.value.isPromptImproving) return
        viewModelScope.launch {
            _uiState.update { it.copy(isPromptImproveOpen = true, isPromptImproving = true, improvedPromptDraft = "") }
            val buffer = StringBuilder()
            try {
                aiGateway.streamChat(
                    history = emptyList(),
                    userPrompt = "Rewrite the following user prompt so it is clearer, specific, and better structured while preserving the user's exact intent and language. Output ONLY the rewritten prompt:\n\n$draft",
                    systemInstruction = "You rewrite prompts cleanly without commentary.",
                    settings = _uiState.value.settings,
                ).collect { event ->
                    when (event) {
                        is LlmStreamEvent.ReasoningDelta -> Unit
                        is LlmStreamEvent.Delta -> {
                            buffer.append(event.textChunk)
                            _uiState.update { it.copy(improvedPromptDraft = buffer.toString()) }
                        }
                        is LlmStreamEvent.Completed -> _uiState.update { it.copy(improvedPromptDraft = event.fullText.trim()) }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update { it.copy(isPromptImproveOpen = false) }
                _effects.send(ChatEffect.ShowMessage(mapGatewayError(e)))
            } finally {
                _uiState.update { it.copy(isPromptImproving = false) }
            }
        }
    }

    private fun mapGatewayError(e: Exception): String = when (e) {
        is AiGatewayException -> e.message ?: "AI request failed."
        else -> e.localizedMessage ?: "Request failed. Please check connection and try again."
    }

    private fun buildRawErrorDetail(e: Exception): String = buildString {
        append(e::class.java.simpleName)
        if (!e.message.isNullOrBlank()) append(": ").append(e.message)
        e.cause?.let { cause ->
            append("\nCause: ").append(cause::class.java.simpleName)
            if (!cause.message.isNullOrBlank()) append(": ").append(cause.message)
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
