package com.joking.jstudio_app.network

internal enum class ChatProtocol {
    OPENAI,
    ANTHROPIC,
    GEMINI,
    ;

    companion object {
        fun from(raw: String?): ChatProtocol = when (raw?.trim()?.lowercase()) {
            "anthropic", "claude" -> ANTHROPIC
            "gemini", "google", "google-gemini" -> GEMINI
            else -> OPENAI
        }
    }
}
