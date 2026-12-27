package com.nexo.vivigpt.core.common

import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.ChatSessionSummary
import com.nexo.vivigpt.core.model.MemoryCategory
import com.nexo.vivigpt.core.model.MemoryEntry
import com.nexo.vivigpt.core.model.ReminderRecord
import com.nexo.vivigpt.core.model.ReminderRepeat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max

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

/** Pure Kotlin API-24-safe reminder time parser & formatter (ported from ReminderTools.kt). */
object ReminderTimeResolver {
    fun resolveMillis(
        nowMs: Long,
        inMinutes: Int? = null,
        timeHhMm: String? = null,
        dayHint: String? = null,
        repeat: ReminderRepeat = ReminderRepeat.NONE,
    ): Long {
        if (inMinutes != null) {
            require(inMinutes in 1..43_200) { "in_minutes must be between 1 and 43200" }
            return nowMs + inMinutes.toLong() * 60_000L
        }
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val time = timeHhMm?.trim().orEmpty()
        if (time.isNotEmpty()) {
            val parts = time.split(':')
            require(parts.size == 2) { "Time must use HH:MM (24-hour)" }
            val hour = parts[0].toIntOrNull() ?: throw IllegalArgumentException("Invalid hour")
            val minute = parts[1].toIntOrNull() ?: throw IllegalArgumentException("Invalid minute")
            require(hour in 0..23 && minute in 0..59) { "Time out of range" }
            cal.set(Calendar.HOUR_OF_DAY, hour)
            cal.set(Calendar.MINUTE, minute)
        } else {
            cal.add(Calendar.MINUTE, 30)
        }
        when (dayHint?.trim()?.lowercase(Locale.ROOT)) {
            null, "", "today" -> Unit
            "tomorrow", "mai", "ngày mai" -> cal.add(Calendar.DAY_OF_YEAR, 1)
            "monday", "mon" -> advanceToWeekday(cal, Calendar.MONDAY)
            "tuesday", "tue" -> advanceToWeekday(cal, Calendar.TUESDAY)
            "wednesday", "wed" -> advanceToWeekday(cal, Calendar.WEDNESDAY)
            "thursday", "thu" -> advanceToWeekday(cal, Calendar.THURSDAY)
            "friday", "fri" -> advanceToWeekday(cal, Calendar.FRIDAY)
            "saturday", "sat" -> advanceToWeekday(cal, Calendar.SATURDAY)
            "sunday", "sun" -> advanceToWeekday(cal, Calendar.SUNDAY)
            else -> {
                val parsed = runCatching {
                    SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse(dayHint.trim())
                }.getOrNull()
                if (parsed != null) {
                    val d = Calendar.getInstance().apply { this.time = parsed }
                    cal.set(Calendar.YEAR, d.get(Calendar.YEAR))
                    cal.set(Calendar.MONTH, d.get(Calendar.MONTH))
                    cal.set(Calendar.DAY_OF_MONTH, d.get(Calendar.DAY_OF_MONTH))
                }
            }
        }
        if (cal.timeInMillis <= nowMs) {
            when (repeat) {
                ReminderRepeat.WEEKLY -> cal.add(Calendar.DAY_OF_YEAR, 7)
                else -> cal.add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return cal.timeInMillis
    }

    fun nextTriggerAfter(record: ReminderRecord, fromMs: Long): Long? {
        val cal = Calendar.getInstance().apply { timeInMillis = max(record.triggerAtMs, fromMs) }
        return when (record.repeat) {
            ReminderRepeat.NONE -> null
            ReminderRepeat.DAILY -> {
                val target = Calendar.getInstance().apply { timeInMillis = record.triggerAtMs }
                val next = Calendar.getInstance().apply {
                    timeInMillis = fromMs
                    set(Calendar.HOUR_OF_DAY, target.get(Calendar.HOUR_OF_DAY))
                    set(Calendar.MINUTE, target.get(Calendar.MINUTE))
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    if (timeInMillis <= fromMs) add(Calendar.DAY_OF_YEAR, 1)
                }
                next.timeInMillis
            }
            ReminderRepeat.WEEKLY -> {
                cal.timeInMillis = record.triggerAtMs
                while (cal.timeInMillis <= fromMs) cal.add(Calendar.DAY_OF_YEAR, 7)
                cal.timeInMillis
            }
        }
    }

    fun formatTimestamp(triggerAtMs: Long, locale: Locale = Locale.getDefault()): String {
        val fmt = SimpleDateFormat("EEE, dd MMM · HH:mm", locale)
        return fmt.format(Date(triggerAtMs))
    }

    /** Parses quick `/remind` text like "30m uống nước" or "14:30 họp team". */
    fun parseQuickCommand(raw: String, nowMs: Long = System.currentTimeMillis()): Triple<Long, ReminderRepeat, String>? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val relMatch = Regex("""^(\d{1,4})\s*(m|min|phút|p|h|hr|giờ)\s+(.+)$""", RegexOption.IGNORE_CASE).find(trimmed)
        if (relMatch != null) {
            val amount = relMatch.groupValues[1].toIntOrNull() ?: return null
            val unit = relMatch.groupValues[2].lowercase(Locale.ROOT)
            val minutes = if (unit.startsWith("h") || unit.startsWith("g")) amount * 60 else amount
            val text = relMatch.groupValues[3].trim()
            if (text.isEmpty() || minutes <= 0) return null
            return Triple(resolveMillis(nowMs, inMinutes = minutes), ReminderRepeat.NONE, text)
        }
        val timeMatch = Regex("""^(\d{1,2}:\d{2})\s+(daily\s+|weekly\s+)?(.+)$""", RegexOption.IGNORE_CASE).find(trimmed)
        if (timeMatch != null) {
            val hhmm = timeMatch.groupValues[1].padStart(5, '0')
            val repToken = timeMatch.groupValues[2].trim().lowercase(Locale.ROOT)
            val repeat = when (repToken) {
                "daily" -> ReminderRepeat.DAILY
                "weekly" -> ReminderRepeat.WEEKLY
                else -> ReminderRepeat.NONE
            }
            val text = timeMatch.groupValues[3].trim()
            if (text.isEmpty()) return null
            return runCatching {
                Triple(resolveMillis(nowMs, timeHhMm = hhmm, repeat = repeat), repeat, text)
            }.getOrNull()
        }
        return Triple(resolveMillis(nowMs, inMinutes = 60), ReminderRepeat.NONE, trimmed)
    }

    private fun advanceToWeekday(cal: Calendar, targetDay: Int) {
        var safety = 0
        while (cal.get(Calendar.DAY_OF_WEEK) != targetDay && safety < 8) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
            safety++
        }
    }
}

