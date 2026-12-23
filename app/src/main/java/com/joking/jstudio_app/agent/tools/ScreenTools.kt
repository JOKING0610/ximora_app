package com.joking.jstudio_app.agent.tools

import android.content.Intent
import android.os.Build
import com.joking.jstudio_app.MainActivity
import com.joking.jstudio_app.agent.ActionReflector
import com.joking.jstudio_app.agent.ActionNotetaker
import com.joking.jstudio_app.agent.AlwaysAllowScreenActions
import com.joking.jstudio_app.agent.ApprovalMode
import com.joking.jstudio_app.agent.FastPath
import com.joking.jstudio_app.agent.ImageCapableTool
import com.joking.jstudio_app.agent.LlmDecisionGate
import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import com.joking.jstudio_app.agent.ToolImageSupport
import com.joking.jstudio_app.service.DeviceGateway
import com.joking.jstudio_app.service.StarAccessibilityService
import com.joking.jstudio_app.service.StarNotificationListenerService
import com.joking.jstudio_app.service.SwipeGeometry
import com.joking.jstudio_app.service.UiNode
import com.joking.jstudio_app.device.accessibility.AgentAccessibilityService
import com.joking.jstudio_app.ui.OperationConfirm
import com.joking.jstudio_app.util.FileLogger
import com.joking.jstudio_app.util.ScreenCapture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale


object ScreenGuard {

    val SENSITIVE_KEYWORDS = listOf(
        "支付", "付款", "结账", "买单", "转账", "汇款", "提现", "充值",
        "删除", "清空", "移除", "卸载", "恢复出厂",
        "发送", "分享", "转发", "提交", "下单", "购买", "退订",
        "退出登录", "登出", "密码", "验证码", "授权",
    )

    val HIGH_RISK_KEYWORDS = listOf(
        "支付", "付款", "结账", "买单", "转账", "汇款", "提现", "充值",
        "密码", "验证码", "格式化", "恢复出厂", "解除授权",
    )

    fun isSensitive(text: String): Boolean {
        if (text.isBlank()) return false
        return SENSITIVE_KEYWORDS.any { text.contains(it, ignoreCase = true) }
    }

    fun isHighRisk(text: String): Boolean {
        if (text.isBlank()) return false
        return HIGH_RISK_KEYWORDS.any { text.contains(it, ignoreCase = true) }
    }
}

internal fun modeGate(ctx: ToolContext, needsControl: Boolean): String? = when (ctx.settings.accessMode) {
    "off" -> "手机操作未开启（当前为关闭模式），无法执行本次操作。请告知用户：到 设置-手机与权限-操作模式 " +
        "选择「演示（只读）」或「允许控制」后，再让你继续。"
    "observe" -> if (needsControl) {
        "当前为演示（只读）模式，本次操作（点击/输入/滑动/系统键/启动应用）被拒绝。" +
            "请告知用户：读屏、截图、等待界面、读通知不受影响可继续；" +
            "要执行这类操作需到 设置-手机与权限-操作模式 开启「允许控制」。不要重复尝试同一操作。"
    } else {
        null
    }
    else -> null
}

internal fun requireAccessibilityService(): String =
    "无障碍服务未运行，读屏与手机操作都不可用。请立即告知用户（不要尝试任何屏幕操作，也不要换其他工具绕路）：" +
        "到 系统设置-无障碍-已下载的服务 中开启「星梦」；开启后重新执行即可。"

internal fun serviceOrError(): Pair<StarAccessibilityService?, String?> {
    val svc = StarAccessibilityService.instance
    return svc to (if (svc == null) requireAccessibilityService() else null)
}

private suspend fun confirmSensitive(
    ctx: ToolContext,
    title: String,
    message: String,
    highRisk: Boolean = false,
): Boolean {
    if (ApprovalMode.skipsAllConfirms(ctx.settings.approvalMode)) {
        FileLogger.log("accessibility", "完全访问模式跳过确认：$title")
        return true
    }
    return when (
        OperationConfirm.request(ctx.appContext, title, message, allowAlways = !highRisk)
    ) {
        OperationConfirm.ConfirmResult.DENY -> false
        OperationConfirm.ConfirmResult.ALLOW_ALWAYS -> {
            AlwaysAllowScreenActions.grant()
            true
        }
        OperationConfirm.ConfirmResult.ALLOW_ONCE -> true
    }
}

private fun isAlwaysAllowed(ctx: ToolContext): Boolean =
    AlwaysAllowScreenActions.isAllowed(ctx.settings.alwaysAllowScreenActions)


class ScreenReadTool : Tool {

    override val name: String = "screen_read"

    override val description: String =
        "读取手机当前屏幕界面的结构化描述：前台应用/页面、屏幕尺寸，以及可见元素（文本/按钮/输入框/开关/列表等）" +
            "的序号、层级缩进、标签、状态（可点击/可滚动/已选/聚焦/不可用）、资源 id 与中心坐标。" +
            "需要操作其他应用界面、或用户说「看看我的屏幕」时调用。" +
            "结果按体量预算分页：末尾提示「继续读下一页用 screen_read offset=N」时，传该 offset 可读到后续元素" +
            "（序号保持全局编号，分页不影响 screen_tap 的 node 参数）。" +
            "如果这个应用你以前做过类似的事，结果里会附上你自己记下的做法（可直接参考）。" +
            "拿到结果后用 screen_tap 点击、screen_type 输入、screen_swipe 滚动、screen_key 返回/回主页；" +
            "连续多步操作（连点/连滑/输入后点提交）合并成 screen_batch 一次执行，比逐步调用快。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("offset") {
                put("type", "integer")
                put("description", "起始元素序号，用于续读上一页未显示完的元素；省略则从头开始")
            }
            putJsonObject("goal") {
                put("type", "string")
                put("description", "你这次想在这个界面上达成什么（可选）。填了会优先带出与它相关的既往做法")
            }
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        modeGate(ctx, needsControl = false)?.let { return it }
        val (svc, err) = serviceOrError()
        if (svc == null) return err ?: requireAccessibilityService()
        ctx.checkCancelled()
        val snapshot = if (svc.isSnapshotStale()) {
            val fresh = runCatching { svc.capture() }.getOrNull()
                ?: return "读屏失败：当前界面无法获取。"
            StarAccessibilityService.lastSnapshot = fresh
            fresh
        } else {
            runCatching { svc.capture() }.getOrNull()
                ?: return "读屏失败：当前界面无法获取。"
        }
        StarAccessibilityService.lastSnapshot = snapshot
        val offset = ((args["offset"] as? Number)?.toInt() ?: 0).coerceAtLeast(0)
        FileLogger.log(
            "accessibility",
            "读屏：${snapshot.packageName} ${snapshot.nodes.size} 个元素 offset=$offset " +
                "窗口=${snapshot.windowCount} 遍历节点=${snapshot.walkedNodes} 空因=${snapshot.emptyReason}",
        )
        val rendered = snapshot.render(offset)
        if (offset > 0) return rendered
        val recalled = recallSkills(ctx, snapshot, (args["goal"] as? String).orEmpty()) ?: return rendered
        return rendered + "\n\n" + recalled
    }
}

