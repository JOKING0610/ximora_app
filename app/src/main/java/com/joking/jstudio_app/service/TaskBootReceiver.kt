package com.joking.jstudio_app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.joking.jstudio_app.util.FileLogger

class TaskBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                TaskScheduler.rescheduleAll(app)
                FileLogger.log("task", "开机/应用更新：已触发任务闹钟全量重排")
            }
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                TaskScheduler.onTimeChanged(app)
                FileLogger.log("task", "系统时间变化：已触发任务闹钟校正")
            }
        }
    }
}
