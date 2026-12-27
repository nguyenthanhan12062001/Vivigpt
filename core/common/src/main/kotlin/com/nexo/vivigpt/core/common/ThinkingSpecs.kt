package com.nexo.vivigpt.core.common

import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.CatalogModelInfo
import com.nexo.vivigpt.core.model.DefaultModelCatalog
import com.nexo.vivigpt.core.model.GeminiDiscoveredModel
import com.nexo.vivigpt.core.model.LocalModelSpec
import com.nexo.vivigpt.core.model.ThinkingLevelOption
import java.util.Locale

data class ThinkingCapability(
    val supportsThinking: Boolean,
    val supportedLevels: List<ThinkingLevelOption>,
    val defaultLevel: ThinkingLevelOption,
    val isToggleOnly: Boolean = false,
)

object ThinkingSpecs {

    private val AUTO_ROUTER_LEVELS = listOf(
        ThinkingLevelOption.OFF,
        ThinkingLevelOption.MINIMAL,
        ThinkingLevelOption.LOW,
        ThinkingLevelOption.MEDIUM,
        ThinkingLevelOption.HIGH,
    )

    private val KILO_AUTO_LEVELS = listOf(
        ThinkingLevelOption.OFF,
        ThinkingLevelOption.LOW,
        ThinkingLevelOption.MEDIUM,
        ThinkingLevelOption.HIGH,
    )

    private val KNOWN_NON_THINKING_CUSTOM_MARKERS = listOf(
        "gpt-3.5", "gpt-4o", "gpt-4-turbo", "gpt-4.1", "openai-fast",
        "llama-3.1", "llama-3.2", "llama-3.3", "mistral-7b", "gemma-2",
    )

    fun parseEffortTokens(rawTokens: Collection<String>): List<ThinkingLevelOption> {
        val mapped = linkedSetOf<ThinkingLevelOption>()
        for (raw in rawTokens) {
            when (raw.trim().lowercase(Locale.ROOT)) {
                "none", "off", "disabled", "false", "0" -> mapped += ThinkingLevelOption.OFF
                "minimal", "min" -> mapped += ThinkingLevelOption.MINIMAL
                "low" -> mapped += ThinkingLevelOption.LOW
                "medium", "med" -> mapped += ThinkingLevelOption.MEDIUM
                "high" -> mapped += ThinkingLevelOption.HIGH
                "xhigh", "extra_high", "extra-high" -> mapped += ThinkingLevelOption.XHIGH
                "max" -> mapped += ThinkingLevelOption.MAX
            }
        }
        return ThinkingLevelOption.entries.filter { it in mapped }
    }

    fun findModelsDevEntry(
        modelId: String,
        modelsDevMap: Map<String, CatalogModelInfo>,
    ): CatalogModelInfo? {
        if (modelsDevMap.isEmpty() || modelId.isBlank()) return null
        val clean = modelId.trim()
        val afterSlash = clean.substringAfterLast('/')
        val stripTag = clean.substringBefore(':').trim()
        val stripTagAfterSlash = afterSlash.substringBefore(':').trim()
        val candidates = listOf(
            clean,
            clean.lowercase(Locale.ROOT),
            stripTag,
            stripTag.lowercase(Locale.ROOT),
            afterSlash,
            afterSlash.lowercase(Locale.ROOT),
            stripTagAfterSlash,
            stripTagAfterSlash.lowercase(Locale.ROOT),
            stripTagAfterSlash.removeSuffix("-free"),
        ).distinct()
        for (key in candidates) {
            modelsDevMap[key]?.let { return it }
        }
        return modelsDevMap.entries.firstOrNull { (k, _) ->
            k.equals(clean, ignoreCase = true) ||
                k.equals(stripTagAfterSlash, ignoreCase = true)
        }?.value
    }