private suspend fun recallSkills(
    ctx: ToolContext,
    snapshot: com.joking.jstudio_app.service.ScreenSnapshot,
    goal: String,
): String? {
    val repo = com.joking.jstudio_app.data.ScreenSkillRepository.getInstance(ctx.appContext)
    val skills = runCatching {
        repo.recall(
            query = goal,
            appLabel = snapshot.appLabel,
            packageName = snapshot.packageName,
        )
    }.getOrNull().orEmpty()
    if (skills.isEmpty()) return null
    return buildString {
        append("【你以前在这个场景里学会的做法】（可直接参考；界面变了就按实际调整，不要硬套）\n")
        skills.forEach { s ->
            val where = s.appLabel.ifBlank { s.packageName.orEmpty() }
            append("- ").append(if (where.isBlank()) "" else "在「$where」里，").append(s.goal).append("：")
            append(repo.decodeSteps(s).joinToString(" → "))
            append("（id=").append(s.id).append("）\n")
        }
        append("发现哪条做法已经过时或不对，用 screen_skill action=forget 删掉它。")
    }
}

class ScreenWaitTool : Tool {

    override val name: String = "screen_wait"

    override val description: String =
        "等待界面稳定或出现预期内容后再继续：用于点击后等待页面加载、跳转、弹窗出现。" +
            "可传 until_text（等待界面出现包含该文字的节点）与 until_package（等待前台应用包名/应用名匹配）。" +
            "都不传则只等界面停止变化。超时返回最后一次读到的界面快照（不会报错），便于你判断当前停在哪一步。" +
            "比反复 screen_read 空转更省步骤。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("timeout_ms") {
                put("type", "integer")
                put("description", "最长等待毫秒数，默认 5000，最大 60000")
            }
            putJsonObject("until_text") { put("type", "string"); put("description", "等待出现的文字片段") }
            putJsonObject("until_package") { put("type", "string"); put("description", "等待前台应用包名或应用名片段") }
        }
    }

    override val timeoutMs: Long = 9_999_000L

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        modeGate(ctx, needsControl = false)?.let { return it }
        val (svc, err) = serviceOrError()
        if (svc == null) return err ?: requireAccessibilityService()
        ctx.checkCancelled()
        val timeout = ((args["timeout_ms"] as? Number)?.toLong() ?: 5_000L).coerceIn(200L, 60_000L)
        val untilText = (args["until_text"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        val untilPackage = (args["until_package"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        val started = System.currentTimeMillis()
        val snap = svc.waitFor(timeout, untilText, untilPackage)
            ?: return "等待期间无法获取界面（无障碍服务可能已断开）。"
        StarAccessibilityService.lastSnapshot = snap
        val elapsed = System.currentTimeMillis() - started
        val hitText = untilText == null || snap.nodes.any { it.label().contains(untilText, true) }
        val hitPkg = untilPackage == null ||
            snap.packageName.contains(untilPackage, true) || snap.appLabel.contains(untilPackage, true)
        FileLogger.log("accessibility", "等待界面 ${elapsed}ms：文本命中=$hitText 包名命中=$hitPkg")
        val verdict = if (hitText && hitPkg) "已出现目标内容。" else "等待超时，目标内容未出现。"
        return "【等待 ${elapsed}ms】$verdict\n" + snap.render()
    }
}


class ScreenTapTool : Tool {

    override val name: String = "screen_tap"

    override val description: String =
        "点击屏幕上的目标。优先传 text（screen_read 里看到的标签片段，会找第一个匹配的可点击元素）；" +
            "也可传 node（读屏结果的序号）或 x+y 坐标（兜底）。" +
            "命中节点时走系统语义点击（ACTION_CLICK，比坐标可靠、不受遮挡影响）；" +
            "long=true 改成长按（触发上下文菜单、拖拽前状态、长按删除等）。" +
            "需手机操作为「允许控制」模式，被拒时告知用户开启路径，不要重试。" +
            "涉及支付、删除、发送等敏感目标时会向用户弹出确认，取消即失败——不要重试同一操作。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("text") { put("type", "string"); put("description", "目标标签片段（推荐）") }
            putJsonObject("node") { put("type", "integer"); put("description", "screen_read 的元素序号") }
            putJsonObject("x") { put("type", "integer"); put("description", "坐标兜底：x") }
            putJsonObject("y") { put("type", "integer"); put("description", "坐标兜底：y") }
            putJsonObject("long") { put("type", "boolean"); put("description", "是否长按（默认 false）") }
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        modeGate(ctx, needsControl = true)?.let { return it }
        val (svc, err) = serviceOrError()
        if (svc == null) return err ?: requireAccessibilityService()
        ctx.checkCancelled()
        val query = (args["text"] as? String)?.trim().orEmpty()
        val nodeIndex = (args["node"] as? Number)?.toInt()
        val isLong = args["long"] as? Boolean ?: false

        val needNodes = query.isNotBlank() || nodeIndex != null
        val snapshot = if (needNodes) {
            runCatching { svc.capture() }.getOrNull() ?: return "点击失败：无法获取当前界面。"
        } else {
            null
        }
        if (snapshot != null) StarAccessibilityService.lastSnapshot = snapshot
        val nodes = snapshot?.nodes ?: emptyList()

        val targetNode = when {
            query.isNotBlank() -> nodes.firstOrNull {
                it.clickable && (it.text.contains(query, true) || it.desc.contains(query, true))
            } ?: nodes.firstOrNull { it.label().contains(query, true) }
            nodeIndex != null -> nodes.firstOrNull { it.index == nodeIndex }
            else -> null
        }

        val label: String
        val clickable: Boolean
        val doAction: suspend () -> Boolean
        when {
            query.isNotBlank() -> {
                if (targetNode == null) {
                    return "界面上没有找到标签包含「$query」的元素。先 screen_read 确认当前界面，或改用 node 序号/坐标。"
                }
                label = targetNode.label().ifBlank { "(无文字元素)" }
                clickable = targetNode.clickable || targetNode.longClickable
                doAction = {
                    val node = svc.findNodeByIndex(targetNode.index)
                    if (node == null) {
                        val fresh = svc.capture()
                        StarAccessibilityService.lastSnapshot = fresh
                        val freshNode = svc.findNodeByIndex(targetNode.index)
                        val semantic = freshNode != null &&
                            (if (isLong) svc.longClickNode(freshNode) else svc.clickNode(freshNode))
                        if (semantic) true
                        else if (isLong) svc.longPress(targetNode.centerX(), targetNode.centerY())
                        else svc.tap(targetNode.centerX(), targetNode.centerY())
                    } else {
                        val semantic = if (isLong) svc.longClickNode(node) else svc.clickNode(node)
                        if (semantic) true
                        else if (isLong) svc.longPress(targetNode.centerX(), targetNode.centerY())
                        else svc.tap(targetNode.centerX(), targetNode.centerY())
                    }
                }
            }
            nodeIndex != null -> {
                if (targetNode == null) {
                    return "序号 $nodeIndex 不存在（当前界面共 ${nodes.size} 个元素，序号 0–${nodes.size - 1}）。重新 screen_read 获取最新序号。"
                }
                label = targetNode.label().ifBlank { "(无文字元素)" }
                clickable = targetNode.clickable || targetNode.longClickable
                doAction = {
                    val node = svc.findNodeByIndex(nodeIndex)
                    if (node == null) {
                        val fresh = svc.capture()
                        StarAccessibilityService.lastSnapshot = fresh
                        val freshNode = svc.findNodeByIndex(nodeIndex)
                        val semantic = freshNode != null &&
                            (if (isLong) svc.longClickNode(freshNode) else svc.clickNode(freshNode))
                        if (semantic) true
                        else if (isLong) svc.longPress(targetNode.centerX(), targetNode.centerY())
                        else svc.tap(targetNode.centerX(), targetNode.centerY())
                    } else {
                        val semantic = if (isLong) svc.longClickNode(node) else svc.clickNode(node)
                        if (semantic) true
                        else if (isLong) svc.longPress(targetNode.centerX(), targetNode.centerY())
                        else svc.tap(targetNode.centerX(), targetNode.centerY())
                    }
                }
            }
            else -> {
                val x = (args["x"] as? Number)?.toInt()
                val y = (args["y"] as? Number)?.toInt()
                if (x == null || y == null) {
                    return "缺少点击目标：传 text（标签片段）、node（序号）或 x+y 坐标。"
                }
                label = "坐标($x,$y)"
                clickable = true
                doAction = { if (isLong) svc.longPress(x, y) else svc.tap(x, y) }
            }
        }

        val sensitive = ScreenGuard.isSensitive(label)
        if (sensitive && !(isAlwaysAllowed(ctx) && !ScreenGuard.isHighRisk(label))) {
            if (ctx.model != null) {
                val gateResult = LlmDecisionGate(ctx.model!!).gate(
                    userRequest = "用户请求：${ctx.settings.customPrompt}",
                    actionDescription = "${if (isLong) "长按" else "点击"}「$label」",
                    actionDetails = "目标：$label，坐标：${targetNode?.let { "(${it.centerX()},${it.centerY()})" } ?: ""}",
                )
                when (gateResult.verdict) {
                    LlmDecisionGate.Verdict.BLOCK -> {
                        return "操作被安全策略阻止：${gateResult.reason}"
                    }
                    LlmDecisionGate.Verdict.CONFIRM -> {
                        if (!isAlwaysAllowed(ctx)) {
                            FileLogger.log("accessibility", "安全闸要求确认：$label，原因：${gateResult.reason}")
                            val ok = confirmSensitive(
                                ctx, "确认${if (isLong) "长按" else "点击"}？",
                                "星梦即将${if (isLong) "长按" else "点击"}「$label」。${gateResult.reason}",
                            )
                            if (!ok) return "用户在确认弹窗中取消了这次操作，不要重试同一操作。"
                        }
                    }
                    LlmDecisionGate.Verdict.ALLOW -> { }
                }
            } else {
                if (!isAlwaysAllowed(ctx)) {
                    FileLogger.log("accessibility", "敏感点击待确认：$label")
                    val ok = confirmSensitive(
                        ctx, "确认${if (isLong) "长按" else "点击"}？",
                        "星梦即将${if (isLong) "长按" else "点击"}「$label」。这是敏感操作，请确认。",
                    )
                    if (!ok) return "用户在确认弹窗中取消了这次操作，不要重试同一操作。"
                }
            }
        }

        val beforeSnapshot = if (sensitive) snapshot else null

        val done = runCatching { doAction() }.getOrDefault(false)
        val verb = if (isLong) "长按" else "点击"

        if (done && beforeSnapshot != null) {
            svc.awaitSettle(500)
            val afterSnapshot = runCatching { svc.capture() }.getOrNull()
            if (afterSnapshot != null) {
                val outcome = ActionReflector.reflect(beforeSnapshot, afterSnapshot, "$verb「$label」")
                when (outcome) {
                    ActionReflector.Outcome.SUCCESS -> {
                        FileLogger.log("reflector", "动作成功：$verb「$label」")
                        ActionNotetaker.record(if (isLong) "long_press" else "click", label, true)
                    }
                    ActionReflector.Outcome.FAILURE -> {
                        FileLogger.log("reflector", "动作失败：$verb「$label」界面无变化")
                        ActionNotetaker.record(if (isLong) "long_press" else "click", label, false)
                        return "$verb 未生效：界面完全没变，可能点击位置被遮挡或元素不可点。建议重新 screen_read 确认界面，或改用坐标点击。"
                    }
                    ActionReflector.Outcome.UNCERTAIN -> {
                        FileLogger.log("reflector", "动作不确定：$verb「$label」界面有变化但不确定是否达到目标")
                        ActionNotetaker.record(if (isLong) "long_press" else "click", label, true)
                    }
                }
            }
        }

        FileLogger.log("accessibility", "$verb ${if (done) "成功" else "失败"}：$label")
        return if (done) {
            "已$verb「$label」" +
                (if (clickable) "" else "（该元素本身不可点击/长按，已尝试向上找可点容器，结果可能无反应，建议 screen_read 确认界面）") +
                "。界面变化后用 screen_wait 等待加载或 screen_read 确认结果。"
        } else {
            "$verb 未生效：手势被拒绝或超时，界面可能处于安全状态（如支付页），请用户手动操作。"
        }
    }
}

class ScreenTypeTool : Tool {

    override val name: String = "screen_type"

    override val description: String =
        "向手机界面的输入框填入文本。先用 screen_read 找到输入框序号（node），或传 text 附近的可读标签" +
            "（label，按标签定位输入框），都不传则填当前聚焦的输入框。" +
            "submit=true 会在填入后触发输入法的回车/发送（Android 11+，适合聊天发送框、搜索框）。" +
            "需手机操作为「允许控制」模式，被拒时告知用户开启路径，不要重试。" +
            "涉及密码/验证码相关输入会弹用户确认。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("text") { put("type", "string"); put("description", "要输入的文本") }
            putJsonObject("node") { put("type", "integer"); put("description", "输入框序号，可省略（填当前焦点）") }
            putJsonObject("label") { put("type", "string"); put("description", "按输入框的标签/提示文字定位，可省略") }
            putJsonObject("submit") { put("type", "boolean"); put("description", "填入后触发回车/发送，默认 false") }
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        modeGate(ctx, needsControl = true)?.let { return it }
        val (svc, err) = serviceOrError()
        if (svc == null) return err ?: requireAccessibilityService()
        val text = (args["text"] as? String) ?: return "缺少要输入的文本（text）。"
        ctx.checkCancelled()
        val focused = svc.focusedEditableLabel()
        val isPassword = svc.focusedIsPassword()

        val sensitiveInput = isPassword || ScreenGuard.isSensitive(focused) || ScreenGuard.isSensitive(text)
        if (sensitiveInput &&
            !(isAlwaysAllowed(ctx) && !isPassword && !ScreenGuard.isHighRisk(focused) && !ScreenGuard.isHighRisk(text))
        ) {
            val gateResult = if (ctx.model != null) {
                LlmDecisionGate(ctx.model!!).gate(
                    userRequest = "用户请求：${ctx.settings.customPrompt}",
                    actionDescription = "向「${focused.ifBlank { "当前输入框" }}」输入 ${text.take(20)}…",
                    actionDetails = if (isPassword) "检测到密码输入框" else "",
                )
            } else null

            when (gateResult?.verdict) {
                LlmDecisionGate.Verdict.BLOCK -> {
                    return "操作被安全策略阻止：${gateResult.reason}"
                }
                LlmDecisionGate.Verdict.CONFIRM, null -> {
                    if (isPassword || !isAlwaysAllowed(ctx)) {
                        FileLogger.log("accessibility", "敏感输入待确认：${text.take(20)}")
                        val ok = confirmSensitive(
                            ctx, "确认输入？",
                            "星梦即将向「${focused.ifBlank { "当前输入框" }}」填入 ${text.take(20)}…" +
                                (if (isPassword) "（检测到密码输入框）" else "") +
                                (gateResult?.let { "（${it.reason}）" } ?: ""),
                            highRisk = isPassword,
                        )
                        if (!ok) return "用户取消了这次输入（内容可能涉及密码/验证码/敏感文本）。"
                    }
                }
                LlmDecisionGate.Verdict.ALLOW -> { }
            }
        }

        val nodeIndex = (args["node"] as? Number)?.toInt()
        val label = (args["label"] as? String)?.trim()?.takeIf { it.isNotEmpty() }

        val beforeSnapshot = runCatching { svc.capture() }.getOrNull()

        val done = when {
            nodeIndex != null -> svc.setTextByIndex(nodeIndex, text)
            label != null -> svc.setTextByLabel(label, text)
            else -> svc.setTextOnFocused(text)
        }
        if (!done) {
            return "输入失败：没有找到可输入的文本框（可能需要先 screen_tap 点击目标输入框聚焦，或用 screen_read 确认输入框序号）。"
        }

        if (beforeSnapshot != null) {
            svc.awaitSettle(300)
            val afterSnapshot = runCatching { svc.capture() }.getOrNull()
            if (afterSnapshot != null) {
                val outcome = ActionReflector.reflect(beforeSnapshot, afterSnapshot, "输入「${text.take(20)}…」")
                when (outcome) {
                    ActionReflector.Outcome.SUCCESS -> {
                        FileLogger.log("reflector", "输入成功")
                        ActionNotetaker.record("type", focused.ifBlank { "输入框" }, true)
                    }
                    ActionReflector.Outcome.FAILURE -> {
                        FileLogger.log("reflector", "输入失败：界面无变化")
                        ActionNotetaker.record("type", focused.ifBlank { "输入框" }, false)
                    }
                    ActionReflector.Outcome.UNCERTAIN -> {
                        FileLogger.log("reflector", "输入不确定")
                        ActionNotetaker.record("type", focused.ifBlank { "输入框" }, true)
                    }
                }
            }
        }

        val submit = args["submit"] as? Boolean ?: false
        if (!submit) {
            FileLogger.log("accessibility", "输入成功：${text.take(20)}")
            return "已输入 ${text.length} 个字符。用 screen_read 确认结果；要提交可再调用 screen_type submit=true 或 screen_tap 点提交按钮。"
        }
        val sent = svc.submitFocused()
        FileLogger.log("accessibility", "输入成功并提交=${sent}：${text.take(20)}")
        return if (sent) "已输入 ${text.length} 个字符并触发回车/发送。用 screen_wait 或 screen_read 确认已发出。"
        else "已输入 ${text.length} 个字符，但触发回车失败（需要 Android 11+，或该输入框不支持 IME 回车）。请用 screen_tap 点击发送按钮。"
    }
}

