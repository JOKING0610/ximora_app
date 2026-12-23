package com.joking.jstudio_app.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CompressionAndMemoryTest {


    @Test
    fun extractsFileNamesNumbersAndDates() {
        val lines = listOf(
            "用户：帮我看下 data.csv 和 report.md 这两个文件",
            "助手：data.csv 有 12500 行，日期 2026-09-30 之后新增 3200 条",
        )
        val entities = ContextCompressor.extractEntities(lines)
        val names = entities.map { it.first }
        assertTrue(names.contains("data.csv"))
        assertTrue(names.contains("report.md"))
        assertTrue(names.any { it.contains("12500") })
        assertTrue(names.any { it.contains("2026-09-30") })
    }

    @Test
    fun missingEntitiesIgnoresCaseOnly() {
        val entities = listOf("data.csv" to 3, "9999" to 1)
        val summary = "用户让分析 DATA.CSV，得到共 9999 行数据"
        assertTrue(ContextCompressor.missingEntities(entities, summary).isEmpty())
        val missing = ContextCompressor.missingEntities(entities, "用户让分析了一个文件")
        assertEquals(2, missing.size)
    }


    @Test
    fun parseSummaryResultHandlesJsonAndPlainText() {
        val incoming = listOf(
            memory("m1", "用户在上海"),
            memory("m2", "用户喜欢咖啡"),
        )
        val ok = MemoryExtractor.parseSummaryForTest("""{"summary":"用户在上海，喜欢咖啡","delete":[1,2]}""", incoming, 5000)!!
        assertEquals("用户在上海，喜欢咖啡", ok.content)
        assertEquals(listOf("m1", "m2"), ok.deleteIds)

        val bounded = MemoryExtractor.parseSummaryForTest("""{"summary":"x","delete":[9]}""", incoming, 5000)!!
        assertEquals(emptyList<String>(), bounded.deleteIds)

        val plain = MemoryExtractor.parseSummaryForTest("用户在上海，喜欢咖啡。", incoming, 5000)!!
        assertEquals("用户在上海，喜欢咖啡。", plain.content)
        assertEquals(emptyList<String>(), plain.deleteIds)
    }

    private fun memory(id: String, content: String) =
        com.joking.jstudio_app.data.MemoryEntity(id = id, content = content, createdAt = 0L, updatedAt = 0L)
}
