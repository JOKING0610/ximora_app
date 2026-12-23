package com.joking.jstudio_app.util

import android.content.Context
import com.joking.jstudio_app.data.AppDatabase
import com.joking.jstudio_app.data.TraceEntity
import com.joking.jstudio_app.data.TraceEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

class TraceRecorder(
    private val context: Context,
    val traceId: String = UUID.randomUUID().toString(),
    val sessionId: String,
) {
    private val json = Json { encodeDefaults = true }
    private val events = ArrayList<TraceEvent>()
    private val startedAt = System.currentTimeMillis()
    private val base = android.os.SystemClock.elapsedRealtime()

    @Volatile
    var status = "running"

    @Volatile
    var steps = 0

    fun event(
        type: String,
        name: String = "",
        durMs: Long = 0,
        chars: Int = 0,
        ok: Boolean = true,
        detail: String = "",
    ) {
        val t = android.os.SystemClock.elapsedRealtime() - base
        synchronized(events) { events.add(TraceEvent(t, type, name, durMs, chars, ok, detail.take(200))) }
    }

    suspend fun flush() {
        val snapshot = synchronized(events) { events.toList() }
        val entity = TraceEntity(
            traceId = traceId,
            sessionId = sessionId,
            startedAt = startedAt,
            endedAt = System.currentTimeMillis(),
            status = status,
            steps = steps,
            eventsJson = json.encodeToString(snapshot),
        )
        try {
            withContext(Dispatchers.IO) {
                val dao = AppDatabase.getInstance(context).traceDao()
                dao.upsert(entity)
                dao.prune(MAX_TRACES)
            }
        } catch (e: Exception) {
            FileLogger.logError("trace", "轨迹落库失败：${e.message}", e)
        }
    }

    companion object {
        const val MAX_TRACES = 50

        private val prettyJson = Json { prettyPrint = true; encodeDefaults = true }

        fun decodeEvents(raw: String): List<TraceEvent> =
            try {
                Json { ignoreUnknownKeys = true }.decodeFromString<List<TraceEvent>>(raw)
            } catch (e: Exception) {
                emptyList()
            }

        fun exportJson(entity: TraceEntity): String = prettyJson.encodeToString(
            TraceExport(
                traceId = entity.traceId,
                sessionId = entity.sessionId,
                startedAt = entity.startedAt,
                endedAt = entity.endedAt,
                status = entity.status,
                steps = entity.steps,
                events = decodeEvents(entity.eventsJson),
            ),
        )
    }
}

@Serializable
private data class TraceExport(
    val traceId: String,
    val sessionId: String,
    val startedAt: Long,
    val endedAt: Long,
    val status: String,
    val steps: Int,
    val events: List<TraceEvent>,
)