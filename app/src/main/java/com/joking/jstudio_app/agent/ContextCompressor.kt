package com.joking.jstudio_app.agent

import com.joking.jstudio_app.data.ModelConfig
import com.joking.jstudio_app.network.ChatClient
import com.joking.jstudio_app.network.ChatCompletionRequest
import com.joking.jstudio_app.network.ChatMessage
import com.joking.jstudio_app.network.ChatStreamListener
import com.joking.jstudio_app.network.textContent
import com.joking.jstudio_app.util.FileLogger
import kotlinx.coroutines.CancellationException

sealed interface SummaryOutcome {
    data class Success(val text: String) : SummaryOutcome
    data class Failure(val reason: String) : SummaryOutcome
}

object ContextCompressor {

    private const val MAX_TRANSCRIPT_CHARS = 100_000

    private const val SUMMARY_MAX_TOKENS = 4096

    private const val MIN_SUMMARY_MAX_TOKENS = 512

    private const val MAX_SUMMARY_CHARS = 4000

    private const val FALLBACK_CONTEXT_LENGTH = 8192

    private const val SUMMARY_TAIL_RESERVE = 300

    private const val MAX_MERGE_ROUNDS = 6

    private const val PINNED_MAX_ITEMS = 5
    private const val PINNED_MAX_ITEM_CHARS = 240
    private const val PINNED_MAX_CHARS = 900

    private const val CONTINUATION_PREFIX = "[续接消息]"

    private const val MIN_ENTITIES_FOR_CHECK = 5

    private const val MISSING_RATIO_ALARM = 0.30

    private const val TAG_MAX_ITEMS = 40
    private const val TAG_MAX_CHARS = 1200

    private val PINNED_HINT_REGEX = Regex(
        "必须|不要|不能|更正|纠正|改为|不是|只要|要求|请记住|" +
            "must|never|do not|don't|correction|instead",
        RegexOption.IGNORE_CASE,
    )

    private val DATE_REGEX = Regex("\\d{4}[年./-]\\d{1,2}[月./-]\\d{1,2}日?")

    private val FILE_REGEX = Regex("\\S{1,60}?\\.(?:txt|md|pdf|docx?|xlsx?|pptx?|csv|json|ya?ml|kt|java|py|js|ts|html?|epub|zip|rar|7z|png|jpe?g|gif|log|ini|conf|apk)")

    private val NUMBER_REGEX = Regex("(?<![\\dA-Za-z.])\\d{3,}(?:[,.]\\d+)*(?:%|元|万|亿)?")

    internal fun appendQualityTail(
        summary: String,
        transcript: List<String>,
        maxChars: Int = MAX_SUMMARY_CHARS,
    ): String {
        val base = if (summary.length <= maxChars) summary else safeTake(summary, maxChars)
        val entities = extractEntities(transcript)
        if (entities.isEmpty()) return base
        val sb = StringBuilder(base)
        val missing = missingEntities(entities, base)
        val note = "\n（注：本次压缩可能遗漏部分细节，需要精确信息时用 history_search 检索本会话原始记录）"
        if (entities.size >= MIN_ENTITIES_FOR_CHECK &&
            missing.size.toDouble() / entities.size > MISSING_RATIO_ALARM &&
            sb.length + note.length <= maxChars
        ) {
            sb.append(note)
            FileLogger.log(
                "compress",
                "压缩质量自检：实体 ${entities.size} 个，摘要缺失 ${missing.size} 个" +
                    "（> ${(MISSING_RATIO_ALARM * 100).toInt()}%），已附检索提示",
            )
        }
        val header = "\n【本段关键实体】"
        val remaining = maxChars - sb.length
        if (remaining <= header.length + 2) return sb.toString()
        val tagBudget = minOf(TAG_MAX_CHARS, remaining - header.length)
        val ranked = entities.sortedByDescending { it.second }
        var chars = 0
        val tagged = mutableListOf<String>()
        for ((entity, count) in ranked) {
            if (tagged.size >= TAG_MAX_ITEMS) break
            if (count < 2 && entity.length < 6 && tagged.isNotEmpty()) continue
            if (chars + entity.length + 1 > tagBudget) break
            tagged.add(entity)
            chars += entity.length + 1
        }
        if (tagged.isNotEmpty()) sb.append(header).append(tagged.joinToString("、"))
        return sb.toString()
    }

