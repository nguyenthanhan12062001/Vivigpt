package com.nexo.vivigpt.core.common

/**
 * Pure-Kotlin parser for ViviGpt structured responses (`vivigpt-ui` / `harness-ui`
 * fenced JSON blocks), trailing `::followups` suggestions, and live Markdown tail
 * stabilization. Zero Android dependencies.
 */
data class ParsedRichMessage(
    val cleanMarkdown: String,
    val segments: List<RichSegment>,
    val followUps: List<String>,
)

sealed interface RichSegment {
    data class Markdown(val text: String) : RichSegment
    data class UiBlock(val nodes: List<RichNode>) : RichSegment
}

sealed interface RichNode {
    data class Callout(
        val title: String,
        val body: String,
        val tone: String,
    ) : RichNode

    data class Metrics(
        val title: String,
        val items: List<MetricItem>,
    ) : RichNode

    data class Chart(
        val title: String,
        val kind: String,
        val unit: String,
        val caption: String,
        val series: List<ChartSeries>,
    ) : RichNode

    data class Steps(
        val title: String,
        val items: List<StepEntry>,
    ) : RichNode

    data class Details(
        val title: String,
        val body: String,
        val open: Boolean,
    ) : RichNode

    data class Choices(
        val title: String,
        val options: List<ChoiceOption>,
    ) : RichNode

    data class Table(
        val title: String,
        val columns: List<String>,
        val rows: List<List<String>>,
    ) : RichNode

    data object Divider : RichNode
}

data class MetricItem(val label: String, val value: String, val delta: String = "")
data class ChartPoint(val label: String, val value: Double)
data class ChartSeries(val name: String, val points: List<ChartPoint>)
data class StepEntry(val title: String, val detail: String = "", val done: Boolean = false)
data class ChoiceOption(val label: String, val prompt: String)

private val FOLLOW_UP_MARKER_REGEX = Regex(
    """(?i)^\s*(?:#{1,6}\s+|>\s+)?[*_`]*::follow-?ups?[*_`:]*\s*$""",
)
private val FOLLOW_UP_PARTIAL_PREFIX_REGEX = Regex("""(?i)^\s*::f(?:o(?:l(?:l(?:o(?:w(?:-?(?:u(?:p(?:s)?)?)?)?)?)?)?)?)?\s*$""")
private val FOLLOW_UP_BULLET_REGEX = Regex("""^(?:[-•–—]|\*(?!\*)|\d+[.)])\s+(.+)$""")
private val ORPHAN_DIVIDER_REGEX = Regex("""^\s*(?:---+|===+|\*\*\*+)\s*$""")
private val UI_FENCE_OPEN_REGEX = Regex("""^\s*```(?:vivigpt-ui|harness-ui)\s*$""", RegexOption.IGNORE_CASE)
private val BARE_MD_MARKER = Regex("""(#{1,6}|[-*+_]{1,2}|\d{1,3}[.)]|>|`{1,2}|~{1,2}|:{1,2}|\$)""")

fun parseRichMessage(raw: String, live: Boolean = false): ParsedRichMessage {
    if (raw.isEmpty()) {
        return ParsedRichMessage(cleanMarkdown = "", segments = emptyList(), followUps = emptyList())
    }

    val (withoutFollowUps, followUps) = extractFollowUps(raw, live = live)
    val prepared = if (live) stabilizeLiveTail(withoutFollowUps) else withoutFollowUps
    val segments = splitRichSegments(prepared)
    val cleanForCopy = buildString {
        segments.forEachIndexed { idx, seg ->
            if (idx > 0) append("\n\n")
            when (seg) {
                is RichSegment.Markdown -> append(seg.text.trim())
                is RichSegment.UiBlock -> {
                    seg.nodes.forEach { node ->
                        when (node) {
                            is RichNode.Callout -> append(listOf(node.title, node.body).filter { it.isNotBlank() }.joinToString(": "))
                            is RichNode.Metrics -> append(node.items.joinToString(" | ") { "${it.label}: ${it.value}" })
                            is RichNode.Chart -> append(node.title)
                            is RichNode.Steps -> append(node.items.joinToString("\n") { "- ${it.title}" })
                            is RichNode.Details -> append(listOf(node.title, node.body).filter { it.isNotBlank() }.joinToString("\n"))
                            is RichNode.Choices -> append(node.title)
                            is RichNode.Table -> append(node.title)
                            RichNode.Divider -> Unit
                        }
                        append('\n')
                    }
                }
            }
        }
    }.trim()

    return ParsedRichMessage(
        cleanMarkdown = cleanForCopy.ifBlank { withoutFollowUps.trim() },
        segments = segments,
        followUps = followUps,
    )
}

