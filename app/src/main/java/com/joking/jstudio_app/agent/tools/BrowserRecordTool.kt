package com.joking.jstudio_app.agent.tools

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import com.joking.jstudio_app.agent.ToolContext
import com.joking.jstudio_app.browser.BrowserOps
import com.joking.jstudio_app.util.MediaFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.File

class BrowserRecordTool : BrowserToolBase() {

    override val timeoutMs: Long get() = 9_999_000L

    override val name = "browser_record"

    override val description =
        "录制内置浏览器当前标签页的一段无声 MP4 视频(逐帧截图编码,无声音)。" +
            "适合向用户展示页面操作过程(下单流程/动画效果/轮播变化)或观察页面状态变化。" +
            "录的是浏览器虚拟屏画面,不是手机屏幕。录完返回视频文件,聊天里可直接播放。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("duration_s") { put("type", "integer"); put("description", "录制时长(秒),默认 8,范围 1-30") }
            putJsonObject("fps") { put("type", "integer"); put("description", "帧率(每秒截图编码帧数),默认 4,范围 1-10") }
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        ctx.checkCancelled()
        val duration = (args["duration_s"] as? Number)?.toInt()?.coerceIn(1, 30) ?: 8
        val fps = (args["fps"] as? Number)?.toInt()?.coerceIn(1, 10) ?: 4
        ctx.emitProgress("录制浏览器画面(${duration}s @ ${fps}fps)", null)
        val ops = ops(ctx)
        return withContext(Dispatchers.IO) {
            record(ops, ctx, duration, fps)
        }
    }

    private suspend fun record(ops: BrowserOps, ctx: ToolContext, duration: Int, fps: Int): String {
        val first = ops.screenshot() ?: return "录制失败:当前没有打开的网页或页面没有渲染内容,请先用 browser_open 打开页面。"
        val firstBitmap = BitmapFactory.decodeByteArray(first, 0, first.size)
            ?: return "录制失败:页面画面解码失败,请重试。"
        val (w, h) = encodeSize(firstBitmap.width, firstBitmap.height)
        val out = File(ctx.appContext.cacheDir, "browser_record_${System.currentTimeMillis()}.mp4")
        var codecRef: MediaCodec? = null
        var muxerRef: MediaMuxer? = null
        try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible,
                )
                setInteger(MediaFormat.KEY_BIT_RATE, 4_000_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
            }
            val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            codecRef = codec
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            val muxer = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxerRef = muxer

            val frameIntervalUs = 1_000_000L / fps
            val totalFrames = duration * fps
            var started = false
            var track = -1
            var done = false
            val info = MediaCodec.BufferInfo()
            var bitmap: Bitmap? = firstBitmap

            for (frame in 0 until totalFrames) {
                val frameStart = System.nanoTime()
                if (frame > 0) {
                    val png = ops.screenshot()
                    val decoded = png?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                    decoded?.let { bitmap?.recycle(); bitmap = it }
                }
                val pts = frame * frameIntervalUs
                bitmap?.let { feedFrame(codec, it, pts) }
                while (!done) {
                    val idx = codec.dequeueOutputBuffer(info, 0)
                    when {
                        idx == MediaCodec.INFO_TRY_AGAIN_LATER -> break
                        idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            track = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                            started = true
                        }
                        idx >= 0 -> {
                            val buf = codec.getOutputBuffer(idx)
                            if (buf != null && info.size > 0 &&
                                info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && started
                            ) {
                                buf.position(info.offset)
                                buf.limit(info.offset + info.size)
                                muxer.writeSampleData(track, buf, info)
                            }
                            codec.releaseOutputBuffer(idx, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) done = true
                        }
                    }
                }
                ctx.checkCancelled()
                if (frame % fps == 0 && frame > 0) {
                    ctx.emitProgress("录制浏览器画面(${frame / fps}s/$duration s)", null)
                }
                val elapsedMs = (System.nanoTime() - frameStart) / 1_000_000
                val budgetMs = frameIntervalUs / 1_000
                if (elapsedMs < budgetMs) Thread.sleep(budgetMs - elapsedMs)
            }
            signalEnd(codec)
            while (!done) {
                val idx = codec.dequeueOutputBuffer(info, 30_000)
                when {
                    idx == MediaCodec.INFO_TRY_AGAIN_LATER -> break
                    idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!started) {
                            track = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                            started = true
                        }
                    }
                    idx >= 0 -> {
                        val buf = codec.getOutputBuffer(idx)
                        if (buf != null && info.size > 0 &&
                            info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && started
                        ) {
                            buf.position(info.offset)
                            buf.limit(info.offset + info.size)
                            muxer.writeSampleData(track, buf, info)
                        }
                        codec.releaseOutputBuffer(idx, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) done = true
                    }
                }
            }
            bitmap?.recycle()
            if (!started || track < 0) return "录制失败:视频编码没有产出数据,请重试或降低时长。"
            muxer.stop()

            val bytes = out.readBytes()
            val saved = MediaFiles.saveVideo(ctx.appContext, bytes)
            return "已录制 ${duration} 秒浏览器页面视频(${totalFrames} 帧,${bytes.size / 1024} KB)。MEDIA_VIDEOS=${saved.absolutePath}"
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w("XimoraBrowserRecord", "record failed: ${e.message}")
            return "录制失败:${e.message ?: "视频编码不可用"}。可改用 browser_screenshot 单帧截图。"
        } finally {
            runCatching { codecRef?.stop() }
            runCatching { codecRef?.release() }
            runCatching { muxerRef?.release() }
            runCatching { out.delete() }
        }
    }

    private fun feedFrame(codec: MediaCodec, bitmap: Bitmap, ptsUs: Long) {
        val inIdx = codec.dequeueInputBuffer(30_000)
        if (inIdx < 0) return
        val image = codec.getInputImage(inIdx)
        if (image == null) {
            codec.queueInputBuffer(inIdx, 0, 0, ptsUs, 0)
            return
        }
        val size = runCatching { fillYuv(image, bitmap) }.getOrElse {
            codec.queueInputBuffer(inIdx, 0, 0, ptsUs, 0)
            return
        }
        codec.queueInputBuffer(inIdx, 0, size, ptsUs, 0)
    }

    private fun signalEnd(codec: MediaCodec) {
        val idx = codec.dequeueInputBuffer(50_000)
        if (idx >= 0) {
            codec.queueInputBuffer(idx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        }
    }

    private fun encodeSize(w: Int, h: Int): Pair<Int, Int> {
        var nw = w
        var nh = h
        val maxSide = maxOf(w, h)
        if (maxSide > 1080) {
            val scale = 1080f / maxSide
            nw = (w * scale).toInt()
            nh = (h * scale).toInt()
        }
        return (nw - (nw % 2)).coerceAtLeast(2) to (nh - (nh % 2)).coerceAtLeast(2)
    }

    private fun fillYuv(image: android.media.Image, bitmap: Bitmap): Int {
        val w = image.width
        val h = image.height
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]
        val yBuf = yPlane.buffer
        val uBuf = uPlane.buffer
        val vBuf = vPlane.buffer
        val yRow = yPlane.rowStride
        val yPix = yPlane.pixelStride
        val uRow = uPlane.rowStride
        val uPix = uPlane.pixelStride
        val vRow = vPlane.rowStride
        val vPix = vPlane.pixelStride
        val src = bitmap.config == Bitmap.Config.ARGB_8888 &&
            bitmap.width == w && bitmap.height == h

        val pixels = IntArray(w * h)
        if (src) {
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        } else {
            val scaled = Bitmap.createScaledBitmap(bitmap, w, h, true)
            scaled.getPixels(pixels, 0, w, 0, 0, w, h)
            if (scaled !== bitmap) scaled.recycle()
        }

        var i = 0
        for (row in 0 until h) {
            val yBase = row * yRow
            val cy = row shr 1
            val uBase = cy * uRow
            val vBase = cy * vRow
            for (col in 0 until w) {
                val p = pixels[i++]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val y = 16 + ((66 * r + 129 * g + 25 * b) shr 8)
                yBuf.put(yBase + col * yPix, clamp(y))
                if (row % 2 == 0 && col % 2 == 0) {
                    val cx = col shr 1
                    val u = 128 + ((112 * b - 38 * r - 74 * g) shr 8)
                    val v = 128 + ((112 * r - 94 * g - 18 * b) shr 8)
                    if (uPix == 2) {
                        uBuf.put(uBase + cx * 2, clamp(u))
                        uBuf.put(uBase + cx * 2 + 1, clamp(v))
                    } else {
                        uBuf.put(uBase + cx * uPix, clamp(u))
                        vBuf.put(vBase + cx * vPix, clamp(v))
                    }
                }
            }
        }
        val ySpan = yRow * h
        val chromaRows = h shr 1
        val uSpan = uRow * chromaRows
        return ySpan + if (uPix == 2 && vPix == 2) uSpan else uSpan + vRow * chromaRows
    }

    private fun clamp(v: Int): Byte = when {
        v < 0 -> 0.toByte()
        v > 255 -> 255.toByte()
        else -> v.toByte()
    }
}
