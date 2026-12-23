package com.joking.jstudio_app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.joking.jstudio_app.util.FileLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class TaskTriggerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra(TaskScheduler.EXTRA_TASK_ID) ?: return
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                TaskScheduler.fireFromAlarm(app, taskId)
            } catch (e: Exception) {
                FileLogger.logError("task", "任务到点处理失败：task=$taskId", e)
            } finally {
                pending.finish()
            }
        }
    }
}
