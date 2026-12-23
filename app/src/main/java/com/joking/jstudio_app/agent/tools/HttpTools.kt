package com.joking.jstudio_app.agent.tools

import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.nio.charset.Charset
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

class HttpRequestTool : Tool {

    override val name: String = "http_request"

    override val description: String =
        "发起 HTTP(S) 请求。仅支持 https（本地调试允许 127.0.0.1/localhost）；" +
            "支持 GET/POST/PUT/PATCH/DELETE/HEAD，可带请求头、查询参数、JSON、表单或原始正文。" +
            "可单次请求，也可用 requests 批量（1-8 项，固定并发 4，单项失败不影响其他项）。" +
            "返回状态码、Content-Type、少量响应头与正文；正文超过 max_bytes 会截断并标注，" +
            "二进制或指定 save_to 时保存到会话工作区并返回绝对路径、字节数与 MIME。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            httpRequestFields()
            putJsonObject("requests") {
                put("type", "array")
                put("description", "批量请求（1-8 项）；每项字段与顶层相同，顶层同名字段作为默认值")
                put("minItems", 1)
                put("maxItems", HTTP_MAX_BATCH)
                putJsonObject("items") {
                    put("type", "object")
                    putJsonObject("properties") { httpRequestFields() }
                    putJsonArray("required") { add(JsonPrimitive("url")) }
                }
            }
            putJsonObject("max_bytes") {
                put("type", "integer")
                put("description", "内联正文最大字节数，默认 $HTTP_DEFAULT_MAX_BYTES，上限 $HTTP_MAX_MAX_BYTES")
                put("minimum", 1)
                put("maximum", HTTP_MAX_MAX_BYTES)
            }
            putJsonObject("timeout_ms") {
                put("type", "integer")
                put("description", "超时毫秒，默认 $HTTP_DEFAULT_TIMEOUT_MS，上限 $HTTP_MAX_TIMEOUT_MS")
                put("minimum", 1000)
                put("maximum", HTTP_MAX_TIMEOUT_MS)
            }
            putJsonObject("follow_redirects") {
                put("type", "boolean")
                put("description", "是否跟随重定向，默认 true")
            }
        }
        putJsonArray("anyOf") {
            add(buildJsonObject { putJsonArray("required") { add(JsonPrimitive("url")) } })
            add(buildJsonObject { putJsonArray("required") { add(JsonPrimitive("requests")) } })
        }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .build()

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        return try {
            val requests = args["requests"] as? List<*>
            if (requests != null) {
                if (requests.size > HTTP_MAX_BATCH) {
                    return "requests 最多 $HTTP_MAX_BATCH 项（收到 ${requests.size} 项）；请拆成多次调用。"
                }
                if (requests.isEmpty()) return "requests 为空：请至少提供 1 项请求。"
                val (base, baseError) = httpParseCommon(args, httpDefaultCommon())
                if (base == null) return "参数错误：${baseError ?: "无法解析公共参数"}"
                val items = requests.map { httpParseItem(it, base) }
                runBatch(items, ctx)
            } else {
                val url = httpStrArg(args, "url")
                    ?: return "缺少 url（或提供 requests 发起批量请求）。"
                val urlError = httpValidateUrl(url)
                if (urlError != null) return urlError
                val (common, commonError) = httpParseCommon(args, httpDefaultCommon())
                if (common == null) return "参数错误：${commonError ?: "无法解析请求参数"}"
                runSingle(HttpSpec(url.trim(), common), ctx)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "HTTP 请求执行失败：${e.message ?: e.javaClass.simpleName}"
        }
    }

    private suspend fun runSingle(spec: HttpSpec, ctx: ToolContext): String = try {
        httpFormatSingle(perform(spec, ctx))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        "HTTP 请求失败：${e.message ?: e.javaClass.simpleName}"
    }

    private suspend fun runBatch(items: List<HttpItem>, ctx: ToolContext): String = coroutineScope {
        val semaphore = Semaphore(HTTP_BATCH_CONCURRENCY)
        val blocks = items.mapIndexed { index, item ->
            async {
                semaphore.withPermit {
                    when (item) {
                        is HttpItem.Fail -> httpFormatBatchError(index + 1, item)
                        is HttpItem.Ok -> try {
                            val result = perform(item.spec, ctx)
                            httpFormatBatchOk(index + 1, item.spec, result)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            httpFormatBatchError(
                                index + 1,
                                HttpItem.Fail(item.spec.url, e.message ?: e.javaClass.simpleName),
                            )
                        }
                    }
                }
            }
        }
        "批量请求（${items.size} 项，并发 $HTTP_BATCH_CONCURRENCY）：\n\n" +
            blocks.awaitAll().joinToString("\n\n")
    }

    private suspend fun perform(spec: HttpSpec, ctx: ToolContext): HttpResult =
        withContext(Dispatchers.IO) {
            ctx.checkCancelled()
            val started = System.currentTimeMillis()
            val url = httpBuildUrl(spec)
            val plan = httpBuildBody(spec.common)
            if (plan.error != null) throw IllegalArgumentException(plan.error)

            val http = client.newBuilder()
                .followRedirects(spec.common.followRedirects)
                .followSslRedirects(spec.common.followRedirects)
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(spec.common.timeoutMs, TimeUnit.MILLISECONDS)
                .writeTimeout(spec.common.timeoutMs, TimeUnit.MILLISECONDS)
                .callTimeout(spec.common.timeoutMs + HTTP_CALL_TIMEOUT_PADDING_MS, TimeUnit.MILLISECONDS)
                .build()

            val request = Request.Builder()
                .url(url)
                .method(spec.common.method, plan.body)
                .apply { spec.common.headers.forEach { (key, value) -> header(key, value) } }
                .build()

            http.newCall(request).execute().use { response ->
                val effectiveUrl = response.request.url.toString()
                val contentType = response.header("Content-Type")
                val contentLength = response.body?.contentLength() ?: -1L
                val headers = HTTP_KEPT_HEADERS.mapNotNull { header ->
                    response.header(header)?.let { header to it }
                }
                val duration = System.currentTimeMillis() - started
                val saveTo = spec.common.saveTo
                val body = response.body

                when {
                    saveTo != null -> {
                        val (file, bytes) = httpSaveBody(ctx, saveTo, response, effectiveUrl)
                        val mime = contentType
                            ?.substringBefore(';')
                            ?.trim()
                            ?.takeIf { it.isNotEmpty() && !it.equals("application/octet-stream", true) }
                            ?: httpMimeFromName(file.name)
                        HttpResult(
                            status = response.code,
                            message = response.message,
                            url = effectiveUrl,
                            contentType = contentType,
                            contentLength = contentLength,
                            headers = headers,
                            savedPath = file.absolutePath,
                            savedBytes = bytes,
                            savedMime = mime,
                            binary = true,
                            text = null,
                            truncated = false,
                            receivedBytes = bytes,
                            maxBytes = spec.common.maxBytes,
                            durationMs = duration,
                        )
                    }
                    body == null -> HttpResult(
                        status = response.code,
                        message = response.message,
                        url = effectiveUrl,
                        contentType = contentType,
                        contentLength = contentLength,
                        headers = headers,
                        savedPath = null,
                        savedBytes = -1L,
                        savedMime = null,
                        binary = false,
                        text = "",
                        truncated = false,
                        receivedBytes = 0L,
                        maxBytes = spec.common.maxBytes,
                        durationMs = duration,
                    )
                    else -> {
                        val peeked = response.peekBody(spec.common.maxBytes.toLong() + 1L).bytes()
                        val binary = httpLooksBinary(contentType, peeked)
                        if (binary) {
                            var saveError: String? = null
                            val saved: Pair<File, Long>? = try {
                                httpSaveBody(ctx, httpFileNameFromUrl(effectiveUrl), response, effectiveUrl)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                saveError = e.message ?: e.javaClass.simpleName
                                null
                            }
                            if (saved != null) {
                                val (file, bytes) = saved
                                val mime = contentType
                                    ?.substringBefore(';')
                                    ?.trim()
                                    ?.takeIf { it.isNotEmpty() && !it.equals("application/octet-stream", true) }
                                    ?: httpMimeFromName(file.name)
                                HttpResult(
                                    status = response.code,
                                    message = response.message,
                                    url = effectiveUrl,
                                    contentType = contentType,
                                    contentLength = contentLength,
                                    headers = headers,
                                    savedPath = file.absolutePath,
                                    savedBytes = bytes,
                                    savedMime = mime,
                                    binary = true,
                                    text = null,
                                    truncated = false,
                                    receivedBytes = bytes,
                                    maxBytes = spec.common.maxBytes,
                                    durationMs = duration,
                                )
                            } else {
                                HttpResult(
                                    status = response.code,
                                    message = response.message,
                                    url = effectiveUrl,
                                    contentType = contentType,
                                    contentLength = contentLength,
                                    headers = headers,
                                    savedPath = null,
                                    savedBytes = -1L,
                                    savedMime = null,
                                    binary = true,
                                    text = "二进制内容未能自动保存：${saveError ?: "未知错误"}",
                                    truncated = false,
                                    receivedBytes = peeked.size.toLong(),
                                    maxBytes = spec.common.maxBytes,
                                    durationMs = duration,
                                )
                            }
                        } else {
                            val truncated = peeked.size > spec.common.maxBytes
                            val data = if (truncated) peeked.copyOf(spec.common.maxBytes) else peeked
                            HttpResult(
                                status = response.code,
                                message = response.message,
                                url = effectiveUrl,
                                contentType = contentType,
                                contentLength = contentLength,
                                headers = headers,
                                savedPath = null,
                                savedBytes = -1L,
                                savedMime = null,
                                binary = false,
                                text = httpDecode(data, contentType),
                                truncated = truncated,
                                receivedBytes = if (truncated) {
                                    spec.common.maxBytes.toLong() + 1L
                                } else {
                                    peeked.size.toLong()
                                },
                                maxBytes = spec.common.maxBytes,
                                durationMs = duration,
                            )
                        }
                    }
                }
            }
        }
}

