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

    @Test
    fun keyedNodesReportRendersAllSupportedComponentsInOrder() {
        val raw = """
            ```vivigpt-ui
            {
              "nodes": [
                {"heading": {"text": "Báo cáo phân tích", "level": 1}},
                {"text": {"text": "Tóm tắt kết quả quý 4.", "tone": "neutral"}},
                {"badge": {"text": "Đã kiểm chứng", "tone": "success"}},
                {
                  "card": {
                    "title": "Tổng quan",
                    "subtitle": "Cấu trúc lồng nhau",
                    "children": [
                      {
                        "grid": {
                          "columns": 2,
                          "children": [
                            {"badge": {"text": "Web", "tone": "info"}},
                            {"badge": {"text": "App", "tone": "warning"}}
                          ]
                        }
                      }
                    ]
                  }
                },
                {
                  "metrics": {
                    "title": "Chỉ số nổi bật",
                    "items": [
                      {"label": "Doanh thu", "value": "12 tỷ", "delta": "+18%", "sparkline": [8, 9, 10, 12]},
                      {"label": "Người dùng", "value": 45000, "delta": "+12%"}
                    ]
                  }
                },
                {
                  "table": {
                    "title": "Bảng chi tiết",
                    "columns": ["Kênh", "Tỷ trọng", "Doanh thu"],
                    "rows": [["Web", "60%", 7], ["App", "40%", 5]]
                  }
                },
                {
                  "chart": {
                    "title": "Tăng trưởng theo quý",
                    "kind": "bar",
                    "unit": "tỷ",
                    "caption": "Đơn vị: tỷ VND",
                    "series": [
                      {"name": "2026", "color": "#4F46E5", "points": [{"label": "Q1", "value": 6}, {"label": "Q2", "value": 9}, {"label": "Q3", "value": 10}, {"label": "Q4", "value": 12}]}
                    ]
                  }
                },
                {
                  "pie_chart": {
                    "title": "Cơ cấu doanh thu",
                    "unit": "%",
                    "donut": false,
                    "slices": [
                      {"label": "Web", "value": 60, "color": "#06B6D4"},
                      {"label": "App", "value": 40, "color": "#7C3AED"}
                    ]
                  }
                },
                {
                  "image_gallery": {
                    "title": "Hình minh họa",
                    "items": [
                      {"url": "https://example.com/a.png", "alt": "Chart A", "caption": "Q4"},
                      {"url": "javascript:alert(1)", "alt": "Unsafe"}
                    ]
                  }
                },
                {
                  "expandable_list": {
                    "title": "Câu hỏi thường gặp",
                    "items": [
                      {"title": "Nguồn dữ liệu?", "body": "Báo cáo nội bộ quý 4.", "open": true},
                      {"title": "Chu kỳ cập nhật?", "body": "Hàng tháng."}
                    ]
                  }
                },
                {
                  "links": {
                    "title": "Tài liệu tham khảo",
                    "items": [
                      {"title": "Báo cáo gốc", "url": "https://example.com/report", "snippet": "Chi tiết số liệu"},
                      {"title": "Bad link", "url": "file:///etc/passwd"}
                    ]
                  }
                },
                {"callout": {"title": "Kết luận", "body": "Tăng trưởng ổn định.", "tone": "success"}},
                {"divider": {}}
              ]
            }
            ```
        """.trimIndent()

        val parsed = parseRichMessage(raw, live = false)
        assertEquals(1, parsed.segments.size)
        val nodes = (parsed.segments.single() as RichSegment.UiBlock).nodes
        assertEquals(13, nodes.size)

        val heading = nodes[0] as RichNode.Heading
        assertEquals("Báo cáo phân tích", heading.text)
        assertEquals(1, heading.level)
        assertTrue(nodes[1] is RichNode.RichText)
        assertTrue(nodes[2] is RichNode.Badge)

        val card = nodes[3] as RichNode.Card
        val grid = card.children.single() as RichNode.Grid
        assertEquals(2, grid.columns)
        assertEquals(2, grid.children.size)

        val metrics = nodes[4] as RichNode.Metrics
        assertEquals("Chỉ số nổi bật", metrics.title)
        assertEquals(2, metrics.items.size)
        assertEquals("45000", metrics.items[1].value)
        assertEquals(listOf(8.0, 9.0, 10.0, 12.0), metrics.items[0].sparkline)

        val table = nodes[5] as RichNode.Table
        assertEquals("Bảng chi tiết", table.title)
        assertEquals(listOf("Kênh", "Tỷ trọng", "Doanh thu"), table.columns)
        assertEquals(listOf(listOf("Web", "60%", "7"), listOf("App", "40%", "5")), table.rows)

        val chart = nodes[6] as RichNode.Chart
        assertEquals("bar", chart.kind)
        assertEquals("tỷ", chart.unit)
        assertEquals("Đơn vị: tỷ VND", chart.caption)
        assertEquals(4, chart.series.single().points.size)
        assertEquals("#4F46E5", chart.series.single().colorHex)

        val pie = nodes[7] as RichNode.PieChart
        assertFalse(pie.donut)
        assertEquals("%", pie.unit)
        assertEquals(2, pie.slices.size)
        assertEquals(60.0, pie.slices[0].value, 0.001)

        val gallery = nodes[8] as RichNode.ImageGallery
        assertEquals(1, gallery.items.size)

        val expandable = nodes[9] as RichNode.Card
        assertEquals("Câu hỏi thường gặp", expandable.title)
        assertEquals(2, expandable.children.size)
        assertTrue((expandable.children[0] as RichNode.Details).open)

        val links = nodes[10] as RichNode.Card
        assertEquals("Tài liệu tham khảo", links.title)
        assertEquals(1, links.children.size)
        assertEquals("https://example.com/report", (links.children[0] as RichNode.Citation).url)

        val callout = nodes[11] as RichNode.Callout
        assertEquals("success", callout.tone)
        assertTrue(nodes[12] is RichNode.Divider)
    }

    @Test
    fun mixedTypeAndKeyedNodesPreserveOrderAndIsolateInvalidEntries() {
        val raw = """
            ```vivigpt-ui
            {
              "nodes": [
                {"heading": {"text": "Top", "level": "1"}},
                {"unknown_component": {"foo": "bar"}},
                {"metrics": 123},
                {"heading": {"text": {"badObject": true}}},
                {"metrics": {"title": "Empty", "items": []}},
                {"type": "badge", "text": "Middle", "tone": "info"},
                {"divider": true},
                {"callout": {"title": "Bottom", "body": "Kept safely", "tone": "warning"}}
              ]
            }
            ```
        """.trimIndent()

        val parsed = parseRichMessage(raw, live = false)
        val nodes = (parsed.segments.single() as RichSegment.UiBlock).nodes
        assertEquals(4, nodes.size)
        val first = nodes[0] as RichNode.Heading
        assertEquals("Top", first.text)
        assertEquals(1, first.level)
        assertEquals("Middle", (nodes[1] as RichNode.Badge).text)
        assertTrue(nodes[2] is RichNode.Divider)
        assertEquals("Bottom", (nodes[3] as RichNode.Callout).title)
    }

    @Test
    fun regularJsonCodeBlockAndMalformedUiJsonPreserveOriginalContent() {
        val raw = """
            Regular text.

            ```json
            {"heading": {"text": "Not a Rich UI block", "level": 1}}
            ```

            ```vivigpt-ui
            {not valid json at all :::
            ```
        """.trimIndent()

        val parsed = parseRichMessage(raw, live = false)
        assertTrue(parsed.segments.none { it is RichSegment.UiBlock })
        val md = parsed.segments.filterIsInstance<RichSegment.Markdown>().joinToString("\n") { it.text }
        assertTrue(md.contains("```json"))
        assertTrue(md.contains("Not a Rich UI block"))
        assertTrue(md.contains("not valid json at all"))

        val singleKeyedTopLevel = """
            ```vivigpt-ui
            {"metrics": {"title": "KPI", "items": [{"label": "SLA", "value": "99.9%"}]}}
            ```
        """.trimIndent()
        val singleParsed = parseRichMessage(singleKeyedTopLevel, live = false)
        val singleNode = (singleParsed.segments.single() as RichSegment.UiBlock).nodes.single() as RichNode.Metrics
        assertEquals("KPI", singleNode.title)
        assertEquals("99.9%", singleNode.items.single().value)

        val liveKeyed = "```vivigpt-ui\n{\"nodes\":[{\"heading\":{\"text\":\"Half"
        val skeleton = parseRichMessage(liveKeyed, live = true).segments.single() as RichSegment.UiSkeleton
        assertEquals("heading", skeleton.typeHint)
    }

    @Test
    fun incrementalStreamEmitsNodesBeforeFenceClosesAndNeverRedecodesCompletedNodes() {
        val fullJson = """
            ```vivigpt-ui
            {
              "nodes": [
                {"heading": {"text": "Báo cáo \"Q4\" {2026}", "level": 1}},
                {"metrics": {"title": "Chỉ số", "items": [{"label": "Doanh thu", "value": "12 tỷ", "delta": "+18%"}]}},
                {"table": {"title": "Kênh bán", "columns": ["Kênh", "Tỷ trọng"], "rows": [["Web", "60%"], ["App", "40%"]]}},
                {"chart": {"title": "Tăng trưởng", "kind": "bar", "series": [{"name": "2026", "points": [{"label": "Q1", "value": 5}, {"label": "Q2", "value": 8}]}]}},
                {"pie_chart": {"title": "Cơ cấu", "slices": [{"label": "Web", "value": 60}, {"label": "App", "value": 40}]}},
                {"callout": {"title": "Kết luận", "body": "Tốt [ổn định] } không lỗi \\u2713", "tone": "success"}}
              ]
            }
            ```
        """.trimIndent()

        val session = com.nexo.vivigpt.core.common.IncrementalRichUiSession()
        val firstNodeOffsetByCount = LinkedHashMap<Int, Int>()
        var sawPartialBeforeClose = false
        var sawPendingChartSkeleton = false

        val chunkSize = 7
        var cursor = 0
        while (cursor < fullJson.length) {
            cursor = (cursor + chunkSize).coerceAtMost(fullJson.length)
            val prefix = fullJson.substring(0, cursor)
            val isClosed = prefix.trimEnd().endsWith("```")
            val parsed = parseRichMessage(prefix, live = !isClosed, session = session)
            val uiBlock = parsed.segments.filterIsInstance<RichSegment.UiBlock>().firstOrNull()
            val skeleton = parsed.segments.filterIsInstance<RichSegment.UiSkeleton>().firstOrNull()
            if (uiBlock != null) {
                if (!isClosed && uiBlock.nodes.isNotEmpty() && uiBlock.nodes.size < 6) {
                    sawPartialBeforeClose = true
                }
                firstNodeOffsetByCount.putIfAbsent(uiBlock.nodes.size, cursor)
            }
            if (skeleton != null && skeleton.typeHint == "chart") {
                sawPendingChartSkeleton = true
            }
            // Live cleanMarkdown must never leak raw unfinished JSON fences
            if (!isClosed) {
                assertFalse("Raw fence leaked at offset $cursor", parsed.cleanMarkdown.contains("```vivigpt-ui"))
            }
        }

        val finalParsed = parseRichMessage(fullJson, live = false, session = session)
        val finalNodes = (finalParsed.segments.single() as RichSegment.UiBlock).nodes
        assertEquals(6, finalNodes.size)
        assertTrue(sawPartialBeforeClose)
        assertTrue(sawPendingChartSkeleton)
        assertEquals("Báo cáo \"Q4\" {2026}", (finalNodes[0] as RichNode.Heading).text)
        assertTrue(finalNodes[1] is RichNode.Metrics)
        assertTrue(finalNodes[2] is RichNode.Table)
        assertTrue(finalNodes[3] is RichNode.Chart)
        assertTrue(finalNodes[4] is RichNode.PieChart)
        val callout = finalNodes[5] as RichNode.Callout
        assertEquals("Kết luận", callout.title)
        assertTrue(callout.body.contains("không lỗi"))

        // Crucial proof: completed nodes were decoded once across dozens of streaming chunks
        assertEquals(6, session.totalDecodeCount())
        val firstOffset = firstNodeOffsetByCount[1] ?: fullJson.length
        assertTrue("First node must appear well before end ($firstOffset / ${fullJson.length})", firstOffset < fullJson.length / 3)
    }

    @Test
    fun incrementalStreamHandlesSingleNodeWithItemsAndAbruptEofAndRegularCodeBlocks() {
        // Single type-based node with top-level "items" must NOT be mistaken for wrapper array
        val singleMetrics = """
            ```vivigpt-ui
            {"type":"metrics","title":"KPI","items":[{"label":"Uptime","value":"99.9%"},{"label":"Latency","value":"42ms"}]}
            ```
        """.trimIndent()
        val s1 = com.nexo.vivigpt.core.common.IncrementalRichUiSession()
        val mLive = parseRichMessage(singleMetrics.removeSuffix("```"), live = true, session = s1)
        val mNode = (mLive.segments.filterIsInstance<RichSegment.UiBlock>().single()).nodes.single() as RichNode.Metrics
        assertEquals(2, mNode.items.size)

        // Abrupt EOF midway through node 2 preserves node 1 cleanly and recovers node 2 if repairable
        val abrupt = """
            Intro.

            ```vivigpt-ui
            {"nodes":[
              {"heading":{"text":"Đã xong","level":2}},
              {"callout":{"title":"Đang cắt ngang","body":"Giữ lại phần này","tone":"info"
        """.trimIndent()
        val abruptParsed = parseRichMessage(abrupt, live = false, session = com.nexo.vivigpt.core.common.IncrementalRichUiSession())
        val recovered = abruptParsed.segments.filterIsInstance<RichSegment.UiBlock>().single().nodes
        assertEquals(2, recovered.size)
        assertEquals("Đã xong", (recovered[0] as RichNode.Heading).text)
        assertEquals("Đang cắt ngang", (recovered[1] as RichNode.Callout).title)

        // Completely unrecoverable unclosed UI fence keeps raw text visible instead of dropping it
        val garbageUnclosed = "Header\n\n```vivigpt-ui\n<<<invalid>>>"
        val garbageParsed = parseRichMessage(garbageUnclosed, live = false)
        assertTrue(garbageParsed.segments.none { it is RichSegment.UiBlock })
        assertTrue(garbageParsed.cleanMarkdown.contains("invalid"))

        // Top-level JSON array format streams incrementally in order
        val arrayPayload = """
            ```genui
            [
              {"badge":{"text":"One","tone":"info"}},
              {"badge":{"text":"Two","tone":"success"}}
            
        """.trimIndent()
        val arrSession = com.nexo.vivigpt.core.common.IncrementalRichUiSession()
        val arrLive = parseRichMessage(arrayPayload, live = true, session = arrSession)
        val arrNodes = arrLive.segments.filterIsInstance<RichSegment.UiBlock>().single().nodes
        assertEquals(2, arrNodes.size)
        assertEquals("One", (arrNodes[0] as RichNode.Badge).text)
        assertEquals("Two", (arrNodes[1] as RichNode.Badge).text)

        // Regular json code fence is never intercepted
        val mdCode = "```json\n[{\"heading\":{\"text\":\"Code only\",\"level\":1}}]\n```"
        assertTrue(parseRichMessage(mdCode, live = false).segments.none { it is RichSegment.UiBlock })
    }

    @Test
    fun benchmarkStreamingParseBeforeVsIncrementalSession() {
        val sb = StringBuilder()
        sb.append("Báo cáo tổng hợp.\n\n```vivigpt-ui\n{\"nodes\":[\n")
        sb.append("{\"heading\":{\"text\":\"Tổng quan hiệu suất\",\"level\":1}},\n")
        sb.append("{\"metrics\":{\"title\":\"KPI chính\",\"items\":[{\"label\":\"DAU\",\"value\":\"125K\",\"delta\":\"+14%\"},{\"label\":\"ARPU\",\"value\":\"$4.2\",\"delta\":\"+6%\"}]}},\n")
        for (k in 1..6) {
            sb.append("{\"callout\":{\"title\":\"Nhận xét $k\",\"body\":\"Chi tiết phân tích hiệu suất quý $k với dữ liệu Unicode tiếng Việt đầy đủ.\",\"tone\":\"info\"}},\n")
        }
        sb.append("{\"table\":{\"title\":\"So sánh\",\"columns\":[\"Kỳ\",\"A\",\"B\"],\"rows\":[[\"Q1\",10,12],[\"Q2\",14,15],[\"Q3\",18,21]]}},\n")
        sb.append("{\"chart\":{\"title\":\"Xu hướng\",\"kind\":\"bar\",\"series\":[{\"name\":\"S1\",\"points\":[{\"label\":\"Q1\",\"value\":10},{\"label\":\"Q2\",\"value\":14},{\"label\":\"Q3\",\"value\":18}]}]}},\n")
        sb.append("{\"pie_chart\":{\"title\":\"Phân bổ\",\"slices\":[{\"label\":\"Mobile\",\"value\":62},{\"label\":\"Web\",\"value\":38}]}}\n")
        sb.append("]}\n```")
        val report = sb.toString()

        // Warmup
        repeat(3) { parseRichMessage(report, live = false) }

        val chunkStep = 24
        val oldStart = System.nanoTime()
        var oldFirstNodeOffset = -1
        var oldCursor = 0
        while (oldCursor < report.length) {
            oldCursor = (oldCursor + chunkStep).coerceAtMost(report.length)
            val prefix = report.substring(0, oldCursor)
            val closed = prefix.trimEnd().endsWith("```")
            val parsed = parseRichMessage(prefix, live = !closed)
            if (oldFirstNodeOffset < 0 && parsed.segments.any { it is RichSegment.UiBlock }) {
                oldFirstNodeOffset = oldCursor
            }
        }
        val oldMs = (System.nanoTime() - oldStart) / 1_000_000.0

        val session = com.nexo.vivigpt.core.common.IncrementalRichUiSession()
        val incStart = System.nanoTime()
        var incFirstNodeOffset = -1
        var incCursor = 0
        while (incCursor < report.length) {
            incCursor = (incCursor + chunkStep).coerceAtMost(report.length)
            val prefix = report.substring(0, incCursor)
            val closed = prefix.trimEnd().endsWith("```")
            val parsed = parseRichMessage(prefix, live = !closed, session = session)
            if (incFirstNodeOffset < 0 && parsed.segments.any { it is RichSegment.UiBlock }) {
                incFirstNodeOffset = incCursor
            }
        }
        val incMs = (System.nanoTime() - incStart) / 1_000_000.0

        println(
            "GENUI_BENCH len=${report.length} step=$chunkStep " +
                "statelessFirstNodeOffset=$oldFirstNodeOffset statelessTotalMs=${"%.2f".format(oldMs)} " +
                "incrementalFirstNodeOffset=$incFirstNodeOffset incrementalTotalMs=${"%.2f".format(incMs)} " +
                "incrementalDecodes=${session.totalDecodeCount()} cacheHits=${session.totalCacheHitCount()}",
        )
        assertTrue(incFirstNodeOffset < report.length / 4)
        assertEquals(11, session.totalDecodeCount())
    }
}
