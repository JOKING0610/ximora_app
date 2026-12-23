package com.joking.jstudio_app.ui

import android.app.Application
import com.joking.jstudio_app.R
import com.joking.jstudio_app.agent.ContextCompressor
import com.joking.jstudio_app.agent.SummaryOutcome
import com.joking.jstudio_app.data.MessageEntity
import com.joking.jstudio_app.data.ModelConfig
import com.joking.jstudio_app.data.SessionRepository
import com.joking.jstudio_app.data.SettingsStore
import com.joking.jstudio_app.util.FileLogger
import com.joking.jstudio_app.util.TraceRecorder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CompressionStatus(
    val phase: ContextCompressionPhase,
    val message: String? = null,
    val beforeTokens: Int = 0,
    val afterTokens: Int = 0,
    val compressedCount: Int = 0,
)

class CompressionCoordinator(
    private val app: Application,
    private val scope: CoroutineScope,
) {
    private val repo = SessionRepository.getInstance(app.applicationContext)

    private val _compressionBySession = MutableStateFlow<Map<String, CompressionStatus>>(emptyMap())
    val compressionBySession: StateFlow<Map<String, CompressionStatus>> = _compressionBySession.asStateFlow()

    private val compressing = mutableSetOf<String>()

    private sealed interface CompressionOutcome {
        data object Skipped : CompressionOutcome
        data class Success(
            val beforeTokens: Int,
            val afterTokens: Int,
            val compressedCount: Int,
            val summaryChars: Int,
        ) : CompressionOutcome
        data class Failure(val reason: String) : CompressionOutcome
    }

    companion object {
        private const val COMPRESS_DELAY_MS = 1_000L
        private const val COMPRESS_DONE_HIDE_MS = 10_000L
        private const val COMPRESS_SUMMARY_MAX_CHARS = 4000
        private const val TOOL_ARGS_SNIPPET_CHARS = 200
        private const val TOOL_RESULT_SNIPPET_CHARS = 500
        private const val TOOL_LINES_BUDGET_CHARS = 2000
        private val HIDDEN_TOOL_NAMES = setOf("ask_user")
        private const val ERROR_CONTENT_PREFIX = "出错："

        private const val MIN_REDUCTION_RATIO = 0.95
    }

    fun maybeCompressContextAsync(sessionId: String, model: ModelConfig, trace: TraceRecorder? = null) {
        scope.launch {
            delay(COMPRESS_DELAY_MS)
            when (val outcome = compress(sessionId, model, force = false)) {
                CompressionOutcome.Skipped -> Unit
                is CompressionOutcome.Failure -> {
                    FileLogger.logError("compress", "上下文压缩失败：${outcome.reason}")
                    trace?.event("compress", ok = false, detail = outcome.reason)
                    showTerminalStatus(
                        sessionId,
                        CompressionStatus(ContextCompressionPhase.FAILED, message = outcome.reason),
                    )
                }
                is CompressionOutcome.Success -> trace?.event(
                    "compress",
                    chars = outcome.summaryChars,
                    detail = "压缩完成：${outcome.beforeTokens} → ${outcome.afterTokens} tokens，" +
                        "${outcome.compressedCount} 条",
                )
            }
            trace?.flush()
        }
    }

    fun compressNowAsync(sessionId: String, model: ModelConfig, onMessage: (String) -> Unit) {
        scope.launch {
            when (val outcome = compress(sessionId, model, force = true)) {
                CompressionOutcome.Skipped -> onMessage(app.getString(R.string.chat_compress_no_history))
                is CompressionOutcome.Failure -> {
                    if (outcome.reason != app.getString(R.string.chat_compress_in_progress)) {
                        showTerminalStatus(
                            sessionId,
                            CompressionStatus(ContextCompressionPhase.FAILED, message = outcome.reason),
                        )
                    }
                    onMessage(outcome.reason)
                }
                is CompressionOutcome.Success -> Unit
            }
        }
    }

    private suspend fun compress(
        sessionId: String,
        model: ModelConfig,
        force: Boolean,
    ): CompressionOutcome {
        if (sessionId in compressing) {
            return if (force) {
                CompressionOutcome.Failure(app.getString(R.string.chat_compress_in_progress))
            } else {
                CompressionOutcome.Skipped
            }
        }
        compressing.add(sessionId)
        try {
            val entities = repo.loadMessages(sessionId)
            val (used, localUsed, estimated) = withContext(Dispatchers.Default) {
                val local = ContextTokens.usedTokens(entities)
                val (real, isEstimated) = ContextTokens.realUsedTokens(entities)
                Triple(real, local, isEstimated)
            }
            val overhead = if (estimated) 0 else (used - localUsed).coerceAtLeast(0)
            val thresholdPercent = SettingsStore.getSettings(app.applicationContext)
                .compressThresholdPercent
                .coerceIn(SettingsStore.COMPRESSION_THRESHOLD_MIN, SettingsStore.COMPRESSION_THRESHOLD_MAX)
            val threshold = model.effectiveContextLength.toLong().coerceAtLeast(1) * thresholdPercent / 100
            if (!force && used < threshold) return CompressionOutcome.Skipped

            val summaryIndex = entities.indexOfLast { it.role == SessionRepository.SUMMARY_ROLE }
            val previousSummary = entities.getOrNull(summaryIndex)
            val convo = entities.drop(summaryIndex + 1)
                .filter { it.role == "user" || it.role == "assistant" }

            var splitIndex = convo.indexOfLast { it.role == "assistant" }
            if (splitIndex > 0 && convo[splitIndex - 1].role == "user") splitIndex--
            if (splitIndex <= 0) return CompressionOutcome.Skipped

            _compressionBySession.update {
                it + (sessionId to CompressionStatus(ContextCompressionPhase.COMPRESSING))
            }
            val toCompress = convo.subList(0, splitIndex)

            val transcript = withContext(Dispatchers.Default) {
                toCompress
                    .filter { !(it.role == "assistant" && it.content.startsWith(ERROR_CONTENT_PREFIX)) }
                    .flatMap { msg ->
                        val atts = decodeAttachments(msg.attachments)
                        val note = if (atts.isEmpty()) "" else "（发送了附件：${atts.joinToString("、") { it.name }}）"
                        buildList {
                            add((if (msg.role == "user") "用户" else "助手") + note + "：" + msg.content)
                            var toolChars = 0
                            for (tc in parseStoredToolCalls(msg.toolCalls)) {
                                if (tc.name in HIDDEN_TOOL_NAMES || tc.result.isNullOrBlank()) continue
                                val line = "[助手调用工具 ${tc.name}] 参数：${tc.arguments.take(TOOL_ARGS_SNIPPET_CHARS)} " +
                                    "结果：${tc.result!!.take(TOOL_RESULT_SNIPPET_CHARS)}"
                                if (toolChars + line.length > TOOL_LINES_BUDGET_CHARS) break
                                toolChars += line.length
                                add(line)
                            }
                        }
                    }
            }

            val summary = when (val summarized =
                ContextCompressor.summarize(model, previousSummary?.content, transcript)) {
                is SummaryOutcome.Failure -> return CompressionOutcome.Failure(summarized.reason)
                is SummaryOutcome.Success -> summarized.text.take(COMPRESS_SUMMARY_MAX_CHARS)
            }

            val afterTokens = withContext(Dispatchers.Default) {
                overhead + ContextTokens.PER_MESSAGE_TOKENS + ContextTokens.textTokens(summary) +
                    convo.subList(splitIndex, convo.size).sumOf { ContextTokens.messageTokens(it) }
            }
            if (afterTokens >= used * MIN_REDUCTION_RATIO) {
                return CompressionOutcome.Failure(
                    "摘要未明显减少上下文占用（$used → $afterTokens tokens）",
                )
            }

            val meta = CompressionMeta(
                compressedCount = toCompress.size,
                beforeTokens = used,
                afterTokens = afterTokens,
                trigger = if (force) "manual" else "auto",
                createdAt = System.currentTimeMillis(),
            )
            val markerAt = (toCompress.last().createdAt + convo[splitIndex].createdAt) / 2
            repo.addSummaryMessage(sessionId, summary, markerAt, encodeCompressionMeta(meta))
            if (previousSummary != null) {
                try {
                    repo.deleteMessage(previousSummary.id)
                    FileLogger.log("compress", "旧摘要已被新摘要替换：会话=$sessionId")
                } catch (e: Exception) {
                    FileLogger.logError("compress", "删除旧摘要失败（新摘要已写入）：会话=$sessionId", e)
                }
            }
            FileLogger.log(
                "compress",
                "上下文压缩完成：会话=$sessionId 压缩消息=${toCompress.size} 条 摘要=${summary.length} 字 " +
                    "压缩前=$used token 压缩后=$afterTokens token 触发=${if (force) "手动" else "自动"}",
            )
            showTerminalStatus(
                sessionId,
                CompressionStatus(
                    phase = ContextCompressionPhase.DONE,
                    beforeTokens = used,
                    afterTokens = afterTokens,
                    compressedCount = toCompress.size,
                ),
            )
            return CompressionOutcome.Success(
                beforeTokens = used,
                afterTokens = afterTokens,
                compressedCount = toCompress.size,
                summaryChars = summary.length,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return CompressionOutcome.Failure(e.message ?: e::class.java.simpleName)
        } finally {
            compressing.remove(sessionId)
            _compressionBySession.update {
                if (it[sessionId]?.phase == ContextCompressionPhase.COMPRESSING) it - sessionId else it
            }
        }
    }

    private fun showTerminalStatus(sessionId: String, status: CompressionStatus) {
        _compressionBySession.update { it + (sessionId to status) }
        scope.launch {
            delay(COMPRESS_DONE_HIDE_MS)
            _compressionBySession.update {
                if (it[sessionId] == status) it - sessionId else it
            }
        }
    }

    private fun parseStoredToolCalls(raw: String?): List<StoredToolCall> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            kotlinx.serialization.json.Json.decodeFromString<List<StoredToolCall>>(raw)
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun clearCompressionState(sessionId: String) {
        compressing.remove(sessionId)
        _compressionBySession.update { it - sessionId }
    }
}
