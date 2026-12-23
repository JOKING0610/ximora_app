package com.joking.jstudio_app.agent

import com.joking.jstudio_app.network.ChatCompletionRequest
import com.joking.jstudio_app.network.ChatResult
import com.joking.jstudio_app.network.ChatStreamListener

interface LlmClient {
    suspend fun stream(
        request: ChatCompletionRequest,
        listener: ChatStreamListener,
    ): ChatResult
}
