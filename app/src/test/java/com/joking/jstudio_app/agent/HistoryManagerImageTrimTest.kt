package com.joking.jstudio_app.agent

import com.joking.jstudio_app.network.buildToolResultContent
import com.joking.jstudio_app.network.textContent
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryManagerImageTrimTest {

    private val manager = DefaultHistoryManager()

    private fun toolMessage(text: String, images: List<String>) = com.joking.jstudio_app.network.ChatMessage(
        role = "tool",
        content = buildToolResultContent(text, images),
        tool_call_id = "call-1",
        name = "screenshot",
    )

    @Test
    fun `无图结果为纯文本`() {
        val content = buildToolResultContent("【截图完成】已保存。", emptyList())
        assertEquals("【截图完成】已保存。", (content as JsonPrimitive).content)
    }

    @Test
    fun `带图结果为文本段加图片段数组`() {
        val content = buildToolResultContent("【截图完成】", listOf("data:image/jpeg;base64,AAA"))
        val arr = content as JsonArray
        assertEquals(2, arr.size)
        assertEquals("【截图完成】", ((arr[0] as JsonObject)["text"] as JsonPrimitive).content)
        val imagePart = (arr[1] as JsonObject)["image_url"] as JsonObject
        assertEquals("data:image/jpeg;base64,AAA", (imagePart["url"] as JsonPrimitive).content)
        assertEquals("high", (imagePart["detail"] as JsonPrimitive).content)
    }

    @Test
    fun `预算内带图消息不动`() {
        val history = arrayListOf(toolMessage("短结果", listOf("data:image/jpeg;base64,AAA")))
        manager.trimToolHistory(history, contextLength = 100_000)
        assertTrue(history[0].content is JsonArray)
    }

    @Test
    fun `超预算时带图消息整条收缩为文本stub且图片丢弃`() {
        val big = "长".repeat(1000)
        val history = arrayListOf(
            toolMessage(big, listOf("data:image/jpeg;base64,AAA", "data:image/jpeg;base64,BBB")),
        )
        manager.trimToolHistory(history, contextLength = 10_000)
        val stubbed = history[0].content as JsonPrimitive
        assertTrue(stubbed.content.contains("中间内容省略"))
        assertTrue(stubbed.content.length < big.length)
    }

    @Test
    fun `图片按固定当量计入预算促使收缩`() {
        val history = arrayListOf(
            toolMessage("短", List(3) { "data:image/jpeg;base64,$it" }),
        )
        manager.trimToolHistory(history, contextLength = 10_000)
        assertTrue(history[0].content is JsonPrimitive)
    }

    @Test
    fun `纯文本消息计量不受影响`() {
        val bigText = "字".repeat(5000)
        val history = arrayListOf(
            com.joking.jstudio_app.network.ChatMessage(role = "tool", content = textContent(bigText), tool_call_id = "t"),
        )
        manager.trimToolHistory(history, contextLength = 10_000)
        val stubbed = history[0].content as JsonPrimitive
        assertTrue(stubbed.content.length < bigText.length)
    }
}
