package com.joking.jstudio_app.agent

import android.content.Context
import com.joking.jstudio_app.data.AppSettings
import com.joking.jstudio_app.data.ModelConfig
import com.joking.jstudio_app.network.ChatMessage
import com.joking.jstudio_app.network.ChatStreamListener
import com.joking.jstudio_app.network.textContent
import com.joking.jstudio_app.util.FileLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

sealed class TaskRunEvent {
    data class Tool(val name: String) : TaskRunEvent()
    data class Text(val delta: String) : TaskRunEvent()
    data object Ended : TaskRunEvent()
}

class SubAgentRunner(private val context: Context) {

    data class Outcome(val text: String, val ok: Boolean, val error: String? = null)

    suspend fun run(
        model: ModelConfig,
        settings: AppSettings,
        prompt: String,
        scope: CoroutineScope,
        allowedTools: List<Tool>? = null,
        maxSteps: Int = 8,
        timeoutMs: Long = 4 * 60_000L,
        outputCap: Int = 4000,
        sessionId: String? = null,
        onProgress: (TaskRunEvent) -> Unit = {},
    ): Outcome {
        val engine = AgentEngine(context, toolRegistry = DefaultToolRegistry(context))
        val output = StringBuilder()
        var errorNote: String? = null
        return try {
            concurrencyGate.acquire()
            try {
                val done = withTimeoutOrNull(timeoutMs) {
                    try {
                        engine.run(
                            model = model,
                            settings = settings.copy(maxSteps = maxSteps),
                            messages = listOf(
                                ChatMessage(role = "user", content = textContent("现在开始执行；完成后直接输出结论。")),
                            ),
                            onEvent = { e ->
                                when (e) {
                                    is AgentEvent.Text -> synchronized(output) { output.append(e.text) }
                                    is AgentEvent.ToolCall -> onProgress(TaskRunEvent.Tool(e.toolCall.name))
                                    is AgentEvent.Error -> errorNote = e.message
                                    else -> {}
                                }
                            },
                            scope = scope,
                            askUser = null,
                            sessionId = sessionId,
                            systemPromptOverride = prompt,
                        )
                        true
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        errorNote = e.message ?: e.javaClass.simpleName
                        false
                    }
                }
                if (done != true) {
                    Outcome("", ok = false, error = "子代理执行超时（超过 ${(timeoutMs / 1000 / 60).coerceAtLeast(1)} 分钟）")
                } else if (!errorNote.isNullOrEmpty()) {
                    Outcome("", ok = false, error = errorNote)
                } else {
                    val text = synchronized(output) { output.toString() }.trim()
                    if (text.isEmpty()) {
                        Outcome("", ok = false, error = "子代理没有产出结果")
                    } else {
                        Outcome(
                            if (text.length > outputCap) text.take(outputCap) + "\n…（输出过长已截断）" else text,
                            ok = true,
                        )
                    }
                }
            } finally {
                concurrencyGate.release()
            }
        } catch (e: TimeoutCancellationException) {
            Outcome("", ok = false, error = "子代理排队超时")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FileLogger.logError("subagent", "子代理执行失败", e)
            Outcome("", ok = false, error = e.message ?: "未知错误")
        }
    }

    private companion object {
        val concurrencyGate = Semaphore(MAX_CONCURRENCY)
        const val MAX_CONCURRENCY = 4
    }
}