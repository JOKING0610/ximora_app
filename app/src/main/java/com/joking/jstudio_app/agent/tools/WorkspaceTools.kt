package com.joking.jstudio_app.agent.tools

import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.File
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset


internal fun displayPath(file: File, ws: File): String {
    val rel = runCatching { file.relativeTo(ws).path.replace('\\', '/') }.getOrNull()
    if (rel != null && !rel.startsWith("..")) return rel
    val rootRel = runCatching { file.relativeTo(AgentWorkspace.root()).path.replace('\\', '/') }.getOrNull()
    return rootRel ?: file.absolutePath
}

class ListWorkspaceTool : Tool {

    override val name: String = "list_workspace"

    override val description: String =
        "列出工作区内的全部文件：递归遍历子目录，每行输出「相对路径（大小）」，按路径排序，最多显示 $MAX_ENTRIES 个。" +
            "省略参数时列出本对话绑定的工作区；参数 path 可给目录/文件相对路径，" +
            "也可指向 ximora/workspace 下其他工作区（跨工作区查看，用「工作区名/子路径」或绝对路径）。" +
            "写入或修改文件前先用它了解现状；本对话还没有工作区时先提示用户选择，或调用 create_workspace。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("path") {
                put("type", "string")
                put(
                    "description",
                    "要列出的目录（可选）：工作区内相对路径；跨工作区用「其他工作区名/子路径」或 /storage/emulated/0/ximora/workspace/… 绝对路径；不传=本对话工作区",
                )
            }
        }
        putJsonArray("required") { }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val ws = AgentWorkspace.dirFor(ctx.appContext, ctx.sessionId) ?: return AgentWorkspace.MISSING_HINT
        ctx.checkCancelled()

        val target = AgentWorkspace.pickArg(args, listOf("path", "dir", "directory", "folder"))
            ?.let { p ->
                val inWs = AgentWorkspace.resolveIn(ws, p)
                if (inWs != null && (inWs.isDirectory || inWs.isFile)) {
                    inWs
                } else {
                    AgentWorkspace.resolveIn(AgentWorkspace.root(), p)
                }
            } ?: ws
        if (target == null || !target.isDirectory) {
            return "目录不存在或不是文件夹：可用相对路径（工作区内）或「其他工作区名/子路径」（跨工作区）重试。"
        }

        val files = target.walkTopDown()
            .filter { f ->
                val relative = f.relativeTo(target).path.replace('\\', '/')
                f.isFile && !relative.startsWith(".git/") && relative != ".nomedia"
            }
            .take(MAX_ENTRIES + 1).toList()
        val truncated = files.size > MAX_ENTRIES
        val shown = files.take(MAX_ENTRIES)
        if (shown.isEmpty()) {
            return "目录「${displayPath(target, ws)}」目前是空的，还没有任何文件。"
        }

        return buildString {
            append(
                "目录「${displayPath(target, ws)}」共 ${if (truncated) "超过 $MAX_ENTRIES" else shown.size} 个文件：\n",
            )
            shown.forEach { f ->
                append("- ${displayPath(f, ws)}（${formatSize(f.length())}）\n")
            }
            if (truncated) append("（文件过多，仅显示前 $MAX_ENTRIES 个）")
        }.trimEnd()
    }

    private fun formatSize(bytes: Long): String = when {
        bytes >= 1_000_000 -> "%.1f MB".format(bytes / 1_000_000.0)
        bytes >= 1_000 -> "%.1f KB".format(bytes / 1_000.0)
        else -> "$bytes B"
    }

    private companion object {
        const val MAX_ENTRIES = 300
    }
}

class ReadWorkspaceFileTool : Tool {

    override val name: String = "read_workspace_file"

    override val description: String =
        "读取工作区内某个文本文件的内容（path 为工作区内相对路径，如 notes/周报.md；" +
            "跨工作区可给「其他工作区名/子路径」或 /storage/emulated/0/ximora/workspace/… 绝对路径）。" +
            "每次返回约 $READ_FILE_BATCH_CHARS 字，结果头标注总字数、当前批次与是否还有后续批次，" +
            "需要时用 offset（批序号，从 1 开始）逐批继续。改写文件前先用它读原文。" +
            "参数：path（必填）；offset（可选，批序号，默认 1）。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("path") {
                put("type", "string")
                put(
                    "description",
                    "文件相对/绝对路径（工作区内或 ximora/workspace 下跨工作区）；兼容 filename/file_path 等写法；不支持「..」",
                )
            }
            putJsonObject("offset") {
                put("type", "integer")
                put("description", "批序号（从 1 开始），默认 1")
            }
        }
        putJsonArray("required") {
            add(JsonPrimitive("path"))
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val rawPath = AgentWorkspace.pickFileArg(args).orEmpty()
        if (rawPath.isEmpty()) return "缺少文件路径（path）。"
        val offset = ((args["offset"] as? Number)?.toInt() ?: 1).coerceAtLeast(1)
        ctx.checkCancelled()

        val ws = AgentWorkspace.dirFor(ctx.appContext, ctx.sessionId) ?: return AgentWorkspace.MISSING_HINT
        val file = AgentWorkspace.resolveToolPath(ws, rawPath)
            ?: return "路径「$rawPath」不合法：只接受工作区内或 /storage/emulated/0/ximora/workspace 下的相对/绝对路径，不支持「..」与越出该目录的路径。"
        if (!file.exists()) {
            return "不存在文件「${displayPath(file, ws)}」，可先用 list_workspace 查看现有文件（跨工作区路径也可）。"
        }
        if (!file.isFile) return "「${displayPath(file, ws)}」不是文件（可能是文件夹），请用 list_workspace 查看其内容。"

        val bytes = try {
            file.readBytes()
        } catch (e: Exception) {
            return "读取失败：${e.message ?: "未知错误"}"
        }
        if (bytes.isEmpty()) return "文件「${displayPath(file, ws)}」是空的（0 字节）。"
        if (bytes.take(8000).any { it == 0.toByte() }) {
            return "「${displayPath(file, ws)}」看起来是二进制文件，无法按文本读取。"
        }
        val text = decodeText(bytes)
        val totalBatches = ((text.length + READ_FILE_BATCH_CHARS - 1) / READ_FILE_BATCH_CHARS).coerceAtLeast(1)
        val batch = offset.coerceIn(1, totalBatches)
        val start = (batch - 1) * READ_FILE_BATCH_CHARS
        val end = minOf(start + READ_FILE_BATCH_CHARS, text.length)
        val rel = displayPath(file, ws)
        val lineRange = textLineRange(text, start.toLong(), text.substring(start, end))

        return buildString {
            append("文件「$rel」共 ${text.length} 字（$totalBatches 批），以下为第 $batch/$totalBatches 批")
            if (lineRange != null) append("（第 ${lineRange.first}-${lineRange.second} 行）")
            append("：\n\n")
            append(text.substring(start, end))
            if (batch < totalBatches) {
                append("\n\n（本批结束，还有 ${totalBatches - batch} 批；用 offset=${batch + 1} 继续读取）")
            }
        }
    }

    private fun decodeText(bytes: ByteArray): String = try {
        Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString()
    } catch (e: CharacterCodingException) {
        try {
            Charset.forName("GBK").decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        } catch (e2: Exception) {
            String(bytes, Charsets.ISO_8859_1)
        }
    }
}
