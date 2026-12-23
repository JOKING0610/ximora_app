@file:OptIn(ExperimentalSerializationApi::class)

package com.joking.jstudio_app.network

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

fun textContent(text: String): JsonElement = JsonPrimitive(text)

const val INLINE_TEXT_CAP = 40000

const val MAX_PDF_PAGES = 50

fun buildMultimodalContent(
    text: String,
    attachments: List<MultimodalAttachment>,
    allowImageParts: Boolean = true,
): JsonElement {
    val images = attachments.filter { it.kind == "image" }
    val files = attachments.filter { it.kind == "file" }
    val inlineImages = images.filter { it.dataUrl.startsWith("data:image/") }
    val sendImagesInline = allowImageParts && inlineImages.isNotEmpty()
    if (images.isEmpty() && files.isEmpty()) return textContent(text)

    val parts = mutableListOf<JsonElement>()
    var header = text

    if (images.isNotEmpty()) {
        val lines = images.joinToString("\n") { img ->
            buildString {
                append("- ${img.name} (${img.mime}, ${formatBytes(img.size)})")
                img.localPath?.takeIf { it.isNotBlank() }?.let { append("\n  路径：").append(it) }
            }
        }
        val guidance = if (sendImagesInline) {
            "图片已随消息直接发送，请直接识别图片内容；不要仅凭文件名或用户描述猜测。"
        } else {
            "当前模型不支持图片识别或图片缺少内联数据，以下图片已按普通文件处理；" +
                "如用户要求看图，请说明该限制。"
        }
        val block = if (sendImagesInline) {
            "[附件图片]\n$lines\n$guidance"
        } else {
            "[附件文件]（图片）\n$lines\n$guidance"
        }
        header = if (header.isBlank()) block else "$header\n\n$block"
    }

    if (files.isNotEmpty()) {
        val lines = files.joinToString("\n") { f ->
            buildString {
                append("- ${f.name} (${f.mime}, ${formatBytes(f.size)})")
                f.localPath?.takeIf { it.isNotBlank() }?.let { append("\n  路径：").append(it) }
                if (f.pages.isNotEmpty()) {
                    val total = f.pdfTotalPages
                    append("\n  ")
                    append(
                        when {
                            !allowImageParts -> "共 ${if (total > 0) total else f.pages.size} 页；" +
                                "当前模型不支持图片识别，扫描页内容无法读取"
                            total <= 0 -> "${f.pages.size} 页全部已转为图片"
                            f.pages.size >= total -> "共 $total 页，各页内容如下"
                            else -> "共 $total 页，已展示前 ${f.pages.size} 页（其余页未展示）"
                        },
                    )
                }
            }
        }
        val guidance = "文件内容未放入上下文。需要读取时用 read_file 的 path（或 name/index）按需分批读取；" +
            "只能读取上面列出的路径与文件工具能定位到的会话附件，其他设备路径不可访问（需要导入时用 copy_file，且需用户批准）。"
        val block = "[附件文件]\n$lines\n$guidance"
        header = if (header.isBlank()) block else "$header\n\n$block"
    }

    if (header.isNotBlank()) {
        parts.add(buildJsonObject { put("type", "text"); put("text", header) })
    }
    if (allowImageParts) {
        for (img in inlineImages) {
            parts.add(
                buildJsonObject {
                    put("type", "image_url")
                    put("image_url", buildJsonObject { put("url", img.dataUrl); put("detail", "high") })
                },
            )
        }
        for (page in files.flatMap { it.pages }) {
            parts.add(
                buildJsonObject {
                    put("type", "image_url")
                    put("image_url", buildJsonObject { put("url", page); put("detail", "low") })
                },
            )
        }
    }
    return JsonArray(parts)
}

fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${(bytes * 10 / 1024) / 10.0} KB"
    else -> "${(bytes * 10 / (1024 * 1024)) / 10.0} MB"
}

