package com.joking.jstudio_app.agent.tools

import com.joking.jstudio_app.agent.DelegateRegistry
import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

class DelegateResultTool : Tool {

    override val name: String = "delegate_result"

    override val timeoutMs: Long get() = Long.MAX_VALUE

    override val description: String =
        "收取异步委派任务（delegate_task 且 async=true）的交付结果。" +
            "参数 task（可选，任务编号如 D1；省略则等待并收齐全部异步任务）；" +
            "cancel（可选，true 取消仍在运行的任务而不是等待结果）。" +
            "任务未完成时本工具会等待其完成；本轮回复结束前必须把所有已发起的异步任务收齐。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("task") {
                put("type", "string")
                put("description", "可选：要收取的异步任务编号（delegate_task 返回的 D1、D2…）；省略则收齐全部")
            }
            putJsonObject("cancel") {
                put("type", "boolean")
                put("description", "可选：true 取消仍在运行的任务（不等待结果）")
            }
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val registrySession = ctx.sessionId ?: "default"
        val all = DelegateRegistry.all(registrySession)
        if (all.isEmpty()) {
            return error(
                "NO_DELEGATION",
                "当前会话没有异步委派任务（delegate_task async=true 返回的编号在这里收取）",
            )
        }
        val requested = (args["task"] as? String)?.trim().orEmpty()
        val cancel = (args["cancel"] as? Boolean) == true
        val targets = if (requested.isEmpty()) {
            all
        } else {
            all.filter { it.id.equals(requested.removePrefix("#"), ignoreCase = true) }
                .ifEmpty {
                    return error(
                        "TASK_NOT_FOUND",
                        "找不到任务「$requested」。当前任务：" + all.joinToString("、") { "${it.id}（${statusLabel(it)}）" },
                    )
                }
        }

        if (cancel) {
            targets.filter { !it.finished }.forEach { it.coroutine?.cancel() }
            return buildString {
                appendLine("已提交取消 ${targets.count { !it.finished }} 个运行中的任务。")
                targets.forEach { appendLine("- ${it.id}「${it.displayName}」：${statusLabel(it)}") }
            }.trim()
        }

        val deadline = System.currentTimeMillis() + WAIT_TIMEOUT_MS
        while (true) {
            ctx.checkCancelled()
            if (targets.none { !it.finished }) break
            if (System.currentTimeMillis() > deadline) break
            delay(500)
        }

        val timedOut = targets.filter { !it.finished }
        if (timedOut.isNotEmpty() && targets.all { !it.finished }) {
            return error(
                "STILL_RUNNING",
                "任务仍未完成（已等待 ${WAIT_TIMEOUT_MS / 60000} 分钟）：" +
                    timedOut.joinToString("、") { it.id } + "。可稍后再次收取，或继续其他工作",
            )
        }
        return buildString {
            targets.forEach { job ->
                appendLine("【${job.id} 子模型「${job.displayName}」】")
                when (job.state) {
                    DelegateRegistry.STATE_DONE -> appendLine(job.text.orEmpty())
                    DelegateRegistry.STATE_FAILED -> appendLine("（执行失败：${job.error ?: "未知原因"}）")
                    else -> appendLine("（仍在运行中，可稍后再次用 delegate_result 收取 ${job.id}）")
                }
                appendLine()
            }
        }.trim()
    }

    private fun statusLabel(job: DelegateRegistry.Task): String = when (job.state) {
        DelegateRegistry.STATE_DONE -> "已完成"
        DelegateRegistry.STATE_FAILED -> "失败"
        else -> "运行中"
    }

    private fun error(code: String, message: String): String =
        buildJsonObject {
            put("error", code)
            put("tool", name)
            put("message", message)
            put("retryable", true)
        }.toString()

    private companion object {
        const val WAIT_TIMEOUT_MS = 10 * 60 * 1000L
    }
}
