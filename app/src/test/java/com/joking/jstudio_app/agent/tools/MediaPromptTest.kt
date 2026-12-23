package com.joking.jstudio_app.agent.tools

import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaPromptTest {

    @Test
    fun plainPromptIsUnchanged() {
        val raw = "一只橘猫趴在窗台上，午后阳光，胶片颗粒"
        assertEquals(raw, unwrapMediaPrompt(raw))
    }

    @Test
    fun stripsLeadingPromptLabels() {
        assertEquals("一只橘猫趴在窗台", unwrapMediaPrompt("提示词：一只橘猫趴在窗台"))
        assertEquals("一只橘猫趴在窗台", unwrapMediaPrompt("Prompt: 一只橘猫趴在窗台"))
        assertEquals("一只橘猫趴在窗台", unwrapMediaPrompt("用户原始提示词： 一只橘猫趴在窗台"))
        assertEquals("把背景换成海边", unwrapMediaPrompt("编辑要求: 把背景换成海边"))
    }

    @Test
    fun stripsCodeFenceAndOuterQuotes() {
        assertEquals("一只橘猫趴在窗台", unwrapMediaPrompt("```text\n一只橘猫趴在窗台\n```"))
        assertEquals("一只橘猫趴在窗台", unwrapMediaPrompt("「一只橘猫趴在窗台」"))
        assertEquals("一只橘猫趴在窗台", unwrapMediaPrompt("\"一只橘猫趴在窗台\""))
        assertEquals("一只橘猫趴在窗台", unwrapMediaPrompt("用户提示词：“一只橘猫趴在窗台”"))
    }

    @Test
    fun keepsInnerQuotesAndPunctuationUntouched() {
        val raw = "一只举着「欢迎」牌子的橘猫，坐在窗台上！"
        assertEquals(raw, unwrapMediaPrompt(raw))
    }

    @Test
    fun keepsMultilinePromptAndUnrelatedPrefix() {
        val multiline = "一只橘猫趴在窗台\n微风拂过窗帘"
        assertEquals(multiline, unwrapMediaPrompt(multiline))
        assertEquals("提示词设计示例海报", unwrapMediaPrompt("提示词设计示例海报"))
    }

    @Test
    fun blankPromptStaysEmpty() {
        assertEquals("", unwrapMediaPrompt("   "))
    }

    @Test
    fun toolDescriptionsRequireVerbatimUserPrompt() {
        val image = GenerateImageTool()
        assertTrue(image.description.contains("原样使用用户的提示词"))
        assertTrue(image.description.contains("不要解释"))
        assertTrue(image.description.contains("不要添加用户未提及的元素与修饰词"))
        val imagePromptDesc = image.parameters["properties"]!!.jsonObject["prompt"]!!
            .jsonObject["description"]!!.jsonPrimitive.content
        assertTrue(imagePromptDesc.contains("用户原始提示词"))
        assertTrue(imagePromptDesc.contains("不要解释"))

        val edit = EditImageTool()
        assertTrue(edit.description.contains("原样使用用户的编辑提示词"))
        assertTrue(edit.description.contains("不要解释"))

        val video = GenerateVideoTool()
        assertTrue(video.description.contains("原样使用用户的视频提示词"))
        assertTrue(video.description.contains("不要解释"))
        assertTrue(video.description.contains("不要添加用户未提及的元素与风格修饰"))

        val speech = GenerateSpeechTool()
        assertTrue(speech.description.contains("必须原样使用用户要朗读的文字"))
        assertTrue(speech.description.contains("不解释"))
        assertFalse(speech.description.contains("可以适当润色"))
    }

    @Test
    fun toolDescriptionsOnlyOptimizePromptWhenUserAsks() {
        val image = GenerateImageTool()
        assertTrue(image.description.contains("默认直接使用用户的提示词"))
        assertTrue(image.description.contains("仅在用户明确要求优化/润色/扩写提示词时"))
        val imagePromptDesc = image.parameters["properties"]!!.jsonObject["prompt"]!!
            .jsonObject["description"]!!.jsonPrimitive.content
        assertTrue(imagePromptDesc.contains("仅当用户明确要求优化/润色提示词时"))

        val edit = EditImageTool()
        assertTrue(edit.description.contains("仅在用户明确要求优化/润色编辑提示词时"))

        val video = GenerateVideoTool()
        assertTrue(video.description.contains("默认直接使用用户的视频提示词"))
        assertTrue(video.description.contains("仅在用户明确要求优化/润色/扩写提示词时"))

        val speech = GenerateSpeechTool()
        assertTrue(speech.description.contains("默认直接使用用户要朗读的文字"))
        assertTrue(speech.description.contains("仅在用户明确要求润色/改写要朗读的文字"))
        val speechTextDesc = speech.parameters["properties"]!!.jsonObject["text"]!!
            .jsonObject["description"]!!.jsonPrimitive.content
        assertTrue(speechTextDesc.contains("仅当用户明确要求润色/改写文本时"))
    }
}
