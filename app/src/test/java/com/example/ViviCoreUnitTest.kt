package com.example

import com.nexo.vivigpt.core.common.CompatHistory
import com.nexo.vivigpt.core.common.ContextBreakdownCalculator
import com.nexo.vivigpt.core.common.ContextHygiene
import com.nexo.vivigpt.core.common.MdBlock
import com.nexo.vivigpt.core.common.MdTableAlign
import com.nexo.vivigpt.core.common.MemoryAutoExtractor
import com.nexo.vivigpt.core.common.MemoryExportCodec
import com.nexo.vivigpt.core.common.MemoryPolicy
import com.nexo.vivigpt.core.common.ModelPricing
import com.nexo.vivigpt.core.common.PausedReasonParser
import com.nexo.vivigpt.core.common.PublicHttpAddresses
import com.nexo.vivigpt.core.common.RetryAfterParser
import com.nexo.vivigpt.core.common.RichNode
import com.nexo.vivigpt.core.common.RichSegment
import com.nexo.vivigpt.core.common.SearchPassages
import com.nexo.vivigpt.core.common.ThinkingSpecs
import com.nexo.vivigpt.core.common.UserQuoteFormatter
import com.nexo.vivigpt.core.common.parseMarkdownBlocks
import com.nexo.vivigpt.core.common.parseRichMessage
import com.nexo.vivigpt.core.common.stabilizeLiveTail
import com.nexo.vivigpt.core.common.stripFollowUpsBlock
import com.nexo.vivigpt.core.llm.KiloFreeCatalogParser
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.CatalogModelInfo
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.DefaultModelCatalog
import com.nexo.vivigpt.core.model.GeminiDiscoveredModel
import com.nexo.vivigpt.core.model.MemoryCategory
import com.nexo.vivigpt.core.model.MemoryEntry
import com.nexo.vivigpt.core.model.MessageRole
import com.nexo.vivigpt.core.model.ThinkingLevelOption
import com.nexo.vivigpt.core.model.WebCitation
import com.nexo.vivigpt.feature.localmodel.impl.SafetensorsMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Instant

class ViviCoreUnitTest {

    @Test
    fun modelPricing_freeAndLocalAreZero() {
        val firebase = ModelPricing.estimateTurnCostUsd("gemini-4-hydrogen", AiProviderKind.GEMINI_FREE_FIREBASE, 10_000, 5_000)
        val kilo = ModelPricing.estimateTurnCostUsd("kilo-auto/free", AiProviderKind.KILO_GATEWAY, 10_000, 5_000)
        val local = ModelPricing.estimateTurnCostUsd("qwen3-4b", AiProviderKind.LOCAL_GGUF, 10_000, 5_000)
        assertEquals(0.0, firebase!!, 0.0)
        assertEquals(0.0, kilo!!, 0.0)
        assertEquals(0.0, local!!, 0.0)
        assertEquals("$0.00", ModelPricing.formatUsd(0.0))
    }

    @Test
    fun modelPricing_byokAndCustomRatesRespectCacheAndDeepSeekOffPeak() {
        val cost = ModelPricing.estimateTurnCostUsd(
            modelId = "claude-3-7-sonnet",
            provider = AiProviderKind.ANTHROPIC_COMPAT,
            inputTokens = 1_000_000,
            outputTokens = 1_000_000,
            cachedTokens = 500_000,
            cacheWriteTokens = 100_000,
        )
        assertNotNull(cost)
        // 0.4M * $3.0 + 0.5M * $0.30 + 0.1M * $3.75 + 1M * $15.0 = $16.725
        assertEquals(16.725, cost!!, 0.001)
        assertNull(ModelPricing.estimateTurnCostUsd("unknown-internal-xyz", AiProviderKind.OPENAI_COMPAT, 100, 100))

        val offPeakMs = Instant.parse("2026-06-01T18:00:00Z").toEpochMilli()
        val peakMs = Instant.parse("2026-06-01T12:00:00Z").toEpochMilli()
        assertTrue(ModelPricing.isDeepSeekOffPeakUtc(offPeakMs))
        assertFalse(ModelPricing.isDeepSeekOffPeakUtc(peakMs))
        val peakCost = ModelPricing.estimateTurnCostUsd(
            modelId = "deepseek-chat",
            provider = AiProviderKind.OPENAI_COMPAT,
            inputTokens = 1_000_000,
            outputTokens = 1_000_000,
            epochMs = peakMs,
        )!!
        val offPeakCost = ModelPricing.estimateTurnCostUsd(
            modelId = "deepseek-chat",
            provider = AiProviderKind.OPENAI_COMPAT,
            inputTokens = 1_000_000,
            outputTokens = 1_000_000,
            epochMs = offPeakMs,
        )!!
        assertEquals(peakCost * 0.5, offPeakCost, 0.0001)
    }

