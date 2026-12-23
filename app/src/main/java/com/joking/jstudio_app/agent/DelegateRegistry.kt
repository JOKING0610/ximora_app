package com.joking.jstudio_app.agent

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

object DelegateRegistry {

    const val STATE_RUNNING = "running"
    const val STATE_DONE = "done"
    const val STATE_FAILED = "failed"

    class Task(
        val id: String,
        val displayName: String,
        val task: String,
        val startedAt: Long,
        @Volatile var state: String = STATE_RUNNING,
        @Volatile var text: String? = null,
        @Volatile var error: String? = null,
        @Volatile var coroutine: kotlinx.coroutines.Job? = null,
    ) {
        val finished: Boolean get() = state != STATE_RUNNING
    }

    private const val MAX_TRACKED = 20

    private class SessionState(
        val counter: AtomicInteger = AtomicInteger(0),
        val jobs: MutableList<Task> = Collections.synchronizedList(mutableListOf()),
    )

    private val sessions = ConcurrentHashMap<String, SessionState>()

    fun start(
        sessionId: String,
        displayName: String,
        task: String,
        scope: CoroutineScope,
        block: suspend (Task) -> Unit,
    ): Task {
        val state = sessions.computeIfAbsent(sessionId) { SessionState() }
        prune(state)
        val job = Task(
            id = "D${state.counter.incrementAndGet()}",
            displayName = displayName,
            task = task,
            startedAt = System.currentTimeMillis(),
        )
        state.jobs.add(job)
        job.coroutine = scope.launch { block(job) }
        return job
    }

    fun find(sessionId: String, taskId: String): Task? =
        synchronized(jobsOf(sessionId)) {
            jobsOf(sessionId).firstOrNull { it.id.equals(taskId.trim(), ignoreCase = true) }
        }

    fun running(sessionId: String): List<Task> =
        synchronized(jobsOf(sessionId)) { jobsOf(sessionId).filter { !it.finished } }

    fun all(sessionId: String): List<Task> =
        synchronized(jobsOf(sessionId)) { jobsOf(sessionId).toList() }

    private fun jobsOf(sessionId: String): MutableList<Task> =
        sessions[sessionId]?.jobs ?: Collections.synchronizedList(mutableListOf<Task>())

    private fun prune(state: SessionState) {
        synchronized(state.jobs) {
            val finished = state.jobs.count { it.finished }
            val overflow = maxOf(state.jobs.size - MAX_TRACKED, finished - MAX_TRACKED)
            if (overflow <= 0) return
            var removed = 0
            val it = state.jobs.iterator()
            while (it.hasNext() && removed < overflow) {
                if (it.next().finished) {
                    it.remove()
                    removed++
                }
            }
        }
    }
}
