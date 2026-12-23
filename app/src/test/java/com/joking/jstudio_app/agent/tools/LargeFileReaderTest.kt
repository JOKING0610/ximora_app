package com.joking.jstudio_app.agent.tools

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.charset.Charset

class LargeFileReaderTest {

    private fun sequentialBatch(file: File, charset: Charset, offset: Int): Pair<String, Boolean>? {
        file.inputStream().bufferedReader(charset).use { reader ->
            val start = (offset - 1).toLong() * READ_FILE_BATCH_CHARS
            var skipped = 0L
            while (skipped < start) {
                val n = reader.skip(start - skipped)
                if (n <= 0) return null
                skipped += n
            }
            val buf = CharArray(READ_FILE_BATCH_CHARS)
            var read = 0
            while (read < READ_FILE_BATCH_CHARS) {
                val n = reader.read(buf, read, READ_FILE_BATCH_CHARS - read)
                if (n < 0) break
                read += n
            }
            if (read == 0) return null
            return String(buf, 0, read) to (reader.read() >= 0)
        }
    }

    private fun assertBatchesMatchReference(content: String, charset: Charset, label: String) {
        val file = tempFile(content.toByteArray(charset), label)
        try {
            val reader = LargeFileReader.of(file)
            val totalBatches = ((reader.stats.chars + READ_FILE_BATCH_CHARS - 1) / READ_FILE_BATCH_CHARS)
                .coerceAtLeast(1).toInt()
            for (offset in 1..totalBatches) {
                val expected = sequentialBatch(file, charset, offset)
                    ?: error("基准实现读不到第 $offset 批")
                val actual = runBlocking { reader.readChars((offset - 1).toLong() * READ_FILE_BATCH_CHARS, READ_FILE_BATCH_CHARS) }
                assertEquals("第 $offset 批内容不一致", expected.first, actual.text)
                assertEquals("第 $offset 批 hasMore 不一致", expected.second, actual.hasMore)
            }
            val beyond = runBlocking { reader.readChars(totalBatches.toLong() * READ_FILE_BATCH_CHARS, READ_FILE_BATCH_CHARS) }
            assertEquals("", beyond.text)
            assertFalse(beyond.hasMore)
        } finally {
            file.delete()
        }
    }

    @Test
    fun asciiLfBatchesMatchReference() {
        val content = buildString { repeat(3000) { appendLine("line $it with some padding text") } }
        assertBatchesMatchReference(content, Charsets.UTF_8, "ascii-lf")
    }

    @Test
    fun chineseUtf8BatchesMatchReference() {
        val content = buildString { repeat(2000) { appendLine("第${it}行：这是一段中文内容，用于验证多字节编码下的批次定位") } }
        assertBatchesMatchReference(content, Charsets.UTF_8, "utf8-cn")
    }

    @Test
    fun gbkBatchesMatchReference() {
        val gbk = Charset.forName("GBK")
        val content = buildString { repeat(2000) { appendLine("第${it}行，GBK 编码的中文内容，两个字节一个字") } }
        assertBatchesMatchReference(content, gbk, "gbk")
    }

    @Test
    fun crlfBatchesMatchReference() {
        val content = buildString { repeat(2500) { append("row $it,payload\r\n") } }
        assertBatchesMatchReference(content, Charsets.UTF_8, "crlf")
    }

    @Test
    fun loneCrBatchesMatchReference() {
        val content = buildString { repeat(2500) { append("mac line $it\r") } }
        assertBatchesMatchReference(content, Charsets.UTF_8, "cr")
    }

    @Test
    fun noTrailingNewlineBatchesMatchReference() {
        val content = buildString { repeat(2000) { appendLine("l$it"); } } + "tail without newline"
        assertBatchesMatchReference(content, Charsets.UTF_8, "no-tail-nl")
    }

