package com.example

import com.nexo.vivigpt.core.common.LocalRagEngine
import com.nexo.vivigpt.core.common.SmartAutoRouter
import com.nexo.vivigpt.core.llm.AiGatewayException
import com.nexo.vivigpt.core.llm.GeminiByokProtocol
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.AppSettingsState
import com.nexo.vivigpt.core.model.CatalogModelInfo
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.GeminiKeyHealthStatus
import com.nexo.vivigpt.core.model.LocalModelDownloadState
import com.nexo.vivigpt.core.model.LocalModelSpec
import com.nexo.vivigpt.core.model.MessageRole
import com.nexo.vivigpt.core.model.PendingAttachment
import com.nexo.vivigpt.core.model.ThinkingLevelOption
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiByokUnitTest {

    @Test
    fun maskAndNormalizeModelId() {
        assertEquals("AIza••••7890", GeminiByokProtocol.maskApiKey(" \"AIzaSy1234567890\" "))
        assertEquals("••••", GeminiByokProtocol.maskApiKey("short"))
        assertEquals("gemini-2.5-flash", GeminiByokProtocol.normalizeModelId("models/gemini-2.5-flash"))
        assertEquals("gemini-2.5-flash", GeminiByokProtocol.normalizeModelId("  "))
    }

    @Test
    fun buildGenerateContentPayloadIncludesThinkingAndGroundingAndFiltersHistory() {
        val history = listOf(
            ChatMessage(id = "e1", role = MessageRole.ASSISTANT, text = "Error msg", isError = true),
            ChatMessage(id = "u1", role = MessageRole.USER, text = "Hi"),
            ChatMessage(id = "a1", role = MessageRole.ASSISTANT, text = "Hello!"),
        )
        val jsonStr = GeminiByokProtocol.buildGenerateContentPayload(
            modelId = "models/gemini-2.5-pro",
            history = history,
            userPrompt = "Explain coroutines",
            systemInstruction = "Be concise.",
            thinkingLevel = ThinkingLevelOption.HIGH,
            imageAttachments = emptyList(),
            includeThinkingConfig = true,
            includeSystemInstruction = true,
            googleSearchGrounding = true,
        )
        assertTrue(jsonStr.contains("\"googleSearch\""))
        assertTrue(jsonStr.contains("\"thinkingBudget\""))
        assertTrue(jsonStr.contains("\"systemInstruction\""))
        assertFalse(jsonStr.contains("Error msg"))

        val levelJson = GeminiByokProtocol.buildGenerateContentPayload(
            modelId = "gemini-3.5-flash-lite",
            history = emptyList(),
            userPrompt = "Quick",
            systemInstruction = "",
            thinkingLevel = ThinkingLevelOption.MEDIUM,
            imageAttachments = emptyList(),
            includeThinkingConfig = true,
            includeSystemInstruction = false,
        )
        assertTrue(levelJson.contains("\"thinkingLevel\""))
    }

    @Test
    fun parseModelsPageExtractsTokenAndGenerateContentModelsOnly() {
        val obj = Json.parseToJsonElement(
            """
            {
              "models": [
                {
                  "name": "models/gemini-2.5-pro",
                  "displayName": "Gemini 2.5 Pro",
                  "supportedGenerationMethods": ["generateContent", "countTokens"],
                  "inputTokenLimit": 1048576,
                  "thinking": true,
                  "supportedThinkingLevels": ["LOW", "MEDIUM", "HIGH", "XHIGH"]
                },
                {
                  "name": "models/embedding-001",
                  "displayName": "Embedding",
                  "supportedGenerationMethods": ["embedContent"]
                }
              ],
              "nextPageToken": "page_2"
            }
            """.trimIndent(),
        ).jsonObject
        val (models, token) = GeminiByokProtocol.parseModelsPage(obj)
        assertEquals(1, models.size)
        assertEquals("gemini-2.5-pro", models[0].id)
        assertTrue(models[0].supportsThinking)
        assertEquals(
            listOf(
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
                ThinkingLevelOption.XHIGH,
            ),
            models[0].supportedThinkingLevels,
        )
        assertEquals("page_2", token)
    }

    @Test
    fun buildGenerateContentPayloadClampsAgainstDynamicSupportedLevels() {
        val clamped = GeminiByokProtocol.buildGenerateContentPayload(
            modelId = "gemini-3.5-flash",
            history = emptyList(),
            userPrompt = "Solve this",
            systemInstruction = "",
            thinkingLevel = ThinkingLevelOption.MAX,
            imageAttachments = emptyList(),
            includeThinkingConfig = true,
            includeSystemInstruction = false,
            supportedLevels = listOf(ThinkingLevelOption.LOW, ThinkingLevelOption.MEDIUM),
        )
        assertTrue(clamped.contains("\"thinkingLevel\":\"MEDIUM\""))

        val disabled = GeminiByokProtocol.buildGenerateContentPayload(
            modelId = "gemini-3.5-flash",
            history = emptyList(),
            userPrompt = "Hello",
            systemInstruction = "",
            thinkingLevel = ThinkingLevelOption.HIGH,
            imageAttachments = emptyList(),
            includeThinkingConfig = false,
            includeSystemInstruction = false,
            supportedLevels = emptyList(),
        )
        assertFalse(disabled.contains("\"thinkingConfig\""))
    }

    @Test
    fun groundingErrorClassificationAnd404Fallbacks() {
        val cand = Json.parseToJsonElement(
            """
            {
              "groundingMetadata": {
                "groundingChunks": [
                  {"web": {"uri": "https://www.kotlinlang.org/docs", "title": "Kotlin Docs"}}
                ]
              }
            }
            """.trimIndent(),
        ).jsonObject
        val citations = GeminiByokProtocol.extractGroundingCitations(cand)
        assertEquals(1, citations.size)
        assertEquals("kotlinlang.org", citations[0].domain)

        assertEquals(
            AiGatewayException.ErrorCode.INVALID_API_KEY,
            GeminiByokProtocol.classifyHttpError(400, "API_KEY_INVALID", ""),
        )
        assertEquals(
            GeminiKeyHealthStatus.QUOTA_EXCEEDED,
            GeminiByokProtocol.classifyKeyHealth(429, "RESOURCE_EXHAUSTED", ""),
        )
        assertEquals(
            AiGatewayException.ErrorCode.LOCATION_BLOCKED,
            GeminiByokProtocol.classifyHttpError(400, "User location is not supported", ""),
        )

        val fallbacks = GeminiByokProtocol.select404FallbackModels(
            currentModelId = "gemini-9-unknown",
            discoveredModelIds = listOf("gemini-2.5-flash", "gemini-2.5-pro"),
            alreadyTried = setOf("gemini-2.0-flash"),
        )
        assertEquals("gemini-2.5-flash", fallbacks.first())
        assertFalse("gemini-2.0-flash" in fallbacks)
    }

    @Test
    fun smartAutoRouterSelectsByNetworkVisionAndComplexity() {
        val localReady = listOf(
            LocalModelSpec(
                id = "qwen3-4b",
                name = "Qwen3 4B",
                quantId = "Q4_K_M",
                sizeBytes = 1_000_000L,
                sizeLabel = "2.4 GB",
                minRamGb = 6,
                downloadUrl = "https://example.com/model.gguf",
                state = LocalModelDownloadState.READY,
                localFilePath = "/tmp/model.gguf",
            ),
        )
        val settings = AppSettingsState(
            geminiByokEnabled = true,
            geminiByokKey = "AIzaTest12345",
            geminiByokModelId = "gemini-2.5-flash",
            kiloGatewayEnabled = true,
        )

        val offline = SmartAutoRouter.resolve(
            prompt = "Hello offline",
            attachments = emptyList(),
            settings = settings,
            firebaseBuildEnabled = false,
            isOnline = false,
            kiloCatalog = emptyList(),
            discoveredGeminiModels = emptyList(),
            localModels = localReady,
        )
        assertEquals(AiProviderKind.LOCAL_GGUF, offline.provider)

        val complex = SmartAutoRouter.resolve(
            prompt = "Design a coroutine-safe Kotlin SQL architecture with benchmarks",
            attachments = emptyList(),
            settings = settings,
            firebaseBuildEnabled = false,
            isOnline = true,
            kiloCatalog = emptyList(),
            discoveredGeminiModels = emptyList(),
            localModels = localReady,
        )
        assertEquals(AiProviderKind.GEMINI_BYOK, complex.provider)
        assertEquals(ThinkingLevelOption.HIGH, complex.suggestedThinking)

        val kiloFallback = SmartAutoRouter.resolve(
            prompt = "Hi",
            attachments = listOf(
                PendingAttachment(
                    id = "att_1",
                    displayName = "photo.jpg",
                    mimeType = "image/jpeg",
                    isImage = true,
                    base64Data = "abc",
                ),
            ),
            settings = settings.copy(geminiByokEnabled = false, geminiByokKey = ""),
            firebaseBuildEnabled = false,
            isOnline = true,
            kiloCatalog = listOf(
                CatalogModelInfo(
                    id = "vision/free",
                    displayName = "Vision Free",
                    provider = AiProviderKind.KILO_GATEWAY,
                    supportsVision = true,
                ),
            ),
            discoveredGeminiModels = emptyList(),
            localModels = emptyList(),
        )
        assertEquals(AiProviderKind.KILO_GATEWAY, kiloFallback.provider)
        assertEquals("vision/free", kiloFallback.modelId)
    }

    @Test
    fun localRagEngineChunksRanksAndFormatsExcerpts() {
        val longText = buildString {
            append("Section 1 about Jetpack Compose and Material 3 dynamic colors. ".repeat(15))
            append("\n\n")
            append("Section 2 about Room FTS4 database migration version four and SQLite indexing. ".repeat(15))
        }
        val chunks = LocalRagEngine.chunkDocument(longText, chunkSize = 400, overlap = 60)
        assertTrue(chunks.size >= 2)

        val indexed = chunks.mapIndexed { i, c -> "spec.md#${i + 1}" to c }
        val ranked = LocalRagEngine.rankInMemoryChunks("Room FTS4 SQLite migration", indexed, limit = 2)
        assertTrue(ranked.isNotEmpty())
        assertTrue(ranked.first().second.contains("FTS4"))

        val formatted = LocalRagEngine.formatRagExcerpts(ranked, maxChars = 500)
        assertTrue(formatted.contains("[spec.md#"))
        assertTrue(formatted.length <= 500)
    }
}
