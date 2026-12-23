package com.joking.jstudio_app.agent.tools

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import com.joking.jstudio_app.util.ToolPermissionBridge
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

class CalendarTool : Tool {

    override val name = "calendar"

    override val description =
        "读取日历与事件，或创建/更新/删除事件。action=list_calendars/list_events/create_event/update_event/delete_event；时间格式 yyyy-MM-dd HH:mm。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("action") {
                put("type", "string")
                putJsonArray("enum") {
                    add(JsonPrimitive("list_calendars")); add(JsonPrimitive("list_events"))
                    add(JsonPrimitive("create_event")); add(JsonPrimitive("update_event"))
                    add(JsonPrimitive("delete_event"))
                }
                put("description", "日历操作")
            }
            putJsonObject("calendar_id") { put("type", "integer"); put("description", "日历 id（创建事件时可选，默认第一个可写日历）") }
            putJsonObject("event_id") { put("type", "integer"); put("description", "事件 id（更新/删除必填）") }
            putJsonObject("title") { put("type", "string"); put("description", "事件标题") }
            putJsonObject("description") { put("type", "string"); put("description", "事件说明") }
            putJsonObject("location") { put("type", "string"); put("description", "事件地点") }
            putJsonObject("start") { put("type", "string"); put("description", "开始时间 yyyy-MM-dd HH:mm") }
            putJsonObject("end") { put("type", "string"); put("description", "结束时间 yyyy-MM-dd HH:mm") }
            putJsonObject("all_day") { put("type", "boolean"); put("description", "是否全天事件") }
            putJsonObject("timezone") { put("type", "string"); put("description", "时区，默认设备时区") }
            putJsonObject("reminders") {
                put("type", "array")
                putJsonObject("items") { put("type", "integer") }
                put("description", "提前提醒分钟数数组，如 [10, 60]")
            }
            putJsonObject("limit") { put("type", "integer"); put("description", "list_events 返回条数，默认 20，最大 50") }
            putJsonObject("query") { put("type", "string"); put("description", "list_events 标题/地点关键词") }
        }
        putJsonArray("required") { add(JsonPrimitive("action")) }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val action = (args["action"] as? String)?.trim()?.lowercase() ?: "list_events"
        return when (action) {
            "list_calendars" -> listCalendars(ctx)
            "list_events" -> listEvents(ctx, args)
            "create_event" -> createEvent(ctx, args)
            "update_event" -> updateEvent(ctx, args)
            "delete_event" -> deleteEvent(ctx, args)
            else -> "不支持的 calendar action：$action"
        }
    }

    private suspend fun has(ctx: ToolContext, permission: String): Boolean {
        if (ContextCompat.checkSelfPermission(ctx.appContext, permission) == PackageManager.PERMISSION_GRANTED) {
            return true
        }
        if (!ToolPermissionBridge.ensure(ctx.appContext, listOf(permission))) return false
        return ContextCompat.checkSelfPermission(ctx.appContext, permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun permissionHint(permission: String): String =
        "缺少日历权限（$permission）。请让用户在系统设置中授予日历读写权限后重试。"

    private suspend fun listCalendars(ctx: ToolContext): String {
        if (!has(ctx, Manifest.permission.READ_CALENDAR)) return permissionHint(Manifest.permission.READ_CALENDAR)
        val rows = mutableListOf<String>()
        ctx.appContext.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            arrayOf(
                CalendarContract.Calendars._ID,
                CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                CalendarContract.Calendars.ACCOUNT_NAME,
                CalendarContract.Calendars.CALENDAR_COLOR,
                CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
            ),
            null, null,
            "${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                rows += "id=${c.getLong(0)}  名称=${c.getString(1).orEmpty()}  账户=${c.getString(2).orEmpty()}  " +
                    "颜色=${c.getInt(3)}  权限=${c.getInt(4)}"
            }
        }
        return if (rows.isEmpty()) "没有可读取的日历。" else "日历：\n" + rows.joinToString("\n")
    }

    private suspend fun listEvents(ctx: ToolContext, args: Map<String, Any?>): String {
        if (!has(ctx, Manifest.permission.READ_CALENDAR)) return permissionHint(Manifest.permission.READ_CALENDAR)
        val limit = ((args["limit"] as? Number)?.toInt() ?: 20).coerceIn(1, 50)
        val query = (args["query"] as? String)?.trim().orEmpty()
        val now = System.currentTimeMillis()
        val selection = buildString {
            append("${CalendarContract.Events.DTSTART} >= ?")
            if (query.isNotBlank()) append(" AND (${CalendarContract.Events.TITLE} LIKE ? OR ${CalendarContract.Events.EVENT_LOCATION} LIKE ?)")
        }
        val selectionArgs = buildList {
            add(now.toString())
            if (query.isNotBlank()) { add("%$query%"); add("%$query%") }
        }.toTypedArray()
        val rows = mutableListOf<String>()
        ctx.appContext.contentResolver.query(
            CalendarContract.Events.CONTENT_URI,
            arrayOf(
                CalendarContract.Events._ID,
                CalendarContract.Events.TITLE,
                CalendarContract.Events.DTSTART,
                CalendarContract.Events.DTEND,
                CalendarContract.Events.EVENT_LOCATION,
                CalendarContract.Events.CALENDAR_ID,
            ),
            selection, selectionArgs,
            "${CalendarContract.Events.DTSTART} ASC",
        )?.use { c ->
            while (c.moveToNext() && rows.size < limit) {
                rows += "id=${c.getLong(0)}  ${c.getString(1).orEmpty()}  " +
                    "${fmt(c.getLong(2))} - ${fmt(c.getLong(3))}  ${c.getString(4).orEmpty()}"
            }
        }
        return if (rows.isEmpty()) "未来没有匹配的日历事件。" else "事件：\n" + rows.joinToString("\n")
    }

    private suspend fun createEvent(ctx: ToolContext, args: Map<String, Any?>): String {
        if (!has(ctx, Manifest.permission.WRITE_CALENDAR)) return permissionHint(Manifest.permission.WRITE_CALENDAR)
        val title = (args["title"] as? String)?.trim().orEmpty()
        if (title.isEmpty()) return "创建事件需要 title。"
        val start = parseTime(args["start"] as? String) ?: return "start 时间格式无效，应为 yyyy-MM-dd HH:mm。"
        val end = parseTime(args["end"] as? String) ?: (start + 60 * 60_000L)
        if (end <= start) return "结束时间必须晚于开始时间。"
        val calendarId = (args["calendar_id"] as? Number)?.toLong() ?: firstWritableCalendar(ctx)
        if (calendarId == null) return "没有可写入的日历。"
        val values = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, calendarId)
            put(CalendarContract.Events.TITLE, title)
            put(CalendarContract.Events.DESCRIPTION, (args["description"] as? String).orEmpty())
            put(CalendarContract.Events.EVENT_LOCATION, (args["location"] as? String).orEmpty())
            put(CalendarContract.Events.DTSTART, start)
            put(CalendarContract.Events.DTEND, end)
            put(CalendarContract.Events.ALL_DAY, if ((args["all_day"] as? Boolean) == true) 1 else 0)
            put(CalendarContract.Events.EVENT_TIMEZONE, (args["timezone"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
                ?: TimeZone.getDefault().id)
        }
        val uri = ctx.appContext.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
        val id = uri?.lastPathSegment
        addReminders(ctx, id?.toLongOrNull(), args["reminders"] as? List<*>)
        return "已创建日历事件：id=${id ?: "未知"}，$title ${fmt(start)} - ${fmt(end)}"
    }

    private suspend fun updateEvent(ctx: ToolContext, args: Map<String, Any?>): String {
        if (!has(ctx, Manifest.permission.WRITE_CALENDAR)) return permissionHint(Manifest.permission.WRITE_CALENDAR)
        val id = (args["event_id"] as? Number)?.toLong() ?: return "更新事件需要 event_id。"
        val values = ContentValues()
        (args["title"] as? String)?.trim()?.takeIf { it.isNotEmpty() }?.let { values.put(CalendarContract.Events.TITLE, it) }
        (args["description"] as? String)?.let { values.put(CalendarContract.Events.DESCRIPTION, it) }
        (args["location"] as? String)?.let { values.put(CalendarContract.Events.EVENT_LOCATION, it) }
        parseTime(args["start"] as? String)?.let { values.put(CalendarContract.Events.DTSTART, it) }
        parseTime(args["end"] as? String)?.let { values.put(CalendarContract.Events.DTEND, it) }
        (args["all_day"] as? Boolean)?.let { values.put(CalendarContract.Events.ALL_DAY, if (it) 1 else 0) }
        (args["timezone"] as? String)?.trim()?.takeIf { it.isNotEmpty() }?.let {
            values.put(CalendarContract.Events.EVENT_TIMEZONE, it)
        }
        if (values.size() == 0) return "没有可更新的字段。"
        val updated = ctx.appContext.contentResolver.update(
            ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id),
            values, null, null,
        )
        return if (updated > 0) "已更新日历事件 id=$id。" else "未找到事件 id=$id。"
    }

    private suspend fun deleteEvent(ctx: ToolContext, args: Map<String, Any?>): String {
        if (!has(ctx, Manifest.permission.WRITE_CALENDAR)) return permissionHint(Manifest.permission.WRITE_CALENDAR)
        val id = (args["event_id"] as? Number)?.toLong() ?: return "删除事件需要 event_id。"
        val deleted = ctx.appContext.contentResolver.delete(
            ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id),
            null, null,
        )
        return if (deleted > 0) "已删除日历事件 id=$id。" else "未找到事件 id=$id。"
    }

    private fun firstWritableCalendar(ctx: ToolContext): Long? {
        ctx.appContext.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            arrayOf(CalendarContract.Calendars._ID),
            "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ?",
            arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString()),
            null,
        )?.use { c -> if (c.moveToFirst()) return c.getLong(0) }
        return null
    }

    private fun addReminders(ctx: ToolContext, eventId: Long?, reminders: List<*>?) {
        if (eventId == null || reminders.isNullOrEmpty()) return
        reminders.mapNotNull { (it as? Number)?.toInt() }.take(5).forEach { minutes ->
            val values = ContentValues().apply {
                put(CalendarContract.Reminders.EVENT_ID, eventId)
                put(CalendarContract.Reminders.MINUTES, minutes)
                put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
            }
            runCatching { ctx.appContext.contentResolver.insert(CalendarContract.Reminders.CONTENT_URI, values) }
        }
    }

    private fun parseTime(raw: String?): Long? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        text.toLongOrNull()?.let { return it }
        return runCatching {
            val format = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
            format.parse(text)?.time
        }.getOrNull()
    }

    private fun fmt(ts: Long): String {
        if (ts <= 0) return "-"
        return SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(java.util.Date(ts))
    }
}