fun stripFollowUpsBlock(raw: String): String = extractFollowUps(raw, live = false).first.trim()

private fun extractFollowUps(raw: String, live: Boolean): Pair<String, List<String>> {
    // Only recognize ::followups outside fenced code blocks.
    val lines = raw.lines()
    var inFence = false
    var markerIndex = -1
    for (i in lines.indices) {
        val trimmed = lines[i].trim()
        if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
            inFence = !inFence
        } else if (!inFence && FOLLOW_UP_MARKER_REGEX.matches(lines[i])) {
            markerIndex = i
        }
    }
    if (markerIndex < 0) {
        if (live && !inFence && lines.isNotEmpty() && FOLLOW_UP_PARTIAL_PREFIX_REGEX.matches(lines.last())) {
            val trimmedBody = lines.dropLast(1).joinToString("\n").trimEnd()
            return trimmedBody to emptyList()
        }
        return raw to emptyList()
    }

    var bodyEnd = markerIndex
    while (bodyEnd > 0 && lines[bodyEnd - 1].isBlank()) bodyEnd--
    if (bodyEnd > 0 && ORPHAN_DIVIDER_REGEX.matches(lines[bodyEnd - 1])) {
        bodyEnd--
    }
    val body = lines.subList(0, bodyEnd).joinToString("\n").trimEnd()
    if (live) {
        // Hide the trailing marker block while streaming so chips appear cleanly at completion.
        return body to emptyList()
    }
    val seen = LinkedHashSet<String>()
    val items = lines.subList(markerIndex + 1, lines.size)
        .mapNotNull { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@mapNotNull null
            val match = FOLLOW_UP_BULLET_REGEX.matchEntire(trimmed)
            val candidate = (match?.groupValues?.get(1) ?: return@mapNotNull null)
            cleanFollowUpSuggestion(candidate)
        }
        .filter { it.length in 4..120 && seen.add(it.lowercase()) }
        .take(3)
    return body to items
}

private fun cleanFollowUpSuggestion(raw: String): String {
    var s = raw.trim()
    repeat(2) {
        s = when {
            s.length >= 4 && s.startsWith("**") && s.endsWith("**") -> s.substring(2, s.length - 2).trim()
            s.length >= 3 && s.startsWith("`") && s.endsWith("`") -> s.substring(1, s.length - 1).trim()
            s.length >= 3 && s.startsWith("*") && s.endsWith("*") && !s.startsWith("**") -> s.substring(1, s.length - 1).trim()
            s.length >= 3 && s.startsWith("\"") && s.endsWith("\"") -> s.substring(1, s.length - 1).trim()
            s.length >= 3 && s.startsWith("“") && s.endsWith("”") -> s.substring(1, s.length - 1).trim()
            else -> s
        }
    }
    return s.replace("**", "").replace("`", "").trim()
}

