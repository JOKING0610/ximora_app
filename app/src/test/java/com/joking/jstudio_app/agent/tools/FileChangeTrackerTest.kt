package com.joking.jstudio_app.agent.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileChangeTrackerTest {

    @Test
    fun handles_onlyFileMutationTools() {
        assertTrue(FileChangeTracker.handles("write_file"))
        assertTrue(FileChangeTracker.handles("edit_file"))
        assertTrue(FileChangeTracker.handles("delete_file"))
        assertFalse(FileChangeTracker.handles("read_file"))
        assertFalse(FileChangeTracker.handles("web_search"))
    }

    @Test
    fun create_marksAllLinesAdded() {
        val change = FileChangeTracker.diffFor("src/App.kt", "create", null, "line1\nline2")!!
        assertEquals("create", change.op)
        assertEquals(2, change.addedLines)
        assertEquals(0, change.deletedLines)
        assertFalse(change.truncated)
        val body = change.diff.lines().filter { !it.startsWith("@@") }
        assertEquals(listOf("+line1", "+line2"), body)
    }

    @Test
    fun edit_marksRemovedAndAddedWithContext() {
        val change = FileChangeTracker.diffFor("notes.md", "edit", "a\nb\nc", "a\nB\nc")!!
        assertEquals(1, change.addedLines)
        assertEquals(1, change.deletedLines)
        assertTrue(change.diff.lines().any { it == "-b" })
        assertTrue(change.diff.lines().any { it == "+B" })
        assertTrue(change.diff.lines().any { it == " a" })
        assertTrue(change.diff.lines().any { it == " c" })
    }

    @Test
    fun append_marksOnlyNewTailLines() {
        val change = FileChangeTracker.diffFor("log.txt", "append", "a\nb", "a\nb\nc\nd")!!
        assertEquals(2, change.addedLines)
        assertEquals(0, change.deletedLines)
    }

    @Test
    fun delete_marksAllLinesRemoved() {
        val change = FileChangeTracker.diffFor("old.txt", "delete", "x\ny", null)!!
        assertEquals("delete", change.op)
        assertEquals(0, change.addedLines)
        assertEquals(2, change.deletedLines)
        assertEquals(listOf("-x", "-y"), change.diff.lines().filter { !it.startsWith("@@") })
    }

    @Test
    fun unchangedContent_returnsNull() {
        assertNull(FileChangeTracker.diffFor("a.txt", "overwrite", "same", "same"))
    }

    @Test
    fun hugeChange_keepsFullDiff() {
        val before = (1..400).joinToString("\n") { "old-$it" }
        val after = (1..400).joinToString("\n") { "new-$it" }
        val change = FileChangeTracker.diffFor("big.txt", "overwrite", before, after)!!
        assertEquals(400, change.addedLines)
        assertEquals(400, change.deletedLines)
        assertFalse(change.truncated)
        assertTrue(change.diff.lines().size >= 800)
    }

    @Test
    fun hugeChange_keepsCompleteDiffBeyondOldLimit() {
        val before = (1..2_500).joinToString("\n") { "old-$it" }
        val after = (1..2_500).joinToString("\n") { "new-$it" }
        val change = FileChangeTracker.diffFor("big.txt", "overwrite", before, after)!!
        assertEquals(2_500, change.addedLines)
        assertEquals(2_500, change.deletedLines)
        assertFalse(change.truncated)
        assertEquals(5_001, change.diff.lines().size)
    }

    @Test
    fun oversizedFile_isSkipped() {
        val before = (1..21_000).joinToString("\n") { "line-$it" }
        val after = before + "\nextra"
        assertNull(FileChangeTracker.diffFor("huge.txt", "append", before, after))
    }

    @Test
    fun writeFileWithoutPath_usesWorkspaceWalk() {
        assertTrue(FileChangeTracker.needsWorkspaceWalk("write_file", mapOf("content" to "hello")))
        assertTrue(FileChangeTracker.needsWorkspaceWalk("write_file", mapOf("filename" to "  ", "content" to "hi")))
        assertFalse(FileChangeTracker.needsWorkspaceWalk("write_file", mapOf("path" to "a.txt", "content" to "hi")))
        assertFalse(FileChangeTracker.needsWorkspaceWalk("edit_file", mapOf("content" to "hi")))
    }
}
