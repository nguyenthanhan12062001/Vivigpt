package com.nexo.vivigpt.feature.chat.impl

import com.nexo.vivigpt.core.common.LocalRagEngine
import com.nexo.vivigpt.core.common.SearchPassages
import com.nexo.vivigpt.core.data.ChatRepository
import com.nexo.vivigpt.core.llm.AiGatewayException
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.AppSettingsState
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.SearchDepth
import com.nexo.vivigpt.core.model.TurnActivityStep
import com.nexo.vivigpt.core.model.WebCitation
import com.nexo.vivigpt.feature.web.api.WebGroundingBridge
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import java.net.URI

internal data class TurnWebGroundingResult(
    val citations: List<WebCitation>,
    val deepReadExcerpts: String,
)

internal object ChatWebGroundingRunner {

    suspend fun runWebSearchIfNeeded(
        webGroundingBridge: WebGroundingBridge?,
        settings: AppSettingsState,
        history: List<ChatMessage>,
        prompt: String,
        customSearchQueries: List<String>,
        activitySteps: MutableList<TurnActivityStep>,
        onSearchStateChanged: (Boolean) -> Unit,
        pushActivity: (String?) -> Unit,
    ): TurnWebGroundingResult {
        val isOffline = settings.activeProvider == AiProviderKind.LOCAL_GGUF
        val isExplicitWebFollowUp = ChatCommandHelper.isFollowUpSearchCommand(prompt)
        val shouldSearchWeb = webGroundingBridge != null && (
            customSearchQueries.isNotEmpty() || if (isOffline) {
                settings.allowWebSearchOnOfflineModels && settings.offlineWebSearchToggleInChat
            } else {
                when (settings.searchDepth) {
                    SearchDepth.OFF -> false
                    SearchDepth.AUTO -> isExplicitWebFollowUp || ChatCommandHelper.shouldAutoSearchWeb(prompt)
                    else -> true
                }
            }
        )
        if (!shouldSearchWeb) return TurnWebGroundingResult(emptyList(), "")

        onSearchStateChanged(true)
        val effectiveDepth = if (settings.searchDepth == SearchDepth.OFF) SearchDepth.AUTO else settings.searchDepth
        val promptUrls = ChatCommandHelper.extractUrls(prompt)
        val queriesToRun = if (customSearchQueries.isNotEmpty()) {
            customSearchQueries
        } else {
            val searchQuery = ChatCommandHelper.resolveWebSearchQuery(prompt, history, isExplicitWebFollowUp)
                .replace(Regex("""https?://\S+"""), " ")
                .trim()
                .ifBlank { prompt }
            listOf(searchQuery)
        }
        activitySteps += TurnActivityStep(
            label = if (queriesToRun.size > 1) "Researching ${queriesToRun.size} angles" else "Searching web",
            detail = queriesToRun.first().take(64),
            done = false,
        )
        pushActivity("Searching web...")
        val providerApiKey = settings.searchApiKeysByProvider[settings.searchProvider]
            ?.takeIf { it.isNotBlank() } ?: settings.searchApiKey
        val searchResults = coroutineScope {
            queriesToRun.map { q ->
                async {
                    val primary = webGroundingBridge?.search(
                        query = q.take(240),
                        depth = effectiveDepth,
                        providerId = settings.searchProvider,
                        apiKey = providerApiKey,
                    )?.getOrNull().orEmpty()
                    if (primary.isNotEmpty() || settings.searchProvider.equals("keyless", ignoreCase = true)) {
                        primary
                    } else {
                        webGroundingBridge?.search(
                            query = q.take(240),
                            depth = effectiveDepth,
                            providerId = "keyless",
                            apiKey = "",
                        )?.getOrNull().orEmpty()
                    }
                }
            }.awaitAll().flatten()
        }
        val directCitations = promptUrls.map { url ->
            val domain = runCatching { URI(url).host.orEmpty().removePrefix("www.") }.getOrDefault(url)
            WebCitation(title = domain, url = url, domain = domain, snippet = "Direct URL provided by user")
        }
        val citations = (directCitations + searchResults).distinctBy { it.url.trimEnd('/').lowercase() }
        activitySteps[activitySteps.lastIndex] = activitySteps.last().copy(
            done = true,
            detail = if (citations.isNotEmpty()) "${citations.size} sources found" else "No external results",
        )
        pushActivity(if (citations.isNotEmpty()) "Found ${citations.size} sources" else "Analyzing...")

        var deepReadExcerpts = ""
        var enrichedCitations = citations
        if (citations.isNotEmpty()) {
            val fetchCount = when (effectiveDepth) {
                SearchDepth.MAX_RESEARCH -> 4
                SearchDepth.DEEP_RESEARCH, SearchDepth.DEEP -> 3
                else -> 2
            }
            val tavilyKey = settings.searchApiKeysByProvider["tavily"] ?: settings.searchApiKey
            activitySteps += TurnActivityStep(
                label = "Reading sources",
                detail = "Top $fetchCount pages",
                done = false,
            )
            pushActivity("Reading $fetchCount sources...")
            val targets = citations.take(fetchCount)
            val discoveredImages = mutableMapOf<String, String>()
            val excerpts = coroutineScope {
                targets.mapIndexed { idx, source ->
                    async {
                        val pageText = withTimeoutOrNull(6_500L) {
                            webGroundingBridge?.fetchPage(source.url, tavilyExtractKey = tavilyKey)?.getOrNull()
                        }.orEmpty()
                        if (pageText.isBlank()) return@async null
                        val pageImageUrl = pageText.lineSequence()
                            .firstOrNull { it.startsWith("Image: ") }
                            ?.removePrefix("Image: ")
                            ?.trim()
                            ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
                        if (pageImageUrl != null && source.imageUrl.isBlank()) {
                            synchronized(discoveredImages) {
                                discoveredImages[source.url] = pageImageUrl
                            }
                        }
                        val paragraphs = pageText.split(Regex("\\n{2,}|\\n"))
                            .map { it.trim() }
                            .filter { it.length > 40 && !it.startsWith("Image: ") }
                        val passage = if (paragraphs.isNotEmpty()) {
                            SearchPassages.topPassages(prompt, paragraphs, limit = 4)
                                .joinToString("\n")
                                .take(1_400)
                        } else {
                            pageText.take(1_000)
                        }
                        "[Source ${idx + 1} full read: ${source.domain} — ${source.url}]\n$passage"
                    }
                }.awaitAll().filterNotNull()
            }
            if (discoveredImages.isNotEmpty()) {
                enrichedCitations = citations.map { cit ->
                    val found = discoveredImages[cit.url]
                    if (cit.imageUrl.isBlank() && found != null) cit.copy(imageUrl = found) else cit
                }
            }
            activitySteps[activitySteps.lastIndex] = activitySteps.last().copy(
                done = true,
                detail = "${excerpts.size} pages digested",
            )
            deepReadExcerpts = excerpts.joinToString("\n\n")
        }
        onSearchStateChanged(false)
        return TurnWebGroundingResult(enrichedCitations, deepReadExcerpts)
    }

