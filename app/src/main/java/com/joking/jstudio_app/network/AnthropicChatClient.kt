package com.joking.jstudio_app.network

import com.joking.jstudio_app.data.ModelEndpointPolicy
import com.joking.jstudio_app.util.FileLogger
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

internal class AnthropicChatClient(
    private val baseUrl: String,
    private val apiKey: String,
    private val httpClient: OkHttpClient,
) {

    companion object {
        private const val TAG = "chat"
        private const val ANTHROPIC_VERSION = "2023-06-01"
        private const val DEFAULT_MAX_TOKENS = 4096
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }

    suspend fun stream(request: ChatCompletionRequest, listener: ChatStreamListener): ChatResult =
        withContext(Dispatchers.IO) {
            val root = ModelEndpointPolicy.apiRoot(baseUrl, ModelEndpointPolicy.Source.CUSTOM)
                ?: throw IOException("模型接口地址不安全或无效（需 HTTPS 或本机回环 HTTP）")
            val safeKey = ModelEndpointPolicy.sanitizeKey(apiKey, ModelEndpointPolicy.Source.CUSTOM)
                ?: throw IOException("模型 API key 含非法字符")
            val payload = buildPayload(request)
            val body = payload.toString()
            FileLogger.log(TAG, "POST anthropic msgs=${request.messages.size} bodyLen=${body.length}")
            val delivered = AtomicBoolean(false)
            val result = executeChatWithRetries(TAG, delivered) {
                executeOnce("$root/messages", safeKey, body, listener, delivered)
            }
            listener.onFinish(result.finishReason)
            result
        }

    private suspend fun executeOnce(
        endpoint: String,
        safeKey: String,
        body: String,
        listener: ChatStreamListener,
        delivered: AtomicBoolean,
    ): ChatResult = suspendCancellableCoroutine { cont ->
        val httpRequest = Request.Builder()
            .url(endpoint)
            .post(body.toRequestBody(JSON_MEDIA))
            .header("Accept", "text/event-stream")
            .header("anthropic-version", ANTHROPIC_VERSION)
            .apply {
                if (safeKey.isNotBlank()) {
                    header("x-api-key", safeKey)
                    header("Authorization", "Bearer $safeKey")
                }
            }
            .build()
        val call = httpClient.newCall(httpRequest)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isCancelled) return
                FileLogger.logError(TAG, "Anthropic 请求失败", e)
                cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    response.use { resp ->
                        if (!resp.isSuccessful) {
                            val text = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
                            val msg = parseChatErrorMessage(text) ?: "HTTP ${resp.code}"
                            FileLogger.log(TAG, "Anthropic HTTP ${resp.code} 响应: $text")
                            cont.resumeWithException(ChatHttpException(resp.code, msg))
                            return
                        }
                        val acc = AnthropicAccumulator()
                        resp.body?.source()?.use { source ->
                            while (!cont.isCancelled) {
                                val line = try {
                                    source.readUtf8Line()
                                } catch (e: IOException) {
                                    if (acc.finishReason != null) break else throw e
                                } ?: break
                                if (!line.startsWith("data:")) continue
                                val payloadText = line.removePrefix("data:").trim()
                                if (payloadText.isEmpty()) continue
                                if (payloadText == "[DONE]") break
                                val obj = runCatching {
                                    chatProtocolJson.parseToJsonElement(payloadText) as? JsonObject
                                }.getOrNull() ?: continue
                                acc.consume(obj, listener, delivered)
                            }
                        }
                        if (cont.isCancelled) {
                            cont.cancel(CancellationException("流式请求已取消"))
                        } else {
                            FileLogger.log(
                                TAG,
                                "流式结束(anthropic) finish=${acc.finishReason} contentLen=${acc.contentLength} " +
                                    "thinkingLen=${acc.thinkingLength} toolCalls=${acc.toolCallCount}" +
                                    " usage: prompt=${acc.inputTokens} cached=${acc.cacheReadTokens}" +
                                    " cacheWrite=${acc.cacheWriteTokens} completion=${acc.outputTokens}",
                            )
                            cont.resume(acc.toResult())
                        }
                    }
                } catch (e: CancellationException) {
                    cont.cancel(e)
                } catch (e: Exception) {
                    if (cont.isCancelled) {
                        cont.cancel(e as? CancellationException ?: CancellationException("流式请求已取消"))
                    } else {
                        FileLogger.logError(TAG, "读取 Anthropic 流式响应失败", e)
                        cont.resumeWithException(e)
                    }
                }
            }
        })
    }

    private fun buildPayload(request: ChatCompletionRequest): JsonObject {
        val maxTokens = anthropicMaxTokens(
            request.model,
            request.max_tokens?.takeIf { it > 0 } ?: DEFAULT_MAX_TOKENS,
        )
        val explicitThinking = request.thinking?.type
        val thinkingForbidden = explicitThinking.equals("disabled", ignoreCase = true)
        val thinkingRequested = explicitThinking.equals("enabled", ignoreCase = true)
        val thinkingEnabled = thinkingRequested ||
            (!thinkingForbidden && (request.thinkingEnabled || request.reasoning_effort != null) &&
                anthropicThinkingCapable(request.model))
        val effort = request.reasoning_effort?.lowercase()
        val adaptiveThinking = thinkingEnabled && effort == "adaptive"
        val desiredBudget = when (effort) {
            "low" -> 4096
            "medium" -> 8192
            "high", "xhigh", "extended" -> 16384
            "max" -> 32768
            else -> 8192
        }
        val budget = minOf(desiredBudget, maxTokens - 1024)
        val enableThinking = thinkingEnabled && (adaptiveThinking || budget >= 1024)
        val system = chatSystemText(request.messages)
        val messages = buildMessages(request.messages)
        val tools = request.tools
            ?.mapNotNull { tool ->
                val fn = tool.function
                if (fn.name.isBlank()) null else buildJsonObject {
                    put("name", fn.name)
                    if (fn.description.isNotBlank()) put("description", fn.description)
                    put("input_schema", fn.parameters)
                }
            }
            .orEmpty()
        return buildJsonObject {
            put("model", request.model)
            put("max_tokens", maxTokens)
            if (system.isNotBlank()) put("system", system)
            put("messages", messages)
            put("stream", true)
            if (enableThinking) {
                putJsonObject("thinking") {
                    if (adaptiveThinking) {
                        put("type", "adaptive")
                    } else {
                        put("type", "enabled")
                        put("budget_tokens", budget)
                    }
                }
            } else {
                if (request.temperature.isFinite()) put("temperature", request.temperature)
                if (request.top_p.isFinite()) put("top_p", request.top_p)
            }
            if (tools.isNotEmpty()) put("tools", JsonArray(tools))
        }
    }

    private fun buildMessages(messages: List<ChatMessage>): JsonArray {
        val out = buildJsonArray {
            val toolNames = HashMap<String, String>()
            for (message in messages) {
                when (message.role) {
                    "system" -> {}
                    "assistant" -> {
                        val blocks = buildJsonArray {
                            val text = chatContentText(message.content)
                            if (text.isNotBlank()) {
                                add(buildJsonObject { put("type", "text"); put("text", text) })
                            }
                            message.tool_calls.orEmpty().forEach { call ->
                                toolNames[call.id] = call.function.name
                                add(buildJsonObject {
                                    put("type", "tool_use")
                                    put("id", call.id)
                                    put("name", call.function.name)
                                    put("input", parseChatToolArguments(call.function.arguments))
                                })
                            }
                        }
                        if (blocks.isNotEmpty()) {
                            add(buildJsonObject { put("role", "assistant"); put("content", blocks) })
                        }
                    }
                    "tool" -> {
                        val id = message.tool_call_id.orEmpty()
                        val name = message.name?.takeIf { it.isNotBlank() }
                            ?: toolNames[id].orEmpty()
                        if (id.isBlank() && name.isBlank()) continue
                        val resultContent = toolResultContent(message.content)
                        add(buildJsonObject {
                            put("role", "user")
                            put("content", buildJsonArray {
                                add(buildJsonObject {
                                    put("type", "tool_result")
                                    put("tool_use_id", id)
                                    put("content", resultContent)
                                })
                            })
                        })
                    }
                    else -> {
                        val blocks = userContentBlocks(message.content)
                        if (blocks.isNotEmpty()) {
                            add(buildJsonObject { put("role", "user"); put("content", blocks) })
                        }
                    }
                }
            }
        }
        return out
    }

    private fun userContentBlocks(element: JsonElement?): JsonArray = buildJsonArray {
        when (element) {
            is JsonArray -> element.forEach { part ->
                val obj = part as? JsonObject ?: return@forEach
                when (obj["type"].chatTextOrNull()) {
                    "text" -> obj["text"].chatTextOrNull()?.takeIf { it.isNotBlank() }?.let {
                        add(buildJsonObject { put("type", "text"); put("text", it) })
                    }
                    "image_url" -> {
                        val url = obj["image_url"].chatObjOrNull()?.get("url").chatTextOrNull()
                        imageBlock(url.orEmpty())?.let { add(it) }
                    }
                }
            }
            else -> chatContentText(element).takeIf { it.isNotBlank() }?.let {
                add(buildJsonObject { put("type", "text"); put("text", it) })
            }
        }
    }

    private fun toolResultContent(element: JsonElement?): JsonElement {
        if (element !is JsonArray) {
            return JsonPrimitive(chatContentText(element))
        }
        val blocks = buildJsonArray {
            element.forEach { part ->
                val obj = part as? JsonObject ?: return@forEach
                when (obj["type"].chatTextOrNull()) {
                    "text" -> obj["text"].chatTextOrNull()?.takeIf { it.isNotBlank() }?.let {
                        add(buildJsonObject { put("type", "text"); put("text", it) })
                    }
                    "image_url" -> {
                        val url = obj["image_url"].chatObjOrNull()?.get("url").chatTextOrNull()
                        imageBlock(url.orEmpty())?.let { add(it) }
                    }
                }
            }
        }
        return if (blocks.isEmpty()) JsonPrimitive(chatContentText(element)) else blocks
    }

    private fun imageBlock(url: String): JsonObject? {
        if (url.isBlank()) return null
        val inline = parseInlineImage(url)
        if (inline != null) {
            return buildJsonObject {
                put("type", "image")
                putJsonObject("source") {
                    put("type", "base64")
                    put("media_type", inline.mimeType)
                    put("data", inline.base64)
                }
            }
        }
        if (url.startsWith("https://", ignoreCase = true)) {
            return buildJsonObject {
                put("type", "image")
                putJsonObject("source") {
                    put("type", "url")
                    put("url", url)
                }
            }
        }
        return null
    }

    private fun anthropicThinkingCapable(model: String): Boolean {
        val id = model.lowercase()
        return id.contains("claude-3-7") ||
            id.contains("claude-sonnet-4") ||
            id.contains("claude-opus-4") ||
            id.contains("claude-haiku-4") ||
            id.contains("claude-4")
    }

    private fun anthropicMaxTokens(model: String, requested: Int): Int {
        val id = model.lowercase()
        val cap = when {
            id.contains("claude-3-7") ||
                id.contains("claude-sonnet-4") ||
                id.contains("claude-opus-4") ||
                id.contains("claude-haiku-4") -> 64_000
            else -> 8_192
        }
        return requested.coerceIn(1, cap)
    }
}

