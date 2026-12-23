package com.joking.jstudio_app.bridge

import android.app.Application
import android.os.Handler
import android.os.Looper
import androidx.annotation.Keep
import com.joking.jstudio_app.R
import com.joking.jstudio_app.agent.MemoryExtractor
import com.joking.jstudio_app.agent.ToolResultInfo
import com.joking.jstudio_app.builder.BuilderViewModel
import com.joking.jstudio_app.data.AppSettings
import com.joking.jstudio_app.data.MemoryEntity
import com.joking.jstudio_app.data.MemoryRepository
import com.joking.jstudio_app.data.SessionEntity
import com.joking.jstudio_app.data.SessionRepository
import com.joking.jstudio_app.data.SettingsStore
import com.joking.jstudio_app.data.SchedulePresets
import com.joking.jstudio_app.data.TaskEntity
import com.joking.jstudio_app.data.TaskRepository
import com.joking.jstudio_app.data.TaskSchedule
import com.joking.jstudio_app.data.TaskScheduleCodec
import com.joking.jstudio_app.util.DownloadSaver
import com.joking.jstudio_app.ui.ChatItem
import com.joking.jstudio_app.ui.Attachment
import com.joking.jstudio_app.ui.ChatViewModel
import com.joking.jstudio_app.ui.ReplySegment
import com.joking.jstudio_app.ui.TaskViewModel
import com.joking.jstudio_app.util.FileLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.encodeToString
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

@Keep
object NodeWebBridge {

    private const val TAG = "NodeWebBridge"
    private const val CHANNEL_RPC = "rpc"
    private const val CHANNEL_CONTROL = "control"
    const val WEB_PORT = 3000
    const val WEB_URL = "http://127.0.0.1:$WEB_PORT"

    const val SERVICE_ENABLED = true

    private external fun nativeInit(bridge: NodeWebBridge)
    external fun startNodeWithArguments(arguments: Array<String>): Int
    external fun sendCustomMessage(message: String, channel: String)

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var nodeStarted = false
    private val started = AtomicBoolean(false)
    private val pushScheduled = AtomicBoolean(false)
    private val seq = AtomicLong(0)

    private lateinit var app: Application
    private var chatVm: ChatViewModel? = null
    private var taskVm: TaskViewModel? = null
    private var builderVm: BuilderViewModel? = null

    private val pendingControl = ConcurrentHashMap<String, kotlinx.coroutines.CompletableDeferred<JsonObject>>()

    @Volatile
    private var lastServerStatus: JsonObject? = null


    fun attachViewModels(application: Application, chat: ChatViewModel, task: TaskViewModel, builder: BuilderViewModel) {
        if (!SERVICE_ENABLED) return
        app = application
        chatVm = chat
        taskVm = task
        builderVm = builder
        if (started.compareAndSet(false, true)) observeState()
        autoStartIfUsable(application)
    }

    private val autoStartDone = AtomicBoolean(false)

    private fun autoStartIfUsable(application: Application) {
        if (!autoStartDone.compareAndSet(false, true)) return
        if (!NodeRuntimeManager.isUsable(application)) {
            FileLogger.log("node", "网页服务自动启用跳过：未导入 Node.js 运行包")
            return
        }
        scope.launch {
            runCatching { ensureNodeReady() }
                .onSuccess { ok ->
                    if (ok) FileLogger.log("node", "网页服务已随应用自动启动（$WEB_URL）")
                    else FileLogger.log("node", "网页服务自动启动未就绪（等待超时），可经 start_web_service 重试")
                }
                .onFailure { FileLogger.logError("node", "网页服务自动启动失败", it) }
        }
    }

