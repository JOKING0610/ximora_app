package com.joking.jstudio_app.network

import com.joking.jstudio_app.util.FileLogger
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

object SensitivityRedactor {

    @Volatile
    var enabled: Boolean = false

    private val ID_CARD =
        Regex("(?<!\\d)[1-9]\\d{5}(?:18|19|20)\\d{2}(?:0[1-9]|1[0-2])(?:0[1-9]|[12]\\d|3[01])\\d{3}[\\dXx](?!\\d)")

    private val BANK_CARD = Regex("(?<!\\d)[3-6]\\d{15,18}(?!\\d)")

    fun redact(text: String): String {
        var out = ID_CARD.replace(text) { "[已脱敏·身份证号]" }
        out = BANK_CARD.replace(out) { "[已脱敏·银行卡号]" }
        return out
    }

    fun redactElement(element: JsonElement): JsonElement {
        if (element is JsonPrimitive) {
            if (!element.isString) return element
            val r = redact(element.content)
            return if (r == element.content) element else textContent(r)
        }
        if (element is JsonArray) return JsonArray(element.map { redactElement(it) })
        if (element is JsonObject) {
            val type = element["type"] as? JsonPrimitive
            if (type != null && type.isString && type.content == "image_url") return element
            return JsonObject(element.entries.associate { (k, v) -> k to redactElement(v) })
        }
        return element
    }

    fun redactMessages(messages: List<ChatMessage>): List<ChatMessage> {
        if (!enabled) return messages
        var hits = 0
        val out = messages.map { m ->
            val c = m.content ?: return@map m
            val r = redactElement(c)
            if (r !== c) hits++
            m.copy(content = r)
        }
        if (hits > 0) FileLogger.log("redact", "发送内容已脱敏：$hits 条消息含证件/卡号形态数字")
        return out
    }
}
