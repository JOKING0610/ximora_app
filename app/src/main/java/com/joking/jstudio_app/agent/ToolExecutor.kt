package com.joking.jstudio_app.agent

import android.content.Context
import com.joking.jstudio_app.agent.tools.AgentWorkspace
import com.joking.jstudio_app.agent.tools.FileChangeTracker
import com.joking.jstudio_app.agent.tools.Redaction
import com.joking.jstudio_app.agent.tools.ToolAuditEvent
import com.joking.jstudio_app.agent.tools.ToolAuditStore
import com.joking.jstudio_app.agent.tools.ToolSecurityPolicy
import com.joking.jstudio_app.agent.tools.ToolSecurityCatalog
import com.joking.jstudio_app.agent.tools.ToolUserView
import com.joking.jstudio_app.data.AppSettings
import com.joking.jstudio_app.data.ModelConfig
import com.joking.jstudio_app.data.SessionEntity
import com.joking.jstudio_app.data.smartToolAllowed
import com.joking.jstudio_app.network.ToolCallDto
import com.joking.jstudio_app.util.FileLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

interface ToolExecutor {
    suspend fun execute(
        tc: ToolCallDto,
        settings: AppSettings,
        scope: CoroutineScope,
        onEvent: (AgentEvent) -> Unit,
        askUser: (suspend (questions: List<AskQuestion>) -> String)? = null,
        model: ModelConfig? = null,
        sessionId: String? = null,
    ): ToolExecResult

    suspend fun executeAll(
        calls: List<ToolCallDto>,
        settings: AppSettings,
        scope: CoroutineScope,
        onEvent: (AgentEvent) -> Unit,
        askUser: (suspend (questions: List<AskQuestion>) -> String)? = null,
        model: ModelConfig? = null,
        sessionId: String? = null,
    ): List<ToolExecResult>
}

data class ToolExecResult(
    val output: String,
    val ok: Boolean,
    val durationMs: Long,
    val images: List<String> = emptyList(),
    val fileChanges: List<FileChangeInfo> = emptyList(),
    val userOutput: String? = null,
)

