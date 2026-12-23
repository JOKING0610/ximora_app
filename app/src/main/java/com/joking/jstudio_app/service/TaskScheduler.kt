package com.joking.jstudio_app.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.joking.jstudio_app.R
import com.joking.jstudio_app.data.TaskEntity
import com.joking.jstudio_app.data.TaskRepository
import com.joking.jstudio_app.data.TaskRunStatus
import com.joking.jstudio_app.data.TaskSchedule
import com.joking.jstudio_app.data.TaskScheduleCodec
import com.joking.jstudio_app.util.FileLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class TaskFireResult { DELIVERED, QUEUED, IGNORED }

object TaskScheduler {

    const val EXTRA_TASK_ID = "task_id"

    private const val ACTION_TASK_ALARM = "com.joking.jstudio_app.action.TASK_ALARM"

    private const val EARLY_TOLERANCE_MS = 5_000L

    private const val DEDUP_WINDOW_MS = 20_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val fireMutex = Mutex()

    fun schedule(context: Context, task: TaskEntity) {
        val app = context.applicationContext
        try {
            cancel(app, task.id)
            if (!task.enabled) return
            val fireAt = task.nextFireAt
            if (fireAt <= System.currentTimeMillis()) return
            val am = app.getSystemService(AlarmManager::class.java) ?: return
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fireAt, pendingIntent(app, task.id))
        } catch (e: Exception) {
            FileLogger.logError("task", "排任务闹钟失败：${task.title}", e)
        }
    }

    fun cancel(context: Context, taskId: String) {
        val app = context.applicationContext
        try {
            val am = app.getSystemService(AlarmManager::class.java)
            val pi = pendingIntent(app, taskId)
            am?.cancel(pi)
            pi.cancel()
            NotifyHelper.cancelTask(app, taskId)
        } catch (e: Exception) {
            FileLogger.logError("task", "取消任务闹钟失败：task=$taskId", e)
        }
    }

    fun onAppStart(context: Context) {
        val app = context.applicationContext
        scope.launch {
            try {
                val repo = TaskRepository.getInstance(app)
                val tasks = repo.getAll()
                val now = System.currentTimeMillis()
                var caughtUp = 0
                for (task in tasks) {
                    try {
                        if (task.enabled && task.nextFireAt > 0 && task.nextFireAt <= now) {
                            fireById(app, task.id, manual = false)
                            caughtUp++
                        } else {
                            schedule(app, task)
                        }
                    } catch (e: Exception) {
                        FileLogger.logError("task", "恢复任务失败：${task.title}", e)
                    }
                }
                TaskRunDispatcher.dispatch(app)
                FileLogger.log("task", "启动恢复任务：共 ${tasks.size} 个，补触发 $caughtUp 个")
            } catch (e: Exception) {
                FileLogger.logError("task", "启动恢复任务失败", e)
            }
        }
    }

    fun rescheduleAll(context: Context) {
        val app = context.applicationContext
        scope.launch {
            try {
                val tasks = TaskRepository.getInstance(app).getAll()
                for (task in tasks) schedule(app, task)
                FileLogger.log("task", "开机重排任务闹钟：${tasks.size} 个")
            } catch (e: Exception) {
                FileLogger.logError("task", "开机重排任务闹钟失败", e)
            }
        }
    }

    fun onTimeChanged(context: Context) {
        val app = context.applicationContext
        scope.launch {
            try {
                val repo = TaskRepository.getInstance(app)
                val tasks = repo.getAll()
                val now = System.currentTimeMillis()
                var caughtUp = 0
                for (task in tasks) {
                    try {
                        val plan = TaskScheduleCodec.decode(task.schedule)
                        when {
                            !task.enabled -> schedule(app, task)
                            plan.kind == TaskSchedule.KIND_CRON -> schedule(app, repo.realignNextFire(task.id) ?: task)
                            plan.kind == TaskSchedule.KIND_ONCE &&
                                task.nextFireAt > 0 && task.nextFireAt <= now -> {
                                fireById(app, task.id, manual = false)
                                caughtUp++
                            }
                            else -> schedule(app, task)
                        }
                    } catch (e: Exception) {
                        FileLogger.logError("task", "时间变化校正任务失败：${task.title}", e)
                    }
                }
                TaskRunDispatcher.dispatch(app)
                FileLogger.log("task", "系统时间变化：已校正 ${tasks.size} 个任务，补触发 $caughtUp 个")
            } catch (e: Exception) {
                FileLogger.logError("task", "系统时间变化校正任务失败", e)
            }
        }
    }

    suspend fun fireFromAlarm(context: Context, taskId: String): Boolean =
        fireById(context.applicationContext, taskId, manual = false) != TaskFireResult.IGNORED

    suspend fun runNow(context: Context, taskId: String): TaskFireResult =
        fireById(context.applicationContext, taskId, manual = true)

    private suspend fun fireById(
        context: Context,
        taskId: String,
        manual: Boolean,
    ): TaskFireResult = fireMutex.withLock {
        val repo = TaskRepository.getInstance(context)
        val task = repo.get(taskId)
        if (task == null) {
            if (!manual) cancel(context, taskId)
            return@withLock TaskFireResult.IGNORED
        }
        val now = System.currentTimeMillis()
        if (!manual) {
            if (!task.enabled || task.nextFireAt <= 0) return@withLock TaskFireResult.IGNORED
            val plan = TaskScheduleCodec.decode(task.schedule)
            if (plan.kind != TaskSchedule.KIND_ONCE && plan.kind != TaskSchedule.KIND_CRON) {
                return@withLock TaskFireResult.IGNORED
            }
            if (now + EARLY_TOLERANCE_MS < task.nextFireAt) {
                schedule(context, task)
                return@withLock TaskFireResult.IGNORED
            }
            if (task.lastFiredAt > 0 && now - task.lastFiredAt < DEDUP_WINDOW_MS) {
                return@withLock TaskFireResult.IGNORED
            }
        }
        val runId = repo.enqueueRun(taskId, now, manual)
        if (!manual) {
            val fired = repo.markFired(taskId, maxOf(now, task.nextFireAt))
            if (fired != null) schedule(context, fired)
        }
        TaskRunDispatcher.dispatch(context)
        val delivered = repo.getRun(runId)?.status == TaskRunStatus.DELIVERED
        if (!delivered && !manual) {
            NotifyHelper.postTask(
                context,
                task.id,
                task.title,
                context.getString(R.string.task_notify_due, task.title),
            )
        }
        if (delivered) TaskFireResult.DELIVERED else TaskFireResult.QUEUED
    }

    private fun pendingIntent(context: Context, taskId: String): PendingIntent {
        val intent = Intent(context, TaskTriggerReceiver::class.java).apply {
            action = ACTION_TASK_ALARM
            putExtra(EXTRA_TASK_ID, taskId)
        }
        return PendingIntent.getBroadcast(
            context,
            taskId.hashCode(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
