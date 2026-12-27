package com.nexo.vivigpt.core.data

import android.content.Context
import com.nexo.vivigpt.core.common.MemoryPolicy
import com.nexo.vivigpt.core.data.db.DocChunkEntity
import com.nexo.vivigpt.core.data.db.MemoryEntity
import com.nexo.vivigpt.core.data.db.MessageEntity
import com.nexo.vivigpt.core.data.db.RichUiStateEntity
import com.nexo.vivigpt.core.data.db.SavedAnswerEntity
import com.nexo.vivigpt.core.data.db.SessionEntity
import com.nexo.vivigpt.core.data.db.SessionTodoEntity
import com.nexo.vivigpt.core.data.db.UsageAggregateRow
import com.nexo.vivigpt.core.data.db.UsageEventEntity
import com.nexo.vivigpt.core.data.db.ViviDao
import com.nexo.vivigpt.core.data.db.WebCacheEntity
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.AnswerVersion
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.ChatSessionSummary
import com.nexo.vivigpt.core.model.ChatTurnMetrics
import com.nexo.vivigpt.core.model.ComparisonTable
import com.nexo.vivigpt.core.model.MemoryCategory
import com.nexo.vivigpt.core.model.MemoryEntry
import com.nexo.vivigpt.core.model.MessageRole
import com.nexo.vivigpt.core.model.ProviderUsageMetric
import com.nexo.vivigpt.core.model.SavedAnswer
import com.nexo.vivigpt.core.model.StatsPeriod
import com.nexo.vivigpt.core.model.TodoItem
import com.nexo.vivigpt.core.model.TodoStatus
import com.nexo.vivigpt.core.model.WebCitation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Calendar
import java.util.UUID

@Serializable
private data class LegacyStoredChatState(
    val sessions: List<ChatSessionSummary> = emptyList(),
    val messagesBySession: Map<String, List<ChatMessage>> = emptyMap(),
    val savedAnswers: List<SavedAnswer> = emptyList(),
)

private val roomJson = Json { ignoreUnknownKeys = true }