object HttpTools {
    fun all(): List<Tool> = listOf(HttpRequestTool())
}


private const val HTTP_DEFAULT_MAX_BYTES = 200_000
private const val HTTP_MAX_MAX_BYTES = 2_097_152
private const val HTTP_DEFAULT_TIMEOUT_MS = 30_000
private const val HTTP_MAX_TIMEOUT_MS = 120_000
private const val HTTP_MAX_BATCH = 8
private const val HTTP_BATCH_CONCURRENCY = 4
private const val HTTP_CALL_TIMEOUT_PADDING_MS = 5_000L

private val HTTP_METHODS = listOf("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD")
private val HTTP_KEPT_HEADERS = listOf(
    "Location", "Retry-After", "Content-Encoding", "Content-Disposition", "Last-Modified",
)
private val HTTP_ILLEGAL_NAME_CHARS = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')

private data class HttpCommon(
    val method: String,
    val headers: Map<String, String>,
    val query: Map<String, String>,
    val body: String?,
    val json: String?,
    val form: Map<String, String>?,
    val saveTo: String?,
    val maxBytes: Int,
    val timeoutMs: Long,
    val followRedirects: Boolean,
)

private data class HttpSpec(val url: String, val common: HttpCommon)

private sealed class HttpItem {
    data class Ok(val spec: HttpSpec) : HttpItem()
    data class Fail(val label: String, val error: String) : HttpItem()
}

