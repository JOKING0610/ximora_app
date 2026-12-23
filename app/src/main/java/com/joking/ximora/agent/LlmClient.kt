package com.joking.ximora.agent

import com.joking.ximora.network.ChatCompletionRequest
import com.joking.ximora.network.ChatResult
import com.joking.ximora.network.ChatStreamListener

interface LlmClient {
    suspend fun stream(
        request: ChatCompletionRequest,
        listener: ChatStreamListener,
    ): ChatResult
}
