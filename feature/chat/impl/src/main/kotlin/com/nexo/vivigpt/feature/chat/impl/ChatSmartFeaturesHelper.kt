package com.nexo.vivigpt.feature.chat.impl

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.nexo.vivigpt.core.llm.AiGateway
import com.nexo.vivigpt.core.llm.LlmStreamEvent
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.AppSettingsState
import com.nexo.vivigpt.core.model.ChatMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

internal object ChatSmartFeaturesHelper {

    fun isNetworkOnline(context: Context?): Boolean {
        val ctx = context ?: return true
        return runCatching {
            val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return@runCatching true
            val network = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }

    fun buildDefaultResearchSubQueries(prompt: String): List<String> {
        val base = prompt.trim().replace(Regex("\\s+"), " ").take(110)
        if (base.isBlank()) return emptyList()
        return listOf(
            base,
            "$base latest facts statistics",
            "$base comparison pros cons benchmarks",
            "$base official documentation review",
        ).distinct()
    }

    suspend fun saveGeneratedImageFile(
        context: Context?,
        bytes: ByteArray,
        mimeType: String,
    ): Pair<String, String>? = withContext(Dispatchers.IO) {
        val dir = context?.filesDir?.let { File(it, "generated_images") } ?: return@withContext null
        runCatching {
            dir.mkdirs()
            val ext = if ("jpeg" in mimeType.lowercase() || "jpg" in mimeType.lowercase()) "jpg" else "png"
            val fileName = "vivi_gen_${UUID.randomUUID().toString().take(8)}.$ext"
            val file = File(dir, fileName)
            file.writeBytes(bytes)
            fileName to file.absolutePath
        }.getOrNull()
    }

    suspend fun rewriteCanvasWithAi(
        aiGateway: AiGateway,
        language: String,
        source: String,
        instruction: String,
        settings: AppSettingsState,
    ): Result<String> = runCatching {
        val prompt = buildString {
            appendLine("Apply the following edit instruction to this $language artifact/document.")
            appendLine("Instruction: $instruction")
            appendLine("Return ONLY the complete updated $language source without markdown fence wrappers or extra commentary.")
            appendLine()
            append(source.take(24_000))
        }
        val buf = StringBuilder()
        var finalFull = ""
        aiGateway.streamChat(
            history = emptyList(),
            userPrompt = prompt,
            systemInstruction = "You are a precise code and document editor. Output only the updated source content.",
            settings = settings,
            sessionSeed = "canvas_edit",
        ).collect { ev ->
            when (ev) {
                is LlmStreamEvent.Delta -> buf.append(ev.textChunk)
                is LlmStreamEvent.Completed -> finalFull = ev.fullText
                is LlmStreamEvent.ReasoningDelta -> Unit
            }
        }
        stripOuterMarkdownFence(finalFull.ifBlank { buf.toString() }.trim())
    }

    private fun stripOuterMarkdownFence(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return trimmed
        val firstNewline = trimmed.indexOf('\n')
        if (firstNewline < 0) return trimmed
        val body = trimmed.substring(firstNewline + 1)
        val lastFence = body.lastIndexOf("```")
        return if (lastFence >= 0) body.substring(0, lastFence).trim() else body.trim()
    }

    fun launchArenaComparison(
        scope: CoroutineScope,
        aiGateway: AiGateway,
        settings: AppSettingsState,
        arena: ArenaState,
        onUpdate: ((ArenaState) -> ArenaState) -> Unit,
        onFinished: () -> Unit,
    ): Job = scope.launch {
        onUpdate {
            it.copy(
                isRunning = true,
                responseA = "",
                responseB = "",
                errorA = null,
                errorB = null,
                winnerSide = null,
            )
        }
        try {
            coroutineScope {
                val jobA = async {
                    streamArenaSide(
                        aiGateway = aiGateway,
                        prompt = arena.prompt,
                        settings = settings.copy(activeProvider = arena.providerA, activeModelId = arena.modelA),
                        seed = "arena_a",
                        onDelta = { text -> onUpdate { it.copy(responseA = text) } },
                        onError = { err -> onUpdate { it.copy(errorA = err) } },
                    )
                }
                val jobB = async {
                    streamArenaSide(
                        aiGateway = aiGateway,
                        prompt = arena.prompt,
                        settings = settings.copy(activeProvider = arena.providerB, activeModelId = arena.modelB),
                        seed = "arena_b",
                        onDelta = { text -> onUpdate { it.copy(responseB = text) } },
                        onError = { err -> onUpdate { it.copy(errorB = err) } },
                    )
                }
                awaitAll(jobA, jobB)
            }
        } catch (ce: CancellationException) {
            throw ce
        } finally {
            onUpdate { it.copy(isRunning = false) }
            onFinished()
        }
    }

    private suspend fun streamArenaSide(
        aiGateway: AiGateway,
        prompt: String,
        settings: AppSettingsState,
        seed: String,
        onDelta: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        val buf = StringBuilder()
        try {
            aiGateway.streamChat(
                history = emptyList(),
                userPrompt = prompt,
                systemInstruction = "Answer concisely and clearly.",
                settings = settings,
                sessionSeed = seed,
            ).collect { ev ->
                when (ev) {
                    is LlmStreamEvent.Delta -> {
                        buf.append(ev.textChunk)
                        onDelta(buf.toString())
                    }
                    is LlmStreamEvent.Completed -> onDelta(ev.fullText)
                    is LlmStreamEvent.ReasoningDelta -> Unit
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            onError(e.message ?: "Request failed")
        }
    }

    fun pickInitialArenaModels(
        settings: AppSettingsState,
        firebaseBuildEnabled: Boolean,
        catalogModels: List<com.nexo.vivigpt.core.model.CatalogModelInfo>,
    ): Pair<Pair<AiProviderKind, String>, Pair<AiProviderKind, String>> {
        val primary = if (settings.activeModelId == com.nexo.vivigpt.core.model.DefaultModelCatalog.AUTO_ROUTER_MODEL_ID) {
            if (settings.geminiByokEnabled && settings.geminiByokKey.isNotBlank()) {
                AiProviderKind.GEMINI_BYOK to settings.geminiByokModelId.ifBlank { "gemini-2.5-flash" }
            } else {
                AiProviderKind.KILO_GATEWAY to "kilo-auto/free"
            }
        } else {
            settings.activeProvider to settings.activeModelId
        }
        val secondary = when {
            primary.first != AiProviderKind.KILO_GATEWAY && settings.kiloGatewayEnabled ->
                AiProviderKind.KILO_GATEWAY to (catalogModels.firstOrNull()?.id ?: "kilo-auto/free")
            firebaseBuildEnabled && settings.firebaseFreeEnabled && primary.first != AiProviderKind.GEMINI_FREE_FIREBASE ->
                AiProviderKind.GEMINI_FREE_FIREBASE to "gemini-4-hydrogen"
            else -> {
                val alt = catalogModels.firstOrNull { it.id != primary.second }?.id ?: "openai-fast"
                AiProviderKind.KILO_GATEWAY to alt
            }
        }
        return primary to secondary
    }
}
