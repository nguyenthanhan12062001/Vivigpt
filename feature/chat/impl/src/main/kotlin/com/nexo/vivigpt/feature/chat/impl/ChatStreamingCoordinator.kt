package com.nexo.vivigpt.feature.chat.impl

import android.content.Context
import com.nexo.vivigpt.core.data.ChatRepository
import com.nexo.vivigpt.core.llm.AiGateway
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.AnswerVersion
import com.nexo.vivigpt.core.model.AppSettingsState
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.ChatTurnMetrics
import com.nexo.vivigpt.core.model.MessageRole
import com.nexo.vivigpt.core.model.PendingAttachment
import com.nexo.vivigpt.core.model.QueueEntry
import com.nexo.vivigpt.core.model.SearchDepth
import com.nexo.vivigpt.core.model.SteeringMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

internal class ChatStreamingCoordinator(
    private val scope: CoroutineScope,
    private val chatRepository: ChatRepository,
    private val aiGateway: AiGateway,
    private val hasWebGroundingBridge: Boolean,
    private val appContext: Context?,
    private val sessionManager: ChatSessionManager,
    private val attachmentAndMemoryHandler: ChatAttachmentAndMemoryHandler,
    private val turnStreamExecutor: ChatTurnStreamExecutor,
    private val uiState: MutableStateFlow<ChatUiState>,
    private val emitEffect: suspend (ChatEffect) -> Unit,
) {
    private var generationJob: Job? = null

    val isGenerationActive: Boolean
        get() = generationJob?.isActive == true

    fun sendPrompt(overrideText: String?) {
        val raw = (overrideText ?: uiState.value.composerText).trim()
        if (raw.isEmpty()) return

        if (attachmentAndMemoryHandler.handleSlashCommand(raw, overrideText == null)) return

        if (uiState.value.isGenerating) {
            if (uiState.value.settings.steeringMode == SteeringMode.AH_AUTO) {
                val attachments = uiState.value.pendingAttachments
                val quote = uiState.value.quotedSnippet
                if (overrideText == null) uiState.update { it.copy(composerText = "") }
                stopGeneration()
                dispatchPromptInternal(raw, customAttachments = attachments, customQuote = quote)
            } else {
                val state = uiState.value
                val entry = QueueEntry(
                    id = UUID.randomUUID().toString(),
                    prompt = raw,
                    attachments = state.pendingAttachments,
                    quotedText = state.quotedSnippet,
                    createdAtMs = System.currentTimeMillis(),
                )
                uiState.update {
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

    fun sendQueuedImmediately(entryId: String) {
        val entry = uiState.value.queuedEntries.firstOrNull { it.id == entryId } ?: return
        uiState.update { state ->
            state.copy(queuedEntries = state.queuedEntries.filterNot { it.id == entryId })
        }
        stopGeneration()
        dispatchPromptInternal(
            raw = entry.prompt,
            customAttachments = entry.attachments,
            customQuote = entry.quotedText,
        )
    }

    fun editQueuedEntry(entryId: String) {
        val entry = uiState.value.queuedEntries.firstOrNull { it.id == entryId } ?: return
        uiState.update { state ->
            state.copy(
                queuedEntries = state.queuedEntries.filterNot { it.id == entryId },
                composerText = entry.prompt,
                pendingAttachments = entry.attachments,
                attachedFileNames = entry.attachments.map { it.displayName },
                quotedSnippet = entry.quotedText,
            )
        }
    }

    fun reorderQueueEntry(entryId: String, delta: Int) {
        uiState.update { state ->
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

    fun submitEditedMessage(editedText: String, keepAttachments: Boolean) {
        val target = uiState.value.editingMessage ?: return
        val clean = editedText.trim()
        uiState.update { it.copy(editingMessage = null) }
        if (clean.isEmpty()) return
        val keptNames = if (keepAttachments) target.attachments else emptyList()
        uiState.update { it.copy(attachedFileNames = keptNames) }
        dispatchPromptInternal(raw = clean, customQuote = target.quotedText)
    }

    fun dispatchPromptInternal(
        raw: String,
        customAttachments: List<PendingAttachment>? = null,
        customQuote: String? = null,
        skipResearchPlan: Boolean = false,
        customSearchQueries: List<String> = emptyList(),
        onVoiceReplyReady: ((String, String) -> Unit)? = null,
    ) {
        val state = uiState.value
        val quote = customQuote ?: state.quotedSnippet
        val pendingPayloads = customAttachments ?: state.pendingAttachments
        val attachments = pendingPayloads.map { it.displayName }.ifEmpty { state.attachedFileNames }
        val effectivePrompt = buildString {
            if (!quote.isNullOrBlank()) append("> ").append(quote.replace("\n", "\n> ")).append("\n\n")
            append(raw)
        }

        if (!skipResearchPlan &&
            hasWebGroundingBridge &&
            state.settings.activeProvider != AiProviderKind.LOCAL_GGUF &&
            state.settings.searchDepth in setOf(SearchDepth.DEEP_RESEARCH, SearchDepth.MAX_RESEARCH)
        ) {
            val queries = ChatSmartFeaturesHelper.buildDefaultResearchSubQueries(raw)
            if (queries.isNotEmpty()) {
                uiState.update {
                    it.copy(
                        composerText = if (customAttachments == null) "" else it.composerText,
                        researchPlan = ResearchPlanState(originalPrompt = effectivePrompt, subQueries = queries),
                    )
                }
                return
            }
        }

        generationJob?.cancel()
        generationJob = scope.launch {
            val isTemp = state.isTemporaryChat
            val sid = if (isTemp) {
                "temp_session"
            } else {
                state.sessionId ?: chatRepository.createSession(
                    title = raw.take(42),
                    provider = state.settings.activeProvider,
                ).also { sessionManager.observeSession(it) }
            }

            val receipt = attachmentAndMemoryHandler.extractAndRecordMemories(
                raw = raw,
                sessionId = sid,
                memoryEnabled = state.settings.memoryEnabled,
                isTemporaryChat = isTemp,
            )
            attachmentAndMemoryHandler.indexPendingDocChunks(
                sessionId = sid,
                pendingPayloads = pendingPayloads,
                isTemporaryChat = isTemp,
            )
            attachmentAndMemoryHandler.maybeAutoCompact(
                state = state,
                sessionId = sid,
                isTemporaryChat = isTemp,
            )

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
                memoryReceiptText = receipt.text,
                memoryReceiptId = receipt.id,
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

            uiState.update {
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
                    sessionManager.persistOrUpdateMessage(
                        sid,
                        stale.copy(
                            isStreaming = false,
                            turnMetrics = (stale.turnMetrics ?: ChatTurnMetrics()).copy(stoppedByUser = true),
                        ),
                    )
                }
            }
            sessionManager.persistOrUpdateMessage(sid, userMsg, insert = true)
            sessionManager.persistOrUpdateMessage(sid, placeholderAssistant, insert = true)
            sessionManager.persistSessionGenerating(sid, true)

            turnStreamExecutor.streamIntoAssistantMessage(
                sessionId = sid,
                assistantMessage = placeholderAssistant,
                history = state.messages,
                prompt = effectivePrompt,
                attachments = pendingPayloads,
                customSearchQueries = customSearchQueries,
                onVoiceReplyReady = onVoiceReplyReady,
            )
        }
    }

    fun regenerateAssistantMessage(messageId: String, overrideSettings: AppSettingsState?) {
        val state = uiState.value
        val sid = if (state.isTemporaryChat) "temp_session" else (state.sessionId ?: return)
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
        generationJob = scope.launch {
            uiState.update { it.copy(isGenerating = true, liveStatusText = "Connecting...") }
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
                sessionManager.persistSessionGenerating(sid, true)
                sessionManager.persistOrUpdateMessage(sid, streamingCopy)
                turnStreamExecutor.streamIntoAssistantMessage(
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
                    sessionManager.persistOrUpdateMessage(
                        sid,
                        streamingCopy.copy(
                            text = ChatWebGroundingRunner.mapGatewayError(e),
                            isStreaming = false,
                            isError = true,
                            turnMetrics = ChatTurnMetrics(
                                modelUsed = labelOverride,
                                provider = (overrideSettings ?: state.settings).activeProvider,
                                rawErrorDetail = ChatWebGroundingRunner.buildRawErrorDetail(e),
                            ),
                        ),
                    )
                    sessionManager.persistSessionGenerating(sid, false)
                }
                uiState.update {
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

    fun stopGeneration() {
        val runningJob = generationJob
        generationJob = null
        val isTemp = uiState.value.isTemporaryChat
        val sid = uiState.value.sessionId
        val streamingIds = uiState.value.messages.filter { it.isStreaming }.map { it.id }.toSet()
        runningJob?.cancel()
        ChatGenerationService.stop(appContext)
        uiState.update { state ->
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
        if (isTemp) return
        // Immediately persist stopped state to Room without blocking on network socket teardown.
        scope.launch {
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

    fun handleImagineCommand(prompt: String) {
        val clean = prompt.trim()
        if (clean.isEmpty()) {
            scope.launch { emitEffect(ChatEffect.ShowMessage("Usage: /imagine <prompt>")) }
            return
        }
        generationJob?.cancel()
        generationJob = scope.launch {
            val sid = sessionManager.ensureOrTempSessionId("Image: ${clean.take(32)}")
            val userMsg = ChatMessage(
                id = UUID.randomUUID().toString(),
                role = MessageRole.USER,
                text = "/imagine $clean",
                createdAtMs = System.currentTimeMillis(),
            )
            val placeholderId = UUID.randomUUID().toString()
            val placeholder = ChatMessage(
                id = placeholderId,
                role = MessageRole.ASSISTANT,
                text = "",
                isStreaming = true,
                modelDisplayName = "Image Generator",
                createdAtMs = System.currentTimeMillis(),
            )
            uiState.update { it.copy(isGenerating = true, liveStatusText = "Generating image...") }
            sessionManager.persistOrUpdateMessage(sid, userMsg, insert = true)
            sessionManager.persistOrUpdateMessage(sid, placeholder, insert = true)
            sessionManager.persistSessionGenerating(sid, true)

            aiGateway.generateImage(clean, uiState.value.settings).fold(
                onSuccess = { generated ->
                    val saved = ChatSmartFeaturesHelper.saveGeneratedImageFile(appContext, generated.bytes, generated.mimeType)
                    val fileMap = if (saved != null) mapOf(saved.first to saved.second) else emptyMap()
                    val body = buildString {
                        appendLine("Generated image for: *${clean}*")
                        if (generated.revisedPrompt.isNotBlank() && generated.revisedPrompt != clean) {
                            appendLine().appendLine(generated.revisedPrompt)
                        }
                    }.trim()
                    sessionManager.persistOrUpdateMessage(
                        sid,
                        placeholder.copy(
                            text = body,
                            isStreaming = false,
                            modelDisplayName = generated.modelUsed.ifBlank { "Image Generator" },
                            attachments = saved?.let { listOf(it.first) } ?: emptyList(),
                            turnMetrics = ChatTurnMetrics(
                                modelUsed = generated.modelUsed,
                                attachmentLocalFiles = fileMap,
                            ),
                        ),
                    )
                },
                onFailure = { err ->
                    sessionManager.persistOrUpdateMessage(
                        sid,
                        placeholder.copy(
                            text = ChatWebGroundingRunner.mapGatewayError(if (err is Exception) err else Exception(err)),
                            isStreaming = false,
                            isError = true,
                        ),
                    )
                },
            )
            sessionManager.persistSessionGenerating(sid, false)
            uiState.update { it.copy(isGenerating = false, liveStatusText = null) }
        }
    }
}
