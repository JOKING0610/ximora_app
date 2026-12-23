package com.joking.jstudio_app.agent.tools

import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

internal fun argPath(args: Map<String, Any?>): String? =
    listOf("path", "filename", "file_path", "filepath", "file", "name")
        .firstNotNullOfOrNull { (args[it] as? String)?.trim()?.takeIf(String::isNotEmpty) }

internal fun argAction(args: Map<String, Any?>, vararg allowed: String, default: String): String {
    val raw = (args["action"] as? String)?.trim()?.lowercase().orEmpty()
    return if (raw in allowed) raw else default
}

class TimeTool : Tool {
    override val name = "time"
    override val description = "读取设备当前的系统时间：本地日期时间、星期、时区与 Unix 时间戳。"
    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {}
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        return SystemTimeTool().execute(emptyMap(), ctx)
    }
}

class AttachmentTool : Tool {
    override val name = "attachment"
    override val description = "查看或读取用户发送过的文件。action=info/read/search（默认 read）；search 需 query，read 支持 offset/chars/tail。"
    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("action") {
                put("type", "string")
                putJsonArray("enum") { add(JsonPrimitive("info")); add(JsonPrimitive("read")); add(JsonPrimitive("search")) }
                put("description", "info=元数据；read=分批读取（默认）；search=关键词搜索")
            }
            putJsonObject("path") { put("type", "string"); put("description", "用户上传文件的原件绝对路径") }
            putJsonObject("name") { put("type", "string"); put("description", "文件名或关键词（模糊匹配）") }
            putJsonObject("index") { put("type", "integer"); put("description", "第几个附件，1=最近，默认 1") }
            putJsonObject("offset") { put("type", "integer"); put("description", "读取批次，从 1 开始") }
            putJsonObject("chars") { put("type", "integer"); put("description", "本批字符数，默认 6000，范围 500-100000") }
            putJsonObject("tail") { put("type", "boolean"); put("description", "true=读取最后一批") }
            putJsonObject("query") { put("type", "string"); put("description", "搜索关键词，逗号分隔可批量") }
            putJsonObject("context_lines") { put("type", "integer"); put("description", "搜索上下文行数 0-5") }
            putJsonObject("column") { put("type", "string"); put("description", "CSV/TSV 按列名或列号匹配") }
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        return when (argAction(args, "info", "read", "search", default = "read")) {
            "info" -> FileInfoTool().execute(args, ctx)
            "search" -> SearchFileTool().execute(args, ctx)
            else -> ReadFileTool().execute(args, ctx)
        }
    }
}

class TaskTool : Tool {
    override val name = "task"
    override val description = "管理任务与定时调度。action=list/create/update/delete/run（默认 list）；create 需 prompt，update/delete/run 需 id。"
    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("action") {
                put("type", "string")
                putJsonArray("enum") {
                    add(JsonPrimitive("list")); add(JsonPrimitive("create")); add(JsonPrimitive("update"))
                    add(JsonPrimitive("delete")); add(JsonPrimitive("run"))
                }
                put("description", "任务操作，默认 list")
            }
            putJsonObject("id") { put("type", "string"); put("description", "任务 id（来自 list）") }
            putJsonObject("prompt") { put("type", "string"); put("description", "到点后发进会话的完整提示词") }
            putJsonObject("title") { put("type", "string"); put("description", "任务短标题") }
            putJsonObject("cron") { put("type", "string"); put("description", "5 段 cron，如 0 10 * * *") }
            putJsonObject("at") { put("type", "string"); put("description", "一次性时间 yyyy-MM-dd HH:mm") }
            putJsonObject("clear_schedule") { put("type", "boolean"); put("description", "update 时清除调度") }
            putJsonObject("enabled") { put("type", "boolean"); put("description", "update 时启用/停用") }
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        return when (argAction(args, "list", "create", "update", "delete", "run", default = "list")) {
            "create" -> TaskCreateTool().execute(args, ctx)
            "update" -> TaskUpdateTool().execute(args, ctx)
            "delete" -> TaskDeleteTool().execute(args, ctx)
            "run" -> TaskRunTool().execute(args, ctx)
            else -> TaskListTool().execute(args, ctx)
        }
    }
}

class SkillTool : Tool {
    override val name = "skill"
    override val description = "读取已安装技能的内容。action=read（默认 read）；read 需 id。"
    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("action") {
                put("type", "string")
                putJsonArray("enum") { add(JsonPrimitive("read")) }
                put("description", "技能操作，默认 read")
            }
            putJsonObject("id") { put("type", "string"); put("description", "技能 id（read 用）") }
            putJsonObject("file") { put("type", "string"); put("description", "技能包内资源路径（read 可选）") }
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        return SkillReadTool().execute(args, ctx)
    }
}

object MergedTools {
    fun all(): List<Tool> = listOf(TimeTool(), AttachmentTool(), TaskTool(), SkillTool())
}
