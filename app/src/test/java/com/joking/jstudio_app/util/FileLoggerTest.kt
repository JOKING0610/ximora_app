package com.joking.jstudio_app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class FileLoggerTest {

    @Test
    fun `formatLine 产出带时间戳 tag 的行并以换行结尾`() {
        val line = FileLogger.formatLine("tagA", "hello world")
        assertTrue(line.endsWith("\n"))
        assertTrue(line.contains("[tagA]"))
        assertTrue(line.contains("hello world"))
        val regex = Regex("""^\[\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}\.\d{3}] \[tagA] hello world\n$""")
        assertTrue("实际行: $line", regex.matches(line))
    }

    @Test
    fun `log 在未 init 时静默返回且不入队`() {
        val before = FileLogger.drainAll().size
        FileLogger.log("t", "m")
        val after = FileLogger.drainAll().size
        assertEquals(0, before)
        assertEquals(0, after)
    }

    @Test
    fun `enqueue 入队立即返回不阻塞`() {
        val start = System.nanoTime()
        repeat(1000) { FileLogger.enqueue("line $it\n") }
        val elapsedMs = (System.nanoTime() - start) / 1_000_000
        val drained = FileLogger.drainAll()
        assertEquals(1000, drained.size)
        assertTrue("入队耗时异常: ${elapsedMs}ms", elapsedMs < 1000)
    }

    @Test
    fun `队列保持 FIFO 顺序`() {
        val lines = (1..50).map { FileLogger.formatLine("seq", "line-$it") }
        lines.forEach { FileLogger.enqueue(it) }
        val drained = FileLogger.drainAll()
        assertEquals(lines, drained.map { it.line })
    }

    @Test
    fun `多线程并发入队不丢任务`() {
        val threads = 8
        val perThread = 200
        val pool = Executors.newFixedThreadPool(threads)
        val done = CountDownLatch(threads)
        repeat(threads) { t ->
            pool.submit {
                repeat(perThread) { i -> FileLogger.enqueue("t$t-$i\n") }
                done.countDown()
            }
        }
        assertTrue(done.await(10, TimeUnit.SECONDS))
        pool.shutdown()
        val drained = FileLogger.drainAll()
        assertEquals(threads * perThread, drained.size)
        assertEquals(0, FileLogger.drainAll().size)
    }

    @Test
    fun `清空任务以 line 为 null 标记入队`() {
        FileLogger.enqueue("x\n")
        val cleared = FileLogger.WriteTask(null, null)
        assertTrue(cleared.line == null && cleared.latch == null)
        FileLogger.drainAll()
    }
}
