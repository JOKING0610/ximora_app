package com.joking.jstudio_app.browser

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.webkit.WebViewCompat
import com.joking.jstudio_app.browser.cdp.WebDevtools
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicReference

object BrowserEngine {
    private const val TAG = "XimoraBrowser"

    const val USER_BROWSER_SESSION = "user-browser"

    class Holder(
        val appContext: Context,
        val devtools: WebDevtools,
        val host: PageHost,
        val pool: TabPool,
    ) {
        internal val bridges = HashMap<String, PageBridge>()

        fun bridgeFor(tab: WebTab): PageBridge = synchronized(bridges) {
            bridges.getOrPut(tab.id) { PageBridge(tab) }
        }

        fun bridgeForId(tabId: String): PageBridge? = synchronized(bridges) { bridges[tabId] }

        fun forgetBridge(tabId: String) {
            synchronized(bridges) { bridges.remove(tabId) }
        }
    }

    private val holder = AtomicReference<Holder?>()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun of(context: Context): Holder {
        holder.get()?.let { return it }
        synchronized(this) {
            holder.get()?.let { return it }
            val app = context.applicationContext
            BrowserUa.load(app)
            BrowserDownloads.initToastContext(app)
            WebDevtools.warmUp(app)
            val h = mainHandler.postAndWait {
                val metrics = app.resources.displayMetrics
                val devtools = WebDevtools()
                val host = PageHost(app, metrics.widthPixels, metrics.heightPixels, metrics.densityDpi)
                val pool = TabPool(app, host)
                pool.downloadHandler = { tab, url, ua, disposition, mime ->
                    if (tab.ownerSessionId == USER_BROWSER_SESSION) {
                        BrowserDownloads.onUserPageDownload(url, ua, disposition, mime)
                    } else {
                        BrowserDownloads.onPageDownload(tab, url, ua, disposition, mime)
                    }
                }
                Holder(app, devtools, host, pool)
            }
            holder.set(h)
            return h
        }
    }

    fun peek(): Holder? = holder.get()

    fun webViewMajorVersion(context: Context): Int? = runCatching {
        val pkg = WebViewCompat.getCurrentWebViewPackage(context) ?: return@runCatching null
        pkg.versionName?.substringBefore('.')?.toIntOrNull()
    }.getOrNull()

    fun versionWarning(context: Context, minMajor: Int = 70): String? {
        val major = webViewMajorVersion(context) ?: return null
        if (major >= minMajor) return null
        return "本机的 WebView 内核版本过旧($major),部分网页能力不可用;建议在系统里更新「Android System WebView」。"
    }

    fun closeSession(sessionId: String) {
        val h = holder.get() ?: return
        mainHandler.post {
            runCatching { h.pool.closeAll(sessionId) }
            synchronized(h.bridges) { h.bridges.clear() }
        }
    }

    private fun <T> Handler.postAndWait(block: () -> T): T {
        if (Looper.myLooper() === Looper.getMainLooper()) return block()
        val latch = java.util.concurrent.CountDownLatch(1)
        var result: T? = null
        var error: Throwable? = null
        post {
            try {
                result = block()
            } catch (t: Throwable) {
                error = t
            } finally {
                latch.countDown()
            }
        }
        latch.await()
        error?.let { throw it }
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    suspend fun <T> onMain(block: () -> T): T = withContext(Dispatchers.Main) { block() }

    fun openUserTab(context: Context, url: String?): com.joking.jstudio_app.browser.WebTab {
        val h = of(context)
        val tab = h.pool.open(USER_BROWSER_SESSION, url)
        h.devtools.setHandOperated(tab)
        return tab
    }

    fun restoreUserTabLazy(context: Context, url: String, title: String = ""): String =
        of(context).pool.restoreLazy(USER_BROWSER_SESSION, url, title)

    fun downloadsDir(sessionWorkspace: String): java.io.File = java.io.File(sessionWorkspace, "downloads").apply { mkdirs() }

    init {
        Log.i(TAG, "browser engine ready")
    }
}