    suspend fun ensureNodeReady(timeoutMs: Long = 30_000): Boolean {
        if (!SERVICE_ENABLED) return false
        if (!nodeStarted) {
            val libDir = NodeRuntimeManager.libDir(app)
            val projectDir = NodeRuntimeManager.projectDir(app)
            if (libDir == null || projectDir == null) {
                FileLogger.log("node", "未导入 Node.js 运行包，无法启动网页服务")
                return false
            }
            val bootT0 = android.os.SystemClock.elapsedRealtime()
            Thread({
                try {
                    val jniT0 = android.os.SystemClock.elapsedRealtime()
                    for (lib in NodeRuntimeManager.RUNTIME_LIBS) {
                        System.load(File(libDir, lib).absolutePath)
                    }
                    nativeInit(this)
                    FileLogger.log("node", "JNI 库加载完成 ${android.os.SystemClock.elapsedRealtime() - jniT0}ms")
                    val mainJs = File(projectDir, "main.js").absolutePath
                    nodeStarted = true
                    FileLogger.log(
                        "node",
                        "启动耗时打点：至 Node 启动 ${android.os.SystemClock.elapsedRealtime() - bootT0}ms：$mainJs",
                    )
                    android.util.Log.i(TAG, "starting node: $mainJs")
                    startNodeWithArguments(arrayOf("node", mainJs))
                } catch (e: Throwable) {
                    nodeStarted = false
                    FileLogger.logError("node", "Node.js 启动失败：${e.message}", e)
                    android.util.Log.e(TAG, "node start failed", e)
                }
            }, "node-main").start()
        }
        return waitUntilReady(timeoutMs)
    }

    suspend fun waitUntilReady(timeoutMs: Long = 60_000): Boolean = withContext(Dispatchers.IO) {
        val deadline = System.currentTimeMillis() + timeoutMs
        val t0 = System.currentTimeMillis()
        var sawNodeStarted = false
        while (System.currentTimeMillis() < deadline) {
            if (nodeStarted) sawNodeStarted = true
            if (sawNodeStarted) {
                try {
                    Socket().use { s ->
                        s.connect(InetSocketAddress("127.0.0.1", WEB_PORT), 500)
                        FileLogger.log("node", "HTTP 服务就绪，等待总耗时 ${System.currentTimeMillis() - t0}ms")
                        return@withContext true
                    }
                } catch (e: Exception) {
                    delay(50)
                }
            } else {
                delay(50)
            }
        }
        false
    }


    @Keep
    @JvmStatic
    fun onNodeMessage(channel: String, message: String) {
        scope.launch {
            try {
                when (channel) {
                    CHANNEL_RPC -> {
                        val frame = runCatching { json.parseToJsonElement(message).jsonObject }.getOrNull()
                        val id = frame?.get("id")?.jsonPrimitive?.contentOrNullSafe()
                        if (frame != null && id != null && frame["method"] == null) {
                            pendingControl.remove(id)?.complete(frame)
                        } else {
                            handleRpc(message)
                        }
                    }
                    "log" -> FileLogger.log("node", message)
                    else -> {
                        val frame = runCatching { json.parseToJsonElement(message).jsonObject }.getOrNull()
                        val id = frame?.get("id")?.jsonPrimitive?.contentOrNullSafe()
                        if (id != null) pendingControl.remove(id)?.complete(frame)
                    }
                }
            } catch (e: Exception) {
                FileLogger.logError(TAG, "处理 Node 消息失败：${e.message}", e)
            }
        }
    }


    private suspend fun handleRpc(raw: String) {
        val frame = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
        if (frame == null) {
            FileLogger.log("bridge", "RPC 帧无法解析：${raw.take(160)}")
            return
        }
        val id = frame["id"]?.jsonPrimitive?.contentOrNullSafe()
        val method = frame["method"]?.jsonPrimitive?.contentOrNullSafe()
        if (method == null) {
            FileLogger.log("bridge", "RPC 帧缺 method：${raw.take(160)}")
            return
        }
        FileLogger.log("bridge", "RPC→ $method")
        val params = frame["params"]?.jsonObject ?: buildJsonObject {}
        val result: JsonElement = try {
            dispatch(method, params)
        } catch (e: Exception) {
            FileLogger.logError(TAG, "RPC $method 失败：${e.message}", e)
            buildJsonObject {
                put("error", buildJsonObject { put("message", e.message ?: e.javaClass.simpleName) })
            }
        }
        val reply = buildJsonObject {
            id?.let { put("id", it) }
            put("result", result)
        }
        sendCustomMessage(reply.toString(), CHANNEL_RPC)
    }

