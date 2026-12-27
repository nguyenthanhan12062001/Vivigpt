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
import com.nexo.vivigpt.core.common.RetryAfterParser
import com.nexo.vivigpt.core.common.SettingsJsonCodecs
import com.nexo.vivigpt.core.common.ThinkingSpecs
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.AppSettingsState
import com.nexo.vivigpt.core.model.CatalogModelInfo
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.FallbackPolicy
import com.nexo.vivigpt.core.model.GeminiVerificationReport
import com.nexo.vivigpt.core.model.HarnessRateLimitInfo
import com.nexo.vivigpt.core.model.MessageRole
import com.nexo.vivigpt.core.model.PendingAttachment
import com.nexo.vivigpt.core.model.ThinkingLevelOption
import com.nexo.vivigpt.core.model.WebCitation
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
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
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
        val cacheWriteTokens: Long = 0L,
        val cacheReported: Boolean = false,
        val reasoningText: String = "",
        val reasoningTokens: Long = 0L,
        val fallbackModelUsed: String? = null,
        val groundingCitations: List<WebCitation> = emptyList(),
    ) : LlmStreamEvent
}

class AiGatewayException(
    val code: ErrorCode,
    message: String,
    cause: Throwable? = null,
    val harnessLimitInfo: HarnessRateLimitInfo? = null,
) : Exception(message, cause) {
    enum class ErrorCode {
        FIREBASE_DISABLED,
        MISSING_BYOK_KEY,
        INVALID_API_KEY,
        MODEL_NOT_FOUND,
        QUOTA_EXCEEDED,
        SAFETY_BLOCKED,
        LOCATION_BLOCKED,
        OFFLINE_ENGINE_PENDING,
        TIMEOUT,
        HARNESS_FREE_LIMIT,
        NETWORK_OR_API,
    }
}

data class GeneratedImageResult(
    val bytes: ByteArray,
    val mimeType: String,
    val revisedPrompt: String = "",
    val modelUsed: String = "",
)

interface AiGateway {
    fun streamChat(
        history: List<ChatMessage>,
        userPrompt: String,
        systemInstruction: String,
        settings: AppSettingsState,
        attachments: List<PendingAttachment> = emptyList(),
        sessionSeed: String = "default",
    ): Flow<LlmStreamEvent>

    suspend fun generateImage(
        prompt: String,
        settings: AppSettingsState,
    ): Result<GeneratedImageResult>

    suspend fun verifyGeminiByokKey(apiKey: String): Result<Int>

    suspend fun verifyGeminiByokDetailed(
        apiKey: String,
        selectedModelId: String = "gemini-2.5-flash",
    ): Result<GeminiVerificationReport>

    suspend fun pingGeminiByok(
        apiKey: String,
        modelId: String,
    ): Result<String>

    suspend fun fetchEndpointModels(
        baseUrl: String,
        apiKey: String,
        isAnthropic: Boolean,
    ): Result<List<String>>

    suspend fun fetchKiloFreeCatalog(): Result<List<CatalogModelInfo>>

    suspend fun fetchModelsDevCatalog(): Result<Map<String, CatalogModelInfo>>
}

