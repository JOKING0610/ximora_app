package com.joking.jstudio_app.network

import com.joking.jstudio_app.data.ModelConfig
import com.joking.jstudio_app.data.ModelEndpoint
import com.joking.jstudio_app.data.ModelEndpointPolicy
import com.joking.jstudio_app.data.ProviderHealth
import com.joking.jstudio_app.util.FileLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

interface ChatStreamListener {
    fun onContent(text: String) {}
    fun onThinking(text: String) {}
    fun onToolCallPart(index: Int, id: String?, name: String?, argumentsFragment: String?) {}
    fun onFinish(reason: String?) {}
}

data class ChatUsage(
    val promptTokens: Int? = null,
    val completionTokens: Int? = null,
    val cachedReadTokens: Int? = null,
    val cachedWriteTokens: Int? = null,
)

data class ChatResult(
    val content: String,
    val thinking: String,
    val toolCalls: List<ToolCallDto>,
    val finishReason: String?,
    val usage: ChatUsage? = null,
)

class ChatHttpException(val status: Int, message: String) : IOException(message) {
    val retryable: Boolean get() = status == 429 || status >= 500
}

class ChatClient(
    private val baseUrl: String,
    private val apiKey: String,
    private val apiType: String = "openai",
    private val httpClient: OkHttpClient = defaultClient(baseUrl),
    private val alternatives: List<ModelEndpoint> = emptyList(),
) {

    constructor(model: ModelConfig) : this(
        baseUrl = model.baseUrl,
        apiKey = model.apiKey,
        apiType = model.series,
        httpClient = defaultClient(model.baseUrl),
        alternatives = model.alternatives,
    )

    private val json = Json { ignoreUnknownKeys = true }

    companion object {
        private const val MAX_RETRIES = 5
        private const val BASE_DELAY_MS = 1_000L
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        private val clients = java.util.concurrent.ConcurrentHashMap<String, OkHttpClient>()

        fun defaultClient(baseUrl: String = ""): OkHttpClient =
            clients.getOrPut(baseUrl) {
                OkHttpClient.Builder()
                    .connectTimeout(20, TimeUnit.SECONDS)
                    .readTimeout(0, TimeUnit.MILLISECONDS)
                    .writeTimeout(30, TimeUnit.SECONDS)
                    .retryOnConnectionFailure(false)
                    .build()
            }
    }

    suspend fun stream(request: ChatCompletionRequest, listener: ChatStreamListener): ChatResult {
        val endpoints = buildList {
            add(ModelEndpoint(baseUrl, apiKey, "primary"))
            addAll(alternatives)
        }
        var lastError: IOException? = null
        for ((index, endpoint) in endpoints.withIndex()) {
            val tracker = DeliveryTracker(listener)
            try {
                val result = streamAt(endpoint, request, tracker, endpoints.size > 1)
                ProviderHealth.markHealthy(endpoint.baseUrl)
                return result
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                lastError = e
                if (tracker.delivered) throw e
                if (e is ChatHttpException && !e.retryable) throw e
                ProviderHealth.markFailed(endpoint.baseUrl)
                if (index == endpoints.lastIndex) throw e
            }
        }
        throw lastError ?: IOException("联网请求失败")
    }

    private suspend fun streamAt(
        endpoint: ModelEndpoint,
        request: ChatCompletionRequest,
        listener: ChatStreamListener,
        fastFail: Boolean,
    ): ChatResult = when (ChatProtocol.from(apiType)) {
        ChatProtocol.ANTHROPIC ->
            AnthropicChatClient(endpoint.baseUrl, endpoint.apiKey, httpClient).stream(request, listener)
        ChatProtocol.GEMINI ->
            GeminiChatClient(endpoint.baseUrl, endpoint.apiKey, httpClient).stream(request, listener)
        ChatProtocol.OPENAI -> streamOpenAi(endpoint, request, listener, fastFail)
    }

    private class DeliveryTracker(private val inner: ChatStreamListener) : ChatStreamListener {
        @Volatile
        var delivered: Boolean = false

        override fun onContent(text: String) {
            delivered = true
            inner.onContent(text)
        }

        override fun onThinking(text: String) {
            delivered = true
            inner.onThinking(text)
        }

        override fun onToolCallPart(index: Int, id: String?, name: String?, argumentsFragment: String?) {
            delivered = true
            inner.onToolCallPart(index, id, name, argumentsFragment)
        }

        override fun onFinish(reason: String?) {
            inner.onFinish(reason)
        }
    }

    private suspend fun streamOpenAi(
        endpointInfo: ModelEndpoint,
        request: ChatCompletionRequest,
        listener: ChatStreamListener,
        fastFail: Boolean,
    ): ChatResult =
        withContext(Dispatchers.IO) {
            val endpoint = resolveEndpoint(endpointInfo.baseUrl)
                ?: throw IOException("模型接口地址不安全或无效（需 HTTPS 或本机回环 HTTP）")
            val safeKey = ModelEndpointPolicy.sanitizeKey(endpointInfo.apiKey, ModelEndpointPolicy.Source.CUSTOM)
                ?: throw IOException("模型 API key 含非法字符")
            val deliveredAny = AtomicBoolean(false)
            var lastError: IOException? = null
            val attempts = if (fastFail) 1 else MAX_RETRIES
            for (attempt in 0..attempts) {
                if (attempt > 0) delay(BASE_DELAY_MS shl (attempt - 1))
                try {
                    val acc = executeOnce(request, listener, deliveredAny, endpoint, safeKey)
                    listener.onFinish(acc.finishReason)
                    return@withContext acc.toResult()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IOException) {
                    lastError = e
                    if (deliveredAny.get()) throw e
                    if (e is ChatHttpException && !e.retryable) throw e
                }
            }
            throw lastError ?: IOException("联网请求失败")
        }

    private fun adaptThinking(request: ChatCompletionRequest): ChatCompletionRequest {
        if (request.thinking != null) return request
        val style = ThinkingParamStyle.resolve(request.thinkingMode, request.model, baseUrl)
        if (style == ThinkingParamStyle.EFFORT_ONLY) return request
        val on = request.thinkingEnabled || request.reasoning_effort != null
        return when (style) {
            ThinkingParamStyle.ENABLE_THINKING -> request.copy(
                reasoning_effort = null,
                enable_thinking = on,
            )
            ThinkingParamStyle.REASONING_OBJECT -> if (!on) {
                request.copy(reasoning_effort = null)
            } else {
                request.copy(
                    reasoning_effort = null,
                    reasoning = ReasoningDto(effort = request.reasoning_effort ?: "medium"),
                )
            }
            ThinkingParamStyle.THINKING_SWITCH -> request.copy(
                reasoning_effort = null,
                thinking = ThinkingDto(if (on) "enabled" else "disabled"),
            )
            ThinkingParamStyle.EFFORT_ONLY -> request
        }
    }

    private suspend fun executeOnce(
        request: ChatCompletionRequest,
        listener: ChatStreamListener,
        deliveredAny: AtomicBoolean,
        endpoint: String,
        safeKey: String,
    ): StreamAccumulator = suspendCancellableCoroutine { cont ->
        val outbound = adaptThinking(
            (if (SensitivityRedactor.enabled) {
                request.copy(messages = SensitivityRedactor.redactMessages(request.messages))
            } else request).copy(stream_options = StreamOptions()),
        )
        val body = json.encodeToString(outbound)
        val httpRequest = Request.Builder()
            .url(endpoint)
            .post(body.toRequestBody(JSON_MEDIA))
            .header("Accept", "text/event-stream")
            .apply { if (safeKey.isNotBlank()) header("Authorization", "Bearer $safeKey") }
            .build()
        FileLogger.log(
            "chat",
            "POST msgs=${outbound.messages.size} bodyLen=${body.length}",
        )

        val call = httpClient.newCall(httpRequest)
        cont.invokeOnCancellation { call.cancel() }

        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isCancelled) return
                FileLogger.logError("chat", "请求失败", e)
                cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    response.use { resp ->
                        if (!resp.isSuccessful) {
                            val body = resp.body?.string().orEmpty()
                            val msg = parseErrorMessage(body) ?: "HTTP ${resp.code}"
                            FileLogger.log("chat", "HTTP ${resp.code} 响应: $body")
                            cont.resumeWithException(ChatHttpException(resp.code, msg))
                            return
                        }
                        val acc = StreamAccumulator()
                        resp.body?.source()?.use { source ->
                            while (!cont.isCancelled) {
                                val line = try {
                                    source.readUtf8Line()
                                } catch (e: IOException) {
                                    if (acc.finishReason != null) break else throw e
                                } ?: break
                                if (!line.startsWith("data:")) continue
                                val payload = line.removePrefix("data:").trim()
                                if (payload.isEmpty()) continue
                                if (payload == "[DONE]") break
                                val chunk = try {
                                    json.decodeFromString<ChatCompletionChunk>(payload)
                                } catch (e: Exception) {
                                    continue
                                }
                                acc.accumulate(chunk, listener, deliveredAny)
                            }
                        }
                        val costHeader = resp.header("X-Cost-CNY")
                        acc.costCny = costHeader
                            ?: runCatching { resp.trailers()["X-Cost-CNY"] }.getOrNull()
                        if (cont.isCancelled) {
                            cont.cancel(CancellationException("流式请求已取消"))
                        } else {
                            FileLogger.log(
                                "chat",
                                "流式结束 finish=${acc.finishReason} contentLen=${acc.content.length} " +
                                    "thinkingLen=${acc.thinking.length} toolCalls=${acc.toolCalls.size}" +
                                    (acc.usage?.let {
                                        " usage: prompt=${it.prompt_tokens} cached=${it.cachedTokens}" +
                                            " cacheWrite=${it.prompt_cache_write_tokens ?: "-"}" +
                                            " completion=${it.completion_tokens}"
                                    } ?: "") +
                                    (acc.costCny?.takeIf { it.isNotBlank() }?.let { " cost=$it 元" } ?: "") +
                                    run {
                                        " heap≈${FileLogger.heapMb()}MB(dalvik-dirty)"
                                    },
                            )
                            cont.resume(acc)
                        }
                    }
                } catch (e: CancellationException) {
                    cont.cancel(e)
                } catch (e: Exception) {
                    if (cont.isCancelled) {
                        cont.cancel(e as? CancellationException ?: CancellationException("流式请求已取消"))
                    } else {
                        FileLogger.logError("chat", "读取流式响应失败", e)
                        cont.resumeWithException(e)
                    }
                }
            }
        })
    }

    private fun resolveEndpoint(target: String = baseUrl): String? =
        ModelEndpointPolicy.chatCompletionsUrl(target, ModelEndpointPolicy.Source.CUSTOM)

    private fun parseErrorMessage(body: String): String? {
        if (body.isBlank()) return null
        GatewayErrors.parse(body)?.let { return it }
        return try {
            val root = json.parseToJsonElement(body)
            val error = root.jsonObject["error"]
            val msg = when {
                error is JsonObject && error["message"] is JsonPrimitive ->
                    (error["message"] as JsonPrimitive).content
                root.jsonObject["message"] is JsonPrimitive ->
                    (root.jsonObject["message"] as JsonPrimitive).content
                else -> null
            }
            msg?.takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            null
        }
    }
}