data class MultimodalAttachment(
    val kind: String,
    val name: String,
    val mime: String,
    val dataUrl: String,
    val size: Long,
    val textPreview: String? = null,
    val textTruncated: Boolean = false,
    val pages: List<String> = emptyList(),
    val pdfTotalPages: Int = 0,
    val localPath: String? = null,
)

@Serializable
data class ChatMessage(
    val role: String,
    val content: JsonElement? = null,
    val tool_calls: List<ToolCallDto>? = null,
    val tool_call_id: String? = null,
    val name: String? = null,
)

fun buildToolResultContent(text: String, images: List<String>): JsonElement {
    if (images.isEmpty()) return textContent(text)
    val parts = buildList {
        if (text.isNotBlank()) {
            add(buildJsonObject { put("type", "text"); put("text", text) })
        }
        images.forEach { url ->
            add(
                buildJsonObject {
                    put("type", "image_url")
                    putJsonObject("image_url") { put("url", url); put("detail", "high") }
                },
            )
        }
    }
    return JsonArray(parts)
}

@Serializable
data class ToolCallDto(
    val id: String,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    val type: String = "function",
    val function: FunctionDto,
)

@Serializable
data class FunctionDto(
    val name: String,
    val arguments: String,
)

@Serializable
data class ToolDto(
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    val type: String = "function",
    val function: FunctionDefDto,
)

@Serializable
data class FunctionDefDto(
    val name: String,
    val description: String,
    val parameters: JsonObject = JsonObject(emptyMap()),
)

@Serializable
data class ChatCompletionRequest(
    val model: String,
    val messages: List<ChatMessage>,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    val stream: Boolean = true,
    val temperature: Float = 0.7f,
    val top_p: Float = 1f,
    val reasoning_effort: String? = null,
    val thinking: ThinkingDto? = null,
    val enable_thinking: Boolean? = null,
    val thinking_budget: Int? = null,
    val reasoning: ReasoningDto? = null,
    val max_tokens: Int? = null,
    val tools: List<ToolDto>? = null,
    val stream_options: StreamOptions? = null,
    @kotlinx.serialization.Transient
    val thinkingMode: String = "",
    @kotlinx.serialization.Transient
    val thinkingEnabled: Boolean = false,
)

@Serializable
data class ReasoningDto(
    val effort: String? = null,
    val max_tokens: Int? = null,
)

@Serializable
data class StreamOptions(
    val include_usage: Boolean = true,
)

@Serializable
data class ThinkingDto(
    val type: String,
)

@Serializable
data class ChatCompletionChunk(
    val id: String? = null,
    val choices: List<ChunkChoice> = emptyList(),
    val usage: UsageDto? = null,
)

@Serializable
data class UsageDto(
    val prompt_tokens: Int = 0,
    val completion_tokens: Int = 0,
    val total_tokens: Int = 0,
    val prompt_cache_read_tokens: Int? = null,
    val prompt_cache_write_tokens: Int? = null,
    val prompt_tokens_details: PromptTokensDetails? = null,
) {
    val cachedTokens: Int
        get() = prompt_cache_read_tokens ?: prompt_tokens_details?.cached_tokens ?: 0
}

@Serializable
data class PromptTokensDetails(
    val cached_tokens: Int? = null,
)

@Serializable
data class ChunkChoice(
    val delta: DeltaDto = DeltaDto(),
    val finish_reason: String? = null,
)

@Serializable
data class DeltaDto(
    val content: String? = null,
    val reasoning_content: JsonElement? = null,
    val reasoning: JsonElement? = null,
    val reasoning_details: JsonElement? = null,
    val thinking: JsonElement? = null,
    val analysis: JsonElement? = null,
    val tool_calls: List<DeltaToolCallDto>? = null,
)

@Serializable
data class DeltaToolCallDto(
    val index: Int? = null,
    val id: String? = null,
    val function: DeltaFunctionDto? = null,
)

@Serializable
data class DeltaFunctionDto(
    val name: String? = null,
    val arguments: String? = null,
)