    fun enrichCatalogModel(
        item: CatalogModelInfo,
        modelsDevMap: Map<String, CatalogModelInfo>,
    ): CatalogModelInfo {
        if (item.id == "kilo-auto/free") {
            val base = DefaultModelCatalog.kiloBuiltInFreeCatalog.firstOrNull { it.id == "kilo-auto/free" }
            return if (base != null) {
                item.copy(
                    supportsThinking = true,
                    supportedThinkingLevels = item.supportedThinkingLevels.ifEmpty { base.supportedThinkingLevels },
                    defaultThinkingLevel = if (item.defaultThinkingLevel != ThinkingLevelOption.OFF) {
                        item.defaultThinkingLevel
                    } else {
                        base.defaultThinkingLevel
                    },
                )
            } else {
                item
            }
        }
        val dev = findModelsDevEntry(item.id, modelsDevMap) ?: return item
        val mergedSupportsThinking = item.supportsThinking || dev.supportsThinking
        val mergedLevels = when {
            item.supportedThinkingLevels.isNotEmpty() && !looksLikeGenericFallback(item.supportedThinkingLevels, dev.supportedThinkingLevels) ->
                item.supportedThinkingLevels
            dev.supportedThinkingLevels.isNotEmpty() -> dev.supportedThinkingLevels
            item.supportedThinkingLevels.isNotEmpty() -> item.supportedThinkingLevels
            mergedSupportsThinking -> fallbackLevelsForModelsDevModel(item.id, item.provider)
            else -> emptyList()
        }
        val mergedDefault = when {
            !mergedSupportsThinking -> ThinkingLevelOption.OFF
            item.defaultThinkingLevel in mergedLevels && item.defaultThinkingLevel != ThinkingLevelOption.OFF ->
                item.defaultThinkingLevel
            dev.defaultThinkingLevel in mergedLevels -> dev.defaultThinkingLevel
            else -> pickDefaultLevel(mergedLevels)
        }
        return item.copy(
            supportsThinking = mergedSupportsThinking,
            supportedThinkingLevels = mergedLevels,
            defaultThinkingLevel = mergedDefault,
            supportsVision = item.supportsVision || dev.supportsVision,
            contextLength = maxOf(item.contextLength, dev.contextLength),
            inputUsdPerM = item.inputUsdPerM ?: dev.inputUsdPerM,
            outputUsdPerM = item.outputUsdPerM ?: dev.outputUsdPerM,
            cachedInputUsdPerM = item.cachedInputUsdPerM ?: dev.cachedInputUsdPerM,
            cacheWriteUsdPerM = item.cacheWriteUsdPerM ?: dev.cacheWriteUsdPerM,
        )
    }

    private fun looksLikeGenericFallback(
        current: List<ThinkingLevelOption>,
        fromDev: List<ThinkingLevelOption>,
    ): Boolean = fromDev.isNotEmpty() &&
        current == listOf(ThinkingLevelOption.LOW, ThinkingLevelOption.MEDIUM, ThinkingLevelOption.HIGH) &&
        fromDev != current

    fun fallbackLevelsForModelsDevModel(
        modelId: String,
        provider: AiProviderKind = AiProviderKind.OPENAI_COMPAT,
    ): List<ThinkingLevelOption> {
        val lower = modelId.lowercase(Locale.ROOT)
        return when {
            "helium" in lower -> listOf(
                ThinkingLevelOption.MINIMAL,
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
                ThinkingLevelOption.XHIGH,
            )
            "gemini-2.5-pro" in lower || "gemini-4" in lower || "hydrogen" in lower -> listOf(
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
            )
            "gemini-2.5-flash" in lower || "gemini-3" in lower -> listOf(
                ThinkingLevelOption.OFF,
                ThinkingLevelOption.MINIMAL,
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
            )
            "claude" in lower || provider == AiProviderKind.ANTHROPIC_COMPAT -> listOf(
                ThinkingLevelOption.OFF,
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
                ThinkingLevelOption.MAX,
            )
            "gpt-5" in lower -> listOf(
                ThinkingLevelOption.OFF,
                ThinkingLevelOption.MINIMAL,
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
                ThinkingLevelOption.XHIGH,
            )
            "o1" in lower || "o3" in lower || "o4" in lower -> listOf(
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
                ThinkingLevelOption.XHIGH,
            )
            "deepseek-r1" in lower || "deepseek-reasoner" in lower -> listOf(
                ThinkingLevelOption.OFF,
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
            )
            else -> listOf(
                ThinkingLevelOption.OFF,
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
            )
        }
    }

