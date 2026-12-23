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


class EditFileTool : Tool {

    override val name: String = "edit_file"

    override val description: String =
        "精确替换本对话工作区内已有文本文件中的一段文字（适合局部修改源码/文档，无需整体重写）。" +
            "path 为工作区内相对路径（工作区位于 /storage/emulated/0/ximora/workspace/{工作区名}，" +
            "也接受工作区内绝对路径与跨工作区路径（其他工作区名/子路径）；不支持「..」）。" +
            "old_text 必须与文件原文完全一致且默认只允许出现一次；" +
            "出现多次时会报错，可传 replace_all=true 全量替换，或在 old_text 中多带几行上下文使匹配唯一。" +
            "参数：path（必填，文件名称/路径；兼容 filename/file_path 等写法）；old_text（文件已存在时必填，要替换的原文片段）；new_text（必填，替换后的文本，可传空串删除）；" +
            "replace_all（可选，true 时替换所有出现处，默认 false）。" +
            "目标文件不存在时会自动创建（父目录一并创建）并以 new_text 作为初始内容。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("path") {
                put("type", "string")
                put("description", "必填：文件名称或路径（工作区内相对/绝对路径，如 src/main/App.kt）；" +
                    "兼容 filename/file_path/filepath/file/name；不接受「..」")
            }
            putJsonObject("old_text") {
                put("type", "string")
                put("description", "要替换的原文片段（与文件内容完全一致）；文件不存在时可省略（自动创建并写入 new_text）")
            }
            putJsonObject("new_text") {
                put("type", "string")
                put("description", "替换后的文本（传空串表示删除该片段）")
            }
            putJsonObject("replace_all") {
                put("type", "boolean")
                put("description", "true=替换所有出现处；默认 false（要求唯一匹配）")
            }
        }
        putJsonArray("required") {
            add(JsonPrimitive("path"))
            add(JsonPrimitive("new_text"))
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val oldTextArg = args["old_text"] as? String
        val newText = args["new_text"] as? String ?: return "缺少替换后的文本（new_text）。"
        val rawPath = AgentWorkspace.pickFileArg(args)
            ?: return "缺少文件名称（path/filename）。编辑或修改文件时必须传入文件名称；若要新建文件，请用 write_file。"
        val replaceAll = when (val raw = args["replace_all"]) {
            is Boolean -> raw
            is String -> raw.equals("true", ignoreCase = true)
            else -> false
        }
        ctx.checkCancelled()

        val ws = AgentWorkspace.dirFor(ctx.appContext, ctx.sessionId) ?: return AgentWorkspace.MISSING_HINT
        val resolved = AgentWorkspace.resolveToolPathLenient(ws, rawPath)
            ?: return "路径「$rawPath」无法落到 ximora/workspace 内：请使用相对路径，或工作区内绝对路径（含跨工作区路径），不支持「..」。"
        val file = resolved.file
        val adjustedNote = resolved.adjustedFrom?.let {
            "\n原路径「$it」越出了 ximora/workspace 根目录，已自动改为工作区内的「${file.relativeTo(ws).path}」。"
        }.orEmpty()
        if (!file.exists()) {
            return createAndReport(ws, file, newText, adjustedNote)
        }
        if (!file.isFile) return "「${displayPath(file, ws)}」不是文件（可能是文件夹）。"
        val oldText = oldTextArg?.takeIf { it.isNotEmpty() }
            ?: return "文件「${file.relativeTo(ws).path}」已存在，缺少要替换的原文（old_text）。"

        val bytes = try {
            file.readBytes()
        } catch (e: Exception) {
            return "读取失败：${e.message ?: "未知错误"}"
        }
        if (bytes.take(8000).any { it == 0.toByte() }) {
            return "「${displayPath(file, ws)}」看起来是二进制文件，无法按文本编辑。"
        }
        val text = decodeText(bytes)
        val rel = displayPath(file, ws)
        val occurrences = countOccurrences(text, oldText)
        if (occurrences == 0) {
            return "文件「$rel」中未找到 old_text：请确认与原文完全一致（含空格与换行），可先用 read_workspace_file 读取原文。"
        }
        if (occurrences > 1 && !replaceAll) {
            return "old_text 在文件「$rel」中出现了 $occurrences 次，无法确定要改哪一处：" +
                "如确需全部替换请传 replace_all=true；否则请在 old_text 中多带几行上下文使匹配唯一。"
        }

        val updated = if (replaceAll) text.replace(oldText, newText) else text.replaceFirst(oldText, newText)
        val replaced = if (replaceAll) occurrences else 1
        try {
            file.writeBytes(updated.toByteArray(Charsets.UTF_8))
        } catch (e: Exception) {
            return "写入失败：${e.message ?: "未知错误"}"
        }
        ctx.checkCancelled()

        return "已编辑文件「$rel」：替换 $replaced 处（${if (replaceAll) "全量替换" else "唯一匹配"}），现共 ${file.length()} B。" +
            "如需保留可回退版本，可用 git（action=commit）提交。$adjustedNote"
    }

    private fun createAndReport(
        ws: File,
        file: File,
        content: String,
        adjustedNote: String,
    ): String {
        try {
            file.parentFile?.mkdirs()
            file.writeBytes(content.toByteArray(Charsets.UTF_8))
        } catch (e: Exception) {
            return "自动创建文件失败：${e.message ?: "未知错误"}"
        }
        val rel = displayPath(file, ws)
        return buildString {
            append("文件「$rel」原本不存在，已自动创建（${file.length()} B）并以 new_text 作为初始内容。")
            append(adjustedNote)
        }
    }

    private fun countOccurrences(text: String, needle: String): Int {
        var count = 0
        var idx = text.indexOf(needle)
        while (idx >= 0) {
            count++
            idx = text.indexOf(needle, idx + needle.length)
        }
        return count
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

class DeleteFileTool : Tool {

    override val name: String = "delete_file"

    override val description: String =
        "删除工作区内的一个文件或空目录（path 为工作区内相对路径，工作区位于 /storage/emulated/0/ximora/workspace/{工作区名}；" +
            "也接受工作区内绝对路径与跨工作区路径（其他工作区名/子路径）；不支持「..」）。" +
            "出于安全考虑只允许删除文件与空目录：目录内仍有内容时会拒绝。" +
            "删除不会被自动提交——需要保留可回退版本请先用 git 工具提交。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("path") {
                put("type", "string")
                put("description", "要删除的文件/空目录相对路径（或根内绝对路径/跨工作区路径），不支持「..」")
            }
        }
        putJsonArray("required") {
            add(JsonPrimitive("path"))
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val rawPath = AgentWorkspace.pickFileArg(args).orEmpty()
        if (rawPath.isEmpty()) return "缺少文件路径（path）。"
        ctx.checkCancelled()

        val ws = AgentWorkspace.dirFor(ctx.appContext, ctx.sessionId) ?: return AgentWorkspace.MISSING_HINT
        val file = AgentWorkspace.resolveToolPath(ws, rawPath)
            ?: return "路径「$rawPath」不合法：只接受工作区内或 ximora/workspace 下的相对/绝对路径，不支持「..」与越出该目录的路径。"
        if (!file.exists()) return "不存在「${displayPath(file, ws)}」，可先用 list_workspace 查看现有文件。"
        if (file.isDirectory) {
            val hasContent = file.walkTopDown().any { it != file }
            if (hasContent) {
                return "「${displayPath(file, ws)}」是非空目录，本工具只允许删除文件与空目录；请先删除其中的内容。"
            }
        }

        val rel = displayPath(file, ws)
        val deleted = try {
            file.delete()
        } catch (e: Exception) {
            false
        }
        if (!deleted || file.exists()) return "删除失败：「$rel」可能被占用或权限不足。"
        return "已删除「$rel」。需要保留可回退版本时，请先用 git 工具提交再删除。"
    }
}