class ScreenSwipeTool : Tool {

    override val name: String = "screen_swipe"

    override val description: String =
        "滚动或滑动屏幕。两种用法：" +
            "① 传 node（screen_read 里标记「滚动」的列表/容器序号）→ 用系统语义滚动（ACTION_SCROLL_FORWARD），最稳；" +
            "配 dir 给方向：dir=up 向后翻内容（默认），dir=down 回到前面；" +
            "若该容器不支持语义滚动，会自动改用容器内手势滑动兜底，无需再单独调用。" +
            "② 只传 dir（up/down/left/right，指**手指移动方向**）→ 整屏滑动：up 手指上划看到更靠后的内容，" +
            "down 手指下划回到前面，left/right 横向翻页。" +
            "也可传 from_x/from_y/to_x/to_y 精确控制起止点（如拖拽、解锁图案、轮播）。" +
            "times 连续执行次数（默认 1，最多 10）；连续翻多页也可用 screen_batch 合并执行。" +
            "需手机操作为「允许控制」模式，被拒时告知用户开启路径，不要重试。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("node") { put("type", "integer"); put("description", "可滚动容器序号（语义滚动，推荐）") }
            putJsonObject("dir") {
                put("type", "string")
                put("description", "手指移动方向：up/down/left/right")
                put("enum", buildJsonArray { SwipeGeometry.DIRECTIONS.forEach { add(JsonPrimitive(it)) } })
            }
            putJsonObject("from_x") { put("type", "integer"); put("description", "自定义起点 x") }
            putJsonObject("from_y") { put("type", "integer"); put("description", "自定义起点 y") }
            putJsonObject("to_x") { put("type", "integer"); put("description", "自定义终点 x") }
            putJsonObject("to_y") { put("type", "integer"); put("description", "自定义终点 y") }
            putJsonObject("times") { put("type", "integer"); put("description", "连续次数，默认 1（最多 10）") }
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        modeGate(ctx, needsControl = true)?.let { return it }
        val (svc, err) = serviceOrError()
        if (svc == null) return err ?: requireAccessibilityService()
        ctx.checkCancelled()
        val times = ((args["times"] as? Number)?.toInt() ?: 1).coerceIn(1, 10)
        val nodeIndex = (args["node"] as? Number)?.toInt()
        val dir = (args["dir"] as? String)?.trim()?.lowercase().orEmpty()
        val fx = (args["from_x"] as? Number)?.toInt()
        val fy = (args["from_y"] as? Number)?.toInt()
        val tx = (args["to_x"] as? Number)?.toInt()
        val ty = (args["to_y"] as? Number)?.toInt()

