package com.joking.jstudio_app.core

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonObject

enum class ToolPermissionMode { REQUEST_APPROVAL, FULL_ACCESS }

data class ToolAccess(
    val enabled: Boolean = true,
    val permission: ToolPermissionMode = ToolPermissionMode.REQUEST_APPROVAL,
)

enum class ToolSideEffect { READ, LOCAL_WRITE, EXTERNAL_WRITE, DESTRUCTIVE }

enum class ToolResultLifetime { PERSISTENT, SINGLE_MODEL_STEP }

enum class ToolCallStatus {
    RECEIVED,
    WAITING_APPROVAL,
    EXECUTING,
    SUCCEEDED,
    FAILED,
    DENIED,
    CANCELLED,
    INTERRUPTED,
}

enum class ToolAvailabilityState { AVAILABLE, NEEDS_PERMISSION, NEEDS_SETUP, DISABLED, UNSUPPORTED, DEGRADED }

data class ToolAvailability(
    val state: ToolAvailabilityState,
    val detail: String = "",
)

data class ToolCapability(
    val id: String,
    val title: String,
    val description: String,
    val toolCount: Int,
    val availability: ToolAvailability,
    val supportsPermissionControl: Boolean = true,
)

data class ToolDefinition(
    val id: String,
    val title: String,
    val description: String,
    val inputSchema: String,
    val sideEffect: ToolSideEffect,
    val providerId: String,
    val userChoices: List<ToolInvocationChoice> = emptyList(),
    val approvalDescription: String = title,
    val resultLifetime: ToolResultLifetime = ToolResultLifetime.PERSISTENT,
    val requiresPermissionApproval: Boolean = true,
)

data class ToolInvocationChoice(
    val id: String,
    val title: String,
    val description: String,
    val argumentsJson: String,
    val requiresOverlayPermission: Boolean = false,
    val recommendsOverlayPermission: Boolean = false,
)

data class RequestedToolCall(
    val id: String,
    val toolId: String,
    val argumentsJson: String,
)

data class ToolCallRecord(
    val id: String,
    val conversationId: String,
    val runId: String,
    val replyMessageId: String,
    val toolId: String,
    val argumentsJson: String,
    val status: ToolCallStatus,
    val result: String? = null,
    val displaySummary: String? = null,
    val error: String? = null,
    val createdAt: Long,
    val updatedAt: Long = createdAt,
)

data class ToolExecutionContext(
    val conversationId: String,
    val runId: String,
    val replyMessageId: String,
    val userRequest: String,
    val toolCallRecordId: String? = null,
)

data class ToolResult(
    val content: String,
    val summary: String,
    val isError: Boolean = false,
    val images: List<ChatImage> = emptyList(),
    val ephemeral: JsonObject? = null,
)

interface ToolProvider {
    val id: String
    val title: String
    val description: String
    val definitions: List<ToolDefinition>
    suspend fun availability(): ToolAvailability =
        ToolAvailability(ToolAvailabilityState.AVAILABLE)
    suspend fun execute(call: RequestedToolCall, context: ToolExecutionContext): ToolResult
    fun approvalSummary(call: RequestedToolCall): String? = null
    suspend fun finish(context: ToolExecutionContext) = Unit
}

class ToolRegistry(providers: List<ToolProvider>) {
    private val providers = providers.toList()
    private val providersByTool = buildMap {
        this@ToolRegistry.providers.forEach { provider ->
            provider.definitions.forEach { definition ->
                check(definition.providerId == provider.id) {
                    localizedText("工具 ${definition.id} 的能力组与提供者不一致", "The capability group for tool ${definition.id} does not match its provider.")
                }
                check(put(definition.id, provider) == null) { localizedText("工具 ID 重复：${definition.id}", "Duplicate tool ID: ${definition.id}") }
            }
        }
    }
    val definitions: List<ToolDefinition>
        get() = providers.flatMap(ToolProvider::definitions)
    val capabilityPlaceholders: List<ToolCapability>
        get() = providers.map { provider ->
            ToolCapability(
                provider.id,
                provider.title,
                provider.description,
                provider.definitions.size,
                ToolAvailability(ToolAvailabilityState.NEEDS_SETUP, localizedText("正在检查可用性", "Checking availability")),
                provider.definitions.any(ToolDefinition::requiresPermissionApproval),
            )
        }

    fun definition(id: String): ToolDefinition? = definitions.firstOrNull { it.id == id }

    fun capabilityTitle(id: String): String? = providers.firstOrNull { it.id == id }?.title

    fun approvalSummary(call: RequestedToolCall): String? =
        providersByTool[call.toolId]?.approvalSummary(call)

    suspend fun capabilities(): List<ToolCapability> = providers.map { provider ->
        ToolCapability(
            provider.id,
            provider.title,
            provider.description,
            provider.definitions.size,
            provider.availability(),
            provider.definitions.any(ToolDefinition::requiresPermissionApproval),
        )
    }

    suspend fun availableDefinitions(): List<ToolDefinition> = providers.flatMap { provider ->
        if (provider.availability().state.isUsable()) provider.definitions else emptyList()
    }

    suspend fun execute(call: RequestedToolCall, context: ToolExecutionContext): ToolResult {
        val provider = providersByTool[call.toolId] ?: run {
            val error = localizedText("未知工具", "Unknown tool")
            return ToolResult(
                "{\"error\":\"$error\"}",
                localizedText("未知工具 ${call.toolId}", "Unknown tool ${call.toolId}"),
                true,
            )
        }
        val availability = provider.availability()
        if (!availability.state.isUsable()) {
            return ToolResult(
                "{\"error\":\"${availability.detail.ifBlank { availability.state.name }}\"}",
                availability.detail.ifBlank { localizedText("工具当前不可用", "Tool currently unavailable") },
                true,
            )
        }
        return provider.execute(call, context)
    }

    suspend fun finish(context: ToolExecutionContext) {
        providers.forEach { provider -> runCatching { provider.finish(context) } }
    }
}

interface ToolPermissionStore {
    val accesses: Flow<Map<String, ToolAccess>>
    suspend fun access(capabilityId: String): ToolAccess
    suspend fun setEnabled(capabilityId: String, enabled: Boolean)
    suspend fun setPermission(capabilityId: String, mode: ToolPermissionMode)
}

private fun ToolAvailabilityState.isUsable() =
    this == ToolAvailabilityState.AVAILABLE || this == ToolAvailabilityState.DEGRADED

data class ToolApprovalRequest(
    val callId: String,
    val conversationId: String,
    val toolId: String,
    val capabilityTitle: String,
    val actionTitle: String,
    val description: String,
    val argumentsJson: String,
    val argumentsSummary: String? = null,
    val choices: List<ToolInvocationChoice> = emptyList(),
    val requiresPermissionApproval: Boolean = true,
)

data class ToolApprovalDecision(
    val allowed: Boolean,
    val choiceId: String? = null,
    val permanentlyAllowCapability: Boolean = false,
)
