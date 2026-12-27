package com.nexo.vivigpt.core.common

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Metadata describing one agent-callable tool in ViviGpt. */
data class AgentToolDescriptor(
    val name: String,
    val category: String,
    val summary: String,
    val readOnly: Boolean,
    val deferred: Boolean = false,
    val requiresApproval: Boolean = false,
    val keywords: List<String> = emptyList(),
)

/** Central catalog of ViviGpt's built-in tools (ported from AgentEngine / DeferredTools / ToolSearchTool). */
object ViviToolCatalog {
    val core: List<AgentToolDescriptor> = listOf(
        AgentToolDescriptor(
            name = "web_search",
            category = "web",
            summary = "Search the web across configured engines (DuckDuckGo, Wikipedia, Bing, Tavily, Exa, Brave, Serper, Jina, Firecrawl, Perplexity).",
            readOnly = true,
            keywords = listOf("search", "google", "web", "news", "lookup", "browse"),
        ),
        AgentToolDescriptor(
            name = "web_fetch_page",
            category = "web",
            summary = "Fetch and extract clean readable text and metadata from a public HTTPS webpage.",
            readOnly = true,
            deferred = true,
            keywords = listOf("fetch", "read", "url", "webpage", "article", "extract"),
        ),
        AgentToolDescriptor(
            name = "web_open_external",
            category = "web",
            summary = "Open a public HTTPS link in the device browser with user confirmation.",
            readOnly = false,
            deferred = true,
            requiresApproval = true,
            keywords = listOf("open", "browser", "external", "link"),
        ),
        AgentToolDescriptor(
            name = "chat_recall",
            category = "history",
            summary = "Search and rank past conversations and messages matching keywords.",
            readOnly = true,
            keywords = listOf("history", "recall", "previous", "past", "chat", "remember"),
        ),
        AgentToolDescriptor(
            name = "memory_search",
            category = "memory",
            summary = "Search saved user memories across facts, preferences, projects, and style.",
            readOnly = true,
            keywords = listOf("memory", "preference", "profile", "note", "fact"),
        ),
        AgentToolDescriptor(
            name = "memory_save",
            category = "memory",
            summary = "Save a concise durable memory note about the user.",
            readOnly = false,
            deferred = true,
            keywords = listOf("memory", "save", "remember", "store", "note"),
        ),
        AgentToolDescriptor(
            name = "reminder_set",
            category = "automation",
            summary = "Schedule a local notification reminder once, daily, or weekly.",
            readOnly = false,
            requiresApproval = true,
            keywords = listOf("reminder", "notify", "notification", "schedule", "later"),
        ),
        AgentToolDescriptor(
            name = "reminder_list",
            category = "automation",
            summary = "List all upcoming scheduled reminders with their ids and times.",
            readOnly = true,
            deferred = true,
            keywords = listOf("reminder", "list", "upcoming", "schedule"),
        ),
        AgentToolDescriptor(
            name = "reminder_cancel",
            category = "automation",
            summary = "Cancel a scheduled reminder by id.",
            readOnly = false,
            deferred = true,
            keywords = listOf("reminder", "cancel", "delete", "stop"),
        ),
        AgentToolDescriptor(
            name = "alarm_set",
            category = "automation",
            summary = "Create an alarm in the phone Clock app after user approval.",
            readOnly = false,
            deferred = true,
            requiresApproval = true,
            keywords = listOf("alarm", "wake", "clock", "ring"),
        ),
        AgentToolDescriptor(
            name = "timer_set",
            category = "automation",
            summary = "Start a countdown timer in the phone Clock app after user approval.",
            readOnly = false,
            deferred = true,
            requiresApproval = true,
            keywords = listOf("timer", "countdown", "clock", "minutes"),
        ),
        AgentToolDescriptor(
            name = "tool_search",
            category = "core",
            summary = "Discover deferred tools by keyword before invoking them.",
            readOnly = true,
            keywords = listOf("tool", "discover", "search", "find", "capability"),
        ),
    )

    fun activeTools(deferEnabled: Boolean): List<AgentToolDescriptor> =
        if (deferEnabled) core.filterNot { it.deferred } else core

    fun search(query: String, limit: Int = 6): List<AgentToolDescriptor> {
        val tokens = query.lowercase(Locale.ROOT)
            .split(Regex("[^a-z0-9_]+"))
            .filter { it.length >= 2 }
        if (tokens.isEmpty()) return core.take(limit)
        return core.map { tool ->
            val haystack = buildString {
                append(tool.name.lowercase(Locale.ROOT)).append(' ')
                append(tool.category.lowercase(Locale.ROOT)).append(' ')
                append(tool.summary.lowercase(Locale.ROOT)).append(' ')
                append(tool.keywords.joinToString(" "))
            }
            val score = tokens.sumOf { t ->
                when {
                    tool.name.lowercase(Locale.ROOT).contains(t) -> 4
                    tool.keywords.any { it.contains(t) } -> 3
                    tool.category.lowercase(Locale.ROOT) == t -> 2
                    haystack.contains(t) -> 1
                    else -> 0
                }
            }
            tool to score
        }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }
}

/** Ported from ContextOverflow.kt / ChatContextPolicy.kt. */
object ContextOverflowPolicy {
    fun shouldAutoCompact(estimatedTokens: Int, windowTokens: Int, customThresholdTokens: Int): Boolean {
        if (windowTokens <= 0) return false
        val threshold = if (customThresholdTokens > 0) {
            customThresholdTokens.coerceAtMost((windowTokens * 0.92).toInt())
        } else {
            (windowTokens * 0.78).toInt()
        }
        return estimatedTokens >= threshold
    }

    fun isOverflowError(errorMessage: String): Boolean {
        val lower = errorMessage.lowercase(Locale.ROOT)
        return lower.contains("context length") ||
            lower.contains("maximum context") ||
            lower.contains("token limit") ||
            lower.contains("too many tokens") ||
            lower.contains("prompt is too long") ||
            lower.contains("request entity too large")
    }
}

/** Ported from PromptCachePolicy.kt. */
object PromptCachePolicy {
    fun shouldMarkStaticPrefixCacheable(providerName: String, systemPromptChars: Int): Boolean {
        if (systemPromptChars < 2_048) return false
        val lower = providerName.lowercase(Locale.ROOT)
        return lower.contains("anthropic") || lower.contains("gemini") || lower.contains("openai")
    }

    fun estimateCacheSavingsUsd(
        cachedTokens: Long,
        inputPricePerMillion: Double,
        cachedPricePerMillion: Double,
    ): Double {
        if (cachedTokens <= 0L) return 0.0
        val diff = (inputPricePerMillion - cachedPricePerMillion).coerceAtLeast(0.0)
        return (cachedTokens.toDouble() / 1_000_000.0) * diff
    }
}

/** Ported from HarnessEnvironmentPrompt.kt. */
object HarnessEnvironmentPromptBuilder {
    fun build(
        modelLabel: String,
        contextWindowTokens: Int,
        deferTools: Boolean,
        searchEngine: String,
        nowLabel: String = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date()),
    ): String = buildString {
        append("Runtime Environment:\n")
        append("- Local time: ").append(nowLabel).append('\n')
        append("- Active model: ").append(modelLabel)
            .append(" (").append(contextWindowTokens / 1000).append("K context)\n")
        append("- Web search engine: ").append(searchEngine).append('\n')
        val tools = ViviToolCatalog.activeTools(deferTools).joinToString(", ") { it.name }
        append("- Active tools: ").append(tools)
        if (deferTools) {
            append(" (deferred tools discoverable via `/tools` or `tool_search`)")
        }
    }
}
