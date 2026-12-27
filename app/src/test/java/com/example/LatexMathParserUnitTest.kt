package com.example

import com.nexo.vivigpt.core.common.InlineMathPart
import com.nexo.vivigpt.core.common.MdBlock
import com.nexo.vivigpt.core.common.RichNode
import com.nexo.vivigpt.core.common.RichSegment
import com.nexo.vivigpt.core.common.parseMarkdownBlocks
import com.nexo.vivigpt.core.common.parseRichMessage
import com.nexo.vivigpt.core.common.splitInlineMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LatexMathParserUnitTest {

    @Test
    fun attentionFormulaDisplayBlockStripsDelimitersAndPreservesCommands() {
        val md = """
            \[
            \text{Attention}(Q, K, V) = \text{softmax}\left(\frac{QK^T}{\sqrt{d_k}}\right)V
            \]
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)
        assertEquals(1, blocks.size)
        val math = blocks.first() as MdBlock.MathBlock
        assertTrue(math.isComplete)
        assertEquals(
            """\text{Attention}(Q, K, V) = \text{softmax}\left(\frac{QK^T}{\sqrt{d_k}}\right)V""",
            math.latex,
        )
        assertFalse(math.latex.contains("\\["))
        assertFalse(math.latex.contains("\\]"))
    }

    @Test
    fun inlineMathAndCurrencyGuardsWorkAccurately() {
        val sample = "Q là Query, K là Key và V là Value. Kích thước của Q là \\(n_q \\times d_k\\)."
        val parts = splitInlineMath(sample)
        assertEquals(
            listOf(
                InlineMathPart.Text("Q là Query, K là Key và V là Value. Kích thước của Q là "),
                InlineMathPart.Math("""n_q \times d_k"""),
                InlineMathPart.Text("."),
            ),
            parts,
        )

        val dollarMath = splitInlineMath("Giá trị \$\\frac{a}{b}\$ và \$x_i^2\$ trong cùng dòng.")
        val extracted = dollarMath.filterIsInstance<InlineMathPart.Math>().map { it.latex }
        assertEquals(listOf("""\frac{a}{b}""", """x_i^2"""), extracted)

        // Currency expressions must NOT be treated as inline math.
        val currencySamples = listOf(
            "Giá là \$5.",
            "Khoảng \$10 and \$20 mỗi tháng.",
            "Tầm \$50-\$100 tùy gói.",
            "Chỉ \$3.50 per item thôi.",
            "Giá \\\$x + y\\\$ không phải toán.",
            "Giữ nguyên `\\(a + b\\)` và `\$x^2\$` trong code span.",
        )
        currencySamples.forEach { text ->
            val mathCount = splitInlineMath(text).count { it is InlineMathPart.Math }
            assertEquals("Expected zero math parts for: $text", 0, mathCount)
        }
    }

    @Test
    fun complexFormulaAndDoubleDollarDisplayBlocksParseSeparately() {
        val md = """
            \[\sum_{i=1}^{n} \frac{x_i^2}{\sqrt{1+\alpha_i}}\]

            $$
            \nabla_\theta \mathcal{L}(\theta) = \frac{1}{m} \sum_{i=1}^{m} \nabla_\theta \ell_i(\theta)
            $$
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)
        assertEquals(2, blocks.size)
        val first = blocks[0] as MdBlock.MathBlock
        val second = blocks[1] as MdBlock.MathBlock
        assertEquals("""\sum_{i=1}^{n} \frac{x_i^2}{\sqrt{1+\alpha_i}}""", first.latex)
        assertEquals("""\nabla_\theta \mathcal{L}(\theta) = \frac{1}{m} \sum_{i=1}^{m} \nabla_\theta \ell_i(\theta)""", second.latex)
    }

    @Test
    fun multipleConsecutiveInlineAndDisplayEquationsDoNotMergeOrLoseText() {
        val md = """
            Trước \[a^2 + b^2 = c^2\] giữa \[E = mc^2\] sau.
            Dòng có \(x_1\) và \(y_2\) cùng \(z_3 = x_1 + y_2\).
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)
        assertEquals(
            listOf(
                MdBlock.Paragraph("Trước"),
                MdBlock.MathBlock("a^2 + b^2 = c^2", isComplete = true),
                MdBlock.Paragraph("giữa"),
                MdBlock.MathBlock("E = mc^2", isComplete = true),
                MdBlock.Paragraph("sau.\nDòng có \\(x_1\\) và \\(y_2\\) cùng \\(z_3 = x_1 + y_2\\)."),
            ),
            blocks,
        )

        val lastParagraph = (blocks.last() as MdBlock.Paragraph).text
        val inlineMath = splitInlineMath(lastParagraph).filterIsInstance<InlineMathPart.Math>().map { it.latex }
        assertEquals(listOf("x_1", "y_2", "z_3 = x_1 + y_2"), inlineMath)
    }

    @Test
    fun tableCellsRetainInlineMathDelimitersForTableCellRenderer() {
        val md = """
            | Thành phần | Ký hiệu | Kích thước |
            | --- | :---: | ---: |
            | Query | \(Q\) | \(n_q \times d_k\) |
            | Key | \(K\) | \(n_k \times d_k\) |
            | Value | \(V\) | \(n_v \times d_v\) |
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)
        assertEquals(1, blocks.size)
        val table = blocks.first() as MdBlock.TableBlock
        assertEquals(3, table.rows.size)
        assertEquals(listOf(InlineMathPart.Math("Q")), splitInlineMath(table.rows[0][1]))
        assertEquals(listOf(InlineMathPart.Math("""n_q \times d_k""")), splitInlineMath(table.rows[0][2]))
        assertEquals(listOf(InlineMathPart.Math("K")), splitInlineMath(table.rows[1][1]))
        assertEquals(listOf(InlineMathPart.Math("V")), splitInlineMath(table.rows[2][1]))
    }

    @Test
    fun streamingSuppressesIncompleteDisplayAndInlineMathWithoutHidingCurrency() {
        // Incomplete display math \[ ...
        val partialBracket = "Công thức:\n\\[\n\\frac{QK^T}{\\sqrt{d_k}}"
        val streamingBlocks = parseMarkdownBlocks(partialBracket, isStreaming = true)
        assertEquals(2, streamingBlocks.size)
        assertEquals(MdBlock.Paragraph("Công thức:"), streamingBlocks[0])
        assertFalse((streamingBlocks[1] as MdBlock.MathBlock).isComplete)

        // When NOT streaming, unclosed \[ stays plain paragraph so content isn't lost.
        val finalBlocks = parseMarkdownBlocks(partialBracket, isStreaming = false)
        assertEquals(1, finalBlocks.size)
        assertTrue(finalBlocks.first() is MdBlock.Paragraph)

        // Incomplete display math $$ ...
        val partialDollarBlock = "$$\n\\sum_{i=1}^n x_i"
        val streamingDollarBlocks = parseMarkdownBlocks(partialDollarBlock, isStreaming = true)
        assertEquals(1, streamingDollarBlocks.size)
        assertFalse((streamingDollarBlocks.first() as MdBlock.MathBlock).isComplete)

        // Incomplete inline math \( and $\frac{
        val partialInlineParen = splitInlineMath("""Kích thước là \(n_q \times""", isStreaming = true)
        assertEquals(
            listOf(InlineMathPart.Text("Kích thước là "), InlineMathPart.IncompleteMath),
            partialInlineParen,
        )
        val partialInlineDollar = splitInlineMath("""Tổng là $\frac{a}{""", isStreaming = true)
        assertEquals(
            listOf(InlineMathPart.Text("Tổng là "), InlineMathPart.IncompleteMath),
            partialInlineDollar,
        )

        // Currency tail during streaming must NOT be suppressed as incomplete math.
        val streamingCurrency = splitInlineMath("Giá hiện tại là $50", isStreaming = true)
        assertEquals(listOf(InlineMathPart.Text("Giá hiện tại là $50")), streamingCurrency)
    }

    @Test
    fun fencedCodeBlocksAndRichNodeMathStayIntact() {
        val md = """
            ```latex
            \[x^2 + y^2 = r^2\]
            ```
        """.trimIndent()
        val blocks = parseMarkdownBlocks(md)
        assertEquals(1, blocks.size)
        val code = blocks.first() as MdBlock.CodeBlock
        assertEquals("latex", code.language)
        assertEquals("""\[x^2 + y^2 = r^2\]""", code.code)

        val rich = """
            ```vivigpt-ui
            {"nodes":[{"type":"math","label":"Scaled Dot-Product","expression":"\\frac{QK^T}{\\sqrt{d_k}}"}]}
            ```
        """.trimIndent()
        val uiSegment = parseRichMessage(rich).segments.filterIsInstance<RichSegment.UiBlock>().single()
        val nodes = uiSegment.nodes
        assertEquals(1, nodes.size)
        val mathNode = nodes.first() as RichNode.Math
        assertEquals("Scaled Dot-Product", mathNode.label)
        assertEquals("""\frac{QK^T}{\sqrt{d_k}}""", mathNode.expression)
    }
}
