package com.nexo.vivigpt.core.llm

import android.util.Log
import com.nexo.vivigpt.core.common.RetryAfterParser
import com.nexo.vivigpt.core.common.ThinkingSpecs
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.GeminiVerificationReport
import com.nexo.vivigpt.core.model.PendingAttachment
import com.nexo.vivigpt.core.model.ThinkingLevelOption
import com.nexo.vivigpt.core.model.WebCitation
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
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.BufferedReader

/**
 * Gemini Developer API BYOK streaming SSE client (:streamGenerateContent?alt=sse).
 * Verification, model discovery, ping, and image generation delegate to GeminiByokDiscoveryAndImage.
 */
internal class GeminiByokGateway(
    private val okHttp: OkHttpClient,
    private val json: Json,
) {
    private val discoveryAndImage = GeminiByokDiscoveryAndImage(okHttp, json)

    suspend fun verifyKeysAndDiscoverModels(
        rawApiKey: String,
        selectedModelId: String,
    ): Result<GeminiVerificationReport> =
        discoveryAndImage.verifyKeysAndDiscoverModels(rawApiKey, selectedModelId)

    suspend fun pingModel(
        rawApiKey: String,
        modelId: String,
    ): Result<String> = discoveryAndImage.pingModel(rawApiKey, modelId)

    suspend fun generateImage(
        prompt: String,
        rawApiKey: String,
    ): Result<GeneratedImageResult> = discoveryAndImage.generateImage(prompt, rawApiKey)

    suspend fun streamGeminiByok(
        rawApiKey: String,
        modelId: String,
        history: List<ChatMessage>,
        userPrompt: String,
        systemInstruction: String,
        thinkingLevel: ThinkingLevelOption,
        imageAttachments: List<PendingAttachment>,
        discoveredModelIds: List<String> = emptyList(),
        googleSearchGrounding: Boolean = false,
        supportedLevels: List<ThinkingLevelOption> = emptyList(),
        supportsThinkingOverride: Boolean? = null,
        emitEvent: suspend (LlmStreamEvent) -> Unit,
    ) {
        val keys = SseStreamHelpers.parsePooledKeys(rawApiKey)
        if (keys.isEmpty()) {
            throw AiGatewayException(
                AiGatewayException.ErrorCode.MISSING_BYOK_KEY,
                "Gemini BYOK API key is missing.",
            )
        }

        val initialModelId = GeminiByokProtocol.normalizeModelId(modelId)
        var activeModelId = initialModelId
        val triedModels = linkedSetOf(initialModelId)
        var includeThinkingConfig = supportsThinkingOverride ?: ThinkingSpecs.supportsThinkingConfig(activeModelId)
        var includeSystemInstruction = true
        var includeSearchTool = googleSearchGrounding
        val maxAttempts = maxOf(1 + LlmRetryPolicy.MAX_STANDARD_RETRIES, keys.size) + 4
        var lastError: AiGatewayException? = null

        for (attempt in 1..maxAttempts) {
            currentCoroutineContext().ensureActive()
            val activeKey = keys[(attempt - 1) % keys.size].trim().trim('"', '\'')
            val bodyStr = GeminiByokProtocol.buildGenerateContentPayload(
                modelId = activeModelId,
                history = history,
                userPrompt = userPrompt,
                systemInstruction = systemInstruction,
                thinkingLevel = thinkingLevel,
                imageAttachments = imageAttachments,
                includeThinkingConfig = includeThinkingConfig,
                includeSystemInstruction = includeSystemInstruction,
                googleSearchGrounding = includeSearchTool,
                supportedLevels = if (activeModelId == initialModelId) supportedLevels else emptyList(),
            )
            val req = Request.Builder()
                .url("${GeminiByokProtocol.BASE_V1BETA}/models/$activeModelId:streamGenerateContent?alt=sse")
                .header("x-goog-api-key", activeKey)
                .header("Accept", "text/event-stream")
                .post(bodyStr.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            var retryDelayMs: Long? = null
            var emittedAny = false
            var completed = false

            try {
                completed = SseStreamHelpers.executeCancellable(okHttp, req) { res ->
                    if (!res.isSuccessful) {
                        val raw = withContext(Dispatchers.IO) { res.body?.string().orEmpty() }
                        val errMessage = extractGeminiByokErrorMessage(json, raw)
                        val errorCode = GeminiByokProtocol.classifyHttpError(res.code, errMessage, raw)
                        val maskedKey = GeminiByokProtocol.maskApiKey(activeKey)
                        val msg = "Gemini BYOK ($activeModelId · $maskedKey) HTTP ${res.code}: $errMessage".take(360)
                        val lowerErr = errMessage.lowercase()

                        val isThinkingParamError = res.code == 400 && includeThinkingConfig && (
                            "thinking" in lowerErr ||
                                "includethoughts" in lowerErr ||
                                "thinking_level" in lowerErr ||
                                "thinkinglevel" in lowerErr ||
                                "thinking_budget" in lowerErr ||
                                "thinkingbudget" in lowerErr
                            )
                        val isSystemInstructionError = res.code == 400 && includeSystemInstruction && (
                            "system_instruction" in lowerErr ||
                                "systeminstruction" in lowerErr ||
                                "developer instruction" in lowerErr
                            )
                        val isSearchToolError = res.code == 400 && includeSearchTool && (
                            "googlesearch" in lowerErr ||
                                "google_search" in lowerErr ||
                                "tool" in lowerErr
                            )
                        if (isThinkingParamError && attempt < maxAttempts) {
                            includeThinkingConfig = false
                            retryDelayMs = 80L
                            lastError = AiGatewayException(errorCode, msg)
                            return@executeCancellable false
                        }
                        if (isSystemInstructionError && attempt < maxAttempts) {
                            includeSystemInstruction = false
                            retryDelayMs = 80L
                            lastError = AiGatewayException(errorCode, msg)
                            return@executeCancellable false
                        }
                        if (isSearchToolError && attempt < maxAttempts) {
                            includeSearchTool = false
                            retryDelayMs = 80L
                            lastError = AiGatewayException(errorCode, msg)
                            return@executeCancellable false
                        }
                        if (errorCode == AiGatewayException.ErrorCode.MODEL_NOT_FOUND && attempt < maxAttempts) {
                            val nextCandidate = GeminiByokProtocol
                                .select404FallbackModels(activeModelId, discoveredModelIds, triedModels)
                                .firstOrNull()
                            if (nextCandidate != null) {
                                Log.w("GeminiByokGateway", "Model $activeModelId returned HTTP ${res.code}; auto-falling back to $nextCandidate")
                                activeModelId = nextCandidate
                                triedModels += nextCandidate
                                includeThinkingConfig = ThinkingSpecs.supportsThinkingConfig(nextCandidate)
                                retryDelayMs = 100L
                                lastError = AiGatewayException(errorCode, msg)
                                return@executeCancellable false
                            }
                        }
                        if (errorCode == AiGatewayException.ErrorCode.INVALID_API_KEY && keys.size > 1 && attempt < maxAttempts) {
                            retryDelayMs = 120L
                            lastError = AiGatewayException(errorCode, msg)
                            return@executeCancellable false
                        }

                        val retrySec = RetryAfterParser.parseRetryAfterSeconds(res.header("Retry-After"), raw)
                        val isQuotaOrRate = errorCode == AiGatewayException.ErrorCode.QUOTA_EXCEEDED ||
                            (res.code == 403 && keys.size > 1)
                        if (attempt < maxAttempts && (
                                (isQuotaOrRate && keys.size > 1) ||
                                    LlmRetryPolicy.isRetryableFailure(null, msg, res.code)
                                )
                        ) {
                            retryDelayMs = if (keys.size > 1 && isQuotaOrRate) 400L else {
                                LlmRetryPolicy.backoffDelayMs(attempt, retrySec?.toLong(), freeGateway = false)
                            }
                            lastError = AiGatewayException(errorCode, msg)
                            return@executeCancellable false
                        }
                        throw AiGatewayException(errorCode, msg)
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
                        val collectedCitations = LinkedHashMap<String, WebCitation>()
                        val useLevelApi = ThinkingSpecs.usesGeminiThinkingLevelApi(activeModelId)
                        val budget = ThinkingSpecs.geminiThinkingBudget(activeModelId, thinkingLevel)
                        val firstTokenTimeoutMs = if (includeThinkingConfig && (useLevelApi || budget > 0)) 240_000L else 90_000L

                        var lastFinishReason: String? = null
                        var lastBlockReason: String? = null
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
                                (root["promptFeedback"] as? JsonObject)
                                    ?.get("blockReason")?.jsonPrimitive?.contentOrNull
                                    ?.let { lastBlockReason = it }
                                val candidates = root["candidates"] as? JsonArray ?: JsonArray(emptyList())
                                val firstCandidate = candidates.firstOrNull()?.jsonObject
                                firstCandidate?.get("finishReason")?.jsonPrimitive?.contentOrNull
                                    ?.let { lastFinishReason = it }
                                GeminiByokProtocol.extractGroundingCitations(firstCandidate).forEach { cit ->
                                    collectedCitations.putIfAbsent(cit.url, cit)
                                }
                                val parts = firstCandidate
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
                            val isSafety = !lastBlockReason.isNullOrBlank() ||
                                lastFinishReason.equals("SAFETY", ignoreCase = true) ||
                                lastFinishReason.equals("PROHIBITED_CONTENT", ignoreCase = true) ||
                                lastFinishReason.equals("RECITATION", ignoreCase = true)
                            val reasonNote = when {
                                !lastBlockReason.isNullOrBlank() -> " (blocked: $lastBlockReason)"
                                !lastFinishReason.isNullOrBlank() -> " (finishReason: $lastFinishReason)"
                                else -> ""
                            }
                            throw AiGatewayException(
                                code = if (isSafety) AiGatewayException.ErrorCode.SAFETY_BLOCKED else AiGatewayException.ErrorCode.NETWORK_OR_API,
                                message = "Gemini BYOK ($activeModelId) returned an empty response$reasonNote.",
                            )
                        }
                        emitEvent(
                            LlmStreamEvent.Completed(
                                fullText = full,
                                modelUsed = activeModelId,
                                inputTokens = inputTokens.takeIf { it > 0L } ?: (userPrompt.length / 4L).coerceAtLeast(1L),
                                outputTokens = outputTokens.takeIf { it > 0L } ?: (full.length / 4L).coerceAtLeast(1L),
                                cachedTokens = cachedTokens,
                                cacheWriteTokens = 0L,
                                cacheReported = cacheReported,
                                reasoningText = thinkingBuf.toString(),
                                reasoningTokens = thoughtsTokens,
                                fallbackModelUsed = if (activeModelId != initialModelId) activeModelId else null,
                                groundingCitations = collectedCitations.values.toList(),
                            ),
                        )
                        return@executeCancellable true
                    }
                }
                if (completed) return
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiGatewayException) {
                val nonRetryableCodes = setOf(
                    AiGatewayException.ErrorCode.INVALID_API_KEY,
                    AiGatewayException.ErrorCode.LOCATION_BLOCKED,
                    AiGatewayException.ErrorCode.SAFETY_BLOCKED,
                    AiGatewayException.ErrorCode.MODEL_NOT_FOUND,
                )
                if (emittedAny || attempt >= maxAttempts || e.code in nonRetryableCodes || !LlmRetryPolicy.isRetryableFailure(e, e.message)) {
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
            Log.w("GeminiByokGateway", "Retrying Gemini BYOK SSE attempt=$attempt ($activeModelId) after ${waitMs}ms")
            delay(waitMs)
        }
        throw lastError ?: AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, "Gemini BYOK failed")
    }
}
