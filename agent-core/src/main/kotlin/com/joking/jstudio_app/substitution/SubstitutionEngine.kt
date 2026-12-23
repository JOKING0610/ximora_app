package com.joking.jstudio_app.core.substitution

import kotlin.math.max

internal class StabilityTracker(private val confirmFrames: Int) {
    private var candidateCount: Int = -1
    private var candidateStreak: Int = 0
    var stable: Int? = null
        private set

    var firstObservedAtMs: Long = 0
        private set

    fun observe(count: Int?, atMs: Long): Int? {
        if (count == null) {
            candidateStreak = 0
            candidateCount = -1
            return stable
        }
        if (count == stable) {
            candidateStreak = 0
            candidateCount = -1
            return stable
        }
        if (count == candidateCount) {
            candidateStreak++
        } else {
            candidateCount = count
            candidateStreak = 1
            firstObservedAtMs = atMs
        }
        if (candidateStreak >= confirmFrames) {
            stable = count
            candidateStreak = 0
            candidateCount = -1
        }
        return stable
    }

    fun reset() {
        stable = null
        candidateStreak = 0
        candidateCount = -1
    }
}

sealed class TimerEvent {
    data class SubstitutionCandidate(
        val side: TimerSide,
        val atMs: Long,
        val fromCount: Int,
        val toCount: Int,
        val conflict: Boolean,
    ) : TimerEvent()

    data class AmbiguousDrop(val side: TimerSide, val fromCount: Int, val toCount: Int) : TimerEvent()

    data class CandidateCancelled(
        val side: TimerSide,
        val fromCount: Int,
        val toCount: Int,
        val reason: String,
    ) : TimerEvent()

    data class CandidateConfirmed(val side: TimerSide, val count: Int) : TimerEvent()

    data class WobbleIgnored(val side: TimerSide, val fromCount: Int, val toCount: Int) : TimerEvent()

    data class BaselineReset(val side: TimerSide?, val reason: String) : TimerEvent()
}

class SubstitutionEngine(
    private val config: TimerConfig,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    private class Side(
        val side: TimerSide,
        confirmFrames: Int,
    ) {
        val tracker = StabilityTracker(confirmFrames)
        var timer: SideTimer = SideTimer(side)
        var lastCandidateAtMs: Long = Long.MIN_VALUE
        var baselineEstablished = false
        var stableSinceMs: Long = 0
        var prevStable: Int? = null
        var pendingFrom: Int? = null
        var pendingTo: Int = -1
        var pendingUntilMs: Long = 0
        var pendingAtMs: Long = 0
    }

    private val self = Side(TimerSide.SELF, config.tuning.confirmFrames)
    private val enemy = Side(TimerSide.ENEMY, config.tuning.confirmFrames)
    private val diagnostics = ArrayDeque<String>(200)

    var paused = false
        private set

    fun timers(nowMs: Long = clock()): Pair<SideTimer, SideTimer> = self.timer to enemy.timer
    fun diagnostics(): List<String> = diagnostics.toList()

    fun pause() { paused = true }
    fun resume() {
        paused = false
        resetBaseline("paused_resume")
    }

    fun resetBaseline(reason: String) {
        self.tracker.reset(); enemy.tracker.reset()
        self.baselineEstablished = false; enemy.baselineEstablished = false
        self.pendingFrom = null; enemy.pendingFrom = null
        self.lastCandidateAtMs = Long.MIN_VALUE; enemy.lastCandidateAtMs = Long.MIN_VALUE
        self.timer = self.timer.copy(pending = false)
        enemy.timer = enemy.timer.copy(pending = false)
        emit(TimerEvent.BaselineReset(null, reason))
    }

    fun cancelTimer(side: TimerSide) {
        select(side).timer = SideTimer(side)
    }

    fun onFrame(selfCount: Int?, enemyCount: Int?, frameAtMs: Long = clock()): List<TimerEvent> {
        if (paused) return emptyList()
        val events = mutableListOf<TimerEvent>()
        feed(self, selfCount, frameAtMs, events)
        feed(enemy, enemyCount, frameAtMs, events)
        return events
    }

    private fun feed(side: Side, count: Int?, atMs: Long, events: MutableList<TimerEvent>) {
        if (count == null) {
            side.tracker.observe(null, atMs)
            evaluatePending(side, atMs, events)
            return
        }
        val before = side.tracker.stable
        val after = side.tracker.observe(count, atMs)
        if (after == null || after == before) {
            evaluatePending(side, atMs, events)
            return
        }
        if (!side.baselineEstablished) {
            side.baselineEstablished = true
            side.stableSinceMs = atMs
            side.prevStable = null
            log("baseline ${side.side}=$after", atMs)
            evaluatePending(side, atMs, events)
            return
        }
        val priorStable = side.prevStable
        val heldMs = atMs - side.stableSinceMs
        side.prevStable = before
        side.stableSinceMs = atMs
        val drop = before!! - after
        when {
            drop == 1 -> {
                if (side.pendingFrom != null) {
                    cancelPending(side, atMs, events, "cascade_drop")
                    events += TimerEvent.AmbiguousDrop(side.side, before, after)
                        .also { log(it.toString(), atMs) }
                    return
                }
                if (heldMs < config.tuning.minStableBeforeDropMs && after == priorStable) {
                    events += TimerEvent.WobbleIgnored(side.side, before, after)
                        .also { log(it.toString(), atMs) }
                    return
                }
                val dedupe = side.lastCandidateAtMs != Long.MIN_VALUE &&
                    atMs - side.lastCandidateAtMs < config.tuning.dedupeMs
                if (dedupe) {
                    log("dedupe ${side.side} $before->$after", atMs)
                    return
                }
                val conflict = side.timer.active && !side.timer.pending &&
                    side.timer.remaining(atMs) > config.cooldownMs * config.tuning.conflictWindowFraction
                val anchor = side.tracker.firstObservedAtMs
                side.lastCandidateAtMs = atMs
                side.timer = SideTimer(
                    side = side.side,
                    active = true,
                    endAtMs = anchor + config.cooldownMs,
                    suspected = true,
                    conflict = conflict,
                    eventAtMs = anchor,
                    pending = true,
                )
                side.pendingFrom = before
                side.pendingTo = after
                side.pendingUntilMs = atMs + config.tuning.pendingVerifyMs
                side.pendingAtMs = atMs
                events += TimerEvent.SubstitutionCandidate(side.side, anchor, before, after, conflict)
                    .also { log(it.toString(), atMs) }
            }
            drop > 1 -> {
                if (side.pendingFrom != null) cancelPending(side, atMs, events, "multi_drop")
                events += TimerEvent.AmbiguousDrop(side.side, before, after)
                    .also { log(it.toString(), atMs) }
            }
        }
        evaluatePending(side, atMs, events)
    }

    private fun evaluatePending(side: Side, atMs: Long, events: MutableList<TimerEvent>) {
        val from = side.pendingFrom ?: return
        val stable = side.tracker.stable
        if (stable != null && stable >= from) {
            if (atMs - side.pendingAtMs < config.tuning.fastReboundCancelMs) {
                cancelPending(side, atMs, events, "count_bounced")
            } else {
                confirmPending(side, atMs, events, stable, "regain")
            }
        } else if (atMs >= side.pendingUntilMs) {
            confirmPending(side, atMs, events, stable ?: -1, "window_end")
        }
    }

    private fun confirmPending(side: Side, atMs: Long, events: MutableList<TimerEvent>, count: Int, via: String) {
        side.pendingFrom = null
        if (side.timer.pending) {
            side.timer = side.timer.copy(pending = false)
            events += TimerEvent.CandidateConfirmed(side.side, count)
                .also { log("$it via=$via", atMs) }
        }
    }

    private fun cancelPending(side: Side, atMs: Long, events: MutableList<TimerEvent>, reason: String) {
        val from = side.pendingFrom ?: return
        side.pendingFrom = null
        if (side.timer.pending) side.timer = SideTimer(side.side)
        events += TimerEvent.CandidateCancelled(side.side, from, side.pendingTo, reason)
            .also { log(it.toString(), atMs) }
    }

    private fun select(side: TimerSide) = if (side == TimerSide.SELF) self else enemy

    private fun log(msg: String, atMs: Long) {
        if (diagnostics.size >= 200) diagnostics.removeFirst()
        diagnostics.addLast("$atMs $msg")
    }

    private fun emit(event: TimerEvent) = log(event.toString(), clock())
}

