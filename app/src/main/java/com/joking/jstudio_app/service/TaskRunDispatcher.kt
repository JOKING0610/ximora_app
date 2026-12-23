package com.joking.jstudio_app.service

import android.content.Context
import com.joking.jstudio_app.AppPreload
import com.joking.jstudio_app.data.TaskRepository
import com.joking.jstudio_app.data.TaskRunStatus
import com.joking.jstudio_app.ui.TaskDelivery
import com.joking.jstudio_app.util.FileLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object TaskRunDispatcher {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    fun dispatchPending(context: Context) {
        val app = context.applicationContext
        scope.launch { dispatch(app) }
    }

    suspend fun dispatch(context: Context): Int {
        val app = context.applicationContext
        val chat = AppPreload.chat() ?: return 0
        return mutex.withLock {
            val repo = TaskRepository.getInstance(app)
            var delivered = 0
            for (run in repo.queuedRuns()) {
                val task = repo.get(run.taskId)
                if (task == null) {
                    repo.finishRun(run.id, TaskRunStatus.SKIPPED, null, "任务已删除")
                    continue
                }
                when (val result = chat.deliverTaskPrompt(task.title, task.prompt, task.sessionId)) {
                    is TaskDelivery.Delivered -> {
                        repo.finishRun(run.id, TaskRunStatus.DELIVERED, result.sessionId, "")
                        if (task.sessionId != result.sessionId) repo.bindSession(task.id, result.sessionId)
                        NotifyHelper.cancelTask(app, task.id)
                        delivered++
                    }
                    TaskDelivery.Busy -> continue
                    is TaskDelivery.Failed -> {
                        repo.finishRun(run.id, TaskRunStatus.FAILED, null, result.reason)
                        FileLogger.logError("task", "任务投递失败：${task.title}（${result.reason}）", null)
                    }
                }
            }
            if (delivered > 0) FileLogger.log("task", "已投递 $delivered 条任务执行记录")
            delivered
        }
    }
}
