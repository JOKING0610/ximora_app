package com.joking.jstudio_app.ui

import android.content.Context
import com.joking.jstudio_app.agent.AskQuestion
import com.joking.jstudio_app.service.NotifyHelper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class AskUserController(
    private val context: Context,
    private val shouldNotify: (sessionId: String) -> Boolean,
) {

    private val _askRequests = MutableStateFlow<Map<String, AskRequest>>(emptyMap())
    val askRequests: StateFlow<Map<String, AskRequest>> = _askRequests.asStateFlow()

    private val askDeferreds = mutableMapOf<String, CompletableDeferred<String>>()

    suspend fun awaitUserAnswer(
        sessionId: String,
        questions: List<AskQuestion>,
        onAskSegment: (List<AskQuestion>) -> Unit,
    ): String {
        askDeferreds.remove(sessionId)?.cancel()
        val deferred = CompletableDeferred<String>()
        askDeferreds[sessionId] = deferred
        _askRequests.update { it + (sessionId to AskRequest(questions)) }
        onAskSegment(questions)
        val question = questions.firstOrNull()?.question
        if (!question.isNullOrBlank() && shouldNotify(sessionId)) {
            NotifyHelper.postAskUser(context, sessionId, notifyPreview(question))
        }
        try {
            return deferred.await()
        } finally {
            askDeferreds.remove(sessionId)
            _askRequests.update { it - sessionId }
        }
    }

    fun answerAsk(sessionId: String, answer: String, onAnswerSegment: (String) -> Unit) {
        onAnswerSegment(answer)
        askDeferreds[sessionId]?.complete(answer)
    }

    fun cancelAsk(sessionId: String) {
        askDeferreds.remove(sessionId)?.cancel()
        _askRequests.update { it - sessionId }
    }

    private fun notifyPreview(raw: String): String {
        val plain = raw
            .replace(Regex("""\[([^\]]+)]\([^)]*\)"""), "\$1")
            .replace(Regex("""[#>*_~`]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        return if (plain.length > 80) plain.take(80) + "…" else plain
    }
}
