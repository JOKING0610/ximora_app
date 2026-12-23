package com.joking.jstudio_app.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.joking.jstudio_app.MainActivity
import com.joking.jstudio_app.R

object NotifyHelper {

    const val CHANNEL_REPLY = "jstudio_reply"

    const val CHANNEL_TASK = "jstudio_task"

    const val EXTRA_SESSION_ID = "extra_session_id"

    const val EXTRA_TASK_ID = "extra_task_id"

    @Volatile
    var uiResumed: Boolean = false

    private const val PREF_NAME = "notify_permission"

    private const val KEY_PERMISSION_ASKED = "notify_perm_asked"

    private const val ID_BASE = 0x5000_0000


    fun postReply(context: Context, sessionId: String?, title: String, text: String): Boolean =
        post(context, CHANNEL_REPLY, "reply:$sessionId", title, text, sessionId, null)

    fun postAskUser(context: Context, sessionId: String?, text: String): Boolean =
        post(context, CHANNEL_REPLY, "ask:$sessionId", null, text, sessionId, null)

    fun postTask(context: Context, taskId: String?, title: String, text: String): Boolean =
        post(context, CHANNEL_TASK, "task:$taskId", title, text, null, taskId)

    fun cancelTask(context: Context, taskId: String) {
        try {
            val id = ID_BASE or ("task:$taskId".hashCode() and 0x0FFF_FFFF)
            context.getSystemService(NotificationManager::class.java)?.cancel(id)
        } catch (_: Exception) {
        }
    }


    fun hasPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun shouldAskPermission(context: Context): Boolean =
        !hasPermission(context) && !askedPermission(context)

    fun markPermissionAsked(context: Context) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PERMISSION_ASKED, true)
            .apply()
    }

    private fun askedPermission(context: Context): Boolean =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_PERMISSION_ASKED, false)


    private fun post(
        context: Context,
        channelId: String,
        key: String,
        title: String?,
        text: String,
        sessionId: String?,
        taskId: String?,
    ): Boolean {
        if (!hasPermission(context)) return false
        return try {
            ensureChannels(context)
            val id = ID_BASE or (key.hashCode() and 0x0FFF_FFFF)

            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                sessionId?.let { putExtra(EXTRA_SESSION_ID, it) }
                taskId?.let { putExtra(EXTRA_TASK_ID, it) }
            }
            val contentIntent = PendingIntent.getActivity(
                context,
                id,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Notification.Builder(context, channelId)
            } else {
                @Suppress("DEPRECATION")
                Notification.Builder(context)
            }
            val notification = builder
                .setSmallIcon(R.drawable.ic_app_icon)
                .setContentTitle(title ?: context.getString(R.string.app_name))
                .setContentText(text)
                .setContentIntent(contentIntent)
                .setAutoCancel(true)
                .setPriority(Notification.PRIORITY_HIGH)
                .build()

            val nm = context.getSystemService(NotificationManager::class.java)
            nm?.notify(id, notification)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_REPLY) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_REPLY, "消息回复", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "收到新回复 / 需要你确认时提醒"
                },
            )
        }
        if (nm.getNotificationChannel(CHANNEL_TASK) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_TASK, "任务提醒", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "任务状态变化 / 需要拍板时提醒"
                },
            )
        }
    }
}
