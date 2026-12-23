package com.joking.jstudio_app.util

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.util.Log
import com.joking.jstudio_app.data.SettingsStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Locale

object DownloadCenter {
    private const val TAG = "DownloadCenter"

    const val SOURCE_BROWSER = "browser"
    const val SOURCE_NOVEL = "novel"

    @Serializable
    data class Entry(
        val name: String,
        val path: String,
        val url: String = "",
        val size: Long = 0L,
        val at: Long = System.currentTimeMillis(),
        val source: String = SOURCE_BROWSER,
    )

    private const val MAX_HISTORY = 100
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()

    private fun historyFile(context: Context): File = File(context.filesDir, "browser_downloads.json")

    fun history(context: Context): List<Entry> = synchronized(lock) {
        val f = historyFile(context)
        if (!f.isFile) return emptyList()
        runCatching {
            json.decodeFromString<List<Entry>>(f.readText())
        }.getOrDefault(emptyList())
    }

    fun record(context: Context, entry: Entry) {
        synchronized(lock) {
            runCatching {
                val list = history(context).filterNot { it.path == entry.path }
                val next = (listOf(entry) + list).take(MAX_HISTORY)
                historyFile(context).writeText(json.encodeToString(next))
            }.onFailure { Log.w(TAG, "save download history failed: ${it.message}") }
        }
    }

    fun clear(context: Context) {
        synchronized(lock) { runCatching { historyFile(context).delete() } }
    }


    fun defaultDir(): File = File(Environment.getExternalStorageDirectory(), "ximora/download")

    suspend fun resolveDir(context: Context): File {
        val stored = SettingsStore.getSettings(context).downloadPath
        dirFromTreeUri(stored)?.takeIf { it.isDirectory && it.canWrite() }?.let { return it }
        val fallback = defaultDir()
        if ((fallback.isDirectory || fallback.mkdirs()) && fallback.canWrite()) return fallback
        val appDir = context.getExternalFilesDir(null)
            ?.let { File(it, "download") }
            ?.apply { mkdirs() }
        return appDir ?: fallback
    }

    private fun dirFromTreeUri(uriString: String): File? = runCatching {
        if (uriString.isBlank() || !uriString.startsWith("content://")) return null
        val docId = DocumentsContract.getTreeDocumentId(Uri.parse(uriString))
        val volume = docId.substringBefore(':', "")
        val subPath = docId.substringAfter(':', "")
        if (volume != "primary") return null
        val dir = if (subPath.isBlank()) {
            Environment.getExternalStorageDirectory()
        } else {
            File(Environment.getExternalStorageDirectory(), subPath)
        }
        if (dir.isDirectory) dir else null
    }.getOrNull()

    fun uniqueIn(dir: File, name: String): File {
        var f = File(dir, name)
        if (!f.exists()) return f
        val dot = name.lastIndexOf('.')
        val stem = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 1
        while (f.exists()) {
            f = File(dir, "$stem($i)$ext")
            i++
        }
        return f
    }

    fun mimeFor(fileName: String): String =
        when (fileName.substringAfterLast('.', "").lowercase(Locale.US)) {
            "txt", "md", "log" -> "text/plain"
            "json" -> "application/json"
            "html", "htm" -> "text/html"
            "epub" -> "application/epub+zip"
            "pdf" -> "application/pdf"
            else -> MediaFiles.mimeOf(fileName)
        }

    fun formattedSize(bytes: Long): String {
        val kb = bytes / 1024.0
        return when {
            kb < 1024 -> String.format(Locale.US, "%.1fKB", kb)
            kb < 1024 * 1024 -> String.format(Locale.US, "%.1fMB", kb / 1024)
            else -> String.format(Locale.US, "%.2fGB", kb / 1024 / 1024)
        }
    }
}
