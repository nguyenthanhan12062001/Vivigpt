package com.example

import com.nexo.vivigpt.core.common.ThinkingSpecs
import com.nexo.vivigpt.core.llm.KiloFreeCatalogParser
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.DefaultModelCatalog
import com.nexo.vivigpt.core.model.GeminiDiscoveredModel
import com.nexo.vivigpt.core.model.ThinkingLevelOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThinkingSpecsUnitTest {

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
}
