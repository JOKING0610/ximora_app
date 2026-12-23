package com.joking.jstudio_app.agent

class LoopGuard(
    private val dupLimit: Int = DUP_LIMIT,
    private val maxReminders: Int = MAX_REMINDERS,
) {
    enum class Outcome { NONE, REMIND, DISABLE }

    private var lastFingerprint: List<Int> = emptyList()
    private var streak = 0
    private var remindersIssued = 0

    fun check(fingerprints: List<Int>): Outcome {
        val normalized = fingerprints.sorted()
        if (normalized == lastFingerprint) streak++ else {
            streak = 1
            lastFingerprint = normalized
        }
        if (streak < dupLimit) return Outcome.NONE
        streak = 0
        remindersIssued++
        return if (remindersIssued > maxReminders) Outcome.DISABLE else Outcome.REMIND
    }

    fun remindersIssued(): Int = remindersIssued

    companion object {
        const val DUP_LIMIT = 3
        const val MAX_REMINDERS = 2

        fun fingerprint(name: String, arguments: String): Int {
            val a = name.trim()
            val b = arguments.trim()
            return a.hashCode() * 31 + b.hashCode()
        }
    }
}