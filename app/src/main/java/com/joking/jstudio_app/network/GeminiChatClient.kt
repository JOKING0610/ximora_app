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

internal class GeminiChatClient(
    private val baseUrl: String,
    private val apiKey: String,
    private val httpClient: OkHttpClient,
) {

    companion object {
        private const val TAG = "chat"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }

    suspend fun stream(request: ChatCompletionRequest, listener: ChatStreamListener): ChatResult =
        withContext(Dispatchers.IO) {
            val endpoint = ModelEndpointPolicy.geminiStreamUrl(
                baseUrl,
                request.model,
                ModelEndpointPolicy.Source.CUSTOM,
            ) ?: throw IOException("模型接口地址不安全或无效（需 HTTPS 或本机回环 HTTP）")
            val safeKey = ModelEndpointPolicy.sanitizeKey(apiKey, ModelEndpointPolicy.Source.CUSTOM)
                ?: throw IOException("模型 API key 含非法字符")
            val payload = buildPayload(request)
            val body = payload.toString()
            FileLogger.log(TAG, "POST gemini msgs=${request.messages.size} bodyLen=${body.length}")
            val delivered = AtomicBoolean(false)
            val result = executeChatWithRetries(TAG, delivered) {
                executeOnce(endpoint, safeKey, body, listener, delivered)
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
            .apply {
                if (safeKey.isNotBlank()) {
                    header("x-goog-api-key", safeKey)
                    header("Authorization", "Bearer $safeKey")
                }
            }
            .build()
        val call = httpClient.newCall(httpRequest)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isCancelled) return
                FileLogger.logError(TAG, "Gemini 请求失败", e)
                cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    response.use { resp ->
                        if (!resp.isSuccessful) {
                            val text = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
                            val msg = parseChatErrorMessage(text) ?: "HTTP ${resp.code}"
                            FileLogger.log(TAG, "Gemini HTTP ${resp.code} 响应: $text")
                            cont.resumeWithException(ChatHttpException(resp.code, msg))
                            return
                        }
                        val acc = GeminiAccumulator()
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
                                "流式结束(gemini) finish=${acc.finishReason} contentLen=${acc.contentLength} " +
                                    "thinkingLen=${acc.thinkingLength} toolCalls=${acc.toolCallCount}" +
                                    " usage: prompt=${acc.promptTokens} cached=${acc.cachedTokens}" +
                                    " completion=${acc.completionTokens}",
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
                        FileLogger.logError(TAG, "读取 Gemini 流式响应失败", e)
                        cont.resumeWithException(e)
                    }
                }
            }
        })
    }

    private fun buildPayload(request: ChatCompletionRequest): JsonObject {
        val system = chatSystemText(request.messages)
        val contents = buildContents(request.messages)
        val explicitThinking = request.thinking?.type
        val thinkingForbidden = explicitThinking.equals("disabled", ignoreCase = true)
        val thinkingRequested = explicitThinking.equals("enabled", ignoreCase = true)
        val capable = geminiThinkingCapable(request.model)
        val thinkingEnabled = thinkingRequested ||
            (!thinkingForbidden && (request.thinkingEnabled || request.reasoning_effort != null) && capable)
        val tools = request.tools
            ?.mapNotNull { tool ->
                val fn = tool.function
                if (fn.name.isBlank()) null else buildJsonObject {
                    put("name", fn.name)
                    if (fn.description.isNotBlank()) put("description", fn.description)
                    val schema = fn.parameters
                    put(
                        "parameters",
                        if (schema.isEmpty()) {
                            buildJsonObject {
                                put("type", "object")
                                putJsonObject("properties") {}
                            }
                        } else {
                            schema
                        },
                    )
                }
            }
            .orEmpty()
        return buildJsonObject {
            put("contents", contents)
            if (system.isNotBlank()) {
                putJsonObject("systemInstruction") {
                    putJsonArray("parts") {
                        add(buildJsonObject { put("text", system) })
                    }
                }
            }
            putJsonObject("generationConfig") {
                if (request.temperature.isFinite()) put("temperature", request.temperature)
                if (request.top_p.isFinite()) put("topP", request.top_p)
                request.max_tokens?.takeIf { it > 0 }
                    ?.coerceAtMost(32_768)
                    ?.let { put("maxOutputTokens", it) }
                if (thinkingEnabled) {
                    putJsonObject("thinkingConfig") {
                        if (isGemini3(request.model)) {
                            put(
                                "thinkingLevel",
                                when (request.reasoning_effort?.lowercase()) {
                                    "high", "xhigh", "max", "extended" -> "high"
                                    "medium" -> "medium"
                                    else -> "low"
                                },
                            )
                        } else {
                            put("thinkingBudget", thinkingBudget(request.reasoning_effort))
                        }
                        put("includeThoughts", true)
                    }
                } else if (thinkingForbidden && capable) {
                    putJsonObject("thinkingConfig") {
                        if (isGemini3(request.model)) {
                            put("thinkingLevel", "low")
                        } else {
                            put("thinkingBudget", 0)
                        }
                        put("includeThoughts", false)
                    }
                }
            }
            if (tools.isNotEmpty()) {
                putJsonArray("tools") {
                    add(buildJsonObject { put("functionDeclarations", JsonArray(tools)) })
                }
            }
        }
    }

    private fun buildContents(messages: List<ChatMessage>): JsonArray = buildJsonArray {
        val toolNames = HashMap<String, String>()
        for (message in messages) {
            when (message.role) {
                "system" -> {}
                "assistant" -> {
                    val parts = buildJsonArray {
                        val text = chatContentText(message.content)
                        if (text.isNotBlank()) add(buildJsonObject { put("text", text) })
                        message.tool_calls.orEmpty().forEach { call ->
                            toolNames[call.id] = call.function.name
                            add(buildJsonObject {
                                putJsonObject("functionCall") {
                                    put("name", call.function.name)
                                    put("args", parseChatToolArguments(call.function.arguments))
                                }
                            })
                        }
                    }
                    if (parts.isNotEmpty()) {
                        add(buildJsonObject { put("role", "model"); put("parts", parts) })
                    }
                }
                "tool" -> {
                    val id = message.tool_call_id.orEmpty()
                    val name = message.name?.takeIf { it.isNotBlank() }
                        ?: toolNames[id].orEmpty()
                    if (name.isBlank()) continue
                    val parts = buildJsonArray {
                        add(buildJsonObject {
                            putJsonObject("functionResponse") {
                                put("name", name)
                                putJsonObject("response") {
                                    put("result", chatContentText(message.content))
                                }
                            }
                        })
                        inlineImageParts(message.content)?.forEach { add(it) }
                    }
                    add(buildJsonObject { put("role", "user"); put("parts", parts) })
                }
                else -> {
                    val parts = userParts(message.content)
                    if (parts.isNotEmpty()) {
                        add(buildJsonObject { put("role", "user"); put("parts", parts) })
                    }
                }
            }
        }
    }

    private fun userParts(element: JsonElement?): JsonArray = buildJsonArray {
        when (element) {
            is JsonArray -> element.forEach { part ->
                val obj = part as? JsonObject ?: return@forEach
                when (obj["type"].chatTextOrNull()) {
                    "text" -> obj["text"].chatTextOrNull()?.takeIf { it.isNotBlank() }?.let {
                        add(buildJsonObject { put("text", it) })
                    }
                    "image_url" -> {
                        val url = obj["image_url"].chatObjOrNull()?.get("url").chatTextOrNull().orEmpty()
                        inlineImagePart(url)?.let { add(it) }
                    }
                }
            }
            else -> chatContentText(element).takeIf { it.isNotBlank() }?.let {
                add(buildJsonObject { put("text", it) })
            }
        }
    }

    private fun inlineImageParts(element: JsonElement?): List<JsonElement>? {
        if (element !is JsonArray) return null
        val parts = element.mapNotNull { part ->
            val obj = part as? JsonObject ?: return@mapNotNull null
            if (obj["type"].chatTextOrNull() != "image_url") return@mapNotNull null
            val url = obj["image_url"].chatObjOrNull()?.get("url").chatTextOrNull().orEmpty()
            inlineImagePart(url)
        }
        return parts.takeIf { it.isNotEmpty() }
    }

    private fun inlineImagePart(url: String): JsonObject? {
        val inline = parseInlineImage(url) ?: return null
        return buildJsonObject {
            putJsonObject("inlineData") {
                put("mimeType", inline.mimeType)
                put("data", inline.base64)
            }
        }
    }

    private fun geminiThinkingCapable(model: String): Boolean {
        val id = model.lowercase()
        return id.contains("gemini-2.5") ||
            id.contains("gemini-2-5") ||
            id.contains("gemini-3") ||
            id.contains("thinking")
    }

    private fun isGemini3(model: String): Boolean =
        model.lowercase().contains("gemini-3")

    private fun thinkingBudget(effort: String?): Int = when (effort?.lowercase()) {
        "none" -> 0
        "low" -> 1024
        "high", "xhigh", "max", "extended" -> 24576
        else -> 8192
    }
}