    fun resolveCapability(
        provider: AiProviderKind,
        modelId: String,
        kiloCatalog: List<CatalogModelInfo> = emptyList(),
        discoveredGeminiModels: List<GeminiDiscoveredModel> = emptyList(),
        modelsDevMap: Map<String, CatalogModelInfo> = emptyMap(),
        localModels: List<LocalModelSpec> = emptyList(),
    ): ThinkingCapability {
        val cleanId = modelId.trim()
        if (cleanId == DefaultModelCatalog.AUTO_ROUTER_MODEL_ID) {
            return ThinkingCapability(
                supportsThinking = true,
                supportedLevels = AUTO_ROUTER_LEVELS,
                defaultLevel = ThinkingLevelOption.LOW,
            )
        }
        val devEntry = findModelsDevEntry(cleanId, modelsDevMap)

        return when (provider) {
            AiProviderKind.GEMINI_FREE_FIREBASE -> {
                val catalogDef = when {
                    cleanId.contains("flash-lite", ignoreCase = true) -> DefaultModelCatalog.geminiFreeFallback
                    else -> DefaultModelCatalog.geminiFreePrimary
                }
                val levels = devEntry?.supportedThinkingLevels?.takeIf { it.isNotEmpty() }
                    ?: catalogDef.supportedThinkingLevels
                ThinkingCapability(
                    supportsThinking = true,
                    supportedLevels = levels,
                    defaultLevel = catalogDef.defaultThinkingLevel,
                )
            }

            AiProviderKind.GEMINI_BYOK -> {
                val normalized = cleanId.removePrefix("models/").trim()
                val discovered = discoveredGeminiModels.firstOrNull { it.id.equals(normalized, ignoreCase = true) }
                val catalogDef = DefaultModelCatalog.geminiByokModels.firstOrNull { it.id.equals(normalized, ignoreCase = true) }
                val devForNormalized = devEntry ?: findModelsDevEntry(normalized, modelsDevMap)

                val supports = when {
                    discovered != null -> discovered.supportsThinking
                    devForNormalized != null -> devForNormalized.supportsThinking
                    catalogDef != null -> catalogDef.supportsThinking
                    else -> supportsThinkingConfig(normalized)
                }
                if (!supports) {
                    return ThinkingCapability(
                        supportsThinking = false,
                        supportedLevels = emptyList(),
                        defaultLevel = ThinkingLevelOption.OFF,
                    )
                }
                val levels = discovered?.supportedThinkingLevels?.takeIf { it.isNotEmpty() }
                    ?: devForNormalized?.supportedThinkingLevels?.takeIf { it.isNotEmpty() }
                    ?: catalogDef?.supportedThinkingLevels?.takeIf { it.isNotEmpty() }
                    ?: supportedLevelsFor(normalized)
                val defLevel = catalogDef?.defaultThinkingLevel?.takeIf { it in levels }
                    ?: devForNormalized?.defaultThinkingLevel?.takeIf { it in levels }
                    ?: pickDefaultLevel(levels)
                ThinkingCapability(
                    supportsThinking = levels.isNotEmpty(),
                    supportedLevels = levels,
                    defaultLevel = defLevel,
                )
            }

            AiProviderKind.KILO_GATEWAY -> {
                if (cleanId.equals("kilo-auto/free", ignoreCase = true) || cleanId.isEmpty()) {
                    val catalogEntry = kiloCatalog.firstOrNull { it.id.equals("kilo-auto/free", ignoreCase = true) }
                    val levels = catalogEntry?.supportedThinkingLevels?.takeIf { it.isNotEmpty() } ?: KILO_AUTO_LEVELS
                    return ThinkingCapability(
                        supportsThinking = true,
                        supportedLevels = levels,
                        defaultLevel = ThinkingLevelOption.LOW,
                    )
                }
                val rawCatalogEntry = kiloCatalog.firstOrNull { it.id.equals(cleanId, ignoreCase = true) }
                val enriched = rawCatalogEntry?.let { enrichCatalogModel(it, modelsDevMap) }
                val supports = when {
                    enriched != null -> enriched.supportsThinking
                    devEntry != null -> devEntry.supportsThinking
                    else -> inferProtocolThinkingSupport(cleanId)
                }
                if (!supports) {
                    return ThinkingCapability(
                        supportsThinking = false,
                        supportedLevels = emptyList(),
                        defaultLevel = ThinkingLevelOption.OFF,
                    )
                }
                val levels = enriched?.supportedThinkingLevels?.takeIf { it.isNotEmpty() }
                    ?: devEntry?.supportedThinkingLevels?.takeIf { it.isNotEmpty() }
                    ?: fallbackLevelsForModelsDevModel(cleanId, provider)
                val defLevel = enriched?.defaultThinkingLevel?.takeIf { it in levels }
                    ?: devEntry?.defaultThinkingLevel?.takeIf { it in levels }
                    ?: pickDefaultLevel(levels)
                ThinkingCapability(
                    supportsThinking = levels.isNotEmpty(),
                    supportedLevels = levels,
                    defaultLevel = defLevel,
                )
            }

            AiProviderKind.OPENAI_COMPAT, AiProviderKind.ANTHROPIC_COMPAT -> {
                val supports = when {
                    devEntry != null -> devEntry.supportsThinking
                    provider == AiProviderKind.ANTHROPIC_COMPAT -> inferAnthropicThinkingSupport(cleanId)
                    else -> inferProtocolThinkingSupport(cleanId)
                }
                if (!supports) {
                    return ThinkingCapability(
                        supportsThinking = false,
                        supportedLevels = emptyList(),
                        defaultLevel = ThinkingLevelOption.OFF,
                    )
                }
                val levels = devEntry?.supportedThinkingLevels?.takeIf { it.isNotEmpty() }
                    ?: fallbackLevelsForModelsDevModel(cleanId, provider)
                val defLevel = devEntry?.defaultThinkingLevel?.takeIf { it in levels }
                    ?: pickDefaultLevel(levels)
                ThinkingCapability(
                    supportsThinking = levels.isNotEmpty(),
                    supportedLevels = levels,
                    defaultLevel = defLevel,
                )
            }

            AiProviderKind.LOCAL_GGUF -> {
                val localSpec = localModels.firstOrNull { it.id.equals(cleanId, ignoreCase = true) }
                val targetName = localSpec?.name ?: cleanId
                val lower = "$cleanId $targetName".lowercase(Locale.ROOT)
                val supports = devEntry?.supportsThinking
                    ?: ("qwen3" in lower || "thinking" in lower || "reason" in lower || "-r1" in lower)
                if (!supports) {
                    return ThinkingCapability(
                        supportsThinking = false,
                        supportedLevels = emptyList(),
                        defaultLevel = ThinkingLevelOption.OFF,
                    )
                }
                val levels = devEntry?.supportedThinkingLevels?.takeIf { it.isNotEmpty() }
                    ?: listOf(ThinkingLevelOption.OFF, ThinkingLevelOption.LOW)
                ThinkingCapability(
                    supportsThinking = true,
                    supportedLevels = levels,
                    defaultLevel = if (ThinkingLevelOption.LOW in levels) ThinkingLevelOption.LOW else levels.first(),
                )
            }
        }
    }

