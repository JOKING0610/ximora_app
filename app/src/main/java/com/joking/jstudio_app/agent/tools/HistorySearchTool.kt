package com.joking.jstudio_app.agent.tools

import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import com.joking.jstudio_app.data.MessageEntity
import com.joking.jstudio_app.data.SessionRepository
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HistorySearchTool : Tool {

    override val name: String = "history_search"

    override val description: String =
        "检索当前会话的完整历史记录（包括已不在上下文中的较早对话与工具结果，以及较早对话的压缩摘要）。" +
            "较早的对话可能已被压缩成摘要或因上下文变长而不再出现在当前上下文里，" +
            "当你需要回忆此前的具体细节（某人说过的话、数字、名称、之前的搜索/查询结果、" +
            "约定过的内容等）而上下文中没有时，用本工具按关键词查回原文片段。" +
            "参数：query（必填，要查找的关键词或短语，可用空格分隔多个词）；" +
            "limit（可选，最多返回的片段条数，默认 8）。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("query") {
                put("type", "string")
                put("description", "要查找的关键词或短语；多个词用空格分隔（同时包含这些词的记录更靠前）")
            }
            putJsonObject("limit") {
                put("type", "integer")
                put("description", "最多返回的片段条数（默认 8，最大 20）")
            }
        }
        putJsonArray("required") {
            add("query")
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val sessionId = ctx.sessionId ?: return "当前环境不支持检索历史记录。"
        val query = (args["query"] as? String)?.trim().orEmpty()
        if (query.isEmpty()) return "缺少检索关键词：请给出要在历史记录中查找的词或短语。"
        val limit = ((args["limit"] as? Number)?.toInt() ?: DEFAULT_LIMIT).coerceIn(1, MAX_LIMIT)
        ctx.emitProgress("正在检索历史记录…", 30)

        val all = SessionRepository.getInstance(ctx.appContext).loadMessages(sessionId)
        val entries = ArrayList<HistoryEntry>()
        all.forEach { msg ->
            when {
                msg.role == "user" || msg.role == "assistant" -> {
                    if (msg.content.isNotBlank()) {
                        entries.add(
                            HistoryEntry(entries.size, "${roleLabel(msg.role)} ${formatTime(msg.createdAt)}", msg.content),
                        )
                    }
                    storedToolCalls(msg.toolCalls)
                        .filter { !it.result.isNullOrBlank() }
                        .forEach { tc ->
                            entries.add(
                                HistoryEntry(entries.size, "工具 ${tc.name} 的结果 ${formatTime(msg.createdAt)}", tc.result!!.trim()),
                            )
                        }
                }
                msg.role == SessionRepository.SUMMARY_ROLE && msg.content.isNotBlank() -> entries.add(
                    HistoryEntry(entries.size, "压缩摘要 ${formatTime(msg.createdAt)}", msg.content),
                )
            }
        }
        if (entries.isEmpty()) return "当前会话还没有历史记录。"

        val phrase = query.lowercase()
        val keywords = phrase.split(WHITESPACE).filter { it.isNotEmpty() }.distinct()
        val primary = rankEntries(entries, phrase, keywords)
        val header: String
        val scored: List<Triple<Int, HistoryEntry, Int>>
        if (primary.isNotEmpty()) {
            scored = primary.take(limit)
            header = "【历史记录检索】「$query」共匹配 ${scored.size} 条相关记录（按相关度排序）："
        } else {
            val aux = auxiliaryTerms(all)
            val expanded = aux.flatMap { rankEntries(entries, it, listOf(it)) }
                .distinctBy { it.first }
                .sortedWith(
                    compareByDescending<Triple<Int, HistoryEntry, Int>> { it.third }
                        .thenByDescending { t -> t.first },
                )
                .take(limit)
            if (expanded.isEmpty()) {
                return "没有在历史记录中找到与「$query」相关的内容。可以试试更短的关键词或换个说法。"
            }
            scored = expanded
            header = "【历史记录检索】原关键词「$query」未直接命中；" +
                "按最近对话扩展词「${aux.joinToString("、")}」检索到 ${scored.size} 条可能相关记录："
        }
        var used = header.length
        val body = StringBuilder()
        for ((i, item) in scored.withIndex()) {
            val entry = item.second
            val line = "\n${i + 1}) [${entry.label}]\n${snippet(entry.text, keywords)}"
            if (used + line.length > MAX_OUTPUT_CHARS) {
                body.append("\n…（结果过长已截断，可减少 limit 或换更精确的关键词）")
                break
            }
            used += line.length
            body.append(line)
        }
        return header + body + "\n（以上是会话原始记录的片段，可能包含已不在当前上下文中的较早内容）"
    }


    private class HistoryEntry(val index: Int, val label: String, val text: String)

    private fun rankEntries(
        entries: List<HistoryEntry>,
        phrase: String,
        keywords: List<String>,
    ): List<Triple<Int, HistoryEntry, Int>> =
        entries.mapIndexed { index, entry -> Triple(index, entry, scoreOf(entry.text, phrase, keywords)) }
            .filter { it.third > 0 }
            .sortedWith(compareByDescending<Triple<Int, HistoryEntry, Int>> { it.third }.thenByDescending { it.first })

    private fun auxiliaryTerms(messages: List<MessageEntity>): List<String> {
        val texts = messages.filter { it.role == "user" && it.content.isNotBlank() }
            .takeLast(AUX_LAST_USER_MESSAGES)
            .map { it.content.lowercase() }
        if (texts.isEmpty()) return emptyList()
        val counts = HashMap<String, Int>()
        for (t in texts) {
            for (seg in t.split(PHRASE_SPLIT)) {
                if (seg.length in 2..12 && !DIGITS_ONLY.matches(seg)) {
                    counts[seg] = (counts[seg] ?: 0) + 1
                }
            }
        }
        return counts.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value * it.key.length }
                    .thenByDescending { it.key.length },
            )
            .take(AUX_MAX_TERMS)
            .map { it.key }
    }

    private fun scoreOf(text: String, phrase: String, keywords: List<String>): Int {
        val lower = text.lowercase()
        var s = 2 * countOccurrences(lower, phrase)
        for (k in keywords) s += countOccurrences(lower, k)
        return s
    }

    private fun countOccurrences(haystack: String, needle: String): Int {
        if (needle.isEmpty()) return 0
        var count = 0
        var index = haystack.indexOf(needle)
        while (index >= 0) {
            count++
            index = haystack.indexOf(needle, index + needle.length)
        }
        return count
    }

    private fun snippet(text: String, keywords: List<String>): String {
        val lower = text.lowercase()
        val anchor = keywords.asSequence()
            .map { lower.indexOf(it) }
            .firstOrNull { it >= 0 } ?: 0
        val start = (anchor - SNIPPET_BEFORE).coerceAtLeast(0)
        val end = (anchor + SNIPPET_AFTER).coerceAtMost(text.length)
        return buildString {
            if (start > 0) append("…")
            append(text.substring(start, end).replace('\n', ' '))
            if (end < text.length) append("…")
        }
    }

    private fun roleLabel(role: String) = if (role == "user") "用户" else "助手"

    private fun formatTime(ts: Long): String =
        SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(Date(ts))

    private fun storedToolCalls(raw: String?): List<StoredToolCallView> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString<List<StoredToolCallView>>(raw)
        } catch (e: Exception) {
            emptyList()
        }
    }

    private companion object {
        const val DEFAULT_LIMIT = 8
        const val MAX_LIMIT = 20
        const val MAX_OUTPUT_CHARS = 6000
        const val SNIPPET_BEFORE = 100
        const val SNIPPET_AFTER = 300
        const val AUX_LAST_USER_MESSAGES = 5
        const val AUX_MAX_TERMS = 6

        val WHITESPACE = Regex("\\s+")

        val PHRASE_SPLIT = Regex("[\\p{Punct}\\s，。、；：！？“”‘’（）《》【】…—]+")

        val DIGITS_ONLY = Regex("^\\d+$")

        val json = Json { ignoreUnknownKeys = true }
    }
}
@Serializable
private data class StoredToolCallView(
    val id: String = "",
    val name: String = "",
    val arguments: String = "",
    val result: String? = null,
)
