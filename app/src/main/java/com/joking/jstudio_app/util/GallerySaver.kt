package com.joking.jstudio_app.util

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File

object GallerySaver {
    const val DIR_LABEL = "ximora"

    fun save(
        context: Context,
        displayName: String,
        bytes: ByteArray,
        mime: String = "image/png",
    ): String? {
        val name = displayName.trim().ifEmpty { "image" }
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$DIR_LABEL")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = context.contentResolver.insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values,
                ) ?: return null
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return null
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                context.contentResolver.update(uri, values, null, null)
                "Pictures/$DIR_LABEL/$name"
            } else {
                @Suppress("DEPRECATION")
                val root = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                val dir = File(root, DIR_LABEL)
                if (!dir.isDirectory && !dir.mkdirs()) return null
                val file = File(dir, name)
                file.writeBytes(bytes)
                MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf(mime), null)
                "Pictures/$DIR_LABEL/$name"
            }
        } catch (e: Exception) {
            FileLogger.logError("gallery", "写入相册失败：${e.message}", e)
            null
        }
    }
}