class RoomChatRepository(
    context: Context,
    private val dao: ViviDao,
) : ChatRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val legacyFile = File(context.filesDir, "vivigpt_chats.json")
    private val migratedFlag = File(context.filesDir, "vivigpt_room_chats_migrated_v1.flag")
    private val migrationMutex = Mutex()
    private val writeMutex = Mutex()
    private val generatingIds = MutableStateFlow<Set<String>>(emptySet())

    init {
        scope.launch { ensureMigrated() }
    }

    override val sessions: StateFlow<List<ChatSessionSummary>> = combine(
        dao.observeSessions(),
        generatingIds,
    ) { rows, genIds ->
        rows.map { row ->
            ChatSessionSummary(
                id = row.id,
                title = row.title,
                preview = row.preview,
                updatedAtMs = row.updatedAtMs,
                isPinned = row.isPinned,
                isArchived = row.isArchived,
                isGenerating = row.id in genIds,
                provider = runCatching { AiProviderKind.valueOf(row.providerName) }
                    .getOrDefault(AiProviderKind.GEMINI_FREE_FIREBASE),
                compactionSummary = row.compactionSummary,
                totalInputTokens = row.totalInputTokens,
                totalOutputTokens = row.totalOutputTokens,
                totalCachedTokens = row.totalCachedTokens,
            )
        }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    override val savedAnswers: StateFlow<List<SavedAnswer>> = dao.observeSavedAnswers()
        .map { rows ->
            rows.map { row ->
                SavedAnswer(
                    id = row.id,
                    sessionId = row.sessionId,
                    title = row.title,
                    content = row.content,
                    savedAtMs = row.savedAtMs,
                )
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    override fun observeMessages(sessionId: String): Flow<List<ChatMessage>> =
        dao.observeMessages(sessionId).map { rows -> rows.map { it.toDomain() } }

    override fun observeTodos(sessionId: String): Flow<List<TodoItem>> =
        dao.observeTodos(sessionId).map { rows ->
            rows.map { row ->
                TodoItem(
                    id = row.id,
                    content = row.content,
                    status = runCatching { TodoStatus.valueOf(row.status) }.getOrDefault(TodoStatus.PENDING),
                )
            }
        }

    override suspend fun createSession(title: String, provider: AiProviderKind): String {
        ensureMigrated()
        return writeMutex.withLock {
            val id = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            dao.upsertSession(
                SessionEntity(
                    id = id,
                    title = title.take(64).ifBlank { "New Chat" },
                    preview = "",
                    updatedAtMs = now,
                    providerName = provider.name,
                ),
            )
            id
        }
    }

    override suspend fun saveMessage(sessionId: String, message: ChatMessage) {
        ensureMigrated()
        writeMutex.withLock {
            ensureSessionRowExists(sessionId)
            dao.upsertMessage(message.toEntity(sessionId))
            refreshSessionSummary(sessionId, message)
        }
    }

    override suspend fun updateMessage(sessionId: String, message: ChatMessage) {
        ensureMigrated()
        writeMutex.withLock {
            ensureSessionRowExists(sessionId)
            dao.upsertMessage(message.toEntity(sessionId))
            refreshSessionSummary(sessionId, message)
        }
    }

    override suspend fun setSessionGenerating(sessionId: String, generating: Boolean) {
        generatingIds.value = if (generating) {
            generatingIds.value + sessionId
        } else {
            generatingIds.value - sessionId
        }
    }

    override suspend fun setCompactionSummary(sessionId: String, summary: String) {
        ensureMigrated()
        dao.setCompactionSummary(sessionId, summary)
    }

    override suspend fun addSessionTokens(
        sessionId: String,
        inputTokens: Long,
        outputTokens: Long,
        cachedTokens: Long,
    ) {
        ensureMigrated()
        dao.addSessionTokens(sessionId, inputTokens, outputTokens, cachedTokens)
    }

    override suspend fun saveTodos(sessionId: String, todos: List<TodoItem>) {
        ensureMigrated()
        dao.replaceTodos(
            sessionId = sessionId,
            todos = todos.mapIndexed { idx, item ->
                SessionTodoEntity(
                    id = item.id,
                    sessionId = sessionId,
                    content = item.content,
                    status = item.status.name,
                    orderIndex = idx,
                )
            },
        )
    }

    override suspend fun togglePinSession(sessionId: String) {
        ensureMigrated()
        dao.togglePinSession(sessionId)
    }

    override suspend fun archiveSession(sessionId: String) {
        ensureMigrated()
        dao.toggleArchiveSession(sessionId)
    }

    override suspend fun deleteSession(sessionId: String) {
        ensureMigrated()
        writeMutex.withLock {
            generatingIds.value = generatingIds.value - sessionId
            dao.deleteSessionCascade(sessionId)
        }
    }

    override suspend fun toggleSaveAnswer(sessionId: String, message: ChatMessage) {
        ensureMigrated()
        writeMutex.withLock {
            val newSaved = !message.isSaved
            dao.setMessageSaved(message.id, newSaved)
            if (newSaved) {
                val sessionTitle = dao.getSession(sessionId)?.title ?: "Saved Answer"
                dao.upsertSavedAnswer(
                    SavedAnswerEntity(
                        id = message.id,
                        sessionId = sessionId,
                        title = sessionTitle,
                        content = message.text,
                        savedAtMs = System.currentTimeMillis(),
                    ),
                )
            } else {
                dao.deleteSavedAnswer(message.id)
            }
        }
    }

    override suspend fun deleteMessage(sessionId: String, messageId: String) {
        ensureMigrated()
        writeMutex.withLock {
            dao.deleteSavedAnswer(messageId)
            dao.deleteMessageById(messageId)
        }
    }

    override suspend fun searchMessages(query: String): List<ChatSessionSummary> {
        ensureMigrated()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return sessions.value.filterNot { it.isArchived }
        }
        val escapedLike = "%" + trimmed
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_") + "%"
        val ftsMatch = buildFtsMatchQuery(trimmed)
        val genIds = generatingIds.value
        val rows = if (ftsMatch != null) {
            runCatching { dao.searchSessionsFts(ftsMatch = ftsMatch, likeQuery = escapedLike) }
                .getOrElse { dao.searchSessionsLike(escapedLike) }
        } else {
            dao.searchSessionsLike(escapedLike)
        }
        return rows.map { row ->
            ChatSessionSummary(
                id = row.id,
                title = row.title,
                preview = row.preview,
                updatedAtMs = row.updatedAtMs,
                isPinned = row.isPinned,
                isArchived = row.isArchived,
                isGenerating = row.id in genIds,
                provider = runCatching { AiProviderKind.valueOf(row.providerName) }
                    .getOrDefault(AiProviderKind.GEMINI_FREE_FIREBASE),
                compactionSummary = row.compactionSummary,
                totalInputTokens = row.totalInputTokens,
                totalOutputTokens = row.totalOutputTokens,
                totalCachedTokens = row.totalCachedTokens,
            )
        }
    }

    override fun observeRichUiStates(messageId: String): Flow<Map<String, String>> =
        dao.observeRichUiStates(messageId).map { rows ->
            rows.associate { it.blockId to it.stateJson }
        }

    override suspend fun saveRichUiState(messageId: String, blockId: String, stateJson: String) {
        ensureMigrated()
        dao.upsertRichUiState(
            RichUiStateEntity(
                messageId = messageId,
                blockId = blockId,
                stateJson = stateJson,
                updatedAtMs = System.currentTimeMillis(),
            ),
        )
    }

    override suspend fun saveSnippet(sessionId: String, snippetId: String, title: String, content: String) {
        ensureMigrated()
        writeMutex.withLock {
            ensureSessionRowExists(sessionId)
            dao.upsertSavedAnswer(
                SavedAnswerEntity(
                    id = snippetId,
                    sessionId = sessionId,
                    title = title.take(80).ifBlank { "Pinned Snippet" },
                    content = content,
                    savedAtMs = System.currentTimeMillis(),
                ),
            )
        }
    }

    override suspend fun saveDocChunks(sessionId: String, docName: String, chunks: List<String>) {
        if (chunks.isEmpty()) return
        ensureMigrated()
        writeMutex.withLock {
            ensureSessionRowExists(sessionId)
            val now = System.currentTimeMillis()
            dao.insertDocChunks(
                chunks.mapIndexed { idx, chunk ->
                    DocChunkEntity(
                        sessionId = sessionId,
                        docName = docName,
                        chunkIndex = idx,
                        content = chunk,
                        createdAtMs = now,
                    )
                },
            )
        }
    }

    override suspend fun searchDocChunks(sessionId: String, query: String, limit: Int): List<Pair<String, String>> {
        ensureMigrated()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val escapedLike = "%" + trimmed
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_") + "%"
        val ftsMatch = buildFtsMatchQuery(trimmed)
        val rows = if (ftsMatch != null) {
            runCatching { dao.searchDocChunksFts(sessionId, ftsMatch, limit) }
                .getOrElse { dao.searchDocChunksLike(sessionId, escapedLike, limit) }
        } else {
            dao.searchDocChunksLike(sessionId, escapedLike, limit)
        }
        return rows.map { "${it.docName} #${it.chunkIndex + 1}" to it.content }
    }

    private suspend fun ensureSessionRowExists(sessionId: String) {
        if (dao.getSession(sessionId) == null) {
            dao.upsertSession(
                SessionEntity(
                    id = sessionId,
                    title = "New Chat",
                    preview = "",
                    updatedAtMs = System.currentTimeMillis(),
                    providerName = AiProviderKind.GEMINI_FREE_FIREBASE.name,
                ),
            )
        }
    }

    private suspend fun refreshSessionSummary(sessionId: String, latestMessage: ChatMessage) {
        val current = dao.getSession(sessionId) ?: return
        val nextTitle = if (
            (current.title == "New Chat" || current.title == "Cuộc trò chuyện mới") &&
            latestMessage.role == MessageRole.USER &&
            latestMessage.text.isNotBlank()
        ) {
            latestMessage.text.lineSequence().first().take(42)
        } else {
            current.title
        }
        val nextPreview = latestMessage.text.replace('\n', ' ').take(90)
        dao.upsertSession(
            current.copy(
                title = nextTitle,
                preview = nextPreview,
                updatedAtMs = System.currentTimeMillis(),
            ),
        )
    }

    private suspend fun ensureMigrated() {
        if (migratedFlag.exists()) return
        migrationMutex.withLock {
            if (migratedFlag.exists()) return@withLock
            if (legacyFile.exists()) {
                runCatching {
                    val legacy = roomJson.decodeFromString<LegacyStoredChatState>(legacyFile.readText())
                    legacy.sessions.forEach { summary ->
                        dao.upsertSession(
                            SessionEntity(
                                id = summary.id,
                                title = summary.title,
                                preview = summary.preview,
                                updatedAtMs = summary.updatedAtMs,
                                isPinned = summary.isPinned,
                                isArchived = summary.isArchived,
                                providerName = summary.provider.name,
                                compactionSummary = summary.compactionSummary,
                                totalInputTokens = summary.totalInputTokens,
                                totalOutputTokens = summary.totalOutputTokens,
                                totalCachedTokens = summary.totalCachedTokens,
                            ),
                        )
                    }
                    legacy.messagesBySession.forEach { (sid, msgs) ->
                        dao.insertMessages(msgs.map { it.toEntity(sid) })
                    }
                    legacy.savedAnswers.forEach { ans ->
                        dao.upsertSavedAnswer(
                            SavedAnswerEntity(
                                id = ans.id,
                                sessionId = ans.sessionId,
                                title = ans.title,
                                content = ans.content,
                                savedAtMs = ans.savedAtMs,
                            ),
                        )
                    }
                }
            }
            runCatching { migratedFlag.writeText("1") }
        }
    }

    private fun buildFtsMatchQuery(raw: String): String? {
        val tokens = Regex("[\\p{L}\\p{N}_]+")
            .findAll(raw)
            .map { it.value.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (tokens.isEmpty()) return null
        return tokens.joinToString(" ") { "$it*" }
    }

    private fun ChatMessage.toEntity(sessionId: String): MessageEntity =
        MessageEntity(
            id = id,
            sessionId = sessionId,
            role = role.name,
            text = text,
            reasoningText = reasoningText,
            reasoningDurationMs = reasoningDurationMs,
            citationsJson = roomJson.encodeToString(citations),
            comparisonTableJson = comparisonTable?.let { roomJson.encodeToString(it) },
            versionsJson = roomJson.encodeToString(versions),
            activeVersionIndex = activeVersionIndex,
            isSaved = isSaved,
            isStreaming = isStreaming,
            isError = isError,
            modelDisplayName = modelDisplayName,
            quotedText = quotedText,
            attachmentsJson = roomJson.encodeToString(attachments),
            createdAtMs = createdAtMs,
            turnMetricsJson = turnMetrics?.let { roomJson.encodeToString(it) },
        )

    private fun MessageEntity.toDomain(): ChatMessage =
        ChatMessage(
            id = id,
            role = runCatching { MessageRole.valueOf(role) }.getOrDefault(MessageRole.USER),
            text = text,
            reasoningText = reasoningText,
            reasoningDurationMs = reasoningDurationMs,
            citations = runCatching { roomJson.decodeFromString<List<WebCitation>>(citationsJson) }
                .getOrDefault(emptyList()),
            comparisonTable = comparisonTableJson?.let { raw ->
                runCatching { roomJson.decodeFromString<ComparisonTable>(raw) }.getOrNull()
            },
            versions = runCatching { roomJson.decodeFromString<List<AnswerVersion>>(versionsJson) }
                .getOrDefault(emptyList()),
            activeVersionIndex = activeVersionIndex,
            isSaved = isSaved,
            isStreaming = isStreaming,
            isError = isError,
            modelDisplayName = modelDisplayName,
            quotedText = quotedText,
            attachments = runCatching { roomJson.decodeFromString<List<String>>(attachmentsJson) }
                .getOrDefault(emptyList()),
            createdAtMs = createdAtMs,
            turnMetrics = turnMetricsJson?.let { raw ->
                runCatching { roomJson.decodeFromString<ChatTurnMetrics>(raw) }.getOrNull()
            },
        )
}

class RoomMemoryRepository(
    context: Context,
    private val dao: ViviDao,
) : MemoryRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val legacyFile = File(context.filesDir, "vivigpt_memories.json")
    private val migratedFlag = File(context.filesDir, "vivigpt_room_memories_migrated_v1.flag")
    private val migrationMutex = Mutex()

    init {
        scope.launch { ensureMigrated() }
    }

    override val memories: StateFlow<List<MemoryEntry>> = dao.observeMemories()
        .map { rows -> rows.map { it.toDomain() } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    override suspend fun addMemory(
        content: String,
        category: MemoryCategory,
        sourceSessionId: String?,
    ): MemoryEntry? {
        ensureMigrated()
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return null
        val current = dao.getAllMemories().map { it.toDomain() }
        val dup = MemoryPolicy.findDuplicate(trimmed, current)
        if (dup != null) {
            dao.incrementMemoryUsage(listOf(dup.id), System.currentTimeMillis())
            return null
        }
        val entry = MemoryEntry(
            id = UUID.randomUUID().toString(),
            content = trimmed,
            category = category,
            isPinned = false,
            createdAtMs = System.currentTimeMillis(),
            useCount = 1,
            lastUsedAtMs = System.currentTimeMillis(),
            section = MemoryPolicy.sectionLabel(category),
            sourceSessionId = sourceSessionId,
        )
        dao.upsertMemory(entry.toEntity())
        return entry
    }

    override suspend fun togglePin(id: String) {
        ensureMigrated()
        dao.togglePinMemory(id)
    }

    override suspend fun deleteMemory(id: String) {
        ensureMigrated()
        dao.deleteMemory(id)
    }

    override suspend fun recordMemoryUsage(ids: List<String>) {
        if (ids.isEmpty()) return
        ensureMigrated()
        dao.incrementMemoryUsage(ids.distinct(), System.currentTimeMillis())
    }

    override suspend fun consolidateMemories(): Int {
        ensureMigrated()
        val current = dao.getAllMemories().map { it.toDomain() }
        val outcome = MemoryPolicy.consolidateBySection(current, nowMs = System.currentTimeMillis())
        if (outcome.createdSummaries.isEmpty()) return 0
        dao.upsertMemories((outcome.updatedOriginals + outcome.createdSummaries).map { it.toEntity() })
        return outcome.updatedOriginals.size
    }

    override suspend fun restoreConsolidatedMemories(): Int {
        ensureMigrated()
        val restored = dao.clearAllConsolidatedPointers()
        dao.deleteSummaryMemories()
        return restored
    }

    private fun MemoryEntity.toDomain(): MemoryEntry = MemoryEntry(
        id = id,
        content = content,
        category = runCatching { MemoryCategory.valueOf(category) }.getOrDefault(MemoryCategory.FACT),
        isPinned = isPinned,
        createdAtMs = createdAtMs,
        useCount = useCount,
        lastUsedAtMs = lastUsedAtMs,
        consolidatedInto = consolidatedInto,
        isSummary = isSummary,
        section = section,
        sourceSessionId = sourceSessionId,
    )

    private fun MemoryEntry.toEntity(): MemoryEntity = MemoryEntity(
        id = id,
        content = content,
        category = category.name,
        isPinned = isPinned,
        createdAtMs = createdAtMs,
        useCount = useCount,
        lastUsedAtMs = lastUsedAtMs,
        consolidatedInto = consolidatedInto,
        isSummary = isSummary,
        section = section.ifBlank { MemoryPolicy.sectionLabel(category) },
        sourceSessionId = sourceSessionId,
    )

    private suspend fun ensureMigrated() {
        if (migratedFlag.exists()) return
        migrationMutex.withLock {
            if (migratedFlag.exists()) return@withLock
            if (legacyFile.exists()) {
                runCatching {
                    val items = roomJson.decodeFromString<List<MemoryEntry>>(legacyFile.readText())
                    items.forEach { item -> dao.upsertMemory(item.toEntity()) }
                }
            }
            runCatching { migratedFlag.writeText("1") }
        }
    }
}

class RoomUsageRepository(
    context: Context,
    private val dao: ViviDao,
) : UsageRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val legacyFile = File(context.filesDir, "vivigpt_usage.json")
    private val migratedFlag = File(context.filesDir, "vivigpt_room_usage_migrated_v1.flag")
    private val migrationMutex = Mutex()

    init {
        scope.launch { ensureMigrated() }
    }

    override val metrics: StateFlow<List<ProviderUsageMetric>> = observeMetricsForPeriod(StatsPeriod.ALL)
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    override fun observeMetricsForPeriod(period: StatsPeriod): Flow<List<ProviderUsageMetric>> {
        val sinceMs = periodStartMs(period)
        return dao.observeUsageSince(sinceMs).map { rows -> rows.map { it.toDomain() } }
    }

    override suspend fun recordUsage(
        provider: AiProviderKind,
        modelId: String,
        inputTokens: Long,
        outputTokens: Long,
        cachedTokens: Long,
        cacheWriteTokens: Long,
        cacheReported: Boolean,
        sessionId: String?,
    ) {
        ensureMigrated()
        dao.insertUsageEvent(
            UsageEventEntity(
                providerName = provider.name,
                modelId = modelId,
                sessionId = sessionId,
                inputTokens = inputTokens.coerceAtLeast(0L),
                outputTokens = outputTokens.coerceAtLeast(0L),
                cachedTokens = cachedTokens.coerceAtLeast(0L),
                cacheWriteTokens = cacheWriteTokens.coerceAtLeast(0L),
                cacheReported = cacheReported || cachedTokens > 0L || cacheWriteTokens > 0L,
                createdAtMs = System.currentTimeMillis(),
            ),
        )
    }

    private fun periodStartMs(period: StatsPeriod): Long {
        val now = System.currentTimeMillis()
        return when (period) {
            StatsPeriod.TODAY -> Calendar.getInstance().apply {
                timeInMillis = now
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            StatsPeriod.WEEK -> now - 7L * 24L * 60L * 60L * 1000L
            StatsPeriod.MONTH -> now - 30L * 24L * 60L * 60L * 1000L
            StatsPeriod.ALL -> 0L
        }
    }

    private suspend fun ensureMigrated() {
        if (migratedFlag.exists()) return
        migrationMutex.withLock {
            if (migratedFlag.exists()) return@withLock
            if (legacyFile.exists()) {
                runCatching {
                    val items = roomJson.decodeFromString<List<ProviderUsageMetric>>(legacyFile.readText())
                    val now = System.currentTimeMillis()
                    items.forEach { metric ->
                        if (metric.requests > 0 || metric.inputTokens > 0 || metric.outputTokens > 0) {
                            dao.insertUsageEvent(
                                UsageEventEntity(
                                    providerName = metric.provider.name,
                                    modelId = metric.modelId,
                                    sessionId = null,
                                    inputTokens = metric.inputTokens,
                                    outputTokens = metric.outputTokens,
                                    cachedTokens = metric.cachedTokens,
                                    cacheWriteTokens = metric.cacheWriteTokens,
                                    cacheReported = metric.cachedTokens > 0L || metric.cacheWriteTokens > 0L,
                                    createdAtMs = now,
                                ),
                            )
                        }
                    }
                }
            }
            runCatching { migratedFlag.writeText("1") }
        }
    }

    private fun UsageAggregateRow.toDomain(): ProviderUsageMetric =
        ProviderUsageMetric(
            provider = runCatching { AiProviderKind.valueOf(providerName) }
                .getOrDefault(AiProviderKind.GEMINI_FREE_FIREBASE),
            modelId = modelId,
            requests = requests,
            inputTokens = inputTokens,
            outputTokens = outputTokens,
            cachedTokens = cachedTokens,
            cacheWriteTokens = cacheWriteTokens,
            cacheReportedCount = cacheReportedCount,
        )
}

class RoomWebCacheRepository(
    private val dao: ViviDao,
) : WebCacheRepository {
    override suspend fun getValid(cacheKey: String, nowMs: Long): String? =
        dao.getValidWebCache(cacheKey, nowMs)?.payloadJson

    override suspend fun put(cacheKey: String, kind: String, payloadJson: String, ttlMs: Long) {
        val now = System.currentTimeMillis()
        dao.upsertWebCache(
            WebCacheEntity(
                cacheKey = cacheKey,
                kind = kind,
                payloadJson = payloadJson,
                createdAtMs = now,
                expiresAtMs = now + ttlMs.coerceAtLeast(60_000L),
            ),
        )
    }

    override suspend fun pruneExpired(nowMs: Long) {
        dao.pruneExpiredWebCache(nowMs)
    }

    override suspend fun clearAll() {
        dao.clearWebCache()
    }
}
