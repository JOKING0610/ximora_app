package com.joking.jstudio_app.agent.tools

import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.io.File

class NovelLiveProbeTest {

    @Test
    fun probeAllSources() = runBlocking {
        val out = StringBuilder()
        val sources = NovelSources.ALL
        for (src in sources) {
            val start = System.currentTimeMillis()
            val result = try {
                val list = src.search("一念永恒")
                "OK size=${list.size} sample=" + list.take(5).joinToString(" | ") { "${it.title}/${it.author}/${it.url}" }
            } catch (e: Exception) {
                "FAIL ${e::class.simpleName}: ${e.message}"
            }
            out.append("[LIVE] ${src.key} ${System.currentTimeMillis() - start}ms $result\n")
        }
        try {
            val s = NovelSite.Session()
            for ((round, keyword) in listOf("一念永恒", "斗破苍穹").withIndex()) {
                if (round > 0) Thread.sleep(11_000)
                val body = "show=title%2Csmalltext%2Cwriter&tbname=txt&tempid=1&keyboard=" +
                    java.net.URLEncoder.encode(keyword, "GBK") +
                    "&Submit22=" + java.net.URLEncoder.encode("搜 索", "GBK")
                val resp = s.request(
                    "https://www.qishu.de/e/search/index.php",
                    method = "POST", body = body, charsetOverride = "gb18030",
                    headers = mapOf("Referer" to "https://www.qishu.de/"), timeoutMs = 30000,
                )
                val doc = org.jsoup.Jsoup.parse(resp.body)
                out.append("[QISHUDE#$round/$keyword] code=${resp.code} len=${resp.body.length} " +
                    "li=${Regex("<li").findAll(resp.body).count()} " +
                    "shtml=${Regex("Shtml/\\d+").findAll(resp.body).count()}\n")
                val links = doc.select("a[href~=/Shtml/\\d+\\.html$]")
                out.append("[QISHUDE#$round] links=${links.size} sample=" +
                    links.take(3).joinToString(" | ") { "${it.text()}/${it.attr("href")}" } + "\n")
                out.append("[QISHUDE#$round] text=" + doc.text().replace(Regex("\\s+"), " ").take(300) + "\n")
            }
        } catch (e: Exception) {
            out.append("[QISHUDE] FAIL ${e::class.simpleName}: ${e.message}\n")
        }
        File("build/novel_probe.txt").writeText(out.toString(), Charsets.UTF_8)
    }
}
