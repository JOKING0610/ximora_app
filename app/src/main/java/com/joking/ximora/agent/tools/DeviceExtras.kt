package com.joking.ximora.agent.tools

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.AlarmClock
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.view.KeyEvent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.joking.ximora.R
import com.joking.ximora.agent.Tool
import com.joking.ximora.agent.ToolContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject



private fun argStr(args: Map<String, Any?>, key: String): String? =
    (args[key] as? String)?.trim()?.takeIf { it.isNotEmpty() }

private fun argInt(args: Map<String, Any?>, key: String): Int? = when (val v = args[key]) {
    is Number -> v.toInt()
    is String -> v.trim().toIntOrNull()
    else -> null
}

private fun argLong(args: Map<String, Any?>, key: String): Long? = when (val v = args[key]) {
    is Number -> v.toLong()
    is String -> v.trim().toLongOrNull()
    else -> null
}

private fun argBool(args: Map<String, Any?>, key: String, default: Boolean): Boolean =
    when (val v = args[key]) {
        is Boolean -> v
        is Number -> v.toInt() != 0
        is String -> when (v.trim().lowercase()) {
            "true", "1", "yes", "on" -> true
            "false", "0", "no", "off" -> false
            else -> default
        }
        else -> default
    }

private fun formatTime(millis: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(millis))


class DeviceControlTool : Tool {

    override val name: String = "device_control"

