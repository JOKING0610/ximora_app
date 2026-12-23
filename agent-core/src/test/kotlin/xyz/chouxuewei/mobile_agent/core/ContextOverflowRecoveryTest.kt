package com.joking.jstudio_app.core

import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.*
import org.junit.Test

class ContextOverflowRecoveryTest {

    @Test fun `classifier detects overflow markers`() {
        assertTrue(detectContextOverflow(413, null))
        assertTrue(detectContextOverflow(400, """{"error":{"code":"context_length_exceeded"}}"""))
        assertTrue(detectContextOverflow(400, """{"error":{"message":"This model's maximum context length is 8192 tokens"}}"""))
        assertTrue(detectContextOverflow(422, """{"detail":"input is too long"}"""))
        assertTrue(detectContextOverflow(400, """{"error":"上下文长度超出限制"}"""))
    }

    @Test fun `classifier ignores unrelated failures`() {
        assertFalse(detectContextOverflow(400, """{"error":{"code":"invalid_api_key"}}"""))
        assertFalse(detectContextOverflow(400, null))
        assertFalse(detectContextOverflow(500, """{"error":"context_length_exceeded"}"""))
        assertFalse(detectContextOverflow(503, """{"error":"maximum context length"}"""))
        assertFalse(detectContextOverflow(400, """{"error":{"message":"max_tokens too large"}}"""))
    }

    private fun definition(id: String) =
        ToolDefinition(id = id, title = id, description = id, inputSchema = "{}",
            sideEffect = ToolSideEffect.READ, providerId = "fake")

    private val permissionStore = object : ToolPermissionStore {
        override val accesses = flowOf(emptyMap<String, ToolAccess>())
        override suspend fun access(capabilityId: String) =
            ToolAccess(permission = ToolPermissionMode.FULL_ACCESS)
        override suspend fun setEnabled(capabilityId: String, enabled: Boolean) = Unit
        override suspend fun setPermission(capabilityId: String, mode: ToolPermissionMode) = Unit
    }

    private class LongResultProvider(definitions: List<ToolDefinition>) : ToolProvider {
        override val id = "fake"; override val title = "fake"; override val description = "fake"
        override val definitions = definitions
        override suspend fun execute(call: RequestedToolCall, context: ToolExecutionContext) =
            ToolResult("x".repeat(5000), "done")
    }

    private suspend fun awaitTerminal(memory: MemoryConversationStore) {
        withTimeout(5000) {
            while (memory.runs.isEmpty() || memory.runs.last().status == RunStatus.GENERATING) yield()
        }
    }

    @Test fun `overflow error mid run compacts and retries once`() = runBlocking {
        val provider = LongResultProvider(listOf(definition("fake_read")))
        val memory = MemoryConversationStore()
        val requests = CopyOnWriteArrayList<List<ChatTurn>>()
        var calls = 0
        val gateway = ChatModelGateway { request -> flow {
            requests += request.messages
            when (++calls) {
                1 -> emit(ModelEvent.ToolCall(RequestedToolCall("c1", "fake_read", "{}")))
                2 -> emit(ModelEvent.Error("模型服务拒绝了本次请求 (HTTP 400)", contextOverflow = true))
            }
            emit(ModelEvent.TextDelta("完成")); emit(ModelEvent.Completed("stop"))
        } }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val runtime = ChatRuntime(
            memory,
            { ChatConnection(gateway, ContextPolicy(8192, 1024), "test") },
            scope,
            tools = ToolRegistry(listOf(provider)),
            toolPermissions = permissionStore,
        )
        try {
            runtime.send("c", "读一下", emptyList())
            awaitTerminal(memory)
            assertEquals(RunStatus.SUCCEEDED, memory.runs.last().status)
            assertEquals(3, calls)
            val retried = requests.last()
            val toolTurn = retried.last { it.role == "tool" }
            assertTrue(toolTurn.content.length < 5000)
            assertTrue(toolTurn.content.contains("history_read") || toolTurn.content.contains("截断"))
        } finally { scope.cancel() }
    }

    @Test fun `overflow after content was emitted does not retry`() = runBlocking {
        val provider = LongResultProvider(listOf(definition("fake_read")))
        val memory = MemoryConversationStore()
        var calls = 0
        val gateway = ChatModelGateway { flow {
            if (++calls == 1) {
                emit(ModelEvent.ToolCall(RequestedToolCall("c1", "fake_read", "{}")))
                emit(ModelEvent.Completed("stop"))
            } else {
                emit(ModelEvent.TextDelta("半截"))
                emit(ModelEvent.Error("(HTTP 400)", contextOverflow = true))
            }
        } }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val runtime = ChatRuntime(
            memory,
            { ChatConnection(gateway, ContextPolicy(8192, 1024), "test") },
            scope,
            tools = ToolRegistry(listOf(provider)),
            toolPermissions = permissionStore,
        )
        try {
            runtime.send("c", "读一下", emptyList())
            awaitTerminal(memory)
            assertEquals(RunStatus.FAILED, memory.runs.last().status)
            assertEquals(2, calls)
        } finally { scope.cancel() }
    }

    @Test fun `overflow recovery is consumed once per run`() = runBlocking {
        val provider = LongResultProvider(listOf(definition("fake_read")))
        val memory = MemoryConversationStore()
        var calls = 0
        val gateway = ChatModelGateway { flow {
            if (++calls == 1) {
                emit(ModelEvent.ToolCall(RequestedToolCall("c1", "fake_read", "{}")))
                emit(ModelEvent.Completed("stop"))
            } else {
                emit(ModelEvent.Error("(HTTP 400)", contextOverflow = true))
            }
        } }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val runtime = ChatRuntime(
            memory,
            { ChatConnection(gateway, ContextPolicy(8192, 1024), "test") },
            scope,
            tools = ToolRegistry(listOf(provider)),
            toolPermissions = permissionStore,
        )
        try {
            runtime.send("c", "读一下", emptyList())
            awaitTerminal(memory)
            assertEquals(RunStatus.FAILED, memory.runs.last().status)
            assertEquals(3, calls)
        } finally { scope.cancel() }
    }
}
