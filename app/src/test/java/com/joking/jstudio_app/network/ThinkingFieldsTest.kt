package com.joking.jstudio_app.network

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ThinkingFieldsTest {

    @Test
    fun extractsStringObjectAndArrayForms() {
        assertEquals("abc", extractThinkingText(JsonPrimitive("abc")))
        assertEquals(
            "abc",
            extractThinkingText(buildJsonObject { put("content", "abc") }),
        )
        assertEquals(
            "abc",
            extractThinkingText(
                buildJsonObject {
                    put("type", "thinking")
                    put("thinking", "abc")
                },
            ),
        )
        assertEquals(
            "sum",
            extractThinkingText(
                buildJsonArray {
                    add(buildJsonObject { put("type", "reasoning.summary"); put("summary", "sum") })
                },
            ),
        )
        assertEquals(
            "nested",
            extractThinkingText(buildJsonObject { put("delta", buildJsonObject { put("text", "nested") }) }),
        )
        assertNull(extractThinkingText(buildJsonObject { put("type", "reasoning.encrypted"); put("data", "xxx") }))
        assertNull(extractThinkingText(null))
    }

    @Test
    fun resolvesRequestStyleAutomatically() {
        assertEquals(
            ThinkingParamStyle.ENABLE_THINKING,
            ThinkingParamStyle.resolve("auto", "qwen3-max", "https://api.example.com/v1"),
        )
        assertEquals(
            ThinkingParamStyle.ENABLE_THINKING,
            ThinkingParamStyle.resolve("", "unknown", "https://dashscope.aliyuncs.com/compatible-mode/v1"),
        )
        assertEquals(
            ThinkingParamStyle.THINKING_SWITCH,
            ThinkingParamStyle.resolve("auto", "glm-4.5", "https://api.example.com/v1"),
        )
        assertEquals(
            ThinkingParamStyle.REASONING_OBJECT,
            ThinkingParamStyle.resolve("auto", "deepseek-chat", "https://openrouter.ai/api/v1"),
        )
        assertEquals(
            ThinkingParamStyle.EFFORT_ONLY,
            ThinkingParamStyle.resolve("auto", "gpt-4o", "https://api.openai.com/v1"),
        )
        assertEquals(
            ThinkingParamStyle.EFFORT_ONLY,
            ThinkingParamStyle.resolve("effort", "qwen3-max", "https://api.example.com/v1"),
        )
        assertEquals(
            ThinkingParamStyle.ENABLE_THINKING,
            ThinkingParamStyle.resolve("enable_thinking", "anything", "https://api.example.com/v1"),
        )
    }
}
