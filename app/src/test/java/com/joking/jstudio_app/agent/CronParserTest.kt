package com.joking.jstudio_app.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class CronParserTest {

    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long {
        val c = Calendar.getInstance()
        c.set(y, mo - 1, d, h, mi, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    @Test
    fun parsesStepAndRange() {
        val cron = CronParser.parse("*/15 9-17 * * 1-5")
        assertNotNull(cron)
        assertEquals(setOf(0, 15, 30, 45), cron!!.minutes)
        assertTrue(cron.hours.contains(17))
        assertFalse(cron.hours.contains(18))
        assertTrue(cron.daysOfWeek.contains(1))
        assertFalse(cron.daysOfWeek.contains(6))
    }

    @Test
    fun sunday7NormalizesTo0() {
        val cron = CronParser.parse("0 0 * * 7")
        assertNotNull(cron)
        assertTrue(cron!!.daysOfWeek.contains(0))
    }

    @Test
    fun invalidExpressions() {
        assertFalse(CronParser.isValid("* * *"))
        assertFalse(CronParser.isValid("a 1 1 1 1"))
        assertFalse(CronParser.isValid("*/0 1 1 1 1"))
        assertFalse(CronParser.isValid("61 1 1 1 1"))
        assertTrue(CronParser.isValid("0 9 * * 1-5"))
    }

    @Test
    fun hasMatchFiresOnlyInsideWindow() {
        val nine = at(2026, 10, 5, 9, 0)
        assertTrue(CronParser.hasMatch("0 9 * * *", nine - 60_000, nine))
        assertFalse(CronParser.hasMatch("0 9 * * *", nine - 120_000, nine - 60_000))
    }

    @Test
    fun hasMatchCoversMinutesBetweenPolls() {
        val from = at(2026, 10, 5, 9, 0)
        val to = at(2026, 10, 5, 9, 16)
        assertTrue(CronParser.hasMatch("*/15 * * * *", from, to))
    }

    @Test
    fun weekdayField() {
        val monday9 = at(2026, 10, 5, 9, 0)
        assertTrue(CronParser.hasMatch("0 9 * * 1", monday9 - 1, monday9))
        val sunday9 = at(2026, 10, 4, 9, 0)
        assertFalse(CronParser.hasMatch("0 9 * * 1", sunday9 - 1, sunday9))
        assertTrue(CronParser.hasMatch("0 9 * * 0", sunday9 - 1, sunday9))
    }

    @Test
    fun dateAndMonthFields() {
        val jan1 = at(2027, 1, 1, 0, 0)
        assertTrue(CronParser.hasMatch("0 0 1 1 *", jan1 - 1, jan1))
        val feb1 = at(2027, 2, 1, 0, 0)
        assertFalse(CronParser.hasMatch("0 0 1 1 *", feb1 - 1, feb1))
    }

    @Test
    fun nextRunFindsUpcomingMinute() {
        val now = at(2026, 10, 5, 8, 30)
        val next = CronParser.nextRun("0 9 * * *", now)
        assertNotNull(next)
        assertEquals(at(2026, 10, 5, 9, 0), next)
        assertNull(CronParser.nextRun("bad expr", now))
    }
}
