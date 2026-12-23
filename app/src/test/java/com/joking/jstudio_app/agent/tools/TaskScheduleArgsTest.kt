package com.joking.jstudio_app.agent.tools

import com.joking.jstudio_app.data.SchedulePresets
import com.joking.jstudio_app.data.TaskSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class TaskScheduleArgsTest {

    @Test
    fun `都不给表示仅手动`() {
        val (schedule, err) = TaskScheduleArgs.parse(null, null)
        assertNull(err)
        assertEquals(TaskSchedule.KIND_MANUAL, schedule!!.kind)
    }

    @Test
    fun `cron 与 at 互斥`() {
        val (schedule, err) = TaskScheduleArgs.parse("0 10 * * *", "2099-01-01 10:00")
        assertNull(schedule)
        assertTrue(err!!.contains("不能同时配置"))
    }

    @Test
    fun `合法 cron 生成周期调度并记忆预设`() {
        val (schedule, err) = TaskScheduleArgs.parse("0 10 * * *", null)
        assertNull(err)
        assertEquals(TaskSchedule.KIND_CRON, schedule!!.kind)
        assertEquals("0 10 * * *", schedule.cron)
        assertEquals(SchedulePresets.DAILY, schedule.preset)
    }

    @Test
    fun `非法 cron 返回错误说明`() {
        val (schedule, err) = TaskScheduleArgs.parse("0 10 * *", null)
        assertNull(schedule)
        assertTrue(err!!.contains("cron 表达式不合法"))
    }

    @Test
    fun `空白 cron 不影响一次性解析`() {
        val (schedule, err) = TaskScheduleArgs.parse("  ", futureAt())
        assertNull(err)
        assertEquals(TaskSchedule.KIND_ONCE, schedule!!.kind)
    }

    @Test
    fun `未来的 at 解析为一次性调度`() {
        val at = futureAt()
        val (schedule, err) = TaskScheduleArgs.parse(null, at)
        assertNull(err)
        assertEquals(TaskSchedule.KIND_ONCE, schedule!!.kind)
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        assertEquals(at, fmt.format(Date(schedule.at)))
    }

    @Test
    fun `过去的 at 返回错误`() {
        val past = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
            .format(Date(System.currentTimeMillis() - 24 * 3600_000L))
        val (schedule, err) = TaskScheduleArgs.parse(null, past)
        assertNull(schedule)
        assertTrue(err!!.contains("已过去"))
    }

    @Test
    fun `at 格式不合法返回错误`() {
        val (schedule, err) = TaskScheduleArgs.parse(null, "明天上午十点")
        assertNull(schedule)
        assertTrue(err!!.contains("格式不合法"))
    }

    @Test
    fun `at 支持斜杠与带秒格式`() {
        for (at in listOf(futureAt("yyyy/MM/dd HH:mm"), futureAt("yyyy-MM-dd HH:mm:ss"))) {
            val (schedule, err) = TaskScheduleArgs.parse(null, at)
            assertNull(err)
            assertNotNull(schedule)
            assertEquals(TaskSchedule.KIND_ONCE, schedule!!.kind)
        }
    }

    private fun futureAt(pattern: String = "yyyy-MM-dd HH:mm"): String =
        SimpleDateFormat(pattern, Locale.getDefault())
            .format(Date(System.currentTimeMillis() + 24 * 3600_000L))
}
