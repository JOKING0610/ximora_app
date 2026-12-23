package com.joking.jstudio_app.agent.tools

import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.joking.jstudio_app.agent.ApprovalMode
import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import com.joking.jstudio_app.core.ToolSideEffect
import com.joking.jstudio_app.ui.OperationConfirm
import com.joking.jstudio_app.util.ToolPermissionBridge
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ToolSecurityMeta(
    val sideEffect: ToolSideEffect = ToolSideEffect.READ,
    val sensitiveRead: Boolean = false,
    val requiresConfirmation: Boolean = false,
    val allowFullAccess: Boolean = true,
    val permissions: List<String> = emptyList(),
    val riskReason: String = "",
    val rateLimitPerMinute: Int = 60,
    val chatAllowedActions: Set<String> = emptySet(),
    val chatModeAllowed: Boolean = false,
) {
    val isHighRisk: Boolean
        get() = sideEffect == ToolSideEffect.EXTERNAL_WRITE || sideEffect == ToolSideEffect.DESTRUCTIVE
}

enum class ToolPackage(
    val id: String,
    val defaultEnabled: Boolean,
    val highRisk: Boolean,
) {
    CORE("core", true, false),
    WEB("web", true, false),
    FILES_DOCS("files_docs", true, false),
    SYSTEM("system", true, false),
    BROWSER_SCREEN("browser_screen", true, false),
    MEDIA_GEN("media_gen", true, false),
    APP_BUILD("app_build", true, false),
    DELEGATION("delegation", false, false),
    DEV_RUNTIME("dev_runtime", false, false),
    CLIPBOARD("clipboard", false, false),
    NOTIFICATIONS("notifications", false, false),
    NOVEL("novel", false, false),
    COMMUNICATION("communication", false, true),
    CAPTURE("capture", false, true),
    ADVANCED_DEVICE("advanced_device", false, true),
    ADB("adb", false, true),
    RECIPES("recipes", false, false),
}

object ToolPackageCatalog {
    private val exact: Map<String, ToolPackage> = buildMap {
        listOf(
            "ask_user", "time", "workspace", "attachment", "task", "skill",
            "memory_edit", "history_search", "system_time",
            "list_workspace", "read_workspace_file", "write_file", "edit_file", "delete_file", "move_file",
        ).forEach { put(it, ToolPackage.CORE) }

        listOf(
            "http_request", "web_fetch", "network_fetch",
        ).forEach { put(it, ToolPackage.WEB) }

        listOf("python", "start_web_service").forEach { put(it, ToolPackage.DEV_RUNTIME) }
        put("deep_read", ToolPackage.DELEGATION)

        listOf(
            "document_write", "document_inspect", "document_edit", "file_share", "image_render",
            "archive", "view_image", "media_probe", "search_workspace", "pick_file", "open_file",
            "file_list", "file_read", "file_write", "ocr_image", "scan_code", "pdf_create",
        ).forEach { put(it, ToolPackage.FILES_DOCS) }

        listOf(
            "notification_send", "device_info", "device_control",
            "calendar", "calendar_events", "app",
            "network_diag", "system_open_uri", "system_open_panel", "system_share_text",
            "system_storage_stats", "system_clear_cache", "system_free_memory",
            "contacts_search", "personal_grant_permission",
        ).forEach { put(it, ToolPackage.SYSTEM) }

        listOf(
            "location_get", "alarm_set", "usage_stats", "media_library",
        ).forEach { put(it, ToolPackage.ADVANCED_DEVICE) }

        listOf("clipboard_read", "clipboard_write", "clipboard_clear")
            .forEach { put(it, ToolPackage.CLIPBOARD) }
        listOf(
            "notifications_list", "notifications_open", "notifications_action",
            "notifications_reply", "notifications_dismiss", "notifications_open_settings",
        ).forEach { put(it, ToolPackage.NOTIFICATIONS) }
        listOf("novel_search", "novel_download").forEach { put(it, ToolPackage.NOVEL) }

        listOf(
            "browser_open", "browser_read", "browser_observe", "browser_tap", "browser_type",
            "browser_scroll", "browser_back", "browser_screenshot", "browser_record",
            "browser_tabs", "browser_wait_for", "browser_press_key", "browser_dialog",
            "browser_download", "browser_hand_to_user", "browser_close",
            "screen_read", "screen_wait", "screenshot", "screen_tap", "screen_type",
            "screen_swipe", "screen_key", "screen_batch", "app_launch", "app_list",
            "notification_read", "screen_skill",
        ).forEach { put(it, ToolPackage.BROWSER_SCREEN) }

        listOf("generate_image", "edit_image", "generate_video", "generate_speech")
            .forEach { put(it, ToolPackage.MEDIA_GEN) }

        listOf("create_app", "build_app", "set_app_icon").forEach { put(it, ToolPackage.APP_BUILD) }
        listOf("delegate_task", "delegate_result").forEach { put(it, ToolPackage.DELEGATION) }

        listOf("contacts", "sms", "call", "email", "map").forEach { put(it, ToolPackage.COMMUNICATION) }
        listOf("camera_photo", "audio_record", "screen_record", "speech_recognize")
            .forEach { put(it, ToolPackage.CAPTURE) }

        listOf(
            "device_list_apps", "device_open", "device_observe", "device_action",
            "device_batch", "device_gesture", "device_wait_for", "device_close",
        ).forEach { put(it, ToolPackage.ADVANCED_DEVICE) }

        put("adb", ToolPackage.ADB)
        listOf("recipe_list", "recipe_run", "recipe_save", "recipe_remove")
            .forEach { put(it, ToolPackage.RECIPES) }
    }

