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

data class UsageAggregateRow(
    val providerName: String,
    val modelId: String,
    val requests: Long,
    val inputTokens: Long,
    val outputTokens: Long,
    val cachedTokens: Long,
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

    @Transaction
    suspend fun deleteSessionCascade(sessionId: String) {
        deleteSavedAnswersForSession(sessionId)
        deleteTodosForSession(sessionId)
        deleteMessagesForSession(sessionId)
        deleteSessionRow(sessionId)
    }

    // Memories
    @Query("SELECT * FROM memories ORDER BY isPinned DESC, createdAtMs DESC")
    fun observeMemories(): Flow<List<MemoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMemory(memory: MemoryEntity)

    @Query("UPDATE memories SET isPinned = NOT isPinned WHERE id = :id")
    suspend fun togglePinMemory(id: String)

    @Query("DELETE FROM memories WHERE id = :id")
    suspend fun deleteMemory(id: String)

    // Usage
    @Insert
    suspend fun insertUsageEvent(event: UsageEventEntity)

    @Query(
        "SELECT providerName, modelId, COUNT(*) AS requests, " +
            "SUM(inputTokens) AS inputTokens, SUM(outputTokens) AS outputTokens, " +
            "SUM(cachedTokens) AS cachedTokens " +
            "FROM usage_events WHERE createdAtMs >= :sinceMs " +
            "GROUP BY providerName, modelId " +
            "ORDER BY (SUM(inputTokens) + SUM(outputTokens)) DESC",
    )
    fun observeUsageSince(sinceMs: Long): Flow<List<UsageAggregateRow>>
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
    ],
    version = 1,
    exportSchema = false,
)
abstract class ViviDatabase : RoomDatabase() {
    abstract fun dao(): ViviDao

    companion object {
        @Volatile
        private var instance: ViviDatabase? = null

        fun getInstance(context: Context): ViviDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ViviDatabase::class.java,
                    "vivigpt.db",
                ).build().also { instance = it }
            }
        }
    }
}
