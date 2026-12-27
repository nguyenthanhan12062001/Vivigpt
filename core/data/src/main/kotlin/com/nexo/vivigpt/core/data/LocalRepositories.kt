package com.nexo.vivigpt.core.data

import android.content.Context
import com.nexo.vivigpt.core.common.MemoryPolicy
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.ChatSessionSummary
import com.nexo.vivigpt.core.model.LocalEngineSettings
import com.nexo.vivigpt.core.model.LocalModelDownloadState
import com.nexo.vivigpt.core.model.LocalModelSpec
import com.nexo.vivigpt.core.model.MemoryCategory
import com.nexo.vivigpt.core.model.MemoryEntry
import com.nexo.vivigpt.core.model.MessageRole
import com.nexo.vivigpt.core.model.ProviderUsageMetric
import com.nexo.vivigpt.core.model.SavedAnswer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
private data class StoredChatState(
    val sessions: List<ChatSessionSummary> = emptyList(),
    val messagesBySession: Map<String, List<ChatMessage>> = emptyMap(),
    val savedAnswers: List<SavedAnswer> = emptyList(),
)

class LocalChatRepository(
    context: Context,
) : ChatRepository {
    private val storeFile = File(context.filesDir, "vivigpt_chats.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    private val initial = loadFromDisk()
    private val _sessions = MutableStateFlow(initial.sessions)
    private val _messages = MutableStateFlow(initial.messagesBySession)
    private val _savedAnswers = MutableStateFlow(initial.savedAnswers)

    override val sessions: StateFlow<List<ChatSessionSummary>> = _sessions.asStateFlow()
    override val savedAnswers: StateFlow<List<SavedAnswer>> = _savedAnswers.asStateFlow()

    override fun observeMessages(sessionId: String): Flow<List<ChatMessage>> =
        _messages.map { it[sessionId].orEmpty() }

    private val _todos = MutableStateFlow<Map<String, List<com.nexo.vivigpt.core.model.TodoItem>>>(emptyMap())
    private val _richUiStates = MutableStateFlow<Map<String, Map<String, String>>>(emptyMap())
    private val _docChunks = MutableStateFlow<Map<String, List<Pair<String, String>>>>(emptyMap())

    override fun observeTodos(sessionId: String): Flow<List<com.nexo.vivigpt.core.model.TodoItem>> =
        _todos.map { it[sessionId].orEmpty() }

    override suspend fun createSession(title: String, provider: AiProviderKind): String = mutex.withLock {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val summary = ChatSessionSummary(
            id = id,
            title = title.take(64).ifBlank { "New Chat" },
            preview = "",
            updatedAtMs = now,
            provider = provider,
        )
        _sessions.value = listOf(summary) + _sessions.value
        _messages.value = _messages.value + (id to emptyList())
        persist()
        id
    }

    override suspend fun saveMessage(sessionId: String, message: ChatMessage) = mutex.withLock {
        val current = _messages.value[sessionId].orEmpty()
        _messages.value = _messages.value + (sessionId to (current + message))
        refreshSummary(sessionId, message)
        persist()
    }

    override suspend fun updateMessage(sessionId: String, message: ChatMessage) = mutex.withLock {
        val current = _messages.value[sessionId].orEmpty()
        val updated = current.map { if (it.id == message.id) message else it }
        _messages.value = _messages.value + (sessionId to updated)
        refreshSummary(sessionId, message)
        persist()
    }

    override suspend fun setSessionGenerating(sessionId: String, generating: Boolean) = mutex.withLock {
        _sessions.value = _sessions.value.map {
            if (it.id == sessionId) it.copy(isGenerating = generating) else it
        }
    }

    override suspend fun setCompactionSummary(sessionId: String, summary: String) = mutex.withLock {
        _sessions.value = _sessions.value.map {
            if (it.id == sessionId) it.copy(compactionSummary = summary) else it
        }
        persist()
    }

    override suspend fun addSessionTokens(
        sessionId: String,
        inputTokens: Long,
        outputTokens: Long,
        cachedTokens: Long,
    ) = mutex.withLock {
        _sessions.value = _sessions.value.map {
            if (it.id == sessionId) {
                it.copy(
                    totalInputTokens = it.totalInputTokens + inputTokens,
                    totalOutputTokens = it.totalOutputTokens + outputTokens,
                    totalCachedTokens = it.totalCachedTokens + cachedTokens,
                )
            } else {
                it
            }
        }
        persist()
    }

    override suspend fun saveTodos(sessionId: String, todos: List<com.nexo.vivigpt.core.model.TodoItem>) {
        mutex.withLock {
            _todos.value = _todos.value + (sessionId to todos)
        }
    }

    override suspend fun togglePinSession(sessionId: String) = mutex.withLock {
        _sessions.value = _sessions.value.map {
            if (it.id == sessionId) it.copy(isPinned = !it.isPinned) else it
        }
        persist()
    }

    override suspend fun archiveSession(sessionId: String) = mutex.withLock {
        _sessions.value = _sessions.value.map {
            if (it.id == sessionId) it.copy(isArchived = !it.isArchived) else it
        }
        persist()
    }

    override suspend fun deleteSession(sessionId: String) = mutex.withLock {
        _sessions.value = _sessions.value.filterNot { it.id == sessionId }
        _messages.value = _messages.value - sessionId
        _savedAnswers.value = _savedAnswers.value.filterNot { it.sessionId == sessionId }
        persist()
    }

    override suspend fun toggleSaveAnswer(sessionId: String, message: ChatMessage) = mutex.withLock {
        val current = _messages.value[sessionId].orEmpty()
        val newSaved = !message.isSaved
        _messages.value = _messages.value + (
            sessionId to current.map { if (it.id == message.id) it.copy(isSaved = newSaved) else it }
        )
        _savedAnswers.value = if (newSaved) {
            val sessionTitle = _sessions.value.firstOrNull { it.id == sessionId }?.title ?: "Saved Answer"
            listOf(
                SavedAnswer(
                    id = message.id,
                    sessionId = sessionId,
                    title = sessionTitle,
                    content = message.text,
                    savedAtMs = System.currentTimeMillis(),
                ),
            ) + _savedAnswers.value.filterNot { it.id == message.id }
        } else {
            _savedAnswers.value.filterNot { it.id == message.id }
        }
        persist()
    }

    override suspend fun deleteMessage(sessionId: String, messageId: String) = mutex.withLock {
        val current = _messages.value[sessionId].orEmpty()
        _messages.value = _messages.value + (sessionId to current.filterNot { it.id == messageId })
        _savedAnswers.value = _savedAnswers.value.filterNot { it.id == messageId }
        persist()
    }

    override suspend fun searchMessages(query: String): List<ChatSessionSummary> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return _sessions.value.filterNot { it.isArchived }
        val msgs = _messages.value
        return _sessions.value.filter { session ->
            !session.isArchived && (
                session.title.lowercase().contains(q) ||
                    session.preview.lowercase().contains(q) ||
                    msgs[session.id].orEmpty().any { it.text.lowercase().contains(q) }
                )
        }
    }

    override fun observeRichUiStates(messageId: String): Flow<Map<String, String>> =
        _richUiStates.map { it[messageId].orEmpty() }

    override suspend fun saveRichUiState(messageId: String, blockId: String, stateJson: String) = mutex.withLock {
        val prev = _richUiStates.value[messageId].orEmpty()
        _richUiStates.value = _richUiStates.value + (messageId to (prev + (blockId to stateJson)))
    }

    override suspend fun saveSnippet(sessionId: String, snippetId: String, title: String, content: String) = mutex.withLock {
        val item = SavedAnswer(
            id = snippetId,
            sessionId = sessionId,
            title = title.take(80).ifBlank { "Pinned Snippet" },
            content = content,
            savedAtMs = System.currentTimeMillis(),
        )
        _savedAnswers.value = listOf(item) + _savedAnswers.value.filterNot { it.id == snippetId }
        persist()
    }

    override suspend fun saveDocChunks(sessionId: String, docName: String, chunks: List<String>) = mutex.withLock {
        val prev = _docChunks.value[sessionId].orEmpty()
        val added = chunks.mapIndexed { idx, body -> "$docName #${idx + 1}" to body }
        _docChunks.value = _docChunks.value + (sessionId to (prev + added))
    }

    override suspend fun searchDocChunks(sessionId: String, query: String, limit: Int): List<Pair<String, String>> {
        val tokens = query.lowercase().split(Regex("\\s+")).filter { it.length >= 2 }
        if (tokens.isEmpty()) return emptyList()
        return _docChunks.value[sessionId].orEmpty()
            .filter { (_, body) -> tokens.any { tok -> body.lowercase().contains(tok) } }
            .take(limit)
    }

    private fun refreshSummary(sessionId: String, latestMessage: ChatMessage) {
        val now = System.currentTimeMillis()
        _sessions.value = _sessions.value.map { session ->
            if (session.id != sessionId) return@map session
            val nextTitle = if (
                (session.title == "New Chat" || session.title == "Cuộc trò chuyện mới") &&
                latestMessage.role == MessageRole.USER &&
                latestMessage.text.isNotBlank()
            ) {
                latestMessage.text.lineSequence().first().take(42)
            } else {
                session.title
            }
            val nextPreview = latestMessage.text.replace('\n', ' ').take(90)
            session.copy(
                title = nextTitle,
                preview = nextPreview,
                updatedAtMs = now,
            )
        }
    }

    private fun loadFromDisk(): StoredChatState = runCatching {
        if (storeFile.exists()) {
            json.decodeFromString<StoredChatState>(storeFile.readText())
        } else {
            StoredChatState()
        }
    }.getOrDefault(StoredChatState())

    private suspend fun persist() {
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = StoredChatState(
                    sessions = _sessions.value.map { it.copy(isGenerating = false) },
                    messagesBySession = _messages.value,
                    savedAnswers = _savedAnswers.value,
                )
                storeFile.writeText(json.encodeToString(payload))
            }
        }
    }
}

