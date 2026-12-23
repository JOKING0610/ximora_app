package com.joking.jstudio_app.data

import android.content.Context
import com.joking.jstudio_app.core.Artifact
import com.joking.jstudio_app.core.ArtifactStatus
import com.joking.jstudio_app.core.ArtifactStore
import com.joking.jstudio_app.core.AttachmentRef
import com.joking.jstudio_app.core.AssistantStep
import com.joking.jstudio_app.core.ContextSnapshot
import com.joking.jstudio_app.core.Conversation
import com.joking.jstudio_app.core.ConversationStore
import com.joking.jstudio_app.core.Message
import com.joking.jstudio_app.core.Run
import com.joking.jstudio_app.core.RunStatus
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class AgentArtifactStore(context: Context) : ArtifactStore {

    private val appContext = context.applicationContext
    private val indexFile = File(appContext.filesDir, "agent-artifacts.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    private val _state = MutableStateFlow(load())
    private val state: StateFlow<List<Artifact>> = _state.asStateFlow()

    override fun observeArtifacts(conversationId: String): Flow<List<Artifact>> =
        state.map { list -> list.filter { it.conversationId == conversationId && it.status == ArtifactStatus.AVAILABLE } }

    override suspend fun artifacts(conversationId: String): List<Artifact> =
        state.value.filter { it.conversationId == conversationId && it.status == ArtifactStatus.AVAILABLE }

    override suspend fun artifact(id: String): Artifact? =
        state.value.firstOrNull { it.id == id && it.status == ArtifactStatus.AVAILABLE }

    override suspend fun saveArtifact(artifact: Artifact) {
        mutex.withLock {
            _state.value = _state.value.filterNot { it.id == artifact.id } + artifact
            persist(_state.value)
        }
    }

    override suspend fun deleteArtifact(id: String): Boolean {
        val removed = mutex.withLock {
            val target = _state.value.firstOrNull { it.id == id } ?: return@withLock null
            _state.value = _state.value.filterNot { it.id == id }
            persist(_state.value)
            target
        } ?: return false
        withContext(Dispatchers.IO) { runCatching { File(removed.storagePath).delete() } }
        return true
    }

    private suspend fun persist(list: List<Artifact>) {
        withContext(Dispatchers.IO) {
            runCatching {
                val records = list.map { ArtifactRecord.from(it) }
                val temporary = File(appContext.filesDir, "${indexFile.name}.tmp")
                temporary.writeText(json.encodeToString(records))
                if (!temporary.renameTo(indexFile)) {
                    indexFile.writeText(temporary.readText())
                    temporary.delete()
                }
            }
        }
    }

    private fun load(): List<Artifact> = runCatching {
        if (!indexFile.isFile) return emptyList()
        json.decodeFromString<List<ArtifactRecord>>(indexFile.readText())
            .map { it.toArtifact() }
            .filter { it.status == ArtifactStatus.AVAILABLE }
    }.getOrDefault(emptyList())

    @Serializable
    private data class ArtifactRecord(
        val id: String,
        val conversationId: String,
        val runId: String,
        val replyMessageId: String,
        val sourceToolCallId: String? = null,
        val name: String,
        val mimeType: String,
        val sizeBytes: Long,
        val contentUri: String,
        val storagePath: String,
        val createdAt: Long,
    ) {
        fun toArtifact() = Artifact(
            id = id,
            conversationId = conversationId,
            runId = runId,
            replyMessageId = replyMessageId,
            sourceToolCallId = sourceToolCallId,
            name = name,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            contentUri = contentUri,
            storagePath = storagePath,
            createdAt = createdAt,
        )

        companion object {
            fun from(artifact: Artifact) = ArtifactRecord(
                id = artifact.id,
                conversationId = artifact.conversationId,
                runId = artifact.runId,
                replyMessageId = artifact.replyMessageId,
                sourceToolCallId = artifact.sourceToolCallId,
                name = artifact.name,
                mimeType = artifact.mimeType,
                sizeBytes = artifact.sizeBytes,
                contentUri = artifact.contentUri,
                storagePath = artifact.storagePath,
                createdAt = artifact.createdAt,
            )
        }
    }
}

class AgentConversationStub : ConversationStore {
    override fun observeConversations(): Flow<List<Conversation>> = flowOf(emptyList())
    override fun observeMessages(conversationId: String): Flow<List<Message>> = flowOf(emptyList())
    override suspend fun createConversation(): Conversation =
        error("Agent 工具不支持创建会话")
    override suspend fun conversation(id: String): Conversation? = null
    override suspend fun rename(id: String, title: String) = Unit
    override suspend fun setPinned(id: String, pinned: Boolean) = Unit
    override suspend fun deleteConversation(id: String) = Unit
    override suspend fun saveDraft(
        id: String,
        text: String,
        attachments: List<AttachmentRef>,
        reasoningEffort: String?,
    ) = Unit
    override suspend fun messages(id: String): List<Message> = emptyList()
    override suspend fun enqueue(id: String, text: String, attachments: List<AttachmentRef>): Message =
        error("Agent 工具不支持发送消息")
    override suspend fun beginRun(id: String, triggerId: String, model: String): Run =
        error("Agent 工具不支持发起运行")
    override suspend fun setRunModel(run: Run, model: String) = Unit
    override suspend fun updateReply(run: Run, text: String, assistantSteps: List<AssistantStep>) = Unit
    override suspend fun finishRun(
        run: Run,
        text: String,
        assistantSteps: List<AssistantStep>,
        reasoningDurationMillis: Long?,
        status: RunStatus,
        error: String?,
    ) = Unit
    override suspend fun recoverInterrupted() = Unit
    override suspend fun snapshot(id: String): ContextSnapshot? = null
    override suspend fun publishSnapshot(snapshot: ContextSnapshot): Boolean = false
}
