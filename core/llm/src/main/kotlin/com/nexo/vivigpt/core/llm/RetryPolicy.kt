package com.nexo.vivigpt.core.llm

import com.nexo.vivigpt.core.common.RetryAfterParser
import java.io.IOException
import javax.net.ssl.SSLException
import kotlin.random.Random

/**
 * Classifies transient HTTP / network failures vs permanent configuration or
 * TLS errors, and computes bounded jittered backoff delays honoring RFC-1123 and JSON Retry-After.
 */
internal object LlmRetryPolicy {
    const val MAX_STANDARD_RETRIES = 2
    const val MAX_FREE_GATEWAY_RETRIES = 3

    private val TRANSIENT_PATTERN = Regex(
        "overloaded|rate.?limit|too many requests|timeout|timed out|temporarily|try again|" +
            "connection reset|connection refused|ECONNRESET|socket closed",
        RegexOption.IGNORE_CASE,
    )

    fun isRetryableStatus(code: Int): Boolean = code == 408 || code == 429 || code in 500..599

    fun isRetryableFailure(cause: Throwable?, message: String?, statusCode: Int? = null): Boolean {
        if (statusCode != null) return isRetryableStatus(statusCode)
        var cursor = cause
        while (cursor != null) {
            if (cursor is SSLException) return false
            if (cursor is IOException) return true
            cursor = cursor.cause
        }
        return !message.isNullOrBlank() && TRANSIENT_PATTERN.containsMatchIn(message)
    }

    fun backoffDelayMs(attempt: Int, retryAfterHeaderSec: Long? = null, freeGateway: Boolean = false): Long {
        val base = if (freeGateway) {
            when (attempt) {
                1 -> 1_800L
                2 -> 3_800L
                else -> 6_500L
            }
        } else {
            val shift = (attempt - 1).coerceIn(0, 3)
            1_000L shl shift
        }
        val jitter = (base * 0.25 * (Random.nextDouble() * 2.0 - 1.0)).toLong()
        val planned = (base + jitter).coerceAtLeast(400L)
        return maxOf(
            planned,
            RetryAfterParser.clampDelayMs(retryAfterHeaderSec?.toInt(), 0L),
        )
    }
}
