package com.nexo.vivigpt.core.llm

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.nexo.vivigpt.core.common.SmartContextBudget
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.AppSettingsState
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.MessageRole
import com.nexo.vivigpt.core.model.ThinkingLevelOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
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
import java.util.concurrent.TimeUnit

sealed interface LlmStreamEvent {
    data class Delta(val textChunk: String) : LlmStreamEvent
    data class ReasoningDelta(val textChunk: String) : LlmStreamEvent
    data class Completed(
        val fullText: String,
        val modelUsed: String,
        val inputTokens: Long = 0L,
        val outputTokens: Long = 0L,
        val cachedTokens: Long = 0L,
        val reasoningText: String = "",
    ) : LlmStreamEvent
}

class AiGatewayException(
    val code: ErrorCode,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    enum class ErrorCode {
        FIREBASE_DISABLED,
        MISSING_BYOK_KEY,
        OFFLINE_ENGINE_PENDING,
        TIMEOUT,
        NETWORK_OR_API,
    }
}

interface AiGateway {
    fun streamChat(
        history: List<ChatMessage>,
        userPrompt: String,
        systemInstruction: String,
        settings: AppSettingsState,
    ): Flow<LlmStreamEvent>

    suspend fun verifyGeminiByokKey(apiKey: String): Result<Int>

    suspend fun fetchEndpointModels(
        baseUrl: String,
        apiKey: String,
        isAnthropic: Boolean,
    ): Result<List<String>>
}

