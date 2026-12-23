package com.joking.jstudio_app.agent

import com.joking.jstudio_app.agent.tools.ScreenKeyTool
import com.joking.jstudio_app.service.DeviceGateway
import com.joking.jstudio_app.service.StarAccessibilityService
import com.joking.jstudio_app.util.FileLogger

object FastPath {

    enum class NavAction {
        BACK, HOME, RECENTS, NOTIFICATIONS
    }

    fun isFastPath(key: String): Boolean {
        return key.lowercase() in setOf("back", "home", "recents", "notifications")
    }

    suspend fun execute(key: String, gateway: DeviceGateway): Boolean {
        val action = when (key.lowercase()) {
            "back" -> NavAction.BACK
            "home" -> NavAction.HOME
            "recents" -> NavAction.RECENTS
            "notifications" -> NavAction.NOTIFICATIONS
            else -> return false
        }

        FileLogger.log("fastpath", "执行快速导航：$action")
        return when (action) {
            NavAction.BACK -> gateway.pressBack()
            NavAction.HOME -> gateway.pressHome()
            NavAction.RECENTS -> gateway.pressRecents()
            NavAction.NOTIFICATIONS -> gateway.openNotifications()
        }
    }

    fun extractKey(args: Map<String, Any?>): String? {
        return (args["key"] as? String)?.trim()?.lowercase()
    }
}
