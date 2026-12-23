package com.joking.jstudio_app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatMessageMergeTest {

    private fun item(
        id: String,
        content: String = "",
        role: String = "assistant",
        streaming: Boolean = false,
    ) = ChatItem(id = id, role = role, content = content, isStreaming = streaming)

    @Test
    fun `live streaming item replaces persisted placeholder with the same id`() {
        val id = "486aa6c3-7152-457a-bf9a-5544bf461152"
        val persisted = listOf(item(id, content = "partial"))
        val live = item(id, content = "final", streaming = true)

        val merged = mergeChatMessageItems(persisted, live, persistingId = null)

        assertEquals(1, merged.size)
        assertEquals("final", merged.single().content)
        assertTrue(merged.single().isStreaming)
        assertEquals(merged.map { it.id }.distinct().size, merged.size)
    }

    @Test
    fun `persisting placeholder is hidden until streaming ends`() {
        val persisted = listOf(
            item("user", "hello", role = "user"),
            item("placeholder", "saved"),
        )

        val merged = mergeChatMessageItems(persisted, streaming = null, persistingId = "placeholder")

        assertEquals(listOf("user"), merged.map { it.id })
    }

    @Test
    fun `blank live item is kept so the immediate responding bubble can render`() {
        val live = item("live", content = "", streaming = true)

        val merged = mergeChatMessageItems(emptyList(), live, persistingId = "live")

        assertEquals(1, merged.size)
        assertTrue(merged.single().isStreaming)
        assertEquals("live", merged.single().id)
    }

    @Test
    fun `duplicate persisted ids are collapsed and blank assistants removed`() {
        val persisted = listOf(
            item("user", "hello", role = "user"),
            item("assistant", ""),
            item("assistant", ""),
        )

        val merged = mergeChatMessageItems(persisted, streaming = null, persistingId = null)

        assertEquals(listOf("user"), merged.map { it.id })
    }
}
