package com.joking.ximora.service


const val SCREEN_RENDER_CHARS = 16_000

const val SCREEN_NODE_TEXT_CHARS = 2_000

const val SCREEN_NODE_STORE_CHARS = 20_000

const val SCREEN_MAX_NODES = 600

const val SCREEN_MAX_WALKED_NODES = 8_000

private const val MAX_INDENT_DEPTH = 6

data class UiNode(
    val index: Int,
    val path: List<Int>,
    val className: String,
    val viewId: String,
    val text: String,
    val desc: String,
    val hint: String,
    val labelTotal: Int = 0,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val clickable: Boolean,
    val longClickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val checkable: Boolean,
    val checked: Boolean,
    val enabled: Boolean,
    val focused: Boolean,
    val selected: Boolean,
    val password: Boolean,
    val depth: Int,
) {
    fun centerX(): Int = (left + right) / 2

    fun centerY(): Int = (top + bottom) / 2

    fun width(): Int = right - left

    fun height(): Int = bottom - top

    fun label(): String = text.ifBlank { desc }.ifBlank { hint }

    fun role(): String = when {
        password -> "密码框"
        editable -> "输入框"
        checkable -> when {
            className.contains("Switch") || className.contains("Toggle") -> "开关"
            className.contains("CheckBox") -> "复选框"
            className.contains("Radio") -> "单选"
            else -> "可勾选"
        }
        scrollable && !clickable -> "列表"
        className.contains("Button") -> "按钮"
        className.contains("ImageView") -> "图片"
        className.contains("TextView") -> "文本"
        scrollable -> "列表"
        clickable -> "可点"
        else -> className.ifBlank { "元素" }
    }

    fun states(): String = buildString {
        if (clickable) append("点击 ")
        if (longClickable && !clickable) append("长按 ")
        if (scrollable) append("滚动 ")
        if (checkable) append(if (checked) "已选 " else "未选 ")
        if (selected && !checkable) append("选中 ")
        if (focused) append("聚焦 ")
        if (!enabled) append("不可用 ")
    }.trim()
}

enum class EmptyReason {
    NONE,

    NO_WINDOW,

    EMPTY_TREE,

    ALL_FILTERED,
}

