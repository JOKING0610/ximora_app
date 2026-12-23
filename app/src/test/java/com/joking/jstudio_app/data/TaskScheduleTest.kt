package com.joking.jstudio_app.data

import com.joking.jstudio_app.agent.CronParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class TaskScheduleTest {


    @Test
    fun `空白或损坏的调度回落到仅手动`() {
        assertEquals(TaskSchedule.KIND_MANUAL, TaskScheduleCodec.decode(null).kind)
        assertEquals(TaskSchedule.KIND_MANUAL, TaskScheduleCodec.decode("").kind)
        assertEquals(TaskSchedule.KIND_MANUAL, TaskScheduleCodec.decode("not json").kind)
        assertEquals(
            TaskSchedule.KIND_MANUAL,
            TaskScheduleCodec.decode(TaskScheduleCodec.encode(TaskSchedule())).kind,
        )
    }

    @Test
    fun `周期调度往返一致`() {
        val schedule = TaskSchedule(
            kind = TaskSchedule.KIND_CRON,
            cron = "0 9 * * 1-5",
            preset = SchedulePresets.WEEKDAY,
        )
        assertEquals(schedule, TaskScheduleCodec.decode(TaskScheduleCodec.encode(schedule)))
    }

    @Test
    fun `一次性调度往返一致`() {
        val at = System.currentTimeMillis() + 3_600_000
        val schedule = TaskSchedule(kind = TaskSchedule.KIND_ONCE, at = at)
        assertEquals(schedule, TaskScheduleCodec.decode(TaskScheduleCodec.encode(schedule)))
    }

    @Test
    fun `间隔调度往返保留真实间隔与锚点`() {
        val schedule = TaskSchedule(
            kind = TaskSchedule.KIND_CRON,
            cron = "0 9 */5 * *",
            preset = SchedulePresets.INTERVAL,
            everyDays = 5,
            anchorAt = 1_800_000_000_000,
        )
        assertEquals(schedule, TaskScheduleCodec.decode(TaskScheduleCodec.encode(schedule)))
    }

    @Test
    fun `真实间隔按自然日推进 不受月末跳变影响`() {
        val anchor = atLocal(2026, Calendar.JANUARY, 30, 9, 0)
        val schedule = TaskSchedule(
            kind = TaskSchedule.KIND_CRON,
            cron = "0 9 */3 * *",
            preset = SchedulePresets.INTERVAL,
            everyDays = 3,
            anchorAt = anchor,
        )
        assertEquals(anchor, TaskScheduleCodec.nextFireAt(schedule, anchor - 60_000))
        val feb2 = atLocal(2026, Calendar.FEBRUARY, 2, 9, 0)
        assertEquals(feb2, TaskScheduleCodec.nextFireAt(schedule, anchor))
        assertEquals(atLocal(2026, Calendar.FEBRUARY, 5, 9, 0), TaskScheduleCodec.nextFireAt(schedule, feb2))
    }

    @Test
    fun `缺少锚点的间隔调度回退 cron 近似`() {
        val from = atLocal(2026, Calendar.MARCH, 1, 10, 0)
        val schedule = TaskSchedule(
            kind = TaskSchedule.KIND_CRON,
            cron = "0 9 */3 * *",
            preset = SchedulePresets.INTERVAL,
        )
        assertEquals(CronParser.nextRun("0 9 */3 * *", from), TaskScheduleCodec.nextFireAt(schedule, from))
    }

    @Test
    fun `仅有效调度可自动触发`() {
        assertFalse(TaskScheduleCodec.isUsable(TaskSchedule()))
        assertFalse(TaskScheduleCodec.isUsable(TaskSchedule(kind = TaskSchedule.KIND_CRON)))
        assertFalse(TaskScheduleCodec.isUsable(TaskSchedule(kind = TaskSchedule.KIND_CRON, cron = "0 9 * *")))
        assertTrue(TaskScheduleCodec.isUsable(TaskSchedule(kind = TaskSchedule.KIND_CRON, cron = "0 9 * * *")))
        assertFalse(TaskScheduleCodec.isUsable(TaskSchedule(kind = TaskSchedule.KIND_ONCE)))
        assertTrue(TaskScheduleCodec.isUsable(TaskSchedule(kind = TaskSchedule.KIND_ONCE, at = 1L)))
    }

    @Test
    fun `一次性调度的下次触发只在时刻仍未来时给出`() {
        val now = 1_800_000_000_000
        assertEquals(now + 60_000, TaskScheduleCodec.nextFireAt(TaskSchedule(TaskSchedule.KIND_ONCE, at = now + 60_000), now))
        assertNull(TaskScheduleCodec.nextFireAt(TaskSchedule(TaskSchedule.KIND_ONCE, at = now), now))
        assertNull(TaskScheduleCodec.nextFireAt(TaskSchedule(), now))
    }

    @Test
    fun `周期调度的下次触发落在当天指定时刻`() {
        val now = System.currentTimeMillis()
        val next = TaskScheduleCodec.nextFireAt(
            TaskSchedule(kind = TaskSchedule.KIND_CRON, cron = "30 4 * * *"),
            now,
        ) ?: error("每天 04:30 应在两个月内命中")
        val cal = Calendar.getInstance().apply { timeInMillis = next }
        assertEquals(4, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, cal.get(Calendar.MINUTE))
        assertTrue(next > now)
    }

    @Test
    fun `人话描述覆盖三种调度`() {
        assertEquals("仅手动", TaskScheduleCodec.describe(TaskSchedule()))
        assertTrue(
            TaskScheduleCodec.describe(
                TaskSchedule(kind = TaskSchedule.KIND_CRON, cron = "0 9 * * *", preset = SchedulePresets.DAILY),
            ).contains("每天 09:00"),
        )
        assertTrue(
            TaskScheduleCodec.describe(
                TaskSchedule(kind = TaskSchedule.KIND_ONCE, at = System.currentTimeMillis()),
            ).startsWith("一次性"),
        )
    }


    @Test
    fun `预设生成标准 cron`() {
        assertEquals("5 8 * * *", SchedulePresets.toCron(SchedulePresets.DAILY, 8, 5))
        assertEquals("5 8 * * 1-5", SchedulePresets.toCron(SchedulePresets.WEEKDAY, 8, 5))
        assertEquals("5 8 * * 3", SchedulePresets.toCron(SchedulePresets.WEEKLY, 8, 5, weekday = 3))
        assertEquals("5 8 */4 * *", SchedulePresets.toCron(SchedulePresets.INTERVAL, 8, 5, everyDays = 4))
        assertNull(SchedulePresets.toCron(SchedulePresets.CUSTOM, 8, 5))
        assertNull(SchedulePresets.toCron(SchedulePresets.DAILY, 24, 0))
        assertNull(SchedulePresets.toCron(SchedulePresets.DAILY, 8, 60))
        assertNull(SchedulePresets.toCron(SchedulePresets.WEEKLY, 8, 5, weekday = 7))
    }

    @Test
    fun `间隔天数夹取到 2 到 30 天`() {
        assertEquals("5 8 */2 * *", SchedulePresets.toCron(SchedulePresets.INTERVAL, 8, 5, everyDays = 0))
        assertEquals("5 8 */30 * *", SchedulePresets.toCron(SchedulePresets.INTERVAL, 8, 5, everyDays = 90))
    }

    @Test
    fun `四种预设 cron 可反解回自身`() {
        for (preset in SchedulePresets.ALL) {
            val cron = SchedulePresets.toCron(preset, 9, 0, weekday = 2, everyDays = 3)!!
            assertEquals(preset, SchedulePresets.fromCron(cron))
        }
    }

    @Test
    fun `无法反解的 cron 视为自定义`() {
        assertEquals(SchedulePresets.CUSTOM, SchedulePresets.fromCron("0 9 * * 1,3,5"))
        assertEquals(SchedulePresets.CUSTOM, SchedulePresets.fromCron("0 9-18 * * *"))
        assertEquals(SchedulePresets.CUSTOM, SchedulePresets.fromCron("垃圾"))
    }

    @Test
    fun `resolve 优先用记忆的预设 否则按 cron 反解`() {
        val stored = TaskSchedule(
            kind = TaskSchedule.KIND_CRON,
            cron = "0 9 * * 1,3,5",
            preset = SchedulePresets.WEEKLY,
        )
        assertEquals(SchedulePresets.WEEKLY, SchedulePresets.resolve(stored))
        assertEquals(
            SchedulePresets.DAILY,
            SchedulePresets.resolve(TaskSchedule(kind = TaskSchedule.KIND_CRON, cron = "0 9 * * *")),
        )
        assertNull(SchedulePresets.resolve(TaskSchedule(kind = TaskSchedule.KIND_CRON, cron = "0 9 * * 1,3,5")))
        assertNull(SchedulePresets.resolve(TaskSchedule(kind = TaskSchedule.KIND_ONCE, at = 1L)))
    }

    @Test
    fun `卡片文案按预设渲染为整点人话`() {
        fun label(preset: String, cron: String): String? =
            SchedulePresets.label(TaskSchedule(kind = TaskSchedule.KIND_CRON, cron = cron, preset = preset))

        assertEquals("每天 09:05", label(SchedulePresets.DAILY, "5 9 * * *"))
        assertEquals("工作日 09:05", label(SchedulePresets.WEEKDAY, "5 9 * * 1-5"))
        assertEquals("每周一 09:05", label(SchedulePresets.WEEKLY, "5 9 * * 1"))
        assertEquals("每 3 天 09:05", label(SchedulePresets.INTERVAL, "5 9 */3 * *"))
        assertEquals(
            "每 5 天 09:05",
            SchedulePresets.label(
                TaskSchedule(
                    kind = TaskSchedule.KIND_CRON,
                    cron = "5 9 */3 * *",
                    preset = SchedulePresets.INTERVAL,
                    everyDays = 5,
                    anchorAt = 1L,
                ),
            ),
        )
        assertNull(label(SchedulePresets.CUSTOM, "5 9 * * 1,3,5"))
        assertNull(SchedulePresets.label(TaskSchedule()))
    }

    private fun atLocal(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance().apply {
            clear()
            set(year, month, day, hour, minute, 0)
        }.timeInMillis
}
