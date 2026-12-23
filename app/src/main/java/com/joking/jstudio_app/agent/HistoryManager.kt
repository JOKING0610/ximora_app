package com.joking.jstudio_app.agent

import com.joking.jstudio_app.network.ChatMessage
import com.joking.jstudio_app.network.textContent

interface HistoryManager {
    fun buildHistory(
        messages: List<ChatMessage>,
        modelPrompt: String,
        customPrompt: String,
        memoryBlock: String?,
        screenSkillBlock: String? = null,
        builderBlock: String? = null,
        smartBlock: String? = null,
        skillBlock: String? = null,
    ): MutableList<ChatMessage>

    fun trimToolHistory(history: MutableList<ChatMessage>, contextLength: Int)
}

class DefaultHistoryManager : HistoryManager {

    companion object {
        private const val TOOL_HISTORY_RATIO = 0.35f

        private const val TOOL_STUB_HEAD = 600
        private const val TOOL_STUB_TAIL = 300

        private const val IMAGE_CHAR_EQUIV = 2000
    }

    override fun buildHistory(
        messages: List<ChatMessage>,
        modelPrompt: String,
        customPrompt: String,
        memoryBlock: String?,
        screenSkillBlock: String?,
        builderBlock: String?,
        smartBlock: String?,
        skillBlock: String?,
    ): MutableList<ChatMessage> {
        val history = ArrayList<ChatMessage>(messages.size + 2)
        val sb = StringBuilder(modelPrompt)
        if (!builderBlock.isNullOrBlank()) sb.append("\n\n").append(builderBlock)
        if (!smartBlock.isNullOrBlank()) sb.append("\n\n").append(smartBlock)
        if (!memoryBlock.isNullOrBlank()) sb.append("\n\n").append(memoryBlock)
        if (!screenSkillBlock.isNullOrBlank()) sb.append("\n\n").append(screenSkillBlock)
        if (!skillBlock.isNullOrBlank()) sb.append("\n\n").append(skillBlock)
        if (customPrompt.isNotBlank()) {
            sb.append("\n\n【用户高级设定，优先级最高，与本条冲突的内容以本条为准】\n").append(customPrompt)
        }
        history.add(ChatMessage(role = "system", content = textContent(sb.toString())))
        history.addAll(messages)
        return history
    }

    override fun trimToolHistory(history: MutableList<ChatMessage>, contextLength: Int) {
        val budget = (contextLength * TOOL_HISTORY_RATIO).toInt()
        if (budget <= 0) return

        var used = history.sumOf { if (it.role == "tool") toolContentSize(it) else 0 }
        if (used <= budget) return

        for (i in history.indices) {
            val m = history[i]
            if (m.role != "tool") continue
            val isImageMessage = m.content is kotlinx.serialization.json.JsonArray
            val text = toolContentText(m) ?: if (isImageMessage) "" else continue
            if (!isImageMessage && text.length <= TOOL_STUB_HEAD + TOOL_STUB_TAIL + 200) continue

            val stub = text.take(TOOL_STUB_HEAD) +
                "\n…（本轮工具输出已超预算，中间内容省略；需要可重新调用该工具）…\n" +
                text.takeLast(TOOL_STUB_TAIL)
            used -= toolContentSize(m) - stub.length
            history[i] = m.copy(content = textContent(stub))
            if (used <= budget) break
        }
    }

    private fun toolContentSize(m: ChatMessage): Int = when (val c = m.content) {
        is kotlinx.serialization.json.JsonPrimitive -> c.content.length
        is kotlinx.serialization.json.JsonArray -> c.sumOf { part ->
            val obj = part as? kotlinx.serialization.json.JsonObject
            val text = obj?.get("text") as? kotlinx.serialization.json.JsonPrimitive
            text?.content?.length ?: IMAGE_CHAR_EQUIV
        }
        else -> 0
    }

    private fun toolContentText(m: ChatMessage): String? = when (val c = m.content) {
        is kotlinx.serialization.json.JsonPrimitive -> c.content
        is kotlinx.serialization.json.JsonArray -> c.mapNotNull { part ->
            (part as? kotlinx.serialization.json.JsonObject)?.get("text") as? kotlinx.serialization.json.JsonPrimitive
        }.joinToString("\n") { it.content }.ifEmpty { null }
        else -> null
    }
}