        if (nodeIndex != null) {
            val snapshot = runCatching { svc.capture() }.getOrNull()
                ?: return "滚动失败：无法获取当前界面。"
            StarAccessibilityService.lastSnapshot = snapshot
            val target = snapshot.nodes.firstOrNull { it.index == nodeIndex }
                ?: return "序号 $nodeIndex 不存在（当前界面共 ${snapshot.nodes.size} 个元素）。"
            val label = target.label().ifBlank { "元素 $nodeIndex" }
            val forward = dir != "down"
            var count = 0
            repeat(times) { i ->
                val node = svc.findNodeByIndex(nodeIndex)
                    ?: run {
                        val fresh = svc.capture()
                        StarAccessibilityService.lastSnapshot = fresh
                        svc.findNodeByIndex(nodeIndex)
                    }
                if (node != null && svc.scrollNode(node, forward)) count++
                if (times > 1 && i != times - 1) kotlinx.coroutines.delay(120)
            }
            FileLogger.log("accessibility", "语义滚动 $count/$times（forward=$forward）：$label")
            if (count > 0) {
                return "已${if (forward) "向后" else "向前"}滚动「$label」$count 次。用 screen_read 查看新内容（列表滚动后元素序号会变，需重新读屏）。"
            }
            val fallback = gestureScrollFallback(svc, target, forward, times)
            FileLogger.log("accessibility", "语义滚动失败，手势兜底${if (fallback) "成功" else "也失败"}：$label")
            return if (fallback) {
                "「$label」不支持系统语义滚动，已在容器内改用手势滑动完成。用 screen_read 查看新内容（元素序号会变，需重新读屏）。"
            } else {
                "「$label」不支持系统语义滚动，容器内手势滑动也失败（可能已到尽头、容器不可见或不在屏幕内）。" +
                    "重新 screen_read 确认后换目标，或用 dir 做整屏滑动。"
            }
        }