class DefaultToolExecutor(
    private val appContext: Context,
    private val toolRegistry: ToolRegistry,
) : ToolExecutor {

    companion object {
        private const val MAX_CONCURRENCY = 4

        private val PRIVATE_MEDIA_TOOLS = setOf(
            "generate_image", "edit_image", "generate_video", "generate_speech",
        )

        private val SILENT_MEDIA_TOOLS = setOf(
            "generate_image", "edit_image", "generate_video", "generate_speech",
        )
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val semaphore = Semaphore(MAX_CONCURRENCY)

    override suspend fun execute(
        tc: ToolCallDto,
        settings: AppSettings,
        scope: CoroutineScope,
        onEvent: (AgentEvent) -> Unit,
        askUser: (suspend (questions: List<AskQuestion>) -> String)?,
        model: ModelConfig?,
        sessionId: String?,
    ): ToolExecResult {
        val tool = toolRegistry.findTool(tc.function.name)
            ?: return ToolExecResult(
                structuredError(tc.function.name, "UNKNOWN_TOOL", "未知工具：${tc.function.name}", false),
                false,
                0L,
                userOutput = "未知工具：${tc.function.name}",
            )

        val args = parseArgs(tc.function.arguments)
        if (settings.chatMode == SessionEntity.MODE_CHAT &&
            !ToolSecurityCatalog.chatModeAllows(tc.function.name, args)
        ) {
            val msg = "当前为对话（Chat）模式，该工具或动作不可用。请直接回答或改用可用工具"
            return ToolExecResult(
                structuredError(tc.function.name, "MODE_NOT_ALLOWED", msg, false),
                false,
                0L,
                userOutput = "对话模式下该工具不可用",
            )
        }

        if (model?.smartToolAllowed(tool.name) == false) {
            val isDelegate = tool.name == "delegate_task" || tool.name == "delegate_result"
            val message = if (isDelegate) {
                "当前智能模型未配置可委派的对话子模型，请直接完成或改用其他方式"
            } else {
                "当前智能模型未启用该媒体能力，请直接回答或改用已启用的能力"
            }
            return ToolExecResult(
                structuredError(
                    tool.name,
                    if (isDelegate) "DELEGATE_NOT_ENABLED" else "MEDIA_CAPABILITY_DISABLED",
                    message,
                    false,
                ),
                false,
                0L,
                userOutput = message,
            )
        }

        val ctx = ToolContext(
            appContext = appContext,
            settings = settings,
            isCancelled = { !scope.isActive },
            emitProgress = { message, percent ->
                onEvent(AgentEvent.Progress(tool.name, message, percent, tc.id))
            },
            askUser = askUser,
            model = model,
            sessionId = sessionId,
            emitSubAgent = { subEvent -> onEvent(AgentEvent.SubAgent(tc.id, subEvent)) },
            toolRegistry = toolRegistry,
            scope = scope,
        )

        val startedAt = android.os.SystemClock.elapsedRealtime()
        val securityMeta = tool.security
        val securityDecision = ToolSecurityPolicy.check(tool, ctx, args)
        if (!securityDecision.allowed) {
            val reason = securityDecision.reason ?: "安全策略拒绝了这次调用"
            ToolAuditStore.record(
                ToolAuditEvent(
                    at = System.currentTimeMillis(),
                    tool = tool.name,
                    sideEffect = securityMeta.sideEffect,
                    decision = "DENY",
                ),
            )
            return ToolExecResult(
                structuredError(tool.name, "SECURITY_DENIED", reason, false),
                false,
                0L,
                userOutput = reason,
            )
        }
        val privateMedia = tool.name in PRIVATE_MEDIA_TOOLS
        val silentMedia = tool.name in SILENT_MEDIA_TOOLS
        val useWorkspaceWalk = sessionId != null &&
            (FileChangeTracker.handlesWorkspace(tool.name) ||
                FileChangeTracker.needsWorkspaceWalk(tool.name, args))
        val fileCapture = if (sessionId != null && !useWorkspaceWalk && FileChangeTracker.handles(tool.name)) {
            runCatching {
                withContext(Dispatchers.IO) {
                    AgentWorkspace.dirFor(appContext, sessionId)?.let { ws ->
                        FileChangeTracker.capture(tool.name, args, ws)
                    }
                }
            }.getOrNull()
        } else if (useWorkspaceWalk) {
            runCatching {
                withContext(Dispatchers.IO) {
                    AgentWorkspace.dirFor(appContext, sessionId)?.let { ws ->
                        FileChangeTracker.captureWorkspace(ws)
                    }
                }
            }.getOrNull()
        } else {
            null
        }
        if (!silentMedia) {
            FileLogger.log(
                "tool",
                if (privateMedia) "调用 ${tool.name}（参数已隐藏）"
                else "调用 ${tool.name}：参数=${Redaction.maskArguments(tc.function.arguments)}",
            )
        }
        return try {
            val executed: Pair<String, List<String>>? = withTimeoutOrNull(tool.timeoutMs) {
                withContext(Dispatchers.IO) {
                    if (tool is ImageCapableTool) tool.executeWithImages(args, ctx)
                    else tool.execute(args, ctx) to emptyList()
                }
            }
            val output = executed?.first
            val images = executed?.second ?: emptyList()
            val duration = android.os.SystemClock.elapsedRealtime() - startedAt
            val fileChanges = if (output != null && fileCapture != null) {
                runCatching {
                    withContext(Dispatchers.IO) {
                        when (fileCapture) {
                            is FileChangeTracker.Capture -> listOfNotNull(fileCapture.compute())
                            is FileChangeTracker.WorkspaceCapture -> fileCapture.compute()
                            else -> emptyList()
                        }
                    }
                }.getOrNull().orEmpty()
            } else {
                emptyList()
            }

            if (output == null) {
                val secs = (tool.timeoutMs / 1000).coerceAtLeast(1)
                FileLogger.logError("tool", "${tool.name} 执行超时（${secs}s）", null)
                val timeoutMsg = structuredError(
                    tool.name, "TIMEOUT",
                    "工具执行超时（超过 $secs 秒未完成）。可重试、缩小任务范围，或换用其他方式",
                    true,
                )
                ToolAuditStore.record(
                    ToolAuditEvent(
                        at = System.currentTimeMillis(),
                        tool = tool.name,
                        sideEffect = securityMeta.sideEffect,
                        decision = "TIMEOUT",
                        durationMs = duration,
                    ),
                )
                ToolExecResult(
                    timeoutMsg,
                    false, duration,
                    userOutput = ToolUserView.summarize(tool.name, args, timeoutMsg, false),
                )
            } else {
                if (!silentMedia) {
                    FileLogger.log(
                        "tool",
                        if (privateMedia) "${tool.name} 完成（${duration}ms）"
                        else "${tool.name} 完成（${duration}ms）：输出=${Redaction.mask(output.take(500))}",
                    )
                }
                ToolAuditStore.record(
                    ToolAuditEvent(
                        at = System.currentTimeMillis(),
                        tool = tool.name,
                        sideEffect = securityMeta.sideEffect,
                        decision = "ALLOW",
                        durationMs = duration,
                        resultChars = output.length,
                    ),
                )
                ToolExecResult(
                    output, true, duration, images, fileChanges,
                    userOutput = ToolUserView.summarize(tool.name, args, output, true),
                )
            }
        } catch (e: CancellationException) {
            FileLogger.log("tool", "${tool.name} 被取消（${android.os.SystemClock.elapsedRealtime() - startedAt}ms）")
            throw e
        } catch (e: Exception) {
            val duration = android.os.SystemClock.elapsedRealtime() - startedAt
            FileLogger.logError(
                "tool",
                if (privateMedia) "${tool.name} 异常（${duration}ms）"
                else "${tool.name} 异常（${duration}ms）：${Redaction.mask(e.message.orEmpty())}",
                e,
            )
            val errorMsg = structuredError(
                tool.name, "EXCEPTION",
                e.message ?: e.javaClass.simpleName,
                e is java.io.IOException,
            )
            ToolAuditStore.record(
                ToolAuditEvent(
                    at = System.currentTimeMillis(),
                    tool = tool.name,
                    sideEffect = securityMeta.sideEffect,
                    decision = "ERROR",
                    durationMs = duration,
                ),
            )
            ToolExecResult(
                errorMsg,
                false, duration,
                userOutput = ToolUserView.summarize(tool.name, args, errorMsg, false),
            )
        }
    }

    override suspend fun executeAll(
        calls: List<ToolCallDto>,
        settings: AppSettings,
        scope: CoroutineScope,
        onEvent: (AgentEvent) -> Unit,
        askUser: (suspend (questions: List<AskQuestion>) -> String)?,
        model: ModelConfig?,
        sessionId: String?,
    ): List<ToolExecResult> = coroutineScope {
        calls.map { tc ->
            async {
                semaphore.withPermit {
                    val result = execute(tc, settings, scope, onEvent, askUser, model, sessionId)
                    onEvent(
                        AgentEvent.ToolResult(
                            ToolResultInfo(
                                tc.id, tc.function.name, result.output, result.durationMs, result.ok,
                                apkPath = parseApkPath(tc.function.name, result),
                                mediaImages = parseMediaPaths(result.output, "MEDIA_IMAGES="),
                                mediaVideos = parseMediaPaths(result.output, "MEDIA_VIDEOS="),
                                mediaAudios = parseMediaPaths(result.output, "MEDIA_AUDIOS="),
                                fileChanges = result.fileChanges,
                                userOutput = result.userOutput,
                            ),
                        ),
                    )
                    result
                }
            }
        }.awaitAll()
    }

    private fun parseApkPath(toolName: String, result: ToolExecResult): String? {
        if (toolName != "build_app" || !result.ok) return null
        val line = result.output.lineSequence()
            .map { it.trim() }
            .lastOrNull { it.startsWith("APK_PATH=") }
            ?: return null
        return line.substringAfter("APK_PATH=").trim().takeIf { it.isNotBlank() }
    }

    private fun parseMediaPaths(output: String, prefix: String): List<String> =
        output.lineSequence()
            .map { it.trim() }
            .filter { it.startsWith(prefix) }
            .map { it.removePrefix(prefix).trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .toList()

    private fun structuredError(toolName: String, code: String, message: String, retryable: Boolean): String =
        JsonObject(
            mapOf(
                "error" to JsonPrimitive(code),
                "tool" to JsonPrimitive(toolName),
                "message" to JsonPrimitive(message),
                "retryable" to JsonPrimitive(retryable),
            ),
        ).toString()

    private fun parseArgs(arguments: String): Map<String, Any?> {
        if (arguments.isBlank()) return emptyMap()
        return try {
            json.parseToJsonElement(arguments).jsonObject.entries.associate { (k, v) ->
                k to jsonElementToAny(v)
            }
        } catch (e: Exception) {
            emptyMap()
        }
    }

    private fun jsonElementToAny(el: JsonElement): Any? = when (el) {
        is JsonNull -> null
        is JsonPrimitive -> when {
            el.isString -> el.content
            el.content == "true" -> true
            el.content == "false" -> false
            el.content.toLongOrNull() != null -> el.content.toLong()
            el.content.toDoubleOrNull() != null -> el.content.toDouble()
            else -> el.content
        }
        is kotlinx.serialization.json.JsonArray -> el.map { jsonElementToAny(it) }
        is JsonObject -> el.entries.associate { (k, v) -> k to jsonElementToAny(v) }
    }
}
