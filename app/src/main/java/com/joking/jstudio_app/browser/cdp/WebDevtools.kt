package com.joking.jstudio_app.browser.cdp


import android.content.Context
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.webkit.ScriptHandler
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebViewCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.joking.jstudio_app.browser.BrowserUa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

private const val DEVTOOLS_SOCKET_PREFIX = "webview_devtools_remote_"

class WebDevtools {

    enum class Route { Unknown, Direct, None }

    private val _route = MutableStateFlow(Route.Unknown)
    val route: StateFlow<Route> = _route.asStateFlow()

    private val _available = MutableStateFlow(false)
    val available: StateFlow<Boolean> = _available.asStateFlow()

    fun session(tab: com.joking.jstudio_app.browser.WebTab): CdpSession? =
        cached(tab)?.also { s -> links[tab]?.let { s.inputScale = it.inputScale } }

    suspend fun awaitSession(tab: com.joking.jstudio_app.browser.WebTab, timeoutMs: Long = ATTACH_TIMEOUT_MS): CdpSession? {
        val link = links[tab] ?: return null
        return bounded(timeoutMs) { attach(link) }
    }

    fun targetId(tab: com.joking.jstudio_app.browser.WebTab): String? = links[tab]?.targetId

    fun setHandOperated(tab: com.joking.jstudio_app.browser.WebTab) {
        links[tab]?.handOperated = true
    }