    override val description: String =
        "控制系统设置与硬件：音量读写（stream 选通道）、屏幕亮度读写、闪光灯开关、振动、文字朗读与停止、" +
            "媒体播放键、勿扰模式、自动旋转、息屏时间。action 指定动作，其余参数按动作使用。" +
            "亮度/旋转/息屏时间需要「修改系统设置」授权，勿扰需要勿扰访问权限；未授权时按返回的路径让用户开启，" +
            "不要反复重试。返回执行后的状态说明。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("action") {
                put("type", "string")
                put(
                    "description",
                    "动作：volume_get/volume_set/brightness_get/brightness_set/flashlight/vibrate/" +
                        "tts/tts_stop/media/dnd/rotation/screen_timeout",
                )
                put("enum", buildJsonArray {
                    listOf(
                        "volume_get", "volume_set", "brightness_get", "brightness_set", "flashlight",
                        "vibrate", "tts", "tts_stop", "media", "dnd", "rotation", "screen_timeout",
                    ).forEach { add(JsonPrimitive(it)) }
                })
            }
            putJsonObject("stream") {
                put("type", "string")
                put("description", "音量通道：music/ring/alarm/notification/voice，默认 music")
                put("enum", buildJsonArray {
                    listOf("music", "ring", "alarm", "notification", "voice").forEach { add(JsonPrimitive(it)) }
                })
            }
            putJsonObject("level") {
                put("type", "integer")
                put("description", "音量/亮度值：音量 0-100 或档位（>通道最大值时按百分比换算），亮度 0-100")
            }
            putJsonObject("on") {
                put("type", "boolean")
                put("description", "闪光灯是否打开；自动旋转是否开启（default true）")
            }
            putJsonObject("duration_ms") {
                put("type", "integer")
                put("description", "振动时长毫秒，默认 500，范围 50-5000")
            }
            putJsonObject("text") { put("type", "string"); put("description", "要朗读的文本（tts 必填）") }
            putJsonObject("language") { put("type", "string"); put("description", "朗读语言标签，默认 zh-CN") }
            putJsonObject("rate") { put("type", "number"); put("description", "朗读语速，默认 1.0，范围 0.1-3.0") }
            putJsonObject("command") {
                put("type", "string")
                put("description", "媒体命令：play/pause/next/prev/stop")
                put("enum", buildJsonArray {
                    listOf("play", "pause", "next", "prev", "stop").forEach { add(JsonPrimitive(it)) }
                })
            }
            putJsonObject("mode") {
                put("type", "string")
                put("description", "勿扰模式：off=完全静音/priority=仅优先/all=全部允许；省略则只查询当前状态")
                put("enum", buildJsonArray {
                    listOf("off", "priority", "all").forEach { add(JsonPrimitive(it)) }
                })
            }
            putJsonObject("seconds") { put("type", "integer"); put("description", "息屏时间秒数（0=永不）；省略则查询当前值") }
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val action = (args["action"] as? String)?.trim()?.lowercase().orEmpty()
        return try {
            ctx.checkCancelled()
            when (action) {
                "volume_get" -> volumeGet(args, ctx)
                "volume_set" -> volumeSet(args, ctx)
                "brightness_get" -> brightnessGet(ctx)
                "brightness_set" -> brightnessSet(args, ctx)
                "flashlight" -> flashlight(args, ctx)
                "vibrate" -> vibrate(args, ctx)
                "tts" -> speak(args, ctx)
                "tts_stop" -> stopSpeaking()
                "media" -> media(args, ctx)
                "dnd" -> dnd(args, ctx)
                "rotation" -> rotation(args, ctx)
                "screen_timeout" -> screenTimeout(args, ctx)
                else -> "不支持的动作「$action」：可选 volume_get / volume_set / brightness_get / " +
                    "brightness_set / flashlight / vibrate / tts / tts_stop / media / dnd / rotation / screen_timeout。"
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: SecurityException) {
            "操作被系统拒绝（缺少权限或当前系统限制）：${e.message ?: "未知原因"}"
        } catch (e: Exception) {
            "执行失败：${e.message ?: e.javaClass.simpleName}"
        }
    }

    private fun audioManager(ctx: ToolContext): AudioManager? =
        ctx.appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private fun streamOf(raw: String?): Int = when (raw?.lowercase()) {
        "ring" -> AudioManager.STREAM_RING
        "alarm" -> AudioManager.STREAM_ALARM
        "notification" -> AudioManager.STREAM_NOTIFICATION
        "voice" -> AudioManager.STREAM_VOICE_CALL
        else -> AudioManager.STREAM_MUSIC
    }

    private fun streamLabel(stream: Int): String = when (stream) {
        AudioManager.STREAM_RING -> "ring（铃声）"
        AudioManager.STREAM_ALARM -> "alarm（闹钟）"
        AudioManager.STREAM_NOTIFICATION -> "notification（通知）"
        AudioManager.STREAM_VOICE_CALL -> "voice（通话）"
        else -> "music（媒体）"
    }

    private fun volumeGet(args: Map<String, Any?>, ctx: ToolContext): String {
        val am = audioManager(ctx) ?: return "无法访问音频服务（AudioManager 不可用）。"
        val stream = streamOf(argStr(args, "stream"))
        val current = am.getStreamVolume(stream)
        val max = am.getStreamMaxVolume(stream)
        val percent = if (max > 0) current * 100 / max else 0
        return "【音量】${streamLabel(stream)}：$current/$max（$percent%）。可用 volume_set 调整。"
    }

    private fun volumeSet(args: Map<String, Any?>, ctx: ToolContext): String {
        val am = audioManager(ctx) ?: return "无法访问音频服务（AudioManager 不可用）。"
        val stream = streamOf(argStr(args, "stream"))
        val level = argInt(args, "level") ?: return "缺少音量值（level，0-100 或通道档位）。"
        val max = am.getStreamMaxVolume(stream)
        if (max <= 0) return "该通道不支持调节音量。"
        val index = if (level > max) {
            Math.round(level.coerceIn(0, 100) * max / 100f)
        } else {
            level.coerceIn(0, max)
        }
        am.setStreamVolume(stream, index, 0)
        val now = am.getStreamVolume(stream)
        val percent = now * 100 / max
        return "已设置音量 ${streamLabel(stream)}：$now/$max（$percent%）。"
    }

    private fun canWriteSystem(ctx: ToolContext): Boolean =
        Settings.System.canWrite(ctx.appContext)

    private val writeSettingsHint =
        "请打开 设置-修改系统设置 授权（应用需要「修改系统设置」权限才能修改亮度/旋转/息屏时间），授权后重试。"

    private fun brightnessGet(ctx: ToolContext): String {
        if (!canWriteSystem(ctx)) return "没有「修改系统设置」权限，无法读取/修改亮度。$writeSettingsHint"
        val cr = ctx.appContext.contentResolver
        val value = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, -1)
        if (value < 0) return "读取不到屏幕亮度（系统未提供该值）。"
        val mode = Settings.System.getInt(
            cr,
            Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC,
        )
        val percent = value * 100 / 255
        val auto = mode == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        return "【亮度】$value/255（$percent%），自动亮度：${if (auto) "开" else "关"}。"
    }

    private fun brightnessSet(args: Map<String, Any?>, ctx: ToolContext): String {
        if (!canWriteSystem(ctx)) return "没有「修改系统设置」权限，无法修改亮度。$writeSettingsHint"
        val level = argInt(args, "level") ?: return "缺少亮度值（level，0-100）。"
        val cr = ctx.appContext.contentResolver
        val value = level.coerceIn(0, 100) * 255 / 100
        val manual = Settings.System.putInt(
            cr,
            Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
        )
        val written = Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, value)
        return if (written) {
            "已设置屏幕亮度：$value/255（${level.coerceIn(0, 100)}%）${if (manual) "" else "（关闭自动亮度失败，亮度可能仍由系统自动调节）"}。"
        } else {
            "亮度写入失败：系统拒绝了修改，请检查「修改系统设置」授权。"
        }
    }

    private fun flashlight(args: Map<String, Any?>, ctx: ToolContext): String {
        val on = argBool(args, "on", true)
        val cm = ctx.appContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return "无法访问相机服务，不能控制闪光灯。"
        val ids = runCatching { cm.cameraIdList }.getOrElse {
            return "无法枚举摄像头：${it.message ?: "相机服务不可用"}"
        }
        var fallback: String? = null
        var backWithFlash: String? = null
        for (id in ids) {
            val chars = runCatching { cm.getCameraCharacteristics(id) }.getOrNull() ?: continue
            val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            if (!hasFlash) continue
            if (fallback == null) fallback = id
            val facing = chars.get(CameraCharacteristics.LENS_FACING)
            if (facing == CameraCharacteristics.LENS_FACING_BACK) {
                backWithFlash = id
                break
            }
        }
        val cameraId = backWithFlash ?: fallback
            ?: return "此设备没有可用闪光灯（未找到带 FLASH_INFO_AVAILABLE 的摄像头）。"
        return try {
            cm.setTorchMode(cameraId, on)
            if (on) "已打开闪光灯（摄像头 $cameraId）。" else "已关闭闪光灯（摄像头 $cameraId）。"
        } catch (e: SecurityException) {
            "闪光灯被系统拒绝：需要相机（CAMERA）权限，或该设备不允许第三方控制闪光灯。"
        } catch (e: Exception) {
            "闪光灯控制失败：${e.message ?: e.javaClass.simpleName}"
        }
    }

    @Suppress("DEPRECATION")
    private fun vibrate(args: Map<String, Any?>, ctx: ToolContext): String {
        if (ContextCompat.checkSelfPermission(ctx.appContext, Manifest.permission.VIBRATE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return "当前应用未获得振动权限（VIBRATE），无法振动。"
        }
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (ctx.appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
                ?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            ctx.appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator == null || !vibrator.hasVibrator()) return "此设备不支持振动。"
        val duration = (argLong(args, "duration_ms") ?: 500L).coerceIn(50L, 5_000L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            vibrator.vibrate(duration)
        }
        return "已振动 ${duration}ms。"
    }

    private suspend fun speak(args: Map<String, Any?>, ctx: ToolContext): String {
        val text = argStr(args, "text") ?: return "缺少要朗读的文本（text）。"
        val (engine, error) = TtsEngine.obtain(ctx.appContext)
        if (engine == null) return error ?: "语音合成不可用。"

        val tag = argStr(args, "language") ?: "zh-CN"
        var locale = runCatching { Locale.forLanguageTag(tag) }.getOrDefault(Locale.SIMPLIFIED_CHINESE)
        if (locale.language.isBlank()) locale = Locale.SIMPLIFIED_CHINESE
        val availability = runCatching { engine.isLanguageAvailable(locale) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        if (availability == TextToSpeech.LANG_MISSING_DATA || availability == TextToSpeech.LANG_NOT_SUPPORTED) {
            return "当前语音引擎不支持语言「$tag」：请在系统设置-语言与输入-文字转语音中安装对应语音数据，" +
                "或改用 language=zh-CN。"
        }
        val languageResult = engine.setLanguage(locale)
        if (languageResult == TextToSpeech.LANG_MISSING_DATA || languageResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            return "设置朗读语言「$tag」失败：该语言数据缺失或不受支持。"
        }
        val rate = ((args["rate"] as? Number)?.toFloat() ?: 1.0f).coerceIn(0.1f, 3.0f)
        engine.setSpeechRate(rate)
        val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "device_control_tts")
        return if (result == TextToSpeech.SUCCESS) {
            "已开始朗读（${locale.toLanguageTag()}，语速 $rate）：${text.take(30)}${if (text.length > 30) "…" else ""}" +
                "。要停止可用 tts_stop。"
        } else {
            "朗读失败：语音引擎拒绝合成（可能缺少语音数据或引擎正在初始化）。"
        }
    }

    private fun stopSpeaking(): String {
        val had = TtsEngine.hasEngine()
        TtsEngine.stop()
        return if (had) "已停止语音朗读。" else "当前没有正在朗读的语音。"
    }

    private fun media(args: Map<String, Any?>, ctx: ToolContext): String {
        val am = audioManager(ctx) ?: return "无法访问音频服务（AudioManager 不可用）。"
        val command = (argStr(args, "command") ?: "play").lowercase()
        val keyCode = when (command) {
            "play", "pause" -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "prev", "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "stop" -> KeyEvent.KEYCODE_MEDIA_STOP
            else -> return "不支持的媒体命令「$command」：可选 play / pause / next / prev / stop。"
        }
        return try {
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            "已发送媒体键「$command」。若播放器无响应，可能缺少通知使用权，或当前没有正在播放的媒体。"
        } catch (e: Exception) {
            "媒体控制失败：${e.message ?: e.javaClass.simpleName}。" +
                "可能是系统限制（部分设备需要通知使用权）或当前没有媒体会话。"
        }
    }

    private fun dnd(args: Map<String, Any?>, ctx: ToolContext): String {
        val nm = ctx.appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return "无法访问通知服务，不能控制勿扰模式。"
        if (!nm.isNotificationPolicyAccessGranted) {
            return "未授予「勿扰访问权限」：请让用户打开 设置-通知-勿扰访问权限（或系统设置搜索「勿扰」），" +
                "找到本应用并允许后重试。"
        }
        val mode = argStr(args, "mode")?.lowercase()
        if (mode == null) {
            val current = when (nm.currentInterruptionFilter) {
                NotificationManager.INTERRUPTION_FILTER_NONE -> "off（完全静音）"
                NotificationManager.INTERRUPTION_FILTER_PRIORITY -> "priority（仅优先）"
                else -> "all（全部允许）"
            }
            return "【勿扰模式】当前：$current。可用 mode=off/priority/all 修改。"
        }
        val filter = when (mode) {
            "off" -> NotificationManager.INTERRUPTION_FILTER_NONE
            "priority" -> NotificationManager.INTERRUPTION_FILTER_PRIORITY
            "all" -> NotificationManager.INTERRUPTION_FILTER_ALL
            else -> return "不支持的勿扰模式「$mode」：可选 off / priority / all。"
        }
        nm.setInterruptionFilter(filter)
        val label = when (nm.currentInterruptionFilter) {
            NotificationManager.INTERRUPTION_FILTER_NONE -> "off（完全静音）"
            NotificationManager.INTERRUPTION_FILTER_PRIORITY -> "priority（仅优先）"
            else -> "all（全部允许）"
        }
        return "已设置勿扰模式：$label。"
    }

    private fun rotation(args: Map<String, Any?>, ctx: ToolContext): String {
        if (!canWriteSystem(ctx)) return "没有「修改系统设置」权限，无法修改旋转设置。$writeSettingsHint"
        val on = argBool(args, "on", true)
        val written = Settings.System.putInt(
            ctx.appContext.contentResolver,
            Settings.System.ACCELEROMETER_ROTATION,
            if (on) 1 else 0,
        )
        return if (written) "已${if (on) "开启" else "关闭"}自动旋转（屏幕旋转锁定：${if (on) "否" else "是"}）。"
        else "旋转设置写入失败：系统拒绝了修改。"
    }

    private fun screenTimeout(args: Map<String, Any?>, ctx: ToolContext): String {
        if (!canWriteSystem(ctx)) return "没有「修改系统设置」权限，无法修改息屏时间。$writeSettingsHint"
        val cr = ctx.appContext.contentResolver
        val seconds = argLong(args, "seconds")
        if (seconds == null) {
            val current = Settings.System.getInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, -1)
            if (current < 0) return "读取不到当前息屏时间。"
            val sec = current / 1000
            return "【息屏时间】${if (sec >= 86_400) "永不" else "$sec 秒"}。可用 seconds 修改（0=永不）。"
        }
        val millis = if (seconds <= 0L) Int.MAX_VALUE.toLong() else seconds.coerceIn(5L, 86_400L) * 1000L
        val written = Settings.System.putInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, millis.toInt())
        return if (written) {
            "已设置息屏时间：${if (millis >= Int.MAX_VALUE) "永不" else "${millis / 1000} 秒"}。"
        } else {
            "息屏时间写入失败：系统拒绝了修改。"
        }
    }
}

