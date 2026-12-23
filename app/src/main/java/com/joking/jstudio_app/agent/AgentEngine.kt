package com.joking.jstudio_app.agent

import android.content.Context
import com.joking.jstudio_app.data.AppSettings
import com.joking.jstudio_app.data.ModelConfig
import com.joking.jstudio_app.data.smartToolAllowed
import com.joking.jstudio_app.network.ChatClient
import com.joking.jstudio_app.network.ChatCompletionRequest
import com.joking.jstudio_app.network.ChatHttpException
import com.joking.jstudio_app.network.ChatMessage
import com.joking.jstudio_app.network.ChatResult
import com.joking.jstudio_app.network.ChatStreamListener
import com.joking.jstudio_app.network.ToolCallDto
import com.joking.jstudio_app.network.ToolDto
import com.joking.jstudio_app.network.ThinkingDto
import com.joking.jstudio_app.network.buildToolResultContent
import com.joking.jstudio_app.network.textContent
import com.joking.jstudio_app.util.FileLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.isActive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

data class AgentTokenUsage(
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val estimated: Boolean = false,
    val systemPromptTokens: Int = 0,
    val contextTokens: Int = 0,
    val cachedReadTokens: Int = 0,
    val cachedWriteTokens: Int = 0,
) {
    val totalTokens: Int get() = promptTokens + completionTokens

    companion object {
        val EMPTY = AgentTokenUsage()
    }
}

