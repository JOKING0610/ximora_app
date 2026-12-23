package com.joking.jstudio_app.agent.tools

import com.joking.jstudio_app.agent.CronParser
import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import com.joking.jstudio_app.data.SchedulePresets
import com.joking.jstudio_app.data.TaskRepository
import com.joking.jstudio_app.data.TaskSchedule
import com.joking.jstudio_app.data.TaskScheduleCodec
import com.joking.jstudio_app.service.TaskFireResult
import com.joking.jstudio_app.service.TaskScheduler
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale


object TaskScheduleArgs {

    private val AT_FORMATS = listOf(
        "yyyy-MM-dd HH:mm:ss",
        "yyyy-MM-dd HH:mm",
        "yyyy/MM/dd HH:mm",
    )

    fun parse(cronRaw: String?, atRaw: String?): Pair<TaskSchedule?, String?> {
        val cron = cronRaw?.trim().orEmpty()
        val at = atRaw?.trim().orEmpty()
        if (cron.isEmpty() && at.isEmpty()) return TaskSchedule() to null
        if (cron.isNotEmpty() && at.isNotEmpty()) {
            return null to "cron 与 at 不能同时配置（一个是周期、一个是一次性），请只保留一个。"
        }
        if (cron.isNotEmpty()) {
            if (!CronParser.isValid(cron)) {
                return null to "cron 表达式不合法：$cron。需要标准 5 段「分 时 日 月 周」，" +
                    "如每天 10:00 = \"0 10 * * *\"，工作日 09:30 = \"30 9 * * 1-5\"。"
            }
            return TaskSchedule(
                kind = TaskSchedule.KIND_CRON,
                cron = cron,
                preset = SchedulePresets.fromCron(cron),
            ) to null
        }
        val parsed = parseAt(at)
            ?: return null to "at 时刻格式不合法：$at。支持「yyyy-MM-dd HH:mm」或「yyyy/MM/dd HH:mm」。"
        if (parsed <= System.currentTimeMillis()) {
            return null to "at 时刻已过去（$at）。一次性任务必须配置在未来。"
        }
        return TaskSchedule(kind = TaskSchedule.KIND_ONCE, at = parsed) to null
    }

    private fun parseAt(text: String): Long? {
        for (pattern in AT_FORMATS) {
            val fmt = SimpleDateFormat(pattern, Locale.getDefault()).apply { isLenient = false }
            val pos = ParsePosition(0)
            val d: Date = fmt.parse(text, pos) ?: continue
            if (pos.index == text.length) return d.time
        }
        return null
    }

    fun describe(schedule: TaskSchedule): String {
        val next = TaskScheduleCodec.nextFireAt(schedule, System.currentTimeMillis())
        val nextText = next?.let {
            "，下次执行：" + SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(it))
        }.orEmpty()
        return TaskScheduleCodec.describe(schedule) + nextText
    }
}

class TaskCreateTool : Tool {

    override val name: String = "task_create"

