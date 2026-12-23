package com.joking.jstudio_app.data

object ModelCategory {
    const val CHAT = "chat"
    const val IMAGE = "image"
    const val TTS = "tts"
    const val VIDEO = "video"
    const val SMART = "smart"

    val ALL = listOf(CHAT, IMAGE, TTS, VIDEO)

    fun normalize(raw: String?): String {
        val value = raw?.trim()?.lowercase().orEmpty()
        return if (value in ALL || value == SMART) value else CHAT
    }

    fun supportsChat(raw: String?): Boolean = normalize(raw) in setOf(CHAT, SMART)

    fun supportsImage(raw: String?): Boolean = normalize(raw) in setOf(CHAT, IMAGE)

    fun supportsVideo(raw: String?): Boolean = normalize(raw) in setOf(CHAT, VIDEO)
}
