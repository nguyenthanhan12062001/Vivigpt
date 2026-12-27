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
        "duyệt web", "tìm kiếm", "tra cứu", "google", "search", "browse", "web",
        "mới nhất", "hiện nay", "hiện tại", "hôm nay", "hôm qua", "tuần này", "tháng này", "năm nay",
        "gần đây", "tin tức", "tin đồn", "cập nhật", "thời tiết", "tỷ giá", "giá vàng", "chứng khoán",
        "giá ", "bao nhiêu", "bảng giá", "so sánh", "đánh giá", "review", "benchmark", "hiệu năng",
        "khác nhau", "nên chọn", "nên mua", "top ", "tốt nhất", "phiên bản", "ra mắt", "lịch",
        "thông số", "cấu hình", "tài liệu", "docs", "official", "ai là", "ở đâu", "khi nào",
        "latest", "current", "currently", "today", "recent", "news", "weather", "stock",
        "price", "pricing", "cost", "compare", "comparison", " vs ", "versus", "best ",
        "benchmark", "spec", "release", "version", "update", "2024", "2025", "2026", "2027",
        "who is", "when did", "how much", "where is", "official",
        "ảnh", "hình ảnh", "minh họa", "gallery", "image_gallery", "image", "photo", "picture",
    )
    private val SMALL_TALK_REGEX = Regex(
        """^(hi|hello|hey|yo|hí|hí nhô|chào|xin chào|alo|ok|okay|thanks|thank you|cảm ơn|tạm biệt|bye|test|ping)[!.?\s]*$""",
        RegexOption.IGNORE_CASE,
    )
    private val URL_REGEX = Regex("""https?://[^\s<>"')\]]+""", RegexOption.IGNORE_CASE)

    fun extractUrls(prompt: String): List<String> =
        URL_REGEX.findAll(prompt).map { it.value.trimEnd('.', ',', ';', ':') }.distinct().take(3).toList()

    fun isFollowUpSearchCommand(prompt: String): Boolean {
        val lower = prompt.trim().lowercase()
        if (lower.length > 48) return false
        return FOLLOW_UP_SEARCH_PHRASES.any { lower.contains(it) }
    }

    fun shouldAutoSearchWeb(prompt: String): Boolean {
        val trimmed = prompt.trim()
        if (trimmed.length < 4 || SMALL_TALK_REGEX.matches(trimmed)) return false
        val lower = trimmed.lowercase()
        if (lower.contains("http://") || lower.contains("https://")) return true
        // Skip pure code-writing / creative rewriting requests unless they also ask for web/latest info.
        val isPureCreativeOrCode = listOf("viết thơ", "viết truyện", "viết email", "sửa chính tả", "dịch đoạn sau")
            .any { lower.startsWith(it) }
        if (isPureCreativeOrCode && !lower.contains("mới nhất") && !lower.contains("tra cứu")) return false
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
            append("- Generative UI v2 (```vivigpt-ui JSON blocks):\n")
            append("  Combine crisp Markdown with structured ```vivigpt-ui JSON blocks whenever visual or interactive structure clarifies the answer. Emit valid JSON (single node, `{ \"nodes\": [...] }`, or array) with optional `id` for persisted interactive state. Never emit raw HTML/JS inside JSON actions.\n")
            append("  10 UI Recipes (pick the best pattern for the user's intent):\n")
            append("  1. Quick Fact: short Markdown lead + `entity_card` or `metrics`.\n")
            append("  2. Comparison: `table` or side-by-side `chart` + concise `callout` verdict.\n")
            append("  3. Trend/Stats: `chart` (line/area/bar/composed/scatter) + `metrics` with `sparkline`.\n")
            append("  4. Breakdown/Budget: `pie_chart` or `stacked_bar` / `horizontal_bar` + `table`.\n")
            append("  5. Travel/Itinerary: `timeline` + `tabs` by day + `checklist`.\n")
            append("  6. Tutorial/How-to: `steps` (checkable) + `code_block` or `details`.\n")
            append("  7. Study/Quiz: `quiz` (instant feedback) + `flashcard_deck` (flip cards).\n")
            append("  8. Decision Helper: `bento_grid` + `choices` or `form` to narrow trade-offs.\n")
            append("  9. Code Refactor: `diff_view` (old vs new) + `callout` explaining key change.\n")
            append("  10. Interactive Mini-App: `reactive_calc` (sliders/inputs + live `formula` & KPI `resultLabel`).\n")
            append("  Core & v2 Components:\n")
            append("  • Text & Editorial: `heading` {text,level?}, `text` {text,tone?}, `badge` {text,tone}, `caption` {text,align}, `math` {expression,label}, `quote_card` {quote,author?,source?,accent?}, `entity_card` {title,subtitle?,imageUrl?,badges?,facts:[{label,value}],action?}\n")
            append("  • Layout: `box` {children,tone,padding}, `row` {children,gap,scrollable}, `column` {children,gap}, `grid` {columns:1..3,children}, `bento_grid` {title?,items:[{colSpan:1..2,tone?,node}]}, `tabs` {tabs:[{label,children}]}, `stack`, `card`, `carousel`, `popover`, `reveal`, `divider`\n")
            append("  • Charts & Data: `callout` {title,body,tone:info|tip|success|warning|error}, `metrics` {title,items:[{label,value,delta,sparkline?:[numbers]}]}, `table` {title,columns,rows}, `chart` {title,kind:\"bar\"|\"horizontal_bar\"|\"line\"|\"area\"|\"stacked_bar\"|\"radar\"|\"scatter\"|\"heatmap\"|\"composed\"|\"gauge\",unit,caption,showLegend?,minY?,maxY?,gaugeTarget?,lineSeriesIndex?,series:[{name,color?,points:[{label,value}]}],points2d?:[{label,x,y,series?}],heatmapRows?:[{label,cells:[{column,value}]}]}, `pie_chart` {title,donut?,unit,caption,slices:[{label,value,color?}]}, `progress` {label,value,max?,unit?,kind:\"linear\"|\"circular\",indeterminate?,caption?,tone?}\n")
            append("  • Media: `image` {url(https),alt,caption,aspectRatio?}, `image_gallery`, `video` {url(https),title,thumbnailUrl?,duration?,caption?} (Prefer `[Image URL: ...]` links returned by web search or provided by the user. If the user asks for images/galleries and no search image URL is present, you may still use well-known direct public HTTPS raster image URLs—e.g. PNG/JPG/WebP from Wikimedia Commons/Wikipedia, never HTML `/wiki/File:` pages—and do NOT refuse solely because `[Image URL: ...]` is missing.)\n")
            append("  • Learning, Workflow & Code: `quiz` {id?,title?,questions:[{prompt,options:[strings],correctIndex,explanation?}]}, `flashcard_deck` {id?,title?,cards:[{front,back,hint?}]}, `timeline` {title?,events:[{time,title,detail?,tone?}]}, `checklist` {id?,title?,items:[{id?,label,detail?,checked?}]}, `diff_view` {title?,language?,beforeCode,afterCode}, `steps`, `details`, `choices`, `code_block`, `citation`, `entity_link`, `file_reference`\n")
            append("  • Interactive & Reactive: `button`, `text_input`, `textarea`, `checkbox`, `radio_group`, `select`, `slider`, `date_picker`, `form`, `reactive_calc` {id?,title,inputs:[slider|text_input|checkbox|select],formula,resultLabel,unit?,precision?,children?}\n")
            append("  • Allowed actions ONLY: {type:\"send_prompt\",prompt}, {type:\"submit_form\",formId,promptPrefix?}, {type:\"open_url\",url(https)}, {type:\"copy_text\",text}, {type:\"toggle_state\",targetId}, {type:\"open_citation\",title,url(https),domain?,snippet?}.\n")
            append("- For standalone HTML, SVG, Mermaid flow diagrams, or standalone LaTeX math blocks, fenced ```html, ```svg, ```mermaid, or ```latex blocks also render an offline sandbox preview and can be opened in Canvas.\n")
            append("- After substantive answers, end with a `::followups` line on its own followed by 2–3 short plain-text follow-up questions (`- ...`, no bold, quotes, or numbering) in the user's language.")
            append("\n\n")
            append(
                com.nexo.vivigpt.core.common.HarnessEnvironmentPromptBuilder.build(
                    modelLabel = state.activeModelLabel,
                    contextWindowTokens = state.activeContextWindow,
                    deferTools = state.settings.agentDeferTools,
                    searchEngine = state.settings.searchProvider,
                ),
            )
            if (state.settings.agentResumePrompt.isNotBlank()) {
                append("\n\nPreferred continuation style:\n")
                append(state.settings.agentResumePrompt)
            }
        }
    }

    /**
     * Builds per-turn dynamic context to append to the final user turn instead of
     * mutating the static system instruction prefix, preserving implicit prefix cache hits.
     */
    fun buildTurnDynamicContext(
        state: ChatUiState,
        memoryRepository: MemoryRepository,
        citations: List<WebCitation> = emptyList(),
        deepReadExcerpts: String = "",
        ragExcerpts: String = "",
    ): String {
        val memories = if (state.settings.memoryEnabled && !state.isTemporaryChat) {
            memoryRepository.memories.value
                .filter { it.consolidatedInto == null }
                .take(10)
                .map { "- ${it.content}" }
        } else {
            emptyList()
        }
        return buildString {
            if (state.compactionSummary.isNotBlank()) {
                append("Earlier conversation summary:\n")
                append(state.compactionSummary)
            }
            if (memories.isNotEmpty()) {
                if (isNotEmpty()) append("\n\n")
                append("User memories:\n")
                append(memories.joinToString("\n"))
            }
            if (citations.isNotEmpty()) {
                if (isNotEmpty()) append("\n\n")
                append("Live web search has ALREADY been performed for this turn. Use these verified web sources directly to answer the user and cite them accurately with exact links when relevant; do NOT claim you lack web browsing access:\n")
                citations.forEachIndexed { idx, c ->
                    append("[${idx + 1}] ${c.title} (${c.domain}) - ${c.url}\n    ${c.snippet}\n")
                    if (c.imageUrl.isNotBlank()) {
                        append("    [Image URL: ${c.imageUrl}]\n")
                    }
                }
            }
            if (deepReadExcerpts.isNotBlank()) {
                if (isNotEmpty()) append("\n\n")
                append("Deep-read excerpts from top sources:\n")
                append(deepReadExcerpts)
            }
            if (ragExcerpts.isNotBlank()) {
                if (isNotEmpty()) append("\n\n")
                append("Relevant excerpts retrieved from uploaded documents (Local RAG):\n")
                append(ragExcerpts)
            }
        }.trim()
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
