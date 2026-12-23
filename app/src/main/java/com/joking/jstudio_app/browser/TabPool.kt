package com.joking.jstudio_app.browser


import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.util.Log
import android.webkit.WebView
import com.joking.jstudio_app.browser.security.UrlPolicy
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.io.Closeable
import com.joking.jstudio_app.browser.security.ExternalLink as Link

sealed interface PoolEvent {
    data class NewTab(val tabId: String, val sessionId: String, val fromPopup: Boolean) : PoolEvent
    data class Closed(val tabId: String, val reason: String) : PoolEvent
    data class Crashed(val tabId: String) : PoolEvent
    data class ExternalLink(val tabId: String, val link: Link) : PoolEvent
    data class Reloaded(val tabId: String) : PoolEvent
    data class Dialog(val tabId: String) : PoolEvent
    data class PageChanged(val tabId: String) : PoolEvent
}

data class TabInfo(
    val id: String,
    val url: String,
    val title: String,
    val active: Boolean,
    val loading: Boolean = false,
    val progress: Int = 0,
)

class TabPool(
    private val context: Context,
    private val host: PageHost,
    private val perSession: Int = 8,
    private val budget: Int = 16,
) : WebTab.Listener, Closeable {
    private class Entry(
        val id: String, val sessionId: String, var tab: WebTab?, var url: String?, var title: String, var lastUsed: Long,
    )

    private val entries = LinkedHashMap<String, Entry>()
    private val currentBySession = HashMap<String, String>()
    private val crashedBySession = HashMap<String, String>()
    private val locked = HashSet<String>()

    private val displayedByUI = HashMap<String, Int>()

    @Synchronized
    fun setDisplayed(tabId: String) {
        displayedByUI[tabId] = (displayedByUI[tabId] ?: 0) + 1
    }

    @Synchronized
    fun clearDisplayed(tabId: String) {
        val n = (displayedByUI[tabId] ?: 0) - 1
        if (n <= 0) displayedByUI.remove(tabId) else displayedByUI[tabId] = n
    }

    @Synchronized
    fun isDisplayed(tabId: String): Boolean = (displayedByUI[tabId] ?: 0) > 0

    private val uiSessions = HashMap<String, Int>()

    @Synchronized
    fun setUiVisible(sessionId: String, visible: Boolean) {
        val n = (uiSessions[sessionId] ?: 0) + if (visible) 1 else -1
        if (n <= 0) uiSessions.remove(sessionId) else uiSessions[sessionId] = n
    }

    @Synchronized
    private fun uiVisible(sessionId: String): Boolean = (uiSessions[sessionId] ?: 0) > 0

    @Synchronized
    fun currentTabId(sessionId: String): String? = currentBySession[sessionId]

    fun ensureHosted(sessionId: String) {
        checkMain()
        val id = synchronized(this) { currentBySession[sessionId] } ?: return
        val inUi = synchronized(this) { (displayedByUI[id] ?: 0) > 0 || uiVisible(sessionId) }
        val tab = synchronized(this) { entries[id]?.tab } ?: return
        if (!inUi) host.attach(tab)
    }
    private var counter = 0
    private val main = Handler(Looper.getMainLooper())

    private val _events = MutableSharedFlow<PoolEvent>(extraBufferCapacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val events: SharedFlow<PoolEvent> = _events.asSharedFlow()

    private val memory = object : ComponentCallbacks2 {
        override fun onTrimMemory(level: Int) = this@TabPool.onTrimMemory(level)
        override fun onConfigurationChanged(newConfig: Configuration) {}
        @Deprecated("Deprecated in Java")
        override fun onLowMemory() = this@TabPool.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
    }

    init {
        context.applicationContext.registerComponentCallbacks(memory)
    }

    fun open(sessionId: String, url: String?): WebTab {
        checkMain()
        makeRoom(sessionId, keep = null)
        val tab = create(sessionId)
        url?.let { u ->
            val refused = UrlPolicy.checkNavigable(u)
            if (refused == null) tab.view.loadUrl(u) else Log.w(TAG, "refused to open a non-web address: $refused")
        }
        emit(PoolEvent.NewTab(tab.id, sessionId, fromPopup = false))
        return tab
    }

    @Synchronized
    fun current(sessionId: String): WebTab? = currentBySession[sessionId]?.let { entries[it]?.tab }

    fun restoreLazy(sessionId: String, url: String, title: String = ""): String {
        checkMain()
        makeRoom(sessionId, keep = null)
        val entry = synchronized(this) {
            val id = "t${++counter}"
            Entry(id, sessionId, null, url, title, System.currentTimeMillis()).also {
                entries[id] = it
                crashedBySession.remove(sessionId)
            }
        }
        synchronized(this) { if (currentBySession[sessionId] == null) currentBySession[sessionId] = entry.id }
        emit(PoolEvent.NewTab(entry.id, sessionId, fromPopup = false))
        return entry.id
    }

    @Synchronized
    fun isLive(tabId: String): Boolean = entries[tabId]?.tab != null

    @Synchronized
    fun tabById(tabId: String): WebTab? = entries[tabId]?.tab

    @Synchronized
    fun tabIdOf(tab: WebTab): String? = entries.values.firstOrNull { it.tab === tab }?.id

    @Synchronized
    fun lock(tabId: String) {
        locked += tabId
    }

    @Synchronized
    fun unlock(tabId: String) {
        locked -= tabId
    }

    @Synchronized
    fun isLocked(tabId: String): Boolean = tabId in locked

    @Synchronized
    fun crashedTab(sessionId: String): String? = crashedBySession[sessionId]

    fun switchTo(sessionId: String, tabId: String): WebTab? {
        checkMain()
        val entry = synchronized(this) { entries[tabId]?.takeIf { it.sessionId == sessionId } } ?: return null
        var reloaded = false
        val tab = entry.tab ?: newTab(entry.id, sessionId).also { t ->
            synchronized(this) { entry.tab = t }
            if (entry.sessionId == BrowserEngine.USER_BROWSER_SESSION) t.devtools.setHandOperated(t)
            entry.url?.takeIf { it.isNotBlank() }?.let { t.loadNow(it) }
            reloaded = true
        }
        makeCurrent(entry)
        if (reloaded) emit(PoolEvent.Reloaded(tabId))
        return tab
    }

    fun close(tabId: String) = remove(tabId, PoolEvent.Closed(tabId, "closed"))

    fun close(sessionId: String, tabId: String): Boolean {
        checkMain()
        if (synchronized(this) { entries[tabId]?.sessionId != sessionId || tabId in locked }) return false
        close(tabId)
        return true
    }

    fun closeAll(sessionId: String) {
        checkMain()
        val ids = synchronized(this) { entries.values.filter { it.sessionId == sessionId }.map { it.id } }
        ids.forEach { remove(it, PoolEvent.Closed(it, "session_end")) }
        synchronized(this) { crashedBySession.remove(sessionId) }
        flushCookies()
    }

    fun list(sessionId: String): List<TabInfo> {
        checkMain()
        val (rows, cur) = synchronized(this) { entries.values.filter { it.sessionId == sessionId } to currentBySession[sessionId] }
        return rows.map { e ->
            val live = e.tab
            TabInfo(
                id = e.id,
                url = live?.view?.url ?: e.url.orEmpty(),
                title = live?.view?.title ?: e.title,
                active = e.id == cur,
                loading = live?.loading == true,
                progress = live?.progress ?: 0,
            )
        }
    }

    fun onTrimMemory(level: Int) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { onTrimMemory(level) }
            return
        }
        @Suppress("DEPRECATION")
        val pressure = level in ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW until ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) flushCookies()
        if (!pressure) return
        val victims = synchronized(this) {
            entries.values.filter { it.tab != null && currentBySession[it.sessionId] != it.id && it.id !in locked }
        }
        for (e in victims) {
            val tab = e.tab ?: continue
            e.url = tab.view.url ?: tab.pendingUrl ?: e.url
            e.title = tab.view.title ?: e.title
            synchronized(this) { e.tab = null }
            tab.destroy()
            Log.i(TAG, "tab ${e.id} released under memory pressure (level $level)")
        }
    }

    override fun close() {
        checkMain()
        val sessions = synchronized(this) { entries.values.map { it.sessionId }.toSet() }
        sessions.forEach(::closeAll)
        context.applicationContext.unregisterComponentCallbacks(memory)
    }


    override fun onPageFinished(tab: WebTab) {
        val url = tab.view.url
        synchronized(this) {
            entries[tab.id]?.let {
                it.url = url
                it.title = tab.view.title.orEmpty()
            }
        }
        if (tab.ownerSessionId == BrowserEngine.USER_BROWSER_SESSION) {
            url?.let { BrowserHistory.record(context, it, tab.view.title.orEmpty()) }
        }
        flushCookies()
    }

    override fun onCrashed(tab: WebTab) {
        main.post {
            synchronized(this) { crashedBySession[tab.ownerSessionId] = tab.id }
            remove(tab.id, PoolEvent.Crashed(tab.id), force = true)
        }
    }

    var downloadHandler: ((WebTab, String, String, String?, String?) -> Unit)? = null

    override fun onDownload(tab: WebTab, url: String, userAgent: String, contentDisposition: String?, mime: String?) {
        val h = downloadHandler
        if (h == null) Log.i(TAG, "download ignored on tab ${tab.id}") else h(tab, url, userAgent, contentDisposition, mime)
    }

    override fun onExternalLink(tab: WebTab, link: Link) {
        emit(PoolEvent.ExternalLink(tab.id, link))
    }

    override fun onCreateWindow(tab: WebTab, isUserGesture: Boolean, resultMsg: Message): Boolean {
        if (!isUserGesture) return false
        val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
        makeRoom(tab.ownerSessionId, keep = tab.id)
        val popup = create(tab.ownerSessionId)
        popup.popupOpener = tab.view.url ?: ""
        transport.webView = popup.view
        resultMsg.sendToTarget()
        emit(PoolEvent.NewTab(popup.id, tab.ownerSessionId, fromPopup = true))
        return true
    }

    override fun onDialog(tab: WebTab) {
        emit(PoolEvent.Dialog(tab.id))
    }

    override fun onPageChanged(tab: WebTab) {
        emit(PoolEvent.PageChanged(tab.id))
    }

    override fun onPopupRefused(tab: WebTab, url: String) {
        Log.i(TAG, "popup ${tab.id} refused: other site ${url.take(80)}")
        main.post { remove(tab.id, PoolEvent.Closed(tab.id, "popup_other_site")) }
    }


    private fun create(sessionId: String): WebTab {
        val id = synchronized(this) { "t${++counter}" }
        val tab = newTab(id, sessionId)
        val entry = Entry(id, sessionId, tab, null, "", 0)
        synchronized(this) {
            entries[id] = entry
            crashedBySession.remove(sessionId)
        }
        makeCurrent(entry)
        return tab
    }

    private fun newTab(id: String, sessionId: String) = WebTab(context, id, sessionId).also { it.listener = this }

    private fun makeCurrent(entry: Entry) {
        val inUi = synchronized(this) {
            currentBySession[entry.sessionId] = entry.id
            entry.lastUsed = System.currentTimeMillis()
            (displayedByUI[entry.id] ?: 0) > 0 || uiVisible(entry.sessionId)
        }
        if (!inUi) entry.tab?.let { host.attach(it) }
    }

    private fun makeRoom(sessionId: String, keep: String?) {
        while (true) {
            val own = synchronized(this) {
                entries.values.filter { it.sessionId == sessionId && it.id != keep && it.id !in locked }.minByOrNull { it.lastUsed }
            }
            val total = synchronized(this) { entries.size }
            val perSessionFull = synchronized(this) { entries.values.count { it.sessionId == sessionId } >= perSession }
            when {
                perSessionFull && own != null -> remove(own.id, PoolEvent.Closed(own.id, "limit"))
                total >= budget && own != null -> remove(own.id, PoolEvent.Closed(own.id, "limit"))
                total >= budget -> {
                    val elsewhere = synchronized(this) {
                        entries.values.filter { it.id != keep && it.id !in locked && it.sessionId != sessionId }.minByOrNull { it.lastUsed }
                    } ?: return
                    remove(elsewhere.id, PoolEvent.Closed(elsewhere.id, "limit"))
                }
                else -> return
            }
        }
    }

    private fun remove(tabId: String, event: PoolEvent, force: Boolean = false) {
        checkMain()
        val (entry, next) = synchronized(this) {
            if (tabId in locked && !force) {
                Log.i(TAG, "tab $tabId is with the user, not closed")
                return
            }
            locked -= tabId
            val e = entries.remove(tabId) ?: return
            var nextEntry: Entry? = null
            if (currentBySession[e.sessionId] == tabId) {
                nextEntry = entries.values.filter { it.sessionId == e.sessionId }.maxByOrNull { it.lastUsed }
                if (nextEntry == null) currentBySession.remove(e.sessionId) else currentBySession[e.sessionId] = nextEntry.id
            }
            e to nextEntry
        }
        entry.tab?.let {
            host.detach(it.view)
            it.destroy()
        }
        next?.let { n -> n.tab?.let { host.attach(it) } }
        emit(event)
    }

    private fun flushCookies() {
        runCatching { WebTab.cookieManager().flush() }
    }

    private fun emit(e: PoolEvent) {
        _events.tryEmit(e)
    }

    private fun checkMain() = check(Looper.myLooper() == Looper.getMainLooper()) { "TabPool must be used on the main thread" }

    private companion object {
        const val TAG = "XimoraTabPool"
    }
}
