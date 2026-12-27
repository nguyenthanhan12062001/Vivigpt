package com.example

import com.nexo.vivigpt.core.common.IncrementalRichUiSession
import com.nexo.vivigpt.core.common.RichNode
import com.nexo.vivigpt.core.common.RichSegment
import com.nexo.vivigpt.core.common.parseRichMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ViviGenUiStreamingTest {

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

        val session = IncrementalRichUiSession()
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
        val s1 = IncrementalRichUiSession()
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
        val abruptParsed = parseRichMessage(abrupt, live = false, session = IncrementalRichUiSession())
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
        val arrSession = IncrementalRichUiSession()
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

        val session = IncrementalRichUiSession()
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
