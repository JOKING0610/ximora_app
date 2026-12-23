package com.joking.jstudio_app.agent.tools

import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import com.joking.jstudio_app.data.MemoryRepository
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

class MemoryEditTool : Tool {

    override val name: String = "memory_edit"

    override val description: String =
        "记住或修改关于用户的长期信息（见系统提示中的「关于用户的长期记忆」）。" +
            "当你了解到用户本人的稳定信息时，用 action=remember 记一条（一次一件，100 字以内）。值得记的包括：" +
            "称呼与身份职业、所在城市；性格特点（如直接/谨慎、幽默感）；习惯（作息、口味、常用软件、口头禅等）；" +
            "说话与沟通风格（喜欢简洁还是详尽、语气与称呼偏好）；喜好与厌恶；工作与项目背景；长期目标与计划。" +
            "只写关于用户本人的稳定事实，不要记一次性闲聊、临时任务细节、你自己说过的话、密码/验证码等敏感信息。" +
            "用户明确要求修改或忘掉某些信息、或需要整理汇总时，用 action=append 追加或 action=replace 整体重写汇总。" +
            "不要为了「记而记」：不值得长期保留的内容不要写。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("action") {
                put("type", "string")
                put("description", "remember=加一条零散记忆；append=追加到汇总末尾；replace=整体替换汇总")
                putJsonArray("enum") {
                    add(JsonPrimitive("remember"))
                    add(JsonPrimitive("append"))
                    add(JsonPrimitive("replace"))
                }
            }
            putJsonObject("content") {
                put("type", "string")
                put("description", "要写入的内容：remember 为一条事实；append 为新增条目；replace 为完整的汇总正文")
            }
        }
        putJsonArray("required") {
            add(JsonPrimitive("action"))
            add(JsonPrimitive("content"))
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        if (!ctx.settings.memoryEnabled) return "长期记忆未开启，无法写入。请在设置中开启「长期记忆」。"
        val action = (args["action"] as? String)?.trim()?.lowercase() ?: "remember"
        val content = (args["content"] as? String)?.trim().orEmpty()
        if (content.isEmpty()) return "请提供要写入的内容（content）。"
        val repo = MemoryRepository.getInstance(ctx.appContext)

        if (action == "remember") {
            val added = repo.addIfAbsent(listOf(content))
            if (added == 0) return "这条信息已经在记忆里了（或与已有记忆重复），未重复写入。"
            return "已记住：$content（当前零散记忆共 ${repo.loadAll().size} 条）。"
        }

        val maxChars = ctx.settings.summaryMaxChars
        val ok = repo.editSummary(content, append = action == "append", maxChars = maxChars)
        if (!ok) {
            return "记忆汇总超出 ${maxChars} 字上限，未写入。请精简 content 后重试。"
        }
        val length = repo.loadSummary()?.content?.length ?: content.length
        return if (action == "append") "已追加到记忆汇总（当前 $length 字）。" else "已更新记忆汇总（当前 $length 字）。"
    }
}
