package com.joking.jstudio_app.agent.tools

import com.joking.jstudio_app.data.ModelConfig
import com.joking.jstudio_app.network.ChatClient
import com.joking.jstudio_app.network.ChatCompletionRequest
import com.joking.jstudio_app.network.ChatMessage
import com.joking.jstudio_app.network.ChatStreamListener
import com.joking.jstudio_app.network.textContent
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

internal object VisionHelper {

    const val DEFAULT_MAX_TOKENS = 2000

    suspend fun describe(
        model: ModelConfig,
        systemPrompt: String,
        userText: String,
        imageUrls: List<String>,
        maxTokens: Int = DEFAULT_MAX_TOKENS,
    ): String? {
        if (imageUrls.isEmpty()) return null
        val content = JsonArray(
            buildList {
                add(
                    buildJsonObject {
                        put("type", "text")
                        put("text", userText)
                    },
                )
                imageUrls.forEach { url ->
                    add(
                        buildJsonObject {
                            put("type", "image_url")
                            putJsonObject("image_url") {
                                put("url", url)
                                put("detail", "high")
                            }
                        },
                    )
                }
            },
        )
        val result = ChatClient(model).stream(
            request = ChatCompletionRequest(
                model = model.requestModel,
                messages = listOf(
                    ChatMessage(role = "system", content = textContent(systemPrompt)),
                    ChatMessage(role = "user", content = content),
                ),
                temperature = 0.2f,
                max_tokens = maxTokens,
                tools = null,
            ),
            listener = object : ChatStreamListener {},
        )
        return result.content.trim().ifEmpty { null }
    }
}
