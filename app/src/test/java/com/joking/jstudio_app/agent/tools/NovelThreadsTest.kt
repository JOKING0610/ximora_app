package com.joking.jstudio_app.agent.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelThreadsTest {

    @Test
    fun defaultsAndRange() {
        assertEquals(128, NovelThreads.DEFAULT)
        assertEquals(1, NovelThreads.MIN)
        assertEquals(1024, NovelThreads.MAX)
    }

    @Test
    fun explicitThreadsClampedToRange() {
        assertEquals(1, 0.coerceIn(NovelThreads.MIN, NovelThreads.MAX))
        assertEquals(1024, 9999.coerceIn(NovelThreads.MIN, NovelThreads.MAX))
        assertEquals(128, 128.coerceIn(NovelThreads.MIN, NovelThreads.MAX))
        assertEquals(500, 500.coerceIn(NovelThreads.MIN, NovelThreads.MAX))
    }

    @Test
    fun defaultIsWithinRange() {
        assertTrue(NovelThreads.DEFAULT in NovelThreads.MIN..NovelThreads.MAX)
    }
}