    private suspend fun dispatch(method: String, p: JsonObject): JsonElement = when (method) {
        "session.list" -> buildJsonObject { put("sessions", sessionsJson()) }
        "session.create" -> { chatVm?.openOrCreateEmptySession(); buildJsonObject { put("ok", true) } }
        "session.select" -> { p.str("id")?.let { chatVm?.selectSession(it) }; buildJsonObject { put("ok", true) } }
        "session.rename" -> {
            val id = p.str("id"); val title = p.str("title")
            if (id != null && title != null) chatVm?.renameSession(id, title)
            buildJsonObject { put("ok", true) }
        }
        "session.delete" -> { p.str("id")?.let { chatVm?.deleteSession(it) }; buildJsonObject { put("ok", true) } }
        "session.deleteMany" -> {
            val ids = (p["ids"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNullSafe() } ?: emptyList()
            chatVm?.deleteSessions(ids)
            buildJsonObject { put("ok", true) }
        }

        "chat.send" -> {
            val text = p.str("text")
            val atts = (p["attachments"] as? JsonArray)?.mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                val name = o.str("name") ?: return@mapNotNull null
                Attachment(
                    id = UUID.randomUUID().toString(),
                    kind = o.str("kind") ?: "image",
                    name = name,
                    mime = o.str("mime") ?: "application/octet-stream",
                    dataUrl = o.str("dataUrl") ?: "",
                    size = (o["size"] as? JsonPrimitive)?.content?.toLongOrNull() ?: 0L,
                    textPreview = o.str("textPreview"),
                )
            } ?: emptyList()
            if (text != null) chatVm?.send(text, atts)
            buildJsonObject { put("ok", true) }
        }
        "chat.stop" -> { chatVm?.stop(); buildJsonObject { put("ok", true) } }
        "chat.regenerate" -> { chatVm?.regenerateLastAssistant(); buildJsonObject { put("ok", true) } }
        "chat.editResend" -> {
            val mid = p.str("messageId"); val text = p.str("text")
            if (mid != null && text != null) chatVm?.editAndResend(mid, text, emptyList())
            buildJsonObject { put("ok", true) }
        }
        "chat.answerAsk" -> {
            val sid = p.str("sessionId"); val answer = p.str("answer")
            if (sid != null && answer != null) chatVm?.answerAsk(sid, answer)
            buildJsonObject { put("ok", true) }
        }
        "chat.draft" -> {
            val sid = p.str("sessionId"); val text = p.str("text")
            if (sid != null) chatVm?.setInputDraft(sid, text ?: "")
            buildJsonObject { put("ok", true) }
        }
        "chat.saveAsTask" -> { p.str("content")?.let { chatVm?.saveMessageAsTask(it) }; buildJsonObject { put("ok", true) } }
        "chat.clearError" -> { chatVm?.clearError(); buildJsonObject { put("ok", true) } }

        "settings.get" -> settingsJson(runCatching { SettingsStore.getSettings(app) }.getOrNull() ?: AppSettings())
        "settings.update" -> {
            val key = p.str("key") ?: return buildJsonObject { put("ok", false) }
            val value = p["value"] as? JsonPrimitive
            applySetting(key, value)
            buildJsonObject { put("ok", true) }
        }

        "tasks.list" -> buildJsonObject { put("tasks", tasksJson(taskVm?.tasks?.value ?: emptyList())) }
        "tasks.create" -> {
            val prompt = p.str("prompt") ?: p.str("goal") ?: ""
            taskVm?.create(p.str("title") ?: "", prompt, taskScheduleFrom(p))
            buildJsonObject { put("ok", true) }
        }
        "tasks.update" -> {
            val id = p.str("id")
            val task = id?.let { taskId -> taskVm?.tasks?.value?.firstOrNull { it.id == taskId } }
            if (task != null) {
                taskVm?.update(
                    task = task,
                    title = p.str("title") ?: task.title,
                    prompt = p.str("prompt") ?: p.str("goal") ?: task.prompt,
                    schedule = if (p["kind"] != null || p["cron"] != null || p["at"] != null) {
                        taskScheduleFrom(p)
                    } else {
                        TaskScheduleCodec.decode(task.schedule)
                    },
                )
            }
            buildJsonObject { put("ok", task != null) }
        }
        "tasks.enabled" -> {
            val id = p.str("id")
            val enabled = (p["enabled"] as? JsonPrimitive)?.content == "true"
            if (id != null) taskVm?.setEnabled(id, enabled)
            buildJsonObject { put("ok", true) }
        }
        "tasks.run" -> { p.str("id")?.let { taskVm?.runNow(it) }; buildJsonObject { put("ok", true) } }
        "tasks.delete" -> { p.str("id")?.let { taskVm?.delete(it) }; buildJsonObject { put("ok", true) } }

        "memory.list" -> {
            val repo = MemoryRepository.getInstance(app)
            buildJsonObject {
                put("memories", buildJsonArray { repo.loadAll().forEach { add(memoryJson(it)) } })
                repo.loadSummary()?.let {
                    put("summary", buildJsonObject {
                        put("content", it.content)
                        put("updatedAt", it.updatedAt)
                    })
                }
            }
        }
        "memory.update" -> {
            val id = p.str("id"); val content = p.str("content")
            if (id != null && content != null) MemoryRepository.getInstance(app).update(id, content)
            buildJsonObject { put("ok", true) }
        }
        "memory.delete" -> { p.str("id")?.let { MemoryRepository.getInstance(app).delete(it) }; buildJsonObject { put("ok", true) } }
        "memory.clear" -> { MemoryRepository.getInstance(app).clear(); buildJsonObject { put("ok", true) } }
        "memory.consolidate" -> {
            val repo = MemoryRepository.getInstance(app)
            val s = runCatching { SettingsStore.getSettings(app) }.getOrNull() ?: AppSettings()
            val modelConfig = com.joking.jstudio_app.data.resolveActiveChatConfig(s.selectedModelId)
            val res = modelConfig?.let {
                MemoryExtractor.consolidate(it, s.summaryMaxChars, repo)
            }
            buildJsonObject {
                when (res) {
                    null -> put("status", "failed")
                    is MemoryExtractor.ConsolidateResult.NothingToConsolidate -> put("status", "nothing")
                    is MemoryExtractor.ConsolidateResult.Failed -> put("status", "failed")
                    is MemoryExtractor.ConsolidateResult.Done -> { put("status", "done"); put("deleted", res.deleted) }
                }
            }
        }
        "memory.editSummary" -> {
            val content = p.str("content") ?: return buildJsonObject { put("ok", false) }
            val s = runCatching { SettingsStore.getSettings(app) }.getOrNull() ?: AppSettings()
            val ok = MemoryRepository.getInstance(app).editSummary(content, maxChars = s.summaryMaxChars)
            buildJsonObject { put("ok", ok) }
        }

        "builder.state" -> builderStateJson()
        "builder.refreshToolchain" -> { builderVm?.refreshToolchain(); buildJsonObject { put("ok", true) } }
        "builder.installToolchain" -> { builderVm?.installToolchain(); buildJsonObject { put("ok", true) } }
        "builder.deleteToolchain" -> { builderVm?.deleteToolchain(); buildJsonObject { put("ok", true) } }
        "builder.clearNotice" -> { builderVm?.clearNotice(); buildJsonObject { put("ok", true) } }

        "logs.read" -> buildJsonObject {
            put("text", FileLogger.readLog())
            put("path", FileLogger.logFilePath())
        }
        "logs.clear" -> { FileLogger.clear(); buildJsonObject { put("ok", true) } }
        "logs.export" -> {
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val bytes = FileLogger.readLog().toByteArray(Charsets.UTF_8)
            val path = DownloadSaver.save(app, "app_log_$ts.txt", bytes, "text/plain")
            buildJsonObject { put("path", path ?: "") }
        }

        "state.get" -> chatSnapshot()

        "app.openUrl" -> {
            val url = p.str("url") ?: ""
            if (url.startsWith("http://") || url.startsWith("https://")) {
                runCatching {
                    app.startActivity(
                        android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            }
            buildJsonObject { put("ok", true) }
        }

        "server.status", "server.start", "server.stop" -> controlServer(method)
        "server.serveDir" -> {
            val dir = p.str("dir") ?: return buildJsonObject { put("error", "dir required") }
            val name = p.str("name") ?: "app"
            controlServer("server.serveDir", buildJsonObject {
                put("dir", dir)
                put("name", name)
            })
        }

        else -> buildJsonObject { put("error", "unknown method: $method") }
    }

    private val controlHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .build()
    }

    private suspend fun controlServer(method: String, params: JsonObject = buildJsonObject {}): JsonElement {
        val httpReply: JsonObject? = try {
            val body = json.encodeToString(
                kotlinx.serialization.json.JsonObject.serializer(),
                buildJsonObject {
                    put("method", JsonPrimitive(method))
                    put("params", params)
                },
            ).toRequestBody("application/json; charset=utf-8".toMediaType())
            controlHttpClient.newCall(Request.Builder().url("$WEB_URL/__control").post(body).build()).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()?.let { t ->
                    runCatching { json.parseToJsonElement(t).jsonObject }.getOrNull()
                }
            }
        } catch (e: Exception) {
            null
        }
        if (httpReply != null) return httpReply
        val id = "ctl-${seq.incrementAndGet()}"
        val deferred = kotlinx.coroutines.CompletableDeferred<JsonObject>()
        pendingControl[id] = deferred
        val frame = buildJsonObject {
            put("id", id)
            put("method", method)
            put("params", params)
        }
        sendCustomMessage(frame.toString(), CHANNEL_CONTROL)
        val reply = withTimeoutOrNull(5_000) { deferred.await() }
        pendingControl.remove(id)
        return reply ?: buildJsonObject { put("error", "node control timeout") }
    }

