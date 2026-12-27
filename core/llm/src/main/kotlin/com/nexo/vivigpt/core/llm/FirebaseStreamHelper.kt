package com.nexo.vivigpt.core.llm

import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.TextPart
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.nexo.vivigpt.core.common.CompatHistory
import com.nexo.vivigpt.core.common.ContextHygiene
import com.nexo.vivigpt.core.common.ThinkingSpecs
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.MessageRole
import com.nexo.vivigpt.core.model.PendingAttachment
import com.nexo.vivigpt.core.model.ThinkingLevelOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

internal class FirebaseStreamHelper {

    private fun createFirebaseModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstruction: String,
        enableThoughtSummaries: Boolean = level != ThinkingLevel.MINIMAL,
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
                if (enableThoughtSummaries) {
                    includeThoughts = true
                }
            }
        },
        systemInstruction = if (systemInstruction.isNotBlank()) {
            content { text(systemInstruction) }
        } else {
            null
        },
    )

    private val defaultPrimaryFirebaseModel by lazy {
        createFirebaseModel("gemini-4-hydrogen", ThinkingLevel.LOW, "", enableThoughtSummaries = true)
    }

    private val defaultFallbackFirebaseModel by lazy {
        createFirebaseModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, "", enableThoughtSummaries = false)
    }

    suspend fun streamViaFirebase(
        history: List<ChatMessage>,
        userPrompt: String,
        systemInstruction: String,
        requestedLevel: ThinkingLevelOption,
        imageAttachments: List<PendingAttachment>,
        emitEvent: suspend (LlmStreamEvent) -> Unit,
    ) {
        val clamped = ThinkingSpecs.clampLevel("gemini-4-hydrogen", requestedLevel)
        val primaryLevel = when (clamped) {
            ThinkingLevelOption.HIGH, ThinkingLevelOption.XHIGH, ThinkingLevelOption.MAX -> ThinkingLevel.HIGH
            ThinkingLevelOption.MEDIUM -> ThinkingLevel.MEDIUM
            else -> ThinkingLevel.LOW
        }
        val primary = if (systemInstruction.isBlank() && primaryLevel == ThinkingLevel.LOW) {
            defaultPrimaryFirebaseModel
        } else {
            createFirebaseModel("gemini-4-hydrogen", primaryLevel, systemInstruction, enableThoughtSummaries = true)
        }
        val fallback = if (systemInstruction.isBlank()) {
            defaultFallbackFirebaseModel
        } else {
            createFirebaseModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, systemInstruction, enableThoughtSummaries = false)
        }

        val cleanHistory = ContextHygiene.apply(CompatHistory.normalize(history)).messages
        val firebaseHistory: List<Content> = cleanHistory.takeLast(20).map { msg ->
            val role = if (msg.role == MessageRole.USER) "user" else "model"
            content(role) { text(msg.text) }
        }

        val bitmaps = imageAttachments.mapNotNull { attachment ->
            runCatching {
                val bytes = Base64.decode(attachment.base64Data, Base64.NO_WRAP)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull()
        }

        val outgoingContent: Content = content("user") {
            bitmaps.forEach { image(it) }
            text(userPrompt)
        }

        suspend fun runStream(model: GenerativeModel, modelName: String): String {
            val buffer = StringBuilder()
            val thoughtBuffer = StringBuilder()
            var inputTokens = 0L
            var outputTokens = 0L
            var cachedTokens = 0L
            var thoughtsTokens = 0L
            val chat = model.startChat(history = firebaseHistory)
            val stream = if (bitmaps.isNotEmpty()) chat.sendMessageStream(outgoingContent) else chat.sendMessageStream(userPrompt)
            stream.collect { chunk ->
                val parts = chunk.candidates.firstOrNull()?.content?.parts.orEmpty()
                var sawThoughtPart = false
                var sawTextPart = false
                for (part in parts) {
                    if (part is TextPart && part.text.isNotEmpty()) {
                        if (part.isThought) {
                            sawThoughtPart = true
                            thoughtBuffer.append(part.text)
                            emitEvent(LlmStreamEvent.ReasoningDelta(part.text))
                        } else {
                            sawTextPart = true
                            buffer.append(part.text)
                            emitEvent(LlmStreamEvent.Delta(part.text))
                        }
                    }
                }
                if (!sawThoughtPart) {
                    val thoughtDelta = chunk.thoughtSummary
                    if (!thoughtDelta.isNullOrEmpty()) {
                        thoughtBuffer.append(thoughtDelta)
                        emitEvent(LlmStreamEvent.ReasoningDelta(thoughtDelta))
                    }
                }
                if (!sawTextPart) {
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        emitEvent(LlmStreamEvent.Delta(delta))
                    }
                }
                chunk.usageMetadata?.let { usage ->
                    if (usage.promptTokenCount > 0) inputTokens = usage.promptTokenCount.toLong()
                    usage.candidatesTokenCount?.let { if (it > 0) outputTokens = it.toLong() }
                    if (usage.cachedContentTokenCount > 0) cachedTokens = usage.cachedContentTokenCount.toLong()
                    if (usage.thoughtsTokenCount > 0) thoughtsTokens = usage.thoughtsTokenCount.toLong()
                }
            }
            val result = buffer.toString()
            if (result.isBlank()) {
                throw AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, "Model returned an empty response.")
            }
            emitEvent(
                LlmStreamEvent.Completed(
                    fullText = result,
                    modelUsed = modelName,
                    inputTokens = inputTokens.takeIf { it > 0L } ?: estimateGatewayTokens(userPrompt),
                    outputTokens = outputTokens.takeIf { it > 0L } ?: estimateGatewayTokens(result),
                    cachedTokens = cachedTokens,
                    cacheReported = cachedTokens > 0L,
                    reasoningText = thoughtBuffer.toString(),
                    reasoningTokens = thoughtsTokens,
                ),
            )
            return result
        }

        try {
            withTimeout(PRIMARY_TIMEOUT_MS) { runStream(primary, "gemini-4-hydrogen") }
            return
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Firebase model timed out; failing over to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Transient Firebase AI failure; failing over to gemini-3.5-flash-lite", e)
        }

        try {
            withTimeout(FALLBACK_TIMEOUT_MS) { runStream(fallback, "gemini-3.5-flash-lite") }
        } catch (e: TimeoutCancellationException) {
            throw AiGatewayException(AiGatewayException.ErrorCode.TIMEOUT, "Request timed out.", e)
        } catch (e: CancellationException) {
            throw e
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private companion object {
        const val TAG = "ViviAiGateway"
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L
        val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded",
        )
    }
}
