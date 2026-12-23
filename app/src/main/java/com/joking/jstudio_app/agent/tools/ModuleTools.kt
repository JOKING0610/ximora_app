package com.joking.jstudio_app.agent.tools

import android.content.Context
import android.util.Base64
import com.joking.jstudio_app.device.recipe.RecipeEngine
import com.joking.jstudio_app.data.AgentArtifactStore
import com.joking.jstudio_app.data.AgentConversationStub
import com.joking.jstudio_app.tools.ClipboardToolProvider
import com.joking.jstudio_app.tools.DeviceToolProvider
import com.joking.jstudio_app.tools.FileToolProvider
import com.joking.jstudio_app.tools.ImageRenderToolProvider
import com.joking.jstudio_app.tools.NetworkToolProvider
import com.joking.jstudio_app.tools.NotificationToolProvider
import com.joking.jstudio_app.tools.RecipeToolProvider
import com.joking.jstudio_app.tools.SystemToolProvider
import com.joking.jstudio_app.agent.ImageCapableTool
import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import com.joking.jstudio_app.core.ChatImage
import com.joking.jstudio_app.core.DeviceModePreference
import com.joking.jstudio_app.core.RequestedToolCall
import com.joking.jstudio_app.core.ToolDefinition
import com.joking.jstudio_app.core.ToolExecutionContext
import com.joking.jstudio_app.core.ToolProvider
import com.joking.jstudio_app.core.ToolSideEffect
import com.joking.jstudio_app.device.AndroidDeviceGateway
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.buildJsonObject

object ModuleTools {

    private val json = Json { ignoreUnknownKeys = true }

    private val excluded = setOf(
        "ask_user", "history_search", "history_read",
        "network_search", "file_list", "file_read", "file_write",
        "trigger_list", "trigger_save", "trigger_delete", "trigger_run_now",
        "system_shell",
        "system_get_state", "system_volume", "system_display",
        "contacts_search", "calendar_events", "personal_grant_permission",
    )

    private val rename = mapOf(
        "network_fetch" to "web_fetch",
    )

    fun all(context: Context): List<Tool> {
        val appContext = context.applicationContext
        val device = AndroidDeviceGateway(appContext)
        val artifacts = AgentArtifactStore(appContext)
        val providers: List<ToolProvider> = listOf(
            ClipboardToolProvider(appContext),
            NotificationToolProvider(appContext),
            SystemToolProvider(appContext, device),
            RecipeToolProvider(RecipeEngine),
            NetworkToolProvider(),
            DeviceToolProvider(device, { DeviceModePreference.AUTO }),
            FileToolProvider(appContext, AgentConversationStub(), artifacts),
            ImageRenderToolProvider(appContext, artifacts),
        )
        return providers.flatMap { provider ->
            provider.definitions
                .filter { it.id !in excluded }
                .map { definition ->
                    val exposedName = rename[definition.id] ?: definition.id
                    ModuleTool(provider, definition, exposedName)
                }
        }
    }

    private class ModuleTool(
        private val provider: ToolProvider,
        private val definition: ToolDefinition,
        private val exposedName: String,
    ) : ImageCapableTool {

        override val name: String = exposedName
        override val description: String = definition.description
        override val parameters: JsonObject = runCatching {
            json.parseToJsonElement(definition.inputSchema).jsonObject
        }.getOrDefault(buildJsonObject { })

        override val security: ToolSecurityMeta = run {
            val base = ToolSecurityCatalog.forName(exposedName)
            base.copy(
                sideEffect = definition.sideEffect,
                sensitiveRead = base.sensitiveRead || definition.sideEffect == ToolSideEffect.READ && isSensitive(exposedName),
                requiresConfirmation = definition.sideEffect == ToolSideEffect.EXTERNAL_WRITE ||
                    definition.sideEffect == ToolSideEffect.DESTRUCTIVE ||
                    isSensitive(exposedName),
                allowFullAccess = definition.sideEffect == ToolSideEffect.READ ||
                    definition.sideEffect == ToolSideEffect.LOCAL_WRITE,
                riskReason = if (definition.sideEffect == ToolSideEffect.DESTRUCTIVE) {
                    "该工具会修改设备或应用状态"
                } else base.riskReason,
            )
        }

        override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String =
            executeWithImages(args, ctx).first

        override suspend fun executeWithImages(
            args: Map<String, Any?>,
            ctx: ToolContext,
        ): Pair<String, List<String>> {
            val call = RequestedToolCall(
                id = "module-${System.nanoTime()}",
                toolId = definition.id,
                argumentsJson = argsToJson(args),
            )
            val execution = ToolExecutionContext(
                conversationId = ctx.sessionId.orEmpty(),
                runId = "",
                replyMessageId = "",
                userRequest = ctx.settings.customPrompt,
            )
            val result = provider.execute(call, execution)
            val text = if (result.isError) "工具失败：${result.content}" else result.content
            return text to result.images.map { it.toDataUrl() }
        }

        private fun isSensitive(name: String): Boolean =
            name in setOf(
                "clipboard_read", "clipboard_write", "clipboard_clear",
                "notifications_list", "notifications_open", "notifications_action",
                "notifications_reply", "notifications_dismiss",
                "system_get_state", "system_storage_stats",
            )
    }

    private fun ChatImage.toDataUrl(): String {
        val mime = mimeType.ifBlank { "image/jpeg" }
        return "data:$mime;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    private fun argsToJson(args: Map<String, Any?>): String {
        fun toJson(value: Any?): JsonElement = when (value) {
            null -> JsonNull
            is String -> JsonPrimitive(value)
            is Number -> JsonPrimitive(value)
            is Boolean -> JsonPrimitive(value)
            is Map<*, *> -> JsonObject(value.entries.associate { it.key.toString() to toJson(it.value) })
            is Iterable<*> -> JsonArray(value.map(::toJson))
            is Array<*> -> JsonArray(value.map(::toJson))
            else -> JsonPrimitive(value.toString())
        }
        return toJson(args).toString()
    }
}