    suspend fun controlWebServer(action: String, dir: String? = null, name: String? = null): String {
        val method = when (action) {
            "start" -> "server.start"
            "stop" -> "server.stop"
            "serveDir" -> "server.serveDir"
            else -> "server.status"
        }
        val params = if (method == "server.serveDir") {
            buildJsonObject {
                put("dir", dir ?: "")
                put("name", name ?: "app")
            }
        } else buildJsonObject {}
        val reply = controlServer(method, params)
        return reply.toString()
    }


    private suspend fun applySetting(key: String, v: JsonPrimitive?) {
        if (v == null) return
        val c = app
        fun s() = v.content
        fun b() = v.content == "true"
        fun i() = v.content.toIntOrNull() ?: 0
        fun f() = v.content.toFloatOrNull() ?: 0f
        when (key) {
            "theme" -> SettingsStore.setTheme(c, s())
            "uiStyle" -> SettingsStore.setUiStyle(c, s())
            "language" -> SettingsStore.setLanguage(c, s())
            "customThemeColor" -> SettingsStore.setCustomThemeColor(c, s())
            "cornerRadius" -> SettingsStore.setCornerRadius(c, i())
            "borderWidth" -> SettingsStore.setBorderWidth(c, i())
            "uiAnimations" -> SettingsStore.setUiAnimations(c, s())
            "dynamicColorEnabled" -> SettingsStore.setDynamicColorEnabled(c, b())
            "userBubbleColor" -> SettingsStore.setUserBubbleColor(c, s())
            "assistantBubbleColor" -> SettingsStore.setAssistantBubbleColor(c, s())
            "errorBubbleColor" -> SettingsStore.setErrorBubbleColor(c, s())
            "fontColor" -> SettingsStore.setFontColor(c, s())
            "dynamicFontColor" -> SettingsStore.setDynamicFontColor(c, b())
            "thinking" -> SettingsStore.setThinking(c, b())
            "thinkingStrength" -> SettingsStore.setThinkingStrength(c, s())
            "temperature" -> SettingsStore.setTemperature(c, f())
            "maxSteps" -> SettingsStore.setMaxSteps(c, i())
            "memoryEnabled" -> SettingsStore.setMemoryEnabled(c, b())
            "summaryMaxChars" -> SettingsStore.setSummaryMaxChars(c, i())
            "openLastSession" -> SettingsStore.setOpenLastSession(c, b())
            "showThinking" -> SettingsStore.setShowThinking(c, b())
            "showTools" -> SettingsStore.setShowTools(c, b())
            "welcomeEnabled" -> SettingsStore.setWelcomeEnabled(c, b())
            "chatFontScale" -> SettingsStore.setChatFontScale(c, f())
            "chatFont" -> SettingsStore.setChatFont(c, s())
            "chatLineHeight" -> SettingsStore.setChatLineHeight(c, f())
            "downloadPath" -> SettingsStore.setDownloadPath(c, s())
            "useOpenWith" -> SettingsStore.setUseOpenWith(c, b())
            "customPrompt" -> SettingsStore.setCustomPrompt(c, s())
            "compressThresholdPercent" -> SettingsStore.setCompressThresholdPercent(c, i())
            "redactEnabled" -> SettingsStore.setRedactEnabled(c, b())
            "accessMode" -> SettingsStore.setAccessMode(c, s())
            "alwaysAllowScreenActions" -> SettingsStore.setAlwaysAllowScreenActions(c, b())
            "builderLanguage" -> SettingsStore.setBuilderLanguage(c, s())
            "toolchainUrl" -> SettingsStore.setToolchainUrl(c, s())
            "nodeRuntimeUrl" -> SettingsStore.setNodeRuntimeUrl(c, s())
            "builderAutoFixLimit" -> SettingsStore.setBuilderAutoFixLimit(c, i())
            "installMode" -> SettingsStore.setInstallMode(c, s())
            "apkExportPath" -> SettingsStore.setApkExportPath(c, s())
        }
    }


