package com.joking.jstudio_app.speech

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import androidx.core.content.ContextCompat
import com.joking.jstudio_app.offline.SpeechModelManager
import com.joking.jstudio_app.offline.SpeechModelTier
import com.joking.jstudio_app.util.FileLogger
import com.k2fsa.sherpa.onnx.EndpointConfig
import com.k2fsa.sherpa.onnx.EndpointRule
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineZipformer2CtcModelConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.sqrt

sealed interface SpeechInputState {
    data object Idle : SpeechInputState
    data object Preparing : SpeechInputState
    data class Listening(val text: String) : SpeechInputState
    data class Unavailable(val message: String) : SpeechInputState
    data class Error(val message: String) : SpeechInputState
}

class OfflineSpeechInput(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<SpeechInputState>(SpeechInputState.Idle)
    val state: StateFlow<SpeechInputState> = _state.asStateFlow()

    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level.asStateFlow()

    private var job: Job? = null

    companion object {
        private const val SAMPLE_RATE = 16000
        private const val READ_MS = 100
        private const val LEVEL_GAIN = 7f
        private const val LEVEL_RELEASE = 0.62f
        private const val VAD_MIN_RMS = 0.004f
        private const val VAD_PREROLL_FRAMES = 3
        private const val NOISE_FLOOR_INIT = 0.003f
        private const val VAD_HOLD_MS = 800
    }

    fun start() {
        if (job?.isActive == true) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            _state.value = SpeechInputState.Error("缺少麦克风权限：请在系统设置中允许录音后重试。")
            return
        }
        _level.value = 0f
        job = scope.launch { runRecognition() }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    fun release() {
        stop()
        scope.cancel()
    }

    private suspend fun runRecognition() {
        _state.value = SpeechInputState.Preparing
        SpeechRecognizerCache.sessionOpen()
        try {
            runRecognitionSession()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            _state.value = SpeechInputState.Error("语音识别失败：${e.message ?: e.javaClass.simpleName}")
        } finally {
            SpeechRecognizerCache.sessionClose()
        }
    }

    private suspend fun runRecognitionSession() {
        _state.value = SpeechInputState.Preparing
        val recognizer = when (val result = SpeechRecognizerCache.acquire(context)) {
            is SpeechRecognizerCache.Result.Ready -> result.recognizer
            is SpeechRecognizerCache.Result.Missing -> {
                _state.value = SpeechInputState.Unavailable(result.message)
                return
            }
        }

        var stream: OnlineStream? = null
        var record: AudioRecord? = null
        var aec: AcousticEchoCanceler? = null
        var ns: NoiseSuppressor? = null
        var guardConfirmed = false
        try {
            val input = recognizer.createStream()
            stream = input

            val minBuffer = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(SAMPLE_RATE / 2)
            val recorder = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuffer,
            )
            record = recorder
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                _state.value = SpeechInputState.Error("麦克风初始化失败：设备可能正在被其他应用占用。")
                return
            }
            recorder.startRecording()
            aec = runCatching {
                if (AcousticEchoCanceler.isAvailable()) {
                    AcousticEchoCanceler.create(recorder.audioSessionId)?.apply { enabled = true }
                } else null
            }.getOrNull()
            ns = runCatching {
                if (NoiseSuppressor.isAvailable()) {
                    NoiseSuppressor.create(recorder.audioSessionId)?.apply { enabled = true }
                } else null
            }.getOrNull()
            _state.value = SpeechInputState.Listening("")

            val chunk = ShortArray(SAMPLE_RATE * READ_MS / 1000)
            val floats = FloatArray(chunk.size)
            val committed = StringBuilder()
            val preRoll = ArrayDeque<FloatArray>()
            val highPass = HighPassFilter(SAMPLE_RATE, 80f)
            var piece = ""
            var lastText = ""
            var silenceMs = 0
            var inSpeech = false
            var noiseFloor = NOISE_FLOOR_INIT

            fun feed(samples: FloatArray) {
                input.acceptWaveform(samples, SAMPLE_RATE)
                while (recognizer.isReady(input)) recognizer.decode(input)
            }

            while (currentCoroutineContext().isActive) {
                val read = recorder.read(chunk, 0, chunk.size)
                if (read < 0) throw MicReadException(readErrorMessage(read))
                if (read == 0) continue
                var energy = 0f
                for (i in 0 until read) {
                    val sample = highPass.process(chunk[i] / 32768f)
                    floats[i] = sample
                    energy += sample * sample
                }
                val rms = sqrt(energy / read)
                updateLevel(rms)

                val enter = maxOf(noiseFloor * 3.5f, VAD_MIN_RMS)
                val voiced = rms > if (inSpeech) enter * 0.6f else enter
                if (voiced) {
                    silenceMs = 0
                    if (!inSpeech) {
                        inSpeech = true
                        while (preRoll.isNotEmpty()) feed(preRoll.removeFirst())
                    }
                } else {
                    silenceMs += READ_MS
                    if (inSpeech && silenceMs > VAD_HOLD_MS) inSpeech = false
                    val idle = committed.isEmpty() && piece.isEmpty()
                    if (!inSpeech && idle) noiseFloor = noiseFloor * 0.95f + rms * 0.05f
                }

                val frame = floats.copyOf(read)
                val hasText = committed.isNotEmpty() || piece.isNotEmpty()
                if (voiced || inSpeech || hasText) {
                    feed(frame)
                    piece = recognizer.getResult(input).text.orEmpty()
                    if (recognizer.isEndpoint(input)) {
                        appendPiece(committed, piece)
                        recognizer.reset(input)
                        piece = ""
                    }
                    if (!guardConfirmed) {
                        guardConfirmed = true
                        SpeechRecognizerCache.clearPendingGuard(context)
                    }
                    val text = committed.toString() + piece
                    if (text != lastText) {
                        lastText = text
                        _state.value = SpeechInputState.Listening(text)
                    }
                } else {
                    preRoll.addLast(frame)
                    if (preRoll.size > VAD_PREROLL_FRAMES) preRoll.removeFirst()
                }
            }
        } catch (e: MicReadException) {
            _state.value = SpeechInputState.Error(e.message ?: "麦克风读取失败。")
        } catch (e: SecurityException) {
            _state.value = SpeechInputState.Error("麦克风权限被拒绝：请在系统设置中允许录音。")
        } catch (e: Exception) {
            _state.value = SpeechInputState.Error("语音识别失败：${e.message ?: e.javaClass.simpleName}")
        } finally {
            if (!guardConfirmed) {
                SpeechRecognizerCache.clearPendingGuard(context)
            }
            _level.value = 0f
            runCatching { aec?.release() }
            runCatching { ns?.release() }
            runCatching { record?.stop() }
            runCatching { record?.release() }
            runCatching { stream?.release() }
        }
    }

    private fun updateLevel(rms: Float) {
        val target = (rms * LEVEL_GAIN).coerceIn(0f, 1f)
        val current = _level.value
        _level.value = if (target >= current) target else current * LEVEL_RELEASE
    }

    private fun appendPiece(builder: StringBuilder, piece: String) {
        val text = piece.trim()
        if (text.isEmpty()) return
        val left = builder.lastOrNull()
        val right = text.first()
        if (left != null && left.code < 128 && left.isLetterOrDigit() &&
            right.code < 128 && right.isLetterOrDigit()
        ) {
            builder.append(' ')
        }
        builder.append(text)
    }

    private fun readErrorMessage(code: Int): String = when (code) {
        AudioRecord.ERROR_DEAD_OBJECT -> "麦克风连接已断开，请重新打开语音输入。"
        AudioRecord.ERROR_INVALID_OPERATION -> "麦克风读取失败：设备可能被其他应用占用，请稍后重试。"
        AudioRecord.ERROR_BAD_VALUE -> "麦克风参数异常，无法读取音频。"
        else -> "麦克风读取失败（错误码 $code），请重新打开语音输入。"
    }

    private class MicReadException(message: String) : Exception(message)
}

