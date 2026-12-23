package com.joking.jstudio_app.agent.tools

import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import com.joking.jstudio_app.service.StatusService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.IOException

class NovelSearchTool : Tool {

    override val name: String = "novel_search"

    override val timeoutMs: Long = 9_999_000L

    private companion object {
        const val SOURCE_TIMEOUT_MS = 40_000L
    }

    override val description: String =
        "多来源搜索小说（知轩藏书、奇书网、00小说网、80小说网、奇书网 qishuxia），" +
            "返回各来源的候选列表（书名、作者、书籍页链接）。" +
            "用于「找书 / 看小说 / 下载小说」类需求的第一步：搜索后必须先用 ask_user 让用户确认要下载哪一本，" +
            "未经用户确认禁止直接下载；确认后调用 novel_download 下载。" +
            "参数：book_name（书名，必填）、author_name（作者，可选，用于辅助判断哪本最匹配）。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("book_name") {
                put("type", "string")
                put("description", "要搜索的小说书名，例如「一念永恒」")
            }
            putJsonObject("author_name") {
                put("type", "string")
                put("description", "作者名，可选；用于辅助确认同名作品")
            }
        }
        putJsonArray("required") { add(JsonPrimitive("book_name")) }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val bookName = (args["book_name"] as? String)?.trim().orEmpty()
        if (bookName.isEmpty()) return "请提供要搜索的小说书名，例如「一念永恒」。"
        val authorName = (args["author_name"] as? String)?.trim().orEmpty()

        ctx.emitProgress("正在多来源搜索《$bookName》…", null)
        val results: List<Pair<NovelSource, List<NovelCandidate>?>> = coroutineScope {
            NovelSources.ALL.map { src ->
                async {
                    try {
                        src to withTimeoutOrNull(SOURCE_TIMEOUT_MS) { src.search(bookName) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        src to null
                    }
                }
            }.awaitAll()
        }
        ctx.emitProgress("搜索完成", 100)

        val unavailable = results.filter { it.second == null }
        if (unavailable.size == results.size) {
            return "所有小说来源当前都不可用（可能被站点拦截或站点故障）：\n" +
                unavailable.joinToString("\n") { "— ${it.first.name}" } +
                "\n可建议用户稍后再试。"
        }
        val total = results.sumOf { it.second?.size ?: 0 }
        if (total == 0) {
            return "各来源均未找到与《$bookName》相关的小说（部分来源不可用：\n" +
                unavailable.joinToString("\n") { "— ${it.first.name}" } +
                "）。\n可尝试换更准确的书名或关键词重新搜索。"
        }

        val sb = StringBuilder()
        sb.append("《$bookName》搜索结果（共 $total 条，按来源分组）：\n")
        val budget = 8000
        var omitted = false
        for ((src, cands) in results) {
            if (cands == null) continue
            sb.append("\n■ ${src.name}（source=${src.key}，${if (src.wholeBook) "整本 TXT 直下" else "在线逐章爬取"}）\n")
            if (cands.isEmpty()) {
                sb.append("（无匹配）\n")
                continue
            }
            val ranked = cands.sortedByDescending { c ->
                NovelSite.score(NovelSite.Candidate(c.title, c.author, c.url), bookName, authorName)
            }
            for ((i, c) in ranked.withIndex()) {
                if (sb.length > budget) {
                    omitted = true
                    break
                }
                sb.append("${i + 1}. 《${c.title}》 作者：${c.author.ifBlank { "未知" }}\n")
                sb.append("   url=${c.url}\n")
            }
        }
        if (omitted) sb.append("\n（候选较多，超出部分已省略——可用更精确的书名重新搜索）\n")
        if (unavailable.isNotEmpty()) {
            sb.append("\n— 当前不可用的来源 —\n")
            for ((src, _) in unavailable) sb.append("${src.name}\n")
        }
        sb.append("\n下一步：把上面的候选告诉用户，并用 ask_user 让用户确认要下载哪一本" +
            "（候选多于 8 个时优先把最匹配的几本列为选项，用户也可回复书名或序号）；" +
            "确认后调用 novel_download，传入所选候选的 source、url、book_name。" +
            "未经用户确认不要直接下载。")
        return sb.toString()
    }
}

class NovelDownloadTool : Tool {

    override val name: String = "novel_download"

    override val timeoutMs: Long = 9_999_000L