    private fun observeState() {
        val vm = chatVm ?: return
        scope.launch { vm.messages.collect { schedulePush() } }
        scope.launch { vm.sessions.collect { schedulePush() } }
        scope.launch { vm.currentSessionId.collect { schedulePush() } }
        scope.launch { vm.isStreamingCurrent.collect { schedulePush() } }
        scope.launch { vm.contextUsage.collect { schedulePush() } }
        scope.launch { vm.askRequests.collect { schedulePush() } }
        scope.launch { vm.errorMessage.collect { schedulePush() } }
        scope.launch { vm.streamingSessions.collect { schedulePush() } }
        scope.launch { vm.settings.collect { schedulePush() } }
        scope.launch { vm.compressionBySession.collect { schedulePush() } }
        taskVm?.let { tvm ->
            scope.launch { tvm.tasks.collect { pushEvent("tasks", buildJsonObject { put("tasks", tasksJson(it)) }) } }
            scope.launch { tvm.notice.collect { n -> if (n != null) pushEvent("taskNotice", buildJsonObject { put("notice", n) }) } }
        }
        val memRepo = MemoryRepository.getInstance(app)
        scope.launch { memRepo.memories.collect { list ->
            pushEvent("memories", buildJsonArray { list.forEach { add(memoryJson(it)) } }.let { buildJsonObject { put("memories", it) } })
        } }
        builderVm?.let { bvm ->
            scope.launch { bvm.state.collect { pushEvent("builder", builderStateJson()) } }
        }
    }

