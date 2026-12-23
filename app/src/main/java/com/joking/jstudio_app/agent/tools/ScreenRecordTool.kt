package com.joking.jstudio_app.agent.tools

import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import com.joking.jstudio_app.service.StarAccessibilityService
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

class ScreenRecordTool : Tool {

    override val name: String = "screen_record"

    override val description: String =
        "录制手机屏幕为无声 MP4（duration_s 默认 10，1-60；fps 默认 15，5-30），保存到本会话工作区。" +
            "需要无障碍服务已开启；录完返回视频路径，聊天里可直接播放。用户主动调用，不会后台静默录制。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("duration_s") {
                put("type", "integer")
                put("description", "录制秒数，默认 10，范围 1-60")
            }
            putJsonObject("fps") {
                put("type", "integer")
                put("description", "帧率，默认 15，范围 5-30")
            }
            putJsonObject("save_to") {
                put("type", "string")
                put("description", "工作区内的相对保存路径，如 imports/演示.mp4；省略则自动命名")
            }
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val ws = AgentWorkspace.dirFor(ctx.appContext, ctx.sessionId)
            ?: return AgentWorkspace.MISSING_HINT
        val duration = ((args["duration_s"] as? Number)?.toInt() ?: 10).coerceIn(1, 60)
        val fps = ((args["fps"] as? Number)?.toInt() ?: 15).coerceIn(5, 30)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val rel = (args["save_to"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            ?: "imports/screen_record_$stamp.mp4"
        val dest = AgentWorkspace.resolveIn(ws, rel)
            ?: return "保存路径不合法（需为工作区内的相对路径，且不能包含 ..）：$rel"
        dest.parentFile?.mkdirs()

        val service = StarAccessibilityService.instance
            ?: return "缺少无障碍服务：请在系统设置-无障碍中开启「星梦」后再录屏。"
        val first = service.takeScreenBitmap()
            ?: return "无法截取屏幕：无障碍服务未就绪，或当前界面包含安全窗口。"
        val (w, h) = encodeSize(first.width, first.height)

        var codecRef: MediaCodec? = null
        var muxerRef: MediaMuxer? = null
        try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, 4_000_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
            }
            val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            codecRef = codec
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            val muxer = MediaMuxer(dest.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxerRef = muxer

            val frameIntervalUs = 1_000_000L / fps
            val totalFrames = duration * fps
            var started = false
            var track = -1
            var done = false
            val info = MediaCodec.BufferInfo()
            var bitmap: Bitmap? = first

            for (frame in 0 until totalFrames) {
                val frameStart = System.nanoTime()
                if (frame > 0) {
                    val decoded = service.takeScreenBitmap()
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
                    ctx.emitProgress("录制屏幕(${frame / fps}s/$duration s)", (frame * 100) / totalFrames)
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
            if (!started || track < 0) return "录制失败：视频编码没有产出数据，请重试或降低时长。"
            muxer.stop()
            return "已录制 ${duration} 秒屏幕视频（${totalFrames} 帧，${dest.length() / 1024} KB）。MEDIA_VIDEOS=${dest.absolutePath}"
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w("XimoraScreenRecord", "record failed: ${e.message}")
            return "录屏失败：${e.message ?: "视频编码不可用"}。可改用 screenshot 单帧截图。"
        } finally {
            runCatching { codecRef?.stop() }
            runCatching { codecRef?.release() }
            runCatching { muxerRef?.release() }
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
        val src = bitmap.config == Bitmap.Config.ARGB_8888 && bitmap.width == w && bitmap.height == h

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
