package com.nexo.vivigpt.core.llm

import android.util.Base64
import com.nexo.vivigpt.core.model.GeminiDiscoveredModel
import com.nexo.vivigpt.core.model.GeminiKeyHealthStatus
import com.nexo.vivigpt.core.model.GeminiKeyVerificationItem
import com.nexo.vivigpt.core.model.GeminiVerificationReport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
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
import java.net.URLEncoder

internal fun extractGeminiByokErrorMessage(json: Json, raw: String): String = runCatching {
    val el = json.parseToJsonElement(raw)
    if (el is JsonObject) {
        el["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
            ?: el["error"]?.jsonObject?.get("status")?.jsonPrimitive?.contentOrNull
            ?: raw.take(220)
    } else {
        raw.take(220)
    }
}.getOrDefault(raw.take(220))

internal class GeminiByokDiscoveryAndImage(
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
                    val err = extractGeminiByokErrorMessage(json, raw)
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
                    errorMessage = extractGeminiByokErrorMessage(json, raw),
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
                val err = extractGeminiByokErrorMessage(json, raw)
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
                    add(JsonPrimitive("TEXT"))
                    add(JsonPrimitive("IMAGE"))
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
                val err = extractGeminiByokErrorMessage(json, raw)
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
}
