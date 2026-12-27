package com.nexo.vivigpt.core.common

import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.CatalogModelInfo
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale

data class ModelRatePerMillion(
    val inputUsd: Double,
    val outputUsd: Double,
    val cachedInputUsd: Double,
    val cacheWriteUsd: Double = 0.0,
)

/**
 * Reference USD pricing per 1M tokens for estimating BYOK/custom endpoint spend.
 * Supports cache-write pricing, dynamic catalog overrides, and DeepSeek UTC off-peak 50% discount
 * (16:30–00:30 UTC). Free Firebase/Kilo routing and local GGUF inference return 0.0.
 */
object ModelPricing {

    fun isDeepSeekOffPeakUtc(epochMs: Long = System.currentTimeMillis()): Boolean {
        val zdt = Instant.ofEpochMilli(epochMs).atZone(ZoneOffset.UTC)
        val minuteOfDay = zdt.hour * 60 + zdt.minute
        // DeepSeek off-peak window: 16:30 UTC (990) to 00:30 UTC (30)
        return minuteOfDay >= 990 || minuteOfDay < 30
    }

    fun rateFor(
        modelId: String,
        provider: AiProviderKind,
        dynamicOverrides: Map<String, CatalogModelInfo> = emptyMap(),
        epochMs: Long = System.currentTimeMillis(),
    ): ModelRatePerMillion? {
        if (provider == AiProviderKind.GEMINI_FREE_FIREBASE ||
            provider == AiProviderKind.KILO_GATEWAY ||
            provider == AiProviderKind.LOCAL_GGUF
        ) {
            return ModelRatePerMillion(0.0, 0.0, 0.0, 0.0)
        }
        val cleanId = modelId.trim()
        val dynamic = dynamicOverrides[cleanId]
            ?: dynamicOverrides[cleanId.substringAfterLast('/')]
        if (dynamic != null && dynamic.inputUsdPerM != null && dynamic.outputUsdPerM != null) {
            return ModelRatePerMillion(
                inputUsd = dynamic.inputUsdPerM!!,
                outputUsd = dynamic.outputUsdPerM!!,
                cachedInputUsd = dynamic.cachedInputUsdPerM ?: (dynamic.inputUsdPerM!! * 0.25),
                cacheWriteUsd = dynamic.cacheWriteUsdPerM ?: (dynamic.inputUsdPerM!! * 1.25),
            )
        }

        val lower = cleanId.lowercase(Locale.ROOT)
        val base = when {
            "flash-lite" in lower -> ModelRatePerMillion(0.10, 0.40, 0.025, 0.0)
            "gemini-4" in lower || "helium" in lower || "hydrogen" in lower ->
                ModelRatePerMillion(0.30, 2.50, 0.075, 0.0)
            "gemini" in lower && "pro" in lower -> ModelRatePerMillion(1.25, 10.00, 0.31, 0.0)
            "gemini" in lower -> ModelRatePerMillion(0.30, 2.50, 0.075, 0.0)
            "claude" in lower && "opus" in lower -> ModelRatePerMillion(15.0, 75.0, 1.50, 18.75)
            "claude" in lower && "haiku" in lower -> ModelRatePerMillion(0.80, 4.0, 0.08, 1.00)
            "claude" in lower -> ModelRatePerMillion(3.0, 15.0, 0.30, 3.75)
            "gpt-5" in lower -> ModelRatePerMillion(1.25, 10.0, 0.125, 0.0)
            "gpt-4o-mini" in lower || "gpt-4.1-mini" in lower -> ModelRatePerMillion(0.15, 0.60, 0.075, 0.0)
            "gpt-4o" in lower || "gpt-4.1" in lower -> ModelRatePerMillion(2.50, 10.0, 1.25, 0.0)
            "o3-mini" in lower || "o4-mini" in lower -> ModelRatePerMillion(1.10, 4.40, 0.55, 0.0)
            "deepseek-reasoner" in lower || "deepseek-r1" in lower -> ModelRatePerMillion(0.55, 2.19, 0.14, 0.0)
            "deepseek" in lower -> ModelRatePerMillion(0.27, 1.10, 0.07, 0.0)
            "qwen" in lower -> ModelRatePerMillion(0.20, 0.60, 0.05, 0.0)
            "llama" in lower -> ModelRatePerMillion(0.20, 0.60, 0.05, 0.0)
            "free" in lower || "pollinations" in lower || "openai-fast" == lower ->
                ModelRatePerMillion(0.0, 0.0, 0.0, 0.0)
            else -> null
        } ?: return null

        return if ("deepseek" in lower && isDeepSeekOffPeakUtc(epochMs)) {
            val factor = if ("reasoner" in lower || "r1" in lower) 0.25 else 0.50
            ModelRatePerMillion(
                inputUsd = base.inputUsd * factor,
                outputUsd = base.outputUsd * factor,
                cachedInputUsd = base.cachedInputUsd * factor,
                cacheWriteUsd = base.cacheWriteUsd * factor,
            )
        } else {
            base
        }
    }

    fun estimateTurnCostUsd(
        modelId: String,
        provider: AiProviderKind,
        inputTokens: Long,
        outputTokens: Long,
        cachedTokens: Long = 0L,
        cacheWriteTokens: Long = 0L,
        epochMs: Long = System.currentTimeMillis(),
        dynamicOverrides: Map<String, CatalogModelInfo> = emptyMap(),
    ): Double? {
        val rate = rateFor(modelId, provider, dynamicOverrides, epochMs) ?: return null
        val safeInput = inputTokens.coerceAtLeast(0L)
        val safeCached = cachedTokens.coerceIn(0L, safeInput)
        val safeCacheWrite = cacheWriteTokens.coerceIn(0L, safeInput)
        val uncachedInput = (safeInput - safeCached - safeCacheWrite).coerceAtLeast(0L)
        val safeOutput = outputTokens.coerceAtLeast(0L)
        return (uncachedInput * rate.inputUsd +
            safeCached * rate.cachedInputUsd +
            safeCacheWrite * rate.cacheWriteUsd +
            safeOutput * rate.outputUsd) / 1_000_000.0
    }

    fun cacheHitPercentage(inputTokens: Long, cachedTokens: Long): Int {
        if (inputTokens <= 0L || cachedTokens <= 0L) return 0
        return ((cachedTokens.toDouble() / inputTokens.toDouble()) * 100.0)
            .toInt()
            .coerceIn(0, 100)
    }

    fun formatUsd(amount: Double): String = when {
        amount <= 0.0 -> "$0.00"
        amount < 0.001 -> String.format(Locale.US, "$%.5f", amount)
        amount < 0.1 -> String.format(Locale.US, "$%.4f", amount)
        else -> String.format(Locale.US, "$%.2f", amount)
    }
}
