package com.joking.jstudio_app.browser

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.Executors

object BrowserHistory {

    private const val TAG = "XimoraBrowserHistory"
    private const val FILE_NAME = "browser_history.json"
    private const val MAX_ENTRIES = 500

    @Serializable
    data class Entry(
        val id: String,
        val url: String,
        val title: String,
        val at: Long,
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(Entry.serializer())
    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "browser-history").apply { isDaemon = true } }

    @Volatile
    private var loaded = false
    @Volatile
    private var loadStarted = false
    private var generation = 0

    private val entries = ArrayList<Entry>()

    var revision by mutableIntStateOf(0)
        private set

    private fun file(context: Context): File = File(context.applicationContext.filesDir, FILE_NAME)

    private fun ensureLoaded(context: Context) {
        if (loaded || loadStarted) return
        val gen = synchronized(this) {
            if (loaded || loadStarted) return
            loadStarted = true
            generation
        }
        val appContext = context.applicationContext
        io.execute {
            val fromDisk = runCatching {
                val f = file(appContext)
                if (f.isFile) json.decodeFromString(serializer, f.readBytes().decodeToString()) else emptyList()
            }.onFailure { Log.w(TAG, "load history failed: ${it.message}") }.getOrDefault(emptyList())
            synchronized(this) {
                if (!loaded) {
                    loaded = true
                    if (gen == generation && fromDisk.isNotEmpty()) {
                        val fresh = ArrayList(entries)
                        val freshUrls = HashSet<String>(fresh.size * 2)
                        fresh.forEach { freshUrls += it.url }
                        entries.clear()
                        entries.addAll(fresh)
                        for (e in fromDisk) {
                            if (e.url in freshUrls) continue
                            entries += e
                        }
                        if (entries.size > MAX_ENTRIES) {
                            entries.subList(MAX_ENTRIES, entries.size).clear()
                        }
                    }
                }
            }
            revision++
        }
    }

    fun record(context: Context, url: String, title: String) {
        val u = url.trim()
        if (!u.startsWith("http://") && !u.startsWith("https://") && !u.startsWith("file://")) return
        val t = title.trim()
        ensureLoaded(context)
        synchronized(this) {
            val last = entries.firstOrNull()
            if (last != null && last.url == u && last.title == t) return
            if (last != null && last.url == u) {
                entries[0] = last.copy(title = t, at = System.currentTimeMillis())
            } else {
                entries.add(
                    0,
                    Entry(
                        id = "h${System.currentTimeMillis()}_${(1000..9999).random()}",
                        url = u,
                        title = t,
                        at = System.currentTimeMillis(),
                    ),
                )
                if (entries.size > MAX_ENTRIES) {
                    entries.subList(MAX_ENTRIES, entries.size).clear()
                }
            }
        }
        persist(context)
    }

    fun recent(context: Context, limit: Int = 50): List<Entry> {
        ensureLoaded(context)
        synchronized(this) { return entries.take(limit) }
    }

    fun remove(context: Context, id: String) {
        ensureLoaded(context)
        synchronized(this) { entries.removeAll { it.id == id } }
        persist(context)
    }

    fun clear(context: Context) {
        ensureLoaded(context)
        synchronized(this) {
            entries.clear()
            generation++
        }
        persist(context)
    }

    private fun persist(context: Context) {
        val snapshot = synchronized(this) { ArrayList(entries) }
        val appContext = context.applicationContext
        io.execute {
            runCatching {
                file(appContext).writeText(json.encodeToString(ListSerializer(Entry.serializer()), snapshot))
            }.onFailure { Log.w(TAG, "save history failed: ${it.message}") }
        }
    }
}