    fun prepare(tab: com.joking.jstudio_app.browser.WebTab, context: Context) {
        val st = tab.view.settings
        init(context, st)
        val link = Link(tab)
        links[tab] = link
        tab.view.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) onViewResized(link)
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
            runCatching { WebSettingsCompat.setRequestedWithHeaderOriginAllowList(st, emptySet()) }
        }
        applySettings(st)
        applyIdentityScript(link)
    }

    suspend fun beforeLoad(tab: com.joking.jstudio_app.browser.WebTab, url: String) {
        val link = links[tab] ?: return
        bounded(BEFORE_LOAD_WAIT_MS) {
            val s = attach(link)
            if (s != null && link.configured != false) link.lock.withLock { configure(link, s) }
            s
        }
    }

    private suspend fun <T> bounded(timeoutMs: Long, block: suspend () -> T?): T? {
        val job = scope.async { block() }
        return withTimeoutOrNull(timeoutMs) { job.await() }
    }

    fun release(tab: com.joking.jstudio_app.browser.WebTab) {
        val link = links.remove(tab) ?: return
        link.session?.let { s -> scope.launch { s.close() } }
        link.session = null
    }

    fun wantsDesktopHost(view: WebView): Boolean = !BrowserUa.isMobile()

    private fun applySettings(st: WebSettings) {
        val mobile = BrowserUa.isMobile()
        (if (mobile) mobileUa else desktopUa)?.let { st.userAgentString = it }
        st.useWideViewPort = true
        st.loadWithOverviewMode = true
        val meta = if (mobile) mobileMetadata else desktopMetadata
        if (meta != null && WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
            runCatching { WebSettingsCompat.setUserAgentMetadata(st, meta) }
        }
    }

    fun applyUaMode() {
        if (desktopUa == null) return
        for (link in links.values) {
            if (link.tab.destroyed) continue
            applySettings(link.tab.view.settings)
            applyIdentityScript(link)
            link.session?.takeIf { !it.closed.value }?.let { s ->
                scope.launch {
                    link.lock.withLock {
                        if (link.session === s) runCatching { configure(link, s) }
                            .onFailure { Log.w(TAG, "ua switch on tab ${link.tab.id}: ${it.message}") }
                    }
                }
            }
        }
    }

    private fun applyIdentityScript(link: Link) {
        if (BrowserUa.isMobile()) {
            link.identityScript?.remove()
            link.identityScript = null
            return
        }
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
        if (link.identityScript == null) {
            link.identityScript = runCatching {
                WebViewCompat.addDocumentStartJavaScript(link.tab.view, DesktopProfile.identityScript(), setOf("*"))
            }.onFailure { Log.w(TAG, "identity script on tab ${link.tab.id}: ${it.message}") }.getOrNull()
        }
    }

    private fun onViewResized(link: Link) {
        val s = link.session?.takeIf { !it.closed.value } ?: return
        scope.launch {
            link.lock.withLock {
                if (link.session === s) runCatching { configure(link, s) }.onFailure { Log.w(TAG, "re-fit tab ${link.tab.id}: ${it.message}") }
            }
        }
    }


    private class Link(val tab: com.joking.jstudio_app.browser.WebTab) {
        val lock = Mutex()
        @Volatile var session: CdpSession? = null
        @Volatile var targetId: String? = null
        @Volatile var configured: Boolean? = null
        @Volatile var degradedAt = 0L
        @Volatile var loadedBeforeAttach = false
        @Volatile var handOperated = false
        @Volatile var everAttached = false
        @Volatile var inputScale = 1.0
        @Volatile var baseDpr: Double? = null
        @Volatile var baseDprDisplay = -1
        @Volatile var metricsSet = false
        @Volatile var emulatedDpr: Double? = null
        var identityScript: ScriptHandler? = null
        @Volatile var sessionScriptId: String? = null
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val links = ConcurrentHashMap<com.joking.jstudio_app.browser.WebTab, Link>()
    private val pathLock = Mutex()
    @Volatile private var path: Path? = null
    @Volatile private var directFailed = false
    @Volatile private var desktop: JsonObject? = null
    @Volatile private var desktopUa: String? = null
    @Volatile private var desktopMetadata: UserAgentMetadata? = null
    @Volatile private var mobileUa: String? = null
    @Volatile private var mobileMetadata: UserAgentMetadata? = null
    @Volatile private var appContext: Context? = null
    @Volatile private var debuggingOn = false
    private val baseDprCache = ConcurrentHashMap<Int, Double>()

    private val socketName: String get() = DEVTOOLS_SOCKET_PREFIX + Process.myPid()

    @Synchronized
    private fun init(context: Context, st: WebSettings) {
        if (!debuggingOn) {
            WebView.setWebContentsDebuggingEnabled(true)
            debuggingOn = true
        }
        if (appContext == null) appContext = context.applicationContext
        if (desktopUa != null) return
        val defaultUa = warmedDefaultUa ?: runCatching { WebSettings.getDefaultUserAgent(context) }.getOrDefault("")
        mobileUa = defaultUa
        val (major, full) = DesktopProfile.version(defaultUa) ?: ("120" to "120.0.0.0")
        val metadataOk = WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)
        val probe = if (metadataOk) runCatching { WebSettingsCompat.getUserAgentMetadata(st) }.getOrNull() else null
        mobileMetadata = probe
        val engine = probe?.brandVersionList?.map { Brand(it.brand, it.majorVersion, it.fullVersion) }
        val brands = DesktopProfile.brands(engine, major, full)
        desktopMetadata = if (metadataOk) {
            UserAgentMetadata.Builder()
                .setBrandVersionList(brands.map { UserAgentMetadata.BrandVersion.Builder().setBrand(it.brand).setMajorVersion(it.major).setFullVersion(it.full).build() })
                .setFullVersion(full).setPlatform(DesktopProfile.PLATFORM).setPlatformVersion("").setArchitecture("x86")
                .setModel("").setMobile(false).setBitness(64).setWow64(false).build()
        } else null
        desktop = DesktopProfile.userAgentOverride(major, full, brands)
        desktopUa = DesktopProfile.userAgent(major)
    }

    private fun cached(tab: com.joking.jstudio_app.browser.WebTab): CdpSession? {
        val link = links[tab] ?: return null
        link.session?.takeIf { !it.closed.value }?.let { return it }
        if (!tab.destroyed && !link.lock.isLocked && retryAllowed(link)) scope.launch { attach(link) }
        return null
    }

    private fun retryAllowed(link: Link) =
        link.degradedAt == 0L || SystemClock.elapsedRealtime() - link.degradedAt >= DEGRADED_RETRY_MS

    private suspend fun attach(link: Link): CdpSession? = link.lock.withLock {
        link.session?.takeIf { !it.closed.value }?.let { return it }
        val tab = link.tab
        if (tab.destroyed || tab.crashed || links[tab] !== link || !retryAllowed(link)) return null
        val p = path() ?: return null
        val s = try {
            link.targetId?.let { reopen(p, it) } ?: find(p, link)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "attach tab ${tab.id}: ${e.message}")
            null
        }
        if (s == null) {
            link.degradedAt = SystemClock.elapsedRealtime()
            return null
        }
        link.session = s
        link.degradedAt = 0L
        link.configured = null
        link.metricsSet = false
        link.sessionScriptId = null
        runCatching { configure(link, s) }.onFailure { Log.w(TAG, "emulation on tab ${tab.id}: ${it.message}") }
        if (!link.everAttached && link.loadedBeforeAttach) {
            withContext(Dispatchers.Main) { if (!tab.destroyed) tab.view.reload() }
        }
        link.everAttached = true
        watch(link, s)
        s
    }

    private suspend fun configure(link: Link, s: CdpSession) {
        val (size, display) = withContext(Dispatchers.Main) {
            val v = link.tab.view
            (if (v.width > 0 && v.height > 0) v.width to v.height else DesktopProfile.HOST_WIDTH to DesktopProfile.HOST_HEIGHT) to (v.display?.displayId ?: -1)
        }
        val (w, h) = size
        val mobile = BrowserUa.isMobile()
        if (mobile) {
            runCatching { s.send("Emulation.clearUserAgentOverride", timeoutMs = CALL_TIMEOUT_MS) }
                .onFailure { Log.i(TAG, "clear UA override not applied on tab ${link.tab.id}: ${it.message}") }
            link.sessionScriptId?.let { id ->
                runCatching { s.send("Page.removeScriptToEvaluateOnNewDocument", buildJsonObject { put("identifier", id) }, timeoutMs = CALL_TIMEOUT_MS) }
                link.sessionScriptId = null
            }
        } else {
            desktop?.let { s.send("Emulation.setUserAgentOverride", it, timeoutMs = CALL_TIMEOUT_MS) }
            coroutineScope {
                DesktopProfile.emulationCalls().map { (m, p) ->
                    async {
                        runCatching { s.send(m, p, timeoutMs = CALL_TIMEOUT_MS) }
                            .onFailure { Log.i(TAG, "$m not applied on tab ${link.tab.id}: ${it.message}") }
                    }
                }.awaitAll()
            }
            if (link.sessionScriptId == null && !WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                link.sessionScriptId = runCatching {
                    s.send("Page.addScriptToEvaluateOnNewDocument", buildJsonObject { put("source", DesktopProfile.identityScript()) }, timeoutMs = CALL_TIMEOUT_MS)["identifier"]
                        ?.jsonPrimitive?.contentOrNull
                }.getOrNull()
            }
        }
        val hand = link.handOperated || mobile
        val fit = if (hand) null else DesktopProfile.fitScale(w, baseDpr(link, s, display).toFloat())
        DesktopProfile.viewportCall(handOperated = hand, w, h, fit).let { (m, p) -> s.send(m, p, timeoutMs = CALL_TIMEOUT_MS) }
        link.metricsSet = !hand
        link.emulatedDpr = if (hand) null else readDpr(s)
        s.inputScale = fit ?: 1.0
        link.inputScale = s.inputScale
        Log.i(TAG, if (mobile) "tab ${link.tab.id} mobile identity (native UA, no viewport emulation)"
        else if (hand) "tab ${link.tab.id} desktop identity without viewport emulation (hand-operated)"
        else "tab ${link.tab.id} desktop viewport fitted to ${w}x$h view px (scale $fit)")
        link.configured = false
    }

    private suspend fun baseDpr(link: Link, s: CdpSession, display: Int): Double {
        link.baseDpr?.takeIf { link.baseDprDisplay == display }?.let { return it }
        baseDprCache[display]?.let { v ->
            link.baseDpr = v
            link.baseDprDisplay = display
            return v
        }
        var v = if (link.metricsSet) {
            s.send("Emulation.clearDeviceMetricsOverride", timeoutMs = CALL_TIMEOUT_MS)
            link.metricsSet = false
            var cur: Double? = null
            val until = SystemClock.elapsedRealtime() + DPR_SETTLE_MS
            while (SystemClock.elapsedRealtime() < until) {
                cur = readDpr(s)
                if (cur != null && cur != link.emulatedDpr) break
                delay(DPR_POLL_MS)
            }
            cur
        } else readDpr(s)
        if (v == null || v <= 0) v = link.baseDpr ?: withContext(Dispatchers.Main) { link.tab.view.resources.displayMetrics.density.toDouble() }
        link.baseDpr = v
        link.baseDprDisplay = display
        if (v > 0) baseDprCache[display] = v
        return v
    }

    private suspend fun readDpr(s: CdpSession): Double? = runCatching {
        s.evaluate("devicePixelRatio", timeoutMs = CALL_TIMEOUT_MS)["value"]?.jsonPrimitive?.contentOrNull?.toDouble()
    }.getOrNull()

    private fun watch(link: Link, s: CdpSession) {
        scope.launch {
            s.closed.first { it }
            val tab = link.tab
            if (links[tab] !== link || tab.destroyed || tab.crashed || link.session !== s) return@launch
            link.session = null
            delay(RECONNECT_BACKOFF_MS)
            if (attach(link) == null) Log.w(TAG, "tab ${tab.id} lost its devtools session and could not reconnect: degraded")
        }
    }

    private suspend fun reopen(p: Path, targetId: String): CdpSession? {
        val t = CdpDiscovery.list(p.transport, socketName, timeoutMs = DISCOVERY_TIMEOUT_MS).firstOrNull { it.id == targetId } ?: return null
        val ws = t.webSocketDebuggerUrl ?: return null
        return connect(p, ws)
    }

    private suspend fun find(p: Path, link: Link): CdpSession? {
        val tab = link.tab
        val marker = UUID.randomUUID().toString()
        if (!mark(tab, marker)) return null
        val claimed = links.values.mapNotNull { l -> l.targetId.takeIf { l !== link } }.toSet()
        val tabUrl = withContext(Dispatchers.Main) { tab.view.url }
        val candidates = TargetMatch.candidates(CdpDiscovery.list(p.transport, socketName, timeoutMs = DISCOVERY_TIMEOUT_MS), claimed, tabUrl)
        for (t in candidates) {
            val s = connect(p, t.webSocketDebuggerUrl!!) ?: continue
            val v = runCatching {
                s.evaluate(TargetMatch.READ_SCRIPT, timeoutMs = MARK_TIMEOUT_MS)["value"]?.jsonPrimitive?.contentOrNull
            }.getOrNull()
            if (TargetMatch.isMarker(v, marker)) {
                runCatching { s.evaluate(TargetMatch.CLEAR_SCRIPT, timeoutMs = MARK_TIMEOUT_MS) }
                link.targetId = t.id
                return s
            }
            s.close()
        }
        Log.w(TAG, "no devtools target carries tab ${tab.id}'s marker (${candidates.size} candidates)")
        return null
    }

    private suspend fun connect(p: Path, webSocketUrl: String): CdpSession? =
        try {
            CdpSession.connect(p.transport, socketName, CdpDiscovery.webSocketPath(webSocketUrl), handshakeTimeoutMs = CONNECT_TIMEOUT_MS)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "devtools connect via ${p.route}: ${e.message}")
            null
        }

    private suspend fun mark(tab: com.joking.jstudio_app.browser.WebTab, marker: String): Boolean {
        val done = CompletableDeferred<Boolean>()
        withContext(Dispatchers.Main) {
            if (tab.destroyed) done.complete(false)
            else tab.view.evaluateJavascript(TargetMatch.markScript(marker)) { done.complete(true) }
        }
        return withTimeoutOrNull(MARK_TIMEOUT_MS) { done.await() } ?: false
    }

    private suspend fun path(): Path? = pathLock.withLock {
        path?.let { return it }
        if (directFailed) return publish(null, Route.None)
        val direct = DirectTransport()
        if (probe(direct)) return publish(Path(Route.Direct, direct), Route.Direct)
        directFailed = true
        Log.i(TAG, "direct devtools connection refused; browser input falls back to native")
        publish(null, Route.None)
    }

    private fun publish(p: Path?, r: Route): Path? {
        path = p
        _route.value = r
        _available.value = p != null
        return p
    }

    private suspend fun probe(t: CdpTransport): Boolean =
        runCatching { CdpDiscovery.version(t, socketName, timeoutMs = PROBE_TIMEOUT_MS) }.isSuccess

    fun onPageStarted(tab: com.joking.jstudio_app.browser.WebTab, url: String?) {
        val link = links[tab] ?: return
        if (url == null || !url.startsWith("http")) return
        link.loadedBeforeAttach = true
    }

    private class Path(val route: Route, val transport: CdpTransport)

    companion object {
        private const val TAG = "XimoraDevtools"

        @Volatile private var warmedDefaultUa: String? = null
        private val warmExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
            Thread(r, "ximora-webview-warm").apply { isDaemon = true }
        }

        fun warmUp(context: Context) {
            if (warmedDefaultUa != null) return
            val app = context.applicationContext
            runCatching {
                warmExecutor.execute {
                    if (warmedDefaultUa != null) return@execute
                    warmedDefaultUa = runCatching { WebSettings.getDefaultUserAgent(app) }.getOrNull()
                }
            }
        }
        private const val ATTACH_TIMEOUT_MS = 3_000L
        private const val BEFORE_LOAD_WAIT_MS = 2_500L
        private const val PROBE_TIMEOUT_MS = 2_000L
        private const val DISCOVERY_TIMEOUT_MS = 3_000L
        private const val CONNECT_TIMEOUT_MS = 2_000L
        private const val MARK_TIMEOUT_MS = 2_000L
        private const val CALL_TIMEOUT_MS = 3_000L
        private const val RECONNECT_BACKOFF_MS = 500L
        private const val DPR_SETTLE_MS = 500L
        private const val DPR_POLL_MS = 50L
        private const val DEGRADED_RETRY_MS = 60_000L
    }
}