private class GeminiAccumulator {

    private val content = StringBuilder()
    private val thinking = StringBuilder()
    private val toolCalls = ArrayList<ToolCallDto>()
    private var sawFinish = false
    var finishReason: String? = null
        private set
    var promptTokens: Int = 0
        private set
    var completionTokens: Int = 0
        private set
    var cachedTokens: Int = 0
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
        payload["error"].chatObjOrNull()?.let { error ->
            val message = error["message"].chatTextOrNull() ?: "Gemini 流式响应错误"
            val status = error["code"].chatIntOrNull()?.takeIf { it in 400..599 } ?: 400
            throw ChatHttpException(status, message)
        }
        payload["usageMetadata"].chatObjOrNull()?.let { usage ->
            sawUsage = true
            promptTokens = usage["promptTokenCount"].chatIntOrNull() ?: promptTokens
            completionTokens = usage["candidatesTokenCount"].chatIntOrNull() ?: completionTokens
            cachedTokens = usage["cachedContentTokenCount"].chatIntOrNull() ?: cachedTokens
        }
        val candidates = payload["candidates"].chatArrayOrNull()
        if (candidates.isNullOrEmpty()) {
            val blockReason = payload["promptFeedback"].chatObjOrNull()
                ?.get("blockReason").chatTextOrNull()
            if (!blockReason.isNullOrBlank()) finishReason = "content_filter"
            return
        }
        for (candidate in candidates) {
            val obj = candidate as? JsonObject ?: continue
            obj["content"].chatObjOrNull()?.get("parts").chatArrayOrNull()?.forEach { part ->
                val partObj = part as? JsonObject ?: return@forEach
                val text = partObj["text"].chatTextOrNull()
                if (!text.isNullOrEmpty()) {
                    if (partObj["thought"].chatBoolOrNull() == true) {
                        thinking.append(text)
                        listener.onThinking(text)
                    } else {
                        content.append(text)
                        listener.onContent(text)
                    }
                    delivered.set(true)
                }
                partObj["functionCall"].chatObjOrNull()?.let { call ->
                    val name = call["name"].chatTextOrNull().orEmpty()
                    if (name.isBlank()) return@let
                    val id = "gemini_${toolCalls.size}_${System.nanoTime()}"
                    val args = call["args"].chatObjOrNull() ?: JsonObject(emptyMap())
                    val argsText = args.toString()
                    toolCalls.add(
                        ToolCallDto(id = id, function = FunctionDto(name = name, arguments = argsText)),
                    )
                    listener.onToolCallPart(toolCalls.lastIndex, id, name, argsText)
                    delivered.set(true)
                }
            }
            val reason = obj["finishReason"].chatTextOrNull()
            if (!reason.isNullOrBlank()) {
                sawFinish = true
                finishReason = mapFinishReason(reason)
            }
        }
    }

    fun toResult(): ChatResult {
        val calls = toolCalls.toList()
        return ChatResult(
            content = content.toString(),
            thinking = thinking.toString(),
            toolCalls = calls,
            finishReason = when {
                calls.isNotEmpty() -> "tool_calls"
                sawFinish -> finishReason
                else -> finishReason
            },
            usage = if (sawUsage) {
                ChatUsage(
                    promptTokens = promptTokens,
                    completionTokens = completionTokens,
                    cachedReadTokens = cachedTokens,
                    cachedWriteTokens = 0,
                )
            } else {
                null
            },
        )
    }

    private fun mapFinishReason(reason: String): String = when (reason.uppercase()) {
        "MAX_TOKENS" -> "length"
        "SAFETY", "RECITATION", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII" -> "content_filter"
        "STOP", "FINISH_REASON_UNSPECIFIED" -> "stop"
        else -> reason.lowercase()
    }
}
