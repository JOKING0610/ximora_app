package com.joking.jstudio_app.ui

import android.content.Context
import com.joking.jstudio_app.R
import com.joking.jstudio_app.agent.AskQuestion
import com.joking.jstudio_app.agent.FileChangeInfo
import com.joking.jstudio_app.agent.ToolResultInfo
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

const val ERROR_CONTENT_PREFIX = "出错："

enum class ContextCompressionPhase { COMPRESSING, DONE, FAILED }

data class ContextUsage(val used: Int, val total: Int, val estimated: Boolean = true) {
    val ratio: Float
        get() = if (total <= 0) 0f else (used.toFloat() / total).coerceIn(0f, 1f)
}

@Serializable
data class CompressionMeta(
    val compressedCount: Int = 0,
    val beforeTokens: Int = 0,
    val afterTokens: Int = 0,
    val trigger: String = "auto",
    val createdAt: Long = 0L,
)

@Serializable
data class MessageSkillTag(
    val id: String,
    val name: String,
)

private val skillTagJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

fun encodeSkillTags(tags: List<MessageSkillTag>): String? =
    if (tags.isEmpty()) null else skillTagJson.encodeToString(tags)

fun decodeSkillTags(raw: String?): List<MessageSkillTag> {
    if (raw.isNullOrBlank()) return emptyList()
    return try {
        skillTagJson.decodeFromString<List<MessageSkillTag>>(raw)
    } catch (e: Exception) {
        emptyList()
    }
}

private val compressionMetaJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

fun encodeCompressionMeta(meta: CompressionMeta): String = compressionMetaJson.encodeToString(meta)

fun decodeCompressionMeta(raw: String?): CompressionMeta? {
    if (raw.isNullOrBlank()) return null
    return try {
        compressionMetaJson.decodeFromString<CompressionMeta>(raw)
    } catch (e: Exception) {
        null
    }
}

data class OpenFileInfo(
    val fileName: String,
    val uri: String? = null,
    val path: String? = null,
)

data class ToolCallDisplay(
    val id: String,
    val name: String,
    val arguments: String,
)

data class AskRequest(
    val questions: List<AskQuestion>,
)

@Serializable
data class RoundUsage(
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val cachedReadTokens: Int = 0,
    val cachedWriteTokens: Int = 0,
    val systemPromptTokens: Int = 0,
    val contextTokens: Int = 0,
    val estimated: Boolean = false,
)

data class ChatItem(
    val id: String,
    val role: String,
    val content: String,
    val thinking: String? = null,
    val toolCalls: List<ToolCallDisplay> = emptyList(),
    val toolResults: List<ToolResultInfo> = emptyList(),
    val toolLiveOutputs: Map<String, String> = emptyMap(),
    val attachments: List<Attachment> = emptyList(),
    val skillTags: List<MessageSkillTag> = emptyList(),
    val openDownload: OpenFileInfo? = null,
    val isStreaming: Boolean = false,
    val mediaStatus: String? = null,
    val mediaAspect: String? = null,
    val createdAt: Long = 0L,
    val segments: List<ReplySegment> = emptyList(),
    val compression: CompressionMeta? = null,
    val usage: RoundUsage? = null,
)

data class NavTurn(
    val index: Int,
    val anchorId: String,
    val anchorIndex: Int,
    val endExclusiveIndex: Int,
    val question: String,
)

fun List<ChatItem>.toNavTurns(): List<NavTurn> {
    if (isEmpty()) return emptyList()
    val userIndices = indices.filter { this[it].role == "user" }
    if (userIndices.isEmpty()) return emptyList()
    return userIndices.mapIndexed { n, start ->
        NavTurn(
            index = n + 1,
            anchorId = this[start].id,
            anchorIndex = start,
            endExclusiveIndex = if (n + 1 < userIndices.size) userIndices[n + 1] else size,
            question = this[start].content,
        )
    }
}

