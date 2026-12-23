package com.joking.jstudio_app.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class SessionRepository private constructor(private val db: AppDatabase) {

    private val sessionDao = db.sessionDao()
    private val messageDao = db.messageDao()

    val sessions: Flow<List<SessionEntity>> = sessionDao.observeAll()

    suspend fun setPinned(sessionId: String, pinned: Boolean) = sessionDao.setPinned(sessionId, pinned)

    suspend fun createSession(
        id: String = UUID.randomUUID().toString(),
        title: String = NEW_SESSION_TITLE,
        mode: String = SessionEntity.MODE_AGENT,
        pinned: Boolean = false,
    ): String {
        val now = System.currentTimeMillis()
        sessionDao.insert(SessionEntity(id = id, title = title, createdAt = now, updatedAt = now, mode = mode, pinned = pinned))
        return id
    }

    suspend fun sessionIdsWithMessages(): Set<String> = messageDao.sessionIdsWithMessages().toSet()

    suspend fun pruneEmptySessions(): Int = sessionDao.deleteEmptySessions()

    suspend fun deleteSession(sessionId: String) {
        sessionDao.deleteById(sessionId)
    }

    suspend fun renameSession(sessionId: String, title: String) {
        val t = normalizeTitle(title) ?: return
        sessionDao.rename(sessionId, t)
    }

    suspend fun getTitle(sessionId: String): String? = sessionDao.getById(sessionId)?.title

    fun messagesFor(sessionId: String): Flow<List<MessageEntity>> =
        messageDao.observeForSession(sessionId)

    suspend fun loadMessages(sessionId: String): List<MessageEntity> =
        messageDao.getForSession(sessionId)

    suspend fun addMessage(
        sessionId: String,
        role: String,
        content: String,
        thinking: String? = null,
        toolCalls: String? = null,
        attachments: String? = null,
        skills: String? = null,
        usage: String? = null,
    ): Boolean {
        val now = System.currentTimeMillis()
        val isFirstUserMessage = role == "user" && messageDao.countForSession(sessionId) == 0
        messageDao.insert(
            MessageEntity(
                id = UUID.randomUUID().toString(),
                sessionId = sessionId,
                role = role,
                content = content,
                thinking = thinking,
                toolCalls = toolCalls,
                attachments = attachments,
                skills = skills,
                usage = usage,
                createdAt = now,
            ),
        )
        sessionDao.touch(sessionId, now)
        return isFirstUserMessage
    }

    suspend fun addAssistantPlaceholder(sessionId: String, id: String = UUID.randomUUID().toString()): String {
        val now = System.currentTimeMillis()
        messageDao.insert(
            MessageEntity(
                id = id,
                sessionId = sessionId,
                role = "assistant",
                content = "",
                thinking = null,
                toolCalls = null,
                createdAt = now,
            ),
        )
        sessionDao.touch(sessionId, now)
        return id
    }

    suspend fun updateMessage(
        id: String,
        content: String,
        thinking: String?,
        toolCalls: String?,
        timeline: String? = null,
        attachments: String? = null,
        usage: String? = null,
    ) {
        messageDao.update(id, content, thinking, toolCalls, timeline, attachments, usage)
    }

    suspend fun updateMessageMedia(id: String, content: String, attachments: String?) {
        messageDao.updateContentAndAttachments(id, content, attachments)
    }

    suspend fun addSummaryMessage(sessionId: String, content: String, createdAt: Long, meta: String? = null) {
        messageDao.insert(
            MessageEntity(
                id = UUID.randomUUID().toString(),
                sessionId = sessionId,
                role = SUMMARY_ROLE,
                content = content,
                thinking = null,
                toolCalls = null,
                createdAt = createdAt,
                summaryMeta = meta,
            ),
        )
    }

    suspend fun deleteMessage(id: String) {
        messageDao.deleteById(id)
    }

    suspend fun getMessage(id: String): MessageEntity? = messageDao.getById(id)

    suspend fun truncateFrom(sessionId: String, fromCreatedAt: Long): Int =
        messageDao.deleteFrom(sessionId, fromCreatedAt)

    companion object {
        const val SUMMARY_ROLE = "summary"

        const val NEW_SESSION_TITLE = "新会话"

        fun normalizeTitle(title: String): String? =
            title.trim().replace(Regex("\\s+"), " ").take(30).ifEmpty { null }

        fun autoTitle(content: String): String? =
            content.trim().replace(Regex("\\s+"), " ").take(30).ifEmpty { null }

        fun resolveTitle(modelTitle: String?, firstUserMessage: String): String? =
            normalizeTitle(modelTitle.orEmpty()) ?: autoTitle(firstUserMessage)

        @Volatile
        private var INSTANCE: SessionRepository? = null

        fun getInstance(context: Context): SessionRepository =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: SessionRepository(AppDatabase.getInstance(context)).also { INSTANCE = it }
            }
    }
}
