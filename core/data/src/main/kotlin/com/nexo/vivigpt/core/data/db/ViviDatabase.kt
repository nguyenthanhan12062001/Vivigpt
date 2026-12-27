package com.nexo.vivigpt.core.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val preview: String,
    val updatedAtMs: Long,
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val providerName: String,
    val compactionSummary: String = "",
    val totalInputTokens: Long = 0L,
    val totalOutputTokens: Long = 0L,
    val totalCachedTokens: Long = 0L,
)

@Entity(tableName = "messages", indices = [Index("sessionId"), Index("createdAtMs")])
data class MessageEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val role: String,
    val text: String,
    val reasoningText: String = "",
    val reasoningDurationMs: Long = 0L,
    val citationsJson: String = "[]",
    val comparisonTableJson: String? = null,
    val versionsJson: String = "[]",
    val activeVersionIndex: Int = 0,
    val isSaved: Boolean = false,
    val isStreaming: Boolean = false,
    val isError: Boolean = false,
    val modelDisplayName: String = "",
    val quotedText: String? = null,
    val attachmentsJson: String = "[]",
    val createdAtMs: Long = 0L,
    val turnMetricsJson: String? = null,
)

@Fts4(contentEntity = MessageEntity::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "message_fts")
data class MessageFtsEntity(
    val text: String,
)

@Entity(tableName = "saved_answers", indices = [Index("sessionId"), Index("savedAtMs")])
data class SavedAnswerEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val title: String,
    val content: String,
    val savedAtMs: Long,
)

@Entity(tableName = "memories", indices = [Index("createdAtMs")])
data class MemoryEntity(
    @PrimaryKey val id: String,
    val content: String,
    val category: String,
    val isPinned: Boolean = false,
    val createdAtMs: Long,
    val useCount: Int = 0,
    val lastUsedAtMs: Long = 0L,
    val consolidatedInto: String? = null,
    val isSummary: Boolean = false,
    val section: String = "",
    val sourceSessionId: String? = null,
)

@Entity(tableName = "usage_events", indices = [Index("createdAtMs"), Index("providerName")])
data class UsageEventEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0L,
    val providerName: String,
    val modelId: String,
    val sessionId: String? = null,
    val inputTokens: Long,
    val outputTokens: Long,
    val cachedTokens: Long = 0L,
    val cacheWriteTokens: Long = 0L,
    val cacheReported: Boolean = false,
    val createdAtMs: Long,
)

@Entity(tableName = "session_todos", indices = [Index("sessionId")])
data class SessionTodoEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val content: String,
    val status: String,
    val orderIndex: Int,
)

@Entity(tableName = "web_cache", indices = [Index("expiresAtMs")])
data class WebCacheEntity(
    @PrimaryKey val cacheKey: String,
    val kind: String,
    val payloadJson: String,
    val createdAtMs: Long,
    val expiresAtMs: Long,
)

@Entity(
    tableName = "chat_rich_state",
    primaryKeys = ["messageId", "blockId"],
    indices = [Index("messageId")],
)
data class RichUiStateEntity(
    val messageId: String,
    val blockId: String,
    val stateJson: String,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "chat_doc_chunks",
    indices = [Index("sessionId"), Index("docName")],
)
data class DocChunkEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0L,
    val sessionId: String,
    val docName: String,
    val chunkIndex: Int,
    val content: String,
    val createdAtMs: Long,
)

@Fts4(contentEntity = DocChunkEntity::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "chat_doc_chunks_fts")
data class DocChunkFtsEntity(
    val content: String,
)

data class DocChunkRow(
    val docName: String,
    val chunkIndex: Int,
    val content: String,
)

data class UsageAggregateRow(
    val providerName: String,
    val modelId: String,
    val requests: Long,
    val inputTokens: Long,
    val outputTokens: Long,
    val cachedTokens: Long,
    val cacheWriteTokens: Long,
    val cacheReportedCount: Long,
)

