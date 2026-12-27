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
    data class UiBlock(
        val nodes: List<RichNode>,
        val blockId: String = "",
        val isLive: Boolean = false,
    ) : RichSegment
    data class UiSkeleton(val typeHint: String = "", val titleHint: String = "") : RichSegment
}

private val FOLLOW_UP_MARKER_REGEX = Regex(
    """(?i)^\s*(?:#{1,6}\s+|>\s+)?[*_`]*::follow-?ups?[*_`:]*\s*$""",
)
private val FOLLOW_UP_PARTIAL_PREFIX_REGEX = Regex("""(?i)^\s*::f(?:o(?:l(?:l(?:o(?:w(?:-?(?:u(?:p(?:s)?)?)?)?)?)?)?)?)?\s*$""")
private val FOLLOW_UP_BULLET_REGEX = Regex("""^(?:[-•–—]|\*(?!\*)|\d+[.)])\s+(.+)$""")
private val ORPHAN_DIVIDER_REGEX = Regex("""^\s*(?:---+|===+|\*\*\*+)\s*$""")
private val UI_FENCE_OPEN_REGEX = Regex("""^\s*```(?:vivigpt-ui|harness-ui|genui)(?:\s+json)?\s*$""", RegexOption.IGNORE_CASE)
private val BARE_MD_MARKER = Regex("""(#{1,6}|[-*+_]{1,2}|\d{1,3}[.)]|>|`{1,2}|~{1,2}|:{1,2}|\$)""")

