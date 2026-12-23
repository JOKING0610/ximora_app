package com.joking.jstudio_app.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

object GatewayErrors {

    private val json = Json { ignoreUnknownKeys = true }

    private val hints: Map<String, String> = mapOf(
        "GW-AUTH-001" to "。请检查模型对接密钥",
        "GW-AUTH-002" to "。请检查模型对接密钥",
        "GW-AUTH-003" to "。模型对接密钥已被停用，请联系管理员",
        "GW-AUTH-004" to "。当前网络 IP 不在接口白名单内，请联系管理员",
        "GW-MODEL-001" to "。模型配置缺少模型名，请检查模型配置",
        "GW-MODEL-002" to "。模型不存在或已停用，请更换模型",
        "GW-MODEL-003" to "。当前模型不支持该能力，请先在设置中切换到对应类别的模型",
        "GW-MODEL-004" to "。模型暂时没有可用上游，请稍后重试或更换模型",
        "GW-MODEL-005" to "。模型暂时不可用，请稍后重试",
        "GW-BILL-001" to "。模型调用额度不足，请充值后重试",
        "GW-BILL-002" to "。本次计费结算未确认，费用以站点模型日志为准",
        "GW-REQ-001" to "。请求构造异常，请重试；持续出现请反馈",
        "GW-REQ-003" to "。请求体过大：会话上下文过长，请新建会话或精简历史后重试",
        "GW-REQ-005" to "。请求缺少必要参数，请重试；持续出现请反馈",
        "GW-UPSTREAM-001" to "。上游服务暂时不可达，请稍后重试",
        "GW-UPSTREAM-002" to "。上游拒绝了该请求（参数或内容不满足上游要求），请调整后重试",
        "GW-UPSTREAM-003" to "。上游服务异常，请稍后重试",
        "GW-UPSTREAM-004" to "。上游返回了无法解析的响应，请重试",
        "GW-UPSTREAM-005" to "。上游鉴权失败，请联系管理员检查服务端配置",
        "GW-UPSTREAM-006" to "。上游限流，请稍后重试",
        "GW-UPSTREAM-007" to "。上游响应超出限制，请缩短输入后重试",
        "GW-STREAM-001" to "。上游流式传输中断，请重试",
        "GW-MEDIA-001" to "。该模型不支持当前媒体操作",
        "GW-MEDIA-002" to "。媒体任务不存在或已过期",
        "GW-MEDIA-003" to "。媒体尚未就绪，请稍后再试",
        "GW-IDEM-001" to "。相同请求正在处理中，请稍候",
        "GW-IDEM-002" to "。幂等键与请求体不匹配，请重试",
        "GW-SYS-002" to "。请求耗时过长已被网关恢复，请重试",
        "GW-SYS-003" to "。服务端数据库暂不可用，请稍后重试",
    )

    private val keywordHints: List<Pair<String, String>> = listOf(
        "insufficient balance" to "。上游账号余额不足，请更换模型或联系服务商充值",
        "余额不足" to "。上游账号余额不足，请更换模型或联系服务商充值",
        "rate limit" to "。触发限流，请稍后重试",
        "quota" to "。额度不足，请更换模型或联系服务商充值",
    )

    fun parse(body: String): String? {
        if (body.isBlank()) return null
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: return null
        val error = root["error"]
        val code = when {
            error is JsonObject -> error["code"]?.jsonPrimitive?.takeIf { it is JsonPrimitive }?.content
            else -> null
        }
        val message = when {
            error is JsonObject && error["message"] is JsonPrimitive ->
                (error["message"] as JsonPrimitive).content
            root["message"] is JsonPrimitive -> (root["message"] as JsonPrimitive).content
            else -> null
        }?.takeIf { it.isNotBlank() } ?: return null
        return decorate(message, code)
    }

    fun decorate(message: String, code: String? = null): String {
        val explicit = code?.takeIf {
            it.isNotBlank() && (it in hints || it.startsWith("GW-"))
        }
        val bracket = Regex("\\[(GW-[A-Z]+-\\d+)]").find(message)?.groupValues?.get(1)
        val matched = explicit ?: bracket
        hints[matched]?.let { return withDedup(message, it) }
        if (matched != null) return message
        val lower = message.lowercase()
        keywordHints.firstOrNull { it.first in lower }?.let { return withDedup(message, it.second) }
        return message
    }

    private fun withDedup(message: String, hint: String): String {
        val key = hint.trimStart('。').take(6)
        return if (key.isNotEmpty() && message.contains(key)) message else message + hint
    }
}
