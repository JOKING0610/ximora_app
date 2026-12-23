package com.joking.jstudio_app.agent

import com.joking.jstudio_app.data.MemoryEntity
import com.joking.jstudio_app.data.MemoryRepository
import com.joking.jstudio_app.data.ModelConfig
import com.joking.jstudio_app.network.ChatClient
import com.joking.jstudio_app.network.ChatCompletionRequest
import com.joking.jstudio_app.network.ChatMessage
import com.joking.jstudio_app.network.ChatStreamListener
import com.joking.jstudio_app.network.textContent
import com.joking.jstudio_app.util.FileLogger
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

object MemoryExtractor {

    private val json = Json { ignoreUnknownKeys = true }

    private const val SUMMARY_INPUT_MAX_ITEMS = 80
    private const val SUMMARY_INPUT_MAX_CHARS = 2500

    private const val SUMMARY_MIN_TOKENS = 2048
    private const val SUMMARY_MAX_TOKENS_LIMIT = 16384

    private const val LOOSE_BUDGET_NUM = 2
    private const val LOOSE_BUDGET_DEN = 5

    private const val SUMMARY_HEADROOM = 1500

    private const val LARGE_CONTEXT_THRESHOLD = 20_000

    private const val SUMMARY_SYSTEM_PROMPT = """你是一个记忆整理助手。请把「零散记忆」增量整合进「已有汇总」，形成一份关于用户的长期记忆档案，并挑选出整合完成后可以删除的零散记忆。

【整合要求（重要）】
这是「增量整合」而不是重写：
1. 「已有汇总」中仍然成立的信息必须全部保留下来，同时把「零散记忆」中的新信息补充进去；绝不能只输出零散记忆而丢掉已有汇总的内容。
2. 如发现矛盾信息，以时间更新者为准，并在汇总中体现变化：只保留最新结论，必要时写明变化过程（例如「曾住北京，已搬到上海」），绝不同时保留相互矛盾的新旧两条。
3. 合并重复与同类信息，按主题分节（例如：基本信息 / 身份与职业 / 性格与表达风格 / 习惯与偏好 / 城市与地域 / 家庭与关系 / 兴趣与生活 / 常用工具与技术栈 / 目标与计划 / 其他背景），每节用简短条目。
4. 在字数上限内尽量保留具体细节（专有名称、数字、时间点、偏好方向、程度限定），不要把它们概括成模糊表述；只保留关于用户本人的长期信息，不要记录一次性的对话内容、助手说过的话、工具执行结果。
5. 不要记录密码、密钥、身份证号、银行卡号等敏感信息。

【删除选择（delete 字段）】
- 零散记忆都带有编号。某条零散记忆的内容已被你完整写入汇总（包括重复、被新信息推翻、被合并的条目）时，才把它的编号放进 delete；
- 你没有整合进汇总、或不确定是否完整的条目，绝不要放进 delete：它们会保留为零散记忆，继续参与后续对话与汇总，不会有信息丢失；
- 没有任何条目被完整整合时 delete 为空数组。

【输出格式（严格 JSON，不要 Markdown 代码块、不要任何解释）】
{"summary":"整合后的汇总正文","delete":[1,3]}"""

    data class SummaryResult(val content: String, val deleteIds: List<String>)

    sealed class ConsolidateResult {
        object NothingToConsolidate : ConsolidateResult()

        object Failed : ConsolidateResult()

        data class Done(val deleted: Int) : ConsolidateResult()
    }

    private fun summaryMaxTokens(limit: Int): Int =
        ((limit * 1.2f).toInt() + 512).coerceIn(SUMMARY_MIN_TOKENS, SUMMARY_MAX_TOKENS_LIMIT)

    fun charBudget(
        contextLength: Int?,
        summaryMaxChars: Int = MemoryRepository.DEFAULT_MAX_SUMMARY_CHARS,
    ): Int {
        if (contextLength == null || contextLength >= LARGE_CONTEXT_THRESHOLD) {
            return maxOf(6000, MemoryRepository.clampSummaryChars(summaryMaxChars) + SUMMARY_HEADROOM)
        }
        return when {
            contextLength < 2000 -> 600
            contextLength < 6000 -> 1600
            else -> 3200
        }
    }

    fun buildPromptBlock(
        summary: String,
        items: List<String>,
        maxChars: Int,
        summaryMaxChars: Int = MemoryRepository.DEFAULT_MAX_SUMMARY_CHARS,
        maxItems: Int = 40,
    ): String? {
        val loose = recentLines(items, maxItems, maxChars * LOOSE_BUDGET_NUM / LOOSE_BUDGET_DEN)
        val looseChars = loose.sumOf { it.length }
        val summaryCap = (maxChars - looseChars).coerceAtLeast(0)
        val summaryText = summary.trim()
            .take(minOf(summaryCap, MemoryRepository.clampSummaryChars(summaryMaxChars)))
            .trim()
        if (summaryText.isEmpty() && loose.isEmpty()) return null
        return buildString {
            append("【关于用户的长期记忆】")
            if (summaryText.isNotEmpty()) {
                append("\n[汇总]\n").append(summaryText)
            }
            if (loose.isNotEmpty()) {
                append("\n[零散记忆]\n").append(loose.joinToString("\n") { "- $it" })
            }
            append("\n（以上是你之前记住的关于用户的信息，回答时自然地运用，不要刻意提及\"记忆\"本身；" +
                "本轮了解到关于用户的新稳定信息——身份、性格、习惯、说话风格、偏好、目标等——时，用 memory_edit 记下来）")
        }
    }