/** Tracks per-turn search/fetch budgets (ported from SearchBudget.kt). */
class SearchBudgetTracker(
    val maxSearches: Int = 4,
    val maxFetches: Int = 6,
) {
    var searchesUsed: Int = 0
        private set
    var fetchesUsed: Int = 0
        private set

    fun tryConsumeSearch(): Boolean {
        if (searchesUsed >= maxSearches) return false
        searchesUsed++
        return true
    }

    fun tryConsumeFetch(): Boolean {
        if (fetchesUsed >= maxFetches) return false
        fetchesUsed++
        return true
    }

    val remainingFetches: Int get() = (maxFetches - fetchesUsed).coerceAtLeast(0)
}

/** Cleans HTML documents into structured readable passages (ported from StructuredPageText.kt). */
object StructuredPageTextExtractor {
    private val SCRIPT_STYLE_REGEX = Regex("""<(script|style|noscript|svg|nav|footer|header)[^>]*>[\s\S]*?</\1>""", RegexOption.IGNORE_CASE)
    private val BLOCK_BREAK_REGEX = Regex("""</?(p|div|br|li|h[1-6]|tr|section|article|blockquote)[^>]*>""", RegexOption.IGNORE_CASE)
    private val TAG_REGEX = Regex("""<[^>]+>""")
    private val WS_REGEX = Regex("""[ \t]{2,}""")
    private val TITLE_REGEX = Regex("""<title[^>]*>([\s\S]*?)</title>""", RegexOption.IGNORE_CASE)
    private val META_DESC_REGEX = Regex("""<meta[^>]+name=["']description["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)

    fun extractTitle(html: String): String =
        decodeEntities(TITLE_REGEX.find(html)?.groupValues?.get(1).orEmpty()).trim().take(160)

    fun extractMetaDescription(html: String): String =
        decodeEntities(META_DESC_REGEX.find(html)?.groupValues?.get(1).orEmpty()).trim().take(280)

    fun extractReadableText(html: String, maxChars: Int = 10_000): String {
        val stripped = html
            .replace(SCRIPT_STYLE_REGEX, " ")
            .replace(BLOCK_BREAK_REGEX, "\n")
            .replace(TAG_REGEX, " ")
        val decoded = decodeEntities(stripped)
        return decoded.lines()
            .map { it.replace(WS_REGEX, " ").trim() }
            .filter { it.length >= 2 }
            .joinToString("\n")
            .take(maxChars)
    }

    private fun decodeEntities(raw: String): String = raw
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&nbsp;", " ")
        .replace("&#x27;", "'")
}
