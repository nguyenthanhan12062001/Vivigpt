package com.nexo.vivigpt.feature.chat.impl

import com.nexo.vivigpt.core.common.HistoryCompactor
import com.nexo.vivigpt.core.common.ModelPricing
import com.nexo.vivigpt.core.data.MemoryRepository
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.MessageRole
import com.nexo.vivigpt.core.model.SearchDepth
import com.nexo.vivigpt.core.model.WebCitation

internal object ChatCommandHelper {
    private val FOLLOW_UP_SEARCH_PHRASES = listOf(
        "duyệt web", "tìm web", "tra web", "tìm trên web", "search web",
        "browse web", "check online", "google đi", "lên mạng tìm", "tra cứu đi", "tìm kiếm đi",
    )
    private val AUTO_WEB_KEYWORDS = listOf(
        "duyệt web", "tìm kiếm", "tra cứu", "google", "search", "browse",
        "mới nhất", "hiện nay", "hiện tại", "hôm nay", "gần đây", "tin tức",
        "cập nhật", "thời tiết", "tỷ giá", "giá vàng", "chứng khoán",
        "latest", "current", "currently", "today", "recent", "news", "weather",
        "price", "2025", "2026", "2027",
    )

    fun isFollowUpSearchCommand(prompt: String): Boolean {
        val lower = prompt.trim().lowercase()
        if (lower.length > 48) return false
        return FOLLOW_UP_SEARCH_PHRASES.any { lower.contains(it) }
    }

    fun shouldAutoSearchWeb(prompt: String): Boolean {
        val lower = prompt.trim().lowercase()
        if (lower.contains("http://") || lower.contains("https://")) return true
        return AUTO_WEB_KEYWORDS.any { lower.contains(it) }
    }

    fun resolveWebSearchQuery(
        prompt: String,
        history: List<ChatMessage>,
        isFollowUp: Boolean,
    ): String {
        if (isFollowUp) {
            val previousUserTopic = history.lastOrNull {
                it.role == MessageRole.USER && it.text.isNotBlank() && !isFollowUpSearchCommand(it.text)
            }?.text
            if (!previousUserTopic.isNullOrBlank()) return previousUserTopic
        }
        return prompt
    }

    fun buildEnvDiagnosticReport(state: ChatUiState, hasWebBridge: Boolean): String = buildString {
        appendLine("## Environment Summary (/env)")
        appendLine("- **Active Provider**: ${state.settings.activeProvider.name}")
        appendLine("- **Active Model**: `${state.activeModelLabel}` (`${state.settings.activeModelId}`)")
        appendLine("- **Context Window**: ${state.activeContextWindow / 1000}K tokens (${(state.estimatedContextFill * 100).toInt()}% used)")
        appendLine("- **Kilo Free Catalog**: ${state.kiloCatalogModels.size} tool-capable free models cached")
        appendLine("- **Models.dev Metadata**: ${state.modelsDevMap.size} entries cached")
        appendLine("- **Search Engine**: `${state.settings.searchProvider}` · Depth: `${state.settings.searchDepth.name}` (${if (hasWebBridge) "ready" else "unavailable"})")
        appendLine("- **Steering Mode**: `${state.settings.steeringMode.name}` · Auto-Compact: ${if (state.settings.autoCompactTokens > 0) "${state.settings.autoCompactTokens} tok" else "Default (24K chars)"}")
        state.activeAgent?.let {
            appendLine("- **Active Agent**: ${it.name}")
        }
    }

    fun buildDoctorReport(state: ChatUiState, hasWebBridge: Boolean): String {
        val checks = buildList {
            val activeReady = when (state.settings.activeProvider) {
                AiProviderKind.GEMINI_FREE_FIREBASE -> state.firebaseBuildEnabled && state.settings.firebaseFreeEnabled
                AiProviderKind.GEMINI_BYOK -> state.settings.geminiByokKey.isNotBlank()
                AiProviderKind.KILO_GATEWAY -> state.settings.kiloGatewayEnabled
                AiProviderKind.OPENAI_COMPAT, AiProviderKind.ANTHROPIC_COMPAT -> state.settings.customEndpoints.isNotEmpty()
                AiProviderKind.LOCAL_GGUF -> state.localModels.any { it.localFilePath != null }
            }
            add("Active Pathway (`${state.activeModelLabel}`)" to if (activeReady) "PASS" else "WARN — key/toggle missing")
            add("Kilo Free Gateway" to if (state.settings.kiloGatewayEnabled) "PASS (${state.kiloCatalogModels.size} free models)" else "DISABLED")
            add("Web Grounding" to if (hasWebBridge) "PASS (${state.settings.searchProvider})" else "WARN — offline bridge")
            add("Universal Memory" to if (state.settings.memoryEnabled) "ACTIVE" else "PAUSED")
            add("DeepSeek UTC Off-Peak" to if (ModelPricing.isDeepSeekOffPeakUtc()) "ACTIVE (50%–75% off)" else "Standard window")
            val contextPct = (state.estimatedContextFill * 100).toInt()
            add("Context Health" to if (contextPct < 80) "HEALTHY ($contextPct%)" else "HIGH ($contextPct% — run /compact)")
        }
        return buildString {
            appendLine("## Health Diagnostics (/doctor)")
            checks.forEach { (name, status) ->
                appendLine("- **$name**: $status")
            }
        }
    }