class ViviAiGateway(
    private val firebaseBuildEnabled: Boolean,
) : AiGateway {

    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }
    private val anthropicGateway by lazy { AnthropicCompatGateway(okHttp, json) }
    private val responsesGateway by lazy { OpenAiResponsesGateway(okHttp, json) }
    private val geminiByokGateway by lazy { GeminiByokGateway(okHttp, json) }
    private val catalogClient by lazy { KiloAndModelsDevCatalogClient(okHttp) }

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

    override fun streamChat(
        history: List<ChatMessage>,
        userPrompt: String,
        systemInstruction: String,
        settings: AppSettingsState,
        attachments: List<PendingAttachment>,
        sessionSeed: String,
    ): Flow<LlmStreamEvent> = flow {
        val enrichedPrompt = buildPromptWithDocuments(userPrompt, attachments)
        val imageAttachments = attachments.filter { it.isImage && it.base64Data.isNotBlank() }

        val fallbackPolicy = runCatching {
            json.decodeFromString<FallbackPolicy>(settings.fallbackPolicyJson)
        }.getOrDefault(FallbackPolicy())

        val candidateTargets = buildList {
            add(settings.activeProvider to settings.activeModelId)
            if (fallbackPolicy.enabled && fallbackPolicy.targets.isNotEmpty()) {
                fallbackPolicy.targets.take(fallbackPolicy.maxFallbacks.coerceIn(1, 4)).forEach { target ->
                    if (target.provider != settings.activeProvider || target.modelId != settings.activeModelId) {
                        add(target.provider to target.modelId)
                    }
                }
            }
        }

        var lastError: Throwable? = null
        for ((index, candidate) in candidateTargets.withIndex()) {
            val (provider, modelId) = candidate
            val candidateSettings = settings.copy(activeProvider = provider, activeModelId = modelId)
            var emittedAnyForCandidate = false
            val isFallbackAttempt = index > 0
            try {
                executeSingleProviderStream(
                    history = history,
                    userPrompt = enrichedPrompt,
                    systemInstruction = systemInstruction,
                    settings = candidateSettings,
                    imageAttachments = imageAttachments,
                    sessionSeed = sessionSeed,
                ) { ev ->
                    if (ev is LlmStreamEvent.Delta || ev is LlmStreamEvent.ReasoningDelta) {
                        emittedAnyForCandidate = true
                    }
                    if (ev is LlmStreamEvent.Completed && isFallbackAttempt) {
                        emit(ev.copy(fallbackModelUsed = modelId))
                    } else {
                        emit(ev)
                    }
                }
                return@flow
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                lastError = e
                val canTryFallback = !emittedAnyForCandidate &&
                    index < candidateTargets.lastIndex &&
                    (e is AiGatewayException && e.code in setOf(
                        AiGatewayException.ErrorCode.HARNESS_FREE_LIMIT,
                        AiGatewayException.ErrorCode.QUOTA_EXCEEDED,
                        AiGatewayException.ErrorCode.MODEL_NOT_FOUND,
                        AiGatewayException.ErrorCode.TIMEOUT,
                        AiGatewayException.ErrorCode.NETWORK_OR_API,
                    ))
                if (!canTryFallback) throw e
                Log.w(TAG, "Failing over from $provider/$modelId -> ${candidateTargets[index + 1]}")
            }
        }
        throw (lastError ?: AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, "All providers failed."))
    }

    private suspend fun executeSingleProviderStream(
        history: List<ChatMessage>,
        userPrompt: String,
        systemInstruction: String,
        settings: AppSettingsState,
        imageAttachments: List<PendingAttachment>,
        sessionSeed: String,
        emitEvent: suspend (LlmStreamEvent) -> Unit,
    ) {
        val kiloCatalog = SettingsJsonCodecs.decodeKiloCatalog(settings.kiloCatalogJson)
        val discoveredGemini = SettingsJsonCodecs.decodeGeminiDiscoveredModels(settings.geminiDiscoveredModelsJson)
        val modelsDevMap = SettingsJsonCodecs.decodeModelsDevMap(settings.modelsDevJson)

        when (settings.activeProvider) {
            AiProviderKind.GEMINI_FREE_FIREBASE -> {
                if (!firebaseBuildEnabled || !settings.firebaseFreeEnabled) {
                    throw AiGatewayException(
                        AiGatewayException.ErrorCode.FIREBASE_DISABLED,
                        "Gemini Free (Firebase) is disabled.",
                    )
                }
                streamViaFirebase(
                    history = history,
                    userPrompt = userPrompt,
                    systemInstruction = systemInstruction,
                    requestedLevel = settings.thinkingLevel,
                    imageAttachments = imageAttachments,
                    emitEvent = emitEvent,
                )
            }

            AiProviderKind.GEMINI_BYOK -> {
                if (!settings.geminiByokEnabled) {
                    throw AiGatewayException(
                        AiGatewayException.ErrorCode.MISSING_BYOK_KEY,
                        "Gemini BYOK is disabled in Providers settings.",
                    )
                }
                val modelId = settings.activeModelId.ifBlank { settings.geminiByokModelId }
                val cap = ThinkingSpecs.resolveCapability(
                    provider = AiProviderKind.GEMINI_BYOK,
                    modelId = modelId,
                    discoveredGeminiModels = discoveredGemini,
                    modelsDevMap = modelsDevMap,
                )
                val discoveredIds = discoveredGemini.map { it.id }
                geminiByokGateway.streamGeminiByok(
                    rawApiKey = settings.geminiByokKey,
                    modelId = modelId,
                    history = history,
                    userPrompt = userPrompt,
                    systemInstruction = systemInstruction,
                    thinkingLevel = ThinkingSpecs.clampLevel(cap, settings.thinkingLevel),
                    imageAttachments = imageAttachments,
                    discoveredModelIds = discoveredIds,
                    googleSearchGrounding = settings.geminiSearchGroundingEnabled,
                    supportedLevels = cap.supportedLevels,
                    supportsThinkingOverride = cap.supportsThinking,
                    emitEvent = emitEvent,
                )
            }

            AiProviderKind.KILO_GATEWAY, AiProviderKind.OPENAI_COMPAT -> {
                val custom = settings.customEndpoints.firstOrNull {
                    !it.isAnthropic && it.modelId == settings.activeModelId
                }
                val resolvedModelId = custom?.modelId ?: settings.activeModelId.ifBlank { "kilo-auto/free" }
                val cap = ThinkingSpecs.resolveCapability(
                    provider = settings.activeProvider,
                    modelId = resolvedModelId,
                    kiloCatalog = kiloCatalog,
                    modelsDevMap = modelsDevMap,
                )
                if (custom != null && custom.useResponsesApi) {
                    responsesGateway.streamResponses(
                        baseUrl = custom.baseUrl,
                        apiKey = custom.apiKey,
                        modelId = resolvedModelId,
                        history = history,
                        userPrompt = userPrompt,
                        systemInstruction = systemInstruction,
                        thinkingLevel = ThinkingSpecs.clampLevel(cap, settings.thinkingLevel),
                        sessionCacheSeed = sessionSeed,
                        imageAttachments = imageAttachments,
                        supportedThinkingLevels = cap.supportedLevels,
                        supportsThinking = cap.supportsThinking,
                        emitEvent = emitEvent,
                    )
                    return
                }
                val url = when {
                    custom != null -> custom.baseUrl.trimEnd('/').let {
                        if (it.endsWith("/chat/completions")) it else "$it/chat/completions"
                    }
                    resolvedModelId.equals("openai-fast", ignoreCase = true) -> KiloCatalogUrls.POLLINATIONS_CHAT_URL
                    else -> KiloCatalogUrls.KILO_CHAT_URL
                }
                val apiKey = custom?.apiKey?.takeIf { it.isNotBlank() }
                streamOpenAiCompatible(
                    url = url,
                    rawApiKey = apiKey,
                    modelId = resolvedModelId,
                    history = history,
                    userPrompt = userPrompt,
                    systemInstruction = systemInstruction,
                    thinkingLevel = settings.thinkingLevel,
                    freeGateway = settings.activeProvider == AiProviderKind.KILO_GATEWAY,
                    sessionSeed = sessionSeed,
                    imageAttachments = imageAttachments,
                    kiloCatalog = kiloCatalog,
                    modelsDevMap = modelsDevMap,
                    emitEvent = emitEvent,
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
                val cap = ThinkingSpecs.resolveCapability(
                    provider = AiProviderKind.ANTHROPIC_COMPAT,
                    modelId = custom.modelId,
                    modelsDevMap = modelsDevMap,
                )
                anthropicGateway.streamMessages(
                    baseUrl = custom.baseUrl,
                    apiKey = custom.apiKey,
                    modelId = custom.modelId,
                    history = history,
                    userPrompt = userPrompt,
                    systemInstruction = systemInstruction,
                    thinkingLevel = ThinkingSpecs.clampLevel(cap, settings.thinkingLevel),
                    imageAttachments = imageAttachments,
                    supportedThinkingLevels = cap.supportedLevels,
                    supportsThinking = cap.supportsThinking,
                    emitEvent = emitEvent,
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
                    inputTokens = inputTokens.takeIf { it > 0L } ?: estimateTokens(userPrompt),
                    outputTokens = outputTokens.takeIf { it > 0L } ?: estimateTokens(result),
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

    override suspend fun verifyGeminiByokKey(apiKey: String): Result<Int> {
        val reportResult = verifyGeminiByokDetailed(apiKey, "gemini-2.5-flash")
        return reportResult.fold(
            onSuccess = { report ->
                if (report.validKeyCount > 0) {
                    Result.success(report.modelCount)
                } else {
                    val firstMsg = report.keyResults.firstOrNull()?.message.orEmpty().ifBlank { "All API keys failed" }
                    Result.failure(IllegalStateException(firstMsg))
                }
            },
            onFailure = { Result.failure(it) },
        )
    }

    override suspend fun verifyGeminiByokDetailed(
        apiKey: String,
        selectedModelId: String,
    ): Result<GeminiVerificationReport> =
        geminiByokGateway.verifyKeysAndDiscoverModels(apiKey, selectedModelId)

    override suspend fun pingGeminiByok(
        apiKey: String,
        modelId: String,
    ): Result<String> = geminiByokGateway.pingModel(apiKey, modelId)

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
                val firstKey = SseStreamHelpers.parsePooledKeys(apiKey).firstOrNull()
                if (!firstKey.isNullOrBlank()) {
                    builder.header("Authorization", "Bearer $firstKey")
                }
                okHttp.newCall(builder.build()).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (!res.isSuccessful) error("HTTP ${res.code}: ${extractErrorMessage(raw)}")
                    val obj = json.parseToJsonElement(raw).jsonObject
                    val data = obj["data"]?.jsonArray ?: JsonArray(emptyList())
                    data.mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.contentOrNull }.distinct().sorted()
                }
            }
        }
    }

    override suspend fun fetchKiloFreeCatalog(): Result<List<CatalogModelInfo>> =
        catalogClient.fetchKiloFreeCatalog()

    override suspend fun fetchModelsDevCatalog(): Result<Map<String, CatalogModelInfo>> =
        catalogClient.fetchModelsDevCatalog()

    override suspend fun generateImage(
        prompt: String,
        settings: AppSettingsState,
    ): Result<GeneratedImageResult> {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) {
            return Result.failure(IllegalArgumentException("Image prompt is empty"))
        }
        if (settings.geminiByokEnabled && settings.geminiByokKey.isNotBlank()) {
            val geminiRes = geminiByokGateway.generateImage(cleanPrompt, settings.geminiByokKey)
            if (geminiRes.isSuccess) return geminiRes
            val fallbackEp = settings.customEndpoints.firstOrNull { !it.isAnthropic && it.apiKey.isNotBlank() }
                ?: return geminiRes
            return generateOpenAiCompatImage(cleanPrompt, fallbackEp)
        }
        val openAiEp = settings.customEndpoints.firstOrNull { !it.isAnthropic && it.apiKey.isNotBlank() }
        if (openAiEp != null) {
            return generateOpenAiCompatImage(cleanPrompt, openAiEp)
        }
        return Result.failure(
            AiGatewayException(
                AiGatewayException.ErrorCode.MISSING_BYOK_KEY,
                "Configure a Gemini BYOK key or OpenAI-compatible API key in Providers to generate images.",
            ),
        )
    }

    private suspend fun generateOpenAiCompatImage(
        prompt: String,
        endpoint: com.nexo.vivigpt.core.model.CustomOpenAiEndpoint,
    ): Result<GeneratedImageResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanBase = endpoint.baseUrl.trim().trimEnd('/')
            val url = when {
                cleanBase.endsWith("/images/generations") -> cleanBase
                cleanBase.endsWith("/chat/completions") -> cleanBase.removeSuffix("/chat/completions") + "/images/generations"
                cleanBase.endsWith("/responses") -> cleanBase.removeSuffix("/responses") + "/images/generations"
                else -> "$cleanBase/images/generations"
            }
            val modelName = if ("dall-e" in endpoint.modelId.lowercase() || "gpt-image" in endpoint.modelId.lowercase()) {
                endpoint.modelId
            } else {
                "gpt-image-1"
            }
            val payload = buildJsonObject {
                put("model", modelName)
                put("prompt", prompt)
                put("n", 1)
                put("size", "1024x1024")
                put("response_format", "b64_json")
            }.toString()
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer ${SseStreamHelpers.parsePooledKeys(endpoint.apiKey).firstOrNull().orEmpty()}")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            okHttp.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    throw AiGatewayException(
                        AiGatewayException.ErrorCode.NETWORK_OR_API,
                        "HTTP ${res.code}: ${extractErrorMessage(raw)}",
                    )
                }
                val root = json.parseToJsonElement(raw).jsonObject
                val item = root["data"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?: error("No image data returned")
                val revised = item["revised_prompt"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { prompt }
                val b64 = item["b64_json"]?.jsonPrimitive?.contentOrNull
                val imgUrl = item["url"]?.jsonPrimitive?.contentOrNull
                val bytes = when {
                    !b64.isNullOrBlank() -> Base64.decode(b64, Base64.DEFAULT)
                    !imgUrl.isNullOrBlank() -> okHttp.newCall(Request.Builder().url(imgUrl).get().build()).execute().use { dl ->
                        if (!dl.isSuccessful) error("Failed to download generated image HTTP ${dl.code}")
                        dl.body?.bytes() ?: error("Empty downloaded image")
                    }
                    else -> error("Missing image bytes or URL")
                }
                GeneratedImageResult(
                    bytes = bytes,
                    mimeType = "image/png",
                    revisedPrompt = revised,
                    modelUsed = modelName,
                )
            }
        }
    }

    private suspend fun streamOpenAiCompatible(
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
        kiloCatalog: List<com.nexo.vivigpt.core.model.CatalogModelInfo> = emptyList(),
        modelsDevMap: Map<String, com.nexo.vivigpt.core.model.CatalogModelInfo> = emptyMap(),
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
                        val errText = extractErrorMessage(raw)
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
                        // Fallback sequence for free Kilo gateway models when an upstream model/endpoint rejects requests.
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
                                    inputTokens = usage.inputTokens.takeIf { it > 0L } ?: estimateTokens(userPrompt),
                                    outputTokens = usage.outputTokens.takeIf { it > 0L } ?: estimateTokens(full),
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
                                inputTokens = usage.inputTokens.takeIf { it > 0L } ?: estimateTokens(userPrompt),
                                outputTokens = usage.outputTokens.takeIf { it > 0L } ?: estimateTokens(full),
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

    private fun extractErrorMessage(raw: String): String = runCatching {
        val el = json.parseToJsonElement(raw)
        if (el is JsonObject) {
            val errObj = el["error"] as? JsonObject
            val primary = errObj?.get("message")?.jsonPrimitive?.contentOrNull
            val metaRaw = (errObj?.get("metadata") as? JsonObject)?.get("raw")?.jsonPrimitive?.contentOrNull
            val providerName = (errObj?.get("metadata") as? JsonObject)?.get("provider_name")?.jsonPrimitive?.contentOrNull
            when {
                !metaRaw.isNullOrBlank() && primary == "Provider returned error" ->
                    listOfNotNull(providerName, metaRaw.take(180)).joinToString(": ")
                !primary.isNullOrBlank() -> primary
                else -> raw.take(180)
            }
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

    private fun buildPromptWithDocuments(
        userPrompt: String,
        attachments: List<PendingAttachment>,
    ): String {
        val docs = attachments.filter { !it.isImage && it.extractedText.isNotBlank() }
        if (docs.isEmpty()) return userPrompt
        return buildString {
            docs.forEach { doc ->
                append("<attached_document name=\"").append(doc.displayName.replace("\"", "'")).append("\">\n")
                append(doc.extractedText.take(12_000))
                append("\n</attached_document>\n\n")
            }
            append(userPrompt)
        }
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