    @Test
    fun surrogatePairsBatchesMatchReference() {
        val content = buildString { repeat(1500) { appendLine("note $it 🧠🚀 emoji padded line") } }
        assertBatchesMatchReference(content, Charsets.UTF_8, "emoji")
    }

    @Test
    fun longSingleLineFileStillMatches() {
        val content = "x".repeat(READ_FILE_BATCH_CHARS * 3 + 7)
        val file = tempFile(content.toByteArray(), "oneline")
        try {
            val reader = LargeFileReader.of(file)
            assertEquals(1L, reader.stats.lines)
            val start = 2L * READ_FILE_BATCH_CHARS
            val actual = runBlocking { reader.readChars(start, READ_FILE_BATCH_CHARS) }
            assertEquals(content.substring(start.toInt(), start.toInt() + READ_FILE_BATCH_CHARS), actual.text)
            assertTrue(actual.hasMore)
        } finally {
            file.delete()
        }
    }

    @Test
    fun statsMatchBufferedReaderCounting() {
        val lf = buildString { repeat(1000) { appendLine("row $it") } }
        val lfFile = tempFile(lf.toByteArray(), "stats-lf")
        val crlf = buildString { repeat(1000) { append("row $it\r\n") } }
        val crlfFile = tempFile(crlf.toByteArray(), "stats-crlf")
        try {
            val s1 = LargeFileReader.of(lfFile).stats
            assertEquals(1000L, s1.lines)
            assertEquals(lf.length.toLong(), s1.chars)
            assertFalse(s1.binary)

            val s2 = LargeFileReader.of(crlfFile).stats
            assertEquals(1000L, s2.lines)
            assertEquals(crlf.length.toLong(), s2.chars)
        } finally {
            lfFile.delete()
            crlfFile.delete()
        }
    }

    @Test
    fun emptyFileStats() {
        val file = tempFile(ByteArray(0), "empty")
        try {
            val stats = LargeFileReader.of(file).stats
            assertEquals(0L, stats.chars)
            assertEquals(0L, stats.lines)
            assertFalse(stats.binary)
            assertEquals("", runBlocking { LargeFileReader.of(file).readChars(0, 100).text })
        } finally {
            file.delete()
        }
    }

    @Test
    fun binaryFileDetected() {
        val bytes = ByteArray(20_000) { (it % 40).toByte() }
        val file = tempFile(bytes, "bin")
        try {
            assertTrue(LargeFileReader.of(file).stats.binary)
        } finally {
            file.delete()
        }
    }

    @Test
    fun lineFlowMatchesReadLineAndCarriesCharPositions() {
        val content = buildString {
            repeat(500) { appendLine("line $it") }
            append("tail")
        }
        val file = tempFile(content.toByteArray(), "flow")
        try {
            val reader = LargeFileReader.of(file)
            val collected = mutableListOf<LineAt>()
            runBlocking { reader.lineFlow().collect { collected.add(it) } }
            assertEquals(content.lines(), collected.map { it.text })
            assertEquals((1L..collected.size.toLong()).toList(), collected.map { it.lineNo })
            for (line in collected) {
                val at = line.charPos.toInt()
                assertEquals("第 ${line.lineNo} 行字符位置", line.text, content.substring(at, at + line.text.length))
            }
            val last = collected.last()
            assertEquals(content.length.toLong(), last.charPos + last.text.length)
        } finally {
            file.delete()
        }
    }

    @Test
    fun textLineFlowHandlesAllTerminators() {
        val text = "a\r\nb\rc\nd"
        val collected = mutableListOf<LineAt>()
        runBlocking { lineFlowOfText(text).collect { collected.add(it) } }
        assertEquals(listOf("a", "b", "c", "d"), collected.map { it.text })
        assertEquals(listOf(0L, 3L, 5L, 7L), collected.map { it.charPos })
    }

    private fun tempFile(bytes: ByteArray, label: String): File =
        File.createTempFile("lfr-$label-", ".txt").apply {
            deleteOnExit()
            writeBytes(bytes)
        }
}