private data class HttpResult(
    val status: Int,
    val message: String,
    val url: String,
    val contentType: String?,
    val contentLength: Long,
    val headers: List<Pair<String, String>>,
    val savedPath: String?,
    val savedBytes: Long,
    val savedMime: String?,
    val binary: Boolean,
    val text: String?,
    val truncated: Boolean,
    val receivedBytes: Long,
    val maxBytes: Int,
    val durationMs: Long,
)

private data class HttpBodyPlan(val body: RequestBody?, val error: String? = null)

private fun httpDefaultCommon(): HttpCommon = HttpCommon(
    method = "GET",
    headers = emptyMap(),
    query = emptyMap(),
    body = null,
    json = null,
    form = null,
    saveTo = null,
    maxBytes = HTTP_DEFAULT_MAX_BYTES,
    timeoutMs = HTTP_DEFAULT_TIMEOUT_MS.toLong(),
    followRedirects = true,
)

private fun JsonObjectBuilder.httpRequestFields() {
    putJsonObject("url") {
        put("type", "string")
        put("description", "请求地址（与 requests 二选一）；仅 https，本地调试可用 http://127.0.0.1 或 http://localhost")
    }
    putJsonObject("method") {
        put("type", "string")
        putJsonArray("enum") { HTTP_METHODS.forEach { add(JsonPrimitive(it)) } }
        put("description", "HTTP 方法，默认 GET")
    }
    putJsonObject("headers") {
        put("type", "object")
        put("description", "请求头（string→string），不要放敏感信息到日志")
        putJsonObject("additionalProperties") { put("type", "string") }
    }
    putJsonObject("query") {
        put("type", "object")
        put("description", "URL 查询参数（string→string），会追加到 url")
        putJsonObject("additionalProperties") { put("type", "string") }
    }
    putJsonObject("body") {
        put("type", "string")
        put("description", "原始文本正文（与 json/form 互斥，json 优先）")
    }
    putJsonObject("json") {
        put("type", "object")
        put("description", "JSON 对象正文，自动使用 application/json")
        put("additionalProperties", true)
    }
    putJsonObject("form") {
        put("type", "object")
        put("description", "表单对象正文，使用 application/x-www-form-urlencoded")
        putJsonObject("additionalProperties") { put("type", "string") }
    }
    putJsonObject("save_to") {
        put("type", "string")
        put("description", "把响应保存到会话工作区的相对路径（如 downloads/a.zip）；指定后不内联返回正文")
    }
}

