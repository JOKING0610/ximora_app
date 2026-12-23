package com.joking.jstudio_app.agent

import org.junit.Assert.assertEquals
import org.junit.Test

class LoopGuardTest {

    private fun fp(name: String, args: String) = LoopGuard.fingerprint(name, args)

    @Test
    fun `连续三次相同调用触发一次提醒`() {
        val guard = LoopGuard()
        val one = listOf(fp("web_search", "{\"query\":\"a\"}"))
        assertEquals(LoopGuard.Outcome.NONE, guard.check(one))
        assertEquals(LoopGuard.Outcome.NONE, guard.check(one))
        assertEquals(LoopGuard.Outcome.REMIND, guard.check(one))
    }

    @Test
    fun `提醒清零后重新计数，不同调用打断连续`() {
        val guard = LoopGuard()
        val one = listOf(fp("read_file", "{\"offset\":1}"))
        val other = listOf(fp("read_file", "{\"offset\":2}"))
        assertEquals(LoopGuard.Outcome.NONE, guard.check(one))
        assertEquals(LoopGuard.Outcome.NONE, guard.check(other))
        assertEquals(LoopGuard.Outcome.NONE, guard.check(one))
        assertEquals(LoopGuard.Outcome.NONE, guard.check(other))
        assertEquals(LoopGuard.Outcome.NONE, guard.check(other))
        assertEquals(LoopGuard.Outcome.REMIND, guard.check(other))
    }

    @Test
    fun `累计两次提醒后第三次命中停用工具`() {
        val guard = LoopGuard()
        val one = listOf(fp("search_file", "{\"query\":\"x\"}"))
        var outcome = LoopGuard.Outcome.NONE
        repeat(3) { outcome = guard.check(one) }
        assertEquals(LoopGuard.Outcome.REMIND, outcome)
        repeat(3) { outcome = guard.check(one) }
        assertEquals(LoopGuard.Outcome.REMIND, outcome)
        repeat(3) { outcome = guard.check(one) }
        assertEquals(LoopGuard.Outcome.DISABLE, outcome)
        assertEquals(3, guard.remindersIssued())
    }

    @Test
    fun `一步内多个调用按组合指纹判定`() {
        val guard = LoopGuard()
        val a = listOf(fp("web_search", "q1"), fp("system_time", ""))
        val b = listOf(fp("system_time", ""), fp("web_search", "q1"))
        assertEquals(LoopGuard.Outcome.NONE, guard.check(a))
        assertEquals(LoopGuard.Outcome.NONE, guard.check(b))
        assertEquals(LoopGuard.Outcome.REMIND, guard.check(a))
    }

    @Test
    fun `参数不同不算重复`() {
        val guard = LoopGuard()
        assertEquals(LoopGuard.Outcome.NONE, guard.check(listOf(fp("web_search", "{\"query\":\"a\"}"))))
        assertEquals(LoopGuard.Outcome.NONE, guard.check(listOf(fp("web_search", "{\"query\":\"b\"}"))))
        assertEquals(LoopGuard.Outcome.NONE, guard.check(listOf(fp("web_search", "{\"query\":\"c\"}"))))
    }
}
