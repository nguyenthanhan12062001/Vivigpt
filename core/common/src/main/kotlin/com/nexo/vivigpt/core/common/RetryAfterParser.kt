package com.nexo.vivigpt.core.common

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil

data class HarnessLimitClassification(
    val isQuotaExhausted: Boolean,
    val retryAfterSeconds: Int?,
    val reason: String,
)

object RetryAfterParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parseRetryAfterSeconds(
        headerValue: String?,
        responseBody: String? = null,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): Int? {
        val headerSeconds = parseHeaderValue(headerValue, nowEpochMs)
        if (headerSeconds != null) return headerSeconds
        if (!responseBody.isNullOrBlank()) {
            val fromJson = extractFromJsonBody(responseBody)
            if (fromJson != null) return fromJson
            val regexMatch = Regex("""retry[_\s-]?after(?:\s+in)?[:\s=]+(\d+(?:\.\d+)?)\s*(s|sec|seconds)?""", RegexOption.IGNORE_CASE)
                .find(responseBody)
            val parsed = regexMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            if (parsed != null && parsed > 0.0) {
                return ceil(parsed).toInt().coerceIn(1, 3600)
            }
        }
        return null
    }

    private fun parseHeaderValue(headerValue: String?, nowEpochMs: Long): Int? {
        val trimmed = headerValue?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        trimmed.toLongOrNull()?.let { rawSec ->
            return rawSec.coerceIn(1L, 3600L).toInt()
        }
        trimmed.toDoubleOrNull()?.let { rawDouble ->
            return ceil(rawDouble).toInt().coerceIn(1, 3600)
        }
        return runCatching {
            val parsed = ZonedDateTime.parse(trimmed, DateTimeFormatter.RFC_1123_DATE_TIME)
            val diffSec = ((parsed.toInstant().toEpochMilli() - nowEpochMs) / 1000L)
            diffSec.coerceIn(1L, 3600L).toInt()
        }.getOrNull()
    }

    private fun extractFromJsonBody(body: String): Int? {
        val root = runCatching { json.parseToJsonElement(body) }.getOrNull() ?: return null
        return findRetryField(root)
    }

    private fun findRetryField(element: JsonElement): Int? {
        return when (element) {
            is JsonObject -> {
                val directKeys = listOf(
                    "retry_after_seconds",
                    "retryAfterSeconds",
                    "retry_after",
                    "retryAfter",
                    "retryDelaySeconds",
                )
                for (key in directKeys) {
                    val value = (element[key] as? JsonPrimitive)
                    val asLong = value?.longOrNull
                    if (asLong != null && asLong > 0L) {
                        return asLong.coerceIn(1L, 3600L).toInt()
                    }
                    val asDouble = value?.doubleOrNull
                    if (asDouble != null && asDouble > 0.0) {
                        return ceil(asDouble).toInt().coerceIn(1, 3600)
                    }
                }
                for (child in element.values) {
                    val found = findRetryField(child)
                    if (found != null) return found
                }
                null
            }
            is JsonArray -> {
                for (child in element) {
                    val found = findRetryField(child)
                    if (found != null) return found
                }
                null
            }
            else -> null
        }
    }

    fun classifyHarnessError(
        httpStatus: Int,
        responseBody: String,
        retryAfterHeader: String? = null,
    ): HarnessLimitClassification? {
        val lower = responseBody.lowercase(Locale.ROOT)
        val retrySec = parseRetryAfterSeconds(retryAfterHeader, responseBody)
        val isPromoExhausted = "promotion_model_limit_reached" in lower ||
            "free tier limit" in lower ||
            "daily limit" in lower ||
            "insufficient_quota" in lower ||
            "quota exceeded" in lower ||
            "billing" in lower && "limit" in lower ||
            httpStatus == 402
        val isRateLimit = httpStatus == 429 ||
            "rate_limit" in lower ||
            "rate limit" in lower ||
            "too many requests" in lower
        if (!isPromoExhausted && !isRateLimit) return null
        return HarnessLimitClassification(
            isQuotaExhausted = isPromoExhausted,
            retryAfterSeconds = retrySec,
            reason = if (isPromoExhausted) "Free quota exhausted" else "Temporary rate limit",
        )
    }

    fun clampDelayMs(requestedSeconds: Int?, fallbackAttemptMs: Long): Long {
        if (requestedSeconds == null) return fallbackAttemptMs
        return (requestedSeconds * 1000L).coerceIn(1_000L, 30_000L)
    }
}
