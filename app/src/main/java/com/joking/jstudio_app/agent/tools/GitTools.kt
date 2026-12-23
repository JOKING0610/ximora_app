package com.joking.jstudio_app.agent.tools

import com.joking.jstudio_app.agent.Tool
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

private val GIT_ACTIONS = setOf("status", "init", "add", "commit", "diff", "restore", "reset", "log")

class GitTool : Tool {

    override val name: String = "git"

    override val description: String =
        "本对话工作区的 git 版本管理（工作区创建后需先 action=init 初始化仓库；App 不会自动提交）。" +
            "action=status 看改动清单；init 初始化；add 暂存（path 可选，缺省全部）；" +
            "commit 提交全部改动（message 必填）；diff 看未提交改动与最近一次提交的差异；" +
            "restore 撤回未提交修改（path 可选，缺省全部已跟踪文件，未跟踪文件不受影响）；" +
            "reset 取消暂存（path 可选）；log 看提交历史。" +
            "参数：action（必填 ${GIT_ACTIONS.joinToString("/")}）；path（可选，文件相对路径）；" +
            "message（可选，commit 说明）；commit（可选，log 时查看某次提交详情）；limit（可选，log 条数）。"

    override val parameters: kotlinx.serialization.json.JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("action") {
                put("type", "string")
                put("description", "要执行的 git 操作：${GIT_ACTIONS.joinToString("/")}")
            }
            putJsonObject("path") {
                put("type", "string")
                put("description", "文件相对路径（add/restore/reset 用，缺省=全部）")
            }
            putJsonObject("message") {
                put("type", "string")
                put("description", "提交说明（commit 必填）")
            }
            putJsonObject("commit") {
                put("type", "string")
                put("description", "提交号（log 用，短哈希即可；不传则列出历史）")
            }
            putJsonObject("limit") {
                put("type", "integer")
                put("description", "历史条数上限（log 用，默认 20）")
            }
        }
        putJsonArray("required") {
            add(JsonPrimitive("action"))
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: com.joking.jstudio_app.agent.ToolContext): String {
        val action = AgentWorkspace.pickArg(args, listOf("action", "action_type", "operation"))?.lowercase()
            ?: return "缺少 action 参数：${GIT_ACTIONS.joinToString("/")}"
        if (action !in GIT_ACTIONS) {
            return "未知 action「$action」：支持 ${GIT_ACTIONS.joinToString("/")}"
        }
        val path = AgentWorkspace.pickArg(args, listOf("path", "file", "target"))
        val message = AgentWorkspace.pickArg(args, listOf("message", "msg"))
        val commit = AgentWorkspace.pickArg(args, listOf("commit", "hash", "ref")) ?: ""
        val limit = ((args["limit"] as? Number)?.toInt() ?: 20).coerceIn(1, 100)
        ctx.checkCancelled()

        val ws = AgentWorkspace.dirFor(ctx.appContext, ctx.sessionId)
            ?: return AgentWorkspace.MISSING_HINT
        return when (action) {
            "status" -> WorkspaceGit.status(ws)
            "init" -> WorkspaceGit.init(ws)
            "add" -> WorkspaceGit.stage(ws, path)
            "commit" -> {
                if (message.isNullOrBlank()) {
                    "缺少 message 参数：commit 需要一段简短的提交说明。"
                } else {
                    WorkspaceGit.commit(ws, message)
                }
            }
            "diff" -> {
                if (commit.isNotBlank()) {
                    "提交「$commit」的改动：\n\n" + WorkspaceGit.show(ws, commit)
                } else {
                    WorkspaceGit.diff(ws)
                }
            }
            "restore" -> WorkspaceGit.discard(ws, path)
            "reset" -> WorkspaceGit.unstage(ws, path)
            else -> {
                if (commit.isNotBlank()) {
                    "提交「$commit」的改动：\n\n" + WorkspaceGit.show(ws, commit)
                } else {
                    "工作区「${ws.name}」的版本历史：\n" + WorkspaceGit.history(ws, limit)
                }
            }
        }
    }
}

class CreateWorkspaceTool : Tool {

    override val name: String = "create_workspace"

    override val description: String =
        "为当前对话创建工作区（只能在 /storage/emulated/0/ximora/workspace 目录下创建）并绑定到本对话。" +
            "参数 name（必填）：工作区名称，可用中文、字母、数字、连字符，不要用路径分隔符或以点开头。" +
            "本对话已有工作区时返回现有信息（一个会话绑定一个工作区，不重复创建）。" +
            "工作区内支持跨工作区操作：可以访问并读写 ximora/workspace 下其他工作区的文件。" +
            "需要版本管理时再用 git（action=init）初始化仓库。"

    override val parameters: kotlinx.serialization.json.JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("name") {
                put("type", "string")
                put("description", "工作区名称（可中文/字母/数字/连字符，不用路径分隔符、不以点开头）")
            }
        }
        putJsonArray("required") {
            add(JsonPrimitive("name"))
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: com.joking.jstudio_app.agent.ToolContext): String {
        ctx.checkCancelled()
        if (ctx.sessionId == null) {
            return "缺少会话上下文：工作区绑定到对话，当前调用没有会话 id。"
        }
        AgentWorkspace.dirFor(ctx.appContext, ctx.sessionId)?.let { existing ->
            return "本对话已绑定工作区「${existing.name}」（${existing.absolutePath}），无需重复创建。" +
                "文件工具可直接使用；需要版本管理可用 git（action=init）。"
        }
        val name = AgentWorkspace.pickArg(args, listOf("name", "workspace", "title", "dir"))
            ?: return "缺少 name 参数：请给出工作区名称（如 项目笔记、demo-app）。"
        return when (val result = AgentWorkspace.create(ctx.appContext, ctx.sessionId!!, name)) {
            is AgentWorkspace.CreateResult.Created ->
                "工作区已创建并绑定：「${result.dir.name}」（${result.dir.absolutePath}）。" +
                    "文件工具（write_file/list_workspace 等）现在可用，也可跨工作区访问 ximora/workspace 下其他工作区；" +
                    "需要版本管理可用 git（action=init）初始化仓库。"
            is AgentWorkspace.CreateResult.Failed -> result.reason
        }
    }
}
