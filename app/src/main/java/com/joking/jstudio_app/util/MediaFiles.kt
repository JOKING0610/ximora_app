package com.joking.jstudio_app.util

import android.content.Context
import java.io.File

object MediaFiles {

    private const val DIR_NAME = "media"

    fun dir(context: Context): File = File(context.filesDir, DIR_NAME).apply { if (!isDirectory) mkdirs() }

    fun save(context: Context, bytes: ByteArray, ext: String): File {
        val safeExt = ext.trim().trimStart('.').ifBlank { "bin" }
        val name = "media_${System.currentTimeMillis()}_${(1000..9999).random()}.$safeExt"
        val file = File(dir(context), name)
        file.writeBytes(bytes)
        return file
    }

    fun saveImage(context: Context, bytes: ByteArray): File = save(context, bytes, imageExt(bytes))

    fun saveVideo(context: Context, bytes: ByteArray): File = save(context, bytes, "mp4")

    fun saveAudio(context: Context, bytes: ByteArray, format: String, customName: String? = null): File {
        val ext = audioExt(format)
        val name = sanitizeAudioName(customName, ext) ?: run {
            val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US)
                .format(java.util.Date())
            "speech_${stamp}_${(1000..9999).random()}.$ext"
        }
        val file = File(dir(context), name)
        file.writeBytes(bytes)
        return file
    }

    private fun sanitizeAudioName(raw: String?, ext: String): String? {
        val base = raw?.trim()?.replace('\\', '/')?.substringAfterLast('/')?.takeIf { it.isNotEmpty() } ?: return null
        val cleaned = base
            .replace("..", "")
            .map { if (it in ILLEGAL_NAME_CHARS) '_' else it }
            .joinToString("")
            .trim()
            .trimEnd('.')
            .take(80)
        if (cleaned.isEmpty()) return null
        val lower = cleaned.lowercase()
        val knownExt = AUDIO_EXTS.firstOrNull { lower.endsWith(".$it") }
        val stem = if (knownExt != null) {
            cleaned.dropLast(knownExt.length + 1).trim().ifEmpty { "audio" }
        } else {
            cleaned
        }
        return "$stem.$ext"
    }

    private val ILLEGAL_NAME_CHARS = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|', '\u0000')

    fun export(context: Context, file: File, mime: String = mimeOf(file.name)): String? =
        runCatching { DownloadSaver.save(context, file.name, file.readBytes(), mime) }.getOrNull()

    fun exportAudio(context: Context, file: File, mime: String = mimeOf(file.name)): String? =
        runCatching { AudioSaver.save(context, file.name, file.readBytes(), mime) }.getOrNull()

    fun mimeOf(nameOrPath: String): String = when (nameOrPath.substringAfterLast('.', "").lowercase()) {
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "mp4" -> "video/mp4"
        "webm" -> "video/webm"
        "mp3" -> "audio/mpeg"
        "wav" -> "audio/wav"
        "opus", "ogg" -> "audio/ogg"
        "aac" -> "audio/aac"
        "flac" -> "audio/flac"
        "pcm", "pcm16" -> "audio/L16"
        else -> "application/octet-stream"
    }

    private val AUDIO_EXTS = setOf("mp3", "wav", "opus", "aac", "flac", "pcm", "pcm16", "ogg")

    private fun audioExt(format: String): String =
        format.trim().lowercase().takeIf { it in AUDIO_EXTS } ?: "mp3"

    fun imageExt(bytes: ByteArray): String = when {
        bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() -> "jpg"
        bytes.size >= 6 && String(bytes, 0, 6, Charsets.US_ASCII) == "GIF87a" -> "gif"
        bytes.size >= 6 && String(bytes, 0, 6, Charsets.US_ASCII) == "GIF89a" -> "gif"
        bytes.size >= 12 && String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" &&
            String(bytes, 8, 4, Charsets.US_ASCII) == "WEBP" -> "webp"
        else -> "png"
    }
}