private object TtsEngine {

    @Volatile
    private var engine: TextToSpeech? = null

    @Volatile
    private var initFailed = false

    fun hasEngine(): Boolean = engine != null

    suspend fun obtain(context: Context): Pair<TextToSpeech?, String?> {
        engine?.let { return it to null }
        if (initFailed) return null to "语音合成初始化失败：设备可能缺少可用的 TTS 引擎，请安装系统语音服务后重试。"

        val created = withContext(Dispatchers.Main) {
            val latch = CountDownLatch(1)
            val status = intArrayOf(TextToSpeech.ERROR)
            val tts = TextToSpeech(context.applicationContext) { s ->
                status[0] = s
                latch.countDown()
            }
            Triple(tts, latch, status)
        }
        val finished = withContext(Dispatchers.IO) { created.second.await(10, TimeUnit.SECONDS) }
        if (!finished || created.third[0] != TextToSpeech.SUCCESS) {
            initFailed = true
            runCatching { created.first.shutdown() }
            return null to if (!finished) {
                "语音合成初始化超时（TTS 引擎无响应）。"
            } else {
                "语音合成初始化失败（缺少可用的 TTS 引擎或语音数据）。"
            }
        }
        engine = created.first
        return created.first to null
    }

    fun stop() {
        runCatching { engine?.stop() }
    }
}