    suspend fun summarize(
        model: ModelConfig,
        previous: String,
        memories: List<MemoryEntity>,
        maxChars: Int,
    ): SummaryResult? {
        val limit = MemoryRepository.clampSummaryChars(maxChars)
        val incoming = recentPicked(memories, SUMMARY_INPUT_MAX_ITEMS, SUMMARY_INPUT_MAX_CHARS) { it.content }
        if (incoming.isEmpty() && previous.isBlank()) return null
        val prompt = buildString {
            append("【已有汇总】\n")
            append(previous.trim().ifEmpty { "（暂无）" })
            append("\n\n【零散记忆】（编号仅用于 delete 标记）\n")
            append(
                if (incoming.isEmpty()) "（暂无）"
                else incoming.mapIndexed { i, m -> "${i + 1}. ${m.content}" }.joinToString("\n"),
            )
            append("\n\n请整合后按输出格式给出 JSON：")
        }
        val client = ChatClient(model)
        val result = client.stream(
            request = ChatCompletionRequest(
                model = model.requestModel,
                messages = listOf(
                    ChatMessage(role = "system", content = textContent(SUMMARY_SYSTEM_PROMPT)),
                    ChatMessage(role = "user", content = textContent(prompt)),
                ),
                temperature = 0.3f,
                max_tokens = summaryMaxTokens(limit),
                tools = null,
            ),
            listener = object : ChatStreamListener {},
        )
        if (result.finishReason == "length") {
            FileLogger.log("memory", "汇总被 max_tokens 截断，放弃写入（保留旧汇总）")
            return null
        }
        val text = parseSummaryResult(result.content.ifBlank { result.thinking }, incoming, limit) ?: return null
        FileLogger.log(
            "memory",
            "汇总完成 输入零散=${incoming.size} 输出=${text.content.length} 字 " +
                "上限=$limit 模型选择删除=${text.deleteIds.size} 条",
        )
        return text
    }

    suspend fun consolidate(model: ModelConfig, maxChars: Int, repo: MemoryRepository): ConsolidateResult {
        val summary = repo.loadSummary()
        val items = repo.loadAll()
        if (items.isEmpty()) return ConsolidateResult.NothingToConsolidate
        val result = summarize(
            model = model,
            previous = summary?.content.orEmpty(),
            memories = items,
            maxChars = maxChars,
        ) ?: return ConsolidateResult.Failed
        val ok = repo.applyConsolidatedSummary(
            content = result.content,
            consolidatedAt = items.maxOf { it.createdAt },
            maxChars = maxChars,
            deleteIds = result.deleteIds,
        )
        return if (ok) ConsolidateResult.Done(result.deleteIds.size) else ConsolidateResult.Failed
    }


    internal fun parseSummaryForTest(raw: String, incoming: List<MemoryEntity>, limit: Int): SummaryResult? =
        parseSummaryResult(raw, incoming, limit)

    private fun parseSummaryResult(raw: String, incoming: List<MemoryEntity>, limit: Int): SummaryResult? {
        val text = stripFences(raw).trim()
        if (text.isEmpty()) {
            FileLogger.log("memory", "汇总输出为空，保留旧汇总")
            return null
        }
        val element = runCatching { json.parseToJsonElement(text) }.getOrNull()
        val obj = element as? JsonObject
        if (obj != null) {
            val summaryText = (obj["summary"] as? JsonPrimitive)?.content?.trim().orEmpty().take(limit)
            if (summaryText.isEmpty()) {
                FileLogger.log("memory", "汇总 JSON 缺少 summary 字段，保留旧汇总")
                return null
            }
            val indices = (obj["delete"] as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.content?.trim()?.toIntOrNull() }
                .orEmpty()
            val deleteIds = indices
                .filter { it in 1..incoming.size }
                .distinct()
                .map { incoming[it - 1].id }
            return SummaryResult(summaryText, deleteIds)
        }
        val fallback = text.take(limit)
        if (fallback.isEmpty()) return null
        FileLogger.log("memory", "汇总输出不是 JSON，按纯文本处理（不删除零散记忆）")
        return SummaryResult(fallback, emptyList())
    }

    private fun recentLines(items: List<String>, maxItems: Int, maxChars: Int): List<String> =
        recentPicked(items, maxItems, maxChars) { it }

    private inline fun <T> recentPicked(items: List<T>, maxItems: Int, maxChars: Int, text: (T) -> String): List<T> {
        val picked = mutableListOf<T>()
        var used = 0
        for (i in items.indices.reversed()) {
            if (picked.size >= maxItems) break
            val item = text(items[i]).trim()
            if (item.isEmpty()) continue
            if (used + item.length > maxChars && picked.isNotEmpty()) break
            used += item.length
            picked.add(0, items[i])
        }
        return picked
    }

    private fun stripFences(text: String): String = text
        .replace(Regex("```[a-zA-Z]*"), "")
        .replace("```", "")
        .trim()
}
