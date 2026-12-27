package com.nexo.vivigpt.core.common

import com.nexo.vivigpt.core.model.ThinkingLevelOption
import java.util.Locale

object ThinkingSpecs {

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

    fun clampLevel(modelId: String, requested: ThinkingLevelOption): ThinkingLevelOption {
        val supported = supportedLevelsFor(modelId)
        if (supported.isEmpty()) return ThinkingLevelOption.OFF
        if (requested in supported) return requested
        val ordinal = requested.ordinal
        return supported.minByOrNull { kotlin.math.abs(it.ordinal - ordinal) } ?: ThinkingLevelOption.LOW
    }

    fun openAiReasoningEffort(modelId: String, requested: ThinkingLevelOption): String? {
        val clamped = clampLevel(modelId, requested)
        return when (clamped) {
            ThinkingLevelOption.OFF -> null
            ThinkingLevelOption.MINIMAL -> "low"
            ThinkingLevelOption.LOW -> "low"
            ThinkingLevelOption.MEDIUM -> "medium"
            ThinkingLevelOption.HIGH -> "high"
            ThinkingLevelOption.XHIGH, ThinkingLevelOption.MAX -> "high"
        }
    }

    fun anthropicBudgetTokens(modelId: String, requested: ThinkingLevelOption): Int? {
        val clamped = clampLevel(modelId, requested)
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

    fun geminiThinkingBudget(modelId: String, requested: ThinkingLevelOption): Int {
        val clamped = clampLevel(modelId, requested)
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

    fun geminiApiThinkingLevelString(modelId: String, requested: ThinkingLevelOption): String {
        val clamped = clampLevel(modelId, requested)
        val isHelium = "helium" in modelId.lowercase(Locale.ROOT)
        return when (clamped) {
            ThinkingLevelOption.MINIMAL -> "MINIMAL"
            ThinkingLevelOption.OFF, ThinkingLevelOption.LOW -> "LOW"
            ThinkingLevelOption.MEDIUM -> "MEDIUM"
            ThinkingLevelOption.XHIGH, ThinkingLevelOption.MAX -> if (isHelium) "XHIGH" else "HIGH"
            ThinkingLevelOption.HIGH -> "HIGH"
        }
    }
}
