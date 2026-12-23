package com.joking.jstudio_app.browser

import android.content.Context
import android.util.Log
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors

object BrowserTabsStore {

    @Serializable
    data class Snapshot(
        val urls: List<String> = emptyList(),
        val activeIndex: Int = 0,
        val titles: List<String> = emptyList(),
    )

    private const val TAG = "XimoraBrowserTabs"
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()
    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "browser-tabs-save").apply { isDaemon = true } }

    @Volatile
    private var lastPayload: String? = null

    private fun file(context: Context): File = File(context.applicationContext.filesDir, "browser_tabs.json")

    fun save(context: Context, urls: List<String>, activeIndex: Int, titles: List<String> = emptyList()) {
        val cleanUrls = ArrayList<String>(urls.size)
        val cleanTitles = ArrayList<String>(urls.size)
        urls.forEachIndexed { i, u ->
            if (isRestorable(u)) {
                cleanUrls += u
                cleanTitles += titles.getOrNull(i).orEmpty()
            }
        }
        val payload = if (cleanUrls.isEmpty()) {
            ""
        } else {
            json.encodeToString(
                Snapshot.serializer(),
                Snapshot(cleanUrls, activeIndex.coerceIn(0, cleanUrls.lastIndex), cleanTitles),
            )
        }
        if (payload == lastPayload) return
        lastPayload = payload
        val app = context.applicationContext
        io.execute {
            runCatching {
                synchronized(lock) {
                    val f = file(app)
                    if (payload.isEmpty()) f.delete() else f.writeText(payload)
                }
            }.onFailure { Log.w(TAG, "save tabs failed: ${it.message}") }
        }
    }

    fun load(context: Context): Snapshot {
        val app = context.applicationContext
        return try {
            io.submit(Callable<Snapshot> { read(app) }).get()
        } catch (e: Exception) {
            Log.w(TAG, "load tabs failed: ${e.message}")
            Snapshot()
        }
    }

    private fun read(context: Context): Snapshot {
        synchronized(lock) {
            val f = file(context)
            if (!f.isFile) return Snapshot()
            val snap = runCatching { json.decodeFromString(Snapshot.serializer(), f.readText()) }.getOrNull()
                ?: return Snapshot()
            val cleanUrls = ArrayList<String>(snap.urls.size)
            val cleanTitles = ArrayList<String>(snap.urls.size)
            snap.urls.forEachIndexed { i, u ->
                if (isRestorable(u)) {
                    cleanUrls += u
                    cleanTitles += snap.titles.getOrNull(i).orEmpty()
                }
            }
            return if (cleanUrls.isEmpty()) Snapshot()
            else Snapshot(cleanUrls, snap.activeIndex.coerceIn(0, cleanUrls.lastIndex), cleanTitles)
        }
    }

    private fun isRestorable(url: String): Boolean {
        if (url.isBlank() || url == "about:blank") return false
        return url.startsWith("http://") || url.startsWith("https://") || url.startsWith("file://")
    }
}
