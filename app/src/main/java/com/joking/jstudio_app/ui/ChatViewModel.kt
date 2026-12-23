package com.joking.jstudio_app.ui

import android.app.Application
import android.os.Build
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.joking.jstudio_app.R
import com.joking.jstudio_app.agent.AgentEngine
import com.joking.jstudio_app.agent.AgentEvent
import com.joking.jstudio_app.agent.AgentTokenUsage
import com.joking.jstudio_app.agent.AskQuestion
import com.joking.jstudio_app.agent.MemoryExtractor
import com.joking.jstudio_app.agent.SubAgentEvent
import com.joking.jstudio_app.agent.ToolResultInfo
import com.joking.jstudio_app.agent.tools.AgentWorkspace
import com.joking.jstudio_app.builder.toolchain.ToolchainManager
import com.joking.jstudio_app.builder.toolchain.ToolchainState
import com.joking.jstudio_app.data.AppSettings
import com.joking.jstudio_app.data.CustomModels
import com.joking.jstudio_app.data.CustomProviders
import com.joking.jstudio_app.data.DEFAULT_CONTEXT_LENGTH
import com.joking.jstudio_app.data.MediaOptions
import com.joking.jstudio_app.data.MemoryRepository
import com.joking.jstudio_app.data.MessageEntity
import com.joking.jstudio_app.data.ModelCategory
import com.joking.jstudio_app.data.ModelConfig
import com.joking.jstudio_app.data.RemoteModelEntry
import com.joking.jstudio_app.data.SessionEntity
import com.joking.jstudio_app.data.SessionRepository
import com.joking.jstudio_app.data.ScreenSkillRepository
import com.joking.jstudio_app.data.emptyModelConfig
import com.joking.jstudio_app.data.skill.SkillRepository
import com.joking.jstudio_app.data.SettingsStore
import com.joking.jstudio_app.data.TaskRepository
import com.joking.jstudio_app.data.buildSmartComposePrompt
import com.joking.jstudio_app.data.effectiveReasoningMode
import com.joking.jstudio_app.data.findByModelKey
import com.joking.jstudio_app.data.modelKey
import com.joking.jstudio_app.data.toModelConfig
import com.joking.jstudio_app.network.ChatMessage
import com.joking.jstudio_app.network.MediaClient
import com.joking.jstudio_app.network.MultimodalAttachment
import com.joking.jstudio_app.network.SensitivityRedactor
import com.joking.jstudio_app.network.buildMultimodalContent
import com.joking.jstudio_app.network.textContent
import com.joking.jstudio_app.service.NotifyHelper
import com.joking.jstudio_app.service.StatusService
import com.joking.jstudio_app.service.TaskRunDispatcher
import com.joking.jstudio_app.util.FileLogger
import com.joking.jstudio_app.util.MediaFiles
import com.joking.jstudio_app.util.TraceRecorder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.util.UUID

sealed interface TaskDelivery {
    data class Delivered(val sessionId: String) : TaskDelivery
    data object Busy : TaskDelivery
    data class Failed(val reason: String) : TaskDelivery
}

internal fun mergeChatMessageItems(
    persisted: List<ChatItem>,
    streaming: ChatItem?,
    persistingId: String?,
): List<ChatItem> {
    val live = streaming?.takeIf { it.isStreaming || !it.isBlankAssistantMessage() }
    if (persisted.isEmpty()) return if (live != null) listOf(live) else emptyList()
    val out = ArrayList<ChatItem>(persisted.size + if (live != null) 1 else 0)
    val seen = HashSet<String>(persisted.size * 2)
    for (item in persisted) {
        if (!seen.add(item.id)) continue
        if (item.id == persistingId) continue
        if (live != null && item.id == live.id) continue
        if (item.isBlankAssistantMessage()) continue
        out.add(item)
    }
    if (live != null) out.add(live)
    return out
}

internal fun streamFlushDelayMs(pendingChars: Int): Long = when {
    pendingChars >= ChatViewModel.STREAM_FLUSH_BULK_CHARS -> ChatViewModel.STREAM_FLUSH_FAST_MS
    pendingChars >= ChatViewModel.STREAM_FLUSH_BUSY_CHARS -> ChatViewModel.STREAM_FLUSH_MS
    else -> ChatViewModel.STREAM_FLUSH_SLOW_MS
}

internal fun ChatItem.isBlankAssistantMessage(): Boolean = role == "assistant" &&
    content.isBlank() && thinking.isNullOrBlank() && toolCalls.isEmpty() &&
    toolResults.isEmpty() && attachments.isEmpty() && segments.isEmpty() &&
    openDownload == null

data class QueuedChatMessage(
    val id: String,
    val text: String,
    val attachments: List<Attachment> = emptyList(),
    val skillIds: List<String> = emptyList(),
)

class ChatViewModel(app: Application) : AndroidViewModel(app) {