    private fun schedulePush() {
        if (!nodeStarted) return
        if (pushScheduled.compareAndSet(false, true)) {
            mainHandler.postDelayed({
                pushScheduled.set(false)
                pushChatState()
            }, 120)
        }
    }

    private fun pushChatState() {
        if (chatVm == null) return
        pushEvent("state", chatSnapshot())
    }

    private fun chatSnapshot(): JsonObject {
        val vm = chatVm ?: return buildJsonObject {}
        return buildJsonObject {
            put("currentSessionId", vm.currentSessionId.value ?: "")
            put("sessions", sessionsJson())
            put("messages", buildJsonArray {
                vm.messages.value
                    .filter { it.role != SessionRepository.SUMMARY_ROLE }
                    .forEach { add(chatItemJson(it)) }
            })
            put("streaming", vm.isStreamingCurrent.value)
            put("streamingSessions", buildJsonArray { vm.streamingSessions.value.forEach { add(JsonPrimitive(it)) } })
            put("contextUsage", buildJsonObject {
                put("used", vm.contextUsage.value.used)
                put("total", vm.contextUsage.value.total)
            })
            put(
                "compression",
                vm.currentSessionId.value?.let { vm.compressionBySession.value[it]?.phase?.name } ?: "",
            )
            put(
                "compressionMessage",
                vm.currentSessionId.value?.let { vm.compressionBySession.value[it]?.message } ?: "",
            )
            put("ask", buildJsonObject {
                vm.askRequests.value.forEach { (sid, req) ->
                    put(sid, buildJsonObject {
                        put("question", req.questions.firstOrNull()?.question ?: "")
                        put("questions", buildJsonArray {
                            req.questions.forEach { aq ->
                                add(
                                    buildJsonObject {
                                        put("question", aq.question)
                                        put("options", buildJsonArray { aq.options.forEach { add(JsonPrimitive(it)) } })
                                    },
                                )
                            }
                        })
                    })
                }
            })
            put("error", vm.errorMessage.value ?: "")
            put("settings", settingsJson(vm.settings.value))
        }
    }

