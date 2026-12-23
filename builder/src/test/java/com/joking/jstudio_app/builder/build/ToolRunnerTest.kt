package com.joking.jstudio_app.builder.build

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicReference

class ToolRunnerTest {

    private val runner = ToolRunner()

    @Test
    fun run_capturesOutputAndExitCode() = runBlocking {
        val result = runner.run(listOf(javaExecutable(), "-version"), timeoutMs = 60_000L)

        assertEquals(0, result.exitCode)
        assertFalse(result.timedOut)
        assertFalse(result.cancelled)
        assertTrue(result.stderr.contains("version", ignoreCase = true))
    }

    @Test
    fun run_timeout_destroysProcess() = runBlocking {
        val result = runner.run(sleepCommand(), timeoutMs = 500L)

        assertTrue(result.timedOut)
        assertFalse(result.cancelled)
    }

    @Test
    fun run_cancellation_returnsCancelledResult() = runBlocking {
        val captured = AtomicReference<ToolRunResult?>()
        val job = launch(Dispatchers.Default) {
            captured.set(runner.run(sleepCommand(), timeoutMs = 60_000L))
        }

        delay(400L)
        job.cancel()
        job.join()

        val result = captured.get()
        assertTrue("取消时应返回结果", result != null)
        assertTrue("取消时 cancelled 必须为 true", result!!.cancelled)
    }

    private fun javaExecutable(): String {
        val name = if (isWindows()) "java.exe" else "java"
        return System.getProperty("java.home") + File.separator + "bin" + File.separator + name
    }

    private fun sleepCommand(): List<String> =
        if (isWindows()) {
            listOf("powershell", "-Command", "Start-Sleep -Seconds 5")
        } else {
            listOf("sh", "-c", "sleep 5")
        }

    private fun isWindows(): Boolean =
        System.getProperty("os.name").lowercase().contains("win")
}
