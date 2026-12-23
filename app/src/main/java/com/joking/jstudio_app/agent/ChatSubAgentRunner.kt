package com.joking.jstudio_app.agent

import com.joking.jstudio_app.data.AppSettings
import com.joking.jstudio_app.data.ModelConfig
import com.joking.jstudio_app.network.ChatClient
import com.joking.jstudio_app.network.ChatCompletionRequest
import com.joking.jstudio_app.network.ChatHttpException
import com.joking.jstudio_app.network.ChatMessage
import com.joking.jstudio_app.network.ChatStreamListener
import com.joking.jstudio_app.network.FunctionDefDto
import com.joking.jstudio_app.network.MultimodalAttachment
import com.joking.jstudio_app.network.ThinkingDto
import com.joking.jstudio_app.network.ToolDto
import com.joking.jstudio_app.network.buildMultimodalContent
import com.joking.jstudio_app.network.textContent
import com.joking.jstudio_app.util.FileLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

class ChatSubAgentRunner {

    data class Outcome(val text: String, val ok: Boolean, val error: String? = null)

    suspend fun run(
        model: ModelConfig,
        settings: AppSettings,
        displayName: String,
        description: String,
        task: String,
        images: List<String> = emptyList(),
        onEvent: (SubAgentEvent) -> Unit,
        ctx: ToolContext? = null,
    ): Outcome = coroutineScope {
        onEvent(SubAgentEvent.Started(displayName, task))
        val subTools = ctx?.toolRegistry
            ?.getTools(settings)
            ?.filter {
                it.name != "delegate_task" && it.name != "delegate_result" && it.name != "ask_user"
            }
            .orEmpty()
        val executor = ctx?.toolRegistry?.let { DefaultToolExecutor(ctx.appContext, it) }
        val requestTools = if (executor != null && subTools.isNotEmpty() && model.tools) {
            subTools.map { it.toRequestTool() }
        } else {
            null
        }
        val request = ChatCompletionRequest(
            model = model.requestModel,
            messages = listOf(
                ChatMessage(role = "system", content = textContent(systemPrompt(displayName, description, requestTools != null))),
                ChatMessage(
                    role = "user",
                    content = if (images.isNotEmpty() && model.imageInput) {
                        buildMultimodalContent(
                            task,
                            images.mapIndexed { i, url ->
                                MultimodalAttachment(
                                    kind = "image",
                                    name = "任务附图${i + 1}",
                                    mime = url.substringAfter("data:").substringBefore(";"),
                                    dataUrl = url,
                                    size = 0L,
                                )
                            },
                            allowImageParts = true,
                        )
                    } else {
                        textContent(task)
                    },
                ),
            ),
            temperature = settings.temperature,
            top_p = 1f,
            reasoning_effort = if (settings.thinking) mapStrength(settings.thinkingStrength) else null,
            thinking = if (model.reasoningMode == "thinking") {
                ThinkingDto(if (settings.thinking) "enabled" else "disabled")
            } else {
                null
            },
            max_tokens = model.maxOutput?.takeIf { it > 0 } ?: MAX_OUTPUT_TOKENS,
            tools = requestTools,
            thinkingMode = model.reasoningMode,
            thinkingEnabled = settings.thinking,
        )
        val listener = object : ChatStreamListener {
            override fun onContent(text: String) {
                if (text.isNotEmpty()) onEvent(SubAgentEvent.Text(text))
            }

            override fun onThinking(text: String) {
                if (settings.thinking && text.isNotEmpty()) onEvent(SubAgentEvent.Thinking(text))
            }
        }
        try {
            val history = request.messages.toMutableList()
            var finalText: String? = null
            for (round in 1..MAX_ROUNDS) {
                ctx?.checkCancelled()
                val stepRequest = if (round == 1) {
                    request
                } else {
                    request.copy(messages = history)
                }
                val result = ChatClient(model).stream(stepRequest, listener)
                if (result.toolCalls.isEmpty()) {
                    finalText = result.content.trim()
                    break
                }
                onEvent(SubAgentEvent.ProcessRound)
                history.add(
                    ChatMessage(
                        role = "assistant",
                        content = result.content.takeIf { it.isNotBlank() }?.let { textContent(it) },
                        tool_calls = result.toolCalls,
                    ),
                )
                val outer = this
                val executed = result.toolCalls.map { tc ->
                    async {
                        try {
                            executor!!.execute(
                                tc = tc,
                                settings = settings,
                                scope = outer,
                                onEvent = {},
                                askUser = null,
                                model = model,
                                sessionId = ctx?.sessionId,
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            ToolExecResult(
                                output = "{\"error\":\"EXCEPTION\",\"tool\":\"${tc.function.name}\"," +
                                    "\"message\":\"${(e.message ?: e.javaClass.simpleName).take(120)}\"}",
                                ok = false,
                                durationMs = 0L,
                            )
                        }
                    }
                }.awaitAll()
                result.toolCalls.forEachIndexed { index, tc ->
                    val exec = executed[index]
                    onEvent(
                        SubAgentEvent.ToolUse(
                            tool = tc.function.name,
                            ok = exec.ok,
                            call = ToolCallInfo(tc.id, tc.function.name, tc.function.arguments),
                            result = ToolResultInfo(
                                toolCallId = tc.id,
                                toolName = tc.function.name,
                                result = exec.output,
                                durationMs = exec.durationMs,
                                ok = exec.ok,
                                fileChanges = exec.fileChanges,
                                userOutput = exec.userOutput,
                            ),
                        ),
                    )
                    FileLogger.log(
                        "subagent_chat",
                        "子模型工具 ${tc.function.name}（${if (exec.ok) "成功" else "失败"}，${exec.durationMs}ms）",
                    )
                    history.add(
                        ChatMessage(
                            role = "tool",
                            content = textContent(exec.output),
                            tool_call_id = tc.id,
                            name = tc.function.name,
                        ),
                    )
                }
            }
            if (finalText == null) {
                ctx?.checkCancelled()
                history.add(
                    ChatMessage(
                        role = "user",
                        content = textContent("【系统提醒】工具调用轮次已达上限，请立即基于已有信息给出最终交付结果。"),
                    ),
                )
                val finalResult = ChatClient(model).stream(
                    request.copy(messages = history, tools = null),
                    listener,
                )
                finalText = finalResult.content.trim()
            }
            if (finalText.isNullOrEmpty()) {
                onEvent(SubAgentEvent.Finished(false, EMPTY_RESULT))
                Outcome("", ok = false, error = EMPTY_RESULT)
            } else {
                val capped = if (finalText.length > MAX_RESULT_CHARS) {
                    finalText.take(MAX_RESULT_CHARS) + "\n…（输出过长已截断）"
                } else {
                    finalText
                }
                onEvent(SubAgentEvent.Finished(true))
                Outcome(capped, ok = true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val detail = e.message?.takeIf { it.isNotBlank() }
            val error = detail ?: if (e is ChatHttpException && e.retryable) BUSY else FAILED
            FileLogger.log(
                "subagent_chat",
                "对话子模型执行失败（${e.javaClass.simpleName}）${detail?.let { "：$it" }.orEmpty()}",
            )
            onEvent(SubAgentEvent.Finished(false, error))
            Outcome("", ok = false, error = error)
        }
    }

    private fun systemPrompt(displayName: String, description: String, toolsAvailable: Boolean): String = buildString {
        appendLine("你是主模型委派执行任务的对话子模型「$displayName」。")
        appendLine("你看不到主对话的上下文，用户任务说明就是你拥有的全部已知信息。")
        if (toolsAvailable) {
            appendLine("你可以调用工具完成任务（文件读写、浏览器、本地时间等）；")
            appendLine("不能把任务再委派给其他模型，也不能向用户提问。")
            appendLine("需要外部信息时先用工具获取，拿到结果后再继续；直接给出结果时不要调用工具。")
        }
        appendLine("直接输出可交付的最终结果：不要寒暄、不要复述任务、不要描述你的执行过程。")
        appendLine("如果任务信息不足，基于已有信息给出最合理的完整结果，并在结果中简短标注你的假设。")
        appendLine("使用与任务说明相同的语言输出。")
        if (description.isNotBlank()) appendLine("你的专长/适用场景：$description")
    }

    private fun Tool.toRequestTool(): ToolDto =
        ToolDto(function = FunctionDefDto(name = name, description = description, parameters = parameters))

    private fun mapStrength(strength: String): String? = when (val key = strength.trim().lowercase()) {
        "", "default" -> null
        else -> key
    }

    private companion object {
        const val MAX_ROUNDS = 8

        const val MAX_OUTPUT_TOKENS = 8192

        const val MAX_RESULT_CHARS = 8000

        const val EMPTY_RESULT = "子模型没有产出结果"
        const val BUSY = "子模型暂时繁忙，请稍后重试"
        const val FAILED = "子模型执行失败，请稍后重试"
    }
}
