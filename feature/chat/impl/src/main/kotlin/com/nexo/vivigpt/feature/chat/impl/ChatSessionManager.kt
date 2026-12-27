package com.nexo.vivigpt.feature.chat.impl

import android.content.Context
import com.nexo.vivigpt.core.data.ChatRepository
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.ChatTurnMetrics
import com.nexo.vivigpt.core.model.MessageRole
import com.nexo.vivigpt.core.model.PendingAttachment
import com.nexo.vivigpt.core.model.TodoStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

internal class ChatSessionManager(
    private val scope: CoroutineScope,
    private val chatRepository: ChatRepository,
    private val appContext: Context?,
    private val uiState: MutableStateFlow<ChatUiState>,
    private val isGenerationActive: () -> Boolean,
    private val stopGeneration: () -> Unit,
    private val emitEffect: suspend (ChatEffect) -> Unit,
) {
    private var messagesJob: Job? = null
    private var todosJob: Job? = null
    private val richStatesJobs = mutableMapOf<String, Job>()
    private val richSaveDebounceJobs = mutableMapOf<String, Job>()
    val tempDocChunks = mutableMapOf<String, MutableList<Pair<String, String>>>()

    fun observeSession(sessionId: String?) {
        messagesJob?.cancel()
        todosJob?.cancel()
        richStatesJobs.values.forEach { it.cancel() }
        richStatesJobs.clear()
        val matched = chatRepository.sessions.value.firstOrNull { it.id == sessionId }
        uiState.update {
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
                richUiStatesByMessage = emptyMap(),
                isGenerating = false,
                isSearchingWeb = false,
                isFindBarOpen = false,
                findQuery = "",
                findMatchIndex = 0,
            )
        }
        if (sessionId == null) return
        messagesJob = scope.launch {
            chatRepository.observeMessages(sessionId).collectLatest { list ->
                val isIdle = !uiState.value.isGenerating && !isGenerationActive()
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
                uiState.update { it.copy(messages = sanitizedList) }
                sanitizedList.filter { it.role != MessageRole.USER }.forEach { assistantMsg ->
                    if (assistantMsg.id !in richStatesJobs) {
                        richStatesJobs[assistantMsg.id] = scope.launch {
                            chatRepository.observeRichUiStates(assistantMsg.id).collectLatest { stateMap ->
                                uiState.update { st ->
                                    st.copy(richUiStatesByMessage = st.richUiStatesByMessage + (assistantMsg.id to stateMap))
                                }
                            }
                        }
                    }
                }
            }
        }
        todosJob = scope.launch {
            chatRepository.observeTodos(sessionId).collectLatest { list ->
                uiState.update { it.copy(todos = list) }
            }
        }
    }

    fun toggleTemporaryChat(enabled: Boolean?) {
        val target = enabled ?: !uiState.value.isTemporaryChat
        stopGeneration()
        messagesJob?.cancel()
        todosJob?.cancel()
        richStatesJobs.values.forEach { it.cancel() }
        richStatesJobs.clear()
        tempDocChunks.clear()
        if (target) {
            uiState.update {
                it.copy(
                    sessionId = null,
                    sessionTitle = "",
                    messages = emptyList(),
                    todos = emptyList(),
                    isPinned = false,
                    compactionSummary = "",
                    sessionInputTokens = 0L,
                    sessionOutputTokens = 0L,
                    sessionCachedTokens = 0L,
                    richUiStatesByMessage = emptyMap(),
                    isTemporaryChat = true,
                )
            }
        } else {
            uiState.update {
                it.copy(
                    isTemporaryChat = false,
                    messages = emptyList(),
                    todos = emptyList(),
                    richUiStatesByMessage = emptyMap(),
                )
            }
            observeSession(null)
        }
    }

    suspend fun ensureSessionExists(titleHint: String): String {
        val existing = uiState.value.sessionId
        if (existing != null) return existing
        val created = chatRepository.createSession(
            title = titleHint.take(42).ifBlank { "New Chat" },
            provider = uiState.value.settings.activeProvider,
        )
        observeSession(created)
        return created
    }

    suspend fun ensureOrTempSessionId(titleHint: String): String {
        if (uiState.value.isTemporaryChat) return "temp_session"
        return ensureSessionExists(titleHint)
    }

    suspend fun persistOrUpdateMessage(
        sessionId: String,
        message: ChatMessage,
        insert: Boolean = false,
    ) {
        if (uiState.value.isTemporaryChat || sessionId == "temp_session") {
            uiState.update { st ->
                val exists = st.messages.any { it.id == message.id }
                val nextList = if (insert || !exists) {
                    st.messages + message
                } else {
                    st.messages.map { if (it.id == message.id) message else it }
                }
                st.copy(messages = nextList)
            }
            return
        }
        if (insert) {
            chatRepository.saveMessage(sessionId, message)
        } else {
            chatRepository.updateMessage(sessionId, message)
        }
    }

    suspend fun persistSessionGenerating(sessionId: String, generating: Boolean) {
        if (uiState.value.isTemporaryChat || sessionId == "temp_session") return
        chatRepository.setSessionGenerating(sessionId, generating)
    }

    fun deleteMessage(messageId: String) {
        if (uiState.value.isTemporaryChat) {
            uiState.update { st -> st.copy(messages = st.messages.filterNot { it.id == messageId }) }
            return
        }
        val sid = uiState.value.sessionId ?: return
        scope.launch {
            chatRepository.deleteMessage(sid, messageId)
        }
    }

    fun switchVersion(messageId: String, versionIndex: Int) {
        val sid = if (uiState.value.isTemporaryChat) "temp_session" else (uiState.value.sessionId ?: return)
        val msg = uiState.value.messages.firstOrNull { it.id == messageId } ?: return
        val target = msg.versions.getOrNull(versionIndex) ?: return
        scope.launch {
            persistOrUpdateMessage(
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

    fun forkSession(sourceSessionId: String, upToMessageId: String? = null) {
        if (uiState.value.isTemporaryChat || sourceSessionId.isBlank()) return
        scope.launch {
            val sourceMeta = chatRepository.sessions.value.firstOrNull { it.id == sourceSessionId }
            val allSourceMessages = chatRepository.observeMessages(sourceSessionId).first()
            val cutIdx = upToMessageId?.let { id -> allSourceMessages.indexOfFirst { it.id == id } } ?: -1
            val sourceMessages = if (cutIdx >= 0) allSourceMessages.take(cutIdx + 1) else allSourceMessages
            val newTitle = "${sourceMeta?.title ?: "Chat"} (Fork)".take(60)
            val newId = chatRepository.createSession(newTitle, sourceMeta?.provider ?: uiState.value.settings.activeProvider)
            sourceMessages.forEach { msg ->
                chatRepository.saveMessage(newId, msg.copy(id = UUID.randomUUID().toString(), isStreaming = false, isSaved = false))
            }
            if (!sourceMeta?.compactionSummary.isNullOrBlank()) {
                chatRepository.setCompactionSummary(newId, sourceMeta?.compactionSummary.orEmpty())
            }
            uiState.update { it.copy(isBranchTreeOpen = false) }
            observeSession(newId)
            emitEffect(ChatEffect.ShowMessage("Forked: $newTitle"))
        }
    }

    fun toggleTodoStatus(todoId: String) {
        val sid = if (uiState.value.isTemporaryChat) "temp_session" else (uiState.value.sessionId ?: return)
        val updated = uiState.value.todos.map { item ->
            if (item.id != todoId) item
            else item.copy(
                status = when (item.status) {
                    TodoStatus.PENDING -> TodoStatus.IN_PROGRESS
                    TodoStatus.IN_PROGRESS -> TodoStatus.COMPLETED
                    TodoStatus.COMPLETED -> TodoStatus.PENDING
                },
            )
        }
        if (uiState.value.isTemporaryChat) {
            uiState.update { it.copy(todos = updated) }
        } else {
            scope.launch { chatRepository.saveTodos(sid, updated) }
        }
    }

    fun handleSaveRichUiState(messageId: String, stateJson: String) {
        uiState.update { st ->
            val currentMap = st.richUiStatesByMessage[messageId].orEmpty()
            st.copy(richUiStatesByMessage = st.richUiStatesByMessage + (messageId to (currentMap + ("__message__" to stateJson))))
        }
        if (uiState.value.isTemporaryChat) return
        richSaveDebounceJobs[messageId]?.cancel()
        richSaveDebounceJobs[messageId] = scope.launch {
            delay(350L)
            chatRepository.saveRichUiState(messageId, "__message__", stateJson)
        }
    }

    fun handlePinBlock(title: String, markdown: String) {
        scope.launch {
            if (uiState.value.isTemporaryChat) {
                emitEffect(ChatEffect.ShowMessage("Temporary chat cannot bookmark snippets"))
                return@launch
            }
            val sid = ensureSessionExists(title.take(42))
            chatRepository.saveSnippet(sid, UUID.randomUUID().toString(), title, markdown)
            emitEffect(ChatEffect.ShowMessage(appContext?.getString(R.string.rich_pinned_toast) ?: "Pinned to Saved Answers"))
        }
    }

    fun handleSharedContent(
        text: String,
        attachment: PendingAttachment?,
        startNewChat: Boolean,
    ) {
        if (startNewChat) {
            stopGeneration()
            observeSession(null)
        }
        uiState.update { state ->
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

    fun navigateFindMatch(delta: Int) {
        val st = uiState.value
        val needle = st.findQuery.trim()
        if (needle.isEmpty()) return
        val count = st.messages.count { it.text.contains(needle, ignoreCase = true) }
        if (count <= 0) return
        val next = (st.findMatchIndex + delta).mod(count)
        uiState.update { it.copy(findMatchIndex = next) }
    }
}