private class AnthropicAccumulator {

    private val content = StringBuilder()
    private val thinking = StringBuilder()
    private val toolCalls = LinkedHashMap<Int, ToolCallBuilder>()
    var finishReason: String? = null
        private set
    var inputTokens: Int = 0
        private set
    var outputTokens: Int = 0
        private set
    var cacheReadTokens: Int = 0
        private set
    var cacheWriteTokens: Int = 0
        private set
    private var sawUsage = false

    val contentLength: Int get() = content.length
    val thinkingLength: Int get() = thinking.length
    val toolCallCount: Int get() = toolCalls.size

    fun consume(
        payload: JsonObject,
        listener: ChatStreamListener,
        delivered: AtomicBoolean,
    ) {
        when (payload["type"].chatTextOrNull()) {
            "message_start" -> {
                val usage = payload["message"].chatObjOrNull()?.get("usage").chatObjOrNull()
                usage?.let {
                    sawUsage = true
                    inputTokens = it["input_tokens"].chatIntOrNull() ?: 0
                    cacheReadTokens = it["cache_read_input_tokens"].chatIntOrNull() ?: 0
                    cacheWriteTokens = it["cache_creation_input_tokens"].chatIntOrNull() ?: 0
                }
            }
            "content_block_start" -> {
                val index = payload["index"].chatIntOrNull() ?: 0
                val block = payload["content_block"].chatObjOrNull() ?: return
                when (block["type"].chatTextOrNull()) {
                    "text" -> block["text"].chatTextOrNull()?.takeIf { it.isNotEmpty() }?.let {
                        content.append(it)
                        listener.onContent(it)
                        delivered.set(true)
                    }
                    "thinking" -> block["thinking"].chatTextOrNull()?.takeIf { it.isNotEmpty() }?.let {
                        thinking.append(it)
                        listener.onThinking(it)
                        delivered.set(true)
                    }
                    "tool_use" -> {
                        val call = ToolCallBuilder(
                            id = block["id"].chatTextOrNull().orEmpty(),
                            name = block["name"].chatTextOrNull().orEmpty(),
                        )
                        toolCalls[index] = call
                        listener.onToolCallPart(index, call.id, call.name, null)
                        delivered.set(true)
                    }
                }
            }
            "content_block_delta" -> {
                val index = payload["index"].chatIntOrNull() ?: 0
                val delta = payload["delta"].chatObjOrNull() ?: return
                when (delta["type"].chatTextOrNull()) {
                    "text_delta" -> delta["text"].chatTextOrNull()?.takeIf { it.isNotEmpty() }?.let {
                        content.append(it)
                        listener.onContent(it)
                        delivered.set(true)
                    }
                    "thinking_delta" -> delta["thinking"].chatTextOrNull()?.takeIf { it.isNotEmpty() }?.let {
                        thinking.append(it)
                        listener.onThinking(it)
                        delivered.set(true)
                    }
                    "input_json_delta" -> {
                        val fragment = delta["partial_json"].chatTextOrNull().orEmpty()
                        toolCalls.getOrPut(index) { ToolCallBuilder() }.arguments.append(fragment)
                        listener.onToolCallPart(index, null, null, fragment)
                        delivered.set(true)
                    }
                }
            }
            "message_delta" -> {
                finishReason = mapStopReason(
                    payload["delta"].chatObjOrNull()?.get("stop_reason").chatTextOrNull(),
                )
                payload["usage"].chatObjOrNull()?.let {
                    sawUsage = true
                    outputTokens = it["output_tokens"].chatIntOrNull() ?: outputTokens
                    inputTokens = it["input_tokens"].chatIntOrNull() ?: inputTokens
                    cacheReadTokens = it["cache_read_input_tokens"].chatIntOrNull() ?: cacheReadTokens
                    cacheWriteTokens = it["cache_creation_input_tokens"].chatIntOrNull() ?: cacheWriteTokens
                }
            }
            "error" -> {
                val error = payload["error"].chatObjOrNull()
                val message = error?.get("message").chatTextOrNull()
                    ?.takeIf { it.isNotBlank() } ?: "Anthropic 流式响应错误"
                val status = when (error?.get("type").chatTextOrNull()) {
                    "overloaded_error" -> 529
                    "rate_limit_error" -> 429
                    "api_error" -> 500
                    else -> 400
                }
                throw ChatHttpException(status, message)
            }
        }
    }