private class HighPassFilter(sampleRate: Int, cutoffHz: Float) {
    private val alpha: Float
    private var prevIn = 0f
    private var prevOut = 0f

    init {
        val dt = 1f / sampleRate
        val rc = 1f / (2f * Math.PI.toFloat() * cutoffHz)
        alpha = rc / (rc + dt)
    }

    fun process(x: Float): Float {
        val y = alpha * (prevOut + x - prevIn)
        prevIn = x
        prevOut = y
        return y
    }
}

internal fun buildRecognizerConfig(
    modelPath: String,
    tokensPath: String,
): OnlineRecognizerConfig = OnlineRecognizerConfig(
    featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80),
    modelConfig = OnlineModelConfig(
        zipformer2Ctc = OnlineZipformer2CtcModelConfig(model = modelPath),
        tokens = tokensPath,
        numThreads = 2,
        provider = "cpu",
    ),
    decodingMethod = "greedy_search",
    endpointConfig = EndpointConfig(
        rule1 = EndpointRule(false, 2.4f, 0f),
        rule2 = EndpointRule(true, 0.8f, 0f),
        rule3 = EndpointRule(false, 0f, 20f),
    ),
    enableEndpoint = true,
)

internal object SpeechRecognizerCache {

    sealed interface Result {
        data class Ready(val recognizer: OnlineRecognizer) : Result
        data class Missing(val message: String) : Result
    }

