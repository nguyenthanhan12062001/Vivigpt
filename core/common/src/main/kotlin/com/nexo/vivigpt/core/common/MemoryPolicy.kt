package com.nexo.vivigpt.core.common

import com.nexo.vivigpt.core.model.MemoryCategory
import com.nexo.vivigpt.core.model.MemoryEntry
import java.text.Normalizer
import java.util.Locale
import java.util.UUID

object MemoryPolicy {

    fun normalizeNfkc(raw: String): String {
        val normalized = Normalizer.normalize(raw, Normalizer.Form.NFKC)
        return normalized
            .lowercase(Locale.ROOT)
            .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun tokenSet(raw: String): Set<String> =
        normalizeNfkc(raw)
            .split(' ')
            .filter { it.length >= 2 }
            .toSet()

    fun tokenSimilarity(a: String, b: String): Double {
        val normA = normalizeNfkc(a)
        val normB = normalizeNfkc(b)
        if (normA.isEmpty() || normB.isEmpty()) return 0.0
        if (normA == normB) return 1.0
        if (normA.contains(normB) || normB.contains(normA)) {
            val ratio = minOf(normA.length, normB.length).toDouble() / maxOf(normA.length, normB.length).toDouble()
            if (ratio >= 0.72) return 0.90
        }
        val setA = tokenSet(a)
        val setB = tokenSet(b)
        if (setA.isEmpty() || setB.isEmpty()) return 0.0
        val intersection = setA.intersect(setB).size.toDouble()
        val union = (setA.size + setB.size - intersection)
        return if (union <= 0.0) 0.0 else intersection / union
    }

    fun findDuplicate(
        candidate: String,
        existing: List<MemoryEntry>,
        threshold: Double = 0.78,
    ): MemoryEntry? {
        return existing
            .filter { it.consolidatedInto == null && !it.isSummary }
            .firstOrNull { entry -> tokenSimilarity(candidate, entry.content) >= threshold }
    }

    fun sectionLabel(category: MemoryCategory): String = when (category) {
        MemoryCategory.PREFERENCE -> "Preferences"
        MemoryCategory.STYLE -> "Style & Tone"
        MemoryCategory.PROJECT -> "Projects"
        MemoryCategory.FACT -> "Facts & Context"
    }

    data class ConsolidationOutcome(
        val updatedOriginals: List<MemoryEntry>,
        val createdSummaries: List<MemoryEntry>,
    )

    fun consolidateBySection(
        entries: List<MemoryEntry>,
        nowMs: Long = System.currentTimeMillis(),
        minGroupSize: Int = 3,
    ): ConsolidationOutcome {
        val eligible = entries.filter { !it.isPinned && !it.isSummary && it.consolidatedInto == null }
        val updated = mutableListOf<MemoryEntry>()
        val summaries = mutableListOf<MemoryEntry>()

        eligible.groupBy { it.category }.forEach { (category, group) ->
            if (group.size >= minGroupSize) {
                val summaryId = "summary_${category.name.lowercase(Locale.ROOT)}_${UUID.randomUUID().toString().take(8)}"
                val digestLines = group
                    .sortedByDescending { it.useCount * 10_000L + it.createdAtMs }
                    .take(8)
                    .map { "• " + it.content.trim().trimEnd('.') }
                val summaryText = "${sectionLabel(category)} Digest (${group.size} items):\n" +
                    digestLines.joinToString("\n")
                summaries += MemoryEntry(
                    id = summaryId,
                    content = summaryText,
                    category = category,
                    isPinned = false,
                    createdAtMs = nowMs,
                    useCount = group.sumOf { it.useCount },
                    lastUsedAtMs = nowMs,
                    consolidatedInto = null,
                    isSummary = true,
                    section = sectionLabel(category),
                )
                group.forEach { item ->
                    updated += item.copy(consolidatedInto = summaryId)
                }
            }
        }
        return ConsolidationOutcome(updatedOriginals = updated, createdSummaries = summaries)
    }
}