    private fun pushEvent(event: String, payload: JsonElement) {
        if (!nodeStarted) return
        val frame = buildJsonObject {
            put("event", event)
            put("payload", payload)
        }
        runCatching { sendCustomMessage(frame.toString(), CHANNEL_RPC) }
    }


    private fun sessionsJson() = buildJsonArray {
        (chatVm?.sessions?.value ?: emptyList()).forEach { s: SessionEntity ->
            add(buildJsonObject {
                put("id", s.id)
                put("title", s.title)
                put("createdAt", s.createdAt)
                put("updatedAt", s.updatedAt)
            })
        }
    }

    private fun chatItemJson(item: ChatItem) = buildJsonObject {
        put("id", item.id)
        put("role", item.role)
        put("content", item.content)
        put("thinking", item.thinking ?: "")
        put("isStreaming", item.isStreaming)
        put("createdAt", item.createdAt)
        put("toolCalls", buildJsonArray {
            item.toolCalls.forEach { tc ->
                add(buildJsonObject {
                    put("id", tc.id)
                    put("name", tc.name)
                    put("arguments", tc.arguments)
                })
            }
        })
        put("toolResults", buildJsonArray {
            item.toolResults.forEach { tr: ToolResultInfo ->
                add(buildJsonObject {
                    put("toolCallId", tr.toolCallId)
                    put("toolName", tr.toolName)
                    put("result", tr.result)
                    put("durationMs", tr.durationMs)
                    put("ok", tr.ok)
                })
            }
        })
        put("attachments", buildJsonArray {
            item.attachments.forEach { a -> add(buildJsonObject { put("name", a.name) }) }
        })
        put("segments", buildJsonArray {
            item.segments.forEach { seg ->
                add(when (seg) {
                    is ReplySegment.Thinking -> buildJsonObject { put("type", "thinking"); put("content", seg.content) }
                    is ReplySegment.Text -> buildJsonObject { put("type", "text"); put("content", seg.content) }
                    is ReplySegment.ToolGroup -> buildJsonObject {
                        put("type", "tools")
                        put("calls", buildJsonArray {
                            seg.calls.forEach { add(buildJsonObject { put("name", it.name) }) }
                        })
                    }
                    is ReplySegment.Media -> buildJsonObject {
                        put("type", "media")
                        put("count", seg.paths.size)
                    }
                    is ReplySegment.Ask -> buildJsonObject {
                        put("type", "ask")
                        put("question", seg.questions.firstOrNull()?.question ?: "")
                        put(
                            "questions",
                            buildJsonArray {
                                seg.questions.forEach { aq ->
                                    add(
                                        buildJsonObject {
                                            put("question", aq.question)
                                            put("options", buildJsonArray { aq.options.forEach { add(JsonPrimitive(it)) } })
                                        },
                                    )
                                }
                            },
                        )
                        put("answer", seg.answer ?: "")
                    }
                    is ReplySegment.SubAgent -> buildJsonObject {
                        put("type", "subagent")
                        put("name", app.getString(R.string.chat_subagent_default_name))
                        put("task", seg.agent.task)
                        put("phase", seg.agent.phase.name)
                        put("output", seg.agent.output)
                        put(
                            "tools",
                            seg.agent.rounds.flatMap { it.tools }.joinToString("\n"),
                        )
                        put("error", seg.agent.error ?: "")
                    }
                })
            }
        })
    }