private fun splitRichSegments(text: String): List<RichSegment> {
    val lines = text.lines()
    val segments = mutableListOf<RichSegment>()
    val mdBuffer = mutableListOf<String>()
    var i = 0

    fun flushMd() {
        val chunk = mdBuffer.joinToString("\n").trim()
        if (chunk.isNotEmpty()) segments += RichSegment.Markdown(chunk)
        mdBuffer.clear()
    }

    while (i < lines.size) {
        val line = lines[i]
        if (UI_FENCE_OPEN_REGEX.matches(line)) {
            val blockLines = mutableListOf<String>()
            var j = i + 1
            var closed = false
            while (j < lines.size) {
                if (lines[j].trim().startsWith("```")) {
                    closed = true
                    break
                }
                blockLines += lines[j]
                j++
            }
            if (closed) {
                val nodes = decodeUiBlockNodes(blockLines.joinToString("\n"))
                if (nodes.isNotEmpty()) {
                    flushMd()
                    segments += RichSegment.UiBlock(nodes)
                    i = j + 1
                    continue
                }
            } else {
                // Still streaming an unclosed UI block — hide partial raw JSON cleanly.
                flushMd()
                break
            }
        }
        mdBuffer += line
        i++
    }
    flushMd()
    return segments
}

/**
 * Stabilizes incomplete Markdown syntax at the live streaming tail so lines
 * do not flicker or jump from raw markers into formatted blocks.
 */
fun stabilizeLiveTail(tail: String): String {
    if (tail.isEmpty()) return tail
    val lineStart = tail.lastIndexOf('\n') + 1
    val head = tail.substring(0, lineStart)
    val line = tail.substring(lineStart)
    val trimmed = line.trim()
    if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) return tail
    if (trimmed.isEmpty() || trimmed.startsWith('|')) return dropHeaderOnlyTable(head)
    if (BARE_MD_MARKER.matches(trimmed)) return head
    return head + closeOpenInlineMarkers(line)
}

/**
 * Chooses a reveal boundary that avoids slicing words mid-character while
 * letting long runs (URLs, CJK text) progress smoothly.
 */
fun nextRevealBoundary(text: String, from: Int, want: Int, maxWord: Int = 24): Int {
    val target = want.coerceIn(from, text.length)
    if (target == 0) return 0
    if (target < text.length && (text[target].isWhitespace() || text[target - 1].isWhitespace())) return target
    if (target == text.length && text[target - 1].isWhitespace()) return target
    var end = target
    while (end < text.length && end - target < maxWord && !text[end].isWhitespace()) end++
    if (end < text.length && text[end].isWhitespace()) return end
    if (end - target >= maxWord) return target
    var start = target
    while (start > from && !text[start - 1].isWhitespace()) start--
    return if (target - start >= maxWord) target else maxOf(from, start)
}

private fun dropHeaderOnlyTable(head: String): String {
    val body = head.removeSuffix("\n")
    val lastStart = body.lastIndexOf('\n') + 1
    val last = body.substring(lastStart).trim()
    if (!last.startsWith('|')) return head
    val prev = body.substring(0, maxOf(0, lastStart - 1)).substringAfterLast('\n').trim()
    return if (lastStart > 0 && prev.startsWith('|')) head else body.substring(0, lastStart)
}

private fun closeOpenInlineMarkers(line: String): String {
    if (line.isBlank()) return line
    if (line.count { it == '`' } % 2 == 1) {
        val open = line.lastIndexOf('`')
        return if (line.substring(open + 1).isBlank()) line.substring(0, open) else insertBeforeTrailingSpace(line, "`")
    }
    val masked = Regex("`[^`]*`").replace(line) { " ".repeat(it.value.length) }
    var out = line
    val count = generateSequence(masked.indexOf("**").takeIf { it >= 0 }) { idx ->
        masked.indexOf("**", idx + 2).takeIf { it >= 0 }
    }.count()
    if (count % 2 == 1) {
        val open = masked.lastIndexOf("**")
        val after = out.substring(open + 2)
        out = when {
            after.isBlank() -> out.substring(0, open)
            after.trimEnd().endsWith('*') -> insertBeforeTrailingSpace(out.trimEnd().dropLast(1), "**")
            else -> insertBeforeTrailingSpace(out, "**")
        }
    }
    return out
}

private fun insertBeforeTrailingSpace(text: String, marker: String): String {
    val end = text.trimEnd().length
    return text.substring(0, end) + marker + text.substring(end)
}

// --- Zero-dependency strict JSON reader for structured UI blocks ---