    @Test
    fun kiloCatalogParser_filtersFreeToolCapableModelsAndParsesModelsDev() {
        val raw = """
            {
              "data": [
                {
                  "id": "qwen/qwen3-coder:free",
                  "name": "Free: Qwen3 Coder",
                  "isFree": true,
                  "context_length": 262144,
                  "supported_parameters": ["tools", "reasoning"],
                  "architecture": {"modality": "text+image->text"}
                },
                {
                  "id": "free-no-tools:free",
                  "name": "No Tools Model",
                  "isFree": true,
                  "supported_parameters": ["temperature"]
                },
                {
                  "id": "paid/pro-model",
                  "name": "Paid Model",
                  "isFree": false,
                  "pricing": {"prompt": "0.000002", "completion": "0.00001"},
                  "supported_parameters": ["tools"]
                }
              ]
            }
        """.trimIndent()

        val catalog = KiloFreeCatalogParser.parseKiloFreeModels(raw)
        assertTrue(catalog.any { it.id == "kilo-auto/free" })
        assertTrue(catalog.any { it.id == "openai-fast" })
        val qwen = catalog.firstOrNull { it.id == "qwen/qwen3-coder:free" }
        assertNotNull(qwen)
        assertTrue(qwen!!.supportsTools)
        assertTrue(qwen.supportsVision)
        assertTrue(qwen.supportsThinking)
        assertEquals(262144, qwen.contextLength)
        assertFalse(catalog.any { it.id == "free-no-tools:free" })
        assertFalse(catalog.any { it.id == "paid/pro-model" })

        val modelsDevRaw = """
            {
              "anthropic": {
                "models": {
                  "claude-sonnet-4": {
                    "id": "claude-sonnet-4",
                    "name": "Claude Sonnet 4",
                    "reasoning": true,
                    "tool_call": true,
                    "modalities": {"input": ["text", "image"]},
                    "limit": {"context": 200000},
                    "cost": {"input": 3.0, "output": 15.0, "cache_read": 0.3, "cache_write": 3.75}
                  }
                }
              }
            }
        """.trimIndent()
        val devMap = KiloFreeCatalogParser.parseModelsDevMap(modelsDevRaw)
        val claude = devMap["claude-sonnet-4"]
        assertNotNull(claude)
        assertEquals(200000, claude!!.contextLength)
        assertEquals(3.75, claude.cacheWriteUsdPerM!!, 0.001)
    }

    @Test
    fun retryAfterParser_andHarnessClassification() {
        assertEquals(42, RetryAfterParser.parseRetryAfterSeconds("42"))
        assertEquals(15, RetryAfterParser.parseRetryAfterSeconds(null, """{"error":{"retry_after_seconds":15}}"""))
        val quota = RetryAfterParser.classifyHarnessError(429, """{"code":"promotion_model_limit_reached","retry_after":30}""")
        assertNotNull(quota)
        assertTrue(quota!!.isQuotaExhausted)
        assertEquals(30, quota.retryAfterSeconds)
        assertEquals(30_000L, RetryAfterParser.clampDelayMs(120, 2_000L))
    }