private fun httpParseCommon(
    args: Map<*, *>,
    base: HttpCommon,
): Pair<HttpCommon?, String?> {
    val rawMethod = httpStrArg(args, "method")?.uppercase()
    val method = rawMethod ?: base.method
    if (method !in HTTP_METHODS) {
        return null to "method 仅支持 ${HTTP_METHODS.joinToString("/")}（收到 $method）"
    }

    val headers = LinkedHashMap(base.headers)
    httpStringMap(args["headers"])?.let { headers.putAll(it) }
    val query = LinkedHashMap(base.query)
    httpStringMap(args["query"])?.let { query.putAll(it) }

    val hasOwnBody = args.containsKey("body") || args.containsKey("json") || args.containsKey("form")
    val json = if (hasOwnBody) httpJsonArg(args["json"]) else base.json
    val form = if (hasOwnBody) httpStringMap(args["form"]) else base.form
    val body = if (hasOwnBody) httpRawStringArg(args, "body") else base.body

    val saveTo = if (args.containsKey("save_to")) httpStrArg(args, "save_to") else base.saveTo
    val maxBytes = httpIntArg(args, "max_bytes")?.coerceIn(1, HTTP_MAX_MAX_BYTES) ?: base.maxBytes
    val timeoutMs = httpIntArg(args, "timeout_ms")
        ?.coerceIn(1_000, HTTP_MAX_TIMEOUT_MS)
        ?.toLong()
        ?: base.timeoutMs
    val followRedirects = httpBoolArg(args, "follow_redirects") ?: base.followRedirects

    return HttpCommon(
        method = method,
        headers = headers,
        query = query,
        body = body,
        json = json,
        form = form,
        saveTo = saveTo,
        maxBytes = maxBytes,
        timeoutMs = timeoutMs,
        followRedirects = followRedirects,
    ) to null
}

