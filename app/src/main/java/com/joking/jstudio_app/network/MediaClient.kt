package com.joking.jstudio_app.network

import android.util.Base64
import com.joking.jstudio_app.data.ModelEndpointPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class MediaHttpException(val status: Int, message: String) : IOException(message)

data class MediaImageData(val bytes: ByteArray, val revisedPrompt: String?)

data class MediaImageBatch(val images: List<MediaImageData>, val costCny: String?)

data class MediaSpeechResult(
    val bytes: ByteArray,
    val format: String,
    val finalText: String? = null,
    val costCny: String? = null,
)

data class MediaVideoTask(
    val id: String,
    val status: String,
    val progress: Int,
    val error: String?,
    val url: String? = null,
)

class MediaClient(
    private val baseUrl: String,
    private val apiKey: String,
    private val model: String,
    private val httpClient: OkHttpClient = defaultClient(baseUrl),
) {

    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private const val VIDEO_POLL_INTERVAL_MS = 5_000L

        private val clients = ConcurrentHashMap<String, OkHttpClient>()

        fun defaultClient(baseUrl: String = ""): OkHttpClient = clients.getOrPut(baseUrl) {
            OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .retryOnConnectionFailure(false)
                .build()
        }
    }

    private val json = Json { ignoreUnknownKeys = true }

    private fun apiBase(): String? =
        ModelEndpointPolicy.apiRoot(baseUrl, ModelEndpointPolicy.Source.CUSTOM)

    private fun endpoint(path: String): String? = apiBase()?.let { "$it$path" }

    private fun sanitizedKey(): String? =
        ModelEndpointPolicy.sanitizeKey(apiKey, ModelEndpointPolicy.Source.CUSTOM)

    private fun Request.Builder.withAuth(key: String): Request.Builder = apply {
        if (key.isNotBlank()) header("Authorization", "Bearer $key")
    }

    private fun requireEndpoint(path: String): String =
        endpoint(path) ?: throw IOException("模型接口地址不安全或无效（需 HTTPS 或本机回环 HTTP）")

    private fun requireKey(): String =
        sanitizedKey() ?: throw IOException("模型 API key 含非法字符")


    suspend fun generateImage(
        prompt: String,
        size: String = "1024x1024",
        n: Int = 1,
        quality: String = "",
        background: String = "",
        outputFormat: String = "",
        style: String = "",
        moderation: String = "",
        aspectRatio: String? = null,
        resolution: String = "",
        frameCount: Int = 0,
        frameDurationMs: Int = 0,
    ): MediaImageBatch = withContext(Dispatchers.IO) {
        val url = requireEndpoint("/images/generations")
        val key = requireKey()
        val fmt = outputFormat.trim().lowercase()
        val isGif = fmt == "gif"
        val payload = buildJsonObject {
            put("model", model)
            put("prompt", prompt)
            put("n", n.coerceIn(1, 10))
            if (size.isNotBlank()) put("size", size)
            put("response_format", "b64_json")
            if (quality.isNotBlank()) put("quality", quality)
            if (background.isNotBlank() && !(isGif && background.equals("transparent", ignoreCase = true))) {
                put("background", background)
            }
            if (outputFormat.isNotBlank()) put("output_format", fmt)
            if (style.isNotBlank()) put("style", style)
            if (moderation.isNotBlank()) put("moderation", moderation)
            val aspect = aspectRatio?.trim().orEmpty()
            if (aspect.isNotBlank() && !aspect.equals("auto", ignoreCase = true) && aspect != "自动") {
                put("aspect_ratio", aspect)
            }
            val res = resolution.trim()
            if (res.isNotBlank() && !res.equals("auto", ignoreCase = true) && res != "自动") {
                put("resolution", res)
            }
            if (isGif) {
                if (frameCount in 2..16) put("frame_count", frameCount)
                if (frameDurationMs >= 20) put("frame_duration_ms", frameDurationMs)
            }
        }.toString()
        val request = Request.Builder()
            .url(url)
            .post(payload.toRequestBody(JSON_MEDIA))
            .withAuth(key)
            .build()
        val resp = execute(request)
        parseImages(resp.first, resp.second)
    }

    suspend fun editImage(
        prompt: String,
        images: List<ByteArray>,
        mask: ByteArray? = null,
        size: String = "1024x1024",
        n: Int = 1,
        quality: String = "",
        background: String = "",
        outputFormat: String = "",
        aspectRatio: String? = null,
        resolution: String = "",
        frameCount: Int = 0,
        frameDurationMs: Int = 0,
    ): MediaImageBatch = withContext(Dispatchers.IO) {
        if (images.isEmpty()) throw IOException("图片编辑至少需要一张输入图片")
        val url = requireEndpoint("/images/edits")
        val key = requireKey()
        val fmt = outputFormat.trim().lowercase()
        val isGif = fmt == "gif"
        val builder = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("model", model)
            .addFormDataPart("prompt", prompt)
            .addFormDataPart("n", n.coerceIn(1, 10).toString())
        if (size.isNotBlank()) builder.addFormDataPart("size", size)
        if (quality.isNotBlank()) builder.addFormDataPart("quality", quality)
        if (background.isNotBlank() && !(isGif && background.equals("transparent", ignoreCase = true))) {
            builder.addFormDataPart("background", background)
        }
        if (outputFormat.isNotBlank()) builder.addFormDataPart("output_format", fmt)
        val aspect = aspectRatio?.trim().orEmpty()
        if (aspect.isNotBlank() && !aspect.equals("auto", ignoreCase = true) && aspect != "自动") {
            builder.addFormDataPart("aspect_ratio", aspect)
        }
        val res = resolution.trim()
        if (res.isNotBlank() && !res.equals("auto", ignoreCase = true) && res != "自动") {
            builder.addFormDataPart("resolution", res)
        }
        if (isGif) {
            if (frameCount in 2..16) builder.addFormDataPart("frame_count", frameCount.toString())
            if (frameDurationMs >= 20) {
                builder.addFormDataPart("frame_duration_ms", frameDurationMs.toString())
            }
        }
        val partName = if (images.size == 1) "image" else "image[]"
        images.forEachIndexed { index, bytes ->
            builder.addFormDataPart(
                partName,
                "image_$index.${imageExt(bytes)}",
                bytes.toRequestBody("image/${imageExt(bytes)}".toMediaType()),
            )
        }
        if (!isGif) {
            mask?.let {
                builder.addFormDataPart(
                    "mask",
                    "mask.${imageExt(it)}",
                    it.toRequestBody("image/${imageExt(it)}".toMediaType()),
                )
            }
        }
        val request = Request.Builder()
            .url(url)
            .post(builder.build())
            .withAuth(key)
            .build()
        val resp = execute(request)
        parseImages(resp.first, resp.second)
    }


    suspend fun generateSpeech(
        text: String,
        voice: String = "",
        format: String = "mp3",
        speed: String = "",
        style: String = "",
        cloneSample: ByteArray? = null,
    ): MediaSpeechResult = withContext(Dispatchers.IO) {
        if (isMimoHost()) {
            generateMimoSpeech(text, voice, format, style, cloneSample)
        } else {
            generateOpenAiSpeech(text, voice, format, speed, style)
        }
    }

    private fun isMimoHost(): Boolean = runCatching {
        val host = java.net.URI(baseUrl.trim()).host?.lowercase().orEmpty()
        host == "xiaomimimo.com" || host.endsWith(".xiaomimimo.com")
    }.getOrDefault(false)

    private fun normalizeAudioFormat(raw: String, fallback: String = "mp3"): String {
        val f = raw.trim().lowercase()
        return when (f) {
            "pcm16", "pcm" -> "pcm"
            "mp3" -> "mp3"
            "wav" -> "wav"
            "opus", "ogg" -> "opus"
            "aac" -> "aac"
            "flac" -> "flac"
            "" -> fallback
            else -> fallback
        }
    }

    private fun generateOpenAiSpeech(
        text: String,
        voice: String,
        format: String,
        speed: String,
        style: String,
    ): MediaSpeechResult {
        val url = requireEndpoint("/audio/speech")
        val key = requireKey()
        val requested = normalizeAudioFormat(format, "mp3")
        val payload = buildJsonObject {
            put("model", model)
            put("input", text)
            if (voice.isNotBlank()) put("voice", voice)
            put("response_format", if (format.trim().equals("pcm16", true)) "pcm" else format.ifBlank { "mp3" })
            speed.toDoubleOrNull()?.let { put("speed", it) }
            if (style.isNotBlank()) put("instructions", style.take(4096))
        }.toString()
        val request = Request.Builder()
            .url(url)
            .post(payload.toRequestBody(JSON_MEDIA))
            .withAuth(key)
            .build()
        return executeAudio(request, requested)
    }

    private fun generateMimoSpeech(
        text: String,
        voice: String,
        format: String,
        style: String,
        cloneSample: ByteArray?,
    ): MediaSpeechResult {
        val url = requireEndpoint("/chat/completions")
        val key = requireKey()
        val lower = model.trim().lowercase()
        val isDesign = lower.contains("voicedesign")
        val isClone = lower.contains("voiceclone")
        val rawFormat = format.trim().lowercase().ifBlank { "wav" }
        val mimoFormat = when (rawFormat) {
            "wav", "mp3", "pcm", "pcm16" -> rawFormat
            else -> throw IOException("MiMo 语音仅支持 wav、mp3、pcm/pcm16 格式（当前：$format）")
        }
        val instruction = style.trim()
        if (isDesign && instruction.isEmpty()) {
            throw IOException("MiMo 音色设计（voicedesign）需要提供音色描述：请填写 style 参数")
        }
        if (isClone) {
            if (cloneSample == null || cloneSample.isEmpty()) {
                throw IOException("MiMo 音色克隆（voiceclone）需要提供 mp3/wav 参考音频样本（clone_sample）")
            }
            if (!looksLikeMp3OrWav(cloneSample)) {
                throw IOException("音色克隆样本仅支持 mp3 或 wav 格式")
            }
        }
        val payload = buildJsonObject {
            put("model", model)
            put("messages", kotlinx.serialization.json.buildJsonArray {
                val userContent = when {
                    isDesign -> instruction
                    instruction.isNotEmpty() -> instruction
                    else -> ""
                }
                if (userContent.isNotEmpty()) {
                    add(buildJsonObject {
                        put("role", "user")
                        put("content", userContent)
                    })
                }
                add(buildJsonObject {
                    put("role", "assistant")
                    put("content", text)
                })
            })
            put("audio", buildJsonObject {
                put("format", mimoFormat)
                when {
                    isDesign -> Unit
                    isClone -> put(
                        "voice",
                        Base64.encodeToString(cloneSample!!, Base64.NO_WRAP),
                    )
                    else -> put("voice", voice.trim().ifBlank { "mimo_default" })
                }
            })
            put("stream", false)
        }.toString()
        val request = Request.Builder()
            .url(url)
            .post(payload.toRequestBody(JSON_MEDIA))
            .header("api-key", key)
            .build()
        val (body, cost) = execute(request)
        val root = runCatching { json.parseToJsonElement(body).jsonObject }
            .getOrElse { throw IOException("MiMo 语音响应不是合法 JSON") }
        val message = ((root["choices"] as? JsonArray)?.firstOrNull() as? JsonObject)
            ?.get("message") as? JsonObject
            ?: throw IOException("MiMo 语音响应缺少 choices[0].message")
        val b64 = (message["audio"] as? JsonObject)?.get("data")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
            ?: throw IOException("MiMo 语音响应缺少 audio.data")
        val bytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }
            .getOrElse { throw IOException("MiMo 语音音频 base64 解码失败") }
        if (bytes.isEmpty()) throw IOException("MiMo 返回了空音频")
        val preview = message["final_text_preview"]?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
        val ext = when (mimoFormat) {
            "pcm", "pcm16" -> "pcm"
            else -> mimoFormat
        }
        return MediaSpeechResult(bytes, ext, preview, cost)
    }

    private fun looksLikeMp3OrWav(bytes: ByteArray): Boolean {
        if (bytes.size >= 12 && String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" &&
            String(bytes, 8, 4, Charsets.US_ASCII) == "WAVE"
        ) return true
        if (bytes.size >= 3 && bytes[0] == 'I'.code.toByte() && bytes[1] == 'D'.code.toByte() &&
            bytes[2] == '3'.code.toByte()
        ) return true
        return bytes.size >= 2 && bytes[0] == 0xFF.toByte() &&
            (bytes[1].toInt() and 0xE0) == 0xE0
    }

    private fun executeAudio(request: Request, requestedFormat: String): MediaSpeechResult {
        httpClient.newCall(request).execute().use { resp ->
            val bytes = resp.body?.bytes() ?: ByteArray(0)
            if (!resp.isSuccessful) {
                throw MediaHttpException(resp.code, formatError(String(bytes, Charsets.UTF_8), resp.code))
            }
            if (bytes.isEmpty()) throw IOException("上游返回了空内容")
            val actual = resp.header("X-Audio-Format")
                ?.let { normalizeAudioFormat(it, requestedFormat) }
                ?: requestedFormat
            return MediaSpeechResult(bytes, actual, null, resp.header("X-Cost-CNY"))
        }
    }


    suspend fun createVideo(
        prompt: String,
        seconds: String = "8",
        size: String = "1280x720",
        aspectRatio: String? = null,
        resolution: String = "",
        referenceImage: ByteArray? = null,
    ): MediaVideoTask = withContext(Dispatchers.IO) {
        val url = requireEndpoint("/videos")
        val key = requireKey()
        fun payload(useImagesArray: Boolean): String = buildJsonObject {
            put("model", model)
            put("prompt", prompt)
            if (seconds.isNotBlank()) put("seconds", seconds)
            if (size.isNotBlank()) put("size", size)
            aspectRatio?.takeIf { it.isNotBlank() }?.let { put("aspect_ratio", it) }
            if (resolution.isNotBlank()) put("resolution", resolution)
            put("n", 1)
            referenceImage?.let {
                val dataUrl = "data:image/${imageExt(it)};base64,${Base64.encodeToString(it, Base64.NO_WRAP)}"
                if (useImagesArray) {
                    put("images", kotlinx.serialization.json.buildJsonArray {
                        add(JsonPrimitive(dataUrl))
                    })
                } else {
                    put("image", dataUrl)
                }
            }
        }.toString()
        val request = Request.Builder()
            .url(url)
            .post(payload(useImagesArray = true).toRequestBody(JSON_MEDIA))
            .withAuth(key)
            .build()
        try {
            val resp = execute(request)
            parseVideoTask(resp.first)
        } catch (e: MediaHttpException) {
            val msg = e.message.orEmpty()
            if (referenceImage != null && e.status == 400 && msg.contains("images", ignoreCase = true)) {
                val fallback = Request.Builder()
                    .url(url)
                    .post(payload(useImagesArray = false).toRequestBody(JSON_MEDIA))
                    .withAuth(key)
                    .build()
                val resp = execute(fallback)
                parseVideoTask(resp.first)
            } else {
                throw e
            }
        }
    }

    suspend fun getVideo(id: String): MediaVideoTask = withContext(Dispatchers.IO) {
        val url = requireEndpoint("/videos/$id")
        val key = requireKey()
        val request = Request.Builder().url(url).get().withAuth(key).build()
        val resp = execute(request)
        parseVideoTask(resp.first)
    }

    suspend fun downloadVideo(id: String, fallbackUrl: String? = null): ByteArray = withContext(Dispatchers.IO) {
        try {
            val url = requireEndpoint("/videos/$id/content")
            val key = requireKey()
            val request = Request.Builder().url(url).get().withAuth(key).build()
            executeBytes(request)
        } catch (e: Exception) {
            if (fallbackUrl.isNullOrBlank()) throw e
            val request = Request.Builder().url(fallbackUrl).get().build()
            executeBytes(request)
        }
    }

    suspend fun generateVideo(
        prompt: String,
        seconds: String = "8",
        size: String = "1280x720",
        aspectRatio: String? = null,
        resolution: String = "",
        referenceImage: ByteArray? = null,
        maxWaitMs: Long = 15 * 60 * 1000L,
        onProgress: (Int?) -> Unit = {},
    ): ByteArray {
        val task = createVideo(prompt, seconds, size, aspectRatio, resolution, referenceImage)
        val deadline = System.currentTimeMillis() + maxWaitMs
        var current = task
        var retried = false
        while (true) {
            when (current.status.lowercase()) {
                "completed", "succeeded", "success" -> return downloadVideo(current.id, current.url)
                "failed", "error", "cancelled", "canceled" -> {
                    val reason = current.error?.takeIf { it.isNotBlank() } ?: "视频生成失败（${current.status}）"
                    if (!retried && isTransientVideoFailure(reason)) {
                        retried = true
                        onProgress(null)
                        current = createVideo(prompt, seconds, size, aspectRatio, resolution, referenceImage)
                        continue
                    }
                    throw IOException(reason)
                }
                else -> Unit
            }
            if (System.currentTimeMillis() >= deadline) {
                throw IOException("视频生成超时（任务 ${current.id} 仍为 ${current.status}），请稍后在模型日志中查看")
            }
            onProgress(if (current.progress in 1..99) current.progress else null)
            delay(VIDEO_POLL_INTERVAL_MS)
            current = getVideo(current.id)
        }
    }

    private fun isTransientVideoFailure(message: String): Boolean =
        "提示词没有发出去" in message || "换号重试" in message


    private fun execute(request: Request): Pair<String, String?> = httpClient.newCall(request).execute().use { resp ->
        val body = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) throw MediaHttpException(resp.code, formatError(body, resp.code))
        body to resp.header("X-Cost-CNY")
    }

    private fun executeBytes(request: Request): ByteArray = httpClient.newCall(request).execute().use { resp ->
        val bytes = resp.body?.bytes() ?: ByteArray(0)
        if (!resp.isSuccessful) {
            throw MediaHttpException(resp.code, formatError(String(bytes, Charsets.UTF_8), resp.code))
        }
        if (bytes.isEmpty()) throw IOException("上游返回了空内容")
        bytes
    }

    private fun parseImages(body: String, costCny: String?): MediaImageBatch {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }
            .getOrElse { throw IOException("图像响应不是合法 JSON") }
        val data = root["data"] as? JsonArray
            ?: throw IOException("图像响应缺少 data 数组")
        val out = ArrayList<MediaImageData>()
        for (element in data) {
            val item = element as? JsonObject ?: continue
            val revised = item["revised_prompt"]?.jsonPrimitive?.contentOrNull
            val b64 = item["b64_json"]?.jsonPrimitive?.contentOrNull
            if (!b64.isNullOrBlank()) {
                val bytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
                if (bytes != null && bytes.isNotEmpty()) out.add(MediaImageData(bytes, revised))
                continue
            }
            val url = item["url"]?.jsonPrimitive?.contentOrNull
            if (!url.isNullOrBlank()) {
                val request = Request.Builder().url(url).get().build()
                out.add(MediaImageData(executeBytes(request), revised))
            }
        }
        if (out.isEmpty()) throw IOException("图像响应为空（上游未返回 url 或 b64_json）")
        return MediaImageBatch(out, costCny)
    }

    private fun parseVideoTask(body: String): MediaVideoTask {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }
            .getOrElse { throw IOException("视频响应不是合法 JSON") }
        val id = root["id"]?.jsonPrimitive?.contentOrNull
            ?: throw IOException("视频响应缺少任务 id")
        val status = root["status"]?.jsonPrimitive?.contentOrNull ?: "queued"
        val progress = root["progress"]?.jsonPrimitive?.intOrNull ?: 0
        val error = (root["error"] as? JsonObject)?.get("message")?.jsonPrimitive?.contentOrNull
        return MediaVideoTask(id, status, progress, error, extractVideoUrl(root))
    }

    private fun extractVideoUrl(root: JsonObject): String? {
        (root["result"] as? JsonObject)?.get("url")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }?.let { return it }
        root["url"]?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }?.let { return it }
        return (root["video"] as? JsonObject)?.get("url")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
    }

    private fun formatError(body: String, status: Int): String {
        GatewayErrors.parse(body)?.let { return it }
        val raw = runCatching {
            val root = json.parseToJsonElement(body).jsonObject
            val error = root["error"]
            when {
                error is JsonObject -> error["message"]?.jsonPrimitive?.contentOrNull
                root["message"] is JsonPrimitive -> (root["message"] as JsonPrimitive).contentOrNull
                else -> null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() }
        return raw ?: "HTTP $status"
    }

    private fun imageExt(bytes: ByteArray): String = when {
        bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() -> "jpeg"
        bytes.size >= 6 && String(bytes, 0, 4, Charsets.US_ASCII) == "GIF8" -> "gif"
        bytes.size >= 12 && String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" &&
            String(bytes, 8, 4, Charsets.US_ASCII) == "WEBP" -> "webp"
        else -> "png"
    }
}
