package com.joking.jstudio_app.agent.tools

import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import com.joking.jstudio_app.service.ScreenSnapshot
import com.joking.jstudio_app.service.StarAccessibilityService
import com.joking.jstudio_app.service.UiNode
import com.joking.jstudio_app.util.FileLogger
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject


data class BatchStep(
    val action: String,
    val args: Map<String, Any?>,
)

object ScreenBatchPlan {

    val ACTIONS = setOf("tap", "type", "swipe", "key", "wait")

    const val MAX_STEPS = 10

    fun parse(args: Map<String, Any?>): Pair<List<BatchStep>, String?> {
        val raw = args["steps"] as? List<*>
            ?: return emptyList<BatchStep>() to "缺少 steps（数组，每项 {action,...}，最多 $MAX_STEPS 步）。"
        if (raw.isEmpty()) return emptyList<BatchStep>() to "steps 为空。"
        if (raw.size > MAX_STEPS) return emptyList<BatchStep>() to "steps 最多 $MAX_STEPS 步（收到 ${raw.size} 步）；拆成多次调用。"

        val steps = ArrayList<BatchStep>(raw.size)
        raw.forEachIndexed { i, item ->
            val m = item as? Map<*, *>
                ?: return emptyList<BatchStep>() to "第 ${i + 1} 步不是对象（应为 {\"action\":...}）。"
            val action = (m["action"] as? String)?.trim().orEmpty()
            if (action !in ACTIONS) {
                return emptyList<BatchStep>() to "第 ${i + 1} 步 action 非法：$action（可选 tap/type/swipe/key/wait）。"
            }
            val stepArgs = m.entries.associate { (k, v) -> k.toString() to v }
            val err = validate(action, stepArgs)
            if (err != null) return emptyList<BatchStep>() to "第 ${i + 1} 步（$action）：$err"
            steps.add(BatchStep(action, stepArgs))
        }
        return steps to null
    }

    fun validate(action: String, a: Map<String, Any?>): String? = when (action) {
        "tap" -> {
            val hasText = !(a["text"] as? String).isNullOrBlank()
            val hasNode = a["node"] is Number
            val hasXY = a["x"] is Number && a["y"] is Number
            if (!hasText && !hasNode && !hasXY) "缺少目标：text / node / x+y 至少传一个" else null
        }
        "type" -> if ((a["text"] as? String) == null) "缺少要输入的文本（text）" else null
        "swipe" -> {
            val hasDir = (a["dir"] as? String) != null
            val hasFromTo = a["from_x"] is Number && a["from_y"] is Number && a["to_x"] is Number && a["to_y"] is Number
            if (!hasDir && !hasFromTo) "缺少滑动参数：dir 或 from_x/from_y/to_x/to_y" else null
        }
        "key" -> {
            val key = a["key"] as? String
            if (key !in setOf("back", "home", "recents", "notifications")) "key 仅支持 back/home/recents/notifications" else null
        }
        else -> null
    }

    fun swipeTimes(a: Map<String, Any?>): Int = ((a["times"] as? Number)?.toInt() ?: 1).coerceIn(1, 5)

    fun waitMs(a: Map<String, Any?>): Long = ((a["ms"] as? Number)?.toLong() ?: 500L).coerceIn(50L, 5_000L)

    fun settleMs(args: Map<String, Any?>): Long = ((args["settle_ms"] as? Number)?.toLong() ?: 350L).coerceIn(100L, 1_500L)

    fun describe(step: BatchStep): String = when (step.action) {
        "tap" -> {
            val a = step.args
            val target = (a["text"] as? String)?.let { "「$it」" }
                ?: (a["node"] as? Number)?.let { "序号 ${it.toInt()}" }
                ?: "坐标(${a["x"]},${a["y"]})"
            (if (a["long"] as? Boolean == true) "长按" else "点击") + target
        }
        "type" -> "输入「${((step.args["text"] as? String) ?: "").take(20)}」"
        "swipe" -> {
            val dir = step.args["dir"] as? String
            if (dir != null) "滑动 $dir×${swipeTimes(step.args)}"
            else "滑动(${step.args["from_x"]},${step.args["from_y"]})→(${step.args["to_x"]},${step.args["to_y"]})"
        }
        "key" -> "按键 ${step.args["key"]}"
        else -> "等待 ${waitMs(step.args)}ms"
    }
}