private fun httpParseItem(raw: Any?, base: HttpCommon): HttpItem {
    val map = raw as? Map<*, *> ?: return HttpItem.Fail("", "请求项不是对象（应为 {url:...}）")
    val url = httpStrArg(map, "url") ?: return HttpItem.Fail("", "请求项缺少 url")
    val urlError = httpValidateUrl(url)
    if (urlError != null) return HttpItem.Fail(url, urlError)
    val (common, error) = httpParseCommon(map, base)
    if (common == null) return HttpItem.Fail(url, error ?: "参数错误")
    return HttpItem.Ok(HttpSpec(url.trim(), common))
}

private fun httpValidateUrl(raw: String): String? {
    val value = raw.trim()
    if (value.isEmpty()) return "url 不能为空。"
    val uri = try {
        URI(value)
    } catch (e: Exception) {
        return "URL 格式不正确：$value"
    }
    when (uri.scheme?.lowercase()) {
        "https" -> Unit
        "http" -> {
            val host = uri.host?.lowercase()
            if (host != "127.0.0.1" && host != "localhost") {
                return "仅允许 https；http 只允许 http://127.0.0.1 或 http://localhost（当前 host=${host ?: "(空)"}）。"
            }
        }
        else -> return "不支持的协议：${uri.scheme ?: "(空)"}；仅支持 https（本地 http 调试除外）。"
    }
    if (value.toHttpUrlOrNull() == null) return "URL 格式不正确：$value"
    return null
}

private fun httpBuildUrl(spec: HttpSpec): HttpUrl {
    val base = spec.url.trim().toHttpUrlOrNull()
        ?: throw IllegalArgumentException("URL 格式不正确：${spec.url}")
    if (spec.common.query.isEmpty()) return base
    val builder = base.newBuilder()
    spec.common.query.forEach { (key, value) -> builder.addQueryParameter(key, value) }
    return builder.build()
}

private fun httpBuildBody(common: HttpCommon): HttpBodyPlan {
    val hasBody = common.json != null || common.form != null || common.body != null
    if (common.method == "GET" || common.method == "HEAD") {
        return if (hasBody) {
            HttpBodyPlan(null, "${common.method} 请求不支持 body/json/form 正文。")
        } else {
            HttpBodyPlan(null)
        }
    }
    val jsonMedia = "application/json; charset=utf-8".toMediaTypeOrNull()
    val textMedia = "text/plain; charset=utf-8".toMediaTypeOrNull()
    return when {
        common.json != null -> HttpBodyPlan(common.json.toRequestBody(jsonMedia))
        common.form != null -> {
            val builder = FormBody.Builder()
            common.form.forEach { (key, value) -> builder.add(key, value) }
            HttpBodyPlan(builder.build())
        }
        common.body != null -> HttpBodyPlan(common.body.toRequestBody(textMedia))
        else -> HttpBodyPlan("".toRequestBody(null))
    }
}


