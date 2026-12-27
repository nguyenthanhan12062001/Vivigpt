package com.nexo.vivigpt.feature.chat.impl

import com.nexo.vivigpt.core.common.stripFollowUpsBlock
import com.nexo.vivigpt.core.llm.AiGateway
import com.nexo.vivigpt.core.llm.LlmStreamEvent
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.MessageRole
import com.nexo.vivigpt.core.model.SideQuestionTurn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

internal class ChatCanvasAndArenaCoordinator(
    private val scope: CoroutineScope,
    private val firebaseBuildEnabled: Boolean,
    private val aiGateway: AiGateway,
    private val sessionManager: ChatSessionManager,
    private val uiState: MutableStateFlow<ChatUiState>,
    private val stopGeneration: () -> Unit,
    private val dispatchPrompt: (
        raw: String,
        skipResearchPlan: Boolean,
        customSearchQueries: List<String>,
        onVoiceReplyReady: ((String, String) -> Unit)?,
    ) -> Unit,
    private val emitEffect: suspend (ChatEffect) -> Unit,
) {
    private var sideQuestionJob: Job? = null
    private var arenaJob: Job? = null
    private var canvasJob: Job? = null

    fun openCanvas(language: String, source: String, title: String) {
        val initialVer = CanvasVersion(
            id = UUID.randomUUID().toString(),
            source = source,
            instruction = "Initial",
            createdAtMs = System.currentTimeMillis(),
        )
        uiState.update {
            it.copy(
                canvas = CanvasState(
                    isOpen = true,
                    title = title,
                    language = language,
                    source = source,
                    activeTab = CanvasTab.PREVIEW,
                    versions = listOf(initialVer),
                    activeVersionIndex = 0,
                    isAiUpdating = false,
                ),
            )
        }
    }

    fun applyCanvasAiAction(instruction: String) {
        val canvas = uiState.value.canvas
        if (!canvas.isOpen || canvas.isAiUpdating) return
        canvasJob?.cancel()
        canvasJob = scope.launch {
            uiState.update { it.copy(canvas = it.canvas.copy(isAiUpdating = true)) }
            ChatSmartFeaturesHelper.rewriteCanvasWithAi(
                aiGateway = aiGateway,
                language = canvas.language,
                source = canvas.source,
                instruction = instruction,
                settings = uiState.value.settings,
            ).fold(
                onSuccess = { nextSource ->
                    val ver = CanvasVersion(
                        id = UUID.randomUUID().toString(),
                        source = nextSource,
                        instruction = instruction.take(28),
                        createdAtMs = System.currentTimeMillis(),
                    )
                    uiState.update { st ->
                        val nextVers = st.canvas.versions + ver
                        st.copy(
                            canvas = st.canvas.copy(
                                source = nextSource,
                                versions = nextVers,
                                activeVersionIndex = nextVers.lastIndex,
                                activeTab = CanvasTab.DIFF,
                                isAiUpdating = false,
                            ),
                        )
                    }
                },
                onFailure = { err ->
                    uiState.update { it.copy(canvas = it.canvas.copy(isAiUpdating = false)) }
                    emitEffect(ChatEffect.ShowMessage(err.message ?: "Canvas update failed"))
                },
            )
        }
    }

    fun openArena(initialPrompt: String) {
        val st = uiState.value
        val (a, b) = ChatSmartFeaturesHelper.pickInitialArenaModels(
            settings = st.settings,
            firebaseBuildEnabled = firebaseBuildEnabled,
            catalogModels = st.kiloCatalogModels,
        )
        uiState.update {
            it.copy(
                isModelPickerOpen = false,
                arena = it.arena.copy(
                    isOpen = true,
                    prompt = initialPrompt.ifBlank { it.arena.prompt },
                    providerA = a.first,
                    modelA = a.second,
                    providerB = b.first,
                    modelB = b.second,
                ),
            )
        }
    }

    fun closeArena() {
        arenaJob?.cancel()
        uiState.update { it.copy(arena = it.arena.copy(isOpen = false, isRunning = false)) }
    }

    fun stopArenaComparison() {
        arenaJob?.cancel()
        uiState.update { it.copy(arena = it.arena.copy(isRunning = false)) }
    }

    fun runArenaComparison() {
        val st = uiState.value
        if (st.arena.prompt.isBlank() || st.arena.isRunning) return
        arenaJob?.cancel()
        arenaJob = ChatSmartFeaturesHelper.launchArenaComparison(
            scope = scope,
            aiGateway = aiGateway,
            settings = st.settings,
            arena = st.arena,
            onUpdate = { transform -> uiState.update { it.copy(arena = transform(it.arena)) } },
            onFinished = {},
        )
    }

    fun pickArenaWinner(side: Int) {
        val arena = uiState.value.arena
        val winnerBody = if (side == 0) arena.responseA else arena.responseB
        val winnerModel = if (side == 0) arena.modelA else arena.modelB
        if (winnerBody.isBlank()) return
        scope.launch {
            val sid = sessionManager.ensureOrTempSessionId(arena.prompt.take(42))
            if (arena.prompt.isNotBlank()) {
                sessionManager.persistOrUpdateMessage(
                    sid,
                    ChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = MessageRole.USER,
                        text = arena.prompt,
                        createdAtMs = System.currentTimeMillis(),
                    ),
                    insert = true,
                )
            }
            sessionManager.persistOrUpdateMessage(
                sid,
                ChatMessage(
                    id = UUID.randomUUID().toString(),
                    role = MessageRole.ASSISTANT,
                    text = winnerBody,
                    modelDisplayName = winnerModel,
                    createdAtMs = System.currentTimeMillis(),
                ),
                insert = true,
            )
            uiState.update { it.copy(arena = it.arena.copy(winnerSide = side, isOpen = false)) }
            emitEffect(ChatEffect.ShowMessage("Added $winnerModel response to chat"))
        }
    }

    fun approveResearchPlan() {
        val plan = uiState.value.researchPlan ?: return
        val queries = plan.subQueries.map { it.trim() }.filter { it.isNotEmpty() }
        uiState.update { it.copy(researchPlan = null) }
        if (plan.originalPrompt.isNotBlank()) {
            dispatchPrompt(plan.originalPrompt, true, queries, null)
        }
    }

    fun sendRealtimeVoiceTurn(transcript: String) {
        val clean = transcript.trim()
        if (clean.isEmpty()) return
        uiState.update {
            it.copy(
                realtimeVoice = it.realtimeVoice.copy(
                    phase = RealtimeVoicePhase.THINKING,
                    liveTranscript = clean,
                    assistantReply = "",
                ),
            )
        }
        dispatchPrompt(clean, true, emptyList()) { msgId, fullText ->
            val cleanSpeech = stripFollowUpsBlock(fullText).trim()
            if (uiState.value.realtimeVoice.isOpen && cleanSpeech.isNotEmpty()) {
                uiState.update {
                    it.copy(
                        realtimeVoice = it.realtimeVoice.copy(
                            phase = RealtimeVoicePhase.SPEAKING,
                            assistantReply = cleanSpeech,
                        ),
                    )
                }
                scope.launch {
                    emitEffect(ChatEffect.SpeakText(msgId, cleanSpeech, uiState.value.settings.ttsRate))
                }
            }
        }
    }

    fun runScheduledReminderPrompt(prompt: String, reminderText: String) {
        if (prompt.isBlank()) return
        stopGeneration()
        uiState.update { it.copy(isTemporaryChat = false) }
        sessionManager.observeSession(null)
        scope.launch {
            emitEffect(ChatEffect.ShowMessage("Scheduled AI Task: $reminderText"))
        }
        dispatchPrompt("[Scheduled Reminder: $reminderText]\n$prompt", true, emptyList(), null)
    }

    fun submitSideQuestion() {
        val question = uiState.value.sideQuestionInput.trim()
        if (question.isEmpty() || uiState.value.isSideQuestionLoading) return
        sideQuestionJob?.cancel()
        val warmPrefix = uiState.value.messages.isNotEmpty()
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
        val priorHistory = uiState.value.messages.takeLast(8) + uiState.value.sideQuestionTurns.map { t ->
            ChatMessage(id = t.id, role = t.role, text = t.text, createdAtMs = t.createdAtMs)
        }
        uiState.update {
            it.copy(
                sideQuestionInput = "",
                isSideQuestionLoading = true,
                sideQuestionTurns = it.sideQuestionTurns + userTurn + assistantPlaceholder,
            )
        }

        sideQuestionJob = scope.launch {
            val state = uiState.value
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
                updateBtwTurn(assistantId) { it.copy(text = ChatWebGroundingRunner.mapGatewayError(e), isStreaming = false, isError = true) }
            } finally {
                uiState.update { it.copy(isSideQuestionLoading = false) }
            }
        }
    }

    fun stopSideQuestion() {
        sideQuestionJob?.cancel()
        uiState.update { st ->
            st.copy(
                isSideQuestionLoading = false,
                sideQuestionTurns = st.sideQuestionTurns.map { t ->
                    if (t.isStreaming) t.copy(isStreaming = false) else t
                },
            )
        }
    }

    fun improveCurrentPrompt() {
        val draft = uiState.value.composerText.trim()
        if (draft.isEmpty() || uiState.value.isPromptImproving) return
        scope.launch {
            uiState.update { it.copy(isPromptImproveOpen = true, isPromptImproving = true, improvedPromptDraft = "") }
            val buffer = StringBuilder()
            try {
                aiGateway.streamChat(
                    history = emptyList(),
                    userPrompt = "Rewrite the following user prompt so it is clearer, specific, and better structured while preserving the user's exact intent and language. Output ONLY the rewritten prompt:\n\n$draft",
                    systemInstruction = "You rewrite prompts cleanly without commentary.",
                    settings = uiState.value.settings,
                ).collect { event ->
                    when (event) {
                        is LlmStreamEvent.ReasoningDelta -> Unit
                        is LlmStreamEvent.Delta -> {
                            buffer.append(event.textChunk)
                            uiState.update { it.copy(improvedPromptDraft = buffer.toString()) }
                        }
                        is LlmStreamEvent.Completed -> uiState.update { it.copy(improvedPromptDraft = event.fullText.trim()) }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                uiState.update { it.copy(isPromptImproveOpen = false) }
                emitEffect(ChatEffect.ShowMessage(ChatWebGroundingRunner.mapGatewayError(e)))
            } finally {
                uiState.update { it.copy(isPromptImproving = false) }
            }
        }
    }

    private fun updateBtwTurn(turnId: String, transform: (SideQuestionTurn) -> SideQuestionTurn) {
        uiState.update { state ->
            state.copy(
                sideQuestionTurns = state.sideQuestionTurns.map { if (it.id == turnId) transform(it) else it },
            )
        }
    }
}
