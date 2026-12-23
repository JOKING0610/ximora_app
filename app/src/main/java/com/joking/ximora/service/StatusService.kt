package com.joking.ximora.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.joking.ximora.MainActivity
import com.joking.ximora.R

class StatusService : Service() {

    private val handler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        createChannel()
        startAsForeground()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground()
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
    }

    private fun startAsForeground() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_LOW).apply {
            description = "展示星梦(Ximora)正在运行 / 模型回复 / 下载进度等状态"
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun postRefresh() {
        handler.post { updateNotification() }
    }

    private fun updateNotification() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )

        val text = when {
            download -> if (downloadTitle.isNotBlank()) "正在下载：$downloadTitle" else downloadMessage
            replying -> "模型正在回复中…"
            else -> "正在运行中"
        }

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        builder
            .setSmallIcon(R.drawable.ic_app_icon)
            .setContentTitle(APP_TITLE)
            .setContentText(text)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setShowWhen(false)

        if (download) {
            val percent = downloadPercent
            if (percent != null) builder.setProgress(100, percent, false)
            else builder.setProgress(0, 0, true)
            val sub = downloadMessage + (percent?.let { " · ${it}%" } ?: "")
            if (sub.isNotBlank()) builder.setSubText(sub)
        }
        return builder.build()
    }

    companion object {
        private const val CHANNEL_ID = "agent_status"
        private const val CHANNEL_NAME = "星梦(Ximora)运行状态"
        private const val APP_TITLE = "星梦(Ximora)"
        private const val NOTIFICATION_ID = 1001

        @Volatile
        private var instance: StatusService? = null

        @Volatile
        var replying: Boolean = false
            private set

        @Volatile
        var download: Boolean = false
            private set

        @Volatile
        var downloadTitle: String = ""
            private set

        @Volatile
        var downloadMessage: String = ""
            private set

        @Volatile
        var downloadPercent: Int? = null
            private set

        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, StatusService::class.java))
            } catch (e: Exception) {
            }
        }

        fun setReplying(value: Boolean) {
            replying = value
            post()
        }

        fun setDownload(message: String?, percent: Int?) {
            if (message.isNullOrBlank()) {
                download = false
                downloadMessage = ""
                downloadPercent = null
                downloadTitle = ""
            } else {
                download = true
                downloadMessage = message
                downloadPercent = percent
            }
            post()
        }

        fun setDownloadTitle(title: String) {
            if (title.isBlank()) return
            downloadTitle = title
            post()
        }

        private fun post() {
            instance?.postRefresh()
        }
    }
}