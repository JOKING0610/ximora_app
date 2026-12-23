package com.joking.jstudio_app.agent.tools

import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import com.joking.jstudio_app.core.DeviceResult
import com.joking.jstudio_app.core.ShellResult
import com.joking.jstudio_app.device.AndroidDeviceGateway
import com.joking.jstudio_app.device.root.ShizukuShell
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

class AdbTool : Tool {

    override val name: String = "adb"

    override val description: String =
        "以 ADB/Root/Shizuku 身份执行受限命令。action=status/shell/install/uninstall/keyevent/logcat/screencap/devices/connect/disconnect/pair。" +
            "shell 只允许单条白名单命令，禁止管道与重定向；安装/卸载需单独确认。" +
            "无线动作只连接你明确填写的主机与端口，不扫描网络，配对码不写入日志或结果；设备没有 adb 客户端时会如实说明。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("action") {
                put("type", "string")
                putJsonArray("enum") {
                    add(JsonPrimitive("status"))
                    add(JsonPrimitive("shell"))
                    add(JsonPrimitive("install"))
                    add(JsonPrimitive("uninstall"))
                    add(JsonPrimitive("keyevent"))
                    add(JsonPrimitive("logcat"))
                    add(JsonPrimitive("screencap"))
                    add(JsonPrimitive("devices"))
                    add(JsonPrimitive("connect"))
                    add(JsonPrimitive("disconnect"))
                    add(JsonPrimitive("pair"))
                }
                put("description", "要执行的 ADB 动作")
            }
            putJsonObject("host") {
                put("type", "string")
                put("description", "无线 connect/pair/disconnect 的目标主机（IP 或主机名），只使用你填写的值，不会自动扫描")
            }
            putJsonObject("port") {
                put("type", "integer")
                put("description", "无线目标端口（1-65535），与 host 一起使用")
            }
            putJsonObject("pairing_code") {
                put("type", "string")
                put("description", "pair 时的 6 位配对码；不会写入日志或返回结果")
            }
            putJsonObject("command") { put("type", "string"); put("description", "shell 动作的单条白名单命令，最长 400 字符") }
            putJsonObject("package") { put("type", "string"); put("description", "卸载或查询的包名") }
            putJsonObject("path") { put("type", "string"); put("description", "install 时工作区 APK 路径") }
            putJsonObject("key") { put("type", "string"); put("description", "keyevent 键名或数字 keycode，如 home/back/26") }
            putJsonObject("lines") { put("type", "integer"); put("description", "logcat 行数，默认 200，最大 1000") }
            putJsonObject("timeout_ms") { put("type", "integer"); put("description", "命令超时毫秒，默认 15000，最大 60000") }
            putJsonObject("transport") {
                put("type", "string")
                putJsonArray("enum") { add(JsonPrimitive("auto")); add(JsonPrimitive("shizuku")); add(JsonPrimitive("root")) }
                put("description", "传输通道，默认 auto（Root 优先，其次 Shizuku）")
            }
        }
        putJsonArray("required") { add(JsonPrimitive("action")) }
    }

    private val whitelist = setOf(
        "am", "pm", "dumpsys", "settings", "getprop", "input", "cmd", "wm",
        "content", "appops", "uiautomator", "cat", "ls", "df", "ps", "free",
        "top", "id", "logcat", "screencap",
    )

    private val forbidden = Regex(
        "(?i)(^|\\s)(rm|reboot|shutdown|su|mount|dd|mkfs)(\\s|$)|" +
            "pm\\s+(clear|grant|revoke)|settings\\s+put\\s+secure|content\\s+delete",
    )
    private val metachars = Regex("[;|&<>`\\n]|\\$\\(|\\$\\{")
    private val packagePattern = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")

    private val gateway: AndroidDeviceGateway by lazy {
        AndroidDeviceGateway.configureRootShell()
        AndroidDeviceGateway(appContextHolder)
    }

    private lateinit var appContextHolder: android.content.Context

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        appContextHolder = ctx.appContext
        val action = (args["action"] as? String)?.lowercase() ?: "status"
        return when (action) {
            "status" -> status()
            "devices" -> "当前为本机 ADB 通道（Root/Shizuku），不涉及网络设备列表。"
            "shell" -> shell(args, ctx)
            "install" -> install(args, ctx)
            "uninstall" -> uninstall(args, ctx)
            "keyevent" -> keyevent(args, ctx)
            "logcat" -> logcat(args, ctx)
            "screencap" -> screencap(ctx)
            "connect" -> wireless(args, ctx, pairing = false)
            "pair" -> wireless(args, ctx, pairing = true)
            "disconnect" -> wirelessDisconnect(args, ctx)
            else -> "不支持的 adb action：$action"
        }
    }

    private fun status(): String {
        val shizukuAlive = ShizukuShell.binderAlive()
        val shizukuGranted = ShizukuShell.hasPermission()
        val root = runCatching { gateway.rootAccessState() }.getOrNull()
        return buildString {
            appendLine("ADB 通道状态：")
            appendLine("- Shizuku 服务：${if (shizukuAlive) "可用" else "未检测到"}")
            appendLine("- Shizuku 授权：${if (shizukuGranted) "已授予" else "未授予"}")
            if (root != null) {
                appendLine("- Root：available=${root.available} enabled=${root.enabled} granted=${root.granted}")
                appendLine("- 说明：${root.detail}")
            }
            append("- 支持动作：status/shell/install/uninstall/keyevent/logcat/screencap/devices")
        }
    }

    private suspend fun shell(args: Map<String, Any?>, ctx: ToolContext): String {
        val command = (args["command"] as? String)?.trim().orEmpty()
        val error = validateCommand(command)
        if (error != null) return "ADB 命令被拒绝：$error"
        ctx.emitProgress("执行 ADB 命令…", 30)
        return runCommand(command, timeout(args))
    }

    private suspend fun install(args: Map<String, Any?>, ctx: ToolContext): String {
        val raw = (args["path"] as? String)?.trim().orEmpty()
        if (raw.isEmpty()) return "缺少 path：请提供工作区内的 APK 路径。"
        val file = resolveWorkspaceFile(ctx, raw) ?: return "APK 必须位于本会话工作区或附件目录内：$raw"
        if (!file.name.endsWith(".apk", true)) return "只允许安装 .apk 文件。"
        val quoted = file.absolutePath.replace("\"", "")
        ctx.emitProgress("安装 APK：${file.name}", 40)
        return runCommand("pm install -r \"$quoted\"", timeout(args))
    }

    private suspend fun uninstall(args: Map<String, Any?>, ctx: ToolContext): String {
        val pkg = (args["package"] as? String)?.trim().orEmpty()
        if (!packagePattern.matches(pkg)) return "包名格式无效：$pkg"
        ctx.emitProgress("卸载应用：$pkg", 40)
        return runCommand("pm uninstall $pkg", timeout(args))
    }

    private suspend fun keyevent(args: Map<String, Any?>, ctx: ToolContext): String {
        val key = (args["key"] as? String)?.trim().orEmpty()
        val code = KEYCODES[key.lowercase()] ?: key.toIntOrNull()
        if (code == null || code !in 0..300) return "不支持的按键：$key"
        ctx.emitProgress("发送按键：$key", 30)
        return runCommand("input keyevent $code", timeout(args))
    }

    private suspend fun logcat(args: Map<String, Any?>, ctx: ToolContext): String {
        val lines = ((args["lines"] as? Number)?.toInt() ?: 200).coerceIn(1, 1000)
        ctx.emitProgress("读取日志", 30)
        return runCommand("logcat -d -t $lines", timeout(args))
    }

    private suspend fun screencap(ctx: ToolContext): String {
        val dir = ctx.appContext.getExternalFilesDir(null) ?: ctx.appContext.filesDir
        val file = java.io.File(dir, "adb_screencap_${System.currentTimeMillis()}.png")
        ctx.emitProgress("截屏", 30)
        val result = executeRaw("screencap -p \"${file.absolutePath}\"", 15_000)
        return if (result == null) "截屏失败：ADB 通道不可用。" else
            "已保存截图：${file.absolutePath}\nMEDIA_IMAGES=${file.absolutePath}"
    }

    private suspend fun wireless(args: Map<String, Any?>, ctx: ToolContext, pairing: Boolean): String {
        val host = (args["host"] as? String)?.trim().orEmpty()
        val port = (args["port"] as? Number)?.toInt()
        AdbEndpointPolicy.hostError(host)?.let { return "无线目标无效：$it" }
        if (port == null) return "缺少 port（1-65535）。"
        AdbEndpointPolicy.portError(port)?.let { return "无线目标无效：$it" }
        val code = (args["pairing_code"] as? String)?.trim()
        if (pairing) {
            AdbEndpointPolicy.pairingCodeError(code)?.let { return "配对参数无效：$it" }
        }
        val adbPath = locateAdb() ?: return NO_ADB_CLIENT
        val target = "$host:$port"
        val command = if (pairing) {
            "\"$adbPath\" pair $target $code"
        } else {
            "\"$adbPath\" connect $target"
        }
        ctx.emitProgress(if (pairing) "正在配对无线 ADB…" else "正在连接无线 ADB…", 25)
        val result = executeRaw(command, timeout(args)) ?: return "ADB 通道不可用：请先启用 Root 或安装并授权 Shizuku。"
        val stdout = maskPairingCode(result.stdout.take(2_000), code)
        val stderr = maskPairingCode(result.stderr.take(1_000), code)
        return buildString {
            appendLine(
                if (pairing) {
                    "无线配对结果（仅使用你填写的主机与端口，未扫描网络）："
                } else {
                    "无线连接结果（仅使用你填写的主机与端口，未扫描网络）："
                },
            )
            appendLine("exit_code=${result.exitCode}")
            appendLine(stdout)
            if (stderr.isNotBlank()) appendLine(stderr)
            if (pairing) append("配对码不会写入日志或结果。")
        }
    }

    private suspend fun wirelessDisconnect(args: Map<String, Any?>, ctx: ToolContext): String {
        val host = (args["host"] as? String)?.trim().orEmpty()
        val port = (args["port"] as? Number)?.toInt()
        val target = if (host.isBlank()) {
            null
        } else {
            AdbEndpointPolicy.hostError(host)?.let { return "无线目标无效：$it" }
            if (port == null) return "指定 host 时需要同时提供 port。"
            AdbEndpointPolicy.portError(port)?.let { return "无线目标无效：$it" }
            "$host:$port"
        }
        val adbPath = locateAdb() ?: return NO_ADB_CLIENT
        val command = if (target == null) "\"$adbPath\" disconnect" else "\"$adbPath\" disconnect $target"
        ctx.emitProgress("断开无线 ADB…", 25)
        val result = executeRaw(command, timeout(args)) ?: return "ADB 通道不可用：请先启用 Root 或安装并授权 Shizuku。"
        return buildString {
            appendLine("无线断开结果：")
            appendLine("exit_code=${result.exitCode}")
            appendLine(result.stdout.take(2_000))
            if (result.stderr.isNotBlank()) appendLine(result.stderr.take(1_000))
        }
    }

    private suspend fun locateAdb(): String? {
        val result = executeRaw("which adb", 5_000) ?: return null
        val path = result.stdout.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.startsWith("/") }
            ?: return null
        return path.takeIf { it.matches(Regex("/[A-Za-z0-9._+-]+(?:/[A-Za-z0-9._+-]+)*")) }
    }

    private fun maskPairingCode(text: String, code: String?): String =
        if (code.isNullOrBlank()) text else text.replace(code, "******")

    private fun validateCommand(command: String): String? {
        if (command.length !in 2..400) return "命令长度需在 2-400 字符之间。"
        if (metachars.containsMatchIn(command)) return "命令包含不允许的 shell 元字符（; | & > < ` $() 或换行）。"
        val first = command.split(Regex("\\s+")).firstOrNull()?.substringBefore('/') ?: return "命令为空。"
        if (first !in whitelist) return "命令 $first 不在白名单内。"
        if (forbidden.containsMatchIn(command)) return "命令包含被禁止的高风险子命令。"
        return null
    }

    private fun timeout(args: Map<String, Any?>): Long =
        ((args["timeout_ms"] as? Number)?.toLong() ?: 15_000L).coerceIn(1_000L, 60_000L)

    private suspend fun runCommand(command: String, timeoutMs: Long): String {
        val result = executeRaw(command, timeoutMs) ?: return "ADB 通道不可用：请先启用 Root 或安装并授权 Shizuku。"
        val truncated = result.stdout.length > 8_000
        val out = buildString {
            appendLine("exit_code=${result.exitCode}")
            appendLine("stdout：")
            appendLine(result.stdout.take(8_000))
            if (result.stderr.isNotBlank()) {
                appendLine("stderr：")
                appendLine(result.stderr.take(2_000))
            }
            if (truncated) append("（stdout 已截断）")
        }
        return out
    }

    private suspend fun executeRaw(command: String, timeoutMs: Long): ShellResult? {
        val result = runCatching { gateway.shell(command) }.getOrNull() ?: return null
        return when (result) {
            is DeviceResult.Success -> result.value
            is DeviceResult.Unsupported -> {
                runCatching { ShizukuShell.exec(command, timeoutMs) }.getOrNull()?.let {
                    when (it) {
                        is DeviceResult.Success -> it.value
                        else -> null
                    }
                }
            }
            else -> null
        }
    }

    private suspend fun resolveWorkspaceFile(ctx: ToolContext, raw: String): java.io.File? {
        val sessionId = ctx.sessionId ?: return null
        val ws = AgentWorkspace.dirFor(ctx.appContext, sessionId) ?: return null
        val rawFile = java.io.File(raw)
        val candidate = if (rawFile.isAbsolute) rawFile else java.io.File(ws, raw)
        val canonical = runCatching { candidate.canonicalFile }.getOrNull() ?: return null
        val root = runCatching { ws.canonicalFile }.getOrNull() ?: return null
        return canonical.takeIf { it.path.startsWith(root.path) && it.isFile }
    }

    private companion object {
        const val NO_ADB_CLIENT =
            "当前设备没有可用的 adb 客户端，无法发起无线 ADB 连接。请使用系统「无线调试」或在电脑上执行 adb；本工具不会自动扫描网络。"

        val KEYCODES = mapOf(
            "home" to 3, "back" to 4, "call" to 5, "endcall" to 6,
            "volume_up" to 24, "volume_down" to 25, "power" to 26,
            "camera" to 27, "enter" to 66, "delete" to 67, "tab" to 61,
            "space" to 62, "menu" to 82, "search" to 84,
            "notification" to 83, "recents" to 187,
        )
    }
}

internal object AdbEndpointPolicy {

    private val hostPattern = Regex("(?i)[a-z0-9](?:[a-z0-9._-]{0,252})")

    fun hostError(host: String): String? = when {
        host.isBlank() -> "缺少 host。"
        !hostPattern.matches(host) -> "host 只允许字母、数字、点、短横线和下划线，且不能以符号开头。"
        else -> null
    }

    fun portError(port: Int): String? =
        if (port !in 1..65535) "port 必须在 1-65535 之间。" else null

    fun pairingCodeError(code: String?): String? =
        if (code == null || !Regex("\\d{6}").matches(code)) "pairing_code 必须是 6 位数字。" else null
}