    suspend fun buildRagExcerpts(
        isTemporaryChat: Boolean,
        sessionId: String,
        prompt: String,
        tempDocChunks: Map<String, List<Pair<String, String>>>,
        chatRepository: ChatRepository,
        activitySteps: MutableList<TurnActivityStep>,
    ): String {
        val ragHits = if (isTemporaryChat) {
            LocalRagEngine.rankInMemoryChunks(prompt, tempDocChunks[sessionId].orEmpty(), limit = 5)
        } else {
            runCatching { chatRepository.searchDocChunks(sessionId, prompt, limit = 5) }.getOrDefault(emptyList())
        }
        if (ragHits.isNotEmpty()) {
            activitySteps += TurnActivityStep(
                label = "Local RAG",
                detail = "${ragHits.size} doc excerpts",
                done = true,
            )
        }
        return LocalRagEngine.formatRagExcerpts(ragHits)
    }

    fun mapGatewayError(e: Exception): String = when (e) {
        is AiGatewayException -> when (e.code) {
            AiGatewayException.ErrorCode.INVALID_API_KEY ->
                "API key không hợp lệ hoặc đã bị thu hồi. Hãy kiểm tra lại trong Cài đặt → Nhà cung cấp AI.\n(${e.message})"
            AiGatewayException.ErrorCode.MODEL_NOT_FOUND ->
                "Model không khả dụng cho key này (404). Hãy bấm Kiểm tra Key để tải danh sách model được cấp.\n(${e.message})"
            AiGatewayException.ErrorCode.QUOTA_EXCEEDED ->
                "Đã vượt giới hạn quota / rate-limit (429). Bạn có thể thêm nhiều key vào pool hoặc đổi model.\n(${e.message})"
            AiGatewayException.ErrorCode.LOCATION_BLOCKED ->
                "Khu vực mạng hiện tại chưa được Gemini API hỗ trợ.\n(${e.message})"
            AiGatewayException.ErrorCode.SAFETY_BLOCKED ->
                "Nội dung phản hồi bị bộ lọc an toàn chặn.\n(${e.message})"
            else -> e.message ?: "AI request failed."
        }
        else -> e.localizedMessage ?: "Request failed. Please check connection and try again."
    }

    fun buildRawErrorDetail(e: Exception): String = buildString {
        append(e::class.java.simpleName)
        if (!e.message.isNullOrBlank()) append(": ").append(e.message)
        e.cause?.let { cause ->
            append("\nCause: ").append(cause::class.java.simpleName)
            if (!cause.message.isNullOrBlank()) append(": ").append(cause.message)
        }
    }
}