    private fun inferAnthropicThinkingSupport(modelId: String): Boolean {
        val lower = modelId.lowercase(Locale.ROOT)
        if ("claude-3-5" in lower || "claude-3.5" in lower || "claude-3-haiku" in lower || "claude-3-opus" in lower || "claude-3-sonnet" in lower) {
            return false
        }
        return "claude-3-7" in lower || "claude-3.7" in lower ||
            "claude-4" in lower || "sonnet-4" in lower || "opus-4" in lower || "haiku-4" in lower ||
            "thinking" in lower
    }

    private fun inferProtocolThinkingSupport(modelId: String): Boolean {
        val lower = modelId.lowercase(Locale.ROOT)
        if (KNOWN_NON_THINKING_CUSTOM_MARKERS.any { it in lower } && "thinking" !in lower) {
            return false
        }
        return supportsThinkingConfig(modelId) ||
            listOf(
                "reason", "r1", "qwq", "qwen3", "gpt-5", "gpt-oss", "o1", "o3", "o4",
                "claude-3-7", "claude-3.7", "claude-4", "sonnet-4", "opus-4",
                "glm-4.5", "glm-4.6", "glm-z", "kimi-k2",
            ).any { it in lower }
    }

    private fun pickDefaultLevel(levels: List<ThinkingLevelOption>): ThinkingLevelOption = when {
        ThinkingLevelOption.LOW in levels -> ThinkingLevelOption.LOW
        ThinkingLevelOption.MEDIUM in levels -> ThinkingLevelOption.MEDIUM
        ThinkingLevelOption.MINIMAL in levels -> ThinkingLevelOption.MINIMAL
        else -> levels.firstOrNull() ?: ThinkingLevelOption.OFF
    }

