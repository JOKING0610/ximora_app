package com.joking.jstudio_app.agent.tools

import android.content.Context
import com.joking.jstudio_app.core.localizedText
import com.joking.jstudio_app.device.AndroidDeviceGateway
import com.joking.jstudio_app.device.accessibility.AgentAccessibilityService
import com.joking.jstudio_app.tools.notifications.AgentNotificationListenerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class HiddenTool(
    val name: String,
    val reason: String,
)

object ToolAvailabilityGate {

    private val rootDeviceTools = setOf(
        "device_list_apps", "device_open", "device_observe", "device_action",
        "device_batch", "device_gesture", "device_wait_for", "device_close",
    )

    private val _hidden = MutableStateFlow<List<HiddenTool>>(emptyList())
    val hidden: StateFlow<List<HiddenTool>> = _hidden.asStateFlow()

    private const val ROOT_CACHE_MS = 5_000L
    private var rootCheckedAt = 0L
    private var rootEnabled = false

    fun reasonFor(name: String, context: Context): String? = when {
        name in rootDeviceTools -> rootReason(context)
        name.startsWith("recipe_") -> accessibilityReason()
        name.startsWith("notifications_") && name != "notifications_open_settings" -> notificationReason()
        else -> null
    }

    fun publish(hidden: List<HiddenTool>) {
        if (_hidden.value != hidden) _hidden.value = hidden
    }

    private fun rootReason(context: Context): String? {
        val now = System.currentTimeMillis()
        if (now - rootCheckedAt > ROOT_CACHE_MS) {
            rootCheckedAt = now
            rootEnabled = runCatching {
                AndroidDeviceGateway(context.applicationContext).rootAccessState().enabled
            }.getOrDefault(false)
        }
        return if (rootEnabled) {
            null
        } else {
            localizedText("需要先授予 Root 权限", "Grant Root access first.")
        }
    }

    private fun accessibilityReason(): String? =
        if (AgentAccessibilityService.connected != null) {
            null
        } else {
            localizedText("需要先开启无障碍服务", "Enable the accessibility service first.")
        }

    private fun notificationReason(): String? =
        if (AgentNotificationListenerService.connected != null) {
            null
        } else {
            localizedText(
                "需要先在系统设置中授予通知使用权",
                "Grant notification access in system settings first.",
            )
        }
}
