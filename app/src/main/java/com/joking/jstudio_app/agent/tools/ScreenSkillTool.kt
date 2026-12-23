package com.joking.jstudio_app.agent.tools

import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import com.joking.jstudio_app.data.ScreenSkillRepository
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

class ScreenSkillTool : Tool {

    override val name: String = "screen_skill"

    override val description: String =
        "记住或更新「在某个应用里怎么完成某件事」的屏幕操作经验，供以后同类任务直接参考。" +
            "当你在一次操作中摸清了某个应用的界面路径（比如「微信里给某人发消息要先点搜索框再输入名字」），" +
            "用 action=remember 记下来；发现之前记的做法过时或错误时，用 action=forget 按 id 删掉重记。" +
            "goal 写「要达成什么」（如「发消息给联系人」），steps 写「按什么顺序做什么」（写做法，不写坐标）。" +
            "只在真的摸清做法、且以后可能再用时记，一次性的操作过程不要记。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("action") {
                put("type", "string")
                put("description", "remember=记住/更新一条经验；forget=删除一条过时的经验")
                putJsonArray("enum") {
                    add(JsonPrimitive("remember"))
                    add(JsonPrimitive("forget"))
                }
            }
            putJsonObject("app") {
                put("type", "string")
                put("description", "应用名或包名（remember 时建议填，便于以后按应用召回）")
            }
            putJsonObject("goal") {
                put("type", "string")
                put("description", "要达成的目标（如「发消息给联系人」「关闭个性化推荐」）")
            }
            putJsonObject("steps") {
                put("type", "array")
                put("description", "操作步骤，每条一句话写「做什么」，4-8 条；不要写坐标")
                putJsonObject("items") { put("type", "string") }
            }
            putJsonObject("id") {
                put("type", "string")
                put("description", "forget 时要删除的经验 id（见提示词里注入的经验列表）")
            }
        }
        putJsonArray("required") { add(JsonPrimitive("action")) }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        if (ctx.settings.accessMode == "off") {
            return "手机操作未开启，无法记录屏幕操作经验。请在 设置-手机操作 中开启。"
        }
        ctx.checkCancelled()
        val repo = ScreenSkillRepository.getInstance(ctx.appContext)
        val action = (args["action"] as? String)?.trim()?.lowercase() ?: "remember"

        if (action == "forget") {
            val id = (args["id"] as? String)?.trim().orEmpty()
            if (id.isEmpty()) return "请提供要删除的经验 id（id）。"
            repo.forget(id)
            return "已删除该条屏幕操作经验。"
        }

        val app = (args["app"] as? String)?.trim().orEmpty()
        val goal = (args["goal"] as? String)?.trim().orEmpty()
        val steps = (args["steps"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content }
            ?: (args["steps"] as? List<*>)?.mapNotNull { it?.toString() }
            ?: emptyList()
        if (goal.isEmpty()) return "请提供目标（goal）。"
        if (steps.isEmpty()) return "请提供操作步骤（steps）。"

        val (label, pkg) = ScreenSkillRepository.splitApp(app)
        val entity = repo.remember(
            appLabel = label,
            packageName = pkg,
            goal = goal,
            steps = steps,
        ) ?: return "经验内容无效（目标或步骤为空），未记录。"
        return "已记住这条屏幕操作经验（id=${entity.id}）：在「${entity.appLabel.ifBlank { entity.packageName.orEmpty() }}」里，$goal。" +
            "以后遇到同类目标会自动带给你参考。"
    }
}
