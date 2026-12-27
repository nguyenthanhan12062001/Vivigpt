package com.nexo.vivigpt.core.llm

import com.nexo.vivigpt.core.common.ThinkingSpecs
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.CatalogModelInfo
import com.nexo.vivigpt.core.model.DefaultModelCatalog
import com.nexo.vivigpt.core.model.ThinkingLevelOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale

object KiloCatalogUrls {
    const val KILO_MODELS_URL = "https://api.kilo.ai/api/gateway/models"
    const val KILO_CHAT_URL = "https://api.kilo.ai/api/gateway/chat/completions"
    const val KILO_CHAT_ALT_URL = "https://ai-gateway.kilo.ai/api/v1/chat/completions"
    const val POLLINATIONS_CHAT_URL = "https://text.pollinations.ai/openai/chat/completions"
    const val MODELS_DEV_URL = "https://models.dev/api.json"
}

object KiloFreeCatalogParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parseKiloFreeModels(
        rawJson: String,
        modelsDevMap: Map<String, CatalogModelInfo> = emptyMap(),
    ): List<CatalogModelInfo> {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull()
            ?: return DefaultModelCatalog.kiloBuiltInFreeCatalog
        val data = root["data"] as? JsonArray ?: return DefaultModelCatalog.kiloBuiltInFreeCatalog

        val parsed = mutableListOf<CatalogModelInfo>()
        parsed += DefaultModelCatalog.kiloBuiltInFreeCatalog

        for (item in data) {
            val obj = item as? JsonObject ?: continue
            val id = obj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (id.isEmpty() || id == "kilo-auto/free" || id == "openai-fast") continue

            val pricingObj = obj["pricing"] as? JsonObject
            val promptCost = pricingObj?.get("prompt")?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
            val completionCost = pricingObj?.get("completion")?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
            val isExplicitFree = obj["isFree"]?.jsonPrimitive?.booleanOrNull == true ||
                obj["is_free"]?.jsonPrimitive?.booleanOrNull == true
            val isZeroPrice = promptCost == 0.0 && completionCost == 0.0
            val hasFreeSuffix = id.endsWith(":free", ignoreCase = true) ||
                id.endsWith("/free", ignoreCase = true)
            if (!isExplicitFree && !isZeroPrice && !hasFreeSuffix) continue

            val supportedParams = (obj["supported_parameters"] as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull?.lowercase(Locale.ROOT) }
                ?.toSet()
                ?: emptySet()

            // Kilo gateway free tool-capable filter ("tools" in supported_parameters,
            // or explicitly allow kilo-free models when gateway omits supported_parameters array).
            val supportsTools = if (supportedParams.isEmpty()) true else "tools" in supportedParams
            if (!supportsTools) continue

            val archObj = obj["architecture"] as? JsonObject
            val modality = archObj?.get("modality")?.jsonPrimitive?.contentOrNull?.lowercase(Locale.ROOT).orEmpty()
            val inputModalities = (archObj?.get("input_modalities") as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull?.lowercase(Locale.ROOT) }
                ?.toSet()
                ?: emptySet()
            val supportsVision = "image" in modality || "image" in inputModalities

            val explicitLevels = extractDynamicThinkingLevels(obj)
            val supportsThinking = "reasoning" in supportedParams ||
                "include_reasoning" in supportedParams ||
                "reasoning_effort" in supportedParams ||
                explicitLevels.isNotEmpty() ||
                "thinking" in id.lowercase(Locale.ROOT) ||
                "reason" in id.lowercase(Locale.ROOT) ||
                "r1" in id.lowercase(Locale.ROOT)

            val contextLen = obj["context_length"]?.jsonPrimitive?.intOrNull
                ?: (obj["top_provider"] as? JsonObject)?.get("context_length")?.jsonPrimitive?.intOrNull
                ?: 128_000

            val rawName = obj["name"]?.jsonPrimitive?.contentOrNull?.trim()
                ?.removePrefix("Free:")
                ?.trim()
                ?: id.substringAfterLast('/')
            val description = obj["description"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().take(160)

            val resolvedLevels = when {
                explicitLevels.isNotEmpty() -> explicitLevels
                supportsThinking -> ThinkingSpecs.fallbackLevelsForModelsDevModel(id, AiProviderKind.KILO_GATEWAY)
                else -> emptyList()
            }
            val defaultLevel = when {
                !supportsThinking -> ThinkingLevelOption.OFF
                ThinkingLevelOption.MEDIUM in resolvedLevels -> ThinkingLevelOption.MEDIUM
                ThinkingLevelOption.LOW in resolvedLevels -> ThinkingLevelOption.LOW
                else -> resolvedLevels.firstOrNull() ?: ThinkingLevelOption.OFF
            }

            val baseInfo = CatalogModelInfo(
                id = id,
                displayName = rawName.ifBlank { id },
                provider = AiProviderKind.KILO_GATEWAY,
                isFree = true,
                supportsTools = true,
                supportsVision = supportsVision,
                supportsThinking = supportsThinking,
                supportedThinkingLevels = resolvedLevels,
                defaultThinkingLevel = defaultLevel,
                contextLength = contextLen.coerceAtLeast(4_096),
                inputUsdPerM = 0.0,
                outputUsdPerM = 0.0,
                cachedInputUsdPerM = 0.0,
                cacheWriteUsdPerM = 0.0,
                description = description,
            )
            parsed += if (modelsDevMap.isNotEmpty()) {
                ThinkingSpecs.enrichCatalogModel(baseInfo, modelsDevMap)
            } else {
                baseInfo
            }
        }
        return parsed.distinctBy { it.id }
    }

    fun parseModelsDevMap(rawJson: String): Map<String, CatalogModelInfo> {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return emptyMap()
        val map = linkedMapOf<String, CatalogModelInfo>()
        for ((providerKey, providerEl) in root) {
            val providerObj = providerEl as? JsonObject ?: continue
            val modelsObj = providerObj["models"] as? JsonObject ?: continue
            val mappedProvider = when (providerKey.lowercase(Locale.ROOT)) {
                "google", "google-vertex" -> AiProviderKind.GEMINI_BYOK
                "anthropic" -> AiProviderKind.ANTHROPIC_COMPAT
                else -> AiProviderKind.OPENAI_COMPAT
            }
            for ((modelKey, modelEl) in modelsObj) {
                val mObj = modelEl as? JsonObject ?: continue
                val id = mObj["id"]?.jsonPrimitive?.contentOrNull ?: modelKey
                val name = mObj["name"]?.jsonPrimitive?.contentOrNull ?: id

                val capObj = mObj["capabilities"] as? JsonObject
                val capReasoningEl = capObj?.get("reasoning")
                val topReasoningEl = mObj["reasoning"]
                val hasReasoningObject = (topReasoningEl is JsonObject) || (capReasoningEl is JsonObject)
                val explicitReasoningBool =
                    (topReasoningEl as? JsonPrimitive)?.booleanOrNull
                        ?: (capReasoningEl as? JsonPrimitive)?.booleanOrNull
                        ?: (capReasoningEl as? JsonObject)?.get("enabled")?.jsonPrimitive?.booleanOrNull

                val extractedLevels = extractDynamicThinkingLevels(mObj)
                val reasoning = explicitReasoningBool ?: (hasReasoningObject || extractedLevels.isNotEmpty())

                val toolCall = mObj["tool_call"]?.jsonPrimitive?.booleanOrNull
                    ?: capObj?.get("tool_call")?.jsonPrimitive?.booleanOrNull
                    ?: true
                val modalities = (mObj["modalities"] as? JsonObject)?.get("input") as? JsonArray
                val vision = modalities?.any { it.jsonPrimitive.contentOrNull == "image" } == true
                val limitObj = mObj["limit"] as? JsonObject
                val contextLen = limitObj?.get("context")?.jsonPrimitive?.intOrNull ?: 128_000
                val costObj = mObj["cost"] as? JsonObject
                val inCost = costObj?.get("input")?.jsonPrimitive?.doubleOrNull
                val outCost = costObj?.get("output")?.jsonPrimitive?.doubleOrNull
                val cacheReadCost = costObj?.get("cache_read")?.jsonPrimitive?.doubleOrNull
                val cacheWriteCost = costObj?.get("cache_write")?.jsonPrimitive?.doubleOrNull

                val resolvedLevels = when {
                    !reasoning -> emptyList()
                    extractedLevels.isNotEmpty() -> extractedLevels
                    else -> ThinkingSpecs.fallbackLevelsForModelsDevModel(id, mappedProvider)
                }
                val defaultEffortStr = ((mObj["parameters"] as? JsonObject)
                    ?.get("reasoning_config") as? JsonObject)
                    ?.get("default_effort")?.jsonPrimitive?.contentOrNull
                val parsedDefault = defaultEffortStr?.let { ThinkingSpecs.parseEffortTokens(listOf(it)).firstOrNull() }
                val defaultLevel = when {
                    !reasoning -> ThinkingLevelOption.OFF
                    parsedDefault != null && parsedDefault in resolvedLevels -> parsedDefault
                    ThinkingLevelOption.MEDIUM in resolvedLevels -> ThinkingLevelOption.MEDIUM
                    ThinkingLevelOption.LOW in resolvedLevels -> ThinkingLevelOption.LOW
                    else -> resolvedLevels.firstOrNull() ?: ThinkingLevelOption.OFF
                }

                val info = CatalogModelInfo(
                    id = id,
                    displayName = name,
                    provider = mappedProvider,
                    isFree = inCost == 0.0 && outCost == 0.0,
                    supportsTools = toolCall,
                    supportsVision = vision,
                    supportsThinking = reasoning,
                    supportedThinkingLevels = resolvedLevels,
                    defaultThinkingLevel = defaultLevel,
                    contextLength = contextLen.coerceAtLeast(4_096),
                    inputUsdPerM = inCost,
                    outputUsdPerM = outCost,
                    cachedInputUsdPerM = cacheReadCost,
                    cacheWriteUsdPerM = cacheWriteCost,
                )
                map[id] = info
                map[id.lowercase(Locale.ROOT)] = info
                val shortId = id.substringAfterLast('/')
                map.putIfAbsent(shortId, info)
                map.putIfAbsent(shortId.lowercase(Locale.ROOT), info)
            }
        }
        return map
    }

    /**
     * Extracts supported thinking/reasoning effort tokens from open-source metadata shapes
     * across models.dev (`reasoning_options`, `parameters.reasoning_config.supported_efforts`,
     * `capabilities.reasoning`, `variants`) and OpenRouter/Kilo catalog objects.
     */
    internal fun extractDynamicThinkingLevels(obj: JsonObject): List<ThinkingLevelOption> {
        val tokens = linkedSetOf<String>()
        var sawToggle = false

        fun collectFromElement(el: JsonElement?) {
            when (el) {
                is JsonPrimitive -> el.contentOrNull?.let { tokens += it }
                is JsonArray -> el.forEach { item ->
                    when (item) {
                        is JsonPrimitive -> item.contentOrNull?.let { tokens += it }
                        is JsonObject -> {
                            val type = item["type"]?.jsonPrimitive?.contentOrNull?.lowercase(Locale.ROOT)
                            if (type == "toggle") sawToggle = true
                            listOf("effort", "level", "id", "value", "name").forEach { key ->
                                item[key]?.jsonPrimitive?.contentOrNull?.let { tokens += it }
                            }
                            collectFromElement(item["efforts"] ?: item["levels"] ?: item["values"] ?: item["options"])
                        }
                        else -> Unit
                    }
                }
                is JsonObject -> {
                    val type = el["type"]?.jsonPrimitive?.contentOrNull?.lowercase(Locale.ROOT)
                    if (type == "toggle") sawToggle = true
                    listOf("supported_efforts", "efforts", "levels", "values", "options", "reasoning_levels").forEach { key ->
                        collectFromElement(el[key])
                    }
                }
                null -> Unit
            }
        }

        collectFromElement(obj["reasoning_options"])
        collectFromElement(obj["reasoning_levels"])
        collectFromElement(obj["supported_thinking_levels"])
        collectFromElement(obj["thinkingLevels"])
        collectFromElement((obj["capabilities"] as? JsonObject)?.get("reasoning"))
        val params = obj["parameters"] as? JsonObject
        collectFromElement(params?.get("reasoning_config"))
        collectFromElement(params?.get("reasoning_effort"))

        val variantsEl = obj["variants"]
        when (variantsEl) {
            is JsonObject -> variantsEl.keys.forEach { tokens += it }
            is JsonArray -> collectFromElement(variantsEl)
            else -> Unit
        }

        val parsed = ThinkingSpecs.parseEffortTokens(tokens).toMutableList()
        if (sawToggle && parsed.isEmpty()) {
            return listOf(
                ThinkingLevelOption.OFF,
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
            )
        }
        if (sawToggle && ThinkingLevelOption.OFF !in parsed && parsed.isNotEmpty()) {
            parsed.add(0, ThinkingLevelOption.OFF)
        }
        return parsed.distinct()
    }
}

internal class KiloAndModelsDevCatalogClient(
    private val okHttp: OkHttpClient,
) {
    suspend fun fetchKiloFreeCatalog(): Result<List<CatalogModelInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(KiloCatalogUrls.KILO_MODELS_URL)
                .header("Accept", "application/json")
                .header("User-Agent", "ViviGPT-Android/1.0")
                .get()
                .build()
            okHttp.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("Kilo catalog HTTP ${res.code}")
                KiloFreeCatalogParser.parseKiloFreeModels(raw)
            }
        }
    }

    suspend fun fetchModelsDevCatalog(): Result<Map<String, CatalogModelInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(KiloCatalogUrls.MODELS_DEV_URL)
                .header("Accept", "application/json")
                .header("User-Agent", "ViviGPT-Android/1.0")
                .get()
                .build()
            okHttp.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("Models.dev HTTP ${res.code}")
                KiloFreeCatalogParser.parseModelsDevMap(raw)
            }
        }
    }
}
