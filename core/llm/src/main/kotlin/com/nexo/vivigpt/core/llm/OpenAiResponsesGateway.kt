package com.nexo.vivigpt.core.llm

import android.util.Log
import com.nexo.vivigpt.core.common.CompatHistory
import com.nexo.vivigpt.core.common.ContextHygiene
import com.nexo.vivigpt.core.common.RetryAfterParser
import com.nexo.vivigpt.core.common.ThinkingSpecs
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.MessageRole
import com.nexo.vivigpt.core.model.PendingAttachment
import com.nexo.vivigpt.core.model.ThinkingLevelOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.BufferedReader

/**
 * OpenAI Responses API (/v1/responses) streaming client with:
 * - store = false
 * - reasoning.effort + summary: "auto" + include: ["reasoning.encrypted_content"]
 * - prompt_cache_key + safety user hash
 * - CRLF-safe SSE line parsing & stall guard
 */
internal class OpenAiResponsesGateway(
    private val okHttp: OkHttpClient,
    private val json: Json,
) {
    suspend fun streamResponses(
        baseUrl: String,
        apiKey: String,
        modelId: String,
        history: List<ChatMessage>,
        userPrompt: String,
        systemInstruction: String,
        thinkingLevel: ThinkingLevelOption,
        sessionCacheSeed: String,
        imageAttachments: List<PendingAttachment> = emptyList(),
        supportedThinkingLevels: List<ThinkingLevelOption> = emptyList(),
        supportsThinking: Boolean = true,
        emitEvent: suspend (LlmStreamEvent) -> Unit,
    ) {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val url = when {
            cleanBase.endsWith("/responses") -> cleanBase
            cleanBase.endsWith("/chat/completions") -> cleanBase.removeSuffix("/chat/completions") + "/responses"
            cleanBase.endsWith("/v1") -> "$cleanBase/responses"
            else -> "$cleanBase/v1/responses"
        }

        val cleanHistory = ContextHygiene.apply(CompatHistory.normalize(history)).messages
        val effort = if (supportsThinking) {
            ThinkingSpecs.openAiReasoningEffort(modelId, thinkingLevel, supportedThinkingLevels)
        } else {
            null
        }
        val cacheKey = SseStreamHelpers.stablePromptCacheKey(AiProviderKind.OPENAI_COMPAT, sessionCacheSeed)

        val payload = buildJsonObject {
            put("model", modelId)
            put("stream", true)
            put("store", false)
            put("prompt_cache_key", cacheKey)
            put("user", cacheKey)
            if (systemInstruction.isNotBlank()) {
                put("instructions", systemInstruction)
            }
            if (effort != null) {
                putJsonObject("reasoning") {
                    put("effort", effort)
                    put("summary", "auto")
                }
                putJsonArray("include") { add("reasoning.encrypted_content") }
            }
            putJsonArray("input") {
                cleanHistory.takeLast(20).forEach { msg ->
                    val role = if (msg.role == MessageRole.USER) "user" else "assistant"
                    add(
                        buildJsonObject {
                            put("role", role)
                            put("content", msg.text)
                        },
                    )
                }
                add(
                    buildJsonObject {
                        put("role", "user")
                        if (imageAttachments.isEmpty()) {
                            put("content", userPrompt)
                        } else {
                            putJsonArray("content") {
                                add(
                                    buildJsonObject {
                                        put("type", "input_text")
                                        put("text", userPrompt)
                                    },
                                )
                                imageAttachments.forEach { img ->
                                    val mime = img.mimeType.ifBlank { "image/jpeg" }
                                    add(
                                        buildJsonObject {
                                            put("type", "input_image")
                                            put("image_url", "data:$mime;base64,${img.base64Data}")
                                        },
                                    )
                                }
                            }
                        }
                    },
                )
            }
        }

        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .header("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        val maxAttempts = 1 + LlmRetryPolicy.MAX_STANDARD_RETRIES
        var lastError: AiGatewayException? = null

        for (attempt in 1..maxAttempts) {
            currentCoroutineContext().ensureActive()
            var retryDelayMs: Long? = null
            var emittedAny = false

            var completed = false
            try {
                completed = SseStreamHelpers.executeCancellable(okHttp, request) { res ->
                    if (!res.isSuccessful) {
                        val raw = withContext(Dispatchers.IO) { res.body?.string().orEmpty() }
                        val msg = "Responses HTTP ${res.code}: $raw".take(240)
                        val retrySec = RetryAfterParser.parseRetryAfterSeconds(res.header("Retry-After"), raw)
                        if (attempt < maxAttempts && LlmRetryPolicy.isRetryableFailure(null, msg, res.code)) {
                            retryDelayMs = LlmRetryPolicy.backoffDelayMs(attempt, retrySec?.toLong(), freeGateway = false)
                            return@executeCancellable false
                        } else {
                            throw AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, msg)
                        }
                    } else {
                        val bodyStream = res.body?.charStream()
                            ?: throw AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, "Empty Responses stream")
                        val textBuf = StringBuilder()
                        val reasoningBuf = StringBuilder()
                        var usage = UsageExtractionResult()
                        val stallMs = if (effort != null) 240_000L else 90_000L

                        BufferedReader(bodyStream).use { reader ->
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val timeout = if (emittedAny) 90_000L else stallMs
                                val line = SseStreamHelpers.readSseLineWithStallGuard(reader, timeout) ?: break
                                val trimmed = line.trim()
                                if (trimmed.isEmpty() || trimmed.startsWith(":") || trimmed.startsWith("event:")) continue
                                if (!trimmed.startsWith("data:")) continue
                                val data = trimmed.removePrefix("data:").trim()
                                if (data == "[DONE]") break
                                val event = runCatching { json.parseToJsonElement(data) }.getOrNull() as? JsonObject ?: continue
                                SseStreamHelpers.extractMidStreamError(event)?.let { errMsg ->
                                    throw AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, errMsg)
                                }
                                val type = event["type"]?.jsonPrimitive?.contentOrNull.orEmpty()
                                when (type) {
                                    "response.output_text.delta" -> {
                                        val delta = event["delta"]?.jsonPrimitive?.contentOrNull
                                        if (!delta.isNullOrEmpty()) {
                                            textBuf.append(delta)
                                            emittedAny = true
                                            emitEvent(LlmStreamEvent.Delta(delta))
                                        }
                                    }
                                    "response.reasoning_summary_text.delta", "response.reasoning_text.delta" -> {
                                        val delta = event["delta"]?.jsonPrimitive?.contentOrNull
                                        if (!delta.isNullOrEmpty()) {
                                            reasoningBuf.append(delta)
                                            emittedAny = true
                                            emitEvent(LlmStreamEvent.ReasoningDelta(delta))
                                        }
                                    }
                                    "response.completed" -> {
                                        val respUsage = (event["response"] as? JsonObject)?.get("usage") as? JsonObject
                                        if (respUsage != null) {
                                            usage = SseStreamHelpers.extractUsage(respUsage)
                                        }
                                    }
                                    "response.failed" -> {
                                        val errMsg = (event["response"] as? JsonObject)
                                            ?.get("error")?.jsonObject
                                            ?.get("message")?.jsonPrimitive?.contentOrNull
                                            ?: "OpenAI Responses stream failed"
                                        throw AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, errMsg)
                                    }
                                }
                            }
                        }

                        val full = textBuf.toString()
                        if (full.isBlank()) {
                            throw AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, "Responses API returned an empty message.")
                        }
                        emitEvent(
                            LlmStreamEvent.Completed(
                                fullText = full,
                                modelUsed = modelId,
                                inputTokens = usage.inputTokens.takeIf { it > 0L } ?: (userPrompt.length / 4L).coerceAtLeast(1L),
                                outputTokens = usage.outputTokens.takeIf { it > 0L } ?: (full.length / 4L).coerceAtLeast(1L),
                                cachedTokens = usage.cachedTokens,
                                cacheWriteTokens = usage.cacheWriteTokens,
                                cacheReported = usage.cacheReported,
                                reasoningText = reasoningBuf.toString(),
                            ),
                        )
                        return@executeCancellable true
                    }
                }
                if (completed) return
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiGatewayException) {
                if (emittedAny || attempt >= maxAttempts || !LlmRetryPolicy.isRetryableFailure(e, e.message)) {
                    throw e
                }
                retryDelayMs = LlmRetryPolicy.backoffDelayMs(attempt, freeGateway = false)
                lastError = e
            } catch (e: Exception) {
                val wrapped = AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, e.message ?: "Responses failed", e)
                if (emittedAny || attempt >= maxAttempts || !LlmRetryPolicy.isRetryableFailure(e, e.message)) {
                    throw wrapped
                }
                retryDelayMs = LlmRetryPolicy.backoffDelayMs(attempt, freeGateway = false)
                lastError = wrapped
            }

            val waitMs = retryDelayMs ?: break
            Log.w("OpenAiResponsesGateway", "Retrying /responses attempt=$attempt after ${waitMs}ms")
            delay(waitMs)
        }
        throw lastError ?: AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, "Responses API failed")
    }
}