fun navAnswerPreview(messages: List<ChatItem>, turn: NavTurn): String =
    messages.subList(turn.anchorIndex + 1, turn.endExclusiveIndex.coerceAtMost(messages.size))
        .filter { it.role == "assistant" }
        .map { item ->
            if (item.segments.any { it is ReplySegment.Text }) {
                item.segments.filterIsInstance<ReplySegment.Text>().joinToString("\n\n") { it.content }
            } else {
                item.content
            }
        }
        .filter { it.isNotBlank() }
        .joinToString("\n\n")

enum class SubAgentPhase { RUNNING, DONE, FAILED }

data class SubAgentRound(
    val thinking: String = "",
    val text: String = "",
    val tools: List<String> = emptyList(),
    val toolCalls: List<ToolCallDisplay> = emptyList(),
    val toolResults: List<ToolResultInfo> = emptyList(),
)

data class SubAgentSegment(
    val id: String,
    val name: String,
    val task: String,
    val rounds: List<SubAgentRound> = emptyList(),
    val thinking: String = "",
    val output: String = "",
    val phase: SubAgentPhase = SubAgentPhase.RUNNING,
    val error: String? = null,
)

sealed class ReplySegment {
    data class Thinking(val content: String, val durationMs: Long? = null) : ReplySegment()

    data class Text(val content: String) : ReplySegment()

    data class ToolGroup(val calls: List<ToolCallDisplay>) : ReplySegment()

    data class Media(val paths: List<String>) : ReplySegment()

    data class Ask(val questions: List<AskQuestion>, val answer: String? = null) : ReplySegment()

    data class SubAgent(val agent: SubAgentSegment) : ReplySegment()
}

@Serializable
data class StoredAskQuestion(
    val question: String,
    val options: List<String> = emptyList(),
    val multi: Boolean = false,
)

@Serializable
data class StoredSubAgentRound(
    val thinking: String = "",
    val text: String = "",
    val tools: List<String> = emptyList(),
    val toolCalls: List<StoredToolCall> = emptyList(),
)

@Serializable
data class StoredSubAgent(
    val id: String,
    val name: String,
    val task: String = "",
    val rounds: List<StoredSubAgentRound> = emptyList(),
    val thinking: String = "",
    val output: String = "",
    val tools: List<String> = emptyList(),
    val phase: String = "done",
    val error: String? = null,
)

@Serializable
data class StoredTimelineEntry(
    val kind: String,
    val text: String? = null,
    val paths: List<String> = emptyList(),
    val toolIds: List<String> = emptyList(),
    val question: String? = null,
    val options: List<String> = emptyList(),
    val askQuestions: List<StoredAskQuestion> = emptyList(),
    val answer: String? = null,
    val subAgent: StoredSubAgent? = null,
    val durationMs: Long? = null,
)

private val timelineJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

fun encodeTimeline(entries: List<StoredTimelineEntry>): String? =
    if (entries.isEmpty()) null else timelineJson.encodeToString(entries)

fun decodeTimeline(raw: String?): List<StoredTimelineEntry> {
    if (raw.isNullOrBlank()) return emptyList()
    return try {
        timelineJson.decodeFromString<List<StoredTimelineEntry>>(raw)
    } catch (e: Exception) {
        emptyList()
    }
}

private val roundUsageJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

fun encodeRoundUsage(usage: RoundUsage?): String? =
    if (usage == null) null else roundUsageJson.encodeToString(usage)

fun decodeRoundUsage(raw: String?): RoundUsage? {
    if (raw.isNullOrBlank()) return null
    return try {
        roundUsageJson.decodeFromString<RoundUsage>(raw)
    } catch (e: Exception) {
        null
    }
}

fun formatRoundUsage(context: Context, usage: RoundUsage?): String? {
    if (usage == null) return null
    val prompt = (usage.promptTokens.coerceAtLeast(0) - usage.systemPromptTokens.coerceAtLeast(0))
        .coerceAtLeast(0)
    val totalTokens = prompt + usage.completionTokens.coerceAtLeast(0)
    if (totalTokens <= 0) return null
    return context.getString(R.string.chat_usage_tokens, formatUsageTokenAmount(totalTokens))
}

