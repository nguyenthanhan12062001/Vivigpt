package com.nexo.vivigpt.core.llm

import android.util.Log
import com.nexo.vivigpt.core.common.CompatHistory
import com.nexo.vivigpt.core.common.ContextHygiene
import com.nexo.vivigpt.core.common.RetryAfterParser
import com.nexo.vivigpt.core.common.ThinkingSpecs
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.CatalogModelInfo
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.HarnessRateLimitInfo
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
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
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

internal class OpenAiCompatStreamClient(
    private val okHttp: OkHttpClient,
    private val json: Json,
) {
    suspend fun fetchModels(baseUrl: String, apiKey: String): Result<List<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanBase = baseUrl.trim().trimEnd('/')
                val url = when {
                    cleanBase.endsWith("/models") -> cleanBase
                    cleanBase.endsWith("/chat/completions") -> cleanBase.removeSuffix("/chat/completions") + "/models"
                    else -> "$cleanBase/models"
                }
                val builder = Request.Builder().url(url).get()
                val firstKey = SseStreamHelpers.parsePooledKeys(apiKey).firstOrNull()
                if (!firstKey.isNullOrBlank()) {
                    builder.header("Authorization", "Bearer $firstKey")
                }
                okHttp.newCall(builder.build()).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (!res.isSuccessful) error("HTTP ${res.code}: ${extractGatewayErrorMessage(json, raw)}")
                    val obj = json.parseToJsonElement(raw).jsonObject
                    val data = obj["data"]?.jsonArray ?: JsonArray(emptyList())
                    data.mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.contentOrNull }.distinct().sorted()
                }
            }
        }

    suspend fun streamOpenAiCompatible(
        url: String,
        rawApiKey: String?,
        modelId: String,
        history: List<ChatMessage>,
        userPrompt: String,
        systemInstruction: String,
        thinkingLevel: ThinkingLevelOption,
        freeGateway: Boolean,
        sessionSeed: String,
        imageAttachments: List<PendingAttachment>,
        kiloCatalog: List<CatalogModelInfo> = emptyList(),
        modelsDevMap: Map<String, CatalogModelInfo> = emptyMap(),
        emitEvent: suspend (LlmStreamEvent) -> Unit,
    ) {
        val cleanHistory = ContextHygiene.apply(CompatHistory.normalize(history)).messages
        val isOpenRouter = "openrouter.ai" in url.lowercase()
        val isPollinations = "pollinations.ai" in url.lowercase()
        val keys = SseStreamHelpers.parsePooledKeys(rawApiKey)
        val cacheKey = SseStreamHelpers.stablePromptCacheKey(
            if (freeGateway) AiProviderKind.KILO_GATEWAY else AiProviderKind.OPENAI_COMPAT,
            sessionSeed,
        )

        val messages = buildJsonArray {
            if (systemInstruction.isNotBlank()) {
                add(
                    buildJsonObject {
                        put("role", "system")
                        if (isOpenRouter) {
                            putJsonArray("content") {
                                add(
                                    buildJsonObject {
                                        put("type", "text")
                                        put("text", systemInstruction)
                                        putJsonObject("cache_control") { put("type", "ephemeral") }
                                    },
                                )
                            }
                        } else {
                            put("content", systemInstruction)
                        }
                    },
                )
            }
            cleanHistory.takeLast(18).forEach { msg ->
                add(
                    buildJsonObject {
                        put("role", if (msg.role == MessageRole.USER) "user" else "assistant")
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
                        put(
                            "content",
                            buildJsonArray {
                                add(
                                    buildJsonObject {
                                        put("type", "text")
                                        put("text", userPrompt)
                                    },
                                )
                                imageAttachments.forEach { img ->
                                    val mime = img.mimeType.ifBlank { "image/jpeg" }
                                    add(
                                        buildJsonObject {
                                            put("type", "image_url")
                                            putJsonObject("image_url") {
                                                put("url", "data:$mime;base64,${img.base64Data}")
                                            }
                                        },
                                    )
                                }
                            },
                        )
                    }
                },
            )
        }

        fun resolveActiveEffort(targetModel: String, minimal: Boolean): String? {
            if (isPollinations || minimal) return null
            val targetCap = ThinkingSpecs.resolveCapability(
                provider = if (freeGateway) AiProviderKind.KILO_GATEWAY else AiProviderKind.OPENAI_COMPAT,
                modelId = targetModel,
                kiloCatalog = kiloCatalog,
                modelsDevMap = modelsDevMap,
            )
            return if (targetCap.supportsThinking) {
                ThinkingSpecs.openAiReasoningEffort(targetModel, thinkingLevel, targetCap.supportedLevels)
            } else {
                null
            }
        }

        fun buildPayloadJson(targetModel: String, minimal: Boolean, effort: String?): String = buildJsonObject {
            put("model", targetModel)
            put("messages", messages)
            put("stream", true)
            if (!isPollinations && !minimal) {
                putJsonObject("stream_options") { put("include_usage", true) }
                put("prompt_cache_key", cacheKey)
                put("user", cacheKey)
                if (effort != null) {
                    put("reasoning_effort", effort)
                }
            }
        }.toString()

        var activeUrl = url
        var activeModel = modelId
        var minimalPayload = false
        var triedAltKiloUrl = false
        var triedKiloAutoFallback = false
        var triedPollinationsFallback = false
        val maxAttempts = maxOf(
            1 + if (freeGateway) LlmRetryPolicy.MAX_FREE_GATEWAY_RETRIES else LlmRetryPolicy.MAX_STANDARD_RETRIES,
            keys.size,
        ) + if (freeGateway) 4 else 0
        var lastError: AiGatewayException? = null

        for (attempt in 1..maxAttempts) {
            currentCoroutineContext().ensureActive()
            val activeKey = if (keys.isEmpty()) null else keys[(attempt - 1) % keys.size]
            val activeIsPollinations = "pollinations.ai" in activeUrl.lowercase()
            val activeMinimal = minimalPayload || activeIsPollinations
            val activeEffort = resolveActiveEffort(activeModel, activeMinimal)
            val payloadString = buildPayloadJson(activeModel, activeMinimal, activeEffort)
            val builder = Request.Builder()
                .url(activeUrl)
                .header("Accept", "text/event-stream")
                .header("User-Agent", "ViviGPT-Android/1.0")
                .header("HTTP-Referer", "https://vivigpt.nexo.app")
                .header("X-Title", "ViviGPT")
                .post(payloadString.toRequestBody("application/json; charset=utf-8".toMediaType()))
            if (!activeKey.isNullOrBlank()) {
                builder.header("Authorization", "Bearer $activeKey")
            }
            val request = builder.build()

            var retryDelayMs: Long? = null
            var emittedAny = false

            var completed = false
            try {
                completed = SseStreamHelpers.executeCancellable(okHttp, request) { res ->
                    if (!res.isSuccessful) {
                        val raw = withContext(Dispatchers.IO) { res.body?.string().orEmpty() }
                        val errText = extractGatewayErrorMessage(json, raw)
                        val msg = "Gateway HTTP ${res.code}: $errText"
                        val harnessClass = RetryAfterParser.classifyHarnessError(
                            httpStatus = res.code,
                            responseBody = raw,
                            retryAfterHeader = res.header("Retry-After"),
                        )
                        if (freeGateway && harnessClass != null && harnessClass.isQuotaExhausted) {
                            throw AiGatewayException(
                                code = AiGatewayException.ErrorCode.HARNESS_FREE_LIMIT,
                                message = msg,
                                harnessLimitInfo = HarnessRateLimitInfo(
                                    modelId = activeModel,
                                    isQuotaExhausted = true,
                                    retryAfterSeconds = harnessClass.retryAfterSeconds,
                                    detail = errText,
                                ),
                            )
                        }
                        val isRouteOrProviderReject = res.code in setOf(400, 401, 403, 404, 502, 503)
                        if (freeGateway && attempt < maxAttempts && isRouteOrProviderReject) {
                            when {
                                res.code in setOf(400, 404) && !minimalPayload -> {
                                    minimalPayload = true
                                    retryDelayMs = 120L
                                    lastError = AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, msg)
                                    return@executeCancellable false
                                }
                                !triedAltKiloUrl && activeUrl == KiloCatalogUrls.KILO_CHAT_URL -> {
                                    triedAltKiloUrl = true
                                    activeUrl = KiloCatalogUrls.KILO_CHAT_ALT_URL
                                    retryDelayMs = 180L
                                    lastError = AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, msg)
                                    return@executeCancellable false
                                }
                                !triedKiloAutoFallback && activeModel != "kilo-auto/free" && !activeIsPollinations -> {
                                    triedKiloAutoFallback = true
                                    activeModel = "kilo-auto/free"
                                    activeUrl = KiloCatalogUrls.KILO_CHAT_ALT_URL
                                    minimalPayload = true
                                    retryDelayMs = 220L
                                    Log.w(TAG, "Kilo model $modelId returned HTTP ${res.code}; falling back to kilo-auto/free")
                                    lastError = AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, msg)
                                    return@executeCancellable false
                                }
                                !triedPollinationsFallback && !activeIsPollinations && activeKey.isNullOrBlank() && imageAttachments.isEmpty() -> {
                                    triedPollinationsFallback = true
                                    activeModel = "openai-fast"
                                    activeUrl = KiloCatalogUrls.POLLINATIONS_CHAT_URL
                                    minimalPayload = true
                                    retryDelayMs = 250L
                                    Log.w(TAG, "Kilo gateway returned HTTP ${res.code}; falling back to keyless openai-fast")
                                    lastError = AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, msg)
                                    return@executeCancellable false
                                }
                            }
                        }
                        val retrySec = RetryAfterParser.parseRetryAfterSeconds(res.header("Retry-After"), raw)
                        val isKeyRotatable = (res.code == 401 || res.code == 429) && keys.size > 1
                        if (attempt < maxAttempts && (isKeyRotatable || LlmRetryPolicy.isRetryableFailure(null, msg, res.code))) {
                            retryDelayMs = if (isKeyRotatable && res.code == 401) 350L else {
                                LlmRetryPolicy.backoffDelayMs(attempt, retrySec?.toLong(), freeGateway)
                            }
                            lastError = AiGatewayException(
                                code = if (freeGateway && res.code == 429) AiGatewayException.ErrorCode.HARNESS_FREE_LIMIT else AiGatewayException.ErrorCode.NETWORK_OR_API,
                                message = msg,
                                harnessLimitInfo = harnessClass?.let {
                                    HarnessRateLimitInfo(activeModel, it.isQuotaExhausted, it.retryAfterSeconds, errText)
                                },
                            )
                            return@executeCancellable false
                        } else {
                            throw AiGatewayException(
                                code = if (freeGateway && harnessClass != null) AiGatewayException.ErrorCode.HARNESS_FREE_LIMIT else AiGatewayException.ErrorCode.NETWORK_OR_API,
                                message = msg,
                                harnessLimitInfo = harnessClass?.let {
                                    HarnessRateLimitInfo(activeModel, it.isQuotaExhausted, it.retryAfterSeconds, errText)
                                },
                            )
                        }
                    } else {
                        val contentType = res.header("Content-Type").orEmpty()
                        if (!contentType.contains("event-stream", ignoreCase = true) &&
                            contentType.contains("json", ignoreCase = true)
                        ) {
                            val raw = withContext(Dispatchers.IO) { res.body?.string().orEmpty() }
                            val root = json.parseToJsonElement(raw).jsonObject
                            SseStreamHelpers.extractMidStreamError(root)?.let { err ->
                                throw AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, err)
                            }
                            val choices = root["choices"]?.jsonArray ?: JsonArray(emptyList())
                            val msgObj = choices.firstOrNull()?.jsonObject?.get("message")?.jsonObject
                            val full = SseStreamHelpers.extractContentDelta(msgObj)
                                .orEmpty()
                                .ifBlank {
                                    throw AiGatewayException(
                                        AiGatewayException.ErrorCode.NETWORK_OR_API,
                                        "Empty gateway response",
                                    )
                                }
                            val usage = SseStreamHelpers.extractUsage(root["usage"] as? JsonObject)
                            val reasoningText = SseStreamHelpers.extractReasoningDelta(msgObj).orEmpty()
                            if (reasoningText.isNotEmpty()) emitEvent(LlmStreamEvent.ReasoningDelta(reasoningText))
                            emitEvent(LlmStreamEvent.Delta(full))
                            emitEvent(
                                LlmStreamEvent.Completed(
                                    fullText = full,
                                    modelUsed = activeModel,
                                    inputTokens = usage.inputTokens.takeIf { it > 0L } ?: estimateGatewayTokens(userPrompt),
                                    outputTokens = usage.outputTokens.takeIf { it > 0L } ?: estimateGatewayTokens(full),
                                    cachedTokens = usage.cachedTokens,
                                    cacheWriteTokens = usage.cacheWriteTokens,
                                    cacheReported = usage.cacheReported,
                                    reasoningText = reasoningText,
                                    fallbackModelUsed = if (activeModel != modelId) activeModel else null,
                                ),
                            )
                            return@executeCancellable true
                        }

                        val bodyStream = res.body?.charStream()
                            ?: throw AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, "Empty gateway stream")
                        val buffer = StringBuilder()
                        val reasoningBuffer = StringBuilder()
                        var usage = UsageExtractionResult()
                        val firstTokenTimeoutMs = if (activeEffort != null) 240_000L else 90_000L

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
                                val obj = runCatching { json.parseToJsonElement(data) }.getOrNull() as? JsonObject ?: continue
                                SseStreamHelpers.extractMidStreamError(obj)?.let { err ->
                                    throw AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, err)
                                }
                                (obj["usage"] as? JsonObject)?.let { usageObj ->
                                    usage = SseStreamHelpers.extractUsage(usageObj)
                                }
                                val parsed = extractSseParts(obj)
                                if (!parsed.reasoning.isNullOrEmpty()) {
                                    reasoningBuffer.append(parsed.reasoning)
                                    emittedAny = true
                                    emitEvent(LlmStreamEvent.ReasoningDelta(parsed.reasoning))
                                }
                                if (!parsed.content.isNullOrEmpty()) {
                                    buffer.append(parsed.content)
                                    emittedAny = true
                                    emitEvent(LlmStreamEvent.Delta(parsed.content))
                                }
                            }
                        }
                        val full = buffer.toString()
                        if (full.isBlank()) {
                            throw AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, "Empty gateway response")
                        }
                        emitEvent(
                            LlmStreamEvent.Completed(
                                fullText = full,
                                modelUsed = activeModel,
                                inputTokens = usage.inputTokens.takeIf { it > 0L } ?: estimateGatewayTokens(userPrompt),
                                outputTokens = usage.outputTokens.takeIf { it > 0L } ?: estimateGatewayTokens(full),
                                cachedTokens = usage.cachedTokens,
                                cacheWriteTokens = usage.cacheWriteTokens,
                                cacheReported = usage.cacheReported,
                                reasoningText = reasoningBuffer.toString(),
                                fallbackModelUsed = if (activeModel != modelId) activeModel else null,
                            ),
                        )
                        return@executeCancellable true
                    }
                }
                if (completed) return
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiGatewayException) {
                if (e.code == AiGatewayException.ErrorCode.HARNESS_FREE_LIMIT && e.harnessLimitInfo?.isQuotaExhausted == true) {
                    throw e
                }
                if (emittedAny || attempt >= maxAttempts || !LlmRetryPolicy.isRetryableFailure(e, e.message)) {
                    throw e
                }
                retryDelayMs = LlmRetryPolicy.backoffDelayMs(attempt, freeGateway = freeGateway)
                lastError = e
            } catch (e: Exception) {
                val wrapped = AiGatewayException(
                    AiGatewayException.ErrorCode.NETWORK_OR_API,
                    e.message ?: "Gateway request failed",
                    e,
                )
                if (emittedAny || attempt >= maxAttempts || !LlmRetryPolicy.isRetryableFailure(e, e.message)) {
                    throw wrapped
                }
                retryDelayMs = LlmRetryPolicy.backoffDelayMs(attempt, freeGateway = freeGateway)
                lastError = wrapped
            }

            val waitMs = retryDelayMs ?: break
            Log.w(TAG, "Retrying OpenAI/Kilo gateway attempt=$attempt after ${waitMs}ms")
            delay(waitMs)
        }
        throw lastError ?: AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, "Gateway request failed")
    }

    private data class OpenAiSseParts(val content: String?, val reasoning: String?)

    private fun extractSseParts(obj: JsonObject): OpenAiSseParts {
        val choice = obj["choices"]?.jsonArray?.firstOrNull()?.jsonObject ?: return OpenAiSseParts(null, null)
        val delta = choice["delta"] as? JsonObject
        val msg = choice["message"] as? JsonObject
        val content = SseStreamHelpers.extractContentDelta(delta) ?: SseStreamHelpers.extractContentDelta(msg)
        val reasoning = SseStreamHelpers.extractReasoningDelta(delta) ?: SseStreamHelpers.extractReasoningDelta(msg)
        return OpenAiSseParts(content = content, reasoning = reasoning)
    }

    private companion object {
        const val TAG = "ViviAiGateway"
    }
}