    override val description: String =
        "创建一个任务。任务 = 一段提示词 + 一个调度：到点后这段提示词会作为一条用户消息发进会话，" +
            "由正常的 Agent 对话完成（不需要预先拆分步骤）。适合「每天/每周/到点帮我做某事」。\n" +
            "调度三选一：cron（周期，标准 5 段「分 时 日 月 周」）、at（一次性，本地时间 yyyy-MM-dd HH:mm，须在未来）、" +
            "都不给 = 仅手动执行。不给调度时任务只能在任务页点「立即执行」。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("prompt") {
                put("type", "string")
                put("description", "到点后发进会话的完整提示词（写清楚要做什么、做到什么程度）")
            }
            putJsonObject("title") {
                put("type", "string")
                put("description", "任务短标题（约 20 字内）；缺省取提示词开头")
            }
            putJsonObject("cron") {
                put("type", "string")
                put("description", "周期调度：标准 5 段 cron，如每天 10:00 = \"0 10 * * *\"；与 at 二选一")
            }
            putJsonObject("at") {
                put("type", "string")
                put("description", "一次性调度：本地时间 yyyy-MM-dd HH:mm（必须在未来）；与 cron 二选一")
            }
        }
        putJsonArray("required") { add(JsonPrimitive("prompt")) }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val prompt = (args["prompt"] as? String)?.trim().orEmpty()
        if (prompt.isEmpty()) return "缺少任务提示词（prompt）。"
        val title = (args["title"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        val (schedule, err) = TaskScheduleArgs.parse(args["cron"] as? String, args["at"] as? String)
        if (schedule == null) return err ?: "调度参数不合法。"
        val repo = TaskRepository.getInstance(ctx.appContext)
        val id = repo.create(
            prompt = prompt,
            title = title,
            sessionId = ctx.sessionId,
            schedule = schedule,
        )
        repo.get(id)?.let { TaskScheduler.schedule(ctx.appContext, it) }
        val created = repo.get(id)
        return buildString {
            append("已创建任务「${created?.title ?: title ?: prompt.take(10)}」（id=$id）")
            if (schedule.kind != TaskSchedule.KIND_MANUAL) {
                append("。调度：${TaskScheduleArgs.describe(schedule)}")
            } else {
                append("。调度：仅手动（在任务页点「立即执行」）")
            }
        }
    }
}

class TaskListTool : Tool {

    override val name: String = "task_list"

    override val description: String =
        "查看现有任务清单：标题、提示词摘要、调度、启用状态、下次执行时间。修改、删除或立即执行前先用它拿到任务 id。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {}
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val tasks = TaskRepository.getInstance(ctx.appContext).getAll()
        if (tasks.isEmpty()) return "当前没有任何任务。"
        val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
        return buildString {
            appendLine("【任务清单】共 ${tasks.size} 个：")
            tasks.forEachIndexed { i, t ->
                val schedule = TaskScheduleCodec.decode(t.schedule)
                val next = if (!t.enabled) {
                    "已停用"
                } else {
                    val at = TaskScheduleCodec.nextFireAt(schedule, System.currentTimeMillis())
                    at?.let { "下次 " + fmt.format(Date(it)) } ?: "无自动调度"
                }
                appendLine(
                    "${i + 1}) ${t.title}（id=${t.id}）— " +
                        "调度：${TaskScheduleCodec.describe(schedule)} · $next · " +
                        "更新 ${fmt.format(Date(t.updatedAt))}",
                )
            }
        }
    }
}

class TaskUpdateTool : Tool {

    override val name: String = "task_update"