class LocationGetTool : Tool {

    override val name: String = "location_get"

    override val description: String =
        "获取设备位置：mode=last（默认，返回最近一次已知位置）或 current（单次实时定位，timeout_ms 最大 30000）；" +
            "high_accuracy=true 优先 GPS；want_address=true 反查地址。需要位置权限与系统定位开关，" +
            "未开启或超时会返回说明。返回经纬度、来源 provider、精度、时间与可选地址。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("mode") {
                put("type", "string")
                put("description", "last=最近已知位置（默认）；current=单次实时定位")
                put("enum", buildJsonArray { add(JsonPrimitive("last")); add(JsonPrimitive("current")) })
            }
            putJsonObject("timeout_ms") {
                put("type", "integer")
                put("description", "current 模式的最长等待毫秒，默认 10000，最大 30000")
            }
            putJsonObject("high_accuracy") {
                put("type", "boolean")
                put("description", "true 时优先使用 GPS（更准但更慢耗电）")
            }
            putJsonObject("want_address") {
                put("type", "boolean")
                put("description", "true 时反查地址（Geocoder，失败则只返回坐标）")
            }
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val mode = (argStr(args, "mode") ?: "last").lowercase()
        val timeoutMs = (argLong(args, "timeout_ms") ?: 10_000L).coerceIn(1_000L, 30_000L)
        val highAccuracy = argBool(args, "high_accuracy", false)
        val wantAddress = argBool(args, "want_address", false)
        return try {
            ctx.checkCancelled()
            val fine = ContextCompat.checkSelfPermission(ctx.appContext, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
            val coarse = ContextCompat.checkSelfPermission(ctx.appContext, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
            if (!fine && !coarse) {
                return "缺少定位权限：请让用户在系统设置中授予本应用「位置信息」权限（精确或大致位置）后重试。"
            }
            val lm = ctx.appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                ?: return "无法访问定位服务（LocationManager 不可用）。"
            if (!locationEnabled(lm)) {
                return "定位服务未开启：请让用户打开系统「位置信息」开关后重试。"
            }
            val providers = runCatching { lm.getProviders(true) }.getOrDefault(emptyList())
            val provider = pickProvider(providers, highAccuracy)
                ?: return "没有可用的定位提供者（GPS 与网络定位均不可用），请确认位置服务已开启且可用。"

            val location: Location = if (mode == "current") {
                requestSingle(lm, provider, timeoutMs)
                    ?: return "在 ${timeoutMs}ms 内未获取到位置（provider=$provider）。" +
                        "可尝试 high_accuracy=true、到室外等信号，或改用 mode=last。"
            } else {
                lastKnown(lm, providers)
                    ?: return "没有缓存的位置记录。请改用 mode=current 重新定位。"
            }

            val address = if (wantAddress) addressOf(ctx.appContext, location) else null
            buildString {
                append("【位置】纬度 ").append(String.format(Locale.US, "%.6f", location.latitude))
                append("，经度 ").append(String.format(Locale.US, "%.6f", location.longitude)).append('\n')
                append("来源：").append(location.provider ?: provider)
                append(" | 精度：").append(String.format(Locale.US, "%.0f", location.accuracy)).append(" 米")
                append(" | 时间：").append(formatTime(location.time))
                if (location.time > 0) {
                    val age = (System.currentTimeMillis() - location.time) / 60_000
                    append("（").append(if (age <= 0) "刚刚" else "约 $age 分钟前").append("）")
                }
                if (wantAddress) {
                    append('\n').append("地址：").append(address ?: "解析失败（Geocoder 不可用或无网络）")
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: SecurityException) {
            "定位被系统拒绝（缺少位置权限）：${e.message ?: "未知原因"}"
        } catch (e: Exception) {
            "定位失败：${e.message ?: e.javaClass.simpleName}"
        }
    }

    private fun locationEnabled(lm: LocationManager): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lm.isLocationEnabled
        } else {
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }
    } catch (e: Exception) {
        false
    }

    private fun pickProvider(providers: List<String>, highAccuracy: Boolean): String? {
        val gps = providers.contains(LocationManager.GPS_PROVIDER)
        val network = providers.contains(LocationManager.NETWORK_PROVIDER)
        return when {
            highAccuracy && gps -> LocationManager.GPS_PROVIDER
            !highAccuracy && network -> LocationManager.NETWORK_PROVIDER
            gps -> LocationManager.GPS_PROVIDER
            network -> LocationManager.NETWORK_PROVIDER
            else -> providers.firstOrNull()
        }
    }

    private fun lastKnown(lm: LocationManager, providers: List<String>): Location? {
        var best: Location? = null
        for (p in providers) {
            val location = runCatching { lm.getLastKnownLocation(p) }.getOrNull() ?: continue
            val current = best
            if (current == null || location.time > current.time) best = location
        }
        return best
    }

    @Suppress("DEPRECATION", "MissingPermission")
    private suspend fun requestSingle(lm: LocationManager, provider: String, timeoutMs: Long): Location? {
        var listener: LocationListener? = null
        return try {
            withTimeoutOrNull(timeoutMs) {
                suspendCancellableCoroutine<Location?> { cont: CancellableContinuation<Location?> ->
                    val done = AtomicBoolean(false)
                    val l = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            if (done.compareAndSet(false, true)) {
                                runCatching { lm.removeUpdates(this) }
                                if (cont.isActive) cont.resume(location)
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

                        override fun onProviderEnabled(provider: String) {}

                        override fun onProviderDisabled(provider: String) {}
                    }
                    listener = l
                    cont.invokeOnCancellation { runCatching { lm.removeUpdates(l) } }
                    try {
                        lm.requestSingleUpdate(provider, l, Looper.getMainLooper())
                    } catch (e: Exception) {
                        if (done.compareAndSet(false, true) && cont.isActive) cont.resume(null)
                    }
                }
            }
        } finally {
            listener?.let { runCatching { lm.removeUpdates(it) } }
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun addressOf(context: Context, location: Location): String? = try {
        if (!Geocoder.isPresent()) {
            null
        } else {
            val geocoder = Geocoder(context, Locale.getDefault())
            val addresses: List<Address> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                withTimeoutOrNull(5_000) {
                    suspendCancellableCoroutine<List<Address>> { cont ->
                        try {
                            geocoder.getFromLocation(
                                location.latitude,
                                location.longitude,
                                1,
                                Geocoder.GeocodeListener { result ->
                                    if (cont.isActive) cont.resume(result ?: emptyList())
                                },
                            )
                        } catch (e: Exception) {
                            if (cont.isActive) cont.resume(emptyList())
                        }
                    }
                } ?: emptyList()
            } else {
                withContext(Dispatchers.IO) {
                    geocoder.getFromLocation(location.latitude, location.longitude, 1) ?: emptyList()
                }
            }
            addresses.firstOrNull()?.let { formatAddress(it) }
        }
    } catch (e: Exception) {
        null
    }

    private fun formatAddress(address: Address): String {
        val line = address.getAddressLine(0)
        if (!line.isNullOrBlank()) return line
        val parts = listOfNotNull(
            address.countryName,
            address.adminArea,
            address.locality,
            address.subLocality,
            address.thoroughfare,
            address.subThoroughfare,
        ).filter { it.isNotBlank() }
        return parts.joinToString("").ifBlank { address.toString() }
    }
}


class AlarmSetTool : Tool {

    override val name: String = "alarm_set"

    override val description: String =
        "通过系统闹钟应用创建闹钟：hour（0-23）、minute（0-59）、label 标签、days 重复日" +
            "（1=周一…7=周日，不传则仅一次）、vibrate 是否振动（默认 true）。" +
            "会打开系统闹钟界面并由用户确认保存；没有时钟应用时返回说明。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("hour") { put("type", "integer"); put("description", "小时，0-23（24 小时制）") }
            putJsonObject("minute") { put("type", "integer"); put("description", "分钟，0-59") }
            putJsonObject("label") { put("type", "string"); put("description", "闹钟标签，如「起床」") }
            putJsonObject("days") {
                put("type", "array")
                put("description", "重复日：1=周一 … 7=周日；不传表示只响一次")
                putJsonObject("items") { put("type", "integer") }
            }
            putJsonObject("vibrate") { put("type", "boolean"); put("description", "是否振动，默认 true") }
        }
        put("required", buildJsonArray { add(JsonPrimitive("hour")); add(JsonPrimitive("minute")) })
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        return try {
            ctx.checkCancelled()
            val hour = argInt(args, "hour") ?: return "缺少小时（hour，0-23）。"
            val minute = argInt(args, "minute") ?: return "缺少分钟（minute，0-59）。"
            if (hour !in 0..23) return "小时 $hour 超出范围：应为 0-23。"
            if (minute !in 0..59) return "分钟 $minute 超出范围：应为 0-59。"
            val label = argStr(args, "label") ?: "星梦(Ximora)闹钟"
            val vibrate = argBool(args, "vibrate", true)
            val days = (args["days"] as? List<*>)
                ?.mapNotNull { item ->
                    (item as? Number)?.toInt() ?: (item as? String)?.trim()?.toIntOrNull()
                }
                ?.filter { it in 1..7 }
                ?.distinct()
                ?.sorted()
                .orEmpty()

            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour)
                putExtra(AlarmClock.EXTRA_MINUTES, minute)
                putExtra(AlarmClock.EXTRA_MESSAGE, label)
                putExtra(AlarmClock.EXTRA_VIBRATE, vibrate)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (days.isNotEmpty()) {
                    putExtra(
                        AlarmClock.EXTRA_DAYS,
                        ArrayList(days.map { if (it == 7) Calendar.SUNDAY else it + 1 }),
                    )
                }
            }

            val resolved = ctx.appContext.packageManager
                .resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            if (resolved == null) {
                return "没有找到系统闹钟应用，无法创建闹钟：请提示用户安装或启用时钟应用后重试。"
            }
            try {
                ctx.appContext.startActivity(intent)
            } catch (e: ActivityNotFoundException) {
                return "没有可用的系统闹钟应用（ActivityNotFound）：请提示用户安装时钟应用。"
            }

            val time = String.format(Locale.US, "%02d:%02d", hour, minute)
            val repeat = if (days.isEmpty()) {
                "仅一次"
            } else {
                val names = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
                "重复：" + days.joinToString("、") { names[it - 1] }
            }
            "已打开系统闹钟：$time「$label」，$repeat，振动${if (vibrate) "开" else "关"}。" +
                "请在系统闹钟界面确认保存（部分系统会直接创建）。"
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: SecurityException) {
            "创建闹钟被系统拒绝：${e.message ?: "缺少权限"}"
        } catch (e: Exception) {
            "创建闹钟失败：${e.message ?: e.javaClass.simpleName}"
        }
    }
}


