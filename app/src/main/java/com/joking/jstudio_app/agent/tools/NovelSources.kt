package com.joking.jstudio_app.agent.tools

import com.joking.jstudio_app.agent.ToolContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.io.IOException
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Base64


data class NovelCandidate(
    val title: String,
    val author: String,
    val url: String,
    val sourceKey: String,
    val sourceName: String,
    val wholeBook: Boolean,
)

data class NovelDownloadOutcome(
    val total: Int,
    val saved: Int,
    val skipped: List<String> = emptyList(),
)

class SourceUnavailable(message: String) : IOException(message)

internal interface NovelSource {
    val key: String
    val name: String
    val wholeBook: Boolean get() = false
    val hosts: Set<String>

    suspend fun search(keyword: String): List<NovelCandidate>

    suspend fun download(
        bookUrl: String,
        writer: NovelTextWriter,
        threads: Int,
        ctx: ToolContext,
        onProgress: (done: Int, total: Int) -> Unit,
        onSkipped: (title: String) -> Unit,
    ): NovelDownloadOutcome
}

internal object NovelSources {
    val ALL: List<NovelSource> = listOf(
        ZxcsSource(),
        QishuDeSource(),
        Shu00Source(),
        B80Source(),
        QishuxiaSource(),
    )

    fun byKey(key: String?): NovelSource? = key?.trim()?.takeIf { it.isNotEmpty() }
        ?.let { k -> ALL.firstOrNull { it.key == k } }
}

internal fun NovelSource.validateBookUrl(url: String): String? {
    val uri = try {
        java.net.URI(url.trim())
    } catch (e: Exception) {
        return "链接格式不合法，请使用 novel_search 返回的候选 url。"
    }
    if (!uri.scheme.equals("https", ignoreCase = true)) {
        return "只允许 https 链接，请使用 novel_search 返回的候选 url。"
    }
    if (uri.port != -1 && uri.port != 443) return "不允许的链接端口：${uri.port}。"
    val host = uri.host?.lowercase() ?: return "链接缺少主机名，请使用 novel_search 返回的候选 url。"
    if (host !in hosts) {
        return "该链接不属于「$name」，只允许使用 novel_search 返回的候选链接。"
    }
    return null
}


private fun encUtf8(s: String): String = URLEncoder.encode(s, "UTF-8")

private fun encGbk(s: String): String = URLEncoder.encode(s, "GBK")

private fun absUrl(base: String, href: String): String =
    if (href.startsWith("http")) href else base.trimEnd('/') + "/" + href.removePrefix("/")

internal fun decodeNovelText(data: ByteArray): String? {
    var body = data
    if (data.size >= 3 && data[0] == 0xEF.toByte() && data[1] == 0xBB.toByte() && data[2] == 0xBF.toByte()) {
        body = data.copyOfRange(3, data.size)
        return strictDecode(body, "UTF-8")
    }
    strictDecode(body, "UTF-8")?.let { return it }
    return strictDecode(body, "GB18030")
}

private fun strictDecode(data: ByteArray, charsetName: String): String? = try {
    Charset.forName(charsetName).newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(data))
        .toString()
} catch (e: Exception) {
    null
}


internal fun intToChinese(num: Int): String {
    val nums = arrayOf("零", "一", "二", "三", "四", "五", "六", "七", "八", "九")
    if (num == 0) return nums[0]
    if (num < 0) return num.toString()
    val units = arrayOf("", "十", "百", "千", "万", "十", "百", "千", "亿", "十", "百", "千")
    val digits = num.toString().map { it - '0' }
    val sb = StringBuilder()
    var zeroPending = false
    for (i in digits.indices) {
        val digit = digits[i]
        val pos = digits.size - 1 - i
        if (digit == 0) {
            if (sb.isNotEmpty()) zeroPending = true
            continue
        }
        if (zeroPending) {
            sb.append(nums[0])
            zeroPending = false
        }
        if (!(digit == 1 && pos % 4 == 1 && sb.isEmpty())) sb.append(nums[digit])
        sb.append(units.getOrElse(pos) { "" })
    }
    return sb.toString()
}

private val TITLE_NUM_RE = Regex("^\\s*第[零一二三四五六七八九十百千万两\\d]+[章节回部分卷集篇]")

