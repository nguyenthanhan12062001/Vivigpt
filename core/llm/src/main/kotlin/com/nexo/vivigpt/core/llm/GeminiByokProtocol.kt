package com.nexo.vivigpt.core.llm

import com.nexo.vivigpt.core.common.CompatHistory
import com.nexo.vivigpt.core.common.ContextHygiene
import com.nexo.vivigpt.core.common.ThinkingSpecs
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.GeminiDiscoveredModel
import com.nexo.vivigpt.core.model.GeminiKeyHealthStatus
import com.nexo.vivigpt.core.model.MessageRole
import com.nexo.vivigpt.core.model.PendingAttachment
import com.nexo.vivigpt.core.model.ThinkingLevelOption
import com.nexo.vivigpt.core.model.WebCitation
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
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.net.URI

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