    fun supportsThinkingConfig(modelId: String): Boolean {
        val lower = modelId.lowercase(Locale.ROOT)
        if ("gemini-2.0" in lower || "gemini-1.5" in lower || "gemini-1.0" in lower) {
            return "thinking" in lower
        }
        return "gemini-2.5" in lower ||
            "gemini-3" in lower ||
            "gemini-4" in lower ||
            "hydrogen" in lower ||
            "helium" in lower ||
            "thinking" in lower
    }

    fun supportedLevelsFor(modelId: String): List<ThinkingLevelOption> {
        val lower = modelId.lowercase(Locale.ROOT)
        return when {
            "gemini-2.0" in lower && "thinking" !in lower -> emptyList()
            "hydrogen" in lower || "gemini-4" in lower || "gemini-2.5-pro" in lower -> listOf(
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
            )
            "helium" in lower -> listOf(
                ThinkingLevelOption.MINIMAL,
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
                ThinkingLevelOption.XHIGH,
            )
            "gemini-2.5-flash" in lower -> listOf(
                ThinkingLevelOption.OFF,
                ThinkingLevelOption.MINIMAL,
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
            )
            "flash-lite" in lower || "flash" in lower -> listOf(
                ThinkingLevelOption.MINIMAL,
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
            )
            "claude" in lower -> listOf(
                ThinkingLevelOption.OFF,
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
                ThinkingLevelOption.MAX,
            )
            "gpt-5" in lower || "o1" in lower || "o3" in lower || "o4" in lower -> listOf(
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
                ThinkingLevelOption.XHIGH,
            )
            "deepseek-r1" in lower || "deepseek-reasoner" in lower -> listOf(
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
            )
            "qwen" in lower || "thinking" in lower || "reason" in lower -> listOf(
                ThinkingLevelOption.OFF,
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
            )
            else -> listOf(
                ThinkingLevelOption.OFF,
                ThinkingLevelOption.MINIMAL,
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
                ThinkingLevelOption.XHIGH,
                ThinkingLevelOption.MAX,
            )
        }
    }

    fun clampLevel(capability: ThinkingCapability, requested: ThinkingLevelOption): ThinkingLevelOption {
        if (!capability.supportsThinking || capability.supportedLevels.isEmpty()) return ThinkingLevelOption.OFF
        if (requested in capability.supportedLevels) return requested
        val ordinal = requested.ordinal
        return capability.supportedLevels.minByOrNull { kotlin.math.abs(it.ordinal - ordinal) }
            ?: capability.defaultLevel
    }

    fun clampLevel(modelId: String, requested: ThinkingLevelOption): ThinkingLevelOption {
        val supported = supportedLevelsFor(modelId)
        if (supported.isEmpty()) return ThinkingLevelOption.OFF
        if (requested in supported) return requested
        val ordinal = requested.ordinal
        return supported.minByOrNull { kotlin.math.abs(it.ordinal - ordinal) } ?: ThinkingLevelOption.LOW
    }