class AgentEngine(
    private val appContext: Context,
    private val llmClient: LlmClient? = null,
    private val toolRegistry: ToolRegistry = DefaultToolRegistry(appContext),
    private val historyManager: HistoryManager = DefaultHistoryManager(),
    private val stepBudgetManager: StepBudgetManager = DefaultStepBudgetManager(),
    private val toolExecutor: ToolExecutor? = null,
) {

    private val json = Json { ignoreUnknownKeys = true }

    companion object {
        const val DEFAULT_MAX_TOKENS = 128 * 1024

        private const val TOOL_CALL_OVERHEAD_TOKENS = 10
    }

    private fun createLlmClient(model: ModelConfig): LlmClient {
        return object : LlmClient {
            override suspend fun stream(
                request: ChatCompletionRequest,
                listener: ChatStreamListener,
            ): ChatResult {
                val client = ChatClient(model)
                return client.stream(request, listener)
            }
        }
    }

    suspend fun run(
        model: ModelConfig,
        settings: AppSettings,
        messages: List<ChatMessage>,
        onEvent: (AgentEvent) -> Unit,
        scope: CoroutineScope,
        memoryBlock: String? = null,
        screenSkillBlock: String? = null,
        builderBlock: String? = null,
        smartBlock: String? = null,
        skillBlock: String? = null,
        askUser: (suspend (questions: List<AskQuestion>) -> String)? = null,
        sessionId: String? = null,
        systemPromptOverride: String? = null,
        onUsage: ((AgentTokenUsage) -> Unit)? = null,
    ) {
        val systemPromptText: String
        val history: MutableList<ChatMessage>
        if (systemPromptOverride != null) {
            systemPromptText = systemPromptOverride
            history = ArrayList<ChatMessage>(messages.size + 1).apply {
                add(ChatMessage(role = "system", content = textContent(systemPromptOverride)))
                addAll(messages)
            }
        } else {
            val basePrompt = Persona.forRun(
                model = model,
                settings = settings,
                builderReady = !builderBlock.isNullOrBlank(),
                skillsAvailable = !skillBlock.isNullOrBlank(),
            )
            val modelExtra = model.systemPrompt.trim()
            val modelPrompt = if (modelExtra.isEmpty()) {
                basePrompt
            } else {
                "$basePrompt\n\n【模型额外设定】\n$modelExtra"
            }
            systemPromptText = modelPrompt
            history = historyManager.buildHistory(
                messages,
                modelPrompt,
                settings.customPrompt,
                memoryBlock,
                screenSkillBlock,
                builderBlock,
                smartBlock,
                skillBlock,
            )
        }
        val systemPromptPerCall = estimateMessagesTokens(history.filter { it.role == "system" })
            .takeIf { it > 0 }
            ?: estimateTextTokens(
                systemPromptText,
                memoryBlock,
                screenSkillBlock,
                builderBlock,
                smartBlock,
                skillBlock,
                settings.customPrompt,
            )
        var systemPromptTokens = 0

        var stepBudget = settings.maxSteps.coerceAtLeast(1)
        val requestTools = buildRequestTools(settings)
            .filter { model.smartToolAllowed(it.name) != false }
        val maxTokens = model.maxOutput?.takeIf { it > 0 } ?: DEFAULT_MAX_TOKENS

        val client: LlmClient = llmClient ?: createLlmClient(model)
        val executor: ToolExecutor = toolExecutor ?: DefaultToolExecutor(appContext, toolRegistry)

        var step = 0
        var promptTokens = 0
        var completionTokens = 0
        var cachedReadTokens = 0
        var cachedWriteTokens = 0
        var usageEstimated = false
        var contextTokens = 0
        var llmCalls = 0
        val guard = LoopGuard()
        var budgetWarned = false
        var softRenewed = false

        fun emitUsage() {
            onUsage?.invoke(
                AgentTokenUsage(
                    promptTokens = promptTokens,
                    completionTokens = completionTokens,
                    estimated = usageEstimated,
                    systemPromptTokens = systemPromptTokens,
                    cachedReadTokens = cachedReadTokens,
                    cachedWriteTokens = cachedWriteTokens,
                    contextTokens = contextTokens,
                ),
            )
        }

        try {
            while (step < stepBudget) {
                step++
                scope.ensureActiveChecked()
                onEvent(
                    AgentEvent.EngineNote(
                        "step",
                        if (stepBudget == Int.MAX_VALUE) "第 $step 步" else "第 $step/$stepBudget 步",
                    ),
                )

                if (!budgetWarned && stepBudgetManager.shouldWarn(step, stepBudget)) {
                    budgetWarned = true
                    history.add(
                        reminderMessage(
                            "【步数预算提醒】剩余步数不多，请尽快收敛：能基于现有信息回答就直接给出最终回答，" +
                                "只发起真正必要的工具调用。",
                        ),
                    )
                    onEvent(AgentEvent.EngineNote("budget", "剩余步数不足，已注入收敛提醒"))
                }

                val announcedIds = mutableSetOf<String>()
                val listener = object : ChatStreamListener {
                    override fun onContent(text: String) = onEvent(AgentEvent.Text(text))
                    override fun onThinking(text: String) {
                        if (settings.thinking) onEvent(AgentEvent.Thinking(text))
                    }

                    override fun onToolCallPart(index: Int, id: String?, name: String?, argumentsFragment: String?) {
                        if (id != null && name != null && announcedIds.add(id)) {
                            onEvent(AgentEvent.ToolCall(ToolCallInfo(id, name, "")))
                        }
                    }
                }
                val request = ChatCompletionRequest(
                    model = model.requestModel,
                    messages = history,
                    temperature = settings.temperature,
                    top_p = 1f,
                    reasoning_effort = if (settings.thinking) mapStrength(settings.thinkingStrength) else null,
                    thinking = thinkingParam(model, settings.thinking),
                    max_tokens = maxTokens,
                    tools = if (model.tools) requestTools.map { it.toRequestTool() } else null,
                    thinkingMode = model.reasoningMode,
                    thinkingEnabled = settings.thinking,
                )
                val result = try {
                    client.stream(request, listener)
                } catch (e: ChatHttpException) {
                    if (e.status == 400 && stripToolImagesFromHistory(history)) {
                        ToolImageSupport.rejected = true
                        FileLogger.log("agent_engine", "网关拒绝 tool 消息带图（400），已剥离图片段降级重试")
                        client.stream(request, listener)
                    } else {
                        throw e
                    }
                }
                llmCalls++
                val stepUsage = usageOf(request.messages, result)
                promptTokens += stepUsage.promptTokens
                completionTokens += stepUsage.completionTokens
                cachedReadTokens += stepUsage.cachedReadTokens
                cachedWriteTokens += stepUsage.cachedWriteTokens
                systemPromptTokens += systemPromptPerCall
                usageEstimated = usageEstimated || stepUsage.estimated
                contextTokens = if (stepUsage.estimated) 0 else stepUsage.promptTokens + stepUsage.completionTokens
                emitUsage()

                if (result.content.isNotBlank() || result.toolCalls.isNotEmpty()) {
                    history.add(
                        ChatMessage(
                            role = "assistant",
                            content = result.content.takeIf { it.isNotBlank() }?.let { textContent(it) },
                            tool_calls = result.toolCalls.takeIf { it.isNotEmpty() },
                        ),
                    )
                }

                if (result.toolCalls.isEmpty()) break

                val fps = result.toolCalls.map {
                    LoopGuard.fingerprint(it.function.name, it.function.arguments)
                }
                val guardOutcome = guard.check(fps)
                if (guardOutcome == LoopGuard.Outcome.DISABLE) {
                    val names = result.toolCalls.joinToString("、") { it.function.name }
                    for (tc in result.toolCalls) {
                        history.add(
                            ChatMessage(
                                role = "tool",
                                content = textContent("（循环护栏：检测到重复的相同调用，本次未执行；工具调用已停用）"),
                                tool_call_id = tc.id,
                                name = tc.function.name,
                            ),
                        )
                    }
                    history.add(
                        reminderMessage(
                            "【循环护栏】你已连续多次以相同参数调用 $names，提醒两次后仍未改变策略。" +
                                "工具调用已停用：请立即只基于现有信息给出最终回答。",
                        ),
                    )
                    result.toolCalls.forEach { tc ->
                        onEvent(
                            AgentEvent.ToolResult(
                                ToolResultInfo(
                                    tc.id, tc.function.name, "（循环护栏：重复调用，本次未执行）", 0L, false,
                                    userOutput = "重复调用已拦截，未执行",
                                ),
                            ),
                        )
                    }
                    onEvent(AgentEvent.EngineNote("guard", "重复调用护栏触发停用（$names），转入最终作答"))
                    val finalRequest = ChatCompletionRequest(
                        model = model.requestModel,
                        messages = history,
                        temperature = settings.temperature,
                        top_p = 1f,
                        reasoning_effort =
                        if (settings.thinking) mapStrength(settings.thinkingStrength) else null,
                        thinking = thinkingParam(model, settings.thinking),
                        max_tokens = maxTokens,
                        tools = null,
                        thinkingMode = model.reasoningMode,
                        thinkingEnabled = settings.thinking,
                    )
                    val finalResult = (llmClient ?: createLlmClient(model)).stream(
                        request = finalRequest,
                        listener = object : ChatStreamListener {
                            override fun onContent(text: String) = onEvent(AgentEvent.Text(text))
                            override fun onThinking(text: String) {
                                if (settings.thinking) onEvent(AgentEvent.Thinking(text))
                            }
                        },
                    )
                    val finalUsage = usageOf(finalRequest.messages, finalResult)
                    llmCalls++
                    promptTokens += finalUsage.promptTokens
                    completionTokens += finalUsage.completionTokens
                    cachedReadTokens += finalUsage.cachedReadTokens
                    cachedWriteTokens += finalUsage.cachedWriteTokens
                    systemPromptTokens += systemPromptPerCall
                    usageEstimated = usageEstimated || finalUsage.estimated
                    contextTokens = if (finalUsage.estimated) 0 else finalUsage.promptTokens + finalUsage.completionTokens
                    emitUsage()
                    if (finalResult.content.isNotBlank()) {
                        history.add(ChatMessage(role = "assistant", content = textContent(finalResult.content)))
                    }
                    break
                }

                result.toolCalls.forEach { tc ->
                    onEvent(AgentEvent.ToolCall(ToolCallInfo(tc.id, tc.function.name, tc.function.arguments)))
                }

                val executed = executor.executeAll(
                    calls = result.toolCalls,
                    settings = settings,
                    scope = scope,
                    onEvent = onEvent,
                    askUser = askUser,
                    model = model,
                    sessionId = sessionId,
                )

                result.toolCalls.forEachIndexed { index, tc ->
                    val exec = executed[index]
                    history.add(
                        ChatMessage(
                            role = "tool",
                            content = buildToolResultContent(
                                exec.output,
                                if (model.imageInput) exec.images else emptyList(),
                            ),
                            tool_call_id = tc.id,
                            name = tc.function.name,
                        ),
                    )
                }

                emitUsage()

                if (executed.any { it.images.isNotEmpty() }) {
                    pruneOldToolImages(history)
                }

                if (guardOutcome == LoopGuard.Outcome.REMIND) {
                    val names = result.toolCalls.joinToString("、") { it.function.name }
                    history.add(
                        reminderMessage("你已连续多次以相同参数调用 $names，请换一种策略或直接回答。"),
                    )
                    onEvent(AgentEvent.EngineNote("guard", "重复调用提醒（$names）"))
                }

                historyManager.trimToolHistory(history, model.effectiveContextLength)

                if (!softRenewed && stepBudgetManager.shouldRenew(step, stepBudget, executed.any { it.ok })) {
                    softRenewed = true
                    stepBudget = stepBudgetManager.renewBudget(stepBudget)
                    history.add(
                        reminderMessage(
                            "【步数预算】原定步数已用尽，已为你延长 3 步。" +
                                "请整合已获得的信息尽快给出最终回答，避免非必要的工具调用。",
                        ),
                    )
                    onEvent(AgentEvent.EngineNote("renew", "步数软续期 +3 步"))
                }
            }
            onEvent(AgentEvent.Done)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val detail = e.message?.takeIf { it.isNotBlank() }
            onEvent(AgentEvent.Error(detail ?: "服务器繁忙,请稍后重试"))
        } finally {
            FileLogger.log(
                "usage",
                "引擎用量汇总 prompt=$promptTokens system=$systemPromptTokens " +
                    "completion=$completionTokens 缓存读=$cachedReadTokens 缓存写=$cachedWriteTokens " +
                    "systemPerCall=$systemPromptPerCall calls=$llmCalls estimated=$usageEstimated",
            )
            emitUsage()
        }
    }

    suspend fun delegateToScreenAgent(
        goal: String,
        model: ModelConfig,
        settings: AppSettings,
        scope: CoroutineScope,
        onEvent: (AgentEvent) -> Unit,
    ): ScreenAgentResult {
        FileLogger.log("agent_engine", "委托屏幕任务给 ScreenAgent：$goal")
        val screenAgent = ScreenAgent(appContext)
        val result = screenAgent.execute(goal, model, settings, scope)
        when (result) {
            is ScreenAgentResult.Success -> {
                onEvent(AgentEvent.AgentMessage(
                    from = "screen_agent",
                    to = "main",
                    summary = result.summary,
                    success = true,
                ))
            }
            is ScreenAgentResult.Failure -> {
                onEvent(AgentEvent.AgentMessage(
                    from = "screen_agent",
                    to = "main",
                    summary = result.reason,
                    success = false,
                ))
            }
        }
        return result
    }


    private fun buildRequestTools(settings: AppSettings): List<Tool> {
        return toolRegistry.getTools(settings)
    }

    private fun usageOf(messages: List<ChatMessage>, result: ChatResult): StepUsage {
        val usage = result.usage
        if (usage?.promptTokens != null && usage.completionTokens != null) {
            return StepUsage(
                promptTokens = usage.promptTokens,
                completionTokens = usage.completionTokens,
                cachedReadTokens = usage.cachedReadTokens?.coerceAtLeast(0) ?: 0,
                cachedWriteTokens = usage.cachedWriteTokens?.coerceAtLeast(0) ?: 0,
                estimated = false,
            )
        }
        val prompt = estimateMessagesTokens(messages)
        val completion = estimateTokens(result.content) +
            estimateTokens(result.thinking) +
            result.toolCalls.sumOf { estimateTokens(it.function.arguments) }
        FileLogger.log(
            "usage",
            "上游未返回 usage，按字符数估算：prompt≈$prompt completion≈$completion",
        )
        return StepUsage(
            promptTokens = prompt,
            completionTokens = completion,
            cachedReadTokens = 0,
            cachedWriteTokens = 0,
            estimated = true,
        )
    }

    private data class StepUsage(
        val promptTokens: Int,
        val completionTokens: Int,
        val cachedReadTokens: Int,
        val cachedWriteTokens: Int,
        val estimated: Boolean,
    )

    private fun estimateTokens(text: String): Int {
        if (text.isEmpty()) return 0
        var wide = 0
        var narrow = 0
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            if (isWideCodePoint(cp)) wide++ else narrow++
            i += Character.charCount(cp)
        }
        return wide + (narrow + 3) / 4
    }

    private fun isWideCodePoint(cp: Int): Boolean =
        (cp in 0x3000..0x303F) ||
            (cp in 0x3040..0x30FF) ||
            (cp in 0x3400..0x4DBF) ||
            (cp in 0x4E00..0x9FFF) ||
            (cp in 0xAC00..0xD7AF) ||
            (cp in 0xF900..0xFAFF) ||
            (cp in 0xFF00..0xFFEF)

    private fun estimateTextTokens(vararg blocks: String?): Int =
        blocks.sumOf { estimateTokens(it?.trim().orEmpty()) }

    private fun estimateMessagesTokens(messages: List<ChatMessage>): Int {
        var total = 0
        for (message in messages) {
            total += when (val content = message.content) {
                null -> 0
                is JsonPrimitive -> estimateTokens(content.content)
                is JsonArray -> estimateTokens(
                    content.mapNotNull { part ->
                        ((part as? JsonObject)?.get("text") as? JsonPrimitive)?.content
                    }.joinToString("\n"),
                )
                else -> 0
            }
            message.tool_calls?.forEach { call ->
                total += estimateTokens(call.function.arguments) + TOOL_CALL_OVERHEAD_TOKENS
            }
        }
        return total
    }

    private fun hasToolImage(arr: JsonArray): Boolean =
        arr.any { part -> (part as? JsonObject)?.get("image_url") != null }

    private fun toolArrayText(arr: JsonArray): String = arr.mapNotNull { part ->
        val obj = part as? JsonObject ?: return@mapNotNull null
        if (obj["image_url"] != null) null else (obj["text"] as? JsonPrimitive)?.content
    }.joinToString("\n")

    private fun stripToolImagesFromHistory(history: MutableList<ChatMessage>): Boolean {
        var changed = false
        for (i in history.indices) {
            val msg = history[i]
            if (msg.role != "tool") continue
            val arr = msg.content as? JsonArray ?: continue
            if (!hasToolImage(arr)) continue
            history[i] = msg.copy(
                content = textContent(toolArrayText(arr) + "\n（截图图片被当前网关拒绝，已改为纯文本模式）"),
            )
            changed = true
        }
        return changed
    }

    private fun pruneOldToolImages(history: MutableList<ChatMessage>) {
        var lastImageIndex = -1
        for (i in history.indices) {
            val msg = history[i]
            if (msg.role != "tool") continue
            val arr = msg.content as? JsonArray ?: continue
            if (hasToolImage(arr)) lastImageIndex = i
        }
        for (i in history.indices) {
            if (i == lastImageIndex) continue
            val msg = history[i]
            if (msg.role != "tool") continue
            val arr = msg.content as? JsonArray ?: continue
            if (!hasToolImage(arr)) continue
            history[i] = msg.copy(
                content = textContent(toolArrayText(arr) + "\n（较早的截图图片已省略，仅保留最近一张；需要时重新 screenshot）"),
            )
        }
    }

    private fun reminderMessage(text: String) =
        ChatMessage(role = "user", content = textContent("【系统提醒】$text"))

    private fun Tool.toRequestTool(): ToolDto =
        ToolDto(function = com.joking.jstudio_app.network.FunctionDefDto(
            name = name,
            description = description,
            parameters = parameters,
        ))

    private fun mapStrength(strength: String): String? = when (val key = strength.trim().lowercase()) {
        "", "default" -> null
        else -> key
    }

    private fun thinkingParam(model: ModelConfig, enabled: Boolean): ThinkingDto? =
        if (model.reasoningMode == "thinking") ThinkingDto(if (enabled) "enabled" else "disabled") else null

    private fun CoroutineScope.ensureActiveChecked() {
        if (!isActive) throw CancellationException("运行已取消")
    }
}