internal fun processTitle(rawTitle: String, chapterNum: Int): String {
    val t = rawTitle.trim()
    return if (TITLE_NUM_RE.containsMatchIn(t)) t else "第${intToChinese(chapterNum)}章 $t"
}


internal class ZxcsSource : NovelSource {
    override val key = "zxcs"
    override val name = "知轩藏书 zxcs.zip"
    override val wholeBook = true
    override val hosts = setOf("zxcs.zip", "www.zxcs.zip")
    private val BASE = "https://zxcs.zip"
    private val session = NovelSite.Session()
    private val BOOK_RE = Regex("《([^》]+)》(?:（[^）]*）)?\\s*作者：(\\S+)")

    override suspend fun search(keyword: String): List<NovelCandidate> {
        val soup = session.fetchSoup("$BASE/search?q=${encUtf8(keyword)}")
            ?: throw SourceUnavailable("搜索页请求失败")
        val out = ArrayList<NovelCandidate>()
        for (a in soup.select("a")) {
            val href = a.attr("href")
            if (!href.contains("/book/")) continue
            val m = BOOK_RE.find(a.text().trim()) ?: continue
            out += NovelCandidate(
                title = m.groupValues[1].trim(),
                author = m.groupValues[2].trim(),
                url = absUrl(BASE, href),
                sourceKey = key,
                sourceName = name,
                wholeBook = true,
            )
        }
        return out
    }

    override suspend fun download(
        bookUrl: String,
        writer: NovelTextWriter,
        threads: Int,
        ctx: ToolContext,
        onProgress: (Int, Int) -> Unit,
        onSkipped: (String) -> Unit,
    ): NovelDownloadOutcome {
        ctx.emitProgress("正在打开书籍页…", null)
        val soup = session.fetchSoup(bookUrl) ?: throw IOException("书籍页请求失败")
        val dl = soup.selectFirst("a[href\$=.txt]")
            ?: throw IOException("书籍页未找到 TXT 下载链接")
        ctx.emitProgress("开始下载整本 TXT…", null)
        val data = session.fetchBytes(
            url = absUrl(BASE, dl.attr("href")),
            headers = mapOf("Referer" to bookUrl),
            timeoutMs = 180_000,
        )
        if (data.size < 10240) throw IOException("下载内容过小（${data.size} 字节），视为失败")
        val text = decodeNovelText(data) ?: throw IOException("无法识别 TXT 编码")
        writer.append(text)
        onProgress(1, 1)
        return NovelDownloadOutcome(total = 1, saved = 1)
    }
}


internal class QishuDeSource : NovelSource {
    override val key = "qishude"
    override val name = "奇书网 qishu.de"
    override val wholeBook = true
    override val hosts = setOf("www.qishu.de", "qishu.de")
    private val BASE = "https://www.qishu.de"
    private val session = NovelSite.Session()
    private val ROW_AUTHOR_RE = Regex("作者：(\\S+)")

