package com.joking.jstudio_app.util

import android.content.Context
import android.content.Intent
import com.joking.jstudio_app.ui.ToolSpeechActivity
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

object ToolSpeechBridge {

    const val EXTRA_LANGUAGE = "speech_language"
    const val EXTRA_PROMPT = "speech_prompt"
    const val EXTRA_MAX_SECONDS = "speech_max_seconds"

    private val pending = AtomicReference<CompletableDeferred<String?>?>(null)

    suspend fun recognize(
        context: Context,
        language: String,
        prompt: String?,
        maxSeconds: Int,
    ): String? {
        val deferred = CompletableDeferred<String?>()
        if (!pending.compareAndSet(null, deferred)) return null
        val started = runCatching {
            context.startActivity(
                Intent(context, ToolSpeechActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(EXTRA_LANGUAGE, language)
                    .putExtra(EXTRA_PROMPT, prompt)
                    .putExtra(EXTRA_MAX_SECONDS, maxSeconds),
            )
        }.isSuccess
        if (!started) {
            pending.set(null)
            return null
        }
        return try {
            withTimeoutOrNull((maxSeconds + 10).coerceAtLeast(20) * 1000L) { deferred.await() }
        } finally {
            pending.set(null)
        }
    }

    fun deliver(text: String?) {
        pending.getAndSet(null)?.complete(text)
    }
}