    internal fun extractEntities(transcript: List<String>): List<Pair<String, Int>> {
        val counts = HashMap<String, Int>()
        for (line in transcript) {
            for (regex in listOf(FILE_REGEX, NUMBER_REGEX, DATE_REGEX)) {
                for (match in regex.findAll(line)) {
                    val key = match.value.lowercase()
                    counts[key] = (counts[key] ?: 0) + 1
                }
            }
        }
        return counts.entries
            .sortedByDescending { it.value }
            .take(120)
            .map { it.key to it.value }
    }

    internal fun missingEntities(entities: List<Pair<String, Int>>, summary: String): List<String> {
        val lower = summary.lowercase()
        return entities.map { it.first }.filter { !lower.contains(it) }
    }

    internal fun planChunks(transcript: List<String>, maxChars: Int): List<String> {
        val budget = maxChars.coerceAtLeast(1)
        val chunks = mutableListOf<String>()
        val current = StringBuilder()

        fun flush() {
            if (current.isNotEmpty()) {
                chunks.add(current.toString())
                current.setLength(0)
            }
        }

        for (line in transcript) {
            if (line.length > budget) {
                flush()
                chunks.addAll(splitLongLine(line, budget))
                continue
            }
            val extra = if (current.isEmpty()) line.length else line.length + 1
            if (current.isNotEmpty() && current.length + extra > budget) flush()
            if (current.isNotEmpty()) current.append('\n')
            current.append(line)
        }
        flush()
        return chunks
    }

    internal fun pinnedUserMessages(transcript: List<String>): List<String> {
        val result = mutableListOf<String>()
        var total = 0
        for (raw in transcript) {
            val line = raw.trim()
            val bodyStart = userBodyStart(line)
            if (bodyStart <= 0) continue
            val body = line.substring(bodyStart).trim()
            if (body.isEmpty() || !PINNED_HINT_REGEX.containsMatchIn(body)) continue
            val clipped = safeTake(body, PINNED_MAX_ITEM_CHARS).trim()
            if (clipped.isEmpty() || result.contains(clipped)) continue
            if (total + clipped.length + 1 > PINNED_MAX_CHARS) break
            result.add(clipped)
            total += clipped.length + 1
            if (result.size >= PINNED_MAX_ITEMS) break
        }
        return result
    }

    private fun userBodyStart(line: String): Int {
        if (!line.startsWith("用户")) return -1
        if (line.startsWith("用户：") || line.startsWith("用户:")) return 3
        if (line.startsWith("用户（") || line.startsWith("用户(")) {
            val close = line.indexOf('）').takeIf { it >= 0 } ?: line.indexOf(')')
            if (close in 0 until line.length - 1) {
                val next = line[close + 1]
                if (next == '：' || next == ':') return close + 2
            }
            val colon = line.indexOf('：').takeIf { it >= 0 } ?: line.indexOf(':')
            return if (colon >= 0) colon + 1 else -1
        }
        val colon = line.indexOf('：').takeIf { it >= 0 } ?: line.indexOf(':')
        return if (colon >= 0) colon + 1 else -1
    }

    private const val SYSTEM_PROMPT = """你是对话压缩助手。请把「较早对话记录」（可能还有「已有摘要」）压缩成一份结构化的状态摘要，供 AI 助手作为这段历史的背景继续后续对话。摘要要像一份「交接文档」：让没读过原文的助手能无缝接手。

【输出格式（按以下小节组织，用简短条目；某节没有内容就省略该节）】
【任务与目标】用户在做什么、想要什么，明确的约束与偏好
【关键事实与决定】已确认的事实、达成的结论与决定
【未决问题与下一步】还没解决的问题、约定要做的事、悬而未决的疑问
【其他背景】对后续对话可能有用的零散信息

【压缩要求（重要）】
1. 关键细节必须原样保留，不要改写或模糊化：数字与金额、名称与称呼、文件/项目/产品名、路径与命令、报错信息、时间点、专有名词。
2. 保留对后续对话有价值的信息；同一信息有多个版本时以较新的为准。
3. 丢弃寒暄、重复、与后续无关的细枝末节；工具结果只保留关键结论。
4. 不要编造对话中不存在的信息。
5. 全文不超过 1500 字；确实没有值得保留的内容时只输出空字符串，不要任何解释、不要 Markdown 代码块。"""

