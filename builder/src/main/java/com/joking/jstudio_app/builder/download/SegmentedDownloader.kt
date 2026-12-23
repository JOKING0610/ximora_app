package com.joking.jstudio_app.builder.download

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import okhttp3.OkHttpClient
import okhttp3.Request

object SegmentedDownloader {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    const val DEFAULT_THREADS = 4
    private const val MAX_THREADS = 8
    private const val MIN_SEGMENT_BYTES = 1L * 1024 * 1024
    private const val SEGMENT_RETRIES = 2

    fun download(url: String, dest: File, threads: Int = DEFAULT_THREADS, onProgress: (Int) -> Unit) {
        dest.parentFile?.mkdirs()
        val probe = probe(url)
        val n = threads.coerceIn(1, MAX_THREADS)
        if (probe.total > MIN_SEGMENT_BYTES && probe.acceptRanges && n > 1) {
            try {
                downloadSegmented(url, dest, probe.total, n, onProgress)
                return
            } catch (e: IOException) {
                dest.delete()
            }
        }
        downloadSingle(url, dest, probe.total, onProgress)
    }

    private data class Probe(val total: Long, val acceptRanges: Boolean)

    private fun probe(url: String): Probe {
        val request = Request.Builder().url(url).header("Range", "bytes=0-0").build()
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful && resp.code != 206) throw IOException("HTTP ${resp.code}")
            if (resp.code == 206) {
                val range = resp.header("Content-Range").orEmpty()
                val total = range.substringAfterLast('/', "").toLongOrNull() ?: -1L
                if (total > 0) return Probe(total, true)
            }
            val len = resp.body?.contentLength() ?: -1L
            return Probe(len, false)
        }
    }

    private fun downloadSegmented(url: String, dest: File, total: Long, n: Int, onProgress: (Int) -> Unit) {
        RandomAccessFile(dest, "rw").use { it.setLength(total) }
        val segSize = (total + n - 1) / n
        val downloaded = AtomicLong(0)
        val lastPercent = java.util.concurrent.atomic.AtomicInteger(-1)
        val pool = Executors.newFixedThreadPool(n)
        try {
            val tasks = (0 until n).map { i ->
                val start = i * segSize
                val end = minOf(start + segSize, total) - 1
                java.util.concurrent.Callable {
                    if (start > end) return@Callable
                    var attempt = 0
                    while (true) {
                        try {
                            fetchRange(url, dest, start, end, downloaded, total, lastPercent, onProgress)
                            return@Callable
                        } catch (e: IOException) {
                            if (attempt++ >= SEGMENT_RETRIES) throw e
                        }
                    }
                }
            }
            val futures = pool.invokeAll(tasks)
            for (f in futures) {
                try {
                    f.get()
                } catch (e: Exception) {
                    throw IOException("分片下载失败：${e.cause?.message ?: e.message}", e)
                }
            }
        } finally {
            pool.shutdownNow()
        }
        if (dest.length() != total) {
            throw IOException("下载不完整：${dest.length()}/$total 字节，请重试或换网络后再试")
        }
        onProgress(100)
    }

    private fun fetchRange(
        url: String, dest: File, start: Long, end: Long,
        downloaded: AtomicLong, total: Long,
        lastPercent: java.util.concurrent.atomic.AtomicInteger, onProgress: (Int) -> Unit,
    ) {
        val request = Request.Builder().url(url).header("Range", "bytes=$start-$end").build()
        client.newCall(request).execute().use { resp ->
            if (resp.code != 206) throw IOException("分片请求未返回 206（HTTP ${resp.code}）")
            val body = resp.body ?: throw IOException("Empty response body")
            RandomAccessFile(dest, "rw").use { raf ->
                raf.seek(start)
                body.byteStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val k = input.read(buffer)
                        if (k < 0) break
                        raf.write(buffer, 0, k)
                        val done = downloaded.addAndGet(k.toLong())
                        val percent = ((done * 100) / total).toInt().coerceIn(0, 99)
                        val prev = lastPercent.get()
                        if (percent > prev && lastPercent.compareAndSet(prev, percent)) {
                            onProgress(percent)
                        }
                    }
                }
            }
        }
    }

    private fun downloadSingle(url: String, dest: File, total: Long, onProgress: (Int) -> Unit) {
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            val body = resp.body ?: throw IOException("Empty response body")
            val len = if (total > 0) total else body.contentLength()
            body.byteStream().use { input ->
                dest.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var read = 0L
                    var last = -1
                    while (true) {
                        val k = input.read(buffer)
                        if (k < 0) break
                        output.write(buffer, 0, k)
                        read += k
                        if (len > 0) {
                            val percent = ((read * 100) / len).toInt().coerceIn(0, 100)
                            if (percent != last) {
                                last = percent
                                onProgress(percent)
                            }
                        }
                    }
                    if (len > 0 && read < len) {
                        throw IOException("下载不完整：$read/$len 字节，请重试或换网络后再试")
                    }
                }
            }
        }
    }
}