    private fun settingsJson(s: AppSettings) = buildJsonObject {
        put("theme", s.theme)
        put("uiStyle", s.uiStyle)
        put("language", s.language)
        put("customThemeColor", s.customThemeColor)
        put("cornerRadius", s.cornerRadius)
        put("borderWidth", s.borderWidth)
        put("uiAnimations", s.uiAnimations)
        put("dynamicColorEnabled", s.dynamicColorEnabled)
        put("userBubbleColor", s.userBubbleColor)
        put("assistantBubbleColor", s.assistantBubbleColor)
        put("errorBubbleColor", s.errorBubbleColor)
        put("fontColor", s.fontColor)
        put("dynamicFontColor", s.dynamicFontColor)
        put("thinking", s.thinking)
        put("thinkingStrength", s.thinkingStrength)
        put("temperature", s.temperature)
        put("maxSteps", s.maxSteps)
        put("memoryEnabled", s.memoryEnabled)
        put("summaryMaxChars", s.summaryMaxChars)
        put("openLastSession", s.openLastSession)
        put("showThinking", s.showThinking)
        put("showTools", s.showTools)
        put("welcomeEnabled", s.welcomeEnabled)
        put("chatFontScale", s.chatFontScale)
        put("chatFont", s.chatFont)
        put("chatLineHeight", s.chatLineHeight)
        put("downloadPath", s.downloadPath)
        put("useOpenWith", s.useOpenWith)
        put("customPrompt", s.customPrompt)
        put("compressThresholdPercent", s.compressThresholdPercent)
        put("redactEnabled", s.redactEnabled)
        put("accessMode", s.accessMode)
        put("alwaysAllowScreenActions", s.alwaysAllowScreenActions)
        put("builderLanguage", s.builderLanguage)
        put("toolchainUrl", s.toolchainUrl)
        put("nodeRuntimeUrl", s.nodeRuntimeUrl)
        put("builderAutoFixLimit", s.builderAutoFixLimit)
        put("installMode", s.installMode)
        put("apkExportPath", s.apkExportPath)
    }

    private fun tasksJson(tasks: List<TaskEntity>) = buildJsonArray {
        tasks.forEach { t ->
            val schedule = TaskScheduleCodec.decode(t.schedule)
            add(buildJsonObject {
                put("id", t.id)
                put("title", t.title)
                put("prompt", t.prompt)
                put("enabled", t.enabled)
                put("scheduleKind", schedule.kind)
                put("cron", schedule.cron)
                put("at", schedule.at)
                put("nextFireAt", t.nextFireAt)
                put("lastFiredAt", t.lastFiredAt)
                put("sessionId", t.sessionId ?: "")
                put("createdAt", t.createdAt)
                put("updatedAt", t.updatedAt)
            })
        }
    }

    private fun taskScheduleFrom(p: JsonObject): TaskSchedule {
        val kind = p.str("kind")?.trim().orEmpty()
        return when (kind) {
            TaskSchedule.KIND_ONCE -> TaskSchedule(
                kind = TaskSchedule.KIND_ONCE,
                at = p.long("at") ?: 0,
            )
            TaskSchedule.KIND_CRON -> {
                val cron = p.str("cron")?.trim().orEmpty()
                TaskSchedule(
                    kind = TaskSchedule.KIND_CRON,
                    cron = cron,
                    preset = SchedulePresets.fromCron(cron),
                )
            }
            else -> TaskSchedule()
        }
    }

    private fun memoryJson(m: MemoryEntity) = buildJsonObject {
        put("id", m.id)
        put("content", m.content)
        put("createdAt", m.createdAt)
        put("updatedAt", m.updatedAt)
    }

    private fun builderStateJson(): JsonObject {
        val state = builderVm?.state?.value
        return buildJsonObject {
            if (state == null) {
                put("ready", false)
                return@buildJsonObject
            }
            put("ready", true)
            put("toolchainState", state.toolchain.state.name)
            put("toolchainMessage", state.toolchain.message ?: "")
            put("toolchainProgress", state.toolchainProgress ?: -1)
            put("toolchainBusy", state.toolchainBusy)
            put("notice", state.notice ?: "")
        }
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNullSafe()

    private fun JsonObject.long(key: String): Long? = str(key)?.toLongOrNull()

    private fun JsonPrimitive.contentOrNullSafe(): String? =
        if (this is kotlinx.serialization.json.JsonNull) null else content

    fun shutdown() {
        scope.cancel()
    }
}
