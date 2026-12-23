package com.joking.jstudio_app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Query("SELECT * FROM sessions ORDER BY pinned DESC, updatedAt DESC")
    fun observeAll(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE id = :id")
    fun observeById(id: String): Flow<SessionEntity?>

    @Query("SELECT * FROM sessions WHERE id = :id")
    suspend fun getById(id: String): SessionEntity?

    @Insert
    suspend fun insert(session: SessionEntity)

    @Query("UPDATE sessions SET updatedAt = :updatedAt WHERE id = :id")
    suspend fun touch(id: String, updatedAt: Long)

    @Query("UPDATE sessions SET title = :title WHERE id = :id")
    suspend fun rename(id: String, title: String)

    @Query("UPDATE sessions SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean)

    @Query("UPDATE sessions SET workspacePath = :path WHERE id = :id")
    suspend fun setWorkspacePath(id: String, path: String)

    @Query("DELETE FROM sessions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM sessions WHERE id NOT IN (SELECT DISTINCT sessionId FROM messages)")
    suspend fun deleteEmptySessions(): Int
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE sessionId = :sessionId ORDER BY createdAt ASC")
    fun observeForSession(sessionId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE sessionId = :sessionId ORDER BY createdAt ASC")
    suspend fun getForSession(sessionId: String): List<MessageEntity>

    @Query("SELECT COUNT(*) FROM messages WHERE sessionId = :sessionId")
    suspend fun countForSession(sessionId: String): Int

    @Query("SELECT DISTINCT sessionId FROM messages")
    suspend fun sessionIdsWithMessages(): List<String>

    @Insert
    suspend fun insert(message: MessageEntity)

    @Query("SELECT * FROM messages WHERE id = :id")
    suspend fun getById(id: String): MessageEntity?

    @Query("UPDATE messages SET content = :content, thinking = :thinking, toolCalls = :toolCalls, timeline = :timeline, attachments = :attachments, usage = :usage WHERE id = :id")
    suspend fun update(
        id: String,
        content: String,
        thinking: String?,
        toolCalls: String?,
        timeline: String?,
        attachments: String?,
        usage: String?,
    )

    @Query("UPDATE messages SET content = :content, attachments = :attachments WHERE id = :id")
    suspend fun updateContentAndAttachments(id: String, content: String, attachments: String?)

    @Query("DELETE FROM messages WHERE sessionId = :sessionId")
    suspend fun deleteForSession(sessionId: String)

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query(
        "DELETE FROM messages WHERE sessionId = :sessionId AND createdAt >= :fromCreatedAt " +
            "AND role != 'summary'",
    )
    suspend fun deleteFrom(sessionId: String, fromCreatedAt: Long): Int
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memories ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memories ORDER BY createdAt ASC")
    suspend fun getAll(): List<MemoryEntity>

    @Query("SELECT COUNT(*) FROM memories")
    fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM memories")
    suspend fun count(): Int

    @Insert
    suspend fun insertAll(memories: List<MemoryEntity>)

    @Query("UPDATE memories SET content = :content, updatedAt = :updatedAt WHERE id = :id")
    suspend fun update(id: String, content: String, updatedAt: Long)

    @Query("DELETE FROM memories WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM memories")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM memories WHERE createdAt > :since")
    suspend fun countSince(since: Long): Int

    @Query(
        "DELETE FROM memories WHERE id IN " +
            "(SELECT id FROM memories WHERE createdAt <= :before ORDER BY createdAt ASC LIMIT :limit)",
    )
    suspend fun deleteOldestUpTo(before: Long, limit: Int)

    @Query("DELETE FROM memories WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>): Int
}

@Dao
interface MemorySummaryDao {
    @Query("SELECT * FROM memory_summary WHERE id = :id")
    fun observe(id: String): Flow<MemorySummaryEntity?>

    @Query("SELECT * FROM memory_summary WHERE id = :id")
    suspend fun get(id: String): MemorySummaryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(summary: MemorySummaryEntity)

    @Query("DELETE FROM memory_summary")
    suspend fun deleteAll()
}

@Dao
interface TraceDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(trace: TraceEntity)

    @Query("SELECT * FROM traces ORDER BY startedAt DESC LIMIT :limit")
    suspend fun getRecent(limit: Int): List<TraceEntity>

    @Query(
        "DELETE FROM traces WHERE traceId NOT IN " +
            "(SELECT traceId FROM traces ORDER BY startedAt DESC LIMIT :keep)",
    )
    suspend fun prune(keep: Int)

    @Query("DELETE FROM traces")
    suspend fun deleteAll()
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE id = :id")
    fun observeById(id: String): Flow<TaskEntity?>

    @Query("SELECT * FROM tasks")
    suspend fun getAll(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun getById(id: String): TaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: TaskEntity)

    @Query("UPDATE tasks SET sessionId = :sessionId, updatedAt = :updatedAt WHERE id = :id")
    suspend fun bindSession(id: String, sessionId: String, updatedAt: Long)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface TaskRunDao {
    @Query("SELECT * FROM task_runs WHERE taskId = :taskId ORDER BY firedAt DESC LIMIT :limit")
    fun observeForTask(taskId: String, limit: Int): Flow<List<TaskRunEntity>>

    @Query("SELECT * FROM task_runs WHERE taskId = :taskId ORDER BY firedAt DESC LIMIT :limit")
    suspend fun getForTask(taskId: String, limit: Int): List<TaskRunEntity>

    @Query("SELECT * FROM task_runs WHERE status = 'queued' ORDER BY firedAt ASC")
    suspend fun getQueued(): List<TaskRunEntity>

    @Query("SELECT * FROM task_runs WHERE id = :id")
    suspend fun getById(id: String): TaskRunEntity?

    @Insert
    suspend fun insert(run: TaskRunEntity)

    @Query("UPDATE task_runs SET status = :status, sessionId = :sessionId, note = :note WHERE id = :id")
    suspend fun finish(id: String, status: String, sessionId: String?, note: String)

    @Query(
        "DELETE FROM task_runs WHERE taskId = :taskId AND id NOT IN " +
            "(SELECT id FROM task_runs WHERE taskId = :taskId ORDER BY firedAt DESC LIMIT :keep)",
    )
    suspend fun prune(taskId: String, keep: Int)

    @Query("DELETE FROM task_runs")
    suspend fun deleteAll()
}
