package com.joking.jstudio_app.agent.tools

import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

class SystemTimeTool : Tool {

    override val name: String = "system_time"

    override val description: String =
        "读取设备当前的系统时间：本地日期时间、星期、时区与 Unix 时间戳。" +
            "当用户问及当前日期/时间，或回答需要以今天为基准推算日期时使用。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {}
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val now = System.currentTimeMillis()
        val zone = TimeZone.getDefault()
        val datetime = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(Date(now))
        val weekday = SimpleDateFormat("EEEE", Locale.CHINA).format(Date(now))
        return buildString {
            append("当前系统时间：").append(datetime)
            append("\n星期：").append(weekday)
            append("\n时区：").append(zone.id).append("（").append(formatOffset(zone.getOffset(now))).append("）")
            append("\nUnix 时间戳：").append(now / 1000).append(" 秒")
        }
    }

    private fun formatOffset(offsetMs: Int): String {
        val minutes = (offsetMs / 60000f).roundToInt()
        val sign = if (minutes < 0) "-" else "+"
        val absMinutes = abs(minutes)
        return "UTC$sign${String.format(Locale.US, "%02d:%02d", absMinutes / 60, absMinutes % 60)}"
    }
}