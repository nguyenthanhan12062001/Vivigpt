package com.nexo.vivigpt.core.llm

import android.util.Base64
import com.nexo.vivigpt.core.model.CustomOpenAiEndpoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

internal fun extractGatewayErrorMessage(json: Json, raw: String): String = runCatching {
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

internal fun estimateGatewayTokens(text: String): Long = (text.length / 4L).coerceAtLeast(1L)

internal class AiGatewayImageClient(
    private val okHttp: OkHttpClient,
    private val json: Json,
) {
    suspend fun generateOpenAiCompatImage(
        prompt: String,
        endpoint: CustomOpenAiEndpoint,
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
                        "HTTP ${res.code}: ${extractGatewayErrorMessage(json, raw)}",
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
}