fun parseRichMessage(
    raw: String,
    live: Boolean = false,
    session: IncrementalRichUiSession? = null,
): ParsedRichMessage {
    if (raw.isEmpty()) {
        return ParsedRichMessage(cleanMarkdown = "", segments = emptyList(), followUps = emptyList())
    }

    val (withoutFollowUps, followUps) = extractFollowUps(raw, live = live)
    val prepared = if (live) stabilizeLiveTail(withoutFollowUps) else withoutFollowUps
    val segments = splitRichSegments(prepared, live = live, session = session)
    val cleanForCopy = buildString {
        segments.forEachIndexed { idx, seg ->
            if (idx > 0 && seg !is RichSegment.UiSkeleton) append("\n\n")
            when (seg) {
                is RichSegment.Markdown -> append(seg.text.trim())
                is RichSegment.UiBlock -> {
                    seg.nodes.forEach { node ->
                        val summary = summarizeRichNode(node)
                        if (summary.isNotBlank()) {
                            append(summary)
                            append('\n')
                        }
                    }
                }
                is RichSegment.UiSkeleton -> Unit
            }
        }
    }.trim()

    val hasOnlyLiveSkeleton = live && segments.isNotEmpty() && segments.all { it is RichSegment.UiSkeleton }
    val resolvedClean = when {
        cleanForCopy.isNotBlank() -> cleanForCopy
        hasOnlyLiveSkeleton -> ""
        else -> withoutFollowUps.trim()
    }
    return ParsedRichMessage(
        cleanMarkdown = resolvedClean,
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

private val SKELETON_TYPE_REGEX = Regex(""""type"\s*:\s*"([A-Za-z0-9_-]+)""")
private val SKELETON_KEYED_TYPE_REGEX = Regex("""\{\s*"([A-Za-z0-9_-]+)"\s*:\s*\{""")
private val SKELETON_TITLE_REGEX = Regex(""""title"\s*:\s*"([^"\\\n]{1,64})""")

private fun splitRichSegments(
    text: String,
    live: Boolean,
    session: IncrementalRichUiSession? = null,
): List<RichSegment> {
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
            val fenceIndex = i
            val blockId = "b$fenceIndex"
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
            if (!closed && live && blockLines.isNotEmpty()) {
                val lastTrimmed = blockLines.last().trim()
                if (lastTrimmed == "`" || lastTrimmed == "``") {
                    blockLines.removeAt(blockLines.lastIndex)
                }
            }
            val blockBody = blockLines.joinToString("\n")
            if (closed) {
                val nodes = session?.streamForFence(fenceIndex)?.finalize(blockBody)
                    ?: decodeUiBlockNodes(blockBody)
                if (nodes.isNotEmpty()) {
                    flushMd()
                    segments += RichSegment.UiBlock(nodes = nodes, blockId = blockId, isLive = false)
                    i = j + 1
                    continue
                }
            } else {
                if (live) {
                    flushMd()
                    val stream = session?.streamForFence(fenceIndex)
                        ?: IncrementalRichUiStream(blockPrefix = "${blockId}_n")
                    val readyNodes = stream.update(blockBody)
                    if (readyNodes.isNotEmpty()) {
                        segments += RichSegment.UiBlock(nodes = readyNodes, blockId = blockId, isLive = true)
                    }
                    if (readyNodes.isEmpty() || stream.hasPendingContent) {
                        val typeHint = stream.pendingTypeHint.ifBlank {
                            if (readyNodes.isEmpty()) {
                                SKELETON_TYPE_REGEX.find(blockBody)?.groupValues?.getOrNull(1)
                                    ?: SKELETON_KEYED_TYPE_REGEX.find(blockBody)?.groupValues?.getOrNull(1).orEmpty()
                            } else ""
                        }
                        val titleHint = stream.pendingTitleHint.ifBlank {
                            if (readyNodes.isEmpty()) {
                                SKELETON_TITLE_REGEX.find(blockBody)?.groupValues?.getOrNull(1).orEmpty()
                            } else ""
                        }
                        segments += RichSegment.UiSkeleton(typeHint = typeHint, titleHint = titleHint)
                    }
                    break
                } else {
                    val recovered = session?.streamForFence(fenceIndex)?.finalize(blockBody)
                        ?: decodeUiBlockNodes(blockBody)
                    if (recovered.isNotEmpty()) {
                        flushMd()
                        segments += RichSegment.UiBlock(nodes = recovered, blockId = blockId, isLive = false)
                        break
                    }
                    // Unclosed and unrecoverable: fall through so raw lines stay visible in Markdown.
                }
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
    if (isInsideOpenFence(tail)) return tail
    val lineStart = tail.lastIndexOf('\n') + 1
    val head = tail.substring(0, lineStart)
    val line = tail.substring(lineStart)
    val trimmed = line.trim()
    if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) return tail
    if (trimmed.isEmpty() || trimmed.startsWith('|')) return dropHeaderOnlyTable(head)
    if (BARE_MD_MARKER.matches(trimmed)) return head
    return head + closeOpenInlineMarkers(line)
}

private fun isInsideOpenFence(text: String): Boolean {
    var openChar: Char? = null
    var start = 0
    val len = text.length
    while (start < len) {
        val nl = text.indexOf('\n', start).let { if (it < 0) len else it }
        var p = start
        while (p < nl && text[p].isWhitespace()) p++
        if (nl - p >= 3) {
            val c = text[p]
            if ((c == '`' || c == '~') && text[p + 1] == c && text[p + 2] == c) {
                openChar = when (openChar) {
                    null -> c
                    c -> null
                    else -> openChar
                }
            }
        }
        start = nl + 1
    }
    return openChar != null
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

// --- Zero-dependency lenient JSON repair & reader for structured UI blocks ---

internal fun repairLenientJson(raw: String): String {
    val normalized = raw
        .trim()
        .replace('“', '"')
        .replace('”', '"')
        .replace('‘', '\'')
        .replace('’', '\'')
    if (normalized.isEmpty()) return normalized

    // Strip trailing commas before '}' or ']' while respecting string literals.
    val stripped = StringBuilder(normalized.length)
    var inStr = false
    var escaped = false
    var idx = 0
    while (idx < normalized.length) {
        val ch = normalized[idx]
        if (inStr) {
            stripped.append(ch)
            if (escaped) {
                escaped = false
            } else if (ch == '\\') {
                escaped = true
            } else if (ch == '"') {
                inStr = false
            }
            idx++
            continue
        }
        when (ch) {
            '"' -> {
                inStr = true
                stripped.append(ch)
            }
            ',' -> {
                var look = idx + 1
                while (look < normalized.length && normalized[look].isWhitespace()) look++
                if (look < normalized.length && (normalized[look] == '}' || normalized[look] == ']')) {
                    // Skip trailing comma
                } else {
                    stripped.append(ch)
                }
            }
            else -> stripped.append(ch)
        }
        idx++
    }

    // Track unclosed delimiters outside strings and auto-close truncated payloads safely.
    val result = StringBuilder(stripped)
    val stack = ArrayList<Char>()
    inStr = false
    escaped = false
    for (k in 0 until result.length) {
        val ch = result[k]
        if (inStr) {
            if (escaped) escaped = false
            else if (ch == '\\') escaped = true
            else if (ch == '"') inStr = false
        } else {
            when (ch) {
                '"' -> inStr = true
                '{' -> stack += '}'
                '[' -> stack += ']'
                '}', ']' -> if (stack.isNotEmpty() && stack.last() == ch) stack.removeAt(stack.lastIndex)
            }
        }
    }
    if (inStr) {
        if (escaped) result.append('\\')
        result.append('"')
    }
    while (result.isNotEmpty() && (result.last().isWhitespace() || result.last() == ',')) {
        result.deleteCharAt(result.length - 1)
    }
    for (k in stack.indices.reversed()) {
        result.append(stack[k])
    }
    return result.toString()
}

internal class MiniJsonReader(private val input: String) {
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
