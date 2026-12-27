package com.nexo.vivigpt.core.common

enum class MdTableAlign {
    LEFT,
    CENTER,
    RIGHT,
}

data class MdListItem(
    val marker: String,
    val text: String,
    val nested: Boolean = false,
)

sealed interface MdBlock {
    data class Paragraph(val text: String) : MdBlock
    data class Heading(val level: Int, val text: String) : MdBlock
    data class CodeBlock(val language: String, val code: String) : MdBlock
    data class TableBlock(
        val headers: List<String>,
        val rows: List<List<String>>,
        val alignments: List<MdTableAlign> = emptyList(),
    ) : MdBlock
    data class ListBlock(val items: List<MdListItem>) : MdBlock
    data class QuoteBlock(val text: String) : MdBlock
    data class ImageBlock(val url: String, val alt: String = "") : MdBlock
    data class MathBlock(val latex: String, val isComplete: Boolean = true) : MdBlock
    data object HorizontalRule : MdBlock
}

sealed interface InlineMathPart {
    data class Text(val value: String) : InlineMathPart
    data class Math(val latex: String) : InlineMathPart
    data object IncompleteMath : InlineMathPart
}

private val BULLET_REGEX = Regex("""^(\s*)[-*+]\s+(.+)$""")
private val ORDERED_REGEX = Regex("""^(\s*)(\d+[.)])\s+(.+)$""")
private val HEADING_REGEX = Regex("""^(#{1,6})\s+(.+)$""")
private val HR_REGEX = Regex("""^\s*(?:---+|\*\*\*+|___+)\s*$""")
private val TABLE_SEP_CELL_REGEX = Regex("""^:?-{2,}:?$""")
private val MD_IMAGE_LINE_REGEX = Regex("""^!\[([^\]\n]*)\]\((https?://[^\s)\n]+)\)$""")
private val MATH_OPERATOR_CHARS = setOf('\\', '^', '_', '=', '+', '*', '<', '>', '{', '}')
private val CURRENCY_TAIL_REGEX = Regex("""^\d+(?:[.,]\d+)?(?:\s|[.,;:!?)]|$)""")

