package com.nexo.vivigpt.core.llm

import com.nexo.vivigpt.core.model.AiProviderKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.BufferedReader
import java.io.IOException
import java.security.MessageDigest
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal data class UsageExtractionResult(
    val inputTokens: Long = 0L,
    val outputTokens: Long = 0L,
    val cachedTokens: Long = 0L,
    val cacheWriteTokens: Long = 0L,
    val cacheReported: Boolean = false,
)

internal object SseStreamHelpers {

    /**
     * CRLF-safe SSE line reader: breaks on '\n' and trims optional trailing '\r',
     * preventing lone '\r' characters inside streamed text deltas from splitting lines.
     */
    fun readSseLine(reader: BufferedReader): String? {
        val sb = StringBuilder()
        var readAny = false
        while (true) {
            val ch = reader.read()
            if (ch == -1) {
                return if (readAny || sb.isNotEmpty()) sb.toString() else null
            }
            readAny = true
            if (ch == '\n'.code) {
                if (sb.isNotEmpty() && sb[sb.length - 1] == '\r') {
                    sb.setLength(sb.length - 1)
                }
                return sb.toString()
            }
            sb.append(ch.toChar())
        }
    }

    suspend fun readSseLineWithStallGuard(
        reader: BufferedReader,
        stallTimeoutMs: Long,
    ): String? {
        return try {
            withTimeout(stallTimeoutMs) {
                withContext(Dispatchers.IO) {
                    readSseLine(reader)
                }
            }
        } catch (e: TimeoutCancellationException) {
            throw AiGatewayException(
                AiGatewayException.ErrorCode.TIMEOUT,
                "Stream stalled for ${stallTimeoutMs / 1000}s without data.",
                e,
            )
        }
    }

    /**
     * Executes an OkHttp request in a coroutine-cancellable way and keeps the
     * underlying Call bound to the active coroutine Job so cancelling Stop aborts
     * blocked socket reads immediately.
     */
    suspend fun <T> executeCancellable(
        okHttp: OkHttpClient,
        request: Request,
        block: suspend (Response) -> T,
    ): T {
        val call = okHttp.newCall(request)
        val response = suspendCancellableCoroutine<Response> { cont ->
            cont.invokeOnCancellation { runCatching { call.cancel() } }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isCancelled) return
                    cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    if (cont.isCancelled) {
                        runCatching { response.close() }
                        return
                    }
                    cont.resume(response)
                }
            })
        }
        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) {
                runCatching { call.cancel() }
                runCatching { response.close() }
            }
        }
        return try {
            response.use { block(it) }
        } finally {
            cancelHandle?.dispose()
        }
    }

    fun extractMidStreamError(obj: JsonObject): String? {
        val err = obj["error"] ?: return null
        return when (err) {
            is JsonObject -> err["message"]?.jsonPrimitive?.contentOrNull
                ?: err["code"]?.jsonPrimitive?.contentOrNull
                ?: err.toString().take(200)
            else -> err.toString().take(200)
        }
    }

    fun extractUsage(usageObj: JsonObject?): UsageExtractionResult {
        if (usageObj == null) return UsageExtractionResult()
        val promptTok = usageObj["prompt_tokens"]?.jsonPrimitive?.longOrNull
            ?: usageObj["input_tokens"]?.jsonPrimitive?.longOrNull
            ?: usageObj["promptTokenCount"]?.jsonPrimitive?.longOrNull
            ?: 0L
        val completionTok = usageObj["completion_tokens"]?.jsonPrimitive?.longOrNull
            ?: usageObj["output_tokens"]?.jsonPrimitive?.longOrNull
            ?: usageObj["candidatesTokenCount"]?.jsonPrimitive?.longOrNull
            ?: 0L

        val promptDetails = (usageObj["prompt_tokens_details"] as? JsonObject)
            ?: (usageObj["input_tokens_details"] as? JsonObject)
            ?: (usageObj["input_token_details"] as? JsonObject)

        val directCached = usageObj["cached_tokens"]?.jsonPrimitive?.longOrNull
            ?: usageObj["cache_read_input_tokens"]?.jsonPrimitive?.longOrNull
            ?: usageObj["cached_input_tokens"]?.jsonPrimitive?.longOrNull
            ?: usageObj["cachedContentTokenCount"]?.jsonPrimitive?.longOrNull
            ?: promptDetails?.get("cached_tokens")?.jsonPrimitive?.longOrNull
            ?: promptDetails?.get("cache_read_tokens")?.jsonPrimitive?.longOrNull
            ?: promptDetails?.get("cache_read")?.jsonPrimitive?.longOrNull

        val directCacheWrite = usageObj["cache_creation_input_tokens"]?.jsonPrimitive?.longOrNull
            ?: usageObj["cache_write_tokens"]?.jsonPrimitive?.longOrNull
            ?: usageObj["cache_creation_tokens"]?.jsonPrimitive?.longOrNull
            ?: promptDetails?.get("cache_write_tokens")?.jsonPrimitive?.longOrNull
            ?: promptDetails?.get("cache_creation_tokens")?.jsonPrimitive?.longOrNull

        val cacheReported = directCached != null ||
            directCacheWrite != null ||
            promptDetails?.containsKey("cached_tokens") == true

        return UsageExtractionResult(
            inputTokens = promptTok,
            outputTokens = completionTok,
            cachedTokens = directCached ?: 0L,
            cacheWriteTokens = directCacheWrite ?: 0L,
            cacheReported = cacheReported,
        )
    }

    fun extractReasoningDelta(container: JsonObject?): String? {
        if (container == null) return null
        val direct = container["reasoning_content"]?.jsonPrimitive?.contentOrNull
            ?: container["reasoning"]?.jsonPrimitive?.contentOrNull
            ?: container["thinking"]?.jsonPrimitive?.contentOrNull
        if (!direct.isNullOrEmpty()) return direct

        val details = container["reasoning_details"] as? JsonArray ?: return null
        val joined = buildString {
            details.forEach { el ->
                val obj = el as? JsonObject ?: return@forEach
                val part = obj["text"]?.jsonPrimitive?.contentOrNull
                    ?: obj["summary"]?.jsonPrimitive?.contentOrNull
                    ?: obj["content"]?.jsonPrimitive?.contentOrNull
                if (!part.isNullOrEmpty()) append(part)
            }
        }
        return joined.takeIf { it.isNotEmpty() }
    }

    fun extractContentDelta(container: JsonObject?): String? {
        if (container == null) return null
        val rawContent: JsonElement = container["content"] ?: return null
        return when (rawContent) {
            is JsonArray -> buildString {
                rawContent.forEach { part ->
                    val obj = part as? JsonObject ?: return@forEach
                    val text = obj["text"]?.jsonPrimitive?.contentOrNull
                        ?: obj["output_text"]?.jsonPrimitive?.contentOrNull
                    if (!text.isNullOrEmpty()) append(text)
                }
            }.takeIf { it.isNotEmpty() }
            else -> rawContent.jsonPrimitive.contentOrNull
        }
    }

    fun parsePooledKeys(rawKeys: String?): List<String> {
        if (rawKeys.isNullOrBlank()) return emptyList()
        return rawKeys
            .split(',', '\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    fun stablePromptCacheKey(provider: AiProviderKind, seed: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("${provider.name}:$seed".toByteArray(Charsets.UTF_8))
        val hex = digest.take(8).joinToString("") { "%02x".format(it) }
        return "pc_$hex"
    }
}