class MoveFileTool : Tool {

    override val name: String = "move_file"

    override val description: String =
        "在工作区内重命名或移动文件/目录（from 与 to 为工作区内相对路径，工作区位于 /storage/emulated/0/ximora/workspace/{工作区名}；" +
            "也接受根内绝对路径与跨工作区路径；不支持「..」）；目标父目录不存在时自动创建，" +
            "目标已存在时会拒绝。移动不会被自动提交——需要保留可回退版本请先用 git 工具提交。" +
            "参数：from（必填，现有文件/目录的路径）；to（必填，移动后的路径）。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("from") {
                put("type", "string")
                put("description", "现有文件/目录的工作区内相对路径（或根内绝对路径/跨工作区路径），不支持「..」")
            }
            putJsonObject("to") {
                put("type", "string")
                put("description", "移动后的工作区内相对路径（或根内绝对路径/跨工作区路径），不支持「..」")
            }
        }
        putJsonArray("required") {
            add(JsonPrimitive("from"))
            add(JsonPrimitive("to"))
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val rawFrom = AgentWorkspace.pickArg(args, listOf("from", "from_path", "source", "src", "path")).orEmpty()
        val rawTo = AgentWorkspace.pickArg(args, listOf("to", "to_path", "target", "dest", "destination")).orEmpty()
        if (rawFrom.isEmpty()) return "缺少源路径（from）。"
        if (rawTo.isEmpty()) return "缺少目标路径（to）。"
        ctx.checkCancelled()

        val ws = AgentWorkspace.dirFor(ctx.appContext, ctx.sessionId) ?: return AgentWorkspace.MISSING_HINT
        val source = AgentWorkspace.resolveToolPath(ws, rawFrom)
            ?: return "源路径「$rawFrom」不合法：只接受工作区内或 ximora/workspace 下的相对/绝对路径，不支持「..」与越出该目录的路径。"
        val target = AgentWorkspace.resolveToolPath(ws, rawTo)
            ?: return "目标路径「$rawTo」不合法：只接受工作区内或 ximora/workspace 下的相对/绝对路径，不支持「..」与越出该目录的路径。"
        if (!source.exists()) return "不存在「${displayPath(source, ws)}」，可先用 list_workspace 查看现有文件。"
        if (source == target) return "源与目标路径相同，无需移动。"
        if (source.isDirectory && target.canonicalPath.startsWith(source.canonicalPath + File.separator)) {
            return "不能把目录移动到它自己里面。"
        }
        if (target.exists()) return "目标「${displayPath(target, ws)}」已存在，请先删除或换个目标路径。"

        val relFrom = displayPath(source, ws)
        val relTo = displayPath(target, ws)
        val moved = try {
            target.parentFile?.mkdirs()
            source.renameTo(target)
        } catch (e: Exception) {
            false
        }
        if (!moved || !target.exists()) return "移动失败：「$relFrom」→「$relTo」可能被占用或权限不足。"
        return "已移动「$relFrom」→「$relTo」。需要保留可回退版本时，请先用 git 工具提交再移动。"
    }
}
