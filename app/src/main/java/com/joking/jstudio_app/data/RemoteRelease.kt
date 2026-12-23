package com.joking.jstudio_app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

object RemoteRelease {

    const val RELEASE_BASE_URL = "https://joking-renwu.oss-cn-guangzhou.aliyuncs.com/release/"

    data class ReleaseInfo(
        val version: String,
        val url: String,
        val size: Long,
        val sha256: String,
        val notes: String,
        val publishedAt: Long = 0L,
    )

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    suspend fun fetchJson(name: String): JSONObject? =
        (fetchJsonDetailed(name) as? JsonFetchResult.Ok)?.json

    sealed class JsonFetchResult {
        data class Ok(val json: JSONObject, val publishedAt: Long, val raw: String) : JsonFetchResult()

        object Missing : JsonFetchResult()

        data class Failed(val reason: String) : JsonFetchResult()
    }

    sealed class RawFetchResult {
        data class Ok(val text: String, val lastModified: Long) : RawFetchResult()
        object Missing : RawFetchResult()
        data class Failed(val reason: String) : RawFetchResult()
    }

    suspend fun fetchRawDetailed(name: String): RawFetchResult = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url(RELEASE_BASE_URL + name).build()
            httpClient.newCall(request).execute().use { response ->
                if (response.code == 404) return@use RawFetchResult.Missing
                if (!response.isSuccessful) {
                    return@use RawFetchResult.Failed("HTTP ${response.code}")
                }
                val text = response.body?.string().orEmpty()
                if (text.isBlank()) return@use RawFetchResult.Failed("空响应体")
                RawFetchResult.Ok(text, parseHttpDate(response.header("Last-Modified")))
            }
        } catch (e: Exception) {
            RawFetchResult.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    suspend fun fetchJsonDetailed(name: String): JsonFetchResult =
        when (val raw = fetchRawDetailed(name)) {
            is RawFetchResult.Ok -> {
                val json = runCatching { JSONObject(raw.text) }.getOrElse {
                    return JsonFetchResult.Failed("JSON 解析失败：${it.message}")
                }
                val fromField = json.optLong("published_at", 0L)
                JsonFetchResult.Ok(
                    json,
                    if (fromField > 0L) fromField else raw.lastModified,
                    raw.text,
                )
            }
            RawFetchResult.Missing -> JsonFetchResult.Missing
            is RawFetchResult.Failed -> JsonFetchResult.Failed(raw.reason)
        }

    private suspend fun fetchJsonWithTime(name: String): Pair<JSONObject, Long>? =
        when (val result = fetchJsonDetailed(name)) {
            is JsonFetchResult.Ok -> result.json to result.publishedAt
            else -> null
        }

    private fun parseHttpDate(value: String?): Long {
        if (value.isNullOrBlank()) return 0L
        return runCatching {
            SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).apply { isLenient = false }
                .parse(value)?.time ?: 0L
        }.getOrDefault(0L)
    }

    fun formatPublishTime(millis: Long): String =
        if (millis <= 0L) "" else SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(millis))

    suspend fun fetchToolchain(): ReleaseInfo? = parseRelease(fetchJsonWithTime("toolchain.json"))

    suspend fun fetchNodeRuntime(): ReleaseInfo? = parseRelease(fetchJsonWithTime("node-runtime.json"))

    suspend fun fetchPythonRuntime(): ReleaseInfo? = parseRelease(fetchJsonWithTime("python-runtime.json"))

    suspend fun fetchSpeechModel(): ReleaseInfo? = parseRelease(fetchJsonWithTime("speech-model.json"))

    private fun parseRelease(pair: Pair<JSONObject, Long>?): ReleaseInfo? {
        val json = pair?.first ?: return null
        val version = json.optString("version").trim()
        val file = json.optString("file").trim()
        if (version.isEmpty() || file.isEmpty()) return null
        return ReleaseInfo(
            version = version,
            url = RELEASE_BASE_URL + file,
            size = json.optLong("size", 0L),
            sha256 = json.optString("sha256").trim().lowercase(),
            notes = json.optString("notes").trim(),
            publishedAt = pair.second,
        )
    }

    fun humanSize(bytes: Long): String = when {
        bytes <= 0 -> ""
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        bytes < 1024L * 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
        else -> String.format(Locale.US, "%.2f GB", bytes / 1024.0 / 1024.0 / 1024.0)
    }
}
