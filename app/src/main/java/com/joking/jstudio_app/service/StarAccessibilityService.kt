package com.joking.jstudio_app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.RequiresApi
import com.joking.jstudio_app.device.accessibility.AgentAccessibilityService
import com.joking.jstudio_app.util.FileLogger
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume

private val SELF_PACKAGE = "com.joking.jstudio_app"

class StarAccessibilityService : AgentAccessibilityService(), DeviceGateway {

    companion object {
        @Volatile
        var instance: StarAccessibilityService? = null
            private set

        @Volatile
        var lastSnapshot: ScreenSnapshot? = null

        const val SCREENSHOT_TIMEOUT_MS = 6_000L

        const val WAIT_POLL_MS = 200L

        const val SNAPSHOT_TTL_MS = 2_000L

        const val EVENT_THROTTLE_MS = 500L
    }

    private val contentVersion = AtomicLong(0L)

    @Volatile
    private var lastActivityName: String = ""

    private var lastEventTime = 0L

    @Volatile
    private var lastCaptureTime = 0L

    fun currentVersion(): Long = contentVersion.get()

    override fun currentActivityName(): String = lastActivityName

    fun currentForegroundPackage(): String? {
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return null
        return root.packageName?.toString()?.takeIf { it.isNotBlank() }
    }

    override fun isSnapshotStale(): Boolean {
        val snap = lastSnapshot ?: return true
        return System.currentTimeMillis() - lastCaptureTime > SNAPSHOT_TTL_MS
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        serviceInfo = (serviceInfo ?: AccessibilityServiceInfo()).apply {
            eventTypes = AccessibilityServiceInfo.DEFAULT or
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED or
                AccessibilityEvent.TYPE_WINDOWS_CHANGED or
                AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED or
                AccessibilityEvent.TYPE_VIEW_FOCUSED or
                AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            flags = flags or AccessibilityServiceInfo.DEFAULT or
                AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
            notificationTimeout = 200
        }
        logCapabilities()
    }