fun parseMarkdownBlocks(raw: String, isStreaming: Boolean = false): List<MdBlock> {
    if (raw.isEmpty()) return emptyList()
    val lines = raw.lines().toMutableList()
    val result = mutableListOf<MdBlock>()
    val paragraphBuffer = mutableListOf<String>()
    var i = 0

    fun flushParagraph() {
        if (paragraphBuffer.isNotEmpty()) {
            result += MdBlock.Paragraph(paragraphBuffer.joinToString("\n"))
            paragraphBuffer.clear()
        }
    }

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        // 1. Fenced code block (``` or ~~~)
        if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
            flushParagraph()
            val fence = if (trimmed.startsWith("```")) "```" else "~~~"
            val lang = trimmed.removePrefix(fence).trim()
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith(fence)) {
                codeLines += lines[i]
                i++
            }
            result += MdBlock.CodeBlock(lang, codeLines.joinToString("\n"))
            i++
            continue
        }

        // 2. Display math block (\[ ... \] or $$ ... $$)
        val openMath = findFirstDisplayMathOpen(line)
        if (openMath != null) {
            val openDelim = openMath.delim
            val closeDelim = if (openDelim == "$$") "$$" else "\\]"
            val before = line.substring(0, openMath.startIndex)
            val afterOpen = line.substring(openMath.startIndex + openDelim.length)
            val closeInSameLine = findDisplayMathClose(afterOpen, closeDelim)
            if (closeInSameLine >= 0) {
                val latex = afterOpen.substring(0, closeInSameLine).trim()
                val trailing = afterOpen.substring(closeInSameLine + closeDelim.length)
                if (before.isNotBlank()) {
                    paragraphBuffer += before.trimEnd()
                }
                flushParagraph()
                if (latex.isNotEmpty()) {
                    result += MdBlock.MathBlock(latex = latex, isComplete = true)
                }
                if (trailing.isNotBlank()) {
                    lines[i] = trailing.trimStart()
                    continue
                }
                i++
                continue
            } else if (before.isBlank()) {
                val mathLines = mutableListOf<String>()
                if (afterOpen.isNotBlank()) mathLines += afterOpen
                var scan = i + 1
                var foundClose = false
                var trailing = ""
                while (scan < lines.size) {
                    val cIdx = findDisplayMathClose(lines[scan], closeDelim)
                    if (cIdx >= 0) {
                        val beforeClose = lines[scan].substring(0, cIdx)
                        if (beforeClose.isNotBlank()) mathLines += beforeClose
                        trailing = lines[scan].substring(cIdx + closeDelim.length)
                        foundClose = true
                        break
                    } else {
                        mathLines += lines[scan]
                        scan++
                    }
                }
                if (foundClose) {
                    flushParagraph()
                    val latex = mathLines.joinToString("\n").trim()
                    if (latex.isNotEmpty()) {
                        result += MdBlock.MathBlock(latex = latex, isComplete = true)
                    }
                    if (trailing.isNotBlank()) {
                        lines[scan] = trailing.trimStart()
                        i = scan
                    } else {
                        i = scan + 1
                    }
                    continue
                } else if (isStreaming) {
                    flushParagraph()
                    result += MdBlock.MathBlock(latex = mathLines.joinToString("\n").trim(), isComplete = false)
                    break
                }
            }
        }

        // 3. GFM Table
        if (trimmed.startsWith("|") && i + 1 < lines.size && isTableSeparator(lines[i + 1])) {
            flushParagraph()
            val headers = splitTableRow(trimmed)
            val alignments = parseTableAlignments(lines[i + 1], headers.size)
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size) {
                val rowTrimmed = lines[i].trim()
                if (!rowTrimmed.startsWith("|") || isTableSeparator(rowTrimmed)) break
                rows += splitTableRow(rowTrimmed)
                i++
            }
            result += MdBlock.TableBlock(headers = headers, rows = rows, alignments = alignments)
            continue
        }

        // 4. Standalone Markdown Image (![alt](https://...))
        val imageMatch = MD_IMAGE_LINE_REGEX.matchEntire(trimmed)
        if (imageMatch != null) {
            val safeUrl = sanitizeHttpUrl(imageMatch.groupValues[2])
            if (safeUrl != null) {
                flushParagraph()
                result += MdBlock.ImageBlock(url = safeUrl, alt = imageMatch.groupValues[1].trim())
                i++
                continue
            }
        }

        // 5. Horizontal rule (---, ***, ___)
        if (HR_REGEX.matches(trimmed)) {
            flushParagraph()
            result += MdBlock.HorizontalRule
            i++
            continue
        }

        // 6. ATX Heading (# to ######)
        val headingMatch = HEADING_REGEX.matchEntire(trimmed)
        if (headingMatch != null) {
            flushParagraph()
            val level = headingMatch.groupValues[1].length.coerceIn(1, 6)
            val headingText = headingMatch.groupValues[2].trimEnd('#').trim()
            result += MdBlock.Heading(level, headingText)
            i++
            continue
        }

        // 7. Blockquote (> ...)
        if (trimmed.startsWith(">")) {
            flushParagraph()
            val quoteLines = mutableListOf<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                quoteLines += lines[i].trim().removePrefix(">").trimStart()
                i++
            }
            val joined = quoteLines.joinToString("\n").trim()
            if (joined.isNotEmpty()) {
                result += MdBlock.QuoteBlock(joined)
            }
            continue
        }

        // 8. Bullet or Ordered List
        val firstListItem = parseListLine(line)
        if (firstListItem != null) {
            flushParagraph()
            val items = mutableListOf(firstListItem)
            i++
            while (i < lines.size) {
                val nextLine = lines[i]
                val parsed = parseListLine(nextLine)
                if (parsed != null) {
                    items += parsed
                    i++
                } else if (nextLine.isBlank() && i + 1 < lines.size && parseListLine(lines[i + 1]) != null) {
                    i++
                } else {
                    break
                }
            }
            result += MdBlock.ListBlock(items)
            continue
        }

        // 9. Blank line or regular paragraph line
        if (trimmed.isEmpty()) {
            flushParagraph()
        } else {
            paragraphBuffer += line
        }
        i++
    }
    flushParagraph()
    return result
}

private data class DisplayMathOpen(val startIndex: Int, val delim: String)

