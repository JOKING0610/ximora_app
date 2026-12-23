package com.joking.jstudio_app.agent.tools

import com.joking.jstudio_app.agent.ToolContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Connection
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import java.io.IOException
import java.nio.charset.Charset
import java.util.concurrent.TimeUnit

private val novelDownloadClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
}

data class JsResponse(
    val url: String,
    val code: Int,
    val body: String,
    val headers: Map<String, String> = emptyMap(),
    val cookies: Map<String, String> = emptyMap(),
)

object NovelSite {

    const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36"

    const val MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"

    private const val MAX_HTML = 2 * 1024 * 1024
    const val CHAPTERS_TOP = 3

    data class Candidate(
        val title: String,
        val author: String,
        val url: String,
        val chapters: Int = 0,
        val sourceName: String = "",
        val intro: String = "",
    )

    data class ChapterLink(val index: Int, val url: String, val title: String)

    data class ChapterContent(val title: String, val content: String)

    class Session {
        private val jar = java.util.concurrent.ConcurrentHashMap<String, String>()

        fun request(
            url: String,
            method: String = "GET",
            body: String? = null,
            charsetOverride: String? = null,
            headers: Map<String, String> = emptyMap(),
            timeoutMs: Int = 25000,
            attempt: Int = 0,
        ): JsResponse {
            val resp = requestBlocking(url, method, body, charsetOverride, headers, timeoutMs, attempt, cookies = jar.toMap())
            jar.putAll(resp.cookies)
            return resp
        }