        val custom = fx != null && fy != null && tx != null && ty != null
        if (!custom && dir.isBlank()) {
            return "缺少滚动方式：传 node（可滚动容器序号）或 dir（up/down/left/right），也可传 from_x/from_y/to_x/to_y 自定义起止点。"
        }
        var ok = 0
        repeat(times) {
            val done = if (custom) svc.swipe(fx!!, fy!!, tx!!, ty!!) else svc.swipe(dir)
            if (done) ok++
        }
        val what = if (custom) "从($fx,$fy)拖到($tx,$ty)" else "向 $dir 滑动"
        FileLogger.log("accessibility", "手势滑动 $ok/$times：$what")
        return if (ok > 0) {
            "已$what $ok 次。用 screen_read 查看当前内容（滑动后元素序号会变，需重新读屏）。"
        } else {
            "滑动手势被拒绝或超时（屏幕可能处于安全状态）。"
        }
    }

    private suspend fun gestureScrollFallback(
        svc: StarAccessibilityService,
        target: UiNode,
        forward: Boolean,
        times: Int,
    ): Boolean {
        val w = target.width()
        val h = target.height()
        if (w <= 40 || h <= 40) return false
        var ok = 0
        repeat(times) {
            val done = if (w > h) {
                if (forward) {
                    svc.swipe(target.left + w * 3 / 4, target.centerY(), target.left + w / 4, target.centerY())
                } else {
                    svc.swipe(target.left + w / 4, target.centerY(), target.left + w * 3 / 4, target.centerY())
                }
            } else {
                if (forward) {
                    svc.swipe(target.centerX(), target.top + h * 3 / 4, target.centerX(), target.top + h / 4)
                } else {
                    svc.swipe(target.centerX(), target.top + h / 4, target.centerX(), target.top + h * 3 / 4)
                }
            }
            if (done) ok++
        }
        return ok > 0
    }
}

