package com.joking.jstudio_app.agent

import java.util.Calendar

object CronParser {

    data class Cron(
        val minutes: Set<Int>,
        val hours: Set<Int>,
        val daysOfMonth: Set<Int>,
        val months: Set<Int>,
        val daysOfWeek: Set<Int>,
    )

    fun parse(expr: String): Cron? {
        val fields = expr.trim().split(' ').filter { it.isNotBlank() }
        if (fields.size != 5) return null
        val minute = fieldSet(fields[0], 0, 59) ?: return null
        val hour = fieldSet(fields[1], 0, 23) ?: return null
        val dom = fieldSet(fields[2], 1, 31) ?: return null
        val month = fieldSet(fields[3], 1, 12) ?: return null
        val dowRaw = fieldSet(fields[4], 0, 7) ?: return null
        val dow = dowRaw.map { if (it == 7) 0 else it }.toSet()
        return Cron(minute, hour, dom, month, dow)
    }

    fun isValid(expr: String): Boolean = parse(expr) != null

    fun hasMatch(expr: String, fromMs: Long, toMs: Long): Boolean {
        val cron = parse(expr) ?: return false
        if (toMs <= fromMs) return false
        val startMinute = fromMs / 60_000 + 1
        val endMinute = toMs / 60_000
        if (endMinute - startMinute > MAX_SCAN_MINUTES) return false
        val cal = Calendar.getInstance()
        var m = startMinute
        while (m <= endMinute) {
            if (matches(cron, m * 60_000L, cal)) return true
            m++
        }
        return false
    }

    fun nextRun(expr: String, fromMs: Long): Long? {
        val cron = parse(expr) ?: return null
        val startMinute = fromMs / 60_000 + 1
        val horizon = startMinute + 62L * 24 * 60
        val cal = Calendar.getInstance()
        var m = startMinute
        while (m <= horizon) {
            if (matches(cron, m * 60_000L, cal)) return m * 60_000L
            m++
        }
        return null
    }

    private fun matches(cron: Cron, epochMs: Long, cal: Calendar): Boolean {
        cal.timeInMillis = epochMs
        val dow = calDowToCron(cal.get(Calendar.DAY_OF_WEEK))
        return cron.minutes.contains(cal.get(Calendar.MINUTE)) &&
            cron.hours.contains(cal.get(Calendar.HOUR_OF_DAY)) &&
            cron.daysOfMonth.contains(cal.get(Calendar.DAY_OF_MONTH)) &&
            cron.months.contains(cal.get(Calendar.MONTH) + 1) &&
            cron.daysOfWeek.contains(dow)
    }

    private fun calDowToCron(javaDow: Int): Int = if (javaDow == Calendar.SUNDAY) 0 else javaDow - 1

    private fun fieldSet(spec: String, min: Int, max: Int): Set<Int>? {
        val out = HashSet<Int>()
        for (part in spec.split(',')) {
            val values = partValues(part.trim(), min, max) ?: return null
            out.addAll(values)
        }
        return out.ifEmpty { null }
    }

    private fun partValues(part: String, min: Int, max: Int): List<Int>? {
        if (part.isEmpty()) return null
        val slash = part.split('/')
        if (slash.size > 2) return null
        val step = if (slash.size == 2) slash[1].toIntOrNull() ?: return null else 1
        if (step < 1) return null
        val base = slash[0]
        val range = when {
            base == "*" -> min..max
            base.contains('-') -> {
                val a = base.substringBefore('-').toIntOrNull() ?: return null
                val b = base.substringAfter('-').toIntOrNull() ?: return null
                if (a < min || b > max || a > b) return null
                a..b
            }
            else -> {
                val a = base.toIntOrNull() ?: return null
                if (a < min || a > max) return null
                if (slash.size == 2) a..max else a..a
            }
        }
        val out = ArrayList<Int>()
        var v = range.first
        while (v <= range.last) {
            out.add(v)
            v += step
        }
        return out
    }

    private const val MAX_SCAN_MINUTES = 3 * 24 * 60
}