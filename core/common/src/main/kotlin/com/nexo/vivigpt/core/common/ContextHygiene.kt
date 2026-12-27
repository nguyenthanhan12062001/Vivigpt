package com.nexo.vivigpt.core.common

import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.MessageRole
import kotlin.math.ceil

data class ContextHygieneResult(
    val messages: List<ChatMessage>,
    val estimatedTokens: Long,
    val compactedOldBlocks: Int,
)

object ContextHygiene {
    private val attachedDocRegex = Regex(
        """<attached_document\s+name="([^"]*)">[\s\S]*?</attached_document>""",
        setOf(RegexOption.IGNORE_CASE),
    )
    private val sourceReadRegex = Regex(
        """\[Source\s+\d+[^\]]*full read\]:[\s\S]{300,}?(?=\n\[Source|\z)""",
        setOf(RegexOption.IGNORE_CASE),
    )

    fun apply(
        history: List<ChatMessage>,
        maxImages: Int = 2,
        recentKeepTurns: Int = 4,
    ): ContextHygieneResult {
        val normalized = CompatHistory.normalize(history)
        if (normalized.isEmpty()) {
            return ContextHygieneResult(emptyList(), 0L, 0)
        }
        val cutoffIndex = (normalized.size - recentKeepTurns).coerceAtLeast(0)
        var compactedBlocks = 0
        var remainingImages = maxImages.coerceAtLeast(0)

        val resultReversed = mutableListOf<ChatMessage>()
        for (idx in normalized.lastIndex downTo 0) {
            var msg = normalized[idx]
            if (idx < cutoffIndex) {
                var nextText = msg.text
                if (attachedDocRegex.containsMatchIn(nextText)) {
                    nextText = attachedDocRegex.replace(nextText) { m ->
                        compactedBlocks++
                        val docName = m.groupValues[1].ifBlank { "document" }
                        "[Attached document compacted: $docName]"
                    }
                }
                if (sourceReadRegex.containsMatchIn(nextText)) {
                    nextText = sourceReadRegex.replace(nextText) {
                        compactedBlocks++
                        "[Web page full read compacted from earlier turn]"
                    }
                }
                if (nextText.length > 2_400) {
                    compactedBlocks++
                    nextText = nextText.take(1_600) + "\n…[older turn trimmed for context]"
                }
                msg = msg.copy(text = nextText)
            }
            if (msg.attachments.isNotEmpty()) {
                val keptAttachments = if (remainingImages > 0) {
                    remainingImages = (remainingImages - msg.attachments.size).coerceAtLeast(0)
                    msg.attachments
                } else {
                    emptyList()
                }
                msg = msg.copy(attachments = keptAttachments)
            }
            resultReversed += msg
        }

        val ordered = resultReversed.reversed()
        val totalTokens = ordered.sumOf { estimateTokenCount(it.text, it.attachments.size) }
        return ContextHygieneResult(
            messages = ordered,
            estimatedTokens = totalTokens,
            compactedOldBlocks = compactedBlocks,
        )
    }

    fun estimateTokenCount(text: String, attachmentCount: Int = 0): Long {
        val textTok = if (text.isEmpty()) 0L else ceil(text.length / 3.5).toLong().coerceAtLeast(1L)
        return textTok + attachmentCount * 258L
    }

    fun estimateContextFillRatio(
        history: List<ChatMessage>,
        draftText: String,
        compactionSummary: String,
        contextLength: Int,
        pendingAttachmentCount: Int = 0,
    ): Float {
        val safeCap = contextLength.coerceAtLeast(2_048).toFloat()
        val historyTok = history.sumOf { estimateTokenCount(it.text, it.attachments.size) }
        val draftTok = estimateTokenCount(draftText, pendingAttachmentCount)
        val summaryTok = estimateTokenCount(compactionSummary, 0)
        return ((historyTok + draftTok + summaryTok).toFloat() / safeCap).coerceIn(0f, 1f)
    }
}

object HistoryCompactor {
    fun partitionForChunkedCompaction(
        messages: List<ChatMessage>,
        keepRecent: Int = 6,
        maxChunkChars: Int = 9_000,
    ): List<List<ChatMessage>> {
        val clean = CompatHistory.normalize(messages)
        if (clean.size <= keepRecent) return emptyList()
        val older = clean.dropLast(keepRecent)
        val batches = mutableListOf<List<ChatMessage>>()
        var current = mutableListOf<ChatMessage>()
        var currentChars = 0
        for (msg in older) {
            val len = msg.text.length + 32
            if (current.isNotEmpty() && currentChars + len > maxChunkChars) {
                batches += current
                current = mutableListOf()
                currentChars = 0
            }
            current += msg
            currentChars += len
        }
        if (current.isNotEmpty()) batches += current
        return batches
    }

    fun buildHeuristicCompactionSummary(
        existingSummary: String,
        batch: List<ChatMessage>,
    ): String = buildString {
        if (existingSummary.isNotBlank()) {
            append(existingSummary.trim().take(2_500))
            append("\n\n")
        }
        for (msg in batch) {
            val roleLabel = when (msg.role) {
                MessageRole.USER -> "User"
                MessageRole.ASSISTANT -> "Assistant"
                MessageRole.SYSTEM -> "System"
            }
            val snippet = msg.text.replace('\n', ' ').trim().take(220)
            if (snippet.isNotBlank()) {
                append("- ").append(roleLabel).append(": ").append(snippet).append('\n')
            }
        }
    }.trim()
}
