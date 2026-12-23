package com.joking.jstudio_app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MemorySummaryFactTest {

    @Test
    fun `从汇总正文抽出事实键并剥掉列表符号与序号`() {
        val summary = """
            [汇总]
            基本信息
            - 用户在上海
            * 用户喜欢咖啡
            1. 用户是高中物理老师
            2) 用户养了一只猫

            （以上是你之前记住的关于用户的信息）
        """.trimIndent()
        val keys = MemoryRepository.summaryFactKeys(summary)
        assertTrue("带 - 的条目应被抽出", "用户在上海" in keys)
        assertTrue("带 * 的条目应被抽出", "用户喜欢咖啡" in keys)
        assertTrue("带 1. 序号的条目应被抽出", "用户是高中物理老师" in keys)
        assertTrue("带 2) 序号的条目应被抽出", "用户养了一只猫" in keys)
    }

    @Test
    fun `汇总里已写明的事实能被识别为重复`() {
        val summary = "- 用户在上海\n- 用户喜欢咖啡"
        val covered = MemoryRepository.summaryFactKeys(summary)
        assertTrue("用户在上海" in covered)
        assertTrue(MemoryRepository.normalize("用户在上海。") in covered)
        assertTrue(MemoryRepository.normalize("用户喜欢咖啡！") in covered)
    }

    @Test
    fun `措辞不同的事实不会被误判为重复`() {
        val covered = MemoryRepository.summaryFactKeys("- 用户住在上海")
        assertFalse(
            "「已搬到上海」与「住在上海」是两条不同的事实",
            MemoryRepository.normalize("用户已搬到上海") in covered,
        )
    }

    @Test
    fun `空汇总不产生任何事实键`() {
        assertTrue(MemoryRepository.summaryFactKeys("").isEmpty())
        assertTrue(MemoryRepository.summaryFactKeys("   \n  \n").isEmpty())
    }

    @Test
    fun `剥列表符号不会吃掉正文`() {
        assertEquals("用户在上海", MemoryRepository.stripFactLine("- 用户在上海"))
        assertEquals("用户在上海", MemoryRepository.stripFactLine("  *  用户在上海  "))
        assertEquals("用户在上海", MemoryRepository.stripFactLine("12. 用户在上海"))
        assertEquals("用户在上海", MemoryRepository.stripFactLine("3) 用户在上海"))
        assertEquals("用户-在上海", MemoryRepository.stripFactLine("用户-在上海"))
    }
}