enum class TimerServiceState {
    DISABLED, NEEDS_PERMISSION, NEEDS_CALIBRATION,
    WAITING_FOR_GAME, MONITORING, PAUSED, ERROR,
}

class TimerStateMachine(
    private var state: TimerServiceState = TimerServiceState.DISABLED,
) {
    val current: TimerServiceState get() = state

    fun transition(event: LaunchEvent): TimerServiceState {
        state = when (event) {
            LaunchEvent.AppOpened -> when (state) {
                TimerServiceState.DISABLED, TimerServiceState.NEEDS_PERMISSION ->
                    TimerServiceState.NEEDS_PERMISSION
                else -> state
            }
            LaunchEvent.PermissionGranted -> if (state == TimerServiceState.NEEDS_PERMISSION)
                TimerServiceState.NEEDS_CALIBRATION else state
            LaunchEvent.PermissionDenied -> TimerServiceState.NEEDS_PERMISSION
            LaunchEvent.Calibrated -> if (state == TimerServiceState.NEEDS_CALIBRATION)
                TimerServiceState.WAITING_FOR_GAME else state
            LaunchEvent.GameForeground -> if (state == TimerServiceState.WAITING_FOR_GAME)
                TimerServiceState.MONITORING else state
            LaunchEvent.GameLeft -> if (state == TimerServiceState.MONITORING)
                TimerServiceState.WAITING_FOR_GAME else state
            LaunchEvent.Pause -> if (state == TimerServiceState.MONITORING ||
                state == TimerServiceState.WAITING_FOR_GAME) TimerServiceState.PAUSED else state
            LaunchEvent.Resume -> if (state == TimerServiceState.PAUSED)
                TimerServiceState.WAITING_FOR_GAME else state
            LaunchEvent.Stop, LaunchEvent.Disabled -> TimerServiceState.DISABLED
            LaunchEvent.SessionLost -> when (state) {
                TimerServiceState.MONITORING, TimerServiceState.WAITING_FOR_GAME,
                TimerServiceState.PAUSED -> TimerServiceState.NEEDS_PERMISSION
                else -> state
            }
            is LaunchEvent.Failed -> TimerServiceState.ERROR
        }
        return state
    }
}

sealed class LaunchEvent {
    data object AppOpened : LaunchEvent()
    data object PermissionGranted : LaunchEvent()
    data object PermissionDenied : LaunchEvent()
    data object Calibrated : LaunchEvent()
    data object GameForeground : LaunchEvent()
    data object GameLeft : LaunchEvent()
    data object Pause : LaunchEvent()
    data object Resume : LaunchEvent()
    data object Stop : LaunchEvent()
    data object Disabled : LaunchEvent()
    data object SessionLost : LaunchEvent()
    data class Failed(val message: String) : LaunchEvent()
}
