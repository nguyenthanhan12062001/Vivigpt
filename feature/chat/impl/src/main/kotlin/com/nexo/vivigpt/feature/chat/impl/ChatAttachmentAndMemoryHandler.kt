package com.nexo.vivigpt.feature.chat.impl

import android.content.Context
import com.nexo.vivigpt.core.common.ChatRecallEngine
import com.nexo.vivigpt.core.common.ContextHygiene
import com.nexo.vivigpt.core.common.LocalRagEngine
import com.nexo.vivigpt.core.common.MemoryAutoExtractor
import com.nexo.vivigpt.core.common.ReminderTimeResolver
import com.nexo.vivigpt.core.common.SettingsJsonCodecs
import com.nexo.vivigpt.core.common.ViviToolCatalog
import com.nexo.vivigpt.core.data.ChatRepository
import com.nexo.vivigpt.core.data.MemoryRepository
import com.nexo.vivigpt.core.data.SettingsRepository
import com.nexo.vivigpt.core.data.ViviClockIntents
import com.nexo.vivigpt.core.data.ViviReminderScheduler
import com.nexo.vivigpt.core.llm.AiGateway
import com.nexo.vivigpt.core.llm.LlmStreamEvent
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.MessageRole
import com.nexo.vivigpt.core.model.PendingAttachment
import com.nexo.vivigpt.core.model.ReminderRecord
import com.nexo.vivigpt.core.model.TodoItem
import com.nexo.vivigpt.core.model.TodoStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

internal data class MemoryReceiptResult(
    val text: String?,
    val id: String?,
)

