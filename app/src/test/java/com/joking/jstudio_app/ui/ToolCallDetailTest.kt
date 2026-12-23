package com.joking.jstudio_app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolCallDetailTest {


    @Test
    fun searchHitEntries_parsesHitsPerFile() {
        val text = """
            搜索「 TODO 」 于 /
            扫描 3 个文本文件；命中 4 行
            ## src/Main.kt
            src/Main.kt:40- 上下文行
            src/Main.kt:42: val x = 1 // TODO
            src/Main.kt:43- 上下文行
            ## docs/a.md
            docs/a.md:7: TODO 清单
        """.trimIndent()
        val hits = searchHitEntries(text)
        assertEquals(2, hits.size)
        assertEquals("src/Main.kt", hits[0].path)
        assertEquals(listOf(42), hits[0].lines)
        assertEquals("docs/a.md", hits[1].path)
        assertEquals(listOf(7), hits[1].lines)
    }

    @Test
    fun searchHitEntries_dedupsAndSorts() {
        val text = """
            ## a.kt
            a.kt:12: one
            a.kt:5: two
            a.kt:12: dup
            a.kt:30- context
        """.trimIndent()
        val hits = searchHitEntries(text)
        assertEquals(listOf(5, 12), hits.single().lines)
    }

    @Test
    fun searchHitEntries_ignoresMalformedLines() {
        val text = """
            头部统计；命中 0 行
            stray.kt:9: 不在分组内
        """.trimIndent()
        assertTrue(searchHitEntries(text).isEmpty())
    }


    @Test
    fun searchFileHitEntries_parsesSingleFileBatchKeywords() {
        val text = """
            【文件搜索：Main.kt 关键词 「login」、「timeout」】
            login：2 处；timeout：1 处
            （▶=匹配行，┆=上下文行；行号后的批次=该行所在批次，用 read_file 的 offset=该批次 精读）
            ┆ 第 10 行：fun login() {
            ▶ 第 12 行（第 2 批）：val timeout = 3000
            ……
            ▶ 第 18 行（第 2 批）：login(user)
        """.trimIndent()
        val hits = searchFileHitEntries(text)
        assertEquals(1, hits.size)
        assertEquals("Main.kt", hits.single().path)
        assertEquals(listOf(12, 18), hits.single().lines)
    }

    @Test
    fun searchFileHitEntries_parsesCrossFileSections() {
        val text = """
            【跨 3 个附件搜索：TODO】

            【文件搜索：src/A.kt 关键词「TODO」】
            TODO：1 处
            ▶ 第 7 行（第 1 批）：// TODO a
            ……

            【文件搜索：docs/B.md 关键词「TODO」】
            TODO：2 处
            ▶ 第 3 行（第 1 批）：- TODO b
            ▶ 第 9 行（第 1 批）：- TODO c

            （无匹配的文件：C.txt）
        """.trimIndent()
        val hits = searchFileHitEntries(text)
        assertEquals(2, hits.size)
        assertEquals("src/A.kt", hits[0].path)
        assertEquals(listOf(7), hits[0].lines)
        assertEquals("docs/B.md", hits[1].path)
        assertEquals(listOf(3, 9), hits[1].lines)
        assertTrue(hits.none { it.path.contains("跨") || it.path.contains("C.txt") })
    }

    @Test
    fun searchFileHitEntries_emptyForUnrecognizedFormat() {
        assertTrue(searchFileHitEntries("列查询失败：列「x」不存在").isEmpty())
        assertTrue(searchFileHitEntries("【文件搜索：a.txt 关键词「q」】\n未找到匹配内容。").isEmpty())
    }


    @Test
    fun parseDiffLines_assignsOldAndNewLineNumbers() {
        val diff = listOf(
            "@@ -10,4 +10,5 @@",
            " val a = 1",
            "-val b = 2",
            "+val b = 3",
            "+val c = 4",
            " val d = 5",
        ).joinToString("\n")
        val rows = parseDiffLines(diff)
        assertEquals(6, rows.size)
        assertEquals('@', rows[0].kind)
        assertEquals("@@ -10,4 +10,5 @@", rows[0].text)
        assertEquals(null, rows[0].oldNo)
        assertEquals(DiffLineDisplay(' ', "val a = 1", 10, 10), rows[1])
        assertEquals(DiffLineDisplay('-', "val b = 2", 11, null), rows[2])
        assertEquals(DiffLineDisplay('+', "val b = 3", null, 11), rows[3])
        assertEquals(DiffLineDisplay('+', "val c = 4", null, 12), rows[4])
        assertEquals(DiffLineDisplay(' ', "val d = 5", 12, 13), rows[5])
    }

    @Test
    fun parseDiffLines_multipleHunksResetCounters() {
        val diff = """
            @@ -1,2 +1,2 @@
            -a
            +b
             c
            @@ -20,2 +20,3 @@
             x
            +y
        """.trimIndent()
        val rows = parseDiffLines(diff)
        assertEquals(DiffLineDisplay('-', "a", 1, null), rows[1])
        assertEquals(DiffLineDisplay('+', "b", null, 1), rows[2])
        assertEquals(DiffLineDisplay(' ', "c", 2, 2), rows[3])
        assertEquals('@', rows[4].kind)
        assertEquals(DiffLineDisplay(' ', "x", 20, 20), rows[5])
        assertEquals(DiffLineDisplay('+', "y", null, 21), rows[6])
    }

    @Test
    fun parseDiffLines_malformedOrEmptyDoesNotThrow() {
        assertTrue(parseDiffLines("").isEmpty())
        val rows = parseDiffLines("+added\n-removed")
        assertEquals(2, rows.size)
        assertEquals(null, rows[0].newNo)
        assertEquals(null, rows[1].oldNo)
    }
}