class ViviAiGateway(
    private val firebaseBuildEnabled: Boolean,
) : AiGateway {

    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }
    private val anthropicGateway by lazy { AnthropicCompatGateway(okHttp, json) }

    private fun createFirebaseModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstruction: String,
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = if (systemInstruction.isNotBlank()) {
            content { text(systemInstruction) }
        } else {
            null
        },
    )

    // Lazy default models aligned with firebase-ai-logic-android ThinkingLevel constraints
    private val defaultPrimaryFirebaseModel by lazy {
        createFirebaseModel(
            modelName = "gemini-4-hydrogen",
            level = ThinkingLevel.LOW,
            systemInstruction = "",
        )
    }

    private val defaultFallbackFirebaseModel by lazy {
        createFirebaseModel(
            modelName = "gemini-3.5-flash-lite",
            level = ThinkingLevel.MINIMAL,
            systemInstruction = "",
        )
    }

    override fun streamChat(
        history: List<ChatMessage>,
        userPrompt: String,
        systemInstruction: String,
        settings: AppSettingsState,
    ): Flow<LlmStreamEvent> = flow {
        when (settings.activeProvider) {
            AiProviderKind.GEMINI_FREE_FIREBASE -> {
                if (!firebaseBuildEnabled || !settings.firebaseFreeEnabled) {
                    throw AiGatewayException(
                        AiGatewayException.ErrorCode.FIREBASE_DISABLED,
                        "Gemini Free (Firebase) is disabled.",
                    )
                }
                streamViaFirebase(history, userPrompt, systemInstruction, settings.thinkingLevel) { emit(it) }
            }

            AiProviderKind.GEMINI_BYOK -> {
                val key = settings.geminiByokKey.trim()
                if (key.isEmpty()) {
                    throw AiGatewayException(
                        AiGatewayException.ErrorCode.MISSING_BYOK_KEY,
                        "Gemini BYOK API key is missing.",
                    )
                }
                val modelId = settings.activeModelId.ifBlank { settings.geminiByokModelId }
                val result = callGeminiByok(key, modelId, history, userPrompt, systemInstruction)
                emit(LlmStreamEvent.Delta(result.text))
                emit(
                    LlmStreamEvent.Completed(
                        fullText = result.text,
                        modelUsed = modelId,
                        inputTokens = result.inputTokens,
                        outputTokens = result.outputTokens,
                        cachedTokens = result.cachedTokens,
                    ),
                )
            }

            AiProviderKind.KILO_GATEWAY, AiProviderKind.OPENAI_COMPAT -> {
                val custom = settings.customEndpoints.firstOrNull {
                    !it.isAnthropic && it.modelId == settings.activeModelId
                }
                val url = custom?.baseUrl?.trimEnd('/')?.let {
                    if (it.endsWith("/chat/completions")) it else "$it/chat/completions"
                } ?: "https://api.kilo.ai/api/gateway/chat/completions"
                val modelId = custom?.modelId ?: settings.activeModelId.ifBlank { "kilo-auto/free" }
                val apiKey = custom?.apiKey?.takeIf { it.isNotBlank() }
                streamOpenAiCompatible(
                    url = url,
                    apiKey = apiKey,
                    modelId = modelId,
                    history = history,
                    userPrompt = userPrompt,
                    systemInstruction = systemInstruction,
                    freeGateway = settings.activeProvider == AiProviderKind.KILO_GATEWAY,
                    emitEvent = { emit(it) },
                )
            }

            AiProviderKind.ANTHROPIC_COMPAT -> {
                val custom = settings.customEndpoints.firstOrNull {
                    it.isAnthropic && it.modelId == settings.activeModelId
                } ?: settings.customEndpoints.firstOrNull { it.isAnthropic }
                    ?: throw AiGatewayException(
                        AiGatewayException.ErrorCode.MISSING_BYOK_KEY,
                        "Add an Anthropic-compatible endpoint in Providers first.",
                    )
                anthropicGateway.streamMessages(
                    baseUrl = custom.baseUrl,
                    apiKey = custom.apiKey,
                    modelId = custom.modelId,
                    history = history,
                    userPrompt = userPrompt,
                    systemInstruction = systemInstruction,
                    thinkingLevel = settings.thinkingLevel,
                    emitEvent = { emit(it) },
                )
            }

            AiProviderKind.LOCAL_GGUF -> {
                throw AiGatewayException(
                    AiGatewayException.ErrorCode.OFFLINE_ENGINE_PENDING,
                    "Local inference requests should route via LocalInferenceBridge.",
                )
            }
        }
    }

    private suspend fun streamViaFirebase(
        history: List<ChatMessage>,
        userPrompt: String,
        systemInstruction: String,
        requestedLevel: ThinkingLevelOption,
        emitEvent: suspend (LlmStreamEvent) -> Unit,
    ) {
        // gemini-4-hydrogen rejects ThinkingLevel.MINIMAL / OFF with HTTP 400 -> clamp safely to LOW..HIGH
        val primaryLevel = when (requestedLevel) {
            ThinkingLevelOption.HIGH -> ThinkingLevel.HIGH
            ThinkingLevelOption.MEDIUM -> ThinkingLevel.MEDIUM
            else -> ThinkingLevel.LOW
        }
        val primary = if (systemInstruction.isBlank() && primaryLevel == ThinkingLevel.LOW) {
            defaultPrimaryFirebaseModel
        } else {
            createFirebaseModel("gemini-4-hydrogen", primaryLevel, systemInstruction)
        }
        val fallback = if (systemInstruction.isBlank()) {
            defaultFallbackFirebaseModel
        } else {
            createFirebaseModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, systemInstruction)
        }

        val firebaseHistory: List<Content> = history
            .filter { !it.isError && it.text.isNotBlank() }
            .takeLast(20)
            .map { msg ->
                val role = if (msg.role == MessageRole.USER) "user" else "model"
                content(role) { text(msg.text) }
            }

        suspend fun runStream(model: GenerativeModel, modelName: String): String {
            val buffer = StringBuilder()
            val chat = model.startChat(history = firebaseHistory)
            chat.sendMessageStream(userPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    emitEvent(LlmStreamEvent.Delta(delta))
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
                    inputTokens = estimateTokens(userPrompt),
                    outputTokens = estimateTokens(result),
                ),
            )
            return result
        }

        try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                runStream(primary, "gemini-4-hydrogen")
            }
            return
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Firebase model timed out; failing over to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                Log.e(TAG, "Non-transient Firebase AI failure", e)
                throw e
            }
            Log.w(TAG, "Transient Firebase AI failure; failing over to gemini-3.5-flash-lite", e)
        }

        try {
            withTimeout(FALLBACK_TIMEOUT_MS) {
                runStream(fallback, "gemini-3.5-flash-lite")
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Fallback Firebase model timed out", e)
            throw AiGatewayException(AiGatewayException.ErrorCode.TIMEOUT, "Request timed out.", e)
        } catch (e: CancellationException) {
            throw e
        }
    }

    override suspend fun verifyGeminiByokKey(apiKey: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = apiKey.trim()
            require(clean.isNotEmpty()) { "Empty API key" }
            val request = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models?key=$clean")
                .get()
                .build()
            okHttp.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("HTTP ${response.code}")
                }
                val root = json.parseToJsonElement(body).jsonObject
                root["models"]?.jsonArray?.size ?: 0
            }
        }
    }

    private data class GeminiByokResult(
        val text: String,
        val inputTokens: Long,
        val outputTokens: Long,
        val cachedTokens: Long,
    )

    override suspend fun fetchEndpointModels(
        baseUrl: String,
        apiKey: String,
        isAnthropic: Boolean,
    ): Result<List<String>> {
        if (isAnthropic) return anthropicGateway.fetchModels(baseUrl, apiKey)
        return withContext(Dispatchers.IO) {
            runCatching {
                val cleanBase = baseUrl.trim().trimEnd('/')
                val url = when {
                    cleanBase.endsWith("/models") -> cleanBase
                    cleanBase.endsWith("/chat/completions") -> cleanBase.removeSuffix("/chat/completions") + "/models"
                    else -> "$cleanBase/models"
                }
                val builder = Request.Builder().url(url).get()
                if (apiKey.isNotBlank()) {
                    builder.header("Authorization", "Bearer ${apiKey.trim()}")
                }
                okHttp.newCall(builder.build()).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (!res.isSuccessful) error("HTTP ${res.code}: ${extractErrorMessage(raw)}")
                    val obj = json.parseToJsonElement(raw).jsonObject
                    val data = obj["data"]?.jsonArray ?: JsonArray(emptyList())
                    data.mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.contentOrNull }
                        .distinct()
                        .sorted()
                }
            }
        }
    }

    private suspend fun callGeminiByok(
        apiKey: String,
        modelId: String,
        history: List<ChatMessage>,
        userPrompt: String,
        systemInstruction: String,
    ): GeminiByokResult {
        val contents = buildJsonArray {
            history.filter { !it.isError && it.text.isNotBlank() }.takeLast(16).forEach { msg ->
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
                    put("parts", buildJsonArray { add(buildJsonObject { put("text", userPrompt) }) })
                },
            )
        }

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
        }

        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$apiKey")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val maxAttempts = 1 + LlmRetryPolicy.MAX_STANDARD_RETRIES
        var lastError: AiGatewayException? = null
        for (attempt in 1..maxAttempts) {
            currentCoroutineContext().ensureActive()
            var retryDelayMs: Long? = null
            try {
                val reply = withContext(Dispatchers.IO) {
                    okHttp.newCall(req).execute().use { response ->
                        val raw = response.body?.string().orEmpty()
                        if (!response.isSuccessful) {
                            val msg = "Gemini BYOK HTTP ${response.code}: ${extractErrorMessage(raw)}"
                            val retryAfter = response.header("Retry-After")?.toLongOrNull()
                            if (attempt < maxAttempts && LlmRetryPolicy.isRetryableFailure(null, msg, response.code)) {
                                retryDelayMs = LlmRetryPolicy.backoffDelayMs(attempt, retryAfter, freeGateway = false)
                                return@use null
                            }
                            throw AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, msg)
                        }
                        val root = json.parseToJsonElement(raw).jsonObject
                        val candidates = root["candidates"]?.jsonArray ?: JsonArray(emptyList())
                        val parts = candidates.firstOrNull()?.jsonObject
                            ?.get("content")?.jsonObject
                            ?.get("parts")?.jsonArray
                            ?: JsonArray(emptyList())
                        val text = parts.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.content.orEmpty() }
                            .ifBlank { error("Empty Gemini BYOK response") }
                        val usage = root["usageMetadata"] as? JsonObject
                        val inputTok = usage?.get("promptTokenCount")?.jsonPrimitive?.longOrNull
                            ?: estimateTokens(userPrompt)
                        val outputTok = usage?.get("candidatesTokenCount")?.jsonPrimitive?.longOrNull
                            ?: estimateTokens(text)
                        val cachedTok = usage?.get("cachedContentTokenCount")?.jsonPrimitive?.longOrNull ?: 0L
                        GeminiByokResult(
                            text = text,
                            inputTokens = inputTok,
                            outputTokens = outputTok,
                            cachedTokens = cachedTok,
                        )
                    }
                }
                if (reply != null) return reply
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiGatewayException) {
                throw e
            } catch (e: Exception) {
                if (attempt < maxAttempts && LlmRetryPolicy.isRetryableFailure(e, e.message)) {
                    retryDelayMs = LlmRetryPolicy.backoffDelayMs(attempt, freeGateway = false)
                    lastError = AiGatewayException(
                        AiGatewayException.ErrorCode.NETWORK_OR_API,
                        e.message ?: "Gemini BYOK request failed",
                        e,
                    )
                } else {
                    throw AiGatewayException(
                        AiGatewayException.ErrorCode.NETWORK_OR_API,
                        e.message ?: "Gemini BYOK request failed",
                        e,
                    )
                }
            }
            val waitMs = retryDelayMs ?: break
            Log.w(TAG, "Retrying Gemini BYOK attempt=$attempt after ${waitMs}ms")
            delay(waitMs)
        }
        throw lastError ?: AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, "Gemini BYOK failed")
    }

    private suspend fun streamOpenAiCompatible(
        url: String,
        apiKey: String?,
        modelId: String,
        history: List<ChatMessage>,
        userPrompt: String,
        systemInstruction: String,
        freeGateway: Boolean,
        emitEvent: suspend (LlmStreamEvent) -> Unit,
    ) {
        val messages = buildJsonArray {
            if (systemInstruction.isNotBlank()) {
                add(
                    buildJsonObject {
                        put("role", "system")
                        put("content", systemInstruction)
                    },
                )
            }
            history.filter { !it.isError && it.text.isNotBlank() }.takeLast(16).forEach { msg ->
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
                    put("content", userPrompt)
                },
            )
        }
        val payload = buildJsonObject {
            put("model", modelId)
            put("messages", messages)
            put("stream", true)
            putJsonObject("stream_options") { put("include_usage", true) }
        }
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
        if (!apiKey.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $apiKey")
        }
        val request = builder.build()

        val maxAttempts = 1 + if (freeGateway) {
            LlmRetryPolicy.MAX_FREE_GATEWAY_RETRIES
        } else {
            LlmRetryPolicy.MAX_STANDARD_RETRIES
        }
        var lastError: AiGatewayException? = null

        for (attempt in 1..maxAttempts) {
            currentCoroutineContext().ensureActive()
            var retryDelayMs: Long? = null
            var emittedAny = false

            try {
                val response = withContext(Dispatchers.IO) { okHttp.newCall(request).execute() }
                response.use { res ->
                    if (!res.isSuccessful) {
                        val raw = withContext(Dispatchers.IO) { res.body?.string().orEmpty() }
                        val msg = "Gateway HTTP ${res.code}: ${extractErrorMessage(raw)}"
                        val retryAfter = res.header("Retry-After")?.toLongOrNull()
                        if (attempt < maxAttempts && LlmRetryPolicy.isRetryableFailure(null, msg, res.code)) {
                            retryDelayMs = LlmRetryPolicy.backoffDelayMs(attempt, retryAfter, freeGateway)
                        } else {
                            throw AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, msg)
                        }
                    } else {
                        val contentType = res.header("Content-Type").orEmpty()
                        if (!contentType.contains("event-stream", ignoreCase = true) &&
                            contentType.contains("json", ignoreCase = true)
                        ) {
                            val raw = withContext(Dispatchers.IO) { res.body?.string().orEmpty() }
                            val root = json.parseToJsonElement(raw).jsonObject
                            val choices = root["choices"]?.jsonArray ?: JsonArray(emptyList())
                            val full = choices.firstOrNull()?.jsonObject
                                ?.get("message")?.jsonObject
                                ?.get("content")?.jsonPrimitive?.content
                                .orEmpty()
                                .ifBlank { error("Empty gateway response") }
                            val usageObj = root["usage"] as? JsonObject
                            val inTok = usageObj?.get("prompt_tokens")?.jsonPrimitive?.longOrNull
                                ?: estimateTokens(userPrompt)
                            val outTok = usageObj?.get("completion_tokens")?.jsonPrimitive?.longOrNull
                                ?: estimateTokens(full)
                            val cachedTok = (usageObj?.get("prompt_tokens_details") as? JsonObject)
                                ?.get("cached_tokens")?.jsonPrimitive?.longOrNull ?: 0L
                            emitEvent(LlmStreamEvent.Delta(full))
                            emitEvent(
                                LlmStreamEvent.Completed(
                                    fullText = full,
                                    modelUsed = modelId,
                                    inputTokens = inTok,
                                    outputTokens = outTok,
                                    cachedTokens = cachedTok,
                                ),
                            )
                            return
                        }

                        val bodyStream = res.body?.charStream()
                            ?: throw AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, "Empty gateway stream")
                        val buffer = StringBuilder()
                        val reasoningBuffer = StringBuilder()
                        var reportedInputTokens = 0L
                        var reportedOutputTokens = 0L
                        var reportedCachedTokens = 0L
                        BufferedReader(bodyStream).use { reader ->
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val line = withContext(Dispatchers.IO) { reader.readLine() } ?: break
                                val trimmed = line.trim()
                                if (trimmed.isEmpty() || trimmed.startsWith(":")) continue
                                if (!trimmed.startsWith("data:")) continue
                                val data = trimmed.removePrefix("data:").trim()
                                if (data == "[DONE]") break
                                val obj = runCatching { json.parseToJsonElement(data) }.getOrNull() as? JsonObject
                                    ?: continue
                                val usageObj = obj["usage"] as? JsonObject
                                if (usageObj != null) {
                                    usageObj["prompt_tokens"]?.jsonPrimitive?.longOrNull?.let { reportedInputTokens = it }
                                    usageObj["completion_tokens"]?.jsonPrimitive?.longOrNull?.let { reportedOutputTokens = it }
                                    (usageObj["prompt_tokens_details"] as? JsonObject)
                                        ?.get("cached_tokens")?.jsonPrimitive?.longOrNull
                                        ?.let { reportedCachedTokens = it }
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
                                modelUsed = modelId,
                                inputTokens = reportedInputTokens.takeIf { it > 0L } ?: estimateTokens(userPrompt),
                                outputTokens = reportedOutputTokens.takeIf { it > 0L } ?: estimateTokens(full),
                                cachedTokens = reportedCachedTokens,
                                reasoningText = reasoningBuffer.toString(),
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
        val choice = obj["choices"]?.jsonArray?.firstOrNull()?.jsonObject
            ?: return OpenAiSseParts(null, null)
        val delta = choice["delta"] as? JsonObject
        val msg = choice["message"] as? JsonObject
        val content = delta?.get("content")?.jsonPrimitive?.contentOrNull
            ?: msg?.get("content")?.jsonPrimitive?.contentOrNull
        val reasoning = delta?.get("reasoning_content")?.jsonPrimitive?.contentOrNull
            ?: delta?.get("reasoning")?.jsonPrimitive?.contentOrNull
        return OpenAiSseParts(content = content, reasoning = reasoning)
    }

    private fun extractErrorMessage(raw: String): String = runCatching {
        val el = json.parseToJsonElement(raw)
        if (el is JsonObject) {
            el["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content ?: raw.take(180)
        } else {
            raw.take(180)
        }
    }.getOrDefault(raw.take(180))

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

    private fun estimateTokens(text: String): Long = SmartContextBudget.estimateTokens(text)

    private fun estimateContextTokens(
        systemInstruction: String,
        history: List<ChatMessage>,
        userPrompt: String,
    ): Long {
        val sys = if (systemInstruction.isNotBlank()) estimateTokens(systemInstruction) else 0L
        val hist = history.filter { !it.isError && it.text.isNotBlank() }.sumOf { estimateTokens(it.text) + 3L }
        val prompt = estimateTokens(userPrompt) + 3L
        return (sys + hist + prompt).coerceAtLeast(1L)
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