private fun formatUsageTokenAmount(total: Int): String =
    if (total < 1000) total.toString() else String.format(Locale.US, "%.1fK", total / 1000.0)

@Serializable
data class StoredToolCall(
    val id: String,
    val name: String,
    val arguments: String,
    val result: String? = null,
    val durationMs: Long = 0,
    val failed: Boolean = false,
    val openName: String? = null,
    val openUri: String? = null,
    val openPath: String? = null,
    val apkPath: String? = null,
    val mediaImages: List<String> = emptyList(),
    val mediaVideos: List<String> = emptyList(),
    val mediaAudios: List<String> = emptyList(),
    val fileChanges: List<FileChangeInfo> = emptyList(),
    val fileChange: FileChangeInfo? = null,
    val userResult: String? = null,
)


private const val FALLBACK_MAX_LINES = 200

private const val FALLBACK_MAX_ARG_CHARS = 200_000

private val fallbackJson = Json { ignoreUnknownKeys = true }

private fun JsonObject.argText(key: String): String? =
    runCatching { this[key]?.jsonPrimitive?.contentOrNull }.getOrNull()

private fun JsonObject.argFirst(vararg keys: String): String? {
    for (key in keys) {
        val value = argText(key)?.trim()
        if (!value.isNullOrEmpty()) return value
    }
    return null
}

private val FALLBACK_PATH_KEYS = arrayOf("filename", "path", "file_path", "filepath", "file", "name")

internal fun fallbackFileChange(call: ToolCallDisplay, result: ToolResultInfo?): FileChangeInfo? {
    if (result == null || !result.ok || result.fileChanges.isNotEmpty()) return null
    if (call.arguments.length > FALLBACK_MAX_ARG_CHARS) return null
    val args = runCatching {
        fallbackJson.parseToJsonElement(call.arguments).jsonObject
    }.getOrNull() ?: return null
    val text = result.result
    return when (call.name) {
        "edit_file" -> {
            if ("已编辑文件" !in text && "已自动创建" !in text) return null
            val path = args.argFirst(*FALLBACK_PATH_KEYS) ?: return null
            val removed = args.argText("old_text") ?: if ("已自动创建" in text) "" else return null
            val added = args.argText("new_text") ?: return null
            fallbackChange(path, "edit", removed, added)
        }
        "write_file" -> {
            val append = "已追加写入文件" in text
            if (!append && "已写入文件" !in text) return null
            val path = args.argFirst(*FALLBACK_PATH_KEYS) ?: return null
            val content = args.argFirst("content", "text", "data", "body") ?: return null
            fallbackChange(path, if (append) "append" else "overwrite", null, content)
        }
        "delete_file" -> {
            if ("已删除" !in text) return null
            val path = args.argFirst(*FALLBACK_PATH_KEYS) ?: return null
            FileChangeInfo(path = path, op = "delete")
        }
        else -> null
    }
}

private fun fallbackChange(
    path: String,
    op: String,
    removed: String?,
    added: String?,
): FileChangeInfo? {
    val removedLines = if (removed.isNullOrEmpty()) emptyList() else removed.lines()
    val addedLines = if (added.isNullOrEmpty()) emptyList() else added.lines()
    if (removedLines.isEmpty() && addedLines.isEmpty()) return null
    val shownRemoved = removedLines.take(FALLBACK_MAX_LINES)
    val shownAdded = addedLines.take(FALLBACK_MAX_LINES)
    val diff = buildString {
        shownRemoved.forEach { append('-').append(it).append('\n') }
        shownAdded.forEach { append('+').append(it).append('\n') }
    }.trimEnd('\n')
    return FileChangeInfo(
        path = path,
        op = op,
        addedLines = addedLines.size,
        deletedLines = removedLines.size,
        diff = diff,
        truncated = removedLines.size > FALLBACK_MAX_LINES || addedLines.size > FALLBACK_MAX_LINES,
    )
}
