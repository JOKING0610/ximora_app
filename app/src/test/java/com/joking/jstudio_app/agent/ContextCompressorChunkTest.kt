package com.joking.jstudio_app.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContextCompressorChunkTest {


    @Test
    fun planChunksKeepsWholeLinesWithinBudget() {
        val lines = (1..120).map { "用户：第 $it 条消息，讨论 data$it.csv 与预算细节" }
        val maxChars = 120
        val chunks = ContextCompressor.planChunks(lines, maxChars)

        assertTrue(chunks.isNotEmpty())
        chunks.forEach {
            assertTrue("块长度 ${it.length} 超过上限 $maxChars：$it", it.length <= maxChars)
        }
        val rebuilt = chunks.flatMap { it.split("\n") }
        assertEquals(lines, rebuilt)
    }


    @Test
    fun planChunksSplitsLongLineOnCodePoints() {
        val longLine = "用户：" + "😀".repeat(400) + "结束"
        val maxChars = 50
        val chunks = ContextCompressor.planChunks(listOf(longLine), maxChars)

        assertTrue(chunks.size > 1)
        chunks.forEach {
            assertTrue("块长度 ${it.length} 超过上限 $maxChars：$it", it.length <= maxChars)
            assertNoLoneSurrogate(it)
        }
        val rebuilt = chunks.joinToString("") { it.removePrefix("[续接消息]") }
        assertEquals(longLine, rebuilt)
    }


    @Test
    fun pinnedUserMessagesKeepsOnlyUserConstraints() {
        val transcript = listOf(
            "用户：请记住必须使用中文回答",
            "助手：必须使用中文回答",
            "用户：不要修改数据库结构",
            "用户（发送了附件：spec.md）：改为按章节输出",
            "用户：请记住必须使用中文回答",
            "用户：今天天气不错",
            "用户：do not delete build directory",
        )
        val pinned = ContextCompressor.pinnedUserMessages(transcript)

        assertEquals(4, pinned.size)
        assertTrue(pinned.contains("请记住必须使用中文回答"))
        assertTrue(pinned.contains("不要修改数据库结构"))
        assertTrue(pinned.contains("改为按章节输出"))
        assertTrue(pinned.contains("do not delete build directory"))
        assertFalse(pinned.any { it.contains("天气") })
    }

    @Test
    fun pinnedUserMessagesRespectsItemAndTotalLimits() {
        val filler = "必须保留这段很长的说明".repeat(30)
        val transcript = (1..10).map { "用户：第 $it 条 $filler" }
        val pinned = ContextCompressor.pinnedUserMessages(transcript)

        assertTrue(pinned.size in 1..5)
        pinned.forEach { assertTrue("单条过长：${it.length}", it.length <= 240) }
        assertTrue("总长超限：${pinned.sumOf { it.length }}", pinned.sumOf { it.length } <= 900)
    }


    @Test
    fun appendQualityTailStaysWithinMaxChars() {
        val transcript = listOf(
            "用户：分析 data.csv，共 12500 行，日期 2026-09-30",
            "助手：报告见 report.md，金额 3200 元",
        )
        val summary = "用户要求分析 data.csv。".repeat(200)
        val maxChars = 600

        val result = ContextCompressor.appendQualityTail(summary, transcript, maxChars)
        assertTrue("结果超限：${result.length}", result.length <= maxChars)
    }

    private fun assertNoLoneSurrogate(s: String) {
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (Character.isHighSurrogate(c)) {
                assertTrue("高位代理未配对：$s", i + 1 < s.length && Character.isLowSurrogate(s[i + 1]))
                i += 2
            } else {
                assertFalse("出现孤立低位代理：$s", Character.isLowSurrogate(c))
                i++
            }
        }
    }
}
