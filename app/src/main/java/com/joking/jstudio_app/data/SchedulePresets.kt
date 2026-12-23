package com.joking.jstudio_app.data

import com.joking.jstudio_app.agent.CronParser

object SchedulePresets {

    const val DAILY = "daily"
    const val WEEKLY = "weekly"
    const val WEEKDAY = "weekday"
    const val INTERVAL = "interval"
    const val CUSTOM = "custom"

    val ALL = listOf(DAILY, WEEKLY, WEEKDAY, INTERVAL)

    private val DAY_NAMES = arrayOf("日", "一", "二", "三", "四", "五", "六")

    fun toCron(preset: String, hour: Int, minute: Int, weekday: Int = 1, everyDays: Int = 2): String? {
        if (hour !in 0..23 || minute !in 0..59) return null
        return when (preset) {
            DAILY -> "$minute $hour * * *"
            WEEKLY -> if (weekday in 0..6) "$minute $hour * * $weekday" else null
            WEEKDAY -> "$minute $hour * * 1-5"
            INTERVAL -> "$minute $hour */${everyDays.coerceIn(2, 30)} * *"
            else -> null
        }
    }

    fun fromCron(cron: String): String {
        val c = CronParser.parse(cron) ?: return CUSTOM
        if (c.minutes.size != 1 || c.hours.size != 1) return CUSTOM
        if (c.months != (1..12).toSet()) return CUSTOM
        val allDom = c.daysOfMonth == (1..31).toSet()
        val allDow = c.daysOfWeek == (0..6).toSet()
        return when {
            allDom && allDow -> DAILY
            allDom && c.daysOfWeek == setOf(1, 2, 3, 4, 5) -> WEEKDAY
            allDom && c.daysOfWeek.size == 1 -> WEEKLY
            allDow && intervalDays(c) != null -> INTERVAL
            else -> CUSTOM
        }
    }

    fun resolve(schedule: TaskSchedule): String? {
        if (schedule.kind != TaskSchedule.KIND_CRON) return null
        val stored = schedule.preset
        val preset = when {
            stored.isEmpty() || stored !in ALL && stored != CUSTOM -> fromCron(schedule.cron)
            else -> stored
        }
        return preset.takeIf { it in ALL }
    }

    fun label(schedule: TaskSchedule): String? {
        if (schedule.kind != TaskSchedule.KIND_CRON) return null
        val c = CronParser.parse(schedule.cron) ?: return null
        val minute = c.minutes.singleOrNull() ?: return null
        val hour = c.hours.singleOrNull() ?: return null
        val time = "%02d:%02d".format(hour, minute)
        return when (resolve(schedule)) {
            DAILY -> "每天 $time"
            WEEKDAY -> "工作日 $time"
            WEEKLY -> c.daysOfWeek.singleOrNull()?.let { "每周${DAY_NAMES[it]} $time" }
            INTERVAL ->
                (schedule.everyDays.takeIf { it in 2..30 } ?: intervalDays(c))
                    ?.let { "每 $it 天 $time" }
            else -> null
        }
    }

    private fun intervalDays(c: CronParser.Cron): Int? {
        val dom = c.daysOfMonth.sorted()
        if (dom.size < 2 || dom.first() != 1) return null
        val step = dom[1] - dom[0]
        if (step !in 2..30) return null
        return step.takeIf { dom == (1..31 step it).toList() }
    }
}