        suspend fun fetchSoup(
            url: String,
            charsetOverride: String? = null,
            method: String = "GET",
            body: String? = null,
            headers: Map<String, String> = emptyMap(),
            timeoutMs: Int = 25000,
            tries: Int = 3,
            pauseMs: Long = 1000L,
        ): org.jsoup.nodes.Document? {
            for (i in 0 until tries) {
                try {
                    return org.jsoup.Jsoup.parse(
                        request(url, method, body, charsetOverride, headers, timeoutMs, i).body,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                }
                delay(pauseMs)
            }
            return null
        }

        suspend fun fetchBytes(
            url: String,
            headers: Map<String, String> = emptyMap(),
            timeoutMs: Int = 180_000,
            tries: Int = 3,
            pauseMs: Long = 1500L,
        ): ByteArray = withContext(Dispatchers.IO) {
            var last: Exception? = null
            val cookieHeader = if (jar.isEmpty()) {
                ""
            } else {
                jar.entries.joinToString("; ") { "${it.key}=${it.value}" }
            }
            val client = novelDownloadClient.newBuilder()
                .readTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
                .build()
            for (i in 0 until tries) {
                try {
                    val builder = Request.Builder()
                        .url(url)
                        .header("User-Agent", if (i == 0) UA else MOBILE_UA)
                        .header(
                            "Accept",
                            "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
                        )
                        .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
                    if (cookieHeader.isNotEmpty()) builder.header("Cookie", cookieHeader)
                    for ((k, v) in headers) {
                        if (k.isNotBlank() && v.isNotBlank()) builder.header(k, v)
                    }
                    client.newCall(builder.build()).execute().use { resp ->
                        if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                        return@withContext resp.body?.bytes() ?: ByteArray(0)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    last = e
                }
                if (i < tries - 1) delay(pauseMs * (i + 1))
            }
            throw last ?: IOException("整本下载失败")
        }
    }

    suspend fun fetchHtml(url: String, ctx: ToolContext): String = fetch(url, ctx)

    suspend fun fetch(
        url: String,
        ctx: ToolContext?,
        method: String = "GET",
        body: String? = null,
        charsetOverride: String? = null,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Int = 25000,
    ): String = withContext(Dispatchers.IO) {
        var lastErr: Exception? = null
        for (attempt in 0 until 3) {
            if (attempt > 0) delay(400L * attempt)
            ctx?.checkCancelled()
            try {
                return@withContext requestBlocking(
                    url = url,
                    method = method,
                    body = body,
                    charsetOverride = charsetOverride,
                    headers = headers,
                    timeoutMs = timeoutMs,
                    attempt = attempt,
                ).body
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastErr = e
            }
        }
        throw lastErr ?: IOException("抓取页面失败")
    }

    fun requestBlocking(
        url: String,
        method: String = "GET",
        body: String? = null,
        charsetOverride: String? = null,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Int = 25000,
        attempt: Int = 0,
        followRedirects: Boolean = true,
        cookies: Map<String, String> = emptyMap(),
    ): JsResponse {
        var conn = Jsoup.connect(url)
            .userAgent(if (attempt == 0) UA else MOBILE_UA)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
            .header("Accept-Encoding", "gzip, deflate")
            .timeout(timeoutMs)
            .ignoreContentType(true)
            .maxBodySize(0)
            .followRedirects(followRedirects)
        if (cookies.isNotEmpty()) conn = conn.cookies(cookies)
        for ((k, v) in headers) {
            if (k.isNotBlank() && v.isNotBlank()) conn = conn.header(k, v)
        }
        if (method.equals("POST", ignoreCase = true)) {
            conn = conn.method(Connection.Method.POST).requestBody(body ?: "")
            if (headers.keys.none { it.equals("Content-Type", ignoreCase = true) }) {
                conn = conn.header("Content-Type", "application/x-www-form-urlencoded")
            }
        }
        val resp = conn.execute()
        val raw = resp.bodyAsBytes()
        val bytes = if (raw.size > MAX_HTML) raw.copyOf(MAX_HTML) else raw
        val charset = when {
            !charsetOverride.isNullOrBlank() -> charsetOverride
            else -> {
                val declared = resp.charset()?.uppercase() ?: ""
                when {
                    declared.contains("GB") -> "GBK"
                    declared.contains("BIG5") -> "Big5"
                    declared.isNotBlank() -> "UTF-8"
                    else -> sniffCharset(bytes)
                }
            }
        }
        val text = try {
            String(bytes, Charset.forName(charset))
        } catch (e: Exception) {
            String(bytes, Charsets.UTF_8)
        }
        return JsResponse(
            url = resp.url().toString(),
            code = resp.statusCode(),
            body = text,
            headers = resp.headers().entries.associate { it.key to it.value },
            cookies = resp.cookies(),
        )
    }

    private fun sniffCharset(bytes: ByteArray): String {
        val head = String(bytes, 0, minOf(bytes.size, 4096), Charsets.ISO_8859_1)
        val name = Regex("charset\\s*=\\s*[\"']?([A-Za-z0-9_\\-]+)", RegexOption.IGNORE_CASE)
            .find(head)?.groupValues?.getOrNull(1)?.uppercase().orEmpty()
        return when {
            name.contains("GB") -> "GBK"
            name.contains("BIG5") -> "Big5"
            else -> "UTF-8"
        }
    }

    fun cleanNovelText(text: String): String {
        if (text.isBlank()) return ""
        val noise = listOf(
            "最新网址", "请记住本站", "记住本站", "无弹窗", "手机用户请浏览", "手机版浏览", "手机阅读",
            "本章未完", "点击下一页", "加入书签", "投推荐票", "天才一秒记住", "请收藏本站", "免费阅读",
            "最快更新", "如果您觉得", "章节错误", "内容严重缺失", "首发", "笔趣阁", "看书网", "全文阅读",
            "亲，本章", "推荐票", "月票",
        )
        val urlLine = Regex("^(https?://|www\\.|m\\.)\\S+$", RegexOption.IGNORE_CASE)
        val lines = text.lines()
            .map { it.trim() }
            .filter { line ->
                line.length > 1 && !urlLine.matches(line) && noise.none { line.contains(it) }
            }
        return lines.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()
    }

    fun score(c: Candidate, query: String, author: String): Double {
        val t = c.title.lowercase().replace(Regex("\\s+"), "")
        val q = query.lowercase().replace(Regex("\\s+"), "")
        var s = similarity(query, c.title)
        if (t == q) s += 10.0
        else if (t.contains(q) || q.contains(t)) s += 5.0
        if (author.isNotBlank() && c.author.isNotBlank() && similarity(author, c.author) > 0.5) s += 0.3
        return s
    }

    fun similarity(a: String, b: String): Double {
        fun norm(s: String) = s.lowercase().replace(Regex("\\s+"), "")
        val x = norm(a)
        val y = norm(b)
        if (x.isEmpty() || y.isEmpty()) return 0.0
        if (x == y) return 1.0
        fun bigrams(s: String): Set<String> {
            val set = HashSet<String>()
            for (i in 0 until s.length - 1) set.add(s.substring(i, i + 2))
            if (s.length == 1) set.add(s)
            return set
        }
        val bx = bigrams(x)
        val by = bigrams(y)
        val inter = bx.count { it in by }
        val union = bx.size + by.size - inter
        return if (union == 0) 0.0 else inter.toDouble() / union
    }

    fun htmlToText(el: Element): String {
        val sb = StringBuilder()
        fun walk(node: Node) {
            when (node) {
                is TextNode -> sb.append(node.text())
                is Element -> {
                    val tag = node.tagName()
                    when (tag) {
                        "script", "style", "noscript", "iframe", "ins", "svg" -> Unit
                        "br" -> sb.append('\n')
                        "p", "div", "h1", "h2", "h3", "h4", "li", "blockquote" -> {
                            if (sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
                            node.childNodes().forEach { walk(it) }
                            if (sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
                        }
                        else -> node.childNodes().forEach { walk(it) }
                    }
                }
                else -> node.childNodes().forEach { walk(it) }
            }
        }
        el.childNodes().forEach { walk(it) }
        return sb.toString()
            .replace(Regex("[ \\t\\u3000]+"), " ")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }
}