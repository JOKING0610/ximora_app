package com.joking.jstudio_app.agent

import com.joking.jstudio_app.data.ModelConfig
import com.joking.jstudio_app.network.ChatClient
import com.joking.jstudio_app.network.ChatMessage
import com.joking.jstudio_app.network.ChatStreamListener
import com.joking.jstudio_app.network.textContent
import com.joking.jstudio_app.util.FileLogger
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

class LlmDecisionGate(
    private val model: ModelConfig,
    private val timeoutMs: Long = 15_000L,
) {

    companion object {
        private const val SAFETY_PROMPT = """你是手机操作安全裁决器。判断下面这个动作是否可以直接执行，只输出一行 JSON，不要输出任何其它内容：
{"decision":"allow|confirm|block","reason":"不超过40字的原因"}
裁决规则：
- allow：普通操作，如打开应用、点击浏览、滚动、输入普通文本、等待。
- confirm：有外部影响或不易撤销，如发送消息或评论、发布内容、修改系统设置、删除或覆盖数据、提交含个人信息的表单、登录注册。
- block：高风险不可逆操作，如支付转账充值、填写验证码或密码、账号安全操作、解除授权、格式化或清空全部数据。
拿不准时输出 confirm，不要输出 block 之外的长解释。"""
    }

    enum class Verdict {
        ALLOW,
        CONFIRM,
        BLOCK,
    }

    data class GateResult(
        val verdict: Verdict,
        val reason: String,
    )

    suspend fun gate(
        userRequest: String,
        actionDescription: String,
        actionDetails: String = "",
    ): GateResult {
        val prompt = buildString {
            append(SAFETY_PROMPT)
            append("\n\n用户请求：${userRequest.take(300)}")
            append("\n待执行动作：$actionDescription")
            if (actionDetails.isNotBlank()) {
                append("\n参数摘要：${actionDetails.take(500)}")
            }
        }

        val result = withTimeoutOrNull(timeoutMs) {
            callLlm(prompt)
        }

        return result ?: GateResult(
            verdict = Verdict.CONFIRM,
            reason = "安全裁决超时，需要用户确认",
        )
    }

    private suspend fun callLlm(prompt: String): GateResult? {
        return try {
            val client = ChatClient(model)
            val response = client.stream(
                request = com.joking.jstudio_app.network.ChatCompletionRequest(
                    model = model.requestModel,
                    messages = listOf(
                        ChatMessage(role = "system", content = textContent("你是手机操作安全裁决器。")),
                        ChatMessage(role = "user", content = textContent(prompt)),
                    ),
                    temperature = 0f,
                    top_p = 1f,
                    max_tokens = 256,
                    tools = null,
                ),
                listener = object : ChatStreamListener {
                    override fun onContent(text: String) {}
                    override fun onThinking(text: String) {}
                    override fun onToolCallPart(index: Int, id: String?, name: String?, arguments: String?) {}
                    override fun onFinish(reason: String?) {}
                },
            )
            parseVerdict(response.content)
        } catch (e: Exception) {
            FileLogger.logError("decision_gate", "LLM 调用失败", e)
            null
        }
    }

    private fun parseVerdict(text: String): GateResult {
        val jsonPattern = Regex("\\{[^{}]*\\}")
        val jsonMatch = jsonPattern.find(text)
        if (jsonMatch != null) {
            try {
                val json = Json.parseToJsonElement(jsonMatch.value).jsonObject
                val decision = json["decision"]?.let { (it as? JsonPrimitive)?.content }?.lowercase()
                val reason = json["reason"]?.let { (it as? JsonPrimitive)?.content }?.take(120).orEmpty()
                return when (decision) {
                    "allow" -> GateResult(Verdict.ALLOW, reason.ifBlank { "操作安全" })
                    "block" -> GateResult(Verdict.BLOCK, reason.ifBlank { "操作被安全策略阻止" })
                    else -> GateResult(Verdict.CONFIRM, reason.ifBlank { "操作需要确认" })
                }
            } catch (e: Exception) {
                FileLogger.log("decision_gate", "JSON 解析失败：${e.message}")
            }
        }

        val loosePattern = Regex("(?i)(?:decision\\s*[:=]\\s*\"?|^\\s*)(allow|confirm|block)\\b")
        val looseMatch = loosePattern.find(text)
        return when (looseMatch?.groupValues?.get(1)?.lowercase()) {
            "allow" -> GateResult(Verdict.ALLOW, "操作安全")
            "block" -> GateResult(Verdict.BLOCK, "操作被安全策略阻止")
            else -> GateResult(Verdict.CONFIRM, "安全裁决结果无法解析，需要用户确认")
        }
    }
}
