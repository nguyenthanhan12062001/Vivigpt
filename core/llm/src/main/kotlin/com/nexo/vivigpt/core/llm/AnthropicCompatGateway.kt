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
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.BufferedReader

/**
 * Anthropic-compatible /v1/messages SSE client with prompt caching breakpoints,
 * ThinkingSpecs clamping (including XHIGH/MAX), CRLF-safe SSE reading, pooled key rotation,
 * and cache_write / cache_read accounting.
 */
internal class AnthropicCompatGateway(
    private val okHttp: OkHttpClient,
    private val json: Json,
) {
    suspend fun streamMessages(
        baseUrl: String,
        apiKey: String,
        modelId: String,
        history: List<ChatMessage>,
        userPrompt: String,
        systemInstruction: String,
        thinkingLevel: ThinkingLevelOption,
        imageAttachments: List<PendingAttachment> = emptyList(),
        supportedThinkingLevels: List<ThinkingLevelOption> = emptyList(),
        supportsThinking: Boolean = true,
        emitEvent: suspend (LlmStreamEvent) -> Unit,
    ) {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val url = when {
            cleanBase.endsWith("/messages") -> cleanBase
            cleanBase.endsWith("/v1") -> "$cleanBase/messages"
            else -> "$cleanBase/v1/messages"
        }

        val keys = SseStreamHelpers.parsePooledKeys(apiKey)
        val payload = buildRequestBody(
            modelId = modelId,
            history = history,
            userPrompt = userPrompt,
            systemInstruction = systemInstruction,
            thinkingLevel = thinkingLevel,
            imageAttachments = imageAttachments,
            supportedThinkingLevels = supportedThinkingLevels,
            supportsThinking = supportsThinking,
        )
        val payloadString = payload.toString()

        val maxAttempts = maxOf(1 + LlmRetryPolicy.MAX_STANDARD_RETRIES, keys.size)
        var lastError: AiGatewayException? = null

        for (attempt in 1..maxAttempts) {
            currentCoroutineContext().ensureActive()
            val activeKey = if (keys.isEmpty()) apiKey.trim() else keys[(attempt - 1) % keys.size]
            val request = Request.Builder()
                .url(url)
                .header("x-api-key", activeKey)
                .header("anthropic-version", ANTHROPIC_VERSION)
                .header("Accept", "text/event-stream")
                .post(payloadString.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            var retryDelayMs: Long? = null
            var emittedAny = false

            var completed = false
            try {
                completed = SseStreamHelpers.executeCancellable(okHttp, request) { res ->
                    if (!res.isSuccessful) {
                        val raw = withContext(Dispatchers.IO) { res.body?.string().orEmpty() }
                        val msg = "Anthropic HTTP ${res.code}: ${extractErrorMessage(raw)}"
                        val retrySec = RetryAfterParser.parseRetryAfterSeconds(res.header("Retry-After"), raw)
                        val isQuotaOrRate = res.code == 429 || (res.code == 401 && keys.size > 1)
                        if (attempt < maxAttempts && (isQuotaOrRate || LlmRetryPolicy.isRetryableFailure(null, msg, res.code))) {
                            retryDelayMs = LlmRetryPolicy.backoffDelayMs(attempt, retrySec?.toLong(), freeGateway = false)
                            return@executeCancellable false
                        } else {
                            throw AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, msg)
                        }
                    } else {
                        val bodyStream = res.body?.charStream()
                            ?: throw AiGatewayException(
                                AiGatewayException.ErrorCode.NETWORK_OR_API,
                                "Empty Anthropic response stream",
                            )

                        val textBuffer = StringBuilder()
                        val thinkingBuffer = StringBuilder()
                        var uncachedInput = 0L
                        var outputTokens = 0L
                        var cachedTokens = 0L
                        var cacheCreationTokens = 0L
                        var cacheReported = false
                        val hasThinking = ThinkingSpecs.anthropicBudgetTokens(modelId, thinkingLevel) != null
                        val firstTokenStallMs = if (hasThinking) 240_000L else 90_000L

                        BufferedReader(bodyStream).use { reader ->
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val timeout = if (emittedAny) 90_000L else firstTokenStallMs
                                val line = SseStreamHelpers.readSseLineWithStallGuard(reader, timeout) ?: break
                                val trimmed = line.trim()
                                if (trimmed.isEmpty() || trimmed.startsWith(":") || trimmed.startsWith("event:")) {
                                    continue
                                }
                                if (!trimmed.startsWith("data:")) continue
                                val data = trimmed.removePrefix("data:").trim()
                                if (data == "[DONE]") break

                                val event = runCatching { json.parseToJsonElement(data) }.getOrNull() as? JsonObject
                                    ?: continue
                                SseStreamHelpers.extractMidStreamError(event)?.let { errMsg ->
                                    throw AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, errMsg)
                                }
                                val type = event["type"]?.jsonPrimitive?.contentOrNull ?: continue

                                when (type) {
                                    "message_start" -> {
                                        val usage = event["message"]?.jsonObject?.get("usage") as? JsonObject
                                        if (usage != null) {
                                            usage["input_tokens"]?.jsonPrimitive?.longOrNull?.let { uncachedInput = it }
                                            usage["output_tokens"]?.jsonPrimitive?.longOrNull?.let { outputTokens = it }
                                            if (usage.containsKey("cache_read_input_tokens") || usage.containsKey("cache_creation_input_tokens")) {
                                                cacheReported = true
                                            }
                                            usage["cache_read_input_tokens"]?.jsonPrimitive?.longOrNull?.let {
                                                cachedTokens = it
                                            }
                                            usage["cache_creation_input_tokens"]?.jsonPrimitive?.longOrNull?.let {
                                                cacheCreationTokens = it
                                            }
                                        }
                                    }

                                    "content_block_delta" -> {
                                        val delta = event["delta"] as? JsonObject ?: continue
                                        when (delta["type"]?.jsonPrimitive?.contentOrNull) {
                                            "text_delta" -> {
                                                val chunk = delta["text"]?.jsonPrimitive?.contentOrNull
                                                if (!chunk.isNullOrEmpty()) {
                                                    textBuffer.append(chunk)
                                                    emittedAny = true
                                                    emitEvent(LlmStreamEvent.Delta(chunk))
                                                }
                                            }

                                            "thinking_delta" -> {
                                                val chunk = delta["thinking"]?.jsonPrimitive?.contentOrNull
                                                if (!chunk.isNullOrEmpty()) {
                                                    thinkingBuffer.append(chunk)
                                                    emittedAny = true
                                                    emitEvent(LlmStreamEvent.ReasoningDelta(chunk))
                                                }
                                            }
                                        }
                                    }

                                    "message_delta" -> {
                                        val usage = event["usage"] as? JsonObject
                                        if (usage != null) {
                                            usage["input_tokens"]?.jsonPrimitive?.longOrNull?.let { uncachedInput = it }
                                            usage["output_tokens"]?.jsonPrimitive?.longOrNull?.let { outputTokens = it }
                                            if (usage.containsKey("cache_read_input_tokens") || usage.containsKey("cache_creation_input_tokens")) {
                                                cacheReported = true
                                            }
                                            usage["cache_read_input_tokens"]?.jsonPrimitive?.longOrNull?.let {
                                                cachedTokens = it
                                            }
                                            usage["cache_creation_input_tokens"]?.jsonPrimitive?.longOrNull?.let {
                                                cacheCreationTokens = it
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        val full = textBuffer.toString()
                        if (full.isBlank()) {
                            throw AiGatewayException(
                                AiGatewayException.ErrorCode.NETWORK_OR_API,
                                "Anthropic returned an empty response.",
                            )
                        }
                        val totalInput = (uncachedInput + cachedTokens + cacheCreationTokens)
                            .takeIf { it > 0L } ?: estimateTokens(userPrompt)
                        val totalOutput = outputTokens.takeIf { it > 0L } ?: estimateTokens(full)
                        emitEvent(
                            LlmStreamEvent.Completed(
                                fullText = full,
                                modelUsed = modelId,
                                inputTokens = totalInput,
                                outputTokens = totalOutput,
                                cachedTokens = cachedTokens,
                                cacheWriteTokens = cacheCreationTokens,
                                cacheReported = cacheReported,
                                reasoningText = thinkingBuffer.toString(),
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
                val wrapped = AiGatewayException(
                    AiGatewayException.ErrorCode.NETWORK_OR_API,
                    e.message ?: "Anthropic request failed",
                    e,
                )
                if (emittedAny || attempt >= maxAttempts || !LlmRetryPolicy.isRetryableFailure(e, e.message)) {
                    throw wrapped
                }
                retryDelayMs = LlmRetryPolicy.backoffDelayMs(attempt, freeGateway = false)
                lastError = wrapped
            }

            val waitMs = retryDelayMs ?: break
            Log.w(TAG, "Retrying Anthropic attempt=$attempt after ${waitMs}ms")
            delay(waitMs)
        }
        throw lastError ?: AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, "Anthropic request failed")
    }

    internal fun buildRequestBody(
        modelId: String,
        history: List<ChatMessage>,
        userPrompt: String,
        systemInstruction: String,
        thinkingLevel: ThinkingLevelOption,
        imageAttachments: List<PendingAttachment> = emptyList(),
        supportedThinkingLevels: List<ThinkingLevelOption> = emptyList(),
        supportsThinking: Boolean = true,
    ): JsonObject {
        val cleanHistory = ContextHygiene.apply(CompatHistory.normalize(history)).messages
        val serialized = serializeMessages(cleanHistory, userPrompt, imageAttachments)
        val markedMessages = applyCacheBreakpoints(serialized)
        val budget = if (supportsThinking) {
            ThinkingSpecs.anthropicBudgetTokens(modelId, thinkingLevel, supportedThinkingLevels) ?: 0
        } else {
            0
        }
        return buildJsonObject {
            put("model", modelId)
            put("max_tokens", if (budget > 0) (budget + 4096).coerceAtMost(36_000) else 4096)
            put("stream", true)
            if (budget > 0) {
                putJsonObject("thinking") {
                    put("type", "enabled")
                    put("budget_tokens", budget)
                }
            }
            if (systemInstruction.isNotBlank()) {
                putJsonArray("system") {
                    add(
                        buildJsonObject {
                            put("type", "text")
                            put("text", systemInstruction)
                            putJsonObject("cache_control") { put("type", "ephemeral") }
                        },
                    )
                }
            }
            putJsonArray("messages") {
                markedMessages.forEach { add(it) }
            }
        }
    }

    internal fun applyCacheBreakpoints(messages: List<JsonObject>): List<JsonObject> {
        if (messages.isEmpty()) return messages
        val last = messages.lastIndex
        val firstUser = messages.indexOfFirst {
            it["role"]?.jsonPrimitive?.contentOrNull == "user"
        }.takeIf { it in 0 until last } ?: -1
        return messages.mapIndexed { index, msg ->
            when (index) {
                last, firstUser -> withCacheBreakpoint(msg)
                else -> msg
            }
        }
    }

    private fun withCacheBreakpoint(msg: JsonObject): JsonObject {
        val content = msg["content"] ?: return msg
        val marked: JsonElement = when (content) {
            is JsonPrimitive -> buildJsonArray {
                add(
                    buildJsonObject {
                        put("type", "text")
                        put("text", content.content)
                        putJsonObject("cache_control") { put("type", "ephemeral") }
                    },
                )
            }

            is JsonArray -> {
                val anchor = content.indexOfLast { el ->
                    el is JsonObject &&
                        el["type"]?.jsonPrimitive?.contentOrNull !in setOf("thinking", "redacted_thinking")
                }
                if (anchor < 0) return msg
                JsonArray(
                    content.mapIndexed { i, el ->
                        if (i == anchor && el is JsonObject && !el.containsKey("cache_control")) {
                            JsonObject(
                                el.toMutableMap() +
                                    ("cache_control" to buildJsonObject { put("type", "ephemeral") }),
                            )
                        } else {
                            el
                        }
                    },
                )
            }

            else -> return msg
        }
        return JsonObject(msg.toMutableMap() + ("content" to marked))
    }

    private fun serializeMessages(
        history: List<ChatMessage>,
        userPrompt: String,
        imageAttachments: List<PendingAttachment>,
    ): List<JsonObject> {
        val raw = mutableListOf<Pair<String, String>>()
        history.filter { !it.isError && it.text.isNotBlank() }.takeLast(18).forEach { msg ->
            val role = if (msg.role == MessageRole.USER) "user" else "assistant"
            if (raw.isNotEmpty() && raw.last().first == role) {
                val prev = raw.removeAt(raw.lastIndex)
                raw += role to "${prev.second}\n\n${msg.text}"
            } else {
                raw += role to msg.text
            }
        }
        val baseMessages = if (raw.isNotEmpty() && raw.last().first == "user") {
            val prev = raw.removeAt(raw.lastIndex)
            raw + ("user" to "${prev.second}\n\n$userPrompt")
        } else {
            raw + ("user" to userPrompt)
        }
        return baseMessages.mapIndexed { index, (role, text) ->
            val isLastUser = index == baseMessages.lastIndex && role == "user"
            buildJsonObject {
                put("role", role)
                if (isLastUser && imageAttachments.isNotEmpty()) {
                    putJsonArray("content") {
                        imageAttachments.forEach { img ->
                            add(
                                buildJsonObject {
                                    put("type", "image")
                                    putJsonObject("source") {
                                        put("type", "base64")
                                        put("media_type", img.mimeType.ifBlank { "image/jpeg" })
                                        put("data", img.base64Data)
                                    }
                                },
                            )
                        }
                        add(
                            buildJsonObject {
                                put("type", "text")
                                put("text", text)
                            },
                        )
                    }
                } else {
                    put("content", text)
                }
            }
        }
    }

    suspend fun fetchModels(baseUrl: String, apiKey: String): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanBase = baseUrl.trim().trimEnd('/')
            val url = when {
                cleanBase.endsWith("/models") -> cleanBase
                cleanBase.endsWith("/v1") -> "$cleanBase/models"
                else -> "$cleanBase/v1/models"
            }
            val key = SseStreamHelpers.parsePooledKeys(apiKey).firstOrNull() ?: apiKey.trim()
            val request = Request.Builder()
                .url(url)
                .header("x-api-key", key)
                .header("anthropic-version", ANTHROPIC_VERSION)
                .get()
                .build()
            okHttp.newCall(request).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("HTTP ${res.code}: ${extractErrorMessage(body)}")
                val obj = json.parseToJsonElement(body).jsonObject
                val data = obj["data"]?.jsonArray ?: JsonArray(emptyList())
                data.mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.contentOrNull }
                    .distinct()
                    .sorted()
            }
        }
    }

    private fun extractErrorMessage(raw: String): String = runCatching {
        val el = json.parseToJsonElement(raw)
        if (el is JsonObject) {
            el["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content ?: raw.take(180)
        } else {
            raw.take(180)
        }
    }.getOrDefault(raw.take(180))

    private fun estimateTokens(text: String): Long = (text.length / 4L).coerceAtLeast(1L)

    private companion object {
        const val TAG = "AnthropicCompatGateway"
        const val ANTHROPIC_VERSION = "2023-06-01"
    }
}
