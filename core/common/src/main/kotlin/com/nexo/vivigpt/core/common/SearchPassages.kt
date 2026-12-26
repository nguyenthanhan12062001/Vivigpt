package com.nexo.vivigpt.core.common

import kotlin.math.ln

/**
 * Lightweight BM25 passage ranker for web and memory context selection (pure Kotlin).
 */
object SearchPassages {
    fun topPassages(query: String, paragraphs: List<String>, limit: Int = 4): List<String> {
        val terms = tokenize(query)
        if (terms.isEmpty() || paragraphs.isEmpty()) return paragraphs.take(limit)
        val docs = paragraphs.map { tokenize(it) }
        val avgLen = docs.map { it.size }.average().coerceAtLeast(1.0)
        val df = mutableMapOf<String, Int>()
        docs.forEach { tokens ->
            tokens.toSet().forEach { t -> df[t] = (df[t] ?: 0) + 1 }
        }
        val n = docs.size.toDouble()
        val k1 = 1.5
        val b = 0.75

        return paragraphs.mapIndexed { idx, text ->
            val tokens = docs[idx]
            val freqs = tokens.groupingBy { it }.eachCount()
            val score = terms.sumOf { term ->
                val tf = (freqs[term] ?: 0).toDouble()
                if (tf == 0.0) 0.0
                else {
                    val docFreq = (df[term] ?: 0).toDouble()
                    val idf = ln((n - docFreq + 0.5) / (docFreq + 0.5) + 1.0)
                    val norm = tf + k1 * (1.0 - b + b * (tokens.size / avgLen))
                    idf * (tf * (k1 + 1.0)) / norm
                }
            }
            text to score
        }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }

    private fun tokenize(text: String): List<String> =
        text.lowercase()
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length > 1 }
}
