package com.joking.jstudio_app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionTitleTest {

    @Test
    fun `模型总结成功时用模型标题`() {
        assertEquals(
            "上海天气查询",
            SessionRepository.resolveTitle("上海天气查询", "帮我看看明天上海天气怎么样"),
        )
    }

    @Test
    fun `模型总结失败时回落到用户首句`() {
        assertEquals(
            "帮我看看明天上海天气怎么样",
            SessionRepository.resolveTitle(null, "帮我看看明天上海天气怎么样"),
        )
        assertEquals(
            "帮我看看明天上海天气怎么样",
            SessionRepository.resolveTitle("", "帮我看看明天上海天气怎么样"),
        )
        assertEquals(
            "帮我看看明天上海天气怎么样",
            SessionRepository.resolveTitle("   ", "帮我看看明天上海天气怎么样"),
        )
    }

    @Test
    fun `首句过长时截断到 30 字`() {
        val long = "帮我看看明天上海天气怎么样顺便安排一下周末的行程和要带的东西准备齐全些"
        val title = SessionRepository.resolveTitle(null, long)!!
        assertEquals(30, title.length)
        assertEquals(long.take(30), title)
    }

    @Test
    fun `模型标题与首句都不可用时返回 null 保留占位`() {
        assertNull(SessionRepository.resolveTitle(null, ""))
        assertNull(SessionRepository.resolveTitle("", "   "))
    }

    @Test
    fun `模型标题会被规整到 30 字以内`() {
        val long = "上海天气查询与出行建议以及周末周边游玩攻略和交通住宿安排的汇总整理版"
        assertEquals(
            long.take(30),
            SessionRepository.resolveTitle(long, "看看天气"),
        )
        assertEquals(
            "上海天气查询与出行建议",
            SessionRepository.resolveTitle("上海天气查询与出行建议", "看看天气"),
        )
        assertEquals(
            "上海 天气",
            SessionRepository.resolveTitle("上海\n  天气", "看看天气"),
        )
    }

    @Test
    fun `占位标题常量就是新会话`() {
        assertEquals("新会话", SessionRepository.NEW_SESSION_TITLE)
    }
}