class ScreenKeyTool : Tool {

    override val name: String = "screen_key"

    override val description: String =
        "触发系统级按键：back（返回上一页/关闭弹窗）、home（回桌面）、recents（最近任务）、" +
            "notifications（下拉通知栏）。用于返回、退出页面、切换应用——比找界面上的返回按钮更可靠。" +
            "需手机操作为「允许控制」模式，被拒时告知用户开启路径，不要重试。" +
            "键盘输入请用 screen_type，不要用本工具。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("key") {
                put("type", "string")
                put("description", "系统键：back / home / recents / notifications")
                put("enum", buildJsonArray {
                    listOf("back", "home", "recents", "notifications").forEach { add(JsonPrimitive(it)) }
                })
            }
        }
        put("required", buildJsonArray { add(JsonPrimitive("key")) })
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        modeGate(ctx, needsControl = true)?.let { return it }
        val (svc, err) = serviceOrError()
        if (svc == null) return err ?: requireAccessibilityService()
        ctx.checkCancelled()
        val key = (args["key"] as? String)?.trim()?.lowercase().orEmpty()

        if (FastPath.isFastPath(key)) {
            val gateway = svc as? DeviceGateway
            if (gateway != null) {
                val done = FastPath.execute(key, gateway)
                FileLogger.log("fastpath", "快速导航 $key ${if (done) "成功" else "失败"}")
                val desc = when (key) {
                    "back" -> "返回"
                    "home" -> "回到桌面"
                    "recents" -> "打开最近任务"
                    "notifications" -> "下拉通知栏"
                    else -> key
                }
                return if (done) "已$desc（快速通道）。用 screen_wait 等待界面切换，或 screen_read 查看当前界面。"
                else "系统键「$key」执行失败（无障碍服务可能已断开）。"
            }
        }

        val (done, desc) = when (key) {
            "back" -> svc.pressBack() to "返回"
            "home" -> svc.pressHome() to "回到桌面"
            "recents" -> svc.pressRecents() to "打开最近任务"
            "notifications" -> svc.openNotifications() to "下拉通知栏"
            else -> return "不支持的系统键「$key」：可选 back / home / recents / notifications。"
        }
        FileLogger.log("accessibility", "系统键 $key ${if (done) "成功" else "失败"}")
        return if (done) "已$desc。用 screen_wait 等待界面切换，或 screen_read 查看当前界面。"
        else "系统键「$key」执行失败（无障碍服务可能已断开）。"
    }
}

class AppLaunchTool : Tool {

    override val name: String = "app_launch"

    override val description: String =
        "打开手机上的其他应用：传 target（应用名称请传完整准确的显示名，如「微信」；" +
            "或传完整包名，如 com.tencent.mm）。传片段命中多个应用时会返回候选清单（含包名），" +
            "从中选定后按完整包名重试，不要盲目重试同一 target；匹配不到时会返回已安装的" +
            "可启动应用清单，从中找到正确包名重试。" +
            "需手机操作为「允许控制」模式：当前是演示（只读）或关闭时不要硬试，" +
            "如实告知用户先到 设置-手机与权限-操作模式 开启「允许控制」再继续。启动后界面用 screen_read 查看。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("target") { put("type", "string"); put("description", "应用的完整显示名称或完整包名") }
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        modeGate(ctx, needsControl = true)?.let { return it }
        val target = (args["target"] as? String)?.trim()?.trim('"', '“', '”', '「', '」', '『', '』').orEmpty()
        if (target.isEmpty()) return "缺少应用名（target）。"
        ctx.checkCancelled()
        val pm = ctx.appContext.packageManager
        val candidates = pm.getInstalledApplications(0)
            .filter { it.enabled && pm.getLaunchIntentForPackage(it.packageName) != null }
        val key = target.replace(Regex("\\s+"), "")
        fun labelOf(info: android.content.pm.ApplicationInfo): String =
            runCatching { pm.getApplicationLabel(info).toString().replace(Regex("\\s+"), "") }.getOrDefault("")
        val hitsByTier = Array(6) { mutableListOf<android.content.pm.ApplicationInfo>() }
        for (app in candidates) {
            val label = labelOf(app)
            val pkg = app.packageName
            when {
                label.equals(key, ignoreCase = true) -> hitsByTier[0].add(app)
                pkg.equals(key, ignoreCase = true) -> hitsByTier[1].add(app)
                label.startsWith(key, ignoreCase = true) -> hitsByTier[2].add(app)
                label.contains(key, ignoreCase = true) -> hitsByTier[3].add(app)
                pkg.startsWith(key, ignoreCase = true) -> hitsByTier[4].add(app)
                pkg.contains(key, ignoreCase = true) -> hitsByTier[5].add(app)
            }
        }
        val bestTier = hitsByTier.indexOfFirst { it.isNotEmpty() }

