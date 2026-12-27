package com.nexo.vivigpt.core.llm

import android.util.Log
import com.nexo.vivigpt.core.common.SettingsJsonCodecs
import com.nexo.vivigpt.core.common.ThinkingSpecs
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.AppSettingsState
import com.nexo.vivigpt.core.model.CatalogModelInfo
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.FallbackPolicy
import com.nexo.vivigpt.core.model.GeminiVerificationReport
import com.nexo.vivigpt.core.model.PendingAttachment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class ViviAiGateway(
    private val firebaseBuildEnabled: Boolean,
) : AiGateway {

    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }
    private val firebaseHelper by lazy { FirebaseStreamHelper() }
    private val imageClient by lazy { AiGatewayImageClient(okHttp, json) }
    private val openAiCompatClient by lazy { OpenAiCompatStreamClient(okHttp, json) }
    private val anthropicGateway by lazy { AnthropicCompatGateway(okHttp, json) }
    private val responsesGateway by lazy { OpenAiResponsesGateway(okHttp, json) }
    private val geminiByokGateway by lazy { GeminiByokGateway(okHttp, json) }
    private val catalogClient by lazy { KiloAndModelsDevCatalogClient(okHttp) }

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
                firebaseHelper.streamViaFirebase(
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
                openAiCompatClient.streamOpenAiCompatible(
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
    ): Result<List<String>> =
        if (isAnthropic) anthropicGateway.fetchModels(baseUrl, apiKey)
        else openAiCompatClient.fetchModels(baseUrl, apiKey)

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
            return imageClient.generateOpenAiCompatImage(cleanPrompt, fallbackEp)
        }
        val openAiEp = settings.customEndpoints.firstOrNull { !it.isAnthropic && it.apiKey.isNotBlank() }
        if (openAiEp != null) {
            return imageClient.generateOpenAiCompatImage(cleanPrompt, openAiEp)
        }
        return Result.failure(
            AiGatewayException(
                AiGatewayException.ErrorCode.MISSING_BYOK_KEY,
                "Configure a Gemini BYOK key or OpenAI-compatible API key in Providers to generate images.",
            ),
        )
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

    private companion object {
        const val TAG = "ViviAiGateway"
    }
}
