package com.joking.jstudio_app.agent

import com.joking.jstudio_app.data.AppSettings
import com.joking.jstudio_app.data.SessionEntity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultToolCountTest {

    @Test
    fun builtInAgentToolsStayWithinBudget() {
        val tools = DefaultToolRegistry().getTools(AppSettings(chatMode = SessionEntity.MODE_AGENT))
        val names = tools.map { it.name }
        assertTrue("默认内置工具数量=${tools.size}：$names", tools.size <= 60)
    }

    @Test
    fun highRiskToolsAreNotRegisteredByDefault() {
        val names = DefaultToolRegistry()
            .getTools(AppSettings(chatMode = SessionEntity.MODE_AGENT))
            .map { it.name }
            .toSet()
        listOf(
            "adb", "contacts", "sms", "call", "camera_photo", "audio_record",
            "screen_record", "location_get", "clipboard_read", "novel_search",
        ).forEach { name ->
            assertFalse("高风险工具 $name 不应默认注册", name in names)
        }
    }

    @Test
    fun chatModeOnlyExposesWhitelistedTools() {
        val names = DefaultToolRegistry()
            .getTools(AppSettings(chatMode = SessionEntity.MODE_CHAT))
            .map { it.name }
            .toSet()
        assertTrue("time" in names)
        assertTrue("ask_user" in names)
        assertFalse("contacts" in names)
        assertFalse("camera_photo" in names)
        assertFalse("adb" in names)
    }
}