        if (bestTier >= 0 && hitsByTier[bestTier].size > 1) {
            val list = hitsByTier[bestTier]
                .sortedBy { runCatching { pm.getApplicationLabel(it) }.getOrDefault(it.packageName).toString() }
                .joinToString("\n") { app ->
                    "- " + runCatching { pm.getApplicationLabel(app) }.getOrDefault(app.packageName) + "（" + app.packageName + "）"
                }
            FileLogger.log("accessibility", "启动应用歧义：$target 同级命中 ${hitsByTier[bestTier].size} 个，返回候选清单")
            return "「$target」匹配到多个应用，无法确定是哪一个。请从下面选定后按完整包名重试（或换更准确的完整应用名）：\n$list"
        }
        val hit = if (bestTier >= 0) hitsByTier[bestTier].single() else null

        if (hit == null) {
            FileLogger.log("accessibility", "启动应用未匹配：$target")
            return "没有找到匹配「$target」的可启动应用。不要猜近似名称、也不要改用读桌面点击绕路：" +
                "调用 app_list 获取全部可启动应用的应用名与完整包名，从中找到目标后按完整包名重试 app_launch" +
                "（用户口语名称与桌面显示名不一致时，以清单里的准确名称为准）。"
        }

        val label = runCatching { pm.getApplicationLabel(hit) }.getOrDefault(hit.packageName)
        val intent = pm.getLaunchIntentForPackage(hit.packageName) ?: return "启动意图不可用：${hit.packageName}"
        val started = runCatching {
            ctx.appContext.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
        FileLogger.log("accessibility", "启动应用 ${if (started) "成功" else "失败"}：${hit.packageName}")
        if (!started) return "启动失败，可能被系统限制。"
        val svc = StarAccessibilityService.instance
            ?: return "已启动 $label（${hit.packageName}）。界面加载后直接 screen_read 查看（未就绪再用 screen_wait until_package 等待）。"
        var foreground: String? = null
        var readAnything = false
        val deadline = System.currentTimeMillis() + 4_000
        while (System.currentTimeMillis() < deadline) {
            val fg = svc.currentForegroundPackage()
            if (fg != null) readAnything = true
            if (fg == hit.packageName) {
                foreground = fg
                break
            }
            kotlinx.coroutines.delay(250)
        }
        return if (foreground == hit.packageName) {
            svc.awaitSettle(1_500)
            "已启动 $label（${hit.packageName}）。界面加载后直接 screen_read 查看。"
        } else if (readAnything) {
            FileLogger.log("accessibility", "启动应用前台未切换：${hit.packageName}，当前=$foreground")
            "已发出启动意图，但前台未切换到 $label（当前前台：$foreground）。" +
                "可能被系统的后台启动限制拦截：请建议用户手动打开，或改用 screen_read 查看桌面后按图标位置点击。"
        } else {
            "已启动 $label（${hit.packageName}），但读屏读不到前台窗口、无法确认切换是否生效。界面加载后用 screen_read 验证。"
        }
    }
}

class AppListTool : Tool {

    override val name: String = "app_list"

    override val description: String =
        "列出手机上所有可启动的应用（每行「应用名（完整包名）」，按应用名排序）。" +
            "用户提到的应用拿不准准确名称、app_launch 报无匹配或返回候选清单时，先调用本工具" +
            "找到目标的完整包名，再用 app_launch 按包名精准启动。无需参数。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") { }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        modeGate(ctx, needsControl = false)?.let { return it }
        ctx.checkCancelled()
        val pm = ctx.appContext.packageManager
        val apps = pm.getInstalledApplications(0)
            .filter { it.enabled && pm.getLaunchIntentForPackage(it.packageName) != null }
            .map { app -> app to runCatching { pm.getApplicationLabel(app) }.getOrDefault(app.packageName).toString() }
            .sortedBy { it.second }
        if (apps.isEmpty()) {
            return "没有枚举到任何可启动应用（可能被系统限制）。请告知用户：应用清单获取失败，暂时无法按名称启动应用。"
        }
        val budget = 10_000
        val sb = StringBuilder("共 ").append(apps.size).append(" 个可启动应用（应用名（完整包名））：")
        var listed = 0
        for ((app, label) in apps) {
            val line = "\n- $label（${app.packageName}）"
            if (sb.length + line.length > budget) break
            sb.append(line)
            listed++
        }
        if (listed < apps.size) {
            sb.append("\n（清单过长已截尾：共 ").append(apps.size).append(" 个，已列 ").append(listed)
                .append(" 个。要找的应用不在其中时，请用户确认名称或改用 screen_read 看桌面图标）")
        }
        FileLogger.log("accessibility", "列出可启动应用：$listed/${apps.size}")
        return sb.toString()
    }
}

class NotificationReadTool : Tool {

    override val name: String = "notification_read"