    fun packageOf(toolName: String): ToolPackage = exact[toolName] ?: when {
        toolName.startsWith("habit_") -> ToolPackage.CORE
        toolName.startsWith("adb") -> ToolPackage.ADB
        toolName.startsWith("novel_") -> ToolPackage.NOVEL
        toolName.startsWith("clipboard_") -> ToolPackage.CLIPBOARD
        toolName.startsWith("notifications_") -> ToolPackage.NOTIFICATIONS
        toolName.startsWith("contacts") || toolName.startsWith("sms") ||
            toolName.startsWith("call") || toolName == "email" || toolName == "map" ->
            ToolPackage.COMMUNICATION
        toolName.startsWith("camera_") || toolName.startsWith("audio_") ||
            toolName.startsWith("screen_record") || toolName.startsWith("speech_") ->
            ToolPackage.CAPTURE
        toolName.startsWith("browser_") || toolName.startsWith("screen_") ||
            toolName == "screenshot" || toolName.startsWith("app_") ->
            ToolPackage.BROWSER_SCREEN
        toolName.startsWith("generate_") || toolName.startsWith("edit_image") ->
            ToolPackage.MEDIA_GEN
        toolName.startsWith("document_") || toolName.startsWith("file_") ||
            toolName.startsWith("image_") ->
            ToolPackage.FILES_DOCS
        toolName.startsWith("network_") || toolName == "web_fetch" || toolName == "http_request" ->
            ToolPackage.WEB
        else -> ToolPackage.CORE
    }

    fun isEnabled(pkg: ToolPackage, overrides: String): Boolean {
        if (pkg == ToolPackage.CORE) return true
        val token = overrides.split(',', ';')
            .map { it.trim() }
            .lastOrNull { it.startsWith("${pkg.id}=") }
            ?: return pkg.defaultEnabled
        return when (token.substringAfter('=').trim().lowercase()) {
            "1", "true", "on", "yes" -> true
            "0", "false", "off", "no" -> false
            else -> pkg.defaultEnabled
        }
    }
}

data class SecurityDecision(
    val allowed: Boolean,
    val reason: String? = null,
)

