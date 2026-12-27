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

    fun parseEffortTokens(rawTokens: Collection<String>): List<ThinkingLevelOption> =
        ThinkingCatalogRules.parseEffortTokens(rawTokens)

    fun findModelsDevEntry(
        modelId: String,
        modelsDevMap: Map<String, CatalogModelInfo>,
    ): CatalogModelInfo? = ThinkingCatalogRules.findModelsDevEntry(modelId, modelsDevMap)

    fun enrichCatalogModel(
        item: CatalogModelInfo,
        modelsDevMap: Map<String, CatalogModelInfo>,
    ): CatalogModelInfo = ThinkingCatalogRules.enrichCatalogModel(item, modelsDevMap)

    fun fallbackLevelsForModelsDevModel(
        modelId: String,
        provider: AiProviderKind = AiProviderKind.OPENAI_COMPAT,
    ): List<ThinkingLevelOption> = ThinkingCatalogRules.fallbackLevelsForModelsDevModel(modelId, provider)

    fun supportsThinkingConfig(modelId: String): Boolean =
        ThinkingCatalogRules.supportsThinkingConfig(modelId)

    fun supportedLevelsFor(modelId: String): List<ThinkingLevelOption> =
        ThinkingCatalogRules.supportedLevelsFor(modelId)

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
                supportedLevels = ThinkingCatalogRules.AUTO_ROUTER_LEVELS,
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
                    ?: ThinkingCatalogRules.pickDefaultLevel(levels)
                ThinkingCapability(
                    supportsThinking = levels.isNotEmpty(),
                    supportedLevels = levels,
                    defaultLevel = defLevel,
                )
            }

            AiProviderKind.KILO_GATEWAY -> {
                if (cleanId.equals("kilo-auto/free", ignoreCase = true) || cleanId.isEmpty()) {
                    val catalogEntry = kiloCatalog.firstOrNull { it.id.equals("kilo-auto/free", ignoreCase = true) }
                    val levels = catalogEntry?.supportedThinkingLevels?.takeIf { it.isNotEmpty() }
                        ?: ThinkingCatalogRules.KILO_AUTO_LEVELS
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
                    else -> ThinkingCatalogRules.inferProtocolThinkingSupport(cleanId)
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
                    ?: ThinkingCatalogRules.pickDefaultLevel(levels)
                ThinkingCapability(
                    supportsThinking = levels.isNotEmpty(),
                    supportedLevels = levels,
                    defaultLevel = defLevel,
                )
            }

            AiProviderKind.OPENAI_COMPAT, AiProviderKind.ANTHROPIC_COMPAT -> {
                val supports = when {
                    devEntry != null -> devEntry.supportsThinking
                    provider == AiProviderKind.ANTHROPIC_COMPAT -> ThinkingCatalogRules.inferAnthropicThinkingSupport(cleanId)
                    else -> ThinkingCatalogRules.inferProtocolThinkingSupport(cleanId)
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
                    ?: ThinkingCatalogRules.pickDefaultLevel(levels)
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
