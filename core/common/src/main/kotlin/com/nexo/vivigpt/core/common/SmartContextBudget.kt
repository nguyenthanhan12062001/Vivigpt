package com.nexo.vivigpt.core.common

import kotlin.math.ceil

/**
 * Pure-Kotlin quota optimization & smart context budgeting engine.
 * Keeps LLM prompts lean, relevant, and token-efficient with zero extra API calls.
 */
enum class QueryComplexity {
    SIMPLE,
    MODERATE,
    COMPLEX,
}

data class ContextTurn(
    val isUser: Boolean,
    val text: String,
    val isError: Boolean = false,
)

data class BudgetMemoryCandidate(
    val content: String,
    val isPinned: Boolean = false,
)

data class CompactedContextResult(
    val recentTurns: List<ContextTurn>,
    val summary: String,
    val compactedTurnCount: Int,
    val estimatedSavedTokens: Long,
    val estimatedKeptTokens: Long,
)

object SmartContextBudget {
    const val DEFAULT_HISTORY_TOKEN_BUDGET = 2_800L
    const val DEFAULT_MAX_RECENT_TURNS = 10
    const val DEFAULT_SUMMARY_MAX_CHARS = 700

    private val GREETING_OR_SHORT_ACK_REGEX = Regex(
        "^(hi|hello|hey|yo|ok|okay|thanks|thank you|bye|good morning|good night|" +
            "xin chào|chào|chào bạn|cảm ơn|cám ơn|oke|okie|được rồi|tạm biệt|vâng|dạ|ừ|uhm)[!.?\\s]*$",
        RegexOption.IGNORE_CASE,
    )

    private val COMPLEX_KEYWORDS = listOf(
        "architecture", "kiến trúc", "compare", "so sánh", "trade-off", "tradeoff", "ưu nhược",
        "analyze", "analyse", "phân tích", "debug", "refactor", "tối ưu", "optimize",
        "design", "thiết kế", "algorithm", "thuật toán", "roadmap", "lộ trình",
        "benchmark", "deep dive", "comprehensive", "chi tiết", "toàn diện",
        "implement", "viết code", "build", "xây dựng", "migration", "sql", "regex",
        "security", "bảo mật", "performance", "hiệu năng", "research", "nghiên cứu",
    )

    private val MODERATE_KEYWORDS = listOf(
        "explain", "giải thích", "how", "làm sao", "tại sao", "why", "summary", "tóm tắt",
        "list", "liệt kê", "guide", "hướng dẫn", "steps", "các bước", "example", "ví dụ",
        "draft", "soạn", "email", "essay", "bài viết", "plan", "kế hoạch", "idea", "ý tưởng",
    )

    private val CODE_BLOCK_REGEX = Regex("```[\\s\\S]*?```")
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val TOKEN_SPLIT_REGEX = Regex("[^\\p{L}\\p{N}]+")

    /**
     * Estimates token count accounting for Latin, Vietnamese diacritics, and CJK density.
     */
    fun estimateTokens(text: String): Long {
        if (text.isBlank()) return 0L
        var weighted = 0.0
        for (ch in text) {
            weighted += when {
                ch.code in 0x4E00..0x9FFF || ch.code in 0x3040..0x30FF || ch.code in 0xAC00..0xD7AF -> 1.0
                ch.code > 0x007F -> 0.42 // Vietnamese diacritics & extended scripts
                ch.isWhitespace() -> 0.18
                else -> 0.25 // ASCII avg ~4 chars per token
            }
        }
        return ceil(weighted).toLong().coerceAtLeast(1L)
    }

    /**
     * Formats token counts compactly for mobile UI (e.g. "420", "1.4k", "12k").
     */
    fun formatCompactTokens(tokens: Long): String = when {
        tokens < 1_000L -> tokens.toString()
        tokens < 10_000L -> {
            val tenths = (tokens * 10L) / 1_000L
            "${tenths / 10}.${tenths % 10}k"
        }
        else -> "${tokens / 1_000L}k"
    }

    /**
     * Classifies prompt complexity to drive adaptive thinking level & lean system prompts.
     */
    fun classifyComplexity(prompt: String): QueryComplexity {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) return QueryComplexity.SIMPLE
        if (GREETING_OR_SHORT_ACK_REGEX.matches(trimmed)) return QueryComplexity.SIMPLE

