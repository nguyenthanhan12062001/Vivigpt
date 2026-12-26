package com.nexo.vivigpt.core.common

import kotlinx.coroutines.CancellationException

/**
 * Runs [block] while rethrowing [CancellationException] so structured concurrency is preserved.
 */
suspend inline fun <T> runCatchingCancellable(crossinline block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (ce: CancellationException) {
        throw ce
    } catch (t: Throwable) {
        Result.failure(t)
    }

fun formatTokenCount(tokens: Long): String = when {
    tokens >= 1_000_000 -> "%.1fM".format(tokens / 1_000_000.0)
    tokens >= 1_000 -> "%.1fK".format(tokens / 1_000.0)
    else -> tokens.toString()
}

fun formatDurationShort(millis: Long): String = when {
    millis < 1_000L -> "<1s"
    millis < 60_000L -> "%.1fs".format(millis / 1000.0)
    else -> {
        val totalSec = millis / 1000L
        val min = totalSec / 60L
        val sec = totalSec % 60L
        "${min}m ${sec}s"
    }
}
