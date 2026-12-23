package com.joking.jstudio_app.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import android.content.Context

data class PostInfo(
    val pkg: String,
    val title: String,
    val text: String,
    val postedAt: Long,
)

class StarNotificationListenerService : NotificationListenerService() {

    companion object {
        private const val MAX_KEEP = 60

        @Volatile
        var connected = false
            private set

        private val history = ArrayDeque<PostInfo>()

        fun permissionGranted(context: Context): Boolean =
            runCatching {
                NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
            }.getOrDefault(false)

        fun snapshot(): List<PostInfo> = synchronized(history) { history.toList() }

        private fun remember(info: PostInfo) {
            synchronized(history) {
                history.addFirst(info)
                while (history.size > MAX_KEEP) history.removeLast()
            }
        }
    }

    override fun onListenerConnected() {
        connected = true
    }

    override fun onListenerDisconnected() {
        connected = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val n = sbn ?: return
        remember(
            PostInfo(
                pkg = n.packageName.orEmpty(),
                title = n.notification.extras?.getCharSequence(android.app.Notification.EXTRA_TITLE)
                    ?.toString().orEmpty(),
                text = n.notification.extras?.getCharSequence(android.app.Notification.EXTRA_TEXT)
                    ?.toString().orEmpty(),
                postedAt = n.postTime,
            ),
        )
    }
}