    fun buildSystemInstruction(
        state: ChatUiState,
        memoryRepository: MemoryRepository,
        citations: List<WebCitation> = emptyList(),
        deepReadExcerpts: String = "",
    ): String {
        val preset = PersonalizationPresets.all.firstOrNull { it.id == state.settings.personalizationId }
            ?: PersonalizationPresets.all.first()
        val depthRule = when (state.settings.searchDepth) {
            SearchDepth.OFF -> "Search is off; rely on your knowledge and clearly note when facts may be outdated."
            SearchDepth.INSTANT -> "Give a crisp, fast answer highlighting the key facts."
            SearchDepth.AUTO -> "Match answer depth to the question: brief for quick asks, structured for complex topics."
            SearchDepth.DEEP -> "Provide a thorough, multi-angle analysis with trade-offs and comparison tables when useful."
            SearchDepth.DEEP_RESEARCH -> "Deliver a comprehensive research breakdown with sections, key figures, and clear conclusions."
            SearchDepth.MAX_RESEARCH -> "Provide maximum depth with structured headings, pros/cons, risks, and actionable recommendations."
        }
        val memories = if (state.settings.memoryEnabled) {
            memoryRepository.memories.value
                .filter { it.consolidatedInto == null }
                .take(10)
                .map { "- ${it.content}" }
        } else {
            emptyList()
        }
        return buildString {
            append(preset.systemInstruction)
            state.activeAgent?.let { agent ->
                append("\n\nActive Custom Agent Persona (${agent.name}):\n")
                if (agent.instructions.isNotBlank()) append(agent.instructions).append('\n')
                if (agent.knowledgeNote.isNotBlank()) {
                    append("Agent Knowledge Reference:\n").append(agent.knowledgeNote).append('\n')
                }
            }
            append("\n\nFormatting for mobile readability:\n")
            append("- Write clearly in short paragraphs, scannable bullet lists, and clean Markdown tables when comparing options.\n")
            append("- Lead with the direct answer before background detail.\n")
            append("- Depth mode: ").append(depthRule).append('\n')
            append("- When structured visuals genuinely clarify the answer (key metrics, step checklists, callout tips, or numeric bar/line charts), you may include a fenced ```vivigpt-ui JSON block using types: callout {title,body,tone}, metrics {title,items:[{label,value,delta}]}, chart {title,kind:\"bar\"|\"line\",unit,caption,points:[{label,value}]}, steps {title,items:[{title,detail}]}, details {title,body}, choices {title,options:[{label,prompt}]}. Use plain Markdown when simpler.\n")
            append("- For standalone HTML, SVG, Mermaid flow diagrams, or LaTeX math equations, place them in fenced ```html, ```svg, ```mermaid, or ```latex blocks so the app can render an interactive sandbox preview.\n")
            append("- After substantive answers, end with a `::followups` line on its own followed by 2–3 short plain-text follow-up questions (`- ...`, no bold, quotes, or numbering) in the user's language.")
            if (state.compactionSummary.isNotBlank()) {
                append("\n\nEarlier conversation summary:\n")
                append(state.compactionSummary)
            }
            if (memories.isNotEmpty()) {
                append("\n\nUser memories:\n")
                append(memories.joinToString("\n"))
            }
            if (citations.isNotEmpty()) {
                append("\n\nLive web search has ALREADY been performed for this turn. Use these verified web sources directly to answer the user and cite them accurately; do NOT claim you lack web browsing access:\n")
                citations.forEachIndexed { idx, c ->
                    append("[${idx + 1}] ${c.title} (${c.domain}): ${c.snippet}\n")
                }
            }
            if (deepReadExcerpts.isNotBlank()) {
                append("\n\nDeep-read excerpts from top sources:\n")
                append(deepReadExcerpts)
            }
        }
    }

    fun buildHeuristicSummary(existing: String, messages: List<ChatMessage>): String {
        val batches = HistoryCompactor.partitionForChunkedCompaction(messages, keepRecent = 4)
        var acc = existing
        for (batch in batches) {
            acc = HistoryCompactor.buildHeuristicCompactionSummary(acc, batch)
        }
        return acc.ifBlank {
            messages.take((messages.size - 2).coerceAtLeast(2)).joinToString("\n") { msg ->
                val role = if (msg.role == MessageRole.USER) "User" else "Assistant"
                "- $role: ${msg.text.replace('\n', ' ').take(180)}"
            }.take(1800)
        }
    }
}