    override suspend fun search(keyword: String): List<NovelCandidate> {
        val body = "show=title%2Csmalltext%2Cwriter&tbname=txt&tempid=1" +
            "&keyboard=${encGbk(keyword)}" +
            "&Submit22=${encGbk("搜 索")}"
        val resp = try {
            session.request(
                "$BASE/e/search/index.php",
                method = "POST",
                body = body,
                charsetOverride = "gb18030",
                headers = mapOf("Referer" to "$BASE/"),
                timeoutMs = 30000,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw SourceUnavailable("搜索请求失败：${e.message}")
        }
        if (resp.code != 200) throw SourceUnavailable("搜索请求 HTTP ${resp.code}")
        val soup = Jsoup.parse(resp.body)
        val pageText = soup.text()
        if (pageText.contains("搜索时间间隔") || pageText.contains("间隔时间")) {
            throw SourceUnavailable("站点限制搜索间隔（约 10 秒），请稍后再试")
        }
        if (pageText.contains("没有找到") || pageText.contains("没有搜索到")) return emptyList()
        val out = ArrayList<NovelCandidate>()
        for (li in soup.select("li")) {
            val a = li.selectFirst("a[href~=/Shtml/\\d+\\.html\$]") ?: continue
            val raw = a.text().trim()
            val title = Regex("《([^》]+)》").find(raw)?.groupValues?.get(1)?.trim()
                ?: raw.trim('《', '》').trim()
            if (title.isEmpty()) continue
            val author = ROW_AUTHOR_RE.find(li.text())?.groupValues?.get(1)?.trim() ?: ""
            out += NovelCandidate(title, author, absUrl(BASE, a.attr("href")), key, name, true)
        }
        return out
    }

    override suspend fun download(
        bookUrl: String,
        writer: NovelTextWriter,
        threads: Int,
        ctx: ToolContext,
        onProgress: (Int, Int) -> Unit,
        onSkipped: (String) -> Unit,
    ): NovelDownloadOutcome {
        ctx.emitProgress("正在打开书籍页…", null)
        val soup = session.fetchSoup(bookUrl, charsetOverride = "gb18030")
            ?: throw IOException("书籍页请求失败")
        val dl = soup.selectFirst("a[href~=(?i)/d/txt/.*\\.txt]")
            ?: soup.selectFirst("a[href~=(?i)\\.txt\$]")
            ?: throw IOException("书籍页未找到 TXT 下载链接")
        ctx.emitProgress("开始下载整本 TXT…", null)
        val data = session.fetchBytes(
            url = dl.absUrl("href").ifEmpty { absUrl(BASE, dl.attr("href")) },
            headers = mapOf("Referer" to bookUrl),
            timeoutMs = 300_000,
        )
        if (data.size < 10240) throw IOException("下载内容过小（${data.size} 字节），视为失败")
        val text = decodeNovelText(data) ?: throw IOException("无法识别 TXT 编码")
        writer.append(text)
        onProgress(1, 1)
        return NovelDownloadOutcome(total = 1, saved = 1)
    }
}


internal class Shu00Source : NovelSource {
    override val key = "00shu"
    override val name = "00小说网 00shu.info"
    override val hosts = setOf("www.00shu.info", "00shu.info")
    private val BASE = "https://www.00shu.info"
    private val session = NovelSite.Session()
    private val AD_RE = Regex("00shu\\.info|最新网址|一秒记住|本章未完|请记住本站", RegexOption.IGNORE_CASE)

    override suspend fun search(keyword: String): List<NovelCandidate> {
        val soup = session.fetchSoup("$BASE/modules/article/search.php?q=${encUtf8(keyword)}")
            ?: throw SourceUnavailable("搜索页请求失败")
        val out = ArrayList<NovelCandidate>()
        for (row in soup.select("table.grid tr#nr")) {
            val a = row.selectFirst("td.odd a") ?: continue
            val href = a.attr("href")
            if (href.isEmpty()) continue
            val tds = row.select("td.odd")
            val author = if (tds.size > 1) tds[1].text().trim() else ""
            out += NovelCandidate(a.text().trim(), author, absUrl(BASE, href), key, name, false)
        }
        return out
    }

    private suspend fun catalog(bookUrl: String, ctx: ToolContext): List<Pair<String, String>> {
        val soup = session.fetchSoup(bookUrl) ?: throw IOException("目录页请求失败")
        val container = soup.selectFirst("div#list") ?: return emptyList()
        var dds: List<Element> = container.select("dd")
        if (container.select("dt").isNotEmpty()) {
            var inMain = false
            val mainDds = ArrayList<Element>()
            for (el in container.select("dt,dd")) {
                if (el.tagName() == "dt") {
                    inMain = el.text().contains("正文")
                    continue
                }
                if (inMain) mainDds.add(el)
            }
            if (mainDds.isNotEmpty()) dds = mainDds
        }
        val out = ArrayList<Pair<String, String>>()
        val seen = HashSet<String>()
        for (dd in dds) {
            ctx.checkCancelled()
            val a = dd.selectFirst("a") ?: continue
            val href = a.attr("href")
            if (href.isEmpty()) continue
            val url = absUrl(BASE, href)
            if (!seen.add(url)) continue
            out += a.text().trim() to url
        }
        return out
    }

    private suspend fun fetchChapter(title: String, url: String): Pair<String, String> {
        val soup = session.fetchSoup(url) ?: return title to ""
        val h1 = soup.selectFirst("div.bookname h1")
        val contentTag = soup.selectFirst("div#content") ?: return title to ""
        for (tip in contentTag.select("div#content_tip")) tip.remove()
        val lines = NovelSite.htmlToText(contentTag)
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() && !AD_RE.containsMatchIn(it) }
        return (h1?.text()?.trim()?.takeIf { it.isNotEmpty() } ?: title) to lines.joinToString("\n")
    }

