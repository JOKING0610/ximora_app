package com.joking.jstudio_app.agent.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AskUserOptionsTest {

    private val tool = AskUserTool()

    @Test
    fun `keeps options of the regular shape`() {
        val qs = tool.collectQuestions(
            mapOf(
                "questions" to listOf(
                    mapOf("question" to "写哪一版？", "options" to listOf("a. 简版", "b. 详细")),
                )
            )
        )
        assertEquals(1, qs.size)
        assertEquals("写哪一版？", qs[0].question)
        assertEquals(listOf("a. 简版", "b. 详细"), qs[0].options)
    }

    @Test
    fun `splits options written inside the question text`() {
        val qs = tool.collectQuestions(
            mapOf("questions" to listOf("写哪一版？a. 简版 b. 详细"))
        )
        assertEquals(1, qs.size)
        assertEquals("写哪一版？", qs[0].question)
        assertEquals(listOf("简版", "详细"), qs[0].options)
    }

    @Test
    fun `splits options sent as one string`() {
        val qs = tool.collectQuestions(
            mapOf(
                "questions" to listOf(
                    mapOf("question" to "写哪一版？", "options" to "a. 简版\nb. 详细"),
                )
            )
        )
        assertEquals(listOf("a. 简版", "b. 详细"), qs[0].options)
    }

    @Test
    fun `reads option objects by their text field`() {
        val qs = tool.collectQuestions(
            mapOf(
                "questions" to listOf(
                    mapOf(
                        "question" to "写哪一版？",
                        "options" to listOf(mapOf("text" to "a. 简版"), mapOf("label" to "b. 详细")),
                    ),
                )
            )
        )
        assertEquals(listOf("a. 简版", "b. 详细"), qs[0].options)
    }

    @Test
    fun `keeps legacy single question form`() {
        val qs = tool.collectQuestions(
            mapOf("question" to "写哪一版？", "options" to listOf("a. 简版", "b. 详细"))
        )
        assertEquals(1, qs.size)
        assertEquals(listOf("a. 简版", "b. 详细"), qs[0].options)
    }

    @Test
    fun `passes the multi flag through`() {
        val qs = tool.collectQuestions(
            mapOf(
                "questions" to listOf(
                    mapOf("question" to "包含哪些？", "options" to listOf("a", "b"), "multi" to true),
                )
            )
        )
        assertTrue(qs[0].multi)
    }

    @Test
    fun `keeps version numbers out of the option split`() {
        val qs = tool.collectQuestions(
            mapOf("questions" to listOf("用 1.0 还是 2.0 版本？"))
        )
        assertEquals(1, qs.size)
        assertTrue(qs[0].options.isEmpty())
    }
}