object ToolSecurityPolicy {

    private val calls = ConcurrentHashMap<String, ArrayDeque<Long>>()

    private fun allowByRate(toolName: String, limitPerMinute: Int): Boolean {
        val now = System.currentTimeMillis()
        val windowStart = now - 60_000L
        val deque = calls.getOrPut(toolName) { ArrayDeque() }
        synchronized(deque) {
            while (deque.isNotEmpty() && deque.first() < windowStart) deque.removeFirst()
            if (deque.size >= limitPerMinute) return false
            deque.addLast(now)
            return true
        }
    }

    private fun needsConfirmation(tool: Tool, args: Map<String, Any?>, meta: ToolSecurityMeta): Boolean {
        if (!meta.requiresConfirmation) return false
        val action = (args["action"] as? String)?.trim()?.lowercase()
        val method = (args["method"] as? String)?.trim()?.uppercase()
        return when (tool.name) {
            "http_request" -> {
                val mutating = method in setOf("POST", "PUT", "PATCH", "DELETE")
                val batchMutating = (args["requests"] as? List<*>)?.any { item ->
                    val m = ((item as? Map<*, *>)?.get("method") as? String)?.uppercase()
                    m in setOf("POST", "PUT", "PATCH", "DELETE")
                } == true
                mutating || batchMutating
            }
            "clipboard" -> action != "read"
            "app" -> action != "info"
            "archive" -> action != "list"
            "calendar" -> action !in setOf("list_events", "list_calendars")
            "workspace" -> action !in setOf("list", "read")
            else -> true
        }
    }

    private val crossWorkspaceTools = setOf(
        "read_file", "write_file", "edit_file", "delete_file",
        "move_file", "copy_file", "workspace", "git",
        "list_workspace", "read_workspace_file",
    )

    private suspend fun isCrossWorkspaceAccess(
        ctx: ToolContext,
        toolName: String,
        args: Map<String, Any?>,
    ): Boolean {
        if (toolName !in crossWorkspaceTools) return false
        val current = AgentWorkspace.dirFor(ctx.appContext, ctx.sessionId) ?: return false
        val currentPath = runCatching { current.canonicalPath }.getOrNull() ?: return false
        val rootPath = runCatching { AgentWorkspace.root().canonicalPath }.getOrNull() ?: return false
        val rawPaths = buildList {
            AgentWorkspace.pickFileArg(args)?.let(::add)
            AgentWorkspace.pickArg(args, listOf("to", "target", "dest", "destination"))?.let(::add)
        }
        return rawPaths.any { raw ->
            val resolved = AgentWorkspace.resolveToolPath(current, raw) ?: return@any false
            val path = runCatching { resolved.canonicalPath }.getOrNull() ?: return@any false
            path.startsWith(rootPath + File.separator) &&
                path != currentPath &&
                !path.startsWith(currentPath + File.separator)
        }
    }

    suspend fun check(tool: Tool, ctx: ToolContext, args: Map<String, Any?> = emptyMap()): SecurityDecision {
        val meta = tool.security

        val missing = meta.permissions.filterNot { permission ->
            ContextCompat.checkSelfPermission(ctx.appContext, permission) == PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            val granted = ToolPermissionBridge.ensure(ctx.appContext, missing)
            if (!granted) {
                return SecurityDecision(
                    false,
                    "缺少权限：${missing.joinToString()}。用户未授予，请引导到系统设置开启后重试",
                )
            }
        }

        if (!allowByRate(tool.name, meta.rateLimitPerMinute)) {
            return SecurityDecision(false, "工具调用过于频繁（${tool.name} 限制 ${meta.rateLimitPerMinute} 次/分钟），请稍后重试")
        }

        val crossWorkspace = isCrossWorkspaceAccess(ctx, tool.name, args)
        if ((needsConfirmation(tool, args, meta) || crossWorkspace) &&
            ApprovalMode.needsUserConfirm(ctx.settings.approvalMode, meta.isHighRisk)
        ) {
            val result = if (crossWorkspace) {
                OperationConfirm.request(
                    context = ctx.appContext,
                    title = "访问其他工作区",
                    message = "该操作会读写本对话工作区之外的目录，需要你确认。",
                    allowAlways = false,
                )
            } else {
                OperationConfirm.request(
                    context = ctx.appContext,
                    title = "确认执行 ${tool.name}",
                    message = meta.riskReason.ifBlank { "该操作需要你的确认" },
                    allowAlways = false,
                )
            }
            if (result != OperationConfirm.ConfirmResult.ALLOW_ONCE &&
                result != OperationConfirm.ConfirmResult.ALLOW_ALWAYS
            ) {
                return SecurityDecision(false, "用户取消了这次操作，不要自动重试")
            }
        }
        return SecurityDecision(true)
    }
}