    override suspend fun download(
        bookUrl: String,
        writer: NovelTextWriter,
        threads: Int,
        ctx: ToolContext,
        onProgress: (Int, Int) -> Unit,
        onSkipped: (String) -> Unit,
    ): NovelDownloadOutcome {
        ctx.emitProgress("正在收集章节目录…", null)
        val chapters = catalog(bookUrl, ctx)
        if (chapters.isEmpty()) throw IOException("未收集到任何章节")
        return downloadChaptersBatched(chapters, threads, writer, ctx, onProgress, onSkipped) { _, t, u ->
            fetchChapter(t, u)
        }
    }
}


internal class B80Source : NovelSource {
    override val key = "80txt"
    override val name = "80小说网 80txt.net"
    override val hosts = setOf("www.80txt.net", "80txt.net")
    private val BASE = "https://www.80txt.net"
    private val session = NovelSite.Session()
    private val NAV = setOf(
        "下一页", "上一页", "书页", "目录", "章节目录", "开始阅读",
        "加入书签", "推荐本书", "记录", "上一章", "下一章",
    )
    private val AD_LINES = setOf(
        "本章未完，点击下一页继续阅读", "上一章", "下一章", "书页",
        "目录", "下一页", "上一页", "继续阅读",
    )
    private val B64_RE = Regex("document\\.writeln\\(\\s*[\\w\$]+\\.[\\w\$]+\\(\\s*'([A-Za-z0-9+/=]{16,})'\\s*\\)\\s*\\)")
    private val CATALOG_PAGE_RE = Regex("^ml\\d+\\.html$")
    private val BOOK_LINK_RE = Regex("/html/[a-z0-9]+\\.html$")

