package com.nexo.vivigpt.core.common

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