class LocalMemoryRepository(
    context: Context,
) : MemoryRepository {
    private val storeFile = File(context.filesDir, "vivigpt_memories.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    private val _memories = MutableStateFlow(load())
    override val memories: StateFlow<List<MemoryEntry>> = _memories.asStateFlow()

    override suspend fun addMemory(
        content: String,
        category: MemoryCategory,
        sourceSessionId: String?,
    ): MemoryEntry? =
        mutex.withLock {
            val trimmed = content.trim()
            if (trimmed.isEmpty()) return@withLock null
            val dup = MemoryPolicy.findDuplicate(trimmed, _memories.value)
            if (dup != null) {
                val now = System.currentTimeMillis()
                _memories.value = _memories.value.map {
                    if (it.id == dup.id) it.copy(useCount = it.useCount + 1, lastUsedAtMs = now) else it
                }
                persist()
                return@withLock null
            }
            val now = System.currentTimeMillis()
            val entry = MemoryEntry(
                id = UUID.randomUUID().toString(),
                content = trimmed,
                category = category,
                createdAtMs = now,
                useCount = 1,
                lastUsedAtMs = now,
                section = MemoryPolicy.sectionLabel(category),
                sourceSessionId = sourceSessionId,
            )
            _memories.value = listOf(entry) + _memories.value
            persist()
            entry
        }

    override suspend fun togglePin(id: String) = mutex.withLock {
        _memories.value = _memories.value.map { if (it.id == id) it.copy(isPinned = !it.isPinned) else it }
        persist()
    }

    override suspend fun deleteMemory(id: String) = mutex.withLock {
        _memories.value = _memories.value.filterNot { it.id == id }
        persist()
    }

    override suspend fun recordMemoryUsage(ids: List<String>) = mutex.withLock {
        if (ids.isEmpty()) return@withLock
        val targetIds = ids.toSet()
        val now = System.currentTimeMillis()
        _memories.value = _memories.value.map {
            if (it.id in targetIds) it.copy(useCount = it.useCount + 1, lastUsedAtMs = now) else it
        }
        persist()
    }

    override suspend fun consolidateMemories(): Int = mutex.withLock {
        val outcome = MemoryPolicy.consolidateBySection(_memories.value, nowMs = System.currentTimeMillis())
        if (outcome.createdSummaries.isEmpty()) return@withLock 0
        val updatedById = outcome.updatedOriginals.associateBy { it.id }
        _memories.value = outcome.createdSummaries + _memories.value.map { updatedById[it.id] ?: it }
        persist()
        outcome.updatedOriginals.size
    }

    override suspend fun restoreConsolidatedMemories(): Int = mutex.withLock {
        val restoredCount = _memories.value.count { it.consolidatedInto != null }
        _memories.value = _memories.value
            .filterNot { it.isSummary }
            .map { if (it.consolidatedInto != null) it.copy(consolidatedInto = null) else it }
        persist()
        restoredCount
    }

    private fun load(): List<MemoryEntry> = runCatching {
        if (storeFile.exists()) json.decodeFromString<List<MemoryEntry>>(storeFile.readText()) else emptyList()
    }.getOrDefault(emptyList())

    private suspend fun persist() {
        withContext(Dispatchers.IO) {
            runCatching { storeFile.writeText(json.encodeToString(_memories.value)) }
        }
    }
}

class LocalUsageRepository(
    context: Context,
) : UsageRepository {
    private val storeFile = File(context.filesDir, "vivigpt_usage.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    private val _metrics = MutableStateFlow(load())
    override val metrics: StateFlow<List<ProviderUsageMetric>> = _metrics.asStateFlow()

    override fun observeMetricsForPeriod(period: com.nexo.vivigpt.core.model.StatsPeriod): Flow<List<ProviderUsageMetric>> =
        metrics

    override suspend fun recordUsage(
        provider: AiProviderKind,
        modelId: String,
        inputTokens: Long,
        outputTokens: Long,
        cachedTokens: Long,
        cacheWriteTokens: Long,
        cacheReported: Boolean,
        sessionId: String?,
    ) = mutex.withLock {
        val current = _metrics.value.toMutableList()
        val index = current.indexOfFirst { it.provider == provider && it.modelId == modelId }
        val reportedInc = if (cacheReported || cachedTokens > 0L || cacheWriteTokens > 0L) 1L else 0L
        if (index >= 0) {
            val prev = current[index]
            current[index] = prev.copy(
                requests = prev.requests + 1,
                inputTokens = prev.inputTokens + inputTokens,
                outputTokens = prev.outputTokens + outputTokens,
                cachedTokens = prev.cachedTokens + cachedTokens,
                cacheWriteTokens = prev.cacheWriteTokens + cacheWriteTokens,
                cacheReportedCount = prev.cacheReportedCount + reportedInc,
            )
        } else {
            current += ProviderUsageMetric(
                provider = provider,
                modelId = modelId,
                requests = 1L,
                inputTokens = inputTokens,
                outputTokens = outputTokens,
                cachedTokens = cachedTokens,
                cacheWriteTokens = cacheWriteTokens,
                cacheReportedCount = reportedInc,
            )
        }
        _metrics.value = current
        withContext(Dispatchers.IO) {
            runCatching { storeFile.writeText(json.encodeToString(current)) }
        }
        Unit
    }

    private fun load(): List<ProviderUsageMetric> = runCatching {
        if (storeFile.exists()) json.decodeFromString<List<ProviderUsageMetric>>(storeFile.readText()) else emptyList()
    }.getOrDefault(emptyList())
}

class LocalModelCatalogRepository(
    private val context: Context,
) : LocalModelRepository {
    private val storeFile = File(context.filesDir, "vivigpt_local_models.json")
    private val settingsFile = File(context.filesDir, "vivigpt_local_engine.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    private val defaultSpecs = listOf(
        LocalModelSpec(
            id = "qwen3-1.7b-q4_k_m",
            name = "Qwen3 1.7B",
            quantId = "Qwen3-1.7B-Q4_K_M",
            sizeBytes = 1_180_000_000L,
            sizeLabel = "1.1 GB",
            minRamGb = 3,
            state = LocalModelDownloadState.NOT_DOWNLOADED,
            downloadUrl = "https://huggingface.co/Qwen/Qwen3-1.7B-GGUF/resolve/main/Qwen3-1.7B-Q4_K_M.gguf",
            architecture = "qwen3",
        ),
        LocalModelSpec(
            id = "qwen3-4b-q4_k_m",
            name = "Qwen3 4B",
            quantId = "Qwen3-4B-Q4_K_M",
            sizeBytes = 2_570_000_000L,
            sizeLabel = "2.4 GB",
            minRamGb = 6,
            state = LocalModelDownloadState.NOT_DOWNLOADED,
            downloadUrl = "https://huggingface.co/Qwen/Qwen3-4B-GGUF/resolve/main/Qwen3-4B-Q4_K_M.gguf",
            architecture = "qwen3",
        ),
        LocalModelSpec(
            id = "gemma3-4b-it-q4_k_m",
            name = "Gemma 3 4B",
            quantId = "gemma-3-4b-it-Q4_K_M",
            sizeBytes = 2_490_000_000L,
            sizeLabel = "2.4 GB",
            minRamGb = 6,
            state = LocalModelDownloadState.NOT_DOWNLOADED,
            downloadUrl = "https://huggingface.co/unsloth/gemma-3-4b-it-GGUF/resolve/main/gemma-3-4b-it-Q4_K_M.gguf",
            architecture = "gemma3",
        ),
    )

    private val _models = MutableStateFlow(loadModels())
    private val _engineSettings = MutableStateFlow(loadSettings())

    override val models: StateFlow<List<LocalModelSpec>> = _models.asStateFlow()
    override val engineSettings: StateFlow<LocalEngineSettings> = _engineSettings.asStateFlow()

    override suspend fun importGgufModel(
        name: String,
        filePath: String,
        sizeBytes: Long,
        inspection: com.nexo.vivigpt.core.model.GgufInspection?,
    ) = mutex.withLock {
        val gb = sizeBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
        val label = if (gb >= 0.1) "%.1f GB".format(gb) else "${(sizeBytes / (1024 * 1024)).coerceAtLeast(1)} MB"
        val cleanName = inspection?.modelName?.ifBlank { null } ?: name.removeSuffix(".gguf")
        val spec = LocalModelSpec(
            id = "imported-${UUID.randomUUID()}",
            name = cleanName,
            quantId = name,
            sizeBytes = sizeBytes,
            sizeLabel = label,
            minRamGb = ((sizeBytes / (1024L * 1024L * 1024L)) + 2).toInt().coerceAtLeast(2),
            contextLength = inspection?.contextLength?.takeIf { it > 0 } ?: 4096,
            state = LocalModelDownloadState.READY,
            downloadProgress = 1f,
            localFilePath = filePath,
            architecture = inspection?.architecture.orEmpty(),
            ggufVersion = inspection?.version ?: 0,
            tensorCount = inspection?.tensorCount ?: 0L,
        )
        _models.value = listOf(spec) + _models.value
        persistModels()
    }

    override suspend fun addRemoteCandidate(
        candidate: com.nexo.vivigpt.core.model.HuggingFaceModelCandidate,
    ): String = mutex.withLock {
        val existing = _models.value.firstOrNull { it.downloadUrl == candidate.downloadUrl }
        if (existing != null) return@withLock existing.id
        val sizeBytes = candidate.sizeBytes.coerceAtLeast(1L)
        val gb = sizeBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
        val label = if (gb >= 0.1) "%.1f GB".format(gb) else "${(sizeBytes / (1024 * 1024)).coerceAtLeast(1)} MB"
        val id = "hf-${candidate.repoId.replace('/', '-')}-${candidate.fileName.hashCode()}"
        val spec = LocalModelSpec(
            id = id,
            name = candidate.repoId.substringAfter('/'),
            quantId = candidate.fileName.removeSuffix(".gguf"),
            sizeBytes = sizeBytes,
            sizeLabel = label,
            minRamGb = ((sizeBytes / (1024L * 1024L * 1024L)) + 2).toInt().coerceAtLeast(2),
            state = LocalModelDownloadState.NOT_DOWNLOADED,
            downloadUrl = candidate.downloadUrl,
        )
        _models.value = listOf(spec) + _models.value
        persistModels()
        id
    }

    override suspend fun requestDownloadToggle(modelId: String) = mutex.withLock {
        _models.value = _models.value.map { spec ->
            if (spec.id != modelId) return@map spec
            when (spec.state) {
                LocalModelDownloadState.NOT_DOWNLOADED, LocalModelDownloadState.PAUSED ->
                    spec.copy(state = LocalModelDownloadState.DOWNLOADING)
                LocalModelDownloadState.DOWNLOADING ->
                    spec.copy(state = LocalModelDownloadState.PAUSED, speedMbPerSec = 0f)
                LocalModelDownloadState.READY -> spec
            }
        }
        persistModels()
    }

    override suspend fun updateModelTransfer(
        modelId: String,
        state: LocalModelDownloadState,
        progress: Float,
        speedMbPerSec: Float,
        localFilePath: String?,
        inspection: com.nexo.vivigpt.core.model.GgufInspection?,
    ) = mutex.withLock {
        _models.value = _models.value.map { spec ->
            if (spec.id != modelId) return@map spec
            spec.copy(
                state = state,
                downloadProgress = progress.coerceIn(0f, 1f),
                speedMbPerSec = speedMbPerSec.coerceAtLeast(0f),
                localFilePath = localFilePath ?: spec.localFilePath,
                contextLength = inspection?.contextLength?.takeIf { it > 0 } ?: spec.contextLength,
                architecture = inspection?.architecture?.ifBlank { null } ?: spec.architecture,
                ggufVersion = inspection?.version ?: spec.ggufVersion,
                tensorCount = inspection?.tensorCount ?: spec.tensorCount,
            )
        }
        persistModels()
    }

    override suspend fun removeModel(modelId: String) = mutex.withLock {
        val target = _models.value.firstOrNull { it.id == modelId }
        target?.localFilePath?.let { path ->
            runCatching {
                val f = File(path)
                if (f.exists() && f.canonicalPath.startsWith(context.noBackupFilesDir.canonicalPath)) {
                    f.delete()
                }
            }
        }
        val partFile = File(File(context.noBackupFilesDir, "local-models"), "$modelId.part")
        if (partFile.exists()) runCatching { partFile.delete() }
        _models.value = _models.value.filterNot { it.id == modelId }
        persistModels()
    }

    override suspend fun updateEngineSettings(settings: LocalEngineSettings) {
        mutex.withLock {
            _engineSettings.value = settings
            withContext(Dispatchers.IO) {
                runCatching { settingsFile.writeText(json.encodeToString(settings)) }
            }
        }
    }

    private fun loadModels(): List<LocalModelSpec> {
        val loaded = runCatching {
            if (storeFile.exists()) json.decodeFromString<List<LocalModelSpec>>(storeFile.readText())
            else defaultSpecs
        }.getOrDefault(defaultSpecs)
        val urlById = defaultSpecs.associateBy { it.id }
        return loaded.map { item ->
            val fallback = urlById[item.id]
            item.copy(
                downloadUrl = item.downloadUrl ?: fallback?.downloadUrl,
                architecture = item.architecture.ifBlank { fallback?.architecture.orEmpty() },
            )
        }
    }

    private fun loadSettings(): LocalEngineSettings = runCatching {
        if (settingsFile.exists()) json.decodeFromString<LocalEngineSettings>(settingsFile.readText())
        else LocalEngineSettings()
    }.getOrDefault(LocalEngineSettings())

    private suspend fun persistModels() {
        withContext(Dispatchers.IO) {
            runCatching { storeFile.writeText(json.encodeToString(_models.value)) }
        }
    }
}
