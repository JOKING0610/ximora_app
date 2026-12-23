package com.joking.jstudio_app.browser

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.joking.jstudio_app.browser.cdp.CdpGeometry
import com.joking.jstudio_app.browser.cdp.CdpSession
import com.joking.jstudio_app.browser.cdp.InputOutcome
import com.joking.jstudio_app.browser.cdp.InputPacing
import com.joking.jstudio_app.browser.cdp.KeyModifier
import com.joking.jstudio_app.browser.cdp.KeyCombo
import com.joking.jstudio_app.browser.cdp.CdpKeys
import com.joking.jstudio_app.browser.cdp.captureScreenshot
import com.joking.jstudio_app.browser.cdp.input
import com.joking.jstudio_app.browser.cdp.mouseClick
import com.joking.jstudio_app.browser.cdp.mouseWheel
import com.joking.jstudio_app.browser.cdp.pressCombo
import com.joking.jstudio_app.browser.cdp.typeText
import com.joking.jstudio_app.browser.cdp.viewportCssWidth
import com.joking.jstudio_app.browser.security.UrlPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class BrowserOps(
    private val context: Context,
    sessionId: String?,
) {
    private val sessionId: String = sessionId.orEmpty()
    private val holder get() = BrowserEngine.of(context)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val targetSession: String get() = BrowserEngine.USER_BROWSER_SESSION

    companion object {
        private val lastViewport = ConcurrentHashMap<String, Pair<Int, Int>>()
        private const val HANDOVER_TIMEOUT_MS = 5 * 60_000L
        private const val SETTLE_MS = 350L
        private const val CONTENTS_SNIPPET = 500

        private fun fmtCoord(css: Int, total: Int): Int =
            if (total > 0) ((css.toDouble() / total) * 999).toInt().coerceIn(0, 999) else 0

        private fun cssFrom999(v999: Int, total: Int): Int =
            if (total > 0) ((v999.toDouble() / 999) * total).toInt().coerceIn(0, total - 1).coerceAtLeast(0) else 0
    }


    private fun currentTab(): WebTab? = holder.pool.current(targetSession)

    private fun tabFor(tabId: String?): Pair<WebTab?, String?> {
        if (tabId.isNullOrBlank()) {
            return currentTab() to "还没有打开的网页,请先 browser_open。"
        }
        val info = holder.pool.list(targetSession).firstOrNull { it.id == tabId }
            ?: return null to "没有标签 $tabId(用 browser_tabs action=list 查看编号)。"
        if (!holder.pool.isLive(tabId)) {
            return null to "标签 $tabId 尚未加载(只记住了地址),请 browser_tabs switch 重新加载,或 browser_open 重开。"
        }
        return holder.pool.tabById(tabId) to "标签 $tabId 不可用,请重新 browser_tabs list 查看。"
    }

    private suspend fun bridge(tab: WebTab): PageBridge = holder.bridgeFor(tab).also { it.install() }

    private fun sessionOrNull(): CdpSession? = currentTab()?.let { holder.devtools.session(it) }

    private suspend fun settle() = delay(SETTLE_MS)


    suspend fun open(url: String, newTab: Boolean): String {
        val check = UrlPolicy.checkNavigable(url)
        if (check != null) return "无法打开:$check"
        val tab = withContext(Dispatchers.Main) {
            if (newTab) {
                BrowserEngine.openUserTab(context, null)
            } else {
                val current = currentTab()
                if (current == null) BrowserEngine.openUserTab(context, null) else current
            }
        }
        val ok = tab.load(url)
        return if (ok) {
            settle()
            val b = bridge(tab)
            val read = b.readPage(400, 0, scroll = false)
            val title = (read["title"] as? JsonPrimitive)?.content.orEmpty()
            val finalUrl = (read["url"] as? JsonPrimitive)?.content ?: url
            "已打开:$finalUrl${if (title.isNotBlank()) "「$title」" else ""}(用户浏览器当前标签,可在预览窗看到)。可 browser_read 读正文、browser_observe 读元素树。"
        } else {
            val why = tab.mainFrameError?.let { ";原因:$it" } ?: (tab.httpErrorStatus?.let { ";HTTP $it" } ?: ";加载超时或被拦")
            "打开失败:$url$why"
        }
    }


    suspend fun read(maxChars: Int, offset: Int, tabId: String? = null): String {
        val (tab, err) = tabFor(tabId)
        if (tab == null) return err ?: "还没有打开的网页,请先 browser_open。"
        val b = bridge(tab)
        val r = b.readPage(maxChars, offset, scroll = offset == 0)
        if (r["error"] != null) {
            val msg = (r["message"] as? JsonPrimitive)?.content ?: "页面读不到"
            return "读取失败:$msg。可尝试 browser_screenshot 借视觉识别。"
        }
        val text = (r["text"] as? JsonPrimitive)?.content.orEmpty()
        val truncated = (r["truncated"] as? JsonPrimitive)?.content?.toBooleanStrictOrNull() ?: false
        val nextOffset = (r["nextOffset"] as? JsonPrimitive)
        val links = (r["links"] as? kotlinx.serialization.json.JsonArray)?.takeIf { text.isBlank() }
        val sb = StringBuilder()
        if (tabId != null) sb.append("标签 ").append(tabId).append("(后台读取,未切换):\n")
        sb.append("URL:").append((r["url"] as? JsonPrimitive)?.content.orEmpty()).append('\n')
        sb.append("标题:").append((r["title"] as? JsonPrimitive)?.content.orEmpty()).append('\n')
        sb.append("正文:\n").append(text).append('\n')
        if (links != null && links.isNotEmpty()) {
            sb.append("\n链接(前 20):\n")
            links.take(20).forEach { l ->
                val o = l as? JsonObject ?: return@forEach
                sb.append("- ").append((o["text"] as? JsonPrimitive)?.content.orEmpty().take(60))
                    .append(" → ").append((o["url"] as? JsonPrimitive)?.content.orEmpty()).append('\n')
            }
        }
        if (truncated) {
            sb.append("\n(正文被截断")
            nextOffset?.let { sb.append(",续读用 browser_read(offset=${it.content}${if (tabId != null) ", tab_id=$tabId" else ""})") }
            sb.append(")\n")
        }
        return sb.toString()
    }


    suspend fun observe(tabId: String? = null): String {
        val (tab, err) = tabFor(tabId)
        if (tab == null) return err ?: "还没有打开的网页,请先 browser_open。"
        val b = bridge(tab)
        val tree = b.tree(PageBridge.DEFAULT_KEY)
        val vw = (tree["vw"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 0
        val vh = (tree["vh"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 0
        if (tabId == null) lastViewport[sessionId] = vw to vh
        val els = (tree["els"] as? kotlinx.serialization.json.JsonArray).orEmpty()
        if (els.isEmpty()) return "页面上没有可见的交互元素或文字(可能还没加载完,可 browser_wait_for 或稍后重试)。"
        val sb = StringBuilder()
        if (tabId != null) sb.append("标签 ").append(tabId).append("(后台读取,未切换;要操作先 browser_tabs switch):\n")
        sb.append("视口 ").append(vw).append("x").append(vh)
            .append(" CSS px;坐标为 0-999 归一化;操作用 @eN 引用,页面变化后引用会过期,需重新 observe。\n")
        els.forEachIndexed { i, e ->
            val o = e as? JsonObject ?: return@forEachIndexed
            val x = (o["x"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 0
            val y = (o["y"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 0
            val w = (o["w"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 0
            val h = (o["h"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 0
            val flags = buildString {
                if ((o["c"] as? JsonPrimitive)?.content == "1") append("可点")
                if ((o["e"] as? JsonPrimitive)?.content == "1") append(if (isEmpty()) "可输入" else "/可输入")
                if ((o["pw"] as? JsonPrimitive)?.content == "1") append("/敏感框")
                if ((o["f"] as? JsonPrimitive)?.content == "1") append("/焦点")
            }
            sb.append("[@e${i + 1}] ").append((o["r"] as? JsonPrimitive)?.content ?: "text").append(' ')
                .append((o["n"] as? JsonPrimitive)?.content.orEmpty().take(80))
                .append(" (").append(fmtCoord(x, vw)).append(',').append(fmtCoord(y, vh)).append(' ')
                .append(fmtCoord(w, vw)).append('x').append(fmtCoord(h, vh)).append(')')
                .append(if (flags.isEmpty()) "" else " [$flags]").append('\n')
        }
        if ((tree["trunc"] as? JsonPrimitive)?.content == "true") sb.append("(元素树被截断,只显示了前一部分)\n")
        return sb.toString()
    }


    suspend fun tap(ref: String?, x: Int?, y: Int?): String {
        val tab = currentTab() ?: return "还没有打开的网页,请先 browser_open。"
        if (holder.pool.isLocked(holder.pool.tabIdOf(tab) ?: "")) return "页面正交给你处理(接管中),暂不能操作;请等用户处理完。"
        val b = bridge(tab)
        val css: Pair<Double, Double> = when {
            ref != null -> {
                val hit = b.hitTest(ref)
                when (hit) {
                    is HitResult.Hit -> hit.x.toDouble() to hit.y.toDouble()
                    is HitResult.Obscured -> return "「$ref」被「${hit.byName}」盖住了;可能弹了对话框(browser_dialog)或浮层,处理后再点。"
                    HitResult.Offscreen -> {
                        val c = b.centerOf(ref) ?: return "「$ref」已不在页面上,请重新 browser_observe。"
                        c.first.toDouble() to c.second.toDouble()
                    }
                    HitResult.Gone -> return "「$ref」已不在页面上(引用过期),请重新 browser_observe。"
                }
            }
            x != null && y != null -> {
                val (vw, vh) = lastViewport[sessionId] ?: return "没有已知的视口尺寸,请先 browser_observe 再按坐标点。"
                cssFrom999(x.coerceIn(0, 999), vw).toDouble() to cssFrom999(y.coerceIn(0, 999), vh).toDouble()
            }
            else -> return "需要 ref(推荐,来自 browser_observe)或 x/y 坐标之一。"
        }
        val outcome = doTap(tab, css.first, css.second)
        settle()
        val after = b.mutationCount()
        return when (outcome) {
            is InputOutcome.Done<*> -> "已点击(${css.first.toInt()},${css.second.toInt()} CSS px);页面 DOM 变化计数 $after。用 browser_observe 查看结果。"
            is InputOutcome.Uncertain -> "点击已发出但结果不确定(可能已生效):${outcome.error.message ?: ""}。请 browser_observe 核实,不要盲目重试(防重复点击)。"
            is InputOutcome.NotSent -> {
                val scale = viewScale(tab)
                if (scale != null) {
                    nativeTap(tab, (css.first * scale).toInt(), (css.second * scale).toInt())
                    settle()
                    "已用原生触摸点击;请 browser_observe 核实结果。"
                } else "点击失败:${outcome.error.message ?: "输入通道不可用"}"
            }
        }
    }

    private suspend fun doTap(tab: WebTab, cssX: Double, cssY: Double): InputOutcome<Unit> {
        val s = sessionOrNull() ?: return InputOutcome.NotSent(IllegalStateException("no cdp"))
        return s.input(timeoutMs = 8_000) {
            mouseClick(cssX, cssY)
        }
    }

    private suspend fun viewScale(tab: WebTab): Double? {
        val tree = holder.bridgeFor(tab).let { b ->
            runCatching { b.tree(null) }.getOrNull()
        } ?: return null
        val vw = (tree["vw"] as? JsonPrimitive)?.content?.toIntOrNull() ?: return null
        return withContext(Dispatchers.Main) {
            val w = tab.view.width
            if (w > 0 && vw > 0) CdpGeometry.scale(w, vw.toDouble()) else null
        }
    }

    private suspend fun nativeTap(tab: WebTab, xPx: Int, yPx: Int) {
        NativeInput(tab).tap(xPx, yPx)
    }


    suspend fun type(ref: String?, text: String, submit: Boolean, clear: Boolean): String {
        val tab = currentTab() ?: return "还没有打开的网页,请先 browser_open。"
        val b = bridge(tab)
        if (ref != null) {
            val active = b.isActive(ref)
            if (!active) {
                val tapResult = tap(ref, null, null)
                if (tapResult.startsWith("点击失败") || tapResult.contains("引用过期") || tapResult.contains("被「")) return "先点击输入框失败:$tapResult"
                val focusedNow = b.isActive(ref)
                if (!focusedNow) return "点击后焦点不在这个输入框上,可能点到了别的控件;请 browser_observe 确认后再试。"
            }
        }
        val s = sessionOrNull()
        if (s != null) {
            val outcome = s.input(timeoutMs = 15_000, pacing = InputPacing.Instant) {
                if (clear) {
                    pressCombo(KeyCombo(listOf(KeyModifier.Control), CdpKeys.named("a")!!))
                    pressCombo(KeyCombo(emptyList(), CdpKeys.named("Backspace")!!))
                }
                typeText(text)
                if (submit) pressCombo(KeyCombo(emptyList(), CdpKeys.named("Enter")!!))
            }
            return when (outcome) {
                is InputOutcome.Done<*> -> "已输入文字${if (submit) "并回车" else ""}。可 browser_observe 或 browser_read 核实。"
                is InputOutcome.Uncertain -> "输入已发出但结果不确定:${outcome.error.message ?: ""};请核实,不要盲目重试。"
                is InputOutcome.NotSent -> {
                    val scale = viewScale(tab)
                    if (scale != null) {
                        val n = NativeInput(tab)
                        if (clear) n.selectAllAndDelete()
                        n.commitText(text)
                        if (submit) n.key(android.view.KeyEvent.KEYCODE_ENTER)
                        "已用原生输入通道输入文字${if (submit) "并回车" else ""}。"
                    } else "输入失败:${outcome.error.message ?: "输入通道不可用"}"
                }
            }
        }
        val n = NativeInput(tab)
        if (clear) n.selectAllAndDelete()
        val ok = n.commitText(text)
        if (!ok) return "输入失败:页面上没有获得焦点的输入框;请先点它(browser_tap)。"
        if (submit) n.key(android.view.KeyEvent.KEYCODE_ENTER)
        return "已输入文字${if (submit) "并回车" else ""}(原生输入通道)。"
    }


    suspend fun scroll(direction: String, amount: Int): String {
        val tab = currentTab() ?: return "还没有打开的网页,请先 browser_open。"
        val (_, vh) = lastViewport[sessionId] ?: (0 to 0)
        val distance = if (vh > 0) (vh * amount.coerceIn(0, 999) / 999.0) else (amount.coerceIn(0, 999) * 0.6)
        val dist = if (direction == "up") -distance else distance
        val s = sessionOrNull()
        if (s != null) {
            val outcome = s.input(timeoutMs = 8_000) {
                mouseWheel(vwCenter(), vhCenter(), dist)
            }
            if (outcome is InputOutcome.Done || outcome is InputOutcome.Uncertain) {
                return when (outcome) {
                    is InputOutcome.Done<*> -> "已滚动。"
                    else -> "滚轮已发出,结果不确定;请核实。"
                }
            }
        }
        val (wPx, hPx) = withContext(Dispatchers.Main) { tab.view.width to tab.view.height }
        if (wPx <= 0 || hPx <= 0) return "滚动失败:页面视图不可用。"
        val sign = if (direction == "up") 1f else -1f
        val dy = (hPx * amount.coerceIn(0, 999) / 999f * sign)
        NativeInput(tab).swipe(wPx / 2, hPx / 2, wPx / 2, (hPx / 2 + dy).toInt(), 400)
        return "已用原生滑动滚动。"
    }

    private fun vwCenter(): Double = (lastViewport[sessionId]?.first ?: 400) / 2.0
    private fun vhCenter(): Double = (lastViewport[sessionId]?.second ?: 800) / 2.0


    suspend fun goBack(): String {
        val tab = currentTab() ?: return "还没有打开的网页。"
        val can = withContext(Dispatchers.Main) { tab.view.canGoBack() }
        if (!can) return "没有可后退的历史。"
        withContext(Dispatchers.Main) { tab.view.goBack() }
        settle()
        return "已后退;当前:${tab.view.url ?: "(加载中)"}。"
    }


    suspend fun screenshot(tabId: String? = null): ByteArray? {
        val (tab, _) = tabFor(tabId)
        if (tab == null) return null
        val isCurrent = tab === currentTab()
        if (isCurrent) holder.host.latestFramePng()?.let { return it }
        holder.devtools.session(tab)?.let { s ->
            runCatching { s.captureScreenshot(format = "png") }.getOrNull()?.let { return it }
        }
        return withContext(Dispatchers.Main) {
            val v = tab.view
            if (v.width <= 0 || v.height <= 0) return@withContext null
            runCatching {
                val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(bmp)
                v.draw(canvas)
                val out = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                bmp.recycle()
                out.toByteArray()
            }.getOrNull()
        }
    }


    suspend fun waitFor(kind: String, value: String, timeoutMs: Long): String {
        val tab = currentTab() ?: return "还没有打开的网页。"
        val end = System.currentTimeMillis() + timeoutMs.coerceIn(1_000, 30_000)
        var lastSample: Pair<Int, Int>? = null
        var stableCount = 0
        while (System.currentTimeMillis() < end) {
            when (kind) {
                "text_present", "text_absent" -> {
                    val r = bridge(tab).readPage(4_000, 0, scroll = false)
                    val text = (r["text"] as? JsonPrimitive)?.content.orEmpty()
                    val has = text.contains(value, ignoreCase = true)
                    if (kind == "text_present" && has) return "条件满足:页面上出现了「${value.take(40)}」。"
                    if (kind == "text_absent" && !has) return "条件满足:页面上已没有「${value.take(40)}」。"
                }
                "url_contains" -> {
                    val u = withContext(Dispatchers.Main) { tab.view.url }.orEmpty()
                    if (u.contains(value, ignoreCase = true)) return "条件满足:URL 变为 $u。"
                }
                "network_idle" -> {
                    val sample = bridge(tab).contentSample()
                    if (sample != null && sample == lastSample) {
                        stableCount++
                        if (stableCount >= 4) return "条件满足:页面内容已连续约 2 秒不变(网络空闲)。"
                    } else {
                        stableCount = 0
                        lastSample = sample
                    }
                }
                else -> return "不认识的等待条件:$kind(可用 text_present/text_absent/url_contains/network_idle)"
            }
            delay(500)
        }
        return "等待超时(${timeoutMs / 1000} 秒):条件未满足。可先 browser_observe / browser_read 看当前状态再决定。"
    }


    suspend fun tabs(action: String, tabId: String?, query: String? = null): String = withContext(Dispatchers.Main) {
        when (action) {
            "list" -> {
                val rows = holder.pool.list(targetSession)
                if (rows.isEmpty()) "当前没有打开的标签。"
                else rows.joinToString("\n") { r ->
                    "${if (r.active) "▶ " else "  "}${r.id}: ${(r.title.ifBlank { r.url }).take(60)}  ${r.url.take(80)}"
                }
            }
            "find" -> {
                val q = query?.trim().orEmpty()
                if (q.isEmpty()) return@withContext "find 需要 query（按标签页标题或地址关键词查找）。"
                val rows = holder.pool.list(targetSession)
                val hits = rows.filter {
                    it.title.contains(q, ignoreCase = true) || it.url.contains(q, ignoreCase = true)
                }
                if (hits.isEmpty()) {
                    val all = rows.joinToString("\n") { r ->
                        "${if (r.active) "▶ " else "  "}${r.id}: ${(r.title.ifBlank { r.url }).take(60)}  ${r.url.take(80)}"
                    }
                    "没有标题或地址包含「$q」的标签。当前标签:\n${all.ifEmpty { "(无)" }}"
                } else {
                    buildString {
                        append("找到 ").append(hits.size).append(" 个匹配「").append(q).append("」的标签（用 switch + tab_id 切换）:\n")
                        hits.forEach { r ->
                            append(if (r.active) "▶ " else "  ").append(r.id).append(": ")
                                .append(r.title.ifBlank { r.url }).append("  ").append(r.url.take(100)).append('\n')
                        }
                    }.trim()
                }
            }
            "contents" -> {
                val rows = holder.pool.list(targetSession)
                if (rows.isEmpty()) "当前没有打开的标签。"
                else buildString {
                    append("共 ").append(rows.size).append(" 个标签(正文为节选;要完整内容用 browser_read(tab_id=…) 逐个读):\n")
                    rows.forEach { r ->
                        append('\n').append(if (r.active) "▶ " else "  ").append(r.id)
                            .append(": ").append(r.title.ifBlank { "(无标题)" }).append("  ").append(r.url.take(100)).append('\n')
                        val tab = holder.pool.tabById(r.id)
                        if (tab == null) {
                            append("   (标签已被系统回收,只剩地址)\n")
                            return@forEach
                        }
                        val page = runCatching { bridge(tab).readPage(CONTENTS_SNIPPET, 0, scroll = false) }.getOrNull()
                        val text = (page?.get("text") as? JsonPrimitive)?.content.orEmpty()
                        if (text.isBlank()) append("   (读不到正文,可 browser_screenshot(tab_id=…) 看画面)\n")
                        else append("   节选:").append(text.replace('\n', ' ').take(CONTENTS_SNIPPET)).append('\n')
                    }
                }
            }
            "switch" -> {
                if (tabId == null) return@withContext "switch 需要 tab_id。"
                val t = holder.pool.switchTo(targetSession, tabId) ?: return@withContext "没有这个标签或它不属于本会话:$tabId(用 list 查看)。"
                settle()
                "已切到 $tabId:${t.view.url ?: "(加载中)"}。"
            }
            "close" -> {
                val id = tabId ?: holder.pool.current(targetSession)?.let { holder.pool.tabIdOf(it) }
                if (id == null) return@withContext "当前没有可关闭的标签。"
                val ok = holder.pool.close(targetSession, id)
                if (ok) "已关闭 $id。" else "关不了 $id(可能正交给你处理)。"
            }
            "new" -> "新标签请用 browser_open(url, new_tab=true)。"
            else -> "不认识的动作:$action(可用 list/find/contents/switch/close/new)"
        }
    }

    suspend fun closeCurrent(): String = tabs("close", null)

    fun currentTabId(): String? = holder.pool.currentTabId(targetSession)


    suspend fun pressKey(spec: String): String {
        val tab = currentTab() ?: return "还没有打开的网页。"
        val combo = CdpKeys.parseCombo(spec)
            ?: return "不认识的键:$spec(可用:Enter、Tab、Backspace、Delete、Escape、方向键、Home/End、PageUp/PageDown、Space、字母数字,或 Control+A 这类组合)"
        val s = sessionOrNull()
        if (s != null) {
            val outcome = s.input(timeoutMs = 8_000) { pressCombo(combo) }
            if (outcome is InputOutcome.Done || outcome is InputOutcome.Uncertain) return "已按键 $combo。"
        }
        val n = NativeInput(tab)
        val key = combo.key
        var meta = 0
        combo.modifiers.forEach { meta = meta or it.androidMeta }
        n.key(key.androidKeyCode, meta)
        return "已按键 $combo(原生通道)。"
    }


    suspend fun dialog(action: String, text: String?): String {
        val tab = currentTab() ?: return "还没有打开的网页。"
        val pending = tab.dialogs.current
            ?: return "当前没有等回答的页面弹框。"
        val answer = withContext(Dispatchers.Main) {
            tab.dialogs.answer(action == "accept", text)
        }
        return when (answer) {
            is DialogAnswer.Answered ->
                "已${if (answer.accepted) "确认" else "取消"}弹框:${answer.dialog.kind}「${answer.dialog.message.take(80)}」" +
                    (if (answer.textIgnored) "(给的文字没用上:这个弹框没有输入框)" else "") + "。"
            DialogAnswer.NoDialog -> "当前没有等回答的页面弹框。"
        }
    }

    fun pendingDialogHint(): String? {
        val tab = currentTab() ?: return null
        return tab.dialogs.current?.let { "页面有一个未处理的${it.kind}弹框:「${it.message.take(60)}」,用 browser_dialog 回答。" }
    }


    suspend fun handToUser(reason: String, timeoutMs: Long = HANDOVER_TIMEOUT_MS): String {
        val tab = currentTab() ?: return "还没有打开的网页,没有可交接的页面。"
        val tabId = holder.pool.tabIdOf(tab) ?: return "页面不在标签池里,无法交接。"
        holder.pool.lock(tabId)
        val done = HandoverCoordinator.open(tabId, reason)
        try {
            val result = kotlinx.coroutines.withTimeoutOrNull(timeoutMs) { done.await() }
            return when (result) {
                HandoverResult.DONE -> "用户已处理完页面。请 browser_observe / browser_read 核实结果后继续。"
                HandoverResult.CANCEL -> "用户取消了处理。视情况继续或换思路。"
                HandoverResult.UNLOCKED -> "用户关掉了交接界面(未确认完成)。请核实页面当前状态。"
                null -> "交接等待超时(${timeoutMs / 1000} 秒)用户没有操作。请告知用户,并按需重试或放弃该步骤。"
            }
        } finally {
            HandoverCoordinator.cleanup(tabId)
            holder.pool.unlock(tabId)
            withContext(Dispatchers.Main) {
                runCatching { if (!holder.pool.isDisplayed(tabId)) holder.host.attach(tab) }
            }
        }
    }


    suspend fun download(url: String?): String {
        val tab = currentTab() ?: return "还没有打开的网页。"
        return when {
            url != null -> BrowserDownloads.downloadUrl(context, sessionId, url)
            else -> {
                val b = bridge(tab)
                val r = b.readPage(30_000, 0)
                val text = (r["text"] as? JsonPrimitive)?.content
                if (text.isNullOrBlank()) return "读取失败:页面没有正文可保存。"
                val name = BrowserDownloads.sanitizeName(((r["title"] as? JsonPrimitive)?.content ?: "page") ) + ".txt"
                val dir = BrowserDownloads.downloadsDir(context, sessionId)
                    ?: return "保存失败:会话工作区不可用。"
                withContext(Dispatchers.IO) {
                    val f = File(dir, name)
                    f.writeText(text)
                    "已保存页面正文到工作区:${f.absolutePath}。"
                }
            }
        }
    }
}

enum class HandoverResult { DONE, CANCEL, UNLOCKED }