@Dao
interface ViviDao {
    // Sessions
    @Query("SELECT * FROM sessions ORDER BY isPinned DESC, updatedAtMs DESC")
    fun observeSessions(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSession(sessionId: String): SessionEntity?

    @Query("SELECT * FROM sessions WHERE id IN (:ids) ORDER BY isPinned DESC, updatedAtMs DESC")
    suspend fun getSessionsByIds(ids: List<String>): List<SessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: SessionEntity)

    @Query("UPDATE sessions SET isPinned = NOT isPinned WHERE id = :sessionId")
    suspend fun togglePinSession(sessionId: String)

    @Query("UPDATE sessions SET isArchived = NOT isArchived WHERE id = :sessionId")
    suspend fun toggleArchiveSession(sessionId: String)

    @Query("UPDATE sessions SET compactionSummary = :summary WHERE id = :sessionId")
    suspend fun setCompactionSummary(sessionId: String, summary: String)

    @Query(
        "UPDATE sessions SET totalInputTokens = totalInputTokens + :inputTokens, " +
            "totalOutputTokens = totalOutputTokens + :outputTokens, " +
            "totalCachedTokens = totalCachedTokens + :cachedTokens WHERE id = :sessionId",
    )
    suspend fun addSessionTokens(sessionId: String, inputTokens: Long, outputTokens: Long, cachedTokens: Long)

    @Query("DELETE FROM sessions WHERE id = :sessionId")
    suspend fun deleteSessionRow(sessionId: String)

