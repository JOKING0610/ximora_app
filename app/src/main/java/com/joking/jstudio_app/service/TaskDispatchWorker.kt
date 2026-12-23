package com.joking.jstudio_app.service

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.joking.jstudio_app.data.TaskRepository
import com.joking.jstudio_app.util.FileLogger

class TaskDispatchWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val repo = TaskRepository.getInstance(context)
        val now = System.currentTimeMillis()
        val due = try {
            repo.getAll().filter { it.enabled && it.nextFireAt > 0 && it.nextFireAt <= now }
        } catch (e: Exception) {
            FileLogger.logError("task", "读取任务失败", e)
            return Result.retry()
        }
        for (task in due) {
            try {
                TaskScheduler.fireFromAlarm(context, task.id)
            } catch (e: Exception) {
                FileLogger.logError("task", "兜底触发失败：${task.title}", e)
            }
        }
        TaskRunDispatcher.dispatch(context)
        return Result.success()
    }

    companion object {
        const val UNIQUE_NAME = "task_dispatch"
    }
}