    @Test
    fun compatHistory_andContextHygiene_normalizeAndCompact() {
        val rawHistory = listOf(
            ChatMessage(id = "u1", role = MessageRole.USER, text = "Hello\r\nworld"),
            ChatMessage(id = "u2", role = MessageRole.USER, text = "Follow-up question"),
            ChatMessage(id = "a_err", role = MessageRole.ASSISTANT, text = "Failed", isError = true),
            ChatMessage(id = "a1", role = MessageRole.ASSISTANT, text = "Here is a document:\n<attached_document name=\"spec.md\">" + "x".repeat(400) + "</attached_document>"),
            ChatMessage(id = "u3", role = MessageRole.USER, text = "Keep this turn 1"),
            ChatMessage(id = "a2", role = MessageRole.ASSISTANT, text = "Keep this turn 2"),
            ChatMessage(id = "u4", role = MessageRole.USER, text = "Keep this turn 3"),
            ChatMessage(id = "a3", role = MessageRole.ASSISTANT, text = "Keep this turn 4"),
        )
        val merged = CompatHistory.normalize(rawHistory)
        assertFalse(merged.any { it.id == "a_err" })
        assertTrue(merged.first().text.contains("Hello\nworld\n\nFollow-up question"))

        val hygiene = ContextHygiene.apply(rawHistory, recentKeepTurns = 4)
        assertTrue(hygiene.compactedOldBlocks >= 1)
        assertTrue(hygiene.messages.first { it.id == "a1" }.text.contains("[Attached document compacted: spec.md]"))
        assertTrue(ContextHygiene.estimateContextFillRatio(merged, "draft", "", 4096) > 0f)
    }

    @Test
    fun memoryPolicy_dedupAndSectionConsolidation() {
        val entries = listOf(
            MemoryEntry(id = "1", content = "Prefer Kotlin Multiplatform cleanly", category = MemoryCategory.PREFERENCE, createdAtMs = 10L),
            MemoryEntry(id = "2", content = "Use Jetpack Compose with Material 3", category = MemoryCategory.PREFERENCE, createdAtMs = 20L),
            MemoryEntry(id = "3", content = "Avoid mocking production endpoints", category = MemoryCategory.PREFERENCE, createdAtMs = 30L),
        )
        assertNotNull(MemoryPolicy.findDuplicate("prefer kotlin multiplatform cleanly!", entries))
        val outcome = MemoryPolicy.consolidateBySection(entries, nowMs = 100L, minGroupSize = 3)
        assertEquals(3, outcome.updatedOriginals.size)
        assertEquals(1, outcome.createdSummaries.size)
        assertTrue(outcome.createdSummaries.first().isSummary)
        assertEquals("Preferences", outcome.createdSummaries.first().section)
    }

    @Test
    fun thinkingSpecs_mapsXHighAndMaxCorrectly() {
        assertTrue(ThinkingLevelOption.MAX in ThinkingSpecs.supportedLevelsFor("claude-3-7-sonnet"))
        assertTrue(ThinkingLevelOption.XHIGH in ThinkingSpecs.supportedLevelsFor("gpt-5"))
        assertEquals("xhigh", ThinkingSpecs.openAiReasoningEffort("gpt-5", ThinkingLevelOption.XHIGH))
        assertEquals(
            "high",
            ThinkingSpecs.openAiReasoningEffort(
                modelId = "gpt-5",
                requested = ThinkingLevelOption.XHIGH,
                supportedLevels = listOf(ThinkingLevelOption.LOW, ThinkingLevelOption.MEDIUM, ThinkingLevelOption.HIGH),
            ),
        )
        assertEquals(32768, ThinkingSpecs.anthropicBudgetTokens("claude-3-7-sonnet", ThinkingLevelOption.MAX))
    }