class NotificationSendTool : Tool {

    override val name: String = "notification_send"

    override val description: String =
        "发送一条本地通知提醒用户：title 标题、text 内容、silent 是否静默（默认 false）。" +
            "用于告知结果或提醒；需要通知权限（未授权时返回开启路径），通知渠道固定为 agent_messages。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("title") { put("type", "string"); put("description", "通知标题，默认「星梦(Ximora)」") }
            putJsonObject("text") { put("type", "string"); put("description", "通知正文") }
            putJsonObject("silent") { put("type", "boolean"); put("description", "true 时不发出声音/振动，默认 false") }
        }
        put("required", buildJsonArray { add(JsonPrimitive("text")) })
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        return try {
            ctx.checkCancelled()
            val title = argStr(args, "title") ?: "星梦(Ximora)"
            val text = argStr(args, "text") ?: return "缺少通知内容（text）。"
            val silent = argBool(args, "silent", false)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(ctx.appContext, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return "缺少通知权限（POST_NOTIFICATIONS）：请让用户在 系统设置-应用-通知 中允许本应用发送通知后重试。"
            }
            val manager = ctx.appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return "无法访问通知服务（NotificationManager 不可用）。"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Agent 消息", NotificationManager.IMPORTANCE_DEFAULT).apply {
                        description = "星梦(Ximora) Agent 发送的本地通知"
                    },
                )
            }
            if (!NotificationManagerCompat.from(ctx.appContext).areNotificationsEnabled()) {
                return "系统已关闭本应用的通知：请让用户在系统设置中开启通知权限后重试。"
            }

            val notification = NotificationCompat.Builder(ctx.appContext, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_app_icon)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setPriority(if (silent) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_DEFAULT)
                .setSilent(silent)
                .build()
            val id = (System.currentTimeMillis() and 0x7FFF_FFFF).toInt()
            NotificationManagerCompat.from(ctx.appContext).notify(id, notification)
            "已发送通知：「$title」$text${if (silent) "（静默）" else ""}。"
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: SecurityException) {
            "发送通知被系统拒绝：${e.message ?: "缺少通知权限"}"
        } catch (e: Exception) {
            "发送通知失败：${e.message ?: e.javaClass.simpleName}"
        }
    }

    private companion object {
        const val CHANNEL_ID = "agent_messages"
    }
}


