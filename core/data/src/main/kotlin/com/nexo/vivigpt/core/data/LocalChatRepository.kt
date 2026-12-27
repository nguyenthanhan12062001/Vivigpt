package com.nexo.vivigpt.core.data

import android.content.Context
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.ChatSessionSummary
import com.nexo.vivigpt.core.model.MessageRole
import com.nexo.vivigpt.core.model.SavedAnswer
import com.nexo.vivigpt.core.model.TodoItem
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

    private val _todos = MutableStateFlow<Map<String, List<TodoItem>>>(emptyMap())
    private val _richUiStates = MutableStateFlow<Map<String, Map<String, String>>>(emptyMap())
    private val _docChunks = MutableStateFlow<Map<String, List<Pair<String, String>>>>(emptyMap())

    override fun observeTodos(sessionId: String): Flow<List<TodoItem>> =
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

    override suspend fun saveTodos(sessionId: String, todos: List<TodoItem>) {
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