    override val description: String =
        "修改已有任务：标题、提示词、调度或启用状态（cron / at 语义同 task_create）。" +
            "clear_schedule=true 把任务改为仅手动。所有可选项都不给则无事发生。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("id") {
                put("type", "string")
                put("description", "任务 id（来自 task_list）")
            }
            putJsonObject("title") {
                put("type", "string")
                put("description", "新的短标题（约 20 字内）")
            }
            putJsonObject("prompt") {
                put("type", "string")
                put("description", "新的提示词全文")
            }
            putJsonObject("cron") {
                put("type", "string")
                put("description", "周期调度（标准 5 段 cron）；与 at 二选一")
            }
            putJsonObject("at") {
                put("type", "string")
                put("description", "一次性调度（本地时间 yyyy-MM-dd HH:mm，须在未来）；与 cron 二选一")
            }
            putJsonObject("clear_schedule") {
                put("type", "boolean")
                put("description", "true = 清除调度，改为仅手动执行")
            }
            putJsonObject("enabled") {
                put("type", "boolean")
                put("description", "启用/停用自动执行（false 时保留调度但不触发）")
            }
        }
        putJsonArray("required") { add(JsonPrimitive("id")) }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val id = (args["id"] as? String)?.trim().orEmpty()
        if (id.isEmpty()) return "缺少任务 id（先用 task_list 查看）。"
        val repo = TaskRepository.getInstance(ctx.appContext)
        val task = repo.get(id) ?: return "找不到任务：$id。用 task_list 确认 id。"
        val title = (args["title"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        val prompt = (args["prompt"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        val clearSchedule = args["clear_schedule"] as? Boolean == true
        val enabled = args["enabled"] as? Boolean
        val cronArg = (args["cron"] as? String)?.trim().orEmpty()
        val atArg = (args["at"] as? String)?.trim().orEmpty()
        val scheduleGiven = cronArg.isNotEmpty() || atArg.isNotEmpty()
        if (clearSchedule && scheduleGiven) {
            return "clear_schedule 与 cron/at 不能同时使用。"
        }
        var schedule: TaskSchedule? = null
        if (!clearSchedule && scheduleGiven) {
            val (parsed, err) = TaskScheduleArgs.parse(cronArg, atArg)
            if (parsed == null) return err ?: "调度参数不合法。"
            schedule = parsed
        }
        var updated = task
        if (title != null) updated = updated.copy(title = title.take(TaskRepository.TITLE_MAX_CHARS))
        if (prompt != null) updated = updated.copy(prompt = prompt)
        if (clearSchedule) updated = updated.copy(schedule = TaskScheduleCodec.encode(TaskSchedule()))
        if (schedule != null) updated = updated.copy(schedule = TaskScheduleCodec.encode(schedule))
        if (enabled != null) updated = updated.copy(enabled = enabled)
        if (updated == task) {
            return "没有需要修改的内容（给出 title/prompt/cron/at/clear_schedule/enabled 之一）。"
        }
        val saved = repo.update(updated)
        TaskScheduler.schedule(ctx.appContext, saved)
        val changes = buildList {
            if (title != null) add("标题→${saved.title}")
            if (prompt != null) add("提示词已更新")
            if (clearSchedule) add("调度→仅手动")
            else if (schedule != null) add("调度→${TaskScheduleCodec.describe(schedule)}")
            if (enabled != null) add(if (enabled) "已启用自动执行" else "已停用自动执行")
        }
        return "任务「${saved.title}」已更新：${changes.joinToString("；")}。"
    }
}

class TaskDeleteTool : Tool {

    override val name: String = "task_delete"

    override val description: String =
        "删除一个任务（连同其执行记录，不可恢复）。删除前与用户确认。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("id") {
                put("type", "string")
                put("description", "任务 id（来自 task_list）")
            }
        }
        putJsonArray("required") { add(JsonPrimitive("id")) }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val id = (args["id"] as? String)?.trim().orEmpty()
        if (id.isEmpty()) return "缺少任务 id（先用 task_list 查看）。"
        val repo = TaskRepository.getInstance(ctx.appContext)
        val task = repo.get(id) ?: return "找不到任务：$id。用 task_list 确认 id。"
        TaskScheduler.cancel(ctx.appContext, id)
        repo.delete(id)
        return "已删除任务「${task.title}」（id=$id）。"
    }
}

class TaskRunTool : Tool {

    override val name: String = "task_run"

    override val description: String =
        "立即执行一个任务（忽略调度与启用状态）：把提示词作为一条用户消息发进任务会话，" +
            "由正常对话完成。需要用户明确同意时再调用。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("id") {
                put("type", "string")
                put("description", "任务 id（来自 task_list）")
            }
        }
        putJsonArray("required") { add(JsonPrimitive("id")) }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val id = (args["id"] as? String)?.trim().orEmpty()
        if (id.isEmpty()) return "缺少任务 id（先用 task_list 查看）。"
        val repo = TaskRepository.getInstance(ctx.appContext)
        val task = repo.get(id) ?: return "找不到任务：$id。用 task_list 确认 id。"
        return when (TaskScheduler.runNow(ctx.appContext, id)) {
            TaskFireResult.DELIVERED -> "已执行任务「${task.title}」，提示词已发进会话。"
            TaskFireResult.QUEUED -> "任务「${task.title}」已排队，会话空闲时会自动发送。"
            TaskFireResult.IGNORED -> "任务「${task.title}」执行失败：记录已不存在。"
        }
    }
}
