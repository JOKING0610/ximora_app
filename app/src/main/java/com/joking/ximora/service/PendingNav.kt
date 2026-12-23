package com.joking.ximora.service

object PendingNav {

    @Volatile
    var sessionId: String? = null

    @Volatile
    var taskId: String? = null

    @Synchronized
    fun takeSession(): String? = sessionId.also { sessionId = null }

    @Synchronized
    fun takeTask(): String? = taskId.also { taskId = null }
}
