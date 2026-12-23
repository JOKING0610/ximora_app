package com.joking.jstudio_app.util

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ScreenCapture {

    const val DIR = "screenshots"
    const val MAX_KEEP = 20

    const val MAX_DIM = 1280
    private const val JPEG_QUALITY = 75

    fun dir(context: Context): File = File(context.filesDir, DIR).apply { mkdirs() }

    fun list(context: Context): List<File> =
        dir(context).listFiles { f -> f.isFile && f.name.endsWith(".jpg") }
            ?.sortedByDescending { it.lastModified() } ?: emptyList()

    fun save(context: Context, src: Bitmap): File {
        val scaled = scale(src)
        val name = "screen_" + SimpleDateFormat("MMdd_HHmmss", Locale.getDefault())
            .format(Date()) + ".jpg"
        val out = File(dir(context), name)
        ByteArrayOutputStream().use { bytes ->
            scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, bytes)
            out.writeBytes(bytes.toByteArray())
        }
        if (scaled !== src) scaled.recycle()
        prune(context)
        return out
    }

    fun dataUrl(file: File): String =
        "data:image/jpeg;base64," + Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)

    fun formatTime(millis: Long): String =
        SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()).format(Date(millis))

    private fun scale(src: Bitmap): Bitmap {
        val maxSide = maxOf(src.width, src.height)
        if (maxSide <= MAX_DIM) return src
        val ratio = MAX_DIM.toFloat() / maxSide
        return Bitmap.createScaledBitmap(
            src, (src.width * ratio).toInt().coerceAtLeast(1),
            (src.height * ratio).toInt().coerceAtLeast(1), true,
        )
    }

    private fun prune(context: Context) {
        try {
            val files = dir(context).listFiles { f -> f.isFile } ?: return
            if (files.size > MAX_KEEP) {
                files.sortedBy { it.lastModified() }
                    .take(files.size - MAX_KEEP)
                    .forEach { it.delete() }
            }
        } catch (e: Exception) {
            FileLogger.logError("screenshot", "清理旧截图失败", e)
        }
    }
}