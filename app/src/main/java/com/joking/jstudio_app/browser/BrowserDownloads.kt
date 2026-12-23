package com.joking.jstudio_app.browser

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.util.Log
import android.widget.Toast
import com.joking.jstudio_app.agent.tools.AgentWorkspace
import com.joking.jstudio_app.util.DownloadCenter
import com.joking.jstudio_app.util.MultiThreadDownloader
import com.joking.jstudio_app.util.PermissionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume

data class BrowserDownloadProgress(
    val id: Long,
    val name: String,
    val downloaded: Long,
    val total: Long,
    val finished: Boolean = false,
    val failed: Boolean = false,
)

object BrowserDownloads {
    private const val TAG = "XimoraBrowserDl"
    const val MAX_FILE_BYTES: Long = 200L * 1024 * 1024
    const val MAX_DATA_BYTES: Long = 20L * 1024 * 1024

    private var toastContext: Context? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    fun initToastContext(context: Context) {
        toastContext = context.applicationContext
    }

    private fun toast(msg: String) {
        val ctx = toastContext ?: return
        mainHandler.post { Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show() }
    }


    private val seq = AtomicLong(System.currentTimeMillis())
    private val _progress = MutableStateFlow<List<BrowserDownloadProgress>>(emptyList())

    val progress: StateFlow<List<BrowserDownloadProgress>> = _progress.asStateFlow()

    private fun addProgress(name: String, total: Long = -1L): Long {
        val id = seq.incrementAndGet()
        _progress.update { list -> listOf(BrowserDownloadProgress(id, name, 0, total)) + list }
        return id
    }

    private fun updateProgress(id: Long, downloaded: Long, total: Long) {
        _progress.update { list ->
            list.map { if (it.id == id) it.copy(downloaded = downloaded, total = total) else it }
        }
    }

    private fun finishProgress(id: Long, failed: Boolean, downloaded: Long) {
        _progress.update { list ->
            list.map {
                if (it.id == id) {
                    it.copy(
                        downloaded = if (failed) it.downloaded else downloaded,
                        finished = true,
                        failed = failed,
                    )
                } else {
                    it
                }
            }
        }
        mainHandler.postDelayed({
            _progress.update { list -> list.filterNot { it.id == id } }
        }, 1_200L)
    }


    fun history(context: Context): List<DownloadCenter.Entry> = DownloadCenter.history(context)

    fun record(context: Context, entry: DownloadCenter.Entry) {
        DownloadCenter.record(context, entry)
    }

    fun clearHistory(context: Context) {
        DownloadCenter.clear(context)
    }

    private fun recordUserDownload(name: String, path: String, url: String, size: Long) {
        val ctx = toastContext ?: return
        DownloadCenter.record(
            ctx,
            DownloadCenter.Entry(name = name, path = path, url = url, size = size, at = System.currentTimeMillis(), source = DownloadCenter.SOURCE_BROWSER),
        )
    }


    fun sanitizeName(raw: String?): String {
        val base = raw.orEmpty()
            .substringAfterLast('/')
            .substringBefore('?')
            .substringBefore('#')
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .trim()
            .take(120)
        return base.ifEmpty { "download_${System.currentTimeMillis()}" }
    }

    private fun unique(dir: File, name: String): File = DownloadCenter.uniqueIn(dir, name)

    suspend fun downloadsDir(context: Context, sessionId: String?): File? =
        AgentWorkspace.dirFor(context, sessionId)?.let { File(it, "downloads").apply { mkdirs() } }

    suspend fun userDownloadsDir(context: Context): File = DownloadCenter.resolveDir(context)

