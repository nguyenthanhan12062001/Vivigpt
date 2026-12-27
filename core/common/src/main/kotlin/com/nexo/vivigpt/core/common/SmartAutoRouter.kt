package com.nexo.vivigpt.core.common

import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.AppSettingsState
import com.nexo.vivigpt.core.model.CatalogModelInfo
import com.nexo.vivigpt.core.model.DefaultModelCatalog
import com.nexo.vivigpt.core.model.GeminiDiscoveredModel
import com.nexo.vivigpt.core.model.LocalModelDownloadState
import com.nexo.vivigpt.core.model.LocalModelSpec
import com.nexo.vivigpt.core.model.PendingAttachment
import com.nexo.vivigpt.core.model.ThinkingLevelOption

data class SmartRouteDecision(
    val provider: AiProviderKind,
    val modelId: String,
    val displayName: String,
    val suggestedThinking: ThinkingLevelOption,
    val reason: String,
)

/**
 * Pure-Kotlin per-turn smart model router when the user selects `auto`.
 * Evaluates offline state, multimodal image attachments, prompt complexity,
 * and available credentials without hardcoded single-provider lock-in.
 */
object SmartAutoRouter {
    private val COMPLEX_KEYWORDS = listOf(
        "architecture", "kiến trúc", "refactor", "algorithm", "thuật toán",
        "proof", "chứng minh", "benchmark", "so sánh chi tiết", "phân tích sâu",
        "debug", "stacktrace", "sql", "kotlin", "coroutine", "typescript", "python",
        "rust", "system design", "security", "bảo mật", "trade-off", "tối ưu",
    )

