package com.joking.jstudio_app.data

import java.util.concurrent.ConcurrentHashMap

object ProviderHealth {

    private const val COOLDOWN_MS = 5 * 60_000L

    private val failedUntil = ConcurrentHashMap<String, Long>()

    fun isHealthy(baseUrl: String): Boolean {
        val until = failedUntil[baseUrl] ?: return true
        return until <= System.currentTimeMillis()
    }

    fun markFailed(baseUrl: String) {
        if (baseUrl.isBlank()) return
        failedUntil[baseUrl] = System.currentTimeMillis() + COOLDOWN_MS
    }

    fun markHealthy(baseUrl: String) {
        if (baseUrl.isBlank()) return
        failedUntil.remove(baseUrl)
    }

    fun reset() {
        failedUntil.clear()
    }
}
