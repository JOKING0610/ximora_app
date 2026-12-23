package com.joking.jstudio_app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class MarkdownTableParseTest {

    private fun parseBounded(text: String): List<MarkdownBlock>? {
        var result: List<MarkdownBlock>? = null
        val worker = Thread { result = parseMarkdown(text) }
        worker.isDaemon = true
        worker.start()
        worker.join(3000L)
        return result
    }

    @Test
    fun `unterminated table line does not stall the parser`() {
        val text = "先看这段\n| 名称 | 取值\n| 超时 | 30 秒 |"
        val blocks = parseBounded(text)
        assertNotNull("解析未在 3 秒内返回：表格分支卡死", blocks)
        val table = blocks!!.filterIsInstance<MarkdownBlock.Table>().single()
        assertEquals(listOf("名称", "取值"), table.headers)
        assertEquals(listOf(listOf("超时", "30 秒")), table.rows)
    }

    @Test
    fun `separator row is dropped and data rows kept`() {
        val text = "| A | B |\n| --- | --- |\n| 1 | 2 |\n| 3 | 4 |"
        val table = parseMarkdown(text).filterIsInstance<MarkdownBlock.Table>().single()
        assertEquals(listOf("A", "B"), table.headers)
        assertEquals(listOf(listOf("1", "2"), listOf("3", "4")), table.rows)
    }

    @Test
    fun `table without separator row keeps every data row`() {
        val text = "| A | B |\n| 1 | 2 |\n| 3 | 4 |"
        val table = parseMarkdown(text).filterIsInstance<MarkdownBlock.Table>().single()
        assertEquals(listOf(listOf("1", "2"), listOf("3", "4")), table.rows)
    }

    @Test
    fun `prose line with a pipe is still a paragraph`() {
        val blocks = parseMarkdown("解释 a | b 的差别")
        assertEquals(1, blocks.size)
        assertEquals(0, blocks.count { it is MarkdownBlock.Table })
    }

    @Test
    fun `bare pipe character is a paragraph`() {
        val blocks = parseBounded("|")
        assertNotNull("单个竖线字符卡死解析", blocks)
        assertEquals(1, blocks!!.size)
    }

    @Test
    fun `every streaming prefix of a table parses`() {
        val full = "结论如下：\n\n| 名称 | 取值 |\n| --- | --- |\n| 超时 | 30 秒 |\n| 重试 | 3 次 |\n\n以上。"
        for (end in full.indices) {
            val stalledAt = end + 1
            assertNotNull("第 $stalledAt 个字符处解析未返回：流式中间态卡死", parseBounded(full.substring(0, stalledAt)))
        }
    }
}
