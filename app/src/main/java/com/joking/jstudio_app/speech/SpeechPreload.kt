package com.joking.jstudio_app.speech

import android.content.Context
import com.joking.jstudio_app.offline.SpeechModelManager
import com.joking.jstudio_app.util.FileLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object SpeechPreload {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var started = false

    private const val START_DELAY_MS = 800L

    @Synchronized
    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        scope.launch {
            try {
                delay(START_DELAY_MS)
                val installed = runCatching { SpeechModelManager.activeModelDir(app) != null }
                    .getOrDefault(false)
                if (!installed) return@launch
                if (SpeechRecognizerCache.preload(app)) {
                    FileLogger.log("speech", "启动预热语音模型成功")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                FileLogger.log(
                    "speech",
                    "启动预热语音模型异常：${e.javaClass.simpleName}: ${e.message ?: ""}",
                )
            }
        }
    }
}