    @Test
    fun dynamicThinkingCapabilities_parseModelsDevEnrichKiloAndClamp() {
        val modelsDevJson = """
            {
              "openai": {
                "models": {
                  "gpt-5-codex": {
                    "id": "gpt-5-codex",
                    "name": "GPT-5 Codex",
                    "capabilities": { "reasoning": true },
                    "parameters": {
                      "reasoning_config": {
                        "default_effort": "medium",
                        "supported_efforts": ["low", "medium", "high", "xhigh"]
                      }
                    }
                  }
                }
              },
              "deepseek": {
                "models": {
                  "deepseek-r1": {
                    "id": "deepseek-r1",
                    "name": "DeepSeek R1",
                    "reasoning": true,
                    "reasoning_options": [{ "type": "toggle" }]
                  }
                }
              },
              "anthropic": {
                "models": {
                  "claude-opus-4": {
                    "id": "claude-opus-4",
                    "name": "Claude Opus 4",
                    "reasoning": true,
                    "variants": {
                      "low": {},
                      "high": {},
                      "max": {}
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val devMap = KiloFreeCatalogParser.parseModelsDevMap(modelsDevJson)
        val codex = devMap["gpt-5-codex"]!!
        assertTrue(codex.supportsThinking)
        assertEquals(
            listOf(
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
                ThinkingLevelOption.XHIGH,
            ),
            codex.supportedThinkingLevels,
        )
        assertEquals(ThinkingLevelOption.MEDIUM, codex.defaultThinkingLevel)

        val deepseek = devMap["deepseek-r1"]!!
        assertTrue(deepseek.supportsThinking)
        assertEquals(
            listOf(
                ThinkingLevelOption.OFF,
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
            ),
            deepseek.supportedThinkingLevels,
        )

        val opus = devMap["claude-opus-4"]!!
        assertEquals(
            listOf(ThinkingLevelOption.LOW, ThinkingLevelOption.HIGH, ThinkingLevelOption.MAX),
            opus.supportedThinkingLevels,
        )

        // Cross-enrich Kilo model without explicit "reasoning" in supported_parameters
        val kiloRaw = """
            {
              "data": [
                {
                  "id": "deepseek/deepseek-r1:free",
                  "name": "DeepSeek R1 Free",
                  "isFree": true,
                  "supported_parameters": ["tools"]
                }
              ]
            }
        """.trimIndent()
        val enrichedKilo = KiloFreeCatalogParser.parseKiloFreeModels(kiloRaw, devMap)
        val kiloR1 = enrichedKilo.first { it.id == "deepseek/deepseek-r1:free" }
        assertTrue(kiloR1.supportsThinking)
        assertEquals(
            listOf(
                ThinkingLevelOption.OFF,
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
            ),
            kiloR1.supportedThinkingLevels,
        )

        // Resolve capabilities across providers & clamp
        val autoCap = ThinkingSpecs.resolveCapability(
            provider = AiProviderKind.KILO_GATEWAY,
            modelId = DefaultModelCatalog.AUTO_ROUTER_MODEL_ID,
        )
        assertTrue(autoCap.supportsThinking)
        assertEquals(ThinkingLevelOption.HIGH, ThinkingSpecs.clampLevel(autoCap, ThinkingLevelOption.MAX))

        val kiloAutoCap = ThinkingSpecs.resolveCapability(
            provider = AiProviderKind.KILO_GATEWAY,
            modelId = "kilo-auto/free",
            kiloCatalog = enrichedKilo,
        )
        assertTrue(kiloAutoCap.supportsThinking)
        assertEquals(
            listOf(
                ThinkingLevelOption.OFF,
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
            ),
            kiloAutoCap.supportedLevels,
        )

        val fastCap = ThinkingSpecs.resolveCapability(
            provider = AiProviderKind.KILO_GATEWAY,
            modelId = "openai-fast",
            kiloCatalog = enrichedKilo,
        )
        assertFalse(fastCap.supportsThinking)
        assertTrue(fastCap.supportedLevels.isEmpty())
        assertEquals(ThinkingLevelOption.OFF, ThinkingSpecs.clampLevel(fastCap, ThinkingLevelOption.HIGH))

        val geminiDiscoveredCap = ThinkingSpecs.resolveCapability(
            provider = AiProviderKind.GEMINI_BYOK,
            modelId = "gemini-2.5-pro",
            discoveredGeminiModels = listOf(
                GeminiDiscoveredModel(
                    id = "gemini-2.5-pro",
                    displayName = "Gemini 2.5 Pro",
                    supportsThinking = true,
                    supportedThinkingLevels = listOf(ThinkingLevelOption.LOW, ThinkingLevelOption.HIGH),
                ),
            ),
        )
        assertEquals(listOf(ThinkingLevelOption.LOW, ThinkingLevelOption.HIGH), geminiDiscoveredCap.supportedLevels)
        assertEquals(ThinkingLevelOption.HIGH, ThinkingSpecs.clampLevel(geminiDiscoveredCap, ThinkingLevelOption.MAX))

        val anthropicCap = ThinkingSpecs.resolveCapability(
            provider = AiProviderKind.ANTHROPIC_COMPAT,
            modelId = "claude-opus-4",
            modelsDevMap = devMap,
        )
        assertEquals(
            listOf(ThinkingLevelOption.LOW, ThinkingLevelOption.HIGH, ThinkingLevelOption.MAX),
            anthropicCap.supportedLevels,
        )
        assertEquals(ThinkingLevelOption.LOW, ThinkingSpecs.clampLevel(anthropicCap, ThinkingLevelOption.OFF))
    }

    @Test
    fun memoryExportCodec_roundTripAndGuards() {
        val entries = listOf(
            MemoryEntry(id = "m1", content = "Prefers Kotlin Compose", category = MemoryCategory.PREFERENCE, isPinned = true, createdAtMs = 1234L),
            MemoryEntry(id = "m2", content = "Reply concisely in Vietnamese", category = MemoryCategory.STYLE, isPinned = false, createdAtMs = 5678L),
        )
        val encoded = MemoryExportCodec.encode(entries, nowMs = 9999L)
        val decoded = MemoryExportCodec.decode(encoded).getOrThrow()
        assertEquals(2, decoded.size)
        assertEquals("m1", decoded[0].id)
        assertTrue(decoded[0].isPinned)
        assertEquals(MemoryCategory.STYLE, decoded[1].category)

        assertTrue(MemoryExportCodec.decode("").isFailure)
        assertTrue(MemoryExportCodec.decode("not json").isFailure)
        assertEquals(MemoryCategory.FACT, MemoryExportCodec.parseCategoryOrDefault("unknown"))
        assertEquals(MemoryCategory.PROJECT, MemoryExportCodec.parseCategoryOrDefault("project"))
    }

    @Test
    fun memoryAutoExtractor_detectsBilingualStatementsAndSkipsQuestions() {
        val viRemember = MemoryAutoExtractor.extract("Hãy nhớ rằng tôi dùng Android Studio trên Linux")
        assertNotNull(viRemember)
        assertEquals(MemoryCategory.FACT, viRemember!!.category)

        val enPref = MemoryAutoExtractor.extract("I prefer concise bullet points")
        assertNotNull(enPref)
        assertEquals(MemoryCategory.PREFERENCE, enPref!!.category)

        val enStyle = MemoryAutoExtractor.extract("Always reply in Vietnamese")
        assertNotNull(enStyle)
        assertEquals(MemoryCategory.STYLE, enStyle!!.category)

        val project = MemoryAutoExtractor.extract("My project is a multi-module Compose app")
        assertNotNull(project)
        assertEquals(MemoryCategory.PROJECT, project!!.category)

        assertNull(MemoryAutoExtractor.extract("/remind check build later"))
        assertNull(MemoryAutoExtractor.extract("Do you remember my project?"))
        assertNull(MemoryAutoExtractor.extract("short"))
    }

    @Test
    fun searchPassages_ranksRelevantParagraphFirst() {
        val paragraphs = listOf(
            "Weather in coastal cities stays mild across autumn.",
            "Kotlin coroutines and StateFlow power reactive Jetpack Compose UIs safely.",
            "Sourdough bread fermentation takes roughly twelve hours in the fridge.",
        )
        val top = SearchPassages.topPassages("kotlin compose stateflow", paragraphs, limit = 1)
        assertEquals(1, top.size)
        assertTrue(top.first().contains("Kotlin coroutines"))
    }

    @Test
    fun publicHttpAddresses_blocksLocalAndUnsupportedSchemes() {
        assertTrue(PublicHttpAddresses.validatePublicHttpUrl("https://example.com/docs").isSuccess)
        assertTrue(PublicHttpAddresses.validatePublicHttpUrl("http://localhost:8080").isFailure)
        assertTrue(PublicHttpAddresses.validatePublicHttpUrl("http://127.0.0.1/admin").isFailure)
        assertTrue(PublicHttpAddresses.validatePublicHttpUrl("http://192.168.1.1/status").isFailure)
        assertTrue(PublicHttpAddresses.validatePublicHttpUrl("file:///etc/passwd").isFailure)
        assertTrue(PublicHttpAddresses.validatePublicHttpUrl("javascript:alert(1)").isFailure)
    }

    @Test
    fun richContentParser_extractsUiBlocksAndFollowUps() {
        val raw = """
            Here is your summary.

            ```vivigpt-ui
            {"type":"callout","title":"Note","body":"Offline check passed","tone":"info"}
            ```

            ::followups
            - Compare pricing
            - Show steps
        """.trimIndent()

        val parsed = parseRichMessage(raw, live = false)
        assertEquals(2, parsed.followUps.size)
        assertTrue(parsed.segments.any { it is RichSegment.UiBlock })
        val block = parsed.segments.filterIsInstance<RichSegment.UiBlock>().first()
        assertTrue(block.nodes.first() is RichNode.Callout)

        val liveParsed = parseRichMessage(raw, live = true)
        assertTrue(liveParsed.followUps.isEmpty())
        assertFalse(stripFollowUpsBlock(raw).contains("::followups"))
        assertEquals("**bold**", stabilizeLiveTail("**bold"))

        val messyRaw = """
            Summary answer.

            ---

            ### **::followups:**
            1. **Compare battery life?**
            * "Show benchmarks?"
            - Show benchmarks?
            - `Export checklist`
        """.trimIndent()
        val messyParsed = parseRichMessage(messyRaw, live = false)
        assertEquals("Summary answer.", messyParsed.cleanMarkdown)
        assertEquals(
            listOf("Compare battery life?", "Show benchmarks?", "Export checklist"),
            messyParsed.followUps,
        )

        val partialLive = parseRichMessage("Hello world.\n::fol", live = true)
        assertEquals("Hello world.", partialLive.cleanMarkdown)
        assertTrue(partialLive.followUps.isEmpty())
    }

    @Test
    fun safetensorsMetadata_parsesHeaderAndRejectsCorruptData() {
        val jsonHeader = """{"__metadata__":{"format":"pt"},"w1":{"dtype":"F16","shape":[10,20],"data_offsets":[0,400]},"b1":{"dtype":"F16","shape":[20],"data_offsets":[400,440]}}"""
        val jsonBytes = jsonHeader.toByteArray(Charsets.UTF_8)
        val buf = ByteBuffer.allocate(8 + jsonBytes.size).order(ByteOrder.LITTLE_ENDIAN)
        buf.putLong(jsonBytes.size.toLong())
        buf.put(jsonBytes)

        val goodFile = java.io.File.createTempFile("vivi_ok_", ".safetensors")
        val badLenFile = java.io.File.createTempFile("vivi_bad_", ".safetensors")
        val emptyFile = java.io.File.createTempFile("vivi_empty_", ".safetensors")
        try {
            goodFile.writeBytes(buf.array())
            val ok = SafetensorsMetadata.inspectFile(goodFile)
            assertTrue(ok.valid)
            assertEquals(2L, ok.tensorCount)
            assertEquals(220L, ok.estimatedParams)
            assertEquals(listOf("F16"), ok.dtypes)

            badLenFile.writeBytes(
                ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN).putLong(999_999_999L).array(),
            )
            assertFalse(SafetensorsMetadata.inspectFile(badLenFile).valid)

            val emptyJson = "{}".toByteArray(Charsets.UTF_8)
            val emptyBuf = ByteBuffer.allocate(8 + emptyJson.size + 8).order(ByteOrder.LITTLE_ENDIAN)
                .putLong(emptyJson.size.toLong())
                .put(emptyJson)
            emptyFile.writeBytes(emptyBuf.array())
            assertFalse(SafetensorsMetadata.inspectFile(emptyFile).valid)
        } finally {
            goodFile.delete()
            badLenFile.delete()
            emptyFile.delete()
        }
    }

    @Test
    fun pausedReasonParser_extractsHttpJsonAndFallbacks() {
        val httpJson = PausedReasonParser.parse(
            "HTTP 429\n{\"error\":{\"message\":\"Rate limit exceeded for free tier\",\"code\":429}}",
        )
        assertEquals("HTTP 429 · Rate limit exceeded for free tier", httpJson.headline)
        assertTrue(httpJson.hasMore)

        val blank = PausedReasonParser.parse("   ")
        assertEquals("Request paused before completion.", blank.headline)
        assertFalse(blank.hasMore)

        val jsonOnly = PausedReasonParser.parse("{\"error\":{\"code\":503}}")
        assertEquals("Provider returned an error payload.", jsonOnly.headline)
        assertTrue(jsonOnly.hasMore)

        val shortText = PausedReasonParser.parse("Connection reset by peer")
        assertEquals("Connection reset by peer", shortText.headline)
        assertFalse(shortText.hasMore)
    }

    @Test
    fun userQuoteFormatter_stripsLeadingMarkdownQuoteAndPreservesPrompt() {
        val quoted = "Line one\nLine two"
        val raw = "> Line one\n> Line two\n\nExplain this simply"
        assertEquals("Explain this simply", UserQuoteFormatter.displayBody(raw, quoted))

        val altRaw = "> Different quote\nActual question"
        assertEquals("Actual question", UserQuoteFormatter.displayBody(altRaw, "ignored"))

        assertEquals("Plain user message", UserQuoteFormatter.displayBody("  Plain user message  ", null))
    }

    @Test
    fun contextBreakdownCalculator_computesCategoryAndFreeTokens() {
        val messages = listOf(
            ChatMessage(
                id = "u1",
                role = MessageRole.USER,
                text = "Analyze this screenshot",
                attachments = listOf("screen.jpg"),
            ),
            ChatMessage(
                id = "a1",
                role = MessageRole.ASSISTANT,
                text = "Looks solid [Source 1]",
                citations = listOf(WebCitation(title = "Docs", url = "https://example.com", domain = "example.com", snippet = "API details")),
            ),
        )
        val breakdown = ContextBreakdownCalculator.compute(
            messages = messages,
            compactionSummary = "Earlier discussion summary",
            draftText = "Next question",
            pendingAttachmentCount = 1,
            systemBaselineChars = 800,
            contextWindow = 8192,
        )
        assertTrue(breakdown.userMessagesTokens > 0)
        assertTrue(breakdown.assistantMessagesTokens > 0)
        assertEquals(258L, breakdown.mediaAndDocsTokens)
        assertTrue(breakdown.webGroundingTokens > 0)
        assertTrue(breakdown.compactionSummaryTokens > 0)
        assertTrue(breakdown.draftTokens > 0)
        assertEquals(8192L, breakdown.contextWindow)
        assertEquals(8192L - breakdown.totalUsedTokens, breakdown.freeTokens)
        assertTrue(breakdown.usedRatio in 0.01f..1.0f)
    }

    @Test
    fun markdownBlocksParser_parsesHeadingsListsBlockquotesCodeAndTables() {
        val md = """
            # Main Title

            > Quoted insight
            > second line

            ---

            - Top item
              - Nested bullet
            1. Ordered step

            | Feature | Status | Score |
            | :--- | :---: | ---: |
            | Escaped \| pipe | OK | 99 |

            ```kotlin
            fun greet() = println("hi")
            ```
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)
        assertTrue(blocks.any { it is MdBlock.Heading && it.level == 1 && it.text == "Main Title" })
        assertTrue(blocks.any { it is MdBlock.QuoteBlock && it.text.contains("second line") })
        assertTrue(blocks.any { it is MdBlock.HorizontalRule })

        val listBlock = blocks.filterIsInstance<MdBlock.ListBlock>().first()
        assertEquals(3, listBlock.items.size)
        assertFalse(listBlock.items[0].nested)
        assertTrue(listBlock.items[1].nested)
        assertEquals("1.", listBlock.items[2].marker)

        val table = blocks.filterIsInstance<MdBlock.TableBlock>().first()
        assertEquals(listOf("Feature", "Status", "Score"), table.headers)
        assertEquals(listOf(MdTableAlign.LEFT, MdTableAlign.CENTER, MdTableAlign.RIGHT), table.alignments)
        assertEquals("Escaped | pipe", table.rows[0][0])

        val code = blocks.filterIsInstance<MdBlock.CodeBlock>().first()
        assertEquals("kotlin", code.language)
        assertTrue(code.code.contains("fun greet()"))
    }
}