    override suspend fun search(keyword: String): List<NovelCandidate> {
        try {
            session.request("$BASE/", timeoutMs = 8000)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
        }
        var text: String? = null
        for (i in 0 until 2) {
            try {
                val resp = session.request(
                    "$BASE/search.html",
                    method = "POST",
                    body = "s=${encUtf8(keyword)}",
                    timeoutMs = 12_000,
                    attempt = i,
                )
                if (resp.code == 200) {
                    text = resp.body
                    break
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
            }
            delay(1000)
        }
        val body = text ?: throw SourceUnavailable("搜索页请求失败")
        val soup = Jsoup.parse(body)
        val out = ArrayList<NovelCandidate>()
        val seen = HashSet<String>()
        for (a in soup.select("a")) {
            val href = a.attr("href")
            val t = a.text().trim()
            if (t.isEmpty() || t in NAV || !href.contains("/html/")) continue
            if (!BOOK_LINK_RE.containsMatchIn(href)) continue
            if (!seen.add(href)) continue
            out += NovelCandidate(t, "", absUrl(BASE, href), key, name, false)
        }
        return out
    }

    private suspend fun catalog(bookId: String, ctx: ToolContext): List<Pair<String, String>> {
        val chapters = ArrayList<Pair<String, String>>()
        val seen = HashSet<String>()
        var pageUrl = "$BASE/html/$bookId/ml1.html"
        var pageNo = 1
        for (ignored in 0 until 500) {
            ctx.checkCancelled()
            val soup = session.fetchSoup(pageUrl) ?: break
            var added = 0
            var nextPage: String? = null
            val curSeg = pageUrl.substringAfterLast('/')
            for (a in soup.select("a")) {
                val href = a.attr("href")
                if (!href.contains("/$bookId/")) continue
                val seg = href.substringAfterLast('/')
                if (CATALOG_PAGE_RE.matches(seg)) {
                    if (a.text().trim() == "下一页" && seg != curSeg) nextPage = absUrl(BASE, href)
                    continue
                }
                val text = a.text().trim()
                if (text.isEmpty() || text in NAV) continue
                val url = absUrl(BASE, href)
                if (seen.add(url)) {
                    chapters += text to url
                    added++
                }
            }
            ctx.emitProgress("目录第 $pageNo 页：+${added} 章（累计 ${chapters.size}）", null)
            if (nextPage == null || nextPage == pageUrl) break
            pageUrl = nextPage
            pageNo++
        }
        return chapters
    }

    private fun cleanLines(text: String): List<String> = text.split("\n")
        .map { it.trim() }
        .filter { ln ->
            ln.isNotEmpty() && ln !in AD_LINES &&
                !ln.contains("80txt") && !ln.contains("80小说网") &&
                !ln.contains("内容正在更新") && !ln.contains("三秒记住本站") && !ln.contains("免费提供")
        }

    private fun pageContent(soup: Document): String {
        val c = soup.selectFirst("#content") ?: return ""
        val decoded = ArrayList<String>()
        for (sc in c.select("script")) {
            val js = sc.data()
            if (js.isEmpty()) continue
            for (m in B64_RE.findAll(js)) {
                try {
                    val html = String(Base64.getMimeDecoder().decode(m.groupValues[1]), Charsets.UTF_8)
                    decoded += Regex("</?p[^>]*>").replace(html, "\n")
                } catch (e: Exception) {
                }
            }
        }
        val decLines = cleanLines(decoded.joinToString("\n"))
        val statLines = cleanLines(NovelSite.htmlToText(c))
        val useDecoded = decLines.joinToString("").length >= statLines.joinToString("").length
        return (if (useDecoded) decLines else statLines).joinToString("\n")
    }

    private suspend fun chapterContent(firstUrl: String, bookId: String, pauseMs: Long): Pair<String, String> {
        val parts = ArrayList<String>()
        val seen = HashSet<String>()
        var firstTitle: String? = null
        var emptyRun = 0
        var url: String? = firstUrl
        while (url != null && !seen.contains(url) && parts.size < 60) {
            seen.add(url)
            val soup = session.fetchSoup(url) ?: break
            if (firstTitle == null) firstTitle = soup.selectFirst("h1")?.text()?.trim()
            val content = pageContent(soup)
            if (content.isNotEmpty()) {
                parts += content
                emptyRun = 0
            } else {
                emptyRun++
                if (emptyRun >= 3) break
            }
            var next: String? = null
            for (a in soup.select("a")) {
                if (a.text().trim() == "下一页" && a.hasAttr("href")) {
                    val h = a.attr("href")
                    if (h.contains("/$bookId/")) next = absUrl(BASE, h)
                    break
                }
            }
            url = next?.takeIf { it != firstUrl }
            delay(pauseMs)
        }
        return (firstTitle?.takeIf { it.isNotEmpty() } ?: "未命名章节") to parts.joinToString("\n")
    }

    override suspend fun download(
        bookUrl: String,
        writer: NovelTextWriter,
        threads: Int,
        ctx: ToolContext,
        onProgress: (Int, Int) -> Unit,
        onSkipped: (String) -> Unit,
    ): NovelDownloadOutcome {
        val m = Regex("/html/([a-z0-9]+)\\.html").find(bookUrl)
            ?: throw IOException("书籍链接格式异常")
        ctx.emitProgress("正在收集章节目录…", null)
        val chapters = catalog(m.groupValues[1], ctx)
        if (chapters.isEmpty()) throw IOException("未收集到任何章节")
        val pause = if (threads <= 1) 300L else if (threads <= 4) 150L else 50L
        return downloadChaptersBatched(chapters, threads, writer, ctx, onProgress, onSkipped) { _, _, u ->
            chapterContent(u, m.groupValues[1], pause)
        }
    }
}


internal class QishuxiaSource : NovelSource {
    override val key = "qishuxia"
    override val name = "奇书网 qishuxia.com"
    override val hosts = setOf("www.qishuxia.com", "qishuxia.com")
    private val BASE = "https://www.qishuxia.com"
    private val session = NovelSite.Session()

    private suspend fun warm() {
        try {
            session.request("$BASE/", timeoutMs = 25000)
            delay(500)
            session.request("$BASE/", timeoutMs = 25000)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
        }
    }