    fun toResult(): ChatResult {
        val calls = toolCalls.entries.map { (index, call) ->
            ToolCallDto(
                id = call.id.ifBlank { "tool_$index" },
                function = FunctionDto(
                    name = call.name,
                    arguments = call.arguments.toString().ifBlank { "{}" },
                ),
            )
        }
        return ChatResult(
            content = content.toString(),
            thinking = thinking.toString(),
            toolCalls = calls,
            finishReason = finishReason ?: if (calls.isNotEmpty()) "tool_calls" else null,
            usage = if (sawUsage) {
                ChatUsage(
                    promptTokens = inputTokens + cacheReadTokens + cacheWriteTokens,
                    completionTokens = outputTokens,
                    cachedReadTokens = cacheReadTokens,
                    cachedWriteTokens = cacheWriteTokens,
                )
            } else {
                null
            },
        )
    }

    private fun mapStopReason(reason: String?): String? = when (reason) {
        null -> null
        "end_turn", "stop_sequence", "pause_turn" -> "stop"
        "max_tokens" -> "length"
        "tool_use" -> "tool_calls"
        "refusal" -> "content_filter"
        else -> reason
    }
}

private class ToolCallBuilder(
    val id: String = "",
    val name: String = "",
) {
    val arguments = StringBuilder()
}
