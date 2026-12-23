package com.joking.jstudio_app.network

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean

class StreamAccumulatorTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun chunk(raw: String): ChatCompletionChunk =
        json.decodeFromString(ChatCompletionChunk.serializer(), raw)

    private fun noOpListener() = object : ChatStreamListener {}

    @Test
    fun contentAndThinkingAccumulate() {
        val acc = StreamAccumulator()
        val seen = StringBuilder()
        acc.accumulate(
            chunk("""{"choices":[{"delta":{"content":"你好","reasoning_content":"想想"}}]}"""),
            object : ChatStreamListener { override fun onContent(text: String) { seen.append(text) } },
            AtomicBoolean(),
        )
        acc.accumulate(
            chunk("""{"choices":[{"delta":{"content":"世界"},"finish_reason":"stop"}]}"""),
            noOpListener(),
            AtomicBoolean(),
        )
        assertEquals("你好世界", acc.content)
        assertEquals("想想", acc.thinking)
        assertEquals("stop", acc.finishReason)
        assertTrue(seen.toString() == "你好")
    }

    @Test
    fun toolCallsMergeAcrossChunks() {
        val acc = StreamAccumulator()
        acc.accumulate(
            chunk("""{"choices":[{"delta":{"tool_calls":[{"index":0,"id":"call_1","function":{"name":"web_search","arguments":"{q"}}]}}]}"""),
            noOpListener(),
            AtomicBoolean(),
        )
        acc.accumulate(
            chunk("""{"choices":[{"delta":{"tool_calls":[{"index":0,"id":"","function":{"name":"","arguments":"uery=v}"}}]},"finish_reason":"tool_calls"}]}"""),
            noOpListener(),
            AtomicBoolean(),
        )
        assertEquals(1, acc.toolCalls.size)
        val tc = acc.toolCalls[0]
        assertEquals("call_1", tc.id)
        assertEquals("web_search", tc.function.name)
        assertEquals("{query=v}", tc.function.arguments)
        assertEquals("tool_calls", acc.finishReason)
    }

    @Test
    fun multipleToolCallsByIndex() {
        val acc = StreamAccumulator()
        acc.accumulate(
            chunk("""{"choices":[{"delta":{"tool_calls":[{"index":0,"id":"a","function":{"name":"f1","arguments":"{}"}},{"index":1,"id":"b","function":{"name":"f2","arguments":"{x:1"}}]}}]}"""),
            noOpListener(),
            AtomicBoolean(),
        )
        acc.accumulate(
            chunk("""{"choices":[{"delta":{"tool_calls":[{"index":1,"function":{"arguments":"}"}}]}}]}"""),
            noOpListener(),
            AtomicBoolean(),
        )
        assertEquals(2, acc.toolCalls.size)
        assertEquals("{}", acc.toolCalls[0].function.arguments)
        assertEquals("{x:1}", acc.toolCalls[1].function.arguments)
    }
}
