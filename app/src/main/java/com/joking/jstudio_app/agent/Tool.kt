package com.joking.jstudio_app.agent

import android.content.Context
import com.joking.jstudio_app.agent.tools.ToolSecurityCatalog
import com.joking.jstudio_app.agent.tools.ToolSecurityMeta
import com.joking.jstudio_app.data.AppSettings
import com.joking.jstudio_app.data.ModelConfig
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

data class ToolCallInfo(
    val id: String,
    val name: String,
    val arguments: String,
)

@Serializable
data class FileChangeInfo(
    val path: String,
    val op: String,
    val addedLines: Int = 0,
    val deletedLines: Int = 0,
    val diff: String = "",
    val truncated: Boolean = false,
)

data class ToolResultInfo(
    val toolCallId: String,
    val toolName: String,
    val result: String,
    val durationMs: Long = 0L,
    val ok: Boolean = true,
    val apkPath: String? = null,
    val mediaImages: List<String> = emptyList(),
    val mediaVideos: List<String> = emptyList(),
    val mediaAudios: List<String> = emptyList(),
    val fileChanges: List<FileChangeInfo> = emptyList(),
    val userOutput: String? = null,
)

sealed class SubAgentEvent {
    data class Started(val name: String, val task: String) : SubAgentEvent()
    data class Thinking(val delta: String) : SubAgentEvent()
    data class Text(val delta: String) : SubAgentEvent()
    object ProcessRound : SubAgentEvent()
    data class ToolUse(
        val tool: String,
        val ok: Boolean,
        val call: ToolCallInfo? = null,
        val result: ToolResultInfo? = null,
    ) : SubAgentEvent()
    data class Finished(val ok: Boolean, val error: String? = null) : SubAgentEvent()
}

data class AskQuestion(
    val question: String,
    val options: List<String> = emptyList(),
    val multi: Boolean = false,
)

sealed class AgentEvent {
    data class Text(val text: String) : AgentEvent()
    data class Thinking(val text: String) : AgentEvent()
    data class ToolCall(val toolCall: ToolCallInfo) : AgentEvent()
    data class ToolResult(val toolResult: ToolResultInfo) : AgentEvent()
    data class Progress(
        val toolName: String,
        val message: String,
        val percent: Int?,
        val toolCallId: String? = null,
    ) : AgentEvent()
    data class EngineNote(val kind: String, val message: String) : AgentEvent()
    data class SubAgent(val toolCallId: String, val event: SubAgentEvent) : AgentEvent()
    data class AgentMessage(
        val from: String,
        val to: String,
        val summary: String,
        val success: Boolean,
    ) : AgentEvent()
    object Done : AgentEvent()
    data class Error(val message: String) : AgentEvent()
}

class ToolContext(
    val appContext: Context,
    val settings: AppSettings,
    val isCancelled: () -> Boolean,
    val emitProgress: (message: String, percent: Int?) -> Unit,
    val askUser: (suspend (questions: List<AskQuestion>) -> String)? = null,
    val model: ModelConfig? = null,
    val sessionId: String? = null,
    val emitSubAgent: ((SubAgentEvent) -> Unit)? = null,
    val toolRegistry: ToolRegistry? = null,
    val scope: kotlinx.coroutines.CoroutineScope? = null,
) {
    fun checkCancelled() {
        if (isCancelled()) throw CancellationException("工具执行已取消")
    }
}

interface Tool {
    val name: String
    val description: String
    val parameters: JsonObject

    val security: ToolSecurityMeta get() = ToolSecurityCatalog.forName(name)

    val timeoutMs: Long get() = DEFAULT_TIMEOUT_MS

    suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String

    companion object {
        const val DEFAULT_TIMEOUT_MS = 9_999_000L
    }
}

interface ImageCapableTool : Tool {

    suspend fun executeWithImages(args: Map<String, Any?>, ctx: ToolContext): Pair<String, List<String>>

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String =
        executeWithImages(args, ctx).first
}

object ToolImageSupport {
    @Volatile var rejected: Boolean = false
}
