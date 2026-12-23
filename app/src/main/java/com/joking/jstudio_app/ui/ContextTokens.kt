package com.joking.jstudio_app.ui

import com.joking.jstudio_app.data.MessageEntity
import com.joking.jstudio_app.data.SessionRepository
import com.joking.jstudio_app.network.ChatMessage
import com.knuddels.jtokkit.Encodings
import com.knuddels.jtokkit.api.Encoding
import com.knuddels.jtokkit.api.EncodingType
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

object ContextTokens {

    const val PER_MESSAGE_TOKENS = 4

    const val IMAGE_TOKENS = 800

    const val FILE_HINT_TOKENS = 200

    private val encoding: Encoding by lazy {
        Encodings.newLazyEncodingRegistry().getEncoding(EncodingType.O200K_BASE)
    }

    private val cache = object : LinkedHashMap<String, Int>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Int>): Boolean = size > 1024
    }

    fun textTokens(text: String): Int = if (text.isEmpty()) 0 else encoding.countTokens(text)

    fun usedTokens(entities: List<MessageEntity>): Int {
        val summaryIndex = entities.indexOfLast { it.role == SessionRepository.SUMMARY_ROLE }
        var used = 0
        for (i in maxOf(summaryIndex, 0) until entities.size) {
            val e = entities[i]
            if (e.role == SessionRepository.SUMMARY_ROLE || e.role == "user" || e.role == "assistant") {
                used += messageTokens(e)
            }
        }
        return used
    }

    fun realUsedTokens(entities: List<MessageEntity>): Pair<Int, Boolean> {
        var baseIndex = -1
        var baseUsed = 0
        for (i in entities.indices.reversed()) {
            val e = entities[i]
            if (e.role == SessionRepository.SUMMARY_ROLE) break
            if (e.role == "assistant") {
                val usage = decodeRoundUsage(e.usage)
                if (usage != null && usage.contextTokens > 0) {
                    baseIndex = i
                    baseUsed = usage.contextTokens
                    break
                }
            }
        }
        if (baseIndex < 0) return usedTokens(entities) to true
        var extra = 0
        for (i in baseIndex + 1 until entities.size) {
            val e = entities[i]
            if (e.role == SessionRepository.SUMMARY_ROLE || e.role == "user" || e.role == "assistant") {
                extra += messageTokens(e)
            }
        }
        return (baseUsed + extra) to false
    }

    fun messageTokens(entity: MessageEntity): Int {
        val key = entity.id + ":" + entity.content.hashCode() + ":" +
            (entity.attachments?.hashCode() ?: 0)
        synchronized(cache) { cache[key] }?.let { return it }
        val tokens = PER_MESSAGE_TOKENS + textTokens(entity.content) +
            attachmentTokens(entity.attachments)
        synchronized(cache) { cache[key] = tokens }
        return tokens
    }

    fun chatMessageTokens(m: ChatMessage): Int {
        val c = m.content ?: return PER_MESSAGE_TOKENS
        val contentTokens = when (c) {
            is JsonPrimitive -> textTokens(c.content)
            is JsonArray -> c.sumOf { part ->
                if (part is JsonObject) {
                    when (part["type"]?.let { (it as? JsonPrimitive)?.content }) {
                        "text" -> textTokens((part["text"] as? JsonPrimitive)?.content ?: "")
                        "image_url" -> IMAGE_TOKENS
                        else -> textTokens(part.toString())
                    }
                } else 0
            }
            else -> textTokens(c.toString())
        }
        return PER_MESSAGE_TOKENS + contentTokens
    }

    private fun attachmentTokens(raw: String?): Int {
        val atts = decodeAttachments(raw)
        if (atts.isEmpty()) return 0
        var used = 0
        for (a in atts) {
            used += when {
                a.kind == "image" -> FILE_HINT_TOKENS
                a.pages.isNotEmpty() -> FILE_HINT_TOKENS + a.pages.size * IMAGE_TOKENS
                else -> FILE_HINT_TOKENS
            }
        }
        return used
    }
}
