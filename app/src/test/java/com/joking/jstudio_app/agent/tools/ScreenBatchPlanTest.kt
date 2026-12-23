package com.joking.jstudio_app.agent.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenBatchPlanTest {

    @Test
    fun `正常批次解析通过`() {
        val (steps, err) = ScreenBatchPlan.parse(
            mapOf(
                "steps" to listOf(
                    mapOf("action" to "tap", "text" to "设置"),
                    mapOf("action" to "swipe", "dir" to "up", "times" to 3),
                    mapOf("action" to "wait", "ms" to 800),
                    mapOf("action" to "key", "key" to "back"),
                ),
            ),
        )
        assertNull(err)
        assertEquals(4, steps.size)
        assertEquals(listOf("tap", "swipe", "wait", "key"), steps.map { it.action })
    }

    @Test
    fun `缺 steps 或空 steps 报错`() {
        assertNotNull(ScreenBatchPlan.parse(emptyMap()).second)
        assertNotNull(ScreenBatchPlan.parse(mapOf("steps" to emptyList<Map<String, Any?>>())).second)
    }

    @Test
    fun `超过步数上限报错`() {
        val tooMany = (1..11).map { mapOf<String, Any?>("action" to "wait") }
        val err = ScreenBatchPlan.parse(mapOf("steps" to tooMany)).second
        assertTrue(err!!.contains("最多"))
    }

    @Test
    fun `非法 action 与参数缺失报错`() {
        assertNotNull(ScreenBatchPlan.parse(mapOf("steps" to listOf(mapOf("action" to "fly")))).second)
        assertNotNull(ScreenBatchPlan.parse(mapOf("steps" to listOf(mapOf("action" to "tap")))).second)
        assertNotNull(ScreenBatchPlan.parse(mapOf("steps" to listOf(mapOf("action" to "type")))).second)
        assertNotNull(ScreenBatchPlan.parse(mapOf("steps" to listOf(mapOf("action" to "swipe")))).second)
        assertNotNull(
            ScreenBatchPlan.parse(mapOf("steps" to listOf(mapOf("action" to "key", "key" to "power")))).second,
        )
    }

    @Test
    fun `swipe次数与wait时长clamp`() {
        assertEquals(5, ScreenBatchPlan.swipeTimes(mapOf("times" to 99)))
        assertEquals(1, ScreenBatchPlan.swipeTimes(mapOf("times" to 0)))
        assertEquals(1, ScreenBatchPlan.swipeTimes(emptyMap()))
        assertEquals(5000L, ScreenBatchPlan.waitMs(mapOf("ms" to 60_000)))
        assertEquals(50L, ScreenBatchPlan.waitMs(mapOf("ms" to 1)))
        assertEquals(500L, ScreenBatchPlan.waitMs(emptyMap()))
        assertEquals(350L, ScreenBatchPlan.settleMs(emptyMap()))
        assertEquals(1500L, ScreenBatchPlan.settleMs(mapOf("settle_ms" to 9000)))
    }

    @Test
    fun `坐标与自定义滑动合法`() {
        val (steps, err) = ScreenBatchPlan.parse(
            mapOf(
                "steps" to listOf(
                    mapOf("action" to "tap", "x" to 540, "y" to 960),
                    mapOf("action" to "swipe", "from_x" to 100, "from_y" to 1000, "to_x" to 100, "to_y" to 300),
                ),
            ),
        )
        assertNull(err)
        assertEquals(2, steps.size)
    }
}
