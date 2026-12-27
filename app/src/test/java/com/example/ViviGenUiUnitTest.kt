package com.example

import com.nexo.vivigpt.core.common.MdBlock
import com.nexo.vivigpt.core.common.ReactiveFormulaEvaluator
import com.nexo.vivigpt.core.common.RichNode
import com.nexo.vivigpt.core.common.RichSegment
import com.nexo.vivigpt.core.common.UiAction
import com.nexo.vivigpt.core.common.parseMarkdownBlocks
import com.nexo.vivigpt.core.common.parseRichMessage
import com.nexo.vivigpt.core.common.sanitizeHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ViviGenUiUnitTest {

    @Test
    fun parseAllNewTextLayoutDataMediaInteractiveSpecializedComponents() {
        val raw = """
            Intro markdown paragraph.

            ```vivigpt-ui
            {
              "version": 2,
              "nodes": [
                {"type":"badge","text":"Beta","tone":"success"},
                {"type":"caption","text":"Verified figures","align":"center"},
                {"type":"math","expression":"E = mc^2","label":"Energy"},
                {
                  "type":"card","title":"Overview","subtitle":"Nested layout",
                  "children":[
                    {"type":"row","children":[
                      {"type":"badge","text":"A","tone":"info"},
                      {"type":"badge","text":"B","tone":"warning"}
                    ]},
                    {"type":"grid","columns":2,"children":[
                      {"type":"box","tone":"info","children":[{"type":"caption","text":"Box 1"}]},
                      {"type":"stack","children":[{"type":"caption","text":"Layer"}]}
                    ]},
                    {"type":"column","children":[{"type":"caption","text":"Col item"}]},
                    {"type":"carousel","title":"Cards","children":[{"type":"card","title":"Slide 1"}]},
                    {"type":"popover","trigger":"Info","title":"Detail","body":"Popover text"},
                    {"type":"reveal","title":"Spoiler","children":[{"type":"caption","text":"Hidden"}]}
                  ]
                },
                {
                  "type":"chart","title":"Growth","kind":"area","unit":"%",
                  "showLegend":true,"minY":0,"maxY":100,
                  "series":[
                    {"name":"Web","color":"#7C3AED","points":[{"label":"Q1","value":20},{"label":"Q2","value":45}]},
                    {"name":"App","points":[{"label":"Q1","value":30},{"label":"Q2","value":55}]}
                  ]
                },
                {
                  "type":"pie_chart","title":"Share","donut":true,"unit":"%",
                  "slices":[{"label":"Android","value":65},{"label":"iOS","value":35}]
                },
                {"type":"progress","label":"Upload","value":72,"max":100,"kind":"linear","unit":"%"},
                {"type":"image","url":"https://example.com/pic.png","alt":"Sample","aspectRatio":1.5},
                {"type":"image_gallery","title":"Gallery","items":[{"url":"https://example.com/1.png","alt":"One"},{"url":"javascript:alert(1)","alt":"Bad"}]},
                {"type":"video","url":"https://example.com/video.mp4","title":"Demo","duration":"1:20"},
                {"type":"code_block","language":"kotlin","title":"Main.kt","code":"fun main() = println(1)"},
                {"type":"citation","title":"Docs","url":"https://example.com/docs","snippet":"Summary","index":1},
                {"type":"entity_link","label":"Kotlin","entityType":"product","prompt":"Explain Kotlin"},
                {"type":"file_reference","name":"App.kt","path":"src/App.kt","line":42,"language":"kotlin","snippet":"class App"}
              ]
            }
            ```

            Outro markdown.
        """.trimIndent()

        val parsed = parseRichMessage(raw, live = false)
        assertEquals(3, parsed.segments.size)
        assertTrue(parsed.segments[0] is RichSegment.Markdown)
        assertTrue(parsed.segments[2] is RichSegment.Markdown)

        val nodes = (parsed.segments[1] as RichSegment.UiBlock).nodes
        assertEquals(14, nodes.size)
        assertTrue(nodes[0] is RichNode.Badge)
        assertTrue(nodes[1] is RichNode.Caption)
        assertTrue(nodes[2] is RichNode.Math)

        val card = nodes[3] as RichNode.Card
        assertEquals(6, card.children.size)
        assertTrue(card.children[0] is RichNode.Row)
        assertTrue(card.children[1] is RichNode.Grid)
        assertTrue(card.children[2] is RichNode.Column)
        assertTrue(card.children[3] is RichNode.Carousel)
        assertTrue(card.children[4] is RichNode.Popover)
        assertTrue(card.children[5] is RichNode.Reveal)

        val chart = nodes[4] as RichNode.Chart
        assertEquals("area", chart.kind)
        assertEquals(2, chart.series.size)
        assertEquals("#7C3AED", chart.series[0].colorHex)
        assertEquals(0.0, chart.minY ?: -1.0, 0.001)
        assertEquals(100.0, chart.maxY ?: -1.0, 0.001)

        val pie = nodes[5] as RichNode.PieChart
        assertEquals(2, pie.slices.size)
        assertTrue(pie.donut)

        val progress = nodes[6] as RichNode.Progress
        assertEquals(72.0, progress.value, 0.001)

        assertTrue(nodes[7] is RichNode.Image)
        val gallery = nodes[8] as RichNode.ImageGallery
        assertEquals(1, gallery.items.size) // javascript: URL was rejected!
        assertTrue(nodes[9] is RichNode.Video)
        assertTrue(nodes[10] is RichNode.CodeBlock)
        assertTrue(nodes[11] is RichNode.Citation)
        assertTrue(nodes[12] is RichNode.EntityLink)
        val fileRef = nodes[13] as RichNode.FileReference
        assertEquals(42, fileRef.line)
    }

    @Test
    fun parseInteractiveFormAndRejectUnsafeActions() {
        val raw = """
            ```vivigpt-ui
            {
              "type":"form","id":"trip","title":"Plan trip","submitLabel":"Plan","promptPrefix":"Trip details:",
              "children":[
                {"type":"text_input","id":"city","label":"City","required":true},
                {"type":"textarea","id":"notes","label":"Notes"},
                {"type":"checkbox","id":"budget","label":"Low budget","checked":true},
                {"type":"radio_group","id":"pace","label":"Pace","options":["Slow","Fast"],"selected":"Slow"},
                {"type":"select","id":"season","label":"Season","options":[{"label":"Spring","value":"spring"},{"label":"Fall","value":"fall"}]},
                {"type":"slider","id":"days","label":"Days","min":1,"max":14,"step":1,"value":5,"unit":"days"},
                {"type":"date_picker","id":"start","label":"Start date"},
                {"type":"button","id":"safe_btn","label":"Ask","action":{"type":"send_prompt","prompt":"Suggest hotels"}},
                {"type":"button","id":"bad_js","label":"Evil","action":{"type":"eval","code":"alert(1)"}},
                {"type":"button","id":"bad_url","label":"File","action":{"type":"open_url","url":"file:///etc/passwd"}}
              ]
            }
            ```
        """.trimIndent()

        val parsed = parseRichMessage(raw, live = false)
        val form = (parsed.segments.single() as RichSegment.UiBlock).nodes.single() as RichNode.Form
        assertEquals("trip", form.id)
        assertEquals(10, form.children.size)

        val safeBtn = form.children[7] as RichNode.Button
        assertTrue(safeBtn.action is UiAction.SendPrompt)

        val badJs = form.children[8] as RichNode.Button
        assertNull(badJs.action)

        val badUrl = form.children[9] as RichNode.Button
        assertNull(badUrl.action)
    }

    @Test
    fun streamingIncompleteJsonShowsSkeletonAndMalformedOrUnsupportedSkipped() {
        val streaming = "Before block.\n\n```vivigpt-ui\n{\"type\":\"chart\",\"title\":\"Half"
        val liveParsed = parseRichMessage(streaming, live = true)
        assertEquals(2, liveParsed.segments.size)
        assertTrue(liveParsed.segments[0] is RichSegment.Markdown)
        assertTrue(liveParsed.segments[1] is RichSegment.UiSkeleton)
        val skeleton = liveParsed.segments[1] as RichSegment.UiSkeleton
        assertEquals("chart", skeleton.typeHint)
        assertEquals("Half", skeleton.titleHint)
        assertFalse(liveParsed.cleanMarkdown.contains("vivigpt-ui"))
        assertFalse(liveParsed.cleanMarkdown.contains("Half"))

        val mixedBad = """
            Text before.

            ```vivigpt-ui
            {"nodes":[
              {"type":"unknown_widget","foo":"bar"},
              {"type":"badge","text":"Valid"}
            ]}
            ```

            ```vivigpt-ui
            {not valid json at all
            ```
        """.trimIndent()
        val parsed = parseRichMessage(mixedBad, live = false)
        val uiBlocks = parsed.segments.filterIsInstance<RichSegment.UiBlock>()
        assertEquals(1, uiBlocks.size)
        assertEquals(1, uiBlocks[0].nodes.size)
        assertTrue(uiBlocks[0].nodes[0] is RichNode.Badge)
    }

    @Test
    fun sanitizeHttpUrlAllowsOnlyHttpAndHttpsWithoutUserInfo() {
        assertNotNull(sanitizeHttpUrl("https://example.com/a?b=1"))
        assertNotNull(sanitizeHttpUrl("http://example.org/img.png"))
        assertNull(sanitizeHttpUrl("javascript:alert(1)"))
        assertNull(sanitizeHttpUrl("file:///sdcard/secret"))
        assertNull(sanitizeHttpUrl("content://media/1"))
        assertNull(sanitizeHttpUrl("https://user:pass@example.com/"))
        assertNull(sanitizeHttpUrl("not a url"))
    }

    @Test
    fun parseLayoutWithTextHeadingAndMarkdownImageBlock() {
        val raw = """
            Intro text.

            ![Preview Chart](https://example.com/chart.png)

            ```genui
            {
              "type":"card",
              "title":"Summary",
              "children":[
                {"type":"heading","text":"Key Findings","level":2},
                {"type":"text","text":"Revenue grew **24%** QoQ."}
              ]
            }
            ```
        """.trimIndent()

        val parsed = parseRichMessage(raw, live = false)
        assertEquals(2, parsed.segments.size)
        val mdSegment = parsed.segments[0] as RichSegment.Markdown
        val mdBlocks = parseMarkdownBlocks(mdSegment.text)
        assertTrue(mdBlocks[1] is MdBlock.ImageBlock)
        val img = mdBlocks[1] as MdBlock.ImageBlock
        assertEquals("https://example.com/chart.png", img.url)
        assertEquals("Preview Chart", img.alt)

        val card = (parsed.segments[1] as RichSegment.UiBlock).nodes.single() as RichNode.Card
        assertEquals(2, card.children.size)
        assertTrue(card.children[0] is RichNode.Heading)
        assertTrue(card.children[1] is RichNode.RichText)
    }

    @Test
    fun parseAllGenUiV2NodesExtendedChartsAndLenientJsonRepair() {
        val raw = """
            ```vivigpt-ui
            {
              "version": 2,
              "nodes": [
                {"type":"quiz","id":"q1","title":"Kotlin Quiz","questions":[{"id":"1","prompt":"Val is?","options":["Immutable","Mutable"],"correctIndex":0,"explanation":"val is read-only"},]},
                {"type":"flashcard_deck","id":"fd1","title":"Terms","cards":[{"id":"c1","front":"RAII","back":"Resource Acquisition Is Initialization","hint":"C++"}]},
                {"type":"timeline","title":"History","items":[{"date":"2016","title":"Kotlin 1.0","status":"done"},{"date":"2026","title":"ViviGPT"}]},
                {"type":"tabs","id":"t1","tabs":[{"label":"Code","children":[{"type":"badge","text":"Clean"}]},{"label":"Notes","children":[{"type":"caption","text":"Fast"}]}]},
                {"type":"diff_view","title":"Patch","filename":"Main.kt","before":"val a = 1","after":"val a = 2"},
                {"type":"checklist","id":"cl1","title":"Launch","items":[{"id":"i1","text":"Tests","done":true},{"id":"i2","text":"Build"}]},
                {"type":"quote_card","quote":"Simplicity is prerequisite for reliability.","author":"Dijkstra","tone":"highlight"},
                {"type":"bento_grid","title":"Summary","items":[{"title":"Latency","value":"120ms","span":2,"tone":"success"},{"title":"Cache","value":"88%"}]},
                {"type":"entity_card","name":"Gemini 2.5 Pro","subtitle":"Reasoning","badge":"BYOK","rating":"9.6","tags":["Long Context","Vision"],"specs":[["Context","1M"]]},
                {"type":"reactive_calc","id":"rc1","title":"Compound","inputs":[{"type":"slider","id":"principal","label":"Principal","min":100,"max":1000,"value":500}],"outputs":[{"label":"Total","formula":"principal * 1.1","format":"currency","unit":"$"}]},
                {"type":"chart","title":"Scatter","kind":"scatter","scatterPoints":[{"label":"A","x":1.0,"y":2.0},{"label":"B","x":3.0,"y":5.0}]},
                {"type":"chart","title":"Heatmap","kind":"heatmap","columns":["M","T"],"heatmapRows":[{"label":"W1","values":[0.2,0.9]}]},
                {"type":"chart","title":"Gauge","kind":"gauge","gaugeValue":78.0,"minY":0.0,"maxY":100.0,"unit":"%"},
                {"type":"chart","title":"Composed","kind":"composed","series":[{"name":"Rev","points":[{"label":"Jan","value":10},{"label":"Feb","value":20}]},{"name":"Margin","points":[{"label":"Jan","value":4},{"label":"Feb","value":9}]}]}
              ]
            }
            ```
        """.trimIndent()

        val parsed = parseRichMessage(raw, live = false)
        val nodes = (parsed.segments.single() as RichSegment.UiBlock).nodes
        assertEquals(14, nodes.size)
        assertTrue(nodes[0] is RichNode.Quiz)
        assertTrue(nodes[1] is RichNode.FlashcardDeck)
        assertTrue(nodes[2] is RichNode.Timeline)
        assertTrue(nodes[3] is RichNode.Tabs)
        assertTrue(nodes[4] is RichNode.DiffView)
        assertTrue(nodes[5] is RichNode.Checklist)
        assertTrue(nodes[6] is RichNode.QuoteCard)
        assertTrue(nodes[7] is RichNode.BentoGrid)
        assertTrue(nodes[8] is RichNode.EntityCard)
        assertTrue(nodes[9] is RichNode.ReactiveCalc)
        assertEquals("scatter", (nodes[10] as RichNode.Chart).kind)
        assertEquals("heatmap", (nodes[11] as RichNode.Chart).kind)
        assertEquals("gauge", (nodes[12] as RichNode.Chart).kind)
        assertEquals("composed", (nodes[13] as RichNode.Chart).kind)
    }

    @Test
    fun reactiveFormulaEvaluatorEvaluatesSafeMathAndRejectsUnsafeInputs() {
        val vars = mapOf("loan" to 1000.0, "rate" to 0.05, "months" to 12.0)
        assertEquals(50.0, ReactiveFormulaEvaluator.evaluate("loan * rate", vars), 0.0001)
        assertEquals(12.0, ReactiveFormulaEvaluator.evaluate("clamp(months, 1, 24)", vars), 0.0001)
        assertEquals(8.0, ReactiveFormulaEvaluator.evaluate("2 ^ 3", vars), 0.0001)
        assertEquals(3.14, ReactiveFormulaEvaluator.evaluate("round(3.14159, 2)", emptyMap()), 0.0001)
        assertEquals(4.0, ReactiveFormulaEvaluator.evaluate("sqrt(16)", emptyMap()), 0.0001)
        assertEquals(10.0, ReactiveFormulaEvaluator.evaluate("ifgt(months, 6, 10, 2)", vars), 0.0001)
        assertEquals(0.0, ReactiveFormulaEvaluator.evaluate("loan / 0", vars), 0.0001)
        assertEquals(0.0, ReactiveFormulaEvaluator.evaluate("eval(1+1)", vars), 0.0001)
    }
}
