package com.joking.jstudio_app.util

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File

object DownloadSaver {
    const val DIR_LABEL = "星梦"

    fun save(
        context: Context,
        displayName: String,
        bytes: ByteArray,
        mime: String = "application/octet-stream",
        dirLabel: String = DIR_LABEL,
    ): String? {
        val name = displayName.trim().ifEmpty { "untitled" }
        val label = dirLabel.trim().ifEmpty { DIR_LABEL }
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$label")
                }
                val uri = context.contentResolver.insert(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI, values,
                ) ?: return null
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return null
                "下载/$label/$name"
            } else {
                @Suppress("DEPRECATION")
                val root = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val dir = File(root, label)
                if (!dir.isDirectory && !dir.mkdirs()) return null
                File(dir, name).writeBytes(bytes)
                "下载/$label/$name"
            }
        } catch (e: Exception) {
            FileLogger.logError("download", "写出下载目录失败：${e.message}", e)
            null
        }
    }
}