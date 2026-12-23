package com.joking.jstudio_app.agent

object AlwaysAllowScreenActions {

    @Volatile
    private var sessionGranted = false

    fun grant() {
        sessionGranted = true
    }

    fun revoke() {
        sessionGranted = false
    }

    fun isAllowed(persisted: Boolean): Boolean = persisted || sessionGranted
}