private fun findFirstDisplayMathOpen(line: String): DisplayMathOpen? {
    var i = 0
    var inBacktick = false
    while (i < line.length - 1) {
        val ch = line[i]
        if (ch == '`' && !isEscapedAt(line, i)) {
            inBacktick = !inBacktick
            i++
            continue
        }
        if (!inBacktick) {
            if (ch == '\\' && line[i + 1] == '[' && !isEscapedAt(line, i)) {
                return DisplayMathOpen(i, "\\[")
            }
            if (ch == '$' && line[i + 1] == '$' && !isEscapedAt(line, i)) {
                return DisplayMathOpen(i, "$$")
            }
        }
        i++
    }
    return null
}

private fun findDisplayMathClose(line: String, closeDelim: String): Int {
    var i = 0
    while (i <= line.length - closeDelim.length) {
        if (line.startsWith(closeDelim, i) && !isEscapedAt(line, i)) {
            return i
        }
        i++
    }
    return -1
}

internal fun isEscapedAt(text: String, index: Int): Boolean {
    var backslashes = 0
    var cursor = index - 1
    while (cursor >= 0 && text[cursor] == '\\') {
        backslashes++
        cursor--
    }
    return (backslashes % 2) == 1
}

/**
 * Splits inline text into plain text segments, complete inline math segments
 * (`\(...\)` or `$...$`), and incomplete streaming math tails while preserving
 * backtick code spans and ignoring currency symbols like `$5` or `$10 and $20`.
 */
fun splitInlineMath(text: String, isStreaming: Boolean = false): List<InlineMathPart> {
    if (text.isEmpty() || ('$' !in text && "\\(" !in text)) {
        return listOf(InlineMathPart.Text(text))
    }
    val out = mutableListOf<InlineMathPart>()
    val plain = StringBuilder()
    var i = 0

    fun flushPlain() {
        if (plain.isNotEmpty()) {
            out += InlineMathPart.Text(plain.toString())
            plain.clear()
        }
    }

    while (i < text.length) {
        val ch = text[i]
        // Preserve inline code spans verbatim so math delimiters inside `...` are ignored.
        if (ch == '`' && !isEscapedAt(text, i)) {
            val closeTick = findClosingBacktick(text, i + 1)
            if (closeTick > i) {
                plain.append(text, i, closeTick + 1)
                i = closeTick + 1
                continue
            }
        }
        // \( ... \) inline math
        if (ch == '\\' && i + 1 < text.length && text[i + 1] == '(' && !isEscapedAt(text, i)) {
            val closeIdx = findInlineParenMathClose(text, i + 2)
            if (closeIdx >= 0) {
                val inner = text.substring(i + 2, closeIdx).trim()
                if (inner.isNotEmpty()) {
                    flushPlain()
                    out += InlineMathPart.Math(inner)
                    i = closeIdx + 2
                    continue
                }
            } else if (isStreaming) {
                flushPlain()
                out += InlineMathPart.IncompleteMath
                return out
            }
        }
        // $ ... $ inline math (with strict currency guards)
        if (ch == '$' && !isEscapedAt(text, i)) {
            val prevIsDollar = i > 0 && text[i - 1] == '$'
            val next = text.getOrNull(i + 1)
            if (!prevIsDollar && next != null && next != '$' && !next.isWhitespace()) {
                val closeIdx = findInlineDollarMathClose(text, i + 1)
                if (closeIdx > i + 1) {
                    val inner = text.substring(i + 1, closeIdx)
                    if (isValidInlineDollarMath(inner, text.getOrNull(closeIdx + 1))) {
                        flushPlain()
                        out += InlineMathPart.Math(inner.trim())
                        i = closeIdx + 1
                        continue
                    }
                } else if (isStreaming && isLikelyIncompleteDollarMath(text.substring(i + 1))) {
                    flushPlain()
                    out += InlineMathPart.IncompleteMath
                    return out
                }
            }
        }
        plain.append(ch)
        i++
    }
    flushPlain()
    return out
}

private fun findClosingBacktick(text: String, start: Int): Int {
    var i = start
    while (i < text.length) {
        if (text[i] == '\n') return -1
        if (text[i] == '`' && !isEscapedAt(text, i)) return i
        i++
    }
    return -1
}