    internal fun extFor(mime: String): String = when (mime.substringBefore(';').trim().lowercase()) {
        "image/png" -> ".png"
        "image/jpeg", "image/jpg" -> ".jpg"
        "image/gif" -> ".gif"
        "image/webp" -> ".webp"
        "image/svg+xml" -> ".svg"
        "application/pdf" -> ".pdf"
        "application/zip" -> ".zip"
        "text/plain" -> ".txt"
        "text/html" -> ".html"
        "text/csv" -> ".csv"
        "video/mp4" -> ".mp4"
        "audio/mpeg" -> ".mp3"
        "application/json" -> ".json"
        else -> ""
    }

    suspend fun downloadUrl(context: Context, sessionId: String?, url: String, suggestedName: String? = null): String =
        withContext(Dispatchers.IO) {
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                return@withContext "只能下载 http/https 网址,不支持的地址类型:${url.take(60)}"
            }
            val dir = downloadsDir(context, sessionId)
                ?: return@withContext "下载失败:会话工作区不可用,无法保存文件。"
            val name = sanitizeName(suggestedName ?: url.substringAfterLast('/'))
            val target = unique(dir, name)
            try {
                val written = MultiThreadDownloader.download(
                    url = url,
                    target = target,
                    headers = mapOf(
                        "User-Agent" to "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/120 Safari/537.36",
                    ),
                    maxBytes = MAX_FILE_BYTES,
                )
                "已下载到工作区:${target.absolutePath}(${formattedSize(written)});只保存未打开,可用 read_file 等文件工具读取。"
            } catch (e: MultiThreadDownloader.DownloadException) {
                runCatching { target.delete() }
                "下载失败:${e.message}"
            } catch (e: Exception) {
                Log.w(TAG, "download failed: ${e.message}")
                runCatching { target.delete() }
                "下载失败:${e.message ?: "网络错误"}"
            }
        }

    suspend fun downloadData(context: Context, sessionId: String?, dataUrl: String): String = withContext(Dispatchers.IO) {
        val dir = downloadsDir(context, sessionId)
            ?: return@withContext "下载失败:会话工作区不可用,无法保存文件。"
        val comma = dataUrl.indexOf(',')
        if (!dataUrl.startsWith("data:") || comma < 0) return@withContext "下载失败:不是合法的 data: 网址"
        val meta = dataUrl.substring(5, comma)
        val payload = dataUrl.substring(comma + 1)
        if (payload.length / 4 * 3 > MAX_DATA_BYTES) return@withContext "下载失败:data 内容超过 20MB 上限"
        return@withContext try {
            val bytes = if (meta.contains(";base64", ignoreCase = true)) {
                Base64.decode(payload, Base64.DEFAULT)
            } else {
                java.net.URLDecoder.decode(payload, "UTF-8").toByteArray(Charsets.UTF_8)
            }
            val mime = meta.substringBefore(';').ifBlank { "application/octet-stream" }
            val ext = extFor(mime).ifEmpty { ".bin" }
            val target = unique(dir, "data_${System.currentTimeMillis()}$ext")
            target.writeBytes(bytes)
            "已下载到工作区:${target.absolutePath}(${formattedSize(bytes.size.toLong())})。"
        } catch (e: Exception) {
            "下载失败:data 解码错误:${e.message}"
        }
    }

    fun onPageDownload(tab: WebTab, url: String, userAgent: String, contentDisposition: String?, mime: String?) {
        val holder = BrowserEngine.peek() ?: return
        val sessionId = tab.ownerSessionId
        val name = contentDisposition?.let { cd ->
            Regex("filename\\*?=(?:UTF-8''|\")?([^\";]+)").find(cd)?.groupValues?.get(1)
        } ?: url.substringAfterLast('/')
        CoroutineScope(Dispatchers.IO).launch {
            val msg = when {
                url.startsWith("blob:") -> "页面触发的 blob: 下载暂不支持,已忽略:$name"
                url.startsWith("data:") -> downloadData(holder.appContext, sessionId, url)
                else -> downloadUrl(holder.appContext, sessionId, url, sanitizeName(name))
            }
            Log.i(TAG, "page download on ${tab.id}: ${msg.take(120)}")
        }
    }

    private fun formattedSize(bytes: Long): String {
        val kb = bytes / 1024.0
        return when {
            kb < 1024 -> String.format(Locale.US, "%.1fKB", kb)
            kb < 1024 * 1024 -> String.format(Locale.US, "%.1fMB", kb / 1024)
            else -> String.format(Locale.US, "%.2fGB", kb / 1024 / 1024)
        }
    }


    fun onUserPageDownload(url: String, userAgent: String?, contentDisposition: String?, mime: String?) {
        when {
            url.startsWith("blob:") -> Unit
            url.startsWith("data:") -> saveDataPayload(url)
            else -> saveHttpToUserDir(url, userAgent, contentDisposition)
        }
    }

    private fun saveHttpToUserDir(url: String, userAgent: String?, contentDisposition: String?) {
        val raw = contentDisposition?.let { cd ->
            Regex("filename\\*?=(?:UTF-8''|\")?([^\";]+)").find(cd)?.groupValues?.get(1)
        } ?: Uri.parse(url).lastPathSegment ?: "download"
        val name = sanitizeName(
            runCatching { java.net.URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw),
        )
        val progressId = addProgress(name)
        CoroutineScope(Dispatchers.IO).launch {
            val ctx = toastContext ?: run {
                finishProgress(progressId, failed = true, downloaded = 0)
                return@launch
            }
            try {
                runCatching { PermissionManager.ensureStoragePermission(ctx) }
                val cookie = withContext(Dispatchers.Main) {
                    runCatching { WebTab.cookieManager().getCookie(url) }.getOrNull()
                }
                val headers = buildMap {
                    put(
                        "User-Agent",
                        userAgent?.takeIf { it.isNotBlank() }
                            ?: "Mozilla/5.0 (Linux; Android) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36",
                    )
                    cookie?.takeIf { it.isNotBlank() }?.let { put("Cookie", it) }
                }
                val target = DownloadCenter.uniqueIn(userDownloadsDir(ctx), name)
                val written = MultiThreadDownloader.download(
                    url = url,
                    target = target,
                    headers = headers,
                    maxBytes = MAX_FILE_BYTES,
                    onProgress = { done, total -> updateProgress(progressId, done, total) },
                )
                finishProgress(progressId, failed = false, downloaded = written)
                recordUserDownload(target.name, target.absolutePath, url, written)
                toast("已保存:${target.parentFile?.name ?: "下载目录"}/${target.name}")
            } catch (e: MultiThreadDownloader.DownloadException) {
                finishProgress(progressId, failed = true, downloaded = 0)
                toast("下载失败:${e.message}")
            } catch (e: Exception) {
                finishProgress(progressId, failed = true, downloaded = 0)
                toast("下载失败:${e.message ?: "网络错误"}")
            }
        }
    }

    private fun saveDataPayload(dataUrl: String) {
        val progressId = addProgress("data 文件")
        CoroutineScope(Dispatchers.IO).launch {
            val ctx = toastContext ?: run {
                finishProgress(progressId, failed = true, downloaded = 0)
                return@launch
            }
            try {
                runCatching { PermissionManager.ensureStoragePermission(ctx) }
                val comma = dataUrl.indexOf(',')
                if (!dataUrl.startsWith("data:") || comma < 0) {
                    finishProgress(progressId, failed = true, downloaded = 0)
                    return@launch
                }
                val meta = dataUrl.substring(5, comma)
                val payload = dataUrl.substring(comma + 1)
                if (payload.length / 4 * 3 > MAX_DATA_BYTES) {
                    finishProgress(progressId, failed = true, downloaded = 0)
                    toast("文件过大,已取消保存")
                    return@launch
                }
                val bytes = if (meta.contains(";base64", true)) {
                    Base64.decode(payload, Base64.DEFAULT)
                } else {
                    java.net.URLDecoder.decode(payload, "UTF-8").toByteArray(Charsets.UTF_8)
                }
                val mime = meta.substringBefore(';').ifBlank { "application/octet-stream" }
                val name = sanitizeName("download_${System.currentTimeMillis()}") + extFor(mime).ifEmpty { ".bin" }
                updateProgress(progressId, bytes.size.toLong(), bytes.size.toLong())
                val target = DownloadCenter.uniqueIn(userDownloadsDir(ctx), name)
                target.writeBytes(bytes)
                finishProgress(progressId, failed = false, downloaded = bytes.size.toLong())
                recordUserDownload(target.name, target.absolutePath, dataUrl.take(120), bytes.size.toLong())
                toast("已保存:${target.parentFile?.name ?: "下载目录"}/${target.name}")
            } catch (e: Exception) {
                finishProgress(progressId, failed = true, downloaded = 0)
                toast("保存失败:${e.message ?: "未知错误"}")
            }
        }
    }

    fun saveBlobPayload(tab: WebTab, rawName: String, mime: String, length: Int) {
        if (length <= 0 || length > MAX_DATA_BYTES) {
            toast("文件过大(${length / 1024}KB),已取消保存")
            clearPayload(tab)
            return
        }
        val progressId = addProgress(sanitizeName(rawName.ifBlank { "download" }), length.toLong())
        CoroutineScope(Dispatchers.IO).launch {
            val ctx = toastContext ?: run {
                finishProgress(progressId, failed = true, downloaded = 0)
                return@launch
            }
            try {
                runCatching { PermissionManager.ensureStoragePermission(ctx) }
                val sb = StringBuilder(length)
                var pos = 0
                while (pos < length) {
                    if (tab.destroyed) {
                        finishProgress(progressId, failed = true, downloaded = pos.toLong())
                        return@launch
                    }
                    val n = minOf(1 shl 20, length - pos)
                    val part = withContext(Dispatchers.Main) {
                        val v = tab.view ?: return@withContext null
                        suspendCancellableCoroutine<String> { c ->
                            v.evaluateJavascript("(window.__xmDlPayload||'').substr($pos,$n)") { r -> c.resume(r ?: "") }
                        }
                    } ?: run {
                        finishProgress(progressId, failed = true, downloaded = pos.toLong())
                        return@launch
                    }
                    val unq = if (part.length >= 2 && part.first() == '"' && part.last() == '"') {
                        part.substring(1, part.length - 1)
                    } else part
                    if (unq.isEmpty()) {
                        finishProgress(progressId, failed = true, downloaded = pos.toLong())
                        toast("下载内容读取失败,已取消")
                        clearPayload(tab)
                        return@launch
                    }
                    sb.append(unq)
                    pos += n
                    updateProgress(progressId, pos.toLong(), length.toLong())
                }
                val bytes = Base64.decode(sb.toString(), Base64.DEFAULT)
                var name = sanitizeName(rawName.ifBlank { "download" })
                if (!name.contains('.')) name += extFor(mime).ifEmpty { ".bin" }
                val target = DownloadCenter.uniqueIn(userDownloadsDir(ctx), name)
                target.writeBytes(bytes)
                clearPayload(tab)
                finishProgress(progressId, failed = false, downloaded = bytes.size.toLong())
                val pageUrl = withContext(Dispatchers.Main) { tab.view?.url.orEmpty() }
                recordUserDownload(target.name, target.absolutePath, "blob:$pageUrl", bytes.size.toLong())
                toast("已保存:${target.parentFile?.name ?: "下载目录"}/${target.name}")
            } catch (e: Exception) {
                finishProgress(progressId, failed = true, downloaded = 0)
                toast("保存失败:${e.message ?: "未知错误"}")
                clearPayload(tab)
            }
        }
    }

    private fun clearPayload(tab: WebTab) {
        CoroutineScope(Dispatchers.Main).launch {
            runCatching { tab.view?.evaluateJavascript("window.__xmDlPayload=null", null) }
        }
    }
}
