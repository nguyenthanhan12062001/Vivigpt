package com.example

import com.nexo.vivigpt.core.common.RichNode
import com.nexo.vivigpt.core.common.RichSegment
import com.nexo.vivigpt.core.common.parseRichMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ViviGenUiKeyedNodeTest {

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
}
