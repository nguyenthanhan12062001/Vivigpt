package com.nexo.vivigpt.feature.chat.impl

import android.content.Context
import com.nexo.vivigpt.core.common.ContextHygiene
import com.nexo.vivigpt.core.common.ModelPricing
import com.nexo.vivigpt.core.common.SmartAutoRouter
import com.nexo.vivigpt.core.data.ChatRepository
import com.nexo.vivigpt.core.data.MemoryRepository
import com.nexo.vivigpt.core.data.UsageRepository
import com.nexo.vivigpt.core.llm.AiGateway
import com.nexo.vivigpt.core.llm.AiGatewayException
import com.nexo.vivigpt.core.llm.LlmStreamEvent
import com.nexo.vivigpt.core.model.AnswerVersion
import com.nexo.vivigpt.core.model.AppSettingsState
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.ChatTurnMetrics
import com.nexo.vivigpt.core.model.DefaultModelCatalog
import com.nexo.vivigpt.core.model.PendingAttachment
import com.nexo.vivigpt.core.model.QueueEntry
import com.nexo.vivigpt.core.model.TurnActivityStep
import com.nexo.vivigpt.core.model.WebCitation
import com.nexo.vivigpt.feature.web.api.WebGroundingBridge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.util.UUID

internal class ChatTurnStreamExecutor(
    private val firebaseBuildEnabled: Boolean,
    private val chatRepository: ChatRepository,
    private val memoryRepository: MemoryRepository,
    private val usageRepository: UsageRepository,
    private val aiGateway: AiGateway,
    private val webGroundingBridge: WebGroundingBridge?,
    private val sessionManager: ChatSessionManager,
    private val appContext: Context?,
    private val uiState: MutableStateFlow<ChatUiState>,
    private val onDrainQueueEntry: (QueueEntry) -> Unit,
) {
    suspend fun streamIntoAssistantMessage(
        sessionId: String,
        assistantMessage: ChatMessage,
        history: List<ChatMessage>,
        prompt: String,
        appendAsNewVersion: Boolean = false,
        attachments: List<PendingAttachment> = emptyList(),
        settingsOverride: AppSettingsState? = null,
        customSearchQueries: List<String> = emptyList(),
        onVoiceReplyReady: ((String, String) -> Unit)? = null,
    ) {
        val startedMs = System.currentTimeMillis()
        val rawSettings = settingsOverride ?: uiState.value.settings
        val routeDecision = if (rawSettings.activeModelId == DefaultModelCatalog.AUTO_ROUTER_MODEL_ID) {
            SmartAutoRouter.resolve(
                prompt = prompt,
                attachments = attachments,
                settings = rawSettings,
                firebaseBuildEnabled = firebaseBuildEnabled,
                isOnline = ChatSmartFeaturesHelper.isNetworkOnline(appContext),
                kiloCatalog = uiState.value.kiloCatalogModels,
                discoveredGeminiModels = uiState.value.discoveredGeminiModels,
                localModels = uiState.value.localModels,
            )
        } else {
            null
        }
        val settings = if (routeDecision != null) {
            rawSettings.copy(
                activeProvider = routeDecision.provider,
                activeModelId = routeDecision.modelId,
                thinkingLevel = routeDecision.suggestedThinking,
            )
        } else {
            rawSettings
        }
        val activeAssistant = if (routeDecision != null) {
            assistantMessage.copy(modelDisplayName = routeDecision.displayName)
        } else {
            assistantMessage
        }
        val modelsDevMap = uiState.value.modelsDevMap
        val buffer = StringBuilder()
        val reasoningBuffer = StringBuilder()
        var citations: List<WebCitation> = emptyList()
        var deepReadExcerpts = ""
        var wasCancelled = false
        val activitySteps = mutableListOf<TurnActivityStep>()
        if (routeDecision != null) {
            activitySteps += TurnActivityStep(
                label = "Smart Router -> ${routeDecision.displayName}",
                detail = routeDecision.reason,
                done = true,
            )
        }

        fun pushActivity(statusText: String?) {
            uiState.update {
                it.copy(
                    liveStatusText = statusText,
                    turnActivitySteps = activitySteps.toList(),
                    activeTurnStartedAtMs = startedMs,
                )
            }
        }

        ChatGenerationService.start(appContext, activeAssistant.modelDisplayName)
        pushActivity("Connecting...")

        try {
            val webResult = ChatWebGroundingRunner.runWebSearchIfNeeded(
                webGroundingBridge = webGroundingBridge,
                settings = settings,
                history = history,
                prompt = prompt,
                customSearchQueries = customSearchQueries,
                activitySteps = activitySteps,
                onSearchStateChanged = { searching -> uiState.update { it.copy(isSearchingWeb = searching) } },
                pushActivity = ::pushActivity,
            )
            citations = webResult.citations
            deepReadExcerpts = webResult.deepReadExcerpts

            val ragExcerpts = ChatWebGroundingRunner.buildRagExcerpts(
                isTemporaryChat = uiState.value.isTemporaryChat,
                sessionId = sessionId,
                prompt = prompt,
                tempDocChunks = sessionManager.tempDocChunks,
                chatRepository = chatRepository,
                activitySteps = activitySteps,
            )

            activitySteps += TurnActivityStep(
                label = "Generating with ${activeAssistant.modelDisplayName}",
                detail = "",
                done = false,
            )
            pushActivity("Thinking...")

            val systemInstruction = ChatCommandHelper.buildSystemInstruction(
                state = uiState.value,
                memoryRepository = memoryRepository,
            )
            val dynamicContext = ChatCommandHelper.buildTurnDynamicContext(
                state = uiState.value,
                memoryRepository = memoryRepository,
                citations = citations,
                deepReadExcerpts = deepReadExcerpts,
                ragExcerpts = ragExcerpts,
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
                        sessionManager.persistOrUpdateMessage(
                            sessionId,
                            activeAssistant.copy(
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
                        sessionManager.persistOrUpdateMessage(
                            sessionId,
                            activeAssistant.copy(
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
                        val mergedCitations = (citations + event.groundingCitations)
                            .distinctBy { it.url.trimEnd('/').lowercase() }
                        citations = mergedCitations
                        val finalizedSteps = activitySteps.map { step ->
                            if (step.done) step else step.copy(done = true)
                        }
                        val newVersion = AnswerVersion(
                            id = UUID.randomUUID().toString(),
                            text = event.fullText,
                            reasoningText = finalReasoning,
                            reasoningDurationMs = elapsed,
                            citations = mergedCitations,
                            modelDisplayName = event.modelUsed,
                            createdAtMs = completedAt,
                        )
                        val updatedVersions = if (appendAsNewVersion) activeAssistant.versions + newVersion else listOf(newVersion)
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
                        sessionManager.persistOrUpdateMessage(
                            sessionId,
                            activeAssistant.copy(
                                text = event.fullText,
                                reasoningText = finalReasoning,
                                reasoningDurationMs = elapsed,
                                citations = mergedCitations,
                                isStreaming = false,
                                isError = false,
                                modelDisplayName = event.modelUsed,
                                versions = updatedVersions,
                                activeVersionIndex = updatedVersions.lastIndex.coerceAtLeast(0),
                                turnMetrics = turnMetrics,
                            ),
                        )
                        if (!uiState.value.isTemporaryChat && sessionId != "temp_session") {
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
                        onVoiceReplyReady?.invoke(activeAssistant.id, event.fullText)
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
                sessionManager.persistOrUpdateMessage(
                    sessionId,
                    activeAssistant.copy(
                        text = partial.ifBlank { activeAssistant.text },
                        reasoningText = reasoningBuffer.toString(),
                        reasoningDurationMs = elapsed,
                        citations = citations,
                        isStreaming = false,
                        turnMetrics = ChatTurnMetrics(
                            elapsedMs = elapsed,
                            modelUsed = activeAssistant.modelDisplayName,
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
                uiState.update { it.copy(harnessLimitDialog = e.harnessLimitInfo) }
            }
            val rawDetail = ChatWebGroundingRunner.buildRawErrorDetail(e)
            val errSteps = activitySteps.mapIndexed { idx, step ->
                if (!step.done && idx == activitySteps.lastIndex) step.copy(done = true, isError = true) else step
            }
            withContext(NonCancellable) {
                runCatching {
                    sessionManager.persistOrUpdateMessage(
                        sessionId,
                        activeAssistant.copy(
                            text = ChatWebGroundingRunner.mapGatewayError(e),
                            reasoningText = reasoningBuffer.toString(),
                            citations = citations,
                            isStreaming = false,
                            isError = true,
                            turnMetrics = ChatTurnMetrics(
                                elapsedMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(100L),
                                modelUsed = activeAssistant.modelDisplayName,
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
                sessionManager.persistSessionGenerating(sessionId, false)
            }
            uiState.update { state ->
                val remaining = if (!wasCancelled && state.queuedEntries.isNotEmpty() &&
                    (state.sessionId == sessionId || state.isTemporaryChat)
                ) {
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
            nextEntry?.let(onDrainQueueEntry)
        }
    }
}