object Redaction {
    private val secretHeader = Regex(
        "(?i)(authorization|cookie|set-cookie|x-api-key|api[-_]?key|token|secret|password)\\s*[:=]\\s*(?:bearer\\s+)?([^\\s,;]+)",
    )
    private val phone = Regex("(?<!\\d)(1[3-9]\\d{9})(?!\\d)")

    fun mask(text: String): String = text
        .replace(secretHeader) { m -> "${m.groupValues[1]}: ****" }
        .replace(phone) { m -> m.value.take(3) + "****" + m.value.takeLast(4) }

    fun maskArguments(raw: String): String = mask(raw).take(300)
}

data class ToolAuditEvent(
    val at: Long,
    val tool: String,
    val sideEffect: ToolSideEffect,
    val decision: String,
    val durationMs: Long = 0L,
    val resultChars: Int = 0,
)

object ToolAuditStore {
    private const val MAX = 200
    private val _events = MutableStateFlow<List<ToolAuditEvent>>(emptyList())
    val events: StateFlow<List<ToolAuditEvent>> = _events.asStateFlow()

    fun record(event: ToolAuditEvent) {
        _events.update { old -> (old + event).takeLast(MAX) }
    }

    fun clear() {
        _events.value = emptyList()
    }
}

object ToolSecurityCatalog {

    private val destructive = setOf(
        "python", "build_app", "adb", "app",
        "screen_batch", "screen_swipe", "screen_key",
        "browser_hand_to_user", "browser_download", "browser_close",
        "novel_download", "share", "archive",
    )

    private val externalWrite = setOf(
        "copy_file", "create_app", "set_app_icon", "git",
        "workspace", "write_file", "edit_file", "delete_file", "move_file",
        "browser_open", "browser_tap", "browser_type", "browser_scroll", "browser_back",
        "browser_record", "browser_tabs", "browser_press_key", "browser_dialog",
        "screen_tap", "screen_type", "app_launch", "notification_read",
        "generate_image", "edit_image", "generate_video", "generate_speech",
        "delegate_task", "delegate_result", "memory_edit",
        "device_control", "alarm_set", "notification_send", "open_file",
        "camera_photo", "audio_record", "screen_record", "http_request",
        "file_share",
    )

    private val localWrite = setOf(
        "task", "task_create", "task_update", "task_delete", "task_run",
        "skill", "skill_install",
        "pdf_create", "pick_file", "file_write", "document_write", "document_edit",
        "image_render", "calendar",
    )

    private val sensitiveRead = setOf(
        "clipboard_read", "location_get", "contacts", "contacts_search",
        "sms", "call", "call_log", "notifications_list", "usage_stats",
        "media_library", "view_attachment", "read_file", "attachment",
        "screen_read", "screenshot", "browser_screenshot", "browser_read",
        "history_search", "history_read", "document_inspect",
    )

