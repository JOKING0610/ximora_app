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
import java.io.FileOutputStream

class WriteFileTool : Tool {

    override val name: String = "write_file"

    override val description: String =
        "创建一个文本文件并写入内容（报告、笔记、清单、整理结果、代码片段等）。" +
            "本对话的工作区优先由用户在对话开始前选择（位于 /storage/emulated/0/ximora/workspace/{工作区名}），未选择时可先调用 create_workspace 创建；文件默认写入该工作区内；" +
            "filename 为工作区内的相对路径，支持子目录（如 notes/周报.md）、工作区内绝对路径，" +
            "或跨工作区写到 ximora/workspace 下其他工作区（其他工作区名/子路径）；不可使用「..」。" +
            "mode=overwrite 整体重写（默认），mode=append 在文件末尾追加（适合分段生成长文件）。" +
            "参数：filename（可选，相对路径；也接受 path/file_path 等写法，缺省时自动生成 未命名_时间.txt）；" +
            "content（必填，要写入的文本内容）；" +
            "mode（可选，overwrite/append）。目标文件或父目录不存在时会自动创建。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("filename") {
                put("type", "string")
                put("description", "工作区内的相对或绝对路径（如 周报.md 或 src/main/App.kt），建议带扩展名；" +
                    "也兼容 path/file_path/filepath/file/name；缺省时自动生成文件名，不接受「..」")
            }
            putJsonObject("content") {
                put("type", "string")
                put("description", "要写入的文本内容")
            }
            putJsonObject("mode") {
                put("type", "string")
                put("description", "overwrite=覆盖重写（默认）；append=追加到文件末尾")
            }
        }
        putJsonArray("required") {
            add(JsonPrimitive("content"))
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val content = AgentWorkspace.pickContentArg(args)
            ?: return "缺少要写入的内容（content）。"
        val providedName = AgentWorkspace.pickFileArg(args)
        val autoNamed = providedName == null
        val rawName = providedName ?: AgentWorkspace.autoFileName()
        val append = (args["mode"] as? String)?.trim()?.lowercase() == "append"
        ctx.checkCancelled()

        if (ctx.sessionId != null) {
            return writeToWorkspace(ctx, rawName, content, append, autoNamed)
        }
        return writeToGenerated(ctx, rawName, content, append, autoNamed)
    }

    private suspend fun writeToWorkspace(
        ctx: ToolContext,
        rawName: String,
        content: String,
        append: Boolean,
        autoNamed: Boolean,
    ): String {
        val ws = AgentWorkspace.dirFor(ctx.appContext, ctx.sessionId)
            ?: return AgentWorkspace.MISSING_HINT
        val resolved = AgentWorkspace.resolveToolPathLenient(ws, rawName)
            ?: return "路径「$rawName」无法落到 ximora/workspace 内：请使用相对路径（如 周报.md 或 notes/计划/第1周.md），不支持「..」。"
        val target = resolved.file
        val shownPath = target.relativeTo(ws).path
        val adjustedNote = resolved.adjustedFrom?.let {
            "\n原路径「$it」越出了 ximora/workspace 根目录，已自动改为工作区内的「$shownPath」。"
        }.orEmpty()
        return writeAndReport(target, shownPath, content, append, autoNamed,
            "已保存到本对话工作区（${ws.absolutePath}），用户可在文件管理器的「${AgentWorkspace.ROOT_LABEL}/${ws.name}」中直接查看。" +
                adjustedNote)
    }

    private suspend fun writeToGenerated(
        ctx: ToolContext,
        rawName: String,
        content: String,
        append: Boolean,
        autoNamed: Boolean,
    ): String {
        val safeName = sanitizeFileName(rawName)
        val dir = File(ctx.appContext.filesDir, "generated").apply { mkdirs() }
        return writeAndReport(File(dir, safeName), safeName, content, append, autoNamed,
            "位于应用内部目录 filesDir/generated。")
    }

    private fun writeAndReport(
        target: File,
        shownPath: String,
        content: String,
        append: Boolean,
        autoNamed: Boolean,
        locationNote: String,
    ): String {
        return try {
            target.parentFile?.mkdirs()
            if (append && target.exists()) {
                FileOutputStream(target, true).use { it.write(content.toByteArray(Charsets.UTF_8)) }
            } else {
                target.writeBytes(content.toByteArray(Charsets.UTF_8))
            }
            val bytes = target.length()
            val lines = content.count { it == '\n' } + 1
            buildString {
                append(
                    if (append) "已追加写入文件「$shownPath」（本次新增约 $lines 行，现共 $bytes B），"
                    else "已写入文件「$shownPath」（$bytes B），",
                )
                append(locationNote)
                if (autoNamed) append("\n未提供文件名，已自动创建文件「$shownPath」。")
                if (append) append("\n提示：append 为字节级追加，如需精确改写请用 overwrite 传入完整内容。")
            }
        } catch (e: Exception) {
            "写入文件失败：${e.message ?: "未知错误"}"
        }
    }

    private fun sanitizeFileName(raw: String): String {
        val last = raw.replace('\\', '/').substringAfterLast('/')
        val cleaned = last
            .replace("..", "")
            .map { if (it in ILLEGAL) '_' else it }
            .joinToString("")
            .trim()
            .take(80)
        return cleaned.ifEmpty { "untitled.txt" }
    }

    private companion object {
        val ILLEGAL = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')
    }
}