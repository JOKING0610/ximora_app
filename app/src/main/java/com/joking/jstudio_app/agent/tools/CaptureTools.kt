package com.joking.jstudio_app.agent.tools

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.provider.MediaStore
import android.speech.RecognizerIntent
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.joking.jstudio_app.agent.ImageCapableTool
import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import com.joking.jstudio_app.util.ToolCameraBridge
import com.joking.jstudio_app.util.ToolPermissionBridge
import com.joking.jstudio_app.util.ToolSpeechBridge
import com.joking.jstudio_app.util.MediaFiles
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale


class CameraPhotoTool : ImageCapableTool {

    override val name: String = "camera_photo"

    override val description: String =
        "调用系统相机拍一张照片并保存到本对话工作区（默认 imports/camera_<时间>.jpg，可用 save_to 指定工作区相对路径）。" +
            "front=true 会尽量请求前置摄像头（部分相机应用可能忽略该提示）。" +
            "工具会等待用户完成拍照（最长 2 分钟），成功后照片写入工作区并随结果返回图片；用户取消时如实说明。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("front") {
                put("type", "boolean")
                put("description", "是否请求前置摄像头，默认 false（部分相机应用会忽略）")
            }
            putJsonObject("save_to") {
                put("type", "string")
                put("description", "工作区内的相对保存路径，如 imports/证件照.jpg；省略则自动命名")
            }
        }
    }

    override suspend fun executeWithImages(
        args: Map<String, Any?>,
        ctx: ToolContext,
    ): Pair<String, List<String>> {
        val ws = AgentWorkspace.dirFor(ctx.appContext, ctx.sessionId)
            ?: return AgentWorkspace.MISSING_HINT to emptyList()
        val front = args["front"] as? Boolean ?: false
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val saveTo = (args["save_to"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        val targetRel = saveTo ?: "imports/camera_$stamp.jpg"
        val dest = AgentWorkspace.resolveIn(ws, targetRel)
            ?: return "保存路径不合法（需为工作区内的相对路径，且不能包含 ..）：$targetRel" to emptyList()
        if (dest.exists()) {
            return "目标文件已存在：$targetRel。请换一个 save_to 文件名后再试。" to emptyList()
        }
        ctx.checkCancelled()

        val staging = File(
            MediaFiles.dir(ctx.appContext),
            "camera_stage_${stamp}_${(100..999).random()}.jpg",
        )
        val outputUri = runCatching {
            FileProvider.getUriForFile(
                ctx.appContext,
                "${ctx.appContext.packageName}.fileprovider",
                staging,
            )
        }.getOrNull()
            ?: return "无法准备相机输出文件（FileProvider 未配置媒体目录）。请让用户手动拍照后发送到对话里。" to emptyList()

        ctx.emitProgress("已打开相机，等待拍照…", 10)
        val resultUri = ToolCameraBridge.capture(ctx.appContext, front, outputUri)
        if (resultUri == null) {
            runCatching { staging.delete() }
            return "用户取消了拍照，或设备没有可用的相机应用。没有生成任何照片。" to emptyList()
        }
        val copied = runCatching {
            dest.parentFile?.mkdirs()
            staging.copyTo(dest, overwrite = true)
        }.getOrNull()
        runCatching { staging.delete() }
        if (copied == null || copied.length() <= 0) {
            return "拍照已完成，但保存到工作区失败（$targetRel）。请重试或换一个保存路径。" to emptyList()
        }
        val dataUrl = runCatching {
            val bytes = copied.readBytes()
            "data:image/jpeg;base64," + android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        }.getOrNull()
        return ("已拍照并保存到工作区：$targetRel（${copied.length() / 1024} KB）。\n" +
            "MEDIA_IMAGES=${copied.absolutePath}") to listOfNotNull(dataUrl)
    }
}

class AudioRecordTool : Tool {

    override val name: String = "audio_record"

    override val description: String =
        "用麦克风录制一段音频并保存为 AAC/M4A 到本对话工作区（默认 imports/audio_<时间>.m4a，可用 save_to 指定相对路径）。" +
            "duration_s 为录制秒数（默认 10，范围 1-120）。需要麦克风权限；录制期间会等待相应时长后自动停止。" +
            "用户必须知情并主动发起，不能用于后台静默录音。返回保存路径、时长与文件大小。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("duration_s") {
                put("type", "integer")
                put("description", "录制秒数，默认 10，范围 1-120")
            }
            putJsonObject("save_to") {
                put("type", "string")
                put("description", "工作区内的相对保存路径，如 imports/会议记录.m4a；省略则自动命名")
            }
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        if (ContextCompat.checkSelfPermission(ctx.appContext, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            val granted = ToolPermissionBridge.ensure(
                ctx.appContext,
                listOf(Manifest.permission.RECORD_AUDIO),
            )
            if (!granted) return "缺少麦克风权限（RECORD_AUDIO）：用户未授予，请引导到系统设置开启后重试。"
        }
        val ws = AgentWorkspace.dirFor(ctx.appContext, ctx.sessionId)
            ?: return AgentWorkspace.MISSING_HINT
        val durationS = ((args["duration_s"] as? Number)?.toInt() ?: 10).coerceIn(1, 120)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val saveTo = (args["save_to"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        val targetRel = saveTo ?: "imports/audio_$stamp.m4a"
        val dest = AgentWorkspace.resolveIn(ws, targetRel)
            ?: return "保存路径不合法（需为工作区内的相对路径，且不能包含 ..）：$targetRel"
        if (dest.exists()) return "目标文件已存在：$targetRel。请换一个 save_to 文件名后再试。"
        ctx.checkCancelled()

        ctx.emitProgress("开始录音（${durationS} 秒）…", 10)
        return withContext(Dispatchers.IO) {
            recordToFile(dest, durationS, targetRel, ctx)
        }
    }

    private fun recordToFile(dest: File, seconds: Int, targetRel: String, ctx: ToolContext): String {
        dest.parentFile?.mkdirs()
        var recorder: MediaRecorder? = null
        var stopped = false
        val startedAt = System.currentTimeMillis()
        try {
            val active = createRecorder(ctx)
            recorder = active
            active.setAudioSource(MediaRecorder.AudioSource.MIC)
            active.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            active.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            active.setAudioChannels(1)
            active.setAudioSamplingRate(44_100)
            active.setAudioEncodingBitRate(128_000)
            active.setOutputFile(dest.absolutePath)
            active.prepare()
            active.start()
            Thread.sleep(seconds * 1_000L)
            stopped = runCatching { active.stop() }.isSuccess
        } catch (e: InterruptedException) {
            runCatching { recorder?.stop() }
            dest.delete()
            return "录音被中断，未保存文件。"
        } catch (e: Exception) {
            runCatching { recorder?.stop() }
            dest.delete()
            return "录音失败：${e.message ?: e.javaClass.simpleName}。请确认麦克风可用且未被其他应用占用。"
        } finally {
            runCatching { recorder?.reset() }
            runCatching { recorder?.release() }
        }

        val elapsedS = ((System.currentTimeMillis() - startedAt) / 1000L).coerceAtLeast(1L)
        if (!stopped || !dest.isFile || dest.length() <= 0L) {
            dest.delete()
            return "录音未产生有效音频（可能一开始就被停止或设备不支持 AAC 编码），请重试。"
        }
        ctx.emitProgress("录音完成", 100)
        return "已录制约 ${elapsedS} 秒音频：$targetRel\n" +
            "路径：${dest.absolutePath}\n大小：${dest.length() / 1024} KB"
    }

    @Suppress("DEPRECATION")
    private fun createRecorder(ctx: ToolContext): MediaRecorder =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(ctx.appContext)
        } else {
            MediaRecorder()
        }
}

class SpeechRecognizeTool : Tool {

    override val name: String = "speech_recognize"

    override val description: String =
        "打开系统语音输入界面，让用户说一段话（默认中文 zh-CN），可选提示语与最长时长。" +
            "识别结果由系统语音界面返回给用户，本工具无法直接取得文本，调用后会立即返回「已打开语音输入」。" +
            "适合用户想用语音代替打字时使用；没有可用的语音识别服务时会明确说明。" +
            "不要伪造识别结果，也不要在用户不知情时启动麦克风。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("language") {
                put("type", "string")
                put("description", "识别语言，默认 zh-CN（如 en-US、ja-JP）")
            }
            putJsonObject("prompt") {
                put("type", "string")
                put("description", "语音界面上的提示语，如「请说出要搜索的内容」")
            }
            putJsonObject("max_seconds") {
                put("type", "integer")
                put("description", "最长时长提示，默认 30，范围 5-60（系统语音界面可能不完全遵循）")
            }
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        if (ContextCompat.checkSelfPermission(ctx.appContext, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            val granted = ToolPermissionBridge.ensure(
                ctx.appContext,
                listOf(Manifest.permission.RECORD_AUDIO),
            )
            if (!granted) return "缺少麦克风权限（RECORD_AUDIO）：用户未授予，请引导到系统设置开启后重试。"
        }
        val language = (args["language"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: "zh-CN"
        val prompt = (args["prompt"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        val maxSeconds = ((args["max_seconds"] as? Number)?.toInt() ?: 30).coerceIn(5, 60)
        val text = ToolSpeechBridge.recognize(ctx.appContext, language, prompt, maxSeconds)
        return if (text.isNullOrBlank()) {
            "没有获得语音识别结果（用户取消，或系统没有可用的语音识别服务）。不要伪造识别内容。"
        } else {
            "语音识别结果：$text"
        }
    }
}

object CaptureTools {
    fun all(): List<Tool> = listOf(
        CameraPhotoTool(),
        AudioRecordTool(),
        ScreenRecordTool(),
        SpeechRecognizeTool(),
    )
}