    override val description: String =
        "下载整本小说为 TXT 并保存到 ximora/download 目录（需先 novel_search 并经 ask_user 用户确认后调用）。" +
            "参数：source（来源 key，来自 novel_search 结果的候选，如 zxcs/00shu）、" +
            "url（该候选的书籍页链接）、book_name（书名）、author（作者，可选）、" +
            "threads（可选，1-1024：逐章来源的下载并发线程数；省略时使用默认 128，" +
            "整本直下来源（搜索结果已标注）不适用该参数）。" +
            "下载可能耗时数分钟到数十分钟，进度会实时显示在对话与通知栏。" +
            "结果会报告成功/失败章节数：若失败很多或整体报错（常见于站点限流），可调低 threads（如 8）重试一次。" +
            "本工具由你直接联网抓取指定书籍页，不受「不能查看网页链接」限制（仅限搜索结果返回的候选链接）。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("source") {
                put("type", "string")
                put("description", "数据来源 key，来自 novel_search 结果（候选所在分组的 source 字段）")
            }
            putJsonObject("url") {
                put("type", "string")
                put("description", "要下载的书籍页链接，来自 novel_search 结果中该候选的 url")
            }
            putJsonObject("book_name") {
                put("type", "string")
                put("description", "书名（用作保存的文件名）")
            }
            putJsonObject("author") {
                put("type", "string")
                put("description", "作者名，可选")
            }
            putJsonObject("threads") {
                put("type", "integer")
                put("description", "可选。逐章来源的下载并发线程数（1-1024，默认 128）。" +
                    "下载出错（如站点限流导致章节大量失败）时可调低后重试，如 8")
            }
        }
        putJsonArray("required") {
            add(JsonPrimitive("source"))
            add(JsonPrimitive("url"))
            add(JsonPrimitive("book_name"))
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val source = NovelSources.byKey(args["source"] as? String)
            ?: return "未知的数据来源。请传 novel_search 结果中候选分组的 source（zxcs/qishude/00shu/80txt/qishuxia）。"
        val url = (args["url"] as? String)?.trim().orEmpty()
        if (url.isEmpty()) return "请传入 novel_search 结果中该候选的 url（书籍页链接）。"
        source.validateBookUrl(url)?.let { return it }
        val bookName = (args["book_name"] as? String)?.trim().takeUnless { it.isNullOrEmpty() } ?: "小说"
        val author = (args["author"] as? String)?.trim().orEmpty()
        val authorName = author.ifBlank { "未知" }

        val explicit = (args["threads"] as? Number)?.toInt()
            ?: (args["threads"] as? String)?.trim()?.toIntOrNull()
        val threads = explicit?.coerceIn(NovelThreads.MIN, NovelThreads.MAX)
            ?: NovelThreads.adaptive(ctx.appContext)

        val writer = NovelFileWriter.open(ctx.appContext, bookName)
        var finish = NovelFileWriter.Finish(null, null)
        try {
            StatusService.start(ctx.appContext)
            StatusService.setDownloadTitle(bookName)
            StatusService.setDownload("开始下载《$bookName》…", 0)
            var lastEmitDone = -1
            val outcome = source.download(
                bookUrl = url,
                writer = writer,
                threads = threads,
                ctx = ctx,
                onProgress = { done, total ->
                    if (done % 10 == 0 || done == total || done - lastEmitDone >= 30) {
                        lastEmitDone = done
                        val msg = when {
                            source.wholeBook -> "正在下载整本 TXT…"
                            total > 0 -> "已下载 $done/$total 章"
                            else -> "已下载 $done 章"
                        }
                        val pct = if (total > 0) (done * 100 / total).coerceIn(0, 100) else null
                        ctx.emitProgress(msg, pct)
                        StatusService.setDownload(msg, pct)
                    }
                },
                onSkipped = { title ->
                    ctx.emitProgress("「$title」获取失败，已跳过", null)
                },
            )
            if (outcome.saved == 0) {
                val skippedNote = if (outcome.skipped.isNotEmpty()) "（${outcome.skipped.size} 章全部获取失败）" else ""
                throw IOException(
                    "《$bookName》下载失败：未获取到任何内容$skippedNote。" +
                        if (source.wholeBook) "" else "若怀疑站点限流（当前 $threads 线程），可调低 threads（如 8）后重试。",
                )
            }
            finish = writer.finish()
            val sb = StringBuilder()
            sb.append("《$bookName》（作者：$authorName）下载完成\n")
            sb.append("来源：${source.name}（$url）\n")
            if (source.wholeBook) {
                sb.append("整本 TXT 直下完成，大小：${writer.sizeKb()} KB\n")
            } else {
                sb.append("章节：${outcome.saved}/${outcome.total} 章，大小：${writer.sizeKb()} KB\n")
                if (outcome.skipped.isNotEmpty()) {
                    sb.append("其中 ${outcome.skipped.size} 章获取失败已跳过：")
                    sb.append(outcome.skipped.take(5).joinToString("、"))
                    if (outcome.skipped.size > 5) sb.append(" 等")
                    sb.append("\n")
                    sb.append("如失败较多（常见于站点限流），可调低 threads（如 8）重新下载补齐。\n")
                }
            }
            sb.append("已保存到 ${finish.path?.let { java.io.File(it).parent } ?: "下载目录"}。告知用户文件位置即可，不要把本段话原样复述。")
            if (finish.uri != null) sb.append("\nFILE_URI=${finish.uri}")
            if (finish.path != null) sb.append("\nFILE_PATH=${finish.path}")
            sb.append("\nFILE_NAME=${writer.fileName}")
            return sb.toString()
        } finally {
            try {
                finish = writer.finish()
            } catch (e: Exception) {
            }
            StatusService.setDownload(null, null)
        }
    }
}