class ScreenBatchTool : Tool {

    override val name: String = "screen_batch"

    override val description: String =
        "在一次调用里按顺序执行多步屏幕操作（最多 10 步），适合连续点击、连续翻页/滑动等重复操作——" +
            "比逐步调用快得多（每步少等一轮模型往返）。步骤 action：" +
            "tap（text/node/x+y，long 长按）、type（text 必填，node/label 定位，submit 回车）、" +
            "swipe（dir=up/down/left/right + times 重复次数，或 from_x/from_y/to_x/to_y + duration_ms）、" +
            "key（back/home/recents/notifications）、wait（ms，等界面加载）。" +
            "settle_ms 为步间等界面稳定的时间（默认 350）。" +
            "需手机操作为「允许控制」模式，被拒时告知用户开启路径，不要重试。" +
            "命中敏感目标（支付/发送/删除等）的步骤会在执行前停下，请再用 screen_tap/screen_type 单独处理；" +
            "某步失败即中止后续步骤。结束后用 screen_read 确认结果。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("steps") {
                put("type", "array")
                put("description", "按序执行的步骤数组，每项 {\"action\":\"tap|type|swipe|key|wait\", ...参数}")
            }
            putJsonObject("settle_ms") {
                put("type", "integer")
                put("description", "步间等界面稳定的时间（毫秒，100-1500，默认 350）")
            }
        }
    }

    override val timeoutMs: Long get() = 9_999_000L

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        modeGate(ctx, needsControl = true)?.let { return it }
        val (svc, err) = serviceOrError()
        if (svc == null) return err ?: requireAccessibilityService()
        ctx.checkCancelled()

        val (steps, parseErr) = ScreenBatchPlan.parse(args)
        if (parseErr != null) return "screen_batch 参数有误：$parseErr"
        val settleMs = ScreenBatchPlan.settleMs(args)

        var snapshot: ScreenSnapshot? = null
        fun ensureSnapshot(): ScreenSnapshot? {
            if (snapshot == null) {
                snapshot = runCatching { svc.capture() }.getOrNull() ?: return null
                StarAccessibilityService.lastSnapshot = snapshot
            }
            return snapshot
        }

        fun resolveTargetNode(text: String, nodeIndex: Int?): UiNode? {
            val snap = ensureSnapshot() ?: return null
            return when {
                text.isNotBlank() -> snap.nodes.firstOrNull {
                    it.clickable && (it.text.contains(text, true) || it.desc.contains(text, true))
                } ?: snap.nodes.firstOrNull { it.label().contains(text, true) }
                nodeIndex != null -> snap.nodes.firstOrNull { it.index == nodeIndex }
                else -> null
            }
        }

        suspend fun doTap(a: Map<String, Any?>): Boolean {
            val text = (a["text"] as? String)?.trim().orEmpty()
            val nodeIndex = (a["node"] as? Number)?.toInt()
            val isLong = a["long"] as? Boolean ?: false
            val x = (a["x"] as? Number)?.toInt()
            val y = (a["y"] as? Number)?.toInt()

            if (text.isBlank() && nodeIndex == null) {
                if (x == null || y == null) return false
                return if (isLong) svc.longPress(x, y) else svc.tap(x, y)
            }

            val target = resolveTargetNode(text, nodeIndex) ?: return false
            val node = svc.findNodeByIndex(target.index)
                ?: run {
                    val fresh = runCatching { svc.capture() }.getOrNull()
                    if (fresh != null) {
                        snapshot = fresh
                        StarAccessibilityService.lastSnapshot = fresh
                    }
                    svc.findNodeByIndex(target.index)
                }
            ?: return if (isLong) svc.longPress(target.centerX(), target.centerY())
            else svc.tap(target.centerX(), target.centerY())
            val semantic = if (isLong) svc.longClickNode(node) else svc.clickNode(node)
            return if (semantic) true
            else if (isLong) svc.longPress(target.centerX(), target.centerY())
            else svc.tap(target.centerX(), target.centerY())
        }

        suspend fun doType(a: Map<String, Any?>): Boolean {
            val text = (a["text"] as? String) ?: return false
            val nodeIndex = (a["node"] as? Number)?.toInt()
            val label = (a["label"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            val done = when {
                nodeIndex != null -> svc.setTextByIndex(nodeIndex, text)
                label != null -> svc.setTextByLabel(label, text)
                else -> svc.setTextOnFocused(text)
            }
            if (!done) return false
            if (a["submit"] as? Boolean == true) svc.submitFocused()
            return true
        }

        suspend fun doSwipe(a: Map<String, Any?>): Boolean {
            val dir = a["dir"] as? String
            return if (dir != null) {
                val times = ScreenBatchPlan.swipeTimes(a)
                for (i in 0 until times) {
                    if (!svc.swipe(dir)) return false
                    if (i != times - 1) delay(150)
                }
                true
            } else {
                val fromX = (a["from_x"] as? Number)?.toInt() ?: return false
                val fromY = (a["from_y"] as? Number)?.toInt() ?: return false
                val toX = (a["to_x"] as? Number)?.toInt() ?: return false
                val toY = (a["to_y"] as? Number)?.toInt() ?: return false
                val duration = (a["duration_ms"] as? Number)?.toLong() ?: 300L
                svc.swipe(fromX, fromY, toX, toY, duration)
            }
        }

        fun doKey(a: Map<String, Any?>): Boolean = when (a["key"] as? String) {
            "back" -> svc.pressBack()
            "home" -> svc.pressHome()
            "recents" -> svc.pressRecents()
            "notifications" -> svc.openNotifications()
            else -> false
        }

        suspend fun resolveSensitiveLabel(step: BatchStep): String? {
            when (step.action) {
                "tap" -> {
                    val a = step.args
                    val text = (a["text"] as? String)?.trim().orEmpty()
                    val nodeIndex = (a["node"] as? Number)?.toInt()
                    if (text.isBlank() && nodeIndex == null) return null
                    val target = resolveTargetNode(text, nodeIndex) ?: return null
                    val label = target.label().ifBlank { "(无文字元素)" }
                    return if (ScreenGuard.isSensitive(label)) label else null
                }
                "type" -> {
                    val focused = svc.focusedEditableLabel()
                    val text = (step.args["text"] as? String).orEmpty()
                    val hit = svc.focusedIsPassword() || ScreenGuard.isSensitive(focused) || ScreenGuard.isSensitive(text)
                    return if (hit) focused.ifBlank { "输入框" } else null
                }
                else -> return null
            }
        }

        val needNodes = steps.any {
            it.action == "tap" && (((it.args["text"] as? String)?.isNotBlank() == true) || it.args["node"] is Number)
        }
        if (needNodes && ensureSnapshot() == null) {
            return "批量执行失败：无法获取当前界面。"
        }

        val lines = ArrayList<String>(steps.size + 2)
        var done = 0
        for ((i, step) in steps.withIndex()) {
            val no = i + 1
            ctx.checkCancelled()

            val sensitiveLabel = resolveSensitiveLabel(step)
            if (sensitiveLabel != null) {
                lines.add("$no. ⏸ 跳过：目标「$sensitiveLabel」命中敏感词，请单独调用 screen_tap/screen_type 处理（可能需要确认）")
                break
            }

            val ok = try {
                when (step.action) {
                    "tap" -> doTap(step.args)
                    "type" -> doType(step.args)
                    "swipe" -> doSwipe(step.args)
                    "key" -> doKey(step.args)
                    else -> {
                        delay(ScreenBatchPlan.waitMs(step.args))
                        true
                    }
                }
            } catch (e: Exception) {
                FileLogger.logError("accessibility", "批量步骤 $no（${step.action}）异常", e)
                false
            }

            if (ok) {
                lines.add("$no. ✓ ${ScreenBatchPlan.describe(step)}")
                done++
                if (i != steps.lastIndex) svc.awaitSettle(settleMs)
            } else {
                lines.add("$no. ✗ ${ScreenBatchPlan.describe(step)} 失败，已中止后续步骤")
                break
            }
        }

        val summary = "【批量执行】完成 $done/${steps.size} 步\n" + lines.joinToString("\n")
        return if (done == steps.size) {
            summary + "\n结束后用 screen_read 确认界面（无节点界面用 screenshot）。"
        } else {
            summary + "\n未完成全部步骤：重新 screen_read 确认当前界面后再决定后续。"
        }
    }
}