private suspend fun httpSaveBody(
    ctx: ToolContext,
    rawPath: String,
    response: Response,
    url: String,
): Pair<File, Long> {
    val workspace = AgentWorkspace.dirFor(ctx.appContext, ctx.sessionId)
        ?: throw IllegalStateException(
            "本对话还没有工作区：请提示用户选择，或先调用 create_workspace 后再保存响应。",
        )
    val path = if (rawPath.endsWith("/") || rawPath.endsWith("\\")) {
        rawPath + httpFileNameFromUrl(url)
    } else {
        rawPath
    }
    val resolved = AgentWorkspace.resolveIn(workspace, path)
        ?: throw IllegalArgumentException(
            "save_to 路径「$rawPath」无法落到工作区内：请使用相对路径（如 downloads/a.txt），不要使用「..」。",
        )
    val file = resolved
    file.parentFile?.mkdirs()
    var total = 0L
    FileOutputStream(file).use { output ->
        response.body?.byteStream()?.use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                ctx.checkCancelled()
                val read = input.read(buffer)
                if (read < 0) break
                output.write(buffer, 0, read)
                total += read
            }
        }
    }
    return file to total
}

private fun httpFileNameFromUrl(url: String): String {
    val path = runCatching { URI(url).path }.getOrNull().orEmpty()
    val cleaned = path.substringAfterLast('/', "")
        .replace("..", "")
        .map { if (it in HTTP_ILLEGAL_NAME_CHARS) '_' else it }
        .joinToString("")
        .trim('.', ' ')
        .take(80)
    return cleaned.ifEmpty { "download.bin" }
}

private fun httpMimeFromName(name: String): String {
    val ext = name.substringAfterLast('.', "").lowercase()
    if (ext.isEmpty()) return "application/octet-stream"
    return android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        ?: "application/octet-stream"
}

private fun httpLooksBinary(contentType: String?, bytes: ByteArray): Boolean {
    val type = contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
    if (type.startsWith("text/") || type.contains("json") || type.contains("xml") ||
        type.endsWith("javascript") || type.contains("x-www-form-urlencoded") ||
        type.contains("yaml") || type.contains("csv")
    ) {
        return false
    }
    if (type.startsWith("image/") || type.startsWith("audio/") || type.startsWith("video/") ||
        type.contains("pdf") || type.contains("zip") || type.contains("octet-stream")
    ) {
        return true
    }
    return bytes.take(512).any { it == 0.toByte() }
}

private fun httpDecode(bytes: ByteArray, contentType: String?): String {
    val charset = contentType
        ?.split(';')
        ?.drop(1)
        ?.firstOrNull { it.trim().startsWith("charset=", ignoreCase = true) }
        ?.substringAfter('=')
        ?.trim()
        ?.trim('"')
        ?.let { runCatching { Charset.forName(it) }.getOrNull() }
        ?: Charsets.UTF_8
    return String(bytes, charset)
}

private fun httpFormatSingle(result: HttpResult): String = buildString {
    append("HTTP ${result.status}")
    if (result.message.isNotBlank()) append(" ${result.message}")
    append('\n')
    append("URL: ${result.url}\n")
    result.contentType?.let { append("Content-Type: $it\n") }
    val size = when {
        result.savedPath != null -> "${result.savedBytes} B"
        result.contentLength >= 0 -> "${result.contentLength} B"
        result.truncated -> "≥ ${result.maxBytes} B"
        else -> "${result.receivedBytes} B"
    }
    append("大小: $size\n")
    result.headers.forEach { (key, value) -> append("$key: $value\n") }
    if (result.savedPath != null) {
        append("\n已保存到: ${result.savedPath}\n")
        append("字节数: ${result.savedBytes}\n")
        append("MIME: ${result.savedMime ?: "application/octet-stream"}\n")
    } else if (result.binary) {
        append("\n[二进制内容未展示（$size）]")
        result.text?.takeIf { it.isNotBlank() }?.let { append("\n$it") }
        append("\n如需保存请确保本对话已有工作区，并传 save_to（工作区相对路径）。")
    } else {
        append("\n正文:\n")
        append(result.text.orEmpty().ifEmpty { "(空)" })
        if (result.truncated) {
            append(
                "\n\n[已截断：正文超过 max_bytes=${result.maxBytes}，仅显示前 ${result.maxBytes} 字节；" +
                    "可用 save_to 保存完整内容]",
            )
        }
    }
}