    private val appContext = app.applicationContext
    private val repo = SessionRepository.getInstance(appContext)
    private val memoryRepo = MemoryRepository.getInstance(appContext)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }


    private val sessionManager = SessionManager(app, viewModelScope)
    private val memoryCoordinator = MemoryCoordinator(app, viewModelScope)
    private val askUserController = AskUserController(appContext) { sessionId ->
        shouldSendReplyNotify(sessionId)
    }
    private val compressionCoordinator = CompressionCoordinator(app, viewModelScope)


    val currentSessionId: StateFlow<String?> = sessionManager.currentSessionId

    private val _streamingBySession = MutableStateFlow<Map<String, ChatItem>>(emptyMap())

    val isStreamingCurrent: StateFlow<Boolean> = combine(
        currentSessionId,
        _streamingBySession,
    ) { id, map -> id != null && map.containsKey(id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    val settings: StateFlow<AppSettings> = SettingsStore.settingsFlow(appContext)
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val customModels: StateFlow<List<RemoteModelEntry>> = CustomModels.models

    private val _queuedMessages = MutableStateFlow<Map<String, List<QueuedChatMessage>>>(emptyMap())
    val queuedMessages: StateFlow<Map<String, List<QueuedChatMessage>>> = _queuedMessages.asStateFlow()

    private val queueLock = Any()

    private val queueDraining = mutableSetOf<String>()

    private val _modelNotice = MutableStateFlow<String?>(null)
    val modelNotice: StateFlow<String?> = _modelNotice.asStateFlow()

    private val _modelNoticeTick = MutableStateFlow(0)
    val modelNoticeTick: StateFlow<Int> = _modelNoticeTick.asStateFlow()

    private fun notifyModelNotConfigured() {
        _modelNotice.value = appContext.getString(R.string.chat_no_model_configured)
        _modelNoticeTick.update { it + 1 }
    }

    val sessions: StateFlow<List<SessionEntity>> = sessionManager.sessions

    val streamingSessions: StateFlow<Set<String>> = _streamingBySession
        .map { it.keys.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val emptySessionIds: StateFlow<Set<String>> = sessionManager.emptySessionIds

    val sessionInitDone: StateFlow<Boolean> = sessionManager.sessionInitDone

    val unreadSessions: StateFlow<Set<String>> = sessionManager.unreadSessions

    private data class ChatBatchPage(val sessionId: String?, val items: List<ChatItem>, val total: Int)

    private val persistedPages: SharedFlow<ChatBatchPage> =
        currentSessionId
            .flatMapLatest { id ->
                if (id != null && id !in sessionManager.emptySessionIds.value) {
                    _currentSessionLoaded.value = false
                }
                (if (id == null) flowOf(emptyList<MessageEntity>()) else repo.messagesFor(id))
                    .map { entities -> id to entities }
            }
            .flatMapLatest { (id, entities) ->
                batchedChatItems(entities).map { ChatBatchPage(id, it, entities.size) }
            }
            .flowOn(Dispatchers.Default)
            .shareIn(viewModelScope, SharingStarted.Eagerly, replay = 1)

    private val persistedItems: Flow<List<ChatItem>> = persistedPages.map { it.items }

    val messages: StateFlow<List<ChatItem>> =
        combine(persistedItems, _streamingBySession) { persisted, streamingMap ->
            val current = currentSessionId.value
            val streaming = current?.let { streamingMap[it] }
            val persisting = current?.let { persistingIds[it] }
            mergeChatMessageItems(persisted, streaming, persisting)
        }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _currentSessionLoaded = MutableStateFlow(true)
    val currentSessionLoaded: StateFlow<Boolean> = _currentSessionLoaded.asStateFlow()

    private val roundContextTotals = MutableStateFlow<Map<String, Int>>(emptyMap())

    val contextUsage: StateFlow<ContextUsage> = combine(
        currentSessionId,
        settings.map { it.selectedModelId }.distinctUntilChanged(),
        CustomModels.models,
        roundContextTotals,
        _streamingBySession,
    ) { id, selectedId, customModels, rounds, streaming ->
        val live = streaming[id]?.usage?.contextTokens?.takeIf { it > 0 } ?: 0
        ModelSelection(id, selectedId, customModels, rounds, live)
    }
        .flatMapLatest { sel ->
            val total = sel.roundTotals[sel.sessionId]
                ?: resolveModelConfigFor(sel.selectedId, sel.custom).effectiveContextLength
            val id = sel.sessionId
            (if (id == null) flowOf(emptyList<MessageEntity>()) else repo.messagesFor(id))
                .map { entities ->
                    val (used, estimated) = if (sel.liveContextTokens > 0) {
                        sel.liveContextTokens to false
                    } else {
                        ContextTokens.realUsedTokens(entities)
                    }
                    ContextUsage(used, total, estimated)
                }
        }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, ContextUsage(0, DEFAULT_CONTEXT_LENGTH, estimated = false))

    private val runningJobs = mutableMapOf<String, Job>()

    private val traceRecorders = mutableMapOf<String, TraceRecorder>()

    private val _inputDrafts = MutableStateFlow<Map<String, String>>(emptyMap())
    val inputDrafts: StateFlow<Map<String, String>> = _inputDrafts.asStateFlow()

    val askRequests: StateFlow<Map<String, AskRequest>> = askUserController.askRequests

    fun answerAsk(sessionId: String, answer: String) {
        _streamingBySession.update { map ->
            val cur = map[sessionId] ?: return@update map
            map + (sessionId to answerLastAsk(cur, answer))
        }
        persistPartial(sessionId)
        askUserController.answerAsk(sessionId, answer) { ans ->
        }
    }

    fun setInputDraft(sessionId: String, text: String) {
        _inputDrafts.update { if (text.isBlank()) it - sessionId else it + (sessionId to text) }
    }

    val chatMode: StateFlow<String> = sessionManager.mode

    fun setChatMode(mode: String) {
        viewModelScope.launch {
            try {
                SettingsStore.setChatMode(appContext, mode)
            } catch (e: Exception) {
                FileLogger.logError("mode", "持久化模式失败：${e.message}", e)
            }
            sessionManager.setMode(mode)
        }
    }

    fun selectModel(modelKey: String) {
        viewModelScope.launch {
            try {
                SettingsStore.setSelectedModelId(appContext, modelKey)
            } catch (e: Exception) {
                FileLogger.logError("model", "持久化所选模型失败：${e.message}", e)
            }
        }
    }

    init {
        viewModelScope.launch {
            combine(
                settings.map { it.selectedModelId }.distinctUntilChanged(),
                CustomModels.models,
                CustomModels.ready,
            ) { selectedId, custom, customReady ->
                if (customReady) selectedId to custom else null
            }
                .collect { watch ->
                    if (watch == null) return@collect
                    val (selectedId, custom) = watch
                    if (selectedId.isEmpty()) return@collect
                    val entry = CustomModels.find(selectedId)
                    if (entry != null && ModelCategory.supportsChat(entry.category)) return@collect
                    val fallback = custom.firstOrNull { ModelCategory.supportsChat(it.category) }
                    val nextKey = fallback?.modelKey ?: ""
                    if (nextKey != selectedId) {
                        FileLogger.log(
                            "model",
                            "所选模型已不可用（$selectedId），自动切换到 " +
                                if (nextKey.isEmpty()) "未选择" else nextKey,
                        )
                        try {
                            SettingsStore.setSelectedModelId(appContext, nextKey)
                        } catch (e: Exception) {
                            FileLogger.logError("model", "自动切换模型失败：${e.message}", e)
                        }
                    }
                }
        }
        viewModelScope.launch {
            try {
                val pruned = repo.pruneEmptySessions()
                if (pruned > 0) FileLogger.log("init", "已清理 $pruned 个空白会话")
            } catch (e: Exception) {
                FileLogger.logError("init", "清理空白会话失败：${e.message}", e)
            }
            val openLast = try {
                SettingsStore.getSettings(appContext).openLastSession
            } catch (e: Exception) {
                true
            }
            val initialMode = try {
                SettingsStore.chatModeFlow(appContext).first()
            } catch (e: Exception) {
                SessionEntity.MODE_AGENT
            }
            sessionManager.initialize(openLast, initialMode)
        }
        viewModelScope.launch {
            currentSessionId.flatMapLatest { id ->
                when {
                    id == null || id in sessionManager.emptySessionIds.value -> {
                        _currentSessionLoaded.value = true
                        flowOf(Unit)
                    }
                    else -> {
                        _currentSessionLoaded.value = false
                        persistedPages
                            .filter { it.sessionId == id && (it.total == 0 || it.items.size >= it.total) }
                            .take(1)
                    }
                }
            }.collect {
                _currentSessionLoaded.value = true
            }
        }
        viewModelScope.launch {
            errorMessage.collect { msg ->
                if (msg != null) {
                    delay(5000)
                    _errorMessage.value = null
                }
            }
        }
        viewModelScope.launch {
            modelNotice.collect { msg ->
                if (msg != null) {
                    delay(3000)
                    _modelNotice.value = null
                }
            }
        }
        viewModelScope.launch {
            settings.collect { SensitivityRedactor.enabled = it.redactEnabled }
        }
        viewModelScope.launch(Dispatchers.IO) {
            CustomProviders.init(appContext)
            CustomModels.init(appContext)
        }
        viewModelScope.launch {
            combine(
                settings.map { it.selectedModelId }.distinctUntilChanged(),
                CustomModels.models,
                CustomModels.ready,
            ) { id, models, ready -> Triple(id, models, ready) }
                .collect { (id, models, ready) ->
                    if (ready && id.isEmpty() && models.isNotEmpty()) selectModel(models.first().modelKey)
                }
        }
    }


    fun openOrCreateEmptySession() = sessionManager.openOrCreateEmptySession()

    fun selectSession(id: String) = sessionManager.selectSession(id)

    fun renameSession(id: String, title: String) = sessionManager.renameSession(id, title)

    fun applyWorkspace(dirName: String?, createNew: Boolean, onDone: (Boolean, String?) -> Unit) {
        if (sessionManager.currentSessionId.value == null) {
            sessionManager.openOrCreateEmptySession()
        }
        val name = dirName?.trim().orEmpty()
        viewModelScope.launch {
            val failure: String? = withContext(Dispatchers.IO) {
                val sessionId = sessionManager.ensurePersisted()
                if (createNew) {
                    when (val result = AgentWorkspace.create(appContext, sessionId, name)) {
                        is AgentWorkspace.CreateResult.Created -> null
                        is AgentWorkspace.CreateResult.Failed -> result.reason
                    }
                } else {
                    val dir = AgentWorkspace.resolveIn(AgentWorkspace.root(), name)
                    if (dir != null && dir.isDirectory && AgentWorkspace.bind(appContext, sessionId, dir)) {
                        null
                    } else {
                        appContext.getString(R.string.chat_workspace_failed, appContext.getString(R.string.chat_workspace_invalid))
                    }
                }
            }
            onDone(failure == null, failure)
        }
    }

    fun toggleSessionPin(id: String) {
        val current = sessionManager.sessions.value.firstOrNull { it.id == id } ?: return
        sessionManager.togglePin(id, !current.pinned)
    }

    fun deleteSession(id: String) = deleteSessions(listOf(id))

    fun deleteSessions(ids: List<String>) {
        if (ids.isEmpty()) return
        val draftId = sessionManager.emptySessionIds.value.firstOrNull()
        ids.forEach { id ->
            runningJobs.remove(id)?.cancel()
            askUserController.cancelAsk(id)
            _streamingBySession.update { it - id }
            persistingIds.remove(id)
            lastPersistAt.remove(id)
            persistQueuedSeq.remove(id)
            persistWrittenSeq.remove(id)
            _inputDrafts.update { it - id }
            _queuedMessages.update { it - id }
            synchronized(queueLock) { queueDraining.remove(id) }
            compressionCoordinator.clearCompressionState(id)
            traceRecorders.remove(id)
        }
        if (draftId != null && draftId in ids) {
            sessionManager.openOrCreateEmptySession()
        }
        viewModelScope.launch {
            ids.filter { it != draftId }.forEach { id ->
                deleteAttachmentFiles(id)
                repo.deleteSession(id)
            }
            if (currentSessionId.value in ids) {
                sessionManager.selectSession(
                    sessionManager.sessions.value.firstOrNull()?.id ?: return@launch
                )
            }
        }
    }

    private suspend fun deleteAttachmentFiles(sessionId: String) {
        try {
            val paths = repo.loadMessages(sessionId)
                .filter { it.role == "user" }
                .flatMap { decodeAttachments(it.attachments) }
                .mapNotNull { it.localPath?.takeIf { p -> p.isNotBlank() } }
            withContext(Dispatchers.IO) {
                paths.forEach { path ->
                    val file = File(path)
                    if (file.exists() && file.parentFile == attachmentFileDir(appContext)) file.delete()
                }
            }
        } catch (e: Exception) {
            FileLogger.logError("attachments", "清理会话附件副本失败：${e.message}", e)
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun saveMessageAsTask(content: String) {
        val prompt = content.trim()
        if (prompt.isEmpty()) return
        viewModelScope.launch {
            val id = TaskRepository.getInstance(appContext).create(
                prompt = prompt,
                sessionId = currentSessionId.value,
            )
            FileLogger.log("task", "对话内容存为任务：id=$id 提示词=${prompt.take(40)}")
            _errorMessage.value = appContext.getString(R.string.chat_saved_as_task)
        }
    }


    private data class ModelSelection(
        val sessionId: String?,
        val selectedId: String,
        val custom: List<RemoteModelEntry>,
        val roundTotals: Map<String, Int> = emptyMap(),
        val liveContextTokens: Int = 0,
    )

    private fun resolveModelConfigFor(
        selectedKey: String,
        custom: List<RemoteModelEntry>,
    ): ModelConfig {
        val entry = custom.findByModelKey(selectedKey)
        if (entry == null || !ModelCategory.supportsChat(entry.category)) return emptyModelConfig()
        return entry.toModelConfig()
    }

    private fun findEntryByKey(key: String): RemoteModelEntry? {
        if (key.isEmpty()) return null
        return CustomModels.find(key)
    }

    private fun resolveModelConfig(): ModelConfig =
        resolveModelConfigFor(settings.value.selectedModelId, CustomModels.models.value)

    fun currentModelConfig(): ModelConfig = resolveModelConfig()

    fun modelConfigFor(modelKey: String): ModelConfig {
        return CustomModels.find(modelKey)?.toModelConfig() ?: emptyModelConfig()
    }

    fun send(
        text: String,
        attachments: List<Attachment>? = null,
        skillIds: List<String> = emptyList(),
    ) {
        val content = text.trim()
        val current = currentSessionId.value
        val hasAttachments = !attachments.isNullOrEmpty()
        if (content.isEmpty() && !hasAttachments) return
        if (resolveModelConfig().baseUrl.isBlank()) {
            notifyModelNotConfigured()
            return
        }
        val alreadyQueued = current?.let { _queuedMessages.value[it] }.orEmpty()
        val draining = current != null && synchronized(queueLock) { current in queueDraining }
        if (current != null && (_streamingBySession.value.containsKey(current) || alreadyQueued.isNotEmpty() || draining)) {
            enqueueQueuedMessage(current, content, attachments.orEmpty(), skillIds)
            if (!_streamingBySession.value.containsKey(current)) drainQueuedMessage(current)
            return
        }
        val job = viewModelScope.launch {
            val sessionId = sessionManager.ensurePersisted()
            runRound(sessionId, content, attachments.orEmpty(), persistUser = true, skillIds = skillIds)
        }
        if (current != null) runningJobs[current] = job
    }

    fun interject(
        text: String,
        attachments: List<Attachment>? = null,
        skillIds: List<String> = emptyList(),
    ) {
        val content = text.trim()
        val hasAttachments = !attachments.isNullOrEmpty()
        if (content.isEmpty() && !hasAttachments) return
        val session = currentSessionId.value ?: return
        if (!_streamingBySession.value.containsKey(session)) {
            send(text, attachments, skillIds)
            return
        }
        val oldJob = runningJobs[session]
        val job = viewModelScope.launch {
            runningJobs[session] = coroutineContext[Job] ?: return@launch
            oldJob?.cancel()
            oldJob?.join()
            failUnfinishedToolCalls(session, appContext.getString(R.string.chat_tool_terminated))
            flushPending(session)
            persistStreamingNow(session)
            endSessionStreaming(session)
            runningJobs[session] = coroutineContext[Job] ?: return@launch
            synchronized(queueLock) { queueDraining.remove(session) }
            if (sessionManager.sessions.value.none { it.id == session }) return@launch
            runRound(session, content, attachments.orEmpty(), persistUser = true, skillIds = skillIds)
        }
        runningJobs[session] = job
    }

    fun removeQueuedMessage(sessionId: String, messageId: String) {
        _queuedMessages.update { map ->
            val rest = map[sessionId].orEmpty().filterNot { it.id == messageId }
            if (rest.isEmpty()) map - sessionId else map + (sessionId to rest)
        }
    }

    fun pullQueuedMessage(sessionId: String, messageId: String): QueuedChatMessage? {
        val item = _queuedMessages.value[sessionId].orEmpty().firstOrNull { it.id == messageId } ?: return null
        removeQueuedMessage(sessionId, messageId)
        return item
    }

    fun interjectQueued(sessionId: String, messageId: String) {
        val item = _queuedMessages.value[sessionId].orEmpty().firstOrNull { it.id == messageId } ?: return
        removeQueuedMessage(sessionId, messageId)
        if (_streamingBySession.value.containsKey(sessionId)) {
            interject(item.text, item.attachments, item.skillIds)
        } else {
            enqueueQueuedMessage(sessionId, item.text, item.attachments, item.skillIds, atHead = true)
            drainQueuedMessage(sessionId)
        }
    }

    fun sendQueuedNow() {
        val session = currentSessionId.value ?: return
        drainQueuedMessage(session)
    }

    private fun enqueueQueuedMessage(
        sessionId: String,
        text: String,
        attachments: List<Attachment>,
        skillIds: List<String> = emptyList(),
        atHead: Boolean = false,
    ) {
        _queuedMessages.update { map ->
            val current = map[sessionId].orEmpty()
            val message = QueuedChatMessage(
                id = UUID.randomUUID().toString(),
                text = text,
                attachments = attachments,
                skillIds = skillIds,
            )
            map + (sessionId to if (atHead) listOf(message) + current else current + message)
        }
    }

    private fun drainQueuedMessage(sessionId: String) {
        var next: QueuedChatMessage? = null
        synchronized(queueLock) {
            if (sessionId in queueDraining) return
            if (_streamingBySession.value.containsKey(sessionId)) return
            val list = _queuedMessages.value[sessionId].orEmpty()
            next = list.firstOrNull() ?: return
            queueDraining.add(sessionId)
            val rest = list.drop(1)
            _queuedMessages.value = if (rest.isEmpty()) {
                _queuedMessages.value - sessionId
            } else {
                _queuedMessages.value + (sessionId to rest)
            }
        }
        val item = next ?: return
        val job = viewModelScope.launch {
            try {
                runRound(
                    sessionId, item.text, item.attachments, persistUser = true,
                    skillIds = item.skillIds,
                )
            } catch (e: CancellationException) {
                synchronized(queueLock) { queueDraining.remove(sessionId) }
                throw e
            }
        }
        runningJobs[sessionId] = job
    }

    private fun finishQueueDrain(sessionId: String) {
        synchronized(queueLock) { queueDraining.remove(sessionId) }
        drainQueuedMessage(sessionId)
    }


    fun generateMedia(
        prompt: String,
        attachments: List<Attachment>,
        mediaSize: String,
        mediaCount: Int,
        videoSeconds: String,
        videoAspect: String,
        videoResolution: String = "",
        imageQuality: String = "",
        imageBackground: String = "",
        imageOutputFormat: String = "",
        imageStyle: String = "",
        imageModeration: String = "",
        imageResolution: String = "",
        imageAspect: String = "",
        imageFrameCount: String = "",
        imageFrameDurationMs: String = "",
        ttsVoice: String = "",
        ttsFormat: String = "",
        ttsSpeed: String = "",
    ) {
        val text = prompt.trim()
        val referenceAttachment = attachments.firstOrNull { it.kind == "image" }
        val entry = findEntryByKey(settings.value.selectedModelId)
            ?: return
        val category = ModelCategory.normalize(entry.category)
        if (category != ModelCategory.IMAGE && category != ModelCategory.VIDEO &&
            category != ModelCategory.TTS
        ) return
        if (category == ModelCategory.TTS && text.isEmpty()) return
        if (text.isEmpty() && referenceAttachment == null) return
        val current = currentSessionId.value
        if (current != null && _streamingBySession.value.containsKey(current)) return
        val config = entry.toModelConfig()
        val userContent = text.ifBlank {
            if (category == ModelCategory.IMAGE) "请基于这张参考图生成图片" else "请以这张图作为首帧生成视频"
        }
        viewModelScope.launch {
            val sessionId = sessionManager.ensurePersisted()
            if (_streamingBySession.value.containsKey(sessionId)) return@launch
            val isFirst = repo.addMessage(
                sessionId,
                "user",
                userContent,
                attachments = withContext(Dispatchers.Default) { encodeAttachments(attachments) },
            )
            if (isFirst) repo.renameSession(sessionId, userContent)
            val placeholderId = UUID.randomUUID().toString()
            repo.addAssistantPlaceholder(sessionId, placeholderId)
            coroutineContext[Job]?.let { runningJobs[sessionId] = it }

            val initialStatus = when (category) {
                ModelCategory.IMAGE -> "正在生成图片…"
                ModelCategory.TTS -> "正在生成音频…"
                else -> "正在生成视频…"
            }
            val initialAspect = when (category) {
                ModelCategory.IMAGE -> imageAspect.takeUnless { it.isBlank() || it.equals("auto", true) }
                    ?.let { normalizeAspect(it) } ?: ratioFromSize(mediaSize)
                ModelCategory.VIDEO -> normalizeAspect(videoAspect)
                else -> null
            }
            fun setLive(status: String, atts: List<Attachment> = emptyList()) {
                _streamingBySession.update { map ->
                    val item = map[sessionId] ?: return@update map
                    map + (sessionId to item.copy(mediaStatus = status, attachments = atts, isStreaming = true))
                }
            }
            suspend fun finish(content: String, atts: List<Attachment>) {
                runCatching {
                    repo.updateMessageMedia(placeholderId, content, encodeAttachments(atts))
                }
                _streamingBySession.update { map ->
                    val item = map[sessionId] ?: return@update map
                    map + (sessionId to item.copy(
                        content = content,
                        attachments = atts,
                        isStreaming = false,
                        mediaStatus = null,
                        mediaAspect = null,
                    ))
                }
                persistingIds.remove(sessionId)
                _streamingBySession.update { it - sessionId }
                runningJobs.remove(sessionId)
                if (currentSessionId.value != sessionId) sessionManager.markUnread(sessionId)
            }

            _streamingBySession.update {
                it + (sessionId to ChatItem(
                    id = placeholderId,
                    role = "assistant",
                    content = "",
                    isStreaming = true,
                    mediaStatus = initialStatus,
                    mediaAspect = initialAspect,
                    createdAt = System.currentTimeMillis(),
                ))
            }

            try {
                val reference = referenceAttachment?.let { readAttachmentBytes(it) }
                if (referenceAttachment != null && reference == null) {
                    finish("生成失败：参考图读取失败，请重新选择图片", emptyList())
                    return@launch
                }
                val client = MediaClient(config.baseUrl, config.apiKey, config.requestModel)
                val frameCount = imageFrameCount.toIntOrNull()?.coerceIn(2, 16) ?: 0
                val frameDuration = imageFrameDurationMs.toIntOrNull()?.coerceAtLeast(20) ?: 0
                if (category == ModelCategory.IMAGE) {
                    val batch = if (reference != null) {
                        client.editImage(
                            userContent,
                            listOf(reference),
                            size = mediaSize,
                            n = mediaCount,
                            quality = imageQuality,
                            background = imageBackground,
                            outputFormat = imageOutputFormat,
                            aspectRatio = imageAspect,
                            resolution = imageResolution,
                            frameCount = frameCount,
                            frameDurationMs = frameDuration,
                        )
                    } else {
                        client.generateImage(
                            userContent,
                            mediaSize,
                            mediaCount,
                            quality = imageQuality,
                            background = imageBackground,
                            outputFormat = imageOutputFormat,
                            style = imageStyle,
                            moderation = imageModeration,
                            aspectRatio = imageAspect,
                            resolution = imageResolution,
                            frameCount = frameCount,
                            frameDurationMs = frameDuration,
                        )
                    }
                    setLive("正在保存图片…")
                    val files = withContext(Dispatchers.IO) {
                        batch.images.map { MediaFiles.saveImage(appContext, it.bytes) }
                    }
                    val mediaAtts = files.map { file ->
                        Attachment(
                            id = UUID.randomUUID().toString(),
                            kind = "image",
                            name = file.name,
                            mime = MediaFiles.mimeOf(file.name),
                            dataUrl = "",
                            size = file.length(),
                            localPath = file.absolutePath,
                        )
                    }
                    finish("", mediaAtts)
                } else if (category == ModelCategory.TTS) {
                    val options = entry.mediaOptions ?: MediaOptions.forCategory(ModelCategory.TTS)
                    val voice = ttsVoice.ifBlank { options.voice }
                    val format = ttsFormat.ifBlank { options.audioFormat }.ifBlank { "mp3" }
                    val speed = ttsSpeed.ifBlank { options.speed }
                    setLive("正在合成音频…")
                    val result = client.generateSpeech(
                        text = userContent,
                        voice = voice,
                        format = format,
                        speed = speed,
                        style = options.instructions,
                    )
                    setLive("正在保存音频…")
                    val file = withContext(Dispatchers.IO) {
                        MediaFiles.saveAudio(appContext, result.bytes, result.format)
                    }
                    val mediaAtt = Attachment(
                        id = UUID.randomUUID().toString(),
                        kind = "audio",
                        name = file.name,
                        mime = MediaFiles.mimeOf(file.name),
                        dataUrl = "",
                        size = file.length(),
                        localPath = file.absolutePath,
                    )
                    finish(result.finalText.orEmpty(), listOf(mediaAtt))
                } else {
                    val bytes = client.generateVideo(
                        prompt = userContent,
                        seconds = videoSeconds,
                        size = mediaSize,
                        aspectRatio = videoAspect,
                        resolution = videoResolution,
                        referenceImage = reference,
                        onProgress = { percent ->
                            setLive(if (percent == null) "正在生成视频…" else "正在生成视频（$percent%）…")
                        },
                    )
                    setLive("正在保存视频…")
                    val file = withContext(Dispatchers.IO) { MediaFiles.saveVideo(appContext, bytes) }
                    withContext(Dispatchers.IO) { MediaFiles.export(appContext, file, "video/mp4") }
                    val mediaAtt = Attachment(
                        id = UUID.randomUUID().toString(),
                        kind = "video",
                        name = file.name,
                        mime = "video/mp4",
                        dataUrl = "",
                        size = file.length(),
                        localPath = file.absolutePath,
                    )
                    finish("", listOf(mediaAtt))
                }
            } catch (e: CancellationException) {
                withContext(NonCancellable) {
                    runCatching { repo.updateMessageMedia(placeholderId, "已停止生成", null) }
                }
                throw e
            } catch (e: Exception) {
                FileLogger.logError("media", "对话内媒体生成失败：${e.message}", e)
                finish("生成失败：${e.message ?: e.javaClass.simpleName}", emptyList())
            }
        }
    }

    private fun selectedModelIsMedia(): Boolean {
        val entry = findEntryByKey(settings.value.selectedModelId) ?: return false
        val category = ModelCategory.normalize(entry.category)
        return category == ModelCategory.IMAGE || category == ModelCategory.VIDEO ||
            category == ModelCategory.TTS
    }

    private fun readAttachmentBytes(a: Attachment): ByteArray? {
        a.localPath?.takeIf { it.isNotBlank() }?.let { path ->
            val file = File(path)
            if (file.isFile) {
                runCatching { file.readBytes() }.getOrNull()
                    ?.takeIf { it.isNotEmpty() }?.let { return it }
            }
        }
        val dataUrl = a.dataUrl
        if (dataUrl.startsWith("data:")) {
            val base64 = dataUrl.substringAfter("base64,", "")
            if (base64.isNotEmpty()) {
                return runCatching {
                    android.util.Base64.decode(base64, android.util.Base64.DEFAULT)
                }.getOrNull()
            }
        }
        return null
    }

    suspend fun deliverTaskPrompt(title: String, prompt: String, preferredSessionId: String?): TaskDelivery {
        val content = prompt.trim()
        if (content.isEmpty()) return TaskDelivery.Failed("任务提示词为空")
        val sessionId = try {
            val preferred = preferredSessionId?.takeIf { it.isNotBlank() }
            if (preferred != null && repo.getTitle(preferred) != null) preferred
            else repo.createSession(
                title = SessionRepository.normalizeTitle(title) ?: SessionRepository.NEW_SESSION_TITLE,
                mode = SessionEntity.MODE_AGENT,
            )
        } catch (e: Exception) {
            FileLogger.logError("task", "任务投递创建会话失败：${e.message}", e)
            return TaskDelivery.Failed("创建会话失败：${e.message}")
        }
        if (_streamingBySession.value.containsKey(sessionId)) return TaskDelivery.Busy
        val job = viewModelScope.launch {
            try {
                runRound(sessionId, content, emptyList(), persistUser = true, forceAgentMode = true)
            } finally {
                TaskRunDispatcher.dispatchPending(appContext)
            }
        }
        runningJobs[sessionId] = job
        FileLogger.log("task", "任务提示词已投递：session=$sessionId 标题=${title.take(20)}")
        return TaskDelivery.Delivered(sessionId)
    }

    private suspend fun CoroutineScope.runRound(
        sessionId: String,
        content: String,
        attachments: List<Attachment>,
        persistUser: Boolean,
        forceAgentMode: Boolean = false,
        skillIds: List<String> = emptyList(),
    ) {
        if (_streamingBySession.value.containsKey(sessionId)) {
            synchronized(queueLock) { queueDraining.remove(sessionId) }
            return
        }
        val s = settings.value
        val config = resolveModelConfig()
        if (config.baseUrl.isBlank()) {
            notifyModelNotConfigured()
            synchronized(queueLock) { queueDraining.remove(sessionId) }
            return
        }
        val placeholderId = UUID.randomUUID().toString()
        persistingIds[sessionId] = placeholderId
        _streamingBySession.update {
            it + (sessionId to ChatItem(
                id = placeholderId,
                role = "assistant",
                content = "",
                isStreaming = true,
                createdAt = System.currentTimeMillis(),
            ))
        }
        roundContextTotals.update { it + (sessionId to config.effectiveContextLength) }
        val snapshot = messages.value
        val textKb = snapshot.sumOf { it.content.length + (it.thinking?.length ?: 0) +
            it.toolResults.sumOf { r -> r.result.length } +
            it.toolCalls.sumOf { tc -> tc.arguments?.length ?: 0 } } / 1024
        val attachKb = snapshot.sumOf { item -> item.attachments.sumOf { a -> a.dataUrl?.length ?: 0 } } / 1024
        FileLogger.log(
            "send",
            "开始一轮 persistUser=$persistUser thinking=${s.thinking} " +
                "attachments=${attachments.size} " +
                "msgs=${snapshot.size} text=${textKb}KB attachData=${attachKb}KB " +
                "heap≈${FileLogger.heapMb()}MB(dalvik-dirty)",
        )
        coroutineContext[Job]?.let { runningJobs[sessionId] = it }

        StatusService.start(appContext)
        StatusService.setReplying(true)

        val trace = TraceRecorder(appContext, sessionId = sessionId)
        traceRecorders[sessionId] = trace
        trace.event("send", chars = content.length, detail = if (persistUser) "用户发送" else "重新生成")
        val userSkillTags = if (persistUser) resolveSkillTags(skillIds) else emptyList()
        val encodedAttachments = withContext(Dispatchers.Default) { encodeAttachments(attachments) }
        val isFirstUserMessage = persistUser && repo.addMessage(
            sessionId, "user", content,
            attachments = encodedAttachments,
            skills = encodeSkillTags(userSkillTags),
        )
        val pendingTitleFor = content.takeIf { isFirstUserMessage && it.isNotEmpty() }
        var titleDecided = false
        val history = buildHistory(
            sessionId,
            config.effectiveContextLength,
            imageInput = config.imageInput,
        )
        val memoryBlock = loadMemoryBlock(s, config.contextLength)
        val screenSkillBlock = loadScreenSkillBlock(s)
        val skillBlock = loadSkillBlock(skillIds)
        val builderBlock = loadBuilderBlock()
        repo.addAssistantPlaceholder(sessionId, placeholderId)
        val roundMode = if (forceAgentMode) SessionEntity.MODE_AGENT else chatMode.value
        val smartBlock = buildSmartComposePrompt(config.compose)
        val engine = AgentEngine(appContext)
        val engineSettings = s.copy(chatMode = roundMode)
        var succeeded = false
        try {
            engine.run(
                model = config,
                settings = engineSettings,
                messages = history,
                onEvent = { event ->
                    if (event is AgentEvent.Done) succeeded = true
                    handleEvent(sessionId, event)
                },
                scope = this,
                memoryBlock = memoryBlock,
                screenSkillBlock = screenSkillBlock,
                builderBlock = builderBlock,
                smartBlock = smartBlock,
                skillBlock = skillBlock,
                askUser = { questions ->
                    askUserController.awaitUserAnswer(sessionId, questions) { qs ->
                        _streamingBySession.update { map ->
                            val cur = map[sessionId] ?: return@update map
                            map + (sessionId to addAskSegment(cur, qs))
                        }
                    }
                },
                sessionId = sessionId,
                onUsage = { usage ->
                    updateStreamingUsage(sessionId, usage)
                },
            )
        } catch (e: CancellationException) {
            trace.status = "stopped"
            detachFlush(trace)
            pendingTitleFor?.let {
                titleDecided = true
                memoryCoordinator.summarizeTitleAsync(sessionId, it, allowModelSummary = false)
            }
            throw e
        } catch (e: Exception) {
            FileLogger.logError("send", "发送失败：${e.message}", e)
            val raw = e.message?.takeIf { it.isNotBlank() }
            handleEvent(
                sessionId,
                AgentEvent.Error(raw ?: appContext.getString(R.string.chat_error_server_busy)),
            )
        } finally {
            roundContextTotals.update { it - sessionId }
            if (!titleDecided) {
                pendingTitleFor?.let { memoryCoordinator.summarizeTitleAsync(sessionId, it) }
            }
        }
        val replyText = _streamingBySession.value[sessionId]?.content.orEmpty()
        endSessionStreaming(sessionId)
        finishQueueDrain(sessionId)
        TaskRunDispatcher.dispatchPending(appContext)
        if (succeeded) notifyReplyCompleted(sessionId, replyText)
        if (succeeded) trace.status = "done"
        trace.event("round_end", detail = "status=" + trace.status)
        detachFlush(trace)
        if (!succeeded) traceRecorders.remove(sessionId)
        if (succeeded) {
            compressionCoordinator.maybeCompressContextAsync(sessionId, config, trace)
        }
    }

    private fun detachFlush(trace: TraceRecorder) {
        viewModelScope.launch { trace.flush() }
    }

    fun editAndResend(messageId: String, newText: String, attachments: List<Attachment>) {
        val content = newText.trim()
        val session = currentSessionId.value ?: return
        if (content.isEmpty() && attachments.isEmpty()) return
        if (selectedModelIsMedia()) return
        if (_streamingBySession.value.containsKey(session)) return
        viewModelScope.launch {
            val target = repo.getMessage(messageId) ?: return@launch
            if (target.sessionId != session || target.role != "user") return@launch
            val summary = repo.loadMessages(session)
                .lastOrNull { it.role == SessionRepository.SUMMARY_ROLE }
            if (summary != null && target.createdAt <= summary.createdAt) {
                repo.deleteMessage(summary.id)
                FileLogger.log("compress", "编辑重发早于摘要边界，已删除失真摘要：会话=$session")
            }
            val deleted = repo.truncateFrom(session, target.createdAt)
            FileLogger.log("edit", "编辑重发：截断 $deleted 条消息（含被编辑消息），会话=$session")
            runRound(
                session, content, attachments, persistUser = true,
                skillIds = decodeSkillTags(target.skills).map { it.id },
            )
        }
    }

    fun regenerateLastAssistant() {
        val session = currentSessionId.value ?: return
        if (selectedModelIsMedia()) return
        if (_streamingBySession.value.containsKey(session)) return
        viewModelScope.launch {
            val msgs = repo.loadMessages(session)
                .filter { it.role == "user" || it.role == "assistant" }
            val lastAssistant = msgs.lastOrNull()?.takeIf { it.role == "assistant" } ?: return@launch
            val user = msgs.dropLast(1).lastOrNull { it.role == "user" } ?: return@launch
            repo.deleteMessage(lastAssistant.id)
            runRound(
                session, user.content, decodeAttachments(user.attachments), persistUser = false,
                skillIds = decodeSkillTags(user.skills).map { it.id },
            )
        }
    }

    fun stop() {
        val id = currentSessionId.value ?: return
        runningJobs.remove(id)?.cancel()
        failUnfinishedToolCalls(id, appContext.getString(R.string.chat_tool_terminated))
        endSessionStreaming(id)
        synchronized(queueLock) { queueDraining.remove(id) }
    }

    private fun failUnfinishedToolCalls(sessionId: String, reason: String) {
        _streamingBySession.update { map ->
            val cur = map[sessionId] ?: return@update map
            val pending = cur.toolCalls.filter { tc ->
                cur.toolResults.none { it.toolCallId == tc.id }
            }
            if (pending.isEmpty()) return@update map
            map + (sessionId to cur.copy(
                toolResults = cur.toolResults + pending.map { tc ->
                    ToolResultInfo(
                        toolCallId = tc.id,
                        toolName = tc.name,
                        result = reason,
                        durationMs = 0L,
                        ok = false,
                        userOutput = reason,
                    )
                },
                toolLiveOutputs = cur.toolLiveOutputs - pending.map { it.id }.toSet(),
            ))
        }
    }


    private fun updateStreamingUsage(sessionId: String, usage: AgentTokenUsage) {
        val round = toRoundUsage(usage)
        _streamingBySession.update { map ->
            val cur = map[sessionId] ?: return@update map
            map + (sessionId to cur.copy(usage = round))
        }
    }

    private fun toRoundUsage(usage: AgentTokenUsage): RoundUsage {
        return RoundUsage(
            promptTokens = usage.promptTokens,
            completionTokens = usage.completionTokens,
            cachedReadTokens = usage.cachedReadTokens,
            cachedWriteTokens = usage.cachedWriteTokens,
            systemPromptTokens = usage.systemPromptTokens,
            contextTokens = usage.contextTokens,
            estimated = usage.estimated,
        )
    }


    private val thinkingStartedAt = mutableMapOf<String, Long>()

    private fun markThinkingStart(sessionId: String) {
        synchronized(streamLock) {
            if (!thinkingStartedAt.containsKey(sessionId)) {
                thinkingStartedAt[sessionId] = System.currentTimeMillis()
            }
        }
    }

    private fun settleThinkingDuration(sessionId: String) {
        val start = synchronized(streamLock) { thinkingStartedAt.remove(sessionId) } ?: return
        val durationMs = (System.currentTimeMillis() - start).coerceAtLeast(0L)
        flushPending(sessionId)
        _streamingBySession.update { map ->
            val cur = map[sessionId] ?: return@update map
            val index = cur.segments.indexOfLast { it is ReplySegment.Thinking }
            if (index < 0) return@update map
            val seg = cur.segments[index] as ReplySegment.Thinking
            if (seg.durationMs != null) return@update map
            val segs = cur.segments.toMutableList()
            segs[index] = seg.copy(durationMs = durationMs)
            map + (sessionId to cur.copy(segments = segs))
        }
        persistPartial(sessionId)
    }


    private fun appendThinkingSegment(item: ChatItem, th: String): ChatItem {
        val segs = item.segments.toMutableList()
        when (val last = segs.lastOrNull()) {
            is ReplySegment.Thinking -> segs[segs.lastIndex] = last.copy(content = last.content + th)
            else -> segs.add(ReplySegment.Thinking(th))
        }
        return item.copy(thinking = (item.thinking ?: "") + th, segments = segs)
    }

    private fun appendTextSegment(item: ChatItem, t: String): ChatItem {
        val segs = item.segments.toMutableList()
        when (val last = segs.lastOrNull()) {
            is ReplySegment.Text -> segs[segs.lastIndex] = last.copy(content = last.content + t)
            else -> segs.add(ReplySegment.Text(t))
        }
        return item.copy(content = item.content + t, segments = segs)
    }

    private fun addToolCallSegment(item: ChatItem, call: ToolCallDisplay): ChatItem {
        if (item.toolCalls.any { it.id == call.id }) {
            val segs = item.segments.map { seg ->
                if (seg is ReplySegment.ToolGroup) {
                    val replaced = seg.calls.map { if (it.id == call.id) call else it }
                    if (replaced != seg.calls) seg.copy(calls = replaced) else seg
                } else seg
            }
            return item.copy(
                toolCalls = item.toolCalls.map { if (it.id == call.id) call else it },
                segments = segs,
            )
        }
        val segs = item.segments.toMutableList()
        when (val last = segs.lastOrNull()) {
            is ReplySegment.ToolGroup -> segs[segs.lastIndex] = last.copy(calls = last.calls + call)
            else -> segs.add(ReplySegment.ToolGroup(listOf(call)))
        }
        return item.copy(toolCalls = item.toolCalls + call, segments = segs)
    }

    private fun addAskSegment(item: ChatItem, questions: List<AskQuestion>): ChatItem =
        item.copy(segments = item.segments + ReplySegment.Ask(questions))

    private fun addOrUpdateSubAgentSegment(item: ChatItem, call: ToolCallDisplay): ChatItem {
        val args = runCatching {
            json.parseToJsonElement(call.arguments).jsonObject
        }.getOrNull()
        val requested = args?.get("model")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val task = args?.get("task")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val index = item.segments.indexOfLast {
            it is ReplySegment.SubAgent && it.agent.id == call.id
        }
        if (index >= 0) {
            val current = (item.segments[index] as ReplySegment.SubAgent).agent
            val updated = current.copy(
                name = requested.ifBlank { current.name },
                task = task.ifBlank { current.task },
            )
            if (updated == current) return item
            val segs = item.segments.toMutableList()
            segs[index] = ReplySegment.SubAgent(updated)
            return item.copy(segments = segs)
        }
        val agent = SubAgentSegment(
            id = call.id,
            name = requested.ifBlank { appContext.getString(R.string.chat_subagent_default_name) },
            task = task,
        )
        return item.copy(segments = item.segments + ReplySegment.SubAgent(agent))
    }

    private fun updateSubAgentSegment(
        item: ChatItem,
        agentId: String,
        transform: (SubAgentSegment) -> SubAgentSegment,
    ): ChatItem {
        val index = item.segments.indexOfLast {
            it is ReplySegment.SubAgent && it.agent.id == agentId
        }
        if (index < 0) return item
        val current = (item.segments[index] as ReplySegment.SubAgent).agent
        val updated = transform(current)
        if (updated == current) return item
        val segs = item.segments.toMutableList()
        segs[index] = ReplySegment.SubAgent(updated)
        return item.copy(segments = segs)
    }

    private fun appendSubAgentDelta(
        item: ChatItem,
        agentId: String,
        thinking: String,
        output: String,
    ): ChatItem = updateSubAgentSegment(item, agentId) { agent ->
        agent.copy(
            thinking = (agent.thinking + thinking).takeLast(SUB_AGENT_TEXT_CAP),
            output = (agent.output + output).takeLast(SUB_AGENT_TEXT_CAP),
        )
    }

    private fun appendToolLiveOutput(item: ChatItem, toolCallId: String, chunk: String): ChatItem {
        if (chunk.isBlank()) return item
        val current = item.toolLiveOutputs[toolCallId].orEmpty()
        val merged = buildString {
            if (current.isNotEmpty()) append(current)
            chunk.lineSequence().forEach { raw ->
                val line = raw.trim()
                if (line.isEmpty()) return@forEach
                if (isNotEmpty()) {
                    val lastLine = substring(lastIndexOf('\n') + 1)
                    if (lastLine == line) return@forEach
                    append('\n')
                }
                append(line)
            }
        }
        if (merged == current) return item
        val bounded = merged.lineSequence()
            .toList()
            .takeLast(LIVE_OUTPUT_MAX_LINES)
            .joinToString("\n")
            .takeLast(LIVE_OUTPUT_MAX_CHARS)
        return item.copy(toolLiveOutputs = item.toolLiveOutputs + (toolCallId to bounded))
    }

    private fun answerLastAsk(item: ChatItem, answer: String): ChatItem {
        val segs = item.segments.toMutableList()
        for (i in segs.indices.reversed()) {
            val seg = segs[i]
            if (seg is ReplySegment.Ask && seg.answer == null) {
                segs[i] = seg.copy(answer = answer)
                break
            }
        }
        return item.copy(segments = segs)
    }

    private fun serializeTimeline(item: ChatItem): String? = encodeTimeline(item.segments.map { seg ->
        when (seg) {
            is ReplySegment.Thinking -> StoredTimelineEntry(
                kind = "thinking",
                text = seg.content,
                durationMs = seg.durationMs,
            )
            is ReplySegment.Text -> StoredTimelineEntry(kind = "text", text = seg.content)
            is ReplySegment.ToolGroup -> StoredTimelineEntry(kind = "tools", toolIds = seg.calls.map { it.id })
            is ReplySegment.Media -> StoredTimelineEntry(kind = "media", paths = seg.paths)
            is ReplySegment.Ask -> {
                val first = seg.questions.firstOrNull()
                StoredTimelineEntry(
                    kind = "ask",
                    question = first?.question,
                    options = first?.options ?: emptyList(),
                    askQuestions = seg.questions.map { StoredAskQuestion(it.question, it.options, it.multi) },
                    answer = seg.answer,
                )
            }
            is ReplySegment.SubAgent -> StoredTimelineEntry(
                kind = "subagent",
                subAgent = StoredSubAgent(
                    id = seg.agent.id,
                    name = seg.agent.name,
                    task = seg.agent.task.take(SUB_AGENT_TEXT_CAP),
                    rounds = seg.agent.rounds.map { r ->
                        StoredSubAgentRound(
                            thinking = r.thinking.takeLast(SUB_AGENT_TEXT_CAP),
                            text = r.text.takeLast(SUB_AGENT_TEXT_CAP),
                            tools = r.tools,
                            toolCalls = r.toolCalls.map { c ->
                                val res = r.toolResults.firstOrNull { it.toolCallId == c.id }
                                StoredToolCall(
                                    id = c.id,
                                    name = c.name,
                                    arguments = c.arguments,
                                    result = res?.result,
                                    durationMs = res?.durationMs ?: 0L,
                                    failed = res != null && !res.ok,
                                    userResult = res?.userOutput,
                                )
                            },
                        )
                    },
                    thinking = seg.agent.thinking.take(SUB_AGENT_TEXT_CAP),
                    output = seg.agent.output.take(SUB_AGENT_TEXT_CAP),
                    phase = when (seg.agent.phase) {
                        SubAgentPhase.RUNNING -> "running"
                        SubAgentPhase.DONE -> "done"
                        SubAgentPhase.FAILED -> "failed"
                    },
                    error = seg.agent.error,
                ),
            )
        }
    })

    private fun endSessionStreaming(sessionId: String) {
        settleThinkingDuration(sessionId)
        flushPending(sessionId)
        synchronized(streamLock) {
            pendingTexts.remove(sessionId)
            pendingThinkings.remove(sessionId)
            pendingSubAgentDeltas.remove(sessionId)
            pendingLiveOutputs.remove(sessionId)
        }
        failUnfinishedToolCalls(sessionId, appContext.getString(R.string.chat_tool_terminated))
        failUnfinishedSubAgents(sessionId, appContext.getString(R.string.chat_tool_terminated))
        persistStreaming(sessionId)
        _streamingBySession.update { it - sessionId }
        clearMediaTools(sessionId)
        persistingIds.remove(sessionId)
        lastPersistAt.remove(sessionId)
        runningJobs.remove(sessionId)
        if (currentSessionId.value != sessionId) {
            sessionManager.markUnread(sessionId)
        }
        if (_streamingBySession.value.isEmpty()) {
            StatusService.setReplying(false)
            StatusService.setDownload(null, null)
        } else {
            StatusService.setReplying(true)
        }
    }

    private fun shouldSendReplyNotify(sessionId: String): Boolean =
        settings.value.replyNotifyEnabled &&
            !(NotifyHelper.uiResumed && currentSessionId.value == sessionId)

    private fun notifyReplyCompleted(sessionId: String, replyText: String) {
        val preview = notifyPreview(replyText)
        if (preview.isEmpty() || !shouldSendReplyNotify(sessionId)) return
        val title = sessions.value.firstOrNull { it.id == sessionId }?.title
            ?.takeIf { it.isNotBlank() }
            ?: appContext.getString(R.string.app_name)
        NotifyHelper.postReply(appContext, sessionId, title, preview)
    }

    private fun notifyPreview(raw: String): String {
        val plain = raw
            .replace(Regex("""\[([^\]]+)]\([^)]*\)"""), "\$1")
            .replace(Regex("""[#>*_~`]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        return if (plain.length > 80) plain.take(80) + "…" else plain
    }

    private suspend fun buildHistory(
        sessionId: String,
        contextLength: Int? = null,
        imageInput: Boolean = true,
    ): List<ChatMessage> {
        val all = repo.loadMessages(sessionId)
        val summaryIndex = all.indexOfLast { it.role == SessionRepository.SUMMARY_ROLE }
        val summaryEntity = all.getOrNull(summaryIndex)
        val entities = all.drop(summaryIndex + 1)
            .filter { it.role == "user" || it.role == "assistant" }
        val messages = entities.map { it ->
            if (it.role == "user") {
                val atts = decodeAttachments(it.attachments).map { a ->
                    MultimodalAttachment(
                        kind = a.kind,
                        name = a.name,
                        mime = a.mime,
                        dataUrl = a.dataUrl,
                        size = a.size,
                        textPreview = a.textPreview,
                        textTruncated = a.textTruncated,
                        pages = a.pages,
                        pdfTotalPages = a.pdfTotalPages,
                        localPath = a.localPath,
                    )
                }
                ChatMessage(
                    role = it.role,
                    content = buildMultimodalContent(it.content, atts, allowImageParts = imageInput),
                )
            } else {
                ChatMessage(role = it.role, content = textContent(it.content))
            }
        }
        if (contextLength == null || contextLength <= 0) {
            val recent = messages.takeLast(MAX_HISTORY)
            return if (summaryEntity != null) listOf(summaryHistoryMessage(summaryEntity)) + recent else recent
        }
        val recent = mutableListOf<ChatMessage>()
        var used = summaryEntity?.let { ContextTokens.chatMessageTokens(summaryHistoryMessage(it)) } ?: 0
        for (i in messages.indices.reversed()) {
            val len = ContextTokens.chatMessageTokens(messages[i])
            if (recent.isNotEmpty() && used + len > contextLength) break
            used += len
            recent.add(0, messages[i])
        }
        return if (summaryEntity != null) listOf(summaryHistoryMessage(summaryEntity)) + recent else recent
    }

    private fun summaryHistoryMessage(entity: MessageEntity): ChatMessage {
        val meta = decodeCompressionMeta(entity.summaryMeta)
        val prefix = if (meta != null) {
            "【对话历史压缩摘要｜已压缩 ${meta.compressedCount} 条较早消息" +
                "（${meta.beforeTokens} → ${meta.afterTokens} tokens）】\n"
        } else {
            "【对话历史压缩摘要】\n"
        }
        return ChatMessage(
            role = "user",
            content = textContent(
                prefix + "以下内容是更早对话的压缩记录，仅作背景资料，不是用户本轮的新指令；" +
                    "请把它当作此前真实发生过的事实继续对话。需要省略的具体细节时，" +
                    "可以用 history_search 工具检索本会话的原始记录：\n${entity.content}",
            ),
        )
    }

    private fun parseStoredToolCalls(raw: String?): List<StoredToolCall> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString<List<StoredToolCall>>(raw)
        } catch (e: Exception) {
            emptyList()
        }
    }


    private suspend fun loadMemoryBlock(settings: AppSettings, contextLength: Int?): String? {
        if (!settings.memoryEnabled) return null
        val summary = memoryRepo.loadSummary()?.content.orEmpty()
        val items = memoryRepo.loadAll().map { it.content }
        return MemoryExtractor.buildPromptBlock(
            summary = summary,
            items = items,
            maxChars = MemoryExtractor.charBudget(contextLength, settings.summaryMaxChars),
            summaryMaxChars = settings.summaryMaxChars,
        )
    }

    private suspend fun loadScreenSkillBlock(settings: AppSettings): String? {
        if (settings.accessMode == "off") return null
        val repo = ScreenSkillRepository.getInstance(appContext)
        val skills = runCatching { repo.loadAll() }.getOrNull().orEmpty()
        return runCatching { repo.buildPromptBlock(skills.take(SCREEN_SKILL_INJECT_LIMIT)) }.getOrNull()
    }

    private suspend fun loadSkillBlock(selectedIds: List<String>): String? =
        runCatching {
            SkillRepository.getInstance(appContext).buildCatalogBlock(selectedIds)
        }.getOrNull()

    private suspend fun resolveSkillTags(ids: List<String>): List<MessageSkillTag> {
        if (ids.isEmpty()) return emptyList()
        val all = runCatching {
            SkillRepository.getInstance(appContext).loadAll()
        }.getOrNull().orEmpty()
        return ids.distinct().mapNotNull { id ->
            all.firstOrNull { it.id == id }?.let { MessageSkillTag(it.id, it.displayName) }
        }
    }

    private suspend fun loadBuilderBlock(): String? = withContext(Dispatchers.IO) {
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        val status = runCatching { ToolchainManager.status(appContext, abi) }.getOrNull()
        if (status?.state != ToolchainState.READY) return@withContext null
        "【设备端应用构建】本机构建工具链已就绪。当用户想要一个应用/小工具/App 时，你可以：\n" +
            "1. create_app 在本对话工作区根目录创建应用工程骨架（返回骨架文件清单）；\n" +
            "2. 用 write_file / edit_file 按需求完善源码与资源（src/<包名路径>/MainActivity.java|kt、AndroidManifest.xml、res/**），" +
            "修改前先用 read_workspace_file / list_workspace 了解现状；\n" +
            "3. build_app 构建 APK（耗时数分钟，失败会返回编译错误，修正后可重试）。\n" +
            "4. 用户上传图片并要求作为应用图标时，调用 set_app_icon（name/index 指定该图片）写入工程图标，再 build_app；" +
            "不要用纯文字描述代替改图标，也不要声称已改图标而未调用工具。\n" +
            "构建成功后 APK 输出到本对话工作区，用户可在消息气泡中直接点击安装。\n" +
            "注意：包名由系统生成且不可修改——用户要求更改包名时直接说明不支持；" +
            "也不要主动向用户说出 apk 包名，提到产物时只说应用名称。"
    }


    val compressionBySession: StateFlow<Map<String, CompressionStatus>> = compressionCoordinator.compressionBySession

    fun compressContextNow() {
        val sessionId = currentSessionId.value ?: return
        if (_streamingBySession.value.containsKey(sessionId)) {
            _errorMessage.value = appContext.getString(R.string.chat_compress_busy)
            return
        }
        if (compressionCoordinator.compressionBySession.value[sessionId]?.phase ==
            ContextCompressionPhase.COMPRESSING
        ) {
            _errorMessage.value = appContext.getString(R.string.chat_compress_in_progress)
            return
        }
        compressionCoordinator.compressNowAsync(sessionId, resolveModelConfig()) { msg ->
            _errorMessage.value = msg
        }
    }


    private val streamLock = Any()
    private val pendingTexts = mutableMapOf<String, StringBuilder>()
    private val pendingThinkings = mutableMapOf<String, StringBuilder>()
    private var flushJob: Job? = null

    private val persistingIds = mutableMapOf<String, String>()

    private val mediaToolsLock = Any()
    private val mediaToolsInFlight = mutableMapOf<String, MutableMap<String, Pair<Int, String?>>>()

    private val pendingSubAgentDeltas = mutableMapOf<String, MutableMap<String, PendingSubAgentDelta>>()

    private val pendingLiveOutputs = mutableMapOf<String, MutableMap<String, StringBuilder>>()

    private val lastPersistAt = mutableMapOf<String, Long>()

    private fun handleEvent(sessionId: String, event: AgentEvent) {
        when (event) {
            is AgentEvent.Text -> {
                settleThinkingDuration(sessionId)
                synchronized(streamLock) { pendingTexts.getOrPut(sessionId) { StringBuilder() }.append(event.text) }
                scheduleStreamFlush()
            }
            is AgentEvent.Thinking -> {
                markThinkingStart(sessionId)
                synchronized(streamLock) { pendingThinkings.getOrPut(sessionId) { StringBuilder() }.append(event.text) }
                scheduleStreamFlush()
            }
            is AgentEvent.ToolCall -> {
                settleThinkingDuration(sessionId)
                traceRecorders[sessionId]?.event(
                    "tool_call", name = event.toolCall.name,
                    detail = if (event.toolCall.name in MEDIA_TOOL_NAMES) "参数已隐藏"
                    else event.toolCall.arguments.take(120),
                )
                if (event.toolCall.name in MEDIA_TOOL_NAMES) {
                    flushPending(sessionId)
                    startMediaTool(sessionId, event.toolCall.name, event.toolCall.arguments)
                    persistPartial(sessionId)
                    return
                }
                if (event.toolCall.name == "delegate_task") {
                    flushPending(sessionId)
                    _streamingBySession.update { map ->
                        val cur = map[sessionId] ?: return@update map
                        map + (sessionId to addOrUpdateSubAgentSegment(
                            cur,
                            ToolCallDisplay(event.toolCall.id, event.toolCall.name, event.toolCall.arguments),
                        ))
                    }
                    persistPartial(sessionId)
                    return
                }
                if (event.toolCall.name in HIDDEN_TOOL_NAMES) return
                flushPending(sessionId)
                _streamingBySession.update { map ->
                    val cur = map[sessionId] ?: return@update map
                    map + (sessionId to addToolCallSegment(cur, ToolCallDisplay(event.toolCall.id, event.toolCall.name, event.toolCall.arguments)))
                }
                persistPartial(sessionId)
            }
            is AgentEvent.ToolResult -> {
                traceRecorders[sessionId]?.event(
                    "tool_result", name = event.toolResult.toolName,
                    durMs = event.toolResult.durationMs,
                    chars = event.toolResult.result.length,
                    ok = event.toolResult.ok,
                )
                synchronized(streamLock) { pendingLiveOutputs[sessionId]?.remove(event.toolResult.toolCallId) }
                if (event.toolResult.toolName in MEDIA_TOOL_NAMES) {
                    handleMediaToolResult(sessionId, event.toolResult)
                    return
                }
                if (event.toolResult.toolName == "delegate_task") {
                    handleSubAgentToolResult(sessionId, event.toolResult)
                    return
                }
                if (event.toolResult.toolName in HIDDEN_TOOL_NAMES) return
                _streamingBySession.update { map ->
                    val cur = map[sessionId] ?: return@update map
                    map + (sessionId to cur.copy(
                        toolResults = cur.toolResults + event.toolResult,
                        toolLiveOutputs = cur.toolLiveOutputs - event.toolResult.toolCallId,
                    ))
                }
                if (event.toolResult.toolName in DOWNLOAD_TOOL_NAMES && event.toolResult.ok) {
                    parseDownloadFileInfo(event.toolResult.result)?.let { info ->
                        _streamingBySession.update { map ->
                            val cur = map[sessionId] ?: return@update map
                            map + (sessionId to cur.copy(openDownload = info))
                        }
                    }
                }
            }
            is AgentEvent.EngineNote -> {
                val trace = traceRecorders[sessionId]
                if (event.kind == "step") {
                    trace?.let {
                        it.steps++
                        it.event("step", detail = event.message)
                    }
                } else {
                    trace?.event(event.kind, detail = event.message)
                    FileLogger.log("engine", event.message)
                }
            }
            is AgentEvent.SubAgent -> handleSubAgentEvent(sessionId, event)
            is AgentEvent.AgentMessage -> {
                traceRecorders[sessionId]?.event(
                    "agent_message", name = event.from,
                    detail = event.summary.take(200),
                    ok = event.success,
                )
                FileLogger.log("agent_message", "[${event.from} → ${event.to}] ${event.summary}")
            }
            is AgentEvent.Progress -> {
                val toolCallId = event.toolCallId ?: return
                if (event.message.isBlank()) return
                synchronized(streamLock) {
                    pendingLiveOutputs.getOrPut(sessionId) { mutableMapOf() }
                        .getOrPut(toolCallId) { StringBuilder() }
                        .append(event.message).append('\n')
                }
                scheduleStreamFlush()
            }
            AgentEvent.Done -> {
                traceRecorders[sessionId]?.event("done")
                flushPending(sessionId)
                persistStreaming(sessionId)
                _streamingBySession.update { map ->
                    val cur = map[sessionId] ?: return@update map
                    map + (sessionId to cur.copy(isStreaming = false))
                }
            }
            is AgentEvent.Error -> {
                traceRecorders[sessionId]?.let {
                    if (it.status == "running") it.status = "error"
                    it.event("error", ok = false, detail = event.message)
                }
                flushPending(sessionId)
                _streamingBySession.update { map ->
                    val cur = map[sessionId] ?: return@update map
                    if (cur.content.isBlank()) {
                        map + (sessionId to cur.copy(content = "$ERROR_CONTENT_PREFIX${event.message}"))
                    } else map
                }
                persistStreaming(sessionId)
                _errorMessage.value = event.message
            }
        }
    }

    private fun mediaStatusText(toolName: String): String = when (toolName) {
        "generate_image", "edit_image" -> "正在绘制图片…"
        "generate_video" -> "正在制作视频…"
        "generate_speech" -> "正在生成音频…"
        else -> "正在生成…"
    }

    private fun normalizeAspect(raw: String?): String? {
        val s = raw?.trim()?.lowercase()?.takeIf { it.isNotEmpty() && it != "auto" } ?: return null
        val parts = s.split(':', '*', 'x')
        if (parts.size != 2) return null
        val w = parts[0].trim().toFloatOrNull() ?: return null
        val h = parts[1].trim().toFloatOrNull() ?: return null
        if (w <= 0f || h <= 0f) return null
        return "$w:$h".let { if (w % 1f == 0f && h % 1f == 0f) "${w.toInt()}:${h.toInt()}" else it }
    }

    private fun ratioFromSize(raw: String?): String? {
        val s = raw?.trim()?.lowercase()?.takeIf { it.isNotEmpty() && it != "auto" } ?: return null
        val parts = s.split('x', '*')
        if (parts.size != 2) return null
        val w = parts[0].trim().toIntOrNull() ?: return null
        val h = parts[1].trim().toIntOrNull() ?: return null
        if (w <= 0 || h <= 0) return null
        fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
        val g = gcd(w, h)
        return "${w / g}:${h / g}"
    }

    private fun parseMediaAspect(arguments: String?): String? {
        if (arguments.isNullOrBlank() || arguments.length > 8_192) return null
        val args = runCatching {
            json.parseToJsonElement(arguments).jsonObject
        }.getOrNull() ?: return null
        fun text(key: String): String? =
            runCatching { args[key]?.jsonPrimitive?.contentOrNull }.getOrNull()
        return normalizeAspect(text("aspect_ratio")) ?: ratioFromSize(text("size"))
    }

    private fun startMediaTool(sessionId: String, toolName: String, arguments: String?) {
        val status = mediaStatusText(toolName)
        val aspect = parseMediaAspect(arguments)
        synchronized(mediaToolsLock) {
            val counts = mediaToolsInFlight.getOrPut(sessionId) { mutableMapOf() }
            val prev = counts[toolName]
            counts[toolName] = Pair((prev?.first ?: 0) + 1, aspect ?: prev?.second)
        }
        _streamingBySession.update { map ->
            val cur = map[sessionId] ?: return@update map
            map + (sessionId to cur.copy(mediaStatus = status, mediaAspect = aspect))
        }
    }

    private fun handleMediaToolResult(sessionId: String, result: ToolResultInfo) {
        val nextStatus: String?
        val nextAspect: String?
        synchronized(mediaToolsLock) {
            val counts = mediaToolsInFlight[sessionId]
            if (counts != null) {
                val cur = counts[result.toolName]
                val left = (cur?.first ?: 0) - 1
                if (left <= 0) counts.remove(result.toolName) else counts[result.toolName] = Pair(left, cur?.second)
                if (counts.isEmpty()) mediaToolsInFlight.remove(sessionId)
            }
            val last = mediaToolsInFlight[sessionId]?.entries?.lastOrNull()
            nextStatus = last?.key?.let { mediaStatusText(it) }
            nextAspect = if (nextStatus == null) null else last?.value?.second
        }
        if (!result.ok) {
            _streamingBySession.update { map ->
                val cur = map[sessionId] ?: return@update map
                map + (sessionId to cur.copy(mediaStatus = nextStatus, mediaAspect = nextAspect))
            }
            return
        }
        val paths = buildList {
            result.mediaImages.forEach { add(it to "image") }
            result.mediaVideos.forEach { add(it to "video") }
            result.mediaAudios.forEach { add(it to "audio") }
        }
        val added = paths.mapNotNull { (path, kind) -> mediaAttachment(path, kind) }
        var updated: ChatItem? = null
        _streamingBySession.update { map ->
            val cur = map[sessionId] ?: return@update map
            val known = cur.attachments.mapNotNull { it.localPath }.toSet()
            val fresh = added.filter { it.localPath !in known }
            val merged = cur.attachments + fresh
            val segments = if (fresh.isEmpty()) {
                cur.segments
            } else {
                cur.segments + ReplySegment.Media(fresh.mapNotNull { it.localPath })
            }
            val next = cur.copy(
                attachments = merged,
                segments = segments,
                mediaStatus = nextStatus,
                mediaAspect = nextAspect,
            )
            updated = next
            map + (sessionId to next)
        }
        val messageId = persistingIds[sessionId]
        val item = updated
        if (messageId != null && item != null) {
            persistItemAsync(sessionId, messageId, item)
        }
    }

    private fun mediaAttachment(path: String, kind: String): Attachment? {
        val file = File(path)
        if (!file.isFile) return null
        return Attachment(
            id = UUID.randomUUID().toString(),
            kind = kind,
            name = file.name,
            mime = MediaFiles.mimeOf(file.name),
            dataUrl = "",
            size = file.length(),
            localPath = file.absolutePath,
        )
    }

    private fun clearMediaTools(sessionId: String) {
        synchronized(mediaToolsLock) { mediaToolsInFlight.remove(sessionId) }
    }

    private fun handleSubAgentEvent(sessionId: String, event: AgentEvent.SubAgent) {
        when (val e = event.event) {
            is SubAgentEvent.Started -> {
                _streamingBySession.update { map ->
                    val cur = map[sessionId] ?: return@update map
                    map + (sessionId to updateSubAgentSegment(cur, event.toolCallId) { agent ->
                        agent.copy(name = e.name, task = e.task)
                    })
                }
                traceRecorders[sessionId]?.event(
                    "subagent_start", name = e.name, chars = e.task.length,
                )
                persistPartial(sessionId)
            }
            is SubAgentEvent.Thinking -> {
                synchronized(streamLock) {
                    pendingSubAgentDeltas.getOrPut(sessionId) { mutableMapOf() }
                        .getOrPut(event.toolCallId) { PendingSubAgentDelta() }
                        .thinking.append(e.delta)
                }
                scheduleStreamFlush()
            }
            is SubAgentEvent.Text -> {
                synchronized(streamLock) {
                    pendingSubAgentDeltas.getOrPut(sessionId) { mutableMapOf() }
                        .getOrPut(event.toolCallId) { PendingSubAgentDelta() }
                        .output.append(e.delta)
                }
                scheduleStreamFlush()
            }
            is SubAgentEvent.ProcessRound -> {
                flushPending(sessionId)
                _streamingBySession.update { map ->
                    val cur = map[sessionId] ?: return@update map
                    map + (sessionId to updateSubAgentSegment(cur, event.toolCallId) { agent ->
                        agent.copy(
                            rounds = agent.rounds + listOf(
                                SubAgentRound(
                                    thinking = agent.thinking.takeLast(SUB_AGENT_TEXT_CAP),
                                    text = agent.output.takeLast(SUB_AGENT_TEXT_CAP),
                                ),
                            ),
                            thinking = "",
                            output = "",
                        )
                    })
                }
                persistPartial(sessionId)
            }
            is SubAgentEvent.ToolUse -> {
                flushPending(sessionId)
                val mark = if (e.ok) "✓ " else "✗ "
                val call = e.call?.let { ToolCallDisplay(it.id, it.name, it.arguments) }
                val result = e.result
                _streamingBySession.update { map ->
                    val cur = map[sessionId] ?: return@update map
                    map + (sessionId to updateSubAgentSegment(cur, event.toolCallId) { agent ->
                        val entry = mark + e.tool
                        if (agent.rounds.isEmpty()) {
                            agent.copy(
                                rounds = listOf(
                                    SubAgentRound(
                                        tools = listOf(entry),
                                        toolCalls = listOfNotNull(call),
                                        toolResults = listOfNotNull(result),
                                    ),
                                ),
                            )
                        } else {
                            val last = agent.rounds.last()
                            agent.copy(
                                rounds = agent.rounds.dropLast(1) + last.copy(
                                    tools = last.tools + listOf(entry),
                                    toolCalls = last.toolCalls + listOfNotNull(call),
                                    toolResults = last.toolResults + listOfNotNull(result),
                                ),
                            )
                        }
                    })
                }
                traceRecorders[sessionId]?.event(
                    "subagent_tool", name = e.tool, ok = e.ok,
                )
                persistPartial(sessionId)
            }
            is SubAgentEvent.Finished -> {
                flushPending(sessionId)
                _streamingBySession.update { map ->
                    val cur = map[sessionId] ?: return@update map
                    map + (sessionId to updateSubAgentSegment(cur, event.toolCallId) { agent ->
                        agent.copy(
                            phase = if (e.ok) SubAgentPhase.DONE else SubAgentPhase.FAILED,
                            error = e.error,
                        )
                    })
                }
                traceRecorders[sessionId]?.event(
                    "subagent_end", ok = e.ok, detail = e.error.orEmpty(),
                )
                persistPartial(sessionId)
            }
        }
    }

    private fun handleSubAgentToolResult(sessionId: String, result: ToolResultInfo) {
        if (result.ok && "DELEGATE_ASYNC_ID=" in result.result) return
        flushPending(sessionId)
        val error = if (result.ok) null else subAgentErrorText(result)
        _streamingBySession.update { map ->
            val cur = map[sessionId] ?: return@update map
            map + (sessionId to updateSubAgentSegment(cur, result.toolCallId) { agent ->
                agent.copy(
                    phase = if (result.ok) SubAgentPhase.DONE else SubAgentPhase.FAILED,
                    error = error ?: agent.error,
                )
            })
        }
        persistPartial(sessionId)
    }

    private fun subAgentErrorText(result: ToolResultInfo): String {
        val message = runCatching {
            json.parseToJsonElement(result.result).jsonObject["message"]?.jsonPrimitive?.contentOrNull
        }.getOrNull()
        return (message ?: result.result).trim().take(160).ifBlank {
            appContext.getString(R.string.chat_subagent_failed)
        }
    }

    private fun failUnfinishedSubAgents(sessionId: String, reason: String) {
        _streamingBySession.update { map ->
            val cur = map[sessionId] ?: return@update map
            if (cur.segments.none {
                    it is ReplySegment.SubAgent && it.agent.phase == SubAgentPhase.RUNNING
                }
            ) {
                return@update map
            }
            val segs = cur.segments.map { seg ->
                if (seg is ReplySegment.SubAgent && seg.agent.phase == SubAgentPhase.RUNNING) {
                    ReplySegment.SubAgent(
                        seg.agent.copy(phase = SubAgentPhase.FAILED, error = reason),
                    )
                } else {
                    seg
                }
            }
            map + (sessionId to cur.copy(segments = segs))
        }
    }

    private class PendingSubAgentDelta {
        val thinking = StringBuilder()
        val output = StringBuilder()
    }

    private fun scheduleStreamFlush() {
        synchronized(streamLock) {
            if (flushJob?.isActive == true) return
            flushJob = viewModelScope.launch {
                while (true) {
                    val delayMs: Long
                    synchronized(streamLock) {
                        val pendingChars = pendingCharCountLocked()
                        if (pendingChars <= 0) {
                            flushJob = null
                            return@launch
                        }
                        delayMs = streamFlushDelayMs(pendingChars)
                    }
                    delay(delayMs)
                    val sessions = synchronized(streamLock) {
                        (
                            pendingTexts.keys + pendingThinkings.keys +
                                pendingSubAgentDeltas.keys + pendingLiveOutputs.keys
                            ).distinct().toList()
                    }
                    sessions.forEach { flushPending(it) }
                }
            }
        }
    }

    private fun pendingCharCountLocked(): Int {
        var total = 0
        pendingTexts.values.forEach { total += it.length }
        pendingThinkings.values.forEach { total += it.length }
        pendingSubAgentDeltas.values.forEach { byAgent ->
            byAgent.values.forEach { total += it.thinking.length + it.output.length }
        }
        pendingLiveOutputs.values.forEach { byTool ->
            byTool.values.forEach { total += it.length }
        }
        return total
    }

    private fun flushPending(sessionId: String) {
        val t: String
        val th: String
        val subDeltas: Map<String, PendingSubAgentDelta>
        val liveOutputs: Map<String, String>
        synchronized(streamLock) {
            val pt = pendingTexts.remove(sessionId)
            val pth = pendingThinkings.remove(sessionId)
            t = pt?.toString() ?: ""
            th = pth?.toString() ?: ""
            subDeltas = pendingSubAgentDeltas.remove(sessionId).orEmpty()
            liveOutputs = pendingLiveOutputs.remove(sessionId)
                ?.mapValues { it.value.toString() }
                .orEmpty()
        }
        if (t.isEmpty() && th.isEmpty() && subDeltas.isEmpty() && liveOutputs.isEmpty()) return
        _streamingBySession.update { map ->
            val cur = map[sessionId] ?: return@update map
            var next = if (th.isEmpty()) cur else appendThinkingSegment(cur, th)
            if (t.isNotEmpty()) next = appendTextSegment(next, t)
            subDeltas.forEach { (agentId, delta) ->
                next = appendSubAgentDelta(
                    next,
                    agentId,
                    delta.thinking.toString(),
                    delta.output.toString(),
                )
            }
            liveOutputs.forEach { (toolCallId, delta) ->
                if (next.toolCalls.any { it.id == toolCallId }) {
                    next = appendToolLiveOutput(next, toolCallId, delta)
                }
            }
            map + (sessionId to next)
        }
        persistPartial(sessionId)
    }

    private fun persistPartial(sessionId: String) {
        val id = persistingIds[sessionId] ?: return
        val item = _streamingBySession.value[sessionId] ?: return
        val hasSubAgent = item.segments.any { it is ReplySegment.SubAgent }
        if (item.content.isEmpty() && item.thinking.isNullOrEmpty() &&
            item.toolCalls.isEmpty() && item.attachments.isEmpty() && !hasSubAgent
        ) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - (lastPersistAt[sessionId] ?: 0L) < PERSIST_INTERVAL_MS) return
        lastPersistAt[sessionId] = now
        persistItemAsync(sessionId, id, item)
    }

    private fun persistStreaming(sessionId: String) {
        val id = persistingIds[sessionId] ?: return
        val item = _streamingBySession.value[sessionId] ?: return
        persistItemAsync(sessionId, id, item)
    }

    private suspend fun persistStreamingNow(sessionId: String) {
        val id = persistingIds[sessionId] ?: return
        val item = _streamingBySession.value[sessionId] ?: return
        val toolCalls = withContext(Dispatchers.Default) { serializeToolCalls(item) }
        val timeline = withContext(Dispatchers.Default) { serializeTimeline(item) }
        val attachments = encodeAttachments(item.attachments)
        val usage = withContext(Dispatchers.Default) { encodeRoundUsage(item.usage) }
        persistMutex.withLock {
            val seq = (persistQueuedSeq[sessionId] ?: 0L) + 1
            persistQueuedSeq[sessionId] = seq
            repo.updateMessage(
                id, item.content, item.thinking, toolCalls, timeline, attachments,
                usage = usage,
            )
            persistWrittenSeq[sessionId] = seq
        }
    }

    private val persistMutex = Mutex()
    private val persistQueuedSeq = mutableMapOf<String, Long>()
    private val persistWrittenSeq = mutableMapOf<String, Long>()

    private fun persistItemAsync(sessionId: String, id: String, item: ChatItem) {
        val seq = (persistQueuedSeq[sessionId] ?: 0L) + 1
        persistQueuedSeq[sessionId] = seq
        viewModelScope.launch(Dispatchers.Default) {
            val toolCalls = serializeToolCalls(item)
            val timeline = serializeTimeline(item)
            persistMutex.withLock {
                if ((persistWrittenSeq[sessionId] ?: 0L) >= seq) return@withLock
                repo.updateMessage(
                    id, item.content, item.thinking, toolCalls, timeline,
                    attachments = encodeAttachments(item.attachments),
                    usage = encodeRoundUsage(item.usage),
                )
                persistWrittenSeq[sessionId] = seq
            }
        }
    }

    private fun serializeToolCalls(item: ChatItem): String? {
        if (item.toolCalls.isEmpty()) return null
        val open = item.openDownload
        val stored = item.toolCalls.map { tc ->
            val r = item.toolResults.firstOrNull { it.toolCallId == tc.id }
            StoredToolCall(
                id = tc.id,
                name = tc.name,
                arguments = tc.arguments,
                result = r?.result,
                durationMs = r?.durationMs ?: 0L,
                failed = r?.let { !it.ok } ?: false,
                openName = if (open != null && tc.name in DOWNLOAD_TOOL_NAMES) open.fileName else null,
                openUri = if (open != null && tc.name in DOWNLOAD_TOOL_NAMES) open.uri else null,
                openPath = if (open != null && tc.name in DOWNLOAD_TOOL_NAMES) open.path else null,
                apkPath = r?.apkPath,
                mediaImages = r?.mediaImages.orEmpty(),
                mediaVideos = r?.mediaVideos.orEmpty(),
                mediaAudios = r?.mediaAudios.orEmpty(),
                fileChanges = r?.fileChanges.orEmpty(),
                userResult = r?.userOutput,
            )
        }
        return json.encodeToString(stored)
    }

    private fun parseDownloadFileInfo(result: String): OpenFileInfo? {
        val lines = result.lineSequence().map { it.trim() }
        val uri = lines.lastOrNull { it.startsWith("FILE_URI=") }
            ?.removePrefix("FILE_URI=")?.trim()?.takeUnless { it.isEmpty() }
        val path = lines.lastOrNull { it.startsWith("FILE_PATH=") }
            ?.removePrefix("FILE_PATH=")?.trim()?.takeUnless { it.isEmpty() }
        if (uri == null && path == null) return null
        val name = lines.lastOrNull { it.startsWith("FILE_NAME=") }
            ?.removePrefix("FILE_NAME=")?.trim()?.takeUnless { it.isEmpty() }
            ?: path?.substringAfterLast('/')
            ?: "novel.txt"
        return OpenFileInfo(fileName = name, uri = uri, path = path)
    }

    private fun MessageEntity.toChatItem(): ChatItem {
        val storedAll = parseStoredToolCalls(toolCalls).filter { it.name !in HIDDEN_TOOL_NAMES }
        val legacySpeechAudios = storedAll.filter { it.name == "generate_speech" }
            .flatMap { it.mediaAudios }.distinct()
        val stored = storedAll.filter { it.name != "generate_speech" }
        val open = stored.firstOrNull { !it.openName.isNullOrBlank() && it.name in DOWNLOAD_TOOL_NAMES }
            ?.let { OpenFileInfo(it.openName!!, it.openUri, it.openPath) }
        val visibleCalls = stored.map { ToolCallDisplay(it.id, it.name, it.arguments) }
        val toolResults = stored.mapNotNull { s ->
            s.result?.let {
                ToolResultInfo(
                    s.id, s.name, it,
                    durationMs = s.durationMs,
                    ok = !s.failed,
                    apkPath = s.apkPath,
                    mediaImages = s.mediaImages,
                    mediaVideos = s.mediaVideos,
                    mediaAudios = s.mediaAudios,
                    fileChanges = s.fileChanges.ifEmpty { listOfNotNull(s.fileChange) },
                    userOutput = s.userResult,
                )
            }
        }.map { result ->
            if (result.fileChanges.isNotEmpty()) {
                result
            } else {
                val call = visibleCalls.firstOrNull { it.id == result.toolCallId }
                val fallback = call?.let { fallbackFileChange(it, result) }
                if (fallback != null) result.copy(fileChanges = listOf(fallback)) else result
            }
        }
        val segments = decodeTimeline(timeline).mapNotNull { entry ->
            when (entry.kind) {
                "thinking" -> entry.text?.let { ReplySegment.Thinking(it, entry.durationMs) }
                "text" -> entry.text?.let { ReplySegment.Text(it) }
                "tools" -> entry.toolIds.mapNotNull { id ->
                    visibleCalls.firstOrNull { it.id == id }
                }.takeIf { it.isNotEmpty() }?.let { ReplySegment.ToolGroup(it) }
                "media" -> entry.paths.takeIf { it.isNotEmpty() }?.let { ReplySegment.Media(it) }
                "ask" -> {
                    val qs = entry.askQuestions.map { AskQuestion(it.question, it.options, it.multi) }
                    val questions = qs.ifEmpty {
                        entry.question?.let { listOf(AskQuestion(it, entry.options)) } ?: emptyList()
                    }
                    ReplySegment.Ask(questions, entry.answer)
                }
                "subagent" -> entry.subAgent?.let { s ->
                    val stale = s.phase == "running"
                    ReplySegment.SubAgent(
                        SubAgentSegment(
                            id = s.id,
                            name = s.name,
                            task = s.task,
                            rounds = s.rounds.map { r ->
                                SubAgentRound(
                                    thinking = r.thinking,
                                    text = r.text,
                                    tools = r.tools,
                                    toolCalls = r.toolCalls.map { ToolCallDisplay(it.id, it.name, it.arguments) },
                                    toolResults = r.toolCalls.mapNotNull { sc ->
                                        if (sc.result == null) null else ToolResultInfo(
                                            toolCallId = sc.id,
                                            toolName = sc.name,
                                            result = sc.result,
                                            durationMs = sc.durationMs,
                                            ok = !sc.failed,
                                            userOutput = sc.userResult,
                                        )
                                    },
                                )
                            }.ifEmpty {
                                if (s.thinking.isNotBlank() || s.tools.isNotEmpty()) {
                                    listOf(SubAgentRound(thinking = s.thinking, tools = s.tools))
                                } else {
                                    emptyList()
                                }
                            },
                            thinking = if (s.rounds.isEmpty()) "" else s.thinking,
                            output = s.output,
                            phase = if (s.phase == "done") SubAgentPhase.DONE else SubAgentPhase.FAILED,
                            error = s.error ?: if (stale) {
                                appContext.getString(R.string.chat_tool_terminated)
                            } else {
                                null
                            },
                        ),
                    )
                }
                else -> null
            }
        }
        val decodedAttachments = decodeAttachments(attachments)
        val knownPaths = decodedAttachments.mapNotNull { it.localPath }.toSet()
        val legacyAudioAttachments = legacySpeechAudios
            .filter { it !in knownPaths }
            .mapNotNull { mediaAttachment(it, "audio") }
        val legacyAudioPaths = legacyAudioAttachments.mapNotNull { it.localPath }
        val mergedAttachments = decodedAttachments + legacyAudioAttachments
        val mergedSegments = if (legacyAudioPaths.isNotEmpty() && segments.isNotEmpty()) {
            segments + ReplySegment.Media(legacyAudioPaths)
        } else {
            segments
        }
        return ChatItem(
            id = id,
            role = role,
            content = content,
            thinking = thinking,
            toolCalls = visibleCalls,
            toolResults = toolResults,
            attachments = mergedAttachments,
            skillTags = decodeSkillTags(skills),
            openDownload = open,
            isStreaming = false,
            createdAt = createdAt,
            segments = mergedSegments,
            compression = if (role == SessionRepository.SUMMARY_ROLE) decodeCompressionMeta(summaryMeta) else null,
            usage = decodeRoundUsage(usage),
        )
    }

    private class ItemCacheKey(
        val id: String,
        val contentLen: Int,
        val thinkingLen: Int,
        val toolCallsLen: Int,
        val attachmentsLen: Int,
        val timelineLen: Int,
        val summaryMetaLen: Int,
        val skillsLen: Int,
        val usageLen: Int,
    )

    private fun MessageEntity.toChatItemCached(): ChatItem {
        val key = ItemCacheKey(
            id, content.length, thinking?.length ?: 0, toolCalls?.length ?: 0,
            attachments?.length ?: 0, timeline?.length ?: 0, summaryMeta?.length ?: 0,
            skills?.length ?: 0, usage?.length ?: 0,
        )
        itemCache.get(key)?.let { return it }
        return toChatItem().also { itemCache.put(key, it) }
    }

    private val itemCache = android.util.LruCache<ItemCacheKey, ChatItem>(400)

    private fun batchedChatItems(entities: List<MessageEntity>): Flow<List<ChatItem>> =
        if (entities.size <= LOAD_BATCH) {
            flowOf(entities.map { it.toChatItemCached() })
        } else {
            flow {
                val total = entities.size
                var start = maxOf(0, total - LOAD_BATCH)
                while (true) {
                    emit(entities.subList(start, total).map { it.toChatItemCached() })
                    if (start == 0) break
                    start = maxOf(0, start - LOAD_BATCH)
                    delay(BATCH_EMIT_DELAY_MS)
                }
            }
        }


    companion object {
        const val LOAD_BATCH = 40

        const val BATCH_EMIT_DELAY_MS = 16L

        const val STREAM_FLUSH_SLOW_MS = 64L
        const val STREAM_FLUSH_MS = 48L
        const val STREAM_FLUSH_FAST_MS = 32L

        const val STREAM_FLUSH_BUSY_CHARS = 160
        const val STREAM_FLUSH_BULK_CHARS = 600

        const val LIVE_OUTPUT_MAX_LINES = 60
        const val LIVE_OUTPUT_MAX_CHARS = 8_000

        const val SUB_AGENT_TEXT_CAP = 12_000

        const val PERSIST_INTERVAL_MS = 1_500L

        const val COMPRESS_DELAY_MS = 1_000L

        const val COMPRESS_DONE_HIDE_MS = 10_000L

        const val MAX_HISTORY = 50

        const val COMPRESS_SUMMARY_MAX_CHARS = 4000

        const val TOOL_ARGS_SNIPPET_CHARS = 200

        const val TOOL_RESULT_SNIPPET_CHARS = 500

        const val TOOL_LINES_BUDGET_CHARS = 2000

        val HIDDEN_TOOL_NAMES = setOf("ask_user", "delegate_task")

        val MEDIA_TOOL_NAMES = setOf("generate_image", "edit_image", "generate_video", "generate_speech")

        const val SCREEN_SKILL_INJECT_LIMIT = 12

        val DOWNLOAD_TOOL_NAMES = setOf("novel_download")

        const val ERROR_CONTENT_PREFIX = "出错："
    }
}
