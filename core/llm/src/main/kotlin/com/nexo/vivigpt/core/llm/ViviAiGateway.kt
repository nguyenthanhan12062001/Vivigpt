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
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.AppSettingsState
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.MessageRole
import com.nexo.vivigpt.core.model.ThinkingLevelOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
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
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.BufferedReader
import java.util.concurrent.TimeUnit

sealed interface LlmStreamEvent {
    data class Delta(val textChunk: String) : LlmStreamEvent
    data class Completed(
        val fullText: String,
        val modelUsed: String,
        val inputTokens: Long = 0L,
        val outputTokens: Long = 0L,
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
}

class ViviAiGateway(
    private val firebaseBuildEnabled: Boolean,
) : AiGateway {

    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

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
                val reply = callGeminiByok(key, modelId, history, userPrompt, systemInstruction)
                emit(LlmStreamEvent.Delta(reply))
                emit(
                    LlmStreamEvent.Completed(
                        fullText = reply,
                        modelUsed = modelId,
                        inputTokens = estimateTokens(userPrompt),
                        outputTokens = estimateTokens(reply),
                    ),
                )
            }

            AiProviderKind.KILO_GATEWAY, AiProviderKind.OPENAI_COMPAT -> {
                val custom = settings.customEndpoints.firstOrNull { it.modelId == settings.activeModelId }
                val url = custom?.baseUrl?.trimEnd('/')?.plus("/chat/completions")
                    ?: "https://api.kilo.ai/api/gateway/chat/completions"
                val modelId = custom?.modelId ?: settings.activeModelId.ifBlank { "kilo-auto/free" }
                val apiKey = custom?.apiKey?.takeIf { it.isNotBlank() }
                val reply = callOpenAiCompatible(url, apiKey, modelId, history, userPrompt, systemInstruction)
                emit(LlmStreamEvent.Delta(reply))
                emit(
                    LlmStreamEvent.Completed(
                        fullText = reply,
                        modelUsed = modelId,
                        inputTokens = estimateTokens(userPrompt),
                        outputTokens = estimateTokens(reply),
                    ),
                )
            }

            AiProviderKind.ANTHROPIC_COMPAT -> {
                throw AiGatewayException(
                    AiGatewayException.ErrorCode.NETWORK_OR_API,
                    "Anthropic-compatible custom endpoint will connect in the next milestone.",
                )
            }

            AiProviderKind.LOCAL_GGUF -> {
                throw AiGatewayException(
                    AiGatewayException.ErrorCode.OFFLINE_ENGINE_PENDING,
                    "Local llama.cpp GGUF runtime activates in Phase 2.",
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

    private suspend fun callGeminiByok(
        apiKey: String,
        modelId: String,
        history: List<ChatMessage>,
        userPrompt: String,
        systemInstruction: String,
    ): String = withContext(Dispatchers.IO) {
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

        okHttp.newCall(req).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw AiGatewayException(
                    AiGatewayException.ErrorCode.NETWORK_OR_API,
                    "Gemini BYOK HTTP ${response.code}: ${extractErrorMessage(raw)}",
                )
            }
            val root = json.parseToJsonElement(raw).jsonObject
            val candidates = root["candidates"]?.jsonArray ?: JsonArray(emptyList())
            val parts = candidates.firstOrNull()?.jsonObject
                ?.get("content")?.jsonObject
                ?.get("parts")?.jsonArray
                ?: JsonArray(emptyList())
            parts.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.content.orEmpty() }
                .ifBlank { error("Empty Gemini BYOK response") }
        }
    }

    private suspend fun callOpenAiCompatible(
        url: String,
        apiKey: String?,
        modelId: String,
        history: List<ChatMessage>,
        userPrompt: String,
        systemInstruction: String,
    ): String = withContext(Dispatchers.IO) {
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
            put("stream", false)
        }
        val builder = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
        if (!apiKey.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $apiKey")
        }

        okHttp.newCall(builder.build()).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw AiGatewayException(
                    AiGatewayException.ErrorCode.NETWORK_OR_API,
                    "Gateway HTTP ${response.code}: ${extractErrorMessage(raw)}",
                )
            }
            val root = json.parseToJsonElement(raw).jsonObject
            val choices = root["choices"]?.jsonArray ?: JsonArray(emptyList())
            choices.firstOrNull()?.jsonObject
                ?.get("message")?.jsonObject
                ?.get("content")?.jsonPrimitive?.content
                .orEmpty()
                .ifBlank { error("Empty gateway response") }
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

    private fun estimateTokens(text: String): Long = (text.length / 4L).coerceAtLeast(1L)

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