    fun resolve(
        prompt: String,
        attachments: List<PendingAttachment>,
        settings: AppSettingsState,
        firebaseBuildEnabled: Boolean,
        isOnline: Boolean,
        kiloCatalog: List<CatalogModelInfo>,
        discoveredGeminiModels: List<GeminiDiscoveredModel>,
        localModels: List<LocalModelSpec>,
    ): SmartRouteDecision {
        val hasImages = attachments.any { it.isImage }
        val lower = prompt.lowercase()
        val isComplex = prompt.length >= 260 ||
            attachments.count { !it.isImage } >= 2 ||
            COMPLEX_KEYWORDS.any { it in lower }

        val readyLocal = localModels.firstOrNull {
            it.state == LocalModelDownloadState.READY && !it.localFilePath.isNullOrBlank()
        }
        val canUseFirebase = firebaseBuildEnabled && settings.firebaseFreeEnabled
        val canUseByok = settings.geminiByokEnabled && settings.geminiByokKey.isNotBlank()
        val canUseKilo = settings.kiloGatewayEnabled
        val openAiEp = settings.customEndpoints.firstOrNull { !it.isAnthropic && it.apiKey.isNotBlank() }
        val anthropicEp = settings.customEndpoints.firstOrNull { it.isAnthropic && it.apiKey.isNotBlank() }

        if (!isOnline && readyLocal != null) {
            return SmartRouteDecision(
                provider = AiProviderKind.LOCAL_GGUF,
                modelId = readyLocal.id,
                displayName = readyLocal.name,
                suggestedThinking = ThinkingLevelOption.OFF,
                reason = "offline-local",
            )
        }

        if (hasImages) {
            when {
                canUseByok -> {
                    val model = pickByokModel(
                        preferReasoning = isComplex,
                        discovered = discoveredGeminiModels,
                        fallbackId = settings.geminiByokModelId,
                    )
                    return SmartRouteDecision(
                        provider = AiProviderKind.GEMINI_BYOK,
                        modelId = model.first,
                        displayName = model.second,
                        suggestedThinking = if (isComplex) ThinkingLevelOption.MEDIUM else ThinkingLevelOption.LOW,
                        reason = "vision-byok",
                    )
                }
                canUseKilo -> {
                    val visionKilo = kiloCatalog.firstOrNull { it.supportsVision }
                    if (visionKilo != null) {
                        return SmartRouteDecision(
                            provider = AiProviderKind.KILO_GATEWAY,
                            modelId = visionKilo.id,
                            displayName = visionKilo.displayName,
                            suggestedThinking = if (visionKilo.supportsThinking && isComplex) ThinkingLevelOption.MEDIUM else ThinkingLevelOption.LOW,
                            reason = "vision-kilo",
                        )
                    }
                }
                canUseFirebase -> {
                    return SmartRouteDecision(
                        provider = AiProviderKind.GEMINI_FREE_FIREBASE,
                        modelId = DefaultModelCatalog.geminiFreePrimary.id,
                        displayName = DefaultModelCatalog.geminiFreePrimary.displayName,
                        suggestedThinking = ThinkingLevelOption.LOW,
                        reason = "vision-firebase",
                    )
                }
            }
        }

        if (isComplex) {
            when {
                canUseByok -> {
                    val model = pickByokModel(
                        preferReasoning = true,
                        discovered = discoveredGeminiModels,
                        fallbackId = settings.geminiByokModelId,
                    )
                    return SmartRouteDecision(
                        provider = AiProviderKind.GEMINI_BYOK,
                        modelId = model.first,
                        displayName = model.second,
                        suggestedThinking = ThinkingLevelOption.HIGH,
                        reason = "complex-byok",
                    )
                }
                anthropicEp != null -> {
                    return SmartRouteDecision(
                        provider = AiProviderKind.ANTHROPIC_COMPAT,
                        modelId = anthropicEp.modelId,
                        displayName = anthropicEp.name,
                        suggestedThinking = ThinkingLevelOption.HIGH,
                        reason = "complex-anthropic",
                    )
                }
                openAiEp != null -> {
                    return SmartRouteDecision(
                        provider = AiProviderKind.OPENAI_COMPAT,
                        modelId = openAiEp.modelId,
                        displayName = openAiEp.name,
                        suggestedThinking = ThinkingLevelOption.HIGH,
                        reason = "complex-openai",
                    )
                }
                canUseFirebase -> {
                    return SmartRouteDecision(
                        provider = AiProviderKind.GEMINI_FREE_FIREBASE,
                        modelId = DefaultModelCatalog.geminiFreePrimary.id,
                        displayName = DefaultModelCatalog.geminiFreePrimary.displayName,
                        suggestedThinking = ThinkingLevelOption.HIGH,
                        reason = "complex-firebase",
                    )
                }
                canUseKilo -> {
                    val thinkingKilo = kiloCatalog.firstOrNull { it.supportsThinking }
                        ?: kiloCatalog.firstOrNull()
                    val modelId = thinkingKilo?.id ?: "kilo-auto/free"
                    return SmartRouteDecision(
                        provider = AiProviderKind.KILO_GATEWAY,
                        modelId = modelId,
                        displayName = thinkingKilo?.displayName ?: "Kilo Auto",
                        suggestedThinking = ThinkingLevelOption.HIGH,
                        reason = "complex-kilo",
                    )
                }
            }
        }

        return when {
            canUseByok -> {
                val model = pickByokModel(
                    preferReasoning = false,
                    discovered = discoveredGeminiModels,
                    fallbackId = settings.geminiByokModelId,
                )
                SmartRouteDecision(
                    provider = AiProviderKind.GEMINI_BYOK,
                    modelId = model.first,
                    displayName = model.second,
                    suggestedThinking = ThinkingLevelOption.LOW,
                    reason = "fast-byok",
                )
            }
            canUseFirebase -> {
                SmartRouteDecision(
                    provider = AiProviderKind.GEMINI_FREE_FIREBASE,
                    modelId = DefaultModelCatalog.geminiFreePrimary.id,
                    displayName = DefaultModelCatalog.geminiFreePrimary.displayName,
                    suggestedThinking = ThinkingLevelOption.LOW,
                    reason = "fast-firebase",
                )
            }
            canUseKilo -> {
                val fastKilo = kiloCatalog.firstOrNull { it.id == "kilo-auto/free" }
                    ?: kiloCatalog.firstOrNull()
                SmartRouteDecision(
                    provider = AiProviderKind.KILO_GATEWAY,
                    modelId = fastKilo?.id ?: "kilo-auto/free",
                    displayName = fastKilo?.displayName ?: "Kilo Auto",
                    suggestedThinking = ThinkingLevelOption.LOW,
                    reason = "fast-kilo",
                )
            }
            openAiEp != null -> SmartRouteDecision(
                provider = AiProviderKind.OPENAI_COMPAT,
                modelId = openAiEp.modelId,
                displayName = openAiEp.name,
                suggestedThinking = ThinkingLevelOption.LOW,
                reason = "fast-openai",
            )
            anthropicEp != null -> SmartRouteDecision(
                provider = AiProviderKind.ANTHROPIC_COMPAT,
                modelId = anthropicEp.modelId,
                displayName = anthropicEp.name,
                suggestedThinking = ThinkingLevelOption.LOW,
                reason = "fast-anthropic",
            )
            readyLocal != null -> SmartRouteDecision(
                provider = AiProviderKind.LOCAL_GGUF,
                modelId = readyLocal.id,
                displayName = readyLocal.name,
                suggestedThinking = ThinkingLevelOption.OFF,
                reason = "fast-local",
            )
            else -> SmartRouteDecision(
                provider = AiProviderKind.KILO_GATEWAY,
                modelId = "kilo-auto/free",
                displayName = "Kilo Auto",
                suggestedThinking = ThinkingLevelOption.LOW,
                reason = "fallback-kilo",
            )
        }
    }

    private fun pickByokModel(
        preferReasoning: Boolean,
        discovered: List<GeminiDiscoveredModel>,
        fallbackId: String,
    ): Pair<String, String> {
        if (preferReasoning) {
            val discoveredPro = discovered.firstOrNull {
                "pro" in it.id.lowercase() || "helium" in it.id.lowercase() || "2.5-pro" in it.id.lowercase()
            }
            if (discoveredPro != null) return discoveredPro.id to discoveredPro.displayName
            val builtinPro = DefaultModelCatalog.geminiByokModels.firstOrNull { "pro" in it.id.lowercase() }
            if (fallbackId.contains("pro", ignoreCase = true) || discovered.isEmpty()) {
                if (builtinPro != null) return builtinPro.id to builtinPro.displayName
            }
        } else {
            val discoveredFlash = discovered.firstOrNull {
                "2.5-flash" in it.id.lowercase() && "lite" !in it.id.lowercase()
            } ?: discovered.firstOrNull { "flash" in it.id.lowercase() }
            if (discoveredFlash != null) return discoveredFlash.id to discoveredFlash.displayName
        }
        val cleanFallback = fallbackId.ifBlank { "gemini-2.5-flash" }
        val knownDisplay = DefaultModelCatalog.geminiByokModels.firstOrNull { it.id == cleanFallback }?.displayName
            ?: discovered.firstOrNull { it.id == cleanFallback }?.displayName
        return cleanFallback to (knownDisplay ?: cleanFallback)
    }
}