    suspend fun summarize(
        model: ModelConfig,
        previousSummary: String?,
        transcript: List<String>,
    ): SummaryOutcome {
        if (transcript.isEmpty() && previousSummary.isNullOrBlank()) {
            return SummaryOutcome.Failure("没有可压缩的对话记录")
        }

        val contextLength = model.effectiveContextLength.takeIf { it > 0 } ?: FALLBACK_CONTEXT_LENGTH
        val summaryMaxTokens = minOf(
            SUMMARY_MAX_TOKENS,
            maxOf(MIN_SUMMARY_MAX_TOKENS, contextLength / 3),
        )
        val chunkCharBudget = (contextLength - summaryMaxTokens - 1000)
            .coerceIn(1200, MAX_TRANSCRIPT_CHARS)
        val summaryCharCap = minOf(MAX_SUMMARY_CHARS, maxOf(800, contextLength / 4))

        val chunks = planChunks(transcript, chunkCharBudget)
        if (chunks.isEmpty() && previousSummary.isNullOrBlank()) {
            return SummaryOutcome.Failure("没有可压缩的对话记录")
        }
        FileLogger.log(
            "compress",
            "摘要分段：${chunks.size} 块，块预算=$chunkCharBudget 字，" +
                "输出预算=$summaryMaxTokens tokens，摘要上限=$summaryCharCap 字",
        )

        val client = ChatClient(model)
        val parts = mutableListOf<String>()
        if (!previousSummary.isNullOrBlank()) parts.add(previousSummary.trim())

        for ((index, chunk) in chunks.withIndex()) {
            val prompt = buildString {
                append("【较早对话记录】")
                if (chunks.size > 1) append("（第 ${index + 1}/${chunks.size} 段）")
                append("\n")
                append(chunk)
                append("\n\n请输出压缩后的摘要：")
            }
            when (val outcome = requestSummary(client, model.requestModel, prompt, summaryMaxTokens)) {
                is SummaryOutcome.Failure -> return outcome
                is SummaryOutcome.Success -> parts.add(outcome.text)
            }
        }
        if (parts.isEmpty()) return SummaryOutcome.Failure("摘要输出为空")

        var merged = parts
        var rounds = 0
        while (merged.size > 1) {
            if (rounds >= MAX_MERGE_ROUNDS) {
                FileLogger.log("compress", "摘要合并超过 $MAX_MERGE_ROUNDS 轮，放弃本次压缩")
                return SummaryOutcome.Failure("历史过长，摘要无法继续合并")
            }
            rounds++
            val groups = packParts(merged, chunkCharBudget)
            if (groups.size >= merged.size) {
                FileLogger.log(
                    "compress",
                    "摘要无法继续合并：${merged.size} 份均超出块预算 $chunkCharBudget 字",
                )
                return SummaryOutcome.Failure("历史过长，摘要无法继续合并")
            }
            val next = mutableListOf<String>()
            for ((index, group) in groups.withIndex()) {
                val prompt = buildMergePrompt(group, index + 1, groups.size)
                when (val outcome = requestSummary(client, model.requestModel, prompt, summaryMaxTokens)) {
                    is SummaryOutcome.Failure -> return outcome
                    is SummaryOutcome.Success -> next.add(outcome.text)
                }
            }
            merged = next
        }

        val pinned = pinnedUserMessages(transcript)
        val pinnedBlock = buildPinnedBlock(pinned, summaryCharCap)
        val modelBudget = (summaryCharCap - pinnedBlock.length - SUMMARY_TAIL_RESERVE).coerceAtLeast(0)
        val modelPart = safeTake(merged.first().trim(), modelBudget)
        val combined = modelPart + pinnedBlock
        val result = appendQualityTail(combined, transcript, summaryCharCap).trim()
        if (result.isEmpty()) return SummaryOutcome.Failure("摘要输出为空")

        FileLogger.log(
            "compress",
            "压缩摘要完成：分段=${chunks.size} 合并轮数=$rounds 最终=${result.length} 字" +
                "（关键原文 ${pinned.size} 条）",
        )
        return SummaryOutcome.Success(result)
    }

