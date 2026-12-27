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
            append("- Generative UI (```vivigpt-ui JSON blocks):\n")
            append("  Use ```vivigpt-ui blocks alongside Markdown whenever visuals clarify the answer — especially whenever the user asks to draw a chart, visualize trends/proportions, or compare options side by side (use `chart` or `pie_chart` + `table`/`metrics`). For real-world statistics, only use verified data from the prompt, context, or search sources; for qualitative comparisons or requested illustrative charts without raw data, clearly label relative scores in `caption` (e.g. \"Estimated relative scores, 1–10\"). Only create a `form` when collecting information from the user is genuinely needed. Never emit raw HTML/JS inside JSON actions.\n")
            append("  Protocol: a single node object, `{ \"nodes\": [...] }`, or a JSON array. Optional fields: `id` (stable key for interactive state), `props`/`config`, `data`, `children` (max nesting depth 4).\n")
            append("  Example chart:\n")
            append("  ```vivigpt-ui\n")
            append("  {\"type\":\"chart\",\"title\":\"Comparison\",\"kind\":\"bar\",\"unit\":\"/10\",\"caption\":\"Illustrative score (1–10)\",\"series\":[{\"name\":\"Option A\",\"points\":[{\"label\":\"Speed\",\"value\":9},{\"label\":\"Safety\",\"value\":8}]},{\"name\":\"Option B\",\"points\":[{\"label\":\"Speed\",\"value\":7},{\"label\":\"Safety\",\"value\":9}]}]}\n")
            append("  ```\n")
            append("  Components:\n")
            append("  • Text: `heading` {text,level?}, `text` {text,tone?}, `badge` {text,tone}, `caption` {text,align}, `math` {expression,label}\n")
            append("  • Layout: `box` {children,tone,padding}, `row` {children,gap,scrollable}, `column` {children,gap}, `grid` {columns:1..3,children}, `stack` {children,align}, `card` {title,subtitle,tone,children,action?}, `carousel` {title,children}, `popover` {trigger,title,body,children?}, `reveal` {title,buttonLabel?,revealed?,children}, `divider` {}\n")
            append("  • Data: `callout` {title,body,tone:info|tip|success|warning|error}, `metrics` {title,items:[{label,value,delta}]}, `table` {title,columns,rows}, `chart` {title,kind:\"bar\"|\"line\"|\"area\"|\"stacked_bar\",unit,caption,showLegend?,minY?,maxY?,series:[{name,color?,points:[{label,value}]}] OR points:[{label,value}]}, `pie_chart` {title,donut?,unit,caption,slices:[{label,value,color?}]}, `progress` {label,value,max?,unit?,kind:\"linear\"|\"circular\",indeterminate?,caption?,tone?}\n")
            append("  • Media: `image` {url(https),alt,caption,aspectRatio?}, `image_gallery` {title,items:[{url(https),alt,caption}]}, `video` {url(https),title,thumbnailUrl?,duration?,caption?}\n")
            append("  • Interactive (stateful, return values to chat): `button` {id,label,variant:filled|tonal|outlined|text,tone?,action}, `text_input` {id,label,placeholder,defaultValue?,inputType:text|number|email|phone,helper?,required?}, `textarea` {id,label,placeholder,defaultValue?,minLines?,maxLines?,required?}, `checkbox` {id,label,checked?,description?}, `radio_group` {id,label,options:[{label,value,description?}],selected?}, `select` {id,label,placeholder?,options:[{label,value}],selected?}, `slider` {id,label,min,max,step?,value?,unit?}, `date_picker` {id,label,placeholder?,defaultValue?}, `form` {id,title,description?,submitLabel?,promptPrefix?,children}\n")
            append("  • Workflow & Specialized: `steps` {title,items:[{title,detail,done?}]}, `details` {title,body,open?}, `choices` {title,options:[{label,prompt}]}, `code_block` {language,code,title?}, `citation` {title,url(https),domain?,snippet?,index?}, `entity_link` {label,entityType:person|place|org|concept|topic|product,prompt?,url?}, `file_reference` {name,path?,line?,language?,snippet?}\n")
            append("  • Allowed actions ONLY: {type:\"send_prompt\",prompt}, {type:\"submit_form\",formId,promptPrefix?}, {type:\"open_url\",url(https)}, {type:\"copy_text\",text}, {type:\"toggle_state\",targetId}, {type:\"open_citation\",title,url(https),domain?,snippet?}.\n")
            append("- For standalone HTML, SVG, Mermaid flow diagrams, or standalone LaTeX math blocks, fenced ```html, ```svg, ```mermaid, or ```latex blocks also render an offline sandbox preview.\n")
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
    ): String {
        val memories = if (state.settings.memoryEnabled) {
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
                }
            }
            if (deepReadExcerpts.isNotBlank()) {
                if (isNotEmpty()) append("\n\n")
                append("Deep-read excerpts from top sources:\n")
                append(deepReadExcerpts)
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