    private class Entry(val key: String, val recognizer: OnlineRecognizer)

    private const val GUARD_PREFS = "speech_model_guard"
    private const val KEY_PENDING_TIER = "pending_tier"
    private const val KEY_PENDING_KEY = "pending_key"
    private const val KEY_DISABLED_PREFIX = "disabled_"
    private const val KEY_GUARD_VERSION = "guard_app_version"

    private val mutex = Mutex()

    @Volatile
    private var entry: Entry? = null

    private val _preloaded = MutableStateFlow(false)
    val preloaded: StateFlow<Boolean> = _preloaded.asStateFlow()
    val isPreloaded: Boolean get() = _preloaded.value

    private fun fitsInMemory(context: Context, model: File): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return true
        val info = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        if (am.isLowRamDevice && model.length() > 80L * 1024 * 1024) return false
        val need = model.length() * 3 + 300L * 1024 * 1024
        return info.availMem >= need
    }

    private fun findModelFile(dir: File): File? {
        val files = dir.walkTopDown().filter { it.isFile && it.name.endsWith(".onnx") }.toList()
        return files.firstOrNull { it.name.contains("int8") } ?: files.firstOrNull()
    }

    private fun disabledKey(tier: SpeechModelTier) = KEY_DISABLED_PREFIX + tier.id

    private fun tierLabel(tier: SpeechModelTier) = "标准"

    suspend fun acquire(context: Context): Result = mutex.withLock {
        acquireLocked(context, validate = false)
    }

    suspend fun preload(context: Context): Boolean {
        if (isPreloaded && entry != null) return true
        return mutex.withLock {
            acquireLocked(context, validate = true) is Result.Ready
        }
    }

    private suspend fun acquireLocked(context: Context, validate: Boolean): Result {
        val prefs = context.getSharedPreferences(GUARD_PREFS, Context.MODE_PRIVATE)
        val versionCode = runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionCode.toLong()
        }.getOrDefault(0L)
        val guardedVersion = prefs.getLong(KEY_GUARD_VERSION, 0L)
        if (guardedVersion != versionCode) {
            prefs.edit()
                .remove(KEY_PENDING_TIER)
                .remove(KEY_PENDING_KEY)
                .let { editor ->
                    SpeechModelTier.entries.fold(editor) { acc, tier -> acc.remove(disabledKey(tier)) }
                }
                .putLong(KEY_GUARD_VERSION, versionCode)
                .apply()
            if (guardedVersion != 0L) {
                FileLogger.log("speech", "应用版本变更（$guardedVersion → $versionCode），已清空语音模型禁用标记")
            }
        }
        val pendingTier = prefs.getString(KEY_PENDING_TIER, null)
        val pendingKey = prefs.getString(KEY_PENDING_KEY, null)
        if (pendingTier != null && pendingKey != null) {
            prefs.edit().remove(KEY_PENDING_TIER).remove(KEY_PENDING_KEY).apply()
            SpeechModelTier.entries.firstOrNull { it.id == pendingTier }?.let { tier ->
                prefs.edit().putString(disabledKey(tier), pendingKey).apply()
                FileLogger.log("speech", "「${tierLabel(tier)}」档上次加载时进程异常退出，已自动停用")
            }
        }

        var lastError: String? = null
        for (tier in listOf(SpeechModelTier.STANDARD)) {
            val modelDir = SpeechModelManager.modelDir(context, tier)
            if (modelDir == null) continue
            val model = findModelFile(modelDir)
            val tokens = File(modelDir, "tokens.txt").takeIf { it.isFile }
                ?: findFile(modelDir, "tokens.txt")
            if (model == null || tokens == null) {
                lastError = "「${tierLabel(tier)}」语音模型不完整：需要 *.onnx 与 tokens.txt"
                continue
            }
            if (findFile(modelDir, "joiner") != null) {
                lastError = "「${tierLabel(tier)}」是 transducer 模型，当前仅支持 CTC 模型"
                continue
            }
            val key = "${model.absolutePath}|${model.length()}|${model.lastModified()}|${tokens.length()}"
            if (prefs.getString(disabledKey(tier), null) == key) {
                lastError = "「${tierLabel(tier)}」模型此前加载异常已停用，请重新导入该模型"
                continue
            }
            entry?.takeIf { it.key == key }?.let {
                if (!validate) writePending(prefs, tier.id, key)
                _preloaded.value = true
                return Result.Ready(it.recognizer)
            }
            if (!fitsInMemory(context, model)) {
                lastError = "「${tierLabel(tier)}」模型较大，当前可用内存不足"
                FileLogger.log("speech", "跳过${tierLabel(tier)}档：可用内存不足")
                continue
            }

            entry?.recognizer?.let { retire(it) }
            entry = null
            val config = buildRecognizerConfig(
                modelPath = model.absolutePath,
                tokensPath = tokens.absolutePath,
            )
            writePending(prefs, tier.id, key)
            val recognizer = try {
                withContext(NonCancellable + Dispatchers.IO) {
                    OnlineRecognizer(assetManager = null, config = config)
                }
            } catch (e: CancellationException) {
                clearPending(prefs)
                throw e
            } catch (e: Throwable) {
                clearPending(prefs)
                prefs.edit().putString(disabledKey(tier), key).apply()
                FileLogger.log(
                    "speech",
                    "${tierLabel(tier)}语音模型加载失败：${e.javaClass.simpleName}: ${e.message ?: ""}",
                )
                lastError = "「${tierLabel(tier)}」模型加载失败（${e.javaClass.simpleName}）"
                continue
            }
            entry = Entry(key, recognizer)
            if (validate) {
                val ok = try {
                    withContext(Dispatchers.IO) { validateRecognizer(recognizer) }
                    true
                } catch (e: CancellationException) {
                    clearPending(prefs)
                    entry = null
                    retire(recognizer)
                    throw e
                } catch (e: Throwable) {
                    FileLogger.log(
                        "speech",
                        "语音模型预热校验失败：${e.javaClass.simpleName}: ${e.message ?: ""}",
                    )
                    false
                }
                clearPending(prefs)
                if (!ok) {
                    entry = null
                    retire(recognizer)
                    _preloaded.value = false
                    return Result.Missing("语音模型预热校验未通过，请重试或重新导入模型。")
                }
                _preloaded.value = true
                FileLogger.log("speech", "语音模型预热完成，语音输入点击即可使用")
            }
            return Result.Ready(recognizer)
        }
        _preloaded.value = false
        return Result.Missing(
            lastError?.let { "$it。请到「设置 → 离线模型」重新导入官方 CTC 中文模型。" }
                ?: "未导入语音模型：请到「设置 → 离线模型」下载或导入语音模型后再试。",
        )
    }

    private fun validateRecognizer(recognizer: OnlineRecognizer) {
        val stream = recognizer.createStream()
        try {
            val silence = FloatArray(1600)
            stream.acceptWaveform(silence, 16000)
            while (recognizer.isReady(stream)) recognizer.decode(stream)
            recognizer.getResult(stream)
        } finally {
            runCatching { stream.release() }
        }
    }

    fun invalidate() {
        _preloaded.value = false
        val old = entry ?: return
        entry = null
        retire(old.recognizer)
    }


    private val sessionLock = Any()
    private var sessions = 0
    private val graveyard = mutableListOf<OnlineRecognizer>()

    fun sessionOpen() {
        synchronized(sessionLock) { sessions++ }
    }

    fun sessionClose() {
        val toRelease = synchronized(sessionLock) {
            sessions = (sessions - 1).coerceAtLeast(0)
            if (sessions == 0 && graveyard.isNotEmpty()) {
                val old = graveyard.toList()
                graveyard.clear()
                old
            } else {
                emptyList()
            }
        }
        toRelease.forEach { runCatching { it.release() } }
    }

    private fun retire(recognizer: OnlineRecognizer) {
        val releaseNow = synchronized(sessionLock) {
            if (sessions == 0) {
                true
            } else {
                graveyard.add(recognizer)
                false
            }
        }
        if (releaseNow) runCatching { recognizer.release() }
    }


    private fun writePending(prefs: SharedPreferences, tierId: String, key: String) {
        prefs.edit()
            .putString(KEY_PENDING_TIER, tierId)
            .putString(KEY_PENDING_KEY, key)
            .commit()
    }

    private fun clearPending(prefs: SharedPreferences) {
        prefs.edit().remove(KEY_PENDING_TIER).remove(KEY_PENDING_KEY).commit()
    }

    suspend fun clearPendingGuard(context: Context) = withContext(NonCancellable) {
        mutex.withLock {
            clearPending(context.getSharedPreferences(GUARD_PREFS, Context.MODE_PRIVATE))
        }
    }

    private fun findFile(root: File, suffix: String): File? =
        root.walkTopDown().firstOrNull { it.isFile && it.name.endsWith(suffix) }
}