    private val confirmRequired = setOf(
        "adb", "clipboard", "clipboard_write", "contacts", "sms", "call",
        "location_get", "alarm_set", "share", "app", "camera_photo",
        "audio_record", "screen_record", "archive", "calendar", "file_share",
    )

    private val chatAllowed = setOf(
        "ask_user", "view_attachment", "memory_edit",
        "generate_image", "edit_image", "generate_video", "generate_speech",
        "delegate_task", "delegate_result",
        "browser_open", "browser_read", "browser_screenshot",
        "time", "attachment", "task", "skill", "web_fetch", "network_fetch",
        "device_info", "search_workspace", "view_image", "media_probe",
        "ocr_image", "scan_code", "network_diag", "speech_recognize",
        "history_search", "system_time",
        "list_workspace", "read_workspace_file",
    )

    private val chatActions: Map<String, Set<String>> = mapOf(
        "workspace" to setOf("list", "read"),
        "skill" to setOf("read", "search"),
        "clipboard" to setOf("read"),
        "clipboard_read" to setOf("read"),
        "archive" to setOf("list"),
        "http_request" to setOf("GET", "HEAD"),
        "app" to setOf("info"),
        "notifications_list" to setOf("list"),
        "system_get_state" to setOf("get"),
    )

    fun forName(name: String): ToolSecurityMeta {        val side = when {
            name in destructive -> ToolSideEffect.DESTRUCTIVE
            name in externalWrite -> ToolSideEffect.EXTERNAL_WRITE
            name in localWrite -> ToolSideEffect.LOCAL_WRITE
            else -> ToolSideEffect.READ
        }
        val sensitive = name in sensitiveRead
        return ToolSecurityMeta(
            sideEffect = side,
            sensitiveRead = sensitive,
            requiresConfirmation = name in confirmRequired,
            allowFullAccess = side != ToolSideEffect.EXTERNAL_WRITE && side != ToolSideEffect.DESTRUCTIVE,
            permissions = permissionsFor(name),
            riskReason = riskFor(name),
            rateLimitPerMinute = when {
                name == "adb" -> 10
                name == "sms" || name == "call" -> 5
                name.startsWith("camera_") || name.startsWith("audio_") || name.startsWith("screen_record") -> 3
                else -> 60
            },
            chatAllowedActions = chatActions[name].orEmpty(),
            chatModeAllowed = name in chatAllowed,
        )
    }

    fun chatModeVisible(name: String): Boolean {
        val meta = forName(name)
        return meta.chatModeAllowed || meta.chatAllowedActions.isNotEmpty()
    }

    fun chatModeAllows(name: String, args: Map<String, Any?>): Boolean {
        val meta = forName(name)
        if (meta.chatModeAllowed) return true
        if (meta.chatAllowedActions.isEmpty()) return false
        val action = (args["action"] as? String)?.trim()?.lowercase()
            ?: (args["method"] as? String)?.trim()?.uppercase()
            ?: return false
        return action in meta.chatAllowedActions
    }

    private fun permissionsFor(name: String): List<String> = when (name) {
        "location_get" -> listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        "audio_record", "speech_recognize" -> listOf(Manifest.permission.RECORD_AUDIO)
        else -> emptyList()
    }

    private fun riskFor(name: String): String = when (name) {
        "adb" -> "ADB 可修改系统与应用，命令将在你确认后执行"
        "sms" -> "将发送短信，可能产生费用"
        "call" -> "将拨出电话"
        "contacts" -> "将读取或修改联系人"
        "app" -> "将安装或卸载应用"
        "share" -> "将把内容交给其他应用"
        "clipboard" -> "将读取或覆盖剪贴板"
        "location_get" -> "将读取你的位置"
        "alarm_set" -> "将创建系统闹钟"
        "screen_record" -> "将录制屏幕"
        "audio_record" -> "将录制麦克风"
        "camera_photo" -> "将调用相机拍照"
        else -> "该操作需要你的确认"
    }
}
