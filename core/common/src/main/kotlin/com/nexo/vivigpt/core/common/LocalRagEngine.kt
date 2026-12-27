package com.nexo.vivigpt.core.common

/**
 * Pure-Kotlin document chunking and lightweight relevance ranking for Local RAG.
 * Used both as an in-memory fallback for Temporary Chats and to slice large
 * uploaded documents before Room FTS4 indexing.
 */
object LocalRagEngine {
    private val TOKEN_REGEX = Regex("[\\p{L}\\p{N}_]{2,}")

    fun chunkDocument(
        text: String,
        chunkSize: Int = 800,
        overlap: Int = 120,
    ): List<String> {
        val clean = text.replace("\r\n", "\n").trim()
        if (clean.isEmpty()) return emptyList()
        if (clean.length <= chunkSize) return listOf(clean)

        val safeChunk = chunkSize.coerceIn(240, 2_000)
        val safeOverlap = overlap.coerceIn(0, safeChunk / 2)
        val chunks = mutableListOf<String>()
        var start = 0
        while (start < clean.length) {
            var end = (start + safeChunk).coerceAtMost(clean.length)
            if (end < clean.length) {
                val boundary = clean.lastIndexOfAny(charArrayOf('\n', '.', ' ', '!', '?'), startIndex = end)
                if (boundary > start + (safeChunk / 2)) {
                    end = boundary + 1
                }
            }
            val piece = clean.substring(start, end).trim()
            if (piece.isNotEmpty()) chunks += piece
            if (end >= clean.length) break
            start = (end - safeOverlap).coerceAtLeast(start + 1)
        }
        return chunks
    }

    fun rankInMemoryChunks(
        query: String,
        chunks: List<Pair<String, String>>,
        limit: Int = 5,
    ): List<Pair<String, String>> {
        if (chunks.isEmpty() || limit <= 0) return emptyList()
        val queryTokens = TOKEN_REGEX.findAll(query.lowercase())
            .map { it.value }
            .distinct()
            .toList()
        if (queryTokens.isEmpty()) return chunks.take(limit)

        return chunks
            .mapNotNull { item ->
                val lower = item.second.lowercase()
                var score = 0.0
                for (tok in queryTokens) {
                    if (tok in lower) {
                        score += 2.0
                        var idx = lower.indexOf(tok)
                        var hits = 0
                        while (idx >= 0 && hits < 5) {
                            score += 0.35
                            hits++
                            idx = lower.indexOf(tok, idx + tok.length)
                        }
                    }
                }
                if (score > 0.0) item to score else null
            }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }

    fun formatRagExcerpts(
        hits: List<Pair<String, String>>,
        maxChars: Int = 3_600,
    ): String {
        if (hits.isEmpty()) return ""
        return buildString {
            for ((label, content) in hits) {
                val entry = "[$label]\n${content.trim()}\n\n"
                if (length + entry.length > maxChars && isNotEmpty()) break
                append(entry)
            }
        }.trim()
    }
}
