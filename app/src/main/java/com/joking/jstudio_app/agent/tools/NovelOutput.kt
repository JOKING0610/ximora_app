package com.joking.jstudio_app.agent.tools

import android.content.Context
import com.joking.jstudio_app.util.DownloadCenter
import com.joking.jstudio_app.util.PermissionManager
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream

interface NovelTextWriter {
    fun append(text: String)
}

class NovelFileWriter private constructor(
    private val context: Context,
    private val stream: OutputStream,
    private val filePath: String?,
    val fileName: String,
) : NovelTextWriter {

    private var written = 0L
    private var finished = false

    override fun append(text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        stream.write(bytes)
        stream.flush()
        written += bytes.size
    }

    fun bytesWritten(): Long = written

    fun sizeKb(): Int = (written / 1024).toInt()

    data class Finish(val uri: String?, val path: String?)

    fun finish(): Finish {
        if (finished) return Finish(null, filePath)
        finished = true
        try {
            stream.flush()
        } catch (e: Exception) {
        }
        try {
            stream.close()
        } catch (e: Exception) {
        }
        if (written > 0 && filePath != null) {
            DownloadCenter.record(
                context,
                DownloadCenter.Entry(
                    name = fileName,
                    path = filePath,
                    url = "",
                    size = written,
                    at = System.currentTimeMillis(),
                    source = DownloadCenter.SOURCE_NOVEL,
                ),
            )
        }
        return Finish(null, filePath)
    }

    companion object {
        private val ILLEGAL_FILENAME = Regex("[\\\\/:*?\"<>|\\x00-\\x1f]")

        suspend fun open(context: Context, bookName: String): NovelFileWriter {
            val base = ILLEGAL_FILENAME.replace(bookName, "").trim().trim('.')
                .ifEmpty { "小说" }
            val fileName = "$base.txt"
            if (!PermissionManager.ensureStoragePermission(context)) {
                throw IOException("未获得存储权限，无法写入下载目录")
            }
            val dir = DownloadCenter.resolveDir(context)
            if (!dir.exists() && !dir.mkdirs()) throw IOException("无法创建目录：${dir.absolutePath}")
            if (!dir.isDirectory) throw IOException("下载路径不是目录：${dir.absolutePath}")
            val f = DownloadCenter.uniqueIn(dir, fileName)
            return NovelFileWriter(context, FileOutputStream(f), f.absolutePath, f.name)
        }
    }
}