internal class ChatAttachmentAndMemoryHandler(
    private val scope: CoroutineScope,
    private val chatRepository: ChatRepository,
    private val settingsRepository: SettingsRepository,
    private val memoryRepository: MemoryRepository,
    private val aiGateway: AiGateway,
    private val sessionManager: ChatSessionManager,
    private val hasWebGroundingBridge: Boolean,
    private val appContext: Context?,
    private val uiState: MutableStateFlow<ChatUiState>,
    private val emitEffect: suspend (ChatEffect) -> Unit,
    private val onSubmitSideQuestion: () -> Unit,
    private val onOpenArena: (String) -> Unit,
    private val onOpenRealtimeVoice: () -> Unit,
    private val onHandleImagine: (String) -> Unit,
    private val onClearCurrentSession: () -> Unit,
    private val onOpenModelPicker: () -> Unit,
    private val onImprovePrompt: () -> Unit,
    private val onDispatchPrompt: (String) -> Unit,
) {
    fun handleSlashCommand(raw: String, clearComposer: Boolean): Boolean {
        when {
            raw.equals("/btw", ignoreCase = true) || raw.startsWith("/btw ", ignoreCase = true) -> {
                val inlineQ = raw.removePrefix("/btw").trim()
                uiState.update {
                    it.copy(composerText = "", isSideQuestionOpen = true, sideQuestionInput = inlineQ)
                }
                if (inlineQ.isNotEmpty()) onSubmitSideQuestion()
                return true
            }
            raw.equals("/compact", ignoreCase = true) -> {
                if (clearComposer) uiState.update { it.copy(composerText = "") }
                compactCurrentSession()
                return true
            }
            raw.startsWith("/autocompact", ignoreCase = true) -> {
                val num = raw.removePrefix("/autocompact").trim().toIntOrNull()
                if (clearComposer) uiState.update { it.copy(composerText = "") }
                scope.launch {
                    val threshold = (num ?: 24_000).coerceAtLeast(0)
                    settingsRepository.setAutoCompactTokens(threshold)
                    emitEffect(ChatEffect.ShowMessage("Auto-compact set to $threshold tokens"))
                }
                return true
            }
            raw.equals("/env", ignoreCase = true) || raw.equals("/doctor", ignoreCase = true) -> {
                if (clearComposer) uiState.update { it.copy(composerText = "") }
                val report = if (raw.equals("/env", ignoreCase = true)) {
                    ChatCommandHelper.buildEnvDiagnosticReport(uiState.value, hasWebGroundingBridge)
                } else {
                    ChatCommandHelper.buildDoctorReport(uiState.value, hasWebGroundingBridge)
                }
                scope.launch {
                    val sid = sessionManager.ensureOrTempSessionId(raw.lowercase())
                    sessionManager.persistOrUpdateMessage(
                        sid,
                        ChatMessage(
                            id = UUID.randomUUID().toString(),
                            role = MessageRole.ASSISTANT,
                            text = report,
                            modelDisplayName = "ViviGPT Diagnostics",
                            createdAtMs = System.currentTimeMillis(),
                        ),
                        insert = true,
                    )
                }
                return true
            }
            raw.equals("/agents", ignoreCase = true) -> {
                if (clearComposer) uiState.update { it.copy(composerText = "") }
                uiState.update { it.copy(isAgentsSheetOpen = true) }
                return true
            }
            raw.equals("/arena", ignoreCase = true) || raw.startsWith("/arena ", ignoreCase = true) -> {
                val prompt = raw.removePrefix("/arena").trim()
                if (clearComposer) uiState.update { it.copy(composerText = "") }
                onOpenArena(prompt)
                return true
            }
            raw.equals("/voice", ignoreCase = true) -> {
                if (clearComposer) uiState.update { it.copy(composerText = "") }
                onOpenRealtimeVoice()
                return true
            }
            raw.startsWith("/imagine", ignoreCase = true) -> {
                val imgPrompt = raw.removePrefix("/imagine").trim()
                if (clearComposer) uiState.update { it.copy(composerText = "") }
                onHandleImagine(imgPrompt)
                return true
            }
            raw.equals("/cost", ignoreCase = true) || raw.equals("/context", ignoreCase = true) -> {
                if (clearComposer) uiState.update { it.copy(composerText = "") }
                uiState.update { it.copy(isContextDialogOpen = true) }
                return true
            }
            raw.equals("/clear", ignoreCase = true) -> {
                if (clearComposer) uiState.update { it.copy(composerText = "") }
                onClearCurrentSession()
                return true
            }
            raw.equals("/models", ignoreCase = true) -> {
                if (clearComposer) uiState.update { it.copy(composerText = "") }
                onOpenModelPicker()
                return true
            }
            raw.equals("/improve", ignoreCase = true) -> {
                if (clearComposer) uiState.update { it.copy(composerText = "") }
                onImprovePrompt()
                return true
            }
            raw.startsWith("/remind", ignoreCase = true) -> {
                val reminderRaw = raw.removePrefix("/remind").trim()
                if (reminderRaw.isNotEmpty()) {
                    scope.launch {
                        val sid = sessionManager.ensureOrTempSessionId(reminderRaw.take(42))
                        val parsed = ReminderTimeResolver.parseQuickCommand(reminderRaw)
                        if (parsed != null) {
                            val (triggerMs, repeat, cleanText) = parsed
                            val record = ReminderRecord(
                                id = UUID.randomUUID().toString(),
                                text = cleanText,
                                triggerAtMs = triggerMs,
                                repeat = repeat,
                                enabled = true,
                                sessionId = if (uiState.value.isTemporaryChat) null else sid,
                                createdAtMs = System.currentTimeMillis(),
                            )
                            val current = SettingsJsonCodecs.decodeReminders(uiState.value.settings.remindersJson)
                            settingsRepository.setRemindersJson(SettingsJsonCodecs.encodeReminders(current + record))
                            appContext?.let { ctx ->
                                ViviReminderScheduler.schedule(ctx, record)
                            }
                            val updatedTodos = uiState.value.todos + TodoItem(
                                id = record.id,
                                content = cleanText,
                                status = TodoStatus.PENDING,
                            )
                            if (uiState.value.isTemporaryChat) {
                                uiState.update { it.copy(todos = updatedTodos) }
                            } else {
                                chatRepository.saveTodos(sid, updatedTodos)
                            }
                            val label = ReminderTimeResolver.formatTimestamp(triggerMs)
                            emitEffect(ChatEffect.ShowMessage("Reminder scheduled ($label): $cleanText"))
                        }
                    }
                }
                if (clearComposer) uiState.update { it.copy(composerText = "") }
                return true
            }
            raw.startsWith("/tools", ignoreCase = true) -> {
                val query = raw.removePrefix("/tools").trim()
                scope.launch {
                    val sid = sessionManager.ensureOrTempSessionId("Tools")
                    val results = ViviToolCatalog.search(query, limit = 12)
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
                    sessionManager.persistOrUpdateMessage(
                        sid,
                        ChatMessage(
                            id = UUID.randomUUID().toString(),
                            role = MessageRole.ASSISTANT,
                            text = report,
                            modelDisplayName = "ViviGPT Tools",
                            createdAtMs = System.currentTimeMillis(),
                        ),
                        insert = true,
                    )
                }
                if (clearComposer) uiState.update { it.copy(composerText = "") }
                return true
            }
            raw.startsWith("/recall", ignoreCase = true) -> {
                val query = raw.removePrefix("/recall").trim()
                scope.launch {
                    val sid = sessionManager.ensureOrTempSessionId("Chat Recall")
                    val hits = ChatRecallEngine.rankSessions(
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
                    sessionManager.persistOrUpdateMessage(
                        sid,
                        ChatMessage(
                            id = UUID.randomUUID().toString(),
                            role = MessageRole.ASSISTANT,
                            text = report,
                            modelDisplayName = "ViviGPT Recall",
                            createdAtMs = System.currentTimeMillis(),
                        ),
                        insert = true,
                    )
                }
                if (clearComposer) uiState.update { it.copy(composerText = "") }
                return true
            }
            raw.startsWith("/alarm", ignoreCase = true) -> {
                val body = raw.removePrefix("/alarm").trim()
                val match = Regex("""^(\d{1,2}):(\d{2})(?:\s+(.+))?$""").find(body)
                scope.launch {
                    val ctx = appContext
                    if (ctx == null || match == null) {
                        emitEffect(ChatEffect.ShowMessage("Usage: /alarm HH:MM [label]"))
                    } else {
                        val h = match.groupValues[1].toInt()
                        val m = match.groupValues[2].toInt()
                        val label = match.groupValues[3].trim().ifBlank { "ViviGPT" }
                        val ok = ViviClockIntents.setAlarm(ctx, h, m, label)
                        emitEffect(ChatEffect.ShowMessage(if (ok) "Opening Clock alarm %02d:%02d".format(h, m) else "Clock app unavailable"))
                    }
                }
                if (clearComposer) uiState.update { it.copy(composerText = "") }
                return true
            }
            raw.startsWith("/timer", ignoreCase = true) -> {
                val mins = raw.removePrefix("/timer").trim().split(' ').firstOrNull()?.toIntOrNull()
                scope.launch {
                    val ctx = appContext
                    if (ctx == null || mins == null || mins <= 0) {
                        emitEffect(ChatEffect.ShowMessage("Usage: /timer <minutes>"))
                    } else {
                        val ok = ViviClockIntents.setTimer(ctx, mins * 60, "ViviGPT Timer")
                        emitEffect(ChatEffect.ShowMessage(if (ok) "Opening Clock timer (${mins}m)" else "Clock app unavailable"))
                    }
                }
                if (clearComposer) uiState.update { it.copy(composerText = "") }
                return true
            }
            raw.startsWith("/plan", ignoreCase = true) || raw.startsWith("/goal", ignoreCase = true) -> {
                val isGoal = raw.startsWith("/goal", ignoreCase = true)
                val body = raw.removePrefix(if (isGoal) "/goal" else "/plan").trim()
                    .ifBlank { if (isGoal) "Set clear session goals" else "Break down next steps" }
                scope.launch {
                    val sid = sessionManager.ensureOrTempSessionId(body.take(42))
                    val steps = listOf(
                        TodoItem(UUID.randomUUID().toString(), body, TodoStatus.IN_PROGRESS),
                        TodoItem(UUID.randomUUID().toString(), "Verify key facts & trade-offs", TodoStatus.PENDING),
                        TodoItem(UUID.randomUUID().toString(), "Finalize concise summary", TodoStatus.PENDING),
                    )
                    if (uiState.value.isTemporaryChat) {
                        uiState.update { it.copy(todos = steps) }
                    } else {
                        chatRepository.saveTodos(sid, steps)
                    }
                }
                if (clearComposer) uiState.update { it.copy(composerText = "") }
                onDispatchPrompt(
                    if (isGoal) "Help me achieve this goal with a focused checklist:\n$body"
                    else "Create a clear, step-by-step action plan for:\n$body",
                )
                return true
            }
            else -> return false
        }
    }

    suspend fun extractAndRecordMemories(
        raw: String,
        sessionId: String,
        memoryEnabled: Boolean,
        isTemporaryChat: Boolean,
    ): MemoryReceiptResult {
        var savedMemReceiptText: String? = null
        var savedMemReceiptId: String? = null
        if (memoryEnabled && !isTemporaryChat) {
            val extracted = MemoryAutoExtractor.extract(raw)
            if (extracted != null) {
                val inserted = memoryRepository.addMemory(
                    content = extracted.content,
                    category = extracted.category,
                    sourceSessionId = sessionId,
                )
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
        return MemoryReceiptResult(savedMemReceiptText, savedMemReceiptId)
    }

    suspend fun indexPendingDocChunks(
        sessionId: String,
        pendingPayloads: List<PendingAttachment>,
        isTemporaryChat: Boolean,
    ) {
        pendingPayloads.filter { !it.isImage && it.extractedText.length > 1_200 }.forEach { doc ->
            val chunks = LocalRagEngine.chunkDocument(doc.extractedText)
            if (chunks.isNotEmpty()) {
                if (isTemporaryChat) {
                    val list = sessionManager.tempDocChunks.getOrPut(sessionId) { mutableListOf() }
                    chunks.forEachIndexed { idx, chunk -> list.add("${doc.displayName} #${idx + 1}" to chunk) }
                } else {
                    chatRepository.saveDocChunks(sessionId, doc.displayName, chunks)
                }
            }
        }
    }

    suspend fun maybeAutoCompact(
        state: ChatUiState,
        sessionId: String,
        isTemporaryChat: Boolean,
    ) {
        val estHistoryTokens = state.messages.sumOf { ContextHygiene.estimateTokenCount(it.text, it.attachments.size) }
        val hitCustomThreshold = state.settings.autoCompactTokens > 0 && estHistoryTokens >= state.settings.autoCompactTokens
        val hitDefaultThreshold = state.messages.size >= 14 && state.messages.sumOf { it.text.length } >= 24_000
        if ((hitCustomThreshold || hitDefaultThreshold) && state.compactionSummary.isBlank() && state.messages.size >= 4) {
            val autoSummary = ChatCommandHelper.buildHeuristicSummary(state.compactionSummary, state.messages)
            if (autoSummary.isNotBlank()) {
                if (!isTemporaryChat) chatRepository.setCompactionSummary(sessionId, autoSummary)
                uiState.update { it.copy(compactionSummary = autoSummary) }
                emitEffect(ChatEffect.ShowMessage("Context auto-compacted to stay within limits"))
            }
        }
    }

    fun undoMemoryReceipt(messageId: String, memoryId: String) {
        if (uiState.value.isTemporaryChat) return
        val sid = uiState.value.sessionId ?: return
        scope.launch {
            memoryRepository.deleteMemory(memoryId)
            val msg = uiState.value.messages.firstOrNull { it.id == messageId } ?: return@launch
            chatRepository.updateMessage(sid, msg.copy(memoryReceiptText = null, memoryReceiptId = null))
        }
    }

    fun compactCurrentSession() {
        val state = uiState.value
        val sid = if (state.isTemporaryChat) "temp_session" else (state.sessionId ?: return)
        if (state.messages.size < 4) {
            scope.launch { emitEffect(ChatEffect.ShowMessage("Need at least 4 messages to compact.")) }
            return
        }
        scope.launch {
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

            if (!state.isTemporaryChat) {
                chatRepository.setCompactionSummary(sid, summary)
            }
            uiState.update { it.copy(compactionSummary = summary) }
            emitEffect(ChatEffect.ShowMessage("Conversation compacted into summary memory."))
        }
    }
}