        val lower = trimmed.lowercase()
        val hasCodeSnippet = "```" in trimmed || trimmed.lines().count { it.trimStart().startsWith("fun ") || it.trimStart().startsWith("class ") || it.trimStart().startsWith("def ") || it.trimStart().startsWith("const ") } >= 2
        val complexHit = COMPLEX_KEYWORDS.count { it in lower }
        if (hasCodeSnippet || complexHit >= 2 || trimmed.length > 420) {
            return QueryComplexity.COMPLEX
        }
        if (complexHit == 1 || MODERATE_KEYWORDS.any { it in lower } || trimmed.length > 140 || trimmed.count { it == '?' } >= 2) {
            return QueryComplexity.MODERATE
        }
        return QueryComplexity.SIMPLE
    }

    /**
     * Selects pinned memories plus only the non-pinned memories relevant to the current prompt,
     * saving input tokens and preventing irrelevant context pollution.
     */
    fun selectRelevantMemories(
        memories: List<BudgetMemoryCandidate>,
        prompt: String,
        maxCount: Int = 6,
        maxTokens: Long = 220L,
    ): List<String> {
        if (memories.isEmpty()) return emptyList()
        val queryKeywords = extractKeywords(prompt)
        val pinned = memories.filter { it.isPinned }
        val scoredOthers = memories
            .filter { !it.isPinned }
            .mapNotNull { candidate ->
                val memKeywords = extractKeywords(candidate.content)
                val overlap = if (queryKeywords.isEmpty()) 0 else memKeywords.count { it in queryKeywords }
                if (overlap > 0) candidate to overlap else null
            }
            .sortedByDescending { it.second }
            .map { it.first }

        val ordered = (pinned + scoredOthers).distinctBy { it.content.trim().lowercase() }
        val result = mutableListOf<String>()
        var usedTokens = 0L
        for (item in ordered) {
            if (result.size >= maxCount) break
            val cost = estimateTokens(item.content) + 2L
            if (result.isNotEmpty() && usedTokens + cost > maxTokens) continue
            result.add(item.content.trim())
            usedTokens += cost
        }
        return result
    }

    /**
     * Compacts conversation history to stay within a token budget while preserving recent turns
     * verbatim and building a zero-cost extractive rolling summary of dropped older turns.
     */
    fun compactHistory(
        turns: List<ContextTurn>,
        existingSummary: String = "",
        maxRecentTurns: Int = DEFAULT_MAX_RECENT_TURNS,
        tokenBudget: Long = DEFAULT_HISTORY_TOKEN_BUDGET,
        forceCompact: Boolean = false,
    ): CompactedContextResult {
        val valid = turns.filter { !it.isError && it.text.isNotBlank() }
        if (valid.isEmpty()) {
            return CompactedContextResult(
                recentTurns = emptyList(),
                summary = existingSummary.trim(),
                compactedTurnCount = 0,
                estimatedSavedTokens = 0L,
                estimatedKeptTokens = 0L,
            )
        }

        val originalTokens = valid.sumOf { estimateTokens(it.text) }
        val targetRecentLimit = if (forceCompact) minOf(4, maxRecentTurns) else maxRecentTurns
        val targetBudget = if (forceCompact) minOf(1_000L, tokenBudget) else tokenBudget

        val keptReversed = mutableListOf<ContextTurn>()
        var keptTokens = 0L
        var splitIndex = valid.size

        for (i in valid.indices.reversed()) {
            val turn = valid[i]
            val trimmedTurn = if (keptReversed.size >= 4) {
                turn.copy(text = trimHeavyOlderTurn(turn.text, maxChars = 650))
            } else {
                turn
            }
            val cost = estimateTokens(trimmedTurn.text)
            val mustKeepFirst = keptReversed.isEmpty()
            if (!mustKeepFirst && (keptReversed.size >= targetRecentLimit || keptTokens + cost > targetBudget)) {
                break
            }
            keptReversed.add(trimmedTurn)
            keptTokens += cost
            splitIndex = i
        }

        val recent = keptReversed.reversed()
        val dropped = if (splitIndex > 0) valid.subList(0, splitIndex) else emptyList()

        val summary = if (dropped.isEmpty()) {
            existingSummary.trim()
        } else {
            buildExtractiveSummary(dropped, existingSummary)
        }

        val summaryTokens = if (summary.isNotBlank()) estimateTokens(summary) else 0L
        val savedTokens = (originalTokens - keptTokens - summaryTokens).coerceAtLeast(0L)

        return CompactedContextResult(
            recentTurns = recent,
            summary = summary,
            compactedTurnCount = dropped.size,
            estimatedSavedTokens = savedTokens,
            estimatedKeptTokens = keptTokens + summaryTokens,
        )
    }

    private fun trimHeavyOlderTurn(text: String, maxChars: Int): String {
        var cleaned = stripFollowUpsBlock(text).trim()
        cleaned = CODE_BLOCK_REGEX.replace(cleaned) { match ->
            val lines = match.value.lines()
            if (lines.size <= 10) {
                match.value
            } else {
                val lang = lines.first().trim()
                "$lang\n// ... (${lines.size - 2} lines omitted to save context)\n```"
            }
        }
        return if (cleaned.length <= maxChars) cleaned else cleaned.take(maxChars).trimEnd() + "…"
    }

    private fun buildExtractiveSummary(
        dropped: List<ContextTurn>,
        existingSummary: String,
    ): String {
        val bullets = mutableListOf<String>()
        if (existingSummary.isNotBlank()) {
            existingSummary.lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .take(4)
                .forEach { bullets.add(it) }
        }
        val interesting = dropped.takeLast(8)
        for (turn in interesting) {
            val cleaned = stripFollowUpsBlock(turn.text)
                .replace(CODE_BLOCK_REGEX, "[code]")
                .replace(WHITESPACE_REGEX, " ")
                .trim()
            if (cleaned.length < 6) continue
            val roleLabel = if (turn.isUser) "U" else "A"
            val snippet = if (cleaned.length > 95) cleaned.take(92).trimEnd() + "…" else cleaned
            val line = "- $roleLabel: $snippet"
            if (bullets.none { it.equals(line, ignoreCase = true) }) {
                bullets.add(line)
            }
        }
        val joined = bullets.joinToString("\n")
        return if (joined.length <= DEFAULT_SUMMARY_MAX_CHARS) {
            joined
        } else {
            bullets.takeLast(6).joinToString("\n").take(DEFAULT_SUMMARY_MAX_CHARS)
        }
    }

    private fun extractKeywords(text: String): Set<String> = text.lowercase()
        .split(TOKEN_SPLIT_REGEX)
        .filter { it.length >= 3 && it !in STOP_WORDS }
        .toSet()

    private val STOP_WORDS = setOf(
        "the", "and", "for", "that", "this", "with", "from", "have", "what", "when", "where",
        "của", "cho", "với", "trong", "này", "những", "được", "không", "nhưng", "hoặc",
        "một", "các", "cũng", "như", "rất", "đang", "tôi", "bạn", "mình",
    )
}