private fun decodeUiBlockNodes(jsonText: String): List<RichNode> {
    val parsed = runCatching { MiniJsonReader(jsonText).parseValue() }.getOrNull() ?: return emptyList()
    val rawNodes = when (parsed) {
        is Map<*, *> -> {
            val items = parsed["items"] as? List<*>
            val nodes = parsed["nodes"] as? List<*>
            items ?: nodes ?: listOf(parsed)
        }
        is List<*> -> parsed
        else -> emptyList()
    }
    return rawNodes.mapNotNull { mapToRichNode(it as? Map<*, *> ?: return@mapNotNull null) }.take(8)
}

private fun mapToRichNode(map: Map<*, *>): RichNode? {
    val type = map.str("type").lowercase()
    return when (type) {
        "callout", "note", "alert" -> {
            val body = map.str("body").ifBlank { map.str("text") }
            val title = map.str("title")
            if (body.isBlank() && title.isBlank()) null
            else RichNode.Callout(title = title, body = body, tone = map.str("tone").ifBlank { "info" })
        }
        "metrics", "stats", "kpi" -> {
            val list = (map["items"] as? List<*>).orEmpty().mapNotNull { raw ->
                val item = raw as? Map<*, *> ?: return@mapNotNull null
                val label = item.str("label")
                val value = item.str("value")
                if (label.isBlank() || value.isBlank()) null
                else MetricItem(label = label, value = value, delta = item.str("delta"))
            }.take(6)
            if (list.isEmpty()) null else RichNode.Metrics(title = map.str("title"), items = list)
        }
        "chart", "graph" -> decodeChartNode(map)
        "steps", "checklist" -> {
            val list = (map["items"] as? List<*>).orEmpty().mapNotNull { raw ->
                when (raw) {
                    is String -> raw.takeIf { it.isNotBlank() }?.let { StepEntry(title = it) }
                    is Map<*, *> -> {
                        val title = raw.str("title").ifBlank { raw.str("label") }
                        if (title.isBlank()) null
                        else StepEntry(
                            title = title,
                            detail = raw.str("detail").ifBlank { raw.str("body") },
                            done = raw["done"] as? Boolean ?: false,
                        )
                    }
                    else -> null
                }
            }.take(10)
            if (list.isEmpty()) null else RichNode.Steps(title = map.str("title"), items = list)
        }
        "details", "accordion" -> {
            val title = map.str("title")
            val body = map.str("body").ifBlank { map.str("text") }
            if (title.isBlank() || body.isBlank()) null
            else RichNode.Details(title = title, body = body, open = map["open"] as? Boolean ?: false)
        }
        "choices", "options" -> {
            val list = (map["options"] as? List<*> ?: map["items"] as? List<*>).orEmpty().mapNotNull { raw ->
                when (raw) {
                    is String -> raw.takeIf { it.isNotBlank() }?.let { ChoiceOption(it, it) }
                    is Map<*, *> -> {
                        val label = raw.str("label").ifBlank { raw.str("title") }
                        if (label.isBlank()) null
                        else ChoiceOption(label = label, prompt = raw.str("prompt").ifBlank { label })
                    }
                    else -> null
                }
            }.take(6)
            if (list.isEmpty()) null else RichNode.Choices(title = map.str("title"), options = list)
        }
        "table" -> {
            val cols = (map["columns"] as? List<*>).orEmpty().map { it?.toString().orEmpty() }.take(8)
            val rows = (map["rows"] as? List<*>).orEmpty().mapNotNull { row ->
                (row as? List<*>)?.map { it?.toString().orEmpty() }
            }.take(24)
            if (cols.isEmpty() || rows.isEmpty()) null
            else RichNode.Table(title = map.str("title"), columns = cols, rows = rows)
        }
        "divider" -> RichNode.Divider
        else -> null
    }
}

