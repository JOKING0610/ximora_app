package com.joking.jstudio_app.agent.tools

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

object ToolUserView {

    private val json = Json { ignoreUnknownKeys = true }

    private val TOOL_REF_RE = Regex("""\b[a-z]{2,}(?:_[a-z]+)+\b""")

    private val MODEL_HINT_TAIL_RE = Regex("[。；]\\s*(?:用|请|要|可|需|界面|未|如|若).*$")

    private fun stripModelHint(line: String): String {
        if (!TOOL_REF_RE.containsMatchIn(line)) return line
        return line.replaceFirst(MODEL_HINT_TAIL_RE, "").trim().ifEmpty { line }
    }

    fun summarize(toolName: String, args: Map<String, Any?>, output: String, ok: Boolean): String? {
        if (output.isBlank()) return null
        return if (ok) summarizeOk(toolName, args, output) else summarizeError(output)
    }


    private fun summarizeOk(toolName: String, args: Map<String, Any?>, output: String): String? = when (toolName) {
        "write_file" -> firstClause(output) ?: "已写入文件"
        "edit_file" -> firstClause(output) ?: "已编辑文件"
        "delete_file" -> firstClause(output) ?: "已删除文件"
        "move_file" -> firstClause(output) ?: "已移动文件"
        "workspace" -> when ((args["action"] as? String)?.lowercase()) {
            "read" -> readSummary(output)
            "list" -> listSummary(output)
            "write" -> "已写入文件"
            "edit" -> "已编辑文件"
            "delete" -> "已删除文件"
            "move" -> "已移动文件"
            else -> firstClause(output) ?: "已更新工作区"
        }
        "copy_file" -> firstClause(output) ?: "已复制文件"
        "create_app" -> firstClause(output) ?: "已创建应用工程"
        "set_app_icon" -> firstClause(output) ?: "已更新应用图标"
        "git" -> firstLine(output)
        "read_file", "read_workspace_file", "attachment" -> readSummary(output)
        "list_workspace" -> listSummary(output)
        "search_workspace" -> searchWorkspaceSummary(args, output)
        "search_file" -> searchFileSummary(args, output)
        "system_time", "time", "task", "skill" -> firstLine(output)
        "memory_edit" -> "已更新长期记忆"
        "generate_speech" -> "已生成语音"
        "speech_recognize" -> output.trim()
            .substringAfter("语音识别结果：")
            .trim()
            .takeIf { it.isNotEmpty() }
            ?: firstLine(output)
        "delegate_result" -> {
            val count = Regex("(?m)^【D\\d+ ").findAll(output).count()
            if (count > 0) "已收取 $count 个委派任务的结果" else firstClause(output)
        }
        "skill_install", "adb", "http_request", "web_fetch", "contacts", "sms", "call",
        "email", "map", "device_control", "location_get", "calendar", "alarm_set",
        "notification_send", "app", "usage_stats", "network_diag", "media_library",
        "pick_file", "open_file", "archive", "view_image", "media_probe", "ocr_image",
        "scan_code", "camera_photo", "audio_record", "screen_record",
        -> firstLine(output)
        "browser_read" -> "已读取页面正文"
        "browser_observe" -> "已读取页面元素"
        "browser_record" -> firstClause(output) ?: "已录制浏览器页面视频"
        "browser_open", "browser_tap", "browser_type", "browser_scroll", "browser_back",
        "browser_press_key", "browser_wait_for", "browser_dialog", "browser_download",
        "browser_hand_to_user", "browser_close", "browser_tabs",
        -> firstClause(output) ?: "已操作浏览器页面"
        else -> genericSummary(output)
    }

    private fun genericSummary(output: String): String? = firstLine(output)

    private fun firstLine(output: String): String? =
        output.lineSequence().firstOrNull { it.isNotBlank() }?.trim()
            ?.let(::stripModelHint)
            ?.takeIf { it.isNotEmpty() }

    private fun firstClause(output: String): String? {
        val line = firstLine(output) ?: return null
        val cut = line.indexOfFirst { it == '，' || it == '。' || it == '：' }
        val clause = if (cut > 0) line.substring(0, cut) else line
        return clause.trim().takeIf { it.isNotEmpty() }
    }

    private fun readSummary(output: String): String? {
        val line = firstLine(output) ?: return null
        val cut = line.indexOf("，以下为")
        val head = if (cut > 0) line.substring(0, cut) else line.substringBefore("：")
        return head.trim().takeIf { it.isNotEmpty() }
    }

    private fun listSummary(output: String): String? {
        val count = output.lineSequence().count { it.trimStart().startsWith("- ") }
        return if (count > 0) "已列出工作区内容（共 $count 项）" else firstLine(output)
    }

    private fun searchWorkspaceSummary(args: Map<String, Any?>, output: String): String? {
        val query = (args["query"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            ?: return firstLine(output)
        val files = Regex("(?m)^## ").findAll(output).count()
        val hits = Regex("""命中 (\d+) 行""").find(output)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        return if (files > 0) "已搜索「$query」：$files 个文件命中 $hits 行" else "已搜索「$query」，无命中"
    }

    private fun searchFileSummary(args: Map<String, Any?>, output: String): String? {
        val query = (args["query"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            ?: return firstLine(output)
        val files = Regex("(?m)^【文件搜索：").findAll(output).count()
        val hits = Regex("(?m)^▶").findAll(output).count()
        return when {
            files > 0 && hits > 0 -> "已搜索「$query」：$files 个文件命中 $hits 行"
            files > 0 -> "已搜索「$query」，无命中"
            else -> "已搜索「$query」"
        }
    }


    private fun summarizeError(output: String): String? {
        val trimmed = output.trim()
        if (trimmed.startsWith("{")) {
            val message = runCatching {
                json.parseToJsonElement(trimmed).jsonObject["message"]?.jsonPrimitive?.content
            }.getOrNull()
            if (!message.isNullOrBlank()) return message
        }
        return firstLine(output)
    }
}
