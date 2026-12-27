package com.nexo.vivigpt.core.common

import com.nexo.vivigpt.core.model.MemoryCategory

data class MemoryCandidate(
    val content: String,
    val category: MemoryCategory,
)

/**
 * Lightweight bilingual (Vietnamese & English) rule-based memory detector so
 * durable user preferences and explicit "remember that..." facts are saved
 * locally without consuming an extra LLM request.
 */
object MemoryAutoExtractor {
    private val patterns: List<Pair<Regex, MemoryCategory>> = listOf(
        // Explicit remember directives
        Regex("""^(?:hãy\s+)?nhớ(?:\s+rằng|\s+giúp|\s+là)?\s+(.{6,200})$""", RegexOption.IGNORE_CASE) to MemoryCategory.FACT,
        Regex("""^(?:please\s+)?remember(?:\s+that)?\s+(.{6,200})$""", RegexOption.IGNORE_CASE) to MemoryCategory.FACT,
        // Preferences & style
        Regex("""^(?:tôi|mình|em)\s+(?:luôn\s+)?thích\s+(.{6,160})$""", RegexOption.IGNORE_CASE) to MemoryCategory.PREFERENCE,
        Regex("""^(?:i\s+(?:always\s+)?prefer|i\s+like)\s+(.{6,160})$""", RegexOption.IGNORE_CASE) to MemoryCategory.PREFERENCE,
        Regex("""^(?:luôn\s+)?trả lời(?:\s+bằng|\s+theo)?\s+(.{4,140})$""", RegexOption.IGNORE_CASE) to MemoryCategory.STYLE,
        Regex("""^(?:always\s+)?(?:reply|respond|answer)\s+(?:in|with|using)\s+(.{4,140})$""", RegexOption.IGNORE_CASE) to MemoryCategory.STYLE,
        // Project context
        Regex("""^(?:dự án\s+(?:của\s+tôi|mình)|tôi\s+đang\s+làm)\s+(.{6,180})$""", RegexOption.IGNORE_CASE) to MemoryCategory.PROJECT,
        Regex("""^(?:i(?:'m|\s+am)\s+working\s+on|my\s+project\s+is)\s+(.{6,180})$""", RegexOption.IGNORE_CASE) to MemoryCategory.PROJECT,
    )

    fun extract(userPrompt: String): MemoryCandidate? {
        val trimmed = userPrompt.trim().lineSequence().firstOrNull()?.trim().orEmpty()
        if (trimmed.length < 10 || trimmed.length > 260) return null
        if (trimmed.startsWith("/") || trimmed.endsWith("?")) return null
        for ((regex, category) in patterns) {
            val match = regex.find(trimmed) ?: continue
            val captured = match.groupValues.getOrNull(1)?.trim()?.trimEnd('.', '!') ?: continue
            if (captured.length >= 6) {
                return MemoryCandidate(
                    content = trimmed.trimEnd('.', '!') + ".",
                    category = category,
                )
            }
        }
        return null
    }
}
