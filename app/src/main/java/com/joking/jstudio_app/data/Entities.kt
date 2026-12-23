package com.joking.jstudio_app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val mode: String = MODE_AGENT,
    val workspacePath: String? = null,
    val pinned: Boolean = false,
) {
    companion object {
        const val MODE_CHAT = "chat"
        const val MODE_AGENT = "agent"
    }
}

@Entity(tableName = "traces")
data class TraceEntity(
    @PrimaryKey val traceId: String,
    val sessionId: String,
    val startedAt: Long,
    val endedAt: Long,
    val status: String,
    val steps: Int,
    val eventsJson: String,
)

@Serializable
data class TraceEvent(
    val t: Long,
    val type: String,
    val name: String = "",
    val durMs: Long = 0,
    val chars: Int = 0,
    val ok: Boolean = true,
    val detail: String = "",
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("sessionId")],
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val role: String,
    val content: String,
    val thinking: String?,
    val toolCalls: String?,
    val attachments: String? = null,
    val timeline: String? = null,
    val createdAt: Long,
    val summaryMeta: String? = null,
    val skills: String? = null,
    val usage: String? = null,
)

@Entity(tableName = "memories")
data class MemoryEntity(
    @PrimaryKey val id: String,
    val content: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "memory_summary")
data class MemorySummaryEntity(
    @PrimaryKey val id: String,
    val content: String,
    val updatedAt: Long,
    val consolidatedAt: Long,
)

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val prompt: String,
    val schedule: String = "{}",
    val sessionId: String? = null,
    val enabled: Boolean = true,
    val nextFireAt: Long = 0,
    val lastFiredAt: Long = 0,
    val createdAt: Long,
    val updatedAt: Long,
)

object TaskRunStatus {
    const val QUEUED = "queued"
    const val DELIVERED = "delivered"
    const val FAILED = "failed"
    const val SKIPPED = "skipped"
}

@Entity(
    tableName = "task_runs",
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("taskId")],
)
data class TaskRunEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val firedAt: Long,
    val status: String,
    val sessionId: String? = null,
    val note: String = "",
    val manual: Boolean = false,
)

@Entity(tableName = "screen_skills")
data class ScreenSkillEntity(
    @PrimaryKey val id: String,
    val appLabel: String,
    val packageName: String?,
    val goal: String,
    val stepsJson: String,
    val useCount: Int = 0,
    val lastUsedAt: Long = 0,
    val createdAt: Long,
    val updatedAt: Long,
)
