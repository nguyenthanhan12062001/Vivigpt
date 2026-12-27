package com.nexo.vivigpt.core.llm

import android.util.Base64
import android.util.Log
import com.nexo.vivigpt.core.common.CompatHistory
import com.nexo.vivigpt.core.common.ContextHygiene
import com.nexo.vivigpt.core.common.RetryAfterParser
import com.nexo.vivigpt.core.common.ThinkingSpecs
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.GeminiDiscoveredModel
import com.nexo.vivigpt.core.model.GeminiKeyHealthStatus
import com.nexo.vivigpt.core.model.GeminiKeyVerificationItem
import com.nexo.vivigpt.core.model.GeminiVerificationReport
import com.nexo.vivigpt.core.model.MessageRole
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
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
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
import java.net.URI
import java.net.URLEncoder

/**
 * Pure protocol helpers for Gemini Developer API BYOK so serialization,
 * pagination parsing, grounding extraction, and error classification are
 * cleanly unit-testable without live network calls.
 */
object GeminiByokProtocol {
    const val BASE_V1BETA = "https://generativelanguage.googleapis.com/v1beta"

    fun maskApiKey(rawKey: String): String {
        val clean = rawKey.trim().trim('"', '\'')
        if (clean.length <= 8) return "••••"
        return "${clean.take(4)}••••${clean.takeLast(4)}"
    }

    fun normalizeModelId(modelId: String): String =
        modelId.trim().removePrefix("models/").ifBlank { "gemini-2.5-flash" }

