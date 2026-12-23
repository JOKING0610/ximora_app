package com.joking.jstudio_app.agent.tools

import android.os.Environment
import com.joking.jstudio_app.R
import com.joking.jstudio_app.agent.ApprovalMode
import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import com.joking.jstudio_app.bridge.PythonRuntimeManager
import com.joking.jstudio_app.ui.OperationConfirm
import java.io.File
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

class PythonTool : Tool {

    override val name: String = "python"

    override val description: String =
        "运行任意 Python（需先在 设置-拓展-Python 运行包 安装运行包）。把 args 原样传给 python3，一条工具做所有事：" +
            "跑脚本用 [\"脚本绝对路径\", 参数…]；装依赖用 [\"-m\",\"pip\",\"install\",\"包名\"]（已配清华源，仅纯 Python 包可装，" +
            "numpy 等 C 扩展无 Android wheel 会失败）；内联代码用 [\"-c\",\"代码\"]；查已装用 [\"-m\",\"pip\",\"list\"]。" +
            "技能位于 /storage/emulated/0/ximora/skills/<技能名>/ 下，可直接用脚本路径运行，也可用 Python 读写该目录内文件。" +
            "可选 workdir（工作目录，缺省为技能根目录）、timeout_seconds（默认 120，上限 600）。每次执行弹窗请用户确认（可选「本次会话始终允许运行」，应用重启后需重新授权），拒绝不要重试。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("args") {
                put("type", "array")
                putJsonObject("items") { put("type", "string") }
                put("description", "传给 python3 的参数，如 [\"-m\",\"pip\",\"install\",\"requests\"] 或 [\"脚本路径\",\"arg\"] 或 [\"-c\",\"print(1)\"]")
            }
            putJsonObject("workdir") {
                put("type", "string")
                put("description", "可选：工作目录（绝对路径）；缺省为技能根目录 /storage/emulated/0/ximora/skills")
            }
            putJsonObject("timeout_seconds") {
                put("type", "integer")
                put("description", "执行超时秒数（默认 120，上限 600；pip 安装可适当调大）")
            }
        }
        putJsonArray("required") { add("args") }
    }

    override val timeoutMs: Long get() = 9_999_000L

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        if (!PythonRuntimeManager.isUsable(ctx.appContext)) {
            return "Python 运行包未就绪：请用户到「设置-拓展-Python 运行包」安装运行包后再运行 Python。"
        }
        val pythonArgs = (args["args"] as? List<*>)?.map { it.toString() }?.filter { it.isNotEmpty() } ?: emptyList()
        if (pythonArgs.isEmpty()) return "请提供 args（传给 python3 的参数），例如 [\"-m\",\"pip\",\"install\",\"requests\"]。"
        val timeoutSec = (args["timeout_seconds"] as? Number)?.toInt()?.coerceIn(1, 600) ?: 120
        val workDir = (args["workdir"] as? String)?.trim()?.takeIf { it.isNotEmpty() }?.let { File(it) }
            ?: File(Environment.getExternalStorageDirectory(), "ximora/skills").takeIf { it.isDirectory }

        val summary = pythonArgs.take(6).joinToString(" ") + if (pythonArgs.size > 6) " …" else ""
        ctx.checkCancelled()
        if (!OperationConfirm.scriptRunSessionAllowed &&
            !ApprovalMode.skipsAllConfirms(ctx.settings.approvalMode)
        ) {
            val confirm = OperationConfirm.request(
                context = ctx.appContext,
                title = ctx.appContext.getString(R.string.python_run_confirm_title),
                message = ctx.appContext.getString(R.string.python_run_confirm_message, "python $summary"),
                allowAlways = true,
                allowOnceLabel = ctx.appContext.getString(R.string.confirm_op_run_once),
                allowAlwaysLabel = ctx.appContext.getString(R.string.confirm_op_run_always),
                denyLabel = ctx.appContext.getString(R.string.confirm_op_run_deny),
            )
            when (confirm) {
                OperationConfirm.ConfirmResult.DENY ->
                    return "用户拒绝了本次 Python 执行，未运行任何代码。不要重试。"
                OperationConfirm.ConfirmResult.ALLOW_ALWAYS ->
                    OperationConfirm.scriptRunSessionAllowed = true
                OperationConfirm.ConfirmResult.ALLOW_ONCE -> Unit
            }
        }
        ctx.checkCancelled()
        ctx.emitProgress("正在运行 Python…", 30)
        val result = runCatching {
            PythonRuntimeManager.runCommand(ctx.appContext, pythonArgs, workDir, timeoutSec * 1000L)
        }.getOrElse { return "Python 执行失败：${it.message ?: "未知错误"}" }
        ctx.emitProgress("Python 执行完成", 100)
        return buildString {
            append("exit=").append(result.exitCode)
            if (result.timedOut) append("（超时 ${timeoutSec}s 已强制结束）")
            append('\n')
            if (result.stdout.isNotBlank()) append("--- stdout ---\n").append(result.stdout).append('\n')
            if (result.stderr.isNotBlank()) append("--- stderr ---\n").append(result.stderr).append('\n')
            if (result.stdout.isBlank() && result.stderr.isBlank()) append("（无输出）")
        }
    }
}