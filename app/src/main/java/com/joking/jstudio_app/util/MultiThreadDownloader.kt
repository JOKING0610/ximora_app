package com.joking.jstudio_app.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

object MultiThreadDownloader {

    const val DEFAULT_THREADS = 4

    private const val MIN_PART_BYTES = 256 * 1024L

    private const val PROGRESS_INTERVAL_MS = 200L

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    class DownloadException(message: String) : Exception(message)

    suspend fun download(
        url: String,
        target: File,
        headers: Map<String, String> = emptyMap(),
        maxBytes: Long = Long.MAX_VALUE,
        threads: Int = DEFAULT_THREADS,
        onProgress: ((downloaded: Long, total: Long) -> Unit)? = null,
    ): Long = withContext(Dispatchers.IO) {
        target.parentFile?.mkdirs()
        val builder = Request.Builder().url(url)
        headers.forEach { (k, v) -> builder.header(k, v) }
        builder.header("Accept-Encoding", "identity")
        val request = builder.build()

        val total = runCatching {
            client.newCall(request.newBuilder().header("Range", "bytes=0-0").build()).execute().use { resp ->
                if (resp.code == 206) parseTotal(resp.header("Content-Range")) else -1L
            }
        }.getOrDefault(-1L)

        if (total > 0 && total <= maxBytes && total >= MIN_PART_BYTES * 2) {
            val ok = runCatching {
                parallel(request, total, target, threads, onProgress)
            }.isSuccess
            if (ok) return@withContext target.length()
            runCatching { target.delete() }
        }
        single(request, target, maxBytes, onProgress)
    }

    private fun parseTotal(contentRange: String?): Long =
        contentRange?.substringAfterLast('/')?.trim()?.toLongOrNull() ?: -1L

    private suspend fun parallel(
        request: Request,
        total: Long,
        target: File,
        threads: Int,
        onProgress: ((Long, Long) -> Unit)?,
    ) = coroutineScope {
        val count = minOf(threads, (total / MIN_PART_BYTES).toInt()).coerceAtLeast(2)
        val partSize = total / count
        val dir = target.parentFile ?: target.absoluteFile.parentFile
        dir?.mkdirs()
        val parts = (0 until count).map { File(dir, "${target.name}.part$it") }
        val downloaded = AtomicLong(0)
        val lastReport = AtomicLong(0)
        try {
            (0 until count).map { i ->
                async(Dispatchers.IO) {
                    val start = i * partSize
                    val end = if (i == count - 1) total - 1 else start + partSize - 1
                    val r = request.newBuilder().header("Range", "bytes=$start-$end").build()
                    client.newCall(r).execute().use { resp ->
                        if (resp.code != 206) throw DownloadException("服务端不支持分段下载")
                        val body = resp.body ?: throw DownloadException("响应为空")
                        val out = parts[i].outputStream()
                        try {
                            body.byteStream().use { input ->
                                val buf = ByteArray(64 * 1024)
                                while (true) {
                                    val n = input.read(buf)
                                    if (n < 0) break
                                    out.write(buf, 0, n)
                                    val done = downloaded.addAndGet(n.toLong())
                                    if (onProgress != null) {
                                        val now = System.currentTimeMillis()
                                        if (now - lastReport.get() >= PROGRESS_INTERVAL_MS) {
                                            lastReport.set(now)
                                            onProgress(done, total)
                                        }
                                    }
                                }
                            }
                        } finally {
                            runCatching { out.close() }
                        }
                    }
                }
            }.awaitAll()

            var sum = 0L
            target.outputStream().use { out ->
                parts.forEach { p ->
                    if (!p.isFile || p.length() <= 0) throw DownloadException("分段内容为空")
                    sum += p.length()
                    p.inputStream().use { it.copyTo(out, 64 * 1024) }
                }
            }
            if (sum != total) throw DownloadException("文件大小不一致（$sum/$total）")
            onProgress?.invoke(total, total)
        } finally {
            parts.forEach { runCatching { it.delete() } }
        }
    }

    private fun single(
        request: Request,
        target: File,
        maxBytes: Long,
        onProgress: ((Long, Long) -> Unit)?,
    ): Long {
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw DownloadException("HTTP ${resp.code}")
            val body = resp.body ?: throw DownloadException("响应为空")
            val total = body.contentLength()
            if (total > maxBytes) throw DownloadException("文件超过 ${maxBytes / 1024 / 1024}MB 上限")
            var written = 0L
            val lastReport = AtomicLong(0)
            body.byteStream().use { input ->
                target.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        written += n
                        if (written > maxBytes) {
                            runCatching { target.delete() }
                            throw DownloadException("文件超过 ${maxBytes / 1024 / 1024}MB 上限，已中止")
                        }
                        out.write(buf, 0, n)
                        if (onProgress != null) {
                            val now = System.currentTimeMillis()
                            if (now - lastReport.get() >= PROGRESS_INTERVAL_MS) {
                                lastReport.set(now)
                                onProgress(written, total.coerceAtLeast(written))
                            }
                        }
                    }
                }
            }
            onProgress?.invoke(written, written)
            return written
        }
    }
}
