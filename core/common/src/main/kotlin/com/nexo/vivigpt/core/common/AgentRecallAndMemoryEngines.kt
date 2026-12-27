package com.nexo.vivigpt.core.common

import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.ChatSessionSummary
import com.nexo.vivigpt.core.model.MemoryCategory
import com.nexo.vivigpt.core.model.MemoryEntry
import java.util.Locale

/** Result of ranking past chat sessions/messages for `/recall` or `chat_recall`. */
data class ChatRecallHit(
    val sessionId: String,
    val sessionTitle: String,
    val snippet: String,
    val score: Int,
    val updatedAtMs: Long,
)

/** Pure Kotlin port of ChatRecallTools.kt / ChatHistoryPolicy.kt. */
object ChatRecallEngine {
    fun rankSessions(
        query: String,
        sessions: List<ChatSessionSummary>,
        limit: Int = 6,
    ): List<ChatRecallHit> {
        val tokens = query.lowercase(Locale.ROOT)
            .split(Regex("\\s+"))
            .map { it.trim() }
            .filter { it.length >= 2 }
        if (tokens.isEmpty()) return emptyList()
        return sessions.mapNotNull { session ->
            val titleLower = session.title.lowercase(Locale.ROOT)
            val previewLower = session.preview.lowercase(Locale.ROOT)
            val score = tokens.sumOf { t ->
                var pts = 0
                if (titleLower.contains(t)) pts += 4
                if (previewLower.contains(t)) pts += 2
                pts
            }
            if (score <= 0) null
            else ChatRecallHit(
                sessionId = session.id,
                sessionTitle = session.title,
                snippet = session.preview.take(180),
                score = score,
                updatedAtMs = session.updatedAtMs,
            )
        }
            .sortedWith(compareByDescending<ChatRecallHit> { it.score }.thenByDescending { it.updatedAtMs })
            .take(limit)
    }

    fun rankMessages(
        query: String,
        sessionTitle: String,
        sessionId: String,
        messages: List<ChatMessage>,
        limit: Int = 5,
    ): List<ChatRecallHit> {
        val tokens = query.lowercase(Locale.ROOT).split(Regex("\\s+")).filter { it.length >= 2 }
        if (tokens.isEmpty()) return emptyList()
        return messages.mapNotNull { msg ->
            val lower = msg.text.lowercase(Locale.ROOT)
            val hits = tokens.count { lower.contains(it) }
            if (hits == 0) null
            else {
                val idx = tokens.firstNotNullOfOrNull { t -> lower.indexOf(t).takeIf { it >= 0 } } ?: 0
                val start = (idx - 50).coerceAtLeast(0)
                val end = (idx + 140).coerceAtMost(msg.text.length)
                val snippet = (if (start > 0) "…" else "") +
                    msg.text.substring(start, end).replace('\n', ' ').trim() +
                    (if (end < msg.text.length) "…" else "")
                ChatRecallHit(
                    sessionId = sessionId,
                    sessionTitle = sessionTitle,
                    snippet = snippet,
                    score = hits * 3,
                    updatedAtMs = msg.createdAtMs,
                )
            }
        }.sortedByDescending { it.score }.take(limit)
    }
}

/** Grouping of memories into readable topic clusters (ported from MemoryTopics / MemoryGraph). */
data class MemoryTopicGroup(
    val topic: String,
    val category: MemoryCategory,
    val entries: List<MemoryEntry>,
    val relatedTopics: List<String> = emptyList(),
)

object MemoryTopicsEngine {
    private val STOP_WORDS = setOf(
        "the", "and", "for", "with", "that", "this", "from", "are", "was", "have",
        "của", "cho", "với", "những", "trong", "được", "không", "tôi", "mình", "bạn", "thích", "dùng", "đang", "này",
    )

    fun groupByTopic(memories: List<MemoryEntry>): List<MemoryTopicGroup> {
        if (memories.isEmpty()) return emptyList()
        val active = memories.filter { it.consolidatedInto == null }
        val bySection = active.groupBy { entry ->
            entry.section.trim().takeIf { it.isNotEmpty() } ?: defaultTopicLabel(entry)
        }
        val keywordMap = bySection.mapValues { (_, list) ->
            extractKeywords(list.joinToString(" ") { it.content })
        }
        return bySection.entries.map { (topic, list) ->
            val myWords = keywordMap[topic].orEmpty()
            val related = keywordMap.entries
                .filter { (other, words) -> other != topic && words.intersect(myWords).size >= 2 }
                .map { it.key }
                .take(3)
            val dominantCategory = list.groupingBy { it.category }.eachCount().maxByOrNull { it.value }?.key
                ?: MemoryCategory.FACT
            MemoryTopicGroup(
                topic = topic,
                category = dominantCategory,
                entries = list.sortedWith(compareByDescending<MemoryEntry> { it.isPinned }.thenByDescending { it.createdAtMs }),
                relatedTopics = related,
            )
        }.sortedWith(compareByDescending<MemoryTopicGroup> { it.entries.any { e -> e.isPinned } }.thenByDescending { it.entries.size })
    }

    private fun defaultTopicLabel(entry: MemoryEntry): String = when (entry.category) {
        MemoryCategory.PREFERENCE -> "Preferences"
        MemoryCategory.PROJECT -> "Projects"
        MemoryCategory.STYLE -> "Style & Tone"
        MemoryCategory.FACT -> "Facts & Context"
    }

    private fun extractKeywords(text: String): Set<String> = text
        .lowercase(Locale.ROOT)
        .split(Regex("[^\\p{L}0-9]+"))
        .filter { it.length >= 3 && it !in STOP_WORDS }
        .toSet()
}
