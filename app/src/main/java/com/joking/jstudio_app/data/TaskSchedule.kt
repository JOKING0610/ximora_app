package com.joking.jstudio_app.data

import com.joking.jstudio_app.agent.CronParser
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Serializable
data class TaskSchedule(
    val kind: String = KIND_MANUAL,
    val at: Long = 0,
    val cron: String = "",
    val preset: String = "",
    val everyDays: Int = 0,
    val anchorAt: Long = 0,
) {
    companion object {
        const val KIND_MANUAL = "manual"
        const val KIND_ONCE = "once"
        const val KIND_CRON = "cron"
    }
}

object TaskScheduleCodec {

    private const val DAY_MS = 24 * 3600_000L
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())

    fun decode(raw: String?): TaskSchedule {
        if (raw.isNullOrBlank()) return TaskSchedule()
        return runCatching { json.decodeFromString<TaskSchedule>(raw) }.getOrDefault(TaskSchedule())
    }

    fun encode(schedule: TaskSchedule): String = json.encodeToString(schedule)

    fun isUsable(schedule: TaskSchedule): Boolean = when (schedule.kind) {
        TaskSchedule.KIND_ONCE -> schedule.at > 0
        TaskSchedule.KIND_CRON -> CronParser.isValid(schedule.cron)
        else -> false
    }

    fun nextFireAt(schedule: TaskSchedule, from: Long): Long? = when (schedule.kind) {
        TaskSchedule.KIND_ONCE -> schedule.at.takeIf { it > from }
        TaskSchedule.KIND_CRON ->
            intervalNext(schedule, from) ?: CronParser.nextRun(schedule.cron, from)
        else -> null
    }

    private fun intervalNext(schedule: TaskSchedule, from: Long): Long? {
        if (schedule.preset != SchedulePresets.INTERVAL) return null
        val days = schedule.everyDays.takeIf { it in 2..30 } ?: return null
        val anchor = schedule.anchorAt.takeIf { it > 0 } ?: return null
        if (anchor > from) return anchor
        val anchorCal = Calendar.getInstance().apply { timeInMillis = anchor }
        val hour = anchorCal.get(Calendar.HOUR_OF_DAY)
        val minute = anchorCal.get(Calendar.MINUTE)
        var step = ((from - anchor) / DAY_MS / days).toInt().coerceAtLeast(1)
        var next = plusDaysAtTime(anchor, step * days, hour, minute)
        while (next <= from) {
            step++
            next = plusDaysAtTime(anchor, step * days, hour, minute)
        }
        return next
    }

    private fun plusDaysAtTime(anchor: Long, days: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance().apply {
            timeInMillis = anchor
            add(Calendar.DAY_OF_YEAR, days)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    fun describe(schedule: TaskSchedule): String = when (schedule.kind) {
        TaskSchedule.KIND_ONCE -> "一次性 " + dateFormat.format(Date(schedule.at))
        TaskSchedule.KIND_CRON -> SchedulePresets.label(schedule)?.let { "定时 · $it" }
            ?: ("定时 · " + schedule.cron)
        else -> "仅手动"
    }
}