class StreamAccumulator {
    private val contentBuilder = StringBuilder()
    private val thinkingBuilder = StringBuilder()
    private val toolCallsMap = LinkedHashMap<Int, MutableToolCall>()
    var finishReason: String? = null
        private set
    var usage: UsageDto? = null
        private set
    var costCny: String? = null

    val content: String get() = contentBuilder.toString()
    val thinking: String get() = thinkingBuilder.toString()
    val toolCalls: List<ToolCallDto> get() = toolCallsMap.values.map { it.toDto() }

    fun accumulate(
        chunk: ChatCompletionChunk,
        listener: ChatStreamListener,
        deliveredAny: AtomicBoolean,
    ) {
        chunk.usage?.let { usage = it }
        for (choice in chunk.choices) {
            if (!choice.finish_reason.isNullOrEmpty()) finishReason = choice.finish_reason
            val delta = choice.delta
            if (!delta.content.isNullOrEmpty()) {
                contentBuilder.append(delta.content)
                listener.onContent(delta.content)
                deliveredAny.set(true)
            }
            val reasoning = extractThinkingText(delta.reasoning_content)
                ?: extractThinkingText(delta.reasoning)
                ?: extractThinkingText(delta.reasoning_details)
                ?: extractThinkingText(delta.thinking)
                ?: extractThinkingText(delta.analysis)
            if (!reasoning.isNullOrEmpty()) {
                thinkingBuilder.append(reasoning)
                listener.onThinking(reasoning)
                deliveredAny.set(true)
            }
            delta.tool_calls?.forEach { tc ->
                val index = tc.index ?: 0
                val acc = toolCallsMap.getOrPut(index) { MutableToolCall() }
                tc.id?.takeIf { it.isNotBlank() }?.let { acc.id = it }
                tc.function?.name?.takeIf { it.isNotBlank() }?.let { acc.name = it }
                tc.function?.arguments?.let { acc.arguments.append(it) }
                listener.onToolCallPart(index, tc.id, tc.function?.name, tc.function?.arguments)
                deliveredAny.set(true)
            }
        }
    }

    fun toResult(): ChatResult = ChatResult(
        content = content,
        thinking = thinking,
        toolCalls = toolCalls,
        finishReason = finishReason,
        usage = usage?.let {
            ChatUsage(
                promptTokens = it.prompt_tokens,
                completionTokens = it.completion_tokens,
                cachedReadTokens = it.prompt_cache_read_tokens ?: it.prompt_tokens_details?.cached_tokens,
                cachedWriteTokens = 0,
            )
        },
    )
}

private class MutableToolCall {
    var id: String = ""
    var name: String = ""
    val arguments = StringBuilder()

    fun toDto(): ToolCallDto =
        ToolCallDto(id = id, function = FunctionDto(name = name, arguments = arguments.toString()))
}