    private fun logCapabilities() {
        val caps = runCatching { serviceInfo?.capabilities ?: 0 }.getOrDefault(0)
        val canRetrieve = caps and AccessibilityServiceInfo.CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT != 0
        val canScreenshot = caps and AccessibilityServiceInfo.CAPABILITY_CAN_TAKE_SCREENSHOT != 0
        val canGesture = caps and AccessibilityServiceInfo.CAPABILITY_CAN_PERFORM_GESTURES != 0
        FileLogger.log(
            "accessibility",
            "无障碍服务已连接：读取窗口内容=$canRetrieve 截图=$canScreenshot 手势=$canGesture " +
                "capabilities=$caps flags=${runCatching { serviceInfo?.flags }.getOrNull()}",
        )
        if (!canRetrieve) {
            FileLogger.log(
                "accessibility",
                "警告：系统未授予「读取窗口内容」能力，读屏会返回 0 个元素。" +
                    "请在 系统设置-无障碍 里把「星梦」关闭后重新开启（旧授权沿用旧配置，改配置后必须重开）。",
            )
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        super.onAccessibilityEvent(event)
        val e = event ?: return
        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            e.className?.toString()?.substringAfterLast('.')?.let { lastActivityName = it }
        }
        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            e.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) {
            contentVersion.incrementAndGet()
            val now = System.currentTimeMillis()
            if (now - lastEventTime >= EVENT_THROTTLE_MS) {
                lastEventTime = now
                runCatching { lastSnapshot = capture() }.onFailure {
                    FileLogger.logError("accessibility", "事件节流内捕获失败", it)
                }
            }
        }
    }

    override fun onInterrupt() {
        FileLogger.log("accessibility", "无障碍服务被中断")
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) instance = null
        lastSnapshot = null
        FileLogger.log("accessibility", "无障碍服务已断开")
    }


    override fun capture(): ScreenSnapshot {
        val seen = java.util.IdentityHashMap<AccessibilityNodeInfo, Boolean>()
        val otherRoots = ArrayList<AccessibilityNodeInfo>()
        val selfRoots = ArrayList<AccessibilityNodeInfo>()
        fun addRoot(n: AccessibilityNodeInfo?) {
            if (n == null || seen.put(n, true) != null) return
            val pkg = n.packageName?.toString().orEmpty()
            if (pkg == SELF_PACKAGE) selfRoots.add(n) else otherRoots.add(n)
        }
        val wins = runCatching { windows }.getOrDefault(emptyList())
        val active = runCatching { rootInActiveWindow }.getOrNull()
        addRoot(active)
        wins.filter { runCatching { it.isActive }.getOrDefault(false) }
            .forEach { addRoot(runCatching { it.root }.getOrNull()) }
        if (otherRoots.isEmpty()) {
            wins.forEach { addRoot(runCatching { it.root }.getOrNull()) }
        }
        val useSelf = otherRoots.isEmpty() && selfRoots.isNotEmpty()
        val ordered = if (otherRoots.isNotEmpty()) otherRoots else selfRoots
        val nodes = ArrayList<UiNode>()
        val walked = intArrayOf(0)
        try {
            for (root in ordered) {
                if (nodes.size >= SCREEN_MAX_NODES || walked[0] >= SCREEN_MAX_WALKED_NODES) break
                collect(root, emptyList(), 0, nodes, walked)
            }
        } finally {
            ordered.forEach { runCatching { it.recycle() } }
        }
        val truncated = nodes.size >= SCREEN_MAX_NODES
        val trimmed = nodes.take(SCREEN_MAX_NODES)
        val activePkg = runCatching { active?.packageName?.toString() }.getOrNull().orEmpty()
        val pkg = if (!useSelf && activePkg.isNotBlank()) {
            activePkg
        } else {
            ordered.firstNotNullOfOrNull { it.packageName?.toString()?.takeIf { p -> p.isNotBlank() } }.orEmpty()
        }
        val metrics = resources.displayMetrics
        lastCaptureTime = System.currentTimeMillis()
        return ScreenSnapshot(
            packageName = pkg,
            appLabel = appLabelOf(pkg),
            activityName = if (useSelf) "" else lastActivityName,
            nodes = trimmed,
            capturedAt = lastCaptureTime,
            isSelfUi = useSelf,
            windowCount = ordered.size,
            screenWidth = metrics.widthPixels,
            screenHeight = metrics.heightPixels,
            truncated = truncated,
            emptyReason = ScreenSnapshot.emptyReasonOf(trimmed, ordered.size, walked[0]),
            walkedNodes = walked[0],
        )
    }

    private fun appLabelOf(pkg: String): String {
        if (pkg.isBlank()) return ""
        return runCatching {
            val pm = packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault("")
    }

    private fun collect(
        node: AccessibilityNodeInfo,
        path: List<Int>,
        depth: Int,
        out: ArrayList<UiNode>,
        walked: IntArray,
    ) {
        if (out.size >= SCREEN_MAX_NODES || walked[0] >= SCREEN_MAX_WALKED_NODES) return
        walked[0]++
        if (runCatching { node.isVisibleToUser }.getOrDefault(true)) {
            val text = node.text?.toString().orEmpty()
            val desc = node.contentDescription?.toString().orEmpty()
            val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching { node.hintText?.toString() }.getOrNull().orEmpty()
            } else {
                ""
            }
            val clickable = node.isClickable
            val scrollable = node.isScrollable
            val editable = node.isEditable
            val checkable = node.isCheckable
            val important = text.isNotBlank() || desc.isNotBlank() || hint.isNotBlank() ||
                clickable || editable || scrollable || checkable
            if (important) {
                val b = Rect()
                node.getBoundsInScreen(b)
                val checked = if (checkable) runCatching { node.isChecked }.getOrDefault(false) else false
                out.add(
                    UiNode(
                        index = out.size,
                        path = path,
                        className = node.className?.toString().orEmpty().substringAfterLast('.'),
                        viewId = node.viewIdResourceName?.toString().orEmpty().substringAfterLast('/'),
                        text = text.take(SCREEN_NODE_STORE_CHARS),
                        desc = desc.take(SCREEN_NODE_STORE_CHARS),
                        hint = hint.take(SCREEN_NODE_STORE_CHARS),
                        labelTotal = maxOf(text.length, desc.length, hint.length),
                        left = b.left, top = b.top, right = b.right, bottom = b.bottom,
                        clickable = clickable,
                        longClickable = runCatching { node.isLongClickable }.getOrDefault(false),
                        editable = editable,
                        scrollable = scrollable,
                        checkable = checkable,
                        checked = checked,
                        enabled = runCatching { node.isEnabled }.getOrDefault(true),
                        focused = runCatching { node.isFocused }.getOrDefault(false),
                        selected = runCatching { node.isSelected }.getOrDefault(false),
                        password = runCatching { node.isPassword }.getOrDefault(false),
                        depth = depth,
                    ),
                )
            }
        }
        val childCount = runCatching { node.childCount }.getOrDefault(0)
        for (i in 0 until childCount) {
            if (out.size >= SCREEN_MAX_NODES || walked[0] >= SCREEN_MAX_WALKED_NODES) return
            val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
            collect(child, path + i, depth + 1, out, walked)
        }
    }

    suspend fun takeScreenBitmap(): android.graphics.Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return try {
            withTimeoutOrNull(SCREENSHOT_TIMEOUT_MS + 2_000L) {
                suspendCancellableCoroutine { cont ->
                    val callback = object : TakeScreenshotCallback {
                        @RequiresApi(Build.VERSION_CODES.R)
                        override fun onSuccess(screenshot: ScreenshotResult) {
                            val bmp = try {
                                val buffer = screenshot.hardwareBuffer
                                val cs = screenshot.colorSpace
                                if (buffer != null && cs != null) {
                                    android.graphics.Bitmap.wrapHardwareBuffer(buffer, cs)
                                        ?.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
                                } else {
                                    null
                                }
                            } catch (e: Exception) {
                                null
                            } finally {
                                runCatching { screenshot.hardwareBuffer?.close() }
                            }
                            if (cont.isActive) cont.resume(bmp)
                        }

                        override fun onFailure(errorCode: Int) {
                            FileLogger.log("accessibility", "截图失败 code=$errorCode")
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                    runCatching {
                        takeScreenshot(
                            Display.DEFAULT_DISPLAY,
                            androidx.core.content.ContextCompat.getMainExecutor(applicationContext),
                            callback,
                        )
                    }.onFailure {
                        FileLogger.logError("accessibility", "截图调用异常", it)
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        } catch (e: Exception) {
            null
        }
    }


    private fun roots(): List<AccessibilityNodeInfo> {
        val seen = java.util.IdentityHashMap<AccessibilityNodeInfo, Boolean>()
        val other = ArrayList<AccessibilityNodeInfo>()
        val self = ArrayList<AccessibilityNodeInfo>()
        fun add(n: AccessibilityNodeInfo?) {
            if (n == null || seen.put(n, true) != null) return
            if (n.packageName?.toString() == SELF_PACKAGE) self.add(n) else other.add(n)
        }
        add(runCatching { rootInActiveWindow }.getOrNull())
        val wins = runCatching { windows }.getOrDefault(emptyList())
        wins.filter { runCatching { it.isActive }.getOrDefault(false) }
            .forEach { add(runCatching { it.root }.getOrNull()) }
        if (other.isEmpty()) wins.forEach { add(runCatching { it.root }.getOrNull()) }
        return other + self
    }

    private fun <T> withRoots(block: (List<AccessibilityNodeInfo>) -> T): T {
        val roots = roots()
        return try {
            block(roots)
        } finally {
            roots.forEach { runCatching { it.recycle() } }
        }
    }

    private fun nodeAtPath(root: AccessibilityNodeInfo, path: List<Int>): AccessibilityNodeInfo? {
        var cur: AccessibilityNodeInfo = root
        for (step in path) {
            cur = runCatching { cur.getChild(step) }.getOrNull() ?: return null
        }
        return cur
    }

    override fun findNodeByIndex(index: Int): AccessibilityNodeInfo? {
        if (isSnapshotStale()) return null
        val node = lastSnapshot?.nodes?.firstOrNull { it.index == index } ?: return null
        return withRoots { roots ->
            for (root in roots) {
                val byPath = nodeAtPath(root, node.path)
                if (byPath != null && byPath.isVisibleToUser) return@withRoots byPath
            }
            for (root in roots) {
                findNodeAt(root, node.centerX(), node.centerY())?.let { return@withRoots it }
            }
            null
        }
    }

    override fun findNodeByText(query: String, editableOnly: Boolean): AccessibilityNodeInfo? {
        val q = query.trim()
        if (q.isEmpty()) return null
        val matches = ArrayList<AccessibilityNodeInfo>()
        return withRoots { roots ->
            for (root in roots) {
                collectMatches(root, q, editableOnly, matches)
                if (matches.size >= 8) break
            }
            matches.firstOrNull { it.isClickable }
                ?: matches.firstOrNull { it.isEditable }
                ?: matches.firstOrNull()
        }
    }

    private fun collectMatches(
        node: AccessibilityNodeInfo,
        q: String,
        editableOnly: Boolean,
        out: MutableList<AccessibilityNodeInfo>,
    ) {
        if (out.size >= 8) return
        if (runCatching { node.isVisibleToUser }.getOrDefault(true) &&
            (!editableOnly || node.isEditable)
        ) {
            val hay = buildString {
                append(node.text?.toString().orEmpty()).append(' ')
                append(node.contentDescription?.toString().orEmpty())
            }
            if (hay.contains(q, ignoreCase = true)) out.add(node)
        }
        for (i in 0 until runCatching { node.childCount }.getOrDefault(0)) {
            val c = runCatching { node.getChild(i) }.getOrNull() ?: continue
            collectMatches(c, q, editableOnly, out)
            if (out.size >= 8) return
        }
    }

    private fun findNodeAt(node: AccessibilityNodeInfo, x: Int, y: Int): AccessibilityNodeInfo? {
        val b = Rect()
        node.getBoundsInScreen(b)
        if (!b.contains(x, y)) return null
        for (i in 0 until runCatching { node.childCount }.getOrDefault(0)) {
            val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
            findNodeAt(child, x, y)?.let { return it }
        }
        return node
    }

    fun describeNode(node: AccessibilityNodeInfo): String {
        val text = node.text?.toString().orEmpty()
        val desc = node.contentDescription?.toString().orEmpty()
        return (text.ifBlank { desc }).take(40)
    }


    override fun clickNode(node: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = node
        var depth = 0
        while (cur != null && depth < 6) {
            if (cur.isClickable && runCatching { cur.isEnabled }.getOrDefault(true)) {
                return runCatching { cur.performAction(AccessibilityNodeInfo.ACTION_CLICK) }.getOrDefault(false)
            }
            cur = runCatching { cur.parent }.getOrNull()
            depth++
        }
        return false
    }

    override fun longClickNode(node: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = node
        var depth = 0
        while (cur != null && depth < 6) {
            if (runCatching { cur.isLongClickable }.getOrDefault(false)) {
                return runCatching { cur.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK) }
                    .getOrDefault(false)
            }
            if (cur.isClickable && depth > 0) {
                return false
            }
            cur = runCatching { cur.parent }.getOrNull()
            depth++
        }
        return false
    }

    override fun scrollNode(node: AccessibilityNodeInfo, forward: Boolean): Boolean {
        val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        var cur: AccessibilityNodeInfo? = node
        var depth = 0
        while (cur != null && depth < 6) {
            if (runCatching { cur.isScrollable }.getOrDefault(false)) {
                return runCatching { cur.performAction(action) }.getOrDefault(false)
            }
            cur = runCatching { cur.parent }.getOrNull()
            depth++
        }
        return false
    }

    fun focusNode(node: AccessibilityNodeInfo): Boolean =
        runCatching {
            node.performAction(AccessibilityNodeInfo.ACTION_FOCUS) &&
                node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }.getOrDefault(false)

    override fun pressBack(): Boolean =
        runCatching { performGlobalAction(GLOBAL_ACTION_BACK) }.getOrDefault(false)

    override fun pressHome(): Boolean =
        runCatching { performGlobalAction(GLOBAL_ACTION_HOME) }.getOrDefault(false)

    override fun pressRecents(): Boolean =
        runCatching { performGlobalAction(GLOBAL_ACTION_RECENTS) }.getOrDefault(false)

    override fun openNotifications(): Boolean =
        runCatching { performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) }.getOrDefault(false)

    override suspend fun tap(x: Int, y: Int): Boolean {
        val path = Path().apply { moveTo(x.toFloat(), y.toFloat()) }
        return gesture(listOf(Stroke(path, 0L, 60L)))
    }

    override suspend fun longPress(x: Int, y: Int, durationMs: Long): Boolean {
        val path = Path().apply { moveTo(x.toFloat(), y.toFloat()) }
        return gesture(listOf(Stroke(path, 0L, durationMs)))
    }

    override suspend fun swipe(dir: String): Boolean {
        val m = resources.displayMetrics
        val geo = SwipeGeometry.forDirection(dir, m.widthPixels, m.heightPixels) ?: return false
        return swipe(geo.from.x, geo.from.y, geo.to.x, geo.to.y, geo.durationMs)
    }

    override suspend fun swipe(fromX: Int, fromY: Int, toX: Int, toY: Int, durationMs: Long): Boolean {
        val m = resources.displayMetrics
        val geo = SwipeGeometry.custom(fromX, fromY, toX, toY, m.widthPixels, m.heightPixels, durationMs)
            ?: return false
        val path = Path().apply {
            moveTo(geo.from.x.toFloat(), geo.from.y.toFloat())
            lineTo(geo.to.x.toFloat(), geo.to.y.toFloat())
        }
        return gesture(listOf(Stroke(path, 0L, geo.durationMs)))
    }

    override fun setTextByIndex(index: Int, text: String): Boolean {
        val target = findNodeByIndex(index) ?: return false
        return setTextOn(target, text)
    }

    override fun setTextByLabel(query: String, text: String): Boolean {
        val target = findNodeByText(query, editableOnly = true)
            ?: findNodeByText(query)
            ?: return false
        return setTextOn(target, text)
    }

    private fun setTextOn(target: AccessibilityNodeInfo, text: String): Boolean {
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return runCatching {
            target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args) ||
                target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT)
        }.getOrDefault(false)
    }

    override fun typeText(text: String): Boolean = setTextOnFocused(text)

    fun setTextOnFocused(text: String): Boolean {
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return false
        val focus = runCatching { root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull()
            ?: findFirstEditable(root)
        val target = focus ?: return false
        return setTextOn(target, text)
    }

    override fun submitFocused(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return false
        val focus = runCatching { root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull()
            ?: findFirstEditable(root) ?: return false
        return runCatching {
            focus.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        }.getOrDefault(false)
    }

    fun focusedEditableLabel(): String {
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return ""
        val focus = runCatching { root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull()
            ?: return ""
        return (focus.text?.toString().orEmpty() + " " + focus.contentDescription?.toString().orEmpty() +
            " " + focus.viewIdResourceName?.toString().orEmpty()).take(120)
    }

    fun focusedIsPassword(): Boolean {
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return false
        val focus = runCatching { root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull()
            ?: return false
        return runCatching { focus.isPassword }.getOrDefault(false)
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isEditable) return node
        for (i in 0 until runCatching { node.childCount }.getOrDefault(0)) {
            val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
            findFirstEditable(child)?.let { return it }
        }
        return null
    }


    suspend fun awaitSettle(maxMs: Long, pollMs: Long = 100L) {
        val deadline = System.currentTimeMillis() + maxMs.coerceAtLeast(pollMs)
        var version = currentVersion()
        var stable = 0
        while (System.currentTimeMillis() < deadline) {
            delay(pollMs)
            val v = currentVersion()
            if (v == version) {
                stable++
                if (stable >= 2) return
            } else {
                version = v
                stable = 0
            }
        }
    }

    override suspend fun waitFor(
        timeoutMs: Long,
        untilText: String?,
        untilPackage: String?,
    ): ScreenSnapshot? {
        val deadline = System.currentTimeMillis() + timeoutMs.coerceIn(200L, 60_000L)
        var version = currentVersion()
        var stable = 0
        while (System.currentTimeMillis() < deadline) {
            delay(WAIT_POLL_MS)
            val v = currentVersion()
            if (v == version) {
                stable++
                if (untilText == null && untilPackage == null && stable >= 2) {
                    return lastSnapshot ?: capture()
                }
            } else {
                version = v
                stable = 0
            }
            val snap = lastSnapshot ?: runCatching { capture() }.getOrNull() ?: continue
            val textOk = untilText.isNullOrBlank() ||
                snap.nodes.any { it.label().contains(untilText, ignoreCase = true) }
            val pkgOk = untilPackage.isNullOrBlank() ||
                snap.packageName.contains(untilPackage, ignoreCase = true) ||
                snap.appLabel.contains(untilPackage, ignoreCase = true)
            if (textOk && pkgOk && stable >= 1) return snap
        }
        return lastSnapshot
    }


    private class Stroke(val path: Path, val startMs: Long, val durationMs: Long)

    private suspend fun gesture(strokes: List<Stroke>): Boolean =
        suspendCancellableCoroutine { cont ->
            val builder = GestureDescription.Builder()
            strokes.forEach { builder.addStroke(GestureDescription.StrokeDescription(it.path, it.startMs, it.durationMs)) }
            val ok = runCatching {
                dispatchGesture(builder.build(), object : GestureResultCallback() {
                    override fun onCompleted(g: GestureDescription?) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onCancelled(g: GestureDescription?) {
                        if (cont.isActive) cont.resume(false)
                    }
                }, null)
            }.getOrDefault(false)
            if (!ok && cont.isActive) cont.resume(false)
        }
}