private fun findInlineParenMathClose(text: String, start: Int): Int {
    var i = start
    while (i < text.length - 1) {
        if (text[i] == '\n' && text[i + 1] == '\n') return -1
        if (text[i] == '\\' && text[i + 1] == ')' && !isEscapedAt(text, i)) return i
        i++
    }
    return -1
}

private fun findInlineDollarMathClose(text: String, start: Int): Int {
    var i = start
    while (i < text.length) {
        val ch = text[i]
        if (ch == '\n' && i + 1 < text.length && text[i + 1] == '\n') return -1
        if (ch == '$' && !isEscapedAt(text, i)) {
            val prev = text[i - 1]
            val next = text.getOrNull(i + 1)
            if (prev.isWhitespace() || next == '$') return -1
            return i
        }
        i++
    }
    return -1
}

private fun isValidInlineDollarMath(inner: String, charAfterClose: Char?): Boolean {
    if (inner.isBlank()) return false
    if (inner.first().isWhitespace() || inner.last().isWhitespace()) return false
    if (charAfterClose != null && charAfterClose.isDigit()) return false
    val hasMathCue = inner.any { it in MATH_OPERATOR_CHARS }
    if (inner.first().isDigit()) {
        if (!hasMathCue) return false
        if (inner.any { it.isLetter() } && '\\' !in inner && '^' !in inner && '_' !in inner && '=' !in inner) {
            return false
        }
    }
    // Reject prose spans such as "$50 and $100" or "$3.50 per item"
    if (!hasMathCue && inner.any { it.isWhitespace() } && inner.length > 8) {
        return false
    }
    return true
}

private fun isLikelyIncompleteDollarMath(tail: String): Boolean {
    if (tail.isEmpty() || tail.first().isWhitespace()) return false
    if (CURRENCY_TAIL_REGEX.containsMatchIn(tail)) return false
    return tail.startsWith("\\") || tail.any { it in MATH_OPERATOR_CHARS }
}

private fun parseListLine(line: String): MdListItem? {
    BULLET_REGEX.matchEntire(line)?.let { m ->
        val indent = m.groupValues[1]
        val content = m.groupValues[2].trim()
        val nested = indent.length >= 2 || '\t' in indent
        return MdListItem(marker = if (nested) "◦" else "•", text = content, nested = nested)
    }
    ORDERED_REGEX.matchEntire(line)?.let { m ->
        val indent = m.groupValues[1]
        val num = m.groupValues[2]
        val content = m.groupValues[3].trim()
        val nested = indent.length >= 2 || '\t' in indent
        return MdListItem(marker = num, text = content, nested = nested)
    }
    return null
}

fun isTableSeparator(line: String): Boolean {
    val trimmed = line.trim()
    if (!trimmed.startsWith("|")) return false
    val cells = splitTableRow(trimmed)
    return cells.isNotEmpty() && cells.all { cell ->
        val c = cell.replace(" ", "")
        c.isNotEmpty() && TABLE_SEP_CELL_REGEX.matches(c)
    }
}

fun parseTableAlignments(line: String, expectedCols: Int): List<MdTableAlign> {
    val cells = splitTableRow(line)
    return List(expectedCols) { idx ->
        val cell = cells.getOrNull(idx)?.replace(" ", "").orEmpty()
        when {
            cell.startsWith(":") && cell.endsWith(":") -> MdTableAlign.CENTER
            cell.endsWith(":") -> MdTableAlign.RIGHT
            else -> MdTableAlign.LEFT
        }
    }
}

fun splitTableRow(row: String): List<String> {
    val stripped = row.trim().removePrefix("|").let {
        if (it.endsWith("|") && !it.endsWith("\\|")) it.dropLast(1) else it
    }
    val cells = mutableListOf<String>()
    val current = StringBuilder()
    var i = 0
    while (i < stripped.length) {
        val ch = stripped[i]
        if (ch == '\\' && i + 1 < stripped.length && stripped[i + 1] == '|') {
            current.append('|')
            i += 2
        } else if (ch == '|') {
            cells += current.toString().trim()
            current.clear()
            i++
        } else {
            current.append(ch)
            i++
        }
    }
    cells += current.toString().trim()
    return cells
}
