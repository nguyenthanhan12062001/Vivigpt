package com.nexo.vivigpt.core.common

import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.MessageRole

data class PausedReasonSummary(
    val headline: String,
    val detail: String,
    val hasMore: Boolean,
)

object PausedReasonParser {
    private val HTTP_CODE_REGEX = Regex("""\bHTTP\s+(\d{3})\b""", RegexOption.IGNORE_CASE)
    private val JSON_MESSAGE_REGEX = Regex(""""message"\s*:\s*"([^"]{4,220})"""")

    fun parse(raw: String?): PausedReasonSummary {
        val cleaned = raw.orEmpty().trim()
        if (cleaned.isEmpty()) {
            return PausedReasonSummary(
                headline = "Request paused before completion.",
                detail = "",
                hasMore = false,
            )
        }
        val firstLine = cleaned.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        val httpMatch = HTTP_CODE_REGEX.find(cleaned)
        val jsonMsg = JSON_MESSAGE_REGEX.find(cleaned)?.groupValues?.getOrNull(1)?.trim()

        val headline = when {
            httpMatch != null && !jsonMsg.isNullOrBlank() -> "HTTP ${httpMatch.groupValues[1]} · $jsonMsg"
            !jsonMsg.isNullOrBlank() && cleaned.startsWith("{") -> jsonMsg
            firstLine.startsWith("{") -> "Provider returned an error payload."
            else -> firstLine
        }.take(160)

        val hasMore = cleaned.length > headline.length + 12 || cleaned.contains('\n') || cleaned.contains('{')
        return PausedReasonSummary(
            headline = headline,
            detail = cleaned,
            hasMore = hasMore,
        )
    }
}

object UserQuoteFormatter {
    /**
     * Strips the synthetic leading Markdown `> ...` quote block when the message already
     * carries structured `quotedText`, avoiding duplicate text inside user bubbles.
     */
    fun displayBody(rawText: String, quotedText: String?): String {
        val quote = quotedText?.trim().orEmpty()
        if (quote.isEmpty()) return rawText.trim()
        val expectedPrefix = "> " + quote.replace("\n", "\n> ")
        if (rawText.startsWith(expectedPrefix)) {
            return rawText.removePrefix(expectedPrefix).trimStart('\n', ' ')
        }
        val lines = rawText.lines()
        var idx = 0
        while (idx < lines.size && lines[idx].trimStart().startsWith(">")) {
            idx++
        }
        if (idx > 0) {
            while (idx < lines.size && lines[idx].isBlank()) idx++
            if (idx < lines.size) return lines.subList(idx, lines.size).joinToString("\n").trim()
        }
        return rawText.trim()
    }
}

data class ContextBreakdown(
    val userMessagesTokens: Long,
    val assistantMessagesTokens: Long,
    val mediaAndDocsTokens: Long,
    val systemAndAgentTokens: Long,
    val webGroundingTokens: Long,
    val compactionSummaryTokens: Long,
    val draftTokens: Long,
    val contextWindow: Long,
) {
    val totalUsedTokens: Long
        get() = (
            userMessagesTokens +
                assistantMessagesTokens +
                mediaAndDocsTokens +
                systemAndAgentTokens +
                webGroundingTokens +
                compactionSummaryTokens +
                draftTokens
            ).coerceAtLeast(0L)

    val freeTokens: Long
        get() = (contextWindow - totalUsedTokens).coerceAtLeast(0L)

    val usedRatio: Float
        get() = if (contextWindow <= 0L) 0f else (totalUsedTokens.toFloat() / contextWindow.toFloat()).coerceIn(0f, 1f)
}

object ContextBreakdownCalculator {
    private val SOURCE_MARKER = Regex("""\[Source\s+\d+""")

    fun compute(
        messages: List<ChatMessage>,
        compactionSummary: String,
        draftText: String,
        pendingAttachmentCount: Int,
        systemBaselineChars: Int,
        contextWindow: Int,
    ): ContextBreakdown {
        var userTok = 0L
        var assistantTok = 0L
        var mediaTok = 0L
        var webTok = 0L

        for (msg in messages) {
            val baseTextTok = ContextHygiene.estimateTokenCount(msg.text, 0)
            if (msg.attachments.isNotEmpty()) {
                mediaTok += msg.attachments.size * 258L
            }
            if (SOURCE_MARKER.containsMatchIn(msg.text) || msg.citations.isNotEmpty()) {
                val citationTok = msg.citations.sumOf {
                    ContextHygiene.estimateTokenCount("${it.title} ${it.snippet}", 0)
                }
                webTok += citationTok
            }
            when (msg.role) {
                MessageRole.USER -> userTok += baseTextTok
                MessageRole.ASSISTANT -> assistantTok += baseTextTok
                MessageRole.SYSTEM -> Unit
            }
        }

        val summaryTok = ContextHygiene.estimateTokenCount(compactionSummary, 0)
        val systemTok = ContextHygiene.estimateTokenCount(" ".repeat(systemBaselineChars.coerceAtLeast(600)), 0)
        val draftTok = ContextHygiene.estimateTokenCount(draftText, pendingAttachmentCount)

        return ContextBreakdown(
            userMessagesTokens = userTok,
            assistantMessagesTokens = assistantTok,
            mediaAndDocsTokens = mediaTok,
            systemAndAgentTokens = systemTok,
            webGroundingTokens = webTok,
            compactionSummaryTokens = summaryTok,
            draftTokens = draftTok,
            contextWindow = contextWindow.coerceAtLeast(2_048).toLong(),
        )
    }
}
