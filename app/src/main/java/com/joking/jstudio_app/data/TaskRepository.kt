package com.joking.jstudio_app.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class TaskRepository private constructor(private val db: AppDatabase) {

    private val dao = db.taskDao()
    private val runDao = db.taskRunDao()

    val tasks: Flow<List<TaskEntity>> = dao.observeAll()

    fun observe(id: String): Flow<TaskEntity?> = dao.observeById(id)

    fun runs(taskId: String): Flow<List<TaskRunEntity>> = runDao.observeForTask(taskId, RUN_HISTORY_LIMIT)

    suspend fun get(id: String): TaskEntity? = dao.getById(id)

    suspend fun getAll(): List<TaskEntity> = dao.getAll()

    suspend fun create(
        prompt: String,
        title: String? = null,
        sessionId: String? = null,
        schedule: TaskSchedule = TaskSchedule(),
        enabled: Boolean = true,
    ): String {
        val p = prompt.trim()
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        val fallback = SessionRepository.normalizeTitle(p) ?: "任务"
        dao.upsert(
            TaskEntity(
                id = id,
                title = (title?.trim()?.takeIf { it.isNotEmpty() } ?: fallback).take(TITLE_MAX_CHARS),
                prompt = p,
                schedule = TaskScheduleCodec.encode(schedule),
                sessionId = sessionId,
                enabled = enabled,
                nextFireAt = if (enabled) TaskScheduleCodec.nextFireAt(schedule, now) ?: 0 else 0,
                createdAt = now,
                updatedAt = now,
            ),
        )
        return id
    }

    suspend fun update(task: TaskEntity): TaskEntity {
        val now = System.currentTimeMillis()
        val saved = task.copy(updatedAt = now, nextFireAt = nextFireAt(task, now))
        dao.upsert(saved)
        return saved
    }

    suspend fun setEnabled(id: String, enabled: Boolean): TaskEntity? {
        val task = dao.getById(id) ?: return null
        return update(task.copy(enabled = enabled))
    }

    suspend fun realignNextFire(id: String): TaskEntity? {
        val task = dao.getById(id) ?: return null
        val realigned = task.copy(nextFireAt = nextFireAt(task, System.currentTimeMillis()))
        if (realigned.nextFireAt != task.nextFireAt) dao.upsert(realigned)
        return realigned
    }

    suspend fun markFired(id: String, at: Long = System.currentTimeMillis()): TaskEntity? {
        val task = dao.getById(id) ?: return null
        val schedule = TaskScheduleCodec.decode(task.schedule)
        val once = schedule.kind == TaskSchedule.KIND_ONCE
        val fired = task.copy(
            lastFiredAt = at,
            enabled = if (once) false else task.enabled,
            nextFireAt = if (once) 0 else TaskScheduleCodec.nextFireAt(schedule, at) ?: 0,
            updatedAt = at,
        )
        dao.upsert(fired)
        return fired
    }

    suspend fun bindSession(id: String, sessionId: String) =
        dao.bindSession(id, sessionId, System.currentTimeMillis())

    suspend fun delete(id: String) = dao.deleteById(id)


    suspend fun enqueueRun(
        taskId: String,
        firedAt: Long = System.currentTimeMillis(),
        manual: Boolean = false,
    ): String {
        val id = UUID.randomUUID().toString()
        runDao.insert(
            TaskRunEntity(
                id = id,
                taskId = taskId,
                firedAt = firedAt,
                status = TaskRunStatus.QUEUED,
                manual = manual,
            ),
        )
        runDao.prune(taskId, RUN_HISTORY_LIMIT)
        return id
    }

    suspend fun queuedRuns(): List<TaskRunEntity> = runDao.getQueued()

    suspend fun getRun(id: String): TaskRunEntity? = runDao.getById(id)

    suspend fun finishRun(id: String, status: String, sessionId: String? = null, note: String = "") =
        runDao.finish(id, status, sessionId, note)

    suspend fun latestRuns(taskId: String): List<TaskRunEntity> = runDao.getForTask(taskId, RUN_HISTORY_LIMIT)

    private fun nextFireAt(task: TaskEntity, from: Long): Long =
        if (!task.enabled) 0 else TaskScheduleCodec.nextFireAt(TaskScheduleCodec.decode(task.schedule), from) ?: 0

    companion object {
        const val TITLE_MAX_CHARS = 20

        const val RUN_HISTORY_LIMIT = 50

        @Volatile
        private var instance: TaskRepository? = null

        fun getInstance(context: Context): TaskRepository =
            instance ?: synchronized(this) {
                instance ?: TaskRepository(AppDatabase.getInstance(context)).also { instance = it }
            }
    }
}
