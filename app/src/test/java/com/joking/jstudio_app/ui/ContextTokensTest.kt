package com.joking.jstudio_app.ui

import com.joking.jstudio_app.data.MessageEntity
import com.joking.jstudio_app.data.SessionRepository
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContextTokensTest {

    private fun entity(
        id: String,
        role: String,
        content: String,
        attachments: String? = null,
    ) = MessageEntity(
        id = id,
        sessionId = "s",
        role = role,
        content = content,
        thinking = null,
        toolCalls = null,
        attachments = attachments,
        createdAt = 0L,
    )


    @Test
    fun `empty text is zero tokens`() {
        assertEquals(0, ContextTokens.textTokens(""))
    }

    @Test
    fun `ascii text encodes far below one token per char`() {
        val text = "a".repeat(4000)
        val tokens = ContextTokens.textTokens(text)
        assertTrue("4000 个相同 ASCII 字符应远少于 2000 token，实际 $tokens", tokens < 2000)
    }

    @Test
    fun `chinese text stays within a sane band`() {
        val text = "今天我们来讨论上下文压缩的设计方案"
        val tokens = ContextTokens.textTokens(text)
        assertTrue("中文 token 数应 >0", tokens > 0)
        assertTrue("中文 token 数应 ≤ 2 倍字符数，实际 $tokens / ${text.length}", tokens <= text.length * 2)
    }


    @Test
    fun `per message overhead is always counted`() {
        val e = entity("1", "user", "hi")
        assertTrue(
            "短消息也应计入每消息结构开销",
            ContextTokens.messageTokens(e) >= ContextTokens.PER_MESSAGE_TOKENS + 1,
        )
    }

    @Test
    fun `image attachment counts as file hint only`() {
        val atts = Json.encodeToString(
            listOf(
                StoredAttachment(
                    id = "a", kind = "image", name = "a.png", mime = "image/png",
                    dataUrl = "data:image/png;base64,xxxx", size = 1000L,
                ),
            ),
        )
        val base = ContextTokens.messageTokens(entity("1", "user", "看图"))
        val withImage = ContextTokens.messageTokens(entity("2", "user", "看图", atts))
        assertEquals(ContextTokens.FILE_HINT_TOKENS, withImage - base)
    }

    @Test
    fun `pdf pages count per page`() {
        val atts = Json.encodeToString(
            listOf(
                StoredAttachment(
                    id = "p", kind = "file", name = "p.pdf", mime = "application/pdf",
                    dataUrl = "", size = 1000L, pages = listOf("u1", "u2", "u3"),
                ),
            ),
        )
        val base = ContextTokens.messageTokens(entity("1", "user", "看 PDF"))
        val withPdf = ContextTokens.messageTokens(entity("2", "user", "看 PDF", atts))
        assertEquals(ContextTokens.FILE_HINT_TOKENS + 3 * ContextTokens.IMAGE_TOKENS, withPdf - base)
    }

    @Test
    fun `binary file hint counts as fixed equivalent`() {
        val atts = Json.encodeToString(
            listOf(
                StoredAttachment(
                    id = "b", kind = "file", name = "b.zip", mime = "application/zip",
                    dataUrl = "", size = 1000L,
                ),
            ),
        )
        val base = ContextTokens.messageTokens(entity("1", "user", "附件"))
        val withFile = ContextTokens.messageTokens(entity("2", "user", "附件", atts))
        assertEquals(ContextTokens.FILE_HINT_TOKENS, withFile - base)
    }

    @Test
    fun `broken attachment json is ignored`() {
        val e = entity("1", "user", "hello", "not-a-json")
        assertTrue(ContextTokens.messageTokens(e) >= ContextTokens.PER_MESSAGE_TOKENS + 1)
    }

    @Test
    fun `messages before the summary are not counted`() {
        val entities = listOf(
            entity("m1", "user", "this early message must be ignored"),
            entity("m2", "assistant", "this early reply must be ignored too"),
            entity("s1", SessionRepository.SUMMARY_ROLE, "【摘要】 compressed handoff summary"),
            entity("m3", "user", "hello"),
            entity("m4", "assistant", "world"),
        )
        val expected = ContextTokens.usedTokens(entities.filter { it.id != "m1" && it.id != "m2" })
        assertEquals(expected, ContextTokens.usedTokens(entities))
    }

    @Test
    fun `summary and normal roles are counted`() {
        val only = listOf(entity("s1", SessionRepository.SUMMARY_ROLE, "摘要内容"))
        val used = ContextTokens.usedTokens(only)
        assertTrue(
            "摘要消息本身也要计入",
            used >= ContextTokens.PER_MESSAGE_TOKENS + ContextTokens.textTokens("摘要内容"),
        )
    }

    @Test
    fun `counting is stable across repeated calls (cache)`() {
        val entities = listOf(
            entity("1", "user", "hello world"),
            entity("2", "assistant", "hi there"),
        )
        val first = ContextTokens.usedTokens(entities)
        repeat(3) { assertEquals(first, ContextTokens.usedTokens(entities)) }
    }


    private fun entityWithUsage(id: String, role: String, content: String, usage: RoundUsage) = MessageEntity(
        id = id,
        sessionId = "s",
        role = role,
        content = content,
        thinking = null,
        toolCalls = null,
        createdAt = 0L,
        usage = encodeRoundUsage(usage),
    )

    @Test
    fun `real usage is preferred over local estimate`() {
        val entities = listOf(
            entity("u1", "user", "hello"),
            entityWithUsage("a1", "assistant", "hi", RoundUsage(promptTokens = 3000, completionTokens = 500, contextTokens = 3500)),
        )
        val (used, estimated) = ContextTokens.realUsedTokens(entities)
        assertEquals(3500, used)
        assertTrue(!estimated)
    }

    @Test
    fun `messages after real baseline add local delta`() {
        val base = listOf(
            entity("u1", "user", "hello"),
            entityWithUsage("a1", "assistant", "hi", RoundUsage(contextTokens = 3500)),
        )
        val extra = entity("u2", "user", "new question")
        val (used, estimated) = ContextTokens.realUsedTokens(base + extra)
        assertEquals(3500 + ContextTokens.messageTokens(extra), used)
        assertTrue(!estimated)
    }

    @Test
    fun `legacy messages without usage fall back to local estimate`() {
        val entities = listOf(
            entity("u1", "user", "hello"),
            entity("a1", "assistant", "hi"),
        )
        val (used, estimated) = ContextTokens.realUsedTokens(entities)
        assertEquals(ContextTokens.usedTokens(entities), used)
        assertTrue(estimated)
    }

    @Test
    fun `usage before a newer summary is stale and falls back`() {
        val entities = listOf(
            entity("u1", "user", "old"),
            entityWithUsage("a1", "assistant", "old reply", RoundUsage(contextTokens = 5000)),
            entity("s1", SessionRepository.SUMMARY_ROLE, "压缩摘要"),
            entity("u2", "user", "hello again"),
        )
        val (used, estimated) = ContextTokens.realUsedTokens(entities)
        assertEquals(ContextTokens.usedTokens(entities), used)
        assertTrue(estimated)
    }
}
