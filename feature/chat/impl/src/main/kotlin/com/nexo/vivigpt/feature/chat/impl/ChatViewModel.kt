package com.nexo.vivigpt.feature.chat.impl

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nexo.vivigpt.core.common.ContextTurn
import com.nexo.vivigpt.core.common.MemoryCandidate
import com.nexo.vivigpt.core.common.QueryComplexity
import com.nexo.vivigpt.core.common.SmartContextBudget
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
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.ChatTurnMetrics
import com.nexo.vivigpt.core.model.MessageRole
import com.nexo.vivigpt.core.model.SearchDepth
import com.nexo.vivigpt.core.model.ThinkingLevelOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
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
                val currentSession = sessions.firstOrNull { it.id == _uiState.value.sessionId }
                _uiState.update { state ->
                    state.copy(
                        settings = settings,
                        localModels = localModels,
                        savedAnswers = saved,
                        sessionTitle = currentSession?.title.orEmpty(),
                        isPinned = currentSession?.isPinned ?: false,
                    )
                }
            }
        }
        observeSession(initialSessionId)
    }

    fun onEvent(event: ChatUiEvent) {
        when (event) {
            is ChatUiEvent.OpenSession -> observeSession(event.sessionId)
            ChatUiEvent.StartNewChat -> {
                generationJob?.cancel()
                observeSession(null)
            }
            is ChatUiEvent.ComposerTextChanged -> _uiState.update { it.copy(composerText = event.text) }
            is ChatUiEvent.PrefillPrompt -> _uiState.update { it.copy(composerText = event.text) }
            is ChatUiEvent.SendMessage -> sendPrompt(event.overrideText)
            ChatUiEvent.StopGeneration -> stopGeneration()
            is ChatUiEvent.SelectModel -> {
                viewModelScope.launch {
                    settingsRepository.setActiveModel(event.provider, event.modelId)
                    _uiState.update { it.copy(isModelPickerOpen = false) }
                }
            }
            is ChatUiEvent.SetThinkingLevel -> viewModelScope.launch { settingsRepository.setThinkingLevel(event.level) }
            is ChatUiEvent.SetSearchDepth -> viewModelScope.launch { settingsRepository.setSearchDepth(event.depth) }
            is ChatUiEvent.ToggleOfflineWebSearch -> viewModelScope.launch {
                settingsRepository.setOfflineWebSearchToggleInChat(event.enabled)
            }
            is ChatUiEvent.SetPersonalization -> viewModelScope.launch {
                settingsRepository.setPersonalizationId(event.presetId)
            }
            is ChatUiEvent.SetModelPickerOpen -> _uiState.update { it.copy(isModelPickerOpen = event.open) }
            is ChatUiEvent.SetSideQuestionOpen -> _uiState.update {
                it.copy(
                    isSideQuestionOpen = event.open,
                    sideQuestionInput = if (event.open) it.sideQuestionInput else "",
                    sideQuestionAnswer = if (event.open) it.sideQuestionAnswer else "",
                )
            }
            is ChatUiEvent.SideQuestionInputChanged -> _uiState.update { it.copy(sideQuestionInput = event.text) }
            ChatUiEvent.SubmitSideQuestion -> submitSideQuestion()
            ChatUiEvent.RequestImprovePrompt -> improveCurrentPrompt()
            ChatUiEvent.ApplyImprovedPrompt -> _uiState.update {
                it.copy(
                    composerText = it.improvedPromptDraft,
                    isPromptImproveOpen = false,
                )
            }
            ChatUiEvent.DismissImprovedPrompt -> _uiState.update { it.copy(isPromptImproveOpen = false) }
            is ChatUiEvent.ToggleFindBar -> _uiState.update {
                it.copy(isFindBarOpen = event.open, findQuery = if (event.open) it.findQuery else "")
            }
            is ChatUiEvent.FindQueryChanged -> _uiState.update { it.copy(findQuery = event.query) }
            is ChatUiEvent.ToggleSaveAnswer -> viewModelScope.launch {
                val sid = _uiState.value.sessionId ?: return@launch
                chatRepository.toggleSaveAnswer(sid, event.message)
            }
            is ChatUiEvent.RegenerateMessage -> regenerateAssistantMessage(event.messageId)
            is ChatUiEvent.SwitchAnswerVersion -> switchVersion(event.messageId, event.versionIndex)
            is ChatUiEvent.SetQuoteSnippet -> _uiState.update { it.copy(quotedSnippet = event.snippet) }
            is ChatUiEvent.AddAttachmentName -> _uiState.update {
                it.copy(attachedFileNames = (it.attachedFileNames + event.name).distinct())
            }
            is ChatUiEvent.RemoveAttachmentName -> _uiState.update {
                it.copy(attachedFileNames = it.attachedFileNames - event.name)
            }
            is ChatUiEvent.SetSpeakingMessage -> _uiState.update { it.copy(speakingMessageId = event.messageId) }
            is ChatUiEvent.SetVoiceListening -> _uiState.update { it.copy(isListeningVoice = event.listening) }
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
                generationJob?.cancel()
                observeSession(null)
            }
            is ChatUiEvent.ToggleSmartQuotaMode -> _uiState.update { it.copy(smartQuotaMode = event.enabled) }
            is ChatUiEvent.SetQuotaSheetOpen -> _uiState.update { it.copy(isQuotaSheetOpen = event.open) }
            ChatUiEvent.CompactContextNow -> compactCurrentContext()
        }
    }

    private fun observeSession(sessionId: String?) {
        messagesJob?.cancel()
        _uiState.update {
            it.copy(
                sessionId = sessionId,
                messages = emptyList(),
                isGenerating = false,
                isFindBarOpen = false,
                findQuery = "",
                lastSavedContextTokens = 0L,
                compactedTurnCount = 0,
            )
        }
        if (sessionId == null) return
        messagesJob = viewModelScope.launch {
            chatRepository.observeMessages(sessionId).collectLatest { list ->
                _uiState.update { it.copy(messages = list) }
            }
        }
    }

    private fun sendPrompt(overrideText: String?) {
        val raw = (overrideText ?: _uiState.value.composerText).trim()
        if (raw.isEmpty() || _uiState.value.isGenerating) return
        if (raw.equals("/compact", ignoreCase = true)) {
            _uiState.update { it.copy(composerText = "") }
            compactCurrentContext()
            return
        }
        if (raw.equals("/btw", ignoreCase = true) || raw.startsWith("/btw ", ignoreCase = true)) {
            val inlineQ = raw.removePrefix("/btw").trim()
            _uiState.update {
                it.copy(
                    composerText = "",
                    isSideQuestionOpen = true,
                    sideQuestionInput = inlineQ,
                )
            }
            if (inlineQ.isNotEmpty()) submitSideQuestion()
            return
        }

        val state = _uiState.value
        val quote = state.quotedSnippet
        val attachments = state.attachedFileNames
        val effectivePrompt = buildString {
            if (!quote.isNullOrBlank()) {
                append("> ").append(quote.replace("\n", "\n> ")).append("\n\n")
            }
            append(raw)
        }

        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            val sid = state.sessionId ?: chatRepository.createSession(
                title = raw.take(42),
                provider = state.settings.activeProvider,
            ).also { createdId ->
                observeSession(createdId)
            }

            val userMsg = ChatMessage(
                id = UUID.randomUUID().toString(),
                role = MessageRole.USER,
                text = effectivePrompt,
                quotedText = quote,
                attachments = attachments,
                createdAtMs = System.currentTimeMillis(),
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
                    composerText = "",
                    quotedSnippet = null,
                    attachedFileNames = emptyList(),
                    isGenerating = true,
                )
            }
            chatRepository.saveMessage(sid, userMsg)
            chatRepository.saveMessage(sid, placeholderAssistant)
            chatRepository.setSessionGenerating(sid, true)

            streamIntoAssistantMessage(
                sessionId = sid,
                assistantMessage = placeholderAssistant,
                history = state.messages,
                prompt = effectivePrompt,
            )
        }
    }

    private fun regenerateAssistantMessage(messageId: String) {
        val state = _uiState.value
        val sid = state.sessionId ?: return
        if (state.isGenerating) return
        val index = state.messages.indexOfFirst { it.id == messageId }
        if (index <= 0) return
        val previousUser = state.messages.subList(0, index).lastOrNull { it.role == MessageRole.USER } ?: return
        val target = state.messages[index]
        val existingVersions = if (target.versions.isEmpty()) {
            listOf(
                AnswerVersion(
                    id = UUID.randomUUID().toString(),
                    text = target.text,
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
            _uiState.update { it.copy(isGenerating = true) }
            chatRepository.setSessionGenerating(sid, true)
            val streamingCopy = target.copy(
                text = "",
                isStreaming = true,
                isError = false,
                versions = existingVersions,
                modelDisplayName = state.activeModelLabel,
            )
            chatRepository.updateMessage(sid, streamingCopy)
            streamIntoAssistantMessage(
                sessionId = sid,
                assistantMessage = streamingCopy,
                history = state.messages.subList(0, index - 1),
                prompt = previousUser.text,
                appendAsNewVersion = true,
            )
        }
    }

    private suspend fun streamIntoAssistantMessage(
        sessionId: String,
        assistantMessage: ChatMessage,
        history: List<ChatMessage>,
        prompt: String,
        appendAsNewVersion: Boolean = false,
    ) {
        val startedMs = System.currentTimeMillis()
        val state = _uiState.value
        val complexity = SmartContextBudget.classifyComplexity(prompt)
        val effectiveSettings = adaptiveSettingsFor(state.settings, complexity, state.smartQuotaMode)

        val compact = SmartContextBudget.compactHistory(
            turns = history.map {
                ContextTurn(isUser = it.role == MessageRole.USER, text = it.text, isError = it.isError)
            },
            existingSummary = state.compactionSummary,
            maxRecentTurns = if (state.smartQuotaMode) SmartContextBudget.DEFAULT_MAX_RECENT_TURNS else 16,
            tokenBudget = if (state.smartQuotaMode) SmartContextBudget.DEFAULT_HISTORY_TOKEN_BUDGET else 5_500L,
        )
        if (compact.compactedTurnCount > 0 && compact.summary != state.compactionSummary) {
            chatRepository.setCompactionSummary(sessionId, compact.summary)
            _uiState.update {
                it.copy(
                    compactionSummary = compact.summary,
                    compactedTurnCount = compact.compactedTurnCount,
                    lastSavedContextTokens = compact.estimatedSavedTokens,
                )
            }
        }
        val compactedHistoryMessages = compact.recentTurns.mapIndexed { idx, turn ->
            ChatMessage(
                id = "ctx_$idx",
                role = if (turn.isUser) MessageRole.USER else MessageRole.ASSISTANT,
                text = turn.text,
            )
        }

        val systemInstruction = buildSystemInstruction(
            prompt = prompt,
            complexity = complexity,
            compactionSummary = compact.summary,
        )
        val buffer = StringBuilder()
        val reasoningBuffer = StringBuilder()

        try {
            aiGateway.streamChat(
                history = compactedHistoryMessages,
                userPrompt = prompt,
                systemInstruction = systemInstruction,
                settings = effectiveSettings,
            ).collect { event ->
                when (event) {
                    is LlmStreamEvent.ReasoningDelta -> {
                        reasoningBuffer.append(event.textChunk)
                        chatRepository.updateMessage(
                            sessionId,
                            assistantMessage.copy(
                                text = buffer.toString(),
                                reasoningText = reasoningBuffer.toString(),
                                isStreaming = true,
                            ),
                        )
                    }

                    is LlmStreamEvent.Delta -> {
                        buffer.append(event.textChunk)
                        chatRepository.updateMessage(
                            sessionId,
                            assistantMessage.copy(
                                text = buffer.toString(),
                                reasoningText = reasoningBuffer.toString(),
                                isStreaming = true,
                            ),
                        )
                    }

                    is LlmStreamEvent.Completed -> {
                        val elapsed = (System.currentTimeMillis() - startedMs).coerceAtLeast(300L)
                        val finalReasoning = event.reasoningText.ifBlank { reasoningBuffer.toString() }
                        val newVersion = AnswerVersion(
                            id = UUID.randomUUID().toString(),
                            text = event.fullText,
                            reasoningText = finalReasoning,
                            reasoningDurationMs = elapsed,
                            modelDisplayName = event.modelUsed,
                            createdAtMs = System.currentTimeMillis(),
                        )
                        val updatedVersions = if (appendAsNewVersion) {
                            assistantMessage.versions + newVersion
                        } else {
                            listOf(newVersion)
                        }
                        val turnMetrics = ChatTurnMetrics(
                            inputTokens = event.inputTokens,
                            outputTokens = event.outputTokens,
                            cachedTokens = event.cachedTokens,
                            elapsedMs = elapsed,
                            modelUsed = event.modelUsed,
                            provider = effectiveSettings.activeProvider,
                        )
                        chatRepository.updateMessage(
                            sessionId,
                            assistantMessage.copy(
                                text = event.fullText,
                                reasoningText = finalReasoning,
                                isStreaming = false,
                                isError = false,
                                reasoningDurationMs = elapsed,
                                modelDisplayName = event.modelUsed,
                                versions = updatedVersions,
                                activeVersionIndex = updatedVersions.lastIndex.coerceAtLeast(0),
                                turnMetrics = turnMetrics,
                            ),
                        )
                        usageRepository.recordUsage(
                            provider = effectiveSettings.activeProvider,
                            modelId = event.modelUsed,
                            inputTokens = event.inputTokens,
                            outputTokens = event.outputTokens,
                            cachedTokens = event.cachedTokens,
                            sessionId = sessionId,
                        )
                        chatRepository.addSessionTokens(
                            sessionId = sessionId,
                            inputTokens = event.inputTokens,
                            outputTokens = event.outputTokens,
                            cachedTokens = event.cachedTokens,
                        )
                    }
                }
            }
        } catch (ce: CancellationException) {
            val partial = buffer.toString()
            chatRepository.updateMessage(
                sessionId,
                assistantMessage.copy(
                    text = partial.ifBlank { assistantMessage.text },
                    reasoningText = reasoningBuffer.toString(),
                    isStreaming = false,
                ),
            )
            throw ce
        } catch (e: Exception) {
            val errorText = mapGatewayError(e)
            chatRepository.updateMessage(
                sessionId,
                assistantMessage.copy(
                    text = errorText,
                    reasoningText = reasoningBuffer.toString(),
                    isStreaming = false,
                    isError = true,
                ),
            )
        } finally {
            chatRepository.setSessionGenerating(sessionId, false)
            _uiState.update { it.copy(isGenerating = false) }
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
                    reasoningDurationMs = target.reasoningDurationMs,
                    modelDisplayName = target.modelDisplayName,
                    activeVersionIndex = versionIndex,
                ),
            )
        }
    }

    private fun stopGeneration() {
        generationJob?.cancel()
        generationJob = null
        val sid = _uiState.value.sessionId
        viewModelScope.launch {
            if (sid != null) chatRepository.setSessionGenerating(sid, false)
            _uiState.update { it.copy(isGenerating = false) }
        }
    }

    private fun submitSideQuestion() {
        val question = _uiState.value.sideQuestionInput.trim()
        if (question.isEmpty() || _uiState.value.isSideQuestionLoading) return
        sideQuestionJob?.cancel()
        sideQuestionJob = viewModelScope.launch {
            _uiState.update { it.copy(isSideQuestionLoading = true, sideQuestionAnswer = "") }
            val state = _uiState.value
            val compactHistory = state.messages.takeLast(4).map {
                it.copy(text = it.text.take(400))
            }
            val leanSettings = if (state.settings.activeProvider == AiProviderKind.GEMINI_FREE_FIREBASE) {
                state.settings.copy(thinkingLevel = ThinkingLevelOption.LOW)
            } else {
                state.settings.copy(thinkingLevel = ThinkingLevelOption.MINIMAL)
            }
            val buffer = StringBuilder()
            try {
                aiGateway.streamChat(
                    history = compactHistory,
                    userPrompt = question,
                    systemInstruction = "Answer this side question briefly and clearly without drifting off topic.",
                    settings = leanSettings,
                ).collect { event ->
                    when (event) {
                        is LlmStreamEvent.ReasoningDelta -> Unit
                        is LlmStreamEvent.Delta -> {
                            buffer.append(event.textChunk)
                            _uiState.update { it.copy(sideQuestionAnswer = buffer.toString()) }
                        }
                        is LlmStreamEvent.Completed -> {
                            _uiState.update { it.copy(sideQuestionAnswer = event.fullText) }
                            usageRepository.recordUsage(
                                provider = leanSettings.activeProvider,
                                modelId = event.modelUsed,
                                inputTokens = event.inputTokens,
                                outputTokens = event.outputTokens,
                                cachedTokens = event.cachedTokens,
                                sessionId = state.sessionId,
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update { it.copy(sideQuestionAnswer = mapGatewayError(e)) }
            } finally {
                _uiState.update { it.copy(isSideQuestionLoading = false) }
            }
        }
    }

    private fun improveCurrentPrompt() {
        val draft = _uiState.value.composerText.trim()
        if (draft.isEmpty() || _uiState.value.isPromptImproving) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isPromptImproveOpen = true,
                    isPromptImproving = true,
                    improvedPromptDraft = "",
                )
            }
            val settings = _uiState.value.settings
            val leanSettings = if (settings.activeProvider == AiProviderKind.GEMINI_FREE_FIREBASE) {
                settings.copy(thinkingLevel = ThinkingLevelOption.LOW)
            } else {
                settings.copy(thinkingLevel = ThinkingLevelOption.MINIMAL)
            }
            val buffer = StringBuilder()
            try {
                aiGateway.streamChat(
                    history = emptyList(),
                    userPrompt = "Rewrite the following user prompt so it is clearer, specific, and better structured while preserving the user's exact intent and language. Output ONLY the rewritten prompt:\n\n$draft",
                    systemInstruction = "You rewrite prompts cleanly without commentary.",
                    settings = leanSettings,
                ).collect { event ->
                    when (event) {
                        is LlmStreamEvent.ReasoningDelta -> Unit
                        is LlmStreamEvent.Delta -> {
                            buffer.append(event.textChunk)
                            _uiState.update { it.copy(improvedPromptDraft = buffer.toString()) }
                        }
                        is LlmStreamEvent.Completed -> {
                            _uiState.update { it.copy(improvedPromptDraft = event.fullText.trim()) }
                            usageRepository.recordUsage(
                                provider = leanSettings.activeProvider,
                                modelId = event.modelUsed,
                                inputTokens = event.inputTokens,
                                outputTokens = event.outputTokens,
                                cachedTokens = event.cachedTokens,
                                sessionId = _uiState.value.sessionId,
                            )
                        }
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

    private fun compactCurrentContext() {
        val state = _uiState.value
        val sid = state.sessionId
        if (sid == null || state.messages.size < 4) {
            viewModelScope.launch {
                _effects.send(ChatEffect.ShowMessage("Context is already compact."))
            }
            return
        }
        val compact = SmartContextBudget.compactHistory(
            turns = state.messages.map {
                ContextTurn(isUser = it.role == MessageRole.USER, text = it.text, isError = it.isError)
            },
            existingSummary = state.compactionSummary,
            forceCompact = true,
        )
        viewModelScope.launch {
            chatRepository.setCompactionSummary(sid, compact.summary)
            _uiState.update {
                it.copy(
                    compactionSummary = compact.summary,
                    compactedTurnCount = compact.compactedTurnCount,
                    lastSavedContextTokens = compact.estimatedSavedTokens,
                )
            }
            val savedLabel = SmartContextBudget.formatCompactTokens(compact.estimatedSavedTokens)
            _effects.send(
                ChatEffect.ShowMessage(
                    if (compact.estimatedSavedTokens > 0L) {
                        "Context compacted · saved ~$savedLabel tokens"
                    } else {
                        "Context compacted (${compact.compactedTurnCount} older turns summarized)"
                    },
                ),
            )
        }
    }

    private fun adaptiveSettingsFor(
        settings: AppSettingsState,
        complexity: QueryComplexity,
        smartQuotaEnabled: Boolean,
    ): AppSettingsState {
        if (!smartQuotaEnabled) return settings
        // Respect explicit OFF or HIGH user choices; adapt LOW/MEDIUM for simple prompts to save quota.
        if (settings.thinkingLevel == ThinkingLevelOption.OFF || settings.thinkingLevel == ThinkingLevelOption.HIGH) {
            return settings
        }
        val adapted = when (complexity) {
            QueryComplexity.SIMPLE -> {
                if (settings.activeProvider == AiProviderKind.GEMINI_FREE_FIREBASE) {
                    ThinkingLevelOption.LOW
                } else {
                    ThinkingLevelOption.MINIMAL
                }
            }
            QueryComplexity.MODERATE -> settings.thinkingLevel
            QueryComplexity.COMPLEX -> {
                if (settings.thinkingLevel == ThinkingLevelOption.MINIMAL) ThinkingLevelOption.LOW
                else settings.thinkingLevel
            }
        }
        return if (adapted == settings.thinkingLevel) settings else settings.copy(thinkingLevel = adapted)
    }

    private fun buildSystemInstruction(
        prompt: String,
        complexity: QueryComplexity,
        compactionSummary: String,
    ): String {
        val state = _uiState.value
        val preset = PersonalizationPresets.all.firstOrNull { it.id == state.settings.personalizationId }
            ?: PersonalizationPresets.all.first()
        val useLeanPrompt = state.smartQuotaMode &&
            (complexity == QueryComplexity.SIMPLE || preset.id == "concise")

        val depthRule = when (state.settings.searchDepth) {
            SearchDepth.OFF -> "Search is off; rely on knowledge and note when facts may be outdated."
            SearchDepth.INSTANT -> "Give a crisp, fast answer with key facts."
            SearchDepth.AUTO -> "Match depth to the question."
            SearchDepth.DEEP -> "Provide multi-angle analysis with trade-offs and comparison tables."
            SearchDepth.DEEP_RESEARCH -> "Deliver comprehensive research with sections, figures, and conclusions."
            SearchDepth.MAX_RESEARCH -> "Provide maximum depth with headings, pros/cons, risks, and recommendations."
        }
        val memories = if (state.settings.memoryEnabled) {
            SmartContextBudget.selectRelevantMemories(
                memories = memoryRepository.memories.value.map {
                    MemoryCandidate(content = it.content, isPinned = it.isPinned)
                },
                prompt = prompt,
                maxCount = if (useLeanPrompt) 3 else 6,
                maxTokens = if (useLeanPrompt) 120L else 240L,
            ).map { "- $it" }
        } else {
            emptyList()
        }
        return buildString {
            append(preset.systemInstruction)
            if (useLeanPrompt) {
                append("\nBe direct, accurate, and concise. Depth: ").append(depthRule)
            } else {
                append("\n\nMobile formatting:\n")
                append("- Lead with the direct answer, use short paragraphs, bullets, and Markdown tables for comparisons.\n")
                append("- Depth: ").append(depthRule).append('\n')
                append("- For genuinely helpful visuals (metrics, steps, callouts, bar/line charts), you may emit ```vivigpt-ui JSON blocks: callout{title,body,tone}, metrics{title,items:[{label,value,delta}]}, chart{title,kind,unit,caption,points:[{label,value}]}, steps{title,items:[{title,detail}]}, details{title,body}, choices{title,options:[{label,prompt}]}. Otherwise use plain Markdown.\n")
                append("- End substantive answers with `::followups` and 2-3 short next-question bullets (`- ...`) in the user's language.")
            }
            if (compactionSummary.isNotBlank()) {
                append("\n\nEarlier conversation summary:\n")
                append(compactionSummary)
            }
            if (memories.isNotEmpty()) {
                append("\n\nRelevant user memories:\n")
                append(memories.joinToString("\n"))
            }
        }
    }

    private fun mapGatewayError(e: Exception): String = when (e) {
        is AiGatewayException -> e.message ?: "AI request failed."
        else -> e.localizedMessage ?: "Request failed. Please check connection and try again."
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
            ) as T
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
