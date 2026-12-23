package com.joking.jstudio_app.ui

import android.app.Application
import com.joking.jstudio_app.data.SessionEntity
import com.joking.jstudio_app.data.SessionRepository
import com.joking.jstudio_app.util.FileLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

class SessionManager(
    private val app: Application,
    private val scope: CoroutineScope,
) {
    private val repo = SessionRepository.getInstance(app.applicationContext)

    private val _currentSessionId = MutableStateFlow<String?>(null)
    val currentSessionId: StateFlow<String?> = _currentSessionId.asStateFlow()

    private val _mode = MutableStateFlow(SessionEntity.MODE_AGENT)
    val mode: StateFlow<String> = _mode.asStateFlow()

    private val _draft = MutableStateFlow<SessionEntity?>(null)

    val sessions: StateFlow<List<SessionEntity>> = combine(
        repo.sessions,
        _draft,
    ) { persisted, draft ->
        if (draft != null) listOf(draft) + persisted else persisted
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val _unreadSessions = MutableStateFlow<Set<String>>(emptySet())
    val unreadSessions: StateFlow<Set<String>> = _unreadSessions.asStateFlow()

    val emptySessionIds: StateFlow<Set<String>> = _draft
        .map { d -> d?.id?.let { setOf(it) } ?: emptySet() }
        .stateIn(scope, SharingStarted.Eagerly, emptySet())

    private val _sessionInitDone = MutableStateFlow(false)
    val sessionInitDone: StateFlow<Boolean> = _sessionInitDone.asStateFlow()

    fun initialize(openLastSession: Boolean, initialMode: String) {
        _mode.value = if (initialMode == SessionEntity.MODE_CHAT) SessionEntity.MODE_CHAT else SessionEntity.MODE_AGENT
        scope.launch {
            try {
                val pruned = repo.pruneEmptySessions()
                if (pruned > 0) FileLogger.log("init", "已清理 $pruned 个空白会话")
            } catch (e: Exception) {
                FileLogger.logError("init", "清理空白会话失败：${e.message}", e)
            }
            if (openLastSession) {
                repo.sessions.first().firstOrNull()?.let {
                    _currentSessionId.value = it.id
                } ?: ensureEmptySession()
            } else {
                ensureEmptySession()
            }
            _sessionInitDone.value = true
        }
    }

    fun setMode(mode: String) {
        _mode.value = if (mode == SessionEntity.MODE_CHAT) SessionEntity.MODE_CHAT else SessionEntity.MODE_AGENT
    }

    fun openOrCreateEmptySession() {
        scope.launch { ensureEmptySession() }
    }

    private suspend fun ensureEmptySession() {
        _draft.value?.let { draft ->
            _currentSessionId.value = draft.id
            _unreadSessions.update { it - draft.id }
            return
        }
        val nonEmpty = repo.sessionIdsWithMessages()
        val empty = repo.sessions.first().firstOrNull { it.id !in nonEmpty }
        if (empty != null) {
            _currentSessionId.value = empty.id
            _unreadSessions.update { it - empty.id }
        } else {
            val now = System.currentTimeMillis()
            val draft = SessionEntity(
                id = UUID.randomUUID().toString(),
                title = SessionRepository.NEW_SESSION_TITLE,
                createdAt = now,
                updatedAt = now,
                mode = _mode.value,
            )
            _draft.value = draft
            _currentSessionId.value = draft.id
        }
    }

    fun selectSession(id: String) {
        _currentSessionId.value = id
        _unreadSessions.update { it - id }
    }

    fun renameSession(id: String, title: String) {
        val t = SessionRepository.normalizeTitle(title) ?: return
        val draft = _draft.value
        if (draft != null && draft.id == id) {
            _draft.value = draft.copy(title = t)
            return
        }
        scope.launch { repo.renameSession(id, t) }
    }

    fun deleteSessions(ids: List<String>, onComplete: () -> Unit) {
        if (ids.isEmpty()) return
        val deletedDraft = _draft.value?.takeIf { it.id in ids }
        if (deletedDraft != null) _draft.value = null
        _unreadSessions.update { it - ids.toSet() }
        scope.launch {
            ids.filter { it != deletedDraft?.id }.forEach { id ->
                repo.deleteSession(id)
            }
            if (_currentSessionId.value in ids) {
                _currentSessionId.value = _draft.value?.id ?: repo.sessions.first().firstOrNull()?.id
            }
            onComplete()
        }
    }

    fun togglePin(id: String, pinned: Boolean) {
        val draft = _draft.value
        if (draft != null && draft.id == id) {
            _draft.value = draft.copy(pinned = pinned)
            return
        }
        scope.launch {
            try {
                repo.setPinned(id, pinned)
            } catch (e: Exception) {
                FileLogger.logError("pin", "置顶会话失败：${e.message}", e)
            }
        }
    }

    suspend fun ensurePersisted(): String {
        _currentSessionId.value?.let { current ->
            val draft = _draft.value?.takeIf { it.id == current }
            if (draft != null) {
                repo.createSession(id = draft.id, title = draft.title, mode = draft.mode, pinned = draft.pinned)
                _draft.value = null
            }
            return current
        }
        val id = repo.createSession(mode = _mode.value)
        _currentSessionId.value = id
        return id
    }

    fun markUnread(sessionId: String) {
        _unreadSessions.update { it + sessionId }
    }

    fun clearUnread(sessionId: String) {
        _unreadSessions.update { it - sessionId }
    }
}