    override suspend fun search(keyword: String): List<NovelCandidate> {
        warm()
        val url = "$BASE/modules/article/search.php?searchkey=${encGbk(keyword)}&searchtype=all"
        var soup = session.fetchSoup(url, charsetOverride = "gbk")
            ?: throw SourceUnavailable("搜索页请求失败")
        var body = soup.text().trim()
        if (body.contains("出现错误")) {
            if (body.contains("间隔时间")) {
                delay(31_000)
                soup = session.fetchSoup(url, charsetOverride = "gbk")
                    ?: throw SourceUnavailable("搜索页请求失败")
                body = soup.text().trim()
            }
            if (body.contains("出现错误")) {
                val reason = body.replace("出现错误", "").trim().take(60)
                throw SourceUnavailable("站点搜索模块故障：$reason")
            }
        }
        val out = ArrayList<NovelCandidate>()
        for (row in soup.select("table.grid tr")) {
            val a = row.selectFirst("td a") ?: continue
            val href = a.attr("href")
            val title = a.text().trim()
            if (href.isEmpty() || title.isEmpty()) continue
            val tds = row.select("td")
            val author = if (tds.size > 2) tds[2].text().trim() else ""
            out += NovelCandidate(title, author, absUrl(BASE, href), key, name, false)
        }
        if (out.isEmpty()) {
            for (a in soup.select("a")) {
                val href = a.attr("href")
                val title = a.text().trim()
                if (href.contains("/book/") && title.isNotEmpty()) {
                    out += NovelCandidate(title, "", absUrl(BASE, href), key, name, false)
                }
            }
        }
        return out
    }

    override suspend fun download(
        bookUrl: String,
        writer: NovelTextWriter,
        threads: Int,
        ctx: ToolContext,
        onProgress: (Int, Int) -> Unit,
        onSkipped: (String) -> Unit,
    ): NovelDownloadOutcome {
        ctx.emitProgress("正在打开书籍页…", null)
        val soup = session.fetchSoup(bookUrl, charsetOverride = "gbk")
            ?: throw IOException("书籍页请求失败")
        val first = soup.selectFirst("div#list dd a")?.attr("href")?.takeIf { it.isNotEmpty() }
            ?: throw IOException("未找到章节目录（div#list）")
        var url: String? = absUrl(BASE, first)
        var num = 0
        var saved = 0
        while (url != null) {
            ctx.checkCancelled()
            val ch = session.fetchSoup(url, charsetOverride = "gbk")
                ?: throw IOException("章节页获取失败，已保存前 $saved 章")
            val rawTitle = ch.selectFirst("div.bookname h1")?.text()?.trim()?.takeIf { it.isNotEmpty() }
                ?: "无标题"
            val contentTag = ch.selectFirst("div#content")
            if (contentTag != null) {
                for (tip in contentTag.select("div#content_tip")) tip.remove()
                val content = NovelSite.htmlToText(contentTag)
                if (content.isNotBlank()) {
                    num++
                    writer.append(processTitle(rawTitle, num) + "\n\n" + content + "\n\n")
                    saved++
                    onProgress(num, 0)
                    delay(300)
                }
            }
            val nxt = ch.select("a").firstOrNull { it.text().trim() == "下一章" }
            url = nxt?.attr("href")?.takeIf { it.isNotEmpty() }?.let { absUrl(BASE, it) }
        }
        return NovelDownloadOutcome(total = num, saved = saved)
    }
}


internal suspend fun downloadChaptersBatched(
    chapters: List<Pair<String, String>>,
    threads: Int,
    writer: NovelTextWriter,
    ctx: ToolContext,
    onProgress: (Int, Int) -> Unit,
    onSkipped: (String) -> Unit,
    fetch: suspend (index: Int, title: String, url: String) -> Pair<String, String>,
): NovelDownloadOutcome = coroutineScope {
    val total = chapters.size
    var saved = 0
    val skipped = ArrayList<String>()
    val workers = threads.coerceIn(NovelThreads.MIN, NovelThreads.MAX)
    var idx = 0
    while (idx < total) {
        ctx.checkCancelled()
        val end = minOf(idx + workers, total)
        val results = (idx until end).map { i ->
            async {
                val (t, u) = chapters[i]
                try {
                    fetch(i + 1, t, u)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    t to ""
                }
            }
        }.awaitAll()
        for ((off, pair) in results.withIndex()) {
            val i = idx + off + 1
            val (title, content) = pair
            if (content.isNotBlank()) {
                writer.append(processTitle(title, i) + "\n\n" + content + "\n\n")
                saved++
            } else {
                skipped += title
                onSkipped(title)
            }
            onProgress(i, total)
        }
        idx = end
    }
    NovelDownloadOutcome(total = total, saved = saved, skipped = skipped)
}
