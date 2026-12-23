package com.joking.jstudio_app.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow


private fun ModelEvent.isContent() =
    this is ModelEvent.TextDelta || this is ModelEvent.ToolCall || this is ModelEvent.ReasoningDelta

private class AttemptAborted(override val message: String) : Exception(message)

private val HTTP_CODE = Regex("\\(HTTP (\\d{3})\\)")
private val INTERRUPTED_MARKERS = listOf("中断", "interrupted", "timeout", "timed out")

internal fun isRetryableModelError(message: String): Boolean {
    val code = HTTP_CODE.find(message)?.groupValues?.get(1)?.toIntOrNull()
    if (code != null) return code == 408 || code == 429 || code in 500..599
    return INTERRUPTED_MARKERS.any { message.contains(it, ignoreCase = true) }
}

class RetryingGateway(
    private val upstream: ChatModelGateway,
    private val maxAttempts: Int = 3,
    private val initialBackoffMs: Long = 1_000,
    private val maxBackoffMs: Long = 8_000,
    private val sleeper: suspend (Long) -> Unit = { delay(it) },
) : ChatModelGateway {

    override fun stream(request: ChatRequest): Flow<ModelEvent> = flow {
        var attempt = 0
        while (true) {
            var sawContent = false
            var retryReason: String? = null
            var emitting = false
            try {
                upstream.stream(request).collect { event ->
                    if (event is ModelEvent.Error && !sawContent &&
                        attempt < maxAttempts - 1 && isRetryableModelError(event.message)
                    ) throw AttemptAborted(event.message)
                    if (event.isContent()) sawContent = true
                    emitting = true
                    emit(event)
                    emitting = false
                }
            } catch (aborted: AttemptAborted) {
                if (emitting) throw aborted
                retryReason = aborted.message
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (emitting) throw failure
                if (!sawContent && attempt < maxAttempts - 1) {
                    retryReason = failure.message ?: failure.javaClass.simpleName
                } else {
                    emit(
                        ModelEvent.Error(
                            failure.message ?: localizedText(
                                "回复意外中断，已生成的内容已保留",
                                "The response was interrupted. Generated content was preserved.",
                            )
                        )
                    )
                    return@flow
                }
            }
            if (retryReason == null) return@flow
            attempt++
            AgentLog.i("Gateway") { "model_request_retry attempt=${attempt + 1}/$maxAttempts reason=$retryReason" }
            sleeper((initialBackoffMs shl (attempt - 1)).coerceAtMost(maxBackoffMs))
        }
    }
}

class FailoverGateway(
    private val primary: ChatModelGateway,
    private val backup: ChatModelGateway,
) : ChatModelGateway {

    override fun stream(request: ChatRequest): Flow<ModelEvent> = flow {
        var sawContent = false
        var failed = false
        var emitting = false
        try {
            primary.stream(request).collect { event ->
                if (event is ModelEvent.Error && !sawContent) {
                    failed = true
                } else {
                    if (event.isContent()) sawContent = true
                    emitting = true
                    emit(event)
                    emitting = false
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            if (emitting) throw failure
            failed = true
        }
        if (!failed) return@flow
        if (sawContent) {
            emit(
                ModelEvent.Error(
                    localizedText(
                        "回复意外中断，已生成的内容已保留",
                        "The response was interrupted. Generated content was preserved.",
                    )
                )
            )
            return@flow
        }
        AgentLog.i("Gateway") { "primary model failed before any content; failing over to backup profile" }
        try {
            backup.stream(request).collect { emit(it) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            emit(
                ModelEvent.Error(
                    failure.message ?: localizedText(
                        "备用模型请求失败",
                        "The backup model request failed.",
                    )
                )
            )
        }
    }
}
