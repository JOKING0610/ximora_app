package com.joking.jstudio_app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamFlushPacingTest {

    @Test
    fun `small stream uses the slow cadence`() {
        assertEquals(ChatViewModel.STREAM_FLUSH_SLOW_MS, streamFlushDelayMs(1))
        assertEquals(
            ChatViewModel.STREAM_FLUSH_SLOW_MS,
            streamFlushDelayMs(ChatViewModel.STREAM_FLUSH_BUSY_CHARS - 1),
        )
    }

    @Test
    fun `busy stream speeds up one step`() {
        assertEquals(
            ChatViewModel.STREAM_FLUSH_MS,
            streamFlushDelayMs(ChatViewModel.STREAM_FLUSH_BUSY_CHARS),
        )
        assertEquals(
            ChatViewModel.STREAM_FLUSH_MS,
            streamFlushDelayMs(ChatViewModel.STREAM_FLUSH_BULK_CHARS - 1),
        )
    }

    @Test
    fun `bulk output drains fastest`() {
        assertEquals(
            ChatViewModel.STREAM_FLUSH_FAST_MS,
            streamFlushDelayMs(ChatViewModel.STREAM_FLUSH_BULK_CHARS),
        )
        assertEquals(ChatViewModel.STREAM_FLUSH_FAST_MS, streamFlushDelayMs(10_000))
        assertTrue(ChatViewModel.STREAM_FLUSH_FAST_MS < ChatViewModel.STREAM_FLUSH_MS)
        assertTrue(ChatViewModel.STREAM_FLUSH_MS < ChatViewModel.STREAM_FLUSH_SLOW_MS)
    }
}