    fun buildGenerateContentPayload(
        modelId: String,
        history: List<ChatMessage>,
        userPrompt: String,
        systemInstruction: String,
        thinkingLevel: ThinkingLevelOption,
        imageAttachments: List<PendingAttachment>,
        includeThinkingConfig: Boolean = true,
        includeSystemInstruction: Boolean = true,
        googleSearchGrounding: Boolean = false,
        supportedLevels: List<ThinkingLevelOption> = emptyList(),
    ): String {
        val cleanHistory = ContextHygiene.apply(CompatHistory.normalize(history)).messages
        val trimmedHistory = cleanHistory
            .takeLast(18)
            .dropWhile { it.role != MessageRole.USER }

        val contents = buildJsonArray {
            trimmedHistory.forEach { msg ->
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
                                        putJsonObject("inlineData") {
                                            put("mimeType", img.mimeType.ifBlank { "image/jpeg" })
                                            put("data", img.base64Data)
                                        }
                                    },
                                )
                            }
                            if (userPrompt.isNotBlank() || imageAttachments.isEmpty()) {
                                add(buildJsonObject { put("text", userPrompt) })
                            }
                        },
                    )
                },
            )
        }

        val cleanModelId = normalizeModelId(modelId)
        val allowThinking = includeThinkingConfig && ThinkingSpecs.supportsThinkingConfig(cleanModelId)
        val useLevelApi = ThinkingSpecs.usesGeminiThinkingLevelApi(cleanModelId)
        val budget = ThinkingSpecs.geminiThinkingBudget(cleanModelId, thinkingLevel, supportedLevels)

        return buildJsonObject {
            val effectiveContents = if (!includeSystemInstruction && systemInstruction.isNotBlank()) {
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("role", "user")
                            put("parts", buildJsonArray { add(buildJsonObject { put("text", systemInstruction) }) })
                        },
                    )
                    add(
                        buildJsonObject {
                            put("role", "model")
                            put("parts", buildJsonArray { add(buildJsonObject { put("text", "Understood.") }) })
                        },
                    )
                    contents.forEach { add(it) }
                }
            } else {
                contents
            }
            put("contents", effectiveContents)
            if (includeSystemInstruction && systemInstruction.isNotBlank()) {
                put(
                    "systemInstruction",
                    buildJsonObject {
                        put("parts", buildJsonArray { add(buildJsonObject { put("text", systemInstruction) }) })
                    },
                )
            }
            if (googleSearchGrounding) {
                putJsonArray("tools") {
                    add(
                        buildJsonObject {
                            putJsonObject("googleSearch") {}
                        },
                    )
                }
            }
            if (allowThinking) {
                putJsonObject("generationConfig") {
                    putJsonObject("thinkingConfig") {
                        if (useLevelApi) {
                            val levelStr = ThinkingSpecs.geminiApiThinkingLevelString(cleanModelId, thinkingLevel, supportedLevels)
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
        }.toString()
    }

    fun parseModelsPage(
        root: JsonObject,
    ): Pair<List<GeminiDiscoveredModel>, String?> {
        val nextPageToken = root["nextPageToken"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val modelsArr = root["models"] as? JsonArray ?: return emptyList<GeminiDiscoveredModel>() to nextPageToken
        val discovered = modelsArr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val rawName = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val id = rawName.removePrefix("models/").trim()
            if (id.isEmpty()) return@mapNotNull null
            val methods = (obj["supportedGenerationMethods"] as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                .orEmpty()
            if (methods.none { it.equals("generateContent", ignoreCase = true) }) {
                return@mapNotNull null
            }
            val displayName = obj["displayName"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: id
            val description = obj["description"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val inputLimit = obj["inputTokenLimit"]?.jsonPrimitive?.intOrNull ?: 1_000_000
            val outputLimit = obj["outputTokenLimit"]?.jsonPrimitive?.intOrNull ?: 65_536
            val thinkingFlag = obj["thinking"]?.jsonPrimitive?.booleanOrNull
                ?: ThinkingSpecs.supportsThinkingConfig(id)
            val apiThinkingTokens = ((obj["supportedThinkingLevels"] ?: obj["thinkingLevels"]) as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                .orEmpty()
            val parsedLevels = ThinkingSpecs.parseEffortTokens(apiThinkingTokens)
            val resolvedLevels = when {
                !thinkingFlag -> emptyList()
                parsedLevels.isNotEmpty() -> parsedLevels
                else -> ThinkingSpecs.supportedLevelsFor(id)
            }
            GeminiDiscoveredModel(
                id = id,
                displayName = displayName,
                description = description,
                inputTokenLimit = inputLimit,
                outputTokenLimit = outputLimit,
                supportsThinking = thinkingFlag,
                supportedThinkingLevels = resolvedLevels,
            )
        }
        return discovered to nextPageToken
    }

    fun extractGroundingCitations(candidate: JsonObject?): List<WebCitation> {
        val metadata = candidate?.get("groundingMetadata") as? JsonObject ?: return emptyList()
        val chunks = metadata["groundingChunks"] as? JsonArray ?: return emptyList()
        val out = LinkedHashMap<String, WebCitation>()
        for (chunkEl in chunks) {
            val web = (chunkEl as? JsonObject)?.get("web") as? JsonObject ?: continue
            val uri = web["uri"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (uri.isEmpty() || out.containsKey(uri)) continue
            val title = web["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { uri }
            val domain = runCatching { URI(uri).host?.removePrefix("www.") }.getOrNull().orEmpty().ifBlank { "web" }
            out[uri] = WebCitation(title = title, url = uri, domain = domain)
        }
        return out.values.toList()
    }

    fun classifyHttpError(httpCode: Int, errMessage: String, rawBody: String): AiGatewayException.ErrorCode {
        val combined = "$errMessage $rawBody".lowercase()
        return when {
            httpCode == 401 ||
                "api key not valid" in combined ||
                "api_key_invalid" in combined ||
                "invalid api key" in combined -> AiGatewayException.ErrorCode.INVALID_API_KEY
            "user location is not supported" in combined ||
                "location is not supported" in combined -> AiGatewayException.ErrorCode.LOCATION_BLOCKED
            httpCode == 403 && ("key" in combined || "permission" in combined) ->
                AiGatewayException.ErrorCode.INVALID_API_KEY
            httpCode == 404 ||
                "not found for api version" in combined ||
                "is not supported for generatecontent" in combined -> AiGatewayException.ErrorCode.MODEL_NOT_FOUND
            httpCode == 429 ||
                "resource_exhausted" in combined ||
                "quota" in combined ||
                "rate limit" in combined -> AiGatewayException.ErrorCode.QUOTA_EXCEEDED
            "safety" in combined ||
                "prohibited_content" in combined ||
                "blockreason" in combined -> AiGatewayException.ErrorCode.SAFETY_BLOCKED
            else -> AiGatewayException.ErrorCode.NETWORK_OR_API
        }
    }

    fun classifyKeyHealth(httpCode: Int, errMessage: String, rawBody: String): GeminiKeyHealthStatus =
        when (classifyHttpError(httpCode, errMessage, rawBody)) {
            AiGatewayException.ErrorCode.INVALID_API_KEY -> GeminiKeyHealthStatus.INVALID_KEY
            AiGatewayException.ErrorCode.QUOTA_EXCEEDED -> GeminiKeyHealthStatus.QUOTA_EXCEEDED
            AiGatewayException.ErrorCode.LOCATION_BLOCKED -> GeminiKeyHealthStatus.LOCATION_BLOCKED
            else -> GeminiKeyHealthStatus.NETWORK_ERROR
        }

    fun select404FallbackModels(
        currentModelId: String,
        discoveredModelIds: List<String>,
        alreadyTried: Set<String>,
    ): List<String> {
        val stableDefaults = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-flash-lite",
            "gemini-2.0-flash",
            "gemini-2.5-pro",
        )
        val combined = (discoveredModelIds + stableDefaults)
            .map { normalizeModelId(it) }
            .distinct()
            .filterNot { it == normalizeModelId(currentModelId) || it in alreadyTried }
        return combined.sortedBy { id ->
            when {
                id == "gemini-2.5-flash" -> 0
                "flash" in id -> 1
                else -> 2
            }
        }
    }
}

/**
 * Gemini Developer API BYOK streaming SSE client (:streamGenerateContent?alt=sse),
 * multi-key verification & ListModels discovery, diagnostics ping, and Google Search grounding.
 */
internal class GeminiByokGateway(
    private val okHttp: OkHttpClient,
    private val json: Json,
) {
    suspend fun verifyKeysAndDiscoverModels(
        rawApiKey: String,
        selectedModelId: String,
    ): Result<GeminiVerificationReport> = withContext(Dispatchers.IO) {
        runCatching {
            val keys = SseStreamHelpers.parsePooledKeys(rawApiKey)
                .map { it.trim('"', '\'') }
                .filter { it.isNotEmpty() }
            require(keys.isNotEmpty()) { "API key is empty" }

            val keyResults = mutableListOf<GeminiKeyVerificationItem>()
            var discoveredModels: List<GeminiDiscoveredModel> = emptyList()

            for (key in keys) {
                val masked = GeminiByokProtocol.maskApiKey(key)
                try {
                    val fetchFullCatalog = discoveredModels.isEmpty()
                    val firstRes = fetchModelsPage(key, pageToken = null)
                    if (!firstRes.isSuccessful) {
                        val health = GeminiByokProtocol.classifyKeyHealth(
                            httpCode = firstRes.httpCode,
                            errMessage = firstRes.errorMessage,
                            rawBody = firstRes.rawBody,
                        )
                        keyResults += GeminiKeyVerificationItem(
                            maskedKey = masked,
                            status = health,
                            httpCode = firstRes.httpCode,
                            message = firstRes.errorMessage.ifBlank { "HTTP ${firstRes.httpCode}" },
                        )
                        continue
                    }

                    val collected = linkedMapOf<String, GeminiDiscoveredModel>()
                    firstRes.models.forEach { collected[it.id] = it }

                    if (fetchFullCatalog) {
                        var nextToken = firstRes.nextPageToken
                        var pageGuard = 0
                        while (!nextToken.isNullOrBlank() && pageGuard < 10) {
                            pageGuard++
                            val pageRes = fetchModelsPage(key, pageToken = nextToken)
                            if (!pageRes.isSuccessful) break
                            pageRes.models.forEach { collected[it.id] = it }
                            nextToken = pageRes.nextPageToken
                        }
                        discoveredModels = collected.values.sortedWith(
                            compareByDescending<GeminiDiscoveredModel> { "gemini-2.5" in it.id || "gemini-3" in it.id || "gemini-4" in it.id }
                                .thenBy { it.id },
                        )
                    }

                    keyResults += GeminiKeyVerificationItem(
                        maskedKey = masked,
                        status = GeminiKeyHealthStatus.VALID,
                        httpCode = firstRes.httpCode,
                        message = "${collected.size} generateContent models",
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    keyResults += GeminiKeyVerificationItem(
                        maskedKey = masked,
                        status = GeminiKeyHealthStatus.NETWORK_ERROR,
                        httpCode = null,
                        message = e.message ?: "Network error",
                    )
                }
            }

            val cleanSelected = GeminiByokProtocol.normalizeModelId(selectedModelId)
            val modelFound = discoveredModels.any { it.id.equals(cleanSelected, ignoreCase = true) }
            GeminiVerificationReport(
                discoveredModels = discoveredModels,
                keyResults = keyResults,
                selectedModelFound = modelFound,
                selectedModelId = cleanSelected,
            )
        }
    }

    suspend fun pingModel(
        rawApiKey: String,
        modelId: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val firstKey = SseStreamHelpers.parsePooledKeys(rawApiKey)
                .firstOrNull()
                ?.trim('"', '\'')
                .orEmpty()
            require(firstKey.isNotEmpty()) { "API key is empty" }
            val cleanModel = GeminiByokProtocol.normalizeModelId(modelId)
            val endpoint = "${GeminiByokProtocol.BASE_V1BETA}/models/$cleanModel:generateContent"
            val masked = GeminiByokProtocol.maskApiKey(firstKey)
            val payload = buildJsonObject {
                putJsonArray("contents") {
                    add(
                        buildJsonObject {
                            put("role", "user")
                            putJsonArray("parts") { add(buildJsonObject { put("text", "Reply with OK.") }) }
                        },
                    )
                }
                putJsonObject("generationConfig") {
                    put("maxOutputTokens", 12)
                }
            }.toString()
            val req = Request.Builder()
                .url(endpoint)
                .header("x-goog-api-key", firstKey)
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            okHttp.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val err = extractGeminiErrorMessage(raw)
                    error("HTTP ${res.code} · $cleanModel · $masked · $endpoint\n$err")
                }
                "HTTP ${res.code} OK · $cleanModel · $masked · $endpoint"
            }
        }
    }

    private data class ModelsPageResult(
        val isSuccessful: Boolean,
        val httpCode: Int,
        val models: List<GeminiDiscoveredModel> = emptyList(),
        val nextPageToken: String? = null,
        val errorMessage: String = "",
        val rawBody: String = "",
    )

    private fun fetchModelsPage(apiKey: String, pageToken: String?): ModelsPageResult {
        val url = buildString {
            append("${GeminiByokProtocol.BASE_V1BETA}/models?pageSize=100")
            if (!pageToken.isNullOrBlank()) {
                append("&pageToken=").append(URLEncoder.encode(pageToken, "UTF-8"))
            }
        }
        val req = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey)
            .get()
            .build()
        return okHttp.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                ModelsPageResult(
                    isSuccessful = false,
                    httpCode = res.code,
                    errorMessage = extractGeminiErrorMessage(raw),
                    rawBody = raw,
                )
            } else {
                val obj = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: JsonObject(emptyMap())
                val (parsed, next) = GeminiByokProtocol.parseModelsPage(obj)
                ModelsPageResult(
                    isSuccessful = true,
                    httpCode = res.code,
                    models = parsed,
                    nextPageToken = next,
                )
            }
        }
    }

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
                        val errMessage = extractGeminiErrorMessage(raw)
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

    suspend fun generateImage(
        prompt: String,
        rawApiKey: String,
    ): Result<GeneratedImageResult> = withContext(Dispatchers.IO) {
        val keys = SseStreamHelpers.parsePooledKeys(rawApiKey)
        if (keys.isEmpty()) {
            return@withContext Result.failure(
                AiGatewayException(
                    AiGatewayException.ErrorCode.MISSING_BYOK_KEY,
                    "Gemini BYOK API key is missing.",
                ),
            )
        }
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Prompt cannot be empty"))
        }

        var lastError: Throwable? = null
        for (key in keys.take(4)) {
            val imagenRes = tryImagenPredict(key, cleanPrompt)
            if (imagenRes.isSuccess) return@withContext imagenRes
            lastError = imagenRes.exceptionOrNull()

            val flashRes = tryGeminiFlashImageGen(key, cleanPrompt)
            if (flashRes.isSuccess) return@withContext flashRes
            lastError = flashRes.exceptionOrNull()
        }
        Result.failure(lastError ?: AiGatewayException(AiGatewayException.ErrorCode.NETWORK_OR_API, "Image generation failed"))
    }

    private fun tryImagenPredict(apiKey: String, prompt: String): Result<GeneratedImageResult> = runCatching {
        val model = "imagen-3.0-generate-002"
        val payload = buildJsonObject {
            putJsonArray("instances") {
                add(buildJsonObject { put("prompt", prompt) })
            }
            putJsonObject("parameters") {
                put("sampleCount", 1)
            }
        }.toString()
        val req = Request.Builder()
            .url("${GeminiByokProtocol.BASE_V1BETA}/models/$model:predict")
            .header("x-goog-api-key", apiKey)
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        okHttp.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                val err = extractGeminiErrorMessage(raw)
                throw AiGatewayException(GeminiByokProtocol.classifyHttpError(res.code, err, raw), err)
            }
            val root = json.parseToJsonElement(raw).jsonObject
            val pred = root["predictions"]?.jsonArray?.firstOrNull()?.jsonObject
                ?: error("No predictions returned by Imagen")
            val b64 = pred["bytesBase64Encoded"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val mime = pred["mimeType"]?.jsonPrimitive?.contentOrNull ?: "image/png"
            if (b64.isBlank()) error("Imagen returned empty image bytes")
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            GeneratedImageResult(
                bytes = bytes,
                mimeType = mime,
                revisedPrompt = prompt,
                modelUsed = model,
            )
        }
    }

    private fun tryGeminiFlashImageGen(apiKey: String, prompt: String): Result<GeneratedImageResult> = runCatching {
        val model = "gemini-2.0-flash-preview-image-generation"
        val payload = buildJsonObject {
            putJsonArray("contents") {
                add(
                    buildJsonObject {
                        put("role", "user")
                        putJsonArray("parts") {
                            add(buildJsonObject { put("text", prompt) })
                        }
                    },
                )
            }
            putJsonObject("generationConfig") {
                putJsonArray("responseModalities") {
                    add(kotlinx.serialization.json.JsonPrimitive("TEXT"))
                    add(kotlinx.serialization.json.JsonPrimitive("IMAGE"))
                }
            }
        }.toString()
        val req = Request.Builder()
            .url("${GeminiByokProtocol.BASE_V1BETA}/models/$model:generateContent")
            .header("x-goog-api-key", apiKey)
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        okHttp.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                val err = extractGeminiErrorMessage(raw)
                throw AiGatewayException(GeminiByokProtocol.classifyHttpError(res.code, err, raw), err)
            }
            val root = json.parseToJsonElement(raw).jsonObject
            val parts = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("content")?.jsonObject
                ?.get("parts")?.jsonArray
                ?: JsonArray(emptyList())
            var imgB64 = ""
            var imgMime = "image/png"
            val noteBuf = StringBuilder()
            for (partEl in parts) {
                val obj = partEl as? JsonObject ?: continue
                obj["text"]?.jsonPrimitive?.contentOrNull?.let { if (it.isNotBlank()) noteBuf.append(it).append('\n') }
                val inline = obj["inlineData"] as? JsonObject ?: obj["inline_data"] as? JsonObject
                if (inline != null && imgB64.isBlank()) {
                    imgB64 = inline["data"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    imgMime = inline["mimeType"]?.jsonPrimitive?.contentOrNull
                        ?: inline["mime_type"]?.jsonPrimitive?.contentOrNull
                        ?: "image/png"
                }
            }
            if (imgB64.isBlank()) error("No image data returned by $model")
            val bytes = Base64.decode(imgB64, Base64.DEFAULT)
            GeneratedImageResult(
                bytes = bytes,
                mimeType = imgMime,
                revisedPrompt = noteBuf.toString().trim().ifBlank { prompt },
                modelUsed = model,
            )
        }
    }

    private fun extractGeminiErrorMessage(raw: String): String = runCatching {
        val el = json.parseToJsonElement(raw)
        if (el is JsonObject) {
            el["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
                ?: el["error"]?.jsonObject?.get("status")?.jsonPrimitive?.contentOrNull
                ?: raw.take(220)
        } else {
            raw.take(220)
        }
    }.getOrDefault(raw.take(220))
}
