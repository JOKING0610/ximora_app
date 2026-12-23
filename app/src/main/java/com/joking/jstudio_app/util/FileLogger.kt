package com.joking.jstudio_app.util

import android.content.Context
import android.os.Environment
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

object FileLogger {

    private const val DIR = "ximora/log"
    private const val LOG_PREFIX = "ximora_"
    private const val LOG_SUFFIX = ".log"
    private const val LEGACY_FILE_NAME = "app_log.txt"
    private const val RETENTION_DAYS = 3
    private const val DAY_MILLIS = 24L * 60 * 60 * 1000

    private val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault())
    private val hourFmt = SimpleDateFormat("yyyy_MM_dd_HH", Locale.US)

    internal class WriteTask(
        val line: String?,
        val latch: CountDownLatch? = null,
        val cleanup: Boolean = false,
    )

    @Volatile
    private var appContext: Context? = null

    private val ioLock = Any()

    private var writerHourKey: String? = null

    private val queue = LinkedBlockingQueue<WriteTask>()

    @Volatile
    private var writerStarted = false

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun heapMb(ctx: Context): Long {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        val dirtyKb = runCatching {
            am?.getProcessMemoryInfo(intArrayOf(android.os.Process.myPid()))
                ?.firstOrNull()?.dalvikPrivateDirty
        }.getOrNull()
        return if (dirtyKb != null) dirtyKb.toLong() / 1024 else {
            val r = Runtime.getRuntime()
            (r.maxMemory() - r.freeMemory()) / 0x100000
        }
    }

    fun heapMb(): Long = appContext?.let { heapMb(it) } ?: run {
        val r = Runtime.getRuntime()
        (r.maxMemory() - r.freeMemory()) / 0x100000
    }

    private fun hourKey(): String = synchronized(hourFmt) { hourFmt.format(Date()) }

    private fun fileNameFor(key: String): String = "$LOG_PREFIX$key$LOG_SUFFIX"

    fun cleanupExpired() {
        val ctx = appContext ?: return
        ensureWriter(ctx)
        queue.offer(WriteTask(null, null, cleanup = true))
    }

    fun clear() {
        val ctx = appContext ?: return
        ensureWriter(ctx)
        queue.offer(WriteTask(null, null))
    }

    fun log(tag: String, message: String) {
        val ctx = appContext ?: return
        val safe = LogRedactor.redact(message)
        val line = formatLine(tag, safe)
        Log.d("JStudio", "[$tag] $safe")
        ensureWriter(ctx)
        queue.offer(WriteTask(line, null))
    }

    fun logError(tag: String, message: String, e: Throwable? = null) {
        val ctx = appContext ?: return
        val sb = StringBuilder(message)
        e?.let { sb.append('\n').append(Log.getStackTraceString(it)) }
        val safe = LogRedactor.redact(sb.toString())
        val line = formatLine(tag, safe)
        Log.e("JStudio", "[$tag] $safe", e)
        ensureWriter(ctx)
        queue.offer(WriteTask(line, null))
    }

    fun logCritical(tag: String, message: String, e: Throwable? = null) {
        val ctx = appContext ?: return
        val text = if (e != null) message + "\n" + Log.getStackTraceString(e) else message
        val safe = LogRedactor.redact(text)
        Log.e("JStudio", "[$tag] $safe", e)
        val line = formatLine(tag, safe)
        try {
            synchronized(ioLock) { doAppend(line) }
        } catch (ex: Exception) {
            Log.e("FileLogger", "关键日志落盘失败", ex)
        }
    }

    fun readLog(): String {
        if (appContext == null) return ""
        flush()
        return try {
            readDirect(fileNameFor(hourKey()))
        } catch (e: Exception) {
            Log.e("FileLogger", "读取日志失败", e)
            ""
        }
    }

    fun logFilePath(): String = "${logDir().absolutePath}/${fileNameFor(hourKey())}"


    internal fun formatLine(tag: String, message: String): String {
        val ts = synchronized(fmt) { fmt.format(Date()) }
        return "[$ts] [$tag] $message\n"
    }

    internal fun enqueue(line: String) {
        queue.offer(WriteTask(line, null))
    }

    internal fun drainAll(): List<WriteTask> =
        ArrayList<WriteTask>().also { queue.drainTo(it) }


    private fun ensureWriter(ctx: Context) {
        if (writerStarted) return
        synchronized(this) {
            if (writerStarted) return
            writerStarted = true
            Thread { writerLoop() }.apply {
                name = "FileLogger-Writer"
                isDaemon = true
                start()
            }
        }
    }

    private fun writerLoop() {
        while (true) {
            val task = queue.take()
            try {
                when {
                    task.cleanup -> doCleanup()
                    task.line != null -> doAppend(task.line)
                    task.latch == null -> doClear()
                }
            } catch (e: Exception) {
                Log.e("FileLogger", "日志写入失败", e)
            } finally {
                task.latch?.countDown()
            }
        }
    }

    private fun flush() {
        if (!writerStarted || queue.isEmpty()) return
        val latch = CountDownLatch(1)
        queue.offer(WriteTask(null, latch))
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) {
                Log.w("FileLogger", "等待日志写入队列排空超时")
            }
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }


    private fun doAppend(line: String) {
        synchronized(ioLock) {
            val key = hourKey()
            if (key != writerHourKey) writerHourKey = key
            appendDirect(fileNameFor(key), line)
        }
    }

    private fun doClear() {
        synchronized(ioLock) {
            val name = fileNameFor(writerHourKey ?: hourKey())
            try {
                File(logDir(), name).delete()
            } catch (e: Exception) {
                Log.e("FileLogger", "清空日志失败", e)
            }
        }
    }

    private fun doCleanup() {
        synchronized(ioLock) {
            val cutoff = System.currentTimeMillis() - RETENTION_DAYS * DAY_MILLIS
            try {
                val dir = logDir()
                dir.listFiles()?.forEach { f ->
                    val name = f.name
                    val isOld = if (name.startsWith(LOG_PREFIX) && name.endsWith(LOG_SUFFIX)) {
                        parseHourMillis(name)?.let { it < cutoff } ?: false
                    } else {
                        name == LEGACY_FILE_NAME
                    }
                    if (isOld) f.delete()
                }
            } catch (e: Exception) {
                Log.e("FileLogger", "清理过期日志失败", e)
            }
        }
    }

    private fun parseHourMillis(name: String): Long? {
        val core = name.removePrefix(LOG_PREFIX).removeSuffix(LOG_SUFFIX)
        return try {
            synchronized(hourFmt) { hourFmt.parse(core)?.time }
        } catch (e: Exception) {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun logDir(): File = File(Environment.getExternalStorageDirectory(), DIR)

    private fun appendDirect(name: String, line: String) {
        val dir = logDir()
        if (!dir.exists()) dir.mkdirs()
        File(dir, name).appendText(line, Charsets.UTF_8)
    }

    private fun readDirect(name: String): String {
        val file = File(logDir(), name)
        return if (file.exists()) file.readText(Charsets.UTF_8) else ""
    }
}