    override val description: String =
        "读取手机近期的通知（标题、内容、来源应用、时间），用于回答「刚才有什么消息」" +
            "或按通知内容行动（如用户要求回复某条通知）。需要用户授予通知使用权。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("limit") { put("type", "integer"); put("description", "最多返回条数，默认 10") }
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        modeGate(ctx, needsControl = false)?.let { return it }
        if (!StarNotificationListenerService.permissionGranted(ctx.appContext)) {
            return "通知使用权未开启：请用户在 设置-通知-通知使用权（或系统设置搜索「设备与应用通知」）中允许星梦。"
        }
        val limit = ((args["limit"] as? Number)?.toInt() ?: 10).coerceIn(1, 30)
        val posts = StarNotificationListenerService.snapshot()
        if (posts.isEmpty()) return "监听已开启，但还没有捕获到通知（仅覆盖授权之后的新通知）。"
        val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
        return buildString {
            appendLine("【近期通知】共 ${posts.size} 条（最近在前）：")
            posts.take(limit).forEach { p ->
                append("- [").append(p.pkg).append("] ")
                append(p.title.ifBlank { "(无标题)" }).append("：").append(p.text.take(80))
                append("（").append(fmt.format(Date(p.postedAt))).append("）")
                appendLine()
            }
        }
    }
}

class ScreenShotTool : Tool, ImageCapableTool {

    override val name: String = "screenshot"

    override val description: String =
        "对手机当前屏幕截图（需 Android 11+；演示与允许控制模式都可用的只读操作）。" +
            "截图会直接作为图片附在结果里给你——这是 screen_read 拿不到界面节点时" +
            "（WebView、游戏、自绘 UI）的兜底手段；截图同时保存在本地并直接展示在工具结果下方的对话气泡里。" +
            "describe=false 只保存不附带图片（省上下文，适合仅留档）。" +
            "有节点树时优先 screen_read（更快更准、可配合点击）。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("describe") {
                put("type", "boolean")
                put("description", "是否把截图附给你看，默认 true；false 仅保存不在对话中展示")
            }
        }
    }

    override suspend fun executeWithImages(args: Map<String, Any?>, ctx: ToolContext): Pair<String, List<String>> {
        modeGate(ctx, needsControl = false)?.let { return it to emptyList() }
        val (svc, err) = serviceOrError()
        if (svc == null) return (err ?: requireAccessibilityService()) to emptyList()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return ("无障碍截图需要 Android 11 及以上（当前系统版本较低），请改用 screen_read；" +
                "若节点树也为空，可提示用户升级到 Android 11+ 后重试。") to emptyList()
        }
        ctx.checkCancelled()
        var bitmap = svc.takeScreenBitmap()
        var viaAccessibilityWindow = false
        var selfDrawn = false
        if (bitmap == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val agentSvc = AgentAccessibilityService.connected
            if (agentSvc != null) {
                val displayId = 0
                val target = agentSvc.focusedApplicationWindow(displayId)
                if (target != null) {
                    val capture = agentSvc.captureWindow(target)
                    bitmap = capture.bitmap
                    viaAccessibilityWindow = bitmap != null
                }
            }
        }
        if (bitmap == null) {
            bitmap = withContext(Dispatchers.Main) { MainActivity.captureSelfBitmap() }
            selfDrawn = bitmap != null
        }
        val shot = bitmap ?: run {
            return ("截图失败：前景含安全窗口（银行/支付页等无法截屏），或系统拒绝了截图。") to emptyList()
        }
        val describe = args["describe"] as? Boolean ?: true
        val file = withContext(Dispatchers.IO) { ScreenCapture.save(ctx.appContext, shot) }
        FileLogger.log("accessibility", "截图已保存：${file.name}（直绘=$selfDrawn 无障碍窗口=$viaAccessibilityWindow）")
        val maxSide = maxOf(shot.width, shot.height)
        val ratio = if (maxSide > ScreenCapture.MAX_DIM) ScreenCapture.MAX_DIM.toFloat() / maxSide else 1f
        val imgW = (shot.width * ratio).toInt().coerceAtLeast(1)
        val imgH = (shot.height * ratio).toInt().coerceAtLeast(1)
        val dimInfo = "原始分辨率 ${shot.width}x${shot.height}，截图 ${imgW}x${imgH}；" +
            "screen_tap/screen_swipe 坐标按真实屏幕分辨率传（图内坐标 ×原始宽/图宽 换算）。" +
            (if (viaAccessibilityWindow || selfDrawn) {
                "（本次截图为窗口/自绘区域而非整屏，坐标可能偏移，优先 screen_read 定位）"
            } else {
                ""
            })
        val head = "【截图完成】${file.name}（${ScreenCapture.formatTime(file.lastModified())}）。$dimInfo" +
            (if (selfDrawn) "（系统截屏被拒，已改用星梦自身窗口直绘。）" else if (viaAccessibilityWindow) "（经无障碍窗口截取，无需屏幕录制授权。）" else "") +
            "\nMEDIA_IMAGES=${file.absolutePath}"
        if (!describe) return head to emptyList()

        val model = ctx.model
        if (model == null || !model.imageInput) {
            return (head + "（当前模型不支持图片识别，截图已展示在对话中）") to emptyList()
        }
        if (ToolImageSupport.rejected) {
            val described = runCatching {
                val dataUrl = withContext(Dispatchers.IO) { ScreenCapture.dataUrl(file) }
                VisionHelper.describe(model, VISION_PROMPT, "请转述这张手机截图的内容。", listOf(dataUrl))
            }.getOrNull()
            return if (described.isNullOrBlank()) {
                head + "（视觉转述失败，截图已展示在对话中）" to emptyList()
            } else {
                head + "\n【界面内容转述】\n" + described to emptyList()
            }
        }
        val dataUrl = withContext(Dispatchers.IO) { ScreenCapture.dataUrl(file) }
        return head to listOf(dataUrl)
    }

    private companion object {
        const val VISION_PROMPT =
            "你是手机界面转述助手。请按从上到下、从左到右描述截图：布局分区、可见文字（逐字转述关键文本）、" +
                "按钮/输入框/开关/列表项及其状态、底部导航与当前所在页面；不猜测不可见内容，不寒暄、不评论设计。" +
                "若画面与某个操作相关（弹窗、键盘、加载中），如实说明。"
    }
}