    // Messages
    @Query("SELECT * FROM messages WHERE sessionId = :sessionId ORDER BY createdAtMs ASC, rowid ASC")
    fun observeMessages(sessionId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE sessionId = :sessionId ORDER BY createdAtMs ASC, rowid ASC")
    suspend fun getMessages(sessionId: String): List<MessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: MessageEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMessages(messages: List<MessageEntity>)

    @Query("UPDATE messages SET isSaved = :saved WHERE id = :messageId")
    suspend fun setMessageSaved(messageId: String, saved: Boolean)

    @Query("DELETE FROM messages WHERE id = :messageId")
    suspend fun deleteMessageById(messageId: String)

    @Query("DELETE FROM messages WHERE sessionId = :sessionId")
    suspend fun deleteMessagesForSession(sessionId: String)

    // FTS4 Search across message body + session title
    @Query(
        "SELECT DISTINCT s.* FROM sessions s " +
            "LEFT JOIN messages m ON m.sessionId = s.id " +
            "LEFT JOIN message_fts f ON f.docid = m.rowid " +
            "WHERE s.isArchived = 0 AND (" +
            "s.title LIKE :likeQuery ESCAPE '\\' OR " +
            "s.preview LIKE :likeQuery ESCAPE '\\' OR " +
            "f.text MATCH :ftsMatch)",
    )
    suspend fun searchSessionsFts(ftsMatch: String, likeQuery: String): List<SessionEntity>

    @Query(
        "SELECT DISTINCT s.* FROM sessions s " +
            "LEFT JOIN messages m ON m.sessionId = s.id " +
            "WHERE s.isArchived = 0 AND (" +
            "s.title LIKE :likeQuery ESCAPE '\\' OR " +
            "s.preview LIKE :likeQuery ESCAPE '\\' OR " +
            "m.text LIKE :likeQuery ESCAPE '\\')",
    )
    suspend fun searchSessionsLike(likeQuery: String): List<SessionEntity>

    // Saved Answers
    @Query("SELECT * FROM saved_answers ORDER BY savedAtMs DESC")
    fun observeSavedAnswers(): Flow<List<SavedAnswerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSavedAnswer(answer: SavedAnswerEntity)

    @Query("DELETE FROM saved_answers WHERE id = :messageId")
    suspend fun deleteSavedAnswer(messageId: String)

    @Query("DELETE FROM saved_answers WHERE sessionId = :sessionId")
    suspend fun deleteSavedAnswersForSession(sessionId: String)

    // Todos per session
    @Query("SELECT * FROM session_todos WHERE sessionId = :sessionId ORDER BY orderIndex ASC")
    fun observeTodos(sessionId: String): Flow<List<SessionTodoEntity>>

    @Query("DELETE FROM session_todos WHERE sessionId = :sessionId")
    suspend fun deleteTodosForSession(sessionId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTodos(todos: List<SessionTodoEntity>)

    @Transaction
    suspend fun replaceTodos(sessionId: String, todos: List<SessionTodoEntity>) {
        deleteTodosForSession(sessionId)
        if (todos.isNotEmpty()) insertTodos(todos)
    }

    @Query("DELETE FROM chat_rich_state WHERE messageId IN (SELECT id FROM messages WHERE sessionId = :sessionId)")
    suspend fun deleteRichStatesForSession(sessionId: String)

    @Query("DELETE FROM chat_doc_chunks WHERE sessionId = :sessionId")
    suspend fun deleteDocChunksForSession(sessionId: String)

    @Transaction
    suspend fun deleteSessionCascade(sessionId: String) {
        deleteSavedAnswersForSession(sessionId)
        deleteTodosForSession(sessionId)
        deleteRichStatesForSession(sessionId)
        deleteDocChunksForSession(sessionId)
        deleteMessagesForSession(sessionId)
        deleteSessionRow(sessionId)
    }

    // GenUI State Persistence
    @Query("SELECT * FROM chat_rich_state WHERE messageId = :messageId")
    fun observeRichUiStates(messageId: String): Flow<List<RichUiStateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRichUiState(entity: RichUiStateEntity)

    // Local RAG Document Chunks + FTS4
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDocChunks(chunks: List<DocChunkEntity>)

    @Query(
        "SELECT c.docName, c.chunkIndex, c.content FROM chat_doc_chunks c " +
            "JOIN chat_doc_chunks_fts f ON f.docid = c.rowId " +
            "WHERE c.sessionId = :sessionId AND f.content MATCH :ftsMatch " +
            "LIMIT :limit",
    )
    suspend fun searchDocChunksFts(sessionId: String, ftsMatch: String, limit: Int): List<DocChunkRow>

    @Query(
        "SELECT docName, chunkIndex, content FROM chat_doc_chunks " +
            "WHERE sessionId = :sessionId AND content LIKE :likeQuery ESCAPE '\\' " +
            "ORDER BY chunkIndex ASC LIMIT :limit",
    )
    suspend fun searchDocChunksLike(sessionId: String, likeQuery: String, limit: Int): List<DocChunkRow>

    // Memories
    @Query("SELECT * FROM memories ORDER BY isPinned DESC, isSummary DESC, createdAtMs DESC")
    fun observeMemories(): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memories")
    suspend fun getAllMemories(): List<MemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMemory(memory: MemoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMemories(memories: List<MemoryEntity>)

    @Query("UPDATE memories SET isPinned = NOT isPinned WHERE id = :id")
    suspend fun togglePinMemory(id: String)

    @Query("UPDATE memories SET useCount = useCount + 1, lastUsedAtMs = :nowMs WHERE id IN (:ids)")
    suspend fun incrementMemoryUsage(ids: List<String>, nowMs: Long)

    @Query("UPDATE memories SET consolidatedInto = NULL WHERE consolidatedInto IS NOT NULL")
    suspend fun clearAllConsolidatedPointers(): Int

    @Query("DELETE FROM memories WHERE isSummary = 1")
    suspend fun deleteSummaryMemories(): Int

    @Query("DELETE FROM memories WHERE id = :id")
    suspend fun deleteMemory(id: String)

    // Usage
    @Insert
    suspend fun insertUsageEvent(event: UsageEventEntity)

    @Query(
        "SELECT providerName, modelId, COUNT(*) AS requests, " +
            "SUM(inputTokens) AS inputTokens, SUM(outputTokens) AS outputTokens, " +
            "SUM(cachedTokens) AS cachedTokens, SUM(cacheWriteTokens) AS cacheWriteTokens, " +
            "SUM(CASE WHEN cacheReported = 1 THEN 1 ELSE 0 END) AS cacheReportedCount " +
            "FROM usage_events WHERE createdAtMs >= :sinceMs " +
            "GROUP BY providerName, modelId " +
            "ORDER BY (SUM(inputTokens) + SUM(outputTokens)) DESC",
    )
    fun observeUsageSince(sinceMs: Long): Flow<List<UsageAggregateRow>>

    // Persistent Web Cache
    @Query("SELECT * FROM web_cache WHERE cacheKey = :key AND expiresAtMs > :nowMs LIMIT 1")
    suspend fun getValidWebCache(key: String, nowMs: Long): WebCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWebCache(entry: WebCacheEntity)

    @Query("DELETE FROM web_cache WHERE expiresAtMs <= :nowMs")
    suspend fun pruneExpiredWebCache(nowMs: Long)

    @Query("DELETE FROM web_cache")
    suspend fun clearWebCache()
}

@Database(
    entities = [
        SessionEntity::class,
        MessageEntity::class,
        MessageFtsEntity::class,
        SavedAnswerEntity::class,
        MemoryEntity::class,
        UsageEventEntity::class,
        SessionTodoEntity::class,
        WebCacheEntity::class,
        RichUiStateEntity::class,
        DocChunkEntity::class,
        DocChunkFtsEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class ViviDatabase : RoomDatabase() {
    abstract fun dao(): ViviDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE usage_events ADD COLUMN cacheWriteTokens INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE usage_events ADD COLUMN cacheReported INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE memories ADD COLUMN useCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE memories ADD COLUMN lastUsedAtMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE memories ADD COLUMN consolidatedInto TEXT")
                db.execSQL("ALTER TABLE memories ADD COLUMN isSummary INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE memories ADD COLUMN section TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS web_cache (" +
                        "cacheKey TEXT NOT NULL PRIMARY KEY, " +
                        "kind TEXT NOT NULL, " +
                        "payloadJson TEXT NOT NULL, " +
                        "createdAtMs INTEGER NOT NULL, " +
                        "expiresAtMs INTEGER NOT NULL)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_web_cache_expiresAtMs ON web_cache(expiresAtMs)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS chat_rich_state (" +
                        "messageId TEXT NOT NULL, " +
                        "blockId TEXT NOT NULL, " +
                        "stateJson TEXT NOT NULL, " +
                        "updatedAtMs INTEGER NOT NULL, " +
                        "PRIMARY KEY(messageId, blockId))",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_chat_rich_state_messageId ON chat_rich_state(messageId)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS chat_doc_chunks (" +
                        "rowId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "sessionId TEXT NOT NULL, " +
                        "docName TEXT NOT NULL, " +
                        "chunkIndex INTEGER NOT NULL, " +
                        "content TEXT NOT NULL, " +
                        "createdAtMs INTEGER NOT NULL)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_chat_doc_chunks_sessionId ON chat_doc_chunks(sessionId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_chat_doc_chunks_docName ON chat_doc_chunks(docName)")
                db.execSQL(
                    "CREATE VIRTUAL TABLE IF NOT EXISTS chat_doc_chunks_fts USING FTS4(" +
                        "content=`chat_doc_chunks`, tokenize=unicode61, `content` TEXT NOT NULL)",
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_chat_doc_chunks_fts_BEFORE_UPDATE " +
                        "BEFORE UPDATE ON chat_doc_chunks BEGIN DELETE FROM chat_doc_chunks_fts WHERE docid=old.rowid; END",
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_chat_doc_chunks_fts_BEFORE_DELETE " +
                        "BEFORE DELETE ON chat_doc_chunks BEGIN DELETE FROM chat_doc_chunks_fts WHERE docid=old.rowid; END",
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_chat_doc_chunks_fts_AFTER_UPDATE " +
                        "AFTER UPDATE ON chat_doc_chunks BEGIN INSERT INTO chat_doc_chunks_fts(docid, content) VALUES(new.rowid, new.content); END",
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_chat_doc_chunks_fts_AFTER_INSERT " +
                        "AFTER INSERT ON chat_doc_chunks BEGIN INSERT INTO chat_doc_chunks_fts(docid, content) VALUES(new.rowid, new.content); END",
                )
                db.execSQL("INSERT INTO chat_doc_chunks_fts(chat_doc_chunks_fts) VALUES('rebuild')")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE memories ADD COLUMN sourceSessionId TEXT")
            }
        }

        @Volatile
        private var instance: ViviDatabase? = null

        fun getInstance(context: Context): ViviDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ViviDatabase::class.java,
                    "vivigpt.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
