package com.nexo.vivigpt.core.data

import android.content.Context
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

    override suspend fun addMemory(content: String, category: MemoryCategory) {
        mutex.withLock {
            val trimmed = content.trim()
            if (trimmed.isEmpty()) return@withLock
            val entry = MemoryEntry(
                id = UUID.randomUUID().toString(),
                content = trimmed,
                category = category,
                createdAtMs = System.currentTimeMillis(),
            )
            _memories.value = listOf(entry) + _memories.value
            persist()
        }
    }

    override suspend fun togglePin(id: String) = mutex.withLock {
        _memories.value = _memories.value.map { if (it.id == id) it.copy(isPinned = !it.isPinned) else it }
        persist()
    }

    override suspend fun deleteMemory(id: String) = mutex.withLock {
        _memories.value = _memories.value.filterNot { it.id == id }
        persist()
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

    override suspend fun recordUsage(
        provider: AiProviderKind,
        modelId: String,
        inputTokens: Long,
        outputTokens: Long,
        cachedTokens: Long,
    ) = mutex.withLock {
        val current = _metrics.value.toMutableList()
        val index = current.indexOfFirst { it.provider == provider && it.modelId == modelId }
        if (index >= 0) {
            val prev = current[index]
            current[index] = prev.copy(
                requests = prev.requests + 1,
                inputTokens = prev.inputTokens + inputTokens,
                outputTokens = prev.outputTokens + outputTokens,
                cachedTokens = prev.cachedTokens + cachedTokens,
            )
        } else {
            current += ProviderUsageMetric(
                provider = provider,
                modelId = modelId,
                requests = 1L,
                inputTokens = inputTokens,
                outputTokens = outputTokens,
                cachedTokens = cachedTokens,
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
    context: Context,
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
        ),
        LocalModelSpec(
            id = "qwen3-4b-q4_k_m",
            name = "Qwen3 4B",
            quantId = "Qwen3-4B-Q4_K_M",
            sizeBytes = 2_570_000_000L,
            sizeLabel = "2.4 GB",
            minRamGb = 6,
            state = LocalModelDownloadState.NOT_DOWNLOADED,
        ),
        LocalModelSpec(
            id = "gemma3-4b-it-q4_k_m",
            name = "Gemma 3 4B",
            quantId = "gemma-3-4b-it-Q4_K_M",
            sizeBytes = 2_460_000_000L,
            sizeLabel = "2.3 GB",
            minRamGb = 6,
            state = LocalModelDownloadState.NOT_DOWNLOADED,
        ),
    )

    private val _models = MutableStateFlow(loadModels())
    private val _engineSettings = MutableStateFlow(loadSettings())

    override val models: StateFlow<List<LocalModelSpec>> = _models.asStateFlow()
    override val engineSettings: StateFlow<LocalEngineSettings> = _engineSettings.asStateFlow()

    override suspend fun importGgufModel(name: String, filePath: String, sizeBytes: Long) = mutex.withLock {
        val gb = sizeBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
        val label = if (gb >= 0.1) "%.1f GB".format(gb) else "${(sizeBytes / (1024 * 1024)).coerceAtLeast(1)} MB"
        val spec = LocalModelSpec(
            id = "imported-${UUID.randomUUID()}",
            name = name.removeSuffix(".gguf"),
            quantId = name,
            sizeBytes = sizeBytes,
            sizeLabel = label,
            minRamGb = 4,
            state = LocalModelDownloadState.READY,
            downloadProgress = 1f,
            localFilePath = filePath,
        )
        _models.value = listOf(spec) + _models.value
        persistModels()
    }

    override suspend fun requestDownloadToggle(modelId: String) = mutex.withLock {
        // Phase 1 UI state toggle (WorkManager HuggingFace downloader arrives in Phase 2)
        _models.value = _models.value.map { spec ->
            if (spec.id != modelId) return@map spec
            when (spec.state) {
                LocalModelDownloadState.NOT_DOWNLOADED, LocalModelDownloadState.PAUSED ->
                    spec.copy(state = LocalModelDownloadState.PAUSED)
                LocalModelDownloadState.DOWNLOADING ->
                    spec.copy(state = LocalModelDownloadState.PAUSED)
                LocalModelDownloadState.READY -> spec
            }
        }
        persistModels()
    }

    override suspend fun removeModel(modelId: String) = mutex.withLock {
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

    private fun loadModels(): List<LocalModelSpec> = runCatching {
        if (storeFile.exists()) json.decodeFromString<List<LocalModelSpec>>(storeFile.readText())
        else defaultSpecs
    }.getOrDefault(defaultSpecs)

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
