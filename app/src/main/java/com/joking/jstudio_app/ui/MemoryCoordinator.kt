package com.joking.jstudio_app.ui

import android.app.Application
import com.joking.jstudio_app.agent.TitleGenerator
import com.joking.jstudio_app.data.SessionRepository
import com.joking.jstudio_app.data.SettingsStore
import com.joking.jstudio_app.data.resolveActiveChatConfig
import com.joking.jstudio_app.util.FileLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

class MemoryCoordinator(
    private val app: Application,
    private val scope: CoroutineScope,
) {
    private val repo = SessionRepository.getInstance(app.applicationContext)

    fun summarizeTitleAsync(
        sessionId: String,
        firstUserMessage: String,
        allowModelSummary: Boolean = true,
    ) {
        scope.launch {
            try {
                val titleConfig = if (allowModelSummary) {
                    val settings = runCatching { SettingsStore.getSettings(app) }.getOrNull()
                    resolveActiveChatConfig(settings?.selectedModelId.orEmpty())
                } else null
                val modelTitle = if (titleConfig == null) {
                    null
                } else {
                    runCatching { TitleGenerator.generate(titleConfig, firstUserMessage) }
                        .onFailure { FileLogger.logError("title", "生成会话标题失败：${it.message}", it) }
                        .getOrNull()
                }
                val resolved = SessionRepository.resolveTitle(modelTitle, firstUserMessage)
                if (resolved == null) {
                    FileLogger.log("title", "标题总结未得到可用标题，保留「新会话」占位")
                    return@launch
                }
                if (modelTitle == null) {
                    FileLogger.log(
                        "title",
                        when {
                            !allowModelSummary -> "本轮被用户停止，直接以用户首句定名：$resolved"
                            titleConfig == null -> "标题模型不可用，直接以用户首句定名：$resolved"
                            else -> "标题总结失败，回落到用户首句：$resolved"
                        },
                    )
                }
                if (repo.getTitle(sessionId) == SessionRepository.NEW_SESSION_TITLE) {
                    repo.renameSession(sessionId, resolved)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                FileLogger.logError("title", "会话标题总结失败：${e.message}", e)
            }
        }
    }
}
