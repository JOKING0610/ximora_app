package com.joking.jstudio_app.builder.build

import com.joking.jstudio_app.core.AgentLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

data class ToolRunResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
    val timedOut: Boolean,
    val cancelled: Boolean = false,
)

class ToolRunner {

    suspend fun run(
        command: List<String>,
        workingDir: File? = null,
        env: Map<String, String> = emptyMap(),
        timeoutMs: Long = 300_000L,
        onLine: ((String) -> Unit)? = null,
    ): ToolRunResult {
        val callerJob = currentCoroutineContext().job
        val stdout = StringBuilder()
        val stderr = StringBuilder()
        val lock = Any()
        var process: Process? = null
        var timedOut = false
        var cancelled = false

        return try {
            withContext(NonCancellable + Dispatchers.IO) {
                val builder = ProcessBuilder(command)
                if (workingDir != null) builder.directory(workingDir)
                if (env.isNotEmpty()) builder.environment().putAll(env)
                val proc = try {
                    builder.start()
                } catch (e: Exception) {
                    AgentLog.e(TAG, e) { "子进程启动失败: ${command.firstOrNull()}" }
                    return@withContext ToolRunResult(
                        exitCode = -1,
                        stdout = "",
                        stderr = e.message ?: e.toString(),
                        timedOut = false,
                    )
                }
                process = proc
                runCatching { proc.outputStream.close() }

                val outThread = Thread({ readStream(proc.inputStream, stdout, lock, onLine) }, "ToolRunner-stdout")
                    .apply { isDaemon = true; start() }
                val errThread = Thread({ readStream(proc.errorStream, stderr, lock, onLine) }, "ToolRunner-stderr")
                    .apply { isDaemon = true; start() }

                val deadline = if (timeoutMs > 0L) System.nanoTime() + timeoutMs * 1_000_000L else Long.MAX_VALUE
                var finished = false
                while (true) {
                    if (proc.waitFor(POLL_INTERVAL_MS, TimeUnit.MILLISECONDS)) {
                        finished = true
                        break
                    }
                    if (!callerJob.isActive) {
                        cancelled = true
                        break
                    }
                    if (timeoutMs > 0L && System.nanoTime() >= deadline) {
                        timedOut = true
                        break
                    }
                }

                if (!finished) {
                    proc.destroy()
                    if (!runCatching { proc.waitFor(DESTROY_GRACE_MS, TimeUnit.MILLISECONDS) }.getOrDefault(false)) {
                        proc.destroyForcibly()
                    }
                }

                outThread.join(THREAD_JOIN_MS)
                errThread.join(THREAD_JOIN_MS)

                val exitCode = runCatching { proc.exitValue() }.getOrDefault(-1)
                ToolRunResult(exitCode, stdout.toString(), stderr.toString(), timedOut, cancelled)
            }
        } catch (e: CancellationException) {
            process?.let { runCatching { if (it.isAlive) it.destroyForcibly() } }
            ToolRunResult(-1, stdout.toString(), stderr.toString(), timedOut, cancelled = true)
        }
    }

    private fun readStream(stream: InputStream, sink: StringBuilder, lock: Any, onLine: ((String) -> Unit)?) {
        try {
            BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).use { reader ->
                var line = reader.readLine()
                while (line != null) {
                    synchronized(lock) { sink.append(line).append('\n') }
                    onLine?.invoke(line)
                    line = reader.readLine()
                }
            }
        } catch (_: Exception) {
        }
    }

    private companion object {
        const val TAG = "ToolRunner"
        const val POLL_INTERVAL_MS = 50L
        const val DESTROY_GRACE_MS = 200L
        const val THREAD_JOIN_MS = 1_000L
    }
}
