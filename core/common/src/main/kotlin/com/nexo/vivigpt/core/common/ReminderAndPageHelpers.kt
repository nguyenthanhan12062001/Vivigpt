package com.nexo.vivigpt.core.common

import com.nexo.vivigpt.core.model.ReminderRecord
import com.nexo.vivigpt.core.model.ReminderRepeat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max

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