private fun httpFormatBatchOk(index: Int, spec: HttpSpec, result: HttpResult): String = buildString {
    append("[$index] ${spec.common.method} ${spec.url}")
    spec.common.saveTo?.let { append(" -> $it") }
    append('\n')
    append("status: ${result.status}")
    if (result.message.isNotBlank()) append(" ${result.message}")
    append('\n')
    val bytes = when {
        result.savedPath != null -> result.savedBytes
        result.contentLength >= 0 -> result.contentLength
        else -> result.receivedBytes
    }
    append("bytes: $bytes\n")
    append("duration: ${result.durationMs}ms\n")
    result.contentType?.let { append("content-type: $it\n") }
    if (result.savedPath != null) {
        append("saved: ${result.savedPath}\n")
        append("mime: ${result.savedMime ?: "application/octet-stream"}")
    } else if (result.binary) {
        append("preview: [二进制内容]")
    } else {
        val preview = result.text.orEmpty().replace(Regex("\\s+"), " ").trim().take(200)
        append("preview: ${preview.ifEmpty { "(空)" }}")
        if (result.truncated) append(" …(已截断)")
    }
}.trimEnd()

private fun httpFormatBatchError(index: Int, item: HttpItem.Fail): String {
    val label = item.label.ifBlank { "(未提供 url)" }
    return "[$index] $label\nerror: ${item.error}".trimEnd()
}


private fun httpStrArg(args: Map<*, *>, key: String): String? = when (val value = args[key]) {
    is String -> value.trim().takeIf { it.isNotEmpty() }
    is Number, is Boolean -> value.toString()
    else -> null
}

private fun httpRawStringArg(args: Map<*, *>, key: String): String? = when (val value = args[key]) {
    is String -> value
    is Number, is Boolean -> value.toString()
    else -> null
}

private fun httpIntArg(args: Map<*, *>, key: String): Int? = when (val value = args[key]) {
    is Number -> value.toInt()
    is String -> value.trim().toIntOrNull()
    is Boolean -> if (value) 1 else 0
    else -> null
}

private fun httpBoolArg(args: Map<*, *>, key: String): Boolean? = when (val value = args[key]) {
    is Boolean -> value
    is Number -> value.toInt() != 0
    is String -> when (value.trim().lowercase()) {
        "true", "1", "yes", "on" -> true
        "false", "0", "no", "off" -> false
        else -> null
    }
    else -> null
}

private fun httpStringMap(value: Any?): Map<String, String>? {
    val map = value as? Map<*, *> ?: return null
    val result = LinkedHashMap<String, String>()
    map.forEach { (key, item) ->
        val name = key?.toString()?.trim().orEmpty()
        if (name.isEmpty()) return@forEach
        result[name] = when (item) {
            null -> ""
            is String -> item
            is Map<*, *>, is List<*> -> httpJsonElement(item).toString()
            else -> item.toString()
        }
    }
    return result
}

private fun httpJsonArg(value: Any?): String? = when (value) {
    is Map<*, *>, is List<*> -> httpJsonElement(value).toString()
    is String -> value.trim().takeIf { it.isNotEmpty() }
    else -> null
}

private fun httpJsonElement(value: Any?): JsonElement = when (value) {
    null -> JsonNull
    is JsonElement -> value
    is Boolean -> JsonPrimitive(value)
    is Number -> JsonPrimitive(value)
    is String -> JsonPrimitive(value)
    is Map<*, *> -> buildJsonObject {
        value.forEach { (key, item) -> put(key?.toString().orEmpty(), httpJsonElement(item)) }
    }
    is Iterable<*> -> buildJsonArray { value.forEach { add(httpJsonElement(it)) } }
    is Array<*> -> buildJsonArray { value.forEach { add(httpJsonElement(it)) } }
    else -> JsonPrimitive(value.toString())
}
