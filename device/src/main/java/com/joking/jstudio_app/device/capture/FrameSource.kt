package com.joking.jstudio_app.device.capture

import com.joking.jstudio_app.core.localizedText
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import com.joking.jstudio_app.device.root.DisplayAdapter

internal class FrameSource : AutoCloseable {
    data class EncodedFrame(
        val revision: Long,
        val bytes: ByteArray,
        val width: Int,
        val height: Int,
    )

    private val thread = HandlerThread("virtual-display-frames").apply { start() }
    private val reader = ImageReader.newInstance(
        DisplayAdapter.WIDTH, DisplayAdapter.HEIGHT, PixelFormat.RGBA_8888, 3
    )
    private var lastFrame = 0L
    @Volatile private var closed = false
    @Volatile private var latest: Bitmap? = null
    private var revision = 0L
    val surface get() = reader.surface

    init {
        reader.setOnImageAvailableListener({ source ->
            if (closed) return@setOnImageAvailableListener
            source.acquireLatestImage()?.use { frame ->
                val now = SystemClock.elapsedRealtime()
                if (now - lastFrame < 500) return@use
                lastFrame = now
                val plane = frame.planes[0]
                val rowWidth = plane.rowStride / plane.pixelStride
                val padded = Bitmap.createBitmap(rowWidth, frame.height, Bitmap.Config.ARGB_8888)
                padded.copyPixelsFromBuffer(plane.buffer)
                val bitmap = Bitmap.createBitmap(padded, 0, 0, frame.width, frame.height)
                if (bitmap !== padded) padded.recycle()
                if (!closed) synchronized(this) {
                    latest?.recycle()
                    latest = bitmap
                    revision++
                } else bitmap.recycle()
            }
        }, Handler(thread.looper))
    }

    fun latestJpeg(quality: Int, maxWidth: Int? = null): EncodedFrame? = synchronized(this) {
        latest?.let { bitmap ->
            val encodedBitmap = if (maxWidth != null && bitmap.width > maxWidth) {
                val targetHeight = (bitmap.height.toLong() * maxWidth / bitmap.width).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(bitmap, maxWidth, targetHeight, true)
            } else bitmap
            try {
                java.io.ByteArrayOutputStream().use { output ->
                    check(encodedBitmap.compress(Bitmap.CompressFormat.JPEG, quality, output)) {
                        localizedText("虚拟屏画面编码失败", "Virtual display frame encoding failed.")
                    }
                    EncodedFrame(
                        revision = revision,
                        bytes = output.toByteArray(),
                        width = encodedBitmap.width,
                        height = encodedBitmap.height,
                    )
                }
            } finally {
                if (encodedBitmap !== bitmap) encodedBitmap.recycle()
            }
        }
    }

    fun latestRevision(): Long = synchronized(this) { if (latest == null) 0L else revision }

    override fun close() {
        if (closed) return
        closed = true
        synchronized(this) { latest?.recycle(); latest = null }
        reader.setOnImageAvailableListener(null, null)
        Handler(thread.looper).post { reader.close(); thread.quitSafely() }
    }
}