class AppManageTool : Tool {

    override val name: String = "app"

    override val description: String =
        "管理应用：action=info 查看应用名、版本名、versionCode、targetSdk、安装时间与是否系统应用；" +
            "install 安装工作区内的 APK（path）；uninstall 打开卸载确认（package）；" +
            "open_settings 打开应用详情设置。安装/卸载由系统界面与用户确认完成；包名需合法。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("action") {
                put("type", "string")
                put("description", "info=应用信息；install=安装工作区 APK；uninstall=卸载；open_settings=应用详情")
                put("enum", buildJsonArray {
                    listOf("info", "install", "uninstall", "open_settings").forEach { add(JsonPrimitive(it)) }
                })
            }
            putJsonObject("package") { put("type", "string"); put("description", "应用包名，如 com.tencent.mm") }
            putJsonObject("path") { put("type", "string"); put("description", "工作区内的 APK 路径（install 用）") }
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val action = (argStr(args, "action") ?: "info").lowercase()
        return try {
            ctx.checkCancelled()
            when (action) {
                "info" -> info(args, ctx)
                "install" -> install(args, ctx)
                "uninstall" -> uninstall(args, ctx)
                "open_settings" -> openSettings(args, ctx)
                else -> "不支持的动作「$action」：可选 info / install / uninstall / open_settings。"
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: SecurityException) {
            "操作被系统拒绝：${e.message ?: "缺少权限"}"
        } catch (e: Exception) {
            "执行失败：${e.message ?: e.javaClass.simpleName}"
        }
    }

    private fun requirePackage(args: Map<String, Any?>): Pair<String?, String?> {
        val raw = argStr(args, "package")
            ?: return null to "缺少包名（package），例如 com.tencent.mm。"
        if (!PACKAGE_REGEX.matches(raw)) return null to "包名格式不正确：$raw（应形如 com.example.app）。"
        return raw to null
    }

    @Suppress("DEPRECATION")
    private fun info(args: Map<String, Any?>, ctx: ToolContext): String {
        val (pkg, error) = requirePackage(args)
        if (pkg == null) return error!!
        val pm = ctx.appContext.packageManager
        val packageInfo = try {
            pm.getPackageInfo(pkg, 0)
        } catch (e: PackageManager.NameNotFoundException) {
            return "未安装：$pkg"
        }
        val appInfo: ApplicationInfo = packageInfo.applicationInfo ?: return "读取应用信息失败：$pkg"
        val label = runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrDefault(pkg)
        val versionName = packageInfo.versionName ?: "未知"
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.longVersionCode
        } else {
            packageInfo.versionCode.toLong()
        }
        val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        return buildString {
            append("【应用信息】").append(label).append('\n')
            append("包名：").append(pkg).append('\n')
            append("版本：").append(versionName).append("（versionCode ").append(versionCode).append("）\n")
            append("targetSdk：").append(appInfo.targetSdkVersion).append('\n')
            append("安装时间：").append(formatTime(packageInfo.firstInstallTime)).append('\n')
            append("系统应用：").append(if (isSystem) "是" else "否")
        }
    }

    private suspend fun install(args: Map<String, Any?>, ctx: ToolContext): String {
        val raw = argStr(args, "path") ?: return "缺少 APK 路径（path，需位于当前会话工作区内）。"
        val workspace = AgentWorkspace.dirFor(ctx.appContext, ctx.sessionId) ?: return AgentWorkspace.MISSING_HINT
        val file = AgentWorkspace.resolveToolPath(workspace, raw)
            ?: return "APK 路径必须位于当前会话工作区内：$raw"
        if (!file.isFile) return "APK 文件不存在：${file.absolutePath}"
        if (!file.name.lowercase().endsWith(".apk")) return "不是 APK 文件：${file.name}"

        val uri = try {
            withContext(Dispatchers.IO) { providerUriFor(ctx.appContext, file) }
        } catch (e: Exception) {
            return "无法向安装器提供 APK 文件：${e.message ?: e.javaClass.simpleName}"
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri("apk", uri)
        }
        return try {
            ctx.appContext.startActivity(intent)
            val needUnknownSource = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !ctx.appContext.packageManager.canRequestPackageInstalls()
            "已打开系统安装器：${file.name}（${file.length() / 1024} KB）。请在系统界面确认安装。" +
                if (needUnknownSource) {
                    "（系统可能要求先允许安装未知应用：设置-应用-特殊权限-安装未知应用）"
                } else {
                    ""
                }
        } catch (e: ActivityNotFoundException) {
            "没有可用的安装器：请提示用户用系统文件管理器打开并安装 ${file.absolutePath}。"
        }
    }

    private fun providerUriFor(context: Context, file: File): Uri {
        val authority = "${context.packageName}.fileprovider"
        return try {
            FileProvider.getUriForFile(context, authority, file)
        } catch (e: IllegalArgumentException) {
            val cacheDir = File(context.cacheDir, "install").apply { mkdirs() }
            val copy = File(cacheDir, file.name)
            file.copyTo(copy, overwrite = true)
            FileProvider.getUriForFile(context, authority, copy)
        }
    }

    private fun uninstall(args: Map<String, Any?>, ctx: ToolContext): String {
        val (pkg, error) = requirePackage(args)
        if (pkg == null) return error!!
        try {
            ctx.appContext.packageManager.getPackageInfo(pkg, 0)
        } catch (e: PackageManager.NameNotFoundException) {
            return "未安装：$pkg"
        }
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            ctx.appContext.startActivity(intent)
            "已打开卸载确认：$pkg，请在系统界面确认卸载。"
        } catch (e: ActivityNotFoundException) {
            "没有可用的卸载界面：请提示用户在 系统设置-应用 中手动卸载 $pkg。"
        }
    }

    private fun openSettings(args: Map<String, Any?>, ctx: ToolContext): String {
        val (pkg, error) = requirePackage(args)
        if (pkg == null) return error!!
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            ctx.appContext.startActivity(intent)
            "已打开应用设置页：$pkg。"
        } catch (e: ActivityNotFoundException) {
            "无法打开应用设置页（$pkg）：系统设置组件不可用。"
        }
    }

    private companion object {
        val PACKAGE_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")
    }
}

object DeviceExtras {
    fun all(): List<Tool> = listOf(
        DeviceControlTool(),
        LocationGetTool(),
        AlarmSetTool(),
        NotificationSendTool(),
        AppManageTool(),
    )
}
