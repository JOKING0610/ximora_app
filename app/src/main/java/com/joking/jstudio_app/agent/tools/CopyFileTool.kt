package com.joking.jstudio_app.agent.tools

import com.joking.jstudio_app.R
import com.joking.jstudio_app.agent.ApprovalMode
import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import com.joking.jstudio_app.ui.OperationConfirm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.File

class CopyFileTool : Tool {

    override val name: String = "copy_file"

    override val description: String =
        "把设备上其他位置的文件复制到本对话工作区（复制后你才能读取它的内容）。" +
            "用户上传的文件只能在会话附件目录内读取；当用户要求查看设备上某个已有文件（如「下载」里的文档）时，" +
            "用本工具请求复制——每次都会弹窗请用户批准，用户拒绝时不要重试。" +
            "参数：source（必填，源文件的绝对路径，如 /storage/emulated/0/Download/a.pdf）；" +
            "target（可选，工作区内的相对路径，默认 imports/源文件名；已存在同名文件时会拒绝，请换名）。" +
            "复制成功后在结果里拿到工作区路径，用 read_workspace_file 分批读取。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("source") {
                put("type", "string")
                put("description", "源文件的绝对路径（设备上的真实路径，如 /storage/emulated/0/Download/report.pdf）")
            }
            putJsonObject("target") {
                put("type", "string")
                put("description", "工作区内的相对路径（可含子目录），默认 imports/源文件名；不能覆盖已存在文件")
            }
        }
        putJsonArray("required") { add("source") }
    }

    override val timeoutMs: Long get() = 9_999_000L

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val sourceRaw = (args["source"] as? String)?.trim().orEmpty()
        if (sourceRaw.isEmpty()) return "缺少源文件路径（source）。"
        val ws = AgentWorkspace.dirFor(ctx.appContext, ctx.sessionId)
            ?: return AgentWorkspace.MISSING_HINT

        val source = runCatching { File(sourceRaw).canonicalFile }.getOrNull()
            ?: return "无法解析源文件路径：$sourceRaw"
        if (!source.isFile) return "源路径不存在或不是文件：$sourceRaw"
        val dataDir = runCatching { ctx.appContext.dataDir.canonicalPath }.getOrNull()
        if (dataDir != null && (source.path == dataDir || source.path.startsWith(dataDir + File.separator))) {
            return "不允许复制应用内部私有目录中的文件。"
        }
        val size = source.length()
        if (size <= 0L) return "源文件为空：$sourceRaw"
        if (size > MAX_BYTES) {
            return "文件过大：${formatSize(size)}（上限 ${MAX_BYTES / 1024 / 1024} MB）。"
        }

        val targetRel = (args["target"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            ?: "imports/${source.name}"
        val dest = AgentWorkspace.resolveIn(ws, targetRel)
            ?: return "目标路径不合法（需为工作区内的相对路径，且不能包含 ..）：$targetRel"
        if (dest.exists()) return "目标已存在：$targetRel。请换一个 target 文件名后再试。"
        ctx.checkCancelled()

        val result = if (ApprovalMode.skipsAllConfirms(ctx.settings.approvalMode)) {
            OperationConfirm.ConfirmResult.ALLOW_ONCE
        } else {
            OperationConfirm.request(
                context = ctx.appContext,
                title = ctx.appContext.getString(R.string.copy_file_confirm_title),
                message = ctx.appContext.getString(
                    R.string.copy_file_confirm_message,
                    source.path,
                    formatSize(size),
                    targetRel,
                ),
                allowAlways = false,
            )
        }
        if (result == OperationConfirm.ConfirmResult.DENY) {
            return "用户拒绝了本次文件复制，未复制任何内容。不要重试；可请用户直接把该文件发送到对话里。"
        }
        ctx.checkCancelled()

        ctx.emitProgress("正在复制文件…", 50)
        val copied = withContext(Dispatchers.IO) {
            runCatching {
                dest.parentFile?.mkdirs()
                source.inputStream().use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
            }.isSuccess
        }
        if (!copied) {
            runCatching { dest.delete() }
            return "复制失败：无法读取源文件或写入工作区（可能是存储权限未授予，或文件已被移动）。"
        }
        ctx.emitProgress("文件已复制", 100)
        return buildString {
            append("已复制「${source.name}」到本对话工作区：$targetRel（${formatSize(size)}）。")
            append("\n接下来用 read_workspace_file（path=$targetRel）按需分批读取内容；文件保留在工作区，可反复读取。")
        }
    }

    private fun formatSize(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${(bytes * 10 / 1024) / 10.0} KB"
        else -> "${(bytes * 10 / (1024 * 1024)) / 10.0} MB"
    }

    private companion object {
        const val MAX_BYTES = 50L * 1024 * 1024
    }
}