    private suspend fun requestSummary(
        client: ChatClient,
        modelName: String,
        prompt: String,
        maxTokens: Int,
    ): SummaryOutcome {
        return try {
            val result = client.stream(
                request = ChatCompletionRequest(
                    model = modelName,
                    messages = listOf(
                        ChatMessage(role = "system", content = textContent(SYSTEM_PROMPT)),
                        ChatMessage(role = "user", content = textContent(prompt)),
                    ),
                    temperature = 0.3f,
                    max_tokens = maxTokens,
                    tools = null,
                ),
                listener = object : ChatStreamListener {},
            )
            if (result.finishReason == "length") {
                FileLogger.log("compress", "压缩摘要被 max_tokens($maxTokens) 截断，放弃本次压缩")
                return SummaryOutcome.Failure("摘要输出被 max_tokens 截断，请提高输出预留")
            }
            val text = result.content.ifBlank { result.thinking }.trim()
            if (text.isEmpty()) {
                FileLogger.log("compress", "压缩摘要输出为空，放弃本次压缩")
                SummaryOutcome.Failure("摘要输出为空")
            } else {
                SummaryOutcome.Success(text)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FileLogger.logError("compress", "压缩摘要请求失败", e)
            SummaryOutcome.Failure("摘要请求失败：${e.message ?: e::class.java.simpleName}")
        }
    }

    private fun buildMergePrompt(group: List<String>, index: Int, total: Int): String = buildString {
        append("【待合并的分段摘要】")
        if (total > 1) append("（第 $index/$total 组）")
        append("以下是同一段较早对话的分段摘要，请按时间先后整合成一份新的状态摘要，较新的信息优先。\n")
        group.forEachIndexed { i, part ->
            append("\n--- 片段 ${i + 1} ---\n")
            append(part.trim())
        }
        append("\n\n请输出整合后的摘要：")
    }

    private fun packParts(parts: List<String>, budget: Int): List<List<String>> {
        val groups = mutableListOf<List<String>>()
        var current = mutableListOf<String>()
        var used = 0
        for (part in parts) {
            val extra = if (current.isEmpty()) part.length else part.length + 2
            if (current.isNotEmpty() && used + extra > budget) {
                groups.add(current)
                current = mutableListOf()
                used = 0
            }
            val add = if (current.isEmpty()) part.length else part.length + 2
            current.add(part)
            used += add
        }
        if (current.isNotEmpty()) groups.add(current)
        return groups
    }

    private fun splitLongLine(line: String, maxChars: Int): List<String> {
        val chunks = mutableListOf<String>()
        var start = 0
        var first = true
        while (start < line.length) {
            val prefix = if (first || maxChars <= CONTINUATION_PREFIX.length + 1) {
                ""
            } else {
                CONTINUATION_PREFIX
            }
            val bodyBudget = (maxChars - prefix.length).coerceAtLeast(1)
            var end = start
            var used = 0
            while (end < line.length) {
                val width = codePointWidth(line, end)
                if (used > 0 && used + width > bodyBudget) break
                used += width
                end += width
            }
            chunks.add(prefix + line.substring(start, end))
            start = end
            first = false
        }
        return chunks
    }

    private fun codePointWidth(text: String, index: Int): Int =
        if (Character.isHighSurrogate(text[index]) &&
            index + 1 < text.length &&
            Character.isLowSurrogate(text[index + 1])
        ) {
            2
        } else {
            1
        }

    private fun safeTake(text: String, maxChars: Int): String {
        if (maxChars <= 0) return ""
        if (text.length <= maxChars) return text
        var end = maxChars
        if (Character.isHighSurrogate(text[end - 1]) &&
            end < text.length &&
            Character.isLowSurrogate(text[end])
        ) {
            end--
        }
        return text.substring(0, end)
    }

    private fun buildPinnedBlock(pinned: List<String>, cap: Int): String {
        if (pinned.isEmpty() || cap <= 0) return ""
        val block = "【关键用户原文（优先于摘要转述）】\n" +
            pinned.joinToString("\n") { "- $it" }
        val withGap = "\n\n$block"
        return if (withGap.length <= cap) withGap else safeTake(withGap, cap)
    }
}
