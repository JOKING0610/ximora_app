package com.joking.jstudio_app.agent.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ToolUserViewTest {

    @Test
    fun stripsModelHintTailWhenToolReferenced() {
        val out = "已输入 5 个字符。用 screen_read 确认结果；要提交可再调用 screen_type submit=true 或 screen_tap 点提交按钮。"
        assertEquals("已输入 5 个字符", ToolUserView.summarize("screen_type", emptyMap(), out, true))
    }

    @Test
    fun stripsLaunchHintAfterPeriod() {
        val out = "已启动 相机（com.camera）。界面加载后直接 screen_read 查看（未就绪再用 screen_wait until_package 等待）。"
        assertEquals("已启动 相机（com.camera）", ToolUserView.summarize("app_launch", emptyMap(), out, true))
    }

    @Test
    fun keepsPlainResultWithoutToolRef() {
        assertEquals("已振动 500ms。", ToolUserView.summarize("device_control", emptyMap(), "已振动 500ms。", true))
    }

    @Test
    fun keepsFirstClauseOfPlainOutput() {
        val out = "找到 3 个联系人：张三、李四、王五"
        assertEquals("找到 3 个联系人：张三、李四、王五", ToolUserView.summarize("contacts", emptyMap(), out, true))
    }

    @Test
    fun speechRecognizeStripsLabelPrefix() {
        assertEquals("今天天气不错", ToolUserView.summarize("speech_recognize", emptyMap(), "语音识别结果：今天天气不错", true))
    }

    @Test
    fun speechRecognizeFallsBackToFirstLineWhenNoLabel() {
        assertEquals("语音识别完成", ToolUserView.summarize("speech_recognize", emptyMap(), "语音识别完成", true))
    }

    @Test
    fun delegateResultCountsDHeaders() {
        val out = "【D1 子任务A】已完成\n内容略\n【D2 子任务B】已完成"
        assertEquals("已收取 2 个委派任务的结果", ToolUserView.summarize("delegate_result", emptyMap(), out, true))
    }

    @Test
    fun blankOutputYieldsNull() {
        assertNull(ToolUserView.summarize("screen_read", emptyMap(), "  \n ", true))
    }

    @Test
    fun errorSummaryPrefersStructuredMessage() {
        assertEquals("权限不足", ToolUserView.summarize("sms", emptyMap(), """{"ok":false,"message":"权限不足"}""", false))
    }

    @Test
    fun longOutputIsKeptComplete() {
        val out = "x".repeat(300)
        assertEquals(300, ToolUserView.summarize("archive", emptyMap(), out, true)?.length)
    }

    @Test
    fun searchFileBatchSummaryCountsFilesAndHitLines() {
        val out = """
            【跨 2 个附件搜索：TODO】

            【文件搜索：A.kt 关键词「TODO」】
            TODO：1 处
            ▶ 第 7 行（第 1 批）：// TODO a

            【文件搜索：B.md 关键词「TODO」】
            TODO：2 处
            ▶ 第 3 行（第 1 批）：- TODO b
            ▶ 第 9 行（第 1 批）：- TODO c
        """.trimIndent()
        assertEquals(
            "已搜索「TODO」：2 个文件命中 3 行",
            ToolUserView.summarize("search_file", mapOf("query" to "TODO"), out, true),
        )
    }

    @Test
    fun searchFileSummaryWithoutHits() {
        val out = "【文件搜索：a.txt 关键词「q」】\n未找到匹配内容。"
        assertEquals(
            "已搜索「q」，无命中",
            ToolUserView.summarize("search_file", mapOf("query" to "q"), out, true),
        )
    }
}
