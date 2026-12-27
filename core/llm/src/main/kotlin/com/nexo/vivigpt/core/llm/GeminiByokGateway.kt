package com.nexo.vivigpt.core.llm

import android.util.Log
import com.nexo.vivigpt.core.common.CompatHistory
import com.nexo.vivigpt.core.common.ContextHygiene
import com.nexo.vivigpt.core.common.RetryAfterParser
import com.nexo.vivigpt.core.common.ThinkingSpecs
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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.BufferedReader

/**
 * Gemini Developer API BYOK streaming SSE client (:streamGenerateContent?alt=sse)
 * with thinking parts, cachedContentTokenCount accounting, pooled key rotation,
 * and CRLF-safe stall guard.
 */
internal class GeminiByokGateway(
    private val okHttp: OkHttpClient,
    private val json: Json,
) {
    suspend fun streamGeminiByok(
        rawApiKey: String,
        modelId: String,
        history: List<ChatMessage>,
        userPrompt: String,
        systemInstruction: String,
        thinkingLevel: ThinkingLevelOption,
        imageAttachments: List<PendingAttachment>,
        emitEvent: suspend (LlmStreamEvent) -> Unit,
    ) {
        val keys = SseStreamHelpers.parsePooledKeys(rawApiKey)
        if (keys.isEmpty()) {
            throw AiGatewayException(
                AiGatewayException.ErrorCode.MISSING_BYOK_KEY,
                "Gemini BYOK API key is missing.",
            )
        }

        val cleanHistory = ContextHygiene.apply(CompatHistory.normalize(history)).messages
        val contents = buildJsonArray {
            cleanHistory.takeLast(18).forEach { msg ->
                add(
                    buildJsonObject {
                        put("role", if (msg.role == MessageRole.USER) "user" else "model")
                        put("parts", buildJsonArray { add(buildJsonObject { put("text", msg.text) }) })
                    },
                )
            }
            add(
                buildJsonObject {
                    put("role", "user")
                    put(
                        "parts",
                        buildJsonArray {
                            imageAttachments.forEach { img ->
                                add(
                                    buildJsonObject {
                                        putJsonObject("inline_data") {
                                            put("mime_type", img.mimeType.ifBlank { "image/jpeg" })
                                            put("data", img.base64Data)
                                        }
                                    },
                                )
                            }
                            add(buildJsonObject { put("text", userPrompt) })
                        },
                    )
                },
            )
        }

        val budget = ThinkingSpecs.geminiThinkingBudget(modelId, thinkingLevel)
        val useLevelApi = ThinkingSpecs.usesGeminiThinkingLevelApi(modelId)
        val payload = buildJsonObject {
            put("contents", contents)
            if (systemInstruction.isNotBlank()) {
                put(
                    "systemInstruction",
                    buildJsonObject {
                        put("parts", buildJsonArray { add(buildJsonObject { put("text", systemInstruction) }) })
                    },
                )
            }
            putJsonObject("generationConfig") {
                putJsonObject("thinkingConfig") {
                    if (useLevelApi) {
                        val levelStr = ThinkingSpecs.geminiApiThinkingLevelString(modelId, thinkingLevel)
                        put("thinkingLevel", levelStr)
                        if (levelStr != "MINIMAL") {
                            put("includeThoughts", true)
                        }
                    } else {
                        put("thinkingBudget", budget)
                        if (budget > 0) {
                            put("includeThoughts", true)
                        }
                    }
                }
            }
        }
        val bodyStr = payload.toString()
        val maxAttempts = maxOf(1 + LlmRetryPolicy.MAX_STANDARD_RETRIES, keys.size)
        var lastError: AiGatewayException? = null

        for (attempt in 1..maxAttempts) {
            currentCoroutineContext().ensureActive()
            val activeKey = keys[(attempt - 1) % keys.size]
            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/$modelId:streamGenerateContent?alt=sse&key=$activeKey")
                .header("Accept", "text/event-stream")
                .post(bodyStr.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            var retryDelayMs: Long? = null
            var emittedAny = false

            try {
                val response = withContext(Dispatchers.IO) { okHttp.newCall(req).execute() }
                response.use { res ->
                    if (!res.isSuccessful) {
                        val raw = withContext(Dispatchers.IO) { res.body?.string().orEmpty() }
                        val msg = "Gemini BYOK HTTP ${res.code}: $raw".take(260)
                        val retrySec = RetryAfterParser.parseRetryAfterSeconds(res.header("Retry-After"), raw)
                        val isQuotaOrRate = res.code == 429 || (res.code == 403 && keys.size > 1)
                        if (attempt < maxAttempts && (isQuotaOrRate || LlmRetryPolicy.isRetryableFailure(null, msg, res.code))) {
                            retryDelayMs = if (keys.size > 1 && isQuotaOrRate) 500L else {
                                LlmRetryPolicy.backoffDelayMs(attempt, retrySec?.toLong(), freeGateway = false)
                            }
                            lastError = AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, msg)
                        } else {
                            throw AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, msg)
                        }
                    } else {
                        val bodyStream = res.body?.charStream()
                            ?: throw AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, "Empty Gemini BYOK stream")
                        val textBuf = StringBuilder()
                        val thinkingBuf = StringBuilder()
                        var inputTokens = 0L
                        var outputTokens = 0L
                        var cachedTokens = 0L
                        var thoughtsTokens = 0L
                        var cacheReported = false
                        val firstTokenTimeoutMs = if (useLevelApi || budget > 0) 240_000L else 90_000L

                        BufferedReader(bodyStream).use { reader ->
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val timeout = if (emittedAny) 90_000L else firstTokenTimeoutMs
                                val line = SseStreamHelpers.readSseLineWithStallGuard(reader, timeout) ?: break
                                val trimmed = line.trim()
                                if (trimmed.isEmpty() || trimmed.startsWith(":")) continue
                                if (!trimmed.startsWith("data:")) continue
                                val data = trimmed.removePrefix("data:").trim()
                                if (data == "[DONE]") break

                                val root = runCatching { json.parseToJsonElement(data) }.getOrNull() as? JsonObject
                                    ?: continue
                                SseStreamHelpers.extractMidStreamError(root)?.let { errMsg ->
                                    throw AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, errMsg)
                                }
                                val candidates = root["candidates"] as? JsonArray ?: JsonArray(emptyList())
                                val parts = candidates.firstOrNull()?.jsonObject
                                    ?.get("content")?.jsonObject
                                    ?.get("parts")?.jsonArray
                                    ?: JsonArray(emptyList())

                                for (partEl in parts) {
                                    val partObj = partEl as? JsonObject ?: continue
                                    val text = partObj["text"]?.jsonPrimitive?.contentOrNull ?: continue
                                    if (text.isEmpty()) continue
                                    val isThought = partObj["thought"]?.jsonPrimitive?.booleanOrNull == true
                                    emittedAny = true
                                    if (isThought) {
                                        thinkingBuf.append(text)
                                        emitEvent(LlmStreamEvent.ReasoningDelta(text))
                                    } else {
                                        textBuf.append(text)
                                        emitEvent(LlmStreamEvent.Delta(text))
                                    }
                                }

                                val usage = root["usageMetadata"] as? JsonObject
                                if (usage != null) {
                                    usage["promptTokenCount"]?.jsonPrimitive?.longOrNull?.let { inputTokens = it }
                                    usage["candidatesTokenCount"]?.jsonPrimitive?.longOrNull?.let { outputTokens = it }
                                    usage["thoughtsTokenCount"]?.jsonPrimitive?.longOrNull?.let { thoughtsTokens = it }
                                    if (usage.containsKey("cachedContentTokenCount")) {
                                        cacheReported = true
                                        cachedTokens = usage["cachedContentTokenCount"]?.jsonPrimitive?.longOrNull ?: 0L
                                    }
                                }
                            }
                        }

                        val full = textBuf.toString()
                        if (full.isBlank()) {
                            throw AiGatewayException(
                                AiGatewayException.ErrorCode.NETWORK_OR_API,
                                "Gemini BYOK returned an empty response.",
                            )
                        }
                        emitEvent(
                            LlmStreamEvent.Completed(
                                fullText = full,
                                modelUsed = modelId,
                                inputTokens = inputTokens.takeIf { it > 0L } ?: (userPrompt.length / 4L).coerceAtLeast(1L),
                                outputTokens = outputTokens.takeIf { it > 0L } ?: (full.length / 4L).coerceAtLeast(1L),
                                cachedTokens = cachedTokens,
                                cacheReported = cacheReported,
                                reasoningText = thinkingBuf.toString(),
                                reasoningTokens = thoughtsTokens,
                            ),
                        )
                        return
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiGatewayException) {
                if (emittedAny || attempt >= maxAttempts || !LlmRetryPolicy.isRetryableFailure(e, e.message)) {
                    throw e
                }
                retryDelayMs = LlmRetryPolicy.backoffDelayMs(attempt, freeGateway = false)
                lastError = e
            } catch (e: Exception) {
                val wrapped = AiGatewayException(
                    AiGatewayException.ErrorCode.NETWORK_OR_API,
                    e.message ?: "Gemini BYOK request failed",
                    e,
                )
                if (emittedAny || attempt >= maxAttempts || !LlmRetryPolicy.isRetryableFailure(e, e.message)) {
                    throw wrapped
                }
                retryDelayMs = LlmRetryPolicy.backoffDelayMs(attempt, freeGateway = false)
                lastError = wrapped
            }

            val waitMs = retryDelayMs ?: break
            Log.w("GeminiByokGateway", "Retrying Gemini BYOK SSE attempt=$attempt after ${waitMs}ms")
            delay(waitMs)
        }
        throw lastError ?: AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, "Gemini BYOK failed")
    }
}
