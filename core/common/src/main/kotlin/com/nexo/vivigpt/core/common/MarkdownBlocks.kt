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
    data object HorizontalRule : MdBlock
}

private val BULLET_REGEX = Regex("""^(\s*)[-*+]\s+(.+)$""")
private val ORDERED_REGEX = Regex("""^(\s*)(\d+[.)])\s+(.+)$""")
private val HEADING_REGEX = Regex("""^(#{1,6})\s+(.+)$""")
private val HR_REGEX = Regex("""^\s*(?:---+|\*\*\*+|___+)\s*$""")
private val TABLE_SEP_CELL_REGEX = Regex("""^:?-{2,}:?$""")
private val MD_IMAGE_LINE_REGEX = Regex("""^!\[([^\]\n]*)\]\((https?://[^\s)\n]+)\)$""")

fun parseMarkdownBlocks(raw: String): List<MdBlock> {
    if (raw.isEmpty()) return emptyList()
    val lines = raw.lines()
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

        // 2. GFM Table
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

        // 3. Standalone Markdown Image (![alt](https://...))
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

        // 4. Horizontal rule (---, ***, ___)
        if (HR_REGEX.matches(trimmed)) {
            flushParagraph()
            result += MdBlock.HorizontalRule
            i++
            continue
        }

        // 4. ATX Heading (# to ######)
        val headingMatch = HEADING_REGEX.matchEntire(trimmed)
        if (headingMatch != null) {
            flushParagraph()
            val level = headingMatch.groupValues[1].length.coerceIn(1, 6)
            val headingText = headingMatch.groupValues[2].trimEnd('#').trim()
            result += MdBlock.Heading(level, headingText)
            i++
            continue
        }

        // 5. Blockquote (> ...)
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

        // 6. Bullet or Ordered List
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

        // 7. Blank line or regular paragraph line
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
