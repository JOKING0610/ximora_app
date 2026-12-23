package com.joking.jstudio_app.network

import com.joking.jstudio_app.util.FileLogger
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

internal val chatProtocolJson = Json { ignoreUnknownKeys = true }

internal fun JsonElement?.chatTextOrNull(): String? =
    (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content

internal fun JsonElement?.chatObjOrNull(): JsonObject? = this as? JsonObject

internal fun JsonElement?.chatArrayOrNull(): JsonArray? = this as? JsonArray

internal fun JsonElement?.chatIntOrNull(): Int? = chatTextOrNull()?.trim()?.toIntOrNull()

internal fun JsonElement?.chatBoolOrNull(): Boolean? = when (chatTextOrNull()?.trim()?.lowercase()) {
    "true", "1" -> true
    "false", "0" -> false
    else -> null
}

internal fun chatContentText(element: JsonElement?): String = when (element) {
    null -> ""
    is JsonPrimitive -> if (element is JsonNull) "" else element.content
    is JsonArray -> element.joinToString("") { part ->
        val obj = part as? JsonObject ?: return@joinToString ""
        val type = obj["type"].chatTextOrNull()
        if (type == null || type == "text") obj["text"].chatTextOrNull().orEmpty() else ""
    }
    else -> ""
}

internal fun chatSystemText(messages: List<ChatMessage>): String =
    messages.asSequence()
        .filter { it.role == "system" }
        .map { chatContentText(it.content).trim() }
        .filter { it.isNotEmpty() }
        .joinToString("\n\n")

internal fun parseChatToolArguments(raw: String): JsonObject =
    runCatching { chatProtocolJson.parseToJsonElement(raw) as? JsonObject }.getOrNull()
        ?: JsonObject(emptyMap())

internal class InlineImage(val mimeType: String, val base64: String)

internal fun parseInlineImage(url: String): InlineImage? {
    if (!url.startsWith("data:", ignoreCase = true)) return null
    val comma = url.indexOf(',')
    if (comma <= 5) return null
    val meta = url.substring(5, comma)
    if (!meta.contains("base64", ignoreCase = true)) return null
    val mime = meta.substringBefore(';').trim().ifBlank { "image/png" }
    val data = url.substring(comma + 1).trim()
    if (data.isEmpty()) return null
    return InlineImage(mimeType = mime, base64 = data)
}

internal fun parseChatErrorMessage(body: String): String? {
    if (body.isBlank()) return null
    GatewayErrors.parse(body)?.let { return it }
    return runCatching {
        val root = chatProtocolJson.parseToJsonElement(body).jsonObject
        val error = root["error"]
        val msg = when {
            error is JsonObject && error["message"] is JsonPrimitive ->
                (error["message"] as JsonPrimitive).content
            root["message"] is JsonPrimitive ->
                (root["message"] as JsonPrimitive).content
            else -> null
        }
        msg?.takeIf { it.isNotBlank() }
    }.getOrNull()
}

internal fun extractThinkingText(element: JsonElement?, depth: Int = 0): String? {
    if (element == null || depth > 5) return null
    return when (element) {
        is JsonNull -> null
        is JsonPrimitive -> element.content.takeIf { it.isNotBlank() }
        is JsonArray -> {
            val parts = element.mapNotNull { extractThinkingText(it, depth + 1) }
            parts.joinToString("").takeIf { it.isNotBlank() }
        }
        is JsonObject -> {
            for (key in listOf(
                "reasoning_content",
                "reasoning",
                "thinking",
                "text",
                "content",
                "summary",
                "analysis",
                "delta",
            )) {
                extractThinkingText(element[key], depth + 1)?.let { return it }
            }
            null
        }
        else -> null
    }
}

internal enum class ThinkingParamStyle {
    EFFORT_ONLY,
    ENABLE_THINKING,
    REASONING_OBJECT,
    THINKING_SWITCH,
    ;

    companion object {
        fun resolve(mode: String?, model: String, baseUrl: String): ThinkingParamStyle {
            val raw = mode?.trim()?.lowercase().orEmpty()
            return when (raw) {
                "enable_thinking", "enable-thinking", "qwen" -> ENABLE_THINKING
                "reasoning", "reasoning_object", "openrouter" -> REASONING_OBJECT
                "thinking", "thinking_switch", "switch" -> THINKING_SWITCH
                "effort", "reasoning_effort" -> EFFORT_ONLY
                else -> detect(model, baseUrl)
            }
        }

        private fun detect(model: String, baseUrl: String): ThinkingParamStyle {
            val m = model.lowercase()
            val host = baseUrl.lowercase()
            if (host.contains("openrouter")) return REASONING_OBJECT
            if (m.startsWith("qwen") || m.contains("/qwen") || m.contains("qwq") ||
                host.contains("dashscope") || host.contains("aliyuncs")
            ) {
                return ENABLE_THINKING
            }
            if (m.contains("glm") || host.contains("bigmodel") || host.contains("zhipu")) {
                return THINKING_SWITCH
            }
            return EFFORT_ONLY
        }
    }
}

private const val CHAT_MAX_RETRIES = 5
private const val CHAT_BASE_DELAY_MS = 1_000L

internal suspend fun executeChatWithRetries(
    tag: String,
    deliveredAny: AtomicBoolean,
    attempt: suspend () -> ChatResult,
): ChatResult {
    var lastError: IOException? = null
    for (i in 0..CHAT_MAX_RETRIES) {
        if (i > 0) delay(CHAT_BASE_DELAY_MS shl (i - 1))
        try {
            return attempt()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            lastError = e
            if (deliveredAny.get()) throw e
            if (e is ChatHttpException && !e.retryable) throw e
            FileLogger.log(tag, "请求失败（第 ${i + 1} 次）：${e.message}")
        }
    }
    throw lastError ?: IOException("联网请求失败")
}