data class ScreenSnapshot(
    val packageName: String,
    val appLabel: String = "",
    val activityName: String = "",
    val nodes: List<UiNode>,
    val capturedAt: Long,
    val isSelfUi: Boolean = false,
    val windowCount: Int = 0,
    val screenWidth: Int = 0,
    val screenHeight: Int = 0,
    val truncated: Boolean = false,
    val emptyReason: EmptyReason = EmptyReason.NONE,
    val walkedNodes: Int = 0,
) {
    companion object {
        fun empty(): ScreenSnapshot = ScreenSnapshot(
            packageName = "",
            nodes = emptyList(),
            capturedAt = 0L,
        )

        fun emptyReasonOf(nodes: List<UiNode>, windowCount: Int, walkedNodes: Int): EmptyReason = when {
            nodes.isNotEmpty() -> EmptyReason.NONE
            windowCount == 0 -> EmptyReason.NO_WINDOW
            walkedNodes == 0 -> EmptyReason.EMPTY_TREE
            else -> EmptyReason.ALL_FILTERED
        }
    }
    val scrollableCount: Int get() = nodes.count { it.scrollable }

    private fun header(): String = buildString {
        append("【当前界面】")
        append(appLabel.ifBlank { packageName.ifBlank { "未知应用" } })
        if (appLabel.isNotBlank() && packageName.isNotBlank()) append("（").append(packageName).append("）")
        if (activityName.isNotBlank()) append(" · 页面 ").append(activityName)
        if (screenWidth > 0 && screenHeight > 0) {
            append(" · 屏幕 ").append(screenWidth).append("x").append(screenHeight)
        }
        append(" · 元素 ").append(nodes.size).append(" 个")
        if (windowCount > 1) append(" · 窗口 ").append(windowCount).append(" 个")
        if (scrollableCount > 0) append(" · 可滚动区域 ").append(scrollableCount).append(" 个")
    }

    fun render(offset: Int = 0): String {
        val head = header()
        if (nodes.isEmpty()) return head + "\n" + emptyDiagnosis()
        val start = offset.coerceIn(0, nodes.size)
        if (start >= nodes.size) {
            return head + "\n（offset=$start 已超过元素总数 ${nodes.size}；界面可能已变化，重新读屏请省略 offset）"
        }
        val sb = StringBuilder(head)
        if (isSelfUi) {
            sb.append("\n（这是星梦(Ximora)应用自身界面，可直接用下列序号 screen_tap/screen_type 操作；如需操作其它应用先 app_launch）")
        }
        var i = start
        while (i < nodes.size) {
            val line = renderNode(nodes[i])
            if (sb.length + line.length > SCREEN_RENDER_CHARS && i > start) break
            sb.append(line)
            i++
        }
        if (i < nodes.size) {
            sb.append("\n…（已显示序号 ").append(start).append("–").append(i - 1)
                .append("，共 ").append(nodes.size).append(" 个元素；继续读下一页用 screen_read offset=")
                .append(i).append("）")
        }
        if (truncated) {
            sb.append("\n（界面元素极多，本次只收集了前 ").append(nodes.size)
                .append(" 个；可 screen_swipe 滚动让更多元素进入屏幕后再读，或用 screenshot 配合坐标操作）")
        }
        sb.append("\n操作：screen_tap（node 序号 / text 标签片段 / 坐标）；输入 screen_type；")
            .append("滚动 screen_swipe；系统键 screen_key；")
            .append("连续多步操作（连点/连滑/输入后点击）合并成 screen_batch 一次执行，省去逐轮往返。")
        return sb.toString()
    }

    private fun emptyDiagnosis(): String = when (emptyReason) {
        EmptyReason.NO_WINDOW ->
            "未捕获到界面元素：系统没有返回任何窗口/根节点（窗口 $windowCount 个）。" +
                "这通常是无障碍服务的能力未真正生效——请在 系统设置-无障碍 里把「星梦(Ximora)」关掉再重新开启" +
                "（旧授权会沿用当时的服务配置，改配置后必须重开一次才生效），然后重新 screen_read。" +
                "若重开后仍是 0 窗口，请把这条信息告诉用户。"

        EmptyReason.EMPTY_TREE ->
            "未捕获到界面元素：拿到了窗口但窗口内没有可遍历节点（窗口 $windowCount 个）。" +
                "目标应用没有向无障碍框架暴露节点树（自绘 UI、游戏、部分 WebView 常见）。" +
                if (isSelfUi) {
                    "当前前景是星梦(Ximora)自己，界面可能尚未渲染完成，稍等后重试 screen_read。"
                } else {
                    "Android 11+ 请改用 screenshot 工具截图识别界面。"
                }

        EmptyReason.ALL_FILTERED ->
            "未捕获到界面元素：遍历到 $walkedNodes 个节点但全部被过滤" +
                "（不可见且既无文字也无动作，多为离屏缓存或纯装饰容器）。" +
                "可稍等界面稳定后重试 screen_read；若反复如此，请改用 screenshot 工具截图识别。"

        EmptyReason.NONE -> if (isSelfUi) {
            "前景是星梦(Ximora)自己的窗口，但没有读到元素（界面可能尚未渲染完成）。稍等后重试 screen_read。"
        } else {
            "未捕获到界面元素（窗口 $windowCount 个）。Android 11+ 请改用 screenshot 工具截图识别界面。"
        }
    }

    private fun renderNode(n: UiNode): String = buildString {
        append("\n")
        repeat(n.depth.coerceAtMost(MAX_INDENT_DEPTH)) { append("  ") }
        append(n.index).append(". [").append(n.role()).append("] ")
        val text = n.label()
        if (text.isBlank()) {
            append("(无文字)")
        } else if (text.length > SCREEN_NODE_TEXT_CHARS) {
            val total = if (n.labelTotal > text.length) n.labelTotal else text.length
            append(text.take(SCREEN_NODE_TEXT_CHARS))
                .append("…（本节点文本共 ").append(total).append(" 字，此处显示前 ")
                .append(SCREEN_NODE_TEXT_CHARS).append(" 字）")
        } else {
            append(text)
        }
        val st = n.states()
        if (st.isNotBlank()) append("（").append(st).append("）")
        if (n.viewId.isNotBlank()) append(" #").append(n.viewId)
        append(" @").append(n.centerX()).append(",").append(n.centerY())
    }
}

object SwipeGeometry {

    val DIRECTIONS = listOf("up", "down", "left", "right")

    private const val FAR = 0.72f
    private const val NEAR = 0.28f
    private const val DEFAULT_DURATION_MS = 300L

    data class Point(val x: Int, val y: Int)

    data class Swipe(val from: Point, val to: Point, val durationMs: Long)

    fun forDirection(dir: String, width: Int, height: Int): Swipe? {
        if (width <= 0 || height <= 0) return null
        val cx = width / 2
        val cy = height / 2
        val farY = (height * FAR).toInt()
        val nearY = (height * NEAR).toInt()
        val farX = (width * FAR).toInt()
        val nearX = (width * NEAR).toInt()
        return when (dir.lowercase()) {
            "up" -> Swipe(Point(cx, farY), Point(cx, nearY), DEFAULT_DURATION_MS)
            "down" -> Swipe(Point(cx, nearY), Point(cx, farY), DEFAULT_DURATION_MS)
            "left" -> Swipe(Point(farX, cy), Point(nearX, cy), DEFAULT_DURATION_MS)
            "right" -> Swipe(Point(nearX, cy), Point(farX, cy), DEFAULT_DURATION_MS)
            else -> null
        }
    }

    fun custom(
        fromX: Int,
        fromY: Int,
        toX: Int,
        toY: Int,
        width: Int,
        height: Int,
        durationMs: Long = DEFAULT_DURATION_MS,
    ): Swipe? {
        if (width <= 0 || height <= 0) return null
        val from = Point(fromX.coerceIn(0, width - 1), fromY.coerceIn(0, height - 1))
        val to = Point(toX.coerceIn(0, width - 1), toY.coerceIn(0, height - 1))
        if (from == to) return null
        return Swipe(from, to, durationMs.coerceIn(50L, 3_000L))
    }
}
