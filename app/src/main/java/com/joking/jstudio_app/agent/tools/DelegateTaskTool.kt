package com.joking.jstudio_app.agent.tools

import com.joking.jstudio_app.agent.ChatSubAgentRunner
import com.joking.jstudio_app.agent.DelegateRegistry
import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import com.joking.jstudio_app.data.SmartRole
import com.joking.jstudio_app.util.FileLogger
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

class DelegateTaskTool : Tool {

    override val name: String = "delegate_task"

    override val timeoutMs: Long get() = Long.MAX_VALUE

    override val description: String =
        "把一段相对独立、可自包含的任务委派给对话子模型完成。" +
            "按任务复杂程度判断：多步依赖、多来源对比、批量阅读、多步写作等复杂任务应优先委派，" +
            "并默认 async=true 异步派发，安排子模型工作的同时你自己继续处理其他部分；" +
            "同步（省略 async）只用于马上需要结果的简单短任务。" +
            "子模型上下文独立，看不到当前对话，必须在 task 中写清完整背景、目标与输出要求。" +
            "按「任务委派」说明中的子模型能力选择：需要看图的用 images 附图并委派给支持图片识别的子模型；" +
            "需要查资料/读写文件等外部动作的委派给支持工具调用的子模型。" +
            "async=true 时任务转入后台立即返回任务编号（如 D1），可继续其他工作或再次派发，" +
            "之后用 delegate_result 收取结果；省略 async 则阻塞等待并直接返回交付文本。" +
            "可同时发起多个本工具并行执行多个任务，同一个子模型也可同时承担多个任务。" +
            "参数：task（必填）、model（可选，子模型显示名）、images（可选，逗号分隔的图片序号/文件名/生成图编号G1/绝对路径）、" +
            "async（可选，是否异步派发）。图片/视频/语音生成不要用本工具。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("task") {
                put("type", "string")
                put(
                    "description",
                    "要交给子模型的任务说明。子模型看不到当前对话，必须写清背景、目标、约束与输出要求。",
                )
            }
            putJsonObject("model") {
                put("type", "string")
                put("description", "可选：对话子模型的显示名称；不填自动选择第一个可用子模型")
            }
            putJsonObject("images") {
                put("type", "string")
                put(
                    "description",
                    "可选：随任务附带的图片，逗号分隔；可填会话上传图序号（1=最近上传）、" +
                        "本会话生成图的编号（G1=最近生成）、文件名关键词或绝对路径。" +
                        "只有「支持图片识别」的子模型能接收。",
                )
            }
            putJsonObject("async") {
                put("type", "boolean")
                put(
                    "description",
                    "可选：true 立即返回任务编号、子模型后台执行（用 delegate_result 收结果）；" +
                        "false/省略 阻塞等待并直接返回交付文本",
                )
            }
        }
        putJsonArray("required") { add(JsonPrimitive("task")) }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val main = ctx.model ?: return error(
            "DELEGATE_UNAVAILABLE", "当前环境不支持任务委派，请直接完成", retryable = false,
        )
        val subs = main.compose.chat.filter { it.active }
        if (subs.isEmpty()) {
            return error(
                "DELEGATE_NOT_ENABLED", "当前智能模型没有可用的对话子模型，请直接完成", retryable = false,
            )
        }
        val requested = (args["model"] as? String)?.trim().orEmpty()
        val sub = if (requested.isEmpty()) {
            subs.first()
        } else {
            subs.firstOrNull {
                it.displayName(SmartRole.CHAT).equals(requested, ignoreCase = true)
            } ?: return error(
                "SUB_MODEL_NOT_FOUND",
                "找不到对话子模型「$requested」，可用：${subs.joinToString("、") { it.displayName(SmartRole.CHAT) }}",
                retryable = true,
            )
        }
        val task = (args["task"] as? String)?.trim().orEmpty()
        if (task.isEmpty()) {
            return error("TASK_REQUIRED", "请提供要委派的任务说明（task）", retryable = false)
        }
        val displayName = sub.displayName(SmartRole.CHAT)
        val boundedTask = if (task.length > MAX_TASK_CHARS) {
            task.take(MAX_TASK_CHARS) + "\n（任务说明过长，已截断）"
        } else {
            task
        }
        val imageArg = (args["images"] as? String)?.trim().orEmpty()
        val imageDataUrls = if (imageArg.isEmpty()) {
            emptyList()
        } else if (!sub.supportsVision) {
            return error(
                "SUB_NO_VISION",
                "子模型「$displayName」不支持图片识别，无法接收附图；" +
                    "改用支持图片识别的子模型，或把图片内容写成文字说明放进 task",
                retryable = true,
            )
        } else {
            val refs = imageArg.split(',', '，', ';', '；', ' ')
                .map { it.trim() }.filter { it.isNotEmpty() }.take(MAX_IMAGES)
            val resolved = refs.mapNotNull { ref ->
                resolveImage(ctx, ref)?.let { (bytes, name) -> toDataUrl(bytes, name) }
            }
            if (resolved.isEmpty()) {
                return error(
                    "IMAGE_NOT_FOUND",
                    "附图未找到任何可用图片（$imageArg）。" +
                        "可用：会话上传图序号（1=最近）、生成图编号 G1（最近生成）、文件名关键词或绝对路径",
                    retryable = true,
                )
            }
            resolved
        }
        val async = (args["async"] as? Boolean) == true && ctx.scope != null
        FileLogger.log(
            "delegate",
            "委派任务给对话子模型「$displayName」（任务 ${boundedTask.length} 字，" +
                "附图 ${imageDataUrls.size} 张，${if (async) "异步" else "同步"}）",
        )
        ctx.checkCancelled()
        val subConfig = sub.toModelConfig(SmartRole.CHAT)

        if (async) {
            val scope = ctx.scope!!
            val registrySession = ctx.sessionId ?: "default"
            val job = DelegateRegistry.start(
                sessionId = registrySession,
                displayName = displayName,
                task = boundedTask,
                scope = scope,
            ) { task0 ->
                try {
                    val outcome = ChatSubAgentRunner().run(
                        model = subConfig,
                        settings = ctx.settings,
                        displayName = displayName,
                        description = sub.description,
                        task = boundedTask,
                        images = imageDataUrls,
                        onEvent = { event -> ctx.emitSubAgent?.invoke(event) },
                        ctx = ctx,
                    )
                    if (outcome.ok) {
                        task0.state = DelegateRegistry.STATE_DONE
                        task0.text = outcome.text
                    } else {
                        task0.state = DelegateRegistry.STATE_FAILED
                        task0.error = outcome.error
                    }
                } catch (e: CancellationException) {
                    task0.state = DelegateRegistry.STATE_FAILED
                    task0.error = "任务已取消"
                } catch (e: Exception) {
                    FileLogger.log("delegate", "异步子模型执行失败（${e.javaClass.simpleName}）")
                    task0.state = DelegateRegistry.STATE_FAILED
                    task0.error = "子模型执行失败，请稍后重试"
                }
            }
            return buildString {
                appendLine("已异步启动委派任务 ${job.id}（子模型「$displayName」正在后台执行）。")
                appendLine("你可以继续其他工作、调用工具或再次派发新任务；")
                appendLine("完成后用 delegate_result 填任务编号收取交付文本（本轮结束前必须收齐）。")
                append("DELEGATE_ASYNC_ID=${job.id}")
            }.trim()
        }

        val outcome = try {
            ChatSubAgentRunner().run(
                model = subConfig,
                settings = ctx.settings,
                displayName = displayName,
                description = sub.description,
                task = boundedTask,
                images = imageDataUrls,
                onEvent = { event -> ctx.emitSubAgent?.invoke(event) },
                ctx = ctx,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FileLogger.log("delegate", "对话子模型执行失败（${e.javaClass.simpleName}）")
            return error("SUBAGENT_FAILED", "子模型执行失败，请稍后重试", retryable = true)
        }
        if (!outcome.ok) {
            return error("SUBAGENT_FAILED", outcome.error ?: "子模型执行失败", retryable = true)
        }
        return buildString {
            append("【子模型「").append(displayName).append("」的交付结果】\n")
            append(outcome.text)
        }
    }

    private fun toDataUrl(bytes: ByteArray, name: String): String {
        val mime = com.joking.jstudio_app.util.MediaFiles.mimeOf(name)
        return "data:$mime;base64," + android.util.Base64.encodeToString(
            bytes,
            android.util.Base64.NO_WRAP,
        )
    }

    private fun error(code: String, message: String, retryable: Boolean): String =
        buildJsonObject {
            put("error", code)
            put("tool", name)
            put("message", message)
            put("retryable", retryable)
        }.toString()

    private companion object {
        const val MAX_TASK_CHARS = 20_000

        const val MAX_IMAGES = 4
    }
}