    fun openAiReasoningEffort(
        modelId: String,
        requested: ThinkingLevelOption,
        supportedLevels: List<ThinkingLevelOption> = emptyList(),
    ): String? {
        val effectiveSupported = supportedLevels.ifEmpty { supportedLevelsFor(modelId) }
        val clamped = if (effectiveSupported.isEmpty()) {
            ThinkingLevelOption.OFF
        } else if (requested in effectiveSupported) {
            requested
        } else {
            effectiveSupported.minByOrNull { kotlin.math.abs(it.ordinal - requested.ordinal) } ?: ThinkingLevelOption.LOW
        }
        return when (clamped) {
            ThinkingLevelOption.OFF -> null
            ThinkingLevelOption.MINIMAL -> if (ThinkingLevelOption.MINIMAL in effectiveSupported) "minimal" else "low"
            ThinkingLevelOption.LOW -> "low"
            ThinkingLevelOption.MEDIUM -> "medium"
            ThinkingLevelOption.HIGH -> "high"
            ThinkingLevelOption.XHIGH, ThinkingLevelOption.MAX ->
                if (ThinkingLevelOption.XHIGH in effectiveSupported) "xhigh" else "high"
        }
    }

    fun anthropicBudgetTokens(
        modelId: String,
        requested: ThinkingLevelOption,
        supportedLevels: List<ThinkingLevelOption> = emptyList(),
    ): Int? {
        val effectiveSupported = supportedLevels.ifEmpty { supportedLevelsFor(modelId) }
        val clamped = if (effectiveSupported.isEmpty()) {
            ThinkingLevelOption.OFF
        } else if (requested in effectiveSupported) {
            requested
        } else {
            effectiveSupported.minByOrNull { kotlin.math.abs(it.ordinal - requested.ordinal) } ?: ThinkingLevelOption.LOW
        }
        return when (clamped) {
            ThinkingLevelOption.OFF -> null
            ThinkingLevelOption.MINIMAL -> 1024
            ThinkingLevelOption.LOW -> 2048
            ThinkingLevelOption.MEDIUM -> 6144
            ThinkingLevelOption.HIGH -> 16384
            ThinkingLevelOption.XHIGH -> 24576
            ThinkingLevelOption.MAX -> 32768
        }
    }

    fun geminiThinkingBudget(
        modelId: String,
        requested: ThinkingLevelOption,
        supportedLevels: List<ThinkingLevelOption> = emptyList(),
    ): Int {
        val effectiveSupported = supportedLevels.ifEmpty { supportedLevelsFor(modelId) }
        val clamped = if (effectiveSupported.isEmpty()) {
            ThinkingLevelOption.OFF
        } else if (requested in effectiveSupported) {
            requested
        } else {
            effectiveSupported.minByOrNull { kotlin.math.abs(it.ordinal - requested.ordinal) } ?: ThinkingLevelOption.LOW
        }
        return when (clamped) {
            ThinkingLevelOption.OFF -> 0
            ThinkingLevelOption.MINIMAL -> 512
            ThinkingLevelOption.LOW -> 1024
            ThinkingLevelOption.MEDIUM -> 4096
            ThinkingLevelOption.HIGH, ThinkingLevelOption.XHIGH, ThinkingLevelOption.MAX -> 8192
        }
    }

    fun usesGeminiThinkingLevelApi(modelId: String): Boolean {
        val lower = modelId.lowercase(Locale.ROOT)
        return "gemini-3" in lower || "gemini-4" in lower || "hydrogen" in lower || "helium" in lower
    }

    fun geminiApiThinkingLevelString(
        modelId: String,
        requested: ThinkingLevelOption,
        supportedLevels: List<ThinkingLevelOption> = emptyList(),
    ): String {
        val effectiveSupported = supportedLevels.ifEmpty { supportedLevelsFor(modelId) }
        val clamped = if (effectiveSupported.isEmpty()) {
            ThinkingLevelOption.LOW
        } else if (requested in effectiveSupported) {
            requested
        } else {
            effectiveSupported.minByOrNull { kotlin.math.abs(it.ordinal - requested.ordinal) } ?: ThinkingLevelOption.LOW
        }
        val isHelium = "helium" in modelId.lowercase(Locale.ROOT) || ThinkingLevelOption.XHIGH in effectiveSupported
        return when (clamped) {
            ThinkingLevelOption.MINIMAL -> "MINIMAL"
            ThinkingLevelOption.OFF, ThinkingLevelOption.LOW -> "LOW"
            ThinkingLevelOption.MEDIUM -> "MEDIUM"
            ThinkingLevelOption.XHIGH, ThinkingLevelOption.MAX -> if (isHelium) "XHIGH" else "HIGH"
            ThinkingLevelOption.HIGH -> "HIGH"
        }
    }
}
