package com.joking.jstudio_app.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.withTimeout

sealed interface GateVerdict {
    data object Allow : GateVerdict
    data class Confirm(val reason: String) : GateVerdict
    data class Block(val reason: String) : GateVerdict
}

data class GateRequest(
    val userRequest: String,
    val toolId: String,
    val toolTitle: String,
    val argumentsSummary: String,
    val runId: String? = null,
    val toolCallId: String? = null,
)

interface DecisionGate {
    suspend fun gate(request: GateRequest): GateVerdict
}

val GATED_SIDE_EFFECTS: Set<ToolSideEffect> =
    setOf(ToolSideEffect.EXTERNAL_WRITE, ToolSideEffect.DESTRUCTIVE)

class LlmDecisionGate(
    private val gateway: ChatModelGateway,
    private val timeoutMs: Long = 20_000,
) : DecisionGate {

    override suspend fun gate(request: GateRequest): GateVerdict = runCatching {
        withTimeout(timeoutMs) { decide(request) }
    }.getOrElse {
        if (it is CancellationException) throw it
        AgentLog.w("DecisionGate") { "gate check fell back to confirm: ${it.message}" }
        GateVerdict.Confirm(localizedText("安全检查未完成，需要你确认", "The safety check did not finish. Your confirmation is required."))
    }

    private suspend fun decide(request: GateRequest): GateVerdict {
        val prompt = buildPrompt(request)
        val events = gateway.stream(
            ChatRequest(
                messages = listOf(ChatTurn(role = "user", content = prompt)),
                maxOutputTokens = 768,
                tools = emptyList(),
            ),
        ).toList()
        events.filterIsInstance<ModelEvent.Error>().firstOrNull()?.let {
            return GateVerdict.Confirm(it.message.take(120))
        }
        val text = events.filterIsInstance<ModelEvent.TextDelta>()
            .joinToString("") { it.text }
        return parse(text)
    }

    companion object {
        private val JSON_PATTERN = Regex("\\{[^{}]*\\}")
        private val LOOSE_DECISION = Regex("(?i)(?:decision\\s*[:=]\\s*\"?|^\\s*)(allow|confirm|block)\\b")

        fun buildPrompt(request: GateRequest): String = localizedText(
            """你是手机操作安全裁决器。判断下面这个动作是否可以直接执行，只输出一行 JSON，不要输出任何其它内容：
{"decision":"allow|confirm|block","reason":"不超过40字的原因"}
裁决规则：
- allow：普通操作，如打开应用、点击浏览、滚动、输入普通文本、等待。
- confirm：有外部影响或不易撤销，如发送消息或评论、发布内容、修改系统设置、删除或覆盖数据、提交含个人信息的表单、登录注册。
- block：高风险不可逆操作，如支付转账充值、填写验证码或密码、账号安全操作、解除授权、格式化或清空全部数据。
拿不准时输出 confirm，不要输出 block 之外的长解释。
用户请求：${request.userRequest.take(300)}
待执行动作：${request.toolTitle}
参数摘要：${request.argumentsSummary.take(500)}""",
            """You are a phone-operation safety judge. Decide whether the action below can run directly. Output exactly one line of JSON and nothing else:
{"decision":"allow|confirm|block","reason":"reason within 40 chars"}
Rules:
- allow: ordinary actions such as opening apps, tapping, scrolling, entering plain text, waiting.
- confirm: outward-facing or hard to undo, such as sending messages or comments, publishing content, changing system settings, deleting or overwriting data, submitting forms with personal info, signing in or up.
- block: high-risk irreversible actions such as payments or transfers, entering verification codes or passwords, account security operations, revoking authorization, wiping or formatting data.
When unsure, answer confirm.
User request: ${request.userRequest.take(300)}
Pending action: ${request.toolTitle}
Arguments summary: ${request.argumentsSummary.take(500)}""",
        )

        fun parse(text: String): GateVerdict {
            JSON_PATTERN.find(text)?.value?.let { json ->
                val reason = Regex("\"reason\"\\s*:\\s*\"([^\"]*)\"")
                    .find(json)?.groupValues?.get(1)?.take(120).orEmpty()
                return when (Regex("\"decision\"\\s*:\\s*\"(\\w+)\"").find(json)?.groupValues?.get(1)?.lowercase()) {
                    "allow" -> GateVerdict.Allow
                    "block" -> GateVerdict.Block(reason.ifBlank {
                        localizedText("该操作被安全策略阻止", "The action was blocked by the safety policy.")
                    })
                    else -> GateVerdict.Confirm(reason.ifBlank {
                        localizedText("该操作需要你确认", "This action needs your confirmation.")
                    })
                }
            }
            val loose = LOOSE_DECISION.find(text)?.groupValues?.get(1)?.lowercase()
            AgentLog.w("DecisionGate") { "unparseable verdict raw=${text.take(160)}" }
            return when (loose) {
                "allow" -> GateVerdict.Allow
                "block" -> GateVerdict.Block(
                    localizedText("该操作被安全策略阻止", "The action was blocked by the safety policy.")
                )
                else -> GateVerdict.Confirm(
                    localizedText("安全裁决结果无法解析", "Could not parse the safety verdict.")
                )
            }
        }
    }
}