private fun decodeChartNode(map: Map<*, *>): RichNode.Chart? {
    val title = map.str("title")
    val kind = if (map.str("kind").equals("line", ignoreCase = true)) "line" else "bar"
    val unit = map.str("unit")
    val caption = map.str("caption")

    val explicitSeries = (map["series"] as? List<*>).orEmpty().mapNotNull { raw ->
        val obj = raw as? Map<*, *> ?: return@mapNotNull null
        val points = decodeChartPoints(obj["points"])
        if (points.size < 2) null else ChartSeries(name = obj.str("name").ifBlank { title }, points = points)
    }.take(4)

    val series = if (explicitSeries.isNotEmpty()) {
        explicitSeries
    } else {
        val points = decodeChartPoints(map["points"])
        if (points.size < 2) return null
        listOf(ChartSeries(name = title.ifBlank { "Series" }, points = points))
    }

    return RichNode.Chart(title = title, kind = kind, unit = unit, caption = caption, series = series)
}

private fun decodeChartPoints(raw: Any?): List<ChartPoint> =
    (raw as? List<*>).orEmpty().mapNotNull { entry ->
        val map = entry as? Map<*, *> ?: return@mapNotNull null
        val label = map.str("label").ifBlank { map.str("x") }
        val num = (map["value"] ?: map["y"]) as? Number ?: return@mapNotNull null
        if (label.isBlank() || !num.toDouble().isFinite()) null
        else ChartPoint(label = label, value = num.toDouble())
    }.take(24)

private fun Map<*, *>.str(key: String): String = this[key]?.toString()?.trim().orEmpty()

private class MiniJsonReader(private val input: String) {
    private var pos = 0

    fun parseValue(): Any? {
        skipWs()
        if (pos >= input.length) error("Unexpected EOF")
        return when (input[pos]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> expect("true", true)
            'f' -> expect("false", false)
            'n' -> expect("null", null)
            '-', in '0'..'9' -> parseNumber()
            else -> error("Unexpected char at $pos")
        }
    }

    private fun parseObject(): Map<String, Any?> {
        pos++
        val map = LinkedHashMap<String, Any?>()
        skipWs()
        if (peek('}')) { pos++; return map }
        while (true) {
            skipWs()
            val key = parseString()
            skipWs()
            requireChar(':')
            map[key] = parseValue()
            skipWs()
            if (peek('}')) { pos++; return map }
            requireChar(',')
        }
    }

    private fun parseArray(): List<Any?> {
        pos++
        val list = ArrayList<Any?>()
        skipWs()
        if (peek(']')) { pos++; return list }
        while (true) {
            list += parseValue()
            skipWs()
            if (peek(']')) { pos++; return list }
            requireChar(',')
        }
    }

    private fun parseString(): String {
        requireChar('"')
        val sb = StringBuilder()
        while (pos < input.length) {
            val c = input[pos++]
            if (c == '"') return sb.toString()
            if (c == '\\' && pos < input.length) {
                when (val esc = input[pos++]) {
                    '"', '\\', '/' -> sb.append(esc)
                    'b' -> sb.append('\b')
                    'f' -> sb.append('\u000C')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    'u' -> {
                        val hex = input.substring(pos, (pos + 4).coerceAtMost(input.length))
                        sb.append(hex.toInt(16).toChar())
                        pos += 4
                    }
                    else -> sb.append(esc)
                }
            } else {
                sb.append(c)
            }
        }
        error("Unterminated string")
    }

    private fun parseNumber(): Number {
        val start = pos
        if (peek('-')) pos++
        while (pos < input.length && input[pos] in '0'..'9') pos++
        if (peek('.')) {
            pos++
            while (pos < input.length && input[pos] in '0'..'9') pos++
        }
        if (peek('e') || peek('E')) {
            pos++
            if (peek('+') || peek('-')) pos++
            while (pos < input.length && input[pos] in '0'..'9') pos++
        }
        return input.substring(start, pos).toDouble()
    }

    private fun <T> expect(literal: String, value: T): T {
        if (!input.startsWith(literal, pos)) error("Expected $literal")
        pos += literal.length
        return value
    }

    private fun requireChar(c: Char) {
        if (pos >= input.length || input[pos] != c) error("Expected $c at $pos")
        pos++
    }

    private fun peek(c: Char): Boolean = pos < input.length && input[pos] == c

    private fun skipWs() {
        while (pos < input.length && input[pos].isWhitespace()) pos++
    }
}
