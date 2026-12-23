package com.joking.jstudio_app.agent.tools

import com.joking.jstudio_app.agent.AgentEngine
import com.joking.jstudio_app.agent.AgentEvent
import com.joking.jstudio_app.agent.SubAgentRunner
import com.joking.jstudio_app.agent.TaskRunEvent
import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import com.joking.jstudio_app.data.ModelConfig
import com.joking.jstudio_app.network.ChatMessage
import com.joking.jstudio_app.network.textContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

private const val DEEP_READ_OUTPUT_CAP = 4000

private const val DEEP_READ_MERGED_CAP = 6000

private const val RANGE_DIGEST_CAP = 1600

private const val DEEP_READ_MAX_STEPS = 12

private const val AGENT_TIMEOUT_MS = 110_000L

private const val PARALLEL_MIN_BATCHES = 4

private const val PARALLEL_RANGE_BATCHES = 4

private const val MAX_PARALLEL_AGENTS = 4

class DeepReadTool : Tool {

    override val name: String = "deep_read"

    override val timeoutMs: Long get() = 9_999_000L

    override val description: String =
        "把「通读/调查一个大文件并总结」的任务委托给独立子代理执行，只返回最终结论。" +
            "适合：需要理解整个文件（或文件的大部分）才能回答的语义问题，例如总结长文档、" +
            "梳理日志全貌、跨段落汇总信息；逐批读取会占用大量上下文时优先委托本工具。" +
            "大文件会自动拆分给多个子代理并行阅读，速度快于逐批顺序读取。" +
            "注意：结构性问题（有哪些函数/字段/列、日志里有多少错误、文件多大）不要委托本工具，" +
            "file_info 已用确定性代码提取了结构概览，直接看它的结果即可；" +
            "只需定位个别内容时用 search_file 更快。" +
            "参数：task（必填，要调查/总结的具体问题，越具体越好）；" +
            "name（文件名或用户提到的关键词，模糊匹配）；" +
            "index（第几个附件，1 = 最近一次发送的，默认 1；省略 name 时按它取）。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("task") {
                put("type", "string")
                put("description", "委托给子代理的调查/总结任务，越具体越好（例如「总结这份日志中所有错误及其原因」）")
            }
            putJsonObject("name") {
                put("type", "string")
                put("description", "目标文件名或用户提到的关键词（模糊匹配），省略则取最近的附件")
            }
            putJsonObject("index") {
                put("type", "integer")
                put("description", "第几个附件：1 = 最近一次发送的，默认 1")
            }
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val task = (args["task"] as? String)?.trim().orEmpty()
        if (task.isEmpty()) return "缺少任务描述（task 参数）：请告诉子代理要调查或总结什么。"
        val keyword = (args["name"] as? String)?.trim().orEmpty()
        val index = (args["index"] as? Number)?.toInt() ?: 1
        val model = ctx.model ?: return "当前环境不支持委托子代理（未获得模型配置）。"
        ctx.emitProgress("正在委托子代理深读文件…", 20)
        val target = locateFileTarget(ctx.appContext, ctx.sessionId, keyword, index)
        val (att, file, kind) = when (target) {
            is FileTargetResult.Failed -> return target.message
            is FileTargetResult.Found -> Triple(target.att, target.file, target.kind)
        }
        ctx.checkCancelled()
        if (kind.needsConversion) return "「${att.name}」：${kind.conversionHint}"
        if (kind == FileKind.Zip) return "「${att.name}」是 ZIP 压缩包，本应用暂不支持读取包内文件内容。"
        if (kind == FileKind.Image) return "「${att.name}」是图片，请用 view_attachment 查看图片内容（深读只用于文档与文本）。"
        val cacheKey = ToolResultCache.key(file, "deep|$task")
        ToolResultCache.get(cacheKey)?.let {
            ctx.emitProgress("命中深读结果缓存", 100)
            return it
        }
        val mismatch = kindMismatchNote(att.name, att.mime, kind).orEmpty()

        val docText: String? = when {
            kind == FileKind.Pdf -> PdfTextCache.get(ctx.appContext, file).text?.takeIf { it.isNotBlank() }
            kind.isExtractableDoc -> DocTextCache.get(file, kind)?.takeIf { it.isNotBlank() }
            else -> null
        }
        val imageOnlyPdf = kind == FileKind.Pdf && docText == null

        val brief: String
        val totalBatches: Int
        when {
            imageOnlyPdf -> {
                brief = "PDF，共 ${PdfTextCache.get(ctx.appContext, file).pages} 页，无可提取文字（扫描版，用 view_attachment 按页查看图片内容）$mismatch"
                totalBatches = 0
            }
            docText != null -> {
                totalBatches = totalBatches(docText.length.toLong()).toInt()
                brief = "${kind.label}，文字已提取，约 ${docText.length} 字（共 $totalBatches 批）$mismatch"
            }
            else -> {
                val stats = LargeFileReader.of(file).stats
                if (stats.binary) {
                    return "「${att.name}」无法提取文本内容（二进制数据或文档已损坏/加密），无法委托深读。" +
                        "可告知用户暂不支持读取此类文件的内容。"
                }
                if (stats.chars == 0L) return "「${att.name}」是空文件，无需深读。"
                totalBatches = totalBatches(stats.chars).toInt()
                brief = "文本文件（${stats.charset.name()}），共 ${stats.lines} 行、约 ${stats.chars} 字（共 $totalBatches 批）$mismatch"
            }
        }
        ctx.checkCancelled()

        val result = if (!imageOnlyPdf && totalBatches > PARALLEL_MIN_BATCHES) {
            parallelRangeRead(ctx, model, att.name, task, totalBatches)
        } else {
            singleAgentRead(ctx, model, att.name, brief, task, includeViewAttachment = kind == FileKind.Pdf)
        }
        ctx.checkCancelled()
        if (!result.startsWith("子代理执行失败") && !result.startsWith("子代理没有产出") &&
            !result.startsWith("「")
        ) {
            ToolResultCache.put(cacheKey, result)
        }
        return result
    }

    private suspend fun singleAgentRead(
        ctx: ToolContext,
        model: ModelConfig,
        fileName: String,
        brief: String,
        task: String,
        includeViewAttachment: Boolean,
    ): String {
        val instruction = buildString {
            appendLine("你是文件深读子代理。你的上下文完全独立，主对话只能看到你的最终输出——请输出自包含的结论。")
            appendLine("目标文件：「$fileName」（$brief）。调用文件工具时 name 参数用它。")
            appendLine("任务：$task")
            appendLine("工作方式：")
            appendLine("1. 大文件先用 search_file 定位与任务相关的行（可多轮换关键词），再用 read_file 的 offset 精读对应批次；小文件可顺序读完。")
            appendLine("2. 结论里保留关键原文依据（行号/批次、数字、路径、错误码原样摘录），不要只给模糊概括。")
            appendLine("3. 最终输出格式：【结论】…【关键依据】…【未决问题】（如有）。不超过 1200 字，直接输出，不要寒暄、不要描述你的过程。")
        }
        val tools = buildList {
            add(FileInfoTool())
            add(SearchFileTool())
            add(ReadFileTool())
            if (includeViewAttachment) add(ViewAttachmentTool())
        }
        ctx.emitProgress("子代理开始阅读「$fileName」…", 50)
        val outcome = coroutineScope {
            SubAgentRunner(ctx.appContext).run(
                model = model,
                settings = ctx.settings,
                prompt = instruction,
                scope = this,
                allowedTools = tools,
                maxSteps = DEEP_READ_MAX_STEPS,
                timeoutMs = AGENT_TIMEOUT_MS,
                outputCap = DEEP_READ_OUTPUT_CAP,
                sessionId = ctx.sessionId,
            ) { e ->
                if (e is TaskRunEvent.Tool) ctx.emitProgress("子代理：调用 ${e.name}", null)
            }
        }
        if (!outcome.ok) {
            return "子代理执行失败：${outcome.error ?: "未知错误"}。可调整任务后重试，或改用 search_file 自行定位。"
        }
        return outcome.text
    }

    private suspend fun parallelRangeRead(
        ctx: ToolContext,
        model: ModelConfig,
        fileName: String,
        task: String,
        totalBatches: Int,
    ): String {
        val agentCount = minOf(
            MAX_PARALLEL_AGENTS,
            (totalBatches + PARALLEL_RANGE_BATCHES - 1) / PARALLEL_RANGE_BATCHES,
        ).coerceAtLeast(1)
        val per = (totalBatches + agentCount - 1) / agentCount
        val ranges = (0 until agentCount)
            .map { i -> (i * per + 1)..minOf((i + 1) * per, totalBatches) }
            .filter { it.first <= it.last }
        ctx.emitProgress("已启动 ${ranges.size} 个子代理并行阅读（每段约 ${per * READ_FILE_BATCH_CHARS / 1000}K 字）…", 55)
        val digests = coroutineScope {
            ranges.mapIndexed { index, range ->
                async { runRangeAgent(ctx, model, fileName, task, range, index + 1, ranges.size) }
            }.awaitAll()
        }
        var merged = buildString {
            appendLine("【子代理分段深读】文件「$fileName」共 $totalBatches 批，已由 ${ranges.size} 个子代理并行阅读：")
            digests.forEachIndexed { i, digest ->
                appendLine("▸ 第 ${ranges[i].first}-${ranges[i].last} 批：")
                appendLine(digest)
            }
        }.trim()
        if (merged.length > DEEP_READ_MERGED_CAP) {
            merged = merged.take(DEEP_READ_MERGED_CAP) + "\n\n（合并结论过长，已截断；需要细节可用 search_file/read_file 精查）"
        }
        return merged
    }

    private suspend fun runRangeAgent(
        ctx: ToolContext,
        model: ModelConfig,
        fileName: String,
        task: String,
        range: IntRange,
        index: Int,
        total: Int,
    ): String {
        val label = "分段$index/$total"
        val instruction = buildString {
            appendLine("你是文件分段阅读子代理（第 $index/$total 段）。目标文件：「$fileName」。")
            appendLine("只允许使用 read_file 工具，且只读取第 ${range.first}-${range.last} 批" +
                "（用 offset 从 ${range.first} 开始逐批读取；不要读范围之外的批次，不要使用其他工具）。")
            appendLine("任务：$task")
            appendLine("输出：该批次范围内与任务相关的要点与关键原文（注明批次号），不超过 800 字，直接输出；" +
                "范围内没有与任务相关的内容时直接说明。不要寒暄。")
        }
        val outcome = coroutineScope {
            SubAgentRunner(ctx.appContext).run(
                model = model,
                settings = ctx.settings,
                prompt = instruction,
                scope = this,
                allowedTools = listOf(ReadFileTool()),
                maxSteps = DEEP_READ_MAX_STEPS,
                timeoutMs = AGENT_TIMEOUT_MS,
                outputCap = RANGE_DIGEST_CAP,
                sessionId = ctx.sessionId,
            ) { e ->
                if (e is TaskRunEvent.Tool) ctx.emitProgress("$label：调用 ${e.name}", null)
            }
        }
        if (!outcome.ok) return "（本段子代理执行失败：${outcome.error ?: "未知错误"}）"
        if (outcome.text.isBlank()) return "（本段未产出结论）"
        return outcome.text
    }
}
